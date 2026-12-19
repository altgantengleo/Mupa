package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.playback.fx.MupaSpatialMode
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Layar Efek & Reverb Mupa v7.3.0 (100% Pure Kotlin 32-bit Float DSP):
 * - Scene Preset 1-tap termasuk `Slowed + Reverb` (0.85× + Dreamy, lirik YouLyPlus tetap sinkron!)
 * - Tampilan simpel secara default + panel "Lanjutan" yang dapat dibuka sesuai kebutuhan.
 */
@OptIn(ExperimentalLayoutApi::class)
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

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Info profil per-perangkat & tombol reset cepat
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .mupaThemeCardSurface(shape = RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Profil: $activeDeviceLabel",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (config.hasAnyEffectEnabled) {
                        "32-bit Float DSP · ${config.activeEffectCount} efek aktif"
                    } else {
                        "Pure Bypass · 0% CPU"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset semua efek", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(0.dp))
                Text("Reset", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        // Scene Preset 1-Tap
        FxCard(title = "Scene 1-Tap", subtitle = "Kecepatan aktif: ${String.format(Locale.US, "%.2f×", playbackSpeed)}") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaFxScenePreset.entries.forEach { scene ->
                    val selected = if (scene == MupaFxScenePreset.OFF) {
                        !config.hasAnyEffectEnabled
                    } else {
                        config.hasAnyEffectEnabled && config.activeSceneId == scene.id
                    }
                    FxChip(
                        label = scene.label,
                        selected = selected,
                        onClick = { onApplyScene(scene) },
                    )
                }
            }
        }

        // Reverb Freeverb+ (8 Preset)
        val rev = config.reverb
        FxCard(
            title = "Reverb Ruang (Freeverb+)",
            subtitle = if (rev.enabled) "Bass low-cut ${rev.lowCutHz.roundToInt()} Hz · pre-delay ${rev.preDelayMs.roundToInt()} ms" else "Nonaktif",
            trailing = {
                Switch(
                    checked = rev.enabled,
                    onCheckedChange = { on ->
                        onUpdateConfig(config.copy(reverb = rev.copy(enabled = on), activeSceneId = "custom"))
                    },
                )
            },
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaReverbPreset.entries.forEach { preset ->
                    FxChip(
                        label = preset.label,
                        selected = rev.enabled && rev.presetId == preset.id,
                        onClick = {
                            onUpdateConfig(config.copy(reverb = rev.withPreset(preset), activeSceneId = "custom"))
                        },
                    )
                }
            }
            AnimatedVisibility(visible = rev.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FxSliderRow(
                        label = "Mix",
                        valueText = "${(rev.mix * 100f).roundToInt()}%",
                        value = rev.mix,
                        range = 0f..1f,
                        onChange = { v -> onUpdateConfig(config.copy(reverb = rev.copy(mix = v, presetId = "custom"), activeSceneId = "custom")) },
                    )
                    FxSliderRow(
                        label = "Ukuran Ruang",
                        valueText = "${(rev.roomSize * 100f).roundToInt()}%",
                        value = rev.roomSize,
                        range = 0f..1f,
                        onChange = { v -> onUpdateConfig(config.copy(reverb = rev.copy(roomSize = v, presetId = "custom"), activeSceneId = "custom")) },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showReverbAdvanced = !showReverbAdvanced }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Lanjutan Reverb", style = MaterialTheme.typography.labelMedium, color = accent)
                        Icon(
                            imageVector = if (showReverbAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = accent,
                        )
                    }
                    AnimatedVisibility(visible = showReverbAdvanced) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            FxSliderRow(
                                label = "Damping",
                                valueText = "${(rev.damping * 100f).roundToInt()}%",
                                value = rev.damping,
                                range = 0f..1f,
                                onChange = { v -> onUpdateConfig(config.copy(reverb = rev.copy(damping = v, presetId = "custom"), activeSceneId = "custom")) },
                            )
                            FxSliderRow(
                                label = "Lebar Stereo",
                                valueText = "${(rev.width * 100f).roundToInt()}%",
                                value = rev.width,
                                range = 0f..1f,
                                onChange = { v -> onUpdateConfig(config.copy(reverb = rev.copy(width = v, presetId = "custom"), activeSceneId = "custom")) },
                            )
                            FxSliderRow(
                                label = "Pre-Delay",
                                valueText = "${rev.preDelayMs.roundToInt()} ms",
                                value = rev.preDelayMs,
                                range = 0f..80f,
                                onChange = { v -> onUpdateConfig(config.copy(reverb = rev.copy(preDelayMs = v, presetId = "custom"), activeSceneId = "custom")) },
                            )
                            FxSliderRow(
                                label = "Bass Low-Cut",
                                valueText = "${rev.lowCutHz.roundToInt()} Hz",
                                value = rev.lowCutHz,
                                range = 10f..600f,
                                onChange = { v -> onUpdateConfig(config.copy(reverb = rev.copy(lowCutHz = v, presetId = "custom"), activeSceneId = "custom")) },
                            )
                        }
                    }
                }
            }
        }

        // Spatial Audio (BS2B Crossfeed / Virtual Speakers / Mono)
        val sp = config.spatial
        FxCard(
            title = "Spatial Audio",
            subtitle = if (sp.enabled) sp.mode.label else "Nonaktif",
            trailing = {
                Switch(
                    checked = sp.enabled,
                    onCheckedChange = { on ->
                        onUpdateConfig(config.copy(spatial = sp.copy(enabled = on), activeSceneId = "custom"))
                    },
                )
            },
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MupaSpatialMode.entries.forEach { mode ->
                    FxChip(
                        label = mode.label,
                        selected = sp.enabled && sp.mode == mode,
                        onClick = {
                            onUpdateConfig(config.copy(spatial = sp.copy(enabled = true, mode = mode), activeSceneId = "custom"))
                        },
                    )
                }
            }
            AnimatedVisibility(visible = sp.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FxSliderRow(
                        label = "Intensitas",
                        valueText = "${(sp.amount * 100f).roundToInt()}%",
                        value = sp.amount,
                        range = 0f..1f,
                        onChange = { v -> onUpdateConfig(config.copy(spatial = sp.copy(amount = v), activeSceneId = "custom")) },
                    )
                    if (sp.mode != MupaSpatialMode.MONO) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showSpatialAdvanced = !showSpatialAdvanced }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Lanjutan Spatial", style = MaterialTheme.typography.labelMedium, color = accent)
                            Icon(
                                imageVector = if (showSpatialAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = accent,
                            )
                        }
                        AnimatedVisibility(visible = showSpatialAdvanced) {
                            if (sp.mode == MupaSpatialMode.CROSSFEED) {
                                Column {
                                    FxSliderRow(
                                        label = "Cutoff Crossfeed",
                                        valueText = "${sp.cutoffHz.roundToInt()} Hz",
                                        value = sp.cutoffHz,
                                        range = 300f..1_500f,
                                        onChange = { v -> onUpdateConfig(config.copy(spatial = sp.copy(cutoffHz = v), activeSceneId = "custom")) },
                                    )
                                    FxSliderRow(
                                        label = "Feed Level",
                                        valueText = String.format(Locale.US, "%.1f dB", sp.feedDb),
                                        value = sp.feedDb,
                                        range = 1.5f..12f,
                                        onChange = { v -> onUpdateConfig(config.copy(spatial = sp.copy(feedDb = v), activeSceneId = "custom")) },
                                    )
                                }
                            } else {
                                FxSliderRow(
                                    label = "Sudut Speaker",
                                    valueText = "${sp.speakerAngleDeg.roundToInt()}°",
                                    value = sp.speakerAngleDeg,
                                    range = 10f..60f,
                                    onChange = { v -> onUpdateConfig(config.copy(spatial = sp.copy(speakerAngleDeg = v), activeSceneId = "custom")) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Loudness Compressor & Lookahead Peak Limiter
        val ld = config.loudness
        FxCard(
            title = "Loudness & Limiter",
            subtitle = if (ld.enabled) {
                "Boost +${String.format(Locale.US, "%.1f", ld.boostDb)} dB · Limiter -0.5 dBFS"
            } else {
                "Kompresor mati · Limiter ${if (ld.limiterEnabled) "siaga" else "mati"}"
            },
            trailing = {
                Switch(
                    checked = ld.enabled,
                    onCheckedChange = { on ->
                        onUpdateConfig(config.copy(loudness = ld.copy(enabled = on), activeSceneId = "custom"))
                    },
                )
            },
        ) {
            AnimatedVisibility(visible = ld.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FxSliderRow(
                        label = "Boost Gain",
                        valueText = "+${String.format(Locale.US, "%.1f", ld.boostDb)} dB",
                        value = ld.boostDb,
                        range = 0f..12f,
                        onChange = { v -> onUpdateConfig(config.copy(loudness = ld.copy(boostDb = v), activeSceneId = "custom")) },
                    )
                    FxSliderRow(
                        label = "Kompresi",
                        valueText = "${(ld.compression * 100f).roundToInt()}%",
                        value = ld.compression,
                        range = 0f..1f,
                        onChange = { v -> onUpdateConfig(config.copy(loudness = ld.copy(compression = v), activeSceneId = "custom")) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lookahead Peak Limiter (-0.5 dBFS)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Mencegah clipping saat boost / ekor reverb menumpuk", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = ld.limiterEnabled,
                    onCheckedChange = { on ->
                        onUpdateConfig(config.copy(loudness = ld.copy(limiterEnabled = on), activeSceneId = "custom"))
                    },
                )
            }
        }

        // 8D Orbit
        val d8 = config.eightD
        FxCard(
            title = "8D Orbit",
            subtitle = if (d8.enabled) "Putar ${String.format(Locale.US, "%.2f", d8.rotationSpeedHz)} Hz" else "Nonaktif",
            trailing = {
                Switch(
                    checked = d8.enabled,
                    onCheckedChange = { on ->
                        onUpdateConfig(config.copy(eightD = d8.copy(enabled = on), activeSceneId = "custom"))
                    },
                )
            },
        ) {
            AnimatedVisibility(visible = d8.enabled) {
                Column {
                    FxSliderRow(
                        label = "Kecepatan Putar",
                        valueText = "${String.format(Locale.US, "%.2f", d8.rotationSpeedHz)} Hz",
                        value = d8.rotationSpeedHz,
                        range = 0.05f..0.50f,
                        onChange = { v -> onUpdateConfig(config.copy(eightD = d8.copy(rotationSpeedHz = v), activeSceneId = "custom")) },
                    )
                    FxSliderRow(
                        label = "Kedalaman Orbit",
                        valueText = "${(d8.depth * 100f).roundToInt()}%",
                        value = d8.depth,
                        range = 0f..1f,
                        onChange = { v -> onUpdateConfig(config.copy(eightD = d8.copy(depth = v), activeSceneId = "custom")) },
                    )
                }
            }
        }

        // Seat Pan
        val seat = config.seatPan
        FxCard(
            title = "Seat Pan (Posisi Duduk)",
            subtitle = if (seat.enabled) "Geser fokus L/R & kedalaman panggung" else "Tengah (Netral)",
            trailing = {
                Switch(
                    checked = seat.enabled,
                    onCheckedChange = { on ->
                        onUpdateConfig(config.copy(seatPan = seat.copy(enabled = on), activeSceneId = "custom"))
                    },
                )
            },
        ) {
            AnimatedVisibility(visible = seat.enabled) {
                Column {
                    FxSliderRow(
                        label = "Kiri / Kanan",
                        valueText = String.format(Locale.US, "%+.2f", seat.pan),
                        value = seat.pan,
                        range = -1f..1f,
                        onChange = { v -> onUpdateConfig(config.copy(seatPan = seat.copy(pan = v), activeSceneId = "custom")) },
                    )
                    FxSliderRow(
                        label = "Jauh / Dekat",
                        valueText = String.format(Locale.US, "%+.2f", seat.depth),
                        value = seat.depth,
                        range = -1f..1f,
                        onChange = { v -> onUpdateConfig(config.copy(seatPan = seat.copy(depth = v), activeSceneId = "custom")) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FxCard(
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .mupaThemeCardSurface(shape = RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing?.invoke()
        }
        content()
    }
}

@Composable
private fun FxChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .clip(MupaRadii.Pill)
            .background(if (selected) accent.copy(alpha = 0.20f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = MupaRadii.Pill,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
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
            Text(valueText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
        )
    }
}
