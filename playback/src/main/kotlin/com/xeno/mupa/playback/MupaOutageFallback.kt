package com.xeno.mupa.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player

/**
 * Menjaga musik tetap jalan saat internet hilang: lagu yang sudah ada di HP dipindahkan ke tepat sesudah lagu yang
 * macet lalu diputar, atau tepat sebelumnya bila lagu itu belum sempat berbunyi. Lagu lain di antrean tidak dibuang dan tidak dilompati, jadi antrean asli lanjut sendiri
 * begitu internet kembali.
 *
 * Hanya dipakai dari main thread; [findOnDevice] boleh menjawab belakangan.
 */
internal class MupaOutageFallback(
    private val player: () -> Player?,
    private val isEnabled: () -> Boolean,
    private val schedule: (delayMs: Long, task: Runnable) -> Unit,
    private val unschedule: (Runnable) -> Unit,
    private val nowMs: () -> Long,
    /** Indeks lagu antrean yang ada di HP, atau lagu lain dari unduhan, atau null. */
    private val findOnDevice: (current: MediaItem, upcoming: List<MediaItem>, answer: (Pick?) -> Unit) -> Unit,
    private val stuckPositionMs: () -> Long,
    private val onStarted: () -> Unit,
) {
    sealed interface Pick {
        /** Lagu ke-[offset] sesudah lagu yang sedang macet. */
        data class Upcoming(val offset: Int) : Pick
        data class Extra(val item: MediaItem) : Pick
    }

    private class Interrupted(val mediaId: String, val positionMs: Long)

    private val fire = Runnable { search() }
    private var dueAtMs = UNSET
    private var interrupted: Interrupted? = null

    /** Lagu cadangan sudah diputar dan internet belum terbukti kembali. */
    var isActive = false
        private set
    private var isDeclined = false
    private var cameByItself = false

    /** Id lagu yang harus dibaca dari HP walau pengguna mematikan "Utamakan File Offline". */
    @Volatile
    var onDeviceId: String? = null
        private set

    /** Pemulihan sedang menunggu. [isOffline] = jaringan benar-benar hilang, bukan sekadar sinyal yang tidak menjawab. */
    fun onWaiting(isOffline: Boolean) {
        if (!isEnabled() || isDeclined) return
        val delay = when {
            // Lagu cadangan habis dan lagu berikutnya macet juga: tidak perlu menunggu lagi.
            isActive && cameByItself -> NEXT_DELAY_MS
            isOffline -> OFFLINE_DELAY_MS
            else -> DEAD_SIGNAL_DELAY_MS
        }
        val due = nowMs() + delay
        if (dueAtMs != UNSET && dueAtMs <= due) return
        stopTimer()
        dueAtMs = due
        schedule(delay, fire)
    }

    fun onTrackChanged(byItself: Boolean) {
        cameByItself = byItself
        stopTimer()
    }

    /** Dijeda, lagu berbunyi lagi, atau aplikasi lain mengambil audio. */
    fun stopTimer() {
        if (dueAtMs == UNSET) return
        dueAtMs = UNSET
        unschedule(fire)
    }

    /** Lagu lain berbunyi normal: jaringan pulih tanpa pernah tercatat putus (sinyal ada tapi sempat mati). */
    fun onPlaying(mediaId: String) {
        if (isActive && mediaId != onDeviceId) onNetworkRestored()
    }

    /** Internet kembali. Lagu yang sedang jalan tidak disentuh. */
    fun onNetworkRestored() {
        stopTimer()
        isActive = false
        isDeclined = false
        interrupted = null
    }

    /** Pengguna memilih menunggu lagu aslinya. */
    fun decline() {
        val back = interrupted ?: return
        val p = player() ?: return
        isDeclined = true
        isActive = false
        interrupted = null
        val index = (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == back.mediaId } ?: return
        p.seekTo(index, back.positionMs)
        p.prepare()
        p.play()
    }

    private fun search() {
        dueAtMs = UNSET
        val p = player() ?: return
        val current = p.currentMediaItem ?: return
        if (!isStuck(p)) return
        val first = p.currentMediaItemIndex + 1
        val upcoming = (first until minOf(p.mediaItemCount, first + MAX_SEARCH)).map { p.getMediaItemAt(it) }
        findOnDevice(current, upcoming) { pick -> if (pick != null) start(current.mediaId, upcoming, pick) }
    }

    private fun start(stuckId: String, upcoming: List<MediaItem>, pick: Pick) {
        val p = player() ?: return
        // Selama mencari, pengguna bisa menjeda, mengganti lagu, atau internetnya kembali.
        if (isDeclined || !isEnabled() || !isStuck(p) || p.currentMediaItem?.mediaId != stuckId) return
        val next = p.currentMediaItemIndex + 1
        val stuckAtMs = stuckPositionMs()
        val target = if (stuckAtMs > 0L) next else next - 1
        val item = when (pick) {
            is Pick.Upcoming -> {
                val item = upcoming.getOrNull(pick.offset) ?: return
                val at = next + pick.offset
                if (at >= p.mediaItemCount || p.getMediaItemAt(at).mediaId != item.mediaId) return
                MupaMediaSessionBridge.markQueueEditedByService()
                if (at != target) p.moveMediaItem(at, target)
                item
            }
            is Pick.Extra -> {
                MupaMediaSessionBridge.markQueueEditedByService()
                p.addMediaItem(target, pick.item)
                pick.item
            }
        }
        if (!isActive) interrupted = Interrupted(stuckId, stuckAtMs)
        isActive = true
        onDeviceId = item.mediaId
        p.seekTo(target, 0L)
        p.prepare()
        p.play()
        onStarted()
    }

    private fun isStuck(p: Player): Boolean =
        p.playWhenReady && p.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            p.playbackState != Player.STATE_READY && p.playbackState != Player.STATE_ENDED

    companion object {
        const val OFFLINE_DELAY_MS = 8_000L
        const val DEAD_SIGNAL_DELAY_MS = 30_000L
        const val NEXT_DELAY_MS = 500L
        private const val MAX_SEARCH = 100
        private const val UNSET = -1L
    }
}
