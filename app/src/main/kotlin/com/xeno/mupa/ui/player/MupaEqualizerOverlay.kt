package com.xeno.mupa.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import kotlin.math.roundToInt

/**
 * Overlay Equalizer 5-Band (60 Hz, 250 Hz, 1 kHz, 4 kHz, 12 kHz; -12..+12 dB)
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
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
            EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { preset ->
                FilterChip(
                    selected = activePreset == preset,
                    onClick = { onSelectPreset(preset) },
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
                Slider(
                    value = gain,
                    onValueChange = { value -> onBandGainChange(index, value.roundToInt().toFloat()) },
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
            Slider(
                value = subBassPunchDb,
                onValueChange = { raw -> onSubBassPunchChange(raw.roundToInt().toFloat().coerceIn(0f, FiveBandEqualizerProcessor.MAX_GAIN_DB)) },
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

        // Kecepatan Putar (0.50x - 2.00x) dengan Pitch Terjaga (1.0x)
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Kecepatan Putar",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Pitch tetap terjaga (nada vokal natural)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val speedLabel = if (playbackSpeed % 0.25f == 0f) {
                    "${playbackSpeed.toString().removeSuffix(".0")}×"
                } else {
                    String.format(java.util.Locale.US, "%.2f×", playbackSpeed)
                }
                Text(
                    text = speedLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.01f) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Slider(
                value = playbackSpeed,
                onValueChange = { raw ->
                    val stepped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.50f, 2.0f)
                    onPlaybackSpeedChange(stepped)
                },
                valueRange = 0.50f..2.00f,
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
                listOf(0.75f to "0.75×", 1.0f to "1×", 1.25f to "1.25×", 1.5f to "1.5×", 2.0f to "2×").forEach { (spd, lbl) ->
                    FilterChip(
                        selected = kotlin.math.abs(playbackSpeed - spd) < 0.02f,
                        onClick = { onPlaybackSpeedChange(spd) },
                        label = { Text(lbl) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MupaPalette.LogoCharcoal,
                        ),
                    )
                }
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
