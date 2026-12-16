package com.xeno.mupa.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.model.LyricsLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp

private const val MAX_CASCADE_DISTANCE = 6
private const val STAGGER_DELAY_NANOS = 26_000_000L
private const val STAGGER_DELAY_SEC = 0.026f
private const val PEAK_IMPULSE_DP = 12f
private const val DAMPING_RATE = 7.5f
private const val ANGULAR_FREQ = 11f
private const val TAIL_FADE_START_SEC = 0.45f
private const val CLAMP_SEC = 0.55f
private const val SETTLED_SEC = 0.60f
private const val TICKER_POLL_INTERVAL_MS = 140L

/**
 * Closed-form elastic spring cascade offset in dp for a lyric row at [distance] lines from the
 * active lyric line.
 *
 * Pure, allocation-free math suitable for 120 Hz draw-phase evaluation and deterministic unit tests:
 * - Returns `0f` for `distance !in 0..6`, `direction == 0`, before the per-line stagger delay
 *   (`distance * 26 ms`), or once settled (`t >= 0.55s` / `t > 0.60s`).
 * - Produces a damped elastic wave `exp(-7.5f * t) * cos(11f * t)` with a ~12.dp peak impulse at
 *   `distance == 0` and gentle distance falloff.
 */
fun computeCascadeOffsetDp(
    distance: Int,
    elapsedSec: Float,
    direction: Int,
): Float {
    if (distance < 0 || distance > MAX_CASCADE_DISTANCE || direction == 0) return 0f
    val staggerDelaySec = distance * STAGGER_DELAY_SEC
    val t = elapsedSec - staggerDelaySec
    if (t < 0f || t >= CLAMP_SEC || t > SETTLED_SEC) return 0f

    val distanceFalloff = 1f - (distance * 0.08f)
    val amplitudeDp = PEAK_IMPULSE_DP * distanceFalloff
    val dampedWave = exp(-DAMPING_RATE * t) * cos(ANGULAR_FREQ * t)
    val tailFade = if (t <= TAIL_FADE_START_SEC) {
        1f
    } else {
        ((CLAMP_SEC - t) / (CLAMP_SEC - TAIL_FADE_START_SEC)).coerceIn(0f, 1f)
    }
    val sign = if (direction >= 0) 1f else -1f
    return amplitudeDp * dampedWave * tailFade * sign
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

internal fun findActiveLyricIndex(lines: List<LyricsLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var low = 0
    var high = lines.lastIndex
    var result = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lines[mid].timestampMs <= positionMs) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}

/**
 * Compact 1-line live lyrics ticker pill for Now Playing surfaces.
 *
 * Renders only when synced lyrics are available (`lines.isNotEmpty() && !isPlain`), polls
 * `positionProvider() + offsetMs` on a lightweight 140 ms loop, animates line transitions via
 * vertical slide + fade, and opens the full Lyrics screen on tap.
 */
@Composable
fun MupaMiniLyricsTicker(
    lines: List<LyricsLine>,
    isPlain: Boolean,
    positionProvider: () -> Long,
    offsetMs: Long,
    accentColor: Color,
    onOpenFullLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty() || isPlain) return

    val currentPositionProvider by rememberUpdatedState(positionProvider)
    var activeIndex by remember(lines) {
        mutableIntStateOf(findActiveLyricIndex(lines, currentPositionProvider() + offsetMs))
    }

    LaunchedEffect(lines, offsetMs) {
        while (isActive) {
            val effectivePosMs = currentPositionProvider() + offsetMs
            val nextIndex = findActiveLyricIndex(lines, effectivePosMs)
            if (nextIndex != activeIndex) {
                activeIndex = nextIndex
            }
            delay(TICKER_POLL_INTERVAL_MS)
        }
    }

    val activeText = remember(lines, activeIndex) {
        val raw = if (activeIndex in lines.indices) {
            lines[activeIndex].text
        } else {
            lines.firstOrNull { it.text.isNotBlank() }?.text.orEmpty()
        }
        raw.trim().ifEmpty { "♪" }
    }
    val hasActiveLine = activeIndex in lines.indices

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.14f))
            .border(width = 0.75.dp, color = accentColor.copy(alpha = 0.28f), shape = CircleShape)
            .clickable(onClick = onOpenFullLyrics)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Lyrics,
            contentDescription = "Lyrics",
            tint = accentColor,
            modifier = Modifier.size(16.dp),
        )
        AnimatedContent(
            targetState = activeText,
            transitionSpec = {
                (slideInVertically(animationSpec = tween(220)) { height -> height / 2 } +
                    fadeIn(animationSpec = tween(220))) togetherWith
                    (slideOutVertically(animationSpec = tween(220)) { height -> -height / 2 } +
                        fadeOut(animationSpec = tween(180)))
            },
            label = "MupaMiniLyricsTickerText",
            modifier = Modifier.weight(1f, fill = false),
        ) { lyricText ->
            Text(
                text = lyricText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (hasActiveLine) FontWeight.Medium else FontWeight.Normal,
                color = if (hasActiveLine) {
                    Color.White.copy(alpha = 0.92f)
                } else {
                    Color.White.copy(alpha = 0.62f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
