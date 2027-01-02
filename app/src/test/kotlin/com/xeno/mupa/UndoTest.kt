package com.xeno.mupa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.ui.player.MupaPlayerUiState
import com.xeno.mupa.ui.player.RemovedQueueItem
import com.xeno.mupa.ui.player.withRestored
import com.xeno.mupa.ui.undo.MupaUndo
import com.xeno.mupa.ui.undo.MupaUndoHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class UndoTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val songs = ('a'..'e').map { song(it.toString()) }

    private fun song(id: String) =
        Track(id = id, title = "Lagu $id", artistName = "Artis $id", durationMs = 200_000L, sourceType = AudioSourceType.STREAMING)

    private fun undo() = MupaUndo.undo(MupaUndo.offer.value!!)

    @Test
    fun favorites_returnToTheirOldPlace_andOnlyOnce() {
        val repo = FavoritesRepository(File.createTempFile("fav", ".json").also { it.delete() }, null)
        repo.addFavoritesBatch(songs)

        repo.removeFavoritesBatch(setOf("b", "d"))
        assertEquals(listOf("a", "c", "e"), repo.favorites.value.map { it.id })
        undo()
        assertEquals(songs.map { it.id }, repo.favorites.value.map { it.id })

        repo.toggleFavorite(songs[2])
        val offer = MupaUndo.offer.value!!
        repo.toggleFavorite(songs[2])
        MupaUndo.undo(offer)
        assertEquals(5, repo.favorites.value.size)
        assertNull(MupaUndo.offer.value)
    }

    @Test
    fun playlistSong_returnsToItsOldPlace() {
        val store = UserPlaylistStore(ApplicationProvider.getApplicationContext())
        val id = store.createPlaylistWithTracks("Uji", AudioSourceType.STREAMING, songs)!!.id
        fun ids() = store.playlists.value.first { it.id == id }.tracks.map { it.id }

        store.removeTrackFromPlaylist(id, "c")
        assertEquals(listOf("a", "b", "d", "e"), ids())
        undo()
        assertEquals(songs.map { it.id }, ids())
    }

    @Test
    fun deletedPlaylist_returnsWithItsSongsAndPlace_andOnlyOnce() {
        val store = UserPlaylistStore(ApplicationProvider.getApplicationContext())
        val ids = listOf("Satu", "Dua", "Tiga").map { store.createPlaylistWithTracks(it, AudioSourceType.STREAMING, songs)!!.id }.reversed()
        fun shown() = store.playlists.value.filter { it.id in ids }

        store.deletePlaylist(ids[1])
        assertEquals(listOf(ids[0], ids[2]), shown().map { it.id })
        val offer = MupaUndo.offer.value!!
        MupaUndo.undo(offer)
        MupaUndo.undo(offer)
        assertEquals(ids, shown().map { it.id })
        assertEquals(songs, shown()[1].tracks)

        store.deletePlaylist("tidak-ada")
        assertNull(MupaUndo.offer.value)
    }

    @Test
    fun removedCollection_returnsToItsOldPlace() {
        val store = UserPlaylistStore(ApplicationProvider.getApplicationContext())
        val ids = listOf("alb_1", "alb_2", "alb_3")
        ids.reversed().forEach { store.toggleSaveCollection(it, "Album $it", "Tulus", null, "Album", "2022", songs) }
        fun shown() = store.savedCollections.value.map { it.id }.filter { it in ids }

        store.removeSavedCollection("alb_2")
        assertEquals(listOf("alb_1", "alb_3"), shown())
        undo()
        assertEquals(ids, shown())
    }

    @Test
    fun queueSong_returnsWithoutChangingWhatIsPlaying() {
        val without = songs.filterNot { it.id == "b" }
        val removed = RemovedQueueItem(songs[1], 1, 1, wasManual = false, wasSmartPick = false, without.mapTo(HashSet()) { it.id })
        val state = MupaPlayerUiState(queue = without, originalQueueOrder = without, currentIndex = 2, currentTrack = songs[3])

        val back = state.withRestored(removed)!!
        assertEquals(songs, back.queue)
        assertEquals(songs, back.originalQueueOrder)
        assertEquals("d", back.queue[back.currentIndex].id)

        assertNull("sudah kembali", back.withRestored(removed))
        assertNull("antrean sudah diganti", state.copy(queue = listOf(song("x"), song("y"))).withRestored(removed))
    }

    @Test
    fun queueSong_addedByHand_countsAsManualAgain() {
        val without = songs.filterNot { it.id == "b" }
        val removed = RemovedQueueItem(songs[1], 1, 1, wasManual = true, wasSmartPick = false, without.mapTo(HashSet()) { it.id })
        val state = MupaPlayerUiState(queue = without, originalQueueOrder = without, currentIndex = 0, currentTrack = songs[0], manualQueueCount = 1)
        assertEquals(2, state.withRestored(removed)!!.manualQueueCount)
    }

    @Test
    fun pill_showsAndUndoes() {
        var undone = 0
        composeRule.setContent { MupaTheme { MupaUndoHost() } }
        MupaUndo.offer("Dihapus dari antrean") { undone++ }
        composeRule.onNodeWithText("Dihapus dari antrean").assertIsDisplayed()
        composeRule.onNodeWithText("Urungkan").performClick()
        composeRule.waitForIdle()
        assertEquals(1, undone)
        assertTrue(MupaUndo.offer.value == null)
    }
}
