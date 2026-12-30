package com.xeno.mupa

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.ui.screens.settings.AudioLabHubContent
import com.xeno.mupa.ui.screens.settings.EqGraph
import com.xeno.mupa.ui.screens.settings.LabSlider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp-320dpi")
class AudioLabUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var gains by mutableStateOf(listOf(0f, 0f, 0f, 0f, 0f))

    private fun showGraph() = composeRule.setContent {
        MupaTheme {
            EqGraph(gains, 0f, 264.dp, onGainChange = { band, db -> gains = gains.toMutableList().also { it[band] = db } })
        }
    }

    @Test
    fun draggingANode_changesOnlyItsBand_andDoubleTapResetsIt() {
        showGraph()
        composeRule.onNodeWithTag("eq_graph").performTouchInput {
            down(Offset(width * 0.3f, height * 0.5f))
            repeat(10) { moveBy(Offset(0f, -height * 0.02f)) }
            up()
        }
        composeRule.waitForIdle()
        assertTrue("$gains", gains[1] in 5f..9f)
        assertEquals(listOf(0f, 0f, 0f, 0f), gains.filterIndexed { i, _ -> i != 1 })

        val nodeY = 0.5f - gains[1] / 15f * 0.4f
        composeRule.onNodeWithTag("eq_graph").performTouchInput {
            repeat(2) {
                down(Offset(width * 0.3f, height * nodeY))
                up()
                advanceEventTime(80)
            }
        }
        composeRule.waitForIdle()
        assertEquals(0f, gains[1])
    }

    @Test
    fun touchingAwayFromANode_leavesTheEqAlone() {
        showGraph()
        composeRule.onNodeWithTag("eq_graph").performTouchInput {
            down(Offset(width * 0.5f, height * 0.95f))
            repeat(10) { moveBy(Offset(0f, -height * 0.02f)) }
            up()
        }
        composeRule.waitForIdle()
        assertEquals(List(5) { 0f }, gains)
    }

    @Test
    fun bandsAreAdjustableWithAScreenReader() {
        showGraph()
        composeRule.onNodeWithTag("eq_band_4").performSemanticsAction(SemanticsActions.SetProgress) { it(-7f) }
        assertEquals(-7f, gains[4])
    }

    @Test
    fun hub_togglesOneEffect_andPicksAScene() {
        var config by mutableStateOf(MupaAudioFxConfig())
        var opened = ""
        composeRule.setContent {
            MupaTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AudioLabHubContent(
                        eqPresetLabel = "Flat", eqGainsDb = List(5) { 0f }, audioFxConfig = config, crossfadeLabel = "Mati",
                        superCrossfadeEnabled = false, outputRouteLabel = "TWS", playbackSpeed = 1f,
                        onOpenEqualizer = { opened = "eq" }, onOpenAudioFx = { opened = "fx" },
                        onOpenCrossfade = { opened = "crossfade" }, onOpenSignalPath = { opened = "path" },
                        onApplyScene = { config = it.applyTo(config) }, onUpdateConfig = { config = it },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("audio_lab_switch_reverb").performScrollTo().assertIsOff().performClick()
        composeRule.onNodeWithTag("audio_lab_switch_reverb").assertIsOn()
        assertTrue(config.reverb.enabled)
        assertFalse(config.spatial.enabled || config.eightD.enabled || config.loudness.enabled)
        assertEquals("", opened)

        composeRule.onNodeWithText("Late Night").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(MupaFxScenePreset.LATE_NIGHT.id, config.activeSceneId)
        composeRule.onNodeWithTag("audio_lab_equalizer").performScrollTo().performClick()
        assertEquals("eq", opened)
        composeRule.onNodeWithTag("audio_lab_signal_path").performScrollTo().performClick()
        assertEquals("path", opened)
    }

    @Test
    fun slider_snapsToItsNeutralPoint() {
        var value by mutableStateOf(0.6f)
        composeRule.setContent { MupaTheme { LabSlider("Nada", "", value, -1f..1f, { value = it }, neutral = 0f) } }
        composeRule.onNodeWithContentDescription("Nada").performSemanticsAction(SemanticsActions.SetProgress) { it(0.02f) }
        assertEquals(0f, value)
    }
}
