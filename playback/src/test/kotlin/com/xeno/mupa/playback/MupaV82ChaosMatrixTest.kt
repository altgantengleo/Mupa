package com.xeno.mupa.playback

import android.net.TestUri
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Deterministic Chaos & Regression Test Matrix for Mupa V8.2 Network-Only (Phase 3).
 *
 * Covers:
 * - Outage durations (2s / 10s / 60s): DEGRADED -> OFFLINE -> RECOVERING -> ONLINE,
 *   paused/suppressed tracks NEVER auto-resume, playing track resumes cleanly once with epoch bump.
 * - Wi-Fi <-> Cellular handover & 50x RSSI/bandwidth capability spam (0 transitions, 0 epoch bumps, 0 retry resets).
 * - Captive portal (INTERNET without VALIDATED) stays DEGRADED forever, never emits ONLINE/RESTORED.
 * - DNS failure (UnknownHostException): bounded retry (2 online / wait offline), 0 disk cache eviction.
 * - Expired URL (403/410): single-owner re-resolve, 0 DataSource runBlocking, bounded cap MAX_RETRY_PER_SONG = 3.
 * - 416 Range Not Satisfiable: retry #1 keeps position, retry #2 restarts from 0.
 * - 404 Not Found: evicts VerifiedStreamIdStore entry for catalog tracks only.
 * - Decoder / AudioTrack error: resets renderer once WITHOUT evicting audio disk cache or URL cache.
 * - Rapid 20x skip: cancels all 19 superseded preload jobs, resets per-track retry budget cleanly, 0 stuck state.
 */
@OptIn(UnstableApi::class)
class MupaV82ChaosMatrixTest {

    private class FakeNetworkTimerScheduler : NetworkTimerScheduler {
        private data class ScheduledTask(
            val id: Long,
            val runAtMs: Long,
            val action: () -> Unit,
            var cancelled: Boolean = false,
        )

        var nowMs: Long = 0L
            private set

        private var nextId: Long = 1L
        private val tasks = mutableListOf<ScheduledTask>()

        override fun schedule(delayMs: Long, action: () -> Unit): CancellableNetworkTimer {
            val task = ScheduledTask(
                id = nextId++,
                runAtMs = nowMs + delayMs,
                action = action,
            )
            tasks.add(task)
            return object : CancellableNetworkTimer {
                override fun cancel() {
                    task.cancelled = true
                }
            }
        }

        fun advanceBy(deltaMs: Long) {
            val targetMs = nowMs + deltaMs
            while (true) {
                val next = tasks
                    .filter { !it.cancelled && it.runAtMs <= targetMs }
                    .minByOrNull { it.runAtMs }
                    ?: break
                tasks.remove(next)
                nowMs = next.runAtMs
                next.action()
            }
            nowMs = targetMs
        }

        fun activeTimerCount(): Int = tasks.count { !it.cancelled }
    }

    private fun wifiValidated(handle: Long = 100L) = NetworkCapabilitiesObservation(
        handle = handle,
        hasInternet = true,
        isValidated = true,
        isMetered = false,
        isOsDataSaverOn = false,
        transport = TransportKind.WIFI,
    )

    private fun cellularValidated(handle: Long = 200L) = NetworkCapabilitiesObservation(
        handle = handle,
        hasInternet = true,
        isValidated = true,
        isMetered = true,
        isOsDataSaverOn = false,
        transport = TransportKind.CELLULAR,
    )

    private fun captivePortal(handle: Long = 300L) = NetworkCapabilitiesObservation(
        handle = handle,
        hasInternet = true,
        isValidated = false,
        isMetered = false,
        isOsDataSaverOn = false,
        transport = TransportKind.WIFI,
    )

    private fun collectTransitions(
        machine: MupaNetworkStateMachine,
        block: (List<NetworkTransitionEvent>) -> Unit,
    ): List<NetworkTransitionEvent> = runBlocking {
        val events = mutableListOf<NetworkTransitionEvent>()
        val job = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            machine.transitions.collect { events.add(it) }
        }
        try {
            block(events)
        } finally {
            job.cancel()
        }
        events
    }

    private fun streamingTrack(id: String) = Track(
        id = id,
        title = "Chaos Track $id",
        artistName = "Chaos Artist",
        sourceType = AudioSourceType.STREAMING,
    )

    private fun httpError(code: Int, url: String = "https://rr1---sn-chaos.googlevideo.com/videoplayback?clen=256") =
        HttpDataSource.InvalidResponseCodeException(
            code,
            "HTTP $code",
            null,
            emptyMap(),
            DataSpec.Builder().setUri(TestUri.parse(url)).build(),
            ByteArray(0),
        )

    @Before
    fun setUp() {
        MupaNetworkAbConfig.resetDefaults()
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
    }

    @After
    fun tearDown() {
        MupaNetworkAbConfig.resetDefaults()
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
    }

    // -------------------------------------------------------------------------
    // 1. Outage durations: 2s / 10s / 60s network cuts + pause/suppression guard
    // -------------------------------------------------------------------------

    @Test
    fun `outage durations 2s 10s 60s transition DEGRADED to OFFLINE to RECOVERING to ONLINE and respect pause and audio focus`() {
        val outageDurationsMs = listOf(2_000L, 10_000L, 60_000L)

        for (outageMs in outageDurationsMs) {
            val scheduler = FakeNetworkTimerScheduler()
            val machine = MupaNetworkStateMachine(
                timerScheduler = scheduler,
                clockMs = { scheduler.nowMs },
                initialObservation = wifiValidated(handle = 100L),
            )
            val policyPlaying = MupaPlaybackRecoveryPolicy(dnsJitterFactorProvider = { 0.0 })
            val policyPaused = MupaPlaybackRecoveryPolicy(dnsJitterFactorProvider = { 0.0 })
            val policySuppressed = MupaPlaybackRecoveryPolicy(dnsJitterFactorProvider = { 0.0 })

            val events = collectTransitions(machine) {
                // Step 1: Network drops -> immediately DEGRADED
                machine.onLost(100L)
                assertEquals("[$outageMs ms] must enter DEGRADED on lost", NetworkHealth.DEGRADED, machine.snapshot.value.health)

                // Step 2: After LOST_GRACE_MS (1200ms) -> OFFLINE
                scheduler.advanceBy(MupaNetworkStateMachine.LOST_GRACE_MS)
                assertEquals("[$outageMs ms] must enter OFFLINE after grace", NetworkHealth.OFFLINE, machine.snapshot.value.health)
                assertFalse(machine.isOnline.value)

                // Track experiences network error while playing during outage -> arms awaitingNetworkRecovery
                // (User may then pause or lose audio focus during the outage before network returns.)
                assertTrue(
                    policyPlaying.onPlayerError(
                        trackId = "trk_play_$outageMs",
                        error = UnknownHostException("offline"),
                        networkHealth = machine.snapshot.value.health,
                        playWhenReady = true,
                    ) is RecoveryAction.WaitForNetwork,
                )
                assertTrue(
                    policyPaused.onPlayerError(
                        trackId = "trk_pause_$outageMs",
                        error = UnknownHostException("offline"),
                        networkHealth = machine.snapshot.value.health,
                        playWhenReady = true,
                    ) is RecoveryAction.WaitForNetwork,
                )
                assertTrue(
                    policySuppressed.onPlayerError(
                        trackId = "trk_supp_$outageMs",
                        error = UnknownHostException("offline"),
                        networkHealth = machine.snapshot.value.health,
                        playWhenReady = true,
                    ) is RecoveryAction.WaitForNetwork,
                )

                // Step 3: Stay offline for remaining outage duration (2s / 10s / 60s total)
                val remainingOutage = (outageMs - MupaNetworkStateMachine.LOST_GRACE_MS).coerceAtLeast(0L)
                scheduler.advanceBy(remainingOutage)
                assertEquals(NetworkHealth.OFFLINE, machine.snapshot.value.health)
                assertEquals(0L, machine.currentEpoch)

                // Step 4: Network returns with validated capability -> RECOVERING
                machine.onCapabilitiesChanged(wifiValidated(handle = 101L))
                assertEquals("[$outageMs ms] must enter RECOVERING", NetworkHealth.RECOVERING, machine.snapshot.value.health)
                assertFalse(machine.isOnline.value)

                // Step 5: After 400ms settle -> ONLINE + networkEpoch bumped
                scheduler.advanceBy(MupaNetworkStateMachine.RECOVERING_SETTLE_MS)
                assertEquals("[$outageMs ms] must settle ONLINE", NetworkHealth.ONLINE, machine.snapshot.value.health)
                assertTrue(machine.isOnline.value)
                assertEquals("[$outageMs ms] epoch must increment by 1", 1L, machine.currentEpoch)
            }

            assertEquals(listOf(TransitionKind.LOST, TransitionKind.RESTORED), events.map { it.kind })
            assertEquals(1L, events.last().epoch)

            // Paused track NEVER auto-resumes on recovery
            assertFalse(
                "[$outageMs ms] paused track must NEVER auto-resume",
                policyPaused.onNetworkRestored(playWhenReady = false, isSuppressed = false),
            )
            assertFalse(policyPaused.isAwaitingNetworkRecovery)

            // Audio-focus suppressed track NEVER auto-resumes on recovery
            assertFalse(
                "[$outageMs ms] audio-focus suppressed track must NEVER auto-resume",
                policySuppressed.onNetworkRestored(playWhenReady = true, isSuppressed = true),
            )
            assertFalse(policySuppressed.isAwaitingNetworkRecovery)

            // Playing track resumes cleanly ONCE, and a duplicate recovery trigger is a no-op
            assertTrue(
                "[$outageMs ms] playing track must resume cleanly once",
                policyPlaying.onNetworkRestored(playWhenReady = true, isSuppressed = false),
            )
            assertFalse(
                "[$outageMs ms] second recovery trigger must NOT double-resume",
                policyPlaying.onNetworkRestored(playWhenReady = true, isSuppressed = false),
            )
        }
    }

    // -------------------------------------------------------------------------
    // 2. Wi-Fi <-> Cellular handover + 50x RSSI/bandwidth capability spam
    // -------------------------------------------------------------------------

    @Test
    fun `wifi to cellular handover ignores stale wifi onLost and 50x capability spam causes zero transitions epoch bumps or retry resets`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = wifiValidated(handle = 100L),
        )
        val policy = MupaPlaybackRecoveryPolicy(dnsJitterFactorProvider = { 0.0 })

        // Burn 2 retries on track before capability spam begins
        assertTrue(policy.onPlayerError("trk_handover", FailureClass.CONNECT, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)
        assertTrue(policy.onPlayerError("trk_handover", FailureClass.CONNECT, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)
        assertEquals(2, policy.getTrackRetryCount("trk_handover"))

        val spamEvents = collectTransitions(machine) {
            repeat(50) {
                machine.onCapabilitiesChanged(wifiValidated(handle = 100L))
            }
            scheduler.advanceBy(10_000L)
        }
        assertTrue("50x identical RSSI/bandwidth ticks must emit 0 transitions", spamEvents.isEmpty())
        assertEquals("50x capability ticks must produce 0 epoch bumps", 0L, machine.currentEpoch)
        assertEquals("50x capability ticks must never reset retry count", 2, policy.getTrackRetryCount("trk_handover"))
        assertEquals(0, scheduler.activeTimerCount())

        // Now handover Wi-Fi (100) -> Cellular (200) -> old Wi-Fi (100) drops -> Cellular -> Wi-Fi (300)
        val handoverEvents = collectTransitions(machine) {
            machine.onCapabilitiesChanged(cellularValidated(handle = 200L))
            assertEquals(NetworkHealth.RECOVERING, machine.snapshot.value.health)

            // Old Wi-Fi onLost fires during handover settle -> MUST NOT drop offline!
            machine.onLost(100L)
            assertEquals(NetworkHealth.RECOVERING, machine.snapshot.value.health)

            scheduler.advanceBy(MupaNetworkStateMachine.RECOVERING_SETTLE_MS)
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
            assertEquals(1L, machine.currentEpoch)
            assertEquals(TransportKind.CELLULAR, machine.snapshot.value.transport)
            assertTrue(machine.isMetered.value)

            // Late stale Wi-Fi onLost after cellular settled -> still ignored!
            machine.onLost(100L)
            scheduler.advanceBy(3_000L)
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)

            // 50x cellular LTE/5G signal ticks -> strict NO-OP
            repeat(50) {
                machine.onCapabilitiesChanged(cellularValidated(handle = 200L))
            }
            scheduler.advanceBy(2_000L)
            assertEquals(1L, machine.currentEpoch)

            // Reverse handover Cellular (200) -> Wi-Fi (300)
            machine.onCapabilitiesChanged(wifiValidated(handle = 300L))
            machine.onLost(200L)
            scheduler.advanceBy(MupaNetworkStateMachine.RECOVERING_SETTLE_MS)
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
            assertEquals(2L, machine.currentEpoch)
            assertEquals(TransportKind.WIFI, machine.snapshot.value.transport)
            assertFalse(machine.isMetered.value)
        }

        assertEquals(listOf(TransitionKind.HANDOVER, TransitionKind.HANDOVER), handoverEvents.map { it.kind })
        assertEquals(listOf(1L, 2L), handoverEvents.map { it.epoch })
        // Retry count STILL untouched until smooth playback >= 5s or manual user action
        assertEquals(2, policy.getTrackRetryCount("trk_handover"))
    }

    // -------------------------------------------------------------------------
    // 3. Captive portal (INTERNET without VALIDATED)
    // -------------------------------------------------------------------------

    @Test
    fun `captive portal stays DEGRADED and never emits ONLINE or RESTORED`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = null,
        )

        val events = collectTransitions(machine) {
            machine.onAvailable(handle = 300L, observation = captivePortal(handle = 300L))
            assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)
            assertFalse(machine.isOnline.value)

            // Repeated captive portal capability ticks over 60 seconds
            repeat(20) {
                machine.onCapabilitiesChanged(captivePortal(handle = 300L))
                scheduler.advanceBy(3_000L)
            }
        }

        assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)
        assertFalse(machine.isOnline.value)
        assertEquals(0L, machine.currentEpoch)
        assertTrue(
            "Captive portal must never emit ONLINE/RESTORED/HANDOVER",
            events.none { it.kind == TransitionKind.RESTORED || it.kind == TransitionKind.HANDOVER },
        )
    }

    // -------------------------------------------------------------------------
    // 4. DNS failure (UnknownHostException) -> bounded retry, 0 disk eviction
    // -------------------------------------------------------------------------

    @Test
    fun `DNS UnknownHostException waits offline retries max 2 online and never evicts disk cache`() {
        val policy = MupaPlaybackRecoveryPolicy(dnsJitterFactorProvider = { 0.0 })
        val loadErrorPolicy = MupaResilientLoadErrorPolicy(policy)
        val dnsEx = UnknownHostException("Unable to resolve host music.youtube.com")

        // ExoPlayer LoadErrorPolicy must do 0 retries (C.TIME_UNSET)
        assertFalse(policy.shouldLoadErrorPolicyRetry(dnsEx))
        assertEquals(0, loadErrorPolicy.getMinimumLoadableRetryCount(C.DATA_TYPE_MEDIA))

        // Offline -> WaitForNetwork, 0 retries consumed
        val waitOffline = policy.onPlayerError("trk_dns", dnsEx, NetworkHealth.OFFLINE, playWhenReady = true)
        assertTrue(waitOffline is RecoveryAction.WaitForNetwork)
        assertTrue(policy.isAwaitingNetworkRecovery)
        assertEquals(0, policy.getTrackRetryCount("trk_dns"))

        // Degraded -> WaitForNetwork, 0 retries consumed
        val waitDegraded = policy.onPlayerError("trk_dns", dnsEx, NetworkHealth.DEGRADED, playWhenReady = true)
        assertTrue(waitDegraded is RecoveryAction.WaitForNetwork)
        assertEquals(0, policy.getTrackRetryCount("trk_dns"))

        // Online -> exactly 2 retries (1s, 3s), 0 audio disk cache eviction
        val r1 = policy.onPlayerError("trk_dns", dnsEx, NetworkHealth.ONLINE, playWhenReady = true) as RecoveryAction.RetryTrack
        assertEquals(1_000L, r1.delayMs)
        assertFalse("DNS retry #1 must NOT evict disk cache", r1.evictAudioDiskCache)
        assertFalse(r1.evictUrlCache)

        val r2 = policy.onPlayerError("trk_dns", dnsEx, NetworkHealth.ONLINE, playWhenReady = true) as RecoveryAction.RetryTrack
        assertEquals(3_000L, r2.delayMs)
        assertFalse("DNS retry #2 must NOT evict disk cache", r2.evictAudioDiskCache)
        assertFalse(r2.evictUrlCache)

        // Attempt #3 -> slow probing (v8.4.0; its bound is covered by MupaV84DeadSignalRecoveryTest)
        val r3 = policy.onPlayerError("trk_dns", dnsEx, NetworkHealth.ONLINE, playWhenReady = true)
        assertTrue(r3 is RecoveryAction.WaitForSignal)
        assertEquals(2, policy.getTrackRetryCount("trk_dns"))
    }

    // -------------------------------------------------------------------------
    // 5. Expired URL (403/410): 0 DataSource runBlocking, bounded cap MAX_RETRY_PER_SONG = 3
    // -------------------------------------------------------------------------

    @Test
    fun `expired URL 403 and 410 have zero DataSource refresh or retries and respect global MAX_RETRY_PER_SONG cap of 3`() {
        // Part A: MupaChunkedRangeDataSource bubbles 403 & 410 immediately with 0 refresh/retries
        for (status in listOf(403, 410)) {
            val openCount = AtomicInteger(0)
            val refreshCalls = AtomicInteger(0)
            val upstream = FakeUpstreamDataSource(
                onOpen = { spec ->
                    openCount.incrementAndGet()
                    throw HttpDataSource.InvalidResponseCodeException(
                        status,
                        "HTTP $status",
                        null,
                        emptyMap(),
                        spec,
                        ByteArray(0),
                    )
                },
            )
            val ds = MupaChunkedRangeDataSource(
                upstream = upstream,
                chunkSizeBytes = 64L,
                onRefreshExpiredUrl = {
                    refreshCalls.incrementAndGet()
                    it
                },
            )
            val spec = DataSpec.Builder()
                .setUri(TestUri.parse("https://rr1---sn-chaos.googlevideo.com/videoplayback?clen=512"))
                .build()
            try {
                ds.open(spec)
                fail("Expected HTTP $status to bubble from MupaChunkedRangeDataSource")
            } catch (ex: HttpDataSource.InvalidResponseCodeException) {
                assertEquals(status, ex.responseCode)
            }
            assertEquals("DataSource must never retry HTTP $status", 1, openCount.get())
            assertEquals("DataSource must never invoke hot runBlocking refresh on HTTP $status", 0, refreshCalls.get())
        }

        // Part B: Recovery policy single owner + global cap MAX_RETRY_PER_SONG = 3 across mixed 403/410 errors
        val policy = MupaPlaybackRecoveryPolicy(dnsJitterFactorProvider = { 0.0 })
        assertFalse(policy.shouldLoadErrorPolicyRetry(httpError(403)))
        assertFalse(policy.shouldLoadErrorPolicyRetry(httpError(410)))

        val a1 = policy.onPlayerError("trk_exp", httpError(403), NetworkHealth.ONLINE, true, bytesPlayed = 128_000L)
            as RecoveryAction.RetryTrack
        assertTrue(a1.evictUrlCache)
        assertTrue(a1.demoteProfileAndClearVisitor)
        assertFalse(a1.evictAudioDiskCache)

        val a2 = policy.onPlayerError("trk_exp", httpError(403), NetworkHealth.ONLINE, true, bytesPlayed = 128_000L)
            as RecoveryAction.RetryTrack
        assertTrue(a2.evictUrlCache)
        assertTrue(a2.demoteProfileAndClearVisitor)

        // 3rd error is 410 -> still allowed up to global cap of 3
        val a3 = policy.onPlayerError("trk_exp", httpError(410), NetworkHealth.ONLINE, true, bytesPlayed = 128_000L)
            as RecoveryAction.RetryTrack
        assertTrue(a3.evictUrlCache)
        assertEquals(MupaPlaybackRecoveryPolicy.MAX_RETRY_PER_SONG, policy.getTrackRetryCount("trk_exp"))

        // 4th..10th errors MUST all be TerminalFailure (no infinite retry loop!)
        repeat(7) { idx ->
            val terminal = policy.onPlayerError(
                "trk_exp",
                if (idx % 2 == 0) httpError(410) else httpError(403),
                NetworkHealth.ONLINE,
                true,
            )
            assertTrue("Attempt ${idx + 4} must be TerminalFailure", terminal is RecoveryAction.TerminalFailure)
        }
        assertEquals(MupaPlaybackRecoveryPolicy.MAX_RETRY_PER_SONG, policy.getTrackRetryCount("trk_exp"))
    }

    // -------------------------------------------------------------------------
    // 6. 416 Range Not Satisfiable -> retry #1 keeps pos, retry #2 restarts at 0
    // -------------------------------------------------------------------------

    @Test
    fun `HTTP 416 retry 1 preserves position and retry 2 restarts from 0`() {
        val policy = MupaPlaybackRecoveryPolicy()
        val ex416 = httpError(416)
        assertFalse(policy.shouldLoadErrorPolicyRetry(ex416))

        val r1 = policy.onPlayerError("trk_416", ex416, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertFalse("416 retry #1 must keep current position", r1.restartFromZero)
        assertTrue(r1.evictUrlCache)
        assertTrue(r1.evictAudioDiskCache)

        val r2 = policy.onPlayerError("trk_416", ex416, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertTrue("416 retry #2 must restart at position 0", r2.restartFromZero)
        assertTrue(r2.evictUrlCache)
        assertTrue(r2.evictAudioDiskCache)

        val r3 = policy.onPlayerError("trk_416", ex416, NetworkHealth.ONLINE, true)
        assertTrue(r3 is RecoveryAction.TerminalFailure)
    }

    // -------------------------------------------------------------------------
    // 7. 404 Not Found -> evicts VerifiedStreamIdStore entry for catalog tracks
    // -------------------------------------------------------------------------

    @Test
    fun `HTTP 404 flags VerifiedStreamIdStore eviction for catalog tracks and leaves direct YouTube IDs intact`() {
        val policy = MupaPlaybackRecoveryPolicy()
        val ex404 = httpError(404)

        // Seed catalog mapping in VerifiedStreamIdStore
        VerifiedStreamIdStore.put("dz_114811546", "YykjpeuMNEk", 0.98f)
        assertEquals("YykjpeuMNEk", VerifiedStreamIdStore.get("dz_114811546"))

        val catalogAction = policy.onPlayerError(
            trackId = "dz_114811546",
            error = ex404,
            networkHealth = NetworkHealth.ONLINE,
            playWhenReady = true,
            isCatalogTrack = true,
        ) as RecoveryAction.RetryTrack
        assertTrue("Catalog track 404 must request VerifiedStreamId eviction", catalogAction.evictVerifiedId)
        assertTrue(catalogAction.evictUrlCache)
        assertFalse(catalogAction.evictAudioDiskCache)

        // Simulate MupaPlaybackService executing action.evictVerifiedId
        if (catalogAction.evictVerifiedId) {
            VerifiedStreamIdStore.invalidate("dz_114811546")
        }
        assertNull("Stale catalog mapping must be evicted from VerifiedStreamIdStore", VerifiedStreamIdStore.get("dz_114811546"))

        // Second 404 on same catalog track is terminal
        assertTrue(
            policy.onPlayerError("dz_114811546", ex404, NetworkHealth.ONLINE, true, isCatalogTrack = true)
                is RecoveryAction.TerminalFailure,
        )

        // Direct YouTube ID track: evictVerifiedId must be false
        val ytAction = policy.onPlayerError(
            trackId = "gset79KMmt0",
            error = ex404,
            networkHealth = NetworkHealth.ONLINE,
            playWhenReady = true,
            isCatalogTrack = false,
        ) as RecoveryAction.RetryTrack
        assertFalse("Direct YouTube ID 404 must not evict VerifiedStreamIdStore", ytAction.evictVerifiedId)
    }

    // -------------------------------------------------------------------------
    // 8. Decoder / AudioTrack error -> reset renderer once, preserve all caches
    // -------------------------------------------------------------------------

    @Test
    fun `decoder and AudioTrack errors reset renderer once without evicting disk cache or URL cache`() {
        val errorCodes = listOf(
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
        )

        for (code in errorCodes) {
            val policy = MupaPlaybackRecoveryPolicy()
            val failureClass = policy.classifyPlaybackError(errorCode = code)
            assertEquals("Code $code must classify as DECODER_AUDIO_TRACK", FailureClass.DECODER_AUDIO_TRACK, failureClass)

            val r1 = policy.onPlayerError("trk_dec_$code", failureClass, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
            assertTrue("Must set resetRendererOnly=true", r1.resetRendererOnly)
            assertFalse("Must NOT evict audio disk cache", r1.evictAudioDiskCache)
            assertFalse("Must NOT evict URL cache", r1.evictUrlCache)
            assertFalse("Must NOT evict HTTP pool", r1.evictHttpPool)
            assertFalse("Must NOT rotate InnerTube profile", r1.rotateProfile)
            assertFalse("Must NOT demote profile", r1.demoteProfileAndClearVisitor)

            // Second decoder/AudioTrack failure is terminal
            val r2 = policy.onPlayerError("trk_dec_$code", failureClass, NetworkHealth.ONLINE, true)
            assertTrue("Second decoder failure must be TerminalFailure", r2 is RecoveryAction.TerminalFailure)
        }

        // Unsupported codec -> immediate terminal failure, 0 retries
        val policy = MupaPlaybackRecoveryPolicy()
        val unsupported = policy.classifyPlaybackError(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)
        assertEquals(FailureClass.UNSUPPORTED_CODEC, unsupported)
        assertTrue(policy.onPlayerError("trk_unsup", unsupported, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)
        assertEquals(0, policy.getTrackRetryCount("trk_unsup"))
    }

    // -------------------------------------------------------------------------
    // 9. Rapid 20x skip -> cancels old preload jobs, resets retry budget, 0 stuck state
    // -------------------------------------------------------------------------

    @Test
    fun `rapid 20x skip cancels all 19 superseded preload jobs resets retry budget cleanly and leaves zero stuck state`() = runBlocking {
        val policy = MupaPlaybackRecoveryPolicy()
        val delayEntered = Array(20) { CompletableDeferred<Unit>() }
        val resolvedIds = mutableListOf<String>()
        val warmedIds = mutableListOf<String>()
        val jobs = mutableListOf<Job>()
        val invokeIdx = AtomicInteger(0)

        val preloader = MupaStreamPreloader(
            scope = this,
            isNetworkOnline = { true },
            isMetered = { false },
            isDataSaverActive = { false },
            isPowerRestricted = { false },
            isPlayerStableAndIdle = { true },
            resolveStreamUrl = { track, _ ->
                resolvedIds.add(track.id)
                ResolvedStream(url = "https://cdn.example.com/${track.id}.m4a", mimeType = "audio/mp4")
            },
            warmStreamHead = { key, _, maxBytes, _ ->
                warmedIds.add(key)
                maxBytes
            },
            wifiMaxTracks = { 1 },
            wifiMaxBytes = { MupaStreamPreloader.WIFI_MIN_PREWARM_BYTES },
            delayFn = {
                val idx = invokeIdx.getAndIncrement()
                if (idx < delayEntered.size) {
                    delayEntered[idx].complete(Unit)
                }
                if (idx < 19) {
                    // Hold superseded preload jobs in start delay until cancelled by next skip
                    delay(60_000L)
                }
            },
        )

        // Simulate 20 rapid skips where each track encounters prior errors / offline wait before user skips
        for (i in 0 until 20) {
            val currentId = "cur_$i"
            val nextTrack = streamingTrack("next_$i")

            // Simulate prior retry debt & armed network wait before user skips to currentId
            if (i > 0) {
                val prevId = "cur_${i - 1}"
                policy.onPlayerError(prevId, FailureClass.CONNECT, NetworkHealth.ONLINE, true)
                policy.onPlayerError(prevId, FailureClass.DNS, NetworkHealth.OFFLINE, true)
                assertTrue(policy.isAwaitingNetworkRecovery)
                assertEquals(1, policy.getTrackRetryCount(prevId))
            }

            // User manually skips -> resets budget & clears awaitingNetworkRecovery
            policy.onUserManualPlayOrSkip(currentId)
            assertFalse("Skip #$i must clear awaitingNetworkRecovery", policy.isAwaitingNetworkRecovery)
            assertEquals("Skip #$i must start with 0 retry count", 0, policy.getTrackRetryCount(currentId))

            val job = preloader.scheduleNext(currentId, listOf(nextTrack))
            assertNotNull(job)
            jobs.add(job!!)
            delayEntered[i].await()
        }

        // Wait for the 20th (final) preload job to complete
        jobs.last().join()

        // All 19 superseded preload jobs MUST be cancelled
        for (i in 0 until 19) {
            assertTrue("Preload job #$i must be cancelled on rapid skip", jobs[i].isCancelled)
        }
        assertFalse("Final preload job #19 must complete normally, not cancelled", jobs[19].isCancelled)
        assertTrue(jobs[19].isCompleted)
        assertFalse("Preloader must not be stuck active after final job finishes", preloader.isPreloading())

        // Only the 20th track (next_19) was resolved & warmed
        assertEquals(listOf("next_19"), resolvedIds)
        assertEquals(listOf("mupa_stream_v3_m4a_next_19"), warmedIds)

        // Final track has full clean 3-retry budget available
        val finalTrack = "cur_19"
        assertEquals(0, policy.getTrackRetryCount(finalTrack))
        assertTrue(policy.onPlayerError(finalTrack, FailureClass.HTTP_403, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)
        assertTrue(policy.onPlayerError(finalTrack, FailureClass.HTTP_403, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)
        assertTrue(policy.onPlayerError(finalTrack, FailureClass.HTTP_410, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)
        assertTrue(policy.onPlayerError(finalTrack, FailureClass.HTTP_410, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)
    }

    // -------------------------------------------------------------------------
    // Helper fake DataSource
    // -------------------------------------------------------------------------

    private class FakeUpstreamDataSource(
        private val onOpen: (DataSpec) -> Long?,
    ) : DataSource {
        private var currentUri: Uri? = null

        override fun addTransferListener(transferListener: TransferListener) = Unit

        override fun open(dataSpec: DataSpec): Long {
            currentUri = dataSpec.uri
            return onOpen(dataSpec) ?: C.LENGTH_UNSET.toLong()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = C.RESULT_END_OF_INPUT

        override fun getUri(): Uri? = currentUri

        override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()

        override fun close() = Unit
    }
}
