package com.xeno.mupa.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.EOFException
import java.io.IOException

/**
 * Pembungkus DataSource anti-throttle YouTube CDN (`*.googlevideo.com`) (v4.8.0):
 *
 * Benchmark langsung membuktikan request unbounded GET ke `googlevideo.com` dicekik YouTube
 * ke ~34 KB/s (hingga timeout 8 dtk / macet di tengah lagu), sedangkan request potongan `Range` 1 MB
 * melaju penuh di ~4,8 MB/s (**140x lebih cepat**).
 *
 * - Khusus host `*.googlevideo.com`: memecah aliran panjang menjadi potongan Range `chunkSizeBytes`
 *   (default 1 MB) secara transparan di belakang `CacheDataSource`, membaca total ukuran dari
 *   `Content-Range`, dan melakukan 1x retry otomatis pada potongan tunggal bila terjadi blip jaringan.
 * - Host lain (lokal, JioSaavn, FLAC, dll.): diteruskan 100% pass-through tanpa overhead.
 */
@OptIn(UnstableApi::class)
class MupaChunkedRangeDataSource(
    private val upstream: DataSource,
    private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
    private val onRefreshExpiredUrl: ((DataSpec) -> DataSpec?)? = null,
    private val fallbackUpstreamFactory: DataSource.Factory? = null,
    private val onTransientUpstreamError: ((IOException) -> Unit)? = null,
) : DataSource {

    private var activeUpstream: DataSource = upstream
    private var switchedToFallback: Boolean = false
    private val transferListeners = mutableListOf<TransferListener>()
    private var activeBaseSpec: DataSpec? = null
    private var isChunkingActive: Boolean = false
    private var nextPosition: Long = 0L
    private var requestedRemaining: Long = C.LENGTH_UNSET.toLong()
    private var totalContentLength: Long = C.LENGTH_UNSET.toLong()
    private var currentChunkRequested: Long = 0L
    private var currentChunkRemaining: Long = 0L
    private var currentChunkRead: Long = 0L
    private var consecutiveShortChunks: Int = 0
    private var upstreamOpened: Boolean = false
    private var urlRefreshCountForOpen: Int = 0

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
        private val onRefreshExpiredUrl: ((DataSpec) -> DataSpec?)? = null,
        private val fallbackUpstreamFactory: DataSource.Factory? = null,
        private val onTransientUpstreamError: ((IOException) -> Unit)? = null,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            MupaChunkedRangeDataSource(
                upstream = upstreamFactory.createDataSource(),
                chunkSizeBytes = chunkSizeBytes,
                onRefreshExpiredUrl = onRefreshExpiredUrl,
                fallbackUpstreamFactory = fallbackUpstreamFactory,
                onTransientUpstreamError = onTransientUpstreamError,
            )
    }

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners.add(transferListener)
        activeUpstream.addTransferListener(transferListener)
    }

    private fun switchToFallbackUpstreamIfAvailable(io: IOException): Boolean {
        onTransientUpstreamError?.invoke(io)
        if (switchedToFallback || fallbackUpstreamFactory == null) return false
        closeUpstreamOnly()
        val fallback = fallbackUpstreamFactory.createDataSource()
        transferListeners.forEach { fallback.addTransferListener(it) }
        activeUpstream = fallback
        switchedToFallback = true
        return true
    }

    private fun openUpstreamTracked(spec: DataSpec): Long {
        upstreamOpened = true
        return try {
            activeUpstream.open(spec)
        } catch (t: Throwable) {
            closeUpstreamOnly()
            throw t
        }
    }

    override fun open(dataSpec: DataSpec): Long {
        closeInternal()
        try {
            activeBaseSpec = dataSpec
            val host = dataSpec.uri.host?.lowercase().orEmpty()
            val shouldChunk = isGoogleVideoHost(host) &&
                (dataSpec.length == C.LENGTH_UNSET.toLong() || dataSpec.length > chunkSizeBytes)

            if (!shouldChunk) {
                isChunkingActive = false
                return try {
                    openUpstreamTracked(dataSpec)
                } catch (io: IOException) {
                    if (!isNonRetryableHttp(io) && switchToFallbackUpstreamIfAvailable(io)) {
                        openUpstreamTracked(dataSpec)
                    } else {
                        throw io
                    }
                }
            }

            isChunkingActive = true
            nextPosition = dataSpec.position.coerceAtLeast(0L)
            requestedRemaining = dataSpec.length
            // v5.4.0: Baca `clen` langsung dari URL googlevideo.com (seperti Mochy) agar SimpleCache
            // langsung mengetahui ukuran total berkas sebelum membaca potongan #1!
            totalContentLength = parseTotalLengthFromUri(dataSpec.uri) ?: C.LENGTH_UNSET.toLong()
            if (totalContentLength != C.LENGTH_UNSET.toLong() && nextPosition >= totalContentLength) {
                isChunkingActive = false
                return openUpstreamTracked(dataSpec)
            }

            openNextChunk(retryTransient = true)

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
            return activeUpstream.read(buffer, offset, length)
        }

        while (true) {
            if (isAtEndOfStream()) {
                return C.RESULT_END_OF_INPUT
            }
            if (!upstreamOpened || currentChunkRemaining <= 0L) {
                val opened = openNextChunk(retryTransient = true)
                if (!opened) return C.RESULT_END_OF_INPUT
            }

            val bytesToRead = if (currentChunkRemaining > 0L) {
                minOf(length.toLong(), currentChunkRemaining).toInt()
            } else {
                length
            }

            val readCount = try {
                activeUpstream.read(buffer, offset, bytesToRead)
            } catch (io: IOException) {
                if (isNonRetryableHttp(io)) throw io
                // Coba ulang potongan 1 MB ini; jika Cronet QUIC bermasalah, otomatis pindah ke OkHttp TCP di byte yang sama!
                switchToFallbackUpstreamIfAvailable(io)
                closeUpstreamOnly()
                if (!openNextChunk(retryTransient = true)) throw io
                activeUpstream.read(buffer, offset, bytesToRead)
            }

            if (readCount == C.RESULT_END_OF_INPUT) {
                val shortChunk = currentChunkRead < currentChunkRequested
                val hasKnownMoreBytes = totalContentLength != C.LENGTH_UNSET.toLong() && nextPosition < totalContentLength
                closeUpstreamOnly()
                if (hasKnownMoreBytes) {
                    if (shortChunk || currentChunkRead == 0L) {
                        consecutiveShortChunks += 1
                        if (consecutiveShortChunks > MAX_SHORT_CHUNK_RETRIES) {
                            // v4.9.0 Cache Integrity Guard: lempar EOFException (BUKAN RESULT_END_OF_INPUT)
                            // agar SimpleCache tidak menyimpan ukuran file terpotong secara permanen!
                            throw EOFException(
                                "Truncated Range chunk at $nextPosition/$totalContentLength after $consecutiveShortChunks retries",
                            )
                        }
                    } else {
                        consecutiveShortChunks = 0
                    }
                    continue
                }
                if (shortChunk && currentChunkRead == 0L) {
                    consecutiveShortChunks += 1
                    if (consecutiveShortChunks > MAX_SHORT_CHUNK_RETRIES) {
                        throw EOFException("Zero-byte short chunk at offset $nextPosition")
                    }
                }
                if (shortChunk || currentChunkRead == 0L) {
                    return C.RESULT_END_OF_INPUT
                }
                continue
            }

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

    override fun getUri(): Uri? = activeUpstream.uri ?: activeBaseSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = activeUpstream.responseHeaders

    override fun close() {
        closeInternal()
    }

    private fun isAtEndOfStream(): Boolean {
        if (requestedRemaining == 0L) return true
        if (totalContentLength != C.LENGTH_UNSET.toLong() && nextPosition >= totalContentLength) return true
        return false
    }

    private fun openNextChunk(retryTransient: Boolean): Boolean {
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

        val openedLen = try {
            openUpstreamTracked(chunkSpec)
        } catch (io: IOException) {
            // v5.5.0 + v6.2.0 Hot Mid-Stream 403/410 URL Renewal (hingga 2x per sesi) TANPA restart decoder ExoPlayer!
            if (isExpiredHttp403Or410(io) && urlRefreshCountForOpen < MAX_HOT_URL_REFRESHES && onRefreshExpiredUrl != null) {
                urlRefreshCountForOpen += 1
                closeUpstreamOnly()
                val refreshedBase = runCatching { onRefreshExpiredUrl?.invoke(base) }.getOrNull()
                if (refreshedBase != null) {
                    activeBaseSpec = refreshedBase
                    val refreshedChunkSpec = refreshedBase.buildUpon()
                        .setPosition(nextPosition)
                        .setLength(chunkLen)
                        .build()
                    openUpstreamTracked(refreshedChunkSpec)
                } else {
                    throw io
                }
            } else {
                if (!retryTransient || isNonRetryableHttp(io)) throw io
                val switched = switchToFallbackUpstreamIfAvailable(io)
                closeUpstreamOnly()
                if (!switched) {
                    try {
                        Thread.sleep(150L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                }
                openUpstreamTracked(chunkSpec)
            }
        }

        currentChunkRequested = chunkLen
        currentChunkRead = 0L
        parseTotalLengthFromHeaders(activeUpstream.responseHeaders)?.let { parsedTotal ->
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
            runCatching { activeUpstream.close() }
        }
    }

    private fun closeInternal() {
        closeUpstreamOnly()
        activeUpstream = upstream
        switchedToFallback = false
        activeBaseSpec = null
        isChunkingActive = false
        nextPosition = 0L
        requestedRemaining = C.LENGTH_UNSET.toLong()
        totalContentLength = C.LENGTH_UNSET.toLong()
        currentChunkRequested = 0L
        currentChunkRemaining = 0L
        currentChunkRead = 0L
        consecutiveShortChunks = 0
        urlRefreshCountForOpen = 0
    }

    companion object {
        const val DEFAULT_CHUNK_SIZE_BYTES: Long = 1_048_576L // 1 MB — terbukti ~4.8 MB/s di googlevideo.com
        const val MAX_SHORT_CHUNK_RETRIES: Int = 3
        const val MAX_HOT_URL_REFRESHES: Int = 2
        private val CONTENT_RANGE_TOTAL_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)

        fun isGoogleVideoHost(host: String): Boolean =
            host.equals("googlevideo.com", ignoreCase = true) ||
                host.endsWith(".googlevideo.com", ignoreCase = true)

        fun parseTotalLengthFromUri(uri: Uri): Long? = runCatching {
            val host = uri.host?.lowercase().orEmpty()
            if (!uri.isHierarchical || !isGoogleVideoHost(host)) return@runCatching null
            uri.getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
        }.getOrNull()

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

        private fun isNonRetryableHttp(io: IOException): Boolean {
            val httpErr = generateSequence<Throwable>(io) { it.cause }
                .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                .firstOrNull() ?: return false
            return httpErr.responseCode in setOf(401, 403, 404, 410, 416)
        }

        private fun isExpiredHttp403Or410(io: IOException): Boolean {
            val httpErr = generateSequence<Throwable>(io) { it.cause }
                .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                .firstOrNull() ?: return false
            return httpErr.responseCode == 403 || httpErr.responseCode == 410
        }
    }
}
