package com.xeno.mupa.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val VinylObsidian = Color(0xFF09090B)
private val VinylBlack = Color(0xFF0B0B0E)
private val VinylEdgeHighlight = Color(0xFF282832)

/**
 * Flagship full-bleed half-left oversized Vinyl Turntable stage.
 *
 * Features a giant obsidian LP record bleeding off the left edge (~40%), stationary
 * light-responsive cross-groove specular sheen, rotating 33.3 RPM album label and subtle
 * groove glint driven at 120 Hz via `withFrameNanos` inside `graphicsLayer`, and a
 * machined brushed-aluminum progressive tonearm anchored top-right that tracks
 * `progressFraction` across the playing grooves.
 */
@Composable
fun MupaVinylTurntableStage(
    artworkUrl: String?,
    title: String,
    isPlaying: Boolean,
    progressFraction: Float,
    accentColor: Color,
    statusBarTopDp: Dp = 0.dp,
    isPreview: Boolean = false,
    trackKey: String = artworkUrl ?: title,
    transitionDir: Int = 1,
    dragOffsetPxProvider: () -> Float = { 0f },
    morphProgressProvider: () -> Float = { 1f },
    sharedDiscAngle: MutableFloatState? = null,
    onConsumeDragForSwap: (() -> Float)? = null,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val allowMotion = !appearance.isPerformanceMode && !isThermalSaver && !isPreview

    val discAngle = sharedDiscAngle ?: remember { mutableFloatStateOf(0f) }

    // Record-swap state for flagship Next/Prev vinyl transition (outgoing disc glides off, new LP rolls in, tonearm lifts & drops)
    var activeTrackKey by remember { mutableStateOf(trackKey) }
    var displayedArtworkUrl by remember { mutableStateOf(artworkUrl) }
    var displayedTitle by remember { mutableStateOf(title) }
    var outgoingArtworkUrl by remember { mutableStateOf<String?>(null) }
    var outgoingTitle by remember { mutableStateOf("") }
    var activeSwapDir by remember { mutableIntStateOf(1) }
    var swapStartDragPx by remember { mutableFloatStateOf(0f) }
    var isSwappingDisc by remember { mutableStateOf(false) }
    val discSwapAnim = remember { Animatable(1f) }
    val swapEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    LaunchedEffect(trackKey, artworkUrl, title, allowMotion, isPreview) {
        if (trackKey == activeTrackKey) {
            displayedArtworkUrl = artworkUrl
            displayedTitle = title
            return@LaunchedEffect
        }
        if (!allowMotion || isPreview) {
            activeTrackKey = trackKey
            displayedArtworkUrl = artworkUrl
            displayedTitle = title
            outgoingArtworkUrl = null
            swapStartDragPx = 0f
            isSwappingDisc = false
            discSwapAnim.snapTo(1f)
            return@LaunchedEffect
        }
        val consumedDragPx = onConsumeDragForSwap?.invoke() ?: 0f
        outgoingArtworkUrl = displayedArtworkUrl
        outgoingTitle = displayedTitle
        activeTrackKey = trackKey
        displayedArtworkUrl = artworkUrl
        displayedTitle = title
        activeSwapDir = if (transitionDir < 0) -1 else 1
        swapStartDragPx = consumedDragPx
        isSwappingDisc = true
        discSwapAnim.snapTo(0f)
        discSwapAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360, easing = swapEase),
        )
        outgoingArtworkUrl = null
        swapStartDragPx = 0f
        isSwappingDisc = false
    }

    // Only flip boolean on gesture/collapse threshold crossings (0 recompositions during 120 Hz frames)
    val isTonearmLiftedByGesture by remember(isPreview) {
        derivedStateOf {
            !isPreview && (kotlin.math.abs(dragOffsetPxProvider()) > 16f || morphProgressProvider() < 0.93f)
        }
    }

    LaunchedEffect(isPlaying, allowMotion, isSwappingDisc) {
        if (!isPlaying || !allowMotion || isSwappingDisc) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    // 33.3 RPM calibrated visual cadence (28 deg/sec)
                    discAngle.floatValue = (discAngle.floatValue + dtSec * 28f) % 360f
                }
                lastNanos = frameNanos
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

        val discDiameterPx = minOf(maxWidthPx * 1.24f, maxHeightPx * 0.64f)
        val discRadiusPx = discDiameterPx * 0.5f
        val centerX = maxWidthPx * 0.14f
        val centerY = statusBarTopPx + (maxHeightPx - statusBarTopPx) * 0.395f
        val discCenter = Offset(centerX, centerY)

        val labelDiameterPx = discDiameterPx * 0.48f
        val labelRadiusPx = labelDiameterPx * 0.5f
        val discDiameterDp = with(density) { discDiameterPx.toDp() }
        val labelDiameterDp = with(density) { labelDiameterPx.toDp() }
        val discOrigin = if (maxWidthPx > 0f && maxHeightPx > 0f) {
            TransformOrigin(
                pivotFractionX = (centerX / maxWidthPx).coerceIn(0f, 1f),
                pivotFractionY = (centerY / maxHeightPx).coerceIn(0f, 1f),
            )
        } else {
            TransformOrigin.Center
        }

        // Top-right machined tonearm mount pivot positioned cleanly below top bar (`v`, title, Slowed, `⋮`)
        val topBarClearancePx = with(density) { 104.dp.toPx() }
        val pivotX = minOf(maxWidthPx * 0.875f, centerX + discRadiusPx * 1.18f)
        val pivotY = statusBarTopPx + topBarClearancePx + minOf(maxWidthPx * 0.04f, discRadiusPx * 0.08f)
        val pivotOffset = Offset(pivotX, pivotY)

        // Compute tonearm arm length & exact law-of-cosines groove sweep angles
        val pivotToCenterDist = hypot(pivotX - centerX, centerY - pivotY)
        val effectiveArmLenPx = maxOf(
            discRadiusPx * 0.96f,
            (pivotToCenterDist - discRadiusPx * 0.50f),
        ).coerceAtMost(discRadiusPx * 1.14f)

        val headshellBendDeg = 26f
        val headshellBendRad = headshellBendDeg * (PI / 180.0)
        val headshellLenPx = effectiveArmLenPx * 0.21f
        val shaftLenPx = effectiveArmLenPx * 0.805f

        val unrotatedTipX = -(headshellLenPx * sin(headshellBendRad)).toFloat()
        val unrotatedTipY = shaftLenPx + (headshellLenPx * cos(headshellBendRad)).toFloat()
        val stylusArmRadius = hypot(unrotatedTipX, unrotatedTipY)
        val intrinsicBendOffsetDeg = (atan2(-unrotatedTipX.toDouble(), unrotatedTipY.toDouble()) * (180.0 / PI)).toFloat()

        val (leadInAngle, leadOutAngle) = computeTonearmGrooveAngles(
            pivotToCenterDist = pivotToCenterDist,
            angleToCenterDeg = (atan2((pivotX - centerX).toDouble(), (centerY - pivotY).toDouble()) * (180.0 / PI)).toFloat(),
            stylusArmRadius = stylusArmRadius,
            intrinsicBendOffsetDeg = intrinsicBendOffsetDeg,
            outerGrooveRadius = discRadiusPx * 0.88f,
            innerGrooveRadius = discRadiusPx * 0.545f,
        )

        val clampedProgress = progressFraction.coerceIn(0f, 1f)
        val tonearmEngaged = (isPlaying && !isSwappingDisc && !isTonearmLiftedByGesture) || isPreview
        val targetTonearmAngle = if (tonearmEngaged) {
            leadInAngle + (leadOutAngle - leadInAngle) * clampedProgress
        } else {
            -14f
        }

        // Keep State object (no `by` delegate) so animated value is read ONLY inside graphicsLayer
        val tonearmAngleState = animateFloatAsState(
            targetValue = targetTonearmAngle,
            animationSpec = if (allowMotion) {
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                )
            } else {
                snap()
            },
            label = "mupaVinylStageTonearmAngle",
        )

        // 0. Outgoing vinyl record gliding cleanly away during Next/Prev track swap
        val outArt = outgoingArtworkUrl
        if (outArt != null || isSwappingDisc) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val swapP = discSwapAnim.value
                        val dir = activeSwapDir.toFloat()
                        val m = morphProgressProvider().coerceIn(0f, 1f)
                        val outAlpha = (1f - (swapP / 0.72f).coerceIn(0f, 1f)) *
                            ((m - 0.55f) / 0.35f).coerceIn(0f, 1f)
                        alpha = outAlpha
                        translationX = swapStartDragPx * (1f - swapP) - dir * swapP * discDiameterPx * 0.56f
                        translationY = swapP * 22.dp.toPx()
                        val outScale = 1f - 0.12f * swapP
                        scaleX = outScale
                        scaleY = outScale
                        rotationZ = -dir * swapP * 28f
                        transformOrigin = discOrigin
                    },
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawStageVinylSurface(
                                center = discCenter,
                                radius = discRadiusPx,
                                labelRadius = labelRadiusPx,
                                isPlaying = false,
                                accentColor = accentColor,
                            )
                        },
                )
                if (labelDiameterPx > 1f) {
                    Box(
                        modifier = Modifier
                            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                            .size(labelDiameterDp)
                            .graphicsLayer {
                                translationX = centerX - labelRadiusPx
                                translationY = centerY - labelRadiusPx
                                rotationZ = discAngle.floatValue
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        MupaArtworkBox(
                            artworkUrl = outArt,
                            contentDescription = outgoingTitle,
                            size = labelDiameterDp,
                            shape = CircleShape,
                            enableCrossfade = false,
                            modifier = Modifier.border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.20f),
                                shape = CircleShape,
                            ),
                        )
                    }
                }
            }
        }

        // 1-4. Active Vinyl Disc Group (responds physically to drag, Next/Prev roll-in, & sleeve retract on Mini collapse)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val m = morphProgressProvider().coerceIn(0f, 1f)
                    val retract = ((0.88f - m) / 0.56f).coerceIn(0f, 1f)
                    val retractEase = retract * retract * (3f - 2f * retract)
                    val morphSlideX = -retractEase * discDiameterPx * 0.38f
                    val morphScale = 1f - 0.10f * retractEase
                    val morphAlpha = 1f - retractEase

                    val swapP = discSwapAnim.value
                    val dragPx = dragOffsetPxProvider()
                    if (swapP < 0.999f) {
                        val dir = activeSwapDir.toFloat()
                        val inAlpha = ((swapP - 0.10f) / 0.68f).coerceIn(0f, 1f)
                        alpha = inAlpha * morphAlpha
                        translationX = morphSlideX + dir * (1f - swapP) * discDiameterPx * 0.34f
                        translationY = (1f - swapP) * 26.dp.toPx()
                        val inScale = (0.90f + 0.10f * swapP) * morphScale
                        scaleX = inScale
                        scaleY = inScale
                        rotationZ = dir * (1f - swapP) * 24f
                    } else {
                        val dragFollowX = dragPx * 0.48f
                        val dragFrac = (kotlin.math.abs(dragPx) / discDiameterPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        alpha = morphAlpha
                        translationX = morphSlideX + dragFollowX
                        translationY = 0f
                        val s = morphScale * (1f - 0.045f * dragFrac)
                        scaleX = s
                        scaleY = s
                        rotationZ = (dragPx / discDiameterPx.coerceAtLeast(1f)) * 22f
                    }
                    transformOrigin = discOrigin
                },
        ) {
            // 1. Stationary plinth drop shadow, subtle playing aura, obsidian vinyl base & concentric micro-grooves
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawStageVinylSurface(
                            center = discCenter,
                            radius = discRadiusPx,
                            labelRadius = labelRadiusPx,
                            isPlaying = isPlaying,
                            accentColor = accentColor,
                        )
                    },
            )

            // 2. Spinning subtle groove micro-glint (rotates underneath stationary specular sheen)
            if (discDiameterPx > 1f) {
                Spacer(
                    modifier = Modifier
                        .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                        .size(discDiameterDp)
                        .graphicsLayer {
                            translationX = centerX - discRadiusPx
                            translationY = centerY - discRadiusPx
                            rotationZ = discAngle.floatValue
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

            // 3. Stationary realistic cross-groove specular sheen (light stays fixed while record spins)
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawStationaryVinylSpecularSheen(
                            center = discCenter,
                            radius = discRadiusPx,
                            labelRadius = labelRadiusPx,
                        )
                    },
            )

            // 4. Rotating circular album cover (48% of disc diameter) + machined metallic spindle hole
            // Crossfades seamlessly with `mupa_morphing_cover` over morph 0.96..0.88 (0 double-cover ghosting!)
            if (labelDiameterPx > 1f) {
                Box(
                    modifier = Modifier
                        .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                        .size(labelDiameterDp)
                        .graphicsLayer {
                            val m = morphProgressProvider().coerceIn(0f, 1f)
                            alpha = if (isPreview) 1f else ((m - 0.88f) / 0.08f).coerceIn(0f, 1f)
                            translationX = centerX - labelRadiusPx
                            translationY = centerY - labelRadiusPx
                            rotationZ = discAngle.floatValue
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    MupaArtworkBox(
                        artworkUrl = displayedArtworkUrl,
                        contentDescription = displayedTitle,
                        size = labelDiameterDp,
                        shape = CircleShape,
                        enableCrossfade = false,
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.20f),
                            shape = CircleShape,
                        ),
                    )

                    // Subtle pressed paper indentation ring around center spindle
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

                    // Machined metallic spindle center hole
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

        // 5A. Stationary dark-anodized mounting slab & gimbal plinth in top-right (retracts gently right on Mini collapse)
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val m = morphProgressProvider().coerceIn(0f, 1f)
                    val retract = ((0.88f - m) / 0.56f).coerceIn(0f, 1f)
                    val retractEase = retract * retract * (3f - 2f * retract)
                    alpha = 1f - retractEase
                    translationX = retractEase * 48.dp.toPx()
                }
                .drawBehind {
                    drawTonearmMountingSlab(
                        pivot = pivotOffset,
                        discRadius = discRadiusPx,
                        isPlaying = tonearmEngaged,
                        accentColor = accentColor,
                    )
                },
        )

        // 5B. Articulated brushed-aluminum progressive tonearm (0 recompositions during swing)
        val armOrigin = if (maxWidthPx > 0f && maxHeightPx > 0f) {
            TransformOrigin(
                pivotFractionX = pivotX / maxWidthPx,
                pivotFractionY = pivotY / maxHeightPx,
            )
        } else {
            TransformOrigin.Center
        }

        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val m = morphProgressProvider().coerceIn(0f, 1f)
                    val retract = ((0.88f - m) / 0.56f).coerceIn(0f, 1f)
                    val retractEase = retract * retract * (3f - 2f * retract)
                    alpha = 1f - retractEase
                    translationX = retractEase * 48.dp.toPx()
                    rotationZ = tonearmAngleState.value
                    transformOrigin = armOrigin
                }
                .drawBehind {
                    drawStageProgressiveTonearm(
                        pivot = pivotOffset,
                        shaftLen = shaftLenPx,
                        headshellLen = headshellLenPx,
                        headshellBendDeg = headshellBendDeg,
                        discRadius = discRadiusPx,
                        isPlaying = tonearmEngaged,
                        accentColor = accentColor,
                    )
                },
        )
    }
}

private fun computeTonearmGrooveAngles(
    pivotToCenterDist: Float,
    angleToCenterDeg: Float,
    stylusArmRadius: Float,
    intrinsicBendOffsetDeg: Float,
    outerGrooveRadius: Float,
    innerGrooveRadius: Float,
): Pair<Float, Float> {
    if (pivotToCenterDist <= 1f || stylusArmRadius <= 1f) {
        return 14f to 34f
    }
    fun angleForTargetRadius(targetR: Float): Float {
        val numerator =
            pivotToCenterDist * pivotToCenterDist +
                stylusArmRadius * stylusArmRadius -
                targetR * targetR
        val denominator = 2f * pivotToCenterDist * stylusArmRadius
        val cosDelta = (numerator / denominator).coerceIn(-1f, 1f)
        val deltaDeg = (acos(cosDelta.toDouble()) * (180.0 / PI)).toFloat()
        return (angleToCenterDeg - deltaDeg - intrinsicBendOffsetDeg).coerceIn(6f, 44f)
    }
    val leadIn = angleForTargetRadius(outerGrooveRadius)
    val leadOut = angleForTargetRadius(innerGrooveRadius).coerceAtLeast(leadIn + 10f)
    return leadIn to leadOut
}

private fun DrawScope.drawStageVinylSurface(
    center: Offset,
    radius: Float,
    labelRadius: Float,
    isPlaying: Boolean,
    accentColor: Color,
) {
    if (radius <= 1f) return

    // Deep plinth soft drop shadow
    val shadowCenter = Offset(center.x + radius * 0.025f, center.y + radius * 0.042f)
    drawCircle(
        brush = Brush.radialGradient(
            0.00f to Color.Black.copy(alpha = 0.72f),
            0.84f to Color.Black.copy(alpha = 0.48f),
            0.96f to Color.Black.copy(alpha = 0.18f),
            1.00f to Color.Transparent,
            center = shadowCenter,
            radius = radius * 1.08f,
        ),
        radius = radius * 1.08f,
        center = shadowCenter,
    )

    // Subtle playing accent aura behind the disc
    if (isPlaying) {
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to accentColor.copy(alpha = 0.22f),
                0.78f to accentColor.copy(alpha = 0.10f),
                1.00f to Color.Transparent,
                center = center,
                radius = radius * 1.07f,
            ),
            radius = radius * 1.07f,
            center = center,
        )
    }

    // Obsidian vinyl disc body with subtle radial tonal depth
    drawCircle(
        brush = Brush.radialGradient(
            0.00f to Color(0xFF14141A),
            0.52f to Color(0xFF0E0E13),
            0.78f to VinylObsidian,
            0.95f to Color(0xFF060608),
            1.00f to Color(0xFF15151C),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )

    // Outer beveled machined vinyl rim
    drawCircle(
        color = Color(0xFF2B2C37),
        radius = radius - 0.9.dp.toPx(),
        center = center,
        style = Stroke(width = 1.6.dp.toPx()),
    )
    drawCircle(
        color = Color.Black.copy(alpha = 0.65f),
        radius = radius - 2.4.dp.toPx(),
        center = center,
        style = Stroke(width = 1.dp.toPx()),
    )

    // Concentric micro-grooves across the playing band
    val innerR = labelRadius * 1.07f
    val outerR = radius * 0.965f
    val grooveCount = 44
    val step = (outerR - innerR) / grooveCount
    val microStroke = 0.65.dp.toPx()

    for (i in 0..grooveCount) {
        val r = innerR + step * i
        val alpha = when {
            i % 4 == 0 -> 0.052f
            i % 2 == 0 -> 0.032f
            else -> 0.018f
        }
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = r,
            center = center,
            style = Stroke(width = microStroke),
        )
    }

    // 4 glossy silent track-divider bands (authentic LP track spacing)
    val trackBandFractions = floatArrayOf(0.585f, 0.705f, 0.818f, 0.915f)
    val bandWidth = (radius * 0.011f).coerceAtLeast(1.8.dp.toPx())
    for (frac in trackBandFractions) {
        val bandR = radius * frac
        if (bandR > innerR && bandR < outerR) {
            drawCircle(
                color = Color(0xFF050507).copy(alpha = 0.82f),
                radius = bandR,
                center = center,
                style = Stroke(width = bandWidth),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.095f),
                radius = bandR + bandWidth * 0.52f,
                center = center,
                style = Stroke(width = 0.65.dp.toPx()),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = bandR - bandWidth * 0.52f,
                center = center,
                style = Stroke(width = 0.55.dp.toPx()),
            )
        }
    }

    // Glossy lead-out run-off area just outside album art label
    drawCircle(
        color = Color(0xFF050507).copy(alpha = 0.70f),
        radius = labelRadius * 1.035f,
        center = center,
        style = Stroke(width = labelRadius * 0.06f),
    )
    drawCircle(
        color = accentColor.copy(alpha = 0.18f),
        radius = labelRadius * 1.018f,
        center = center,
        style = Stroke(width = 0.9.dp.toPx()),
    )
}

private fun DrawScope.drawSpinningGrooveGlint(
    radius: Float,
    labelRatio: Float,
    accentColor: Color,
) {
    if (radius <= 1f) return
    val center = Offset(radius, radius)
    val innerR = radius * (labelRatio + 0.04f)
    val outerR = radius * 0.96f
    val ringWidth = (outerR - innerR).coerceAtLeast(1f)
    val midR = (innerR + outerR) * 0.5f

    // Subtle organic vinyl pressing micro-variation that rotates with the record
    drawCircle(
        brush = Brush.sweepGradient(
            0.00f to Color.Transparent,
            0.12f to Color.White.copy(alpha = 0.035f),
            0.22f to Color.Transparent,
            0.48f to Color.Transparent,
            0.60f to accentColor.copy(alpha = 0.045f),
            0.70f to Color.Transparent,
            1.00f to Color.Transparent,
            center = center,
        ),
        radius = midR,
        center = center,
        style = Stroke(width = ringWidth),
    )

    // Delicate spinning micro-notch on the outer lead-in rim to cue rotation subtly
    drawCircle(
        brush = Brush.sweepGradient(
            0.00f to Color.Transparent,
            0.05f to Color.White.copy(alpha = 0.09f),
            0.10f to Color.Transparent,
            0.50f to Color.Transparent,
            0.55f to Color.White.copy(alpha = 0.07f),
            0.60f to Color.Transparent,
            1.00f to Color.Transparent,
            center = center,
        ),
        radius = radius * 0.94f,
        center = center,
        style = Stroke(width = 1.2.dp.toPx()),
    )
}

private fun DrawScope.drawStationaryVinylSpecularSheen(
    center: Offset,
    radius: Float,
    labelRadius: Float,
) {
    if (radius <= 1f) return
    val innerR = labelRadius * 1.02f
    val outerR = radius * 0.985f
    val ringWidth = (outerR - innerR).coerceAtLeast(1f)
    val midR = (innerR + outerR) * 0.5f

    // Primary cross-groove light reflection cone (diagonal-horizontal studio axis)
    drawCircle(
        brush = Brush.sweepGradient(
            0.00f to Color.White.copy(alpha = 0.05f),
            0.04f to Color.White.copy(alpha = 0.16f),
            0.08f to Color.White.copy(alpha = 0.22f),
            0.13f to Color.White.copy(alpha = 0.08f),
            0.20f to Color.Transparent,
            0.44f to Color.Transparent,
            0.52f to Color.White.copy(alpha = 0.07f),
            0.57f to Color.White.copy(alpha = 0.17f),
            0.62f to Color.White.copy(alpha = 0.10f),
            0.69f to Color.Transparent,
            0.88f to Color.Transparent,
            0.94f to Color.White.copy(alpha = 0.06f),
            1.00f to Color.White.copy(alpha = 0.05f),
            center = center,
        ),
        radius = midR,
        center = center,
        style = Stroke(width = ringWidth),
    )

    // Secondary narrow crisp specular highlight along top-right sweeping arc
    drawCircle(
        brush = Brush.sweepGradient(
            0.00f to Color.Transparent,
            0.055f to Color.White.copy(alpha = 0.11f),
            0.075f to Color.White.copy(alpha = 0.18f),
            0.095f to Color.Transparent,
            0.85f to Color.Transparent,
            0.90f to Color.White.copy(alpha = 0.12f),
            0.93f to Color.Transparent,
            1.00f to Color.Transparent,
            center = center,
        ),
        radius = midR,
        center = center,
        style = Stroke(width = ringWidth * 0.86f),
    )
}

private fun DrawScope.drawTonearmMountingSlab(
    pivot: Offset,
    discRadius: Float,
    isPlaying: Boolean,
    accentColor: Color,
) {
    val slabWidth = (discRadius * 0.30f).coerceIn(34.dp.toPx(), 78.dp.toPx())
    val slabHeight = (discRadius * 0.34f).coerceIn(38.dp.toPx(), 88.dp.toPx())
    val corner = CornerRadius(slabWidth * 0.26f, slabWidth * 0.26f)
    val topLeft = Offset(pivot.x - slabWidth * 0.50f, pivot.y - slabHeight * 0.46f)
    val slabSize = Size(slabWidth, slabHeight)

    // Soft plinth cast shadow under mounting slab
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.56f),
        topLeft = Offset(topLeft.x + 2.dp.toPx(), topLeft.y + 5.dp.toPx()),
        size = slabSize,
        cornerRadius = corner,
    )

    // Dark anodized brushed aluminum mounting plate
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF2B2E38),
                Color(0xFF1B1D24),
                Color(0xFF121318),
            ),
            start = topLeft,
            end = Offset(topLeft.x + slabWidth, topLeft.y + slabHeight),
        ),
        topLeft = topLeft,
        size = slabSize,
        cornerRadius = corner,
    )

    // Subtle top-left bevel highlight
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.05f),
                Color.Transparent,
            ),
            start = topLeft,
            end = Offset(topLeft.x + slabWidth, topLeft.y + slabHeight),
        ),
        topLeft = topLeft,
        size = slabSize,
        cornerRadius = corner,
        style = Stroke(width = 1.dp.toPx()),
    )

    // 4 micro recessed anodized hex bolts at corners
    val boltInset = slabWidth * 0.16f
    val boltR = (slabWidth * 0.036f).coerceIn(1.2.dp.toPx(), 2.4.dp.toPx())
    val bolts = arrayOf(
        Offset(topLeft.x + boltInset, topLeft.y + boltInset),
        Offset(topLeft.x + slabWidth - boltInset, topLeft.y + boltInset),
        Offset(topLeft.x + boltInset, topLeft.y + slabHeight - boltInset),
        Offset(topLeft.x + slabWidth - boltInset, topLeft.y + slabHeight - boltInset),
    )
    for (pt in bolts) {
        drawCircle(color = Color(0xFF0A0A0D), radius = boltR * 1.2f, center = pt)
        drawCircle(color = Color(0xFF4B4F5C), radius = boltR * 0.75f, center = pt)
    }

    // Concentric machined gimbal base collar on the slab
    val collarR = slabWidth * 0.34f
    drawCircle(
        color = Color(0xFF0D0E12),
        radius = collarR * 1.08f,
        center = pivot,
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF3E424E),
                Color(0xFF21242D),
                Color(0xFF14161C),
            ),
            center = pivot,
            radius = collarR,
        ),
        radius = collarR,
        center = pivot,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.20f),
        radius = collarR,
        center = pivot,
        style = Stroke(width = 0.9.dp.toPx()),
    )

    // Tiny status indicator LED on lower-left corner of mounting slab
    val ledPos = Offset(topLeft.x + slabWidth * 0.24f, topLeft.y + slabHeight * 0.84f)
    val ledR = (slabWidth * 0.042f).coerceIn(1.5.dp.toPx(), 2.8.dp.toPx())
    if (isPlaying) {
        drawCircle(
            color = accentColor.copy(alpha = 0.34f),
            radius = ledR * 2.4f,
            center = ledPos,
        )
    }
    drawCircle(
        color = if (isPlaying) accentColor else Color(0xFF4A4E59),
        radius = ledR,
        center = ledPos,
    )
}

private fun DrawScope.drawStageProgressiveTonearm(
    pivot: Offset,
    shaftLen: Float,
    headshellLen: Float,
    headshellBendDeg: Float,
    discRadius: Float,
    isPlaying: Boolean,
    accentColor: Color,
) {
    if (shaftLen <= 1f || headshellLen <= 1f) return

    val tubeWidth = (discRadius * 0.024f).coerceIn(2.6.dp.toPx(), 6.8.dp.toPx())
    val elbow = Offset(pivot.x, pivot.y + shaftLen)
    val counterweightDist = (discRadius * 0.145f).coerceIn(16.dp.toPx(), 40.dp.toPx())
    val counterweightTop = Offset(pivot.x, pivot.y - counterweightDist)
    val shadowShift = Offset(3.dp.toPx(), 6.dp.toPx())

    val bendRad = headshellBendDeg * (PI / 180.0)
    val headshellEnd = Offset(
        x = elbow.x - (headshellLen * sin(bendRad)).toFloat(),
        y = elbow.y + (headshellLen * cos(bendRad)).toFloat(),
    )

    // 1. Soft drop shadow beneath entire articulated tonearm
    drawLine(
        color = Color.Black.copy(alpha = 0.44f),
        start = counterweightTop + shadowShift,
        end = elbow + shadowShift,
        strokeWidth = tubeWidth * 1.25f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.Black.copy(alpha = 0.46f),
        start = elbow + shadowShift,
        end = headshellEnd + shadowShift,
        strokeWidth = tubeWidth * 1.85f,
        cap = StrokeCap.Round,
    )

    // 2. Counterweight rear stem + machined anodized counterweight cap
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF6B707D), Color(0xFFD5D9E3), Color(0xFF565A66)),
            startX = pivot.x - tubeWidth * 0.6f,
            endX = pivot.x + tubeWidth * 0.6f,
        ),
        start = counterweightTop,
        end = pivot,
        strokeWidth = tubeWidth * 0.92f,
        cap = StrokeCap.Round,
    )
    val cwW = tubeWidth * 2.55f
    val cwH = counterweightDist * 0.56f
    val cwTopLeft = Offset(pivot.x - cwW * 0.5f, counterweightTop.y - cwH * 0.25f)
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF282B34), Color(0xFF5E6370), Color(0xFF1F2129)),
            startX = cwTopLeft.x,
            endX = cwTopLeft.x + cwW,
        ),
        topLeft = cwTopLeft,
        size = Size(cwW, cwH),
        cornerRadius = CornerRadius(tubeWidth * 0.45f, tubeWidth * 0.45f),
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.22f),
        topLeft = cwTopLeft,
        size = Size(cwW, cwH),
        cornerRadius = CornerRadius(tubeWidth * 0.45f, tubeWidth * 0.45f),
        style = Stroke(width = 0.75.dp.toPx()),
    )
    // Tracking force dial micro-band on counterweight
    drawLine(
        color = Color(0xFFC8CCD6).copy(alpha = 0.65f),
        start = Offset(cwTopLeft.x + 1.dp.toPx(), cwTopLeft.y + cwH * 0.72f),
        end = Offset(cwTopLeft.x + cwW - 1.dp.toPx(), cwTopLeft.y + cwH * 0.72f),
        strokeWidth = 0.9.dp.toPx(),
    )

    // 3. Brushed aluminum tonearm tube (pivot -> elbow)
    val tubeBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF7B808E),
            Color(0xFFF1F3F8),
            Color(0xFFB5BAC6),
            Color(0xFF5D6270),
        ),
        startX = pivot.x - tubeWidth * 0.55f,
        endX = pivot.x + tubeWidth * 0.55f,
    )
    drawLine(
        brush = tubeBrush,
        start = pivot,
        end = elbow,
        strokeWidth = tubeWidth,
        cap = StrokeCap.Round,
    )
    // Crisp brushed aluminum specular streak
    drawLine(
        color = Color.White.copy(alpha = 0.55f),
        start = Offset(pivot.x - tubeWidth * 0.14f, pivot.y + tubeWidth),
        end = Offset(elbow.x - tubeWidth * 0.14f, elbow.y - tubeWidth * 0.3f),
        strokeWidth = (tubeWidth * 0.22f).coerceAtLeast(0.8.dp.toPx()),
        cap = StrokeCap.Round,
    )

    // 4. Anodized collar sleeve just below pivot gimbal
    val collarW = tubeWidth * 1.55f
    val collarH = tubeWidth * 2.2f
    val collarTop = pivot.y + (discRadius * 0.065f).coerceIn(7.dp.toPx(), 18.dp.toPx())
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF1F2128), Color(0xFF474B57), Color(0xFF181A20)),
            startX = pivot.x - collarW * 0.5f,
            endX = pivot.x + collarW * 0.5f,
        ),
        topLeft = Offset(pivot.x - collarW * 0.5f, collarTop),
        size = Size(collarW, collarH),
        cornerRadius = CornerRadius(tubeWidth * 0.3f, tubeWidth * 0.3f),
    )

    // 5. Machined pivot gimbal block centered on pivot
    val gimbalW = tubeWidth * 3.1f
    val gimbalH = tubeWidth * 2.6f
    val gimbalTopLeft = Offset(pivot.x - gimbalW * 0.5f, pivot.y - gimbalH * 0.5f)
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF4D515E), Color(0xFF272A33), Color(0xFF191B22)),
            start = gimbalTopLeft,
            end = Offset(gimbalTopLeft.x + gimbalW, gimbalTopLeft.y + gimbalH),
        ),
        topLeft = gimbalTopLeft,
        size = Size(gimbalW, gimbalH),
        cornerRadius = CornerRadius(tubeWidth * 0.55f, tubeWidth * 0.55f),
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.24f),
        topLeft = gimbalTopLeft,
        size = Size(gimbalW, gimbalH),
        cornerRadius = CornerRadius(tubeWidth * 0.55f, tubeWidth * 0.55f),
        style = Stroke(width = 0.85.dp.toPx()),
    )
    // Center precision bearing cap
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFE6E9F0), Color(0xFF8B909D), Color(0xFF3E424D)),
            center = pivot,
            radius = tubeWidth * 0.95f,
        ),
        radius = tubeWidth * 0.95f,
        center = pivot,
    )
    drawCircle(
        color = Color(0xFF181A21),
        radius = tubeWidth * 0.36f,
        center = pivot,
    )

    // 6. Angled Headshell (26 deg bend) + Cartridge + Finger Lift + Stylus Tip
    rotate(degrees = headshellBendDeg, pivot = elbow) {
        val neckLen = headshellLen * 0.22f
        val bodyLen = headshellLen * 0.78f
        val shellW = tubeWidth * 2.35f
        val bodyTop = elbow.y + neckLen

        // Headshell locking collar at elbow
        drawRoundRect(
            color = Color(0xFF262933),
            topLeft = Offset(elbow.x - tubeWidth * 0.78f, elbow.y - tubeWidth * 0.3f),
            size = Size(tubeWidth * 1.56f, neckLen + tubeWidth * 0.5f),
            cornerRadius = CornerRadius(tubeWidth * 0.35f, tubeWidth * 0.35f),
        )

        // Brushed aluminum finger lift hook extending off outer-right flank
        val liftStart = Offset(elbow.x + shellW * 0.42f, bodyTop + bodyLen * 0.30f)
        val liftMid = Offset(elbow.x + shellW * 1.18f, bodyTop + bodyLen * 0.38f)
        val liftTip = Offset(elbow.x + shellW * 1.38f, bodyTop + bodyLen * 0.56f)
        drawLine(
            color = Color(0xFFD2D6E0),
            start = liftStart,
            end = liftMid,
            strokeWidth = (tubeWidth * 0.36f).coerceAtLeast(1.2.dp.toPx()),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color(0xFFE8EBF2),
            start = liftMid,
            end = liftTip,
            strokeWidth = (tubeWidth * 0.34f).coerceAtLeast(1.1.dp.toPx()),
            cap = StrokeCap.Round,
        )

        // Anodized headshell carrier body
        val shellTopLeft = Offset(elbow.x - shellW * 0.5f, bodyTop)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF393C47), Color(0xFF1B1D24), Color(0xFF121318)),
                start = shellTopLeft,
                end = Offset(shellTopLeft.x + shellW, bodyTop + bodyLen),
            ),
            topLeft = shellTopLeft,
            size = Size(shellW, bodyLen),
            cornerRadius = CornerRadius(tubeWidth * 0.55f, tubeWidth * 0.55f),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.26f),
            topLeft = shellTopLeft,
            size = Size(shellW, bodyLen),
            cornerRadius = CornerRadius(tubeWidth * 0.55f, tubeWidth * 0.55f),
            style = Stroke(width = 0.85.dp.toPx()),
        )

        // Top metallic spine highlight along headshell
        drawLine(
            color = Color.White.copy(alpha = 0.36f),
            start = Offset(elbow.x, bodyTop + bodyLen * 0.14f),
            end = Offset(elbow.x, bodyTop + bodyLen * 0.78f),
            strokeWidth = (tubeWidth * 0.34f).coerceAtLeast(1.1.dp.toPx()),
            cap = StrokeCap.Round,
        )

        // Stylus cartridge tip accent marker right at contact point
        val stylusY = elbow.y + headshellLen
        drawCircle(
            color = if (isPlaying) accentColor.copy(alpha = 0.90f) else Color(0xFF8C909C),
            radius = (tubeWidth * 0.38f).coerceAtLeast(1.3.dp.toPx()),
            center = Offset(elbow.x, stylusY - tubeWidth * 0.28f),
        )
    }
}

/**
 * Compact 1:1 square spinning vinyl turntable artwork deck (used in landscape/compact views).
 *
 * Uses a `withFrameNanos` loop updating a `MutableFloatState` read exclusively inside
 * `Modifier.graphicsLayer { rotationZ = ... }` for zero recompositions per frame.
 * Pauses seamlessly at its current angle when playback pauses or thermal/performance mode activates.
 */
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

    LaunchedEffect(isPlaying, allowMotion) {
        if (!isPlaying || !allowMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    discAngle.floatValue = (discAngle.floatValue + dtSec * 36f) % 360f
                }
                lastNanos = frameNanos
            }
        }
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 2f else -22f,
        animationSpec = if (allowMotion) {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow,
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
        val discSize = side * 0.90f
        val labelSize = discSize * 0.44f

        // Stationary plinth ambient shadow & subtle metallic platter recess
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val outerRadius = size.minDimension * 0.485f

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

private fun DrawScope.drawVinylDiscGrooves(accentColor: Color) {
    val radius = size.minDimension * 0.5f
    val center = Offset(radius, radius)

    // Glossy obsidian vinyl base
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF14141A),
                VinylBlack,
                Color(0xFF07070A),
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )

    // Outer bevel edge highlight
    drawCircle(
        color = VinylEdgeHighlight,
        radius = radius - 1.dp.toPx(),
        center = center,
        style = Stroke(width = 1.4.dp.toPx()),
    )

    // Concentric micro-grooves across the playing band (49% .. 95% of disc radius)
    val grooveCount = 28
    val innerR = radius * 0.49f
    val outerR = radius * 0.955f
    val step = (outerR - innerR) / grooveCount
    val strokePx = 0.65.dp.toPx()

    for (i in 0..grooveCount) {
        val r = innerR + step * i
        val isTrackDivider = i == 0 || i == 9 || i == 19 || i == grooveCount
        val grooveAlpha = if (isTrackDivider) 0.12f else if (i % 2 == 0) 0.055f else 0.028f
        drawCircle(
            color = Color.White.copy(alpha = grooveAlpha),
            radius = r,
            center = center,
            style = Stroke(width = if (isTrackDivider) strokePx * 1.35f else strokePx),
        )
    }

    // Subtle accent micro-glint along the lead-out groove around the label
    drawCircle(
        color = accentColor.copy(alpha = 0.22f),
        radius = radius * 0.462f,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
    )
}

private fun DrawScope.drawTonearm(
    isPlaying: Boolean,
    accentColor: Color,
) {
    val w = size.width
    val h = size.height
    val pivot = Offset(w * 0.85f, h * 0.12f)
    val elbow = Offset(w * 0.80f, h * 0.45f)
    val headshellStart = Offset(w * 0.72f, h * 0.62f)
    val headshellEnd = Offset(w * 0.685f, h * 0.685f)
    val counterweight = Offset(w * 0.865f, h * 0.055f)

    val armStroke = (w * 0.018f).coerceAtLeast(3.dp.toPx())
    val shadowOffset = Offset(2.dp.toPx(), 4.dp.toPx())

    // Soft cast shadow under tonearm
    drawLine(
        color = Color.Black.copy(alpha = 0.42f),
        start = pivot + shadowOffset,
        end = elbow + shadowOffset,
        strokeWidth = armStroke * 1.15f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.Black.copy(alpha = 0.42f),
        start = elbow + shadowOffset,
        end = headshellEnd + shadowOffset,
        strokeWidth = armStroke * 1.15f,
        cap = StrokeCap.Round,
    )

    // Counterweight stem + cylinder
    drawLine(
        color = Color(0xFF9EA2AE),
        start = counterweight,
        end = pivot,
        strokeWidth = armStroke * 0.9f,
        cap = StrokeCap.Round,
    )
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF494C56), Color(0xFF1F2128)),
        ),
        radius = w * 0.032f,
        center = counterweight,
    )

    // Metallic tonearm shaft (pivot -> elbow -> headshell)
    val shaftBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFE6E8EF),
            Color(0xFF8F94A3),
            Color(0xFFD2D5DF),
        ),
        start = pivot,
        end = headshellStart,
    )
    drawLine(
        brush = shaftBrush,
        start = pivot,
        end = elbow,
        strokeWidth = armStroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        brush = shaftBrush,
        start = elbow,
        end = headshellStart,
        strokeWidth = armStroke * 0.92f,
        cap = StrokeCap.Round,
    )

    // Headshell & cartridge
    drawLine(
        color = Color(0xFF20222A),
        start = headshellStart,
        end = headshellEnd,
        strokeWidth = armStroke * 2.15f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.White.copy(alpha = 0.35f),
        start = headshellStart,
        end = headshellEnd,
        strokeWidth = armStroke * 0.55f,
        cap = StrokeCap.Round,
    )

    // Pivot gimbal base housing
    val baseRadius = w * 0.068f
    drawCircle(
        color = Color.Black.copy(alpha = 0.45f),
        radius = baseRadius * 1.08f,
        center = Offset(pivot.x, pivot.y + 2.dp.toPx()),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF3A3D48),
                Color(0xFF1E2027),
                Color(0xFF131419),
            ),
            center = pivot,
            radius = baseRadius,
        ),
        radius = baseRadius,
        center = pivot,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.22f),
        radius = baseRadius,
        center = pivot,
        style = Stroke(width = 1.dp.toPx()),
    )
    drawCircle(
        color = Color(0xFFC8CCD6),
        radius = baseRadius * 0.42f,
        center = pivot,
    )
    drawCircle(
        color = if (isPlaying) accentColor else Color(0xFF4B4E59),
        radius = baseRadius * 0.16f,
        center = pivot,
    )
}
