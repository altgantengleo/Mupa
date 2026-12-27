package com.xeno.mupa.playback

import android.net.TestUri
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class MupaStreamPreloaderTest {

    private fun track(id: String, source: AudioSourceType = AudioSourceType.STREAMING) = Track(
        id = id,
        title = "Title $id",
        artistName = "Artist $id",
        sourceType = source,
    )

    @Test
    fun `enforces 4s start delay before resolving or warming`() = runBlocking {
        val events = mutableListOf<String>()
        var now = 0L

        val preloader = MupaStreamPreloader(
            scope = this,
            isNetworkOnline = { true },
            isMetered = { false },
            isDataSaverActive = { false },
            isPowerRestricted = { false },
            isPlayerStableAndIdle = { true },
            resolveStreamUrl = { t, budgetMs ->
                events.add("resolve:${t.id}:$budgetMs")
                ResolvedStream(url = "https://cdn.example.com/${t.id}.m4a", mimeType = "audio/mp4")
            },
            warmStreamHead = { key, _, maxBytes, _ ->
                events.add("warm:$key:$maxBytes")
                maxBytes
            },
            wifiMaxTracks = { 1 },
            wifiMaxBytes = { MupaStreamPreloader.WIFI_MIN_PREWARM_BYTES },
            clockMs = { now },
            delayFn = { ms ->
                now += ms
                events.add("delay:$ms")
            },
        )

        preloader.scheduleNext("cur", listOf(track("t1")))?.join()

        assertEquals(
            listOf(
                "delay:${MupaStreamPreloader.START_DELAY_MS}",
                "resolve:t1:${MupaStreamPreloader.PRELOAD_RESOLVE_BUDGET_MS}",
                "warm:mupa_stream_v3_m4a_t1:${MupaStreamPreloader.WIFI_MIN_PREWARM_BYTES}",
            ),
            events,
        )
    }

    @Test
    fun `yields 500ms while player is loading before resolving and during warm read`() = runBlocking {
        var now = 0L
        var stabilityChecks = 0
        var playerStable = false
        val delays = mutableListOf<Long>()
        var warmYieldChecked = false

        val preloader = MupaStreamPreloader(
            scope = this,
            isNetworkOnline = { true },
            isMetered = { false },
            isDataSaverActive = { false },
            isPowerRestricted = { false },
            isPlayerStableAndIdle = {
                stabilityChecks += 1
                if (stabilityChecks == 3) {
                    playerStable = true
                }
                playerStable
            },
            resolveStreamUrl = { t, _ ->
                ResolvedStream(url = "https://cdn.example.com/${t.id}.webm", mimeType = "audio/webm")
            },
            warmStreamHead = { _, _, maxBytes, shouldYield ->
                // Simulate player becoming busy mid-read
                playerStable = false
                assertTrue("shouldYield must return true when player becomes busy", shouldYield())
                playerStable = true
                assertTrue("shouldYield must return false once player rests", !shouldYield())
                warmYieldChecked = true
                maxBytes
            },
            wifiMaxTracks = { 1 },
            wifiMaxBytes = { MupaStreamPreloader.WIFI_MIN_PREWARM_BYTES },
            clockMs = { now },
            delayFn = { ms ->
                now += ms
                delays.add(ms)
            },
        )

        preloader.scheduleNext("cur", listOf(track("t1")))?.join()

        assertTrue(warmYieldChecked)
        assertEquals(
            listOf(
                MupaStreamPreloader.START_DELAY_MS,
                MupaStreamPreloader.YIELD_POLL_MS,
                MupaStreamPreloader.YIELD_POLL_MS,
            ),
            delays,
        )
    }

    @Test
    fun `metered cellular caps preload strictly to 1 track at 160 KB`() = runBlocking {
        val warmed = mutableListOf<Pair<String, Long>>()

        val preloader = MupaStreamPreloader(
            scope = this,
            isNetworkOnline = { true },
            isMetered = { true },
            isDataSaverActive = { false },
            isPowerRestricted = { false },
            isPlayerStableAndIdle = { true },
            resolveStreamUrl = { t, _ ->
                ResolvedStream(url = "https://cdn.example.com/${t.id}.m4a", mimeType = "audio/mp4")
            },
            warmStreamHead = { key, _, maxBytes, _ ->
                warmed.add(key to maxBytes)
                maxBytes
            },
            wifiMaxTracks = { 3 },
            wifiMaxBytes = { MupaStreamPreloader.WIFI_MAX_PREWARM_BYTES },
            delayFn = { _ -> },
        )

        preloader.scheduleNext("cur", listOf(track("t1"), track("t2"), track("t3")))?.join()

        assertEquals(1, warmed.size)
        assertEquals("mupa_stream_v3_m4a_t1", warmed[0].first)
        assertEquals(MupaStreamPreloader.CELLULAR_PREWARM_BYTES, warmed[0].second)
    }

    @Test
    fun `wifi preloads up to configured 3 tracks and skips local or duplicate tracks`() = runBlocking {
        val warmed = mutableListOf<Pair<String, Long>>()

        val preloader = MupaStreamPreloader(
            scope = this,
            isNetworkOnline = { true },
            isMetered = { false },
            isDataSaverActive = { false },
            isPowerRestricted = { false },
            isPlayerStableAndIdle = { true },
            resolveStreamUrl = { t, _ ->
                ResolvedStream(url = "https://cdn.example.com/${t.id}.opus", mimeType = "audio/opus")
            },
            warmStreamHead = { key, _, maxBytes, _ ->
                warmed.add(key to maxBytes)
                maxBytes
            },
            wifiMaxTracks = { 3 },
            wifiMaxBytes = { MupaStreamPreloader.WIFI_MAX_PREWARM_BYTES },
            delayFn = { _ -> },
        )

        val queue = listOf(
            track("cur"),
            track("local1", AudioSourceType.LOCAL),
            track("t1"),
            track("t1"), // duplicate
            track("t2"),
            track("t3"),
            track("t4"), // beyond cap of 3
        )
        preloader.scheduleNext("cur", queue)?.join()

        assertEquals(
            listOf(
                "mupa_stream_v3_opus_t1" to MupaStreamPreloader.WIFI_MAX_PREWARM_BYTES,
                "mupa_stream_v3_opus_t2" to MupaStreamPreloader.WIFI_MAX_PREWARM_BYTES,
                "mupa_stream_v3_opus_t3" to MupaStreamPreloader.WIFI_MAX_PREWARM_BYTES,
            ),
            warmed,
        )
    }

    @Test
    fun `hard gates block preloading when offline, Data Saver, or power restricted`() = runBlocking {
        data class GateCase(val online: Boolean, val dataSaver: Boolean, val powerRestricted: Boolean)

        val cases = listOf(
            GateCase(online = false, dataSaver = false, powerRestricted = false),
            GateCase(online = true, dataSaver = true, powerRestricted = false),
            GateCase(online = true, dataSaver = false, powerRestricted = true),
        )

        for (c in cases) {
            var resolveCalls = 0
            var warmCalls = 0
            val preloader = MupaStreamPreloader(
                scope = this,
                isNetworkOnline = { c.online },
                isMetered = { false },
                isDataSaverActive = { c.dataSaver },
                isPowerRestricted = { c.powerRestricted },
                isPlayerStableAndIdle = { true },
                resolveStreamUrl = { t, _ ->
                    resolveCalls += 1
                    ResolvedStream(url = "https://cdn.example.com/${t.id}.m4a")
                },
                warmStreamHead = { _, _, maxBytes, _ ->
                    warmCalls += 1
                    maxBytes
                },
                delayFn = { _ -> },
            )

            preloader.scheduleNext("cur", listOf(track("t1"), track("t2")))?.join()
            assertEquals("Resolve must be blocked for $c", 0, resolveCalls)
            assertEquals("Warm must be blocked for $c", 0, warmCalls)
        }
    }

    @Test
    fun `rapid skip cancels prior preload job before it resolves stale track`() = runBlocking {
        val firstDelayEntered = CompletableDeferred<Unit>()
        val releaseFirstDelay = CompletableDeferred<Unit>()
        var delayInvocation = 0
        val resolvedIds = mutableListOf<String>()

        val preloader = MupaStreamPreloader(
            scope = this,
            isNetworkOnline = { true },
            isMetered = { false },
            isDataSaverActive = { false },
            isPowerRestricted = { false },
            isPlayerStableAndIdle = { true },
            resolveStreamUrl = { t, _ ->
                resolvedIds.add(t.id)
                ResolvedStream(url = "https://cdn.example.com/${t.id}.m4a")
            },
            warmStreamHead = { _, _, maxBytes, _ -> maxBytes },
            delayFn = { _ ->
                delayInvocation += 1
                if (delayInvocation == 1) {
                    firstDelayEntered.complete(Unit)
                    releaseFirstDelay.await()
                }
            },
        )

        val firstJob = preloader.scheduleNext("trackA", listOf(track("trackB")))!!
        firstDelayEntered.await()

        // User skips rapidly to trackB -> next is trackC
        val secondJob = preloader.scheduleNext("trackB", listOf(track("trackC")))!!
        secondJob.join()
        firstJob.join()

        assertTrue("First preload job must be cancelled on rapid skip", firstJob.isCancelled)
        assertEquals(listOf("trackC"), resolvedIds)
    }

    @Test
    fun `MupaAudioCache warmWithDataSourceLoop yields cooperatively between chunks and caps at maxBytes`() = runBlocking {
        val totalPayload = ByteArray(100_000) { (it % 127).toByte() }
        var yieldToggle = 0
        val delays = mutableListOf<Long>()

        val fakeFactory = DataSource.Factory {
            object : DataSource {
                private var pos = 0
                private var end = 0
                private var uri: Uri? = null
                override fun addTransferListener(transferListener: TransferListener) = Unit
                override fun open(dataSpec: DataSpec): Long {
                    uri = dataSpec.uri
                    pos = dataSpec.position.toInt()
                    end = minOf(totalPayload.size, pos + dataSpec.length.toInt())
                    return (end - pos).toLong()
                }
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    if (pos >= end) return C.RESULT_END_OF_INPUT
                    val n = minOf(length, end - pos)
                    System.arraycopy(totalPayload, pos, buffer, offset, n)
                    pos += n
                    return n
                }
                override fun getUri(): Uri? = uri
                override fun close() = Unit
            }
        }

        val warmedBytes = MupaAudioCache.warmWithDataSourceLoop(
            cacheKey = "mupa_stream_v3_m4a_test",
            uri = TestUri.parse("https://rr1---sn-test.googlevideo.com/videoplayback?clen=100000"),
            dataSourceFactory = fakeFactory,
            maxBytes = 70_000L,
            shouldYield = {
                yieldToggle += 1
                // Yield once before opening, and once mid-stream between chunk reads
                yieldToggle == 1 || yieldToggle == 4
            },
            delayFn = { ms -> delays.add(ms) },
            yieldDelayMs = 500L,
        )

        assertEquals(70_000L, warmedBytes)
        assertEquals(listOf(500L, 500L), delays)
    }
}
