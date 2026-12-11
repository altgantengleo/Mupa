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

    fun onForeground() {
        _isForeground.value = true
        com.xeno.mupa.playback.MupaMediaSessionBridge.isAppForeground = true
    }

    fun onBackground() {
        _isForeground.value = false
        com.xeno.mupa.playback.MupaMediaSessionBridge.isAppForeground = false
    }
}
