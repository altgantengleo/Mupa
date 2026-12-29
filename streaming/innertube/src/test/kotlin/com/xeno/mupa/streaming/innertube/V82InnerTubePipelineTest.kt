package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class V82InnerTubePipelineTest {

    @Before
    fun setUp() {
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
        MupaStreamingDiagnostics.onNetBenchEvent = null
    }

    @After
    fun tearDown() {
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
        MupaStreamingDiagnostics.onNetBenchEvent = null
    }

    @Test
    fun raceTwoWithGracePrimaryWinsImmediatelyAndCancelsSecondary() = runTest {
        val secondaryCancelled = AtomicBoolean(false)
        val outcome = InnerTubeProvider.raceTwoWithGrace(
            graceMs = 550L,
            budgetMs = 4_000L,
            primary = {
                delay(100L)
                Result.success("visionos")
            },
            secondary = {
                try {
                    delay(2_000L)
                    Result.success("ipados")
                } catch (ce: CancellationException) {
                    secondaryCancelled.set(true)
                    throw ce
                }
            },
        )
        assertEquals("visionos", outcome.winner)
        assertEquals(100L, currentTime)
        assertTrue("Loser secondary must be cancelled immediately", secondaryCancelled.get())
    }

    @Test
    fun raceTwoWithGracePrefersPrimaryWhenPrimaryFinishesWithin550msGrace() = runTest {
        val outcome = InnerTubeProvider.raceTwoWithGrace(
            graceMs = 550L,
            budgetMs = 4_000L,
            primary = {
                delay(400L)
                Result.success("visionos")
            },
            secondary = {
                delay(100L)
                Result.success("ipados")
            },
        )
        assertEquals("visionos", outcome.winner)
        assertEquals(400L, currentTime)
    }

    @Test
    fun raceTwoWithGraceSelectsSecondaryAfter550msGraceAndCancelsSlowPrimary() = runTest {
        val primaryCancelled = AtomicBoolean(false)
        val outcome = InnerTubeProvider.raceTwoWithGrace(
            graceMs = 550L,
            budgetMs = 4_000L,
            primary = {
                try {
                    delay(2_000L)
                    Result.success("visionos")
                } catch (ce: CancellationException) {
                    primaryCancelled.set(true)
                    throw ce
                }
            },
            secondary = {
                delay(100L)
                Result.success("ipados")
            },
        )
        assertEquals("ipados", outcome.winner)
        assertEquals(650L, currentTime)
        assertTrue("Slow primary must be cancelled after 550ms grace", primaryCancelled.get())
    }

    @Test
    fun raceTwoWithGraceAbortsImmediatelyOnRateLimited() = runTest {
        val secondaryCancelled = AtomicBoolean(false)
        val outcome = InnerTubeProvider.raceTwoWithGrace<String>(
            graceMs = 550L,
            budgetMs = 4_000L,
            primary = {
                delay(50L)
                Result.failure(StreamingError.RateLimited(retryAfterSeconds = 60L))
            },
            secondary = {
                try {
                    delay(2_000L)
                    Result.success("ipados")
                } catch (ce: CancellationException) {
                    secondaryCancelled.set(true)
                    throw ce
                }
            },
        )
        assertEquals(null, outcome.winner)
        assertTrue(outcome.errors.firstOrNull() is StreamingError.RateLimited)
        assertEquals(50L, currentTime)
        assertTrue(secondaryCancelled.get())
    }

    @Test
    fun provenProfileSkips1KbProbeWithinSameNetworkEpochAndReprobesOnEpochAdvance() = runTest {
        val probeCount = AtomicInteger(0)
        val playerCount = AtomicInteger(0)
        val searchCount = AtomicInteger(0)
        val benchEvents = CopyOnWriteArrayList<Pair<String, String>>()
        MupaStreamingDiagnostics.onNetBenchEvent = { ev, kv -> benchEvents.add(ev to kv) }

        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val req = chain.request()
                    val url = req.url.toString()
                    when {
                        url.contains("/visitor_id") -> jsonResp(req, 200, """{"responseContext":{"visitorData":"vis123"}}""")
                        url.contains("/search") -> {
                            searchCount.incrementAndGet()
                            jsonResp(req, 200, """{}""")
                        }
                        url.contains("/player") -> {
                            playerCount.incrementAndGet()
                            jsonResp(
                                req,
                                200,
                                """
                                {
                                  "playabilityStatus": { "status": "OK" },
                                  "videoDetails": { "title": "Yellow", "author": "Coldplay", "lengthSeconds": "266" },
                                  "streamingData": {
                                    "expiresInSeconds": "18000",
                                    "adaptiveFormats": [
                                      { "itag": 140, "url": "https://cdn.example.test/audio.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 130000 }
                                    ]
                                  }
                                }
                                """.trimIndent(),
                            )
                        }
                        url.contains("cdn.example.test/audio.m4a") -> {
                            probeCount.incrementAndGet()
                            Response.Builder()
                                .request(req)
                                .protocol(Protocol.HTTP_1_1)
                                .code(206)
                                .message("Partial Content")
                                .body("ok".toResponseBody("audio/mp4".toMediaType()))
                                .build()
                        }
                        else -> jsonResp(req, 404, """{}""")
                    }
                },
            )
            .build()

        val epoch = AtomicLong(1L)
        val provider = InnerTubeProvider(httpClient = fakeClient).apply {
            networkEpochProvider = { epoch.get() }
        }
        val req = StreamLookupRequest(
            trackId = "yKNxeF4KMsY",
            title = "Yellow",
            artistName = "Coldplay",
            durationMs = 266_000L,
        )

        val first = provider.resolveAudio(req)
        assertTrue(first.isSuccess)
        assertEquals(0, searchCount.get())
        val probesAfterFirst = probeCount.get()
        assertTrue("First resolve must verify 1KB probe at least once", probesAfterFirst >= 1)

        // Second resolve in SAME epoch: preferred profile already proven -> 0 additional 1KB probes!
        val second = provider.resolveAudio(req)
        assertTrue(second.isSuccess)
        assertEquals(0, searchCount.get())
        assertEquals(probesAfterFirst, probeCount.get())

        // Advance network epoch -> must re-probe once on new network!
        epoch.set(2L)
        val third = provider.resolveAudio(req)
        assertTrue(third.isSuccess)
        assertEquals(probesAfterFirst + 1, probeCount.get())
        assertTrue(benchEvents.any { it.first == "RESOLVE_MATCH" && it.second.contains("matchResult=direct_hit") })
    }

    @Test
    fun staleVerifiedMappingIsInvalidatedWhenVideoDetailsMismatchAndFallsBackToSearch() = runTest {
        val searchQueries = CopyOnWriteArrayList<String>()

        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val req = chain.request()
                    val url = req.url.toString()
                    val bodyStr = req.body?.let {
                        val buf = okio.Buffer()
                        it.writeTo(buf)
                        buf.readUtf8()
                    }.orEmpty()
                    when {
                        url.contains("/visitor_id") -> jsonResp(req, 200, """{"responseContext":{"visitorData":"vis123"}}""")
                        url.contains("/search") -> {
                            searchQueries.add(bodyStr)
                            jsonResp(
                                req,
                                200,
                                """
                                {
                                  "contents": {
                                    "tabbedSearchResultsRenderer": {
                                      "tabs": [{
                                        "tabRenderer": {
                                          "content": {
                                            "sectionListRenderer": {
                                              "contents": [{
                                                "musicShelfRenderer": {
                                                  "contents": [{
                                                    "musicResponsiveListItemRenderer": {
                                                      "playlistItemData": { "videoId": "H3Kzh6RrnMc" },
                                                      "flexColumns": [
                                                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Hymn for the Weekend" }] } } },
                                                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Coldplay" }, { "text": " • " }, { "text": "4:19" }] } } }
                                                      ]
                                                    }
                                                  }]
                                                }
                                              }]
                                            }
                                          }
                                        }
                                      }]
                                    }
                                  }
                                }
                                """.trimIndent(),
                            )
                        }
                        url.contains("/player") && bodyStr.contains("BAD00000001") -> {
                            jsonResp(
                                req,
                                200,
                                """
                                {
                                  "playabilityStatus": { "status": "OK" },
                                  "videoDetails": { "title": "Totally Different Song (Karaoke)", "author": "Random Channel", "lengthSeconds": "190" },
                                  "streamingData": {
                                    "expiresInSeconds": "18000",
                                    "adaptiveFormats": [
                                      { "itag": 140, "url": "https://cdn.example.test/bad.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 130000 }
                                    ]
                                  }
                                }
                                """.trimIndent(),
                            )
                        }
                        url.contains("/player") && bodyStr.contains("H3Kzh6RrnMc") -> {
                            jsonResp(
                                req,
                                200,
                                """
                                {
                                  "playabilityStatus": { "status": "OK" },
                                  "videoDetails": { "title": "Hymn for the Weekend", "author": "Coldplay - Topic", "lengthSeconds": "259" },
                                  "streamingData": {
                                    "expiresInSeconds": "18000",
                                    "adaptiveFormats": [
                                      { "itag": 140, "url": "https://cdn.example.test/good.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 130000 }
                                    ]
                                  }
                                }
                                """.trimIndent(),
                            )
                        }
                        url.contains("cdn.example.test/good.m4a") -> {
                            Response.Builder()
                                .request(req)
                                .protocol(Protocol.HTTP_1_1)
                                .code(206)
                                .message("Partial Content")
                                .body("ok".toResponseBody("audio/mp4".toMediaType()))
                                .build()
                        }
                        else -> jsonResp(req, 404, """{}""")
                    }
                },
            )
            .build()

        VerifiedStreamIdStore.put("dz_114811546", "BAD00000001", 0.9f)
        val provider = InnerTubeProvider(httpClient = fakeClient)
        val req = StreamLookupRequest(
            trackId = "dz_114811546",
            title = "Hymn for the Weekend",
            artistName = "Coldplay",
            durationMs = 258_000L,
        )

        val resolved = provider.resolveAudio(req)
        assertTrue(resolved.isSuccess)
        assertEquals("https://cdn.example.test/good.m4a", resolved.getOrNull()?.url)
        // Stale mapping must be replaced by verified match H3Kzh6RrnMc
        assertEquals("H3Kzh6RrnMc", VerifiedStreamIdStore.get("dz_114811546"))
        // Only 1 fast search needed; never redundant "official audio" or "audio" queries
        assertEquals(1, searchQueries.size)
        assertFalse(searchQueries.any { it.contains("official audio", ignoreCase = true) })
    }

    @Test
    fun newPipeCallTrackerCancelsActiveOkHttpCallsImmediately() {
        val tracker = NewPipeCallTracker()
        val client = OkHttpClient()
        val call = client.newCall(Request.Builder().url("https://example.invalid/test").build())
        tracker.register(call)
        assertFalse(call.isCanceled())

        tracker.cancelAll()
        assertTrue(tracker.isCancelled)
        assertTrue(call.isCanceled())

        // Subsequent download attempt with cancelled tracker aborts immediately with IOException
        val downloader = OkHttpNewPipeDownloader(client)
        InnerTubeProvider.activeNewPipeTracker.set(tracker)
        try {
            var threw = false
            try {
                downloader.execute(
                    org.schabi.newpipe.extractor.downloader.Request.Builder()
                        .get("https://example.invalid/test")
                        .build(),
                )
            } catch (_: IOException) {
                threw = true
            }
            assertTrue("Cancelled tracker must abort NewPipe request immediately", threw)
        } finally {
            InnerTubeProvider.activeNewPipeTracker.remove()
        }
    }

    @Test
    fun demotedProfileIsRetriedWithFreshVisitorWhenEveryOtherProfileIsBotChecked() = runTest {
        val visitorFetches = AtomicInteger(0)
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val req = chain.request()
                    val url = req.url.toString()
                    val bodyStr = req.body?.let { body ->
                        okio.Buffer().also { body.writeTo(it) }.readUtf8()
                    }.orEmpty()
                    when {
                        url.contains("/visitor_id") -> {
                            if (bodyStr.contains("VISIONOS")) visitorFetches.incrementAndGet()
                            jsonResp(req, 200, """{"responseContext":{"visitorData":"vis123"}}""")
                        }
                        url.contains("/player") && bodyStr.contains("VISIONOS") -> jsonResp(
                            req,
                            200,
                            """
                            {
                              "playabilityStatus": { "status": "OK" },
                              "videoDetails": { "title": "Yellow", "author": "Coldplay", "lengthSeconds": "266" },
                              "streamingData": {
                                "expiresInSeconds": "18000",
                                "adaptiveFormats": [
                                  { "itag": 140, "url": "https://cdn.example.test/audio.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 130000 }
                                ]
                              }
                            }
                            """.trimIndent(),
                        )
                        url.contains("/player") -> jsonResp(
                            req,
                            200,
                            """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}""",
                        )
                        url.contains("cdn.example.test/audio.m4a") -> jsonResp(req, 206, "ok")
                        else -> jsonResp(req, 404, """{}""")
                    }
                },
            )
            .build()
        val provider = InnerTubeProvider(httpClient = fakeClient)
        val req = StreamLookupRequest(
            trackId = "yKNxeF4KMsY",
            title = "Yellow",
            artistName = "Coldplay",
            durationMs = 266_000L,
        )

        assertTrue(provider.resolveAudio(req).isSuccess)
        val visitorsBefore = visitorFetches.get()

        // HTTP 403 di tengah lagu: VISIONOS diturunkan, sedangkan seluruh profil lain terkena BotCheck.
        provider.clearPreferredProfile()
        val recovered = provider.resolveAudio(req)

        assertEquals("https://cdn.example.test/audio.m4a", recovered.getOrNull()?.url)
        assertTrue("Fallback harus memakai visitorId baru", visitorFetches.get() > visitorsBefore)
    }

    @Test
    fun `search failing without a connection is a network error, not a missing song`() = runTest {
        val offline = OkHttpClient.Builder()
            .addInterceptor { throw java.net.UnknownHostException("no network") }
            .build()
        val res = InnerTubeProvider(httpClient = offline).resolveAudio(
            StreamLookupRequest(trackId = "dz_999000111", title = "Yellow", artistName = "Coldplay", durationMs = 266_000L),
        )
        assertTrue("Dapat: ${res.exceptionOrNull()}", res.exceptionOrNull() is StreamingError.Network)
    }

    private fun jsonResp(req: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "ERR")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
}
