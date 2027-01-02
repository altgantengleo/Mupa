package com.xeno.mupa.ui.player
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.lyrics.LyricsRequest
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* Kerja latar yang menunggu lagu aktif lancar lebih dulu. */

internal suspend fun MupaPlayerViewModel.awaitActiveTrackReadyImpl(
    expectedTrackId: String?,
    minBufferedMs: Long,
    maxWaitMs: Long,
): Boolean {
    if (expectedTrackId.isNullOrBlank()) return true
    val deadline = android.os.SystemClock.elapsedRealtime() + maxWaitMs
    while (android.os.SystemClock.elapsedRealtime() < deadline) {
        val st = _uiState.value
        val cur = st.currentTrack ?: return false
        if (cur.id != expectedTrackId) return false
        if (cur.sourceType == AudioSourceType.LOCAL) {
            delay(150L)
            return _uiState.value.currentTrack?.id == expectedTrackId
        }
        if (st.isPlaying && !st.isBuffering) {
            val liveBuf = maxOf(st.bufferedPositionMs, _playbackProgress.value.bufferedPositionMs)
            if (liveBuf >= minBufferedMs) {
                return true
            }
        }
        delay(200L)
    }
    val finalState = _uiState.value
    return finalState.currentTrack?.id == expectedTrackId && !finalState.isBuffering
}

internal fun MupaPlayerViewModel.preResolveNextTrackImpl() {
    if (MupaHyperEngineConfig.effectiveDataSaverEnabled) {
        preResolveJob?.cancel()
        return
    }
    val state = _uiState.value
    val activeTrackId = state.currentTrack?.id
    val lyricsCount = MupaHyperEngineConfig.lyricsPrefetchCount
    val upcomingQueue = state.queue.drop(state.currentIndex + 1)
    if (upcomingQueue.isEmpty()) return
    preResolveJob?.cancel()
    preResolveJob = viewModelScope.launch(Dispatchers.IO) {
        kotlinx.coroutines.delay(1_200L)
        if (_uiState.value.currentTrack?.id != activeTrackId) return@launch
        if (MupaHyperEngineConfig.effectiveDataSaverEnabled) return@launch
        if (!com.xeno.mupa.performance.MupaAppLifecycle.isForeground.value) return@launch
        if (!networkConnectivityMonitor.checkCurrentlyOnline()) return@launch

        if (!awaitActiveTrackReady(activeTrackId, minBufferedMs = 3_000L, maxWaitMs = 8_000L)) {
            return@launch
        }
        if (!com.xeno.mupa.performance.MupaAppLifecycle.isForeground.value) return@launch

        val isMetered = networkConnectivityMonitor.isMetered.value || MupaHyperEngineConfig.isEffectivelyMetered
        val artWarmCount = when {
            MupaHyperEngineConfig.effectiveDataSaverEnabled -> 0
            isMetered -> 2
            else -> 6
        }
        if (artWarmCount > 0) {
            val queueArts = _uiState.value.queue
                .drop(_uiState.value.currentIndex + 1)
                .take(artWarmCount)
                .mapNotNull { it.artworkUrl?.takeIf { u -> u.startsWith("http") } }
                .distinct()
            if (queueArts.isNotEmpty()) {
                quietly {
                    val loader = coil3.SingletonImageLoader.get(appContext)
                    queueArts.forEach { artUrl ->
                        loader.enqueue(
                            coil3.request.ImageRequest.Builder(appContext)
                                .data(artUrl)
                                .size(192)
                                .build(),
                        )
                    }
                }
            }
        }

        if (!isMetered && lyricsCount > 0) {
            val lyricsUpcoming = _uiState.value.queue
                .drop(_uiState.value.currentIndex + 1)
                .take(minOf(lyricsCount, 2))
            for (nextTrack in lyricsUpcoming) {
                if (_uiState.value.currentTrack?.id != activeTrackId) return@launch
                if (!com.xeno.mupa.performance.MupaAppLifecycle.isForeground.value) return@launch
                if (_uiState.value.isBuffering) return@launch
                runSuspendCatching {
                    lyricsRepository.getLyrics(
                        LyricsRequest(
                            trackId = nextTrack.id,
                            title = nextTrack.title,
                            artistName = nextTrack.artistName,
                            albumTitle = nextTrack.albumTitle,
                            durationMs = nextTrack.durationMs,
                            sourceType = nextTrack.sourceType,
                        ),
                        forceRefresh = false,
                    )
                }
                delay(250L)
            }
        }
    }
}
