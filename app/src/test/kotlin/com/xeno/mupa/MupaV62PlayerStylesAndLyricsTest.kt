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
}
