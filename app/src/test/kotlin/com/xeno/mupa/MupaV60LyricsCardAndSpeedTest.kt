package com.xeno.mupa

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.ui.player.AudioSpeedPitchPreset
import com.xeno.mupa.ui.player.MupaLyricsCardHelper
import com.xeno.mupa.ui.screens.SearchUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV60LyricsCardAndSpeedTest {

    @Test
    fun lyricsCardHelperLimitsSelectionToFiveAndBuildsSortedSnippetWithExtras() {
        val lines = (0..7).map { i -> LyricsLine(timestampMs = i * 2_000L, text = "Baris $i") }
        val extras = (0..7).map { i -> "Arti $i" }

        var selected = setOf(2)
        selected = MupaLyricsCardHelper.toggleLineSelection(selected, 0)
        selected = MupaLyricsCardHelper.toggleLineSelection(selected, 4)
        selected = MupaLyricsCardHelper.toggleLineSelection(selected, 6)
        selected = MupaLyricsCardHelper.toggleLineSelection(selected, 7)
        assertEquals(5, selected.size)

        // Menambah baris ke-6 otomatis menggantikan indeks terkecil agar tetap max 5 baris
        selected = MupaLyricsCardHelper.toggleLineSelection(selected, 5)
        assertEquals(5, selected.size)
        assertFalse(0 in selected)
        assertTrue(5 in selected)

        val snippet = MupaLyricsCardHelper.buildSelectedSnippet(lines, selected, extras)
        assertEquals(5, snippet.size)
        assertEquals("Baris 2" to "Arti 2", snippet.first())
        assertEquals("Baris 7" to "Arti 7", snippet.last())
    }

    @Test
    fun speedAndPitchPresetsHaveValidRanges() {
        assertEquals(1.00f, AudioSpeedPitchPreset.NORMAL.speed, 0.001f)
        assertEquals(1.00f, AudioSpeedPitchPreset.NORMAL.pitch, 0.001f)
        assertTrue(AudioSpeedPitchPreset.SLOWED.speed < 1.0f)
        assertTrue(AudioSpeedPitchPreset.SLOWED.pitch < 1.0f)
        assertTrue(AudioSpeedPitchPreset.NIGHTCORE.speed > 1.0f)
        assertTrue(AudioSpeedPitchPreset.NIGHTCORE.pitch > 1.0f)
    }

    @Test
    fun searchSpotifyOnlyFilterKeepsOnlySpotifyCatalogEntries() {
        val state = SearchUiState(
            query = "blue",
            isSpotifyConnected = true,
            spotifyOnlyFilter = true,
            results = listOf(
                Track(id = "sp_1", title = "blue", artistName = "yung kai"),
                Track(id = "dz_2", title = "blue", artistName = "yung kai"),
            ),
            artists = listOf(
                Artist(id = "sp_art_1", name = "yung kai"),
                Artist(id = "dz_art_2", name = "yung kai"),
            ),
        )
        val filtered = state.filteredForDisplay()
        assertEquals(1, filtered.results.size)
        assertEquals("sp_1", filtered.results[0].id)
        assertEquals(1, filtered.artists.size)
        assertEquals("sp_art_1", filtered.artists[0].id)
    }

    @Test
    fun curatedAutoEqContainsOppoEncoBuds3ProAndMatchesBluetoothName() {
        val suggestions = com.xeno.mupa.data.audio.AutoEqRepository
            .findCuratedSuggestionsForDevice("OPPO Enco Buds3 Pro")
        assertEquals(3, suggestions.size)
        assertTrue(suggestions.any { it.name.contains("OPPO Enco Buds 3 Pro", ignoreCase = true) })
        assertTrue(suggestions.all { it.relativePath.startsWith("curated/") })
    }

    @Test
    fun studioSpeedPitchBadgeMatchesPresetsAndCustomValues() {
        assertEquals(null, com.xeno.mupa.ui.player.formatStudioSpeedPitchBadge(1.0f, 1.0f))
        assertEquals("Slowed", com.xeno.mupa.ui.player.formatStudioSpeedPitchBadge(0.85f, 0.88f))
        assertEquals("Dreamy", com.xeno.mupa.ui.player.formatStudioSpeedPitchBadge(0.92f, 0.94f))
        assertEquals("Nightcore", com.xeno.mupa.ui.player.formatStudioSpeedPitchBadge(1.20f, 1.15f))
        assertEquals("1.25×", com.xeno.mupa.ui.player.formatStudioSpeedPitchBadge(1.25f, 1.0f))
        assertEquals("Nada 0.88×", com.xeno.mupa.ui.player.formatStudioSpeedPitchBadge(1.0f, 0.88f))
    }
}
