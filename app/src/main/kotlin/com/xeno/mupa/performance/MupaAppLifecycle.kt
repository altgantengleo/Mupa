package com.xeno.mupa.performance

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pelacak ringan status foreground/background UI Mupa (v2.4 Battery & Performance).
 * Memungkinkan ticker UI (progress bar, lirik 30fps, sampling statistik) berhenti otomatis
 * saat layar mati atau aplikasi di latar belakang agar CPU tidur penuh tanpa menghentikan audio.
 */
object MupaAppLifecycle {
    private val _isForeground = MutableStateFlow(true)
    val isForeground: StateFlow<Boolean> = _isForeground.asStateFlow()

    private var visibleWindows = 0

    fun onWindowShown() {
        visibleWindows++
        publish(true)
    }

    /**
     * Saat sistem mengganti jendela (sesudah pembaruan atau ganti ikon), yang lama baru berhenti setelah yang baru tampil.
     * Mengembalikan true hanya kalau tidak ada lagi jendela yang terlihat.
     */
    fun onWindowHidden(): Boolean {
        visibleWindows = (visibleWindows - 1).coerceAtLeast(0)
        if (visibleWindows > 0) return false
        publish(false)
        return true
    }

    private fun publish(foreground: Boolean) {
        _isForeground.value = foreground
        com.xeno.mupa.playback.MupaMediaSessionBridge.isAppForeground = foreground
    }
}
