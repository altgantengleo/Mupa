package com.xeno.mupa.ui.screens.settings

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.MupaLiveAudioTelemetry
import com.xeno.mupa.playback.fx.MupaEightDConfig
import com.xeno.mupa.playback.fx.MupaLoudnessConfig
import com.xeno.mupa.playback.fx.MupaReverbConfig
import com.xeno.mupa.playback.fx.MupaSeatPanConfig
import com.xeno.mupa.playback.fx.MupaSignalPathTelemetry
import com.xeno.mupa.playback.fx.MupaSpatialConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private val LeftChannelColor = Color(0xFF6BBAF2)
private val RightChannelColor = Color(0xFFF28BA8)
private val LimiterWarnColor = Color(0xFFFF7B7B)

/**
 * Status envelope audio lock-free untuk seluruh visual Efek & Reverb (0 GC alloc di draw loop).
 */
internal class FxStageClock {
    var timeSec: Float = 0f
    var dtSec: Float = 0f
    var beatPulse: Float = 0f
    var liveLevel: Float = 0f
    var isLive: Boolean = false
    private var lastFrameNs: Long = 0L

    fun advance(nowNs: Long) {
        if (lastFrameNs == 0L) {
            dtSec = 0f
            lastFrameNs = nowNs
            return
        }
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrameNs = nowNs
        dtSec = dt
        timeSec += dt

        val sub = MupaLiveAudioTelemetry.currentSubBass(nowNs)
        val mid = MupaLiveAudioTelemetry.currentMidVocal(nowNs)
        val treble = MupaLiveAudioTelemetry.currentTrebleAir(nowNs)
        val beat = MupaLiveAudioTelemetry.currentBeatTransient(nowNs)
        val rawLevel = (sub * 0.45f + mid * 0.40f + treble * 0.15f).coerceIn(0f, 1.2f)
        isLive = rawLevel > 0.015f || beat > 0.03f
        val decay = exp(-dt * 7.5f)
        liveLevel = max(rawLevel, liveLevel * decay)
        beatPulse = max(beat, beatPulse * exp(-dt * 9.0f))
    }

    fun pause() {
        lastFrameNs = 0L
        dtSec = 0f
    }
}

/**
 * Panggung visual gelap tenang ala Mochy `LabStage`, adaptif terhadap OLED & seluruh tema Mupa.
 */
@Composable
internal fun FxStageBox(
    modifier: Modifier = Modifier,
    height: Dp = 136.dp,
    hint: String? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val isOled = LocalMupaAppearance.current.isOledMode
    val stageBg = if (isOled) {
        Color(0xFF060608)
    } else {
        MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
    }
    val topHighlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val rimColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(stageBg.copy(alpha = (stageBg.alpha * 0.92f).coerceAtLeast(0.70f)), stageBg),
                ),
            )
            .border(
                width = 1.dp,
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(topHighlight, rimColor),
                ),
                shape = shape,
            ),
    ) {
        content()
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * Frame-clock bersama yang otomatis pause (0% CPU) saat efek OFF, kartu keluar viewport,
 * Mode Performa, Thermal Saver, atau Robolectric.
 */
@Composable
internal fun FxStageCanvas(
    animate: Boolean,
    modifier: Modifier = Modifier,
    onDraw: DrawScope.(clock: FxStageClock) -> Unit,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    val view = LocalView.current
    var isOnScreen by remember { mutableStateOf(true) }
    val shouldRun = animate && isOnScreen && !appearance.isPerformanceMode && !isThermalSaver && !isRobolectric

    val clock = remember { FxStageClock() }
    val frameTick = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(shouldRun) {
        if (!shouldRun) {
            clock.pause()
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { nowNs ->
                clock.advance(nowNs)
                frameTick.floatValue = clock.timeSec
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                val visible = bounds.bottom > 0f && bounds.top < view.height.coerceAtLeast(1) &&
                    bounds.right > 0f && bounds.left < view.width.coerceAtLeast(1)
                if (visible != isOnScreen) isOnScreen = visible
            },
    ) {
        // Baca frameTick di draw-phase agar hanya Canvas yang repaint (0 rekomposisi kartu).
        @Suppress("UNUSED_EXPRESSION")
        frameTick.floatValue
        onDraw(clock)
    }
}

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

@Composable
internal fun ReverbStageVisual(
    config: MupaReverbConfig,
    onRoomSizeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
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
            val wallH = h * 0.60f

            if (animOn < 0.02f) {
                // 1 frame statis tenang saat nonaktif (0 loop CPU)
                drawSpeakerIcon(Offset(speakerX, cy), ink.copy(alpha = 0.55f), 1f)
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
                val strength = if (live) 0.55f + 0.45f * min(1f, clock.liveLevel * 1.4f + punch * 0.6f) else 0.72f
                waves.emit(t, strength)
                waves.nextEmitSec = t + if (live) 0.92f else 1.32f
            }

            val cur = latestConfig
            val reflectivity = (0.36f + 0.54f * cur.roomSize) * (1f - 0.52f * cur.damping)
            val echoAlpha = animOn * (0.35f + 0.65f * cur.wet) * (0.45f + 0.55f * cur.mix)
            val span = max(wallX - backWallX, 1f)
            var wallFlash = 0f

            for (i in waves.bornSec.indices) {
                val age = t - waves.bornSec[i]
                if (age < 0f || age > 7.5f) continue
                val d = age * speed
                val firstLeg = wallX - speakerX
                if (d <= firstLeg) {
                    val x = speakerX + d
                    val a = waves.strength[i] * exp(-d / (w * 1.7f))
                    drawReverbArc(x, cy, h, d, a, rightward = true, softness = 0f, color = accent)
                    continue
                }
                val past = d - firstLeg
                val bounces = 1 + (past / span).toInt()
                val inLeg = past % span
                val rightward = bounces % 2 == 0
                val x = if (rightward) backWallX + inLeg else wallX - inLeg
                val a = waves.strength[i] * reflectivity.pow(bounces) * exp(-d / (w * 2.2f)) * echoAlpha
                if (a < 0.025f) continue
                if (inLeg < span * 0.08f && !rightward) {
                    wallFlash = max(wallFlash, a * (1f - inLeg / (span * 0.08f)))
                }
                drawReverbArc(x, cy, h, d, a, rightward = rightward, softness = cur.damping, color = ink)
            }

            // Dinding pantul kanan (menangkap cahaya tiap gelombang tiba)
            drawRoundRect(
                color = accent.copy(alpha = (0.30f + 0.45f * animOn + 0.45f * wallFlash).coerceAtMost(1f)),
                topLeft = Offset(wallX, cy - wallH * 0.5f),
                size = Size(5.dp.toPx(), wallH),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            // Grip tipis penanda bisa digeser
            drawLine(
                color = ink.copy(alpha = 0.50f),
                start = Offset(wallX + 2.5.dp.toPx(), cy - 10.dp.toPx()),
                end = Offset(wallX + 2.5.dp.toPx(), cy + 10.dp.toPx()),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawSpeakerIcon(Offset(speakerX, cy), ink.copy(alpha = 0.90f), 1f + punch * 0.12f)
        }
    }
}

private fun DrawScope.drawReverbArc(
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
    val reach = min(h * 0.40f, 13.dp.toPx() + travelled * 0.16f)
    val bulge = reach * 0.40f * if (rightward) 1f else -1f
    val path = Path().apply {
        moveTo(x - bulge * 0.2f, cy - reach)
        quadraticTo(x + bulge, cy, x - bulge * 0.2f, cy + reach)
    }
    if (softness > 0.15f) {
        drawPath(
            path = path,
            color = color.copy(alpha = (alpha * 0.22f * softness).coerceAtMost(0.45f)),
            style = Stroke(width = (6.5f * softness).dp.toPx(), cap = StrokeCap.Round),
        )
    }
    drawPath(
        path = path,
        color = color.copy(alpha = alpha.coerceAtMost(0.95f)),
        style = Stroke(width = (2.1f - softness * 0.8f).dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawSpeakerIcon(center: Offset, color: Color, scale: Float) {
    val s = 8.5.dp.toPx() * scale
    val path = Path().apply {
        moveTo(center.x - s * 1.1f, center.y - s * 0.45f)
        lineTo(center.x - s * 0.4f, center.y - s * 0.45f)
        lineTo(center.x + s * 0.5f, center.y - s * 1.08f)
        lineTo(center.x + s * 0.5f, center.y + s * 1.08f)
        lineTo(center.x - s * 0.4f, center.y + s * 0.45f)
        lineTo(center.x - s * 1.1f, center.y + s * 0.45f)
        close()
    }
    drawPath(path, color, style = Stroke(width = 1.6.dp.toPx()))
}

// ---------------------------------------------------------------------------
// 2. Spatial Audio — Kepala top-down, Crossfeed BS2B / Virtual Speakers / Mono
// ---------------------------------------------------------------------------

@Composable
internal fun SpatialStageVisual(
    config: MupaSpatialConfig,
    onSpeakerAngleChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val haptics = LocalMupaHaptics.current
    val latestConfig by rememberUpdatedState(config)
    val latestOnAngle by rememberUpdatedState(onSpeakerAngleChange)

    val animOn by animateFloatAsState(
        targetValue = if (config.enabled) config.amount else 0f,
        animationSpec = tween(360),
        label = "fxSpatialOn",
    )
    val isSpeakerOrHrtf = config.mode == MupaSpatialMode.VIRTUAL_SPEAKERS || config.mode == MupaSpatialMode.HRTF
    val isHrtf = config.mode == MupaSpatialMode.HRTF
    val animSpeakers by animateFloatAsState(
        targetValue = if (isSpeakerOrHrtf) 1f else 0f,
        animationSpec = tween(380),
        label = "fxSpatialSpeakers",
    )
    val animHrtf by animateFloatAsState(
        targetValue = if (isHrtf) 1f else 0f,
        animationSpec = tween(380),
        label = "fxSpatialHrtf",
    )
    val animMono by animateFloatAsState(
        targetValue = if (config.mode == MupaSpatialMode.MONO) 1f else 0f,
        animationSpec = tween(320),
        label = "fxSpatialMono",
    )
    val animAngle by animateFloatAsState(
        targetValue = config.speakerAngleDeg,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 170f),
        label = "fxSpatialAngle",
    )
    val lastBucket = remember { intArrayOf((config.speakerAngleDeg / 5f).roundToInt()) }

    val maxAngleDeg = if (isHrtf) 75f else 60f
    val canDragSpeakers = config.enabled && isSpeakerOrHrtf
    FxStageBox(
        modifier = modifier.pointerInput(canDragSpeakers, maxAngleDeg) {
            if (!canDragSpeakers) return@pointerInput
            detectDragGestures { change, _ ->
                change.consume()
                val headX = size.width * 0.5f
                val headY = size.height * 0.67f
                val dx = abs(change.position.x - headX)
                val dy = max(headY - change.position.y, 12f)
                val deg = (atan2(dx, dy) * 180.0 / PI).toFloat().coerceIn(10f, maxAngleDeg)
                val bucket = (deg / 5f).roundToInt()
                if (bucket != lastBucket[0]) {
                    lastBucket[0] = bucket
                    haptics.tick()
                }
                latestOnAngle(deg)
            }
        },
        hint = if (canDragSpeakers) {
            val deg = config.speakerAngleDeg.roundToInt()
            if (isHrtf) {
                val el = config.hrtfElevationDeg.roundToInt()
                val elStr = if (el > 0) "+$el°" else "$el°"
                mupaTr(id = "HRTF 3D · ±$deg° · El $elStr", en = "HRTF 3D · ±$deg° · El $elStr", zh = "HRTF 3D · ±$deg° · 仰角 $elStr")
            } else {
                mupaTr(id = "Geser speaker · ±$deg°", en = "Drag speakers · ±$deg°", zh = "拖动扬声器 · ±$deg°")
            }
        } else null,
    ) {
        FxStageCanvas(animate = config.enabled) { clock ->
            val w = size.width
            val h = size.height
            val head = Offset(w * 0.5f, h * 0.67f)
            val r = 16.5.dp.toPx()
            val earL = Offset(head.x - r, head.y)
            val earR = Offset(head.x + r, head.y)
            val pulse = clock.beatPulse
            val t = clock.timeSec

            // Kepala top-down + hidung menghadap depan + telinga L/R
            drawCircle(ink.copy(alpha = 0.88f), r, head, style = Stroke(1.6.dp.toPx()))
            val nose = Path().apply {
                moveTo(head.x - 4.dp.toPx(), head.y - r + 1.dp.toPx())
                lineTo(head.x, head.y - r - 6.dp.toPx())
                lineTo(head.x + 4.dp.toPx(), head.y - r + 1.dp.toPx())
            }
            drawPath(nose, ink.copy(alpha = 0.88f), style = Stroke(1.6.dp.toPx()))
            drawCircle(ink, 2.8.dp.toPx(), earL)
            drawCircle(ink, 2.8.dp.toPx(), earR)

            // Mono: kedua kanal menyatu di tengah
            val monoAmt = animOn * animMono
            if (monoAmt > 0.02f) {
                drawCircle(
                    color = ink.copy(alpha = 0.85f * monoAmt),
                    radius = (6.dp.toPx() + 2.5.dp.toPx() * pulse),
                    center = head,
                )
            }

            // Headphone murni (saat Spatial OFF)
            val insideAmt = 1f - animOn
            if (insideAmt > 0.02f) {
                drawCircle(LeftChannelColor.copy(alpha = 0.72f * insideAmt), 4.8.dp.toPx() + 1.8.dp.toPx() * pulse, Offset(head.x - r * 0.45f, head.y))
                drawCircle(RightChannelColor.copy(alpha = 0.72f * insideAmt), 4.8.dp.toPx() + 1.8.dp.toPx() * pulse, Offset(head.x + r * 0.45f, head.y))
            }

            val ring = min(w * 0.36f, h * 0.56f)
            val activeStereo = animOn * (1f - animMono)
            val speakerAmt = activeStereo * animSpeakers
            val crossfeedAmt = activeStereo * (1f - animSpeakers)

            // Virtual Speakers / HRTF 3D binaural
            if (speakerAmt > 0.02f) {
                val rad = animAngle * PI.toFloat() / 180f
                val elevLift = animHrtf * (latestConfig.hrtfElevationDeg / 45f) * 8.dp.toPx()
                val spL = Offset(head.x - sin(rad) * ring, head.y - cos(rad) * ring - elevLift)
                val spR = Offset(head.x + sin(rad) * ring, head.y - cos(rad) * ring - elevLift)
                if (animHrtf > 0.02f) {
                    val hrtfRing = ring * (0.94f + 0.06f * pulse)
                    drawCircle(
                        color = ink.copy(alpha = 0.16f * speakerAmt * animHrtf),
                        radius = hrtfRing,
                        center = head,
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
                    )
                }
                drawFlowDots(spL, earL, LeftChannelColor.copy(alpha = 0.85f * speakerAmt), t, 1.0f)
                drawFlowDots(spL, earR, LeftChannelColor.copy(alpha = 0.32f * speakerAmt), t - 0.08f, 0.65f)
                drawFlowDots(spR, earR, RightChannelColor.copy(alpha = 0.85f * speakerAmt), t, 1.0f)
                drawFlowDots(spR, earL, RightChannelColor.copy(alpha = 0.32f * speakerAmt), t - 0.08f, 0.65f)
                drawRoundRect(
                    LeftChannelColor.copy(alpha = speakerAmt),
                    Offset(spL.x - 6.dp.toPx(), spL.y - 8.dp.toPx()),
                    Size(12.dp.toPx(), 16.dp.toPx()),
                    CornerRadius(3.dp.toPx()),
                )
                drawRoundRect(
                    RightChannelColor.copy(alpha = speakerAmt),
                    Offset(spR.x - 6.dp.toPx(), spR.y - 8.dp.toPx()),
                    Size(12.dp.toPx(), 16.dp.toPx()),
                    CornerRadius(3.dp.toPx()),
                )
            }

            // Crossfeed BS2B
            if (crossfeedAmt > 0.02f) {
                val cur = latestConfig
                val strength = (1f - (cur.feedDb - 1.5f) / 11f).coerceIn(0.22f, 1f)
                val lift = r * 2.5f
                val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), -t * 38.dp.toPx())
                val pathLR = Path().apply {
                    moveTo(earL.x, earL.y - 4.dp.toPx())
                    cubicTo(earL.x, earL.y - lift, earR.x, earR.y - lift, earR.x, earR.y - 4.dp.toPx())
                }
                val pathRL = Path().apply {
                    moveTo(earR.x, earR.y - 4.dp.toPx())
                    cubicTo(earR.x, earR.y - lift * 0.78f, earL.x, earL.y - lift * 0.78f, earL.x, earL.y - 4.dp.toPx())
                }
                drawPath(pathLR, LeftChannelColor.copy(alpha = 0.60f * crossfeedAmt * strength), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
                drawPath(pathRL, RightChannelColor.copy(alpha = 0.50f * crossfeedAmt * strength), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
                drawCircle(LeftChannelColor.copy(alpha = 0.85f * crossfeedAmt), 4.8.dp.toPx() + 1.8.dp.toPx() * pulse, Offset(earL.x - 10.dp.toPx(), earL.y))
                drawCircle(RightChannelColor.copy(alpha = 0.85f * crossfeedAmt), 4.8.dp.toPx() + 1.8.dp.toPx() * pulse, Offset(earR.x + 10.dp.toPx(), earR.y))
            }
        }
    }
}

private fun DrawScope.drawFlowDots(
    from: Offset,
    to: Offset,
    color: Color,
    t: Float,
    weight: Float,
) {
    drawLine(color.copy(alpha = color.alpha * 0.32f), from, to, (1.2f * weight).dp.toPx())
    for (k in 0..2) {
        val p = ((t * 0.85f + k / 3f) % 1f).let { if (it < 0f) it + 1f else it }
        val px = from.x + (to.x - from.x) * p
        val py = from.y + (to.y - from.y) * p
        drawCircle(color, (2.2f * weight).dp.toPx(), Offset(px, py))
    }
}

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
    val ink = MaterialTheme.colorScheme.onSurface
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
            val grid = ink.copy(alpha = 0.14f)
            for (i in 1..3) {
                drawCircle(grid, radius * i / 3f, c, style = Stroke(1.dp.toPx()))
            }
            drawLine(grid, Offset(c.x - radius, c.y), Offset(c.x + radius, c.y), 1.dp.toPx())
            drawLine(grid, Offset(c.x, c.y - radius), Offset(c.x, c.y + radius), 1.dp.toPx())

            val orbitR = radius * (0.28f + cur.depth * 0.72f)
            // Ekor orbit halus (5 titik fading) saat aktif
            if (cur.enabled) {
                for (k in 5 downTo 1) {
                    val trailRad = (phase.angleDeg - 90f - k * 10f) * PI.toFloat() / 180f
                    val tx = c.x + cos(trailRad) * orbitR
                    val ty = c.y + sin(trailRad) * orbitR
                    val fade = (1f - k / 6f) * 0.42f
                    drawCircle(accent.copy(alpha = fade), (3.8f - k * 0.45f).dp.toPx(), Offset(tx, ty))
                }
            }
            val rad = (phase.angleDeg - 90f) * PI.toFloat() / 180f
            val src = Offset(c.x + cos(rad) * orbitR, c.y + sin(rad) * orbitR)
            drawLine(accent.copy(alpha = if (cur.enabled) 0.38f else 0.12f), c, src, 1.2.dp.toPx())
            drawCircle(accent.copy(alpha = if (cur.enabled) 0.24f else 0.0f), 11.dp.toPx(), src)
            drawCircle(if (cur.enabled) accent else ink.copy(alpha = 0.35f), 5.dp.toPx(), src)

            // Ikon headphone minimalis di tengah
            val hr = radius * 0.24f
            drawArc(
                color = ink.copy(alpha = 0.92f),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(c.x - hr, c.y - hr),
                size = Size(hr * 2f, hr * 2f),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
            )
            drawRoundRect(ink, Offset(c.x - hr - 1.dp.toPx(), c.y - 2.dp.toPx()), Size(5.dp.toPx(), 12.dp.toPx()), CornerRadius(2.dp.toPx()))
            drawRoundRect(ink, Offset(c.x + hr - 4.dp.toPx(), c.y - 2.dp.toPx()), Size(5.dp.toPx(), 12.dp.toPx()), CornerRadius(2.dp.toPx()))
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
    val ink = MaterialTheme.colorScheme.onSurface
    val latestConfig by rememberUpdatedState(config)
    val animOn by animateFloatAsState(
        targetValue = if (config.enabled) 1f else 0f,
        animationSpec = tween(320),
        label = "fxLoudOn",
    )
    val history = remember { LoudnessHistoryBuffer() }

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
                drawRoundRect(ink.copy(alpha = 0.13f), Offset(x, mid - inHalf), Size(barW, inHalf * 2f), CornerRadius(barW * 0.45f))
                val hitCeiling = cur.limiterEnabled && animOn > 0.4f && outDb >= -0.65f
                drawRoundRect(
                    color = if (hitCeiling) LimiterWarnColor else accent.copy(alpha = 0.50f + 0.35f * animOn),
                    topLeft = Offset(x, mid - outHalf),
                    size = Size(barW, outHalf * 2f),
                    cornerRadius = CornerRadius(barW * 0.45f),
                )
            }

            // Garis batas putus-putus ceiling limiter (-0.5 dBFS)
            val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            val ceilHalf = (bottom - yOf(-0.5f)) * 0.5f
            val ceilColor = if (cur.limiterEnabled) ink.copy(alpha = 0.32f * animOn + 0.16f) else ink.copy(alpha = 0.08f)
            drawLine(ceilColor, Offset(10.dp.toPx(), mid - ceilHalf), Offset(w - 14.dp.toPx(), mid - ceilHalf), 1.dp.toPx(), pathEffect = dash)
            drawLine(ceilColor, Offset(10.dp.toPx(), mid + ceilHalf), Offset(w - 14.dp.toPx(), mid + ceilHalf), 1.dp.toPx(), pathEffect = dash)

            // Meter vertikal Gain Reduction live dari MupaSignalPathTelemetry
            val grDb = MupaSignalPathTelemetry.snapshot().gainReductionDb.coerceIn(0f, 12f)
            if (cur.limiterEnabled && grDb > 0.08f) {
                val meterH = (bottom - top) * (grDb / 12f)
                drawRoundRect(
                    color = LimiterWarnColor.copy(alpha = 0.90f),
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
    val ink = MaterialTheme.colorScheme.onSurface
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
            color = LeftChannelColor.copy(alpha = 0.72f),
            modifier = Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 5.dp),
        )
        Text(
            text = mupaTr(id = "PANGGUNG", en = "STAGE", zh = "声场舞台"),
            fontSize = 8.sp,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp),
        )
        Text(
            text = "R",
            fontSize = 9.sp,
            color = RightChannelColor.copy(alpha = 0.72f),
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
            val grid = ink.copy(alpha = 0.09f)
            for (i in 1..3) {
                val gx = padX + stageW * (i / 4f)
                drawLine(grid, Offset(gx, padTop), Offset(gx, padTop + stageH), 1.dp.toPx())
            }
            for (j in 1..2) {
                val gy = padTop + stageH * (j / 3f)
                drawLine(grid, Offset(padX, gy), Offset(padX + stageW, gy), 1.dp.toPx())
            }

            // Speaker depan L & R + garis tengah panggung
            val spL = Offset(padX + stageW * 0.14f, padTop)
            val spR = Offset(padX + stageW * 0.86f, padTop)
            drawRoundRect(LeftChannelColor.copy(alpha = if (config.enabled) 0.88f else 0.35f), Offset(spL.x - 10.dp.toPx(), spL.y - 4.dp.toPx()), Size(20.dp.toPx(), 7.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRoundRect(RightChannelColor.copy(alpha = if (config.enabled) 0.88f else 0.35f), Offset(spR.x - 10.dp.toPx(), spR.y - 4.dp.toPx()), Size(20.dp.toPx(), 7.dp.toPx()), CornerRadius(3.dp.toPx()))

            // Titik pendengar (pan -1..1 horizontal, depth +1 dekat atas / -1 jauh bawah)
            val listener = Offset(
                x = cx + animPan * (stageW * 0.44f),
                y = padTop + stageH * (0.5f - animDepth * 0.40f),
            )
            val rayAlpha = if (config.enabled) 0.42f else 0.14f
            drawLine(LeftChannelColor.copy(alpha = rayAlpha), spL, listener, 1.4.dp.toPx())
            drawLine(RightChannelColor.copy(alpha = rayAlpha), spR, listener, 1.4.dp.toPx())
            drawCircle(accent.copy(alpha = if (config.enabled) 0.22f else 0.08f), 14.dp.toPx(), listener)
            drawCircle(if (config.enabled) accent else ink.copy(alpha = 0.55f), 7.dp.toPx(), listener)
            drawCircle(ink, 2.5.dp.toPx(), listener)
        }
    }
}
