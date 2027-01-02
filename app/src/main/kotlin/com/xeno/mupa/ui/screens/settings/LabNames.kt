package com.xeno.mupa.ui.screens.settings

import androidx.compose.runtime.Composable
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.playback.fx.MupaSpatialMode
import com.xeno.mupa.ui.player.SavedAudioProfileOption

/** Nama suasana, ruang, preset, dan perangkat dalam bahasa yang dipilih; dipakai semua halaman suara. */

@Composable
internal fun sceneName(scene: MupaFxScenePreset): String = when (scene) {
    MupaFxScenePreset.OFF -> mupaTr(id = scene.label, en = "Off", zh = "关闭")
    MupaFxScenePreset.SLOWED_REVERB -> mupaTr(id = scene.label, en = scene.label, zh = "慢放 + 混响")
    MupaFxScenePreset.STUDIO_WARM -> mupaTr(id = scene.label, en = scene.label, zh = "暖色录音室")
    MupaFxScenePreset.HEADPHONE_AIR -> mupaTr(id = scene.label, en = scene.label, zh = "耳机空气感")
    MupaFxScenePreset.LATE_NIGHT -> mupaTr(id = scene.label, en = scene.label, zh = "深夜模式")
    MupaFxScenePreset.EIGHT_D_ORBIT -> mupaTr(id = scene.label, en = scene.label, zh = "8D 环绕")
}

@Composable
internal fun reverbName(preset: MupaReverbPreset): String = when (preset) {
    MupaReverbPreset.ROOM -> mupaTr(id = preset.label, en = preset.label, zh = "房间")
    MupaReverbPreset.STUDIO -> mupaTr(id = preset.label, en = preset.label, zh = "录音室")
    MupaReverbPreset.BATHROOM -> mupaTr(id = preset.label, en = preset.label, zh = "浴室")
    MupaReverbPreset.PLATE -> mupaTr(id = preset.label, en = preset.label, zh = "板式")
    MupaReverbPreset.HALL -> mupaTr(id = preset.label, en = preset.label, zh = "大厅")
    MupaReverbPreset.CATHEDRAL -> mupaTr(id = preset.label, en = preset.label, zh = "大教堂")
    MupaReverbPreset.STADIUM -> mupaTr(id = preset.label, en = preset.label, zh = "体育场")
    MupaReverbPreset.DREAMY -> mupaTr(id = preset.label, en = preset.label, zh = "梦幻")
}

@Composable
internal fun spatialName(mode: MupaSpatialMode): String = when (mode) {
    MupaSpatialMode.CROSSFEED -> mupaTr(id = mode.label, en = mode.label, zh = "交叉馈送")
    MupaSpatialMode.VIRTUAL_SPEAKERS -> mupaTr(id = mode.label, en = mode.label, zh = "虚拟扬声器")
    MupaSpatialMode.HRTF -> mode.label
    MupaSpatialMode.MONO -> mupaTr(id = mode.label, en = mode.label, zh = "单声道")
}

@Composable
internal fun eqPresetName(preset: EqPreset): String =
    if (preset == EqPreset.CUSTOM) mupaTr(id = preset.label, en = "Custom", zh = "自定义") else preset.label

/** Nama perangkat berasal dari sistem; hanya speaker HP yang diberi nama oleh Mupa. */
@Composable
internal fun audioDeviceName(label: String): String =
    if (label == "Speaker HP") mupaTr(id = "Speaker HP", en = "Phone Speaker", zh = "手机扬声器") else label

/** Isi profil perangkat lain, supaya jelas apa yang akan disalin. */
@Composable
internal fun profileSummary(profile: SavedAudioProfileOption): String {
    val n = profile.effects
    val eq = eqPresetName(profile.eq)
    return when {
        profile.eq == EqPreset.FLAT && n == 0 -> mupaTr(id = "Suara asli", en = "Original sound", zh = "原声")
        n == 0 -> "EQ $eq"
        profile.eq == EqPreset.FLAT -> mupaTr(id = "$n efek", en = if (n == 1) "1 effect" else "$n effects", zh = "$n 个音效")
        else -> mupaTr(id = "EQ $eq, $n efek", en = if (n == 1) "EQ $eq, 1 effect" else "EQ $eq, $n effects", zh = "EQ $eq，$n 个音效")
    }
}
