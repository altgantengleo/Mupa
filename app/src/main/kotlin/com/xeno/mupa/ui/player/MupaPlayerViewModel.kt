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

/**
 * ViewModel pemutar Mupa terhubung langsung ke MupaPlaybackService via Media3 MediaController.
 * - Menangani streaming (buffer segment ditampilkan) & lokal (URI SAF persisten, skip aman jika file hilang/dicabut).
 * - Menyediakan getCurrentPositionMs() ringan untuk ticker lirik 45ms tanpa rekomposisi seluruh layar.
 */
@HiltViewModel
class MupaPlayerViewModel @Inject constructor(
    @ApplicationContext internal val appContext: Context,
    private val queueStore: QueuePersistenceStore,
    internal val equalizerProcessor: FiveBandEqualizerProcessor,
    internal val audioFxChainProcessor: MupaAudioFxChainProcessor,
    internal val lyricsRepository: LyricsRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val favoritesRepository: FavoritesRepository,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val offlineDownloadRepository: OfflineDownloadRepository,
    private val radioProvider: StreamingRadioProvider,
    private val catalogAggregator: MultiProviderCatalogAggregator,
    private val providerRegistry: ProviderRegistry,
    private val innerTubeProvider: InnerTubeProvider,
    internal val trackBpmResolver: TrackBpmResolver,
    internal val preferencesRepository: PreferencesRepository,
    private val okHttpClient: okhttp3.OkHttpClient,
    private val audioCache: com.xeno.mupa.playback.MupaAudioCache,
    private val networkConnectivityMonitor: NetworkConnectivityMonitor,
    internal val autoEqRepository: com.xeno.mupa.data.audio.AutoEqRepository,
    internal val songTuningStore: com.xeno.mupa.data.audio.MupaSongTuningStore,
    private val listenBrainzClient: com.xeno.mupa.data.streaming.ListenBrainzClient,
    private val lastFmScrobbler: com.xeno.mupa.data.lastfm.LastFmScrobbler,
    private val sponsorBlockRepository: com.xeno.mupa.data.playback.MupaSponsorBlockRepository,
    private val animatedArtworkRepository: com.xeno.mupa.data.artwork.AppleMusicAnimatedArtworkRepository,
    private val brainEngine: com.xeno.mupa.data.brain.MupaBrainEngine,
) : ViewModel() {

    internal val _uiState = MutableStateFlow(MupaPlayerUiState())
    val uiState: StateFlow<MupaPlayerUiState> = _uiState.asStateFlow()

    /** Aliran progres 250ms terpisah (v2.8 Opt) agar MainActivity/MupaApp 0 rekomposisi saat memutar lagu! */
    internal val _playbackProgress = MutableStateFlow(PlaybackProgressState())
    val playbackProgress: StateFlow<PlaybackProgressState> = _playbackProgress.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val pendingCommands = ArrayDeque<(MediaController) -> Unit>()
    private var positionSyncJob: Job? = null
    internal var lyricsFetchJob: Job? = null
    private var radioLoadJob: Job? = null
    private var smartPickerJob: Job? = null
    internal val dismissedSmartPickIds = LinkedHashSet<String>()
    private val quickSkippedTrackIds = LinkedHashSet<String>()
    private var preResolveJob: Job? = null
    internal var bpmAnalyzeJob: Job? = null
    private var transportFadeJob: Job? = null
    private val sleepTimerCoordinator by lazy {
        MupaSleepTimerCoordinator(
            scope = viewModelScope,
            uiState = _uiState,
            withController = ::withController,
        )
    }
    private val ultraDynamicPrewarmer by lazy {
        MupaUltraDynamicPrewarmer(
            appContext = appContext,
            scope = viewModelScope,
            uiState = _uiState,
            awaitActiveTrackReady = ::awaitActiveTrackReady,
        )
    }
    internal var autoEqSearchJob: Job? = null
    private val backwardHistory = ArrayDeque<Track>()
    private var lastPrevTapElapsedMs: Long = 0L
    private var lastListenTickElapsedMs: Long = 0L
    private var pendingListenedMs: Long = 0L
    private var activeListenTrackId: String? = null
    private var activeListenTrack: Track? = null
    private var activeListenAccumulatedSec: Int = 0
    private var activeListenScrobbled: Boolean = false
    private var activeListenBrainReported: Boolean = false
    private var activeListenStartedEpochSec: Long = 0L
    private var activeSponsorTrackId: String? = null
    @Volatile
    private var activeSponsorSegments: List<com.xeno.mupa.data.playback.SponsorSegment> = emptyList()
    private val skippedSponsorUuids = java.util.Collections.synchronizedSet(HashSet<String>())
    private var lastSponsorSkipElapsedMs: Long = 0L
    private var sponsorBannerClearJob: Job? = null

    private fun Track.withFavoriteStatus(): Track {
        val fav = favoritesRepository.isTrackFavorited(this)
        return if (isFavorite == fav) this else copy(isFavorite = fav)
    }

    private fun List<Track>.withFavoriteStatuses(): List<Track> = map { it.withFavoriteStatus() }

    private fun resetListenBrainzSession(track: Track) {
        // Laporkan sesi lagu sebelumnya ke Mupa Brain jika belum dilaporkan (seek-immune wall-clock fraction)
        val prevTrack = activeListenTrack
        if (prevTrack != null && prevTrack.id != track.id && !activeListenBrainReported && activeListenAccumulatedSec > 0) {
            val prevDurSec = ((prevTrack.durationMs.takeIf { it > 0L } ?: 180_000L) / 1000L).coerceAtLeast(30L)
            val fraction = (activeListenAccumulatedSec.toDouble() / prevDurSec.toDouble()).coerceIn(0.0, 1.0)
            brainEngine.onListenSessionAsync(prevTrack, fraction)
        }
        activeListenTrackId = track.id
        activeListenTrack = track
        activeListenAccumulatedSec = 0
        activeListenScrobbled = false
        activeListenBrainReported = false
        activeListenStartedEpochSec = System.currentTimeMillis() / 1000L
        lastFmScrobbler.nowPlaying(track)
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = runSuspendCatching { preferencesRepository.userPreferences.firstOrNull() }.getOrNull() ?: return@launch
            if (prefs.listenBrainzScrobbleEnabled && prefs.listenBrainzToken.isNotBlank()) {
                listenBrainzClient.submitPlayingNow(prefs.listenBrainzToken, track)
            }
        }
    }

    private fun flushPendingListenedSeconds(trackOverride: Track? = null) {
        val secs = (pendingListenedMs / 1000L).toInt()
        if (secs > 0) {
            pendingListenedMs -= secs * 1000L
            val target = trackOverride ?: _uiState.value.currentTrack
            if (target != null) {
                listeningStatsRepository.addListenedSeconds(target, secs)
                if (activeListenTrackId == target.id && !activeListenScrobbled) {
                    activeListenAccumulatedSec += secs
                    val durSec = ((target.durationMs.takeIf { it > 0L } ?: _uiState.value.durationMs) / 1000L).toInt()
                    val thresholdSec = if (durSec > 0) (durSec / 2).coerceIn(30, 240) else 60
                    if (activeListenAccumulatedSec >= thresholdSec) {
                        activeListenScrobbled = true
                        if (!activeListenBrainReported) {
                            activeListenBrainReported = true
                            val frac = if (durSec > 0) (activeListenAccumulatedSec.toDouble() / durSec.toDouble()).coerceIn(0.5, 1.0) else 0.75
                            brainEngine.onListenSessionAsync(target, frac)
                        }
                        val startedSec = activeListenStartedEpochSec.takeIf { it > 0L } ?: (System.currentTimeMillis() / 1000L)
                        lastFmScrobbler.scrobble(target, startedSec, durSec)
                        viewModelScope.launch(Dispatchers.IO) {
                            val prefs = runSuspendCatching { preferencesRepository.userPreferences.firstOrNull() }.getOrNull() ?: return@launch
                            if (prefs.listenBrainzScrobbleEnabled && prefs.listenBrainzToken.isNotBlank()) {
                                listenBrainzClient.submitSingleListen(prefs.listenBrainzToken, target, startedSec)
                            }
                        }
                    }
                }
            }
        }
    }

    @Volatile
    private var isCleared: Boolean = false

    /**
     * Menyalin susunan antrean dari pemutar. Layanan bisa memindahkan atau menyisipkan lagu saat internet hilang,
     * juga ketika layar aplikasi sudah ditutup.
     */
    private fun adoptControllerQueue(ctrl: MediaController, nothingToRestore: Boolean = false) {
        val count = ctrl.mediaItemCount
        val state = _uiState.value
        // Antrean kosong = belum dipulihkan; pemulihan membawa sumber dan urutan aslinya, lalu memanggil ini lagi.
        if (count == 0 || (state.queue.isEmpty() && !nothingToRestore)) return
        MupaMediaSessionBridge.consumeQueueEditedByService()
        val items = List(count) { ctrl.getMediaItemAt(it) }
        val index = ctrl.currentMediaItemIndex.coerceIn(0, count - 1)
        if (state.currentIndex == index && items.size == state.queue.size && items.indices.all { items[it].mediaId == state.queue[it].id }) return
        val known = (offlineDownloadRepository.offlineTracks.value + state.queue).associateBy { it.id }
        val queue = items.map { item ->
            known[item.mediaId] ?: Track(
                id = item.mediaId,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artistName = item.mediaMetadata.artist?.toString().orEmpty(),
                albumTitle = item.mediaMetadata.albumTitle?.toString(),
                artworkUrl = item.mediaMetadata.artworkUri?.toString(),
                sourceType = if (item.mediaId.startsWith("content://")) AudioSourceType.LOCAL else AudioSourceType.STREAMING,
            )
        }
        // Tidak ada lagu yang sama: antrean diganti dari luar aplikasi (mobil), jadi radio dan urutan lamanya tidak berlaku lagi.
        val previousIds = state.queue.mapTo(HashSet()) { it.id }
        val isReplaced = queue.none { it.id in previousIds }
        _uiState.update {
            val adopted = it.copy(queue = queue, currentIndex = index, currentTrack = queue[index].withFavoriteStatus())
            if (!isReplaced) {
                adopted
            } else {
                adopted.copy(
                    queueSource = QueueSource.Local(),
                    continuationToken = null,
                    radioPlaylistId = null,
                    isShuffleEnabled = false,
                    originalQueueOrder = queue,
                    manualQueueCount = 0,
                )
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
            if (MupaMediaSessionBridge.consumeQueueEditedByService()) mediaController?.let(::adoptControllerQueue)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            _uiState.update { it.copy(transportIntent = if (playWhenReady) null else false) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                _uiState.update { it.copy(isPlaying = true, transportIntent = null) }
            } else {
                val ctrl = mediaController
                val currentTrackId = _uiState.value.currentTrack?.id
                val ctrlPos = ctrl
                    ?.takeIf { it.mediaItemCount > 0 && it.currentMediaItem?.mediaId == currentTrackId }
                    ?.currentPosition
                    ?.coerceAtLeast(0L)
                val pausedPos = ctrlPos
                    ?: _playbackProgress.value.positionMs.takeIf { it > 0L }
                    ?: _uiState.value.positionMs
                _playbackProgress.value = _playbackProgress.value.copy(positionMs = pausedPos)
                _uiState.update { it.copy(isPlaying = false, positionMs = pausedPos) }
            }
            val hasSyncedLyrics = !_uiState.value.lyricsIsPlain && _uiState.value.lyrics.isNotEmpty()
            com.xeno.mupa.playback.MupaAudioEnergyBridge.captureEnabled = isPlaying && hasSyncedLyrics
            if (isPlaying) {
                com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
                startPositionSync()
            } else {
                stopPositionSync()
                persistCurrentQueue(positionOverrideMs = _uiState.value.positionMs)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = mediaController
            val buffering = playbackState == Player.STATE_BUFFERING
            val realDuration = ctrl?.duration?.takeIf { it > 0L }
            val buffered = ctrl?.bufferedPosition?.coerceAtLeast(0L) ?: 0L
            _uiState.update { state ->
                state.copy(
                    isBuffering = buffering,
                    bufferedPositionMs = buffered,
                    durationMs = realDuration ?: state.durationMs,
                    errorMessage = if (playbackState == Player.STATE_READY) null else state.errorMessage,
                )
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val ctrl = mediaController ?: return
            flushPendingListenedSeconds(_uiState.value.currentTrack)
            lastListenTickElapsedMs = android.os.SystemClock.elapsedRealtime()
            // Sleep Timer Pro: mode "Berhenti di akhir lagu ini"
            if (_uiState.value.sleepTimerEndOfTrack &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
            ) {
                ctrl.pause()
                MupaCrossfadeConfig.resetSleepTimerState()
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        sleepTimerEndOfTrack = false,
                        sleepTimerMinutes = null,
                        sleepTimerRemainingSeconds = null,
                        sleepTimerPaused = false,
                    )
                }
            }
            val idx = ctrl.currentMediaItemIndex
            val queue = _uiState.value.queue
            if (idx in queue.indices) {
                val track = queue[idx].withFavoriteStatus()
                val realDur = ctrl.duration.takeIf { it > 0L } ?: track.durationMs.coerceAtLeast(0L)
                // Saat Repeat Mode ONE (atau pengulangan lagu yang sama otomatis), JANGAN kosongkan lirik
                // ataupun ekstraksi ulang aura agar visual tetap mulus tanpa kedip!
                val isSameTrackRepeat = reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
                    _uiState.value.currentTrack?.id == track.id
                if (isSameTrackRepeat) {
                    val buf = ctrl.bufferedPosition.coerceAtLeast(0L)
                    _playbackProgress.value = PlaybackProgressState(
                        positionMs = 0L,
                        bufferedPositionMs = buf,
                        durationMs = realDur,
                    )
                    _uiState.update {
                        it.copy(
                            currentIndex = idx,
                            currentTrack = track,
                            positionMs = 0L,
                            bufferedPositionMs = buf,
                            durationMs = realDur,
                            errorMessage = null,
                        )
                    }
                    if (track.sourceType == AudioSourceType.LOCAL) {
                        viewModelScope.launch { localLibraryRepository.recordPlay(track.id) }
                    }
                    listeningStatsRepository.recordTrackPlay(track)
                    resetListenBrainzSession(track)
                    persistCurrentQueue(positionOverrideMs = 0L)
                    applyDesiredPlaybackParameters(ctrl)
                    return
                }
                _uiState.update {
                    val updatedRecent = (it.recentPlayedIds.filterNot { id -> id == track.id } + track.id)
                        .takeLast(SmartQueueFilter.RECENT_HISTORY_LIMIT)
                    val delta = (idx - it.currentIndex).coerceAtLeast(0)
                    val remainingManual = (it.manualQueueCount - delta).coerceAtLeast(0)
                    it.copy(
                        currentIndex = idx,
                        currentTrack = track,
                        manualQueueCount = remainingManual,
                        recentPlayedIds = updatedRecent,
                        positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                        bufferedPositionMs = ctrl.bufferedPosition.coerceAtLeast(0L),
                        durationMs = realDur,
                        lyrics = emptyList(),
                        lyricsIsPlain = false,
                        lyricsError = null,
                        lyricsOffsetMs = 0L,
                        errorMessage = null,
                    )
                }
                if (track.sourceType == AudioSourceType.LOCAL) {
                    viewModelScope.launch { localLibraryRepository.recordPlay(track.id) }
                }
                listeningStatsRepository.recordTrackPlay(track)
                resetListenBrainzSession(track)
                persistCurrentQueue()
                extractUltraDynamicForTrack(track)
                applyPerSongOrDeviceTuning(track.id)
                applyDesiredPlaybackParameters(ctrl)
                fetchLyricsForCurrentTrack()
                maybeLoadMoreRadioQueue()
                preResolveNextTrack()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopPositionSync()
            val current = _uiState.value.currentTrack
            if (current != null && current.sourceType == AudioSourceType.LOCAL) {
                // File lokal terhapus atau izin URI dicabut -> beri tahu & skip aman bila ada lagu lain
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "File lokal \"${current.title}\" tidak dapat diakses atau telah dihapus.",
                    )
                }
                if (_uiState.value.queue.size > 1) {
                    skipNext()
                }
                return
            }
            // Stream: MupaPlaybackService memulihkan dan menerbitkan kondisinya lewat MupaMediaSessionBridge.streamIssue.
            _uiState.update { it.copy(isPlaying = false, isBuffering = false, errorMessage = null) }
        }
    }

    init {
        MupaMediaSessionBridge.onToggleFavoriteCommand = { toggleFavoriteCurrent() }
        MupaMediaSessionBridge.onToggleShuffleCommand = { toggleShuffle() }
        MupaMediaSessionBridge.onPlayPauseCommand = { togglePlayPause() }
        MupaMediaSessionBridge.onSkipNextCommand = { skipNext() }
        MupaMediaSessionBridge.onSkipPreviousCommand = { skipPrevious() }
        MupaMediaSessionBridge.onCycleRepeatCommand = { cycleRepeatMode() }
        viewModelScope.launch {
            _uiState
                .map { st ->
                    listOf(
                        st.currentTrack?.id,
                        st.currentTrack?.title,
                        st.currentTrack?.artistName,
                        st.currentTrack?.artworkUrl,
                        st.isPlaying,
                        st.currentTrack?.isFavorite == true,
                        st.isShuffleEnabled,
                        st.repeatMode,
                        st.lyrics.size,
                        st.lyricsIsPlain,
                    )
                }
                .distinctUntilChanged()
                .collect {
                    val st = _uiState.value
                    val posNow = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _playbackProgress.value.positionMs
                    val durNow = mediaController?.duration?.takeIf { it > 0L } ?: st.durationMs
                    val (curLyric, nextLyric) = resolveWidgetLyricCue(st, posNow)
                    MupaMediaSessionBridge.updateState(
                        isFavorite = st.currentTrack?.isFavorite == true,
                        isShuffle = st.isShuffleEnabled,
                    )
                    MupaWidgetUpdater.updatePlaybackState(
                        context = appContext,
                        title = st.currentTrack?.title,
                        artist = st.currentTrack?.artistName,
                        artworkUrl = st.currentTrack?.artworkUrl,
                        isPlaying = st.isPlaying,
                        isFavorite = st.currentTrack?.isFavorite == true,
                        isRepeatActive = st.repeatMode != RepeatMode.OFF,
                        positionMs = posNow,
                        durationMs = durNow,
                        currentLyric = curLyric,
                        nextLyric = nextLyric,
                    )
                }
        }
        viewModelScope.launch {
            combine(
                offlineDownloadRepository.offlineTrackIds,
                offlineDownloadRepository.activeProgress,
                offlineDownloadRepository.localImportTrackKeys,
                _uiState.map { it.currentTrack }.distinctUntilChanged(),
            ) { downloadedIds, progMap, localKeys, curTrack ->
                val curId = curTrack?.id
                val isDl = curId != null && curId in downloadedIds
                val inLocal = curTrack != null &&
                    curTrack.sourceType == AudioSourceType.STREAMING &&
                    OfflineDownloadRepository.buildDuplicateKeys(curTrack).any { it in localKeys }
                listOf(isDl, inLocal, curId?.let { progMap[it] })
            }.collect { tuple ->
                val isDl = tuple[0] as Boolean
                val inLocal = tuple[1] as Boolean
                val prog = tuple[2] as Float?
                _uiState.update {
                    it.copy(
                        isCurrentTrackDownloaded = isDl,
                        isCurrentTrackInLocalImports = inLocal,
                        currentTrackDownloadProgress = prog,
                    )
                }
            }
        }
        viewModelScope.launch {
            _uiState.map { it.currentTrack }.distinctUntilChanged { a, b -> a?.id == b?.id }.collect { track ->
                activeSponsorTrackId = track?.id
                activeSponsorSegments = emptyList()
                skippedSponsorUuids.clear()
                _uiState.update {
                    it.copy(
                        animatedArtworkSquareUrl = null,
                        animatedArtworkTallUrl = null,
                        sponsorSkipBanner = null,
                    )
                }
                if (track == null) return@collect

                // v5.2.1 Active-Track-First Gate: tahan SponsorBlock & Animated Artwork sampai audio lagu aktif
                // benar-benar berbunyi & aman di buffer agar 0 byte bandwidth tercuri saat mulai memutar!
                if (track.sourceType == AudioSourceType.STREAMING && com.xeno.mupa.data.playback.SponsorBlockConfig.isEnabled) {
                    launch(Dispatchers.IO) {
                        if (!awaitActiveTrackReady(track.id, minBufferedMs = 3_000L, maxWaitMs = 7_000L)) return@launch
                        val videoId = when {
                            InnerTubeProvider.isLikelyYouTubeVideoId(track.id) -> track.id
                            else -> com.xeno.mupa.streaming.api.VerifiedStreamIdStore.get(track.id)
                        }
                        if (!videoId.isNullOrBlank()) {
                            val segs = sponsorBlockRepository.fetchSegments(videoId)
                            if (activeSponsorTrackId == track.id) {
                                activeSponsorSegments = segs
                            }
                        }
                    }
                }

                // v5.2.1: Tunggu buffer audio stabil + jeda 700ms sebelum memuat HLS Apple Music Animated Artwork
                if (com.xeno.mupa.data.artwork.AnimatedArtworkConfig.isEnabled) {
                    launch(Dispatchers.IO) {
                        if (!awaitActiveTrackReady(track.id, minBufferedMs = 5_000L, maxWaitMs = 9_000L)) return@launch
                        delay(700L)
                        if (_uiState.value.currentTrack?.id != track.id || _uiState.value.isBuffering) return@launch
                        val urls = animatedArtworkRepository.resolveAnimatedArtwork(
                            title = track.title,
                            artistName = track.artistName,
                            albumTitle = track.albumTitle,
                        )
                        if (urls != null && _uiState.value.currentTrack?.id == track.id) {
                            _uiState.update {
                                it.copy(
                                    animatedArtworkSquareUrl = urls.squareHlsUrl,
                                    animatedArtworkTallUrl = urls.tallHlsUrl,
                                )
                            }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            favoritesRepository.favorites.collect {
                _uiState.update { state ->
                    val cur = state.currentTrack
                    val updatedCur = cur?.copy(isFavorite = favoritesRepository.isTrackFavorited(cur))
                    val updatedQueue = state.queue.map { t ->
                        val fav = favoritesRepository.isTrackFavorited(t)
                        if (t.isFavorite == fav) t else t.copy(isFavorite = fav)
                    }
                    state.copy(currentTrack = updatedCur, queue = updatedQueue)
                }
            }
        }
        viewModelScope.launch {
            preferencesRepository.userPreferences
                .map { it.superCrossfadeEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    MupaCrossfadeConfig.setSuperCrossfadeEnabled(enabled)
                    _uiState.update { it.copy(superCrossfadeEnabled = enabled) }
                    if (enabled && _uiState.value.queue.size > 1) {
                        analyzeQueueBpm(autoReorder = true)
                    }
                }
        }
        // v7.3.3 Per-Device Audio Lab Memory (profil terpisah per TWS Bluetooth / USB DAC / Kabel 3.5mm / Speaker HP)
        val initDevice = detectActiveAudioDevice()
        loadAndApplyDeviceAudioProfile(initDevice)
        runCatching {
            val am = appContext.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
            val cb = object : android.media.AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    scheduleAudioDeviceRouteCheck()
                }
                override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    scheduleAudioDeviceRouteCheck()
                }
            }
            audioDeviceCallback = cb
            am?.registerAudioDeviceCallback(cb, android.os.Handler(android.os.Looper.getMainLooper()))
        }
        viewModelScope.launch {
            MupaCrossfadeConfig.bpmVersion.collect {
                val snap = MupaCrossfadeConfig.snapshotTrackBpms()
                _uiState.update { it.copy(trackBpms = snap) }
            }
        }
        runCatching {
            val audioPrefs = appContext.getSharedPreferences("mupa_audio_prefs", android.content.Context.MODE_PRIVATE)
            MupaCrossfadeConfig.setClubDjMode(audioPrefs.getBoolean("super_crossfade_club_dj", false))
        }
        viewModelScope.launch {
            MupaCrossfadeConfig.telemetry.collect { tel ->
                _uiState.update {
                    it.copy(
                        superCrossfadeStatusLabel = tel.compatibilityLabel,
                        isSuperCrossfadeTransitioning = tel.isTransitioning,
                    )
                }
            }
        }
        // Single Recovery Owner: ViewModel only mirrors the recovery status published by MupaPlaybackService.
        // Never calls invalidateCachedStream or seekTo/prepare/play (exclusively owned by MupaPlaybackService).
        viewModelScope.launch {
            MupaMediaSessionBridge.streamIssue.collect { issue ->
                _uiState.update { it.copy(streamIssue = issue) }
            }
        }
        connectToPlaybackService()
        restorePersistedQueue()
        // v2.8 Smooth Resume: begitu app dibuka kembali dari background (0 activities), langsung sinkronkan
        // posisi seekbar secara instan & bangunkan ticker 250ms tanpa menunggu tidur 2.5 detik!
        viewModelScope.launch {
            com.xeno.mupa.performance.MupaAppLifecycle.isForeground.collect { fg ->
                if (fg) {
                    com.xeno.mupa.performance.MupaLiveIslandLyricsManager.cancel(appContext)
                    val ctrl = mediaController
                    if (ctrl != null && ctrl.mediaItemCount > 0) {
                        val pos = ctrl.currentPosition.coerceAtLeast(0L)
                        val buf = ctrl.bufferedPosition.coerceAtLeast(0L)
                        val dur = ctrl.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
                        _playbackProgress.value = PlaybackProgressState(
                            positionMs = pos,
                            bufferedPositionMs = buf,
                            durationMs = dur,
                        )
                        _uiState.update { state ->
                            state.copy(
                                isPlaying = ctrl.isPlaying,
                                positionMs = pos,
                                bufferedPositionMs = buf,
                                durationMs = dur,
                            )
                        }
                        if (ctrl.isPlaying) {
                            positionSyncJob?.cancel()
                            positionSyncJob = null
                            startPositionSync()
                        }
                    }
                } else {
                    // v7.3.2: Simpan detik terakhir seketika saat keluar ke background/Recent Apps (tanpa delay 350ms!)
                    val ctrl = mediaController
                    val snapPos = if (ctrl != null && ctrl.mediaItemCount > 0) {
                        ctrl.currentPosition.coerceAtLeast(0L)
                    } else {
                        maxOf(_playbackProgress.value.positionMs, _uiState.value.positionMs).coerceAtLeast(0L)
                    }
                    if (_uiState.value.queue.isNotEmpty() && snapPos > 0L) {
                        persistCurrentQueue(positionOverrideMs = snapPos)
                    }
                    // Saat berpindah ke background saat memutar: bangunkan loop agar Live Island Lyrics langsung muncul!
                    if (ctrl != null && ctrl.isPlaying && com.xeno.mupa.performance.MupaLiveIslandLyricsManager.isEnabled(appContext)) {
                        positionSyncJob?.cancel()
                        positionSyncJob = null
                        startPositionSync()
                    }
                }
            }
        }
    }

    /** Dibaca ringan oleh ticker lirik tanpa me-recompose layar utama (tetap akurat saat paused!). */
    fun currentPlaybackPositionMs(): Long {
        val ctrl = mediaController
        val currentTrackId = _uiState.value.currentTrack?.id
        return if (ctrl != null && ctrl.mediaItemCount > 0 &&
            (currentTrackId == null || ctrl.currentMediaItem?.mediaId == currentTrackId)
        ) {
            ctrl.currentPosition.coerceAtLeast(0L)
        } else {
            _playbackProgress.value.positionMs.takeIf { it > 0L } ?: _uiState.value.positionMs
        }
    }

    private fun connectToPlaybackService() {
        val token = SessionToken(appContext, ComponentName(appContext, MupaPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (isCleared) {
                    MediaController.releaseFuture(future)
                    return@addListener
                }
                runCatching { future.get() }
                    .onSuccess { controller ->
                        if (isCleared) {
                            controller.release()
                            return@onSuccess
                        }
                        mediaController = controller
                        controller.addListener(playerListener)
                        applyDesiredPlaybackParameters(controller)
                        syncFromController(controller)
                        while (pendingCommands.isNotEmpty()) {
                            pendingCommands.removeFirst().invoke(controller)
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                errorMessage = "Gagal terhubung ke layanan pemutar: ${err.message}",
                            )
                        }
                    }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun syncFromController(controller: MediaController) {
        val desiredRepeat = _uiState.value.repeatMode.toPlayerRepeatMode()
        if (controller.repeatMode != desiredRepeat) {
            controller.repeatMode = desiredRepeat
        }
        if (controller.shuffleModeEnabled) {
            controller.shuffleModeEnabled = false
        }
        // v7.3.2 Fix Resume: saat service baru hidup (mediaItemCount == 0), JANGAN timpa posisi
        // terakhir hasil restorePersistedQueue() dengan 0L!
        if (controller.mediaItemCount == 0) {
            _uiState.update { state ->
                state.copy(isPlaying = false, isBuffering = false)
            }
            return
        }
        adoptControllerQueue(controller)
        val playing = controller.isPlaying
        val buffering = controller.playbackState == Player.STATE_BUFFERING
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val buf = controller.bufferedPosition.coerceAtLeast(0L)
        val dur = controller.duration.takeIf { it > 0L }
        _playbackProgress.value = PlaybackProgressState(
            positionMs = pos,
            bufferedPositionMs = buf,
            durationMs = dur ?: _uiState.value.durationMs,
        )
        _uiState.update { state ->
            state.copy(
                isPlaying = playing,
                isBuffering = buffering,
                positionMs = pos,
                bufferedPositionMs = buf,
                durationMs = dur ?: state.durationMs,
            )
        }
        if (playing) startPositionSync()
    }

    private fun restorePersistedQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            val restored = queueStore.load()
            if (restored == null || restored.items.isEmpty()) {
                // Belum pernah memutar dari aplikasi, tetapi mungkin sedang memutar dari mobil.
                viewModelScope.launch { withController { ctrl -> adoptControllerQueue(ctrl, nothingToRestore = true) } }
                return@launch
            }
            if (restored.items.isNotEmpty()) {
                val restoredTracks = restored.items.map { item ->
                    val base = Track(
                        id = item.id,
                        title = item.title,
                        artistName = item.artistName,
                        albumTitle = item.albumTitle,
                        durationMs = item.durationMs,
                        artworkUrl = item.artworkUrl,
                        sourceType = runCatching { AudioSourceType.valueOf(item.sourceType) }
                            .getOrDefault(AudioSourceType.STREAMING),
                        isFavorite = false,
                    )
                    base.copy(isFavorite = favoritesRepository.isTrackFavorited(base))
                }.filter { track ->
                    // Pastikan URI lokal yang dipulihkan masih terbaca
                    track.sourceType != AudioSourceType.LOCAL ||
                        !track.id.startsWith("content://") ||
                        localLibraryRepository.isUriReadable(Uri.parse(track.id))
                }
                if (restoredTracks.isEmpty()) return@launch
                val safeIndex = restored.currentIndex.coerceIn(0, restoredTracks.lastIndex)
                val current = restoredTracks[safeIndex]
                val restoredSource = restored.source.toDomain()
                val restoredOrder = if (restored.originalOrderIds.isNotEmpty()) {
                    val byId = restoredTracks.associateBy { it.id }
                    restored.originalOrderIds.mapNotNull { byId[it] }.ifEmpty { restoredTracks }
                } else {
                    restoredTracks
                }
                val restoredRepeatMode = runCatching { RepeatMode.valueOf(restored.repeatMode) }
                    .getOrDefault(RepeatMode.OFF)
                val restoredPos = restored.positionMs.coerceIn(0L, current.durationMs.coerceAtLeast(1L))
                val restoredDur = current.durationMs.coerceAtLeast(0L)
                var appliedRestore = false
                _uiState.update { state ->
                    if (state.queue.isNotEmpty()) return@update state
                    appliedRestore = true
                    state.copy(
                        queue = restoredTracks,
                        currentIndex = safeIndex,
                        currentTrack = current,
                        queueSource = restoredSource,
                        continuationToken = restored.continuationToken,
                        radioPlaylistId = restored.radioPlaylistId,
                        isShuffleEnabled = restored.isShuffleEnabled,
                        shuffleSeed = restored.shuffleSeed,
                        repeatMode = restoredRepeatMode,
                        originalQueueOrder = restoredOrder,
                        recentPlayedIds = restored.recentTrackIds,
                        positionMs = restoredPos,
                        durationMs = restoredDur,
                    )
                }
                if (appliedRestore) {
                    lastSavedPositionMs = restoredPos
                    _playbackProgress.value = PlaybackProgressState(
                        positionMs = restoredPos,
                        bufferedPositionMs = restoredPos,
                        durationMs = restoredDur,
                    )
                    viewModelScope.launch {
                        withController { ctrl ->
                            ctrl.repeatMode = _uiState.value.repeatMode.toPlayerRepeatMode()
                            ctrl.shuffleModeEnabled = false
                            adoptControllerQueue(ctrl)
                        }
                    }
                    // Ekstrak & pra-panas Ultra Dynamic segera untuk lagu yang dipulihkan + antrean berikutnya
                    extractUltraDynamicForTrack(current)
                }
            }
        }
    }

    internal fun withController(action: (MediaController) -> Unit) {
        val ctrl = mediaController
        if (ctrl != null) {
            action(ctrl)
        } else {
            if (pendingCommands.size >= 16) pendingCommands.removeFirst()
            pendingCommands.addLast(action)
        }
    }

    internal fun applyDesiredPlaybackParameters(ctrl: MediaController) {
        val st = _uiState.value
        val desiredRepeat = st.repeatMode.toPlayerRepeatMode()
        if (ctrl.repeatMode != desiredRepeat) {
            ctrl.repeatMode = desiredRepeat
        }
        if (ctrl.shuffleModeEnabled) {
            ctrl.shuffleModeEnabled = false
        }
        val speed = st.playbackSpeed.coerceIn(0.50f, 2.0f)
        val pitch = st.playbackPitch.coerceIn(0.75f, 1.25f)
        MupaCrossfadeConfig.setUserPlaybackParameters(speed, pitch)
        if (!MupaMediaSessionBridge.dispatchPlaybackParameters(speed, pitch)) {
            val desired = androidx.media3.common.PlaybackParameters(speed, pitch)
            if (ctrl.playbackParameters != desired) {
                ctrl.playbackParameters = desired
            }
        }
    }

    internal fun toMediaItems(tracks: List<Track>): List<MediaItem> =
        tracks.map { track ->
            MupaPlaybackService.buildMediaItem(
                trackId = track.id,
                title = track.title,
                artist = track.artistName,
                albumTitle = track.albumTitle,
                artworkUrl = track.artworkUrl,
                localContentUri = if (track.sourceType == AudioSourceType.LOCAL && track.id.startsWith("content://")) {
                    track.id
                } else {
                    null
                },
                durationMs = track.durationMs,
            )
        }

    @Volatile
    private var lastSavedPositionMs: Long = 0L
    private var persistQueueJob: Job? = null

    internal fun persistCurrentQueue(positionOverrideMs: Long? = null) {
        val snapshot = _uiState.value
        if (snapshot.queue.isEmpty()) return
        val livePos = (positionOverrideMs ?: maxOf(
            _playbackProgress.value.positionMs,
            snapshot.positionMs,
            runCatching { mediaController?.currentPosition ?: 0L }.getOrDefault(0L),
        )).coerceAtLeast(0L)
        lastSavedPositionMs = livePos
        persistQueueJob?.cancel()
        persistQueueJob = viewModelScope.launch(Dispatchers.IO) {
            if (positionOverrideMs == null) {
                kotlinx.coroutines.delay(350L)
            }
            queueStore.save(
                tracks = snapshot.queue,
                currentIndex = snapshot.currentIndex,
                positionMs = livePos,
                source = snapshot.queueSource,
                continuationToken = snapshot.continuationToken,
                radioPlaylistId = snapshot.radioPlaylistId,
                isShuffleEnabled = snapshot.isShuffleEnabled,
                shuffleSeed = snapshot.shuffleSeed,
                repeatMode = snapshot.repeatMode.name,
                originalOrderIds = snapshot.originalQueueOrder.map { it.id },
                recentTrackIds = snapshot.recentPlayedIds,
            )
        }
    }

    /**
     * Memutar hasil pencarian tunggal (perbaikan bug "blue" Fase 2T):
     * - Mode Streaming: antrean = [lagu itu] + RADIO dari lagu itu (BUKAN sisa hasil pencarian).
     * - Mode Lokal: memutar daftar lokal sesuai urutan.
     */
    fun playFromSearch(track: Track) {
        if (track.sourceType == AudioSourceType.LOCAL) {
            playQueue(listOf(track), 0, QueueSource.Local("Hasil Pencarian Lokal"))
            return
        }
        val radioSource = QueueSource.Radio(
            seedTrackId = track.id,
            seedTitle = track.title,
            seedArtist = track.artistName,
        )
        playQueue(listOf(track), 0, radioSource)
        loadRadioForSeed(track, radioSource, continuation = null, playlistId = null)
    }

    fun playArtistRadio(artistId: String, artistName: String, initialTracks: List<Track> = emptyList()) {
        val source = QueueSource.Artist(artistId = artistId, artistName = artistName)
        if (initialTracks.isNotEmpty()) {
            val cleaned = SmartQueueFilter.filterAndOrderRadioCandidates(
                seed = initialTracks.first(),
                candidates = initialTracks.drop(1),
                existingQueue = listOf(initialTracks.first()),
                recentTrackIds = _uiState.value.recentPlayedIds.toSet(),
                skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
            )
            playQueue(listOf(initialTracks.first()) + cleaned, 0, source)
            maybeLoadMoreRadioQueue()
        } else {
            radioLoadJob?.cancel()
            radioLoadJob = viewModelScope.launch {
                _uiState.update { it.copy(isLoadingMoreQueue = true) }
                radioProvider.getArtistRadio(artistId, artistName).onSuccess { page ->
                    val filtered = SmartQueueFilter.filterAndOrderRadioCandidates(
                        seed = page.tracks.firstOrNull(),
                        candidates = page.tracks.drop(1),
                        recentTrackIds = _uiState.value.recentPlayedIds.toSet(),
                        skippedTrackIds = quickSkippedTrackIds.toSet() + listeningStatsRepository.stats.value.tasteProfile.skippedTrackIds,
                        trackBpms = MupaCrossfadeConfig.snapshotTrackBpms(),
                    )
                    val full = listOfNotNull(page.tracks.firstOrNull()) + filtered
                    if (full.isNotEmpty()) {
                        playQueue(full, 0, source)
                        _uiState.update {
                            it.copy(
                                continuationToken = page.continuationToken,
                                radioPlaylistId = page.playlistId,
                                isLoadingMoreQueue = false,
                            )
                        }
                        persistCurrentQueue()
                    } else {
                        _uiState.update { it.copy(isLoadingMoreQueue = false) }
                    }
                }.onFailure {
                    _uiState.update { it.copy(isLoadingMoreQueue = false) }
                }
            }
        }
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        source: QueueSource? = null,
        startShuffled: Boolean = false,
        originalOrderOverride: List<Track>? = null,
        shuffleSeedOverride: Long? = null,
    ) {
        if (tracks.isEmpty()) return
        val requestedSafeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val requestedTrack = tracks[requestedSafeIndex]
        val downloadedIds = offlineDownloadRepository.offlineTrackIds.value
        val isCurrentlyOffline = !networkConnectivityMonitor.checkCurrentlyOnline()

        // v5.7.0 Offline Playability Guard: saat offline, pastikan antrean hanya berisi lagu lokal / unduhan
        val effectiveTracks: List<Track>
        val safeIndex: Int
        if (isCurrentlyOffline) {
            val playableOnly = OfflineSmartQueueEngine.filterPlayableOffline(tracks, downloadedIds)
            if (playableOnly.isEmpty()) {
                _uiState.update {
                    it.copy(errorMessage = "Lagu \"${requestedTrack.title}\" belum diunduh untuk mode offline.")
                }
                return
            }
            if (!OfflineSmartQueueEngine.isPlayableOffline(requestedTrack, downloadedIds) && startIndex > 0) {
                _uiState.update {
                    it.copy(errorMessage = "Lagu \"${requestedTrack.title}\" belum diunduh untuk mode offline.")
                }
                return
            }
            effectiveTracks = playableOnly
            safeIndex = playableOnly.indexOfFirst { it.id == requestedTrack.id }.coerceAtLeast(0)
        } else {
            effectiveTracks = tracks
            safeIndex = requestedSafeIndex
        }
        val hydratedTracks = effectiveTracks.withFavoriteStatuses()
        val track = hydratedTracks[safeIndex]
        com.xeno.mupa.streaming.api.MupaStreamingDiagnostics.emitNetBench("TAP_PLAY", "trackId=${track.id}")
        val resolvedSource = source ?: if (track.sourceType == AudioSourceType.LOCAL || isCurrentlyOffline) {
            QueueSource.Local()
        } else {
            QueueSource.MixMupa()
        }

        if (track.sourceType == AudioSourceType.LOCAL && track.id.startsWith("content://")) {
            if (!localLibraryRepository.isUriReadable(Uri.parse(track.id))) {
                _uiState.update {
                    it.copy(errorMessage = "File lokal \"${track.title}\" sudah dipindah atau izinnya dicabut.")
                }
                return
            }
            viewModelScope.launch { localLibraryRepository.recordPlay(track.id) }
        }

        val hydratedOriginalOrder = originalOrderOverride?.let { orig ->
            if (isCurrentlyOffline) {
                OfflineSmartQueueEngine.filterPlayableOffline(orig, downloadedIds).ifEmpty { effectiveTracks }
            } else {
                orig
            }
        }?.withFavoriteStatuses() ?: hydratedTracks

        val finalQueue: List<Track>
        val finalIndex: Int
        val finalShuffleEnabled: Boolean
        val finalShuffleSeed: Long
        val finalOriginalOrder: List<Track>
        if (startShuffled) {
            finalQueue = hydratedTracks
            finalIndex = safeIndex
            finalShuffleEnabled = true
            finalShuffleSeed = shuffleSeedOverride ?: System.nanoTime()
            finalOriginalOrder = hydratedOriginalOrder
        } else if (hydratedTracks.size > 1 && _uiState.value.isShuffleEnabled) {
            // Hormati mode Acak yang sedang aktif: jaga lagu yang diketuk di index 0 dan acak sisanya
            val seed = shuffleSeedOverride ?: System.nanoTime()
            val rest = hydratedTracks.filterIndexed { i, _ -> i != safeIndex }
            val shuffledRest = if (rest.size >= 2) {
                SmartShuffleEngine.shuffleUpcoming(
                    queue = listOf(track) + rest,
                    currentIndex = 0,
                    seed = seed,
                ).drop(1)
            } else {
                rest
            }
            finalQueue = listOf(track) + shuffledRest
            finalIndex = 0
            finalShuffleEnabled = true
            finalShuffleSeed = seed
            finalOriginalOrder = hydratedOriginalOrder
        } else {
            finalQueue = hydratedTracks
            finalIndex = safeIndex
            finalShuffleEnabled = false
            finalShuffleSeed = 0L
            finalOriginalOrder = hydratedOriginalOrder
        }

        radioLoadJob?.cancel()
        val prevActive = _uiState.value.currentTrack
        if (prevActive != null && prevActive.id != track.id && backwardHistory.lastOrNull()?.id != prevActive.id) {
            backwardHistory.addLast(prevActive)
            while (backwardHistory.size > 25) backwardHistory.removeFirst()
        }
        val updatedRecent = (_uiState.value.recentPlayedIds.filterNot { it == track.id } + track.id)
            .takeLast(SmartQueueFilter.RECENT_HISTORY_LIMIT)

        val newDur = track.durationMs.coerceAtLeast(0L)
        _playbackProgress.value = PlaybackProgressState(positionMs = 0L, bufferedPositionMs = 0L, durationMs = newDur)
        _uiState.update {
            it.copy(
                queue = finalQueue,
                currentIndex = finalIndex,
                currentTrack = track,
                queueSource = resolvedSource,
                continuationToken = null,
                radioPlaylistId = null,
                isLoadingMoreQueue = false,
                manualQueueCount = 0,
                smartPickIds = emptySet(),
                isSmartPickerEnabled = false,
                isSmartPickerLoading = false,
                isShuffleEnabled = finalShuffleEnabled,
                shuffleSeed = finalShuffleSeed,
                originalQueueOrder = finalOriginalOrder,
                recentPlayedIds = updatedRecent,
                positionMs = 0L,
                bufferedPositionMs = 0L,
                durationMs = newDur,
                isPlaying = false,
                isBuffering = track.sourceType == AudioSourceType.STREAMING && track.id !in downloadedIds,
                lyrics = emptyList(),
                lyricsIsPlain = false,
                lyricsError = null,
                lyricsOffsetMs = 0L,
                errorMessage = null,
            )
        }
        persistCurrentQueue()

        val mediaItems = toMediaItems(finalQueue)
        transportFadeJob?.cancel()
        withController { ctrl ->
            ctrl.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
            ctrl.shuffleModeEnabled = false
            ctrl.repeatMode = _uiState.value.repeatMode.toPlayerRepeatMode()
            applyDesiredPlaybackParameters(ctrl)
            ctrl.setMediaItems(mediaItems, finalIndex, 0L)
            ctrl.prepare()
            ctrl.play()
        }
        // Pre-fetch lirik & ekstraksi palet Ultra Dynamic di latar belakang
        extractUltraDynamicForTrack(track)
        fetchLyricsForCurrentTrack()
        preResolveNextTrack()
        if (_uiState.value.superCrossfadeEnabled) {
            analyzeQueueBpm(autoReorder = finalQueue.size > 2)
        }
        if ((resolvedSource.isInfinite || resolvedSource is QueueSource.Local) && finalQueue.size - 1 - finalIndex <= 3 && resolvedSource !is QueueSource.Radio) {
            maybeLoadMoreRadioQueue()
        }
    }

    /**
     * Gerbang Active-Track-First: menahan seluruh tugas latar belakang (prefetch stream, pre-warm 192KB disk,
     * pre-decode cover, radio, & BPM MediaCodec) sampai lagu aktif benar-benar mulai berbunyi dan punya
     * buffer aman — sehingga 100% bandwidth jaringan difokuskan ke lagu yang baru ditekan pengguna!
     */
    internal suspend fun awaitActiveTrackReady(
        expectedTrackId: String?,
        minBufferedMs: Long = 3_000L,
        maxWaitMs: Long = 6_000L,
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

    /**
     * Pra-resolusi cerdas lagu berikutnya (Active-Track-First & berurutan agar 0 rebutan bandwidth):
     * - Menunggu lagu aktif bunyi + buffer >= 3.5 detik lebih dulu.
     * - Resolve URL lagu berikutnya 1-per-1 (hemat kuota & anti-throttle YouTube).
     * - Setelah buffer lagu aktif >= 9 detik, hangatkan 192 KB awal lagu berikutnya langsung ke SimpleCache disk!
     */
    /**
     * V8.2: Audio stream pre-resolution & disk head prewarming are exclusively owned by
     * `MupaPlaybackService`'s `MupaStreamPreloader`.
     * ViewModel only performs lightweight foreground-only artwork (capped: 0 Data Saver,
     * max 2 cellular, max 6 Wi-Fi) & lyrics prefetch after the active track is ready.
     */
    internal fun preResolveNextTrack() {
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
                    runCatching {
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

    private suspend fun buildOfflinePlayablePool(): List<Track> {
        val local = runSuspendCatching { localLibraryRepository.localTracksFlow.firstOrNull().orEmpty() }.getOrDefault(emptyList())
        val downloaded = offlineDownloadRepository.offlineTracks.value
        if (local.isEmpty()) return downloaded
        if (downloaded.isEmpty()) return local
        val merged = LinkedHashMap<String, Track>(local.size + downloaded.size)
        downloaded.forEach { merged[it.id] = it }
        local.forEach { merged.putIfAbsent(it.id, it) }
        return merged.values.toList()
    }

    private fun isOfflinePlaybackContext(seed: Track): Boolean {
        if (!networkConnectivityMonitor.checkCurrentlyOnline()) return true
        if (seed.sourceType == AudioSourceType.LOCAL) return true
        return _uiState.value.queueSource is QueueSource.Local
    }

    /**
     * Memulai Radio Se-DNA dari sheet DNA Lagu tanpa me-reset lagu yang sedang diputar!
     * Lagu aktif tetap berlanjut dari posisi saat ini, sementara antrean berikutnya diisi lagu se-DNA.
     */
    fun startSimilarRadioFromCurrent(seedTrack: Track) {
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

    /** Muat lanjutan radio otomatis saat sisa antrean <= 3 (Online Radio + Offline Endless Smart Queue v5.7.0). */
    fun maybeLoadMoreRadioQueue() {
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

    private fun loadRadioForSeed(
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

    /** Tombol Putar di Beranda: lanjut dari posisi terakhir, antrean dan liriknya tidak dimuat ulang. */
    fun resumePlayback() {
        val issue = _uiState.value.streamIssue
        val isFadingOut = _uiState.value.transportIntent == false
        val alreadyWanted = !issue.isFailed && !isFadingOut &&
            mediaController?.continueWantedPlayback(issue.isPending) == true
        if (!alreadyWanted) togglePlayPause()
    }

    fun togglePlayPause() {
        val state = _uiState.value
        val current = state.currentTrack ?: return
        // Setelah gagal, playWhenReady masih true: tanpa ini ketukan pertama malah menjeda.
        if (state.streamIssue.isFailed && MupaMediaSessionBridge.dispatchRetryPlayback()) return
        withController { ctrl ->
            if (ctrl.mediaItemCount == 0 && state.queue.isNotEmpty()) {
                _uiState.update {
                    it.copy(isBuffering = current.sourceType == AudioSourceType.STREAMING, errorMessage = null)
                }
                applyDesiredPlaybackParameters(ctrl)
                ctrl.setMediaItems(toMediaItems(state.queue), state.currentIndex, maxOf(state.positionMs, _playbackProgress.value.positionMs).coerceAtLeast(0L))
                ctrl.prepare()
                ctrl.play()
            } else if (ctrl.playWhenReady && state.transportIntent != false) {
                _uiState.update { it.copy(transportIntent = false) }
                transportFadeJob?.cancel()
                if (!ctrl.isPlaying) {
                    // Sedang buffering (playWhenReady=true, isPlaying=false) -> langsung jeda seketika!
                    ctrl.pause()
                    ctrl.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
                    persistCurrentQueue(positionOverrideMs = ctrl.currentPosition.coerceAtLeast(0L))
                } else {
                    // v3.8.0 Transport Fade-Out halus (~150ms) sebelum pause agar tidak memutus audio mendadak
                    transportFadeJob = viewModelScope.launch {
                        val steps = 6
                        val startGain = MupaCrossfadeConfig.getSleepTimerMasterGain()
                        for (s in 1..steps) {
                            val frac = ((steps - s).toFloat() / steps.toFloat()).coerceIn(0f, 1f)
                            ctrl.volume = (frac * startGain).coerceIn(0f, 1f)
                            delay(25L)
                        }
                        ctrl.pause()
                        ctrl.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
                        persistCurrentQueue(positionOverrideMs = ctrl.currentPosition.coerceAtLeast(0L))
                    }
                }
            } else {
                // playWhenReady masih true berarti jeda baru memudar: batalkan, lagunya tidak sempat berhenti.
                _uiState.update { it.copy(transportIntent = if (ctrl.playWhenReady) null else true) }
                if (ctrl.playbackState == Player.STATE_IDLE || ctrl.playbackState == Player.STATE_ENDED) {
                    _uiState.update { it.copy(isBuffering = current.sourceType == AudioSourceType.STREAMING, errorMessage = null) }
                    ctrl.prepare()
                }
                // v3.8.0 Transport Fade-In halus (~150ms) saat mulai memutar
                transportFadeJob?.cancel()
                val targetGain = MupaCrossfadeConfig.getSleepTimerMasterGain()
                ctrl.volume = (0.08f * targetGain).coerceIn(0f, 1f)
                ctrl.play()
                transportFadeJob = viewModelScope.launch {
                    val steps = 6
                    for (s in 1..steps) {
                        val frac = (s.toFloat() / steps.toFloat()).coerceIn(0.08f, 1f)
                        ctrl.volume = (frac * MupaCrossfadeConfig.getSleepTimerMasterGain()).coerceIn(0f, 1f)
                        delay(25L)
                    }
                    ctrl.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
                }
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = _uiState.value.durationMs.coerceAtLeast(1L)
        val clamped = positionMs.coerceIn(0L, dur)
        com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
        _playbackProgress.value = _playbackProgress.value.copy(positionMs = clamped, durationMs = dur)
        _uiState.update { it.copy(positionMs = clamped) }
        persistCurrentQueue(positionOverrideMs = clamped)
        withController { it.seekTo(clamped) }
    }

    fun toggleDownloadCurrentTrack() {
        val current = _uiState.value.currentTrack ?: return
        if (current.sourceType == AudioSourceType.LOCAL) return
        if (offlineDownloadRepository.isDownloaded(current.id)) {
            offlineDownloadRepository.deleteDownload(current.id)
        } else {
            offlineDownloadRepository.downloadTrack(current)
        }
    }

    /**
     * Spotify-style Dual-Layer Queue:
     * - playNext: sisipkan di posisi paling atas zona "Antrean Berikutnya" (currentIndex + 1).
     * - addToQueue: sisipkan di ujung zona "Antrean Berikutnya" (currentIndex + 1 + manualQueueCount),
     *   SEBELUM sisa playlist/radio, sehingga lagu yang kamu antrekan pasti diputar duluan!
     */
    fun playNext(track: Track) {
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

    fun addToQueue(track: Track) {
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

    /** Hapus hanya zona prioritas "Antrean Berikutnya" tanpa menghapus sisa playlist/radio. */
    fun clearManualQueue() {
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

    /**
     * Spotify-style Smart Shuffle / Pilihan Pintar (100% Gratis):
     * - Aktif: mengambil kandidat lagu terkait nyata dari grafik rekomendasi YouTube Music & katalog
     *   berdasarkan lagu aktif, lalu menyisipkan 1 Pilihan Pintar setiap 2 lagu di zona konteks
     *   (tanpa mengganggu zona prioritas Antrean Berikutnya).
     * - Nonaktif: mencabut bersih seluruh lagu Pilihan Pintar yang belum diputar.
     */
    fun toggleSmartPicker() {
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

    fun skipNext() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        // Mupa v3.5.0: Skip cepat (< 15 dtk) memberi penalti sementara agar tidak direkomendasikan ulang di sesi ini
        val livePosMs = mediaController?.currentPosition?.coerceAtLeast(0L) ?: state.positionMs
        val currentTrack = state.currentTrack
        if (currentTrack != null && livePosMs in 1_000L..14_999L) {
            quickSkippedTrackIds.add(currentTrack.id)
            while (quickSkippedTrackIds.size > 40) {
                val oldest = quickSkippedTrackIds.firstOrNull() ?: break
                quickSkippedTrackIds.remove(oldest)
            }
            listeningStatsRepository.recordQuickSkip(currentTrack)
        }
        val nextIdx = state.currentIndex + 1
        if (nextIdx in state.queue.indices) {
            selectQueueIndex(nextIdx, autoPlay = true)
        } else if (state.repeatMode == RepeatMode.ALL && state.queue.size > 1) {
            selectQueueIndex(0, autoPlay = true)
        } else if (state.repeatMode == RepeatMode.ALL || state.repeatMode == RepeatMode.ONE) {
            // Di ujung antrean dengan Repeat ALL (1 lagu) atau Repeat ONE -> mulai ulang lagu aktif dari 0:00
            seekTo(0L)
            withController { ctrl ->
                ctrl.repeatMode = state.repeatMode.toPlayerRepeatMode()
                if (ctrl.mediaItemCount == 0 && state.queue.isNotEmpty()) {
                    ctrl.setMediaItems(toMediaItems(state.queue), state.currentIndex, 0L)
                    ctrl.prepare()
                } else if (ctrl.playbackState == Player.STATE_IDLE || ctrl.playbackState == Player.STATE_ENDED) {
                    ctrl.prepare()
                }
                ctrl.play()
            }
        }
    }

    fun skipPrevious(allowRestart: Boolean = true) {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val now = android.os.SystemClock.elapsedRealtime()
        val livePosMs = mediaController?.currentPosition?.coerceAtLeast(0L) ?: state.positionMs
        val isQuickDoubleTap = (now - lastPrevTapElapsedMs) <= 1_800L
        lastPrevTapElapsedMs = now

        // Ketuk tombol Prev sekali saat lagu sudah berjalan > 4 dtk -> ulang dari 0:00;
        // ketuk cepat kedua kali, <= 4 dtk, atau geser art kanan (allowRestart = false) -> langsung mundur ke lagu sebelumnya!
        if (allowRestart && livePosMs > 4_000L && !isQuickDoubleTap) {
            seekTo(0L)
            return
        }

        // 1. Jika ada lagu sebelumnya di antrean aktif (mis. Super Shy di index 0 saat berada di index 1), langsung mundur presisi!
        if (state.currentIndex > 0) {
            selectQueueIndex(state.currentIndex - 1, autoPlay = true)
            return
        }

        // 2. Jika berada di awal antrean baru (mis. habis ganti pencarian), kembali ke lagu yang benar-benar diputar sebelumnya!
        var historyTrack: com.xeno.mupa.core.model.Track? = null
        while (backwardHistory.isNotEmpty()) {
            val candidate = backwardHistory.removeLastOrNull()?.withFavoriteStatus() ?: break
            if (candidate.id != state.currentTrack?.id) {
                historyTrack = candidate
                break
            }
        }
        if (historyTrack != null) {
            val prepended = listOf(historyTrack) + state.queue.filterNot { it.id == historyTrack.id }
            _uiState.update {
                it.copy(
                    queue = prepended,
                    originalQueueOrder = listOf(historyTrack) + it.originalQueueOrder.filterNot { t -> t.id == historyTrack.id },
                    currentIndex = 0,
                    currentTrack = historyTrack,
                    positionMs = 0L,
                    bufferedPositionMs = 0L,
                    durationMs = historyTrack.durationMs.coerceAtLeast(0L),
                    isBuffering = historyTrack.sourceType == AudioSourceType.STREAMING,
                    lyrics = emptyList(),
                    lyricsIsPlain = false,
                    lyricsError = null,
                    lyricsOffsetMs = 0L,
                    errorMessage = null,
                )
            }
            transportFadeJob?.cancel()
            withController { ctrl ->
                ctrl.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
                ctrl.shuffleModeEnabled = false
                ctrl.repeatMode = _uiState.value.repeatMode.toPlayerRepeatMode()
                applyDesiredPlaybackParameters(ctrl)
                ctrl.setMediaItems(toMediaItems(prepended), 0, 0L)
                ctrl.prepare()
                ctrl.play()
            }
            persistCurrentQueue()
            extractUltraDynamicForTrack(historyTrack)
            fetchLyricsForCurrentTrack()
            return
        }

        // 3. Hanya putar ulang ke ujung antrean jika Repeat All aktif; selain itu cukup mulai dari 0:00
        if (state.repeatMode == RepeatMode.ALL && state.queue.size > 1) {
            selectQueueIndex(state.queue.lastIndex, autoPlay = true)
        } else {
            seekTo(0L)
            if (state.repeatMode == RepeatMode.ALL || state.repeatMode == RepeatMode.ONE) {
                withController { ctrl ->
                    ctrl.repeatMode = state.repeatMode.toPlayerRepeatMode()
                    if (ctrl.mediaItemCount == 0 && state.queue.isNotEmpty()) {
                        ctrl.setMediaItems(toMediaItems(state.queue), state.currentIndex, 0L)
                        ctrl.prepare()
                    } else if (ctrl.playbackState == Player.STATE_IDLE || ctrl.playbackState == Player.STATE_ENDED) {
                        ctrl.prepare()
                    }
                    ctrl.play()
                }
            }
        }
    }

    fun selectQueueIndex(index: Int, autoPlay: Boolean = true) {
        val state = _uiState.value
        if (index !in state.queue.indices) return
        val track = state.queue[index].withFavoriteStatus()
        val delta = index - state.currentIndex
        val updatedManualCount = when {
            delta > 0 -> (state.manualQueueCount - delta).coerceAtLeast(0)
            delta < 0 -> 0
            else -> state.manualQueueCount
        }
        _uiState.update {
            it.copy(
                currentIndex = index,
                currentTrack = track,
                manualQueueCount = updatedManualCount,
                positionMs = 0L,
                bufferedPositionMs = 0L,
                durationMs = track.durationMs.coerceAtLeast(0L),
                isBuffering = autoPlay && track.sourceType == AudioSourceType.STREAMING,
                lyrics = emptyList(),
                lyricsIsPlain = false,
                lyricsError = null,
                lyricsOffsetMs = 0L,
                errorMessage = null,
            )
        }
        transportFadeJob?.cancel()
        withController { ctrl ->
            ctrl.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
            ctrl.shuffleModeEnabled = false
            val desiredRepeat = _uiState.value.repeatMode.toPlayerRepeatMode()
            ctrl.repeatMode = desiredRepeat
            applyDesiredPlaybackParameters(ctrl)
            if (ctrl.mediaItemCount != state.queue.size) {
                ctrl.setMediaItems(toMediaItems(state.queue), index, 0L)
                ctrl.prepare()
            } else if (desiredRepeat == Player.REPEAT_MODE_ONE || ctrl.repeatMode == Player.REPEAT_MODE_ONE) {
                // Saat Repeat One aktif, selalu seekTo(index, 0L) langsung agar tidak bentrok dengan seekToNext/Previous!
                ctrl.seekTo(index, 0L)
            } else if (index == ctrl.currentMediaItemIndex + 1 && ctrl.hasNextMediaItem()) {
                // v6.3.2 Fast-Path: manfaatkan preloaded next period ExoPlayer tanpa reset pipeline
                ctrl.seekToNextMediaItem()
            } else if (index == ctrl.currentMediaItemIndex - 1 && ctrl.hasPreviousMediaItem()) {
                ctrl.seekToPreviousMediaItem()
            } else {
                ctrl.seekTo(index, 0L)
            }
            if (autoPlay && ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
            if (autoPlay) ctrl.play() else ctrl.pause()
        }
        persistCurrentQueue()
        extractUltraDynamicForTrack(track)
    }

    fun playShuffled(
        tracks: List<Track>,
        source: QueueSource? = null,
    ) {
        if (tracks.isEmpty()) return
        val seed = System.nanoTime()
        val shuffled = SmartShuffleEngine.buildShuffledStart(tracks, seed)
        val first = shuffled.first()
        val resolvedSource = source ?: if (first.sourceType == AudioSourceType.LOCAL) {
            QueueSource.Local()
        } else {
            QueueSource.PlaylistOrAlbum("shuffled", "Daftar Acak")
        }
        playQueue(
            tracks = shuffled,
            startIndex = 0,
            source = resolvedSource,
            startShuffled = true,
            originalOrderOverride = tracks,
            shuffleSeedOverride = seed,
        )
    }

    fun toggleShuffle() {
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

    /** Memperbarui item sesudah currentIndex di MediaController tanpa memotong lagu yang sedang diputar. */
    internal fun syncUpcomingControllerItems(
        ctrl: MediaController,
        newQueue: List<Track>,
        currentIndex: Int,
    ) {
        if (currentIndex !in newQueue.indices) return
        val start = currentIndex + 1
        val existingCount = ctrl.mediaItemCount
        val upcomingItems = toMediaItems(newQueue.drop(start))
        if (existingCount > start) {
            if (upcomingItems.isEmpty()) {
                ctrl.removeMediaItems(start, existingCount)
            } else {
                ctrl.replaceMediaItems(start, existingCount, upcomingItems)
            }
        } else if (existingCount == start && upcomingItems.isNotEmpty()) {
            ctrl.addMediaItems(upcomingItems)
        }
    }

    private fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _uiState.update { it.copy(repeatMode = next) }
        withController { ctrl ->
            ctrl.repeatMode = next.toPlayerRepeatMode()
        }
        persistCurrentQueue()
    }

    fun toggleFavoriteCurrent() {
        val current = _uiState.value.currentTrack ?: return
        val newFavorite = favoritesRepository.toggleFavorite(current)
        if (newFavorite) {
            brainEngine.onExplicitFavoriteAsync(current)
        }
        _uiState.update { state ->
            val cur = state.currentTrack ?: return@update state
            val updated = cur.copy(isFavorite = newFavorite)
            val updatedQueue = state.queue.map { if (it.id == cur.id) updated else it }
            state.copy(currentTrack = updated, queue = updatedQueue)
        }
    }

    fun openOverlay(pane: PlayerOverlayPane) {
        val target = if (_uiState.value.activeOverlay == pane) PlayerOverlayPane.NONE else pane
        _uiState.update { it.copy(activeOverlay = target) }
        if (target == PlayerOverlayPane.LYRICS && _uiState.value.lyrics.isEmpty() && !_uiState.value.lyricsLoading) {
            fetchLyricsForCurrentTrack(forceRefresh = true)
        }
    }

    fun closeOverlay() {
        _uiState.update { it.copy(activeOverlay = PlayerOverlayPane.NONE) }
    }

    fun openCinemaMode() {
        _uiState.update { it.copy(isCinemaMode = true) }
        if (_uiState.value.lyrics.isEmpty() && !_uiState.value.lyricsLoading) {
            fetchLyricsForCurrentTrack()
        }
    }

    fun closeCinemaMode() {
        _uiState.update { it.copy(isCinemaMode = false) }
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        val trackId = _uiState.value.currentTrack?.id.orEmpty()
        var saved = 0L
        _uiState.update {
            saved = (it.lyricsOffsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
            it.copy(lyricsOffsetMs = saved, lyricsAutoSyncNote = null)
        }
        if (trackId.isNotBlank()) {
            com.xeno.mupa.data.lyrics.MupaLyricsOffsetStore.save(appContext, trackId, saved)
        }
    }

    fun resetLyricsOffset() {
        val trackId = _uiState.value.currentTrack?.id.orEmpty()
        _uiState.update { it.copy(lyricsOffsetMs = 0L, lyricsAutoSyncNote = null) }
        if (trackId.isNotBlank()) {
            com.xeno.mupa.data.lyrics.MupaLyricsOffsetStore.save(appContext, trackId, 0L)
        }
    }

    fun autoSyncLyricsOffset() {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        if (state.lyricsIsPlain || state.lyrics.isEmpty()) return
        com.xeno.mupa.playback.MupaAudioEnergyBridge.captureEnabled = true
        val samples = com.xeno.mupa.playback.MupaAudioEnergyBridge.snapshotRecentTrackSamples(
            currentTrackPositionMs = currentPlaybackPositionMs(),
            playbackSpeed = state.playbackSpeed,
        )
        val res = com.xeno.mupa.data.lyrics.MupaLyricsAutoSyncEngine.estimateOptimalOffset(
            samples = samples,
            lines = state.lyrics,
            currentOffsetMs = state.lyricsOffsetMs,
        )
        _uiState.update {
            it.copy(
                lyricsOffsetMs = res.offsetMs,
                lyricsAutoSyncNote = res.statusMessage,
            )
        }
        if (res.changed) {
            com.xeno.mupa.data.lyrics.MupaLyricsOffsetStore.save(appContext, track.id, res.offsetMs)
        }
    }

    internal var activeDeviceProfileKey: String = "speaker"
    internal var activeDeviceProfileKind: String = "speaker"
    private var audioDeviceCallback: android.media.AudioDeviceCallback? = null
    internal var deviceRouteCheckJob: Job? = null

    private fun detectActiveAudioDevice(): MupaAudioDeviceProfileHelper.ResolvedAudioDevice = detectActiveAudioDeviceImpl()
    private fun scheduleAudioDeviceRouteCheck() = scheduleAudioDeviceRouteCheckImpl()
    private fun refreshSavedAudioProfilesList(activeKey: String = activeDeviceProfileKey) = refreshSavedAudioProfilesListImpl(activeKey)
    private fun loadAndApplyDeviceAudioProfile(device: MupaAudioDeviceProfileHelper.ResolvedAudioDevice) = loadAndApplyDeviceAudioProfileImpl(device)
    fun copyAudioProfileFrom(sourceKey: String) = copyAudioProfileFromImpl(sourceKey)
    fun resetAndDeleteActiveAudioProfile() = resetAndDeleteActiveAudioProfileImpl()
    fun updateAudioFxConfig(newConfig: MupaAudioFxConfig) = updateAudioFxConfigImpl(newConfig)
    fun applyFxScenePreset(scene: MupaFxScenePreset) = applyFxScenePresetImpl(scene)
    fun resetAudioFx() = resetAudioFxImpl()
    private fun persistCurrentDeviceAudioProfile() = persistCurrentDeviceAudioProfileImpl()
    private fun applyPerSongOrDeviceTuning(trackId: String?) = applyPerSongOrDeviceTuningImpl(trackId)
    fun togglePerSongTuning() = togglePerSongTuningImpl()
    fun onAutoEqQueryChange(query: String) = onAutoEqQueryChangeImpl(query)
    fun applyAutoEqEntry(entry: com.xeno.mupa.data.audio.AutoEqHeadphoneEntry) = applyAutoEqEntryImpl(entry)
    fun refreshOutputAudioInfo() = refreshOutputAudioInfoImpl()
    fun selectEqPreset(preset: EqPreset) = selectEqPresetImpl(preset)
    fun updateEqBand(bandIndex: Int, gainDb: Float) = updateEqBandImpl(bandIndex, gainDb)
    fun setSubBassPunchDb(gainDb: Float) = setSubBassPunchDbImpl(gainDb)
    fun setVolumeBoostPercent(percent: Int) = setVolumeBoostPercentImpl(percent)
    fun resetEq() = resetEqImpl()

    fun fetchLyricsForCurrentTrack(forceRefresh: Boolean = false) = fetchLyricsForCurrentTrackImpl(forceRefresh)
    fun selectLyricsProvider(providerId: String) = selectLyricsProviderImpl(providerId)
    fun importLyricsFromUri(uri: Uri) = importLyricsFromUriImpl(uri)

    /**
     * v3.8.0 Sleep Timer Pro: preset menit, -1/+1m live, Pause/Resume, & "Berhenti di akhir lagu ini",
     * dengan Fade-Out 8 detik halus sebelum auto-pause lalu mengembalikan volume ke 1.0f.
     */
    fun cycleSleepTimer() = sleepTimerCoordinator.cycleSleepTimer()

    fun setSleepTimerMinutes(minutes: Int?) = sleepTimerCoordinator.setSleepTimerMinutes(minutes)

    fun setSleepTimerEndOfTrack() = sleepTimerCoordinator.setSleepTimerEndOfTrack()

    fun adjustSleepTimer(deltaSeconds: Int) = sleepTimerCoordinator.adjustSleepTimer(deltaSeconds)

    fun toggleSleepTimerPaused() = sleepTimerCoordinator.toggleSleepTimerPaused()

    /** v3.0 Kontrol kecepatan putar bersih & permanen (1.0× -> 1.25× -> 1.5× -> 2.0× -> 0.75× -> 1.0×). */
    fun cyclePlaybackSpeed() {
        val nextSpeed = when (_uiState.value.playbackSpeed) {
            in 0.95f..1.05f -> 1.25f
            in 1.20f..1.30f -> 1.5f
            in 1.45f..1.55f -> 2.0f
            in 1.95f..2.05f -> 0.75f
            else -> 1.0f
        }
        setPlaybackSpeed(nextSpeed)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = (kotlin.math.round(speed * 20f) / 20f).coerceIn(0.50f, 2.0f)
        val pitchNow = _uiState.value.playbackPitch.coerceIn(0.75f, 1.25f)
        MupaCrossfadeConfig.setUserPlaybackParameters(clamped, pitchNow)
        com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
        _uiState.update { it.copy(playbackSpeed = clamped) }
        persistCurrentDeviceAudioProfile()
        if (!MupaMediaSessionBridge.dispatchPlaybackParameters(clamped, pitchNow)) {
            withController { ctrl ->
                ctrl.playbackParameters = androidx.media3.common.PlaybackParameters(clamped, pitchNow)
            }
        }
    }

    /** v6.0.0 Speed & Pitch Studio (Slowed / Dreamy / Nightcore / Custom). */
    fun setPlaybackPitch(pitch: Float) {
        val clamped = (kotlin.math.round(pitch * 100f) / 100f).coerceIn(0.75f, 1.25f)
        val speedNow = _uiState.value.playbackSpeed.coerceIn(0.50f, 2.0f)
        MupaCrossfadeConfig.setUserPlaybackParameters(speedNow, clamped)
        _uiState.update { it.copy(playbackPitch = clamped) }
        persistCurrentDeviceAudioProfile()
        if (!MupaMediaSessionBridge.dispatchPlaybackParameters(speedNow, clamped)) {
            withController { ctrl ->
                ctrl.playbackParameters = androidx.media3.common.PlaybackParameters(speedNow, clamped)
            }
        }
    }

    fun applySpeedAndPitch(speed: Float, pitch: Float) {
        val clampedSpeed = (kotlin.math.round(speed * 100f) / 100f).coerceIn(0.50f, 2.0f)
        val clampedPitch = (kotlin.math.round(pitch * 100f) / 100f).coerceIn(0.75f, 1.25f)
        MupaCrossfadeConfig.setUserPlaybackParameters(clampedSpeed, clampedPitch)
        com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
        _uiState.update { it.copy(playbackSpeed = clampedSpeed, playbackPitch = clampedPitch) }
        persistCurrentDeviceAudioProfile()
        if (!MupaMediaSessionBridge.dispatchPlaybackParameters(clampedSpeed, clampedPitch)) {
            withController { ctrl ->
                ctrl.playbackParameters = androidx.media3.common.PlaybackParameters(clampedSpeed, clampedPitch)
            }
        }
    }

    fun optimizeQueueByBpm() = optimizeQueueByBpmImpl()
    private fun analyzeQueueBpm(autoReorder: Boolean) = analyzeQueueBpmImpl(autoReorder)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = moveQueueItemImpl(fromIndex, toIndex)
    fun removeQueueItem(index: Int) = removeQueueItemImpl(index)
    fun clearUpcomingQueue() = clearUpcomingQueueImpl()


    private fun startPositionSync() {
        if (positionSyncJob?.isActive == true) return
        lastListenTickElapsedMs = android.os.SystemClock.elapsedRealtime()
        positionSyncJob = viewModelScope.launch {
            while (true) {
                val ctrl = mediaController
                if (ctrl == null || !ctrl.isPlaying) break
                val isForeground = com.xeno.mupa.performance.MupaAppLifecycle.isForeground.value
                val nowElapsed = android.os.SystemClock.elapsedRealtime()
                val deltaMs = (nowElapsed - lastListenTickElapsedMs).coerceIn(0L, 4_000L)
                lastListenTickElapsedMs = nowElapsed
                pendingListenedMs += deltaMs
                if (pendingListenedMs >= 5_000L) {
                    flushPendingListenedSeconds()
                }
                val pos = ctrl.currentPosition.coerceAtLeast(0L)
                // v5.1.0: Auto-skip SponsorBlock ringan dengan cooldown 2,5 detik & anti-loop per UUID
                if (com.xeno.mupa.data.playback.SponsorBlockConfig.isEnabled && activeSponsorSegments.isNotEmpty()) {
                    val elapsedNow = android.os.SystemClock.elapsedRealtime()
                    if (elapsedNow - lastSponsorSkipElapsedMs >= 2_500L) {
                        val hit = com.xeno.mupa.data.playback.MupaSponsorBlockRepository.findActiveSkipSegment(
                            segments = activeSponsorSegments,
                            positionMs = pos,
                            alreadySkippedUuids = skippedSponsorUuids,
                        )
                        if (hit != null) {
                            skippedSponsorUuids.add(hit.uuid)
                            lastSponsorSkipElapsedMs = elapsedNow
                            val targetPos = hit.endMs.coerceAtMost((ctrl.duration.takeIf { it > 0L } ?: hit.endMs) - 200L).coerceAtLeast(0L)
                            ctrl.seekTo(targetPos)
                            _uiState.update { it.copy(sponsorSkipBanner = "Melewati ${hit.labelId} · SponsorBlock") }
                            sponsorBannerClearJob?.cancel()
                            sponsorBannerClearJob = viewModelScope.launch {
                                delay(2_400L)
                                _uiState.update { it.copy(sponsorSkipBanner = null) }
                            }
                        }
                    }
                }
                val dur = ctrl.duration.takeIf { it > 0L }
                val effectiveDur = dur ?: _uiState.value.durationMs
                if (isForeground) {
                    val buf = ctrl.bufferedPosition.coerceAtLeast(0L)
                    // v2.8 Opt: update HANYA _playbackProgress (0 rekomposisi root di MainActivity/MupaApp!)
                    _playbackProgress.value = PlaybackProgressState(
                        positionMs = pos,
                        bufferedPositionMs = buf,
                        durationMs = effectiveDur,
                    )
                    if (dur != null && dur != _uiState.value.durationMs) {
                        _uiState.update { state -> state.copy(durationMs = dur) }
                    }
                    // v7.3.2: Checkpoint posisi tiap 2.5 dtk + instan saat background agar selalu lanjut tepat di detik terakhir!
                    if (pos > 0L && kotlin.math.abs(pos - lastSavedPositionMs) >= 2_500L) {
                        persistCurrentQueue(positionOverrideMs = pos)
                    }
                    delay(250L)
                } else {
                    val st = _uiState.value
                    val hasWidget = MupaWidgetUpdater.hasAnyWidget(appContext)
                    val liveIslandOn = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.isEnabled(appContext)
                    val cue = if (hasWidget || liveIslandOn) resolveBackgroundLyricCue(st, pos) else null
                    if (hasWidget && cue != null) {
                        MupaWidgetUpdater.updateLiveTick(
                            context = appContext,
                            positionMs = pos,
                            durationMs = effectiveDur,
                            currentLyric = cue.currentLyric,
                            nextLyric = cue.nextLyric,
                        )
                    }
                    if (liveIslandOn && cue != null && st.currentTrack != null && !st.lyricsIsPlain && st.lyrics.isNotEmpty()) {
                        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.update(
                            context = appContext,
                            trackId = st.currentTrack.id,
                            trackTitle = st.currentTrack.title,
                            artistName = st.currentTrack.artistName,
                            lineIndex = cue.activeIndex,
                            currentLyric = cue.currentLyric,
                            nextLyric = cue.nextLyric,
                            positionMs = pos,
                            durationMs = effectiveDur,
                        )
                    } else if (liveIslandOn) {
                        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.cancel(appContext)
                    }
                    val nextDelayMs = when {
                        liveIslandOn && cue != null && cue.msUntilNextLine > 0L ->
                            cue.msUntilNextLine.coerceIn(350L, 2_200L)
                        hasWidget -> 900L
                        else -> 2_500L
                    }
                    delay(nextDelayMs)
                }
            }
            flushPendingListenedSeconds()
        }
    }

    private data class BackgroundLyricCue(
        val activeIndex: Int,
        val currentLyric: String,
        val nextLyric: String,
        val msUntilNextLine: Long,
    )

    private fun resolveWidgetLyricCue(state: MupaPlayerUiState, positionMs: Long): Pair<String, String> =
        resolveBackgroundLyricCue(state, positionMs).let { it.currentLyric to it.nextLyric }

    private fun resolveBackgroundLyricCue(state: MupaPlayerUiState, positionMs: Long): BackgroundLyricCue {
        if (state.lyricsIsPlain || state.lyrics.isEmpty()) {
            return BackgroundLyricCue(-1, "", "", -1L)
        }
        val effectivePos = positionMs + state.lyricsOffsetMs + 220L
        var activeIdx = -1
        for (i in state.lyrics.indices) {
            if (state.lyrics[i].timestampMs <= effectivePos) {
                activeIdx = i
            } else {
                break
            }
        }
        val nextTimestamp = state.lyrics.getOrNull(activeIdx + 1)?.timestampMs
        val msUntilNext = if (nextTimestamp != null) (nextTimestamp - effectivePos).coerceAtLeast(300L) else -1L
        if (activeIdx < 0) {
            val first = state.lyrics.firstOrNull { it.text.isNotBlank() }?.text?.trim().orEmpty()
            return BackgroundLyricCue(-1, "♪", first, msUntilNext)
        }
        val cur = state.lyrics[activeIdx].text.trim().ifBlank { "♪" }
        val next = state.lyrics.drop(activeIdx + 1).firstOrNull { it.text.isNotBlank() }?.text?.trim().orEmpty()
        return BackgroundLyricCue(activeIdx, cur, next, msUntilNext)
    }

    private fun stopPositionSync() {
        flushPendingListenedSeconds()
        lastListenTickElapsedMs = 0L
        positionSyncJob?.cancel()
        positionSyncJob = null
        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.cancel(appContext)
    }

    private fun extractUltraDynamicForTrack(track: Track) = ultraDynamicPrewarmer.extractForTrack(track)

    private fun prewarmUpcomingUltraDynamic() = ultraDynamicPrewarmer.prewarmUpcoming()

    override fun onCleared() {
        isCleared = true
        // v5.6.1: Simpan posisi terakhir secara sinkron sebelum proses/ViewModel berakhir (swipe dari Recents)
        runCatching {
            val snap = _uiState.value
            if (snap.queue.isNotEmpty()) {
                val finalPos = maxOf(_playbackProgress.value.positionMs, snap.positionMs).coerceAtLeast(0L)
                queueStore.save(
                    tracks = snap.queue,
                    currentIndex = snap.currentIndex,
                    positionMs = finalPos,
                    source = snap.queueSource,
                    continuationToken = snap.continuationToken,
                    radioPlaylistId = snap.radioPlaylistId,
                    isShuffleEnabled = snap.isShuffleEnabled,
                    shuffleSeed = snap.shuffleSeed,
                    originalOrderIds = snap.originalQueueOrder.map { it.id },
                    recentTrackIds = snap.recentPlayedIds,
                )
            }
        }
        audioDeviceCallback?.let { cb ->
            runCatching {
                val am = appContext.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
                am?.unregisterAudioDeviceCallback(cb)
            }
        }
        audioDeviceCallback = null
        MupaMediaSessionBridge.onToggleFavoriteCommand = null
        MupaMediaSessionBridge.onToggleShuffleCommand = null
        MupaMediaSessionBridge.onPlayPauseCommand = null
        MupaMediaSessionBridge.onSkipNextCommand = null
        MupaMediaSessionBridge.onSkipPreviousCommand = null
        MupaMediaSessionBridge.onCycleRepeatCommand = null
        pendingCommands.clear()
        transportFadeJob?.cancel()
        stopPositionSync()
        lyricsFetchJob?.cancel()
        ultraDynamicPrewarmer.cancel()
        bpmAnalyzeJob?.cancel()
        sleepTimerCoordinator.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
        controllerFuture = null
        super.onCleared()
    }
}
