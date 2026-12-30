package com.xeno.mupa.playback

import androidx.media3.common.Player

/**
 * Menentukan kapan pembaruan notifikasi TIDAK boleh diteruskan ke Media3 selama pemulihan streaming.
 *
 * Setelah galat, ExoPlayer selalu STATE_IDLE. Pada status itu Media3 melepas layanan dari foreground tanpa melihat
 * nilai `startInForegroundRequired`, lalu Android 15+ menolak permintaan fokus audio dan foreground berikutnya dari
 * latar belakang. Karena itu selama menunggu pemulihan notifikasi terakhir dibiarkan apa adanya, paling lama
 * [maxHoldMs] sejak gangguan dimulai.
 *
 * Hanya dipakai dari main thread.
 */
internal class MupaRecoveryForegroundHold(private val maxHoldMs: Long = MAX_HOLD_MS) {
    private var heldSinceMs: Long = UNSET

    /** Sisa waktu (ms) foreground harus ditahan; 0 berarti teruskan pembaruan ke Media3 seperti biasa. */
    fun remainingMs(playWhenReady: Boolean, playbackState: Int, isRecoveryPending: Boolean, nowMs: Long): Long {
        // Percobaan ulang yang sedang buffering masih bagian dari gangguan yang sama: batas waktunya tidak diulang.
        if (playWhenReady && playbackState == Player.STATE_BUFFERING) return 0L
        if (!playWhenReady || playbackState != Player.STATE_IDLE || !isRecoveryPending) {
            heldSinceMs = UNSET
            return 0L
        }
        if (heldSinceMs == UNSET) heldSinceMs = nowMs
        return (maxHoldMs - (nowMs - heldSinceMs)).coerceAtLeast(0L)
    }

    companion object {
        const val MAX_HOLD_MS: Long = 10L * 60L * 1000L
        private const val UNSET: Long = -1L
    }
}
