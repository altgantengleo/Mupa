package com.xeno.mupa.ui.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPaletteCache
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.SmartShuffleEngine
import com.xeno.mupa.core.model.Track
import java.io.File
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.lyrics.LyricsRepository
import com.xeno.mupa.data.lyrics.LyricsRequest
import com.xeno.mupa.data.lyrics.syncQuality
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.streaming.SmartTempoQueueOrderer
import com.xeno.mupa.data.streaming.TrackBpmResolver
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import com.xeno.mupa.playback.MupaCrossfadeConfig
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.MupaPlaybackService
import com.xeno.mupa.playback.QueuePersistenceStore
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.ProviderRegistry
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.StreamingRadioProvider
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import com.xeno.mupa.widget.MupaWidgetUpdater
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject


internal fun MupaPlayerViewModel.fetchLyricsForCurrentTrackImpl(forceRefresh: Boolean = false) {
    val track = _uiState.value.currentTrack ?: return
    lyricsFetchJob?.cancel()
    lyricsFetchJob = viewModelScope.launch {
        _uiState.update {
            it.copy(
                lyricsLoading = true,
                lyricsError = null,
                lyricsProviderAttempts = emptyList(),
            )
        }
        if (forceRefresh) {
            com.xeno.mupa.data.lyrics.MupaLyricsOffsetStore.save(appContext, track.id, 0L)
            _uiState.update { it.copy(lyricsOffsetMs = 0L, lyricsAutoSyncNote = null) }
        }
        if (!forceRefresh && track.sourceType == AudioSourceType.STREAMING) {
            // Beri jalur penuh ke audio lagu aktif dulu (~1-2 detik) sebelum memicu multi-provider lirik
            awaitActiveTrackReady(track.id, minBufferedMs = 1_500L, maxWaitMs = 2_200L)
            if (_uiState.value.currentTrack?.id != track.id) return@launch
        }
        val request = LyricsRequest(
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            albumTitle = track.albumTitle,
            durationMs = _uiState.value.durationMs.takeIf { it > 0L } ?: track.durationMs,
            sourceType = track.sourceType,
        )
        var gotAnyDoc = false
        var lastError: String? = null
        lyricsRepository.observeLyricsResolution(request, forceRefresh = forceRefresh).collect { update ->
            if (_uiState.value.currentTrack?.id != track.id) return@collect
            val doc = update.bestDocument
            if (doc != null) {
                gotAnyDoc = true
                val savedOffset = com.xeno.mupa.data.lyrics.MupaLyricsOffsetStore.load(appContext, track.id)
                com.xeno.mupa.playback.MupaAudioEnergyBridge.captureEnabled = doc.isSynced && _uiState.value.isPlaying
                if (doc.isSynced) {
                    com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
                }
                _uiState.update {
                    it.copy(
                        lyrics = doc.lines,
                        lyricsIsPlain = !doc.isSynced,
                        lyricsProviderId = doc.providerId,
                        lyricsProviderLabel = doc.providerLabel,
                        lyricsSyncQuality = doc.syncQuality(),
                        lyricsProviderAttempts = update.attempts,
                        lyricsOffsetMs = if (it.lyricsOffsetMs != 0L) it.lyricsOffsetMs else savedOffset,
                        lyricsAutoSyncNote = null,
                        lyricsLoading = false,
                        lyricsError = null,
                    )
                }
            } else if (!update.isSearching) {
                lastError = update.errorMessage
                _uiState.update {
                    it.copy(
                        lyrics = emptyList(),
                        lyricsIsPlain = false,
                        lyricsProviderId = null,
                        lyricsProviderLabel = null,
                        lyricsSyncQuality = null,
                        lyricsProviderAttempts = update.attempts,
                        lyricsLoading = false,
                        lyricsError = lastError,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        lyricsProviderAttempts = update.attempts,
                        lyricsLoading = !gotAnyDoc,
                    )
                }
            }
        }
    }
}

internal fun MupaPlayerViewModel.selectLyricsProviderImpl(providerId: String) {
    val track = _uiState.value.currentTrack ?: return
    val chosen = _uiState.value.lyricsProviderAttempts
        .firstOrNull { it.providerId == providerId && it.isFound && it.document != null }
        ?.document ?: return
    val providerChanged = _uiState.value.lyricsProviderId != chosen.providerId
    com.xeno.mupa.playback.MupaAudioEnergyBridge.captureEnabled = chosen.isSynced && _uiState.value.isPlaying
    if (chosen.isSynced) {
        com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
    }
    if (providerChanged) {
        com.xeno.mupa.data.lyrics.MupaLyricsOffsetStore.save(appContext, track.id, 0L)
    }
    _uiState.update {
        it.copy(
            lyrics = chosen.lines,
            lyricsIsPlain = !chosen.isSynced,
            lyricsProviderId = chosen.providerId,
            lyricsProviderLabel = chosen.providerLabel,
            lyricsSyncQuality = chosen.syncQuality(),
            lyricsOffsetMs = if (providerChanged) 0L else it.lyricsOffsetMs,
            lyricsAutoSyncNote = if (providerChanged) null else it.lyricsAutoSyncNote,
            lyricsLoading = false,
            lyricsError = null,
        )
    }
    viewModelScope.launch {
        val request = LyricsRequest(
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            albumTitle = track.albumTitle,
            durationMs = _uiState.value.durationMs.takeIf { it > 0L } ?: track.durationMs,
            sourceType = track.sourceType,
        )
        lyricsRepository.pinSelectedDocument(request, chosen)
    }
}

internal fun MupaPlayerViewModel.importLyricsFromUriImpl(uri: Uri) {
    val track = _uiState.value.currentTrack ?: return
    viewModelScope.launch(Dispatchers.IO) {
        val text = runCatching {
            appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()?.takeIf { it.isNotBlank() }
        if (text == null) {
            if (_uiState.value.currentTrack?.id == track.id) {
                _uiState.update { it.copy(lyricsAutoSyncNote = "File lirik kosong atau gagal dibaca") }
            }
            return@launch
        }
        val displayName = uri.lastPathSegment?.substringAfterLast('/')
        val request = LyricsRequest(
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            albumTitle = track.albumTitle,
            durationMs = _uiState.value.durationMs.takeIf { it > 0L } ?: track.durationMs,
            sourceType = track.sourceType,
        )
        lyricsRepository.importManualLyrics(request, text, displayName).onSuccess { doc ->
            if (_uiState.value.currentTrack?.id == track.id) {
                com.xeno.mupa.data.lyrics.MupaLyricsOffsetStore.save(appContext, track.id, 0L)
                com.xeno.mupa.playback.MupaAudioEnergyBridge.captureEnabled = doc.isSynced && _uiState.value.isPlaying
                if (doc.isSynced) {
                    com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
                }
                _uiState.update {
                    it.copy(
                        lyrics = doc.lines,
                        lyricsIsPlain = !doc.isSynced,
                        lyricsProviderId = doc.providerId,
                        lyricsProviderLabel = doc.providerLabel,
                        lyricsSyncQuality = doc.syncQuality(),
                        lyricsOffsetMs = 0L,
                        lyricsAutoSyncNote = null,
                        lyricsLoading = false,
                        lyricsError = null,
                    )
                }
            }
        }.onFailure { err ->
            if (_uiState.value.currentTrack?.id == track.id) {
                _uiState.update {
                    it.copy(lyricsAutoSyncNote = err.message ?: "Gagal mengimpor file lirik")
                }
            }
        }
    }
}
