package com.xeno.mupa.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import com.xeno.mupa.core.model.quietly
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException

/**
 * Optional metadata attached to `DataSpec.customData` when stream content length is already known
 * (e.g., from stream resolver response metadata for URLs without a `clen` query parameter).
 */
data class ResolvedContentLength(val bytes: Long)

/**
 * Clean 1 MB range-chunked DataSource for YouTube CDN (`*.googlevideo.com`) (V8.2):
 *
 * - Splits unbounded / large `*.googlevideo.com` requests into 1 MB HTTP Range chunks behind
 *   `CacheDataSource` to bypass CDN throttling, resolving total length via `clen=`,
 *   `DataSpec.customData` (`ResolvedContentLength`), or `Content-Range`.
 * - Enforces `EOFException` cache integrity guard on persistently truncated chunks so `SimpleCache`
 *   never seals short files.
 * - **Single-retry boundary (NET_COMPARE §4.3):** ZERO `open()` / `openNextChunk()` retries,
 *   ZERO `Thread.sleep`, ZERO hot 403/410 URL refresh inside DataSource. HTTP errors (403/410/404/416/5xx)
 *   bubble immediately to the Recovery coordinator.
 * - Allows ONLY bounded mid-chunk socket read-drop resume (max 2 attempts, 0 ms sleep, only after
 *   HTTP 200/206 is already open, only for `SocketTimeoutException`/`EOFException`/`SocketException`/
 *   `ProtocolException`, NEVER on `InterruptedIOException` or HTTP status errors).
 * - Honors `MupaNetworkAbConfig.chunkedRangeEnabled`: delegates straight through when `false`.
 */
@OptIn(UnstableApi::class)
class MupaChunkedRangeDataSource(
    private val upstream: DataSource,
    private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
    // V8.2 Stage 2A compatibility: ignored — 403/410 & transport errors bubble to MupaPlaybackService Recovery
    @Suppress("UNUSED_PARAMETER")
    onRefreshExpiredUrl: ((DataSpec) -> DataSpec?)? = null,
    @Suppress("UNUSED_PARAMETER")
    fallbackUpstreamFactory: DataSource.Factory? = null,
    @Suppress("UNUSED_PARAMETER")
    onTransientUpstreamError: ((IOException) -> Unit)? = null,
) : DataSource {

    private var activeBaseSpec: DataSpec? = null
    private var isChunkingActive: Boolean = false
    private var nextPosition: Long = 0L
    private var requestedRemaining: Long = C.LENGTH_UNSET.toLong()
    private var totalContentLength: Long = C.LENGTH_UNSET.toLong()
    private var currentChunkRequested: Long = 0L
    private var currentChunkRemaining: Long = 0L
    private var currentChunkRead: Long = 0L
    private var consecutiveShortChunks: Int = 0
    private var midChunkResumeAttempts: Int = 0
    private var upstreamOpened: Boolean = false

    /**
     * Clean V8.2 factory. Deprecated optional parameters are accepted and intentionally ignored
     * for Stage 2A compatibility until Stage 2B cleans up `MupaPlaybackService`.
     */
    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
        // V8.2 Stage 2A compatibility: ignored — removed in Stage 2B MupaPlaybackService cleanup
        @Suppress("UNUSED_PARAMETER")
        onRefreshExpiredUrl: ((DataSpec) -> DataSpec?)? = null,
        @Suppress("UNUSED_PARAMETER")
        fallbackUpstreamFactory: DataSource.Factory? = null,
        @Suppress("UNUSED_PARAMETER")
        onTransientUpstreamError: ((IOException) -> Unit)? = null,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            MupaChunkedRangeDataSource(
                upstream = upstreamFactory.createDataSource(),
                chunkSizeBytes = chunkSizeBytes,
            )
    }

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    private fun openUpstreamTracked(spec: DataSpec): Long {
        upstreamOpened = true
        return try {
            upstream.open(spec)
        } catch (t: Throwable) {
            closeUpstreamOnly()
            throw t
        }
    }

    override fun open(dataSpec: DataSpec): Long {
        closeInternal()
        try {
            activeBaseSpec = dataSpec
            val host = extractHost(dataSpec.uri)
            val shouldChunk = MupaNetworkAbConfig.chunkedRangeEnabled &&
                isGoogleVideoHost(host) &&
                (dataSpec.length == C.LENGTH_UNSET.toLong() || dataSpec.length > chunkSizeBytes)

            if (!shouldChunk) {
                isChunkingActive = false
                return openUpstreamTracked(dataSpec)
            }

            isChunkingActive = true
            nextPosition = dataSpec.position.coerceAtLeast(0L)
            requestedRemaining = dataSpec.length
            totalContentLength = parseTotalLengthFromUri(dataSpec.uri)
                ?: parseResolvedLengthFromCustomData(dataSpec.customData)
                ?: C.LENGTH_UNSET.toLong()

            if (totalContentLength != C.LENGTH_UNSET.toLong() && nextPosition >= totalContentLength) {
                isChunkingActive = false
                return openUpstreamTracked(dataSpec)
            }

            openNextChunk()

            return when {
                requestedRemaining != C.LENGTH_UNSET.toLong() && totalContentLength != C.LENGTH_UNSET.toLong() ->
                    minOf(requestedRemaining, (totalContentLength - dataSpec.position).coerceAtLeast(0L))
                requestedRemaining != C.LENGTH_UNSET.toLong() -> requestedRemaining
                totalContentLength != C.LENGTH_UNSET.toLong() ->
                    (totalContentLength - dataSpec.position).coerceAtLeast(0L)
                else -> C.LENGTH_UNSET.toLong()
            }
        } catch (t: Throwable) {
            closeInternal()
            throw t
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!isChunkingActive) {
            return upstream.read(buffer, offset, length)
        }

        while (true) {
            if (isAtEndOfStream()) {
                return C.RESULT_END_OF_INPUT
            }
            if (!upstreamOpened || currentChunkRemaining <= 0L) {
                val opened = openNextChunk()
                if (!opened) return C.RESULT_END_OF_INPUT
            }

            val bytesToRead = if (currentChunkRemaining > 0L) {
                minOf(length.toLong(), currentChunkRemaining).toInt()
            } else {
                length
            }

            val readCount = try {
                upstream.read(buffer, offset, bytesToRead)
            } catch (io: IOException) {
                closeUpstreamOnly()
                if (!isRecoverableMidChunkReadError(io) || midChunkResumeAttempts >= MAX_MID_CHUNK_RESUME_ATTEMPTS) {
                    throw io
                }
                // Bounded mid-chunk socket read drop resume (max 2 attempts, 0 ms sleep, no URL refresh).
                midChunkResumeAttempts += 1
                if (!openNextChunk()) throw io
                continue
            }

            if (readCount == C.RESULT_END_OF_INPUT) {
                val shortChunk = currentChunkRead < currentChunkRequested
                val hasKnownMoreBytes = totalContentLength != C.LENGTH_UNSET.toLong() && nextPosition < totalContentLength
                closeUpstreamOnly()
                if (hasKnownMoreBytes) {
                    if (shortChunk || currentChunkRead == 0L) {
                        consecutiveShortChunks += 1
                        if (consecutiveShortChunks >= MAX_SHORT_CHUNK_RETRIES) {
                            // Cache Integrity Guard: throw EOFException (NOT RESULT_END_OF_INPUT)
                            // so SimpleCache never seals a truncated stream permanently.
                            throw EOFException(
                                "Truncated Range chunk at $nextPosition/$totalContentLength after $consecutiveShortChunks short chunks",
                            )
                        }
                    } else {
                        consecutiveShortChunks = 0
                    }
                    continue
                }
                if (shortChunk && currentChunkRead == 0L) {
                    consecutiveShortChunks += 1
                    if (consecutiveShortChunks < MAX_SHORT_CHUNK_RETRIES) {
                        continue
                    }
                    return C.RESULT_END_OF_INPUT
                }
                if (shortChunk || currentChunkRead == 0L) {
                    return C.RESULT_END_OF_INPUT
                }
                continue
            }

            // Forward progress achieved: reset mid-chunk socket drop counter.
            midChunkResumeAttempts = 0
            nextPosition += readCount
            currentChunkRead += readCount
            if (currentChunkRemaining > 0L) {
                currentChunkRemaining = (currentChunkRemaining - readCount).coerceAtLeast(0L)
                if (currentChunkRemaining == 0L) {
                    consecutiveShortChunks = 0
                }
            }
            if (requestedRemaining != C.LENGTH_UNSET.toLong()) {
                requestedRemaining = (requestedRemaining - readCount).coerceAtLeast(0L)
            }
            return readCount
        }
    }

    override fun getUri(): Uri? = upstream.uri ?: activeBaseSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        closeInternal()
    }

    private fun isAtEndOfStream(): Boolean {
        if (requestedRemaining == 0L) return true
        if (totalContentLength != C.LENGTH_UNSET.toLong() && nextPosition >= totalContentLength) return true
        return false
    }

    private fun openNextChunk(): Boolean {
        val base = activeBaseSpec ?: return false
        if (isAtEndOfStream()) return false

        closeUpstreamOnly()

        var chunkLen = chunkSizeBytes
        if (requestedRemaining != C.LENGTH_UNSET.toLong()) {
            chunkLen = minOf(chunkLen, requestedRemaining)
        }
        if (totalContentLength != C.LENGTH_UNSET.toLong()) {
            val remainingTotal = (totalContentLength - nextPosition).coerceAtLeast(0L)
            if (remainingTotal <= 0L) return false
            chunkLen = minOf(chunkLen, remainingTotal)
        }
        if (chunkLen <= 0L) return false

        val chunkSpec = base.buildUpon()
            .setPosition(nextPosition)
            .setLength(chunkLen)
            .build()

        // Single open attempt with ZERO silent retries and ZERO Thread.sleep.
        val openedLen = openUpstreamTracked(chunkSpec)

        currentChunkRequested = chunkLen
        currentChunkRead = 0L
        parseTotalLengthFromHeaders(upstream.responseHeaders)?.let { parsedTotal ->
            if (parsedTotal > 0L) {
                totalContentLength = parsedTotal
            }
        }
        currentChunkRemaining = when {
            openedLen != C.LENGTH_UNSET.toLong() && openedLen > 0L -> minOf(openedLen, chunkLen)
            totalContentLength != C.LENGTH_UNSET.toLong() ->
                minOf(chunkLen, (totalContentLength - nextPosition).coerceAtLeast(0L))
            else -> chunkLen
        }
        return currentChunkRemaining > 0L
    }

    private fun closeUpstreamOnly() {
        if (upstreamOpened) {
            upstreamOpened = false
            quietly { upstream.close() }
        }
    }

    private fun closeInternal() {
        closeUpstreamOnly()
        activeBaseSpec = null
        isChunkingActive = false
        nextPosition = 0L
        requestedRemaining = C.LENGTH_UNSET.toLong()
        totalContentLength = C.LENGTH_UNSET.toLong()
        currentChunkRequested = 0L
        currentChunkRemaining = 0L
        currentChunkRead = 0L
        consecutiveShortChunks = 0
        midChunkResumeAttempts = 0
    }

    companion object {
        const val DEFAULT_CHUNK_SIZE_BYTES: Long = 4_194_304L // 4 MB — 1 request penuh untuk lagu standar (cegah 403 di batas chunk 1 MB), tetap chunked untuk mix panjang
        const val MAX_SHORT_CHUNK_RETRIES: Int = 3
        const val MAX_MID_CHUNK_RESUME_ATTEMPTS: Int = 2
        private val CONTENT_RANGE_TOTAL_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)

        fun isGoogleVideoHost(host: String): Boolean =
            host.equals("googlevideo.com", ignoreCase = true) ||
                host.endsWith(".googlevideo.com", ignoreCase = true)

        internal fun extractHost(uri: Uri): String =
            runCatching { uri.host?.lowercase().orEmpty() }.getOrDefault("")

        fun parseTotalLengthFromUri(uri: Uri): Long? = runCatching {
            val host = uri.host?.lowercase().orEmpty()
            if (!uri.isHierarchical || !isGoogleVideoHost(host)) return@runCatching null
            uri.getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
        }.getOrNull()

        fun parseResolvedLengthFromCustomData(customData: Any?): Long? = when (customData) {
            is ResolvedContentLength -> customData.bytes.takeIf { it > 0L }
            is Long -> customData.takeIf { it > 0L }
            else -> null
        }

        fun parseTotalLengthFromHeaders(headers: Map<String, List<String>>): Long? {
            for ((k, values) in headers) {
                if (k.equals("Content-Range", ignoreCase = true)) {
                    for (v in values) {
                        val m = CONTENT_RANGE_TOTAL_REGEX.find(v) ?: continue
                        val total = m.groupValues.getOrNull(1)?.toLongOrNull()
                        if (total != null && total > 0L) return total
                    }
                }
            }
            return null
        }

        internal fun isRecoverableMidChunkReadError(error: IOException): Boolean {
            if (Thread.currentThread().isInterrupted) return false
            val chain = generateSequence<Throwable>(error) { it.cause }.toList()
            if (chain.any { it is HttpDataSource.InvalidResponseCodeException }) return false
            // SocketTimeoutException extends InterruptedIOException in Java — allow timeouts, reject cancellations/interrupts.
            if (chain.any { it is InterruptedIOException && it !is SocketTimeoutException }) return false
            return chain.any {
                it is SocketTimeoutException ||
                    it is EOFException ||
                    it is SocketException ||
                    it is ProtocolException
            }
        }
    }
}
