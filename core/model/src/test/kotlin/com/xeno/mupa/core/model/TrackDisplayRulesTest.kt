package com.xeno.mupa.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackDisplayRulesTest {
    private fun shown(title: String, artist: String = "MXZI") =
        TrackDisplayRules.formatTrack(Track(id = "1", title = title, artistName = artist), stripArtistName = true).title

    @Test
    fun versionsOfOneSong_lookDifferent() {
        val versions = listOf(
            "LALALA PIPIPI",
            "LALALA PIPIPI (Slowed)",
            "LALALA PIPIPI (Sped Up)",
            "LALALA PIPIPI (Slowed + Reverb)",
            "LALALA PIPIPI - Slowed",
            "LALALA PIPIPI [Nightcore]",
            "LALALA PIPIPI (Official Live Video)",
            "LALALA PIPIPI (Acoustic Video)",
        )
        assertEquals(versions, versions.map { shown(it) })
    }

    @Test
    fun uploadNotes_areStillRemoved() {
        assertEquals("blue", shown("blue (Official Music Video) [HD]"))
        assertEquals("blue (Slowed)", shown("blue (Slowed) [Official Audio]"))
        assertEquals("Bertaut", shown("Nadin Amizah - Bertaut (Official Audio)", "Nadin Amizah"))
        assertEquals("Alive", shown("Alive (Official Video from Alive)"))
        assertEquals("Hype Boy", shown("Hype Boy (Live Clip)"))
        assertEquals("Hype Boy", shown("Hype Boy - Color Coded Lyrics"))
    }

    @Test
    fun lyricsAreSearched_withoutTheSpeedNote() {
        listOf("blue (Slowed)", "blue - slowed + reverb", "blue [Nightcore] (Official Audio)", "blue (slowed + reverb)")
            .forEach { assertEquals(it, "blue", TrackDisplayRules.cleanTitleForLyrics(it)) }
    }
}
