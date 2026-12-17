package com.xeno.mupa

import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.LyricsWord
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.ui.player.MupaLyricsStagger
import com.xeno.mupa.ui.player.canonicalDisplayText
import com.xeno.mupa.ui.player.computeCascadeOffsetDp
import com.xeno.mupa.ui.player.computeVinylDiscSpacingPx
import com.xeno.mupa.ui.player.stepCriticallyDampedCarousel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MupaV62PlayerStylesAndLyricsTest {

    @Test
    fun fullPlayerStylesIncludeVinylWithSafeMigration() {
        assertEquals(3, FullPlayerStyle.entries.size)
        assertEquals(
            listOf(
                FullPlayerStyle.MUPA_AURA,
                FullPlayerStyle.FULL_BLEED,
                FullPlayerStyle.VINYL_TURNTABLE,
            ),
            FullPlayerStyle.entries,
        )
        assertEquals(FullPlayerStyle.VINYL_TURNTABLE, FullPlayerStyle.fromPersistedName("VINYL_TURNTABLE"))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName("CASSETTE_DECK"))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName("MUPA_MINIMAL"))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName(null))
    }

    @Test
    fun backupCodecRoundTripsVinylFullPlayerStyle() {
        val json = MupaBackupCodec.exportJson(
            preferences = UserPreferences(fullPlayerStyle = FullPlayerStyle.VINYL_TURNTABLE),
            eqPreset = EqPreset.FLAT,
            eqGainsDb = EqPreset.FLAT.gainsDb,
        )
        val restored = MupaBackupCodec.importJson(json).getOrThrow()
        assertEquals(FullPlayerStyle.VINYL_TURNTABLE, restored.preferences.fullPlayerStyle)
    }

    @Test
    fun lyricsSpringCascadeImpulseDecaysAndSettlesCleanly() {
        val startAtZero = computeCascadeOffsetDp(distance = 0, elapsedSec = 0f, direction = 1)
        assertEquals(0f, startAtZero, 0.0001f)
        val peak = computeCascadeOffsetDp(distance = 0, elapsedSec = 0.085f, direction = 1)
        assertTrue("Expected smooth ~3.6dp cascade peak, got $peak", abs(peak) in 3.2f..3.7f)
        val settled = computeCascadeOffsetDp(distance = 0, elapsedSec = 0.65f, direction = 1)
        assertEquals(0f, settled, 0.0001f)
        val farLine = computeCascadeOffsetDp(distance = 9, elapsedSec = 0.085f, direction = 1)
        assertEquals(0f, farLine, 0.0001f)

        val stagger = MupaLyricsStagger()
        val t0 = 1_000_000_000L
        stagger.onActiveIndexChanged(newIndex = 5, nowNanos = t0)
        assertTrue(!stagger.isSettled(t0 + 50_000_000L))
        assertTrue(stagger.isSettled(t0 + 900_000_000L))
    }

    @Test
    fun canonicalDisplayTextFormatsPlainAndWordSyncedLinesDeterministically() {
        val plainLine = LyricsLine(
            timestampMs = 5_000L,
            text = "Plain lyrics line without word timings",
        )
        assertEquals("Plain lyrics line without word timings", plainLine.canonicalDisplayText())

        val spacedWordsLine = LyricsLine(
            timestampMs = 10_000L,
            text = "fallback text",
            wordTimings = listOf(
                LyricsWord(startMs = 10_000L, endMs = 10_400L, text = "Hello"),
                LyricsWord(startMs = 10_400L, endMs = 10_900L, text = "world"),
                LyricsWord(startMs = 10_900L, endMs = 11_300L, text = "tonight"),
            ),
        )
        assertEquals("Hello world tonight", spacedWordsLine.canonicalDisplayText())

        val attachedWordsLine = LyricsLine(
            timestampMs = 15_000L,
            text = "fallback text",
            wordTimings = listOf(
                LyricsWord(startMs = 15_000L, endMs = 15_300L, text = "Don"),
                LyricsWord(startMs = 15_300L, endMs = 15_500L, text = "'t", attachToPrevious = true),
                LyricsWord(startMs = 15_500L, endMs = 15_900L, text = "stop"),
                LyricsWord(startMs = 15_900L, endMs = 16_000L, text = "!", attachToPrevious = true),
            ),
        )
        assertEquals("Don't stop!", attachedWordsLine.canonicalDisplayText())
    }

    @Test
    fun vinylCarouselCriticallyDampedSpringConvergesWithoutOvershootAndCapsHitchDt() {
        var pos = 0f
        var vel = 0f
        val target = 1f
        // Simulate 72 frames at 120 Hz (0.6 sec): must converge cleanly to 1.0f with 0 overshoot
        repeat(72) {
            val (nextPos, nextVel) = stepCriticallyDampedCarousel(
                position = pos,
                velocity = vel,
                target = target,
                dtSec = 1f / 120f,
            )
            assertTrue("Vinyl carousel must not overshoot target ($nextPos)", nextPos <= target + 0.0005f)
            pos = nextPos
            vel = nextVel
        }
        assertEquals(1f, pos, 0.01f)

        // Long GC hitch frame (0.5s) must be clamped to max frame step (1/60s) so record never teleports
        val (hitchPos, _) = stepCriticallyDampedCarousel(
            position = 0f,
            velocity = 0f,
            target = 1f,
            dtSec = 0.5f,
        )
        assertTrue("Long hitch frame must clamp step instead of teleporting ($hitchPos)", hitchPos in 0.015f..0.25f)
    }

    @Test
    fun vinylDiscSpacingClearsViewportEdgesCleanly() {
        val viewportW = 1080f
        val centerX = viewportW * 0.14f
        val radius = viewportW * 1.24f * 0.5f
        val spacing = computeVinylDiscSpacingPx(viewportW, centerX, radius)
        // Neighbor disc at centerX + spacing must have its left edge past viewportW
        assertTrue("Right neighbor disc must rest off-screen (spacing=$spacing)", (centerX + spacing - radius) > viewportW)
    }
}
