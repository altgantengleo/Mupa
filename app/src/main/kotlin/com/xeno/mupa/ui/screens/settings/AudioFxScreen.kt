package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaEightDConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.playback.fx.MupaReverbConfig
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.playback.fx.MupaSeatPanConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Layar Efek & Reverb Mupa v7.3.1 — pola EffectCard visual interaktif ala Mochy:
 * - Panggung visual real-time (0-GC, otomatis pause 0% CPU saat OFF / offscreen / Thermal Saver)
 * - Saat OFF: kartu terlipat bersih hanya menampilkan visual statis + judul + switch
 * - Saat ON: mengembang halus menampilkan preset 1 baris + inset panel slider + Lanjutan terlipat
 */
@Composable
internal fun AudioFxContent(
    config: MupaAudioFxConfig,
    activeDeviceLabel: String,
    playbackSpeed: Float,
    onUpdateConfig: (MupaAudioFxConfig) -> Unit,
    onApplyScene: (MupaFxScenePreset) -> Unit,
    onResetFx: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    var showReverbAdvanced by remember { mutableStateOf(false) }
    var showSpatialAdvanced by remember { mutableStateOf(false) }
    var showSeatSliders by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Ringkasan profil output aktif + tombol Reset global (iOS 26 borderless tonal lembut)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(mupaAppleTonalFill())
                .drawBehind {
                    val r = 18.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                        ),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 0.55.dp.toPx()),
                    )
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeDeviceLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (config.hasAnyEffectEnabled) {
                        val speedStr = String.format(Locale.US, "%.2f×", playbackSpeed)
                        mupaTr(
                            id = "${config.activeEffectCount} FX aktif · $speedStr · 32-bit Float",
                            en = "${config.activeEffectCount} FX active · $speedStr · 32-bit Float",
                            zh = "已启用 ${config.activeEffectCount} 项 FX · $speedStr · 32-bit Float",
                        )
                    } else {
                        val speedStr = String.format(Locale.US, "%.2f×", playbackSpeed)
                        mupaTr(
                            id = "Pure Bypass · 0% CPU · $speedStr",
                            en = "Pure Bypass · 0% CPU · $speedStr",
                            zh = "纯净直通 · 0% CPU · $speedStr",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    color = if (config.hasAnyEffectEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .clickable(onClick = onResetFx)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    Icons.Rounded.RestartAlt,
                    contentDescription = mupaTr(id = "Reset semua efek", en = "Reset all effects", zh = "重置所有音效"),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
                Text(mupaTr(id = "Reset", en = "Reset", zh = "重置"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        // Scene Preset 1-Tap (1 baris scroll horizontal rapi)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MupaFxScenePreset.entries.forEach { scene ->
                val selected = if (scene == MupaFxScenePreset.OFF) {
                    !config.hasAnyEffectEnabled
                } else {
                    config.hasAnyEffectEnabled && config.activeSceneId == scene.id
                }
                FxChip(
                    label = localizedFxSceneLabel(scene),
                    selected = selected,
                    onClick = { onApplyScene(scene) },
                )
            }
        }

        // 1. Reverb (Freeverb+) — drag dinding kanan untuk ubah roomSize langsung
        val rev = config.reverb
        val revPreset = MupaReverbPreset.entries.firstOrNull { it.id == rev.presetId }
        val revPresetLabel = if (revPreset != null) {
            localizedReverbPresetLabel(revPreset)
        } else {
            mupaTr(id = "Custom", en = "Custom", zh = "自定义")
        }
        val revMixPct = (rev.mix * 100f).roundToInt()
        EffectVisualCard(
            stage = {
                ReverbStageVisual(
                    config = rev,
                    onRoomSizeChange = { room ->
                        onUpdateConfig(
                            config.copy(
                                reverb = rev.copy(roomSize = room, presetId = "custom"),
                                activeSceneId = "custom",
                            ),
                        )
                    },
                )
            },
            title = mupaTr(id = "Reverb Ruang", en = "Room Reverb", zh = "空间混响"),
            subtitle = if (rev.enabled) {
                mupaTr(
                    id = "$revPresetLabel · $revMixPct% mix",
                    en = "$revPresetLabel · $revMixPct% mix",
                    zh = "$revPresetLabel · 混合度 $revMixPct%",
                )
            } else {
                mupaTr(id = "Nonaktif", en = "Off", zh = "已关闭")
            },
            checked = rev.enabled,
            onCheckedChange = { on ->
                onUpdateConfig(config.copy(reverb = rev.copy(enabled = on), activeSceneId = "custom"))
            },
            onReset = if (rev.enabled) {
                { onUpdateConfig(config.copy(reverb = MupaReverbConfig(), activeSceneId = "custom")) }
            } else null,
            expanded = rev.enabled,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaReverbPreset.entries.forEach { preset ->
                    FxChip(
                        label = localizedReverbPresetLabel(preset),
                        selected = rev.presetId == preset.id,
                        onClick = {
                            onUpdateConfig(config.copy(reverb = rev.withPreset(preset), activeSceneId = "custom"))
                        },
                    )
                }
                if (MupaReverbPreset.entries.none { it.id == rev.presetId }) {
                    FxChip(label = mupaTr(id = "Custom", en = "Custom", zh = "自定义"), selected = true, onClick = {})
                }
            }
            FxInsetPanel {
                FxSliderRow(mupaTr(id = "Mix", en = "Mix", zh = "混合度"), "${(rev.mix * 100f).roundToInt()}%", rev.mix, 0f..1f) { v ->
                    onUpdateConfig(config.copy(reverb = rev.copy(mix = v, presetId = "custom"), activeSceneId = "custom"))
                }
                FxSliderRow(mupaTr(id = "Ukuran Ruang", en = "Room Size", zh = "房间大小"), "${(rev.roomSize * 100f).roundToInt()}%", rev.roomSize, 0f..1f) { v ->
                    onUpdateConfig(config.copy(reverb = rev.copy(roomSize = v, presetId = "custom"), activeSceneId = "custom"))
                }
                FxCollapsibleLink(
                    label = mupaTr(id = "Lanjutan Reverb", en = "Reverb Advanced", zh = "混响高级设置"),
                    expanded = showReverbAdvanced,
                    onToggle = { showReverbAdvanced = !showReverbAdvanced },
                )
                AnimatedVisibility(visible = showReverbAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FxSliderRow(mupaTr(id = "Damping", en = "Damping", zh = "阻尼"), "${(rev.damping * 100f).roundToInt()}%", rev.damping, 0f..1f) { v ->
                            onUpdateConfig(config.copy(reverb = rev.copy(damping = v, presetId = "custom"), activeSceneId = "custom"))
                        }
                        FxSliderRow(mupaTr(id = "Lebar Stereo", en = "Stereo Width", zh = "立体声宽度"), "${(rev.width * 100f).roundToInt()}%", rev.width, 0f..1f) { v ->
                            onUpdateConfig(config.copy(reverb = rev.copy(width = v, presetId = "custom"), activeSceneId = "custom"))
                        }
                        FxSliderRow(mupaTr(id = "Pre-Delay", en = "Pre-Delay", zh = "预延迟"), "${rev.preDelayMs.roundToInt()} ms", rev.preDelayMs, 0f..80f) { v ->
                            onUpdateConfig(config.copy(reverb = rev.copy(preDelayMs = v, presetId = "custom"), activeSceneId = "custom"))
                        }
                        FxSliderRow(mupaTr(id = "Bass Low-Cut", en = "Bass Low-Cut", zh = "低切频率"), "${rev.lowCutHz.roundToInt()} Hz", rev.lowCutHz, 10f..600f) { v ->
                            onUpdateConfig(config.copy(reverb = rev.copy(lowCutHz = v, presetId = "custom"), activeSceneId = "custom"))
                        }
                    }
                }
            }
        }

        // 2. Spatial Audio — BS2B Crossfeed / Virtual Speakers (drag sudut) / Mono
        val sp = config.spatial
        EffectVisualCard(
            stage = {
                SpatialStageVisual(
                    config = sp,
                    onSpeakerAngleChange = { deg ->
                        onUpdateConfig(config.copy(spatial = sp.copy(speakerAngleDeg = deg), activeSceneId = "custom"))
                    },
                )
            },
            title = mupaTr(id = "Spatial Audio", en = "Spatial Audio", zh = "空间音频"),
            subtitle = if (sp.enabled) {
                when (sp.mode) {
                    MupaSpatialMode.CROSSFEED -> mupaTr(id = sp.mode.label, en = sp.mode.label, zh = "交叉馈送")
                    MupaSpatialMode.VIRTUAL_SPEAKERS -> mupaTr(id = sp.mode.label, en = sp.mode.label, zh = "虚拟扬声器")
                    MupaSpatialMode.HRTF -> mupaTr(id = "HRTF 3D · ±${sp.speakerAngleDeg.roundToInt()}°", en = "HRTF 3D · ±${sp.speakerAngleDeg.roundToInt()}°", zh = "HRTF 3D · ±${sp.speakerAngleDeg.roundToInt()}°")
                    MupaSpatialMode.MONO -> mupaTr(id = sp.mode.label, en = sp.mode.label, zh = "单声道")
                }
            } else {
                mupaTr(id = "Nonaktif", en = "Off", zh = "已关闭")
            },
            checked = sp.enabled,
            onCheckedChange = { on ->
                onUpdateConfig(config.copy(spatial = sp.copy(enabled = on), activeSceneId = "custom"))
            },
            expanded = sp.enabled,
        ) {
            FxSegmentedRow(
                options = MupaSpatialMode.entries.map {
                    when (it) {
                        MupaSpatialMode.CROSSFEED -> mupaTr(id = "Crossfeed", en = "Crossfeed", zh = "交叉馈送")
                        MupaSpatialMode.VIRTUAL_SPEAKERS -> mupaTr(id = "Speakers", en = "Speakers", zh = "扬声器")
                        MupaSpatialMode.HRTF -> mupaTr(id = "HRTF 3D", en = "HRTF 3D", zh = "HRTF")
                        MupaSpatialMode.MONO -> mupaTr(id = "Mono", en = "Mono", zh = "单声道")
                    }
                },
                selectedIndex = MupaSpatialMode.entries.indexOf(sp.mode).coerceAtLeast(0),
                onSelect = { idx ->
                    val mode = MupaSpatialMode.entries[idx]
                    onUpdateConfig(config.copy(spatial = sp.copy(enabled = true, mode = mode), activeSceneId = "custom"))
                },
            )
            if (sp.mode == MupaSpatialMode.CROSSFEED) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CrossfeedQuickPresets.forEach { (label, cutoff, feed) ->
                        val selected = abs(sp.cutoffHz - cutoff) < 5f && abs(sp.feedDb - feed) < 0.2f
                        val displayLabel = when (label) {
                            "Ringan" -> mupaTr(id = "Ringan", en = "Light", zh = "轻度")
                            "Natural" -> mupaTr(id = "Natural", en = "Natural", zh = "自然")
                            "Kuat" -> mupaTr(id = "Kuat", en = "Strong", zh = "强效")
                            else -> label
                        }
                        FxChip(label = displayLabel, selected = selected) {
                            onUpdateConfig(config.copy(spatial = sp.copy(cutoffHz = cutoff, feedDb = feed), activeSceneId = "custom"))
                        }
                    }
                }
            }
            if (sp.mode != MupaSpatialMode.MONO) {
                FxInsetPanel {
                    FxSliderRow(mupaTr(id = "Intensitas", en = "Intensity", zh = "强度"), "${(sp.amount * 100f).roundToInt()}%", sp.amount, 0f..1f) { v ->
                        onUpdateConfig(config.copy(spatial = sp.copy(amount = v), activeSceneId = "custom"))
                    }
                    FxCollapsibleLink(
                        label = mupaTr(id = "Lanjutan Spatial", en = "Spatial Advanced", zh = "空间高级设置"),
                        expanded = showSpatialAdvanced,
                        onToggle = { showSpatialAdvanced = !showSpatialAdvanced },
                    )
                    AnimatedVisibility(visible = showSpatialAdvanced) {
                        if (sp.mode == MupaSpatialMode.CROSSFEED) {
                            Column {
                                FxSliderRow(mupaTr(id = "Cutoff", en = "Cutoff", zh = "截止频率"), "${sp.cutoffHz.roundToInt()} Hz", sp.cutoffHz, 300f..1_500f) { v ->
                                    onUpdateConfig(config.copy(spatial = sp.copy(cutoffHz = v), activeSceneId = "custom"))
                                }
                                FxSliderRow(mupaTr(id = "Feed Level", en = "Feed Level", zh = "馈送电平"), String.format(Locale.US, "−%.1f dB", sp.feedDb), sp.feedDb, 1.5f..12f) { v ->
                                    onUpdateConfig(config.copy(spatial = sp.copy(feedDb = v), activeSceneId = "custom"))
                                }
                            }
                        } else if (sp.mode == MupaSpatialMode.HRTF) {
                            Column {
                                FxSliderRow(mupaTr(id = "Sudut Speaker", en = "Speaker Angle", zh = "扬声器角度"), "±${sp.speakerAngleDeg.roundToInt()}°", sp.speakerAngleDeg, 10f..75f) { v ->
                                    onUpdateConfig(config.copy(spatial = sp.copy(speakerAngleDeg = v), activeSceneId = "custom"))
                                }
                                val elSign = if (sp.hrtfElevationDeg > 0f) "+" else ""
                                FxSliderRow(mupaTr(id = "Elevasi 3D", en = "3D Elevation", zh = "3D 仰角"), "$elSign${sp.hrtfElevationDeg.roundToInt()}°", sp.hrtfElevationDeg, -30f..45f) { v ->
                                    onUpdateConfig(config.copy(spatial = sp.copy(hrtfElevationDeg = v), activeSceneId = "custom"))
                                }
                            }
                        } else {
                            FxSliderRow(mupaTr(id = "Sudut Speaker", en = "Speaker Angle", zh = "扬声器角度"), "±${sp.speakerAngleDeg.roundToInt()}°", sp.speakerAngleDeg, 10f..60f) { v ->
                                onUpdateConfig(config.copy(spatial = sp.copy(speakerAngleDeg = v), activeSceneId = "custom"))
                            }
                        }
                    }
                }
            }
        }

        // 3. 8D Orbit — Radar berputar pada Hz nyata
        val d8 = config.eightD
        EffectVisualCard(
            stage = { EightDOrbitVisual(config = d8) },
            title = mupaTr(id = "8D Orbit", en = "8D Orbit", zh = "8D 环绕"),
            subtitle = if (d8.enabled) {
                val secPerOrbit = 1f / d8.rotationSpeedHz.coerceAtLeast(0.05f)
                mupaTr(
                    id = String.format(Locale.US, "%.2f Hz · %.1f dtk/putaran", d8.rotationSpeedHz, secPerOrbit),
                    en = String.format(Locale.US, "%.2f Hz · %.1f s/orbit", d8.rotationSpeedHz, secPerOrbit),
                    zh = String.format(Locale.US, "%.2f Hz · %.1f 秒/圈", d8.rotationSpeedHz, secPerOrbit),
                )
            } else {
                mupaTr(id = "Nonaktif", en = "Off", zh = "已关闭")
            },
            checked = d8.enabled,
            onCheckedChange = { on ->
                onUpdateConfig(config.copy(eightD = d8.copy(enabled = on), activeSceneId = "custom"))
            },
            onReset = if (d8.enabled) {
                { onUpdateConfig(config.copy(eightD = MupaEightDConfig(), activeSceneId = "custom")) }
            } else null,
            expanded = d8.enabled,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EightDQuickPresets.forEach { (label, preset) ->
                    val selected = abs(d8.rotationSpeedHz - preset.rotationSpeedHz) < 0.01f && abs(d8.depth - preset.depth) < 0.02f
                    val displayLabel = when (label) {
                        "Santai" -> mupaTr(id = "Santai", en = "Relaxed", zh = "舒缓")
                        "Seimbang" -> mupaTr(id = "Seimbang", en = "Balanced", zh = "均衡")
                        "Ekstrem" -> mupaTr(id = "Ekstrem", en = "Extreme", zh = "极致")
                        else -> label
                    }
                    FxChip(label = displayLabel, selected = selected) {
                        onUpdateConfig(config.copy(eightD = preset, activeSceneId = "custom"))
                    }
                }
            }
            FxInsetPanel {
                FxSliderRow(
                    label = mupaTr(id = "Kecepatan Putar", en = "Rotation Speed", zh = "旋转速度"),
                    valueText = String.format(Locale.US, "%.2f Hz", d8.rotationSpeedHz),
                    value = d8.rotationSpeedHz,
                    range = 0.05f..0.50f,
                ) { v ->
                    onUpdateConfig(config.copy(eightD = d8.copy(rotationSpeedHz = v), activeSceneId = "custom"))
                }
                FxSliderRow(
                    label = mupaTr(id = "Kedalaman Orbit", en = "Orbit Depth", zh = "环绕深度"),
                    valueText = "${(d8.depth * 100f).roundToInt()}%",
                    value = d8.depth,
                    range = 0f..1f,
                ) { v ->
                    onUpdateConfig(config.copy(eightD = d8.copy(depth = v), activeSceneId = "custom"))
                }
            }
        }

        // 4. Loudness & Lookahead True-Peak Limiter
        val ld = config.loudness
        EffectVisualCard(
            stage = { LoudnessMeterVisual(config = ld) },
            title = mupaTr(id = "Loudness & Limiter", en = "Loudness & Limiter", zh = "响度与限制器"),
            subtitle = if (ld.enabled) {
                val boostStr = String.format(Locale.US, "+%.1f dB", ld.boostDb)
                mupaTr(
                    id = "$boostStr · Ceiling -0.5 dBFS",
                    en = "$boostStr · Ceiling -0.5 dBFS",
                    zh = "$boostStr · 上限 -0.5 dBFS",
                )
            } else {
                val limiterState = if (ld.limiterEnabled) {
                    mupaTr(id = "siaga", en = "standby", zh = "待命")
                } else {
                    mupaTr(id = "mati", en = "off", zh = "关闭")
                }
                mupaTr(
                    id = "Kompresor mati · Limiter $limiterState",
                    en = "Compressor off · Limiter $limiterState",
                    zh = "压缩器已关闭 · 限制器$limiterState",
                )
            },
            checked = ld.enabled,
            onCheckedChange = { on ->
                onUpdateConfig(config.copy(loudness = ld.copy(enabled = on), activeSceneId = "custom"))
            },
            expanded = ld.enabled,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mupaTr(id = "Lookahead Limiter (-0.5 dBFS)", en = "Lookahead Limiter (-0.5 dBFS)", zh = "前瞻限制器 (-0.5 dBFS)"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(mupaTr(id = "Cegah clipping saat boost & reverb menumpuk", en = "Prevents clipping when boost & reverb stack", zh = "增益与混响叠加时防止削波失真"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = ld.limiterEnabled,
                        onCheckedChange = { on ->
                            onUpdateConfig(config.copy(loudness = ld.copy(limiterEnabled = on), activeSceneId = "custom"))
                        },
                    )
                }
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LoudnessQuickPresets.forEach { (label, boost, comp) ->
                    val selected = abs(ld.boostDb - boost) < 0.1f && abs(ld.compression - comp) < 0.02f
                    val displayLabel = when (label) {
                        "Halus" -> mupaTr(id = "Halus", en = "Subtle", zh = "柔和")
                        "Punchy" -> mupaTr(id = "Punchy", en = "Punchy", zh = "强劲")
                        "Malam" -> mupaTr(id = "Malam", en = "Night", zh = "夜间")
                        "Max" -> mupaTr(id = "Max", en = "Max", zh = "最大")
                        else -> label
                    }
                    FxChip(label = displayLabel, selected = selected) {
                        onUpdateConfig(config.copy(loudness = ld.copy(boostDb = boost, compression = comp), activeSceneId = "custom"))
                    }
                }
            }
            FxInsetPanel {
                FxSliderRow(mupaTr(id = "Boost Gain", en = "Boost Gain", zh = "增益提升"), String.format(Locale.US, "+%.1f dB", ld.boostDb), ld.boostDb, 0f..12f) { v ->
                    onUpdateConfig(config.copy(loudness = ld.copy(boostDb = (v * 2f).roundToInt() / 2f), activeSceneId = "custom"))
                }
                FxSliderRow(mupaTr(id = "Kompresi", en = "Compression", zh = "压缩"), "${(ld.compression * 100f).roundToInt()}%", ld.compression, 0f..1f) { v ->
                    onUpdateConfig(config.copy(loudness = ld.copy(compression = v), activeSceneId = "custom"))
                }
            }
        }

        // 5. Seat Pan — Panggung stereo 2D interaktif (drag langsung + double-tap reset)
        val seat = config.seatPan
        EffectVisualCard(
            stage = {
                SeatPanStageVisual(
                    config = seat,
                    onChangePosition = { pan, depth ->
                        onUpdateConfig(
                            config.copy(
                                seatPan = seat.copy(enabled = true, pan = pan, depth = depth),
                                activeSceneId = "custom",
                            ),
                        )
                    },
                    onResetCenter = {
                        onUpdateConfig(
                            config.copy(
                                seatPan = MupaSeatPanConfig(enabled = false, pan = 0f, depth = 0f),
                                activeSceneId = "custom",
                            ),
                        )
                    },
                )
            },
            title = mupaTr(id = "Seat Pan", en = "Seat Pan", zh = "听位平移"),
            subtitle = if (seat.enabled) {
                val panStr = String.format(Locale.US, "%+.2f", seat.pan)
                val depthStr = String.format(Locale.US, "%+.2f", seat.depth)
                mupaTr(
                    id = "L/R $panStr · Depan $depthStr",
                    en = "L/R $panStr · Front $depthStr",
                    zh = "左右 $panStr · 前后 $depthStr",
                )
            } else {
                mupaTr(id = "Tengah (Netral)", en = "Center (Neutral)", zh = "居中（默认）")
            },
            checked = seat.enabled,
            onCheckedChange = { on ->
                onUpdateConfig(config.copy(seatPan = seat.copy(enabled = on), activeSceneId = "custom"))
            },
            onReset = if (seat.enabled) {
                { onUpdateConfig(config.copy(seatPan = MupaSeatPanConfig(), activeSceneId = "custom")) }
            } else null,
            expanded = seat.enabled,
        ) {
            FxCollapsibleLink(
                label = mupaTr(id = "Atur lewat slider angka", en = "Adjust with numeric sliders", zh = "使用数值滑块微调"),
                expanded = showSeatSliders,
                onToggle = { showSeatSliders = !showSeatSliders },
            )
            AnimatedVisibility(visible = showSeatSliders) {
                FxInsetPanel {
                    FxSliderRow(mupaTr(id = "Kiri / Kanan", en = "Left / Right", zh = "左 / 右"), String.format(Locale.US, "%+.2f", seat.pan), seat.pan, -1f..1f) { v ->
                        onUpdateConfig(config.copy(seatPan = seat.copy(pan = v), activeSceneId = "custom"))
                    }
                    FxSliderRow(mupaTr(id = "Jauh / Dekat", en = "Far / Near", zh = "远 / 近"), String.format(Locale.US, "%+.2f", seat.depth), seat.depth, -1f..1f) { v ->
                        onUpdateConfig(config.copy(seatPan = seat.copy(depth = v), activeSceneId = "custom"))
                    }
                }
            }
        }
    }
}

@Composable
private fun localizedFxSceneLabel(scene: MupaFxScenePreset): String = when (scene) {
    MupaFxScenePreset.OFF -> mupaTr(id = scene.label, en = "Off", zh = "关闭")
    MupaFxScenePreset.SLOWED_REVERB -> mupaTr(id = scene.label, en = scene.label, zh = "慢放 + 混响")
    MupaFxScenePreset.STUDIO_WARM -> mupaTr(id = scene.label, en = scene.label, zh = "暖色录音室")
    MupaFxScenePreset.HEADPHONE_AIR -> mupaTr(id = scene.label, en = scene.label, zh = "耳机空气感")
    MupaFxScenePreset.LATE_NIGHT -> mupaTr(id = scene.label, en = scene.label, zh = "深夜模式")
    MupaFxScenePreset.EIGHT_D_ORBIT -> mupaTr(id = scene.label, en = scene.label, zh = "8D 环绕")
}

@Composable
private fun localizedReverbPresetLabel(preset: MupaReverbPreset): String = when (preset) {
    MupaReverbPreset.ROOM -> mupaTr(id = preset.label, en = preset.label, zh = "房间")
    MupaReverbPreset.STUDIO -> mupaTr(id = preset.label, en = preset.label, zh = "录音室")
    MupaReverbPreset.BATHROOM -> mupaTr(id = preset.label, en = preset.label, zh = "浴室")
    MupaReverbPreset.PLATE -> mupaTr(id = preset.label, en = preset.label, zh = "板式")
    MupaReverbPreset.HALL -> mupaTr(id = preset.label, en = preset.label, zh = "大厅")
    MupaReverbPreset.CATHEDRAL -> mupaTr(id = preset.label, en = preset.label, zh = "大教堂")
    MupaReverbPreset.STADIUM -> mupaTr(id = preset.label, en = preset.label, zh = "体育场")
    MupaReverbPreset.DREAMY -> mupaTr(id = preset.label, en = preset.label, zh = "梦幻")
}

private val CrossfeedQuickPresets = listOf(
    Triple("Ringan", 700f, 4.5f),
    Triple("Natural", 700f, 6.0f),
    Triple("Kuat", 650f, 9.5f),
)

private val EightDQuickPresets = listOf(
    "Santai" to MupaEightDConfig(enabled = true, rotationSpeedHz = 0.08f, depth = 0.48f),
    "Seimbang" to MupaEightDConfig(enabled = true, rotationSpeedHz = 0.14f, depth = 0.82f),
    "Ekstrem" to MupaEightDConfig(enabled = true, rotationSpeedHz = 0.40f, depth = 1.0f),
)

private val LoudnessQuickPresets = listOf(
    Triple("Halus", 2.0f, 0.15f),
    Triple("Punchy", 4.0f, 0.30f),
    Triple("Malam", 3.0f, 0.85f),
    Triple("Max", 9.0f, 0.50f),
)

@Composable
private fun EffectVisualCard(
    stage: @Composable () -> Unit,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    expanded: Boolean,
    onReset: (() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    options: @Composable ColumnScope.() -> Unit,
) {
    val cardShape = RoundedCornerShape(24.dp)
    val tonalFill = mupaAppleTonalFill()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(tonalFill)
            .drawBehind {
                val r = 24.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 0.55.dp.toPx()),
                )
            }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        stage()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(
                                if (checked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.40f),
                            ),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 15.dp),
                )
            }
            if (onReset != null) {
                IconButton(onClick = onReset, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = mupaTr(id = "Reset $title", en = "Reset $title", zh = "重置 $title"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                options()
            }
        }
        footer?.invoke(this)
    }
}

@Composable
private fun FxInsetPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(mupaAppleTonalFill())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
private fun FxSegmentedRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(MupaRadii.Pill)
            .background(mupaAppleTonalFill())
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(MupaRadii.Pill)
                    .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FxCollapsibleLink(
    label: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = accent)
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun FxChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    MupaAppleTonalPill(
        label = label,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun FxSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                valueText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
        )
    }
}
