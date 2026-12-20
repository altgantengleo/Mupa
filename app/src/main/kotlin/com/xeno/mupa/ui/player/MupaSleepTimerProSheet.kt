package com.xeno.mupa.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.mupaTr

/**
 * Mupa v3.8.0 — Sleep Timer Pro Sheet (terinspirasi Mochy v10 SleepTimer):
 * - Preset cepat (15m / 30m / 45m / 60m) + mode "Berhenti di Akhir Lagu Ini".
 * - Kontrol live -1 menit, +1 menit, Jeda / Lanjutkan timer, dan Matikan.
 * - Dilengkapi fade-out 8 detik halus sebelum pause otomatis.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MupaSleepTimerProSheet(
    playerState: MupaPlayerUiState,
    onSelectMinutes: (Int?) -> Unit,
    onEndOfTrack: () -> Unit,
    onAdjustSeconds: (Int) -> Unit,
    onTogglePaused: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val remaining = playerState.sleepTimerRemainingSeconds
    val isActive = remaining != null || playerState.sleepTimerEndOfTrack

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = mupaTr(id = "Timer Tidur Pro", en = "Sleep Timer Pro", zh = "睡眠定时 Pro"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = when {
                            playerState.sleepTimerEndOfTrack -> mupaTr(
                                id = "Akan berhenti saat lagu ini selesai",
                                en = "Stops when this track ends",
                                zh = "当前歌曲播放完毕后停止",
                            )
                            remaining != null -> {
                                val mm = remaining / 60
                                val ss = remaining % 60
                                val status = if (playerState.sleepTimerPaused) {
                                    mupaTr(id = "Dijeda", en = "Paused", zh = "已暂停")
                                } else {
                                    mupaTr(
                                        id = "Berjalan · Fade-Out 8 dtk",
                                        en = "Running · 8s Fade-Out",
                                        zh = "计时中 · 8秒淡出",
                                    )
                                }
                                mupaTr(
                                    id = "%d:%02d tersisa · %s",
                                    en = "%d:%02d left · %s",
                                    zh = "剩余 %d:%02d · %s",
                                ).format(mm, ss, status)
                            }
                            else -> mupaTr(
                                id = "Fade-Out 8 detik halus sebelum audio berhenti",
                                en = "Smooth 8-second fade-out before stopping",
                                zh = "停止前 8 秒平滑淡出",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (playerState.superCrossfadeEnabled) {
                        Text(
                            text = mupaTr(
                                id = "Super Crossfade otomatis dijeda saat fade-out & akhir lagu",
                                en = "Super Crossfade pauses on fade-out & track end",
                                zh = "淡出及曲末时自动暂停超级淡入淡出",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                        )
                    }
                }
            }

            val sleepHaptics = LocalMupaHaptics.current
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(10, 15, 30, 45, 60).forEach { mins ->
                    val selected = !playerState.sleepTimerEndOfTrack && playerState.sleepTimerMinutes == mins && remaining != null
                    FilterChip(
                        selected = selected,
                        onClick = {
                            sleepHaptics.confirm()
                            onSelectMinutes(mins)
                        },
                        label = { Text("${mins}m") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MupaPalette.LogoCharcoal,
                        ),
                    )
                }
                FilterChip(
                    selected = playerState.sleepTimerEndOfTrack,
                    onClick = {
                        sleepHaptics.confirm()
                        onEndOfTrack()
                    },
                    label = { Text(mupaTr(id = "Akhir Lagu Ini", en = "End of Track", zh = "本曲结束")) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MupaPalette.LogoCharcoal,
                    ),
                )
            }

            if (remaining != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            sleepHaptics.tick()
                            onAdjustSeconds(-60)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(mupaTr(id = "-1 menit", en = "-1 min", zh = "-1 分钟"))
                    }
                    OutlinedButton(
                        onClick = {
                            sleepHaptics.tick()
                            onAdjustSeconds(60)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(mupaTr(id = "+1 menit", en = "+1 min", zh = "+1 分钟"))
                    }
                    MupaSecondaryButton(
                        text = if (playerState.sleepTimerPaused) {
                            mupaTr(id = "Lanjut", en = "Resume", zh = "继续")
                        } else {
                            mupaTr(id = "Jeda", en = "Pause", zh = "暂停")
                        },
                        onClick = {
                            sleepHaptics.click()
                            onTogglePaused()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isActive) {
                    MupaSecondaryButton(
                        text = mupaTr(id = "Matikan Timer", en = "Turn Off", zh = "关闭定时"),
                        onClick = {
                            sleepHaptics.click()
                            onSelectMinutes(null)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                MupaPrimaryButton(
                    text = mupaTr(id = "Selesai", en = "Done", zh = "完成"),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
