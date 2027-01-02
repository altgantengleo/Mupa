package com.xeno.mupa

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.ui.screens.LibraryFilterChip
import com.xeno.mupa.ui.screens.LibraryScreen
import com.xeno.mupa.ui.screens.LibrarySort
import com.xeno.mupa.ui.screens.LibraryUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Kepala Pustaka: cari yang melebar, lembar tambah, dan lembar urutkan yang terjangkau dari tiap tab. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h1400dp-xhdpi")
class LibraryHeaderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun song(n: Int, album: String? = null) =
        Track(id = "t$n", title = "Lagu $n", artistName = "Nada Pagi", albumTitle = album, durationMs = 180_000L)

    private var state by mutableStateOf(
        LibraryUiState(
            activeSource = AudioSourceType.STREAMING,
            isLoading = false,
            isGridView = false,
            tracks = listOf(song(1, "Kopi Dingin"), song(2)),
            offlineTracks = listOf(song(1, "Kopi Dingin")),
            offlineTrackIds = setOf("t1"),
            userPlaylists = listOf(MupaUserPlaylist("pl", "Jalan Malam", AudioSourceType.STREAMING, 1L, listOf(song(1)))),
        ),
    )
    private val created = mutableListOf<String>()

    private fun show() {
        rule.setContent {
            MupaTheme {
                LibraryScreen(
                    uiState = state,
                    stripArtistName = true,
                    currentPlayingTrackId = null,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
                    onSwitchSource = {}, onOpenCategory = {}, onCloseCategory = {},
                    onSelectSort = { state = state.copy(sort = it) },
                    onSetFavoritesOnly = { state = state.copy(favoritesOnlyInList = it) },
                    onImportLocalFiles = {}, onImportLocalFolder = {}, onRescanFolders = {}, onRemoveLocalTrack = {},
                    onToggleFavoriteTrack = {}, onRetry = {}, onPlayTrack = { _, _ -> },
                    onCreatePlaylist = { created += it },
                    onSelectFilterChip = { state = state.copy(activeFilter = it) },
                    onToggleGridView = { state = state.copy(isGridView = !state.isGridView) },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun press(label: String) {
        rule.onNodeWithContentDescription(label).performClick()
        rule.waitForIdle()
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performClick()
        rule.waitForIdle()
    }

    @Test
    fun `mencari menutup saringan dan kembali lagi`() {
        show()
        rule.onNodeWithText("Semua").assertIsDisplayed()
        press("Cari di pustaka")
        rule.onNodeWithTag("library_search_field").assertIsFocused().performTextInput("malam")
        rule.waitForIdle()
        rule.onNodeWithText("Semua").assertDoesNotExist()
        rule.onNodeWithText("Jalan Malam").assertIsDisplayed()
        rule.onNodeWithText("Lagu 2").assertDoesNotExist()
        press("Tutup pencarian")
        rule.onNodeWithTag("library_search_field").assertDoesNotExist()
        rule.onNodeWithText("Semua").assertIsDisplayed()
        press("Cari di pustaka")
        rule.onNodeWithTag("library_search_field").assertExists()
        rule.onNodeWithText("malam").assertDoesNotExist()
    }

    @Test
    fun `tombol kembali menutup pencarian dulu`() {
        state = state.copy(activeFilter = LibraryFilterChip.SONGS)
        show()
        press("Cari di pustaka")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag("library_search_field").assertDoesNotExist()
        assertEquals(LibraryFilterChip.SONGS, state.activeFilter)
    }

    @Test
    fun `membuat playlist perlu nama`() {
        show()
        press("Buat playlist baru")
        rule.onNodeWithText("Buat").assertIsNotEnabled()
        rule.onNodeWithText("Playlist Pintar").assertExists()
        rule.onNodeWithText("Impor dari tautan").assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("  Hujan ")
        rule.waitForIdle()
        tap("Buat")
        assertEquals(listOf("Hujan"), created)
        rule.onNodeWithText("Playlist Baru").assertDoesNotExist()
    }

    @Test
    fun `impor dari tautan membuka kolomnya sesudah lembar turun`() {
        show()
        press("Buat playlist baru")
        tap("Impor dari tautan")
        rule.onNodeWithText("Playlist Baru").assertDoesNotExist()
        rule.onNodeWithText("Tempel tautan playlist atau album yang bisa dibuka umum. Tidak perlu masuk akun.").assertExists()
    }

    @Test
    fun `urutan terjangkau dari tiap tab dan hanya menawarkan yang berpengaruh`() {
        show()
        for (chip in LibraryFilterChip.entries - LibraryFilterChip.FOLDERS) {
            state = state.copy(activeFilter = chip)
            rule.waitForIdle()
            press("Urutkan dan tampilan")
            rule.onNodeWithText("A–Z").assertExists()
            if (chip in setOf(LibraryFilterChip.SONGS, LibraryFilterChip.DOWNLOADS)) {
                rule.onNodeWithText("Petak").assertDoesNotExist()
            } else {
                rule.onNodeWithText("Petak").assertExists()
            }
            if (chip in setOf(LibraryFilterChip.PLAYLISTS, LibraryFilterChip.DOWNLOADS)) {
                rule.onNodeWithText("Hanya favorit").assertDoesNotExist()
            } else {
                rule.onNodeWithText("Hanya favorit").assertExists()
            }
            dismissSheet()
        }
    }

    @Test
    fun `urutan, petak, dan favorit langsung berlaku`() {
        show()
        press("Urutkan dan tampilan")
        tap("A–Z")
        tap("Petak")
        tap("Hanya favorit")
        assertEquals(LibrarySort.TITLE_ASC, state.sort)
        assertEquals(true, state.isGridView)
        assertEquals(true, state.favoritesOnlyInList)
        tap("Petak")
        assertEquals("petak yang sudah terpilih tidak berbalik", true, state.isGridView)
    }

    /** Saringan favorit bisa mengosongkan daftarnya; tombol untuk mematikannya tidak boleh ikut hilang. */
    @Test
    fun `saringan favorit yang mengosongkan daftar tetap bisa dimatikan`() {
        state = state.copy(activeFilter = LibraryFilterChip.ALBUMS, favoritesOnlyInList = true)
        show()
        rule.onNodeWithText("0 album").assertIsDisplayed()
        press("Urutkan dan tampilan")
        tap("Hanya favorit")
        rule.onNodeWithText("1 album").assertExists()
    }

    private fun dismissSheet() {
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).onFirst().performSemanticsAction(SemanticsActions.Dismiss)
        rule.waitForIdle()
        rule.onNodeWithText("Urutkan & tampilan").assertDoesNotExist()
    }
}
