package com.xeno.mupa.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaStrings
import com.xeno.mupa.core.designsystem.theme.MupaAppLanguageState
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.ui.player.SavedAudioProfileOption
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Audio Lab: suara yang sedang terdengar di atas, lalu suasana, efek, dan jalur suara di bawahnya.
 * Semua gambar menampilkan keadaan sebenarnya; tidak ada yang sekadar hiasan.
 */
@Composable
internal fun AudioLabHubContent(
    eqPresetLabel: String,
    eqGainsDb: List<Float>,
    eqSubBassDb: Float = 0f,
    audioFxConfig: MupaAudioFxConfig,
    crossfadeLabel: String,
    superCrossfadeEnabled: Boolean,
    outputRouteLabel: String,
    activeProfileKey: String = "speaker",
    activeProfileKind: String = "speaker",
    isProfileSaved: Boolean = false,
    savedProfiles: List<SavedAudioProfileOption> = emptyList(),
    playbackSpeed: Float,
    onOpenEqualizer: () -> Unit,
    onOpenAudioFx: () -> Unit,
    onOpenCrossfade: () -> Unit,
    onOpenSignalPath: () -> Unit,
    onApplyScene: (MupaFxScenePreset) -> Unit,
    onUpdateConfig: (MupaAudioFxConfig) -> Unit = {},
    onCopyProfileFrom: (String) -> Unit = {},
    onResetActiveProfile: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val s = LocalMupaStrings.current
    val haptics = LocalMupaHaptics.current
    val eqActive = eqSubBassDb > 0.25f || eqGainsDb.any { abs(it) > 0.25f }
    val fxActive = audioFxConfig.hasAnyEffectEnabled

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabDeviceRow(
            name = audioDeviceName(outputRouteLabel),
            kind = activeProfileKind,
            isSaved = isProfileSaved,
            others = remember(savedProfiles, activeProfileKey) { savedProfiles.filter { it.key != activeProfileKey } },
            onCopyFrom = onCopyProfileFrom,
            onReset = onResetActiveProfile,
        )

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(mupaAppleTonalFill())
                .clickable(role = Role.Button, onClick = onOpenEqualizer)
                .testTag("audio_lab_equalizer"),
        ) {
            EqGraph(gainsDb = eqGainsDb, subBassDb = eqSubBassDb, height = 168.dp)
            LabRow(
                title = mupaTr(id = "Equalizer", en = "Equalizer", zh = "均衡器"),
                detail = if (eqActive) eqPresetLabel else mupaTr(id = "Datar, suara asli lagu", en = "Flat, the original sound", zh = "平直，原声"),
                isOn = eqActive,
            ) { Chevron() }
        }

        LabHeading(
            mupaTr(id = "Suasana", en = "Scenes", zh = "场景"),
            Modifier.padding(top = 8.dp),
        )
        LabScenes(audioFxConfig, onApplyScene)

        LabHeading(
            s.audioLabFxTitle,
            Modifier.padding(top = 8.dp),
            action = mupaTr(id = "Atur semua", en = "Adjust all", zh = "全部调整"),
            onAction = onOpenAudioFx,
        )
        val glyphs = rememberFxStageTicker(animate = fxActive, pauseMs = 16L)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(mupaAppleTonalFill()).trackOnScreen(glyphs).padding(vertical = 4.dp)) {
            effectRows(audioFxConfig).forEach { effect ->
                LabRow(
                    title = effect.title,
                    detail = effect.detail,
                    isOn = effect.isOn,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onOpenAudioFx),
                    leading = { LabGlyphBox(effect.glyph, audioFxConfig, effect.isOn, glyphs) },
                ) {
                    Switch(
                        checked = effect.isOn,
                        onCheckedChange = { on ->
                            haptics.click()
                            onUpdateConfig(effect.toggled(on).copy(activeSceneId = "custom"))
                        },
                        modifier = Modifier.testTag("audio_lab_switch_${effect.key}").semantics { contentDescription = effect.title },
                    )
                }
            }
        }

        LabHeading(s.audioLabSignalPathTitle, Modifier.padding(top = 8.dp))
        SignalChain(eqOn = eqActive, fxOn = fxActive, limiterOn = audioFxConfig.loudness.limiterEnabled, onClick = onOpenSignalPath)

        val speedChanged = abs(playbackSpeed - 1f) > 0.01f
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(mupaAppleTonalFill()).clickable(role = Role.Button, onClick = onOpenCrossfade)) {
            LabRow(
                title = s.audioLabTransitionTitle,
                detail = transitionDetail(crossfadeLabel, superCrossfadeEnabled) +
                    if (speedChanged) tempoText(playbackSpeed) else "",
                isOn = crossfadeLabel != "Mati" || superCrossfadeEnabled,
            ) { Chevron() }
        }
    }
}

@Composable
private fun transitionDetail(crossfadeLabel: String, superCrossfade: Boolean): String {
    val seconds = crossfadeLabel.removeSuffix(" dtk")
    return when {
        crossfadeLabel == "Mati" && !superCrossfade -> mupaTr(id = "Tanpa crossfade", en = "No crossfade", zh = "无交叉淡入淡出")
        superCrossfade -> mupaTr(id = "Super Crossfade $seconds detik", en = "Super Crossfade, ${seconds}s", zh = "超级交叉淡入淡出 $seconds 秒")
        else -> mupaTr(id = "Crossfade $seconds detik", en = "Crossfade, ${seconds}s", zh = "交叉淡入淡出 $seconds 秒")
    }
}

@Composable
private fun tempoText(speed: Float): String {
    val value = String.format(labLocale(), "%.2f×", speed)
    return mupaTr(id = ", tempo $value", en = ", $value speed", zh = "，$value 速度")
}

internal fun labLocale(): Locale = Locale.forLanguageTag(MupaAppLanguageState.current.bcp47Tag)

private class EffectRow(
    val key: String,
    val glyph: LabGlyph,
    val title: String,
    val detail: String,
    val isOn: Boolean,
    val toggled: (Boolean) -> MupaAudioFxConfig,
)

@Composable
private fun effectRows(c: MupaAudioFxConfig): List<EffectRow> {
    val off = mupaTr(id = "Mati", en = "Off", zh = "关闭")
    val reverb = MupaReverbPreset.entries.firstOrNull { it.id == c.reverb.presetId }?.let { reverbName(it) } ?: mupaTr(id = "Kustom", en = "Custom", zh = "自定义")
    val seconds = (1f / c.eightD.rotationSpeedHz.coerceAtLeast(0.05f)).roundToInt()
    return listOf(
        EffectRow("reverb", LabGlyph.REVERB, mupaTr(id = "Reverb ruang", en = "Room reverb", zh = "空间混响"), if (c.reverb.enabled) "$reverb, ${(c.reverb.mix * 100).roundToInt()}%" else off, c.reverb.enabled) { c.copy(reverb = c.reverb.copy(enabled = it)) },
        EffectRow("spatial", LabGlyph.SPATIAL, mupaTr(id = "Spatial audio", en = "Spatial audio", zh = "空间音频"), if (c.spatial.enabled) spatialName(c.spatial.mode) else off, c.spatial.enabled) { c.copy(spatial = c.spatial.copy(enabled = it)) },
        EffectRow(
            "eight_d", LabGlyph.ORBIT, mupaTr(id = "8D Orbit", en = "8D Orbit", zh = "8D 环绕"),
            if (c.eightD.enabled) mupaTr(id = "Satu putaran $seconds detik", en = "One turn in ${seconds}s", zh = "每圈 $seconds 秒") else off, c.eightD.enabled,
        ) { c.copy(eightD = c.eightD.copy(enabled = it)) },
        EffectRow(
            "loudness", LabGlyph.LOUDNESS, mupaTr(id = "Loudness", en = "Loudness", zh = "响度"),
            if (c.loudness.enabled) String.format(labLocale(), "+%.1f dB", c.loudness.boostDb) else off, c.loudness.enabled,
        ) { c.copy(loudness = c.loudness.copy(enabled = it)) },
        EffectRow(
            "seat", LabGlyph.SEAT, mupaTr(id = "Posisi duduk", en = "Seat position", zh = "听位"),
            when {
                !c.seatPan.enabled -> off
                c.seatPan.pan < -0.05f -> mupaTr(id = "Digeser ke kiri", en = "Moved to the left", zh = "偏左")
                c.seatPan.pan > 0.05f -> mupaTr(id = "Digeser ke kanan", en = "Moved to the right", zh = "偏右")
                else -> mupaTr(id = "Di tengah", en = "In the centre", zh = "居中")
            },
            c.seatPan.enabled,
        ) { c.copy(seatPan = c.seatPan.copy(enabled = it)) },
    )
}

@Composable
private fun Chevron() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
private fun LabRow(
    title: String,
    detail: String,
    isOn: Boolean,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

/** Urutan yang dilewati suara; tahap yang tidak mengubah apa pun tampil redup. */
@Composable
private fun SignalChain(eqOn: Boolean, fxOn: Boolean, limiterOn: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val stages = listOf(
        mupaTr(id = "Lagu", en = "Song", zh = "歌曲") to true,
        "EQ" to eqOn,
        mupaTr(id = "Efek", en = "Effects", zh = "音效") to fxOn,
        "Limiter" to limiterOn,
        mupaTr(id = "Keluar", en = "Output", zh = "输出") to true,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(mupaAppleTonalFill())
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("audio_lab_signal_path")
            .padding(horizontal = 8.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FxStageCanvas(animate = true, modifier = Modifier.height(20.dp)) { clock ->
            val y = size.height / 2
            fun x(i: Int) = size.width * (i + 0.5f) / stages.size
            drawLine(rail, Offset(x(0), y), Offset(x(stages.lastIndex), y), 2.dp.toPx(), StrokeCap.Round)
            // Titik kecil mengalir hanya saat ada suara.
            if (clock.isLive) {
                for (k in 0..3) {
                    val t = (clock.timeSec * 0.22f + k / 4f) % 1f
                    drawCircle(accent.copy(alpha = 0.7f), 2.5.dp.toPx(), Offset(x(0) + (x(stages.lastIndex) - x(0)) * t, y))
                }
            }
            stages.forEachIndexed { i, (_, on) ->
                if (on) {
                    drawCircle(accent, 7.dp.toPx(), Offset(x(i), y))
                } else {
                    drawCircle(rail.copy(alpha = 1f), 4.dp.toPx(), Offset(x(i), y))
                }
            }
        }
        Row {
            stages.forEach { (label, on) ->
                Text(
                    label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}
