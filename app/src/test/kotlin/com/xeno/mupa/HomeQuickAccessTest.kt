package com.xeno.mupa

import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.ui.screens.HomeUiState
import com.xeno.mupa.ui.screens.quickAccessTracks
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeQuickAccessTest {
    private fun song(id: String) = Track(id = id, title = "Lagu $id", artistName = "Artis $id")
    private fun songs(vararg ids: String) = ids.map(::song)

    /** Bug pemilik: lagu berikutnya baru muncul di grid setelah lagunya diganti lagi. */
    @Test
    fun theSongPlayingNow_isFirstInTheGrid() {
        val state = HomeUiState(recentlyPlayedTracks = songs("g", "f", "e", "d", "c", "b", "a"))
        assertEquals(listOf("g", "f", "e", "d", "c", "b"), quickAccessTracks(state, songs("g")).map { it.id })
    }

    @Test
    fun aShortHistory_isFilled_withoutRepeatingTheHeroOrItself() {
        val state = HomeUiState(
            recentlyPlayedTracks = songs("a", "b"),
            onRepeatTracks = songs("b", "c", "hero"),
            mixHero = Playlist(id = "mix", title = "Mix", tracks = songs("hero", "d", "e", "f", "g")),
        )
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), quickAccessTracks(state, songs("hero")).map { it.id })
    }
}
