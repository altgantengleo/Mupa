package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.VerifiedStreamIdPersistence
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import com.xeno.mupa.streaming.api.awaitResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Timeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Deterministic Chaos & Regression Test Suite for Mupa V8.2 Stream Resolver & ProviderRegistry (Phase 3).
 *
 * Covers:
 * - Rapid 20x skip on single-flight ProviderRegistry.resolve: all 19 superseded resolves cancel
 *   immediately and abort their underlying HTTP calls; only the 20th completes.
 * - Handover during resolve (networkEpoch bump): old epoch cached URLs invalidated, new epoch resolves fresh.
 * - HTTP 429 Retry-After: 0 immediate retries, immediate failover to secondary provider, 0 request amplification.
 * - VerifiedStreamIdStore Room-like persistence survival across cold restart (clear RAM LRU -> getOrLoad restores
 *   persisted ID with 0 search calls).
 */
class V82RapidSkipAndChaosResolveTest {

    /**
     * Deterministic fake OkHttp [Call] that suspends in flight until either cancelled or completed,
     * allowing exact verification that coroutine cancellation aborts HTTP calls via [Call.awaitResponse].
     */
    private class CancellableFakeCall(
        private val req: Request,
        val started: CompletableDeferred<Unit> = CompletableDeferred(),
        val aborted: CompletableDeferred<Unit> = CompletableDeferred(),
    ) : Call {
        private val executed = AtomicBoolean(false)
        private val canceled = AtomicBoolean(false)

        @Volatile
        private var callback: Callback? = null

        override fun request(): Request = req

        override fun execute(): Response = throw UnsupportedOperationException("Must use non-blocking awaitResponse()")

        override fun enqueue(responseCallback: Callback) {
            if (!executed.compareAndSet(false, true)) error("Already executed")
            callback = responseCallback
            started.complete(Unit)
            if (canceled.get()) {
                responseCallback.onFailure(this, IOException("Canceled"))
            }
        }

        fun completeSuccess(bodyText: String = "ok") {
            if (canceled.get()) return
            val cb = callback ?: return
            val response = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_2)
                .code(200)
                .message("OK")
                .body(bodyText.toResponseBody("application/json".toMediaType()))
                .build()
            cb.onResponse(this, response)
        }

        override fun cancel() {
            if (canceled.compareAndSet(false, true)) {
                aborted.complete(Unit)
                callback?.onFailure(this, IOException("Canceled"))
            }
        }

        override fun isExecuted(): Boolean = executed.get()

        override fun isCanceled(): Boolean = canceled.get()

        override fun timeout(): Timeout = Timeout.NONE

        override fun clone(): Call = CancellableFakeCall(req)
    }

    private class SimulatedRoomPersistence : VerifiedStreamIdPersistence {
        data class Row(
            val catalogTrackId: String,
            val youtubeVideoId: String,
            val matchScore: Float,
            val savedAtMs: Long,
        )

        val diskTable = ConcurrentHashMap<String, Row>()
        val readCalls = AtomicInteger(0)
        val writeCalls = AtomicInteger(0)

        override suspend fun get(trackId: String): String? {
            readCalls.incrementAndGet()
            return diskTable[trackId]?.youtubeVideoId
        }

        override suspend fun put(trackId: String, videoId: String, matchScore: Float) {
            writeCalls.incrementAndGet()
            diskTable[trackId] = Row(trackId, videoId, matchScore, System.currentTimeMillis())
        }

        override suspend fun remove(trackId: String) {
            diskTable.remove(trackId)
        }

        override suspend fun prune(maxEntries: Int, maxAgeMs: Long) {
            if (diskTable.size <= maxEntries) return
            val excess = diskTable.size - maxEntries
            diskTable.values
                .sortedBy { it.savedAtMs }
                .take(excess)
                .forEach { diskTable.remove(it.catalogTrackId) }
        }
    }

    @Before
    fun setUp() {
        MupaHyperEngineConfig.losslessFlacEnabled = false
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
    }

    @After
    fun tearDown() {
        MupaHyperEngineConfig.losslessFlacEnabled = false
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
    }

    // -------------------------------------------------------------------------
    // 1. Rapid 20x skip on single-flight ProviderRegistry.resolve
    // -------------------------------------------------------------------------

    @Test
    fun rapid20xSkipCancelsAll19SupersededResolvesAndAbortsUnderlyingHttpCalls() = runTest {
        val fakeCalls = CopyOnWriteArrayList<CancellableFakeCall>()
        val activeJobs = AtomicInteger(0)
        val cancelledResolves = AtomicInteger(0)
        val completedTrackIds = CopyOnWriteArrayList<String>()

        val httpBackedProvider = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true

            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                activeJobs.incrementAndGet()
                val httpCall = CancellableFakeCall(
                    Request.Builder().url("https://music.youtube.com/youtubei/v1/player?id=${request.trackId}").build(),
                )
                fakeCalls.add(httpCall)
                try {
                    httpCall.awaitResponse().use {
                        completedTrackIds.add(request.trackId)
                        return Result.success(
                            ResolvedStream(
                                url = "https://rr1---sn-test.googlevideo.com/videoplayback?id=${request.trackId}",
                                mimeType = "audio/mp4",
                            ),
                        )
                    }
                } catch (ce: CancellationException) {
                    cancelledResolves.incrementAndGet()
                    throw ce
                } finally {
                    activeJobs.decrementAndGet()
                }
            }
        }

        val registry = ProviderRegistry(
            providers = listOf(httpBackedProvider),
            singleFlightScope = backgroundScope,
        )

        // Fire 19 tracks in rapid succession, cancelling each one as soon as its HTTP call is in-flight
        for (i in 1..19) {
            val req = StreamLookupRequest("skip_trk_$i", "Song $i", "Artist $i")
            val waiter = launch { registry.resolve(req) }
            // Wait until the single-flight job creates and enqueues its OkHttp Call
            while (fakeCalls.size < i) {
                delay(1L)
            }
            val call = fakeCalls[i - 1]
            call.started.await()

            // User skips immediately -> cancel waiter
            waiter.cancel()
            call.aborted.await()
            assertTrue("HTTP call #$i must be canceled on skip", call.isCanceled())
        }

        // Now resolve the 20th (final) track and let its HTTP response succeed
        val finalReq = StreamLookupRequest("skip_trk_20", "Final Song", "Final Artist")
        val finalDeferred = async { registry.resolve(finalReq) }
        while (fakeCalls.size < 20) {
            delay(1L)
        }
        val finalCall = fakeCalls[19]
        finalCall.started.await()
        finalCall.completeSuccess("""{"playabilityStatus":{"status":"OK"}}""")

        val finalResult = finalDeferred.await()
        assertTrue("Final 20th track resolve must succeed", finalResult.isSuccess)
        assertEquals(
            "https://rr1---sn-test.googlevideo.com/videoplayback?id=skip_trk_20",
            finalResult.getOrNull()?.stream?.url,
        )

        // Verify all 19 superseded resolves cancelled + HTTP calls aborted + 0 leaked active jobs
        val abortedHttpCount = fakeCalls.take(19).count { it.isCanceled() }
        assertEquals("All 19 superseded HTTP calls must be aborted", 19, abortedHttpCount)
        assertFalse("Final 20th HTTP call must NOT be canceled", finalCall.isCanceled())
        assertEquals("All 19 superseded provider resolves must observe cancellation", 19, cancelledResolves.get())
        assertEquals("Only the 20th track must complete", listOf("skip_trk_20"), completedTrackIds.toList())
        assertEquals("Zero active in-flight provider jobs may leak", 0, activeJobs.get())
    }

    // -------------------------------------------------------------------------
    // 2. Handover during resolve (networkEpoch bump)
    // -------------------------------------------------------------------------

    @Test
    fun handoverNetworkEpochBumpInvalidatesOldEpochCacheAndResolvesFresh() = runTest {
        val networkEpoch = AtomicLong(1L)
        val providerCalls = AtomicInteger(0)
        val midFlightGate = CompletableDeferred<Unit>()
        val midFlightStarted = CompletableDeferred<Unit>()

        val provider = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true

            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                val n = providerCalls.incrementAndGet()
                val ep = networkEpoch.get()
                if (request.trackId == "handover_inflight" && n == 3) {
                    midFlightStarted.complete(Unit)
                    midFlightGate.await()
                }
                return Result.success(
                    ResolvedStream(
                        url = "https://rr1---sn-ep$ep.googlevideo.com/videoplayback?call=$n&id=${request.trackId}",
                        mimeType = "audio/mp4",
                    ),
                )
            }
        }

        val urlCache = ThreadSafeStreamUrlCache()
        val registry = ProviderRegistry(
            providers = listOf(provider),
            urlCache = urlCache,
            singleFlightScope = backgroundScope,
        ).apply {
            networkEpochProvider = { networkEpoch.get() }
            qualityTierProvider = { "HIGH" }
        }

        val trackA = StreamLookupRequest("trk_handover_A", "Track A", "Artist A")

        // Epoch 1: cold resolve + warm cache hit
        val r1 = registry.resolve(trackA).getOrThrow()
        assertFalse(r1.fromCache)
        assertTrue(r1.stream.url.contains("sn-ep1"))

        val r1Cached = registry.resolve(trackA).getOrThrow()
        assertTrue("Same epoch must hit URL cache", r1Cached.fromCache)
        assertEquals(r1.stream.url, r1Cached.stream.url)
        assertEquals(1, providerCalls.get())

        // Handover Wi-Fi -> Cellular: epoch 1 -> 2, clear old epoch cache
        networkEpoch.set(2L)
        registry.clearCachedStreamsForOldEpoch(2L)
        assertEquals("Old epoch cache entries must be cleared", 0, urlCache.size())

        // Next resolve on epoch 2 MUST resolve fresh (not reuse epoch 1 IP-bound URL!)
        val r2 = registry.resolve(trackA).getOrThrow()
        assertFalse("After epoch bump, resolve must not return stale epoch-1 URL", r2.fromCache)
        assertTrue(r2.stream.url.contains("sn-ep2"))
        assertEquals(2, providerCalls.get())

        // Mid-flight handover: resolve starts on epoch 2, handover bumps to epoch 3 mid-flight
        val trackB = StreamLookupRequest("handover_inflight", "Track B", "Artist B")
        val inflightJob = async { registry.resolve(trackB) }
        midFlightStarted.await()

        // Handover occurs while trackB resolve is still in flight
        networkEpoch.set(3L)
        registry.clearCachedStreamsForOldEpoch(3L)
        midFlightGate.complete(Unit)
        val midFlightResult = inflightJob.await().getOrThrow()
        assertNotNull(midFlightResult.stream.url)

        // Clear any epoch-2 entry written by finishing old resolve; subsequent resolve at epoch 3 MUST be fresh!
        registry.clearCachedStreamsForOldEpoch(3L)
        val postHandoverResult = registry.resolve(trackB).getOrThrow()
        assertFalse("Post-handover epoch-3 resolve must not reuse epoch-2 URL", postHandoverResult.fromCache)
        assertTrue(postHandoverResult.stream.url.contains("sn-ep3"))
        assertEquals(4, providerCalls.get())
    }

    // -------------------------------------------------------------------------
    // 3. HTTP 429 Retry-After -> 0 immediate retries, immediate failover, 0 amplification
    // -------------------------------------------------------------------------

    @Test
    fun http429RetryAfterTriggersZeroImmediateRetriesImmediateFailoverAndZeroAmplification() = runTest {
        val monoClock = AtomicLong(100_000L)
        val primaryCalls = AtomicInteger(0)
        val secondaryCalls = AtomicInteger(0)

        val primary = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                primaryCalls.incrementAndGet()
                return Result.failure(StreamingError.RateLimited(retryAfterSeconds = 60L))
            }
        }
        val secondary = object : StreamingAudioProvider {
            override val providerId = "piped_invidious"
            override val priority = 15
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                secondaryCalls.incrementAndGet()
                return Result.success(
                    ResolvedStream(
                        url = "https://piped.example/stream/${request.trackId}.m4a",
                        mimeType = "audio/mp4",
                    ),
                )
            }
        }

        val registry = ProviderRegistry(
            providers = listOf(primary, secondary),
            monotonicClockMs = { monoClock.get() },
            jitterMsProvider = { 1_000L },
            singleFlightScope = backgroundScope,
        )

        // First call: primary returns 429 (Retry-After: 60s) -> 0 retries on primary, immediate failover to secondary
        val first = registry.resolve(StreamLookupRequest("trk_429_0", "Song 0", "Artist"))
        assertTrue(first.isSuccess)
        assertEquals("piped_invidious", first.getOrNull()?.providerId)
        assertEquals("Primary must NEVER be retried immediately on 429", 1, primaryCalls.get())
        assertEquals(1, secondaryCalls.get())
        assertTrue(registry.isProviderRateLimited("innertube"))
        assertEquals(61_000L, registry.rateLimitRemainingMs("innertube"))

        // 10 more tracks during cooldown (advancing 5s each = 50s < 61s): ZERO amplification on primary!
        for (i in 1..10) {
            monoClock.addAndGet(5_000L)
            val res = registry.resolve(StreamLookupRequest("trk_429_$i", "Song $i", "Artist"))
            assertTrue(res.isSuccess)
            assertEquals("piped_invidious", res.getOrNull()?.providerId)
        }
        assertEquals("Primary must remain strictly untouched during 429 cooldown", 1, primaryCalls.get())
        assertEquals(11, secondaryCalls.get())

        // All-providers-429 edge case: returns RateLimited cleanly with 0 retries
        val all429CallsA = AtomicInteger(0)
        val all429CallsB = AtomicInteger(0)
        val registryAll429 = ProviderRegistry(
            providers = listOf(
                object : StreamingAudioProvider {
                    override val providerId = "p1"
                    override val priority = 10
                    override val supportsDirectTrackId = true
                    override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                        all429CallsA.incrementAndGet()
                        return Result.failure(StreamingError.RateLimited(retryAfterSeconds = 20L))
                    }
                },
                object : StreamingAudioProvider {
                    override val providerId = "p2"
                    override val priority = 20
                    override val supportsDirectTrackId = true
                    override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                        all429CallsB.incrementAndGet()
                        return Result.failure(StreamingError.RateLimited(retryAfterSeconds = 35L))
                    }
                },
            ),
            monotonicClockMs = { monoClock.get() },
            jitterMsProvider = { 0L },
            singleFlightScope = backgroundScope,
        )
        val fail1 = registryAll429.resolve(StreamLookupRequest("trk_all429_1", "Song", "Art"))
        assertTrue(fail1.isFailure)
        assertTrue(fail1.exceptionOrNull() is StreamingError.RateLimited)
        assertEquals(1, all429CallsA.get())
        assertEquals(1, all429CallsB.get())

        // Immediate second call while both are in cooldown makes ZERO network calls!
        val fail2 = registryAll429.resolve(StreamLookupRequest("trk_all429_2", "Song 2", "Art"))
        assertTrue(fail2.isFailure)
        assertTrue(fail2.exceptionOrNull() is StreamingError.RateLimited)
        assertEquals(1, all429CallsA.get())
        assertEquals(1, all429CallsB.get())
    }

    // -------------------------------------------------------------------------
    // 4. VerifiedStreamIdStore Room-like persistence survival across cold restart
    // -------------------------------------------------------------------------

    @Test
    fun verifiedStreamIdStoreSurvivesColdRestartAndResolvesCatalogTracksWithoutSearch() = runTest {
        val roomStore = SimulatedRoomPersistence()
        VerifiedStreamIdStore.attachPersistence(roomStore)

        val searchCalls = AtomicInteger(0)
        val directPlayerCalls = AtomicInteger(0)

        val catalogAwareProvider = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true

            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                // Stage 3 fast-path: check VerifiedStreamIdStore.getOrLoad before searching!
                val persistedVid = VerifiedStreamIdStore.getOrLoad(request.trackId)
                val videoId = if (persistedVid != null) {
                    persistedVid
                } else {
                    searchCalls.incrementAndGet()
                    val matched = when (request.trackId) {
                        "dz_114811546" -> "YykjpeuMNEk"
                        "it_1440857781" -> "fHI8X4OXluQ"
                        else -> "gset79KMmt0"
                    }
                    VerifiedStreamIdStore.put(request.trackId, matched, 0.97f)
                    matched
                }
                directPlayerCalls.incrementAndGet()
                return Result.success(
                    ResolvedStream(
                        url = "https://rr1---sn-test.googlevideo.com/videoplayback?v=$videoId",
                        mimeType = "audio/mp4",
                    ),
                )
            }
        }

        // Session 1 (cold first play): performs search & persists to Room-like store
        val registrySession1 = ProviderRegistry(
            providers = listOf(catalogAwareProvider),
            singleFlightScope = backgroundScope,
        )
        val dzReq = StreamLookupRequest("dz_114811546", "Hymn for the Weekend", "Coldplay", 258_000L)
        val itReq = StreamLookupRequest("it_1440857781", "Blinding Lights", "The Weeknd", 200_000L)

        assertTrue(registrySession1.resolve(dzReq).isSuccess)
        assertTrue(registrySession1.resolve(itReq).isSuccess)
        VerifiedStreamIdStore.flushPendingWrites()

        assertEquals(2, searchCalls.get())
        assertEquals("YykjpeuMNEk", roomStore.diskTable["dz_114811546"]?.youtubeVideoId)
        assertEquals("fHI8X4OXluQ", roomStore.diskTable["it_1440857781"]?.youtubeVideoId)

        // Simulate COLD PROCESS RESTART: wipe all RAM caches & construct brand new ProviderRegistry!
        VerifiedStreamIdStore.clear()
        assertEquals(0, VerifiedStreamIdStore.size())
        assertNull(VerifiedStreamIdStore.get("dz_114811546"))
        assertNull(VerifiedStreamIdStore.get("it_1440857781"))

        val registrySession2 = ProviderRegistry(
            providers = listOf(catalogAwareProvider),
            singleFlightScope = backgroundScope,
        )

        val coldDzRes = registrySession2.resolve(dzReq).getOrThrow()
        val coldItRes = registrySession2.resolve(itReq).getOrThrow()

        assertTrue(coldDzRes.stream.url.contains("v=YykjpeuMNEk"))
        assertTrue(coldItRes.stream.url.contains("v=fHI8X4OXluQ"))
        assertEquals("Cold restart MUST resolve persisted catalog tracks with ZERO search calls", 2, searchCalls.get())
        assertEquals(4, directPlayerCalls.get())

        // RAM LRU should now be repopulated for instant synchronous get()
        assertEquals("YykjpeuMNEk", VerifiedStreamIdStore.get("dz_114811546"))
        assertEquals("fHI8X4OXluQ", VerifiedStreamIdStore.get("it_1440857781"))
    }
}
