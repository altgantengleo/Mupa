package com.xeno.mupa

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.SMART_MOST_PLAYED_ID
import com.xeno.mupa.data.playlists.SmartField
import com.xeno.mupa.data.playlists.SmartPlaylist
import com.xeno.mupa.data.playlists.SmartRule
import com.xeno.mupa.ui.screens.LibraryFilterChip
import com.xeno.mupa.ui.screens.LibraryScreen
import com.xeno.mupa.ui.screens.LibraryUiState
import com.xeno.mupa.ui.screens.SmartPlaylistEditor
import com.xeno.mupa.ui.undo.MupaUndo
import com.xeno.mupa.ui.undo.MupaUndoHost
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SmartPlaylistUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val songs = List(6) { Track(id = "s$it", title = "Lagu contoh ${it + 1}", artistName = "Artis ${it + 1}", durationMs = 200_000L) }
    private val mine = SmartPlaylist("smart_c_1", "K-Pop malam", listOf(SmartRule(SmartField.GENRE, text = "KPOP"), SmartRule(SmartField.DOWNLOADED, not = true)))
    private val downloaded = mutableListOf<Track>()

    private fun library(source: AudioSourceType = AudioSourceType.STREAMING) {
        composeRule.setContent {
            MupaTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    LibraryScreen(
                        uiState = LibraryUiState(
                            activeSource = source,
                            activeFilter = LibraryFilterChip.PLAYLISTS,
                            isLoading = false,
                            tracks = songs,
                            offlineTracks = songs.take(1),
                            offlineTrackIds = setOf("s0"),
                            smartPlaylists = listOf(
                                MupaUserPlaylist(mine.id, mine.name, AudioSourceType.STREAMING, 0L, songs.drop(1)),
                                MupaUserPlaylist(SMART_MOST_PLAYED_ID, "", AudioSourceType.STREAMING, 0L, songs),
                            ),
                            customSmartPlaylists = listOf(mine),
                        ),
                        stripArtistName = true,
                        currentPlayingTrackId = null,
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
                        onSwitchSource = {},
                        onOpenCategory = {},
                        onCloseCategory = {},
                        onSelectSort = {},
                        onSetFavoritesOnly = {},
                        onImportLocalFiles = {},
                        onImportLocalFolder = {},
                        onRescanFolders = {},
                        onRemoveLocalTrack = {},
                        onToggleFavoriteTrack = {},
                        onCreatePlaylist = {},
                        onPlayTrack = { _, _ -> },
                        onRetry = {},
                        onDownloadTracks = { downloaded += it },
                    )
                    MupaUndoHost(Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun playlistsTab_opensSmartPlaylist_andDownloadsIt() {
        library()
        composeRule.onNodeWithText("Sering Diputar 30 Hari").assertIsDisplayed()
        MupaUndo.offer("Dihapus dari Favorit") {}
        composeRule.waitForIdle()
        save("pintar-daftar")

        composeRule.onNodeWithText("K-Pop malam").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("K-Pop · Belum diunduh").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Ubah syarat").assertIsDisplayed()
        composeRule.onNodeWithText("Siap Jalan", substring = true).performClick()
        assertEquals(5, downloaded.size)
        save("pintar-isi")
    }

    @Test
    fun offlineMode_onlyShowsSongsOnThePhone() {
        library(AudioSourceType.LOCAL)
        composeRule.onNodeWithText("Sering Diputar 30 Hari").assertIsDisplayed()
        composeRule.onNodeWithText("K-Pop malam").assertDoesNotExist()
        composeRule.onNodeWithText("Sering Diputar 30 Hari").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 lagu · Playlist Pintar").assertIsDisplayed()
    }

    @Test
    fun editor_buildsRules_andNamesItself() {
        var result: Triple<String?, String, List<SmartRule>>? = null
        composeRule.setContent {
            MupaTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
                    SmartPlaylistEditor(null, onCount = { 12 }, onSave = { id, name, rules -> result = Triple(id, name, rules) }, onDelete = {}, onDismiss = {})
                }
            }
        }
        composeRule.onNodeWithText("Artis").performClick()
        composeRule.onNodeWithText("Simpan").assertIsNotEnabled()
        composeRule.onNodeWithText("Nama artis").performTextInput("Hindia")
        composeRule.onNodeWithText("Tambah syarat").performClick()
        composeRule.onNodeWithText("Country").performClick()
        composeRule.waitUntil(5_000L) { runCatching { composeRule.onNodeWithText("12 lagu cocok sekarang").assertIsDisplayed() }.isSuccess }
        save("pintar-editor")
        composeRule.onNodeWithText("Simpan").performClick()
        assertEquals(
            Triple(null, "Hindia · Country", listOf(SmartRule(SmartField.ARTIST, text = "Hindia"), SmartRule(SmartField.GENRE, text = "COUNTRY"))),
            result,
        )
    }

    private fun save(name: String) {
        val out = File("build/poster").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { screen().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun screen(): Bitmap {
        val view = composeRule.activity.window.decorView
        val reader = android.media.ImageReader.newInstance(view.width, view.height, android.graphics.PixelFormat.RGBA_8888, 1)
        val node = android.graphics.RenderNode("layar").apply { setPosition(0, 0, view.width, view.height) }
        composeRule.runOnUiThread {
            view.draw(node.beginRecording())
            node.endRecording()
        }
        val renderer = android.graphics.HardwareRenderer()
        renderer.setSurface(reader.surface)
        renderer.setContentRoot(node)
        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        val image = reader.acquireNextImage()
        val plane = image.planes[0]
        val wide = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, view.height, Bitmap.Config.ARGB_8888)
        wide.copyPixelsFromBuffer(plane.buffer)
        image.close()
        reader.close()
        renderer.destroy()
        return Bitmap.createBitmap(wide, 0, 0, view.width, view.height)
    }
}
