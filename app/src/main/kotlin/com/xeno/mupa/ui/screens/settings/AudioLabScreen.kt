package com.xeno.mupa.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import kotlin.math.sin

/**
 * Audio Lab 2×2 visual hub (Mupa v7.3.0 — terinspirasi Mochy AudioLabScreen, 100% adaptif tema/OLED):
 * - Equalizer & AutoEQ
 * - Efek & Reverb (Freeverb+, Spatial, 8D, Seat Pan, Loudness/Limiter)
 * - Transisi & Crossfade
 * - Output & Signal Path (diagnostik 0-GC real-time)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioLabHubContent(
    eqPresetLabel: String,
    eqGainsDb: List<Float>,
    audioFxConfig: MupaAudioFxConfig,
    crossfadeLabel: String,
    superCrossfadeEnabled: Boolean,
    outputRouteLabel: String,
    playbackSpeed: Float,
    onOpenEqualizer: () -> Unit,
    onOpenAudioFx: () -> Unit,
    onOpenCrossfade: () -> Unit,
    onOpenSignalPath: () -> Unit,
    onApplyScene: (MupaFxScenePreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val inactiveInk = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val fxActive = audioFxConfig.hasAnyEffectEnabled
    val fxStatus = when {
        !fxActive -> "Pure Bypass · 0% CPU"
        else -> {
            val scene = MupaFxScenePreset.entries.firstOrNull { it.id == audioFxConfig.activeSceneId }
            if (scene != null && scene != MupaFxScenePreset.OFF) {
                "${scene.label} · ${audioFxConfig.activeEffectCount} aktif"
            } else {
                "${audioFxConfig.activeEffectCount} efek aktif"
            }
        }
    }
    val eqIsModified = eqGainsDb.any { kotlin.math.abs(it) > 0.25f }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Quick Scene Strip: 1-tap Slowed + Reverb, Headphone Air, Studio Warm, dll.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .mupaThemeCardSurface(shape = RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quick Scene (1-Tap)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = String.format(java.util.Locale.US, "%.2f×", playbackSpeed),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    MupaFxScenePreset.OFF,
                    MupaFxScenePreset.SLOWED_REVERB,
                    MupaFxScenePreset.HEADPHONE_AIR,
                    MupaFxScenePreset.STUDIO_WARM,
                    MupaFxScenePreset.LATE_NIGHT,
                ).forEach { scene ->
                    val selected = if (scene == MupaFxScenePreset.OFF) {
                        !fxActive
                    } else {
                        audioFxConfig.activeSceneId == scene.id && fxActive
                    }
                    Box(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(if (selected) accent.copy(alpha = 0.20f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .border(
                                width = 1.dp,
                                color = if (selected) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                shape = MupaRadii.Pill,
                            )
                            .clickable { onApplyScene(scene) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = scene.label,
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

        // Baris 1 (2 kartu utama: Equalizer & Efek/Reverb)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AudioLabCard(
                title = "Equalizer",
                status = "$eqPresetLabel · AutoEQ",
                active = eqIsModified,
                onClick = onOpenEqualizer,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
                    val bars = if (eqGainsDb.size >= 5) eqGainsDb else listOf(0f, 0f, 0f, 0f, 0f)
                    val gap = size.width / (bars.size + 1f)
                    val strokeW = 5.dp.toPx()
                    val trackColor = inactiveInk.copy(alpha = 0.28f)
                    val dotColor = if (eqIsModified) accent else inactiveInk
                    bars.forEachIndexed { i, db ->
                        val x = gap * (i + 1)
                        val norm = ((db + 12f) / 24f).coerceIn(0.08f, 0.92f)
                        val y = size.height * (1f - norm)
                        drawLine(trackColor, Offset(x, 6.dp.toPx()), Offset(x, size.height - 6.dp.toPx()), strokeWidth = strokeW, cap = StrokeCap.Round)
                        drawCircle(dotColor, radius = 5.5.dp.toPx(), center = Offset(x, y))
                    }
                }
            }

            AudioLabCard(
                title = "Efek & Reverb",
                status = fxStatus,
                active = fxActive,
                onClick = onOpenAudioFx,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val baseColor = if (fxActive) accent else inactiveInk
                    val radii = listOf(9.dp.toPx(), 17.dp.toPx(), 25.dp.toPx())
                    radii.forEachIndexed { idx, r ->
                        drawCircle(
                            color = baseColor.copy(alpha = if (fxActive) 0.85f - idx * 0.26f else 0.35f - idx * 0.08f),
                            radius = r,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                    drawCircle(baseColor, radius = 4.dp.toPx(), center = center)
                }
            }
        }

        // Baris 2 (Transisi & Output / Signal Path)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AudioLabCard(
                title = "Transisi",
                status = if (superCrossfadeEnabled) "Super Crossfade · $crossfadeLabel" else "Crossfade $crossfadeLabel",
                active = crossfadeLabel != "Mati" || superCrossfadeEnabled,
                onClick = onOpenCrossfade,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                    val col = if (crossfadeLabel != "Mati" || superCrossfadeEnabled) accent else inactiveInk
                    val pOut = Path().apply {
                        moveTo(0f, size.height * 0.25f)
                        cubicTo(size.width * 0.4f, size.height * 0.25f, size.width * 0.6f, size.height * 0.82f, size.width, size.height * 0.82f)
                    }
                    val pIn = Path().apply {
                        moveTo(0f, size.height * 0.82f)
                        cubicTo(size.width * 0.4f, size.height * 0.82f, size.width * 0.6f, size.height * 0.25f, size.width, size.height * 0.25f)
                    }
                    drawPath(pOut, col.copy(alpha = 0.55f), style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(pIn, col, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                }
            }

            AudioLabCard(
                title = "Signal Path",
                status = outputRouteLabel,
                active = true,
                onClick = onOpenSignalPath,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                    val y = size.height * 0.5f
                    val nodeXs = listOf(0.14f, 0.38f, 0.62f, 0.86f).map { size.width * it }
                    drawLine(
                        color = accent.copy(alpha = 0.45f),
                        start = Offset(nodeXs.first(), y),
                        end = Offset(nodeXs.last(), y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    nodeXs.forEachIndexed { idx, x ->
                        val activeNode = idx == 0 || idx == nodeXs.lastIndex || (fxActive && idx == 2) || (eqIsModified && idx == 1)
                        drawRoundRect(
                            color = if (activeNode) accent else inactiveInk.copy(alpha = 0.5f),
                            topLeft = Offset(x - 6.dp.toPx(), y - 6.dp.toPx()),
                            size = Size(12.dp.toPx(), 12.dp.toPx()),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioLabCard(
    title: String,
    status: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sketch: @Composable () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier
            .heightIn(min = 136.dp)
            .mupaThemeCardSurface(shape = RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        sketch()
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (active) accent else Color.Gray.copy(alpha = 0.45f)),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
