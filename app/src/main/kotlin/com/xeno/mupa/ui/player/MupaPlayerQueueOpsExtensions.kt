package com.xeno.mupa.ui.player

import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.ui.undo.MupaUndo
import com.xeno.mupa.core.designsystem.theme.mupaText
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
import com.xeno.mupa.streaming.api.runSuspendCatching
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


internal fun MupaPlayerViewModel.optimizeQueueByBpmImpl() {
    analyzeQueueBpmImpl(autoReorder = true)
}

internal fun MupaPlayerViewModel.analyzeQueueBpmImpl(autoReorder: Boolean) {
    val snapshot = _uiState.value
    val startIdx = snapshot.currentIndex
    val activeTrackId = snapshot.currentTrack?.id
    if (snapshot.queue.isEmpty() || startIdx !in snapshot.queue.indices) return
    // Analisis cukup 4 lagu terdekat (aktif + 3 berikutnya), BUKAN 14 lagu paralel yang bikin jaringan & MediaCodec lag!
    val slice = snapshot.queue.drop(startIdx).take(4)
    if (slice.isEmpty()) return

    bpmAnalyzeJob?.cancel()
    bpmAnalyzeJob = viewModelScope.launch {
        // Tunggu lagu aktif benar-benar lancar & buffer >= 8 dtk sebelum mengunduh preview MP3 BPM!
        if (!awaitActiveTrackReady(activeTrackId, minBufferedMs = 8_000L, maxWaitMs = 10_000L)) {
            return@launch
        }
        delay(1_200L)
        if (_uiState.value.currentTrack?.id != activeTrackId || _uiState.value.isBuffering) return@launch
        _uiState.update { it.copy(isOptimizingQueueBpm = autoReorder) }
        runSuspendCatching {
            trackBpmResolver.resolveFeaturesBatch(
                tracks = slice,
                maxTracks = 4,
                shouldAbort = { _uiState.value.currentTrack?.id != activeTrackId || _uiState.value.isBuffering },
            )
        }
        val allBpms = MupaCrossfadeConfig.snapshotTrackBpms()
        val allFeatures = MupaCrossfadeConfig.snapshotTrackFeatures()
        _uiState.update { it.copy(trackBpms = allBpms) }

        if (autoReorder) {
            val latest = _uiState.value
            val curIdx = latest.currentIndex
            val reordered = SmartTempoQueueOrderer.reorderUpcomingByTempo(
                queue = latest.queue,
                currentIndex = curIdx,
                featuresMap = allFeatures,
            )
            if (reordered != latest.queue) {
                _uiState.update { st ->
                    if (st.currentIndex == curIdx && st.queue.size == reordered.size) {
                        st.copy(queue = reordered, isOptimizingQueueBpm = false)
                    } else {
                        st.copy(isOptimizingQueueBpm = false)
                    }
                }
                withController { ctrl ->
                    syncUpcomingControllerItems(ctrl, reordered, curIdx)
                }
                persistCurrentQueue()
                preResolveNextTrack()
            } else {
                _uiState.update { it.copy(isOptimizingQueueBpm = false) }
            }
        } else {
            _uiState.update { it.copy(isOptimizingQueueBpm = false) }
        }
    }
}

internal fun MupaPlayerViewModel.moveQueueItemImpl(fromIndex: Int, toIndex: Int) {
    var moved = false
    var finalQueue: List<Track> = emptyList()
    var finalCurrentIndex = 0
    _uiState.update { state ->
        if (fromIndex !in state.queue.indices || toIndex !in state.queue.indices || fromIndex == toIndex) {
            return@update state
        }
        val mutable = state.queue.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        // Lacak posisi currentIndex secara presisi (aman meski lagu duplikat muncul lebih dari sekali di antrean)
        val newCurrentIndex = when {
            state.currentIndex == fromIndex -> toIndex
            fromIndex < state.currentIndex && toIndex >= state.currentIndex -> state.currentIndex - 1
            fromIndex > state.currentIndex && toIndex <= state.currentIndex -> state.currentIndex + 1
            else -> state.currentIndex
        }.coerceIn(0, mutable.lastIndex)
        val updatedOrig = if (!state.isShuffleEnabled) mutable else state.originalQueueOrder
        moved = true
        finalQueue = mutable
        finalCurrentIndex = newCurrentIndex
        state.copy(
            queue = mutable,
            originalQueueOrder = updatedOrig,
            currentIndex = newCurrentIndex,
            currentTrack = mutable.getOrNull(newCurrentIndex) ?: state.currentTrack,
        )
    }
    if (!moved) return
    withController { ctrl ->
        runCatching {
            val count = ctrl.mediaItemCount
            if (count == finalQueue.size &&
                fromIndex in 0 until count &&
                toIndex in 0 until count
            ) {
                ctrl.moveMediaItem(fromIndex, toIndex)
            } else {
                syncUpcomingControllerItems(ctrl, finalQueue, finalCurrentIndex)
            }
        }.onFailure {
            quietly { syncUpcomingControllerItems(ctrl, finalQueue, finalCurrentIndex) }
        }
    }
    persistCurrentQueue()
    preResolveNextTrack()
}

/** Semua yang dibutuhkan untuk menaruh kembali satu lagu yang dihapus dari antrean. */
internal data class RemovedQueueItem(
    val track: Track,
    val index: Int,
    val originalIndex: Int,
    val wasManual: Boolean,
    val wasSmartPick: Boolean,
    val remainingIds: Set<String>,
)

/** Null bila antreannya sudah diganti atau lagunya sudah kembali. Lagu yang sedang diputar tidak berubah. */
internal fun MupaPlayerUiState.withRestored(removed: RemovedQueueItem): MupaPlayerUiState? {
    val ids = queue.mapTo(HashSet()) { it.id }
    if (!ids.containsAll(removed.remainingIds) || (removed.track.id in ids && removed.track.id !in removed.remainingIds)) return null
    val at = removed.index.coerceIn(0, queue.size)
    val newIndex = if (at <= currentIndex) currentIndex + 1 else currentIndex
    val isManual = removed.wasManual && at in (newIndex + 1)..(newIndex + manualQueueCount + 1)
    return copy(
        queue = queue.toMutableList().apply { add(at, removed.track) },
        originalQueueOrder = originalQueueOrder.toMutableList().apply {
            add(removed.originalIndex.takeIf { it >= 0 }?.coerceAtMost(size) ?: size, removed.track)
        },
        currentIndex = newIndex,
        manualQueueCount = if (isManual) manualQueueCount + 1 else manualQueueCount,
        smartPickIds = if (removed.wasSmartPick) smartPickIds + removed.track.id else smartPickIds,
    )
}

private fun MupaPlayerViewModel.restoreQueueItem(removed: RemovedQueueItem) {
    val before = _uiState.value
    val restored = before.withRestored(removed) ?: return
    if (!_uiState.compareAndSet(before, restored)) return restoreQueueItem(removed)
    dismissedSmartPickIds.remove(removed.track.id)
    val at = removed.index.coerceIn(0, before.queue.size)
    withController { ctrl ->
        if (ctrl.mediaItemCount == restored.queue.size - 1) {
            ctrl.addMediaItems(at, toMediaItems(listOf(removed.track)))
        } else {
            syncUpcomingControllerItems(ctrl, restored.queue, restored.currentIndex)
        }
    }
    persistCurrentQueue()
    preResolveNextTrack()
}

internal fun MupaPlayerViewModel.removeQueueItemImpl(index: Int) {
    var removedItem: RemovedQueueItem? = null
    var finalQueue: List<Track> = emptyList()
    var finalCurrentIndex = 0
    _uiState.update { state ->
        if (index !in state.queue.indices || state.queue.size <= 1) return@update state
        val mutable = state.queue.toMutableList()
        val removed = mutable.removeAt(index)
        val newIndex = when {
            index < state.currentIndex -> state.currentIndex - 1
            index == state.currentIndex -> index.coerceAtMost(mutable.lastIndex)
            else -> state.currentIndex
        }.coerceIn(0, mutable.lastIndex)
        val nextTrack = mutable[newIndex]
        val updatedOrig = state.originalQueueOrder.toMutableList().apply {
            val rIdx = indexOfFirst { it.id == removed.id }
            if (rIdx >= 0) removeAt(rIdx)
        }
        val wasManual = index in (state.currentIndex + 1)..(state.currentIndex + state.manualQueueCount)
        val updatedManualCount = if (wasManual) (state.manualQueueCount - 1).coerceAtLeast(0) else state.manualQueueCount
        if (removed.id in state.smartPickIds) {
            dismissedSmartPickIds.add(removed.id)
        }
        removedItem = RemovedQueueItem(
            track = removed,
            index = index,
            originalIndex = state.originalQueueOrder.indexOfFirst { it.id == removed.id },
            wasManual = wasManual,
            wasSmartPick = removed.id in state.smartPickIds,
            remainingIds = mutable.mapTo(HashSet()) { it.id },
        )
        finalQueue = mutable
        finalCurrentIndex = newIndex
        state.copy(
            queue = mutable,
            originalQueueOrder = updatedOrig.ifEmpty { mutable },
            currentIndex = newIndex,
            currentTrack = nextTrack,
            manualQueueCount = updatedManualCount,
            smartPickIds = state.smartPickIds - removed.id,
            durationMs = nextTrack.durationMs.coerceAtLeast(0L),
        )
    }
    val removed = removedItem ?: return
    withController { ctrl ->
        runCatching {
            if (index in 0 until ctrl.mediaItemCount && ctrl.mediaItemCount > 1) {
                ctrl.removeMediaItem(index)
            } else {
                syncUpcomingControllerItems(ctrl, finalQueue, finalCurrentIndex)
            }
        }.onFailure {
            quietly { syncUpcomingControllerItems(ctrl, finalQueue, finalCurrentIndex) }
        }
    }
    persistCurrentQueue()
    preResolveNextTrack()
    MupaUndo.offer(mupaText("Dihapus dari antrean", "Removed from queue", "已从队列中移除")) { restoreQueueItem(removed) }
}

internal fun MupaPlayerViewModel.clearUpcomingQueueImpl() {
    val state = _uiState.value
    val current = state.currentTrack ?: return
    val curIdx = state.currentIndex
    val kept = state.queue.take((curIdx + 1).coerceIn(1, state.queue.size))
    _uiState.update {
        it.copy(
            queue = kept,
            originalQueueOrder = kept,
            currentIndex = curIdx.coerceIn(0, kept.lastIndex),
            manualQueueCount = 0,
            smartPickIds = emptySet(),
            isSmartPickerEnabled = false,
            isSmartPickerLoading = false,
        )
    }
    withController { ctrl ->
        val removeStart = curIdx + 1
        if (ctrl.mediaItemCount > removeStart) {
            ctrl.removeMediaItems(removeStart, ctrl.mediaItemCount)
        }
    }
    persistCurrentQueue()
}
