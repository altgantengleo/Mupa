package com.xeno.mupa.ui.player
import com.xeno.mupa.core.model.SmartShuffleEngine
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/* Putar berikutnya, tambah ke antrean, dan acak. */

internal fun MupaPlayerViewModel.playNextImpl(track: Track) {
    val hydratedTrack = track.withFavoriteStatus()
    val state = _uiState.value
    if (state.queue.isEmpty() || state.currentTrack == null) {
        playQueue(listOf(hydratedTrack), 0)
        return
    }
    val insertIdx = (state.currentIndex + 1).coerceIn(0, state.queue.size)
    val newQueue = state.queue.toMutableList().apply { add(insertIdx, hydratedTrack) }
    val newOrig = state.originalQueueOrder.toMutableList().apply {
        val idx = indexOfFirst { it.id == state.currentTrack.id }
        if (idx >= 0) add(idx + 1, hydratedTrack) else add(hydratedTrack)
    }
    _uiState.update {
        it.copy(
            queue = newQueue,
            originalQueueOrder = newOrig,
            manualQueueCount = it.manualQueueCount + 1,
        )
    }
    withController { ctrl ->
        syncUpcomingControllerItems(ctrl, newQueue, state.currentIndex)
    }
    persistCurrentQueue()
}

internal fun MupaPlayerViewModel.addToQueueImpl(track: Track) {
    val hydratedTrack = track.withFavoriteStatus()
    val state = _uiState.value
    if (state.queue.isEmpty() || state.currentTrack == null) {
        playQueue(listOf(hydratedTrack), 0)
        return
    }
    val insertIdx = (state.currentIndex + 1 + state.manualQueueCount).coerceIn(0, state.queue.size)
    val newQueue = state.queue.toMutableList().apply { add(insertIdx, hydratedTrack) }
    val newOrig = state.originalQueueOrder.toMutableList().apply {
        val idx = indexOfFirst { it.id == state.currentTrack.id }
        if (idx >= 0) {
            add((idx + 1 + state.manualQueueCount).coerceIn(0, size), hydratedTrack)
        } else {
            add(hydratedTrack)
        }
    }
    _uiState.update {
        it.copy(
            queue = newQueue,
            originalQueueOrder = newOrig,
            manualQueueCount = it.manualQueueCount + 1,
        )
    }
    withController { ctrl ->
        syncUpcomingControllerItems(ctrl, newQueue, state.currentIndex)
    }
    persistCurrentQueue()
}

internal fun MupaPlayerViewModel.clearManualQueueImpl() {
    val state = _uiState.value
    val count = state.manualQueueCount
    if (count <= 0 || state.queue.isEmpty()) return
    val start = (state.currentIndex + 1).coerceIn(0, state.queue.size)
    val end = (start + count).coerceIn(start, state.queue.size)
    if (start >= end) {
        _uiState.update { it.copy(manualQueueCount = 0) }
        return
    }
    val removedIds = state.queue.subList(start, end).map { it.id }.toSet()
    val newQueue = state.queue.toMutableList().apply { subList(start, end).clear() }
    val newOrig = state.originalQueueOrder.filterNot { it.id in removedIds }
    _uiState.update {
        it.copy(
            queue = newQueue,
            originalQueueOrder = newOrig.ifEmpty { newQueue },
            manualQueueCount = 0,
        )
    }
    withController { ctrl ->
        syncUpcomingControllerItems(ctrl, newQueue, state.currentIndex)
    }
    persistCurrentQueue()
}

internal fun MupaPlayerViewModel.toggleShuffleImpl() {
    val state = _uiState.value
    if (state.queue.isEmpty() || state.currentIndex !in state.queue.indices) return
    val next = !state.isShuffleEnabled
    val oldIndex = state.currentIndex
    val oldSize = state.queue.size
    val currentTrack = state.queue[oldIndex]
    val manualEnd = (oldIndex + 1 + state.manualQueueCount).coerceIn(oldIndex + 1, state.queue.size)
    val manualSlice = state.queue.subList(oldIndex + 1, manualEnd).toList()
    val original = state.originalQueueOrder.ifEmpty { state.queue }
    if (next) {
        val seed = System.nanoTime()
        // Spotify/Apple Music-style: pertahankan lagu aktif + zona manual persis sesudahnya,
        // lalu acak SELURUH lagu lain (termasuk lagu sebelum currentIndex saat berada di ujung antrean!)
        val lockedIds = buildSet {
            add(currentTrack.id)
            manualSlice.forEach { add(it.id) }
        }
        val poolFromOriginal = original.filter { it.id !in lockedIds }
        val poolIds = poolFromOriginal.mapTo(HashSet()) { it.id }
        val extraFromQueue = state.queue.filter { it.id !in lockedIds && it.id !in poolIds }
        val pool = poolFromOriginal + extraFromQueue
        val anchor = manualSlice.lastOrNull() ?: currentTrack
        val shuffledPool = if (pool.size >= 2) {
            SmartShuffleEngine.shuffleUpcoming(
                queue = listOf(anchor) + pool,
                currentIndex = 0,
                seed = seed,
            ).drop(1)
        } else {
            pool
        }
        val newQueue = listOf(currentTrack) + manualSlice + shuffledPool
        val newIndex = 0
        _uiState.update {
            it.copy(
                queue = newQueue,
                currentIndex = newIndex,
                originalQueueOrder = original,
                isShuffleEnabled = true,
                shuffleSeed = seed,
            )
        }
        withController { ctrl ->
            ctrl.shuffleModeEnabled = false
            ctrl.repeatMode = _uiState.value.repeatMode.toPlayerRepeatMode()
            val liveIdx = when {
                ctrl.mediaItemCount == oldSize && ctrl.currentMediaItemIndex == oldIndex -> oldIndex
                ctrl.mediaItemCount > 0 && ctrl.currentMediaItem?.mediaId == currentTrack.id -> ctrl.currentMediaItemIndex
                else -> -1
            }
            if (liveIdx >= 0) {
                if (liveIdx > 0) {
                    ctrl.removeMediaItems(0, liveIdx)
                }
                syncUpcomingControllerItems(ctrl, newQueue, newIndex)
            }
        }
    } else {
        // Kembalikan urutan asli penuh di sekitar lagu aktif + pertahankan zona manual tepat sesudahnya
        val manualIds = manualSlice.mapTo(HashSet()) { it.id }
        val origIdx = original.indexOfFirst { it.id == currentTrack.id }
        val beforeTracks: List<Track>
        val afterTracks: List<Track>
        if (origIdx >= 0) {
            beforeTracks = original.subList(0, origIdx).filter { it.id != currentTrack.id && it.id !in manualIds }
            val afterOriginal = original.subList(origIdx + 1, original.size).filter { it.id != currentTrack.id && it.id !in manualIds }
            val placedIds = buildSet {
                beforeTracks.forEach { add(it.id) }
                add(currentTrack.id)
                manualSlice.forEach { add(it.id) }
                afterOriginal.forEach { add(it.id) }
            }
            val extras = state.queue.filter { it.id !in placedIds }
            afterTracks = afterOriginal + extras
        } else {
            beforeTracks = emptyList()
            val remainingOriginal = original.filter { it.id != currentTrack.id && it.id !in manualIds }
            val placedIds = buildSet {
                add(currentTrack.id)
                manualSlice.forEach { add(it.id) }
                remainingOriginal.forEach { add(it.id) }
            }
            val extras = state.queue.filter { it.id !in placedIds }
            afterTracks = remainingOriginal + extras
        }
        val restored = beforeTracks + listOf(currentTrack) + manualSlice + afterTracks
        val newIndex = beforeTracks.size
        _uiState.update {
            it.copy(
                queue = restored,
                currentIndex = newIndex,
                isShuffleEnabled = false,
            )
        }
        withController { ctrl ->
            ctrl.shuffleModeEnabled = false
            ctrl.repeatMode = _uiState.value.repeatMode.toPlayerRepeatMode()
            val liveIdx = when {
                ctrl.mediaItemCount == oldSize && ctrl.currentMediaItemIndex == oldIndex -> oldIndex
                ctrl.mediaItemCount > 0 && ctrl.currentMediaItem?.mediaId == currentTrack.id -> ctrl.currentMediaItemIndex
                else -> -1
            }
            if (liveIdx >= 0) {
                if (liveIdx > 0) {
                    ctrl.removeMediaItems(0, liveIdx)
                }
                if (beforeTracks.isNotEmpty()) {
                    ctrl.addMediaItems(0, toMediaItems(beforeTracks))
                }
                syncUpcomingControllerItems(ctrl, restored, newIndex)
            }
        }
    }
    persistCurrentQueue()
}
