package com.xeno.mupa.ui.player

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin

@Composable
fun MupaVinylTurntableStage(
    artworkUrl: String?,
    title: String,
    isPlaying: Boolean,
    progressFraction: Float,
    accentColor: Color,
    statusBarTopDp: Dp = 0.dp,
    isPreview: Boolean = false,
    renderCenterLabel: Boolean = true,
    renderTonearm: Boolean = true,
    trackKey: String = artworkUrl ?: title,
    transitionDir: Int = 1,
    carouselState: MupaVinylCarouselState? = null,
    hasPrevDisc: Boolean = false,
    hasNextDisc: Boolean = false,
    morphProgressProvider: () -> Float = { 1f },
    sharedDiscAngle: MutableFloatState? = null,
    isSettledExpanded: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val allowMotion = !appearance.isPerformanceMode && !isThermalSaver && !isPreview

    val discAngle = sharedDiscAngle ?: remember { mutableFloatStateOf(0f) }
    val angularVelocity = remember { mutableFloatStateOf(if (isPlaying && allowMotion) 28f else 0f) }
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestIsScrubbing by rememberUpdatedState(carouselState?.isTonearmScrubbing == true)

    // v7.2.1 VSync-Locked Direct-Drive Motor Inertia:
    // - 120 Hz penuh saat spin-up, coast-down, atau carousel sedang digeser (100% responsif & bebas stutter)
    // - Tepat <= 60.0 Hz (gate 15.5 ms) saat kecepatan konstan 28°/s tanpa sentuhan (hemat ~50% beban RenderThread!)
    // - Tidur 0% CPU via snapshotFlow saat dijeda penuh.
    LaunchedEffect(allowMotion, isSettledExpanded) {
        if (!allowMotion || !isSettledExpanded) {
            angularVelocity.floatValue = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        var pausedSinceNanos = 0L
        val pauseGraceNanos = 450_000_000L
        // 14 ms gate + 12 ms delay menjaga kunci stabil 60 Hz pada VSync 16,67 ms tanpa skip 60<->40 fps
        val steadyMinIntervalNanos = 14_000_000L
        while (isActive) {
            val isCarouselMoving = (carouselState?.away ?: 0f) > 0.01f
            val wantSpin = (latestIsPlaying || isCarouselMoving) && !latestIsScrubbing
            if (!wantSpin && angularVelocity.floatValue < 0.08f) {
                angularVelocity.floatValue = 0f
                lastNanos = 0L
                pausedSinceNanos = 0L
                snapshotFlow { (latestIsPlaying || (carouselState?.away ?: 0f) > 0.01f) && !latestIsScrubbing }
                    .first { it }
                continue
            }
            var steadyCruise = false
            withFrameNanos { frameNanos ->
                val curCarouselMoving = (carouselState?.away ?: 0f) > 0.01f
                val curWantSpin = (latestIsPlaying || curCarouselMoving) && !latestIsScrubbing
                if (curWantSpin) {
                    pausedSinceNanos = 0L
                } else if (pausedSinceNanos == 0L) {
                    pausedSinceNanos = frameNanos
                }
                val graceActive = !curWantSpin && !latestIsScrubbing && (frameNanos - pausedSinceNanos) < pauseGraceNanos
                val targetVel = if (curWantSpin || graceActive) 28f else 0f
                steadyCruise = curWantSpin && !curCarouselMoving && kotlin.math.abs(angularVelocity.floatValue - 28f) < 0.5f

                if (lastNanos != 0L) {
                    val deltaNanos = frameNanos - lastNanos
                    if (steadyCruise && deltaNanos < steadyMinIntervalNanos) {
                        return@withFrameNanos
                    }
                    val dtSec = (deltaNanos / 1_000_000_000f).coerceIn(0f, 1f / 25f)
                    val curVel = angularVelocity.floatValue
                    val tau = if (targetVel > curVel) 0.18f else 0.28f
                    val alpha = 1f - exp(-dtSec / tau)
                    val nextVel = curVel + (targetVel - curVel) * alpha
                    angularVelocity.floatValue = if (targetVel == 0f && nextVel < 0.08f) 0f else nextVel
                    discAngle.floatValue = (discAngle.floatValue + angularVelocity.floatValue * dtSec) % 360f
                }
                lastNanos = frameNanos
            }
            if (steadyCruise) {
                delay(12L)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.TopStart,
    ) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val statusBarTopPx = with(density) { statusBarTopDp.toPx() }
        val topBarClearancePx = with(density) { 104.dp.toPx() }

        val metrics = remember(maxWidthPx, maxHeightPx, statusBarTopPx, topBarClearancePx) {
            computeVinylStageMetrics(
                maxWidthPx = maxWidthPx,
                maxHeightPx = maxHeightPx,
                statusBarTopPx = statusBarTopPx,
                topBarClearancePx = topBarClearancePx,
            )
        }
        val discCanvasPx = metrics.discDiameterPx * 1.20f
        val discCanvasHalfPx = discCanvasPx * 0.5f
        val discCanvasDp = with(density) { discCanvasPx.toDp() }
        val localDiscCenter = Offset(discCanvasHalfPx, discCanvasHalfPx)
        val discDiameterDp = with(density) { metrics.discDiameterPx.toDp() }
        val labelDiameterDp = with(density) { metrics.labelDiameterPx.toDp() }

        // Reusable Offscreen-cached FULL 360° LP platter (unbounded square FBO -> never clips off-left half when sliding right!)
        @Composable
        fun VinylPlatterDisc(
            slotOffsetProvider: () -> Float,
            isPrimaryDisc: Boolean,
        ) {
            Box(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .size(discCanvasDp)
                    .graphicsLayer {
                        val m = morphProgressProvider().coerceIn(0f, 1f)
                        val offsetSteps = slotOffsetProvider()
                        if (!isPrimaryDisc && (abs(offsetSteps) > 1.25f || m < 0.60f)) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val retract = (1f - m).coerceIn(0f, 1f)
                        val retractEase = retract * retract * (3f - 2f * retract)
                        val morphSlideX = if (isPrimaryDisc) -retractEase * metrics.discDiameterPx * 0.42f else 0f
                        val morphScale = if (isPrimaryDisc) 1f - 0.12f * retractEase else 1f
                        val neighborFade = if (isPrimaryDisc) (1f - retractEase) else ((m - 0.60f) / 0.35f).coerceIn(0f, 1f)

                        val slideX = offsetSteps * metrics.discSpacingPx * m

                        alpha = neighborFade.coerceIn(0f, 1f)
                        translationX = (metrics.centerX - discCanvasHalfPx) + morphSlideX + slideX
                        translationY = metrics.centerY - discCanvasHalfPx
                        scaleX = morphScale
                        scaleY = morphScale
                    },
            ) {
                // 1. Offscreen-cached FULL 360° obsidian vinyl base, crisp micro-grooves & stationary specular sheen
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawBehind {
                            drawStageVinylSurface(
                                center = localDiscCenter,
                                radius = metrics.discRadiusPx,
                                labelRadius = metrics.labelRadiusPx,
                                isPlaying = isPlaying,
                                accentColor = accentColor,
                            )
                            drawStationaryVinylSpecularSheen(
                                center = localDiscCenter,
                                radius = metrics.discRadiusPx,
                                labelRadius = metrics.labelRadiusPx,
                            )
                        },
                )

                // 2. Spinning subtle groove micro-glint (rotates underneath stationary specular sheen)
                if (metrics.discDiameterPx > 1f) {
                    Spacer(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(discDiameterDp)
                            .graphicsLayer {
                                rotationZ = discAngle.floatValue + (carouselState?.scratchAngleDeg ?: 0f)
                            }
                            .drawBehind {
                                drawSpinningGrooveGlint(
                                    radius = size.minDimension * 0.5f,
                                    labelRatio = 0.48f,
                                    accentColor = accentColor,
                                )
                            },
                    )
                }

                // 3. Center label rendered directly inside stage ONLY for preview cards (live player uses unified mupa_morphing_cover -> 0 handoff!)
                if (isPrimaryDisc && renderCenterLabel && metrics.labelDiameterPx > 1f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(labelDiameterDp)
                            .graphicsLayer {
                                rotationZ = discAngle.floatValue
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        MupaArtworkBox(
                            artworkUrl = artworkUrl,
                            contentDescription = title,
                            size = labelDiameterDp,
                            shape = CircleShape,
                            enableCrossfade = false,
                            modifier = Modifier.border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.20f),
                                shape = CircleShape,
                            ),
                        )

                        Spacer(
                            modifier = Modifier
                                .size(labelDiameterDp * 0.28f)
                                .drawBehind {
                                    val r = size.minDimension * 0.5f
                                    val c = Offset(r, r)
                                    drawCircle(
                                        color = Color.Black.copy(alpha = 0.26f),
                                        radius = r,
                                        center = c,
                                        style = Stroke(width = 1.dp.toPx()),
                                    )
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.10f),
                                        radius = r - 1.dp.toPx(),
                                        center = c,
                                        style = Stroke(width = 0.6.dp.toPx()),
                                    )
                                },
                        )

                        val spindleOuterDp = (labelDiameterDp * 0.095f).coerceIn(9.dp, 18.dp)
                        val spindleInnerDp = spindleOuterDp * 0.44f
                        Box(
                            modifier = Modifier
                                .size(spindleOuterDp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFFECEDF2),
                                            Color(0xFF8C909C),
                                            Color(0xFF32353F),
                                        ),
                                    ),
                                )
                                .border(0.85.dp, Color.White.copy(alpha = 0.42f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(spindleInnerDp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF070709)),
                            )
                        }
                    }
                }
            }
        }

        // Render stable queue-identity LP discs (key(slot.uid)) with resting-gate offscreen mounting (0 flash, 0 mid-slide FBO hitch!)
        val stageResting by remember(carouselState) {
            derivedStateOf { carouselState == null || carouselState.isResting }
        }
        val shownPlatterUids = remember { HashSet<String>() }
        val carouselSlots = carouselState?.slots.orEmpty()
        if (carouselState != null && !isPreview && carouselSlots.isNotEmpty()) {
            val visibleSlots = carouselSlots.filter { slot ->
                slot.step == carouselState.settledStep || slot.uid in shownPlatterUids || stageResting
            }
            shownPlatterUids.clear()
            visibleSlots.forEach { shownPlatterUids += it.uid }
            for (slot in visibleSlots) {
                key(slot.uid) {
                    VinylPlatterDisc(
                        slotOffsetProvider = { carouselState.offsetOf(slot.step) },
                        isPrimaryDisc = slot.step == carouselState.settledStep,
                    )
                }
            }
        } else {
            VinylPlatterDisc(
                slotOffsetProvider = { carouselState?.offsetOf(carouselState.settledStep) ?: 0f },
                isPrimaryDisc = true,
            )
        }

        // Preview-only embedded tonearm (live player mounts MupaVinylTonearmOverlay above cover so tonearm is physically on top & scrubbable!)
        if (renderTonearm) {
            MupaVinylTonearmOverlay(
                isPlaying = isPlaying,
                progressFraction = progressFraction,
                durationMs = 0L,
                trackKey = trackKey,
                accentColor = accentColor,
                statusBarTopDp = statusBarTopDp,
                isPreview = isPreview,
                carouselState = carouselState,
                morphProgressProvider = morphProgressProvider,
                onSeekTo = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Pure visual 120 Hz Tonearm Overlay for Vinyl Turntable 2.0 (ZERO pointerInput -> 100% touch pass-through!).
 *
 * Mounted visually above the artwork layer so the machined aluminum tonearm sits physically on top
 * of the spinning LP while NEVER blocking buttons, seekbar, swipe, pull-down, or long-press.
 * Interactive tonearm scrubbing is handled cleanly inside the artwork gesture modifier via [carouselState].
 */
@Composable
fun MupaVinylTonearmOverlay(
    isPlaying: Boolean,
    progressFraction: Float,
    durationMs: Long,
    trackKey: String,
    accentColor: Color,
    statusBarTopDp: Dp = 0.dp,
    isPreview: Boolean = false,
    carouselState: MupaVinylCarouselState? = null,
    morphProgressProvider: () -> Float = { 1f },
    onSeekTo: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val allowMotion = !appearance.isPerformanceMode && !isThermalSaver && !isPreview
    val measurer = rememberTextMeasurer(cacheSize = 16)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.TopStart,
    ) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val statusBarTopPx = with(density) { statusBarTopDp.toPx() }
        val topBarClearancePx = with(density) { 104.dp.toPx() }

        val metrics = remember(maxWidthPx, maxHeightPx, statusBarTopPx, topBarClearancePx) {
            computeVinylStageMetrics(
                maxWidthPx = maxWidthPx,
                maxHeightPx = maxHeightPx,
                statusBarTopPx = statusBarTopPx,
                topBarClearancePx = topBarClearancePx,
            )
        }

        val clampedProgress = progressFraction.coerceIn(0f, 1f)
        val tonearmEngaged = isPlaying || isPreview
        val targetTonearmAngle = if (tonearmEngaged) {
            metrics.leadInAngle + (metrics.leadOutAngle - metrics.leadInAngle) * clampedProgress
        } else {
            -14f
        }

        // Smooth critically-damped tracking when not scrubbing
        val autoTonearmAngleState = animateFloatAsState(
            targetValue = targetTonearmAngle,
            animationSpec = if (allowMotion) {
                spring(dampingRatio = 0.92f, stiffness = 220f)
            } else {
                snap()
            },
            label = "mupaVinylTonearm2Angle",
        )

        val softShadow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val shadowBlur = remember(density, softShadow) {
            if (softShadow) with(density) { BlurEffect(4.dp.toPx(), 4.dp.toPx(), TileMode.Clamp) } else null
        }
        val arcLabelStyle = remember {
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = Color.White,
            )
        }

        val armOrigin = if (maxWidthPx > 0f && maxHeightPx > 0f) {
            TransformOrigin(
                pivotFractionX = metrics.pivotOffset.x / maxWidthPx,
                pivotFractionY = metrics.pivotOffset.y / maxHeightPx,
            )
        } else {
            TransformOrigin.Center
        }

        // ZERO pointerInput here — pure visual pass-through!
        Box(modifier = Modifier.fillMaxSize()) {
            // 5A. Stationary dark-anodized mounting slab & gimbal plinth (C2 continuous retract on Mini collapse)
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val m = morphProgressProvider().coerceIn(0f, 1f)
                        val retract = (1f - m).coerceIn(0f, 1f)
                        val retractEase = retract * retract * (3f - 2f * retract)
                        alpha = (1f - retractEase).coerceIn(0f, 1f)
                        translationX = retractEase * 44.dp.toPx()
                    }
                    .drawBehind {
                        drawTonearmMountingSlab(
                            pivot = metrics.pivotOffset,
                            discRadius = metrics.discRadiusPx,
                            isPlaying = tonearmEngaged,
                            accentColor = accentColor,
                        )
                    },
            )

            // 5B. Single soft 3D depth-lift shadow beneath tonearm (shifts further & softens when arm lifts over sliding LPs!)
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val m = morphProgressProvider().coerceIn(0f, 1f)
                        val retract = (1f - m).coerceIn(0f, 1f)
                        val retractEase = retract * retract * (3f - 2f * retract)
                        val held = carouselState?.tonearmScrubHeld ?: 0f
                        val awayLift = ((carouselState?.away ?: 0f) * 2.0f).coerceAtMost(0.75f)
                        val lift = maxOf(held, awayLift)
                        val depthShiftPx = (3.dp.toPx() + 8.dp.toPx() * lift)
                        val isScrub = carouselState?.isTonearmScrubbing == true

                        alpha = ((1f - retractEase) * ((if (softShadow) 0.46f else 0.30f) - 0.14f * lift)).coerceIn(0f, 1f)
                        translationX = retractEase * 44.dp.toPx() + depthShiftPx * 0.50f
                        translationY = depthShiftPx * 1.05f
                        rotationZ = if (isScrub) (carouselState?.tonearmScrubAngleDeg ?: autoTonearmAngleState.value) else autoTonearmAngleState.value
                        transformOrigin = armOrigin
                        renderEffect = shadowBlur
                    }
                    .drawBehind {
                        drawStageTonearmSilhouette(
                            pivot = metrics.pivotOffset,
                            shaftLen = metrics.shaftLenPx,
                            headshellLen = metrics.headshellLenPx,
                            headshellBendDeg = metrics.headshellBendDeg,
                            discRadius = metrics.discRadiusPx,
                        )
                    },
            )

            // 5C. Articulated brushed-aluminum progressive tonearm (0 recompositions during swing or record swap!)
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val m = morphProgressProvider().coerceIn(0f, 1f)
                        val retract = (1f - m).coerceIn(0f, 1f)
                        val retractEase = retract * retract * (3f - 2f * retract)
                        val held = carouselState?.tonearmScrubHeld ?: 0f
                        val awayLift = ((carouselState?.away ?: 0f) * 2.0f).coerceAtMost(0.75f)
                        val lift = maxOf(held, awayLift)
                        val s = 1f + 0.014f * lift
                        val isScrub = carouselState?.isTonearmScrubbing == true

                        alpha = (1f - retractEase).coerceIn(0f, 1f)
                        translationX = retractEase * 44.dp.toPx()
                        scaleX = s
                        scaleY = s
                        rotationZ = if (isScrub) (carouselState?.tonearmScrubAngleDeg ?: autoTonearmAngleState.value) else autoTonearmAngleState.value
                        transformOrigin = armOrigin
                    }
                    .drawBehind {
                        val held = carouselState?.tonearmScrubHeld ?: 0f
                        drawStageProgressiveTonearm(
                            pivot = metrics.pivotOffset,
                            shaftLen = metrics.shaftLenPx,
                            headshellLen = metrics.headshellLenPx,
                            headshellBendDeg = metrics.headshellBendDeg,
                            discRadius = metrics.discRadiusPx,
                            isPlaying = tonearmEngaged && held < 0.25f && (carouselState?.away ?: 0f) < 0.12f,
                            accentColor = accentColor,
                            drawInternalShadow = false,
                        )
                    },
            )

            // 5D. Curved Time Arc outside headshell path — ONLY visible while actively scrubbing the tonearm!
            if (!isPreview && carouselState != null) {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val m = morphProgressProvider().coerceIn(0f, 1f)
                            val arcAlpha = carouselState.tonearmScrubHeld * ((m - 0.80f) / 0.20f).coerceIn(0f, 1f)
                            if (arcAlpha <= 0.004f || durationMs <= 0L) return@drawBehind
                            val curAngle = if (carouselState.isTonearmScrubbing) {
                                carouselState.tonearmScrubAngleDeg
                            } else {
                                autoTonearmAngleState.value
                            }
                            drawTonearmCurvedTimeArc(
                                metrics = metrics,
                                currentAngleDeg = curAngle,
                                alpha = arcAlpha,
                                grow = 1f,
                                accentColor = accentColor,
                                scrubMs = carouselState.tonearmScrubMs,
                                durationMs = durationMs,
                                progressFraction = clampedProgress,
                                measurer = measurer,
                                labelStyle = arcLabelStyle,
                            )
                        },
                )
            }
        }
    }
}


@Composable
fun MupaVinylTurntableArtwork(
    artworkUrl: String?,
    title: String,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val allowMotion = !appearance.isPerformanceMode && !isThermalSaver

    val discAngle = remember { mutableFloatStateOf(0f) }
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestAllowMotion by rememberUpdatedState(allowMotion)

    // v7.2.1 Landscape Vinyl VSync-Locked Direct-Drive Motor (120 Hz transisi, <= 60 Hz cruise konstan, 0% CPU jeda)
    LaunchedEffect(Unit) {
        var angularVelocityDegPerSec = if (latestIsPlaying && latestAllowMotion) 36f else 0f
        var lastNanos = 0L
        var pausedSinceMs = 0L
        // 14 ms gate + 12 ms delay menjaga kunci stabil 60 Hz pada VSync 16,67 ms tanpa skip 60<->40 fps
        val steadyMinIntervalNanos = 14_000_000L
        while (isActive) {
            if (!latestAllowMotion || (!latestIsPlaying && angularVelocityDegPerSec < 0.15f)) {
                angularVelocityDegPerSec = 0f
                lastNanos = 0L
                pausedSinceMs = 0L
                snapshotFlow { latestAllowMotion && latestIsPlaying }.first { it }
            }
            var steadyCruise = false
            withFrameNanos { frameNanos ->
                val nowMs = frameNanos / 1_000_000L
                steadyCruise = latestIsPlaying && latestAllowMotion && kotlin.math.abs(angularVelocityDegPerSec - 36f) < 0.6f
                if (lastNanos != 0L && steadyCruise && (frameNanos - lastNanos) < steadyMinIntervalNanos) {
                    return@withFrameNanos
                }
                val dtSec = if (lastNanos == 0L) 0f else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 1f / 25f)
                lastNanos = frameNanos
                val shouldDrive = if (latestIsPlaying) {
                    pausedSinceMs = 0L
                    true
                } else {
                    if (pausedSinceMs == 0L) pausedSinceMs = nowMs
                    (nowMs - pausedSinceMs) < 450L
                }
                val targetVel = if (latestAllowMotion && shouldDrive) 36f else 0f
                val accelRate = if (targetVel > angularVelocityDegPerSec) 7.5f else 5.0f
                angularVelocityDegPerSec += (targetVel - angularVelocityDegPerSec) * (1f - kotlin.math.exp(-accelRate * dtSec))
                if (angularVelocityDegPerSec > 0.05f) {
                    discAngle.floatValue = (discAngle.floatValue + dtSec * angularVelocityDegPerSec) % 360f
                }
            }
            if (steadyCruise) {
                delay(12L)
            }
        }
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 2f else -22f,
        animationSpec = if (allowMotion) {
            spring(
                dampingRatio = 0.94f,
                stiffness = 220f,
            )
        } else {
            snap()
        },
        label = "mupaVinylTonearmAngle",
    )

    BoxWithConstraints(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight)
        val discSize = side * 0.88f
        val labelSize = discSize * 0.44f

        // Stationary plinth ambient shadow & subtle metallic platter recess
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val outerRadius = size.minDimension * 0.485f
                    if (outerRadius <= 1f) return@drawBehind

                    // Ambient plinth drop glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.62f),
                                Color.Black.copy(alpha = 0.24f),
                                Color.Transparent,
                            ),
                            center = Offset(center.x, center.y + size.minDimension * 0.028f),
                            radius = outerRadius * 1.06f,
                        ),
                        radius = outerRadius * 1.06f,
                        center = Offset(center.x, center.y + size.minDimension * 0.028f),
                    )

                    // Subtle accent aura when playing
                    if (isPlaying) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.16f),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = outerRadius * 1.03f,
                            ),
                            radius = outerRadius * 1.03f,
                            center = center,
                        )
                    }

                    // Recessed brushed platter rim
                    drawCircle(
                        color = Color(0xFF191920),
                        radius = size.minDimension * 0.468f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                },
        )

        // Rotating vinyl disc + center album label
        Box(
            modifier = Modifier
                .size(discSize)
                .graphicsLayer {
                    rotationZ = discAngle.floatValue
                }
                .drawBehind {
                    drawVinylDiscGrooves(accentColor = accentColor)
                },
            contentAlignment = Alignment.Center,
        ) {
            // Center circular album artwork (~44% of disc diameter)
            MupaArtworkBox(
                artworkUrl = artworkUrl,
                contentDescription = title,
                size = labelSize,
                shape = CircleShape,
                modifier = Modifier.border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.18f),
                    shape = CircleShape,
                ),
            )

            // Tiny metallic center spindle hole
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFE0E2E8),
                                Color(0xFF7B7E88),
                                Color(0xFF2B2D35),
                            ),
                        ),
                    )
                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0A0A0D)),
                )
            }
        }

        // Stationary diagonal specular sheen over the spinning vinyl grooves
        Spacer(
            modifier = Modifier
                .size(discSize)
                .drawBehind {
                    val radius = size.minDimension * 0.5f
                    val center = Offset(radius, radius)
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.08f to Color.White.copy(alpha = 0.09f),
                            0.14f to Color.White.copy(alpha = 0.16f),
                            0.21f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.58f to Color.White.copy(alpha = 0.08f),
                            0.64f to Color.White.copy(alpha = 0.14f),
                            0.72f to Color.Transparent,
                            1.00f to Color.Transparent,
                            center = center,
                        ),
                        radius = radius * 0.985f,
                        center = center,
                    )
                },
        )

        // Animated tonearm anchored at top-right corner
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = tonearmAngle
                    transformOrigin = TransformOrigin(0.85f, 0.12f)
                }
                .drawBehind {
                    drawTonearm(
                        isPlaying = isPlaying,
                        accentColor = accentColor,
                    )
                },
        )
    }
}

