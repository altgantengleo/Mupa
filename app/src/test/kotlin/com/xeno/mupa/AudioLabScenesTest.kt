package com.xeno.mupa

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.ui.player.SavedAudioProfileOption
import com.xeno.mupa.ui.screens.settings.LabDeviceRow
import com.xeno.mupa.ui.screens.settings.LabScenes
import com.xeno.mupa.ui.screens.settings.profileSummary
import com.xeno.mupa.ui.screens.settings.selectedScene
import com.xeno.mupa.ui.screens.settings.stagePicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class AudioLabScenesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val none = MupaAudioFxConfig()

    @Test
    fun `setiap suasana dikenali kembali setelah dipilih`() {
        MupaFxScenePreset.entries.forEach { scene ->
            val chosen = scene.applyTo(none)
            assertEquals(scene, chosen.selectedScene)
            assertEquals(scene, chosen.stagePicture)
        }
    }

    @Test
    fun `racikan sendiri memakai gambar efek yang paling terasa`() {
        fun own(change: MupaAudioFxConfig.() -> MupaAudioFxConfig) = none.change().copy(activeSceneId = "custom")
        val orbit = own { copy(eightD = eightD.copy(enabled = true), reverb = reverb.copy(enabled = true)) }
        assertNull(orbit.selectedScene)
        assertEquals(MupaFxScenePreset.EIGHT_D_ORBIT, orbit.stagePicture)
        assertEquals(MupaFxScenePreset.SLOWED_REVERB, own { copy(reverb = reverb.copy(enabled = true)) }.stagePicture)
        assertEquals(MupaFxScenePreset.HEADPHONE_AIR, own { copy(spatial = spatial.copy(enabled = true)) }.stagePicture)
        assertEquals(MupaFxScenePreset.STUDIO_WARM, own { copy(loudness = loudness.copy(enabled = true)) }.stagePicture)
    }

    @Test
    fun `panggung mengikuti suasana yang diketuk`() {
        var config by mutableStateOf(none)
        rule.setContent { MupaTheme { LabScenes(config, { config = it.applyTo(config) }) } }
        rule.onNodeWithTag("audio_lab_scene_${MupaFxScenePreset.OFF.id}").assertIsSelected()
        MupaFxScenePreset.entries.drop(1).forEach { scene ->
            rule.onNodeWithTag("audio_lab_scene_${scene.id}").performClick()
            rule.waitForIdle()
            assertEquals(scene, config.selectedScene)
            rule.onNodeWithTag("audio_lab_scene_${scene.id}").assertIsSelected()
            rule.onNodeWithTag("audio_lab_scene_${MupaFxScenePreset.OFF.id}").assertIsNotSelected()
        }
    }

    @Test
    fun `tulisan panggung berada di bawah, tidak tertimpa gambar`() {
        rule.setContent { MupaTheme { LabScenes(MupaFxScenePreset.STUDIO_WARM.applyTo(none), {}) } }
        val stage = rule.onNodeWithTag("audio_lab_stage").getBoundsInRoot()
        val name = rule.onNodeWithText("Ruang studio kecil, suara lebih tebal", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(name.top > stage.top + stage.height * 0.7f)
        assertTrue(name.bottom <= stage.bottom)
    }

    @Test
    fun `profil perangkat diringkas dengan kata biasa`() {
        val texts = listOf(
            SavedAudioProfileOption("a", "A", "wired") to "Suara asli",
            SavedAudioProfileOption("a", "A", "wired", EqPreset.BASS) to "EQ Bass",
            SavedAudioProfileOption("a", "A", "wired", effects = 2) to "2 efek",
            SavedAudioProfileOption("a", "A", "wired", EqPreset.BASS, 2) to "EQ Bass, 2 efek",
        )
        val seen = mutableListOf<String>()
        rule.setContent { MupaTheme { texts.forEach { seen += profileSummary(it.first) } } }
        rule.waitForIdle()
        assertEquals(texts.map { it.second }, seen.take(texts.size))
    }

    @Test
    fun `perangkat bisa menyalin dari perangkat lain dan kembali ke awal`() {
        var copied = ""
        var resets = 0
        rule.setContent {
            MupaTheme {
                LabDeviceRow(
                    name = "TWS", kind = "bluetooth", isSaved = true,
                    others = listOf(SavedAudioProfileOption("kabel", "Headset kabel", "wired", effects = 1)),
                    onCopyFrom = { copied = it }, onReset = { resets++ },
                )
            }
        }
        rule.onNodeWithTag("audio_lab_device").performClick()
        rule.onNodeWithText("Salin dari Headset kabel").performClick()
        rule.waitForIdle()
        assertEquals("kabel", copied)
        rule.onNodeWithText("Salin dari Headset kabel").assertDoesNotExist()

        rule.onNodeWithTag("audio_lab_device").performClick()
        rule.onNodeWithTag("audio_lab_device_reset").performClick()
        rule.waitForIdle()
        assertEquals(1, resets)
    }

    @Test
    fun `tanpa pilihan barisnya tidak bisa diketuk`() {
        rule.setContent {
            MupaTheme { Column { LabDeviceRow("Speaker HP", "speaker", isSaved = false, others = emptyList(), onCopyFrom = {}, onReset = {}) } }
        }
        rule.onNodeWithTag("audio_lab_device").assertIsNotEnabled()
    }
}
