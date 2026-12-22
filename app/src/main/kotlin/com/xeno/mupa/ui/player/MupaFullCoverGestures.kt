package com.xeno.mupa.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.haptic.MupaHaptics
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Modular Full Cover gesture handler (v6.3.0 Hyper-Zero Engine):
 * Dipisahkan dari MupaPlayerOverlayHost untuk mencegah R8 VerifyError pada lambda raksasa,
 * mempercepat kompilasi inkremental, dan menjaga scope Compose tetap 100% skippable.
 */
internal fun buildFullCoverGestureModifier(
    sheetState: MupaPlayerSheetState,
    density: Density,
    haptics: MupaHaptics,
    coverScope: CoroutineScope,
    styleSelectorState: MupaStyleSelectorState,
    vinylCarouselState: MupaVinylCarouselState,
    fullCoverDragAnim: Animatable<Float, *>,
    coverCarouselAnim: Animatable<Float, *>,
    fullWidthPx: Float,
    fullHeightPx: Float,
    statusTopPx: Float,
    fullCoverSizePx: Float,
    coverSlideStridePx: Float,
    coverMaxDragPx: Float,
    coverSwipeDeadZonePx: Float,
    coverSkipThresholdPx: Float,
    safeMinDownDragPx: Float,
    collapseVelocityThreshold: Float,
    stayExpandedThreshold: Float,
    isLandscapeLayout: Boolean,
    sheetOverlayVisible: Boolean,
    isCinemaMode: Boolean,
    showInlineLyrics: Boolean,
    swipeSensitivity: Int,
    hostOriginXProvider: () -> Float,
    hostOriginYProvider: () -> Float,
    gestureZoneOffsetXProvider: () -> Float,
    gestureZoneOffsetYProvider: () -> Float,
    onGestureZoneOffset: (Float, Float) -> Unit,
    activeFullPlayerStyleProvider: () -> FullPlayerStyle,
    nextPreviewProvider: () -> Track?,
    prevPreviewProvider: () -> Track?,
    trackArtUrlProvider: () -> String?,
    playerIsPlayingProvider: () -> Boolean,
    playerDurationMsProvider: () -> Long,
    playerProgressFractionProvider: () -> Float,
    hasIncomingCoverProvider: () -> Boolean,
    onSetTransitionDir: (Int) -> Unit,
    onStartCarouselHandoff: (Float, Float, Track) -> Unit,
    onSetFallbackSwipeStart: (Float, Float) -> Unit,
    onRawSkipNext: () -> Unit,
    onRawSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
): Modifier = Modifier
    .onGloballyPositioned { coords ->
        val pos = coords.positionInRoot()
        onGestureZoneOffset(pos.x - hostOriginXProvider(), pos.y - hostOriginYProvider())
    }
    .pointerInput(
        sheetState,
        fullWidthPx,
        fullHeightPx,
        fullCoverSizePx,
        isLandscapeLayout,
        sheetOverlayVisible,
        isCinemaMode,
        showInlineLyrics,
        swipeSensitivity,
    ) {
        val velocityTracker = VelocityTracker()
        val topBarClearancePx = with(density) { 104.dp.toPx() }
        val tonearmGrabRadiusPx = with(density) { 26.dp.toPx() }
        var tonearmFadeJob: kotlinx.coroutines.Job? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.isConsumed || sheetState.progress < 0.5f || isCinemaMode || sheetOverlayVisible || showInlineLyrics || styleSelectorState.isVisible) {
                return@awaitEachGesture
            }
            val isPortraitVinylAtDown = activeFullPlayerStyleProvider() == FullPlayerStyle.VINYL_TURNTABLE && !isLandscapeLayout
            if (isPortraitVinylAtDown && vinylCarouselState.away > 0.002f) {
                vinylCarouselState.hold()
            }
            val durAtDown = playerDurationMsProvider()
            if (isPortraitVinylAtDown && sheetState.progress >= 0.92f && durAtDown > 0L) {
                val rootDownPos = Offset(down.position.x + gestureZoneOffsetXProvider(), down.position.y + gestureZoneOffsetYProvider())
                val metrics = computeVinylStageMetrics(
                    maxWidthPx = fullWidthPx,
                    maxHeightPx = fullHeightPx,
                    statusBarTopPx = statusTopPx,
                    topBarClearancePx = topBarClearancePx,
                )
                val curArmAngle = if (playerIsPlayingProvider()) {
                    metrics.leadInAngle + (metrics.leadOutAngle - metrics.leadInAngle) * playerProgressFractionProvider().coerceIn(0f, 1f)
                } else {
                    -14f
                }
                if (isPointOnVinylTonearm(rootDownPos, metrics, curArmAngle, tonearmGrabRadiusPx)) {
                    down.consume()
                    tonearmFadeJob?.cancel()
                    val startAngle = curArmAngle.coerceIn(metrics.leadInAngle, metrics.leadOutAngle)
                    val initialFingerAngle = tonearmPointerAngleDeg(rootDownPos, metrics.pivotOffset)
                    val grabOffset = startAngle - initialFingerAngle
                    val span = (metrics.leadOutAngle - metrics.leadInAngle).coerceAtLeast(1f)
                    var lastTickBucket = -1L
                    vinylCarouselState.isTonearmScrubbing = true
                    vinylCarouselState.tonearmScrubAngleDeg = startAngle
                    vinylCarouselState.tonearmScrubMs = (((startAngle - metrics.leadInAngle) / span).coerceIn(0f, 1f) * durAtDown).toLong()
                    haptics.confirm()
                    val heldAnimJob = coverScope.launch {
                        val anim = Animatable(vinylCarouselState.tonearmScrubHeld)
                        anim.animateTo(1f, tween(160)) { vinylCarouselState.tonearmScrubHeld = value }
                    }
                    var scrubCompleted = false
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                scrubCompleted = true
                                break
                            }
                            ch.consume()
                            val pt = Offset(ch.position.x + gestureZoneOffsetXProvider(), ch.position.y + gestureZoneOffsetYProvider())
                            val nextAngle = (tonearmPointerAngleDeg(pt, metrics.pivotOffset) + grabOffset)
                                .coerceIn(metrics.leadInAngle, metrics.leadOutAngle)
                            vinylCarouselState.tonearmScrubAngleDeg = nextAngle
                            val frac = ((nextAngle - metrics.leadInAngle) / span).coerceIn(0f, 1f)
                            val ms = (frac * durAtDown).toLong()
                            vinylCarouselState.tonearmScrubMs = ms
                            val bucket = ms / 10_000L
                            if (bucket != lastTickBucket) {
                                if (lastTickBucket >= 0L) haptics.tick()
                                lastTickBucket = bucket
                            }
                        }
                    } finally {
                        heldAnimJob.cancel()
                        if (scrubCompleted) {
                            val finalMs = vinylCarouselState.tonearmScrubMs.coerceIn(0L, durAtDown)
                            onSeekTo(finalMs)
                        }
                        vinylCarouselState.isTonearmScrubbing = false
                        tonearmFadeJob?.cancel()
                        tonearmFadeJob = coverScope.launch {
                            delay(360L)
                            val anim = Animatable(vinylCarouselState.tonearmScrubHeld)
                            anim.animateTo(0f, tween(280)) { vinylCarouselState.tonearmScrubHeld = value }
                            if (!vinylCarouselState.isTonearmScrubbing) {
                                vinylCarouselState.tonearmScrubMs = -1L
                            }
                        }
                    }
                    return@awaitEachGesture
                }
            }
            val startX = down.position.x
            val startY = down.position.y
            val downUptimeMs = down.uptimeMillis
            val longPressTimeoutMs = 460L
            val longPressSlopPx = with(density) { 14.dp.toPx() }
            var lastY = startY
            var currentDragDx = 0f
            var lockMode = 0
            var longPressTriggered = false
            var thresholdHapticFired = false
            var vinylSkipDispatched = false
            var latestDragSnapJob: Job? = null
            velocityTracker.resetTracking()
            velocityTracker.addPosition(down.uptimeMillis, down.position)

            try {
                while (true) {
                    val event = if (lockMode == 0 && !longPressTriggered) {
                        val elapsed = android.os.SystemClock.uptimeMillis() - downUptimeMs
                        val remaining = (longPressTimeoutMs - elapsed).coerceAtLeast(1L)
                        val timedEvent = withTimeoutOrNull(remaining) { awaitPointerEvent() }
                        if (timedEvent == null) {
                            longPressTriggered = true
                            currentDragDx = 0f
                            lockMode = 0
                            latestDragSnapJob?.cancel()
                            latestDragSnapJob = null
                            coverScope.launch(start = CoroutineStart.UNDISPATCHED) { fullCoverDragAnim.snapTo(0f) }
                            haptics.confirm()
                            styleSelectorState.open(activeFullPlayerStyleProvider())
                            break
                        }
                        timedEvent
                    } else {
                        awaitPointerEvent()
                    }
                    if (styleSelectorState.isVisible) {
                        currentDragDx = 0f
                        lockMode = 0
                        latestDragSnapJob?.cancel()
                        latestDragSnapJob = null
                        coverScope.launch(start = CoroutineStart.UNDISPATCHED) { fullCoverDragAnim.snapTo(0f) }
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val activeStyleNow = activeFullPlayerStyleProvider()
                    val isPortraitVinylNow = activeStyleNow == FullPlayerStyle.VINYL_TURNTABLE && !isLandscapeLayout
                    val isPortraitBleedNow = activeStyleNow == FullPlayerStyle.FULL_BLEED &&
                        !isLandscapeLayout &&
                        !trackArtUrlProvider().isNullOrBlank()
                    val activeStridePx = if (isPortraitBleedNow) fullWidthPx else coverSlideStridePx
                    val vinylDiscDiameter = minOf(fullWidthPx * 1.24f, fullHeightPx * 0.64f).coerceAtLeast(1f)
                    // v6.3.5: Kembalikan 1:1 natural finger-locked stride pada Vinyl agar piringan menempel presisi di bawah jari!
                    val vinylStridePx = computeVinylDiscSpacingPx(fullWidthPx, fullWidthPx * 0.14f, vinylDiscDiameter * 0.5f)
                    val activeMaxDragPx = if (isPortraitVinylNow) {
                        (vinylStridePx * 0.96f).coerceAtLeast(coverMaxDragPx)
                    } else {
                        (activeStridePx * 0.94f).coerceAtLeast(coverMaxDragPx)
                    }
                    if (!change.pressed) {
                        val vel = velocityTracker.calculateVelocity()
                        if (lockMode == 1) {
                            sheetState.onDragEnd(
                                velocityYPxPerSec = vel.y,
                                collapseVelocityThreshold = collapseVelocityThreshold,
                                stayExpandedMinProgress = stayExpandedThreshold,
                            )
                        } else if (lockMode == 2) {
                            val finalDx = currentDragDx
                            val releaseP = (kotlin.math.abs(finalDx) / activeStridePx.coerceAtLeast(1f)).coerceIn(0.05f, 0.92f)
                            val triggerNext = (finalDx <= -coverSkipThresholdPx || (finalDx < -coverSwipeDeadZonePx && vel.x <= -380f))
                            val triggerPrev = (finalDx >= coverSkipThresholdPx || (finalDx > coverSwipeDeadZonePx && vel.x >= 380f))

                            if (triggerNext) {
                                onSetTransitionDir(1)
                                val preview = nextPreviewProvider()
                                if (!thresholdHapticFired) haptics.tick()
                                if (isPortraitVinylNow) {
                                    val releaseVelSteps = (-vel.x / vinylStridePx.coerceAtLeast(1f)).coerceIn(0f, 5.5f)
                                    vinylSkipDispatched = true
                                    if (preview != null) {
                                        vinylCarouselState.triggerOptimisticSkip(
                                            dir = 1,
                                            velocityStepsPerSec = releaseVelSteps,
                                            expectedTrackId = preview.id,
                                            onSettledSkip = onRawSkipNext,
                                        )
                                    } else {
                                        vinylCarouselState.cancelDrag(velocityStepsPerSec = releaseVelSteps)
                                        onRawSkipNext()
                                    }
                                } else {
                                    val releaseVelNorm = (-vel.x / activeStridePx.coerceAtLeast(1f)).coerceIn(0f, 5.5f)
                                    latestDragSnapJob?.cancel()
                                    latestDragSnapJob = null
                                    currentDragDx = 0f
                                    if (preview != null) {
                                        // v7.3.8: Cancel queued drag snap + set handoff sinkron sebelum dispatch skip (bebas 2-art stuck!)
                                        onStartCarouselHandoff(releaseP, releaseVelNorm, preview)
                                        coverScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            coverCarouselAnim.snapTo(releaseP)
                                            fullCoverDragAnim.snapTo(0f)
                                        }
                                    } else {
                                        onSetFallbackSwipeStart(releaseP, releaseVelNorm)
                                        coverScope.launch(start = CoroutineStart.UNDISPATCHED) { fullCoverDragAnim.snapTo(0f) }
                                    }
                                    onRawSkipNext()
                                }
                            } else if (triggerPrev) {
                                onSetTransitionDir(-1)
                                val preview = prevPreviewProvider()
                                if (!thresholdHapticFired) haptics.tick()
                                if (isPortraitVinylNow) {
                                    val releaseVelSteps = (-vel.x / vinylStridePx.coerceAtLeast(1f)).coerceIn(-5.5f, 0f)
                                    vinylSkipDispatched = true
                                    if (preview != null) {
                                        vinylCarouselState.triggerOptimisticSkip(
                                            dir = -1,
                                            velocityStepsPerSec = releaseVelSteps,
                                            expectedTrackId = preview.id,
                                            onSettledSkip = onRawSkipPrev,
                                        )
                                    } else {
                                        vinylCarouselState.cancelDrag(velocityStepsPerSec = releaseVelSteps)
                                        onRawSkipPrev()
                                    }
                                } else {
                                    val releaseVelNorm = (vel.x / activeStridePx.coerceAtLeast(1f)).coerceIn(0f, 5.5f)
                                    latestDragSnapJob?.cancel()
                                    latestDragSnapJob = null
                                    currentDragDx = 0f
                                    if (preview != null) {
                                        // v7.3.8: Cancel queued drag snap + set handoff sinkron sebelum dispatch swipe-prev (Opsi A)
                                        onStartCarouselHandoff(releaseP, releaseVelNorm, preview)
                                        coverScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            coverCarouselAnim.snapTo(releaseP)
                                            fullCoverDragAnim.snapTo(0f)
                                        }
                                    } else {
                                        onSetFallbackSwipeStart(releaseP, releaseVelNorm)
                                        coverScope.launch(start = CoroutineStart.UNDISPATCHED) { fullCoverDragAnim.snapTo(0f) }
                                    }
                                    onRawSkipPrev()
                                }
                            } else {
                                if (isPortraitVinylNow) {
                                    vinylCarouselState.cancelDrag(
                                        velocityStepsPerSec = (-vel.x / vinylStridePx.coerceAtLeast(1f)).coerceIn(-4f, 4f),
                                    )
                                } else {
                                    latestDragSnapJob?.cancel()
                                    latestDragSnapJob = null
                                    currentDragDx = 0f
                                    coverScope.launch {
                                        fullCoverDragAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.96f,
                                                stiffness = 380f,
                                            ),
                                            initialVelocity = vel.x,
                                        )
                                    }
                                }
                            }
                        }
                        break
                    }
                    val totalDx = change.position.x - startX
                    val totalDy = change.position.y - startY
                    if (lockMode == 0) {
                        val absDx = kotlin.math.abs(totalDx)
                        val absDy = kotlin.math.abs(totalDy)
                        if (absDx >= coverSwipeDeadZonePx && absDx > absDy * 1.25f) {
                            lockMode = 2
                            if (isPortraitVinylNow) {
                                vinylCarouselState.beginDrag()
                            }
                        } else if (totalDy >= safeMinDownDragPx && totalDy > absDx * 1.35f) {
                            lockMode = 1
                            lastY = change.position.y
                            sheetState.onDragStart()
                        } else if (absDx > longPressSlopPx || absDy > longPressSlopPx) {
                            longPressTriggered = true
                        }
                    }
                    if (lockMode == 1) {
                        change.consume()
                        val dy = change.position.y - lastY
                        lastY = change.position.y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        sheetState.onDragDelta(dy)
                    } else if (lockMode == 2) {
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        currentDragDx = totalDx.coerceIn(-activeMaxDragPx, activeMaxDragPx)
                        val absDrag = kotlin.math.abs(currentDragDx)
                        if (!thresholdHapticFired && absDrag >= coverSkipThresholdPx) {
                            thresholdHapticFired = true
                            haptics.tick()
                        } else if (thresholdHapticFired && absDrag < coverSkipThresholdPx * 0.72f) {
                            thresholdHapticFired = false
                        }
                        if (isPortraitVinylNow) {
                            vinylCarouselState.updateDrag(
                                totalDxPx = currentDragDx,
                                stridePx = vinylStridePx,
                                hasPrev = prevPreviewProvider() != null,
                                hasNext = nextPreviewProvider() != null,
                                discDiameterPx = vinylDiscDiameter,
                            )
                        } else {
                            latestDragSnapJob?.cancel()
                            latestDragSnapJob = coverScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                fullCoverDragAnim.snapTo(currentDragDx)
                            }
                        }
                    }
                }
            } finally {
                latestDragSnapJob?.cancel()
                latestDragSnapJob = null
                if (vinylCarouselState.isDragging && !vinylSkipDispatched) {
                    vinylCarouselState.cancelDrag()
                }
                if (lockMode == 2 && currentDragDx != 0f && !hasIncomingCoverProvider() && !vinylSkipDispatched) {
                    coverScope.launch {
                        fullCoverDragAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    }
                }
            }
        }
    }
