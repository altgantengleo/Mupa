package com.xeno.mupa

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.ui.components.MiyuPose
import com.xeno.mupa.ui.screens.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Isi halaman Pengaturan: satu baris satu kontrol, dan setiap kontrol mengubah hal yang benar. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class SettingsSectionsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var preferences by mutableStateOf(UserPreferences())

    private fun open(page: String) {
        rule.setContent {
            MupaTheme {
                SettingsScreen(
                    preferences = preferences,
                    connectedFoldersCount = 0,
                    audioCacheBytes = 0L,
                    statusMessage = null,
                    onBack = {},
                    onGlassStyleChange = {},
                    onOledModeChange = { preferences = preferences.copy(isOledMode = it) },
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
                    onMascotEnabledChange = { preferences = preferences.copy(mascotEnabled = it) },
                    onHapticEnabledChange = { preferences = preferences.copy(hapticEnabled = it) },
                    onHapticIntensityChange = { preferences = preferences.copy(hapticIntensity = it) },
                )
            }
        }
        rule.onNodeWithText(page).performClick()
        rule.waitForIdle()
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        rule.waitForIdle()
    }

    private fun switch(title: String) = rule.onNode(isToggleable() and hasText(title))

    @Test
    fun `sakelar maskot menyala dan mati dari barisnya`() {
        preferences = preferences.copy(mascotEnabled = true)
        open("Tampilan & Tema")
        scrollTo(hasText("Maskot Miyu :3"))
        switch("Maskot Miyu :3").assertIsOn().performClick()
        rule.waitForIdle()
        assertFalse(preferences.mascotEnabled)
        switch("Maskot Miyu :3").assertIsOff()
    }

    @Test
    fun `mengetuk Miyu mengganti pose tanpa mematikan maskot`() {
        preferences = preferences.copy(mascotEnabled = true)
        open("Tampilan & Tema")
        scrollTo(hasText("Maskot Miyu :3"))
        rule.onNode(hasContentDescription(MiyuPose.entries[0].label), useUnmergedTree = true).performClick()
        rule.waitForIdle()
        rule.onNode(hasContentDescription(MiyuPose.entries[1].label), useUnmergedTree = true).assertExists()
        assertTrue(preferences.mascotEnabled)
    }

    @Test
    fun `satu baris sakelar hanya satu kontrol`() {
        open("Tampilan & Tema")
        scrollTo(hasText("Mode OLED"))
        val row = switch("Mode OLED").assertIsOff()
        assertEquals(Role.Switch, row.fetchSemanticsNode().config[SemanticsProperties.Role])
        row.performClick()
        rule.waitForIdle()
        assertTrue(preferences.isOledMode)
        switch("Mode OLED").assertIsOn()
    }

    @Test
    fun `kekuatan getaran dipilih langsung dan hilang saat getaran mati`() {
        preferences = preferences.copy(hapticEnabled = true, hapticIntensity = HapticIntensity.entries.first())
        open("Getaran & Haptik")
        rule.onNodeWithText("Kuat").performClick()
        rule.waitForIdle()
        assertEquals(HapticIntensity.entries.last(), preferences.hapticIntensity)
        switch("Getaran saat disentuh").performClick()
        rule.waitForIdle()
        assertFalse(preferences.hapticEnabled)
        rule.onNodeWithText("Kuat").assertDoesNotExist()
    }

    @Test
    fun `Equalizer dan cache tidak lagi dobel di Pemutaran`() {
        preferences = preferences.copy(crossfadeSeconds = 5, superCrossfadeEnabled = true)
        open("Audio Lab")
        rule.onNodeWithText("Super Crossfade 5 detik").assertExists()
        rule.onNodeWithText("Transisi & Pemutaran").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Super Crossfade", substring = true).assertExists()
        rule.onAllNodesWithText("Equalizer", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        rule.onAllNodesWithText("Cache", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }
}
