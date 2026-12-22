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

private val VinylObsidian = Color(0xFF09090B)
private val VinylBlack = Color(0xFF0B0B0E)
private val VinylEdgeHighlight = Color(0xFF282832)

private const val VinylSettleOmega = 18f
private const val VinylButtonSettleOmega = 18f
private const val VinylMaxFrameSec = 1f / 40f
private const val VinylRestDistance = 0.0005f
private const val VinylRestSpeed = 0.01f
private const val VinylSkipDistance = 0.004f
private const val VinylSkipSpeed = 0.06f
private const val VinylEdgeResistance = 0.30f

/**
 * Pure closed-form critically-damped spring step for the Vinyl Carousel timeline.
 * Clamps [dtSec] to [VinylMaxFrameSec] so a 1-frame GC/IPC hitch pauses smoothly instead of teleporting.
 */
internal fun stepCriticallyDampedCarousel(
    position: Float,
    velocity: Float,
    target: Float,
    dtSec: Float,
    omega: Float = VinylSettleOmega,
): Pair<Float, Float> {
    val clampedDt = dtSec.coerceIn(0f, VinylMaxFrameSec)
    val y = position - target
    val e = exp(-omega * clampedDt)
    val tmp = (velocity + omega * y) * clampedDt
    val nextY = (y + tmp) * e
    val nextVel = (velocity - omega * tmp) * e
    return (target + nextY) to nextVel
}

/**
 * Computes exact horizontal center-to-center spacing between adjacent LP records so off-screen
 * neighbors rest cleanly past the viewport edge without colliding.
 */
internal fun computeVinylDiscSpacingPx(
    viewportWidthPx: Float,
    discCenterX: Float,
    discRadiusPx: Float,
): Float {
    val margin = viewportWidthPx * 0.06f
    return max(viewportWidthPx - discCenterX + discRadiusPx, discCenterX + discRadiusPx) + margin
}

/**
 * Shared geometry metrics for the Half-Left Vinyl Turntable stage, label morphing cover,
 * and interactive scrubbable tonearm overlay — single source of truth for 0.0px alignment.
 */
@Immutable
internal data class MupaVinylStageMetrics(
    val discDiameterPx: Float,
    val discRadiusPx: Float,
    val centerX: Float,
    val centerY: Float,
    val labelDiameterPx: Float,
    val labelRadiusPx: Float,
    val discSpacingPx: Float,
    val pivotOffset: Offset,
    val shaftLenPx: Float,
    val headshellLenPx: Float,
    val headshellBendDeg: Float,
    val stylusArmRadius: Float,
    val intrinsicBendOffsetDeg: Float,
    val leadInAngle: Float,
    val leadOutAngle: Float,
)

internal fun computeVinylStageMetrics(
    maxWidthPx: Float,
    maxHeightPx: Float,
    statusBarTopPx: Float,
    topBarClearancePx: Float,
): MupaVinylStageMetrics {
    val discDiameterPx = minOf(maxWidthPx * 1.24f, maxHeightPx * 0.64f).coerceAtLeast(1f)
    val discRadiusPx = discDiameterPx * 0.5f
    val centerX = maxWidthPx * 0.14f
    val centerY = statusBarTopPx + (maxHeightPx - statusBarTopPx) * 0.395f
    val labelDiameterPx = (discDiameterPx * 0.48f).coerceAtLeast(1f)
    val labelRadiusPx = labelDiameterPx * 0.5f
    val discSpacingPx = computeVinylDiscSpacingPx(maxWidthPx, centerX, discRadiusPx)

    val pivotX = minOf(maxWidthPx * 0.875f, centerX + discRadiusPx * 1.18f)
    val pivotY = statusBarTopPx + topBarClearancePx + minOf(maxWidthPx * 0.04f, discRadiusPx * 0.08f)
    val pivotOffset = Offset(pivotX, pivotY)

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

    return MupaVinylStageMetrics(
        discDiameterPx = discDiameterPx,
        discRadiusPx = discRadiusPx,
        centerX = centerX,
        centerY = centerY,
        labelDiameterPx = labelDiameterPx,
        labelRadiusPx = labelRadiusPx,
        discSpacingPx = discSpacingPx,
        pivotOffset = pivotOffset,
        shaftLenPx = shaftLenPx,
        headshellLenPx = headshellLenPx,
        headshellBendDeg = headshellBendDeg,
        stylusArmRadius = stylusArmRadius,
        intrinsicBendOffsetDeg = intrinsicBendOffsetDeg,
        leadInAngle = leadInAngle,
        leadOutAngle = leadOutAngle,
    )
}

/**
 * Unified 0-delay single-timeline state for Vinyl Turntable 2.0.
 *
 * Drives all LP platters (Prev / Current / Next), `mupa_morphing_cover` label cards,
 * and tonearm depth-lift from one continuous `position` in song steps — read strictly inside
 * `graphicsLayer` / `drawBehind` for 0 recompositions/frame at 120 Hz.
 */
@Immutable
data class MupaVinylSlot(
    val uid: String,
    val track: Track,
    val step: Int,
)

@Stable
class MupaVinylCarouselState(
    private val scope: CoroutineScope,
) {
    /** Continuous timeline position in song steps. At rest, equals [settledStep]. */
    var position by mutableFloatStateOf(0f)
        private set

    /** Integer step index of the currently settled active track. */
    var settledStep by mutableIntStateOf(0)
        private set

    /** Stable queue-identity slots (Prev / Current / Next) so each record keeps its Compose node & AsyncImage across slides. */
    var slots by mutableStateOf<List<MupaVinylSlot>>(emptyList())
        private set

    /** True while the user's finger is actively dragging the LP horizontally. */
    var isDragging by mutableStateOf(false)
        private set

    /** Tactile scratch rotation offset (degrees) proportional to horizontal finger drag. */
    var scratchAngleDeg by mutableFloatStateOf(0f)
        private set

    /** Optimistic target step currently being glided to before ExoPlayer confirms. */
    var expectedStep by mutableStateOf<Int?>(null)
        private set

    /** True if the tonearm is actively being scrubbed by the user. */
    var isTonearmScrubbing by mutableStateOf(false)

    /** Active tonearm scrub angle (degrees) while [isTonearmScrubbing] is true. */
    var tonearmScrubAngleDeg by mutableFloatStateOf(0f)

    /** Smooth 0..1 lift & arc-visibility factor for tonearm scrubbing. */
    var tonearmScrubHeld by mutableFloatStateOf(0f)

    /** Live scrubbed timestamp in milliseconds (-1L when idle). */
    var tonearmScrubMs by mutableLongStateOf(-1L)

    private var expectedTrackId: String? = null
    private var velocityStepsPerSec = 0f
    private var headingTarget = Float.NaN
    private var dragAnchorPosition = 0f
    private var glideJob: Job? = null
    private var confirmJob: Job? = null
    private var scratchDecayJob: Job? = null
    // v6.3.6 Deferred-on-Settle Skip (clean-room critically-damped glide-first engine):
    // Menunda ExoPlayer IPC + recomposition sampai piringan hampir berhenti sempurna (0 jank 120 FPS!).
    private var pendingSkip: (() -> Unit)? = null
    private var pendingTarget: Int = 0
    private var pendingConfirmTimeoutMs: Long = 1_200L
    private var syncedCurrentTrackId: String? = null
    private var syncedPrevTrackId: String? = null
    private var syncedNextTrackId: String? = null

    /** Distance from the resting active step (0 at rest, 1 a full LP away). Drives tonearm lift. */
    val away: Float
        get() = abs(position - settledStep.toFloat()).coerceIn(0f, 1.4f)

    /** True when the row is completely at rest on its active record (safe to mount offscreen neighbor discs). */
    val isResting: Boolean
        get() = !isDragging && abs(position - settledStep.toFloat()) < 0.002f && expectedStep == null && pendingSkip == null

    /** Signed step offset of a slot relative to the current timeline position (0 = centered). */
    fun offsetOf(slotStep: Int): Float = slotStep.toFloat() - position

    /**
     * Synchronous, idempotent queue sync invoked directly during composition (zero 1-frame LaunchedEffect lag!).
     * Guarantees that when track A -> B settles, slot "B#<step>" keeps the EXACT same key & AsyncImage
     * from off-right entry -> center active -> off-left exit (0% flash, 0% icon blink, 0% neighbor swap glitch).
     */
    fun syncQueue(
        currentTrack: Track,
        prevTrack: Track?,
        nextTrack: Track?,
        dirHint: Int,
    ) {
        val prevCurrentId = syncedCurrentTrackId
        if (prevCurrentId != null && prevCurrentId != currentTrack.id) {
            pendingSkip = null
            val pendingStep = expectedStep
            if (pendingStep != null) {
                settledStep = pendingStep
                expectedStep = null
                expectedTrackId = null
                confirmJob?.cancel()
                if (headingTarget != settledStep.toFloat() || glideJob?.isActive != true) {
                    glideTo(settledStep)
                }
            } else {
                val delta = when (currentTrack.id) {
                    syncedNextTrackId -> 1
                    syncedPrevTrackId -> -1
                    else -> if (dirHint >= 0) 1 else -1
                }
                settledStep += delta
                glideTo(settledStep)
            }
        }
        syncedCurrentTrackId = currentTrack.id
        syncedPrevTrackId = prevTrack?.id
        syncedNextTrackId = nextTrack?.id

        val row = buildList(3) {
            if (prevTrack != null) add(MupaVinylSlot(uid = "${prevTrack.id}#${settledStep - 1}", track = prevTrack, step = settledStep - 1))
            add(MupaVinylSlot(uid = "${currentTrack.id}#$settledStep", track = currentTrack, step = settledStep))
            if (nextTrack != null) add(MupaVinylSlot(uid = "${nextTrack.id}#${settledStep + 1}", track = nextTrack, step = settledStep + 1))
        }
        if (row != slots) {
            slots = row
        }
    }

    private fun restingStep(): Int = expectedStep ?: settledStep

    private fun firePendingSkip() {
        val skip = pendingSkip ?: return
        val target = pendingTarget
        val timeout = pendingConfirmTimeoutMs
        pendingSkip = null
        expect(target, timeout)
        skip()
    }

    private fun expect(target: Int, confirmMs: Long) {
        expectedStep = target
        confirmJob?.cancel()
        confirmJob = scope.launch {
            delay(confirmMs)
            // Player rejected or did not advance — glide gracefully back to settled record
            if (expectedStep == target) {
                expectedStep = null
                expectedTrackId = null
                glideTo(settledStep)
            }
        }
    }

    /** Menangkap piringan yang sedang meluncur tepat di bawah jari & langsung mengirim skip tertunda. */
    fun hold() {
        if (isDragging) return
        glideJob?.cancel()
        headingTarget = Float.NaN
        velocityStepsPerSec = 0f
        firePendingSkip()
    }

    fun beginDrag() {
        hold()
        scratchDecayJob?.cancel()
        scratchAngleDeg = 0f
        isDragging = true
        dragAnchorPosition = position
    }

    fun updateDrag(
        totalDxPx: Float,
        stridePx: Float,
        hasPrev: Boolean,
        hasNext: Boolean,
        discDiameterPx: Float,
    ) {
        if (!isDragging || stridePx <= 1f) return
        val base = restingStep().toFloat()
        val raw = dragAnchorPosition - (totalDxPx / stridePx)
        val low = minOf(base - (if (hasPrev) 1f else 0f), dragAnchorPosition)
        val high = maxOf(base + (if (hasNext) 1f else 0f), dragAnchorPosition)
        position = when {
            raw < low -> low - (low - raw) * VinylEdgeResistance
            raw > high -> high + (raw - high) * VinylEdgeResistance
            else -> raw
        }
        // Pertahankan putaran piringan kontinu tanpa jitter scratch saat slide horizontal
        scratchAngleDeg = 0f
    }

    /**
     * Immediately starts a 0 ms silky critically-damped LP glide toward `step + dir` carrying optional finger velocity.
     * When [onSettledSkip] is supplied, defers ExoPlayer IPC until the disc is visually still so 120 FPS stays locked!
     */
    fun triggerOptimisticSkip(
        dir: Int,
        velocityStepsPerSec: Float = 0f,
        expectedTrackId: String? = null,
        confirmTimeoutMs: Long = 1_200L,
        leadInDelayMs: Long = 0L,
        glideOmega: Float = VinylSettleOmega,
        onSettledSkip: (() -> Unit)? = null,
    ) {
        isDragging = false
        val stepDir = if (dir >= 0) 1 else -1
        // Spam-tap protection: jika masih ada skip tertunda, eksekusi segera agar respons tidak pernah tertahan
        if (onSettledSkip != null && (pendingSkip != null || expectedStep != null)) {
            firePendingSkip()
            val target = restingStep() + stepDir
            this.expectedTrackId = expectedTrackId
            expect(target, confirmTimeoutMs)
            onSettledSkip()
            glideTo(target = target, initialVelocity = velocityStepsPerSec, leadInDelayMs = leadInDelayMs, omega = glideOmega)
            return
        }
        val baseStep = restingStep()
        val target = baseStep + stepDir
        this.expectedTrackId = expectedTrackId
        if (onSettledSkip != null) {
            pendingTarget = target
            pendingConfirmTimeoutMs = confirmTimeoutMs
            pendingSkip = onSettledSkip
        } else {
            expect(target, confirmTimeoutMs)
        }
        glideTo(
            target = target,
            initialVelocity = velocityStepsPerSec,
            leadInDelayMs = leadInDelayMs,
            omega = glideOmega,
        )
        decayScratchToZero()
    }

    fun cancelDrag(velocityStepsPerSec: Float = 0f) {
        isDragging = false
        glideTo(restingStep(), initialVelocity = velocityStepsPerSec)
        decayScratchToZero()
    }

    /**
     * Synchronizes [settledStep] when ExoPlayer reports a new active track.
     * If it matches an in-flight optimistic skip, promotes [settledStep] atomically with 0 jump
     * and lets the running glide continue uninterrupted!
     */
    fun onTrackConfirmed(newTrackId: String, dirHint: Int) {
        pendingSkip = null
        val pendingStep = expectedStep
        if (pendingStep != null) {
            settledStep = pendingStep
            expectedStep = null
            expectedTrackId = null
            confirmJob?.cancel()
            // Keep running glide uninterrupted if already heading to settledStep
            if (headingTarget != settledStep.toFloat() || glideJob?.isActive != true) {
                glideTo(settledStep)
            }
            return
        }
        // External track change (auto-advance, notification skip, queue tap)
        val stepDir = if (dirHint >= 0) 1 else -1
        settledStep += stepDir
        glideTo(settledStep)
    }

    fun snapReset() {
        glideJob?.cancel()
        confirmJob?.cancel()
        scratchDecayJob?.cancel()
        pendingSkip = null
        isDragging = false
        expectedStep = null
        expectedTrackId = null
        velocityStepsPerSec = 0f
        headingTarget = Float.NaN
        position = settledStep.toFloat()
        scratchAngleDeg = 0f
    }

    private fun decayScratchToZero() {
        scratchDecayJob?.cancel()
        if (abs(scratchAngleDeg) < 0.05f) {
            scratchAngleDeg = 0f
            return
        }
        val start = scratchAngleDeg
        scratchDecayJob = scope.launch {
            val anim = Animatable(start)
            anim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.94f, stiffness = 320f),
            ) {
                scratchAngleDeg = value
            }
        }
    }

    private fun glideTo(
        target: Int,
        initialVelocity: Float? = null,
        leadInDelayMs: Long = 0L,
        omega: Float = VinylSettleOmega,
    ) {
        val to = target.toFloat()
        if (initialVelocity != null) {
            velocityStepsPerSec = initialVelocity
        }
        if (headingTarget == to && glideJob?.isActive == true && initialVelocity == null) return
        glideJob?.cancel()
        headingTarget = to
        glideJob = scope.launch {
            if (leadInDelayMs > 0L) {
                // Musik diputar duluan; beri jeda mikro ~65ms agar lonjakan IPC/rekomposisi lewat sebelum piringan meluncur 120 FPS!
                delay(leadInDelayMs)
            }
            var lastNanos = 0L
            var resting = false
            while (!resting && isActive) {
                resting = withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) 1f / 120f else (now - lastNanos) / 1_000_000_000f
                    lastNanos = now
                    val (nextPos, nextVel) = stepCriticallyDampedCarousel(
                        position = position,
                        velocity = velocityStepsPerSec,
                        target = to,
                        dtSec = dt,
                        omega = omega,
                    )
                    position = nextPos
                    velocityStepsPerSec = nextVel
                    abs(nextPos - to) < VinylRestDistance && abs(nextVel) < VinylRestSpeed
                }
                // Visually still to the eye: fire deferred ExoPlayer skip now so 0 recomposition lands mid-glide!
                if (pendingSkip != null && abs(position - to) < VinylSkipDistance && abs(velocityStepsPerSec) < VinylSkipSpeed) {
                    firePendingSkip()
                }
            }
            position = to
            velocityStepsPerSec = 0f
            headingTarget = Float.NaN
            firePendingSkip()
            if (restingStep() != target) {
                glideTo(restingStep())
            }
        }
    }
}

/**
 * Flagship full-bleed half-left oversized Vinyl Turntable 2.0 stage.
 *
 * Features:
 * - Multi-LP Offscreen-cached vinyl platter stack (Prev / Current / Next) moving 1:1 on [MupaVinylCarouselState]
 * - Direct-drive motor inertia (smooth spin-up & coast-down via `withFrameNanos`, 0% CPU when parked)
 * - Procedural pressed LP grooves, organic dynamic bands, strobe-dot rim & stationary studio specular sheen
 * - Optional embedded tonearm for Style Selector previews (live player mounts [MupaVinylTonearmOverlay] above cover)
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

internal fun tonearmPointerAngleDeg(point: Offset, pivot: Offset): Float {
    // 0 deg = straight down (+y), positive = clockwise toward left (-x)
    val dx = pivot.x - point.x
    val dy = point.y - pivot.y
    return (atan2(dx.toDouble(), dy.toDouble()) * (180.0 / PI)).toFloat()
}

internal fun isPointOnVinylTonearm(
    point: Offset,
    metrics: MupaVinylStageMetrics,
    angleDeg: Float,
    grabRadiusPx: Float,
): Boolean {
    val rad = angleDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val pivot = metrics.pivotOffset

    // Transform screen point into tonearm local coordinates (origin at pivot, +y along shaft)
    val relX = point.x - pivot.x
    val relY = point.y - pivot.y
    val localX = relX * cosA + relY * sinA
    val localY = -relX * sinA + relY * cosA

    // Segment 1: shaft (0, 0) -> (0, shaftLenPx)
    val shaftDist = distancePointToSegment(
        px = localX,
        py = localY,
        ax = 0f,
        ay = metrics.shaftLenPx * 0.14f,
        bx = 0f,
        by = metrics.shaftLenPx,
    )
    if (shaftDist <= grabRadiusPx) return true

    // Segment 2: bent headshell
    val bendRad = metrics.headshellBendDeg * (PI / 180.0)
    val tipX = -(metrics.headshellLenPx * sin(bendRad)).toFloat()
    val tipY = metrics.shaftLenPx + (metrics.headshellLenPx * cos(bendRad)).toFloat()
    val shellDist = distancePointToSegment(
        px = localX,
        py = localY,
        ax = 0f,
        ay = metrics.shaftLenPx,
        bx = tipX,
        by = tipY,
    )
    return shellDist <= grabRadiusPx * 1.15f
}

private fun distancePointToSegment(
    px: Float,
    py: Float,
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
): Float {
    val abx = bx - ax
    val aby = by - ay
    val lenSq = abx * abx + aby * aby
    if (lenSq <= 1e-4f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
    return hypot(px - (ax + t * abx), py - (ay + t * aby))
}

private fun formatVinylTime(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}

private fun DrawScope.drawStageTonearmSilhouette(
    pivot: Offset,
    shaftLen: Float,
    headshellLen: Float,
    headshellBendDeg: Float,
    discRadius: Float,
) {
    if (shaftLen <= 1f || headshellLen <= 1f) return
    val tubeWidth = (discRadius * 0.024f).coerceIn(2.6.dp.toPx(), 6.8.dp.toPx())
    val elbow = Offset(pivot.x, pivot.y + shaftLen)
    val counterweightDist = (discRadius * 0.145f).coerceIn(16.dp.toPx(), 40.dp.toPx())
    val counterweightTop = Offset(pivot.x, pivot.y - counterweightDist)
    val bendRad = headshellBendDeg * (PI / 180.0)
    val headshellEnd = Offset(
        x = elbow.x - (headshellLen * sin(bendRad)).toFloat(),
        y = elbow.y + (headshellLen * cos(bendRad)).toFloat(),
    )
    drawLine(
        color = Color.Black,
        start = counterweightTop,
        end = elbow,
        strokeWidth = tubeWidth * 1.30f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.Black,
        start = elbow,
        end = headshellEnd,
        strokeWidth = tubeWidth * 2.15f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawTonearmCurvedTimeArc(
    metrics: MupaVinylStageMetrics,
    currentAngleDeg: Float,
    alpha: Float,
    grow: Float,
    accentColor: Color,
    scrubMs: Long,
    durationMs: Long,
    progressFraction: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
    labelStyle: TextStyle,
) {
    val arcR = metrics.stylusArmRadius * 1.045f
    val pivot = metrics.pivotOffset
    // Screen arc degrees: 0 = right, 90 = straight down (+y).
    // Our tonearm angleDeg is clockwise from straight down, so screenDeg = 90 + angleDeg + intrinsicBendOffsetDeg.
    val startScreenDeg = 90f + metrics.leadInAngle + metrics.intrinsicBendOffsetDeg
    val endScreenDeg = 90f + metrics.leadOutAngle + metrics.intrinsicBendOffsetDeg
    val fullSweep = (endScreenDeg - startScreenDeg).coerceAtLeast(4f)
    val clampedCur = currentAngleDeg.coerceIn(metrics.leadInAngle, metrics.leadOutAngle)
    val curFrac = ((clampedCur - metrics.leadInAngle) / (metrics.leadOutAngle - metrics.leadInAngle).coerceAtLeast(1f)).coerceIn(0f, 1f)

    val topLeft = Offset(pivot.x - arcR, pivot.y - arcR)
    val arcSize = Size(arcR * 2f, arcR * 2f)
    val trackStroke = 2.4.dp.toPx()

    // Background guide arc
    drawArc(
        color = Color.White.copy(alpha = 0.20f * alpha),
        startAngle = startScreenDeg,
        sweepAngle = fullSweep * grow,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = trackStroke, cap = StrokeCap.Round),
    )

    // Active elapsed arc
    val activeSweep = fullSweep * minOf(curFrac, grow)
    if (activeSweep > 0.3f) {
        drawArc(
            color = accentColor.copy(alpha = 0.92f * alpha),
            startAngle = startScreenDeg,
            sweepAngle = activeSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = trackStroke * 1.15f, cap = StrokeCap.Round),
        )
    }

    // Live indicator dot on the arc
    val dotAngleRad = (startScreenDeg + activeSweep) * (PI / 180.0)
    val dotPos = Offset(
        x = pivot.x + (arcR * cos(dotAngleRad)).toFloat(),
        y = pivot.y + (arcR * sin(dotAngleRad)).toFloat(),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.95f * alpha),
        radius = 3.2.dp.toPx(),
        center = dotPos,
    )

    // Live timestamp label positioned cleanly beside the arc tip
    val displayMs = if (scrubMs >= 0L) scrubMs else (progressFraction * durationMs).roundToLong()
    val labelText = "${formatVinylTime(displayMs)} / ${formatVinylTime(durationMs)}"
    val layout = measurer.measure(
        text = labelText,
        style = labelStyle.copy(color = Color.White.copy(alpha = 0.94f * alpha)),
    )
    val midArcRad = (startScreenDeg + fullSweep * 0.5f) * (PI / 180.0)
    val labelR = arcR + 14.dp.toPx()
    val rawX = pivot.x + (labelR * cos(midArcRad)).toFloat() - layout.size.width * 0.5f
    val rawY = pivot.y + (labelR * sin(midArcRad)).toFloat() - layout.size.height * 0.5f
    val clampedX = rawX.coerceIn(16.dp.toPx(), (size.width - layout.size.width - 16.dp.toPx()).coerceAtLeast(16.dp.toPx()))
    val clampedY = rawY.coerceIn(16.dp.toPx(), (size.height - layout.size.height - 16.dp.toPx()).coerceAtLeast(16.dp.toPx()))
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(clampedX, clampedY),
    )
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

    // Crisp concentric micro-grooves across the playing band (zero Moiré aliasing, cached 1x in Offscreen FBO)
    val innerR = labelRadius * 1.07f
    val outerR = radius * 0.965f
    val grooveCount = 44
    val step = (outerR - innerR) / grooveCount
    val microStroke = 0.65.dp.toPx()

    for (i in 0..grooveCount) {
        val r = innerR + step * i
        val grooveAlpha = when {
            i % 4 == 0 -> 0.056f
            i % 2 == 0 -> 0.034f
            else -> 0.018f
        }
        drawCircle(
            color = Color.White.copy(alpha = grooveAlpha),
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
    drawInternalShadow: Boolean = true,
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

    // 1. Soft drop shadow beneath entire articulated tonearm (skipped when 3D depth-lift shadow layer handles it)
    if (drawInternalShadow) {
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
    }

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

        // Stylus cartridge tip accent marker + soft contact micro-glow when needle seats on groove
        val stylusY = elbow.y + headshellLen
        val stylusPos = Offset(elbow.x, stylusY - tubeWidth * 0.28f)
        if (isPlaying) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.55f),
                        accentColor.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = stylusPos,
                    radius = (tubeWidth * 1.45f).coerceAtLeast(5.dp.toPx()),
                ),
                radius = (tubeWidth * 1.45f).coerceAtLeast(5.dp.toPx()),
                center = stylusPos,
            )
        }
        drawCircle(
            color = if (isPlaying) accentColor.copy(alpha = 0.95f) else Color(0xFF8C909C),
            radius = (tubeWidth * 0.38f).coerceAtLeast(1.3.dp.toPx()),
            center = stylusPos,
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
