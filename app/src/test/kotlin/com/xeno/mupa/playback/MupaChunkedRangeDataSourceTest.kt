package com.xeno.mupa.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.EOFException
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(UnstableApi::class)
class MupaChunkedRangeDataSourceTest {

    private class FakeRangeUpstream(
        private val payload: ByteArray,
        private val failOnceAtPosition: Long = -1L,
    ) : BaseDataSource(/* isNetwork = */ true) {
        val openedSpecs = mutableListOf<DataSpec>()
        private var currentUri: Uri? = null
        private var pos: Int = 0
        private var remaining: Int = 0
        private var headers: Map<String, List<String>> = emptyMap()
        private var failedOnce = false

        override fun open(dataSpec: DataSpec): Long {
            openedSpecs.add(dataSpec)
            if (failOnceAtPosition >= 0L && dataSpec.position == failOnceAtPosition && !failedOnce) {
                failedOnce = true
                throw IOException("Simulated transient mid-song chunk blip")
            }
            currentUri = dataSpec.uri
            val start = dataSpec.position.toInt().coerceIn(0, payload.size)
            val maxAvail = (payload.size - start).coerceAtLeast(0)
            val len = if (dataSpec.length == C.LENGTH_UNSET.toLong()) maxAvail else minOf(dataSpec.length.toInt(), maxAvail)
            pos = start
            remaining = len
            val endInclusive = (start + len - 1).coerceAtLeast(start)
            headers = mapOf(
                "Content-Range" to listOf("bytes $start-$endInclusive/${payload.size}"),
                "Content-Length" to listOf(len.toString()),
            )
            return len.toLong()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (remaining <= 0) return C.RESULT_END_OF_INPUT
            val toCopy = minOf(length, remaining)
            System.arraycopy(payload, pos, buffer, offset, toCopy)
            pos += toCopy
            remaining -= toCopy
            return toCopy
        }

        override fun getUri(): Uri? = currentUri
        override fun getResponseHeaders(): Map<String, List<String>> = headers
        override fun close() {
            remaining = 0
        }
    }

    @Test
    fun splitsGoogleVideoUnboundedStreamIntoExactChunksAndBubblesOpenFailure() {
        val totalSize = 250_000
        val payload = ByteArray(totalSize) { (it % 251).toByte() }
        val chunkSize = 100_000L
        val upstream = FakeRangeUpstream(payload)
        val ds = MupaChunkedRangeDataSource(upstream, chunkSizeBytes = chunkSize)

        val spec = DataSpec.Builder()
            .setUri("https://rr1---sn-4g5e6ns7.googlevideo.com/videoplayback?id=123")
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .build()

        val reportedTotal = ds.open(spec)
        assertEquals(totalSize.toLong(), reportedTotal)

        val out = ByteArray(totalSize)
        var written = 0
        val tmp = ByteArray(16_384)
        while (true) {
            val n = ds.read(tmp, 0, tmp.size)
            if (n == C.RESULT_END_OF_INPUT) break
            System.arraycopy(tmp, 0, out, written, n)
            written += n
        }
        ds.close()

        assertEquals(totalSize, written)
        assertArrayEquals(payload, out)
        // V8.2: exact 3 chunk opens: chunk0 (0..100k), chunk1 (100k..200k), chunk2 (200k..250k)
        assertEquals(3, upstream.openedSpecs.size)
        assertEquals(0L, upstream.openedSpecs[0].position)
        assertEquals(100_000L, upstream.openedSpecs[0].length)
        assertEquals(100_000L, upstream.openedSpecs[1].position)
        assertEquals(100_000L, upstream.openedSpecs[1].length)
        assertEquals(200_000L, upstream.openedSpecs[2].position)
        assertEquals(50_000L, upstream.openedSpecs[2].length)

        // V8.2 single-retry boundary: open() failure on chunk #1 bubbles immediately (0 open retries)
        val blipUpstream = FakeRangeUpstream(payload, failOnceAtPosition = 100_000L)
        val blipDs = MupaChunkedRangeDataSource(blipUpstream, chunkSizeBytes = chunkSize)
        blipDs.open(spec)
        var bubbled = false
        try {
            while (blipDs.read(tmp, 0, tmp.size) != C.RESULT_END_OF_INPUT) {
                // drain until chunk #1 open throws
            }
        } catch (_: IOException) {
            bubbled = true
        } finally {
            blipDs.close()
        }
        assertTrue("Chunk open() failure must bubble directly to Recovery Coordinator", bubbled)
        assertEquals(2, blipUpstream.openedSpecs.size)
    }

    @Test
    fun passesThroughNonGoogleVideoHostWithoutChunking() {
        val payload = ByteArray(120_000) { 7 }
        val upstream = FakeRangeUpstream(payload)
        val ds = MupaChunkedRangeDataSource(upstream, chunkSizeBytes = 32_768L)
        val spec = DataSpec.Builder()
            .setUri("https://aac.saavncdn.com/track.m4a")
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .build()

        val len = ds.open(spec)
        assertEquals(payload.size.toLong(), len)
        assertEquals(1, upstream.openedSpecs.size)
        assertEquals(C.LENGTH_UNSET.toLong(), upstream.openedSpecs[0].length)
        ds.close()
    }

    @Test
    fun detectsGoogleVideoHostsCorrectly() {
        assertTrue(MupaChunkedRangeDataSource.isGoogleVideoHost("rr3---sn-npoe7n7z.googlevideo.com"))
        assertTrue(MupaChunkedRangeDataSource.isGoogleVideoHost("googlevideo.com"))
        assertEquals(2_968_865L, MupaChunkedRangeDataSource.parseTotalLengthFromHeaders(mapOf("content-range" to listOf("bytes 0-1048575/2968865"))))
    }

    @Test(expected = EOFException::class)
    fun throwsEofExceptionWhenServerRepeatedlyTruncatesRangeChunks() {
        val truncatedUpstream = object : BaseDataSource(/* isNetwork = */ true) {
            private var left = 0
            override fun open(dataSpec: DataSpec): Long {
                // Server mengklaim total 200.000 byte tapi selalu putus setelah 10 byte (short chunk!)
                left = 10
                return 100_000L
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (left <= 0) return C.RESULT_END_OF_INPUT
                val n = minOf(length, left)
                left -= n
                return n
            }

            override fun getUri(): Uri? = null
            override fun getResponseHeaders(): Map<String, List<String>> = mapOf(
                "Content-Range" to listOf("bytes 0-99999/200000"),
            )

            override fun close() {
                left = 0
            }
        }
        val ds = MupaChunkedRangeDataSource(truncatedUpstream, chunkSizeBytes = 100_000L)
        val spec = DataSpec.Builder()
            .setUri("https://rr2---sn-abc.googlevideo.com/videoplayback?id=trunc")
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .build()
        ds.open(spec)
        val buf = ByteArray(1024)
        try {
            repeat(10) {
                if (ds.read(buf, 0, buf.size) == C.RESULT_END_OF_INPUT) return@repeat
            }
        } finally {
            ds.close()
        }
    }

    @Test
    fun closesPrimaryUpstreamAndBubblesWhenOpenThrowsIgnoringLegacyFallback() {
        var primaryOpenCalls = 0
        var primaryCloseCalls = 0
        val failingPrimary = object : BaseDataSource(/* isNetwork = */ true) {
            override fun open(dataSpec: DataSpec): Long {
                primaryOpenCalls++
                throw IOException("Upstream handshake failed")
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = C.RESULT_END_OF_INPUT
            override fun getUri(): Uri? = null
            override fun close() {
                primaryCloseCalls++
            }
        }
        val payload = ByteArray(16_384) { 9 }
        val legacyFallback = FakeRangeUpstream(payload)
        val ds = MupaChunkedRangeDataSource(
            upstream = failingPrimary,
            chunkSizeBytes = 8_192L,
            fallbackUpstreamFactory = { legacyFallback },
        )

        val spec = DataSpec.Builder()
            .setUri("https://rr1---sn-test.googlevideo.com/videoplayback?id=fallback")
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .build()

        var failed = false
        try {
            ds.open(spec)
        } catch (_: IOException) {
            failed = true
        }
        assertTrue("V8.2 must bubble open() IOException instead of switching to deprecated fallback", failed)
        assertEquals(1, primaryOpenCalls)
        assertTrue("Primary upstream must be closed after failed open()", primaryCloseCalls >= 1)
        assertTrue("Deprecated fallbackUpstreamFactory must not be opened", legacyFallback.openedSpecs.isEmpty())
        ds.close()
    }

    @Test
    fun closesUpstreamWhenOpenFailsPermanentlyWithoutFallback() {
        var closeCount = 0
        val alwaysFailing = object : BaseDataSource(/* isNetwork = */ true) {
            override fun open(dataSpec: DataSpec): Long {
                throw IOException("Permanent socket failure")
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = C.RESULT_END_OF_INPUT
            override fun getUri(): Uri? = null
            override fun close() {
                closeCount++
            }
        }
        val ds = MupaChunkedRangeDataSource(upstream = alwaysFailing, chunkSizeBytes = 8_192L)
        val spec = DataSpec.Builder()
            .setUri("https://aac.saavncdn.com/fail.m4a")
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .build()

        var failed = false
        try {
            ds.open(spec)
        } catch (_: IOException) {
            failed = true
        }
        assertTrue(failed)
        assertTrue("Upstream must be closed even when open() throws", closeCount >= 1)
    }
}
