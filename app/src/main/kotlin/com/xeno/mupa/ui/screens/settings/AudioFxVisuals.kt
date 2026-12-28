package com.xeno.mupa.ui.screens.settings

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
import kotlin.math.hypot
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
 * Panggung visual studio gelap borderless (iOS 26 / Flagship Audio Lab):
 * Tanpa outline 1.dp kasar — diganti tonal gelap elegan, glow radial halus, & sudut 18.dp.
 */
@Composable
internal fun FxStageBox(
    modifier: Modifier = Modifier,
    height: Dp = 136.dp,
    hint: String? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val isOled = LocalMupaAppearance.current.isOledMode
    val accent = MaterialTheme.colorScheme.primary
    val stageTop = if (isOled) Color(0xFF090A0F) else Color(0xFF0E1118)
    val stageBottom = if (isOled) Color(0xFF030406) else Color(0xFF07090E)
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(
                Brush.verticalGradient(colors = listOf(stageTop, stageBottom)),
            )
            .drawBehind {
                val glowRadius = max(size.width * 0.62f, size.height * 1.05f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isOled) 0.09f else 0.12f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.12f),
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = Offset(size.width * 0.5f, size.height * 0.12f),
                )
                val r = 18.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.09f),
                            Color.Transparent,
                        ),
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 0.5.dp.toPx()),
                )
            },
    ) {
        content()
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.58f),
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

// ---------------------------------------------------------------------------
// 2. Spatial Audio — Dummy-Head Studio HRTF 3D (Neumann KU-100 / Apple Spatial)
//    + Gelombang Akustik Melingkar Konsentris + Head-Shadow + Kubah Elevasi 3D
// ---------------------------------------------------------------------------

private class SpatialStageScratch {
    val headPath = Path()
    val earLPath = Path()
    val earRPath = Path()
    val innerEarLPath = Path()
    val innerEarRPath = Path()
    val crossfeedLRPath = Path()
    val crossfeedRLPath = Path()
    val elevationArcPath = Path()
    var cachedW: Float = -1f
    var cachedH: Float = -1f
    var cachedRx: Float = 0f
    var cachedRy: Float = 0f

    fun ensureHeadGeometry(hx: Float, hy: Float, rx: Float, ry: Float, w: Float, h: Float) {
        if (cachedW == w && cachedH == h) return
        cachedW = w
        cachedH = h
        cachedRx = rx
        cachedRy = ry

        // Siluet kranial top-down anatomis (Neumann KU-100):
        // Oksiput belakang sedikit lebih penuh, meruncing halus ke dahi, dan hidung kecil lembut ke arah -Y
        headPath.reset()
        headPath.moveTo(hx, hy - ry * 1.18f) // ujung hidung halus
        // Sisi kanan: pangkal hidung -> dahi -> pelipis -> belakang kepala
        headPath.cubicTo(
            hx + rx * 0.14f, hy - ry * 1.17f,
            hx + rx * 0.21f, hy - ry * 1.00f,
            hx + rx * 0.36f, hy - ry * 0.94f,
        )
        headPath.cubicTo(
            hx + rx * 0.84f, hy - ry * 0.80f,
            hx + rx * 1.02f, hy - ry * 0.34f,
            hx + rx * 0.98f, hy + ry * 0.06f,
        )
        headPath.cubicTo(
            hx + rx * 0.96f, hy + ry * 0.56f,
            hx + rx * 0.64f, hy + ry * 0.99f,
            hx, hy + ry * 1.02f,
        )
        // Sisi kiri: cermin simetris sempurna
        headPath.cubicTo(
            hx - rx * 0.64f, hy + ry * 0.99f,
            hx - rx * 0.96f, hy + ry * 0.56f,
            hx - rx * 0.98f, hy + ry * 0.06f,
        )
        headPath.cubicTo(
            hx - rx * 1.02f, hy - ry * 0.34f,
            hx - rx * 0.84f, hy - ry * 0.80f,
            hx - rx * 0.36f, hy - ry * 0.94f,
        )
        headPath.cubicTo(
            hx - rx * 0.21f, hy - ry * 1.00f,
            hx - rx * 0.14f, hy - ry * 1.17f,
            hx, hy - ry * 1.18f,
        )
        headPath.close()

        // Pinna telinga kanan (melengkung lembut agak condong ke belakang)
        earRPath.reset()
        earRPath.moveTo(hx + rx * 0.94f, hy - ry * 0.22f)
        earRPath.cubicTo(
            hx + rx * 1.21f, hy - ry * 0.26f,
            hx + rx * 1.29f, hy + ry * 0.06f,
            hx + rx * 1.16f, hy + ry * 0.27f,
        )
        earRPath.cubicTo(
            hx + rx * 1.08f, hy + ry * 0.36f,
            hx + rx * 0.97f, hy + ry * 0.30f,
            hx + rx * 0.94f, hy + ry * 0.20f,
        )
        earRPath.close()

        innerEarRPath.reset()
        innerEarRPath.moveTo(hx + rx * 1.01f, hy - ry * 0.10f)
        innerEarRPath.cubicTo(
            hx + rx * 1.13f, hy - ry * 0.08f,
            hx + rx * 1.14f, hy + ry * 0.12f,
            hx + rx * 1.02f, hy + ry * 0.16f,
        )

        // Pinna telinga kiri (cermin simetris)
        earLPath.reset()
        earLPath.moveTo(hx - rx * 0.94f, hy - ry * 0.22f)
        earLPath.cubicTo(
            hx - rx * 1.21f, hy - ry * 0.26f,
            hx - rx * 1.29f, hy + ry * 0.06f,
            hx - rx * 1.16f, hy + ry * 0.27f,
        )
        earLPath.cubicTo(
            hx - rx * 1.08f, hy + ry * 0.36f,
            hx - rx * 0.97f, hy + ry * 0.30f,
            hx - rx * 0.94f, hy + ry * 0.20f,
        )
        earLPath.close()

        innerEarLPath.reset()
        innerEarLPath.moveTo(hx - rx * 1.01f, hy - ry * 0.10f)
        innerEarLPath.cubicTo(
            hx - rx * 1.13f, hy - ry * 0.08f,
            hx - rx * 1.14f, hy + ry * 0.12f,
            hx - rx * 1.02f, hy + ry * 0.16f,
        )
    }
}

@Composable
internal fun SpatialStageVisual(
    config: MupaSpatialConfig,
    onSpeakerAngleChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = Color.White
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
    val animElevation by animateFloatAsState(
        targetValue = config.hrtfElevationDeg,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 170f),
        label = "fxSpatialElev",
    )
    val scratch = remember { SpatialStageScratch() }
    val density = LocalDensity.current
    val hrtfRingDash = remember(density) {
        val d = with(density) { 4.dp.toPx() }
        PathEffect.dashPathEffect(floatArrayOf(d, d))
    }
    val crossfeedIntervals = remember(density) {
        val d = with(density) { 5.dp.toPx() }
        floatArrayOf(d, d)
    }
    val lastBucket = remember { intArrayOf((config.speakerAngleDeg / 5f).roundToInt()) }

    val maxAngleDeg = if (isHrtf) 75f else 60f
    val canDragSpeakers = config.enabled && isSpeakerOrHrtf
    FxStageBox(
        modifier = modifier.pointerInput(canDragSpeakers, maxAngleDeg) {
            if (!canDragSpeakers) return@pointerInput
            detectDragGestures { change, _ ->
                change.consume()
                val headX = size.width * 0.5f
                val headY = size.height * 0.64f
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
        height = 152.dp,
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
            val head = Offset(w * 0.5f, h * 0.64f)
            val headRx = 16.5.dp.toPx()
            val headRy = 20.5.dp.toPx()
            scratch.ensureHeadGeometry(head.x, head.y, headRx, headRy, w, h)

            val earL = Offset(head.x - headRx * 1.12f, head.y + headRy * 0.02f)
            val earR = Offset(head.x + headRx * 1.12f, head.y + headRy * 0.02f)
            val pulse = clock.beatPulse
            val t = clock.timeSec

            val ring = min(w * 0.37f, h * 0.54f)
            val activeStereo = animOn * (1f - animMono)
            val speakerAmt = activeStereo * animSpeakers
            val crossfeedAmt = activeStereo * (1f - animSpeakers)
            val elevNorm = (animElevation / 45f).coerceIn(-0.67f, 1.0f)

            val rad = animAngle * PI.toFloat() / 180f
            val elevLift = animHrtf * elevNorm * 10.dp.toPx()
            val spL = Offset(head.x - sin(rad) * ring, head.y - cos(rad) * ring - elevLift)
            val spR = Offset(head.x + sin(rad) * ring, head.y - cos(rad) * ring - elevLift)

            // 1. Kubah Elevasi 3D & Horizon Azimuth (aktif di HRTF 3D)
            if (speakerAmt > 0.02f && animHrtf > 0.02f) {
                val hrtfAmt = speakerAmt * animHrtf
                val horizonR = ring * (0.98f + 0.035f * pulse)
                // Cincin horizon luar
                drawCircle(
                    color = ink.copy(alpha = 0.10f * hrtfAmt),
                    radius = horizonR,
                    center = head,
                    style = Stroke(width = 0.9.dp.toPx(), pathEffect = hrtfRingDash),
                )
                // Cincin perspektif elevasi 3D (bergeser vertikal & mengecil saat elevasi naik ke zenith)
                val elevRad = animElevation * PI.toFloat() / 180f
                val domeRx = horizonR * cos(elevRad * 0.72f).coerceIn(0.46f, 1f)
                val domeRy = (domeRx * (0.40f + 0.24f * abs(elevNorm))).coerceAtLeast(10.dp.toPx())
                val domeCenterY = head.y - elevNorm * 16.dp.toPx()
                val elevTint = if (elevNorm >= 0f) accent else LeftChannelColor

                // Cahaya kubah vertikal (zenith / nadir glow)
                val domeGlowR = (domeRx * (0.95f + 0.10f * pulse)).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            elevTint.copy(alpha = (0.09f + 0.14f * abs(elevNorm) + 0.07f * pulse) * hrtfAmt),
                            Color.Transparent,
                        ),
                        center = Offset(head.x, domeCenterY),
                        radius = domeGlowR,
                    ),
                    radius = domeGlowR,
                    center = Offset(head.x, domeCenterY),
                )
                drawOval(
                    color = elevTint.copy(alpha = (0.18f + 0.22f * abs(elevNorm)) * hrtfAmt),
                    topLeft = Offset(head.x - domeRx, domeCenterY - domeRy),
                    size = Size(domeRx * 2f, domeRy * 2f),
                    style = Stroke(width = 1.05.dp.toPx()),
                )

                // Busur meridian vertikal (indikator elevasi -30°..+45°)
                val arcSpan = horizonR * 0.78f
                val arcPeak = 20.dp.toPx() + elevNorm * 14.dp.toPx()
                scratch.elevationArcPath.reset()
                scratch.elevationArcPath.moveTo(head.x - arcSpan * 0.42f, head.y)
                scratch.elevationArcPath.quadraticTo(head.x, head.y - arcPeak * 1.45f, head.x + arcSpan * 0.42f, head.y)
                drawPath(
                    path = scratch.elevationArcPath,
                    color = elevTint.copy(alpha = 0.14f * hrtfAmt),
                    style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // 2. Gelombang Akustik Melingkar Konsentris (Spherical Wavefront Ripples) + Head-Shadow
            if (speakerAmt > 0.02f) {
                drawSphericalWavefronts(
                    speaker = spL,
                    head = head,
                    headRx = headRx,
                    headRy = headRy,
                    color = LeftChannelColor,
                    isLeftSpeaker = true,
                    timeSec = t,
                    beatPulse = pulse,
                    intensity = speakerAmt,
                    hrtfWeight = animHrtf,
                )
                drawSphericalWavefronts(
                    speaker = spR,
                    head = head,
                    headRx = headRx,
                    headRy = headRy,
                    color = RightChannelColor,
                    isLeftSpeaker = false,
                    timeSec = t + 0.14f,
                    beatPulse = pulse,
                    intensity = speakerAmt,
                    hrtfWeight = animHrtf,
                )

                // Aliran energi akustik langsung (ipsilateral terang) vs head-shadowed (kontralateral redup)
                drawFlowDots(spL, earL, LeftChannelColor.copy(alpha = 0.82f * speakerAmt), t, 0.95f)
                drawFlowDots(spL, earR, LeftChannelColor.copy(alpha = 0.22f * speakerAmt), t - 0.10f, 0.58f)
                drawFlowDots(spR, earR, RightChannelColor.copy(alpha = 0.82f * speakerAmt), t, 0.95f)
                drawFlowDots(spR, earL, RightChannelColor.copy(alpha = 0.22f * speakerAmt), t - 0.10f, 0.58f)
            }

            // 3. Siluet Kepala Dummy Studio Top-Down (Neumann KU-100 / Apple Spatial Sculpted Head)
            drawSculptedDummyHead(
                scratch = scratch,
                head = head,
                headRx = headRx,
                headRy = headRy,
                earL = earL,
                earR = earR,
                ink = ink,
                accent = accent,
                activeStereo = activeStereo,
                elevNorm = elevNorm * animHrtf,
                pulse = pulse,
            )

            // 4. Studio Monitor Capsules L & R (menghadap langsung ke kepala dummy)
            if (speakerAmt > 0.02f) {
                drawStudioMonitorSpeaker(spL, head, LeftChannelColor, speakerAmt, pulse)
                drawStudioMonitorSpeaker(spR, head, RightChannelColor, speakerAmt, pulse)
            }

            // 5. Mono: kedua kanal menyatu di titik pusat kranial
            val monoAmt = animOn * animMono
            if (monoAmt > 0.02f) {
                val monoGlowR = 14.dp.toPx() + 4.dp.toPx() * pulse
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.45f * monoAmt), Color.Transparent),
                        center = head,
                        radius = monoGlowR,
                    ),
                    radius = monoGlowR,
                    center = head,
                )
                drawCircle(
                    color = ink.copy(alpha = 0.92f * monoAmt),
                    radius = 5.5.dp.toPx() + 2.2.dp.toPx() * pulse,
                    center = head,
                )
            }

            // 6. Headphone murni (saat Spatial OFF)
            val insideAmt = 1f - animOn
            if (insideAmt > 0.02f) {
                drawCircle(
                    LeftChannelColor.copy(alpha = 0.68f * insideAmt),
                    4.4.dp.toPx() + 1.5.dp.toPx() * pulse,
                    Offset(head.x - headRx * 0.44f, head.y + headRy * 0.02f),
                )
                drawCircle(
                    RightChannelColor.copy(alpha = 0.68f * insideAmt),
                    4.4.dp.toPx() + 1.5.dp.toPx() * pulse,
                    Offset(head.x + headRx * 0.44f, head.y + headRy * 0.02f),
                )
            }

            // 7. Crossfeed BS2B (lengkung inter-aural antar pinna L <-> R)
            if (crossfeedAmt > 0.02f) {
                val cur = latestConfig
                val strength = (1f - (cur.feedDb - 1.5f) / 11f).coerceIn(0.22f, 1f)
                val lift = headRy * 2.15f
                val dash = PathEffect.dashPathEffect(crossfeedIntervals, -t * 38.dp.toPx())
                scratch.crossfeedLRPath.reset()
                scratch.crossfeedLRPath.moveTo(earL.x, earL.y - 4.dp.toPx())
                scratch.crossfeedLRPath.cubicTo(earL.x, earL.y - lift, earR.x, earR.y - lift, earR.x, earR.y - 4.dp.toPx())

                scratch.crossfeedRLPath.reset()
                scratch.crossfeedRLPath.moveTo(earR.x, earR.y - 4.dp.toPx())
                scratch.crossfeedRLPath.cubicTo(earR.x, earR.y - lift * 0.78f, earL.x, earL.y - lift * 0.78f, earL.x, earL.y - 4.dp.toPx())

                drawPath(
                    scratch.crossfeedLRPath,
                    LeftChannelColor.copy(alpha = 0.68f * crossfeedAmt * strength),
                    style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash),
                )
                drawPath(
                    scratch.crossfeedRLPath,
                    RightChannelColor.copy(alpha = 0.56f * crossfeedAmt * strength),
                    style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash),
                )
                drawCircle(
                    LeftChannelColor.copy(alpha = 0.88f * crossfeedAmt),
                    4.6.dp.toPx() + 1.8.dp.toPx() * pulse,
                    Offset(earL.x - 10.dp.toPx(), earL.y),
                )
                drawCircle(
                    RightChannelColor.copy(alpha = 0.88f * crossfeedAmt),
                    4.6.dp.toPx() + 1.8.dp.toPx() * pulse,
                    Offset(earR.x + 10.dp.toPx(), earR.y),
                )
            }
        }
    }
}

private fun DrawScope.drawSculptedDummyHead(
    scratch: SpatialStageScratch,
    head: Offset,
    headRx: Float,
    headRy: Float,
    earL: Offset,
    earR: Offset,
    ink: Color,
    accent: Color,
    activeStereo: Float,
    elevNorm: Float,
    pulse: Float,
) {
    // 1. Bayangan lembut ambient occlusion di bawah kepala dummy
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.52f), Color.Transparent),
            center = Offset(head.x, head.y + 3.dp.toPx()),
            radius = headRy * 1.48f,
        ),
        topLeft = Offset(head.x - headRx * 1.48f, head.y - headRy * 1.25f),
        size = Size(headRx * 2.96f, headRy * 2.75f),
    )

    // 2. Pinna telinga kiri & kanan dengan shading sculpted + kilau saat sinyal stereo aktif
    val earFill = Color(0xFF1D222D)
    val earStrokeColor = ink.copy(alpha = 0.36f + 0.14f * activeStereo)
    drawPath(scratch.earLPath, color = earFill)
    drawPath(scratch.earRPath, color = earFill)
    if (activeStereo > 0.05f) {
        drawPath(scratch.earLPath, color = LeftChannelColor.copy(alpha = (0.18f + 0.16f * pulse) * activeStereo))
        drawPath(scratch.earRPath, color = RightChannelColor.copy(alpha = (0.18f + 0.16f * pulse) * activeStereo))
    }
    drawPath(scratch.earLPath, color = earStrokeColor, style = Stroke(width = 1.05.dp.toPx(), join = StrokeJoin.Round))
    drawPath(scratch.earRPath, color = earStrokeColor, style = Stroke(width = 1.05.dp.toPx(), join = StrokeJoin.Round))
    drawPath(scratch.innerEarLPath, color = ink.copy(alpha = 0.24f), style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round))
    drawPath(scratch.innerEarRPath, color = ink.copy(alpha = 0.24f), style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round))

    // 3. Shading kranial 3D halus (cahaya overhead bergeser mengikuti elevasi 3D)
    val keyLightOffset = Offset(head.x, head.y - headRy * (0.28f + elevNorm * 0.22f))
    val crownBright = (0.22f + 0.12f * elevNorm.coerceAtLeast(0f) + 0.06f * pulse).coerceIn(0.14f, 0.38f)
    drawPath(
        path = scratch.headPath,
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = crownBright),
                0.42f to Color(0xFF282F3D),
                0.82f to Color(0xFF161A23),
                1.0f to Color(0xFF0E1117),
            ),
            center = keyLightOffset,
            radius = headRy * 1.45f,
        ),
    )

    // Pendaran binaural lembut di pelipis kiri & kanan saat stereo/HRTF aktif
    if (activeStereo > 0.05f) {
        val spillR = headRx * 0.88f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LeftChannelColor.copy(alpha = (0.18f + 0.10f * pulse) * activeStereo), Color.Transparent),
                center = Offset(head.x - headRx * 0.72f, head.y - headRy * 0.06f),
                radius = spillR,
            ),
            radius = spillR,
            center = Offset(head.x - headRx * 0.72f, head.y - headRy * 0.06f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(RightChannelColor.copy(alpha = (0.18f + 0.10f * pulse) * activeStereo), Color.Transparent),
                center = Offset(head.x + headRx * 0.72f, head.y - headRy * 0.06f),
                radius = spillR,
            ),
            radius = spillR,
            center = Offset(head.x + headRx * 0.72f, head.y - headRy * 0.06f),
        )
    }

    // 4. Garis meridian studio mikro di mahkota kepala (estetika dummy-head Neumann KU-100)
    drawLine(
        color = ink.copy(alpha = 0.09f),
        start = Offset(head.x, head.y - headRy * 0.72f),
        end = Offset(head.x, head.y + headRy * 0.72f),
        strokeWidth = 0.75.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = ink.copy(alpha = 0.08f),
        start = Offset(head.x - headRx * 0.68f, head.y + headRy * 0.02f),
        end = Offset(head.x + headRx * 0.68f, head.y + headRy * 0.02f),
        strokeWidth = 0.75.dp.toPx(),
        cap = StrokeCap.Round,
    )

    // 5. Specular rim tipis mengelilingi kontur kepala (terang di depan/dahi, lembut di belakang)
    drawPath(
        path = scratch.headPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                ink.copy(alpha = 0.56f + 0.14f * pulse),
                ink.copy(alpha = 0.24f),
                ink.copy(alpha = 0.12f),
            ),
            startY = head.y - headRy * 1.18f,
            endY = head.y + headRy * 1.02f,
        ),
        style = Stroke(width = 1.15.dp.toPx(), join = StrokeJoin.Round),
    )

    // Titik mikrofon telinga (ear canal pickups L & R)
    val earDotR = 2.1.dp.toPx() + 0.55.dp.toPx() * pulse * activeStereo
    drawCircle(
        color = if (activeStereo > 0.05f) LeftChannelColor.copy(alpha = 0.85f) else ink.copy(alpha = 0.45f),
        radius = earDotR,
        center = earL,
    )
    drawCircle(
        color = if (activeStereo > 0.05f) RightChannelColor.copy(alpha = 0.85f) else ink.copy(alpha = 0.45f),
        radius = earDotR,
        center = earR,
    )
    if (elevNorm > 0.15f && activeStereo > 0.05f) {
        drawCircle(
            color = accent.copy(alpha = 0.28f * elevNorm * activeStereo),
            radius = 3.2.dp.toPx(),
            center = Offset(head.x, head.y - headRy * 0.15f),
        )
    }
}

/**
 * Gelombang akustik melingkar konsentris (spherical wavefront ripples):
 * Memancar dari speaker L/R dan membungkus kepala dummy dengan efek head-shadow
 * (sisi ipsilateral terang, sisi kontralateral di balik kepala lebih redup).
 */
private fun DrawScope.drawSphericalWavefronts(
    speaker: Offset,
    head: Offset,
    headRx: Float,
    headRy: Float,
    color: Color,
    isLeftSpeaker: Boolean,
    timeSec: Float,
    beatPulse: Float,
    intensity: Float,
    hrtfWeight: Float,
) {
    val distToHead = hypot(head.x - speaker.x, head.y - speaker.y).coerceAtLeast(24f)
    val bearingDeg = (atan2(head.y - speaker.y, head.x - speaker.x) * 180.0 / PI).toFloat()
    val maxWaveR = distToHead + headRy * (1.25f + 0.45f * hrtfWeight)
    val waveCount = 4

    for (k in 0 until waveCount) {
        val rawPhase = (timeSec * 0.62f + k.toFloat() / waveCount) % 1f
        val p = if (rawPhase < 0f) rawPhase + 1f else rawPhase
        val waveR = 8.dp.toPx() + p * maxWaveR
        val envelope = sin(p * PI.toFloat()).pow(0.75f) * (1f - p * 0.35f) * intensity
        if (envelope < 0.02f) continue

        val waveBoost = 1f + beatPulse * 0.24f
        val topLeft = Offset(speaker.x - waveR, speaker.y - waveR)
        val arcSize = Size(waveR * 2f, waveR * 2f)

        // Sisi ipsilateral (langsung menuju telinga sisi sama) — lebih terang & tajam
        val ipsiStart = if (isLeftSpeaker) bearingDeg - 46f else bearingDeg - 8f
        val ipsiSweep = 54f
        // Sisi kontralateral (melintasi sisi berlawanan kepala — kena efek head-shadow lebih redup)
        val contraStart = if (isLeftSpeaker) bearingDeg + 8f else bearingDeg - 52f
        val contraSweep = 44f

        val passedHead = waveR > distToHead - headRx * 0.4f
        val shadowFactor = if (passedHead) 0.30f else 0.62f

        // Glow lembut pada busur ipsilateral
        drawArc(
            color = color.copy(alpha = (envelope * 0.18f * waveBoost).coerceAtMost(0.38f)),
            startAngle = ipsiStart,
            sweepAngle = ipsiSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round),
        )
        drawArc(
            color = color.copy(alpha = (envelope * 0.72f * waveBoost).coerceAtMost(0.92f)),
            startAngle = ipsiStart,
            sweepAngle = ipsiSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 1.55.dp.toPx(), cap = StrokeCap.Round),
        )

        // Busur kontralateral ter-redam (head-shadow diffraction)
        drawArc(
            color = color.copy(alpha = (envelope * 0.58f * shadowFactor * waveBoost).coerceAtMost(0.55f)),
            startAngle = contraStart,
            sweepAngle = contraSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 1.05.dp.toPx(), cap = StrokeCap.Round),
        )

        // Gelombang konsentris yang melingkari / membungkus kepala saat tiba di sekitar kranial
        if (hrtfWeight > 0.05f && waveR > distToHead - headRy * 0.85f && waveR < distToHead + headRy * 1.15f) {
            val wrapProgress = ((waveR - (distToHead - headRy * 0.85f)) / (headRy * 2.0f)).coerceIn(0f, 1f)
            val wrapEnv = sin(wrapProgress * PI.toFloat()) * hrtfWeight * intensity
            val wrapR = headRy * (1.16f + wrapProgress * 0.48f)
            val wrapStart = if (isLeftSpeaker) 138f else -42f
            val wrapSweep = if (isLeftSpeaker) 118f else 118f
            drawArc(
                color = color.copy(alpha = (wrapEnv * 0.44f * waveBoost).coerceAtMost(0.60f)),
                startAngle = wrapStart,
                sweepAngle = wrapSweep,
                useCenter = false,
                topLeft = Offset(head.x - wrapR, head.y - wrapR),
                size = Size(wrapR * 2f, wrapR * 2f),
                style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round),
            )
            // Cincin difraksi belakang kepala (head-shadowed tail)
            val rearStart = if (isLeftSpeaker) 42f else 90f
            drawArc(
                color = color.copy(alpha = (wrapEnv * 0.16f).coerceAtMost(0.24f)),
                startAngle = rearStart,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = Offset(head.x - wrapR, head.y - wrapR),
                size = Size(wrapR * 2f, wrapR * 2f),
                style = Stroke(width = 0.95.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

private fun DrawScope.drawStudioMonitorSpeaker(
    pos: Offset,
    target: Offset,
    color: Color,
    alpha: Float,
    pulse: Float,
) {
    val angleDeg = (atan2(target.y - pos.y, target.x - pos.x) * 180.0 / PI).toFloat() - 90f
    val glowR = 16.dp.toPx() + 4.dp.toPx() * pulse
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = (0.30f + 0.18f * pulse) * alpha), Color.Transparent),
            center = pos,
            radius = glowR,
        ),
        radius = glowR,
        center = pos,
    )
    rotate(degrees = angleDeg, pivot = pos) {
        val bw = 13.dp.toPx()
        val bh = 16.dp.toPx()
        drawRoundRect(
            color = Color(0xFF1A1F2B).copy(alpha = alpha),
            topLeft = Offset(pos.x - bw * 0.5f, pos.y - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(3.8.dp.toPx()),
        )
        drawRoundRect(
            color = color.copy(alpha = (0.78f + 0.22f * pulse) * alpha),
            topLeft = Offset(pos.x - bw * 0.5f, pos.y - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(3.8.dp.toPx()),
            style = Stroke(width = 1.25.dp.toPx()),
        )
        // Driver baffle menghadap kepala (+Y setelah rotasi)
        drawLine(
            color = color.copy(alpha = alpha),
            start = Offset(pos.x - bw * 0.30f, pos.y + bh * 0.34f),
            end = Offset(pos.x + bw * 0.30f, pos.y + bh * 0.34f),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color.White.copy(alpha = (0.70f + 0.25f * pulse) * alpha),
            radius = 2.0.dp.toPx(),
            center = Offset(pos.x, pos.y - bh * 0.08f),
        )
    }
}

private fun DrawScope.drawFlowDots(
    from: Offset,
    to: Offset,
    color: Color,
    t: Float,
    weight: Float,
) {
    drawLine(color.copy(alpha = color.alpha * 0.22f), from, to, (1.0f * weight).dp.toPx())
    for (k in 0..2) {
        val p = ((t * 0.85f + k / 3f) % 1f).let { if (it < 0f) it + 1f else it }
        val px = from.x + (to.x - from.x) * p
        val py = from.y + (to.y - from.y) * p
        drawCircle(color, (1.9f * weight).dp.toPx(), Offset(px, py))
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
