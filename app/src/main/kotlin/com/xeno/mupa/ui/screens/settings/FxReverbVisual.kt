package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.fx.MupaReverbConfig
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// 1. Reverb — Gelombang memantul di ruang, dinding kanan bisa digeser langsung
// ---------------------------------------------------------------------------

private class ReverbWavePool {
    val bornSec = FloatArray(14) { -100f }
    val strength = FloatArray(14)
    var nextIdx = 0
    var nextEmitSec = 0f
    var lastEmitSec = -10f

    fun emit(t: Float, s: Float) {
        bornSec[nextIdx] = t
        strength[nextIdx] = s
        nextIdx = (nextIdx + 1) % bornSec.size
        lastEmitSec = t
    }
}

private class ReverbScratchPaths {
    val arcPath = Path()
    val speakerPath = Path()
}

@Composable
internal fun ReverbStageVisual(
    config: MupaReverbConfig,
    onRoomSizeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = Color.White
    val haptics = LocalMupaHaptics.current
    val latestConfig by rememberUpdatedState(config)
    val latestOnChange by rememberUpdatedState(onRoomSizeChange)

    val animRoom by animateFloatAsState(
        targetValue = config.roomSize,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 180f),
        label = "fxReverbRoom",
    )
    val animOn by animateFloatAsState(
        targetValue = if (config.enabled) 1f else 0f,
        animationSpec = tween(320),
        label = "fxReverbOn",
    )
    val waves = remember { ReverbWavePool() }
    val scratch = remember { ReverbScratchPaths() }
    val lastHapticBucket = remember { intArrayOf((config.roomSize * 10f).roundToInt()) }

    FxStageBox(
        modifier = modifier.pointerInput(Unit) {
            var dragging = false
            detectHorizontalDragGestures(
                onDragStart = { start ->
                    dragging = start.x >= size.width * 0.35f
                    if (dragging) {
                        val norm = ((start.x / size.width.toFloat()) - 0.50f) / 0.42f
                        latestOnChange(norm.coerceIn(0f, 1f))
                    }
                },
                onDragEnd = { dragging = false },
                onDragCancel = { dragging = false },
                onHorizontalDrag = { change, _ ->
                    if (!dragging) return@detectHorizontalDragGestures
                    change.consume()
                    val norm = (((change.position.x / size.width.toFloat()) - 0.50f) / 0.42f).coerceIn(0f, 1f)
                    val bucket = (norm * 10f).roundToInt()
                    if (bucket != lastHapticBucket[0]) {
                        lastHapticBucket[0] = bucket
                        haptics.tick()
                    }
                    latestOnChange(norm)
                },
            )
        },
        hint = if (config.enabled) mupaTr(id = "Geser dinding untuk ukuran ruang", en = "Drag wall to resize room", zh = "拖动墙面调整房间大小") else null,
    ) {
        FxStageCanvas(animate = config.enabled) { clock ->
            val w = size.width
            val h = size.height
            val cy = h * 0.5f
            val speakerX = w * 0.14f
            val backWallX = w * 0.05f
            val wallX = w * (0.50f + 0.42f * animRoom)
            val wallH = h * 0.62f

            // Garis referensi akustik ruang halus
            drawLine(
                color = ink.copy(alpha = 0.06f),
                start = Offset(backWallX, cy),
                end = Offset(wallX, cy),
                strokeWidth = 1.dp.toPx(),
            )

            if (animOn < 0.02f) {
                // 1 frame statis tenang saat nonaktif (0 loop CPU)
                drawSpeakerIcon(scratch.speakerPath, Offset(speakerX, cy), ink.copy(alpha = 0.52f), 1f)
                drawRoundRect(
                    color = ink.copy(alpha = 0.18f),
                    topLeft = Offset(wallX, cy - wallH * 0.5f),
                    size = Size(4.dp.toPx(), wallH),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
                return@FxStageCanvas
            }

            val t = clock.timeSec
            val speed = w * 0.42f
            val live = clock.isLive
            val punch = clock.beatPulse
            if (t >= waves.nextEmitSec || (live && punch > 0.55f && t - waves.lastEmitSec > 0.30f)) {
                val strength = if (live) 0.55f + 0.45f * min(1f, clock.liveLevel * 1.4f + punch * 0.6f) else 0.74f
                waves.emit(t, strength)
                waves.nextEmitSec = t + if (live) 0.92f else 1.32f
            }

            val cur = latestConfig
            val reflectivity = (0.36f + 0.54f * cur.roomSize) * (1f - 0.52f * cur.damping)
            val echoAlpha = animOn * (0.35f + 0.65f * cur.wet) * (0.45f + 0.55f * cur.mix)
            val span = max(wallX - backWallX, 1f)
            var wallFlash = 0f

            // Pendaran sumber speaker lembut
            val srcGlowR = 26.dp.toPx() + 8.dp.toPx() * punch
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.22f * animOn), Color.Transparent),
                    center = Offset(speakerX, cy),
                    radius = srcGlowR,
                ),
                radius = srcGlowR,
                center = Offset(speakerX, cy),
            )

            for (i in waves.bornSec.indices) {
                val age = t - waves.bornSec[i]
                if (age < 0f || age > 7.5f) continue
                val d = age * speed
                val firstLeg = wallX - speakerX
                if (d <= firstLeg) {
                    val x = speakerX + d
                    val a = waves.strength[i] * exp(-d / (w * 1.7f))
                    drawReverbArc(scratch.arcPath, x, cy, h, d, a, rightward = true, softness = 0.18f, color = accent)
                    continue
                }
                val past = d - firstLeg
                val bounces = 1 + (past / span).toInt()
                val inLeg = past % span
                val rightward = bounces % 2 == 0
                val x = if (rightward) backWallX + inLeg else wallX - inLeg
                val a = waves.strength[i] * reflectivity.pow(bounces) * exp(-d / (w * 2.2f)) * echoAlpha
                if (a < 0.025f) continue
                if (inLeg < span * 0.09f && !rightward) {
                    wallFlash = max(wallFlash, a * (1f - inLeg / (span * 0.09f)))
                }
                drawReverbArc(scratch.arcPath, x, cy, h, d, a, rightward = rightward, softness = cur.damping, color = ink)
            }

            // Bloom cahaya halus di dinding pantul kanan saat gelombang menabrak
            if (wallFlash > 0.02f) {
                val bloomR = 32.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = (0.34f * wallFlash).coerceAtMost(0.45f)), Color.Transparent),
                        center = Offset(wallX + 2.dp.toPx(), cy),
                        radius = bloomR,
                    ),
                    radius = bloomR,
                    center = Offset(wallX + 2.dp.toPx(), cy),
                )
            }

            // Dinding pantul kanan
            drawRoundRect(
                color = accent.copy(alpha = (0.36f + 0.42f * animOn + 0.36f * wallFlash).coerceAtMost(1f)),
                topLeft = Offset(wallX, cy - wallH * 0.5f),
                size = Size(5.dp.toPx(), wallH),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            // Grip tipis penanda bisa digeser
            drawLine(
                color = ink.copy(alpha = 0.60f),
                start = Offset(wallX + 2.5.dp.toPx(), cy - 10.dp.toPx()),
                end = Offset(wallX + 2.5.dp.toPx(), cy + 10.dp.toPx()),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawSpeakerIcon(scratch.speakerPath, Offset(speakerX, cy), ink.copy(alpha = 0.92f), 1f + punch * 0.12f)
        }
    }
}

private fun DrawScope.drawReverbArc(
    path: Path,
    x: Float,
    cy: Float,
    h: Float,
    travelled: Float,
    alpha: Float,
    rightward: Boolean,
    softness: Float,
    color: Color,
) {
    if (alpha <= 0.01f) return
    val reach = min(h * 0.41f, 13.dp.toPx() + travelled * 0.16f)
    val bulge = reach * 0.40f * if (rightward) 1f else -1f
    path.reset()
    path.moveTo(x - bulge * 0.2f, cy - reach)
    path.quadraticTo(x + bulge, cy, x - bulge * 0.2f, cy + reach)
    if (softness > 0.10f) {
        drawPath(
            path = path,
            color = color.copy(alpha = (alpha * 0.24f * softness).coerceAtMost(0.45f)),
            style = Stroke(width = (6.8f * softness).dp.toPx(), cap = StrokeCap.Round),
        )
    }
    drawPath(
        path = path,
        color = color.copy(alpha = alpha.coerceAtMost(0.95f)),
        style = Stroke(width = (2.05f - softness * 0.72f).dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawSpeakerIcon(path: Path, center: Offset, color: Color, scale: Float) {
    val s = 8.5.dp.toPx() * scale
    path.reset()
    path.moveTo(center.x - s * 1.1f, center.y - s * 0.45f)
    path.lineTo(center.x - s * 0.4f, center.y - s * 0.45f)
    path.lineTo(center.x + s * 0.5f, center.y - s * 1.08f)
    path.lineTo(center.x + s * 0.5f, center.y + s * 1.08f)
    path.lineTo(center.x - s * 0.4f, center.y + s * 0.45f)
    path.lineTo(center.x - s * 1.1f, center.y + s * 0.45f)
    path.close()
    drawPath(path, color, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round))
}
