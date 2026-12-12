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
                    text = "Equalizer 5-Band",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Preset: ${activePreset.label} · Profil: $activeAudioProfileLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup Equalizer",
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
                label = { Text(if (isPerSongTuningEnabled) "Khusus Lagu Ini · Aktif" else "Khusus Lagu Ini") },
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
                        text = "Sub-Bass Punch (45 Hz)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Tersimpan otomatis untuk $activeAudioProfileLabel",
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
                        text = "Penguat Volume",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (volumeBoostPercent > 100) "Soft-limiter aktif · lebih lantang tanpa pecah" else "Normal (100% · tanpa penguatan)",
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
            Slider(
                value = volumeBoostPercent.toFloat(),
                onValueChange = { raw ->
                    val stepped = ((raw / 5f).roundToInt() * 5).coerceIn(
                        FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT,
                        FiveBandEqualizerProcessor.MAX_VOLUME_BOOST_PERCENT,
                    )
                    onVolumeBoostChange(stepped)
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

        // v6.0.0: Kartu Studio Kecepatan & Nada (instan ~80ms + slider 120Hz bebas flooding Sonic)
        var draftSpeed by remember { androidx.compose.runtime.mutableFloatStateOf(playbackSpeed) }
        var draftPitch by remember { androidx.compose.runtime.mutableFloatStateOf(playbackPitch) }
        var isDraggingSpeed by remember { mutableStateOf(false) }
        var isDraggingPitch by remember { mutableStateOf(false) }
        var lastSpeedDispatchMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
        var lastPitchDispatchMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
        androidx.compose.runtime.LaunchedEffect(playbackSpeed) {
            if (!isDraggingSpeed) draftSpeed = playbackSpeed
        }
        androidx.compose.runtime.LaunchedEffect(playbackPitch) {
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
                        text = "Studio Kecepatan & Nada",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Mode Slowed, Dreamy, Nightcore, atau atur manual",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isCustomSpeedOrPitch) {
                    Text(
                        text = "Reset",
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
                        text = "Kecepatan",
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
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastSpeedDispatchMs >= 55L) {
                                lastSpeedDispatchMs = now
                                onPlaybackSpeedChange(stepped)
                            }
                        }
                    },
                    onValueChangeFinished = {
                        isDraggingSpeed = false
                        lastSpeedDispatchMs = android.os.SystemClock.elapsedRealtime()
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
                        text = "Nada (Pitch)",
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
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastPitchDispatchMs >= 55L) {
                                lastPitchDispatchMs = now
                                onPlaybackPitchChange(stepped)
                            }
                        }
                    },
                    onValueChangeFinished = {
                        isDraggingPitch = false
                        lastPitchDispatchMs = android.os.SystemClock.elapsedRealtime()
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
                        text = "AutoEQ Headphone & TWS (9.000+)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = activeAutoEqName?.let { "Aktif: $it" } ?: "Cari model TWS / IEM / Headphone kamu",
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
                        text = "Terdeteksi di perangkat aktif — ketuk 1× untuk terapkan:",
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
                placeholder = { Text("mis. OPPO Enco Buds 3 Pro, Redmi Buds, WH-1000XM5...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (autoEqQuery.isNotEmpty()) {
                        IconButton(onClick = { onAutoEqQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus")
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
                text = "Info Audio & Codec Aktif",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Output: $activeOutputRouteName · $activeOutputCodecLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            val codecLabel = stats.mimeType.substringAfter("/", stats.mimeType).uppercase().ifBlank { "Menunggu stream" }
            val bitrateLabel = if (stats.bitrateBps > 0) "${stats.bitrateBps / 1000} kbps" else "—"
            val sampleLabel = if (stats.sampleRateHz > 0) "${stats.sampleRateHz / 1000.0} kHz" else "—"
            val chLabel = when (stats.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                in 3..8 -> "${stats.channelCount}ch"
                else -> "—"
            }
            Text(
                text = "Stream: $codecLabel · $bitrateLabel · $sampleLabel · $chLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (stats.decoderName.isNotBlank()) {
                Text(
                    text = "Decoder: ${stats.decoderName}",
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
            Text("Reset Semua (Flat · 100% · 1×)")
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
