package com.xeno.mupa

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.navigation.LocalIsPlayerOpen
import com.xeno.mupa.ui.collection.CollectionPageState
import com.xeno.mupa.ui.collection.LocalCollectionPage
import com.xeno.mupa.ui.collection.collectionSummary
import com.xeno.mupa.ui.collection.coverPictures
import com.xeno.mupa.ui.collection.fliesToPage
import com.xeno.mupa.ui.collection.rememberCollectionPageState
import com.xeno.mupa.ui.screens.LibraryFilterChip
import com.xeno.mupa.ui.screens.LibraryScreen
import com.xeno.mupa.ui.screens.LibraryUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Halaman playlist dan album di Pustaka: cara membukanya, isinya, dan jalan kembalinya. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h1400dp-xhdpi")
class CollectionPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun song(n: Int, album: String? = null, artist: String = "Nada Pagi") =
        Track(id = "t$n", title = "Lagu $n", artistName = artist, albumTitle = album, durationMs = 180_000L, artworkUrl = "https://x/$n.jpg")

    private val playlist = MupaUserPlaylist("pl_malam", "Jalan Malam", AudioSourceType.STREAMING, 1L, listOf(song(1), song(2), song(3)))
    private val saved = MupaSavedCollection(id = "alb_1", title = "Arah Pulang", subtitle = "Tiga Arah", releaseYear = "2022", tracks = listOf(song(4), song(5)))
    private var state by mutableStateOf(
        LibraryUiState(
            activeSource = AudioSourceType.STREAMING,
            isLoading = false,
            isGridView = false,
            tracks = listOf(song(6, "Kopi Dingin"), song(7, "Kopi Dingin"), song(8)),
            userPlaylists = listOf(playlist),
            savedCollections = listOf(saved),
        ),
    )
    private var isPlayerOpen by mutableStateOf(false)
    private val played = mutableListOf<Int>()
    private val calls = mutableListOf<String>()
    private val dispatcher get() = rule.activity.onBackPressedDispatcher

    private fun show() {
        rule.setContent {
            CompositionLocalProvider(LocalIsPlayerOpen provides { isPlayerOpen }) {
                MupaTheme {
                    LibraryScreen(
                        uiState = state,
                        stripArtistName = true,
                        currentPlayingTrackId = null,
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
                        onSwitchSource = {}, onOpenCategory = {}, onCloseCategory = {}, onSelectSort = {}, onSetFavoritesOnly = {},
                        onImportLocalFiles = {}, onImportLocalFolder = {}, onRescanFolders = {}, onRemoveLocalTrack = {},
                        onToggleFavoriteTrack = {}, onCreatePlaylist = {}, onRetry = {},
                        onPlayTrack = { list, i -> played += list[i].id.drop(1).toInt() },
                        onRenamePlaylist = { id, name -> calls += "nama $id $name" },
                        onDeletePlaylist = { id ->
                            calls += "hapus $id"
                            state = state.copy(userPlaylists = emptyList())
                        },
                        onMoveTrackInPlaylist = { id, from, to -> calls += "pindah $id $from $to" },
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun tap(text: String) {
        rule.onAllNodes(hasText(text)).onFirst().performClick()
        rule.waitForIdle()
    }

    private fun press(label: String) {
        rule.onNodeWithContentDescription(label).performClick()
        rule.waitForIdle()
    }

    private fun isPageOpen() = rule.onAllNodes(hasTestTag("collection_list")).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `playlist membuka halamannya dan Pustaka di belakangnya diam`() {
        show()
        tap("Jalan Malam")
        rule.onNodeWithTag("collection_page").assertIsDisplayed()
        rule.onNodeWithText("3 lagu, 9 menit").assertIsDisplayed()
        rule.onNodeWithText("Lagu 2").assertIsDisplayed()
        rule.onNodeWithText("Koleksi Tersimpan").assertDoesNotExist()
        press("Kembali")
        assertFalse(isPageOpen())
        rule.onNodeWithText("Koleksi Tersimpan").assertIsDisplayed()
    }

    @Test
    fun `album dari lagu tersimpan membuka halaman, bukan memutar`() {
        show()
        tap("Kopi Dingin")
        assertTrue(isPageOpen())
        assertEquals(emptyList<Int>(), played)
        rule.onNodeWithText("2 lagu, 6 menit").assertIsDisplayed()
        tap("Lagu 7")
        assertEquals(listOf(7), played)
        assertTrue("memutar tidak menutup halamannya", isPageOpen())
    }

    @Test
    fun `album tersimpan menyebut artis dan tahunnya`() {
        show()
        tap("Arah Pulang")
        rule.onNodeWithText("Tiga Arah, 2022").assertIsDisplayed()
        rule.onNodeWithText("2 lagu, 6 menit").assertIsDisplayed()
        rule.onNodeWithContentDescription("Tambah lagu").assertDoesNotExist()
        press("Pilihan")
        rule.onNodeWithText("Hapus dari Pustaka").assertIsDisplayed()
        rule.onNodeWithText("Ubah nama").assertDoesNotExist()
    }

    @Test
    fun `nama playlist bisa diganti`() {
        show()
        tap("Jalan Malam")
        press("Pilihan")
        tap("Ubah nama")
        rule.onNode(hasSetTextAction()).performTextReplacement("Jalan Pagi")
        rule.waitForIdle()
        tap("Simpan")
        assertEquals(listOf("nama pl_malam Jalan Pagi"), calls)
    }

    @Test
    fun `menghapus playlist menutup halamannya`() {
        show()
        tap("Jalan Malam")
        press("Pilihan")
        tap("Hapus playlist")
        assertEquals(listOf("hapus pl_malam"), calls)
        assertFalse(isPageOpen())
    }

    @Test
    fun `playlist yang hilang dari luar tidak meninggalkan halaman kosong`() {
        show()
        tap("Jalan Malam")
        state = state.copy(userPlaylists = emptyList())
        rule.waitForIdle()
        assertFalse(isPageOpen())
    }

    @Test
    fun `mengatur urutan, lalu kembali menutup modenya dulu`() {
        show()
        tap("Jalan Malam")
        press("Pilihan")
        tap("Atur urutan lagu")
        rule.onAllNodes(hasContentDescription("Turunkan")).onFirst().performClick()
        assertEquals(listOf("pindah pl_malam 0 1"), calls)
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertTrue(isPageOpen())
        rule.onNodeWithContentDescription("Turunkan").assertDoesNotExist()
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(isPageOpen())
    }

    @Test
    fun `gerakan kembali bisa dibatalkan atau diteruskan`() {
        show()
        tap("Jalan Malam")
        fun event(amount: Float) = BackEventCompat(0f, 0f, amount, BackEventCompat.EDGE_LEFT)
        rule.runOnUiThread {
            dispatcher.dispatchOnBackStarted(event(0f))
            dispatcher.dispatchOnBackProgressed(event(0.6f))
        }
        rule.waitForIdle()
        rule.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        rule.waitForIdle()
        assertTrue(isPageOpen())
        rule.runOnUiThread {
            dispatcher.dispatchOnBackStarted(event(0f))
            dispatcher.dispatchOnBackProgressed(event(0.6f))
        }
        rule.waitForIdle()
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(isPageOpen())
    }

    /** Dulu tombol kembali di pemutar penuh malah menutup playlist di bawahnya. */
    @Test
    fun `selama pemutar penuh terbuka tombol kembali bukan milik halaman`() {
        show()
        tap("Jalan Malam")
        isPlayerOpen = true
        rule.waitForIdle()
        assertFalse(dispatcher.hasEnabledCallbacks())
        isPlayerOpen = false
        rule.waitForIdle()
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(isPageOpen())
    }

    @Test
    fun `tab album membuka halaman dari daftar maupun petak`() {
        state = state.copy(activeFilter = LibraryFilterChip.ALBUMS)
        show()
        tap("Kopi Dingin")
        assertTrue(isPageOpen())
        press("Kembali")
        state = state.copy(isGridView = true)
        rule.waitForIdle()
        tap("Kopi Dingin")
        assertTrue(isPageOpen())
        assertEquals(emptyList<Int>(), played)
    }

    /** Koleksi yang sama bisa tampil di dua tempat; sampul yang disentuh yang terbang. */
    @Test
    fun `sampul berangkat dari kartu yang disentuh`() {
        lateinit var page: CollectionPageState
        rule.setContent {
            page = rememberCollectionPageState()
            CompositionLocalProvider(LocalCollectionPage provides page) {
                Box(Modifier.fillMaxSize().onGloballyPositioned { page.root = it }) {
                    Box(Modifier.offset(20.dp, 100.dp).size(56.dp).fliesToPage("a", 10.dp))
                    Box(Modifier.offset(200.dp, 600.dp).size(156.dp).fliesToPage("a", 14.dp))
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val hero = Rect(Offset.Zero, Size(786f, 770f))
        rule.runOnIdle {
            page.lastTouch = Offset(500f, 1300f)
            page.open("a")
        }
        assertEquals(Rect(Offset(400f, 1200f), Size(312f, 312f)), page.coverRect(hero))
        rule.mainClock.advanceTimeBy(2_000)
        assertEquals(hero, page.coverRect(hero))
        assertFalse(page.isMoving)
    }

    @Test
    fun `sampul dan keterangan halaman`() {
        assertEquals(listOf("punya"), coverPictures("punya", listOf("a", "b", "c", "d")))
        assertEquals(listOf("a"), coverPictures(null, listOf("a", "a", null, "")))
        assertEquals(listOf("a", "b", "a", "b"), coverPictures("", listOf("a", "b", "a")))
        assertEquals(emptyList<String>(), coverPictures(null, listOf(null)))

        val tracks = listOf(song(1), song(2))
        assertEquals("2 lagu, 6 menit", collectionSummary(tracks))
        assertEquals("2 lagu · Playlist Pintar", collectionSummary(tracks, "Playlist Pintar"))
        assertEquals("lagu tanpa durasi tidak dijumlahkan", "2 lagu", collectionSummary(listOf(song(1), song(2).copy(durationMs = 0L))))
        assertEquals("21 lagu, 1 jam 3 menit", collectionSummary(List(21) { song(it) }))
    }
}
