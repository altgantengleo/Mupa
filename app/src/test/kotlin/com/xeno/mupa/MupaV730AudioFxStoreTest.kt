package com.xeno.mupa

import com.xeno.mupa.data.audio.MupaAudioFxStore
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaEightDConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.playback.fx.MupaLoudnessConfig
import com.xeno.mupa.playback.fx.MupaReverbConfig
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.playback.fx.MupaSeatPanConfig
import com.xeno.mupa.playback.fx.MupaSpatialConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MupaV730AudioFxStoreTest {

    @Test
    fun encodeDecodeRoundtripsEveryFxField() {
        val original = MupaAudioFxConfig(
            reverb = MupaReverbConfig().withPreset(MupaReverbPreset.CATHEDRAL).copy(mix = 0.71f, preDelayMs = 42f),
            spatial = MupaSpatialConfig(enabled = true, mode = MupaSpatialMode.VIRTUAL_SPEAKERS, amount = 0.68f, speakerAngleDeg = 40f),
            eightD = MupaEightDConfig(enabled = true, rotationSpeedHz = 0.25f, depth = 0.90f),
            seatPan = MupaSeatPanConfig(enabled = true, pan = -0.35f, depth = 0.20f),
            loudness = MupaLoudnessConfig(enabled = true, boostDb = 5.5f, compression = 0.48f, limiterEnabled = true),
            activeSceneId = "custom",
        )
        val decoded = MupaAudioFxStore.decode(MupaAudioFxStore.encode(original))
        assertEquals(original.activeSceneId, decoded.activeSceneId)
        assertEquals(original.reverb.enabled, decoded.reverb.enabled)
        assertEquals(original.reverb.presetId, decoded.reverb.presetId)
        assertEquals(original.reverb.mix, decoded.reverb.mix, 0.001f)
        assertEquals(original.reverb.preDelayMs, decoded.reverb.preDelayMs, 0.01f)
        assertEquals(original.spatial.mode, decoded.spatial.mode)
        assertEquals(original.spatial.speakerAngleDeg, decoded.spatial.speakerAngleDeg, 0.01f)
        assertEquals(original.eightD.rotationSpeedHz, decoded.eightD.rotationSpeedHz, 0.001f)
        assertEquals(original.seatPan.pan, decoded.seatPan.pan, 0.001f)
        assertEquals(original.loudness.boostDb, decoded.loudness.boostDb, 0.01f)
        assertTrue(decoded.loudness.limiterEnabled)
    }

    @Test
    fun slowedReverbSceneSetsDreamyReverbAnd085Speed() {
        val scene = MupaFxScenePreset.SLOWED_REVERB
        assertEquals(0.85f, scene.suggestedSpeed!!, 0.001f)
        val cfg = scene.applyTo(MupaAudioFxConfig())
        assertTrue(cfg.reverb.enabled)
        assertEquals(MupaReverbPreset.DREAMY.id, cfg.reverb.presetId)
        assertTrue(cfg.loudness.limiterEnabled)
        assertEquals(scene.id, cfg.activeSceneId)
    }
}
