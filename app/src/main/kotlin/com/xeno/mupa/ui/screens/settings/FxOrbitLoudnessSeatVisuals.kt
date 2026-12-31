package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.fx.MupaEightDConfig
import com.xeno.mupa.playback.fx.MupaLoudnessConfig
import com.xeno.mupa.playback.fx.MupaSeatPanConfig
import com.xeno.mupa.playback.fx.MupaSignalPathTelemetry
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ---------------------------------------------------------------------------
// 3. 8D Orbit — Radar 3 ring + ikon headphone + orbit sesuai Hz nyata
// ---------------------------------------------------------------------------

private class OrbitPhaseState {
    var angleDeg: Float = 0f
}

@Composable
internal fun EightDOrbitVisual(
    config: MupaEightDConfig,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = Color.White
    val phase = remember { OrbitPhaseState() }
    val latestConfig by rememberUpdatedState(config)

    FxStageBox(modifier = modifier, height = 144.dp) {
        FxStageCanvas(animate = config.enabled) { clock ->
            val cur = latestConfig
            if (cur.enabled) {
                phase.angleDeg = (phase.angleDeg + clock.dtSec * 360f * cur.rotationSpeedHz) % 360f
            } else {
                phase.angleDeg = 0f
            }
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            val radius = min(size.width * 0.32f, size.height * 0.42f)
            val pulse = clock.beatPulse

            // Pendaran dasar radar studio halus
            if (cur.enabled) {
                val floorR = (radius * (1.18f + 0.06f * pulse)).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent),
                        center = c,
                        radius = floorR,
                    ),
                    radius = floorR,
                    center = c,
                )
            }

            val grid = ink.copy(alpha = 0.12f)
            for (i in 1..3) {
                drawCircle(grid, radius * i / 3f, c, style = Stroke(0.9.dp.toPx()))
            }
            drawLine(grid, Offset(c.x - radius, c.y), Offset(c.x + radius, c.y), 0.9.dp.toPx())
            drawLine(grid, Offset(c.x, c.y - radius), Offset(c.x, c.y + radius), 0.9.dp.toPx())

            val orbitR = radius * (0.28f + cur.depth * 0.72f)
            // Cincin lintasan orbit aktif
            if (cur.enabled) {
                drawCircle(accent.copy(alpha = 0.22f), orbitR, c, style = Stroke(1.1.dp.toPx()))
            }

            // Ekor orbit halus (8 titik komet fading) saat aktif
            if (cur.enabled) {
                for (k in 8 downTo 1) {
                    val trailRad = (phase.angleDeg - 90f - k * 8.5f) * PI.toFloat() / 180f
                    val tx = c.x + cos(trailRad) * orbitR
                    val ty = c.y + sin(trailRad) * orbitR
                    val fade = (1f - k / 9f).pow(1.4f) * 0.52f
                    drawCircle(accent.copy(alpha = fade), (4.2f - k * 0.36f).dp.toPx(), Offset(tx, ty))
                }
            }
            val rad = (phase.angleDeg - 90f) * PI.toFloat() / 180f
            val src = Offset(c.x + cos(rad) * orbitR, c.y + sin(rad) * orbitR)
            drawLine(accent.copy(alpha = if (cur.enabled) 0.34f else 0.10f), c, src, 1.1.dp.toPx())

            if (cur.enabled) {
                val orbHaloR = 16.dp.toPx() + 5.dp.toPx() * pulse
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.42f), Color.Transparent),
                        center = src,
                        radius = orbHaloR,
                    ),
                    radius = orbHaloR,
                    center = src,
                )
            }
            drawCircle(if (cur.enabled) accent else ink.copy(alpha = 0.35f), 5.2.dp.toPx() + 1.1.dp.toPx() * pulse, src)
            if (cur.enabled) {
                drawCircle(Color.White.copy(alpha = 0.85f), 2.0.dp.toPx(), src)
            }

            // Ikon headphone studio minimalis di tengah
            val hr = radius * 0.24f
            drawCircle(Color(0xFF151923), hr * 0.86f, c)
            drawArc(
                color = ink.copy(alpha = 0.90f),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(c.x - hr, c.y - hr),
                size = Size(hr * 2f, hr * 2f),
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
            )
            drawRoundRect(ink.copy(alpha = 0.90f), Offset(c.x - hr - 1.dp.toPx(), c.y - 2.dp.toPx()), Size(5.dp.toPx(), 12.dp.toPx()), CornerRadius(2.4.dp.toPx()))
            drawRoundRect(ink.copy(alpha = 0.90f), Offset(c.x + hr - 4.dp.toPx(), c.y - 2.dp.toPx()), Size(5.dp.toPx(), 12.dp.toPx()), CornerRadius(2.4.dp.toPx()))
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Loudness & Limiter — Waveform input vs output + ceiling -0.5 dBFS + GR live
// ---------------------------------------------------------------------------

private class LoudnessHistoryBuffer {
    val values = FloatArray(48) { idx ->
        0.16f + 0.10f * sin(idx * 0.42f) + 0.07f * sin(idx * 1.15f)
    }
    var head = 0
    var accSec = 0f
}

@Composable
internal fun LoudnessMeterVisual(
    config: MupaLoudnessConfig,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = Color.White
    val latestConfig by rememberUpdatedState(config)
    val animOn by animateFloatAsState(
        targetValue = if (config.enabled) 1f else 0f,
        animationSpec = tween(320),
        label = "fxLoudOn",
    )
    val history = remember { LoudnessHistoryBuffer() }
    val density = LocalDensity.current
    val ceilingDash = remember(density) {
        val d = with(density) { 4.dp.toPx() }
        PathEffect.dashPathEffect(floatArrayOf(d, d))
    }

    FxStageBox(modifier = modifier) {
        FxStageCanvas(animate = config.enabled || config.limiterEnabled) { clock ->
            val cur = latestConfig
            history.accSec += clock.dtSec
            if (history.accSec >= 1f / 24f) {
                history.accSec = 0f
                val t = clock.timeSec
                val v = if (clock.isLive) {
                    (clock.liveLevel * 1.35f + clock.beatPulse * 0.35f)
                } else {
                    0.18f + 0.12f * sin(t * 2.1f) + 0.09f * sin(t * 5.2f + 1.0f) + 0.05f * sin(t * 10.5f)
                }
                history.values[history.head] = v.coerceIn(0.01f, 1.35f)
                history.head = (history.head + 1) % history.values.size
            }

            val w = size.width
            val h = size.height
            val padX = 12.dp.toPx()
            val top = 16.dp.toPx()
            val bottom = h - 14.dp.toPx()
            val mid = (top + bottom) * 0.5f
            fun yOf(db: Float) = bottom - ((db + 42f) / 42f).coerceIn(0f, 1f) * (bottom - top)

            val comp = cur.compression
            val threshold = -10f - 24f * comp
            val slope = 1f - 1f / (1f + 3f * comp)
            val makeup = if (comp > 0f) -threshold * slope * 0.5f else 0f

            // Garis sumbu tengah halus
            drawLine(ink.copy(alpha = 0.07f), Offset(padX, mid), Offset(w - 14.dp.toPx(), mid), 0.75.dp.toPx())

            val n = history.values.size
            val usableW = w - padX * 2f - 8.dp.toPx()
            val barStep = usableW / n
            val barW = barStep * 0.64f
            for (k in 0 until n) {
                val v = history.values[(history.head + k) % n]
                val inDb = 20f * log10(max(v, 1e-4f))
                val reduced = if (inDb > threshold) (threshold - inDb) * slope else 0f
                val outDb = (inDb + (cur.boostDb + makeup + reduced) * animOn).coerceAtMost(if (cur.limiterEnabled) -0.5f else 0f)
                val x = padX + k * barStep
                val inHalf = (bottom - yOf(min(inDb, 0f))) * 0.5f
                val outHalf = (bottom - yOf(outDb)) * 0.5f
                drawRoundRect(ink.copy(alpha = 0.12f), Offset(x, mid - inHalf), Size(barW, inHalf * 2f), CornerRadius(barW * 0.45f))
                val hitCeiling = cur.limiterEnabled && animOn > 0.4f && outDb >= -0.65f
                val recency = 0.55f + 0.45f * (k.toFloat() / n.toFloat())
                drawRoundRect(
                    color = if (hitCeiling) {
                        LimiterWarnColor.copy(alpha = 0.82f + 0.18f * recency)
                    } else {
                        accent.copy(alpha = (0.36f + 0.54f * animOn) * recency)
                    },
                    topLeft = Offset(x, mid - outHalf),
                    size = Size(barW, outHalf * 2f),
                    cornerRadius = CornerRadius(barW * 0.45f),
                )
            }

            // Garis batas putus-putus ceiling limiter (-0.5 dBFS) — pre-allocated PathEffect (0-GC)
            val ceilHalf = (bottom - yOf(-0.5f)) * 0.5f
            val ceilColor = if (cur.limiterEnabled) ink.copy(alpha = 0.30f * animOn + 0.16f) else ink.copy(alpha = 0.08f)
            drawLine(ceilColor, Offset(10.dp.toPx(), mid - ceilHalf), Offset(w - 14.dp.toPx(), mid - ceilHalf), 1.dp.toPx(), pathEffect = ceilingDash)
            drawLine(ceilColor, Offset(10.dp.toPx(), mid + ceilHalf), Offset(w - 14.dp.toPx(), mid + ceilHalf), 1.dp.toPx(), pathEffect = ceilingDash)

            // Meter vertikal Gain Reduction live dari MupaSignalPathTelemetry
            val grDb = MupaSignalPathTelemetry.snapshot().gainReductionDb.coerceIn(0f, 12f)
            if (cur.limiterEnabled && grDb > 0.08f) {
                val meterH = (bottom - top) * (grDb / 12f)
                drawRoundRect(
                    color = LimiterWarnColor.copy(alpha = 0.25f),
                    topLeft = Offset(w - 9.5.dp.toPx(), top),
                    size = Size(6.5.dp.toPx(), meterH),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawRoundRect(
                    color = LimiterWarnColor.copy(alpha = 0.94f),
                    topLeft = Offset(w - 8.dp.toPx(), top),
                    size = Size(3.5.dp.toPx(), meterH),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. Seat Pan — Panggung stereo 2D interaktif (drag bebas L/R & Jauh/Dekat)
// ---------------------------------------------------------------------------

@Composable
internal fun SeatPanStageVisual(
    config: MupaSeatPanConfig,
    onChangePosition: (pan: Float, depth: Float) -> Unit,
    onResetCenter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = Color.White
    val haptics = LocalMupaHaptics.current
    val latestOnChange by rememberUpdatedState(onChangePosition)
    val latestOnReset by rememberUpdatedState(onResetCenter)

    val animPan by animateFloatAsState(config.pan, spring(dampingRatio = 0.85f, stiffness = 260f), label = "fxSeatPan")
    val animDepth by animateFloatAsState(config.depth, spring(dampingRatio = 0.85f, stiffness = 260f), label = "fxSeatDepth")

    FxStageBox(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        haptics.confirm()
                        latestOnReset()
                    },
                    onTap = { pos ->
                        val padX = 28f
                        val padY = 26f
                        val pan = (((pos.x - padX) / (size.width - padX * 2f).coerceAtLeast(1f)) * 2f - 1f).coerceIn(-1f, 1f)
                        val depth = (1f - ((pos.y - padY) / (size.height - padY * 2f).coerceAtLeast(1f)) * 2f).coerceIn(-1f, 1f)
                        haptics.tick()
                        latestOnChange(pan, depth)
                    },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val padX = 28f
                    val padY = 26f
                    val pan = (((change.position.x - padX) / (size.width - padX * 2f).coerceAtLeast(1f)) * 2f - 1f).coerceIn(-1f, 1f)
                    val depth = (1f - ((change.position.y - padY) / (size.height - padY * 2f).coerceAtLeast(1f)) * 2f).coerceIn(-1f, 1f)
                    latestOnChange(pan, depth)
                }
            },
        height = 148.dp,
        hint = if (config.enabled) {
            mupaTr(id = "Geser titik duduk · 2× ketuk untuk tengah", en = "Drag seat dot · Double-tap to center", zh = "拖动听位 · 双击回中")
        } else {
            mupaTr(id = "Geser untuk aktifkan posisi duduk", en = "Drag to enable seat position", zh = "拖动以启用听位调整")
        },
    ) {
        // Label mikro L / C / R di dinding panggung atas agar mudah dibaca sekilas
        Text(
            text = "L",
            fontSize = 9.sp,
            color = LeftChannelColor.copy(alpha = 0.78f),
            modifier = Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 5.dp),
        )
        Text(
            text = mupaTr(id = "PANGGUNG", en = "STAGE", zh = "声场舞台"),
            fontSize = 8.sp,
            letterSpacing = 1.sp,
            color = Color.White.copy(alpha = 0.45f),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp),
        )
        Text(
            text = "R",
            fontSize = 9.sp,
            color = RightChannelColor.copy(alpha = 0.78f),
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 5.dp),
        )
        FxStageCanvas(animate = false) {
            val w = size.width
            val h = size.height
            val padX = 26.dp.toPx()
            val padTop = 20.dp.toPx()
            val padBot = 24.dp.toPx()
            val cx = w * 0.5f
            val stageW = w - padX * 2f
            val stageH = h - padTop - padBot

            // Grid panggung halus
            val grid = ink.copy(alpha = 0.08f)
            for (i in 1..3) {
                val gx = padX + stageW * (i / 4f)
                drawLine(grid, Offset(gx, padTop), Offset(gx, padTop + stageH), 0.9.dp.toPx())
            }
            for (j in 1..2) {
                val gy = padTop + stageH * (j / 3f)
                drawLine(grid, Offset(padX, gy), Offset(padX + stageW, gy), 0.9.dp.toPx())
            }

            // Speaker depan L & R + pendaran panggung halus
            val spL = Offset(padX + stageW * 0.14f, padTop)
            val spR = Offset(padX + stageW * 0.86f, padTop)
            val glowAlpha = if (config.enabled) 0.18f else 0.06f
            val spGlowR = 44.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(LeftChannelColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = spL,
                    radius = spGlowR,
                ),
                radius = spGlowR,
                center = spL,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(RightChannelColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = spR,
                    radius = spGlowR,
                ),
                radius = spGlowR,
                center = spR,
            )

            drawRoundRect(LeftChannelColor.copy(alpha = if (config.enabled) 0.90f else 0.35f), Offset(spL.x - 10.dp.toPx(), spL.y - 4.dp.toPx()), Size(20.dp.toPx(), 7.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRoundRect(RightChannelColor.copy(alpha = if (config.enabled) 0.90f else 0.35f), Offset(spR.x - 10.dp.toPx(), spR.y - 4.dp.toPx()), Size(20.dp.toPx(), 7.dp.toPx()), CornerRadius(3.dp.toPx()))

            // Titik pendengar (pan -1..1 horizontal, depth +1 dekat atas / -1 jauh bawah)
            val listener = Offset(
                x = cx + animPan * (stageW * 0.44f),
                y = padTop + stageH * (0.5f - animDepth * 0.40f),
            )
            val rayAlpha = if (config.enabled) 0.44f else 0.14f
            drawLine(LeftChannelColor.copy(alpha = rayAlpha), spL, listener, 1.35.dp.toPx())
            drawLine(RightChannelColor.copy(alpha = rayAlpha), spR, listener, 1.35.dp.toPx())

            val puckGlowR = 22.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = if (config.enabled) 0.34f else 0.10f), Color.Transparent),
                    center = listener,
                    radius = puckGlowR,
                ),
                radius = puckGlowR,
                center = listener,
            )
            drawCircle(if (config.enabled) accent else ink.copy(alpha = 0.55f), 7.2.dp.toPx(), listener)
            drawCircle(ink, 2.4.dp.toPx(), listener)
        }
    }
}
