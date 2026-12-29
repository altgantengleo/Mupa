package com.xeno.mupa.playback

import com.xeno.mupa.streaming.api.StreamingError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

/** v8.4.0: sinyal "ada tapi mati" — OS melaporkan online, tetapi tidak ada data yang lewat. */
class MupaV84DeadSignalRecoveryTest {
    private fun policy() = MupaPlaybackRecoveryPolicy({ 0.0 }, { 0L })

    private fun MupaPlaybackRecoveryPolicy.fail(f: FailureClass, id: String = "t") =
        onPlayerError(id, f, NetworkHealth.DEGRADED, playWhenReady = true, isNetworkValidated = true)

    @Test
    fun `dead signal keeps probing on a slow backoff and is still bounded`() {
        val policy = policy()
        repeat(2) { assertTrue(policy.fail(FailureClass.DNS) is RecoveryAction.RetryTrack) }

        val delays = MupaPlaybackRecoveryPolicy.SIGNAL_RETRY_DELAYS_MS.map {
            val wait = policy.fail(FailureClass.DNS) as RecoveryAction.WaitForSignal
            assertTrue(wait.retry.resetProviderBreakers)
            assertFalse("Cache audio di disk tidak boleh dihapus", wait.retry.evictAudioDiskCache)
            assertTrue(policy.isAwaitingNetworkRecovery)
            wait.retry.delayMs
        }
        assertEquals(MupaPlaybackRecoveryPolicy.SIGNAL_RETRY_DELAYS_MS, delays)
        assertTrue(delays.sum() in 240_000L..360_000L)

        assertTrue(policy.fail(FailureClass.DNS) is RecoveryAction.TerminalFailure)
        assertFalse(policy.isAwaitingNetworkRecovery)
    }

    @Test
    fun `network callback while probing resumes immediately`() {
        val policy = policy()
        repeat(3) { policy.fail(FailureClass.CONNECT) }
        assertTrue(policy.onNetworkRestored(playWhenReady = true, isSuppressed = false))
    }

    @Test
    fun `pausing or skipping stops the wait`() {
        val policy = policy()
        repeat(3) { policy.fail(FailureClass.CONNECT) }
        policy.onUserPause()
        assertFalse(policy.isAwaitingNetworkRecovery)

        repeat(3) { policy.fail(FailureClass.CONNECT, "u") }
        policy.onUserManualPlayOrSkip("v")
        assertFalse(policy.isAwaitingNetworkRecovery)
    }

    @Test
    fun `source errors still give up and end the network wait`() {
        val policy = policy()
        repeat(3) { policy.fail(FailureClass.DNS) }
        assertTrue(policy.isAwaitingNetworkRecovery)
        policy.fail(FailureClass.HTTP_404)
        assertTrue(policy.fail(FailureClass.HTTP_404) is RecoveryAction.TerminalFailure)
        assertFalse(policy.isAwaitingNetworkRecovery)
    }

    @Test
    fun `resolver failures caused by the network are not treated as a missing song`() {
        val policy = policy()
        fun wrap(e: Throwable) = IOException("Gagal menyelesaikan stream untuk x: ${e.message}", e)
        assertEquals(FailureClass.READ_TIMEOUT, policy.classify(wrap(StreamingError.Network("budget"))))
        assertEquals(FailureClass.READ_TIMEOUT, policy.classify(wrap(StreamingError.CircuitOpen("innertube"))))
        assertEquals(FailureClass.DNS, policy.classify(wrap(StreamingError.Network("io", UnknownHostException("h")))))
        assertEquals(FailureClass.OTHER, policy.classify(wrap(StreamingError.Unavailable())))
    }
}
