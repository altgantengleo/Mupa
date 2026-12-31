package com.xeno.mupa.ui.player

import androidx.media3.common.Player

/**
 * Untuk pemutar yang sudah diminta berbunyi tetapi belum terdengar (memuat, habis, atau fokus audio diambil).
 * Mengembalikan false bila pemutar dijeda atau kosong; saat itu pemanggil yang memulai pemutaran.
 */
internal fun Player.continueWantedPlayback(isRetryPending: Boolean): Boolean {
    if (!playWhenReady || mediaItemCount == 0) return false
    when (playbackState) {
        Player.STATE_ENDED -> seekToDefaultPosition(currentMediaItemIndex)
        // Percobaan ulang punya jadwalnya sendiri; menyiapkan pemutar di sini akan mendahuluinya.
        Player.STATE_IDLE -> if (!isRetryPending) prepare()
    }
    play()
    return true
}
