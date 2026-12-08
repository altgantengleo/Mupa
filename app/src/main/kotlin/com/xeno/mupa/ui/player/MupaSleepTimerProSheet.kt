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
                        text = "Timer Tidur Pro",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = when {
                            playerState.sleepTimerEndOfTrack -> "Akan berhenti saat lagu ini selesai"
                            remaining != null -> {
                                val mm = remaining / 60
                                val ss = remaining % 60
                                val status = if (playerState.sleepTimerPaused) "Dijeda" else "Berjalan · Fade-Out 8 dtk"
                                "%d:%02d tersisa · %s".format(mm, ss, status)
                            }
                            else -> "Fade-Out 8 detik halus sebelum audio berhenti"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (playerState.superCrossfadeEnabled) {
                        Text(
                            text = "Super Crossfade otomatis dijeda saat fade-out & akhir lagu",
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
                    label = { Text("Akhir Lagu Ini") },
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
                        Text("-1 menit")
                    }
                    OutlinedButton(
                        onClick = {
                            sleepHaptics.tick()
                            onAdjustSeconds(60)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("+1 menit")
                    }
                    MupaSecondaryButton(
                        text = if (playerState.sleepTimerPaused) "Lanjut" else "Jeda",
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
                        text = "Matikan Timer",
                        onClick = {
                            sleepHaptics.click()
                            onSelectMinutes(null)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                MupaPrimaryButton(
                    text = "Selesai",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
