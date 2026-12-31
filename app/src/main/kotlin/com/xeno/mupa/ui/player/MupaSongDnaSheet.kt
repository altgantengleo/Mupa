package com.xeno.mupa.ui.player

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.xeno.mupa.core.model.GenreIndex
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.data.genre.GenreStore
import com.xeno.mupa.data.genre.localizedLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.ListeningStatsSnapshot

/**
 * Sheet editorial bersih & proporsional untuk **DNA Lagu** (v5.6.0):
 * Menampilkan BPM, Energi, Dinamika, % Kecocokan Selera, 4 swatch palet warna sampul,
 * telemetri Studio/QUIC/ReplayGain 2.0, dan tombol 1-ketuk "Putar Radio Se-DNA".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaSongDnaSheet(
    track: Track,
    listeningStats: ListeningStatsSnapshot,
    isDownloadedOffline: Boolean,
    onDismiss: () -> Unit,
    onStartSimilarRadio: () -> Unit,
) {
    val appearance = LocalMupaAppearance.current
    val udPalette = appearance.effectiveUltraDynamicPalette
    val accent = MaterialTheme.colorScheme.primary
    val language = LocalMupaLanguage.current
    val dna = remember(track.id, listeningStats, isDownloadedOffline, language) {
        MupaSongDnaCalculator.compute(
            track = track,
            stats = listeningStats,
            isDownloadedOffline = isDownloadedOffline,
        )
    }
    val swatches = remember(udPalette) {
        listOf(udPalette.glow1, udPalette.glow2, udPalette.glow3, udPalette.onAccent)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (appearance.isOledMode) Color(0xFF0A0A0D) else MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = mupaTr(id = "DNA Lagu", en = "Song DNA", zh = "歌曲 DNA"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = mupaTr(id = "Tutup", en = "Close", zh = "关闭"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Track identity + Vibe pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MupaArtworkBox(
                    artworkUrl = track.artworkUrl,
                    contentDescription = track.title,
                    size = 56.dp,
                    shape = RoundedCornerShape(14.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artistName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(accent.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = dna.vibeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = accent,
                            )
                        }
                        Text(
                            text = mupaTr(
                                id = "${dna.tasteMatchPercent}% cocok seleramu",
                                en = "${dna.tasteMatchPercent}% taste match",
                                zh = "契合你的品味 ${dna.tasteMatchPercent}%",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 4 Acoustic Fingerprint Bars
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f))
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DnaMetricBarRow(
                    label = if (dna.isBpmEstimated) {
                        mupaTr(id = "Tempo (Estimasi)", en = "Tempo (Est.)", zh = "节奏（估算）")
                    } else {
                        mupaTr(id = "Tempo Live", en = "Live Tempo", zh = "实时节奏")
                    },
                    valueText = "${dna.bpm} BPM",
                    fraction = ((dna.bpm - 60f) / 110f).coerceIn(0.15f, 1f),
                    barColor = accent,
                )
                DnaMetricBarRow(
                    label = mupaTr(id = "Energi", en = "Energy", zh = "能量"),
                    valueText = "${dna.energyPercent}%",
                    fraction = dna.energyPercent / 100f,
                    barColor = udPalette.glow1,
                )
                DnaMetricBarRow(
                    label = mupaTr(id = "Dinamika", en = "Dynamics", zh = "动态范围"),
                    valueText = "${dna.dynamicsPercent}%",
                    fraction = dna.dynamicsPercent / 100f,
                    barColor = udPalette.glow2,
                )
                DnaMetricBarRow(
                    label = mupaTr(id = "Kecocokan DNA Selera", en = "Taste DNA Match", zh = "品味 DNA 契合度"),
                    valueText = "${dna.tasteMatchPercent}%",
                    fraction = dna.tasteMatchPercent / 100f,
                    barColor = Color(0xFF4ADE80),
                )

                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dna.vibeSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        swatches.forEach { swatch ->
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                            )
                        }
                    }
                }
            }

            GenreRow(track, accent)

            // Studio & Network Telemetry strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.035f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = mupaTr(id = "Sinyal Audio", en = "Audio Signal", zh = "音频信号"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${dna.codecLabel} · ${dna.bitrateLabel} · ${dna.sampleRateLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "ReplayGain 2.0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = dna.replayGainLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = mupaTr(id = "Jalur Jaringan", en = "Network Path", zh = "网络通路"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = dna.transportLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = accent,
                    )
                }
            }

            // Primary 1-tap action: Radio Se-DNA
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent)
                    .clickable {
                        onDismiss()
                        onStartSimilarRadio()
                    }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = mupaTr(
                        id = "Putar Radio Se-DNA",
                        en = "Play Similar DNA Radio",
                        zh = "播放同频电台",
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/** Genre lagu ini; ketuk untuk membetulkannya bagi seluruh lagu artisnya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenreRow(track: Track, accent: Color) {
    val revision by GenreStore.revision.collectAsState()
    val scene = remember(track.id, revision) { MupaTasteClassifier.classifyScene(track.title, track.artistName, track.albumTitle) }
    val isPinned = remember(track.id, revision) { GenreIndex.isPinned(track.artistName) }
    val scope = rememberCoroutineScope()
    var isChoosing by remember(track.id) { mutableStateOf(false) }
    fun choose(next: MusicScene?) {
        isChoosing = false
        scope.launch(Dispatchers.IO) { GenreStore.pin(track.artistName, next) }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.035f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { isChoosing = !isChoosing }
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Genre", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = scene.localizedLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (isChoosing) mupaTr("Tutup", "Close", "关闭") else mupaTr("Ubah", "Change", "更改"),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
            )
        }
        if (isChoosing) {
            Text(
                text = mupaTr("Berlaku untuk semua lagu ${track.artistName}.", "Applies to every song by ${track.artistName}.", "适用于 ${track.artistName} 的所有歌曲。"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MusicScene.entries.filter { it != MusicScene.UNKNOWN }.forEach { option ->
                    GenreChip(option.localizedLabel, isSelected = option == scene, accent) { choose(option) }
                }
                if (isPinned) GenreChip(mupaTr("Otomatis", "Automatic", "自动"), isSelected = false, accent) { choose(null) }
            }
        }
    }
}

@Composable
private fun GenreChip(label: String, isSelected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .heightIn(min = 40.dp)
            .clip(MupaRadii.Pill)
            .background(if (isSelected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun DnaMetricBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(MupaRadii.Pill)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                    .height(6.dp)
                    .clip(MupaRadii.Pill)
                    .background(barColor),
            )
        }
    }
}
