package com.xeno.mupa.ui.player
import androidx.lifecycle.viewModelScope
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.SmartShuffleEngine
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.playback.MupaCrossfadeConfig
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/* Radio dan lanjutan antrean otomatis, online maupun dari lagu yang ada di HP. */

internal suspend fun MupaPlayerViewModel.buildOfflinePlayablePool(): List<Track> {
    val local = runSuspendCatching { localLibraryRepository.localTracksFlow.firstOrNull().orEmpty() }.getOrDefault(emptyList())
    val downloaded = offlineDownloadRepository.offlineTracks.value
    if (local.isEmpty()) return downloaded
    if (downloaded.isEmpty()) return local
    val merged = LinkedHashMap<String, Track>(local.size + downloaded.size)
    downloaded.forEach { merged[it.id] = it }
    local.forEach { merged.putIfAbsent(it.id, it) }
    return merged.values.toList()
}

internal fun MupaPlayerViewModel.isOfflinePlaybackContext(seed: Track): Boolean {
    if (!networkConnectivityMonitor.checkCurrentlyOnline()) return true
    if (seed.sourceType == AudioSourceType.LOCAL) return true
    return _uiState.value.queueSource is QueueSource.Local
}

internal fun MupaPlayerViewModel.startSimilarRadioFromCurrentImpl(seedTrack: Track) {
    val state = _uiState.value
    val curTrack = state.currentTrack
    if (curTrack == null || curTrack.id != seedTrack.id) {
        playFromSearch(seedTrack)
        return
    }
    radioLoadJob?.cancel()
    radioLoadJob = viewModelScope.launch {
        _uiState.update { it.copy(isLoadingMoreQueue = true) }
        val offlineContext = isOfflinePlaybackContext(curTrack)
        val picked = if (offlineContext) {
            OfflineSmartQueueEngine.pickSmartOfflineTracks(
                seed = curTrack,
                offlinePool = buildOfflinePlayablePool(),
                existingQueue = listOf(curTrack),
                recentTrackIds = state.recentPlayedIds.toSet(),
                skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                favoriteTrackIds = favoritesRepository.favoriteIds.value,
                trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
                limit = 12,
            )
        } else {
            val relatedFromCatalog = runSuspendCatching {
                catalogAggregator.getSeedRelatedRadioTracks(curTrack, limit = 16)
            }.getOrDefault(emptyList())
            val ytNext = runSuspendCatching {
                radioProvider.getRadioNext(seedTrack = curTrack, continuationToken = null, playlistId = null).getOrNull()?.tracks.orEmpty()
            }.getOrDefault(emptyList())
            val filtered = SmartQueueFilter.filterAndOrderRadioCandidates(
                seed = curTrack,
                candidates = relatedFromCatalog + ytNext,
                existingQueue = listOf(curTrack),
                recentTrackIds = state.recentPlayedIds.toSet(),
                skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
            )
            brainEngine.rerankTracks(
                tracks = filtered,
                surface = com.xeno.mupa.data.brain.MupaBrainSurface.AUTO_QUEUE,
            ).take(14).ifEmpty {
                OfflineSmartQueueEngine.pickSmartOfflineTracks(
                    seed = curTrack,
                    offlinePool = buildOfflinePlayablePool(),
                    existingQueue = listOf(curTrack),
                    recentTrackIds = state.recentPlayedIds.toSet(),
                    skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                    favoriteTrackIds = favoritesRepository.favoriteIds.value,
                    trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
                    limit = 10,
                )
            }
        }
        val latest = _uiState.value
        if (latest.currentTrack?.id != curTrack.id || picked.isEmpty()) {
            _uiState.update { it.copy(isLoadingMoreQueue = false) }
            return@launch
        }
        val curIdx = latest.currentIndex.coerceIn(0, (latest.queue.size - 1).coerceAtLeast(0))
        val prefix = latest.queue.take(curIdx + 1)
        val hydratedPicked = picked.withFavoriteStatuses()
        val newQueue = prefix + hydratedPicked
        _uiState.update {
            it.copy(
                queue = newQueue,
                originalQueueOrder = newQueue,
                manualQueueCount = 0,
                queueSource = if (offlineContext) QueueSource.Local("Radio Se-DNA") else QueueSource.MixMupa("Radio Se-DNA"),
                isLoadingMoreQueue = false,
            )
        }
        withController { ctrl ->
            syncUpcomingControllerItems(ctrl, newQueue, curIdx)
        }
        persistCurrentQueue()
    }
}

internal fun MupaPlayerViewModel.maybeLoadMoreRadioQueueImpl() {
    val state = _uiState.value
    if (state.isLoadingMoreQueue) return
    val remaining = (state.queue.size - 1) - state.currentIndex
    if (remaining > 3) return
    val seedTrack = state.queue.lastOrNull() ?: state.currentTrack ?: return

    if (isOfflinePlaybackContext(seedTrack)) {
        if (state.repeatMode == RepeatMode.ONE) return
        val allowOfflineAutoExtend = state.isSmartPickerEnabled ||
            state.queueSource is QueueSource.Local ||
            state.queueSource.isInfinite
        if (!allowOfflineAutoExtend || remaining > 2) return
        radioLoadJob?.cancel()
        radioLoadJob = viewModelScope.launch {
            val curState = _uiState.value
            val (picked, pickedHydrated) = kotlinx.coroutines.withContext(Dispatchers.Default) {
                val offlinePool = buildOfflinePlayablePool()
                if (offlinePool.size <= curState.queue.size) {
                    emptyList<Track>() to emptyList<Track>()
                } else {
                    val rawPicked = OfflineSmartQueueEngine.pickSmartOfflineTracks(
                        seed = curState.queue.lastOrNull() ?: curState.currentTrack ?: seedTrack,
                        offlinePool = offlinePool,
                        existingQueue = curState.queue,
                        recentTrackIds = curState.recentPlayedIds.toSet(),
                        skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                        favoriteTrackIds = favoritesRepository.favoriteIds.value,
                        trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
                        limit = 6,
                    )
                    rawPicked to rawPicked.withFavoriteStatuses()
                }
            }
            if (picked.isEmpty()) return@launch
            val latestState = _uiState.value
            val newOriginal = latestState.originalQueueOrder + pickedHydrated
            val newQueue = if (latestState.isShuffleEnabled) {
                SmartShuffleEngine.insertShuffledContinuation(
                    currentQueue = latestState.queue,
                    currentIndex = latestState.currentIndex,
                    incoming = pickedHydrated,
                    seed = latestState.shuffleSeed.takeIf { it != 0L } ?: System.nanoTime(),
                )
            } else {
                latestState.queue + pickedHydrated
            }
            _uiState.update {
                it.copy(
                    queue = newQueue,
                    originalQueueOrder = newOriginal,
                )
            }
            withController { ctrl ->
                if (latestState.isShuffleEnabled) {
                    syncUpcomingControllerItems(ctrl, newQueue, latestState.currentIndex)
                } else {
                    ctrl.addMediaItems(toMediaItems(picked))
                }
            }
            persistCurrentQueue()
        }
        return
    }

    val allowInfinite = state.queueSource.isInfinite || state.isSmartPickerEnabled
    if (!allowInfinite) return
    if (seedTrack.sourceType != AudioSourceType.STREAMING) return

    loadRadioForSeed(
        seedTrack = seedTrack,
        expectedSource = state.queueSource,
        continuation = state.continuationToken,
        playlistId = state.radioPlaylistId,
    )
}

internal fun MupaPlayerViewModel.loadRadioForSeed(
    seedTrack: Track,
    expectedSource: QueueSource,
    continuation: String?,
    playlistId: String?,
) {
    radioLoadJob?.cancel()
    radioLoadJob = viewModelScope.launch {
        _uiState.update { it.copy(isLoadingMoreQueue = true) }
        // Beri prioritas penuh pada lagu aktif yang baru ditekan agar mulai berbunyi duluan sebelum menarik daftar radio!
        if (continuation == null && expectedSource is QueueSource.Radio) {
            awaitActiveTrackReady(seedTrack.id, minBufferedMs = 2_000L, maxWaitMs = 3_500L)
        }

        // Untuk halaman pertama Radio (mis. putar "Super Shy" dari Pencarian):
        // utamakan lagu artis terkait resmi Deezer (K-Pop tetap K-Pop!) sebelum fallback ke YT Radio agar tidak melenceng ke pop lokal/artis onboarding.
        val seedRelated = if (continuation == null && expectedSource is QueueSource.Radio) {
            runSuspendCatching { catalogAggregator.getSeedRelatedRadioTracks(seedTrack, limit = 16) }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val ytResult = radioProvider.getRadioNext(
            seedTrack = seedTrack,
            continuationToken = continuation,
            playlistId = playlistId,
        )
        val ytPage = ytResult.getOrNull()
        val combinedRaw = if (seedRelated.isNotEmpty()) {
            // Utamakan kandidat terkait genre/artis resmi, lalu tambahkan YT radio untuk lanjutan tak terbatas
            seedRelated + ytPage?.tracks.orEmpty().take(8)
        } else {
            ytPage?.tracks.orEmpty()
        }

        val current = _uiState.value
        if (current.queueSource != expectedSource) return@launch
        val filtered = SmartQueueFilter.filterAndOrderRadioCandidates(
            seed = current.currentTrack ?: seedTrack,
            candidates = combinedRaw,
            existingQueue = current.queue,
            recentTrackIds = current.recentPlayedIds.toSet(),
            skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
            trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
        )
        if (filtered.isNotEmpty()) {
            val filteredHydrated = filtered.withFavoriteStatuses()
            val newOriginal = current.originalQueueOrder + filteredHydrated
            val newQueue = if (current.isShuffleEnabled) {
                SmartShuffleEngine.insertShuffledContinuation(
                    currentQueue = current.queue,
                    currentIndex = current.currentIndex,
                    incoming = filteredHydrated,
                    seed = current.shuffleSeed.takeIf { it != 0L } ?: System.nanoTime(),
                )
            } else {
                current.queue + filteredHydrated
            }
            _uiState.update {
                it.copy(
                    queue = newQueue,
                    originalQueueOrder = newOriginal,
                    continuationToken = ytPage?.continuationToken,
                    radioPlaylistId = ytPage?.playlistId ?: it.radioPlaylistId,
                    isLoadingMoreQueue = false,
                )
            }
            withController { ctrl ->
                if (current.isShuffleEnabled) {
                    syncUpcomingControllerItems(ctrl, newQueue, current.currentIndex)
                } else {
                    ctrl.addMediaItems(toMediaItems(filtered))
                }
            }
            persistCurrentQueue()
            prewarmUpcomingUltraDynamic()
            if (_uiState.value.superCrossfadeEnabled) {
                analyzeQueueBpm(autoReorder = true)
            }
        } else {
            _uiState.update {
                it.copy(
                    continuationToken = ytPage?.continuationToken,
                    radioPlaylistId = ytPage?.playlistId ?: it.radioPlaylistId,
                    isLoadingMoreQueue = false,
                )
            }
        }
    }
}

internal fun MupaPlayerViewModel.toggleSmartPickerImpl() {
    val state = _uiState.value
    if (state.queue.isEmpty() || state.currentTrack == null) return
    if (state.isSmartPickerEnabled) {
        smartPickerJob?.cancel()
        val curIdx = state.currentIndex
        val smartIds = state.smartPickIds
        val head = state.queue.take((curIdx + 1).coerceIn(1, state.queue.size))
        val tail = state.queue.drop(head.size).filterNot { it.id in smartIds }
        val cleaned = head + tail
        _uiState.update {
            it.copy(
                queue = cleaned,
                originalQueueOrder = it.originalQueueOrder.filterNot { t -> t.id in smartIds }.ifEmpty { cleaned },
                smartPickIds = emptySet(),
                isSmartPickerEnabled = false,
                isSmartPickerLoading = false,
            )
        }
        withController { ctrl ->
            syncUpcomingControllerItems(ctrl, cleaned, curIdx)
        }
        persistCurrentQueue()
        return
    }

    _uiState.update { it.copy(isSmartPickerEnabled = true, isSmartPickerLoading = true) }
    smartPickerJob?.cancel()
    smartPickerJob = viewModelScope.launch {
        val seed = _uiState.value.currentTrack ?: return@launch
        val offlineContext = isOfflinePlaybackContext(seed)
        val snapshotBefore = _uiState.value
        val picked = if (offlineContext) {
            OfflineSmartQueueEngine.pickSmartOfflineTracks(
                seed = seed,
                offlinePool = buildOfflinePlayablePool().filterNot { it.id in dismissedSmartPickIds },
                existingQueue = snapshotBefore.queue,
                recentTrackIds = snapshotBefore.recentPlayedIds.toSet(),
                skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                favoriteTrackIds = favoritesRepository.favoriteIds.value,
                trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
                limit = 5,
            )
        } else {
            val relatedFromCatalog = runSuspendCatching {
                catalogAggregator.getSeedRelatedRadioTracks(seed, limit = 12)
            }.getOrDefault(emptyList())
            val ytNext = runSuspendCatching {
                radioProvider.getRadioNext(seedTrack = seed, continuationToken = null, playlistId = null).getOrNull()?.tracks.orEmpty()
            }.getOrDefault(emptyList())

            val snapshot = _uiState.value
            if (!snapshot.isSmartPickerEnabled) return@launch
            val rawCandidates = (relatedFromCatalog + ytNext)
                .filterNot { it.id in dismissedSmartPickIds }

            val filteredRadio = SmartQueueFilter.filterAndOrderRadioCandidates(
                seed = snapshot.currentTrack ?: seed,
                candidates = rawCandidates,
                existingQueue = snapshot.queue,
                recentTrackIds = snapshot.recentPlayedIds.toSet(),
                skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
            )
            brainEngine.rerankTracks(
                tracks = filteredRadio,
                surface = com.xeno.mupa.data.brain.MupaBrainSurface.AUTO_QUEUE,
            ).take(5).ifEmpty {
                // Fallback cerdas ke kolam offline jika jaringan sedang tersendat
                OfflineSmartQueueEngine.pickSmartOfflineTracks(
                    seed = snapshot.currentTrack ?: seed,
                    offlinePool = buildOfflinePlayablePool().filterNot { it.id in dismissedSmartPickIds },
                    existingQueue = snapshot.queue,
                    recentTrackIds = snapshot.recentPlayedIds.toSet(),
                    skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                    favoriteTrackIds = favoritesRepository.favoriteIds.value,
                    trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
                    limit = 5,
                )
            }
        }
        val snapshot = _uiState.value
        if (!snapshot.isSmartPickerEnabled) return@launch

        if (picked.isEmpty()) {
            _uiState.update { it.copy(isSmartPickerLoading = false) }
            return@launch
        }

        // Sisipkan 1 Pilihan Pintar tiap 2 lagu di zona konteks (SESUDAH manualQueueCount!)
        val curIdx = snapshot.currentIndex
        val manualEnd = (curIdx + 1 + snapshot.manualQueueCount).coerceIn(curIdx + 1, snapshot.queue.size)
        val prefix = snapshot.queue.take(manualEnd)
        val contextTail = snapshot.queue.drop(manualEnd)
        val woven = ArrayList<Track>(prefix.size + contextTail.size + picked.size)
        woven.addAll(prefix)
        var pickCursor = 0
        if (contextTail.isEmpty()) {
            woven.addAll(picked)
        } else {
            contextTail.forEachIndexed { idx, track ->
                woven.add(track)
                if ((idx + 1) % 2 == 0 && pickCursor < picked.size) {
                    woven.add(picked[pickCursor++])
                }
            }
            while (pickCursor < picked.size) {
                woven.add(picked[pickCursor++])
            }
        }

        val addedIds = picked.map { it.id }.toSet()
        _uiState.update {
            it.copy(
                queue = woven,
                smartPickIds = it.smartPickIds + addedIds,
                isSmartPickerLoading = false,
            )
        }
        withController { ctrl ->
            syncUpcomingControllerItems(ctrl, woven, curIdx)
        }
        persistCurrentQueue()
    }
}
