package com.xeno.mupa

import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.ui.player.MupaLyricsStagger
import com.xeno.mupa.ui.player.computeCascadeOffsetDp
import com.xeno.mupa.ui.player.findActiveLyricIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MupaV62PlayerStylesAndLyricsTest {

    @Test
    fun fullPlayerStylesIncludeVinylAndCassetteWithSafeMigration() {
        assertEquals(4, FullPlayerStyle.entries.size)
        assertEquals(FullPlayerStyle.VINYL_TURNTABLE, FullPlayerStyle.fromPersistedName("VINYL_TURNTABLE"))
        assertEquals(FullPlayerStyle.CASSETTE_DECK, FullPlayerStyle.fromPersistedName("CASSETTE_DECK"))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName("MUPA_MINIMAL"))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName(null))
    }

    @Test
    fun backupCodecRoundTripsNewFullPlayerStyles() {
        for (style in listOf(FullPlayerStyle.VINYL_TURNTABLE, FullPlayerStyle.CASSETTE_DECK)) {
            val json = MupaBackupCodec.exportJson(
                preferences = UserPreferences(fullPlayerStyle = style),
                eqPreset = EqPreset.FLAT,
                eqGainsDb = EqPreset.FLAT.gainsDb,
            )
            val restored = MupaBackupCodec.importJson(json).getOrThrow()
            assertEquals(style, restored.preferences.fullPlayerStyle)
        }
    }

    @Test
    fun lyricsSpringCascadeImpulseDecaysAndSettlesCleanly() {
        val peak = computeCascadeOffsetDp(distance = 0, elapsedSec = 0.01f, direction = 1)
        assertTrue("Expected non-zero initial cascade impulse, got $peak", abs(peak) > 2f)
        val settled = computeCascadeOffsetDp(distance = 0, elapsedSec = 0.65f, direction = 1)
        assertEquals(0f, settled, 0.0001f)
        val farLine = computeCascadeOffsetDp(distance = 9, elapsedSec = 0.05f, direction = 1)
        assertEquals(0f, farLine, 0.0001f)

        val stagger = MupaLyricsStagger()
        val t0 = 1_000_000_000L
        stagger.onActiveIndexChanged(newIndex = 5, nowNanos = t0)
        assertTrue(!stagger.isSettled(t0 + 50_000_000L))
        assertTrue(stagger.isSettled(t0 + 900_000_000L))
    }

    @Test
    fun miniLyricsTickerFindsCorrectActiveLineIndex() {
        val lines = listOf(
            LyricsLine(timestampMs = 5_000L, text = "Line 1"),
            LyricsLine(timestampMs = 12_000L, text = "Line 2"),
            LyricsLine(timestampMs = 20_000L, text = "Line 3"),
        )
        assertEquals(-1, findActiveLyricIndex(lines, 1_000L))
        assertEquals(0, findActiveLyricIndex(lines, 6_500L))
        assertEquals(1, findActiveLyricIndex(lines, 12_000L))
        assertEquals(2, findActiveLyricIndex(lines, 30_000L))
    }
}
