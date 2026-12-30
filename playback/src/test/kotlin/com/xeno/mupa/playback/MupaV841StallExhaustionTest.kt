package com.xeno.mupa.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v8.4.1: buffering macet tanpa galat tidak boleh diam selamanya setelah jatah rescue habis. */
class MupaV841StallExhaustionTest {
    private fun policy() = MupaPlaybackRecoveryPolicy({ 0.0 }, { 0L })

    private fun MupaPlaybackRecoveryPolicy.stall(ms: Long = 25_000L) =
        onStallDetected("t", isBuffering = true, stalledMs = ms, NetworkHealth.ONLINE, true, false)

    @Test
    fun `slow resolve plus connect plus read is not mistaken for a stall`() {
        assertNull(policy().stall(12_500L + 4_000L + 8_000L))
    }

    @Test
    fun `exhausted watchdog moves to slow backoff then fails visibly`() {
        val policy = policy()
        repeat(2) { assertTrue(policy.stall() is RecoveryAction.RetryTrack) }
        val delays = MupaPlaybackRecoveryPolicy.SIGNAL_RETRY_DELAYS_MS.map {
            val wait = policy.stall() as RecoveryAction.WaitForSignal
            assertTrue(policy.isAwaitingNetworkRecovery)
            wait.retry.delayMs
        }
        assertEquals(MupaPlaybackRecoveryPolicy.SIGNAL_RETRY_DELAYS_MS, delays)
        assertTrue(policy.stall() is RecoveryAction.TerminalFailure)
        assertFalse(policy.isAwaitingNetworkRecovery)
    }

    @Test
    fun `smooth playback restores the fast budget`() {
        val policy = policy()
        repeat(3) { policy.stall() }
        policy.onTrackPlayingSmoothly("t", 5_000L)
        assertTrue(policy.stall() is RecoveryAction.RetryTrack)
    }
}
