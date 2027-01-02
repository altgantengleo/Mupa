package com.xeno.mupa

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.ui.screens.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Perpindahan halaman di Pengaturan: posisi gulir, tombol kembali, dan gerakan kembali. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h520dp-xhdpi")
class SettingsPagesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var left = 0
    private var message by mutableStateOf<String?>(null)
    private val dispatcher get() = rule.activity.onBackPressedDispatcher

    private fun show() {
        rule.setContent {
            MupaTheme {
                SettingsScreen(
                    preferences = UserPreferences(),
                    connectedFoldersCount = 0,
                    audioCacheBytes = 0L,
                    statusMessage = message,
                    onBack = { left++ },
                    onGlassStyleChange = {},
                    onOledModeChange = {},
                    onUltraDynamicChange = {},
                    onPerformanceModeChange = {},
                    onStripArtistNameChange = {},
                    onOpenEqualizer = {},
                    onClearAudioCache = {},
                    onImportLocalFolder = {},
                    onRescanLocalFolders = {},
                    onExportBackup = {},
                    onImportBackup = {},
                    onClearImageAndLyricsCache = {},
                    onOpenAttribution = {},
                )
            }
        }
    }

    private fun title(text: String): SemanticsNodeInteraction = rule.onNode(isHeading() and hasText(text))
    private fun back() = rule.onNodeWithTag("settings_back_button").performClick()

    private fun event(progress: Float) = BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)

    private fun pull(vararg steps: Float) {
        rule.runOnUiThread { dispatcher.dispatchOnBackStarted(event(0f)) }
        steps.forEach {
            rule.runOnUiThread { dispatcher.dispatchOnBackProgressed(event(it)) }
            rule.waitForIdle()
        }
    }

    @Test
    fun `menu hanya menyebut efek yang benar-benar aktif`() {
        show()
        rule.onNodeWithText("Suara asli · Crossfade", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Reverb", substring = true).assertDoesNotExist()
    }

    @Test
    fun `menu kembali ke posisi gulir terakhir`() {
        show()
        rule.onNode(hasScrollAction()).performTouchInput { swipeUp(durationMillis = 400) }
        rule.waitForIdle()
        val before = rule.onNodeWithText("Tentang & Lainnya").getBoundsInRoot().top
        rule.onNodeWithText("Tentang & Lainnya").performClick()
        rule.waitForIdle()
        title("Tentang & Lainnya").assertIsDisplayed()
        back()
        rule.waitForIdle()
        title("Pengaturan").assertIsDisplayed()
        assertEquals(before.value, rule.onNodeWithText("Tentang & Lainnya").getBoundsInRoot().top.value, 1f)
    }

    @Test
    fun `halaman dibuka lagi dari atas`() {
        show()
        rule.onNodeWithText("Getaran & Haptik").performClick()
        rule.waitForIdle()
        back()
        rule.waitForIdle()
        rule.onNodeWithText("Audio Lab").performClick()
        rule.waitForIdle()
        rule.onNode(hasScrollAction() and !hasText("Audio Lab")).performTouchInput { swipeUp(durationMillis = 300) }
        rule.waitForIdle()
        val scrolled = rule.onNodeWithTag("audio_lab_stage").getBoundsInRoot().top
        back()
        rule.waitForIdle()
        rule.onNodeWithText("Audio Lab").performClick()
        rule.waitForIdle()
        assertTrue(rule.onNodeWithTag("audio_lab_stage").getBoundsInRoot().top > scrolled)
    }

    @Test
    fun `tombol kembali naik satu tingkat`() {
        show()
        rule.onNodeWithText("Data & Cadangan").performClick()
        rule.waitForIdle()
        title("Data & Cadangan").assertIsDisplayed()
        back()
        rule.waitForIdle()
        title("Pengaturan").assertIsDisplayed()
        assertEquals(0, left)
        back()
        assertEquals(1, left)
    }

    @Test
    fun `gerakan kembali mengikuti jari dan bisa dibatalkan`() {
        show()
        rule.onNodeWithText("Data & Cadangan").performClick()
        rule.waitForIdle()
        val resting = title("Data & Cadangan").getBoundsInRoot().left

        pull(0.2f, 0.5f)
        // Keduanya terlihat: yang ditarik bergeser, menu sudah menunggu di belakang.
        title("Pengaturan").assertExists()
        val half = title("Data & Cadangan").getBoundsInRoot().left
        assertTrue("$resting -> $half", half > resting)
        rule.runOnUiThread { dispatcher.dispatchOnBackProgressed(event(0.3f)) }
        rule.waitForIdle()
        assertTrue(title("Data & Cadangan").getBoundsInRoot().left < half)

        rule.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        rule.waitForIdle()
        assertEquals(resting.value, title("Data & Cadangan").getBoundsInRoot().left.value, 0.5f)
        title("Pengaturan").assertDoesNotExist()
    }

    @Test
    fun `gerakan kembali yang dilepas berakhir di menu`() {
        show()
        rule.onNodeWithText("Data & Cadangan").performClick()
        rule.waitForIdle()
        pull(0.3f, 0.7f)
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        title("Pengaturan").assertIsDisplayed()
        title("Data & Cadangan").assertDoesNotExist()
        assertEquals(0, left)

        // Sesudahnya halaman lain tetap bisa dibuka seperti biasa.
        rule.onNodeWithText("Getaran & Haptik").performClick()
        rule.waitForIdle()
        title("Getaran & Haptik").assertIsDisplayed()
    }

    @Test
    fun `pesan melayang tanpa menggeser isi`() {
        show()
        val before = rule.onNodeWithText("Tampilan & Tema").getBoundsInRoot().top
        message = "Selesai, 3 lagu baru"
        rule.waitForIdle()
        rule.onNodeWithTag("settings_message").assertIsDisplayed()
        assertEquals(before, rule.onNodeWithText("Tampilan & Tema").getBoundsInRoot().top)
        message = null
        rule.waitForIdle()
        rule.onNodeWithTag("settings_message").assertDoesNotExist()
    }
}
