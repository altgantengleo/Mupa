package com.xeno.mupa.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Penyedia bisa menjawab "tidak tersedia" sesaat setelah jaringan pulih, walau lagunya baru saja berbunyi. */
class MupaOutageResumeTest {
    private val policy = MupaPlaybackRecoveryPolicy({ 0.0 }, { 0L })

    private fun fail(failure: FailureClass, health: NetworkHealth = NetworkHealth.ONLINE, playedMs: Long = 129_438L) =
        policy.onPlayerError("t", failure, health, playWhenReady = true, bytesPlayed = playedMs)

    private fun outage(playedMs: Long = 129_438L) {
        assertTrue(fail(FailureClass.DNS, NetworkHealth.OFFLINE, playedMs) is RecoveryAction.WaitForNetwork)
        assertTrue(policy.onNetworkRestored(playWhenReady = true, isSuppressed = false))
    }

    @Test
    fun `song that was playing keeps being retried after the network returns`() {
        outage()
        assertTrue(fail(FailureClass.OTHER) is RecoveryAction.RetryTrack)
        val wait = fail(FailureClass.OTHER) as RecoveryAction.WaitForSignal
        assertEquals(MupaPlaybackRecoveryPolicy.SIGNAL_RETRY_DELAYS_MS.first(), wait.retry.delayMs)
        assertTrue(policy.isAwaitingNetworkRecovery)
    }

    @Test
    fun `retries after an outage are bounded`() {
        outage()
        fail(FailureClass.OTHER)
        repeat(MupaPlaybackRecoveryPolicy.SIGNAL_RETRY_DELAYS_MS.size) {
            assertTrue(fail(FailureClass.OTHER) is RecoveryAction.WaitForSignal)
        }
        assertTrue(fail(FailureClass.OTHER) is RecoveryAction.TerminalFailure)
    }

    @Test
    fun `song that never played, or fails without an outage, still gives up quickly`() {
        outage(playedMs = 0L)
        fail(FailureClass.OTHER, playedMs = 0L)
        assertTrue(fail(FailureClass.OTHER, playedMs = 0L) is RecoveryAction.TerminalFailure)

        policy.onUserManualPlayOrSkip("t")
        fail(FailureClass.OTHER)
        assertTrue(fail(FailureClass.OTHER) is RecoveryAction.TerminalFailure)
    }

    @Test
    fun `smooth playback ends the outage grace`() {
        outage()
        policy.onTrackPlayingSmoothly("t", MupaPlaybackRecoveryPolicy.SMOOTH_PLAYBACK_RESET_MS)
        fail(FailureClass.OTHER)
        assertTrue(fail(FailureClass.OTHER) is RecoveryAction.TerminalFailure)
    }
}
