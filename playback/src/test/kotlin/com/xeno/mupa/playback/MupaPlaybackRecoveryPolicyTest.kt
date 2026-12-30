package com.xeno.mupa.playback

import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import com.xeno.mupa.streaming.api.StreamingError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.io.FileNotFoundException
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class MupaPlaybackRecoveryPolicyTest {

    private fun newPolicy(
        dnsJitterFactor: Double = 0.0,
        rateLimitJitterMs: Long = 0L,
    ) = MupaPlaybackRecoveryPolicy(
        dnsJitterFactorProvider = { dnsJitterFactor },
        rateLimitJitterMsProvider = { rateLimitJitterMs },
    )

    // --- Row 1: DNS ---

    @Test
    fun `row 1 DNS waits when offline or degraded and retries twice with 1s and 3s when online`() {
        val policy = newPolicy(dnsJitterFactor = 0.10)

        // Offline -> WaitForNetwork (does not consume retry budget)
        val offlineAction = policy.onPlayerError(
            trackId = "t1",
            failureClass = FailureClass.DNS,
            networkHealth = NetworkHealth.OFFLINE,
            playWhenReady = true,
        )
        assertTrue(offlineAction is RecoveryAction.WaitForNetwork)
        assertTrue(policy.isAwaitingNetworkRecovery)
        assertEquals(0, policy.getTrackRetryCount("t1"))

        // Degraded -> WaitForNetwork
        val degradedAction = policy.onPlayerError(
            trackId = "t1",
            failureClass = FailureClass.DNS,
            networkHealth = NetworkHealth.DEGRADED,
            playWhenReady = true,
        )
        assertTrue(degradedAction is RecoveryAction.WaitForNetwork)

        // Online retry #1: 1000ms + 10% jitter = 1100ms, never evicts audio disk cache
        val r1 = policy.onPlayerError("t1", FailureClass.DNS, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(1_100L, r1.delayMs)
        assertFalse(r1.evictAudioDiskCache)
        assertFalse(r1.evictUrlCache)

        // Online retry #2: 3000ms + 10% jitter = 3300ms
        val r2 = policy.onPlayerError("t1", FailureClass.DNS, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(3_300L, r2.delayMs)
        assertFalse(r2.evictAudioDiskCache)

        // Attempt #3: dead signal -> slow probing instead of giving up (v8.4.0)
        val r3 = policy.onPlayerError("t1", FailureClass.DNS, NetworkHealth.ONLINE, true)
        assertTrue(r3 is RecoveryAction.WaitForSignal)
    }

    // --- Row 2: CONNECT ---

    @Test
    fun `row 2 CONNECT retries at 600ms then 2000ms with pool and URL eviction on retry 2 without disk cache wipe`() {
        val policy = newPolicy()

        val offline = policy.onPlayerError("t2", FailureClass.CONNECT, NetworkHealth.OFFLINE, true)
        assertTrue(offline is RecoveryAction.WaitForNetwork)

        val r1 = policy.onPlayerError("t2", FailureClass.CONNECT, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(600L, r1.delayMs)
        assertFalse(r1.evictHttpPool)
        assertFalse(r1.evictUrlCache)
        assertFalse(r1.evictAudioDiskCache)

        val r2 = policy.onPlayerError("t2", FailureClass.CONNECT, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(2_000L, r2.delayMs)
        assertTrue(r2.evictHttpPool)
        assertTrue(r2.evictUrlCache)
        assertFalse(r2.evictAudioDiskCache)

        val r3 = policy.onPlayerError("t2", FailureClass.CONNECT, NetworkHealth.ONLINE, true)
        assertTrue(r3 is RecoveryAction.WaitForSignal)
    }

    // --- Row 3: READ_TIMEOUT ---

    @Test
    fun `row 3 READ_TIMEOUT does 1 fresh-URL retry at 1000ms rotating profile while preserving disk cache`() {
        val policy = newPolicy()

        val r1 = policy.onPlayerError("t3", FailureClass.READ_TIMEOUT, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(1_000L, r1.delayMs)
        assertTrue(r1.evictUrlCache)
        assertTrue(r1.rotateProfile)
        assertFalse(r1.evictAudioDiskCache)

        val r2 = policy.onPlayerError("t3", FailureClass.READ_TIMEOUT, NetworkHealth.ONLINE, true)
        assertTrue(r2 is RecoveryAction.WaitForSignal)
    }

    @Test
    fun `unvalidated DEGRADED during lost grace waits for network instead of burning retry budget`() {
        val policy = newPolicy()

        for (failureClass in listOf(
            FailureClass.DNS,
            FailureClass.CONNECT,
            FailureClass.READ_TIMEOUT,
            FailureClass.HTTP_5XX,
            FailureClass.OTHER,
        )) {
            val trackId = "lost_grace_${failureClass.name}"
            val waitAction = policy.onPlayerError(
                trackId = trackId,
                failureClass = failureClass,
                networkHealth = NetworkHealth.DEGRADED,
                playWhenReady = true,
                isNetworkValidated = false,
            )
            assertTrue("Expected WaitForNetwork for $failureClass on unvalidated DEGRADED", waitAction is RecoveryAction.WaitForNetwork)
            assertTrue(policy.isAwaitingNetworkRecovery)
            assertEquals("Must burn 0 retry budget during lost grace", 0, policy.getTrackRetryCount(trackId))
        }

        // Validated DEGRADED (transport error on active Wi-Fi/5G) MUST still retry rather than deadlock waiting for network
        val validatedDegradedRetry = policy.onPlayerError(
            trackId = "validated_degraded_t",
            failureClass = FailureClass.READ_TIMEOUT,
            networkHealth = NetworkHealth.DEGRADED,
            playWhenReady = true,
            isNetworkValidated = true,
        )
        assertTrue(validatedDegradedRetry is RecoveryAction.RetryTrack)
        assertEquals(1, policy.getTrackRetryCount("validated_degraded_t"))
    }

    // --- Row 4: HTTP 403 ---

    @Test
    fun `row 4 HTTP 403 retries twice at 250ms and 1200ms demoting profile and keeping disk cache if bytes played`() {
        val policy = newPolicy()

        val r1 = policy.onPlayerError(
            trackId = "t4",
            failureClass = FailureClass.HTTP_403,
            networkHealth = NetworkHealth.ONLINE,
            playWhenReady = true,
            bytesPlayed = 64_000L,
        ) as RecoveryAction.RetryTrack
        assertEquals(250L, r1.delayMs)
        assertTrue(r1.evictUrlCache)
        assertTrue(r1.demoteProfileAndClearVisitor)
        assertFalse("Must keep valid disk audio cache when bytesPlayed > 0", r1.evictAudioDiskCache)
        assertFalse(r1.restartFromZero)

        val r2 = policy.onPlayerError(
            trackId = "t4",
            failureClass = FailureClass.HTTP_403,
            networkHealth = NetworkHealth.ONLINE,
            playWhenReady = true,
            bytesPlayed = 0L,
        ) as RecoveryAction.RetryTrack
        assertEquals(1_200L, r2.delayMs)
        assertTrue(r2.evictUrlCache)
        assertTrue(r2.demoteProfileAndClearVisitor)
        assertTrue("May evict audio disk cache when 0 bytes played", r2.evictAudioDiskCache)

        val r3 = policy.onPlayerError("t4", FailureClass.HTTP_403, NetworkHealth.ONLINE, true)
        assertTrue(r3 is RecoveryAction.TerminalFailure)
    }

    // --- Row 5: HTTP 404 ---

    @Test
    fun `row 5 HTTP 404 retries once at 300ms and evicts verified ID only for catalog tracks`() {
        val policy = newPolicy()

        val catalogRetry = policy.onPlayerError(
            trackId = "dz_12345",
            failureClass = FailureClass.HTTP_404,
            networkHealth = NetworkHealth.ONLINE,
            playWhenReady = true,
            isCatalogTrack = true,
        ) as RecoveryAction.RetryTrack
        assertEquals(300L, catalogRetry.delayMs)
        assertTrue(catalogRetry.evictUrlCache)
        assertTrue(catalogRetry.evictVerifiedId)
        assertFalse(catalogRetry.evictAudioDiskCache)

        assertTrue(
            policy.onPlayerError("dz_12345", FailureClass.HTTP_404, NetworkHealth.ONLINE, true, isCatalogTrack = true)
                is RecoveryAction.TerminalFailure,
        )

        val ytRetry = policy.onPlayerError(
            trackId = "dQw4w9WgXcQ",
            failureClass = FailureClass.HTTP_404,
            networkHealth = NetworkHealth.ONLINE,
            playWhenReady = true,
            isCatalogTrack = false,
        ) as RecoveryAction.RetryTrack
        assertFalse(ytRetry.evictVerifiedId)
    }

    // --- Row 6: HTTP 410 ---

    @Test
    fun `row 6 HTTP 410 retries twice at 250ms and 1200ms evicting URL cache only`() {
        val policy = newPolicy()

        val r1 = policy.onPlayerError("t6", FailureClass.HTTP_410, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(250L, r1.delayMs)
        assertTrue(r1.evictUrlCache)
        assertFalse(r1.evictAudioDiskCache)
        assertFalse(r1.restartFromZero)

        val r2 = policy.onPlayerError("t6", FailureClass.HTTP_410, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(1_200L, r2.delayMs)
        assertTrue(r2.evictUrlCache)

        assertTrue(policy.onPlayerError("t6", FailureClass.HTTP_410, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)
    }

    // --- Row 7: HTTP 416 ---

    @Test
    fun `row 7 HTTP 416 retries at current position first then restarts from zero on retry 2`() {
        val policy = newPolicy()

        val r1 = policy.onPlayerError("t7", FailureClass.HTTP_416, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(300L, r1.delayMs)
        assertTrue(r1.evictUrlCache)
        assertTrue(r1.evictAudioDiskCache)
        assertFalse("Retry #1 on 416 must keep current position", r1.restartFromZero)

        val r2 = policy.onPlayerError("t7", FailureClass.HTTP_416, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(800L, r2.delayMs)
        assertTrue(r2.evictUrlCache)
        assertTrue(r2.evictAudioDiskCache)
        assertTrue("Retry #2 on 416 must restart from pos 0", r2.restartFromZero)

        assertTrue(policy.onPlayerError("t7", FailureClass.HTTP_416, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)
    }

    // --- Row 8: HTTP 429 ---

    @Test
    fun `row 8 HTTP 429 honors clamped Retry-After with failover once then terminal`() {
        val policy = newPolicy(rateLimitJitterMs = 500L)

        // Retry-After = 45s -> 45_000 + 500 jitter
        val f1 = policy.onPlayerError(
            trackId = "t8",
            failureClass = FailureClass.HTTP_429,
            networkHealth = NetworkHealth.ONLINE,
            playWhenReady = true,
            retryAfterSeconds = 45L,
        ) as RecoveryAction.FailoverRateLimited
        assertEquals(45_500L, f1.cooldownMs)

        // Second 429 on same track (all providers rate-limited) -> terminal
        val f2 = policy.onPlayerError(
            trackId = "t8",
            failureClass = FailureClass.HTTP_429,
            networkHealth = NetworkHealth.ONLINE,
            playWhenReady = true,
            retryAfterSeconds = 45L,
        )
        assertTrue(f2 is RecoveryAction.TerminalFailure)

        // Verify clamping (too low -> 5s, too high -> 120s, null -> 30s)
        val clampedLow = policy.onPlayerError("t8_low", FailureClass.HTTP_429, NetworkHealth.ONLINE, true, retryAfterSeconds = 1L)
            as RecoveryAction.FailoverRateLimited
        assertEquals(5_500L, clampedLow.cooldownMs)

        val clampedHigh = policy.onPlayerError("t8_high", FailureClass.HTTP_429, NetworkHealth.ONLINE, true, retryAfterSeconds = 999L)
            as RecoveryAction.FailoverRateLimited
        assertEquals(120_500L, clampedHigh.cooldownMs)

        val defaultVal = policy.onPlayerError("t8_def", FailureClass.HTTP_429, NetworkHealth.ONLINE, true, retryAfterSeconds = null)
            as RecoveryAction.FailoverRateLimited
        assertEquals(30_500L, defaultVal.cooldownMs)
    }

    // --- Row 9: HTTP 5XX ---

    @Test
    fun `row 9 HTTP 5XX keeps URL on retry 1 then invalidates URL and rotates profile on retry 2 without disk wipe`() {
        val policy = newPolicy()

        val r1 = policy.onPlayerError("t9", FailureClass.HTTP_5XX, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(1_000L, r1.delayMs)
        assertFalse(r1.evictUrlCache)
        assertFalse(r1.rotateProfile)
        assertFalse(r1.evictAudioDiskCache)

        val r2 = policy.onPlayerError("t9", FailureClass.HTTP_5XX, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(3_000L, r2.delayMs)
        assertTrue(r2.evictUrlCache)
        assertTrue(r2.rotateProfile)
        assertFalse(r2.evictAudioDiskCache)

        assertTrue(policy.onPlayerError("t9", FailureClass.HTTP_5XX, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)
    }

    // --- Row 10: CONTAINER_PARSE ---

    @Test
    fun `row 10 CONTAINER_PARSE retries once at 300ms evicting disk cache URL cache and rotating profile`() {
        val policy = newPolicy()

        val r1 = policy.onPlayerError("t10", FailureClass.CONTAINER_PARSE, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(300L, r1.delayMs)
        assertTrue(r1.evictAudioDiskCache)
        assertTrue(r1.evictUrlCache)
        assertTrue(r1.rotateProfile)

        assertTrue(policy.onPlayerError("t10", FailureClass.CONTAINER_PARSE, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)
    }

    // --- Row 11: DECODER_AUDIO_TRACK & UNSUPPORTED_CODEC ---

    @Test
    fun `row 11 DECODER_AUDIO_TRACK resets renderer once at 900ms and NEVER evicts caches while UNSUPPORTED_CODEC has 0 retries`() {
        val policy = newPolicy()

        val r1 = policy.onPlayerError("t11", FailureClass.DECODER_AUDIO_TRACK, NetworkHealth.ONLINE, true) as RecoveryAction.RetryTrack
        assertEquals(900L, r1.delayMs)
        assertTrue(r1.resetRendererOnly)
        assertFalse(r1.evictAudioDiskCache)
        assertFalse(r1.evictUrlCache)
        assertFalse(r1.evictHttpPool)
        assertFalse(r1.evictVerifiedId)
        assertFalse(r1.rotateProfile)
        assertFalse(r1.demoteProfileAndClearVisitor)

        assertTrue(policy.onPlayerError("t11", FailureClass.DECODER_AUDIO_TRACK, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)

        // Unsupported codec -> 0 retries immediately
        val unsupported = policy.onPlayerError("t11b", FailureClass.UNSUPPORTED_CODEC, NetworkHealth.ONLINE, true)
        assertTrue(unsupported is RecoveryAction.TerminalFailure)
        assertEquals(0, policy.getTrackRetryCount("t11b"))
    }

    // --- Global Cap MAX_RETRY_PER_SONG = 3 & Smooth 5s Reset ---

    @Test
    fun `global MAX_RETRY_PER_SONG cap of 3 applies across mixed error classes and watchdog rescues`() {
        val policy = newPolicy()

        // 1: HTTP 403
        assertTrue(policy.onPlayerError("cap1", FailureClass.HTTP_403, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)
        // 2: Stall watchdog rescue
        assertNotNull(policy.onStallDetected("cap1", isBuffering = true, stalledMs = 25_000L, NetworkHealth.ONLINE, true, false))
        // 3: HTTP 5XX
        assertTrue(policy.onPlayerError("cap1", FailureClass.HTTP_5XX, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)

        assertEquals(3, policy.getTrackRetryCount("cap1"))

        // 4th fast attempt of ANY kind must be blocked! (the watchdog falls back to the slow backoff)
        assertTrue(policy.onPlayerError("cap1", FailureClass.HTTP_410, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)
        assertTrue(policy.onStallDetected("cap1", isBuffering = true, stalledMs = 25_000L, NetworkHealth.ONLINE, true, false) is RecoveryAction.WaitForSignal)

        // Playing smoothly for < 5s does NOT reset budget
        policy.onTrackPlayingSmoothly("cap1", continuousReadyMs = 4_999L)
        assertEquals(3, policy.getTrackRetryCount("cap1"))
        assertTrue(policy.onPlayerError("cap1", FailureClass.HTTP_410, NetworkHealth.ONLINE, true) is RecoveryAction.TerminalFailure)

        // Playing smoothly for >= 5s DOES reset budget
        policy.onTrackPlayingSmoothly("cap1", continuousReadyMs = 5_000L)
        assertEquals(0, policy.getTrackRetryCount("cap1"))
        assertTrue(policy.onPlayerError("cap1", FailureClass.HTTP_410, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)
    }

    @Test
    fun `manual user play or skip resets per-track recovery budget`() {
        val policy = newPolicy()
        policy.onPlayerError("u1", FailureClass.HTTP_403, NetworkHealth.ONLINE, true)
        policy.onPlayerError("u1", FailureClass.HTTP_403, NetworkHealth.ONLINE, true)
        assertEquals(2, policy.getTrackRetryCount("u1"))

        policy.onUserManualPlayOrSkip("u1")
        assertEquals(0, policy.getTrackRetryCount("u1"))
        assertTrue(policy.onPlayerError("u1", FailureClass.HTTP_403, NetworkHealth.ONLINE, true) is RecoveryAction.RetryTrack)
    }

    // --- Paused / Suppressed NEVER Auto-Resumes on Network Recovery ---

    @Test
    fun `paused or suppressed track NEVER auto-resumes on network recovery`() {
        val policy = newPolicy()

        // Track fails while offline
        val action = policy.onPlayerError("p1", FailureClass.DNS, NetworkHealth.OFFLINE, playWhenReady = true)
        assertTrue(action is RecoveryAction.WaitForNetwork)
        assertTrue(policy.isAwaitingNetworkRecovery)

        // User paused before network came back -> MUST NOT auto-resume!
        assertFalse(policy.onNetworkRestored(playWhenReady = false, isSuppressed = false))
        assertFalse(policy.isAwaitingNetworkRecovery)

        // Re-arm offline wait; audio focus is suppressed -> MUST NOT auto-resume!
        policy.onPlayerError("p1", FailureClass.CONNECT, NetworkHealth.OFFLINE, playWhenReady = true)
        assertFalse(policy.onNetworkRestored(playWhenReady = true, isSuppressed = true))

        // Re-arm offline wait; playWhenReady = true & !isSuppressed -> DOES auto-resume once!
        policy.onPlayerError("p1", FailureClass.READ_TIMEOUT, NetworkHealth.OFFLINE, playWhenReady = true)
        assertTrue(policy.onNetworkRestored(playWhenReady = true, isSuppressed = false))
        // Second call without new failure must return false (consumed)
        assertFalse(policy.onNetworkRestored(playWhenReady = true, isSuppressed = false))
    }

    @Test
    fun `onPlayerError while paused or suppressed does not burn budget or arm network wait and onUserPause disarms wait`() {
        val policy = newPolicy()

        // Error while paused -> TerminalFailure, 0 retries burned, awaitingNetworkRecovery stays false
        val pausedOnline = policy.onPlayerError("ps1", FailureClass.HTTP_403, NetworkHealth.ONLINE, playWhenReady = false)
        assertTrue(pausedOnline is RecoveryAction.TerminalFailure)
        assertEquals(0, policy.getTrackRetryCount("ps1"))
        assertFalse(policy.isAwaitingNetworkRecovery)

        val pausedOffline = policy.onPlayerError("ps1", FailureClass.DNS, NetworkHealth.OFFLINE, playWhenReady = false)
        assertTrue(pausedOffline is RecoveryAction.TerminalFailure)
        assertFalse(policy.isAwaitingNetworkRecovery)

        // Error while suppressed -> TerminalFailure, 0 retries burned, awaitingNetworkRecovery stays false
        val suppressedOffline = policy.onPlayerError(
            "ps1",
            FailureClass.CONNECT,
            NetworkHealth.OFFLINE,
            playWhenReady = true,
            isSuppressed = true,
        )
        assertTrue(suppressedOffline is RecoveryAction.TerminalFailure)
        assertEquals(0, policy.getTrackRetryCount("ps1"))
        assertFalse(policy.isAwaitingNetworkRecovery)

        // Arm wait while playing offline, then user pauses -> onUserPause() immediately disarms wait
        assertTrue(policy.onPlayerError("ps1", FailureClass.DNS, NetworkHealth.OFFLINE, playWhenReady = true) is RecoveryAction.WaitForNetwork)
        assertTrue(policy.isAwaitingNetworkRecovery)
        policy.onUserPause()
        assertFalse(policy.isAwaitingNetworkRecovery)
        assertFalse(policy.onNetworkRestored(playWhenReady = true, isSuppressed = false))
    }

    // --- Stall Watchdog Thresholds & Guards ---

    @Test
    fun `stall watchdog enforces 25s buffering 10s ready-freeze thresholds offline pause suppression and max 2 rescues`() {
        val policy = newPolicy()

        // Below threshold -> null
        assertNull(policy.onStallDetected("s1", isBuffering = true, stalledMs = 24_999L, NetworkHealth.ONLINE, true, false))
        assertNull(policy.onStallDetected("s1", isBuffering = false, stalledMs = 9_999L, NetworkHealth.ONLINE, true, false))

        // Offline / paused / suppressed -> null
        assertNull(policy.onStallDetected("s1", isBuffering = true, stalledMs = 30_000L, NetworkHealth.OFFLINE, true, false))
        assertNull(policy.onStallDetected("s1", isBuffering = true, stalledMs = 30_000L, NetworkHealth.ONLINE, false, false))
        assertNull(policy.onStallDetected("s1", isBuffering = true, stalledMs = 30_000L, NetworkHealth.ONLINE, true, true))

        // Valid buffering stall >= 25s -> rescue #1
        val w1 = policy.onStallDetected("s1", isBuffering = true, stalledMs = 25_000L, NetworkHealth.ONLINE, true, false)
            as RecoveryAction.RetryTrack
        assertTrue(w1.evictUrlCache)
        assertTrue(w1.rotateProfile)
        assertFalse(w1.evictAudioDiskCache)
        assertFalse(w1.evictHttpPool)

        // Valid ready-freeze >= 10s -> rescue #2 (evicts HTTP pool too)
        val w2 = policy.onStallDetected("s1", isBuffering = false, stalledMs = 10_000L, NetworkHealth.ONLINE, true, false)
            as RecoveryAction.RetryTrack
        assertTrue(w2.evictHttpPool)
        assertFalse(w2.evictAudioDiskCache)

        // 3rd watchdog rescue on same track -> slow backoff even though totalRetries is 2 < 3!
        assertTrue(policy.onStallDetected("s1", isBuffering = true, stalledMs = 25_000L, NetworkHealth.ONLINE, true, false) is RecoveryAction.WaitForSignal)
        assertEquals(2, policy.getWatchdogRescueCount("s1"))
        assertEquals(2, policy.getTrackRetryCount("s1"))
    }

    // --- Classifier & LoadErrorPolicy 0-Retry Guarantee ---

    @Test
    fun `error classifier maps all exception types and error codes accurately and shouldLoadErrorPolicyRetry always returns false`() {
        val policy = newPolicy()

        val throwableCases = listOf(
            UnknownHostException("no dns") to FailureClass.DNS,
            ConnectException("refused") to FailureClass.CONNECT,
            SocketTimeoutException("failed to connect to host") to FailureClass.CONNECT,
            SocketTimeoutException("read timed out") to FailureClass.READ_TIMEOUT,
            EOFException("premature eof") to FailureClass.READ_TIMEOUT,
            SocketException("connection reset") to FailureClass.READ_TIMEOUT,
            ProtocolException("unexpected end of stream") to FailureClass.READ_TIMEOUT,
            FileNotFoundException("missing") to FailureClass.HTTP_404,
            StreamingError.RateLimited(retryAfterSeconds = 22L) to FailureClass.HTTP_429,
            ParserException.createForMalformedContainer("bad mp4", null) to FailureClass.CONTAINER_PARSE,
            RuntimeException("mystery") to FailureClass.OTHER,
        )

        for ((ex, expected) in throwableCases) {
            assertEquals("Misclassified $ex", expected, policy.classify(ex))
            assertFalse("LoadErrorPolicy must do 0 retries for $expected", policy.shouldLoadErrorPolicyRetry(ex))
        }

        // HTTP status code classification
        assertEquals(FailureClass.HTTP_403, policy.classifyPlaybackError(null, null, httpResponseCode = 403))
        assertEquals(FailureClass.HTTP_404, policy.classifyPlaybackError(null, null, httpResponseCode = 404))
        assertEquals(FailureClass.HTTP_410, policy.classifyPlaybackError(null, null, httpResponseCode = 410))
        assertEquals(FailureClass.HTTP_416, policy.classifyPlaybackError(null, null, httpResponseCode = 416))
        assertEquals(FailureClass.HTTP_429, policy.classifyPlaybackError(null, null, httpResponseCode = 429))
        assertEquals(FailureClass.HTTP_5XX, policy.classifyPlaybackError(null, null, httpResponseCode = 500))
        assertEquals(FailureClass.HTTP_5XX, policy.classifyPlaybackError(null, null, httpResponseCode = 503))

        // PlaybackException errorCode classification
        assertEquals(
            FailureClass.CONTAINER_PARSE,
            policy.classifyPlaybackError(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED),
        )
        assertEquals(
            FailureClass.CONTAINER_PARSE,
            policy.classifyPlaybackError(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED),
        )
        assertEquals(
            FailureClass.DECODER_AUDIO_TRACK,
            policy.classifyPlaybackError(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED),
        )
        assertEquals(
            FailureClass.DECODER_AUDIO_TRACK,
            policy.classifyPlaybackError(PlaybackException.ERROR_CODE_DECODING_FAILED),
        )
        assertEquals(
            FailureClass.UNSUPPORTED_CODEC,
            policy.classifyPlaybackError(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED),
        )
        assertEquals(
            FailureClass.CONNECT,
            policy.classifyPlaybackError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED),
        )
        assertEquals(
            FailureClass.READ_TIMEOUT,
            policy.classifyPlaybackError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT),
        )

        // Verify Retry-After extraction from both header map and StreamingError.RateLimited
        assertEquals(17L, policy.extractRetryAfterSeconds(mapOf("retry-after" to listOf("17"))))
        assertEquals(22L, policy.extractRetryAfterSeconds(StreamingError.RateLimited(retryAfterSeconds = 22L)))
    }
}
