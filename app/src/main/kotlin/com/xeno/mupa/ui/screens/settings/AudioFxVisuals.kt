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
import androidx.compose.ui.text.font.FontWeight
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
import kotlin.math.sqrt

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
// 2. Spatial Audio — True 3D Perspective Studio Dummy-Head (Neumann KU-100)
//    Depth-Sorted 3D Spherical Sound Waves (Back -> 3D Bust -> Front)
//    Zero-GC Scratch Buffers + 0% CPU saat OFF + Robolectric-safe Canvas
// ---------------------------------------------------------------------------

private class DummyHead3DScratch {
    companion object {
        const val HEAD_RINGS = 17
        const val HEAD_SLICES = 24
        const val HEAD_VERTS = HEAD_RINGS * HEAD_SLICES

        const val BUST_RINGS = 9
        const val BUST_SLICES = 20
        const val BUST_VERTS = BUST_RINGS * BUST_SLICES

        const val EAR_PTS = 14
        const val INNER_EAR_PTS = 8
        const val BROW_PTS = 11
        const val NOSE_PTS = 9

        const val RING_SEGS = 48
        const val RING_PTS = RING_SEGS + 1

        const val CAM_DIST = 6.2f
        const val TWO_PI = (PI * 2.0).toFloat()

        val BUST_LAT_RINGS = intArrayOf(2, 5, 7, BUST_RINGS - 1)
        val HEAD_LAT_ROWS = intArrayOf(3, 5, 7, 9, 11, 13)
    }

    // State rotasi kontinu (tersimpan lintas frame tanpa rekomposisi)
    var orbitYaw: Float = 0.32f

    // Mesh 3D lokal kepala dummy anatomis (dikomputasi sekali di init)
    val headLx = FloatArray(HEAD_VERTS)
    val headLy = FloatArray(HEAD_VERTS)
    val headLz = FloatArray(HEAD_VERTS)
    val headNx = FloatArray(HEAD_VERTS)
    val headNy = FloatArray(HEAD_VERTS)
    val headNz = FloatArray(HEAD_VERTS)

    // Buffer proyeksi layar kepala (diperbarui in-place per frame, 0 GC)
    val headSx = FloatArray(HEAD_VERTS)
    val headSy = FloatArray(HEAD_VERTS)
    val headRz = FloatArray(HEAD_VERTS)
    val headRnz = FloatArray(HEAD_VERTS)

    // Mesh 3D lokal leher & bahu studio acoustic bust (Neumann KU-100)
    val bustLx = FloatArray(BUST_VERTS)
    val bustLy = FloatArray(BUST_VERTS)
    val bustLz = FloatArray(BUST_VERTS)
    val bustNx = FloatArray(BUST_VERTS)
    val bustNy = FloatArray(BUST_VERTS)
    val bustNz = FloatArray(BUST_VERTS)

    // Buffer proyeksi layar leher & bahu
    val bustSx = FloatArray(BUST_VERTS)
    val bustSy = FloatArray(BUST_VERTS)
    val bustRz = FloatArray(BUST_VERTS)
    val bustRnz = FloatArray(BUST_VERTS)

    // Kontur siluet 2D hasil ekstraksi proyeksi (0 alloc)
    val silRightX = FloatArray(HEAD_RINGS)
    val silRightY = FloatArray(HEAD_RINGS)
    val silLeftX = FloatArray(HEAD_RINGS)
    val silLeftY = FloatArray(HEAD_RINGS)
    val bustSilRightX = FloatArray(BUST_RINGS)
    val bustSilRightY = FloatArray(BUST_RINGS)
    val bustSilLeftX = FloatArray(BUST_RINGS)
    val bustSilLeftY = FloatArray(BUST_RINGS)
    var bustBottomRightIdx: Int = 0
    var bustBottomLeftIdx: Int = 0

    // Pinna telinga 3D kiri & kanan + antihelix dalam
    val earLLx = FloatArray(EAR_PTS)
    val earLLy = FloatArray(EAR_PTS)
    val earLLz = FloatArray(EAR_PTS)
    val earRLx = FloatArray(EAR_PTS)
    val earRLy = FloatArray(EAR_PTS)
    val earRLz = FloatArray(EAR_PTS)
    val earLSx = FloatArray(EAR_PTS)
    val earLSy = FloatArray(EAR_PTS)
    val earLRz = FloatArray(EAR_PTS)
    val earRSx = FloatArray(EAR_PTS)
    val earRSy = FloatArray(EAR_PTS)
    val earRRz = FloatArray(EAR_PTS)

    val inEarLLx = FloatArray(INNER_EAR_PTS)
    val inEarLLy = FloatArray(INNER_EAR_PTS)
    val inEarLLz = FloatArray(INNER_EAR_PTS)
    val inEarRLx = FloatArray(INNER_EAR_PTS)
    val inEarRLy = FloatArray(INNER_EAR_PTS)
    val inEarRLz = FloatArray(INNER_EAR_PTS)
    val inEarLSx = FloatArray(INNER_EAR_PTS)
    val inEarLSy = FloatArray(INNER_EAR_PTS)
    val inEarRSx = FloatArray(INNER_EAR_PTS)
    val inEarRSy = FloatArray(INNER_EAR_PTS)

    // Posisi pusat mikrofon telinga (concha) & kedalaman hasil proyeksi
    var earLMicX = 0f
    var earLMicY = 0f
    var earLMicZ = 0f
    var earLPersp = 1f
    var earRMicX = 0f
    var earRMicY = 0f
    var earRMicZ = 0f
    var earRPersp = 1f

    // Kontur landmark wajah 3D (alis/visor + batang-ujung hidung)
    val browLx = FloatArray(BROW_PTS)
    val browLy = FloatArray(BROW_PTS)
    val browLz = FloatArray(BROW_PTS)
    val browSx = FloatArray(BROW_PTS)
    val browSy = FloatArray(BROW_PTS)
    val browRnz = FloatArray(BROW_PTS)

    val noseLx = FloatArray(NOSE_PTS)
    val noseLy = FloatArray(NOSE_PTS)
    val noseLz = FloatArray(NOSE_PTS)
    val noseSx = FloatArray(NOSE_PTS)
    val noseSy = FloatArray(NOSE_PTS)
    val noseRnz = FloatArray(NOSE_PTS)

    // Tabel trigonometri & buffer cincin gelombang bola 3D (reused untuk semua cincin)
    val ringAngle = FloatArray(RING_PTS)
    val ringCos = FloatArray(RING_PTS)
    val ringSin = FloatArray(RING_PTS)
    val ringSx = FloatArray(RING_PTS)
    val ringSy = FloatArray(RING_PTS)
    val ringRz = FloatArray(RING_PTS)

    // Path reusable (0 alloc di DrawScope)
    val bustSilhouettePath = Path()
    val headSilhouettePath = Path()
    val earPath = Path()
    val innerEarPath = Path()
    val browPath = Path()
    val nosePath = Path()
    val meshPath = Path()
    val wavePath = Path()
    val waveCrestPath = Path()
    val crossfeedLRPath = Path()
    val crossfeedRLPath = Path()

    // Scratch output kecil untuk proyeksi satu titik (0 alloc)
    val tmpPoint = FloatArray(4) // [sx, sy, rz, persp]

    // Konstanta hasil proyeksi posisi kepala
    var headTopY = 0f
    var headBotY = 0f
    var headCenterSx = 0f
    var headCenterSy = 0f
    var bustTopY = 0f
    var bustBotY = 0f

    init {
        buildHeadMesh()
        buildBustMesh()
        buildEarAndFaceLandmarks()
        for (i in 0 until RING_PTS) {
            val a = (i.toFloat() / RING_SEGS) * TWO_PI
            ringAngle[i] = a
            ringCos[i] = cos(a)
            ringSin[i] = sin(a)
        }
    }

    private fun gauss(x: Float, center: Float, width: Float): Float {
        val d = (x - center) / width
        return exp(-(d * d))
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun evalHeadSurface(lat: Float, u: Float, out: FloatArray) {
        val sinLat = sin(lat)
        val cosLat = cos(lat)
        val cosU = cos(u)
        val sinU = sin(u)
        val uFront = if (u > PI.toFloat()) u - TWO_PI else u
        val absU = abs(uFront)
        val frontMask = max(0f, cosU)
        val backMask = max(0f, -cosU)

        // Ketinggian anatomis kranium (-Y atas, +Y bawah)
        val chinDrop = frontMask * frontMask * gauss(lat, 0.78f, 0.34f) * 0.11f
        val y = sinLat * 0.88f - 0.16f + chinDrop

        // Lebar kepala: pelipis sedikit penuh, rahang & dagu meruncing halus ke bawah
        val templeFull = gauss(lat, -0.26f, 0.44f) * 0.055f
        val jawTaper = 1f - 0.31f * smoothstep(0.06f, 1.08f, lat)
        val cheekBone = gauss(absU, 0.62f, 0.28f) * gauss(lat, 0.15f, 0.22f) * 0.048f
        val x = sinU * ((0.69f * cosLat + templeFull) * jawTaper + cheekBone)

        // Kedalaman depan-belakang (+Z wajah/hidung, -Z oksiput belakang kepala)
        val zBase = cosU * (0.83f * cosLat)
        val occiputFull = backMask * gauss(lat, -0.18f, 0.46f) * 0.10f
        val napeTuck = backMask * smoothstep(0.32f, 1.05f, lat) * 0.15f

        val browRidge = frontMask * frontMask * gauss(lat, -0.16f, 0.11f) * 0.050f
        val eyeRecess = gauss(absU, 0.35f, 0.18f) * gauss(lat, -0.02f, 0.11f) * 0.062f * frontMask
        val noseWidth = gauss(uFront, 0f, 0.17f)
        val noseTip = gauss(lat, 0.16f, 0.10f) * 0.25f
        val noseBridge = gauss(lat, 0.01f, 0.14f) * 0.135f
        val noseBump = noseWidth * (noseTip + noseBridge) * frontMask
        val lipBump = gauss(uFront, 0f, 0.24f) * gauss(lat, 0.40f, 0.085f) * 0.055f * frontMask
        val chinBump = gauss(uFront, 0f, 0.34f) * gauss(lat, 0.68f, 0.16f) * 0.095f * frontMask

        val z = zBase + browRidge - eyeRecess + noseBump + lipBump + chinBump - occiputFull + napeTuck
        out[0] = x
        out[1] = y
        out[2] = z
    }

    private fun buildHeadMesh() {
        val p0 = FloatArray(3)
        val pu = FloatArray(3)
        val pv = FloatArray(3)
        val eps = 0.015f
        val latMin = -(PI.toFloat() * 0.5f) + 0.06f
        val latMax = (PI.toFloat() * 0.5f) - 0.06f

        for (r in 0 until HEAD_RINGS) {
            val v = r.toFloat() / (HEAD_RINGS - 1)
            val lat = latMin + v * (latMax - latMin)
            for (s in 0 until HEAD_SLICES) {
                val u = (s.toFloat() / HEAD_SLICES) * TWO_PI
                val idx = r * HEAD_SLICES + s
                evalHeadSurface(lat, u, p0)
                headLx[idx] = p0[0]
                headLy[idx] = p0[1]
                headLz[idx] = p0[2]

                // Normal permukaan keluar via diferensial hingga (finite difference)
                evalHeadSurface(lat, u + eps, pu)
                evalHeadSurface((lat + eps).coerceAtMost(latMax + 0.03f), u, pv)
                val dux = pu[0] - p0[0]
                val duy = pu[1] - p0[1]
                val duz = pu[2] - p0[2]
                val dvx = pv[0] - p0[0]
                val dvy = pv[1] - p0[1]
                val dvz = pv[2] - p0[2]
                var nx = duy * dvz - duz * dvy
                var ny = duz * dvx - dux * dvz
                var nz = dux * dvy - duy * dvx
                // Pastikan arah normal selalu keluar dari pusat kepala (0, -0.16, 0)
                val dotOut = nx * p0[0] + ny * (p0[1] + 0.16f) + nz * p0[2]
                if (dotOut < 0f) {
                    nx = -nx
                    ny = -ny
                    nz = -nz
                }
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
                headNx[idx] = nx / len
                headNy[idx] = ny / len
                headNz[idx] = nz / len
            }
        }
    }

    private fun evalBustSurface(t: Float, u: Float, out: FloatArray) {
        val sinU = sin(u)
        val cosU = cos(u)
        // Leher meruncing halus (t = 0..0.42) -> flare bahu acoustic bust (t = 0.42..0.86) -> alas pedestal (0.86..1.0)
        val flare = smoothstep(0.36f, 0.84f, t)
        val baseBevel = smoothstep(0.86f, 1.0f, t)
        val rx = (0.33f + 0.04f * t + flare * 0.72f) * (1f - 0.05f * baseBevel)
        val rz = (0.35f + 0.03f * t + flare * 0.20f) * (1f - 0.04f * baseBevel)
        val shoulderSlope = flare * sinU * sinU * 0.09f
        val y = 0.44f + t * 0.68f + shoulderSlope
        val zCenter = -0.07f * (1f - flare * 0.45f)
        out[0] = sinU * rx
        out[1] = y
        out[2] = zCenter + cosU * rz
    }

    private fun buildBustMesh() {
        val p0 = FloatArray(3)
        val pu = FloatArray(3)
        val pv = FloatArray(3)
        val eps = 0.02f

        for (r in 0 until BUST_RINGS) {
            val t = r.toFloat() / (BUST_RINGS - 1)
            for (s in 0 until BUST_SLICES) {
                val u = (s.toFloat() / BUST_SLICES) * TWO_PI
                val idx = r * BUST_SLICES + s
                evalBustSurface(t, u, p0)
                bustLx[idx] = p0[0]
                bustLy[idx] = p0[1]
                bustLz[idx] = p0[2]

                evalBustSurface(t, u + eps, pu)
                evalBustSurface((t + eps).coerceAtMost(1.02f), u, pv)
                val dux = pu[0] - p0[0]
                val duy = pu[1] - p0[1]
                val duz = pu[2] - p0[2]
                val dvx = pv[0] - p0[0]
                val dvy = pv[1] - p0[1]
                val dvz = pv[2] - p0[2]
                var nx = duy * dvz - duz * dvy
                var ny = duz * dvx - dux * dvz
                var nz = dux * dvy - duy * dvx
                val dotOut = nx * p0[0] + nz * (p0[2] + 0.05f)
                if (dotOut < 0f) {
                    nx = -nx
                    ny = -ny
                    nz = -nz
                }
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
                bustNx[idx] = nx / len
                bustNy[idx] = ny / len
                bustNz[idx] = nz / len
            }
        }
    }

    private fun buildEarAndFaceLandmarks() {
        // Kontur helix C telinga anatomis dalam bidang YZ (ez > 0 depan, ez < 0 belakang; ey < 0 atas)
        val earZ = floatArrayOf(
            0.06f, 0.02f, -0.05f, -0.14f, -0.21f, -0.22f, -0.19f,
            -0.14f, -0.07f, 0.00f, 0.06f, 0.09f, 0.09f, 0.07f,
        )
        val earY = floatArrayOf(
            -0.21f, -0.29f, -0.32f, -0.28f, -0.17f, -0.03f, 0.11f,
            0.21f, 0.26f, 0.25f, 0.19f, 0.09f, -0.03f, -0.13f,
        )
        for (i in 0 until EAR_PTS) {
            val ez = earZ[i]
            val ey = earY[i] - 0.04f
            // Bagian helix belakang membuka sedikit keluar seperti pinna manusia asli
            val flareOut = ((-ez + 0.09f) / 0.31f).coerceIn(0f, 1f)
            val ex = 0.67f + flareOut * 0.17f
            val zWorld = ez - 0.06f
            earLLx[i] = -ex
            earLLy[i] = ey
            earLLz[i] = zWorld
            earRLx[i] = ex
            earRLy[i] = ey
            earRLz[i] = zWorld
        }

        // Antihelix dalam (lekukan akustik concha)
        val inZ = floatArrayOf(0.02f, -0.04f, -0.11f, -0.14f, -0.12f, -0.07f, -0.01f, 0.03f)
        val inY = floatArrayOf(-0.14f, -0.19f, -0.14f, -0.03f, 0.07f, 0.14f, 0.13f, 0.06f)
        for (i in 0 until INNER_EAR_PTS) {
            val ez = inZ[i]
            val ey = inY[i] - 0.04f
            val flareOut = ((-ez + 0.06f) / 0.24f).coerceIn(0f, 1f)
            val ex = 0.70f + flareOut * 0.10f
            val zWorld = ez - 0.06f
            inEarLLx[i] = -ex
            inEarLLy[i] = ey
            inEarLLz[i] = zWorld
            inEarRLx[i] = ex
            inEarRLy[i] = ey
            inEarRLz[i] = zWorld
        }

        // Garis alis / visor wajah 3D (halus, membantu arah hadap wajah terbaca seketika)
        val p = FloatArray(3)
        for (i in 0 until BROW_PTS) {
            val f = (i.toFloat() / (BROW_PTS - 1)) * 2f - 1f
            val u = f * 0.56f
            val uNorm = if (u < 0f) u + TWO_PI else u
            val lat = -0.15f + 0.035f * f * f
            evalHeadSurface(lat, uNorm, p)
            browLx[i] = p[0] * 1.015f
            browLy[i] = p[1]
            browLz[i] = p[2] * 1.015f
        }

        // Garis punggung & ujung hidung 3D (bridge -> tip -> philtrum)
        for (i in 0 until NOSE_PTS) {
            val f = i.toFloat() / (NOSE_PTS - 1)
            val lat = -0.14f + f * 0.42f
            evalHeadSurface(lat, 0f, p)
            noseLx[i] = p[0]
            noseLy[i] = p[1]
            noseLz[i] = p[2] + 0.012f
        }
    }

    fun projectSingle(
        lx: Float,
        ly: Float,
        lz: Float,
        cosY: Float,
        sinY: Float,
        cosX: Float,
        sinX: Float,
        cx: Float,
        cy: Float,
        scale: Float,
    ) {
        val rx = lx * cosY + lz * sinY
        val rz1 = -lx * sinY + lz * cosY
        val ry = ly * cosX + rz1 * sinX
        val rz = -ly * sinX + rz1 * cosX
        val persp = CAM_DIST / (CAM_DIST - rz).coerceAtLeast(0.8f)
        tmpPoint[0] = cx + rx * scale * persp
        tmpPoint[1] = cy + ry * scale * persp
        tmpPoint[2] = rz
        tmpPoint[3] = persp
    }

    fun projectDummyBust(
        yaw: Float,
        headPitch: Float,
        cx: Float,
        cy: Float,
        scale: Float,
    ) {
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosX = cos(headPitch)
        val sinX = sin(headPitch)

        // Pusat kepala untuk referensi shading
        projectSingle(0f, -0.16f, 0f, cosY, sinY, cosX, sinX, cx, cy, scale)
        headCenterSx = tmpPoint[0]
        headCenterSy = tmpPoint[1]

        // 1. Proyeksi mesh kepala + ekstrak siluet kiri/kanan per cincin
        var topX = cx
        var topY = Float.MAX_VALUE
        var botX = cx
        var botY = -Float.MAX_VALUE

        for (r in 0 until HEAD_RINGS) {
            val base = r * HEAD_SLICES
            var minX = Float.MAX_VALUE
            var minY = cy
            var maxX = -Float.MAX_VALUE
            var maxY = cy
            for (s in 0 until HEAD_SLICES) {
                val i = base + s
                val lx = headLx[i]
                val ly = headLy[i]
                val lz = headLz[i]
                val rx = lx * cosY + lz * sinY
                val rz1 = -lx * sinY + lz * cosY
                val ry = ly * cosX + rz1 * sinX
                val rz = -ly * sinX + rz1 * cosX
                val persp = CAM_DIST / (CAM_DIST - rz).coerceAtLeast(0.8f)
                val sx = cx + rx * scale * persp
                val sy = cy + ry * scale * persp
                headSx[i] = sx
                headSy[i] = sy
                headRz[i] = rz

                // Rotasi komponen Z dari normal untuk back-face culling & shading
                val nrz1 = -headNx[i] * sinY + headNz[i] * cosY
                headRnz[i] = -headNy[i] * sinX + nrz1 * cosX

                if (sx < minX) {
                    minX = sx
                    minY = sy
                }
                if (sx > maxX) {
                    maxX = sx
                    maxY = sy
                }
                if (r <= 3 && sy < topY) {
                    topY = sy
                    topX = sx
                }
                if (r >= HEAD_RINGS - 4 && sy > botY) {
                    botY = sy
                    botX = sx
                }
            }
            silLeftX[r] = minX
            silLeftY[r] = minY
            silRightX[r] = maxX
            silRightY[r] = maxY
        }
        headTopY = topY
        headBotY = botY

        // Bangun Path siluet kepala mulus tanpa celah antar-poligon (monotonik anti self-intersect)
        headSilhouettePath.reset()
        headSilhouettePath.moveTo(topX, topY)
        var lastY = topY
        for (r in 1 until HEAD_RINGS - 1) {
            val ry = silRightY[r]
            if (ry > lastY + 0.25f && ry < botY - 0.25f) {
                headSilhouettePath.lineTo(silRightX[r], ry)
                lastY = ry
            }
        }
        headSilhouettePath.lineTo(botX, botY)
        lastY = botY
        for (r in HEAD_RINGS - 2 downTo 1) {
            val ly = silLeftY[r]
            if (ly < lastY - 0.25f && ly > topY + 0.25f) {
                headSilhouettePath.lineTo(silLeftX[r], ly)
                lastY = ly
            }
        }
        headSilhouettePath.close()

        // 2. Proyeksi mesh leher & bahu studio + siluet alas pedestal melengkung 3D
        bustTopY = Float.MAX_VALUE
        bustBotY = -Float.MAX_VALUE
        for (r in 0 until BUST_RINGS) {
            val base = r * BUST_SLICES
            var minX = Float.MAX_VALUE
            var minY = cy
            var minS = 0
            var maxX = -Float.MAX_VALUE
            var maxY = cy
            var maxS = 0
            for (s in 0 until BUST_SLICES) {
                val i = base + s
                val lx = bustLx[i]
                val ly = bustLy[i]
                val lz = bustLz[i]
                val rx = lx * cosY + lz * sinY
                val rz1 = -lx * sinY + lz * cosY
                val ry = ly * cosX + rz1 * sinX
                val rz = -ly * sinX + rz1 * cosX
                val persp = CAM_DIST / (CAM_DIST - rz).coerceAtLeast(0.8f)
                val sx = cx + rx * scale * persp
                val sy = cy + ry * scale * persp
                bustSx[i] = sx
                bustSy[i] = sy
                bustRz[i] = rz

                val nrz1 = -bustNx[i] * sinY + bustNz[i] * cosY
                bustRnz[i] = -bustNy[i] * sinX + nrz1 * cosX

                if (sx < minX) {
                    minX = sx
                    minY = sy
                    minS = s
                }
                if (sx > maxX) {
                    maxX = sx
                    maxY = sy
                    maxS = s
                }
                if (sy < bustTopY) bustTopY = sy
                if (sy > bustBotY) bustBotY = sy
            }
            bustSilLeftX[r] = minX
            bustSilLeftY[r] = minY
            bustSilRightX[r] = maxX
            bustSilRightY[r] = maxY
            if (r == BUST_RINGS - 1) {
                bustBottomLeftIdx = minS
                bustBottomRightIdx = maxS
            }
        }

        // Siluet leher + bahu dengan busur alas pedestal depan 3D yang mulus
        bustSilhouettePath.reset()
        bustSilhouettePath.moveTo(bustSilLeftX[0], bustSilLeftY[0])
        bustSilhouettePath.lineTo(bustSilRightX[0], bustSilRightY[0])
        for (r in 1 until BUST_RINGS) {
            bustSilhouettePath.lineTo(bustSilRightX[r], bustSilRightY[r])
        }
        val botBase = (BUST_RINGS - 1) * BUST_SLICES
        var sWalk = bustBottomRightIdx
        var steps = 0
        while (sWalk != bustBottomLeftIdx && steps <= BUST_SLICES) {
            sWalk = (sWalk - 1 + BUST_SLICES) % BUST_SLICES
            bustSilhouettePath.lineTo(bustSx[botBase + sWalk], bustSy[botBase + sWalk])
            steps++
        }
        for (r in BUST_RINGS - 2 downTo 1) {
            bustSilhouettePath.lineTo(bustSilLeftX[r], bustSilLeftY[r])
        }
        bustSilhouettePath.close()

        // 3. Proyeksi pinna telinga L/R + titik pickup mikrofon concha
        for (i in 0 until EAR_PTS) {
            projectSingle(earLLx[i], earLLy[i], earLLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            earLSx[i] = tmpPoint[0]
            earLSy[i] = tmpPoint[1]
            earLRz[i] = tmpPoint[2]

            projectSingle(earRLx[i], earRLy[i], earRLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            earRSx[i] = tmpPoint[0]
            earRSy[i] = tmpPoint[1]
            earRRz[i] = tmpPoint[2]
        }
        for (i in 0 until INNER_EAR_PTS) {
            projectSingle(inEarLLx[i], inEarLLy[i], inEarLLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            inEarLSx[i] = tmpPoint[0]
            inEarLSy[i] = tmpPoint[1]

            projectSingle(inEarRLx[i], inEarRLy[i], inEarRLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            inEarRSx[i] = tmpPoint[0]
            inEarRSy[i] = tmpPoint[1]
        }
        projectSingle(-0.74f, -0.05f, -0.08f, cosY, sinY, cosX, sinX, cx, cy, scale)
        earLMicX = tmpPoint[0]
        earLMicY = tmpPoint[1]
        earLMicZ = tmpPoint[2]
        earLPersp = tmpPoint[3]

        projectSingle(0.74f, -0.05f, -0.08f, cosY, sinY, cosX, sinX, cx, cy, scale)
        earRMicX = tmpPoint[0]
        earRMicY = tmpPoint[1]
        earRMicZ = tmpPoint[2]
        earRPersp = tmpPoint[3]

        // 4. Proyeksi landmark alis & hidung
        for (i in 0 until BROW_PTS) {
            projectSingle(browLx[i], browLy[i], browLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            browSx[i] = tmpPoint[0]
            browSy[i] = tmpPoint[1]
            // Normal arah wajah (+Z lokal) terotasi
            val nrz1 = -browLx[i] * sinY + browLz[i] * cosY
            browRnz[i] = -browLy[i] * sinX + nrz1 * cosX
        }
        for (i in 0 until NOSE_PTS) {
            projectSingle(noseLx[i], noseLy[i], noseLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            noseSx[i] = tmpPoint[0]
            noseSy[i] = tmpPoint[1]
            val nrz1 = -noseLx[i] * sinY + noseLz[i] * cosY
            noseRnz[i] = -noseLy[i] * sinX + nrz1 * cosX
        }
    }

    fun projectSphereRing(
        radius: Float,
        yOffset: Float,
        tiltZ: Float,
        spinY: Float,
        camTilt: Float,
        rippleAmp: Float,
        rippleFreq: Float,
        ripplePhase: Float,
        cx: Float,
        cy: Float,
        scale: Float,
    ) {
        val cosTZ = cos(tiltZ)
        val sinTZ = sin(tiltZ)
        val cosSp = cos(spinY)
        val sinSp = sin(spinY)
        val cosCam = cos(camTilt)
        val sinCam = sin(camTilt)

        for (i in 0 until RING_PTS) {
            val rMod = if (rippleAmp > 0.0005f) {
                radius * (1f + rippleAmp * sin(rippleFreq * ringAngle[i] + ripplePhase))
            } else {
                radius
            }
            val x0 = rMod * ringCos[i]
            val z0 = rMod * ringSin[i]
            val y0 = yOffset

            // 1. Miringkan bidang cincin di sumbu Z (membentuk cangkang meridian 3D)
            val x1 = x0 * cosTZ - y0 * sinTZ
            val y1 = x0 * sinTZ + y0 * cosTZ

            // 2. Presesi/rotasi perlahan mengelilingi sumbu vertikal Y
            val x2 = x1 * cosSp + z0 * sinSp
            val z2 = -x1 * sinSp + z0 * cosSp

            // 3. Kemiringan kamera panggung (sama persis dengan kamera dummy head)
            val ry = y1 * cosCam + z2 * sinCam
            val rz = -y1 * sinCam + z2 * cosCam

            val persp = CAM_DIST / (CAM_DIST - rz).coerceAtLeast(0.8f)
            ringSx[i] = cx + x2 * scale * persp
            ringSy[i] = cy + ry * scale * persp
            ringRz[i] = rz
        }
    }
}

private fun wrapAngleRad(angle: Float): Float {
    val twoPi = DummyHead3DScratch.TWO_PI
    var a = angle % twoPi
    if (a > PI.toFloat()) a -= twoPi
    if (a < -PI.toFloat()) a += twoPi
    return a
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

    val scratch = remember { DummyHead3DScratch() }
    val density = LocalDensity.current
    val crossfeedIntervals = remember(density) {
        val d = with(density) { 5.dp.toPx() }
        floatArrayOf(d, d)
    }
    val lastBucket = remember { intArrayOf((config.speakerAngleDeg / 5f).roundToInt()) }

    val maxAngleDeg = if (isHrtf) 75f else 60f
    val canDragSpeakers = config.enabled && isSpeakerOrHrtf

    val degLabel = config.speakerAngleDeg.roundToInt()
    val elLabel = config.hrtfElevationDeg.roundToInt()
    val elSignStr = if (elLabel > 0) "+$elLabel°" else "$elLabel°"
    val statusBadge = when {
        !config.enabled -> mupaTr(id = "Spatial · OFF", en = "Spatial · OFF", zh = "空间音频 · 关闭")
        isHrtf -> mupaTr(
            id = "HRTF 3D · ±$degLabel° · $elSignStr",
            en = "HRTF 3D · ±$degLabel° · $elSignStr",
            zh = "HRTF 3D · ±$degLabel° · $elSignStr",
        )
        config.mode == MupaSpatialMode.VIRTUAL_SPEAKERS -> mupaTr(
            id = "Speaker · ±$degLabel°",
            en = "Speakers · ±$degLabel°",
            zh = "虚拟音箱 · ±$degLabel°",
        )
        config.mode == MupaSpatialMode.CROSSFEED -> "Crossfeed · BS2B"
        else -> mupaTr(id = "Mono · Center", en = "Mono · Center", zh = "单声道 · 居中")
    }

    FxStageBox(
        modifier = modifier.pointerInput(canDragSpeakers, maxAngleDeg) {
            if (!canDragSpeakers) return@pointerInput
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    val halfW = (size.width * 0.44f).coerceAtLeast(1f)
                    val dx = abs(change.position.x - size.width * 0.5f)
                    val norm = (dx / halfW).coerceIn(0f, 1f)
                    val deg = (10f + norm * (maxAngleDeg - 10f)).coerceIn(10f, maxAngleDeg)
                    val bucket = (deg / 5f).roundToInt()
                    if (bucket != lastBucket[0]) {
                        lastBucket[0] = bucket
                        haptics.tick()
                    }
                    latestOnAngle(deg)
                },
            )
        },
        height = 192.dp,
        hint = if (canDragSpeakers) {
            mupaTr(
                id = "Geser ↔ atur sudut speaker",
                en = "Drag ↔ adjust speaker angle",
                zh = "左右拖动调节音箱夹角",
            )
        } else null,
    ) {
        FxStageCanvas(animate = config.enabled) { clock ->
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@FxStageCanvas

            val cx = w * 0.5f
            val cy = h * 0.505f
            val unitScale = min(w * 0.195f, h * 0.210f).coerceAtLeast(16f)
            val pulse = clock.beatPulse
            val liveLevel = clock.liveLevel
            val t = clock.timeSec
            val dt = clock.dtSec

            val activeStereo = animOn * (1f - animMono)
            val speakerAmt = activeStereo * animSpeakers
            val crossfeedAmt = activeStereo * (1f - animSpeakers)
            val monoAmt = animOn * animMono
            val insideAmt = 1f - animOn
            val elevNorm = (animElevation / 45f).coerceIn(-0.67f, 1.0f)

            // Rotasi 3D otomatis sinematik 360° pada HRTF aktif; sway halus pada mode lain; diam 0% CPU saat OFF
            if (dt > 0f) {
                if (latestConfig.enabled && latestConfig.mode == MupaSpatialMode.HRTF) {
                    scratch.orbitYaw = wrapAngleRad(scratch.orbitYaw + dt * 0.42f)
                } else if (latestConfig.enabled) {
                    val targetYaw = sin(t * 0.85f) * 0.14f
                    val delta = wrapAngleRad(targetYaw - scratch.orbitYaw)
                    scratch.orbitYaw = wrapAngleRad(scratch.orbitYaw + delta * (1f - exp(-dt * 4.5f)))
                }
            }

            // Kamera panggung agak miring ke bawah agar cincin bola suara tampil elips 3D lega
            val camTilt = (0.28f - elevNorm * animHrtf * 0.08f).coerceIn(0.16f, 0.36f)
            // Kepala dummy mendongak/menunduk halus mengikuti hrtfElevationDeg (-30°..+45°)
            val headPitch = (camTilt - elevNorm * animHrtf * 0.22f).coerceIn(-0.14f, 0.42f)

            // Proyeksi seluruh geometri 3D dummy head + bahu + telinga + wajah (0 alloc)
            scratch.projectDummyBust(
                yaw = scratch.orbitYaw,
                headPitch = headPitch,
                cx = cx,
                cy = cy,
                scale = unitScale,
            )

            // Posisi 3D Speaker Virtual L & R di orbit bola suara (sesuai speakerAngleDeg & hrtfElevationDeg)
            val spOrbitR = 2.04f
            val elevRad = (animElevation * animHrtf) * PI.toFloat() / 180f
            val spAzDeg = 22f + ((animAngle - 10f).coerceIn(0f, 65f) / 65f) * 76f
            val spAzRad = spAzDeg * PI.toFloat() / 180f
            val cosEl = cos(elevRad)
            val spLocalX = spOrbitR * cosEl * sin(spAzRad)
            val spLocalY = -spOrbitR * sin(elevRad)
            val spLocalZ = -spOrbitR * cosEl * cos(spAzRad)

            val cosCam = cos(camTilt)
            val sinCam = sin(camTilt)
            scratch.projectSingle(-spLocalX, spLocalY, spLocalZ, 1f, 0f, cosCam, sinCam, cx, cy, unitScale)
            val spL = Offset(scratch.tmpPoint[0], scratch.tmpPoint[1])
            val spLRz = scratch.tmpPoint[2]
            val spLPersp = scratch.tmpPoint[3]

            scratch.projectSingle(spLocalX, spLocalY, spLocalZ, 1f, 0f, cosCam, sinCam, cx, cy, unitScale)
            val spR = Offset(scratch.tmpPoint[0], scratch.tmpPoint[1])
            val spRRz = scratch.tmpPoint[2]
            val spRPersp = scratch.tmpPoint[3]

            val sphereVisualR = (2.06f * unitScale).coerceAtLeast(1f)
            val sphereIntensity = max(animOn, 0.24f)
            val rippleAmp = (0.015f + 0.044f * pulse + 0.022f * liveLevel) * animOn
            val elevTint = if (elevNorm >= 0f) accent else LeftChannelColor

            // =================================================================
            // LAPISAN 1 — GELOMBANG BOLA SUARA BELAKANG (z < 0, di belakang dummy)
            // =================================================================
            val chamberGlowR = (sphereVisualR * (1.12f + 0.06f * pulse * animOn)).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        elevTint.copy(alpha = (0.11f + 0.09f * pulse) * animOn + 0.04f),
                        LeftChannelColor.copy(alpha = 0.04f * activeStereo),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = chamberGlowR,
                ),
                radius = chamberGlowR,
                center = Offset(cx, cy),
            )

            // Batas cangkang kaca bola suara luar yang halus
            drawCircle(
                color = ink.copy(alpha = 0.07f + 0.06f * animOn),
                radius = sphereVisualR,
                center = Offset(cx, cy),
                style = Stroke(width = 0.85.dp.toPx()),
            )

            // Cincin gelombang bola 3D — SISI BELAKANG (z < 0)
            drawSoundSphereShellLayer(
                scratch = scratch,
                drawFrontHalf = false,
                cx = cx,
                cy = cy,
                unitScale = unitScale,
                camTilt = camTilt,
                timeSec = t,
                beatPulse = pulse,
                rippleAmp = rippleAmp,
                animOn = animOn,
                activeStereo = activeStereo,
                animHrtf = animHrtf,
                monoAmt = monoAmt,
                elevRad = elevRad,
                accent = accent,
                elevTint = elevTint,
                ink = ink,
                sphereIntensity = sphereIntensity,
            )

            // Bayangan melayang lembut di bawah alas bahu dummy head
            val shadowCx = scratch.headCenterSx
            val shadowCy = scratch.bustBotY + 5.dp.toPx()
            val shadowR = (1.10f * unitScale).coerceAtLeast(1f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.56f), Color.Transparent),
                    center = Offset(shadowCx, shadowCy),
                    radius = shadowR,
                ),
                topLeft = Offset(shadowCx - shadowR, shadowCy - shadowR * 0.26f),
                size = Size(shadowR * 2f, shadowR * 0.52f),
            )

            // =================================================================
            // LAPISAN 2 — SPEAKER BELAKANG + KEPALA DUMMY 3D (NEUMANN KU-100)
            // =================================================================
            val earLPos = Offset(scratch.earLMicX, scratch.earLMicY)
            val earRPos = Offset(scratch.earRMicX, scratch.earRMicY)
            val headTarget = Offset(scratch.headCenterSx, scratch.headCenterSy)

            if (speakerAmt > 0.02f) {
                if (spLRz < 0f) {
                    draw3DStudioSpeaker(spL, headTarget, LeftChannelColor, speakerAmt, pulse, spLPersp)
                }
                if (spRRz < 0f) {
                    draw3DStudioSpeaker(spR, headTarget, RightChannelColor, speakerAmt, pulse, spRPersp)
                }
                // Sinar akustik langsung (ipsilateral terang) vs head-shadowed (kontralateral redup)
                drawFlowDots(spL, earLPos, LeftChannelColor.copy(alpha = 0.72f * speakerAmt), t, 0.90f)
                drawFlowDots(spL, earRPos, LeftChannelColor.copy(alpha = 0.18f * speakerAmt), t - 0.10f, 0.52f)
                drawFlowDots(spR, earRPos, RightChannelColor.copy(alpha = 0.72f * speakerAmt), t, 0.90f)
                drawFlowDots(spR, earLPos, RightChannelColor.copy(alpha = 0.18f * speakerAmt), t - 0.10f, 0.52f)
            }

            // 2a. Leher & Bahu Studio Acoustic Bust (3D shaded + wireframe collar)
            draw3DDummyNeckAndShoulders(
                scratch = scratch,
                unitScale = unitScale,
                ink = ink,
                accent = accent,
                activeStereo = activeStereo,
                pulse = pulse,
            )

            // 2b. Telinga belakang (yang sedang membelakangi kamera, teroklusi sebagian oleh kepala)
            if (scratch.earLMicZ < 0f) {
                draw3DPinnaEar(scratch, isLeft = true, color = LeftChannelColor, ink = ink, activeStereo = activeStereo, pulse = pulse)
            }
            if (scratch.earRMicZ < 0f) {
                draw3DPinnaEar(scratch, isLeft = false, color = RightChannelColor, ink = ink, activeStereo = activeStereo, pulse = pulse)
            }

            // 2c. Kranium, Wajah, Hidung & Rahang Kepala Dummy 3D
            draw3DDummyHeadShell(
                scratch = scratch,
                unitScale = unitScale,
                ink = ink,
                accent = accent,
                activeStereo = activeStereo,
                elevNorm = elevNorm * animHrtf,
                pulse = pulse,
            )

            // 2d. Telinga depan (tampil penuh dengan pickup mikrofon binaural berpendar)
            if (scratch.earLMicZ >= 0f) {
                draw3DPinnaEar(scratch, isLeft = true, color = LeftChannelColor, ink = ink, activeStereo = activeStereo, pulse = pulse)
            }
            if (scratch.earRMicZ >= 0f) {
                draw3DPinnaEar(scratch, isLeft = false, color = RightChannelColor, ink = ink, activeStereo = activeStereo, pulse = pulse)
            }

            // Mode Mono: energi suara menyatu di inti pusat kepala
            if (monoAmt > 0.02f) {
                val monoGlowR = (16.dp.toPx() + 4.dp.toPx() * pulse).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.46f * monoAmt), Color.Transparent),
                        center = headTarget,
                        radius = monoGlowR,
                    ),
                    radius = monoGlowR,
                    center = headTarget,
                )
                drawCircle(
                    color = ink.copy(alpha = 0.90f * monoAmt),
                    radius = 4.6.dp.toPx() + 1.8.dp.toPx() * pulse,
                    center = headTarget,
                )
            }

            // Mode OFF: indikator kanal telinga dalam lembut
            if (insideAmt > 0.02f) {
                drawCircle(
                    color = LeftChannelColor.copy(alpha = 0.56f * insideAmt),
                    radius = 3.2.dp.toPx(),
                    center = earLPos,
                )
                drawCircle(
                    color = RightChannelColor.copy(alpha = 0.56f * insideAmt),
                    radius = 3.2.dp.toPx(),
                    center = earRPos,
                )
            }

            // Mode Crossfeed BS2B: lengkung inter-aural antar pinna 3D L <-> R
            if (crossfeedAmt > 0.02f) {
                val cur = latestConfig
                val strength = (1f - (cur.feedDb - 1.5f) / 11f).coerceIn(0.22f, 1f)
                val lift = unitScale * 1.48f
                val dash = PathEffect.dashPathEffect(crossfeedIntervals, -t * 36.dp.toPx())
                scratch.crossfeedLRPath.reset()
                scratch.crossfeedLRPath.moveTo(earLPos.x, earLPos.y - 3.dp.toPx())
                scratch.crossfeedLRPath.cubicTo(
                    earLPos.x, earLPos.y - lift,
                    earRPos.x, earRPos.y - lift,
                    earRPos.x, earRPos.y - 3.dp.toPx(),
                )
                scratch.crossfeedRLPath.reset()
                scratch.crossfeedRLPath.moveTo(earRPos.x, earRPos.y - 3.dp.toPx())
                scratch.crossfeedRLPath.cubicTo(
                    earRPos.x, earRPos.y - lift * 0.78f,
                    earLPos.x, earLPos.y - lift * 0.78f,
                    earLPos.x, earLPos.y - 3.dp.toPx(),
                )
                drawPath(
                    path = scratch.crossfeedLRPath,
                    color = LeftChannelColor.copy(alpha = 0.70f * crossfeedAmt * strength),
                    style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash),
                )
                drawPath(
                    path = scratch.crossfeedRLPath,
                    color = RightChannelColor.copy(alpha = 0.58f * crossfeedAmt * strength),
                    style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash),
                )
                drawCircle(
                    color = LeftChannelColor.copy(alpha = 0.86f * crossfeedAmt),
                    radius = 4.2.dp.toPx() + 1.5.dp.toPx() * pulse,
                    center = Offset(earLPos.x - 10.dp.toPx(), earLPos.y),
                )
                drawCircle(
                    color = RightChannelColor.copy(alpha = 0.86f * crossfeedAmt),
                    radius = 4.2.dp.toPx() + 1.5.dp.toPx() * pulse,
                    center = Offset(earRPos.x + 10.dp.toPx(), earRPos.y),
                )
            }

            // =================================================================
            // LAPISAN 3 — GELOMBANG BOLA SUARA DEPAN (z >= 0) & SPEAKER DEPAN
            //             Melintas DI DEPAN kepala dummy -> efek dummy di dalam bola!
            // =================================================================
            drawSoundSphereShellLayer(
                scratch = scratch,
                drawFrontHalf = true,
                cx = cx,
                cy = cy,
                unitScale = unitScale,
                camTilt = camTilt,
                timeSec = t,
                beatPulse = pulse,
                rippleAmp = rippleAmp,
                animOn = animOn,
                activeStereo = activeStereo,
                animHrtf = animHrtf,
                monoAmt = monoAmt,
                elevRad = elevRad,
                accent = accent,
                elevTint = elevTint,
                ink = ink,
                sphereIntensity = sphereIntensity,
            )

            // Speaker depan (ketika sudut melebar mendekati ±75° & maju ke z >= 0)
            if (speakerAmt > 0.02f) {
                if (spLRz >= 0f) {
                    draw3DStudioSpeaker(spL, headTarget, LeftChannelColor, speakerAmt, pulse, spLPersp)
                }
                if (spRRz >= 0f) {
                    draw3DStudioSpeaker(spR, headTarget, RightChannelColor, speakerAmt, pulse, spRPersp)
                }
            }

            // Kilau halus permukaan kaca bola suara 3D (atas-kiri & bawah-kanan)
            val orbRectTopLeft = Offset(cx - sphereVisualR, cy - sphereVisualR)
            val orbSize = Size(sphereVisualR * 2f, sphereVisualR * 2f)
            drawArc(
                color = ink.copy(alpha = 0.16f + 0.10f * animOn),
                startAngle = -142f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = orbRectTopLeft,
                size = orbSize,
                style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = elevTint.copy(alpha = 0.14f * animOn + 0.04f),
                startAngle = 32f,
                sweepAngle = 44f,
                useCenter = false,
                topLeft = orbRectTopLeft,
                size = orbSize,
                style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // Badge status pojok kiri atas yang bersih tanpa menutupi bola 3D di tengah
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 8.dp)
                .background(
                    color = Color.Black.copy(alpha = 0.38f),
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = statusBadge,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (config.enabled) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.50f),
            )
        }
    }
}

/**
 * Menggambar seluruh himpunan cangkang gelombang bola suara 3D untuk satu pass kedalaman:
 * - [drawFrontHalf] = false -> hanya segmen belakang (z < 0), melewati DI BELAKANG kepala dummy.
 * - [drawFrontHalf] = true  -> hanya segmen depan (z >= 0), melintas DI DEPAN kepala dummy.
 */
private fun DrawScope.drawSoundSphereShellLayer(
    scratch: DummyHead3DScratch,
    drawFrontHalf: Boolean,
    cx: Float,
    cy: Float,
    unitScale: Float,
    camTilt: Float,
    timeSec: Float,
    beatPulse: Float,
    rippleAmp: Float,
    animOn: Float,
    activeStereo: Float,
    animHrtf: Float,
    monoAmt: Float,
    elevRad: Float,
    accent: Color,
    elevTint: Color,
    ink: Color,
    sphereIntensity: Float,
) {
    // 1. Cincin ekuator akustik utama (stabil, tempat orbit speaker & batas tengah bola)
    scratch.projectSphereRing(
        radius = 2.04f,
        yOffset = 0f,
        tiltZ = 0f,
        spinY = timeSec * 0.16f * animOn,
        camTilt = camTilt,
        rippleAmp = rippleAmp * 0.45f,
        rippleFreq = 4f,
        ripplePhase = timeSec * 3.0f,
        cx = cx,
        cy = cy,
        scale = unitScale,
    )
    drawDepthFilteredRing(
        scratch = scratch,
        drawFrontHalf = drawFrontHalf,
        radius = 2.04f,
        color = if (activeStereo > 0.05f) elevTint else ink,
        baseAlpha = (0.28f + 0.24f * animOn + 0.10f * beatPulse) * sphereIntensity,
        strokeWidth = if (drawFrontHalf) 1.25.dp.toPx() else 0.85.dp.toPx(),
        glowWidth = if (drawFrontHalf) 3.4.dp.toPx() else 0f,
    )

    // 2. Cincin kubah elevasi 3D (bergeser naik/turun di permukaan bola sesuai hrtfElevationDeg)
    if (animHrtf > 0.05f && animOn > 0.05f) {
        val domeR = (2.02f * cos(elevRad)).coerceAtLeast(0.68f)
        val domeY = -2.02f * sin(elevRad)
        scratch.projectSphereRing(
            radius = domeR,
            yOffset = domeY,
            tiltZ = 0f,
            spinY = -timeSec * 0.22f,
            camTilt = camTilt,
            rippleAmp = rippleAmp * 0.65f,
            rippleFreq = 5f,
            ripplePhase = timeSec * 3.8f,
            cx = cx,
            cy = cy,
            scale = unitScale,
        )
        drawDepthFilteredRing(
            scratch = scratch,
            drawFrontHalf = drawFrontHalf,
            radius = domeR,
            color = elevTint,
            baseAlpha = (0.24f + 0.28f * abs(sin(elevRad)) + 0.12f * beatPulse) * animHrtf * animOn,
            strokeWidth = if (drawFrontHalf) 1.20.dp.toPx() else 0.80.dp.toPx(),
            glowWidth = if (drawFrontHalf) 3.0.dp.toPx() else 0f,
        )
    }

    // 3. Dua cincin meridian miring 3D (Left Cyan +54° & Right Rose -54°) membentuk bola suara penuh
    val meridianAlpha = (0.14f + 0.34f * activeStereo + 0.12f * beatPulse * activeStereo) * sphereIntensity
    val leftTilt = 0.94f + 0.10f * animHrtf
    scratch.projectSphereRing(
        radius = 1.98f,
        yOffset = 0f,
        tiltZ = leftTilt,
        spinY = timeSec * 0.24f * animOn + 0.35f,
        camTilt = camTilt,
        rippleAmp = rippleAmp * 0.72f,
        rippleFreq = 6f,
        ripplePhase = timeSec * 4.4f,
        cx = cx,
        cy = cy,
        scale = unitScale,
    )
    drawDepthFilteredRing(
        scratch = scratch,
        drawFrontHalf = drawFrontHalf,
        radius = 1.98f,
        color = LeftChannelColor,
        baseAlpha = meridianAlpha,
        strokeWidth = if (drawFrontHalf) 1.25.dp.toPx() else 0.80.dp.toPx(),
        glowWidth = if (drawFrontHalf) 3.6.dp.toPx() else 0f,
    )

    scratch.projectSphereRing(
        radius = 1.98f,
        yOffset = 0f,
        tiltZ = -leftTilt,
        spinY = -timeSec * 0.20f * animOn - 0.35f,
        camTilt = camTilt,
        rippleAmp = rippleAmp * 0.72f,
        rippleFreq = 6f,
        ripplePhase = -timeSec * 4.2f + 1.4f,
        cx = cx,
        cy = cy,
        scale = unitScale,
    )
    drawDepthFilteredRing(
        scratch = scratch,
        drawFrontHalf = drawFrontHalf,
        radius = 1.98f,
        color = RightChannelColor,
        baseAlpha = meridianAlpha,
        strokeWidth = if (drawFrontHalf) 1.25.dp.toPx() else 0.80.dp.toPx(),
        glowWidth = if (drawFrontHalf) 3.6.dp.toPx() else 0f,
    )

    // 4. Tiga pulsa cangkang gelombang suara bulat konsentris yang mengalir mengelilingi dummy head
    if (animOn > 0.03f) {
        val waveCount = 3
        for (k in 0 until waveCount) {
            val rawP = (timeSec * 0.42f + k.toFloat() / waveCount) % 1f
            val p = if (rawP < 0f) rawP + 1f else rawP
            // Mengembang halus dari dekat kepala (1.26) menuju kulit luar bola suara (2.16)
            val rWave = 1.26f + p * 0.90f
            val env = sin(p * PI.toFloat()).coerceAtLeast(0f).pow(0.78f) * animOn
            if (env < 0.03f) continue

            val waveColor = when {
                monoAmt > 0.5f -> accent
                k == 0 -> LeftChannelColor
                k == 1 -> RightChannelColor
                else -> accent
            }
            val tiltZ = when {
                monoAmt > 0.5f -> 0f
                k == 0 -> 0.42f * animHrtf
                k == 1 -> -0.42f * animHrtf
                else -> 0.14f * animHrtf
            }
            val spinDir = if (k % 2 == 0) 1f else -1f
            scratch.projectSphereRing(
                radius = rWave,
                yOffset = -0.10f * sin(elevRad) * animHrtf * p,
                tiltZ = tiltZ,
                spinY = timeSec * 0.30f * spinDir + k * 1.1f,
                camTilt = camTilt,
                rippleAmp = (0.018f + 0.050f * beatPulse) * env,
                rippleFreq = 6f,
                ripplePhase = timeSec * 5.2f * spinDir + k * 2.1f,
                cx = cx,
                cy = cy,
                scale = unitScale,
            )
            drawDepthFilteredRing(
                scratch = scratch,
                drawFrontHalf = drawFrontHalf,
                radius = rWave,
                color = waveColor,
                baseAlpha = env * (0.58f + 0.24f * beatPulse),
                strokeWidth = if (drawFrontHalf) (1.35f + 0.45f * beatPulse).dp.toPx() else 0.85.dp.toPx(),
                glowWidth = if (drawFrontHalf) (4.2f + 1.4f * beatPulse).dp.toPx() else 0f,
            )
        }
    }
}

/**
 * Menggambar satu cincin 3D yang sudah diproyeksikan ke [DummyHead3DScratch.ringSx]/[ringSy]/[ringRz],
 * dipisah ketat ke sisi belakang (z < 0) atau depan (z >= 0) tanpa alokasi Path baru.
 */
private fun DrawScope.drawDepthFilteredRing(
    scratch: DummyHead3DScratch,
    drawFrontHalf: Boolean,
    radius: Float,
    color: Color,
    baseAlpha: Float,
    strokeWidth: Float,
    glowWidth: Float,
) {
    val alpha = (if (drawFrontHalf) baseAlpha else baseAlpha * 0.36f).coerceIn(0f, 0.94f)
    if (alpha < 0.015f) return

    val path = scratch.wavePath
    val crestPath = scratch.waveCrestPath
    path.reset()
    crestPath.reset()

    var penDown = false
    var crestDown = false
    var hasMain = false
    var hasCrest = false
    val crestThreshold = radius * 0.48f

    for (i in 0 until DummyHead3DScratch.RING_SEGS) {
        val z0 = scratch.ringRz[i]
        val z1 = scratch.ringRz[i + 1]
        val midZ = (z0 + z1) * 0.5f
        val matchesPass = if (drawFrontHalf) midZ >= 0f else midZ < 0f

        if (matchesPass) {
            val x0 = scratch.ringSx[i]
            val y0 = scratch.ringSy[i]
            val x1 = scratch.ringSx[i + 1]
            val y1 = scratch.ringSy[i + 1]
            if (!penDown) {
                path.moveTo(x0, y0)
                penDown = true
            }
            path.lineTo(x1, y1)
            hasMain = true

            if (drawFrontHalf && midZ >= crestThreshold) {
                if (!crestDown) {
                    crestPath.moveTo(x0, y0)
                    crestDown = true
                }
                crestPath.lineTo(x1, y1)
                hasCrest = true
            } else {
                crestDown = false
            }
        } else {
            penDown = false
            crestDown = false
        }
    }

    if (!hasMain) return

    if (drawFrontHalf && glowWidth > 0f) {
        drawPath(
            path = path,
            color = color.copy(alpha = (alpha * 0.24f).coerceAtMost(0.32f)),
            style = Stroke(width = glowWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    drawPath(
        path = path,
        color = color.copy(alpha = alpha),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    if (drawFrontHalf && hasCrest) {
        drawPath(
            path = crestPath,
            color = Color.White.copy(alpha = (alpha * 0.42f).coerceAtMost(0.48f)),
            style = Stroke(width = strokeWidth * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.draw3DDummyNeckAndShoulders(
    scratch: DummyHead3DScratch,
    unitScale: Float,
    ink: Color,
    accent: Color,
    activeStereo: Float,
    pulse: Float,
) {
    val lightX = scratch.headCenterSx - unitScale * 0.42f
    val lightY = scratch.bustTopY + unitScale * 0.14f
    val bustGradR = (unitScale * 1.45f).coerceAtLeast(1f)

    // 1. Volume solid leher & bahu studio (matte anodized graphite)
    drawPath(
        path = scratch.bustSilhouettePath,
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFF343D4F),
                0.48f to Color(0xFF1E2431),
                0.85f to Color(0xFF121620),
                1.0f to Color(0xFF0A0D13),
            ),
            center = Offset(lightX, lightY),
            radius = bustGradR,
        ),
    )

    // 2. Kontur lintang 3D tipis pada leher & bahu (back-face culled)
    val latRings = DummyHead3DScratch.BUST_LAT_RINGS
    val meshPath = scratch.meshPath
    val slices = DummyHead3DScratch.BUST_SLICES
    for (ringIdx in latRings.indices) {
        val r = latRings[ringIdx]
        val base = r * slices
        meshPath.reset()
        var penDown = false
        var hasSeg = false
        for (s in 0 until slices) {
            val i0 = base + s
            val i1 = base + ((s + 1) % slices)
            val avgNz = (scratch.bustRnz[i0] + scratch.bustRnz[i1]) * 0.5f
            if (avgNz > 0.04f) {
                if (!penDown) {
                    meshPath.moveTo(scratch.bustSx[i0], scratch.bustSy[i0])
                    penDown = true
                }
                meshPath.lineTo(scratch.bustSx[i1], scratch.bustSy[i1])
                hasSeg = true
            } else {
                penDown = false
            }
        }
        if (hasSeg) {
            val isPedestal = r == DummyHead3DScratch.BUST_RINGS - 1
            drawPath(
                path = meshPath,
                color = if (isPedestal) {
                    accent.copy(alpha = 0.24f + 0.12f * activeStereo)
                } else {
                    ink.copy(alpha = 0.14f + 0.05f * pulse * activeStereo)
                },
                style = Stroke(width = if (isPedestal) 1.05.dp.toPx() else 0.72.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }

    // 3. Garis bujur 3D halus di bahu (6 meridian) agar rotasi bahu terbaca jelas
    for (s in 0 until slices step 4) {
        meshPath.reset()
        var penDown = false
        var hasSeg = false
        for (r in 0 until DummyHead3DScratch.BUST_RINGS - 1) {
            val i0 = r * slices + s
            val i1 = (r + 1) * slices + s
            val avgNz = (scratch.bustRnz[i0] + scratch.bustRnz[i1]) * 0.5f
            if (avgNz > 0.10f) {
                if (!penDown) {
                    meshPath.moveTo(scratch.bustSx[i0], scratch.bustSy[i0])
                    penDown = true
                }
                meshPath.lineTo(scratch.bustSx[i1], scratch.bustSy[i1])
                hasSeg = true
            } else {
                penDown = false
            }
        }
        if (hasSeg) {
            drawPath(
                path = meshPath,
                color = ink.copy(alpha = 0.10f),
                style = Stroke(width = 0.68.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }

    // 4. Rim highlight halus di tepi bahu
    val y0 = scratch.bustTopY
    val y1 = max(scratch.bustBotY, y0 + 1f)
    drawPath(
        path = scratch.bustSilhouettePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                ink.copy(alpha = 0.18f),
                ink.copy(alpha = 0.34f + 0.08f * activeStereo),
                ink.copy(alpha = 0.12f),
            ),
            startY = y0,
            endY = y1,
        ),
        style = Stroke(width = 1.0.dp.toPx(), join = StrokeJoin.Round),
    )
}

private fun DrawScope.draw3DDummyHeadShell(
    scratch: DummyHead3DScratch,
    unitScale: Float,
    ink: Color,
    accent: Color,
    activeStereo: Float,
    elevNorm: Float,
    pulse: Float,
) {
    // 1. Volume solid kepala dummy ber-shading 3D key-light kiri-atas (Neumann KU-100 matte slate)
    val keyX = scratch.headCenterSx - unitScale * 0.32f
    val keyY = scratch.headCenterSy - unitScale * (0.34f + elevNorm * 0.20f)
    val headGradR = (unitScale * 1.48f).coerceAtLeast(1f)
    val crownBright = (0.30f + 0.12f * elevNorm.coerceAtLeast(0f) + 0.06f * pulse).coerceIn(0.22f, 0.46f)

    drawPath(
        path = scratch.headSilhouettePath,
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = crownBright),
                0.30f to Color(0xFF3E485C),
                0.68f to Color(0xFF1F2634),
                1.0f to Color(0xFF0E121A),
            ),
            center = Offset(keyX, keyY),
            radius = headGradR,
        ),
    )

    // Pendaran binaural lembut di pelipis kiri & kanan saat stereo/HRTF aktif
    if (activeStereo > 0.05f) {
        val spillR = (unitScale * 0.64f).coerceAtLeast(1f)
        val spillAlpha = (0.14f + 0.08f * pulse) * activeStereo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LeftChannelColor.copy(alpha = spillAlpha), Color.Transparent),
                center = Offset(scratch.earLMicX, scratch.earLMicY),
                radius = spillR,
            ),
            radius = spillR,
            center = Offset(scratch.earLMicX, scratch.earLMicY),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(RightChannelColor.copy(alpha = spillAlpha), Color.Transparent),
                center = Offset(scratch.earRMicX, scratch.earRMicY),
                radius = spillR,
            ),
            radius = spillR,
            center = Offset(scratch.earRMicX, scratch.earRMicY),
        )
    }

    // 2. Garis lintang (latitude) 3D tipis pada permukaan kepala — back-face culled berdasarkan normal Z
    val meshPath = scratch.meshPath
    val slices = DummyHead3DScratch.HEAD_SLICES
    val latRows = DummyHead3DScratch.HEAD_LAT_ROWS
    for (idx in latRows.indices) {
        val r = latRows[idx]
        val base = r * slices
        meshPath.reset()
        var penDown = false
        var hasSeg = false
        for (s in 0 until slices) {
            val i0 = base + s
            val i1 = base + ((s + 1) % slices)
            val avgNz = (scratch.headRnz[i0] + scratch.headRnz[i1]) * 0.5f
            if (avgNz > 0.06f) {
                if (!penDown) {
                    meshPath.moveTo(scratch.headSx[i0], scratch.headSy[i0])
                    penDown = true
                }
                meshPath.lineTo(scratch.headSx[i1], scratch.headSy[i1])
                hasSeg = true
            } else {
                penDown = false
            }
        }
        if (hasSeg) {
            val isEyeLine = r == 7 || r == 9
            drawPath(
                path = meshPath,
                color = ink.copy(alpha = if (isEyeLine) 0.19f else 0.12f),
                style = Stroke(width = if (isEyeLine) 0.80.dp.toPx() else 0.65.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }

    // 3. Garis bujur (longitude / meridian) 3D pada permukaan kepala — menampilkan rotasi 360° dramatis
    for (s in 0 until slices step 2) {
        meshPath.reset()
        var penDown = false
        var hasSeg = false
        val isFaceCenterline = s == 0
        val minNz = if (isFaceCenterline) -0.08f else 0.08f
        for (r in 1 until DummyHead3DScratch.HEAD_RINGS - 1) {
            val i0 = r * slices + s
            val i1 = (r + 1) * slices + s
            val avgNz = (scratch.headRnz[i0] + scratch.headRnz[i1]) * 0.5f
            if (avgNz > minNz) {
                if (!penDown) {
                    meshPath.moveTo(scratch.headSx[i0], scratch.headSy[i0])
                    penDown = true
                }
                meshPath.lineTo(scratch.headSx[i1], scratch.headSy[i1])
                hasSeg = true
            } else {
                penDown = false
            }
        }
        if (hasSeg) {
            drawPath(
                path = meshPath,
                color = if (isFaceCenterline) {
                    ink.copy(alpha = 0.28f + 0.08f * pulse)
                } else {
                    ink.copy(alpha = 0.12f)
                },
                style = Stroke(
                    width = if (isFaceCenterline) 0.95.dp.toPx() else 0.65.dp.toPx(),
                    cap = StrokeCap.Round,
                ),
            )
        }
    }

    // 4. Landmark wajah minimalis: garis alis/cekungan mata 3D (hanya terlihat saat menghadap depan)
    val browPath = scratch.browPath
    browPath.reset()
    var browDown = false
    var hasBrow = false
    for (i in 0 until DummyHead3DScratch.BROW_PTS) {
        if (scratch.browRnz[i] > 0.12f) {
            if (!browDown) {
                browPath.moveTo(scratch.browSx[i], scratch.browSy[i])
                browDown = true
            } else {
                browPath.lineTo(scratch.browSx[i], scratch.browSy[i])
            }
            hasBrow = true
        } else {
            browDown = false
        }
    }
    if (hasBrow) {
        drawPath(
            path = browPath,
            color = ink.copy(alpha = 0.30f + 0.08f * activeStereo),
            style = Stroke(width = 1.05.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    // 5. Landmark hidung 3D (batang + ujung hidung menonjol ke +Z agar arah hadap 100% terbaca)
    val nosePath = scratch.nosePath
    nosePath.reset()
    var noseDown = false
    var hasNose = false
    for (i in 0 until DummyHead3DScratch.NOSE_PTS) {
        if (scratch.noseRnz[i] > -0.18f) {
            if (!noseDown) {
                nosePath.moveTo(scratch.noseSx[i], scratch.noseSy[i])
                noseDown = true
            } else {
                nosePath.lineTo(scratch.noseSx[i], scratch.noseSy[i])
            }
            hasNose = true
        } else {
            noseDown = false
        }
    }
    if (hasNose) {
        drawPath(
            path = nosePath,
            color = ink.copy(alpha = 0.56f + 0.14f * pulse),
            style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Highlight tipis di ujung hidung
        val tipIdx = 5
        if (scratch.noseRnz[tipIdx] > -0.10f) {
            drawCircle(
                color = ink.copy(alpha = 0.42f),
                radius = 1.6.dp.toPx(),
                center = Offset(scratch.noseSx[tipIdx], scratch.noseSy[tipIdx]),
            )
        }
    }

    // 6. Specular rim tepi kontur kepala 3D (terang di dahi/mahkota, lembut di dagu)
    val y0 = scratch.headTopY
    val y1 = max(scratch.headBotY, y0 + 1f)
    drawPath(
        path = scratch.headSilhouettePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                ink.copy(alpha = 0.62f + 0.14f * pulse),
                accent.copy(alpha = 0.24f + 0.18f * activeStereo),
                ink.copy(alpha = 0.18f),
            ),
            startY = y0,
            endY = y1,
        ),
        style = Stroke(width = 1.25.dp.toPx(), join = StrokeJoin.Round),
    )
}

private fun DrawScope.draw3DPinnaEar(
    scratch: DummyHead3DScratch,
    isLeft: Boolean,
    color: Color,
    ink: Color,
    activeStereo: Float,
    pulse: Float,
) {
    val sx = if (isLeft) scratch.earLSx else scratch.earRSx
    val sy = if (isLeft) scratch.earLSy else scratch.earRSy
    val inSx = if (isLeft) scratch.inEarLSx else scratch.inEarRSx
    val inSy = if (isLeft) scratch.inEarLSy else scratch.inEarRSy
    val micX = if (isLeft) scratch.earLMicX else scratch.earRMicX
    val micY = if (isLeft) scratch.earLMicY else scratch.earRMicY
    val micZ = if (isLeft) scratch.earLMicZ else scratch.earRMicZ
    val persp = if (isLeft) scratch.earLPersp else scratch.earRPersp

    val isFrontSide = micZ >= 0f
    val depthAlpha = if (isFrontSide) 1.0f else 0.58f

    val earPath = scratch.earPath
    earPath.reset()
    earPath.moveTo(sx[0], sy[0])
    for (i in 1 until DummyHead3DScratch.EAR_PTS) {
        earPath.lineTo(sx[i], sy[i])
    }
    earPath.close()

    // Isi pinna telinga ber-shading gelap + kilau kanal binaural
    drawPath(
        path = earPath,
        color = Color(0xFF1F2634).copy(alpha = depthAlpha),
    )
    if (activeStereo > 0.05f) {
        drawPath(
            path = earPath,
            color = color.copy(alpha = (0.16f + 0.14f * pulse) * activeStereo * depthAlpha),
        )
    }
    drawPath(
        path = earPath,
        color = ink.copy(alpha = (0.44f + 0.16f * activeStereo) * depthAlpha),
        style = Stroke(width = (1.10f * persp).coerceIn(0.8f, 1.4f).dp.toPx(), join = StrokeJoin.Round),
    )

    // Lekukan antihelix dalam (hanya saat telinga menghadap cukup jelas ke kamera)
    if (micZ > -0.25f) {
        val innerPath = scratch.innerEarPath
        innerPath.reset()
        innerPath.moveTo(inSx[0], inSy[0])
        for (i in 1 until DummyHead3DScratch.INNER_EAR_PTS) {
            innerPath.lineTo(inSx[i], inSy[i])
        }
        drawPath(
            path = innerPath,
            color = ink.copy(alpha = 0.28f * depthAlpha),
            style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    // Titik mikrofon binaural di dalam concha telinga yang berdenyut mengikuti beatPulse
    val micCenter = Offset(micX, micY)
    val glowR = (((6.2f + 2.6f * pulse) * persp).dp.toPx()).coerceAtLeast(1f)
    if (activeStereo > 0.05f) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = (0.50f + 0.25f * pulse) * activeStereo * depthAlpha),
                    Color.Transparent,
                ),
                center = micCenter,
                radius = glowR,
            ),
            radius = glowR,
            center = micCenter,
        )
    }
    val micDotR = ((2.1f + 0.65f * pulse * activeStereo) * persp).dp.toPx()
    drawCircle(
        color = if (activeStereo > 0.05f) color.copy(alpha = 0.92f * depthAlpha) else ink.copy(alpha = 0.50f * depthAlpha),
        radius = micDotR,
        center = micCenter,
    )
    if (isFrontSide && activeStereo > 0.1f) {
        drawCircle(
            color = ink.copy(alpha = 0.80f),
            radius = micDotR * 0.42f,
            center = micCenter,
        )
    }
}

private fun DrawScope.draw3DStudioSpeaker(
    pos: Offset,
    target: Offset,
    color: Color,
    alpha: Float,
    pulse: Float,
    persp: Float,
) {
    val scale = persp.coerceIn(0.74f, 1.24f)
    val angleDeg = (atan2(target.y - pos.y, target.x - pos.x) * 180.0 / PI).toFloat() - 90f
    val glowR = ((15.dp.toPx() + 4.dp.toPx() * pulse) * scale).coerceAtLeast(1f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = (0.28f + 0.18f * pulse) * alpha), Color.Transparent),
            center = pos,
            radius = glowR,
        ),
        radius = glowR,
        center = pos,
    )
    rotate(degrees = angleDeg, pivot = pos) {
        val bw = 12.dp.toPx() * scale
        val bh = 15.dp.toPx() * scale
        drawRoundRect(
            color = Color(0xFF1A1F2B).copy(alpha = alpha),
            topLeft = Offset(pos.x - bw * 0.5f, pos.y - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(3.6.dp.toPx() * scale),
        )
        drawRoundRect(
            color = color.copy(alpha = (0.78f + 0.22f * pulse) * alpha),
            topLeft = Offset(pos.x - bw * 0.5f, pos.y - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(3.6.dp.toPx() * scale),
            style = Stroke(width = 1.2.dp.toPx() * scale),
        )
        // Driver baffle menghadap kepala (+Y setelah rotasi)
        drawLine(
            color = color.copy(alpha = alpha),
            start = Offset(pos.x - bw * 0.30f, pos.y + bh * 0.34f),
            end = Offset(pos.x + bw * 0.30f, pos.y + bh * 0.34f),
            strokeWidth = 2.0.dp.toPx() * scale,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color.White.copy(alpha = (0.72f + 0.24f * pulse) * alpha),
            radius = 1.8.dp.toPx() * scale,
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
        drawCircle(color, (1.8f * weight).dp.toPx(), Offset(px, py))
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
