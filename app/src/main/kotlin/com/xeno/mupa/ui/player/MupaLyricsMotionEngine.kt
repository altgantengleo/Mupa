package com.xeno.mupa.ui.player

import androidx.compose.runtime.Stable
import com.xeno.mupa.core.model.LyricsLine
import kotlin.math.abs
import kotlin.math.exp

private const val MAX_CASCADE_DISTANCE = 6
private const val STAGGER_DELAY_NANOS = 24_000_000L
private const val STAGGER_DELAY_SEC = 0.024f
private const val PEAK_IMPULSE_DP = 3.6f
private const val PEAK_TIME_SEC = 0.085f
private const val TAIL_FADE_START_SEC = 0.36f
private const val CLAMP_SEC = 0.48f
private const val SETTLED_SEC = 0.54f

/**
 * Closed-form C1-continuous critically-damped cascade offset in dp for a lyric row at [distance]
 * lines from the active lyric line.
 *
 * Pure, allocation-free math suitable for 120 Hz draw-phase evaluation and deterministic unit tests:
 * - Starts smoothly at `0f` when `t == 0` (zero frame-1 teleport/snap fighting LazyColumn scroll).
 * - Rises organically to a subtle ~3.6.dp peak at `t = 0.085s` via the alpha function
 *   `(t / peakT) * exp(1 - t / peakT)` and decays monotonically back to `0f` with zero oscillation.
 */
fun computeCascadeOffsetDp(
    distance: Int,
    elapsedSec: Float,
    direction: Int,
): Float {
    if (distance < 0 || distance > MAX_CASCADE_DISTANCE || direction == 0) return 0f
    val staggerDelaySec = distance * STAGGER_DELAY_SEC
    val t = elapsedSec - staggerDelaySec
    if (t <= 0f || t >= CLAMP_SEC || t > SETTLED_SEC) return 0f

    val distanceFalloff = 1f - (distance * 0.10f)
    val amplitudeDp = PEAK_IMPULSE_DP * distanceFalloff
    val normalized = t / PEAK_TIME_SEC
    val smoothWave = normalized * exp(1f - normalized)
    val tailFade = if (t <= TAIL_FADE_START_SEC) {
        1f
    } else {
        ((CLAMP_SEC - t) / (CLAMP_SEC - TAIL_FADE_START_SEC)).coerceIn(0f, 1f)
    }
    val sign = if (direction >= 0) 1f else -1f
    return amplitudeDp * smoothWave * tailFade * sign
}

/**
 * Draw-phase elastic spring cascade tracker for synchronized lyrics rows.
 *
 * Holds transition state without allocating Compose `Animatable` instances per row, allowing
 * 120 Hz `graphicsLayer { translationY = stagger.computeOffsetPx(...) }` updates with zero GC churn.
 */
@Stable
class MupaLyricsStagger {
    var activeIndex: Int = -1
        private set

    /** `+1` when advancing forward through lyrics, `-1` when seeking backward. */
    var direction: Int = 1
        private set

    var transitionStartNanos: Long = 0L
        private set

    fun onActiveIndexChanged(newIndex: Int, nowNanos: Long) {
        if (newIndex == activeIndex) return
        direction = if (activeIndex < 0 || newIndex > activeIndex) 1 else -1
        activeIndex = newIndex
        transitionStartNanos = nowNanos
    }

    fun computeOffsetPx(lineIndex: Int, nowNanos: Long, density: Float): Float {
        if (activeIndex < 0 || transitionStartNanos <= 0L) return 0f
        val distance = abs(lineIndex - activeIndex)
        if (distance > MAX_CASCADE_DISTANCE) return 0f
        val elapsedNanos = nowNanos - transitionStartNanos
        if (elapsedNanos < 0L) return 0f
        val elapsedSec = elapsedNanos / 1_000_000_000f
        val perLineElapsedSec = elapsedSec - (distance * STAGGER_DELAY_NANOS / 1_000_000_000f)
        if (perLineElapsedSec > SETTLED_SEC) return 0f
        return computeCascadeOffsetDp(distance, elapsedSec, direction) * density
    }

    fun isSettled(nowNanos: Long): Boolean {
        if (activeIndex < 0 || transitionStartNanos <= 0L) return true
        val totalWindowNanos =
            (MAX_CASCADE_DISTANCE * STAGGER_DELAY_NANOS) + (SETTLED_SEC * 1_000_000_000f).toLong()
        return (nowNanos - transitionStartNanos) > totalWindowNanos
    }
}

/**
 * Returns the canonical rendered text for a [LyricsLine], ensuring identical string formatting
 * and line wrapping across active karaoke sweep and inactive static lyric states.
 */
fun LyricsLine.canonicalDisplayText(): String {
    val words = wordTimings
    if (words.isEmpty()) return text
    return buildString {
        words.forEachIndexed { idx, w ->
            if (idx > 0 && !w.attachToPrevious) append(' ')
            append(w.text)
        }
    }
}
