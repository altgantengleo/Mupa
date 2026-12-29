package com.xeno.mupa.playback

/**
 * Posisi lanjut saat pemulihan stream. Posisi terjauh dipakai karena `currentPosition` bisa sesaat kembali
 * ke 0 ketika player error, kecuali pengguna sengaja menggeser lagu: posisi geseran itulah yang berlaku.
 *
 * Hanya diakses dari main thread (callback Player & mainHandler).
 */
internal class MupaResumePositionTracker {
    var lastKnownMs: Long = 0L
        private set
    var recoveryMs: Long = 0L
        private set

    fun onProgress(positionMs: Long) {
        if (positionMs > 0L) lastKnownMs = positionMs
    }

    fun onTrackChanged() {
        lastKnownMs = 0L
    }

    fun onSeek(positionMs: Long, isRecoveringTrack: Boolean) {
        val target = positionMs.coerceAtLeast(0L)
        lastKnownMs = target
        if (isRecoveringTrack) recoveryMs = target
    }

    fun onFailure(currentMs: Long): Long {
        recoveryMs = maxOf(currentMs, lastKnownMs, 0L)
        return recoveryMs
    }

    fun stallResumeMs(currentMs: Long): Long = maxOf(currentMs, lastKnownMs, 0L)

    fun networkResumeMs(currentMs: Long): Long = maxOf(currentMs, recoveryMs, 0L)
}
