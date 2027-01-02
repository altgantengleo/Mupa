package com.xeno.mupa.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import com.xeno.mupa.core.model.MupaHyperEngineConfig

/**
 * Adaptive cross-deck LoadControl (V8.2):
 * - Reads `MupaHyperEngineConfig` live on every buffer evaluation cycle (Wi-Fi vs Cellular vs OS Data Saver).
 * - Enforces **time-over-size priority**: when `bufferedDurationUs < minBufferUs`, loading always continues
 *   even if `allocatedBytes >= targetBytes`, preventing high-bitrate / FLAC starvation.
 * - Keeps a minimum 2,600 ms background rebuffer floor to avoid stutter loops while backgrounded.
 */
@OptIn(UnstableApi::class)
class MupaAdaptiveLoadControl : DefaultLoadControl() {
    @Volatile
    private var isLoading: Boolean = false

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean =
        evaluateContinueLoading(
            bufferedDurationUs = parameters.bufferedDurationUs,
            allocatedBytes = getAllocator(parameters.playerId).totalBytesAllocated,
        )

    internal fun evaluateContinueLoading(
        bufferedDurationUs: Long,
        allocatedBytes: Int,
    ): Boolean {
        val minBufferUs = MupaHyperEngineConfig.exoMinBufferMs.toLong() * 1_000L
        val maxBufferUs = maxOf(minBufferUs, MupaHyperEngineConfig.exoMaxBufferMs.toLong() * 1_000L)
        val targetBytes = MupaHyperEngineConfig.exoTargetBufferBytes
        val targetBufferReached = targetBytes > 0 && allocatedBytes >= targetBytes

        isLoading = when {
            // Time-over-size priority: never starve minBufferMs even if byte target is reached (e.g., FLAC).
            bufferedDurationUs < minBufferUs -> true
            bufferedDurationUs >= maxBufferUs || targetBufferReached -> false
            else -> isLoading
        }
        return isLoading
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean =
        evaluateStartPlayback(
            bufferedDurationUs = parameters.bufferedDurationUs,
            playbackSpeed = parameters.playbackSpeed,
            rebuffering = parameters.rebuffering,
        )

    internal fun evaluateStartPlayback(
        bufferedDurationUs: Long,
        playbackSpeed: Float,
        rebuffering: Boolean,
    ): Boolean {
        val baseMs = if (rebuffering) {
            val configured = MupaHyperEngineConfig.exoRebufferMs
            if (!MupaMediaSessionBridge.isAppForeground) {
                configured.coerceAtLeast(BACKGROUND_REBUFFER_FLOOR_MS)
            } else {
                configured
            }
        } else {
            MupaHyperEngineConfig.exoPlaybackBufferMs
        }
        val speed = playbackSpeed.coerceAtLeast(0.5f)
        val minBufferUs = (baseMs * 1_000L * speed).toLong()
        return minBufferUs <= 0L || bufferedDurationUs >= minBufferUs
    }

    override fun onStopped(playerId: PlayerId) {
        isLoading = false
        super.onStopped(playerId)
    }

    override fun onReleased(playerId: PlayerId) {
        isLoading = false
        super.onReleased(playerId)
    }

    companion object {
        const val BACKGROUND_REBUFFER_FLOOR_MS: Int = 2_600
    }
}
