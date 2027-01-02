package com.xeno.mupa.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.rememberMupaSheetState
import com.xeno.mupa.core.designsystem.theme.LocalMupaStrings
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaSignalPathTelemetry
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Jalur yang dilewati suara, dengan angka yang sedang berjalan:
 * - Polling 150 ms HANYA aktif saat sheet terbuka (0% CPU di luar sheet).
 * - Menampilkan Codec/Bitrate -> 5-Band EQ -> MupaAudioFxChain (32-bit Float / 16-bit) -> Limiter -> Output.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SignalPathSheet(
    visible: Boolean,
    outputRouteLabel: String,
    eqPresetLabel: String,
    audioFxConfig: MupaAudioFxConfig,
    onDismiss: () -> Unit,
) {
    var isMounted by remember { mutableStateOf(visible) }
    val sheetState = rememberMupaSheetState()
    LaunchedEffect(visible) {
        if (visible) {
            isMounted = true
        } else if (isMounted) {
            quietly { sheetState.hide() }
            isMounted = false
        }
    }
    if (!isMounted) return
    var telemetry by remember { mutableStateOf(MupaSignalPathTelemetry.snapshot()) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        while (true) {
            telemetry = MupaSignalPathTelemetry.snapshot()
            delay(150L)
        }
    }
    val stats = MupaMediaSessionBridge.latestAudioStats
    val codecLabel = stats.codecs.ifBlank {
        stats.mimeType.ifBlank { mupaTr(id = "Menunggu pemutaran", en = "Waiting for playback", zh = "等待播放") }
    }
    val bitrateLabel = if (stats.bitrateBps > 0) "${stats.bitrateBps / 1000} kbps" else "—"
    val rateLabel = when {
        telemetry.sampleRateHz > 0 -> String.format(Locale.US, "%.1f kHz", telemetry.sampleRateHz / 1000f)
        stats.sampleRateHz > 0 -> String.format(Locale.US, "%.1f kHz", stats.sampleRateHz / 1000f)
        else -> "—"
    }
    val bitDepthLabel = if (telemetry.isFloatInput) "32-bit Float" else "16-bit PCM (+ TPDF Dither)"
    val peakFrac = ((telemetry.peakDbfs + 60f) / 60f).coerceIn(0f, 1f)
    val accent = MaterialTheme.colorScheme.primary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = LocalMupaStrings.current.audioLabSignalPathTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (telemetry.bypassActive) {
                            mupaTr(id = "Suara asli, tidak diolah", en = "Original sound, nothing added", zh = "原声，未经处理")
                        } else {
                            val n = telemetry.activeStages.size
                            mupaTr(id = "$n tahap sedang mengolah suara", en = if (n == 1) "1 stage is shaping the sound" else "$n stages are shaping the sound", zh = "$n 个环节正在处理声音")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (telemetry.bypassActive) MaterialTheme.colorScheme.onSurfaceVariant else accent,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(MupaRadii.Pill)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        .clickable { MupaSignalPathTelemetry.resetClipCounter() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(mupaTr(id = "Hitung ulang", en = "Count again", zh = "重新计数"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            // Node rantai sinyal
            SignalNodeRow(step = "1", title = mupaTr(id = "Lagu", en = "Song", zh = "歌曲"), detail = "$codecLabel · $bitrateLabel · $rateLabel", active = true)
            SignalNodeRow(step = "2", title = mupaTr(id = "Equalizer", en = "Equalizer", zh = "均衡器"), detail = eqPresetLabel, active = eqPresetLabel != "Flat")
            SignalNodeRow(
                step = "3",
                title = mupaTr(id = "Efek", en = "Effects", zh = "音效"),
                detail = if (audioFxConfig.hasAnyEffectEnabled) {
                    "${audioFxConfig.activeStageLabels().joinToString(" → ")} ($bitDepthLabel)"
                } else {
                    mupaTr(id = "Tidak ada yang aktif", en = "None on", zh = "均未启用")
                },
                active = audioFxConfig.hasAnyEffectEnabled,
            )
            SignalNodeRow(
                step = "4",
                title = "Limiter",
                detail = if (audioFxConfig.loudness.limiterEnabled) {
                    val grStr = String.format(Locale.US, "%.1f", telemetry.gainReductionDb)
                    mupaTr(
                        id = "Batas -0.5 dB, sedang menahan $grStr dB",
                        en = "Limit -0.5 dB, now holding back $grStr dB",
                        zh = "上限 -0.5 dB，正在压低 $grStr dB",
                    )
                } else {
                    mupaTr(id = "Nonaktif", en = "Off", zh = "已关闭")
                },
                active = audioFxConfig.loudness.limiterEnabled,
            )
            SignalNodeRow(step = "5", title = mupaTr(id = "Keluar", en = "Output", zh = "输出"), detail = audioDeviceName(outputRouteLabel), active = true)

            // Peak dBFS Meter
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val peakText = if (telemetry.bypassActive) "—" else String.format(Locale.US, "%.1f dBFS", telemetry.peakDbfs)
                    Text(
                        text = mupaTr(id = "Puncak $peakText", en = "Peak $peakText", zh = "峰值 $peakText"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = mupaTr(id = "Pecah ${telemetry.clipCount} kali", en = "Clipped ${telemetry.clipCount}×", zh = "削波 ${telemetry.clipCount} 次"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (telemetry.clipCount > 0) Color(0xFFFF6B6B) else accent,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(MupaRadii.Pill)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(peakFrac)
                            .height(8.dp)
                            .clip(MupaRadii.Pill)
                            .background(if (telemetry.peakDbfs > -1.0f) Color(0xFFFF6B6B) else accent),
                    )
                }
            }
        }
    }
}

@Composable
private fun SignalNodeRow(
    step: String,
    title: String,
    detail: String,
    active: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (active) 0.07f else 0.03f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (active) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
