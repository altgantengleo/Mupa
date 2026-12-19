package com.xeno.mupa.ui.screens.settings

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import java.util.Locale
import kotlin.math.abs

/**
 * Audio Lab — 4 baris penuh vertikal ala Mochy (1 kotak per row):
 * 1. Equalizer (Big Card + sketch panel miring 3-knob mengikuti gainsDb)
 * 2. Efek & Reverb (Big Card + tipografi outline italic "FX" berkilau saat aktif)
 * 3. Transisi (Compact Card + sketch kurva silang crossfade)
 * 4. Signal Path (Compact Card + sketch rantai node sinyal)
 */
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
    val eqActive = eqGainsDb.any { abs(it) > 0.25f } || !eqPresetLabel.equals("Flat", ignoreCase = true)
    val fxActive = audioFxConfig.hasAnyEffectEnabled
    val fxStatus = remember(audioFxConfig) { formatFxStatusShort(audioFxConfig) }
    val transitionActive = crossfadeLabel != "Mati" || superCrossfadeEnabled
    val transitionStatus = when {
        superCrossfadeEnabled -> "SUPER CROSSFADE · $crossfadeLabel".uppercase(Locale.US)
        transitionActive -> "CROSSFADE · $crossfadeLabel".uppercase(Locale.US)
        else -> "MATI"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Quick Scene 1-tap strip — 1 baris scroll horizontal rapi & hemat tinggi layar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "QUICK SCENE",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = String.format(Locale.US, "%.2f×", playbackSpeed),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = accent,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MupaFxScenePreset.entries.forEach { scene ->
                val selected = if (scene == MupaFxScenePreset.OFF) {
                    !fxActive
                } else {
                    fxActive && audioFxConfig.activeSceneId == scene.id
                }
                Box(
                    modifier = Modifier
                        .clip(MupaRadii.Pill)
                        .background(
                            if (selected) accent.copy(alpha = 0.20f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) accent.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            shape = MupaRadii.Pill,
                        )
                        .clickable { onApplyScene(scene) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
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

        Spacer(modifier = Modifier.height(2.dp))

        // Row 1 — Big Card: Equalizer
        BigLabRowCard(
            title = "Equalizer",
            status = "$eqPresetLabel · AutoEQ".uppercase(Locale.US),
            active = eqActive,
            onClick = onOpenEqualizer,
        ) {
            EqualizerTiltSketch(eqGainsDb = eqGainsDb, active = eqActive)
        }

        // Row 2 — Big Card: Efek & Reverb
        BigLabRowCard(
            title = "Efek & Reverb",
            status = fxStatus,
            active = fxActive,
            onClick = onOpenAudioFx,
        ) {
            FxOutlineSheenSketch(active = fxActive)
        }

        // Row 3 — Compact Card: Transisi
        CompactLabRowCard(
            title = "Transisi",
            status = transitionStatus,
            active = transitionActive,
            onClick = onOpenCrossfade,
        ) {
            TransitionWaveSketch(active = transitionActive)
        }

        // Row 4 — Compact Card: Signal Path
        CompactLabRowCard(
            title = "Signal Path",
            status = outputRouteLabel.uppercase(Locale.US),
            active = true,
            onClick = onOpenSignalPath,
        ) {
            SignalNodesSketch(active = fxActive || eqActive)
        }
    }
}

private fun formatFxStatusShort(config: MupaAudioFxConfig): String {
    if (!config.hasAnyEffectEnabled) return "ALL OFF · PURE BYPASS"
    val scene = MupaFxScenePreset.entries.firstOrNull {
        it.id == config.activeSceneId && it != MupaFxScenePreset.OFF
    }
    if (scene != null) return "${scene.label} · ${config.activeEffectCount} FX".uppercase(Locale.US)
    val labels = config.activeStageLabels()
    return when {
        labels.size <= 2 -> labels.joinToString(", ").uppercase(Locale.US)
        else -> "${labels.take(2).joinToString(", ")} +${labels.size - 2}".uppercase(Locale.US)
    }
}

@Composable
private fun BigLabRowCard(
    title: String,
    status: String,
    active: Boolean,
    onClick: () -> Unit,
    sketch: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 128.dp)
            .mupaThemeCardSurface(shape = RoundedCornerShape(26.dp))
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.matchParentSize()) { sketch() }
        Column(
            modifier = Modifier
                .padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 18.dp),
        ) {
            LabStatusLine(status = status, active = active, modifier = Modifier.fillMaxWidth(0.64f))
            Spacer(modifier = Modifier.height(30.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 27.sp,
                    letterSpacing = (-0.03).em,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactLabRowCard(
    title: String,
    status: String,
    active: Boolean,
    onClick: () -> Unit,
    sketch: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .mupaThemeCardSurface(shape = RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(modifier = Modifier.matchParentSize()) { sketch() }
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .fillMaxWidth(0.68f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LabStatusLine(status = status, active = active)
        }
    }
}

@Composable
private fun LabStatusLine(
    status: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val dot by animateColorAsState(
        targetValue = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        animationSpec = tween(280),
        label = "labStatusDot",
    )
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 0.4.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Panel mixer miring -14° dengan 3 slider (Low / Mid / High) mengikuti gains EQ. */
@Composable
private fun BoxScope.EqualizerTiltSketch(
    eqGainsDb: List<Float>,
    active: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)
    val cardFill = MaterialTheme.colorScheme.surfaceContainerHigh
    val lowRaw = if (eqGainsDb.size >= 2) (eqGainsDb[0] + eqGainsDb[1]) * 0.5f else 0f
    val midRaw = if (eqGainsDb.size >= 3) eqGainsDb[2] else 0f
    val highRaw = if (eqGainsDb.size >= 5) (eqGainsDb[3] + eqGainsDb[4]) * 0.5f else 0f
    val low by animateFloatAsState(lowRaw, spring(dampingRatio = 0.65f, stiffness = 150f), label = "eqLow")
    val mid by animateFloatAsState(midRaw, spring(dampingRatio = 0.65f, stiffness = 150f), label = "eqMid")
    val high by animateFloatAsState(highRaw, spring(dampingRatio = 0.65f, stiffness = 150f), label = "eqHigh")

    Canvas(modifier = Modifier.fillMaxSize()) {
        val panel = size.height * 1.04f
        val origin = Offset(size.width - panel * 0.80f, size.height * 0.04f)
        val panelStroke = Stroke(width = 2.8.dp.toPx())
        val knobStroke = Stroke(width = 3.2.dp.toPx())
        rotate(-14f, Offset(origin.x + panel * 0.5f, origin.y + panel * 0.5f)) {
            drawRoundRect(ink, origin, Size(panel, panel), CornerRadius(panel * 0.2f), style = panelStroke)
            val top = origin.y + panel * 0.16f
            val bottom = origin.y + panel * 0.84f
            val midY = (top + bottom) * 0.5f
            val halfSpan = (bottom - top) * 0.45f
            val knobR = 9.5.dp.toPx()
            val knobColor = if (active) accent else ink.copy(alpha = 0.72f)
            for (i in 0..2) {
                val gain = when (i) {
                    0 -> low
                    1 -> mid
                    else -> high
                }.coerceIn(-12f, 12f)
                val x = origin.x + panel * (0.26f + i * 0.24f)
                drawLine(ink, Offset(x, top), Offset(x, bottom), 3.4.dp.toPx(), cap = StrokeCap.Round)
                val y = midY - (gain / 12f) * halfSpan
                drawCircle(cardFill, knobR, Offset(x, y))
                drawCircle(knobColor, knobR, Offset(x, y), style = knobStroke)
            }
        }
    }
}

/** Tipografi outline italic besar "FX" dengan sapuan kilau lembut hanya saat aktif (0% CPU saat OFF). */
@Composable
private fun BoxScope.FxOutlineSheenSketch(active: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val sketchColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f)
    val measurer = rememberTextMeasurer()
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    val animate = active && !appearance.isPerformanceMode && !isThermalSaver && !isRobolectric

    val glow by animateFloatAsState(if (active) 1f else 0f, tween(380), label = "fxGlow")
    val sheenPhase = remember { mutableFloatStateOf(0.25f) }

    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var startNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (startNs == 0L) startNs = nowNs
                sheenPhase.floatValue = (((nowNs - startNs) / 1_000_000_000f) * 0.30f) % 1f
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val style = TextStyle(
                    fontWeight = FontWeight.Light,
                    fontStyle = FontStyle.Italic,
                    fontSize = (size.height / density * 0.96f).sp,
                    drawStyle = Stroke(width = 1.6.dp.toPx()),
                )
                val layout = measurer.measure("FX", style)
                val topLeft = Offset(
                    x = size.width - layout.size.width * 0.90f,
                    y = (size.height - layout.size.height) * 0.5f + size.height * 0.06f,
                )
                val halfBand = 58.dp.toPx()
                onDrawBehind {
                    drawText(layout, color = sketchColor, topLeft = topLeft)
                    val g = glow
                    if (g > 0.02f) {
                        val x = topLeft.x + layout.size.width * (sheenPhase.floatValue * 1.6f - 0.3f)
                        drawText(
                            layout,
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, accent.copy(alpha = 0.85f * g), Color.Transparent),
                                startX = x - halfBand,
                                endX = x + halfBand,
                            ),
                            topLeft = topLeft,
                        )
                    }
                }
            },
    )
}

/** Sketch dua kurva silang equal-power untuk Transisi. */
@Composable
private fun BoxScope.TransitionWaveSketch(active: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val base = MaterialTheme.colorScheme.onSurfaceVariant
    val alpha by animateFloatAsState(if (active) 0.90f else 0.34f, tween(300), label = "txSketch")
    Canvas(
        modifier = Modifier
            .fillMaxHeight()
            .width(68.dp)
            .align(Alignment.CenterEnd)
            .padding(end = 18.dp, top = 18.dp, bottom = 18.dp),
    ) {
        val w = size.width
        val h = size.height
        val outPath = Path().apply {
            moveTo(0f, 0f)
            cubicTo(w * 0.5f, 0f, w * 0.5f, h, w, h)
        }
        val inPath = Path().apply {
            moveTo(0f, h)
            cubicTo(w * 0.5f, h, w * 0.5f, 0f, w, 0f)
        }
        drawPath(outPath, base.copy(alpha = alpha * 0.55f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawPath(inPath, (if (active) accent else base).copy(alpha = alpha), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Sketch 4 node rantai sinyal audio untuk Signal Path. */
@Composable
private fun BoxScope.SignalNodesSketch(active: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    Canvas(
        modifier = Modifier
            .fillMaxHeight()
            .width(78.dp)
            .align(Alignment.CenterEnd)
            .padding(end = 18.dp),
    ) {
        val y = size.height * 0.5f
        val xs = listOf(0.08f, 0.36f, 0.64f, 0.92f).map { size.width * it }
        drawLine(accent.copy(alpha = 0.40f), Offset(xs.first(), y), Offset(xs.last(), y), 2.dp.toPx(), StrokeCap.Round)
        xs.forEachIndexed { i, x ->
            val lit = i == 0 || i == xs.lastIndex || active
            drawRoundRect(
                color = if (lit) accent else muted,
                topLeft = Offset(x - 4.5.dp.toPx(), y - 4.5.dp.toPx()),
                size = Size(9.dp.toPx(), 9.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
        }
    }
}
