package com.xeno.mupa.playback

/**
 * Menentukan kapan lagu yang tidak ada di sumber mana pun dilewati, supaya antrean tidak berhenti karenanya.
 * Setelah [maxInARow] lagu berturut-turut penyebabnya mungkin bukan lagunya, jadi pemutaran berhenti dan pengguna diberi tahu.
 *
 * Hanya dipakai dari main thread.
 */
internal class MupaMissingSongSkipper(private val maxInARow: Int = 3) {
    private var skippedInARow = 0

    fun shouldSkip(isNotFound: Boolean, isOnline: Boolean, hasBeenHeard: Boolean, hasNext: Boolean): Boolean {
        if (!isNotFound || !isOnline || hasBeenHeard || !hasNext) return false
        if (skippedInARow >= maxInARow) {
            skippedInARow = 0
            return false
        }
        skippedInARow += 1
        return true
    }

    fun onSongPlaying() {
        skippedInARow = 0
    }
}
