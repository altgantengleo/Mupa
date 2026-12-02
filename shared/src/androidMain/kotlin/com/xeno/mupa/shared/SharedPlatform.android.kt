package com.xeno.mupa.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual class PlatformAudioEngine actual constructor() {
    private val _state = MutableStateFlow(SharedPlaybackSnapshot())
    actual val state: StateFlow<SharedPlaybackSnapshot> = _state.asStateFlow()

    actual fun playTrack(track: SharedTrack, rate: Float) {
        _state.value = SharedPlaybackSnapshot(isPlaying = true, positionMs = 0L, durationMs = track.durationMs)
    }

    actual fun togglePlayPause() {
        _state.value = _state.value.copy(isPlaying = !_state.value.isPlaying)
    }

    actual fun seekTo(positionMs: Long) {
        _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0L))
    }

    actual fun setPlaybackRate(rate: Float) = Unit
    actual fun setOnTrackEnded(callback: () -> Unit) = Unit
    actual fun release() = Unit
}

actual fun createPlatformHttpClient(): HttpClient = HttpClient(OkHttp)
actual fun openExternalUrl(url: String) = Unit
actual fun platformLaunchArgs(): List<String> = emptyList()
actual fun platformAppVersion(): String = "2.5.1"
actual fun isIosPlatform(): Boolean = false
