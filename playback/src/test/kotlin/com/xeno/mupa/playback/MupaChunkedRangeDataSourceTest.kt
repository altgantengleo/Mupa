package com.xeno.mupa.playback

import android.net.TestUri
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException

@OptIn(UnstableApi::class)
class MupaChunkedRangeDataSourceTest {

    @After
    fun tearDown() {
        MupaNetworkAbConfig.resetDefaults()
    }

    @Test
    fun `403 and 410 on open bubble immediately with zero retries and zero url refresh`() {
        for (statusCode in listOf(403, 410)) {
            val openSpecs = mutableListOf<DataSpec>()
            var refreshCalled = false
            val upstream = FakeUpstreamDataSource(
                onOpen = { spec ->
                    openSpecs.add(spec)
                    throw HttpDataSource.InvalidResponseCodeException(
                        statusCode,
                        "HTTP $statusCode",
                        null,
                        emptyMap(),
                        spec,
                        ByteArray(0),
                    )
                },
            )
            @Suppress("DEPRECATION")
            val ds = MupaChunkedRangeDataSource(
                upstream = upstream,
                chunkSizeBytes = 64L,
                onRefreshExpiredUrl = {
                    refreshCalled = true
                    it
                },
            )

            val spec = DataSpec.Builder()
                .setUri(TestUri.parse("https://rr1---sn-test.googlevideo.com/videoplayback?clen=256"))
                .setPosition(0L)
                .setLength(C.LENGTH_UNSET.toLong())
                .build()

            try {
                ds.open(spec)
                fail("Expected HTTP $statusCode to bubble immediately")
            } catch (ex: HttpDataSource.InvalidResponseCodeException) {
                assertEquals(statusCode, ex.responseCode)
            }
            assertEquals("Must not retry HTTP $statusCode", 1, openSpecs.size)
            assertFalse("Deprecated onRefreshExpiredUrl must never be called", refreshCalled)
        }
    }

    @Test
    fun `403 on second chunk bubbles immediately without retry`() {
        val payload = ByteArray(128) { it.toByte() }
        var openCount = 0
        val upstream = FakeUpstreamDataSource(
            data = payload,
            onOpen = { spec ->
                openCount += 1
                if (openCount == 2) {
                    throw HttpDataSource.InvalidResponseCodeException(
                        403,
                        "Forbidden",
                        null,
                        emptyMap(),
                        spec,
                        ByteArray(0),
                    )
                }
                null
            },
        )
        val ds = MupaChunkedRangeDataSource(upstream = upstream, chunkSizeBytes = 64L)
        val spec = DataSpec.Builder()
            .setUri(TestUri.parse("https://rr2---sn-test.googlevideo.com/videoplayback?clen=128"))
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .build()

        ds.open(spec)
        val buf = ByteArray(64)
        assertEquals(64, ds.read(buf, 0, 64))
        try {
            ds.read(buf, 0, 64)
            fail("Expected HTTP 403 on chunk #2 to bubble immediately")
        } catch (ex: HttpDataSource.InvalidResponseCodeException) {
            assertEquals(403, ex.responseCode)
        }
        assertEquals(2, openCount)
        ds.close()
    }

    @Test
    fun `connect error on open does not retry or sleep`() {
        var openCount = 0
        val upstream = FakeUpstreamDataSource(
            onOpen = {
                openCount += 1
                throw ConnectException("Network unreachable")
            },
        )
        val ds = MupaChunkedRangeDataSource(upstream = upstream, chunkSizeBytes = 64L)
        val spec = DataSpec.Builder()
            .setUri(TestUri.parse("https://rr3---sn-test.googlevideo.com/videoplayback?clen=256"))
            .build()

        try {
            ds.open(spec)
            fail("Expected ConnectException")
        } catch (_: ConnectException) {
            // expected
        }
        assertEquals(1, openCount)
    }

    @Test
    fun `mid-chunk socket EOF and SocketTimeoutException resume up to 2 attempts and cap at 2`() {
        val payload = ByteArray(128) { (it + 1).toByte() }
        // Case A: 2 mid-chunk drops then succeeds -> reads full stream cleanly!
        var dropCount = 0
        val upstreamRecover = FakeUpstreamDataSource(
            data = payload,
            onRead = { pos, _, _ ->
                if (pos == 32 && dropCount < 2) {
                    dropCount += 1
                    throw if (dropCount == 1) EOFException("peer reset") else SocketTimeoutException("read timeout")
                }
                null
            },
        )
        val dsRecover = MupaChunkedRangeDataSource(upstream = upstreamRecover, chunkSizeBytes = 64L)
        val spec = DataSpec.Builder()
            .setUri(TestUri.parse("https://rr4---sn-test.googlevideo.com/videoplayback?clen=128"))
            .build()
        dsRecover.open(spec)
        val collected = readAll(dsRecover, stepSize = 32)
        dsRecover.close()
        assertArrayEquals(payload, collected)
        assertEquals(2, dropCount)

        // Case B: 3 consecutive mid-chunk drops at same offset -> fails on 3rd attempt (cap = 2 resumes!)
        var endlessDrops = 0
        val upstreamExhaust = FakeUpstreamDataSource(
            data = payload,
            onRead = { pos, _, _ ->
                if (pos == 32) {
                    endlessDrops += 1
                    throw EOFException("persistent drop #$endlessDrops")
                }
                null
            },
        )
        val dsExhaust = MupaChunkedRangeDataSource(upstream = upstreamExhaust, chunkSizeBytes = 64L)
        dsExhaust.open(spec)
        val buf = ByteArray(32)
        assertEquals(32, dsExhaust.read(buf, 0, 32))
        try {
            dsExhaust.read(buf, 0, 32)
            fail("Expected EOFException after exceeding MAX_MID_CHUNK_RESUME_ATTEMPTS")
        } catch (_: EOFException) {
            // expected
        }
        // Initial read fail + 2 resume retries failing = 3 read failures total
        assertEquals(MupaChunkedRangeDataSource.MAX_MID_CHUNK_RESUME_ATTEMPTS + 1, endlessDrops)
        dsExhaust.close()
    }

    @Test
    fun `non-timeout InterruptedIOException during read is never retried`() {
        val payload = ByteArray(128) { it.toByte() }
        var openCount = 0
        var readCallsAt32 = 0
        val upstream = FakeUpstreamDataSource(
            data = payload,
            onOpen = {
                openCount += 1
                null
            },
            onRead = { pos, _, _ ->
                if (pos == 32) {
                    readCallsAt32 += 1
                    throw InterruptedIOException("cancelled")
                }
                null
            },
        )
        val ds = MupaChunkedRangeDataSource(upstream = upstream, chunkSizeBytes = 64L)
        val spec = DataSpec.Builder()
            .setUri(TestUri.parse("https://rr5---sn-test.googlevideo.com/videoplayback?clen=128"))
            .build()
        ds.open(spec)
        val buf = ByteArray(32)
        assertEquals(32, ds.read(buf, 0, 32))
        try {
            ds.read(buf, 0, 32)
            fail("Expected InterruptedIOException to bubble immediately")
        } catch (_: InterruptedIOException) {
            // expected
        }
        assertEquals(1, openCount)
        assertEquals(1, readCallsAt32)
        ds.close()
    }

    @Test
    fun `truncated short chunks throw EOFException to protect SimpleCache integrity`() {
        val upstream = FakeUpstreamDataSource(
            data = ByteArray(256) { it.toByte() },
            // Always return 10 bytes then EOF on every 64-byte chunk
            maxBytesPerOpen = 10,
        )
        val ds = MupaChunkedRangeDataSource(upstream = upstream, chunkSizeBytes = 64L)
        val spec = DataSpec.Builder()
            .setUri(TestUri.parse("https://rr6---sn-test.googlevideo.com/videoplayback"))
            .setCustomData(ResolvedContentLength(256L))
            .build()

        assertEquals(256L, ds.open(spec))
        try {
            readAll(ds, stepSize = 32)
            fail("Expected EOFException on persistent truncated short chunks")
        } catch (ex: EOFException) {
            assertTrue(ex.message.orEmpty().contains("Truncated Range chunk"))
        }
        ds.close()
    }

    @Test
    fun `A-B bypass disables chunking and delegates directly to upstream`() {
        MupaNetworkAbConfig.chunkedRangeEnabled = false
        val payload = ByteArray(200) { (it * 3).toByte() }
        val openSpecs = mutableListOf<DataSpec>()
        val upstream = FakeUpstreamDataSource(
            data = payload,
            onOpen = { spec ->
                openSpecs.add(spec)
                null
            },
        )
        val ds = MupaChunkedRangeDataSource(upstream = upstream, chunkSizeBytes = 64L)
        val spec = DataSpec.Builder()
            .setUri(TestUri.parse("https://rr7---sn-test.googlevideo.com/videoplayback?clen=200"))
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .build()

        ds.open(spec)
        val result = readAll(ds, stepSize = 50)
        ds.close()

        assertArrayEquals(payload, result)
        assertEquals("Bypass must open upstream exactly once with unbounded length", 1, openSpecs.size)
        assertEquals(C.LENGTH_UNSET.toLong(), openSpecs[0].length)
    }

    private fun readAll(ds: DataSource, stepSize: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(stepSize)
        while (true) {
            val n = ds.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private class FakeUpstreamDataSource(
        private val data: ByteArray = ByteArray(0),
        private val maxBytesPerOpen: Int = Int.MAX_VALUE,
        private val onOpen: ((DataSpec) -> Long?)? = null,
        private val onRead: ((pos: Int, length: Int, readSoFarInOpen: Int) -> Int?)? = null,
    ) : DataSource {
        private var currentUri: Uri? = null
        private var cursor: Int = 0
        private var endExclusive: Int = 0
        private var readInThisOpen: Int = 0
        private var headers: Map<String, List<String>> = emptyMap()

        override fun addTransferListener(transferListener: TransferListener) = Unit

        override fun open(dataSpec: DataSpec): Long {
            val override = onOpen?.invoke(dataSpec)
            if (override != null) return override
            currentUri = dataSpec.uri
            cursor = dataSpec.position.toInt().coerceAtLeast(0)
            val available = (data.size - cursor).coerceAtLeast(0)
            val requested = if (dataSpec.length == C.LENGTH_UNSET.toLong()) available else minOf(available, dataSpec.length.toInt())
            endExclusive = cursor + requested
            readInThisOpen = 0
            headers = if (requested > 0) {
                mapOf("Content-Range" to listOf("bytes $cursor-${endExclusive - 1}/${data.size}"))
            } else {
                emptyMap()
            }
            return requested.toLong()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val override = onRead?.invoke(cursor, length, readInThisOpen)
            if (override != null) return override
            if (cursor >= endExclusive || readInThisOpen >= maxBytesPerOpen) {
                return C.RESULT_END_OF_INPUT
            }
            val toCopy = minOf(length, endExclusive - cursor, maxBytesPerOpen - readInThisOpen)
            System.arraycopy(data, cursor, buffer, offset, toCopy)
            cursor += toCopy
            readInThisOpen += toCopy
            return toCopy
        }

        override fun getUri(): Uri? = currentUri
        override fun getResponseHeaders(): Map<String, List<String>> = headers
        override fun close() = Unit
    }
}
