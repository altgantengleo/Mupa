package com.xeno.mupa

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.offline.ActiveDownloadItem
import com.xeno.mupa.data.offline.DownloadStatus
import com.xeno.mupa.data.offline.MobileDownloadChoice
import com.xeno.mupa.data.offline.MobileDownloadRequest
import com.xeno.mupa.ui.screens.LibraryFilterChip
import com.xeno.mupa.ui.screens.LibraryScreen
import com.xeno.mupa.ui.screens.LibraryUiState
import com.xeno.mupa.ui.screens.MobileDownloadDialog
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
class DownloadQueueUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val toggles = mutableListOf<Boolean>()

    private fun show(vararg statuses: DownloadStatus) {
        composeRule.setContent {
            MupaTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    LibraryScreen(
                        uiState = LibraryUiState(
                            activeSource = AudioSourceType.STREAMING,
                            activeFilter = LibraryFilterChip.DOWNLOADS,
                            isLoading = false,
                            activeDownloads = statuses.mapIndexed { i, status ->
                                ActiveDownloadItem(
                                    Track(id = "s$i", title = "Lagu contoh ${i + 1}", artistName = "Artis"),
                                    progress = if (status == DownloadStatus.DOWNLOADING) 0.42f else 0.02f,
                                    status = status,
                                )
                            },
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
                        onToggleDownloadsPaused = { toggles += it },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        saveShot(statuses.first().name.lowercase())
    }

    private fun saveShot(name: String) {
        composeRule.runOnIdle {
            val view: View = composeRule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val out = File("build/reports/download-queue/$name.png").apply { parentFile?.mkdirs() }
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun downloading_showsProgressWaitingAndPauseAll() {
        show(DownloadStatus.DOWNLOADING, DownloadStatus.WAITING, DownloadStatus.WAITING_WIFI)
        composeRule.onNodeWithText("42%").assertIsDisplayed()
        composeRule.onNodeWithText("Menunggu").assertIsDisplayed()
        composeRule.onNodeWithText("Menunggu Wi-Fi").assertIsDisplayed()
        composeRule.onNodeWithText("Jeda semua").performClick()
        assertEquals(listOf(false), toggles)
    }

    @Test
    fun paused_offersResumeAll() {
        show(DownloadStatus.PAUSED, DownloadStatus.PAUSED)
        composeRule.onNodeWithText("Dijeda (2)").assertIsDisplayed()
        composeRule.onNodeWithText("Lanjut semua").performClick()
        assertEquals(listOf(true), toggles)
    }

    @Test
    fun waitingForWifi_asksBeforeUsingMobileData() {
        show(DownloadStatus.WAITING_WIFI, DownloadStatus.WAITING_WIFI)
        composeRule.onNodeWithText("Menunggu Wi-Fi (2)").assertIsDisplayed()
        composeRule.onNodeWithText("Pakai data seluler").performClick()
        assertEquals(listOf(true), toggles)
    }

    @Test
    fun mobileDataDialog_offersThreeChoices_andRemembers() {
        val answers = mutableListOf<Pair<MobileDownloadChoice?, Boolean>>()
        composeRule.setContent {
            MupaTheme {
                MobileDownloadDialog(
                    request = MobileDownloadRequest(List(20) { Track("s$it", "Lagu $it", "Artis") }),
                    onChoose = { choice, remember -> answers += choice to remember },
                    onCancel = { answers += null to false },
                )
            }
        }
        composeRule.onNodeWithText("Unduh 20 lagu pakai data seluler?").assertIsDisplayed()
        composeRule.onNodeWithText("Lanjut pakai data").performClick()
        composeRule.onNodeWithText("Batal").performClick()
        composeRule.onNodeWithText("Ingat pilihan ini").performClick()
        composeRule.onNodeWithText("Tunggu Wi-Fi").performClick()
        assertEquals(
            listOf(MobileDownloadChoice.USE_MOBILE to false, null to false, MobileDownloadChoice.WAIT_WIFI to true),
            answers,
        )
    }
}
