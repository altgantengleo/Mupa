package com.xeno.mupa.playback

import com.xeno.mupa.streaming.api.StreamingError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class MupaMissingSongSkipperTest {
    private val skipper = MupaMissingSongSkipper()

    private fun skip(notFound: Boolean = true, online: Boolean = true, heard: Boolean = false, next: Boolean = true) =
        skipper.shouldSkip(notFound, online, heard, next)

    @Test
    fun `three missing songs are skipped, the fourth stops the queue`() {
        assertEquals(listOf(true, true, true, false), List(4) { skip() })
        assertTrue("Coba lagi mulai menghitung dari awal", skip())
    }

    @Test
    fun `a song that plays resets the count`() {
        repeat(3) { skip() }
        skipper.onSongPlaying()
        assertTrue(skip())
    }

    @Test
    fun `other failures, bad network, heard songs and the last song are never skipped`() {
        assertFalse(skip(notFound = false))
        assertFalse(skip(online = false))
        assertFalse(skip(heard = true))
        assertFalse(skip(next = false))
        assertEquals(listOf(true, true, true), List(3) { skip() })
    }

    @Test
    fun `only a source that has no such song counts as missing`() {
        val policy = MupaPlaybackRecoveryPolicy()
        assertTrue(policy.isSongNotFound(IOException("gagal", StreamingError.Unavailable("tidak ada"))))
        assertFalse(policy.isSongNotFound(IOException("gagal", StreamingError.Network("timeout"))))
        assertFalse(policy.isSongNotFound(IOException("gagal", StreamingError.BotCheck())))
        assertFalse(policy.isSongNotFound(IOException("gagal")))
    }
}
