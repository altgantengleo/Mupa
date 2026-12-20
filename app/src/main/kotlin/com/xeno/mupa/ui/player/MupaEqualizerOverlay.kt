package com.xeno.mupa.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.data.audio.AutoEqHeadphoneEntry
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import kotlin.math.roundToInt

enum class AudioSpeedPitchPreset(
    val label: String,
    val speed: Float,
    val pitch: Float,
) {
    NORMAL("Normal", 1.00f, 1.00f),
    SLOWED("Slowed", 0.85f, 0.88f),
    DREAMY("Dreamy", 0.92f, 0.94f),
    NIGHTCORE("Nightcore", 1.20f, 1.15f),
}

/** Label indikator nyata untuk pil header Full Player & menu ⋮ (null saat Normal 1.0× / 1.0×). */
fun formatStudioSpeedPitchBadge(speed: Float, pitch: Float): String? {
    val speedActive = kotlin.math.abs(speed - 1.0f) > 0.015f
    val pitchActive = kotlin.math.abs(pitch - 1.0f) > 0.015f
    if (!speedActive && !pitchActive) return null
    val preset = AudioSpeedPitchPreset.entries.firstOrNull { p ->
        p != AudioSpeedPitchPreset.NORMAL &&
            kotlin.math.abs(speed - p.speed) < 0.02f &&
            kotlin.math.abs(pitch - p.pitch) < 0.02f
    }
    if (preset != null) return preset.label
    return if (speedActive) {
        val raw = String.format(java.util.Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')
        if (raw.contains('.')) "${raw}×" else "${raw}.0×"
    } else {
        String.format(
            java.util.Locale.US,
            mupaText(id = "Nada %.2f×", en = "Pitch %.2f×", zh = "音调 %.2f×"),
            pitch,
        )
    }
}

/**
 * Overlay Equalizer 5-Band profesional (Mupa Fase 2R) + Studio Kecepatan & Pitch (v6.0.0)
 * dengan 5 preset standar (Flat, Vocal, Bass, Treble, Warm) + Kustom.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MupaEqualizerOverlay(
    activePreset: EqPreset,
    bandGainsDb: List<Float>,
    onSelectPreset: (EqPreset) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    subBassPunchDb: Float = 0f,
    onSubBassPunchChange: (Float) -> Unit = {},
    activeAudioProfileLabel: String = "Speaker HP",
    volumeBoostPercent: Int = FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT,
    onVolumeBoostChange: (Int) -> Unit = {},
    playbackSpeed: Float = 1.0f,
    onPlaybackSpeedChange: (Float) -> Unit = {},
    playbackPitch: Float = 1.0f,
    onPlaybackPitchChange: (Float) -> Unit = {},
    onApplySpeedAndPitch: (Float, Float) -> Unit = { s, _ -> onPlaybackSpeedChange(s) },
    isPerSongTuningEnabled: Boolean = false,
    onTogglePerSongTuning: () -> Unit = {},
    autoEqQuery: String = "",
    autoEqResults: List<AutoEqHeadphoneEntry> = emptyList(),
    isSearchingAutoEq: Boolean = false,
    activeAutoEqName: String? = null,
    onAutoEqQueryChange: (String) -> Unit = {},
    onApplyAutoEqEntry: (AutoEqHeadphoneEntry) -> Unit = {},
    activeOutputRouteName: String = "Speaker HP",
    activeOutputCodecLabel: String = "Internal DAC PCM",
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val bg = if (appearance.isOledMode) MupaPalette.OledBackground else MaterialTheme.colorScheme.background
    val presetLabel = if (activePreset == EqPreset.CUSTOM) {
        mupaTr(id = activePreset.label, en = "Custom", zh = "自定义")
    } else {
        activePreset.label
    }
    val profileLabel = if (activeAudioProfileLabel == "Speaker HP") {
        mupaTr(id = "Speaker HP", en = "Phone Speaker", zh = "手机扬声器")
    } else {
        activeAudioProfileLabel
    }
    val outputRouteLabel = if (activeOutputRouteName == "Speaker HP") {
        mupaTr(id = "Speaker HP", en = "Phone Speaker", zh = "手机扬声器")
    } else {
        activeOutputRouteName
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mupaTr(id = "Equalizer 5-Band", en = "5-Band Equalizer", zh = "5段均衡器"),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = mupaTr(
                        id = "Preset: $presetLabel · Profil: $profileLabel",
                        en = "Preset: $presetLabel · Profile: $profileLabel",
                        zh = "预设：$presetLabel · 配置：$profileLabel",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = mupaTr(id = "Tutup Equalizer", en = "Close Equalizer", zh = "关闭均衡器"),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = isPerSongTuningEnabled,
                onClick = onTogglePerSongTuning,
                label = {
                    Text(
                        if (isPerSongTuningEnabled) {
                            mupaTr(id = "Khusus Lagu Ini · Aktif", en = "This Song · On", zh = "仅当前歌曲 · 开启")
                        } else {
                            mupaTr(id = "Khusus Lagu Ini", en = "This Song", zh = "仅当前歌曲")
                        },
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
            )
            val eqHaptics = LocalMupaHaptics.current
            EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { preset ->
                FilterChip(
                    selected = activePreset == preset,
                    onClick = {
                        eqHaptics.click()
                        onSelectPreset(preset)
                    },
                    label = { Text(preset.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MupaPalette.LogoCharcoal,
                    ),
                )
            }
        }

        FiveBandEqualizerProcessor.BAND_LABELS.forEachIndexed { index, label ->
            val gain = bandGainsDb.getOrElse(index) { 0f }
            val rounded = gain.roundToInt()
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${if (rounded > 0) "+" else ""}$rounded dB",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (rounded != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val bandHaptics = LocalMupaHaptics.current
                Slider(
                    value = gain,
                    onValueChange = { value ->
                        val next = value.roundToInt().toFloat()
                        if (next != gain) {
                            if (next == 0f) bandHaptics.confirm() else bandHaptics.tick()
                            onBandGainChange(index, next)
                        }
                    },
                    valueRange = FiveBandEqualizerProcessor.MIN_GAIN_DB..FiveBandEqualizerProcessor.MAX_GAIN_DB,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Sub-Bass Punch (45 Hz — khusus Phonk, Montagem, Hardtekk; tersimpan per perangkat)
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val sbRound = subBassPunchDb.roundToInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = mupaTr(
                            id = "Sub-Bass Punch (45 Hz)",
                            en = "Sub-Bass Punch (45 Hz)",
                            zh = "超低音冲击 (45 Hz)",
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = mupaTr(
                            id = "Tersimpan otomatis untuk $profileLabel",
                            en = "Auto-saved for $profileLabel",
                            zh = "已为 $profileLabel 自动保存",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (sbRound > 0) "+$sbRound dB" else "0 dB",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (sbRound > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val subBassHaptics = LocalMupaHaptics.current
            Slider(
                value = subBassPunchDb,
                onValueChange = { raw ->
                    val next = raw.roundToInt().toFloat().coerceIn(0f, FiveBandEqualizerProcessor.MAX_GAIN_DB)
                    if (next != subBassPunchDb) {
                        subBassHaptics.tick()
                        onSubBassPunchChange(next)
                    }
                },
                valueRange = 0f..FiveBandEqualizerProcessor.MAX_GAIN_DB,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Volume Boost 100% - 200% (Soft-Limiter Preamp)
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = mupaTr(id = "Penguat Volume", en = "Volume Boost", zh = "音量增强"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (volumeBoostPercent > 100) {
                            mupaTr(
                                id = "Limiter halus aktif · lebih lantang tanpa retak",
                                en = "Smooth limiter on · louder without crackle",
                                zh = "平滑限幅已开启 · 响亮不破音",
                            )
                        } else {
                            mupaTr(
                                id = "Normal (100% · tanpa penguatan)",
                                en = "Normal (100% · no boost)",
                                zh = "正常（100% · 无增益）",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "$volumeBoostPercent%",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (volumeBoostPercent > 100) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val boostHaptics = LocalMupaHaptics.current
            Slider(
                value = volumeBoostPercent.toFloat(),
                onValueChange = { raw ->
                    val stepped = raw.roundToInt().coerceIn(
                        FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT,
                        FiveBandEqualizerProcessor.MAX_VOLUME_BOOST_PERCENT,
                    )
                    if (stepped != volumeBoostPercent) {
                        if (stepped == FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT) {
                            boostHaptics.confirm()
                        } else if (stepped % 10 == 0) {
                            boostHaptics.tick()
                        }
                        onVolumeBoostChange(stepped)
                    }
                },
                valueRange = FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT.toFloat()..FiveBandEqualizerProcessor.MAX_VOLUME_BOOST_PERCENT.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(100, 125, 150, 175, 200).forEach { pct ->
                    FilterChip(
                        selected = volumeBoostPercent == pct,
                        onClick = { onVolumeBoostChange(pct) },
                        label = { Text("$pct%") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MupaPalette.LogoCharcoal,
                        ),
                    )
                }
            }
        }

        // v6.0.0: Kartu Studio Kecepatan & Nada (slider 120Hz mulus + commit 1x bersih saat lepas jari -> 0 patah-patah!)
        var draftSpeed by remember { mutableFloatStateOf(playbackSpeed) }
        var draftPitch by remember { mutableFloatStateOf(playbackPitch) }
        var isDraggingSpeed by remember { mutableStateOf(false) }
        var isDraggingPitch by remember { mutableStateOf(false) }
        LaunchedEffect(playbackSpeed) {
            if (!isDraggingSpeed) draftSpeed = playbackSpeed
        }
        LaunchedEffect(playbackPitch) {
            if (!isDraggingPitch) draftPitch = playbackPitch
        }
        val isCustomSpeedOrPitch = kotlin.math.abs(draftSpeed - 1.0f) > 0.01f ||
            kotlin.math.abs(draftPitch - 1.0f) > 0.01f
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MupaRadii.ArtworkMedium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mupaTr(
                            id = "Studio Kecepatan & Nada",
                            en = "Speed & Pitch Studio",
                            zh = "倍速与音调工作室",
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = mupaTr(
                            id = "Mode Slowed, Dreamy, Nightcore, atau atur manual",
                            en = "Slowed, Dreamy, Nightcore, or manual tuning",
                            zh = "Slowed、Dreamy、Nightcore 或手动调节",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isCustomSpeedOrPitch) {
                    Text(
                        text = mupaTr(id = "Reset", en = "Reset", zh = "重置"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable {
                                draftSpeed = 1.0f
                                draftPitch = 1.0f
                                onApplySpeedAndPitch(1.0f, 1.0f)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            val speedHaptics = LocalMupaHaptics.current
            // 1 baris 4 preset simetris (Normal · Slowed · Dreamy · Nightcore)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AudioSpeedPitchPreset.entries.forEach { preset ->
                    val isSelected = kotlin.math.abs(draftSpeed - preset.speed) < 0.02f &&
                        kotlin.math.abs(draftPitch - preset.pitch) < 0.02f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MupaRadii.Pill)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                            .clickable {
                                speedHaptics.confirm()
                                draftSpeed = preset.speed
                                draftPitch = preset.pitch
                                onApplySpeedAndPitch(preset.speed, preset.pitch)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isSelected) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Slider Kecepatan (120Hz draft lokal + coalescing 55ms -> instan & bebas stutter)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = mupaTr(id = "Kecepatan", en = "Speed", zh = "倍速"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.2f×", draftSpeed),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (kotlin.math.abs(draftSpeed - 1.0f) > 0.01f) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                Slider(
                    value = draftSpeed.coerceIn(0.50f, 2.00f),
                    onValueChange = { raw ->
                        isDraggingSpeed = true
                        val stepped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.50f, 2.0f)
                        if (stepped != draftSpeed) {
                            draftSpeed = stepped
                            if (stepped == 1.0f) speedHaptics.confirm() else speedHaptics.tick()
                        }
                    },
                    onValueChangeFinished = {
                        isDraggingSpeed = false
                        onPlaybackSpeedChange(draftSpeed)
                    },
                    valueRange = 0.50f..2.00f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Slider Nada / Pitch (120Hz draft lokal + coalescing 55ms -> instan & bebas stutter)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = mupaTr(id = "Nada (Pitch)", en = "Pitch", zh = "音调"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.2f×", draftPitch),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (kotlin.math.abs(draftPitch - 1.0f) > 0.01f) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                Slider(
                    value = draftPitch.coerceIn(0.75f, 1.25f),
                    onValueChange = { raw ->
                        isDraggingPitch = true
                        val stepped = ((raw * 100f).roundToInt() / 100f).coerceIn(0.75f, 1.25f)
                        if (kotlin.math.abs(stepped - draftPitch) >= 0.01f) {
                            draftPitch = stepped
                            if (kotlin.math.abs(stepped - 1.0f) < 0.01f) speedHaptics.confirm() else speedHaptics.tick()
                        }
                    },
                    onValueChangeFinished = {
                        isDraggingPitch = false
                        onPlaybackPitchChange(draftPitch)
                    },
                    valueRange = 0.75f..1.25f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // v3.8.0 — AutoEQ 9.000+ Profil Headphone / TWS / IEM (terintegrasi ke Per-Device Audio Profile)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MupaRadii.Card)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mupaTr(
                            id = "AutoEQ Headphone & TWS (9.000+)",
                            en = "AutoEQ Headphones & TWS (9,000+)",
                            zh = "AutoEQ 耳机配置 (9,000+)",
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = activeAutoEqName?.let {
                            mupaTr(id = "Aktif: $it", en = "Active: $it", zh = "当前：$it")
                        } ?: mupaTr(
                            id = "Cari model TWS / IEM / Headphone kamu",
                            en = "Search your TWS / IEM / Headphone model",
                            zh = "搜索你的 TWS / IEM / 头戴耳机型号",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeAutoEqName != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val connectedSuggestions = remember(activeAudioProfileLabel, activeOutputRouteName) {
                com.xeno.mupa.data.audio.AutoEqRepository.findCuratedSuggestionsForDevice(activeOutputRouteName)
                    .ifEmpty { com.xeno.mupa.data.audio.AutoEqRepository.findCuratedSuggestionsForDevice(activeAudioProfileLabel) }
            }
            if (connectedSuggestions.isNotEmpty() && autoEqQuery.isBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = mupaTr(
                            id = "Terdeteksi di perangkat aktif — ketuk 1× untuk terapkan:",
                            en = "Detected on active device — tap to apply:",
                            zh = "已匹配当前设备 — 轻点应用：",
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        connectedSuggestions.take(3).forEach { entry ->
                            FilterChip(
                                selected = activeAutoEqName == entry.name,
                                onClick = { onApplyAutoEqEntry(entry) },
                                label = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MupaPalette.LogoCharcoal,
                                ),
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = autoEqQuery,
                onValueChange = onAutoEqQueryChange,
                placeholder = {
                    Text(
                        mupaTr(
                            id = "mis. OPPO Enco Buds 3 Pro, Redmi Buds, WH-1000XM5...",
                            en = "e.g. OPPO Enco Buds 3 Pro, Redmi Buds, WH-1000XM5...",
                            zh = "例如 OPPO Enco Buds 3 Pro、Redmi Buds、WH-1000XM5...",
                        ),
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (autoEqQuery.isNotEmpty()) {
                        IconButton(onClick = { onAutoEqQueryChange("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = mupaTr(id = "Hapus", en = "Clear", zh = "清除"),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MupaRadii.Pill,
                modifier = Modifier.fillMaxWidth(),
            )
            if (isSearchingAutoEq) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().clip(MupaRadii.Pill),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (autoEqResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    autoEqResults.take(8).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { onApplyAutoEqEntry(entry) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = entry.source,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // v3.8.0 — Stats for Nerds & Active Bluetooth Codec
        val stats = MupaMediaSessionBridge.latestAudioStats
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MupaRadii.Card)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = mupaTr(
                    id = "Info Audio & Codec Aktif",
                    en = "Active Audio & Codec Info",
                    zh = "当前音频与编解码信息",
                ),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = mupaTr(
                    id = "Output: $outputRouteLabel · $activeOutputCodecLabel",
                    en = "Output: $outputRouteLabel · $activeOutputCodecLabel",
                    zh = "输出：$outputRouteLabel · $activeOutputCodecLabel",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            val codecLabel = stats.mimeType.substringAfter("/", stats.mimeType).uppercase().ifBlank {
                mupaTr(id = "Menunggu stream", en = "Waiting for stream", zh = "等待音频流")
            }
            val bitrateLabel = if (stats.bitrateBps > 0) "${stats.bitrateBps / 1000} kbps" else "—"
            val sampleLabel = if (stats.sampleRateHz > 0) "${stats.sampleRateHz / 1000.0} kHz" else "—"
            val chLabel = when (stats.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                in 3..8 -> "${stats.channelCount}ch"
                else -> "—"
            }
            Text(
                text = mupaTr(
                    id = "Stream: $codecLabel · $bitrateLabel · $sampleLabel · $chLabel",
                    en = "Stream: $codecLabel · $bitrateLabel · $sampleLabel · $chLabel",
                    zh = "音频流：$codecLabel · $bitrateLabel · $sampleLabel · $chLabel",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (stats.decoderName.isNotBlank()) {
                Text(
                    text = mupaTr(
                        id = "Decoder: ${stats.decoderName}",
                        en = "Decoder: ${stats.decoderName}",
                        zh = "解码器：${stats.decoderName}",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                mupaTr(
                    id = "Reset Semua (Flat · 100% · 1×)",
                    en = "Reset All (Flat · 100% · 1×)",
                    zh = "全部重置 (Flat · 100% · 1×)",
                ),
            )
        }
    }
}

@Preview(name = "Mupa 5-Band EQ", showBackground = true)
@Composable
private fun MupaEqualizerPreview() {
    MupaTheme(appearance = MupaAppearance()) {
        Surface {
            MupaEqualizerOverlay(
                activePreset = EqPreset.BASS,
                bandGainsDb = EqPreset.BASS.gainsDb,
                onSelectPreset = {},
                onBandGainChange = { _, _ -> },
                onReset = {},
                onClose = {},
            )
        }
    }
}
