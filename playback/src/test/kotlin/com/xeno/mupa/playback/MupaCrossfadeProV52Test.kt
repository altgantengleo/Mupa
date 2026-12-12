package com.xeno.mupa.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaCrossfadeProV52Test {

    @Test
    fun `MupaJointDeckLevel ducks both overlapping loud decks under 0_85 ceiling`() {
        MupaJointDeckLevel.reset()
        val now = 10_000L
        val duckOut1 = MupaJointDeckLevel.publishAndComputeDuckGain(MixDeckRole.OUTGOING, 0.78f, now)
        assertEquals(1f, duckOut1, 0.001f)

        // Incoming deck also hits 0.78 -> combined sqrt(0.78^2 + 0.78^2) = 1.103 > 0.85 -> ducks cleanly!
        val duckIn = MupaJointDeckLevel.publishAndComputeDuckGain(MixDeckRole.INCOMING, 0.78f, now + 10L)
        assertTrue("Expected duck < 0.80, got $duckIn", duckIn in 0.74f..0.79f)

        // Stale partner (>300ms) is ignored so single deck returns to full 1.0
        val afterStale = MupaJointDeckLevel.publishAndComputeDuckGain(MixDeckRole.INCOMING, 0.78f, now + 500L)
        assertEquals(1f, afterStale, 0.001f)
    }

    @Test
    fun `computeUnityCappedGains preserves analytical headroom across entire fade curve`() {
        for (step in 0..20) {
            val p = step / 20f
            val (outG, inG) = MupaCrossfadeConfig.computeUnityCappedGains(p)
            assertTrue("Sum > 1 at p=$p", outG + inG <= 1.0001f)
            assertTrue("Energy^2 > 1 at p=$p", outG * outG + inG * inG <= 1.0001f)
        }
    }

    @Test
    fun `isGaplessSameAlbumTransition detects continuous album pairs and allows crossfade on quiet outro`() {
        assertTrue(
            MupaCrossfadeConfig.isGaplessSameAlbumTransition(
                currentAlbum = "After Hours",
                nextAlbum = "after hours",
                isOutroQuiet = false,
                nextIntroSilenceMs = 0L,
            ),
        )
        assertFalse(
            MupaCrossfadeConfig.isGaplessSameAlbumTransition(
                currentAlbum = "After Hours",
                nextAlbum = "After Hours",
                isOutroQuiet = true,
                nextIntroSilenceMs = 0L,
            ),
        )
        assertFalse(
            MupaCrossfadeConfig.isGaplessSameAlbumTransition(
                currentAlbum = "After Hours",
                nextAlbum = "Dawn FM",
                isOutroQuiet = false,
                nextIntroSilenceMs = 0L,
            ),
        )
    }

    @Test
    fun `userPlaybackParameters persists speed and pitch across crossfade clamping safely`() {
        try {
            MupaCrossfadeConfig.setUserPlaybackParameters(0.85f, 0.88f)
            val slowed = MupaCrossfadeConfig.getUserPlaybackParameters()
            assertEquals(0.85f, slowed.speed, 0.001f)
            assertEquals(0.88f, slowed.pitch, 0.001f)

            MupaCrossfadeConfig.setUserPlaybackParameters(3.5f, 0.1f)
            val clamped = MupaCrossfadeConfig.getUserPlaybackParameters()
            assertEquals(2.0f, clamped.speed, 0.001f)
            assertEquals(0.75f, clamped.pitch, 0.001f)
        } finally {
            MupaCrossfadeConfig.setUserPlaybackParameters(1.0f, 1.0f)
        }
    }
}
