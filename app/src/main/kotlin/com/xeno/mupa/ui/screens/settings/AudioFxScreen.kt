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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.MupaRadii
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
        // Ringkasan profil output aktif + tombol Reset global
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .mupaThemeCardSurface(shape = RoundedCornerShape(18.dp))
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
                        "${config.activeEffectCount} FX aktif · ${String.format(Locale.US, "%.2f×", playbackSpeed)} · 32-bit Float"
                    } else {
                        "Pure Bypass · 0% CPU · ${String.format(Locale.US, "%.2f×", playbackSpeed)}"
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
                    contentDescription = "Reset semua efek",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
                Text("Reset", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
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
                    label = scene.label,
                    selected = selected,
                    onClick = { onApplyScene(scene) },
                )
            }
        }

        // 1. Reverb (Freeverb+) — drag dinding kanan untuk ubah roomSize langsung
        val rev = config.reverb
        val revPresetLabel = MupaReverbPreset.entries.firstOrNull { it.id == rev.presetId }?.label ?: "Custom"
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
            title = "Reverb Ruang",
            subtitle = if (rev.enabled) "$revPresetLabel · ${(rev.mix * 100f).roundToInt()}% mix" else "Nonaktif",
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
                        label = preset.label,
                        selected = rev.presetId == preset.id,
                        onClick = {
                            onUpdateConfig(config.copy(reverb = rev.withPreset(preset), activeSceneId = "custom"))
                        },
                    )
                }
                if (MupaReverbPreset.entries.none { it.id == rev.presetId }) {
                    FxChip(label = "Custom", selected = true, onClick = {})
                }
            }
            FxInsetPanel {
                FxSliderRow("Mix", "${(rev.mix * 100f).roundToInt()}%", rev.mix, 0f..1f) { v ->
                    onUpdateConfig(config.copy(reverb = rev.copy(mix = v, presetId = "custom"), activeSceneId = "custom"))
                }
                FxSliderRow("Ukuran Ruang", "${(rev.roomSize * 100f).roundToInt()}%", rev.roomSize, 0f..1f) { v ->
                    onUpdateConfig(config.copy(reverb = rev.copy(roomSize = v, presetId = "custom"), activeSceneId = "custom"))
                }
                FxCollapsibleLink(
                    label = "Lanjutan Reverb",
                    expanded = showReverbAdvanced,
                    onToggle = { showReverbAdvanced = !showReverbAdvanced },
                )
                AnimatedVisibility(visible = showReverbAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FxSliderRow("Damping", "${(rev.damping * 100f).roundToInt()}%", rev.damping, 0f..1f) { v ->
                            onUpdateConfig(config.copy(reverb = rev.copy(damping = v, presetId = "custom"), activeSceneId = "custom"))
                        }
                        FxSliderRow("Lebar Stereo", "${(rev.width * 100f).roundToInt()}%", rev.width, 0f..1f) { v ->
                            onUpdateConfig(config.copy(reverb = rev.copy(width = v, presetId = "custom"), activeSceneId = "custom"))
                        }
                        FxSliderRow("Pre-Delay", "${rev.preDelayMs.roundToInt()} ms", rev.preDelayMs, 0f..80f) { v ->
                            onUpdateConfig(config.copy(reverb = rev.copy(preDelayMs = v, presetId = "custom"), activeSceneId = "custom"))
                        }
                        FxSliderRow("Bass Low-Cut", "${rev.lowCutHz.roundToInt()} Hz", rev.lowCutHz, 10f..600f) { v ->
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
            title = "Spatial Audio",
            subtitle = if (sp.enabled) sp.mode.label else "Nonaktif",
            checked = sp.enabled,
            onCheckedChange = { on ->
                onUpdateConfig(config.copy(spatial = sp.copy(enabled = on), activeSceneId = "custom"))
            },
            expanded = sp.enabled,
        ) {
            FxSegmentedRow(
                options = MupaSpatialMode.entries.map {
                    when (it) {
                        MupaSpatialMode.CROSSFEED -> "Crossfeed"
                        MupaSpatialMode.VIRTUAL_SPEAKERS -> "Speakers"
                        MupaSpatialMode.MONO -> "Mono"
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
                        FxChip(label = label, selected = selected) {
                            onUpdateConfig(config.copy(spatial = sp.copy(cutoffHz = cutoff, feedDb = feed), activeSceneId = "custom"))
                        }
                    }
                }
            }
            if (sp.mode != MupaSpatialMode.MONO) {
                FxInsetPanel {
                    FxSliderRow("Intensitas", "${(sp.amount * 100f).roundToInt()}%", sp.amount, 0f..1f) { v ->
                        onUpdateConfig(config.copy(spatial = sp.copy(amount = v), activeSceneId = "custom"))
                    }
                    FxCollapsibleLink(
                        label = "Lanjutan Spatial",
                        expanded = showSpatialAdvanced,
                        onToggle = { showSpatialAdvanced = !showSpatialAdvanced },
                    )
                    AnimatedVisibility(visible = showSpatialAdvanced) {
                        if (sp.mode == MupaSpatialMode.CROSSFEED) {
                            Column {
                                FxSliderRow("Cutoff", "${sp.cutoffHz.roundToInt()} Hz", sp.cutoffHz, 300f..1_500f) { v ->
                                    onUpdateConfig(config.copy(spatial = sp.copy(cutoffHz = v), activeSceneId = "custom"))
                                }
                                FxSliderRow("Feed Level", String.format(Locale.US, "−%.1f dB", sp.feedDb), sp.feedDb, 1.5f..12f) { v ->
                                    onUpdateConfig(config.copy(spatial = sp.copy(feedDb = v), activeSceneId = "custom"))
                                }
                            }
                        } else {
                            FxSliderRow("Sudut Speaker", "±${sp.speakerAngleDeg.roundToInt()}°", sp.speakerAngleDeg, 10f..60f) { v ->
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
            title = "8D Orbit",
            subtitle = if (d8.enabled) {
                String.format(Locale.US, "%.2f Hz · %.1f dtk/putaran", d8.rotationSpeedHz, 1f / d8.rotationSpeedHz.coerceAtLeast(0.05f))
            } else {
                "Nonaktif"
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
                    FxChip(label = label, selected = selected) {
                        onUpdateConfig(config.copy(eightD = preset, activeSceneId = "custom"))
                    }
                }
            }
            FxInsetPanel {
                FxSliderRow(
                    label = "Kecepatan Putar",
                    valueText = String.format(Locale.US, "%.2f Hz", d8.rotationSpeedHz),
                    value = d8.rotationSpeedHz,
                    range = 0.05f..0.50f,
                ) { v ->
                    onUpdateConfig(config.copy(eightD = d8.copy(rotationSpeedHz = v), activeSceneId = "custom"))
                }
                FxSliderRow(
                    label = "Kedalaman Orbit",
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
            title = "Loudness & Limiter",
            subtitle = if (ld.enabled) {
                String.format(Locale.US, "+%.1f dB · Ceiling -0.5 dBFS", ld.boostDb)
            } else {
                "Kompresor mati · Limiter ${if (ld.limiterEnabled) "siaga" else "mati"}"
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
                        Text("Lookahead Limiter (-0.5 dBFS)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("Cegah clipping saat boost & reverb menumpuk", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    FxChip(label = label, selected = selected) {
                        onUpdateConfig(config.copy(loudness = ld.copy(boostDb = boost, compression = comp), activeSceneId = "custom"))
                    }
                }
            }
            FxInsetPanel {
                FxSliderRow("Boost Gain", String.format(Locale.US, "+%.1f dB", ld.boostDb), ld.boostDb, 0f..12f) { v ->
                    onUpdateConfig(config.copy(loudness = ld.copy(boostDb = (v * 2f).roundToInt() / 2f), activeSceneId = "custom"))
                }
                FxSliderRow("Kompresi", "${(ld.compression * 100f).roundToInt()}%", ld.compression, 0f..1f) { v ->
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
            title = "Seat Pan",
            subtitle = if (seat.enabled) {
                String.format(Locale.US, "L/R %+.2f · Depan %+.2f", seat.pan, seat.depth)
            } else {
                "Tengah (Netral)"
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
                label = "Atur lewat slider angka",
                expanded = showSeatSliders,
                onToggle = { showSeatSliders = !showSeatSliders },
            )
            AnimatedVisibility(visible = showSeatSliders) {
                FxInsetPanel {
                    FxSliderRow("Kiri / Kanan", String.format(Locale.US, "%+.2f", seat.pan), seat.pan, -1f..1f) { v ->
                        onUpdateConfig(config.copy(seatPan = seat.copy(pan = v), activeSceneId = "custom"))
                    }
                    FxSliderRow("Jauh / Dekat", String.format(Locale.US, "%+.2f", seat.depth), seat.depth, -1f..1f) { v ->
                        onUpdateConfig(config.copy(seatPan = seat.copy(depth = v), activeSceneId = "custom"))
                    }
                }
            }
        }
    }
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .mupaThemeCardSurface(shape = RoundedCornerShape(24.dp))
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
                        contentDescription = "Reset $title",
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
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f))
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
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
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
                    .background(if (selected) accent.copy(alpha = 0.22f) else androidx.compose.ui.graphics.Color.Transparent)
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
