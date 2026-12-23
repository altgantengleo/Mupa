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


internal val VinylObsidian = Color(0xFF09090B)
internal val VinylBlack = Color(0xFF0B0B0E)
internal val VinylEdgeHighlight = Color(0xFF282832)

internal const val VinylSettleOmega = 18f
internal const val VinylButtonSettleOmega = 18f
internal const val VinylMaxFrameSec = 1f / 40f
internal const val VinylRestDistance = 0.0005f
internal const val VinylRestSpeed = 0.01f
internal const val VinylSkipDistance = 0.004f
internal const val VinylSkipSpeed = 0.06f
internal const val VinylEdgeResistance = 0.30f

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
