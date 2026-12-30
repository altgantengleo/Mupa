package com.xeno.mupa.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class MupaRecoveryForegroundHoldTest {
    private val hold = MupaRecoveryForegroundHold(maxHoldMs = 600_000L)

    private fun remaining(
        now: Long,
        state: Int = Player.STATE_IDLE,
        play: Boolean = true,
        pending: Boolean = true,
    ) = hold.remainingMs(play, state, pending, now)

    @Test
    fun `idle player waiting for recovery is held`() {
        assertEquals(600_000L, remaining(now = 1_000L))
        assertEquals(590_000L, remaining(now = 11_000L))
    }

    @Test
    fun `hold is released once the limit is reached and stays released while still offline`() {
        remaining(now = 0L)
        assertEquals(0L, remaining(now = 600_000L))
        assertEquals(0L, remaining(now = 900_000L))
    }

    @Test
    fun `retry that buffers does not restart the limit`() {
        remaining(now = 0L)
        assertEquals(0L, remaining(now = 200_000L, state = Player.STATE_BUFFERING))
        assertEquals(0L, remaining(now = 210_000L, state = Player.STATE_BUFFERING, pending = false))
        assertEquals(300_000L, remaining(now = 300_000L))
    }

    @Test
    fun `playback that resumed gives the next outage a full limit`() {
        remaining(now = 0L)
        assertEquals(0L, remaining(now = 500_000L, state = Player.STATE_READY))
        assertEquals(600_000L, remaining(now = 700_000L))
    }

    @Test
    fun `user pause, finished recovery and end of queue are never held`() {
        assertEquals(0L, remaining(now = 0L, play = false))
        assertEquals(0L, remaining(now = 0L, pending = false))
        assertEquals(0L, remaining(now = 0L, state = Player.STATE_ENDED))
    }
}
