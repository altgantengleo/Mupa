package com.xeno.mupa.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import com.xeno.mupa.core.model.MupaHyperEngineConfig

/**
 * LoadControl adaptif lintas-dek (v5.4.0):
 * - Membaca `MupaHyperEngineConfig` secara LIVE setiap siklus buffer (tidak terkunci di `onCreate()`),
 *   dan dipakai bersama oleh Active Deck maupun Standby Deck Super Crossfade!
 * - Start awal tetap gesit (350–500 ms), namun bantalan rebuffer adaptif (>= 2.0–2.8 dtk,
 *   dan >= 2.6 dtk saat app di background / bermain game seperti Mobile Legends) mencegah loop stutter!
 */
@OptIn(UnstableApi::class)
class MupaAdaptiveLoadControl : DefaultLoadControl() {
    @Volatile
    private var isLoading: Boolean = false

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val minBufferUs = MupaHyperEngineConfig.exoMinBufferMs.toLong() * 1_000L
        val maxBufferUs = maxOf(minBufferUs, MupaHyperEngineConfig.exoMaxBufferMs.toLong() * 1_000L)
        val targetBytes = MupaHyperEngineConfig.exoTargetBufferBytes
        val bufferedUs = parameters.bufferedDurationUs
        val allocatedBytes = allocator.totalBytesAllocated

        if (bufferedUs < minBufferUs) {
            isLoading = true
        } else if (bufferedUs >= maxBufferUs || allocatedBytes >= targetBytes) {
            isLoading = false
        }
        return isLoading
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        val baseMs = if (parameters.rebuffering) {
            val configured = MupaHyperEngineConfig.exoRebufferMs
            if (!MupaMediaSessionBridge.isAppForeground) {
                configured.coerceAtLeast(BACKGROUND_REBUFFER_FLOOR_MS)
            } else {
                configured
            }
        } else {
            MupaHyperEngineConfig.exoPlaybackBufferMs
        }
        val speed = parameters.playbackSpeed.coerceAtLeast(0.5f)
        val minBufferUs = (baseMs * 1_000L * speed).toLong()
        return minBufferUs <= 0L || parameters.bufferedDurationUs >= minBufferUs
    }

    companion object {
        const val BACKGROUND_REBUFFER_FLOOR_MS: Int = 2_600
    }
}
