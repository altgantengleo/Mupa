package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class V82ProviderRegistryTest {

    @After
    fun tearDown() {
        MupaHyperEngineConfig.losslessFlacEnabled = false
        ProviderPrewarmer.resetGuardForTest()
    }

    @Test
    fun zeroDoubleRetryOnNetworkFailureAndImmediateFailover() = runTest {
        val primaryCalls = AtomicInteger(0)
        val secondaryCalls = AtomicInteger(0)

        val primary = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                primaryCalls.incrementAndGet()
                return Result.failure(StreamingError.Network("socket reset"))
            }
        }
        val secondary = object : StreamingAudioProvider {
            override val providerId = "piped_invidious"
            override val priority = 15
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                secondaryCalls.incrementAndGet()
                return Result.success(ResolvedStream(url = "https://piped.example/a.m4a", mimeType = "audio/mp4"))
            }
        }

        val registry = ProviderRegistry(providers = listOf(primary, secondary), singleFlightScope = backgroundScope)
        val res = registry.resolve(StreamLookupRequest("trk_1", "Song", "Artist"))

        assertTrue(res.isSuccess)
        assertEquals("piped_invidious", res.getOrNull()?.providerId)
        assertEquals("Primary must NEVER be retried inside ProviderRegistry", 1, primaryCalls.get())
        assertEquals(1, secondaryCalls.get())
    }

    @Test
    fun rateLimit429HonorsRetryAfterCooldownWithZeroImmediateRetryAndClamping() = runTest {
        val monoNow = AtomicLong(10_000L)
        val primaryCalls = AtomicInteger(0)
        val secondaryCalls = AtomicInteger(0)

        val primary = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                val c = primaryCalls.incrementAndGet()
                return if (c == 1) {
                    Result.failure(StreamingError.RateLimited(retryAfterSeconds = 45L))
                } else {
                    Result.success(ResolvedStream(url = "https://yt.example/recovered.m4a", mimeType = "audio/mp4"))
                }
            }
        }
        val secondary = object : StreamingAudioProvider {
            override val providerId = "jiosaavn"
            override val priority = 20
            override val supportsDirectTrackId = false
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                secondaryCalls.incrementAndGet()
                return Result.success(ResolvedStream(url = "https://saavn.example/s.m4a", mimeType = "audio/mp4"))
            }
        }

        val registry = ProviderRegistry(
            providers = listOf(primary, secondary),
            monotonicClockMs = { monoNow.get() },
            jitterMsProvider = { 500L },
            singleFlightScope = backgroundScope,
        )

        // 1st call: primary returns 429 (45s) -> 0 retries, immediate failover to secondary
        val r1 = registry.resolve(StreamLookupRequest("trk_a", "A", "Art"))
        assertTrue(r1.isSuccess)
        assertEquals("jiosaavn", r1.getOrNull()?.providerId)
        assertEquals(1, primaryCalls.get())
        assertTrue(registry.isProviderRateLimited("innertube"))
        assertEquals(45_500L, registry.rateLimitRemainingMs("innertube"))

        // 2nd call during cooldown (20s later): primary is SKIPPED immediately
        monoNow.addAndGet(20_000L)
        val r2 = registry.resolve(StreamLookupRequest("trk_b", "B", "Art"))
        assertTrue(r2.isSuccess)
        assertEquals("jiosaavn", r2.getOrNull()?.providerId)
        assertEquals(1, primaryCalls.get())
        assertEquals(2, secondaryCalls.get())

        // After cooldown expires (30s more -> total 50s > 45.5s): primary is called again and succeeds
        monoNow.addAndGet(30_000L)
        assertFalse(registry.isProviderRateLimited("innertube"))
        val r3 = registry.resolve(StreamLookupRequest("trk_c", "C", "Art"))
        assertTrue(r3.isSuccess)
        assertEquals("innertube", r3.getOrNull()?.providerId)
        assertEquals(2, primaryCalls.get())
    }

    @Test
    fun singleFlightCancelsUpstreamImmediatelyWhenAllWaitersCancelAndKeepsAliveWhileOneRemains() = runTest {
        val upstreamStarted = CompletableDeferred<Unit>()
        val upstreamCancelled = CompletableDeferred<Unit>()
        val callCount = AtomicInteger(0)

        val slowProvider = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                callCount.incrementAndGet()
                upstreamStarted.complete(Unit)
                try {
                    delay(10_000L)
                    return Result.success(ResolvedStream(url = "https://yt.example/slow.m4a"))
                } catch (ce: CancellationException) {
                    upstreamCancelled.complete(Unit)
                    throw ce
                }
            }
        }

        val registry = ProviderRegistry(providers = listOf(slowProvider), singleFlightScope = backgroundScope)
        val req = StreamLookupRequest("skip_track", "Skip Me", "Artist")

        // Rapid skip: sole waiter cancels -> upstream HTTP job MUST cancel immediately
        val job = launch { registry.resolve(req) }
        upstreamStarted.await()
        job.cancel()
        upstreamCancelled.await()
        assertEquals(1, callCount.get())

        // Two concurrent waiters: waiter 1 cancels, waiter 2 MUST still receive result from single upstream call
        val gate = CompletableDeferred<Unit>()
        val sharedCalls = AtomicInteger(0)
        val sharedStarted = CompletableDeferred<Unit>()
        val sharedCancelled = AtomicBoolean(false)
        val sharedProvider = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                sharedCalls.incrementAndGet()
                sharedStarted.complete(Unit)
                try {
                    gate.await()
                    return Result.success(ResolvedStream(url = "https://yt.example/shared.m4a"))
                } catch (ce: CancellationException) {
                    sharedCancelled.set(true)
                    throw ce
                }
            }
        }
        val registry2 = ProviderRegistry(providers = listOf(sharedProvider), singleFlightScope = backgroundScope)
        val req2 = StreamLookupRequest("shared_track", "Shared", "Artist")

        val w1 = async { registry2.resolve(req2) }
        sharedStarted.await()
        val w2 = async { registry2.resolve(req2) }
        delay(20L)

        // Cancel waiter 1 only
        w1.cancel()
        delay(20L)
        assertFalse("Upstream must NOT cancel while waiter 2 is still waiting", sharedCancelled.get())

        gate.complete(Unit)
        val res2 = w2.await()
        assertTrue(res2.isSuccess)
        assertEquals("https://yt.example/shared.m4a", res2.getOrNull()?.stream?.url)
        assertEquals(1, sharedCalls.get())
    }

    @Test
    fun singleDeadlineBudgetCapsTotalResolveDuration() = runTest {
        val secondaryCalled = AtomicBoolean(false)
        val slowPrimary = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                delay(5_000L)
                return Result.success(ResolvedStream(url = "https://too.late/a.m4a"))
            }
        }
        val secondary = object : StreamingAudioProvider {
            override val providerId = "jiosaavn"
            override val priority = 20
            override val supportsDirectTrackId = false
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                secondaryCalled.set(true)
                return Result.success(ResolvedStream(url = "https://saavn/a.m4a"))
            }
        }

        val registry = ProviderRegistry(providers = listOf(slowPrimary, secondary), singleFlightScope = backgroundScope)
        val res = registry.resolve(
            request = StreamLookupRequest("slow_1", "Slow", "Art"),
            totalBudgetMs = 800L,
        )
        assertTrue(res.isFailure)
        assertFalse("Secondary must not run after single deadline expires", secondaryCalled.get())
    }

    @Test
    fun urlCacheIsolatesQualityTierAndNetworkEpochAndClearsOldEpochOnly() = runTest {
        val calls = AtomicInteger(0)
        val provider = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                val n = calls.incrementAndGet()
                return Result.success(ResolvedStream(url = "https://yt.example/stream_$n.m4a"))
            }
        }

        val epoch = AtomicLong(1L)
        var tier = "HIGH"
        val registry = ProviderRegistry(providers = listOf(provider), singleFlightScope = backgroundScope).apply {
            networkEpochProvider = { epoch.get() }
            qualityTierProvider = { tier }
        }
        val req = StreamLookupRequest("trk_iso", "Iso", "Artist")

        // Epoch 1, HIGH -> miss (#1)
        val r1 = registry.resolve(req).getOrThrow()
        assertFalse(r1.fromCache)
        assertEquals("https://yt.example/stream_1.m4a", r1.stream.url)

        // Epoch 1, HIGH again -> cache hit!
        val r1Hit = registry.resolve(req).getOrThrow()
        assertTrue(r1Hit.fromCache)
        assertEquals("https://yt.example/stream_1.m4a", r1Hit.stream.url)

        // Epoch 1, LOW -> tier isolated, miss (#2)
        tier = "LOW"
        val r2 = registry.resolve(req).getOrThrow()
        assertFalse(r2.fromCache)
        assertEquals("https://yt.example/stream_2.m4a", r2.stream.url)

        // Epoch 2, LOW -> epoch isolated, miss (#3)
        epoch.set(2L)
        val r3 = registry.resolve(req).getOrThrow()
        assertFalse(r3.fromCache)
        assertEquals("https://yt.example/stream_3.m4a", r3.stream.url)

        // Clear old epochs (keep epoch 2) -> epoch 2 still cached, epoch 1 evicted!
        registry.clearCachedStreamsForOldEpoch(2L)
        val r3Hit = registry.resolve(req).getOrThrow()
        assertTrue(r3Hit.fromCache)
        assertEquals("https://yt.example/stream_3.m4a", r3Hit.stream.url)

        epoch.set(1L)
        val r1AfterClear = registry.resolve(req).getOrThrow()
        assertFalse("Old epoch entry must have been evicted", r1AfterClear.fromCache)
        assertEquals(4, calls.get())
    }

    @Test
    fun providerPrewarmerReportsHostCountAndGuardsDoubleFireWithin10Seconds() = runTest {
        ProviderPrewarmer.resetGuardForTest()
        assertEquals(4, ProviderPrewarmer.hostCount)

        val hitCount = AtomicInteger(0)
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    hitCount.incrementAndGet()
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(204)
                        .message("No Content")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                },
            )
            .build()

        val first = ProviderPrewarmer.prewarmIfEligible(mockClient, nowMonoMs = 1_000L)
        assertTrue(first)
        assertEquals(4, hitCount.get())

        // Within 10s -> guarded, 0 extra requests!
        val second = ProviderPrewarmer.prewarmIfEligible(mockClient, nowMonoMs = 6_000L)
        assertFalse(second)
        assertEquals(4, hitCount.get())

        // After 10s -> allowed again
        val third = ProviderPrewarmer.prewarmIfEligible(mockClient, nowMonoMs = 12_000L)
        assertTrue(third)
        assertEquals(8, hitCount.get())
    }

    @Test
    fun repeatedInnerTubeBotCheckDoesNotLockOutInnerTube() = runTest {
        val botChecked = AtomicBoolean(true)
        val primary = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> =
                if (botChecked.get()) {
                    Result.failure(StreamingError.BotCheck())
                } else {
                    Result.success(ResolvedStream(url = "https://yt.example/ok.m4a", mimeType = "audio/mp4"))
                }
        }
        val registry = ProviderRegistry(providers = listOf(primary), singleFlightScope = backgroundScope)
        repeat(6) { assertTrue(registry.resolve(StreamLookupRequest("trk_$it", "Song $it", "Artist")).isFailure) }

        botChecked.set(false)
        val recovered = registry.resolve(StreamLookupRequest("trk_ok", "Song", "Artist"))
        assertEquals("innertube", recovered.getOrNull()?.providerId)
    }

    private fun provider(id: String, order: Int, calls: AtomicInteger = AtomicInteger(0), result: () -> Result<ResolvedStream>) =
        object : StreamingAudioProvider {
            override val providerId = id
            override val priority = order
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                calls.incrementAndGet()
                return result()
            }
        }

    @Test
    fun fallbackMissDoesNotHideThePrimaryProvidersRealError() = runTest {
        val summaries = mutableListOf<String>()
        MupaStreamingDiagnostics.onResolveFailure = { summaries += it }
        try {
            val registry = ProviderRegistry(
                providers = listOf(
                    provider("innertube", 10) { Result.failure(StreamingError.Network("timeout")) },
                    provider("jiosaavn", 20) { Result.failure(StreamingError.Unavailable()) },
                ),
                singleFlightScope = backgroundScope,
            )
            val res = registry.resolve(StreamLookupRequest("trk_1", "Judul Rahasia", "Artist"))
            assertTrue(res.exceptionOrNull() is StreamingError.Network)
            assertEquals(listOf("resolve trk_1 innertube=Network(timeout) | jiosaavn=Unavailable"), summaries)
        } finally {
            MupaStreamingDiagnostics.onResolveFailure = null
        }
    }

    @Test
    fun deviceBeingOfflineDoesNotLockOutInnerTube() = runTest {
        var offline = true
        val calls = AtomicInteger(0)
        val registry = ProviderRegistry(
            providers = listOf(
                provider("innertube", 10, calls) {
                    if (offline) {
                        Result.failure(StreamingError.Network("io", java.net.UnknownHostException("no network")))
                    } else {
                        Result.success(ResolvedStream(url = "https://yt.example/ok.m4a", mimeType = "audio/mp4"))
                    }
                },
            ),
            singleFlightScope = backgroundScope,
        )
        repeat(8) { registry.resolve(StreamLookupRequest("trk_$it", "Song", "Artist")) }
        assertEquals("Setiap percobaan harus tetap sampai ke YouTube", 8, calls.get())
        offline = false
        assertEquals("innertube", registry.resolve(StreamLookupRequest("trk_ok", "Song", "Artist")).getOrNull()?.providerId)
    }
}
