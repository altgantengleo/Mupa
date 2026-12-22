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

/**
 * ViewModel pemutar Mupa terhubung langsung ke MupaPlaybackService via Media3 MediaController.
 * - Menangani streaming (buffer segment ditampilkan) & lokal (URI SAF persisten, skip aman jika file hilang/dicabut).
 * - Menyediakan getCurrentPositionMs() ringan untuk ticker lirik 45ms tanpa rekomposisi seluruh layar.
 */
@HiltViewModel
class MupaPlayerViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val queueStore: QueuePersistenceStore,
    private val equalizerProcessor: FiveBandEqualizerProcessor,
    private val audioFxChainProcessor: MupaAudioFxChainProcessor,
    private val lyricsRepository: LyricsRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val favoritesRepository: FavoritesRepository,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val offlineDownloadRepository: OfflineDownloadRepository,
    private val radioProvider: StreamingRadioProvider,
    private val catalogAggregator: MultiProviderCatalogAggregator,
    private val providerRegistry: ProviderRegistry,
    private val innerTubeProvider: InnerTubeProvider,
    private val trackBpmResolver: TrackBpmResolver,
    private val preferencesRepository: PreferencesRepository,
    private val okHttpClient: okhttp3.OkHttpClient,
    private val audioCache: com.xeno.mupa.playback.MupaAudioCache,
    private val networkConnectivityMonitor: NetworkConnectivityMonitor,
    private val autoEqRepository: com.xeno.mupa.data.audio.AutoEqRepository,
    private val songTuningStore: com.xeno.mupa.data.audio.MupaSongTuningStore,
    private val listenBrainzClient: com.xeno.mupa.data.streaming.ListenBrainzClient,
    private val sponsorBlockRepository: com.xeno.mupa.data.playback.MupaSponsorBlockRepository,
    private val animatedArtworkRepository: com.xeno.mupa.data.artwork.AppleMusicAnimatedArtworkRepository,
    private val brainEngine: com.xeno.mupa.data.brain.MupaBrainEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MupaPlayerUiState())
    val uiState: StateFlow<MupaPlayerUiState> = _uiState.asStateFlow()

    /** Aliran progres 250ms terpisah (v2.8 Opt) agar MainActivity/MupaApp 0 rekomposisi saat memutar lagu! */
    private val _playbackProgress = MutableStateFlow(PlaybackProgressState())
    val playbackProgress: StateFlow<PlaybackProgressState> = _playbackProgress.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val pendingCommands = ArrayDeque<(MediaController) -> Unit>()
    private var positionSyncJob: Job? = null
    private var lyricsFetchJob: Job? = null
    private var radioLoadJob: Job? = null
    private var smartPickerJob: Job? = null
    private val dismissedSmartPickIds = LinkedHashSet<String>()
    private val quickSkippedTrackIds = LinkedHashSet<String>()
    private var preResolveJob: Job? = null
    private var bpmAnalyzeJob: Job? = null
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
    private var autoEqSearchJob: Job? = null
    private var lastAutoRetriedTrackId: String? = null
    private var autoRetryCountForTrack: Int = 0
    private var awaitingNetworkResumeTrackId: String? = null
    private var awaitingNetworkResumePosMs: Long = 0L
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
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = runCatching { preferencesRepository.userPreferences.firstOrNull() }.getOrNull() ?: return@launch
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
                        viewModelScope.launch(Dispatchers.IO) {
                            val prefs = runCatching { preferencesRepository.userPreferences.firstOrNull() }.getOrNull() ?: return@launch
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

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                _uiState.update { it.copy(isPlaying = true) }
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
            if (playbackState == Player.STATE_READY) {
                awaitingNetworkResumeTrackId = null
                autoRetryCountForTrack = 0
            }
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
            if (_uiState.value.sleepTimerEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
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
            if (current != null && current.sourceType == AudioSourceType.STREAMING) {
                val resumePos = maxOf(mediaController?.currentPosition ?: 0L, _uiState.value.positionMs).coerceAtLeast(0L)
                val isOnlineNow = networkConnectivityMonitor.checkCurrentlyOnline()
                if (!isOnlineNow) {
                    // Koneksi terputus sebentar -> simpan posisi & tunggu sinyal kembali (auto-lanjut otomatis!)
                    awaitingNetworkResumeTrackId = current.id
                    awaitingNetworkResumePosMs = resumePos
                    autoRetryCountForTrack = 0
                    _uiState.update {
                        it.copy(
                            isBuffering = true,
                            errorMessage = "Koneksi terputus · otomatis lanjut saat jaringan kembali...",
                        )
                    }
                    return
                }
                if (lastAutoRetriedTrackId != current.id) {
                    lastAutoRetriedTrackId = current.id
                    autoRetryCountForTrack = 0
                }
                // Single Recovery Owner: MupaPlaybackService.serviceRecoveryListener sudah menangani auto-resume
                // seekTo/prepare/play secara eksklusif agar TIDAK terjadi double prepare/flush race pada MediaCodec!
                val isContainerParseError = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                val isRecoverable = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                    PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> false
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> autoRetryCountForTrack < 2
                    else -> true
                }
                if (isRecoverable && autoRetryCountForTrack < 5) {
                    autoRetryCountForTrack += 1
                    awaitingNetworkResumeTrackId = current.id
                    awaitingNetworkResumePosMs = resumePos
                    if (autoRetryCountForTrack >= 3) {
                        innerTubeProvider.invalidateVideoMatch(current.id)
                    }
                    _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
                    return
                }
                // Tetap tandai siap dipulihkan otomatis bila jaringan sempat berubah/pulih setelahnya
                awaitingNetworkResumeTrackId = current.id
                awaitingNetworkResumePosMs = resumePos
            }
            val rawDetail = error.cause?.message?.takeIf { it.isNotBlank() }
                ?: error.message?.takeIf { it.isNotBlank() }
                ?: "Kode ${error.errorCodeName}"
            val friendlyDetail = if (
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                rawDetail.contains("Skipping atom", ignoreCase = true)
            ) {
                "Aliran audio bermasalah — ketuk putar lagi untuk memuat ulang"
            } else {
                rawDetail
            }
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Gagal memutar audio: $friendlyDetail",
                )
            }
        }
    }

    init {
        MupaMediaSessionBridge.onToggleFavoriteCommand = { toggleFavoriteCurrent() }
        MupaMediaSessionBridge.onToggleShuffleCommand = { toggleShuffle() }
        MupaMediaSessionBridge.onPlayPauseCommand = { togglePlayPause() }
        MupaMediaSessionBridge.onSkipNextCommand = { skipNext() }
        MupaMediaSessionBridge.onSkipPreviousCommand = { skipPrevious() }
        MupaMediaSessionBridge.onCycleRepeatCommand = { cycleRepeatMode() }
        MupaMediaSessionBridge.onStreamForbidden = { innerTubeProvider.clearPreferredProfile() }
        MupaMediaSessionBridge.onRotateStreamProfile = { innerTubeProvider.rotateStreamProfile() }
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
        viewModelScope.launch {
            var wasOffline = !networkConnectivityMonitor.isOnline.value
            networkConnectivityMonitor.isOnline.collect { online ->
                if (!online) {
                    wasOffline = true
                } else {
                    val cur = _uiState.value.currentTrack
                    val needsResume = cur != null &&
                        cur.sourceType == AudioSourceType.STREAMING &&
                        (awaitingNetworkResumeTrackId == cur.id || (wasOffline && !_uiState.value.isPlaying && _uiState.value.errorMessage != null))
                    wasOffline = false
                    if (needsResume) {
                        autoRetryCountForTrack = 0
                        providerRegistry.invalidateCachedStream(cur.id)
                        _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
                        delay(500L)
                        if (_uiState.value.currentTrack?.id == cur.id && networkConnectivityMonitor.checkCurrentlyOnline()) {
                            withController { ctrl ->
                                if (!ctrl.isPlaying) {
                                    val curIdx = ctrl.currentMediaItemIndex.takeIf { it >= 0 } ?: _uiState.value.currentIndex
                                    val targetPos = maxOf(ctrl.currentPosition.coerceAtLeast(0L), awaitingNetworkResumePosMs)
                                    ctrl.seekTo(curIdx, targetPos)
                                    ctrl.prepare()
                                    ctrl.play()
                                }
                            }
                        }
                    }
                }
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
        // v7.3.2 Fix Resume: saat service baru hidup (mediaItemCount == 0), JANGAN timpa posisi
        // terakhir hasil restorePersistedQueue() dengan 0L!
        if (controller.mediaItemCount == 0) {
            _uiState.update { state ->
                state.copy(isPlaying = false, isBuffering = false)
            }
            return
        }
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
            val restored = queueStore.load() ?: return@launch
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
                    // Ekstrak & pra-panas Ultra Dynamic segera untuk lagu yang dipulihkan + antrean berikutnya
                    extractUltraDynamicForTrack(current)
                }
            }
        }
    }

    private fun withController(action: (MediaController) -> Unit) {
        val ctrl = mediaController
        if (ctrl != null) {
            action(ctrl)
        } else {
            if (pendingCommands.size >= 16) pendingCommands.removeFirst()
            pendingCommands.addLast(action)
        }
    }

    private fun applyDesiredPlaybackParameters(ctrl: MediaController) {
        val st = _uiState.value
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

    private fun toMediaItems(tracks: List<Track>): List<MediaItem> =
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

    private fun persistCurrentQueue(positionOverrideMs: Long? = null) {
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
                queue = hydratedTracks,
                currentIndex = safeIndex,
                currentTrack = track,
                queueSource = resolvedSource,
                continuationToken = null,
                radioPlaylistId = null,
                isLoadingMoreQueue = false,
                manualQueueCount = 0,
                smartPickIds = emptySet(),
                isSmartPickerEnabled = false,
                isSmartPickerLoading = false,
                isShuffleEnabled = false,
                shuffleSeed = 0L,
                originalQueueOrder = hydratedTracks,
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

        val mediaItems = toMediaItems(effectiveTracks)
        transportFadeJob?.cancel()
        withController { ctrl ->
            ctrl.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
            ctrl.shuffleModeEnabled = false
            applyDesiredPlaybackParameters(ctrl)
            ctrl.setMediaItems(mediaItems, safeIndex, 0L)
            ctrl.prepare()
            ctrl.play()
        }
        // Pre-fetch lirik & ekstraksi palet Ultra Dynamic di latar belakang
        extractUltraDynamicForTrack(track)
        fetchLyricsForCurrentTrack()
        preResolveNextTrack()
        if (_uiState.value.superCrossfadeEnabled) {
            analyzeQueueBpm(autoReorder = effectiveTracks.size > 2)
        }
        if ((resolvedSource.isInfinite || resolvedSource is QueueSource.Local) && effectiveTracks.size - 1 - safeIndex <= 3 && resolvedSource !is QueueSource.Radio) {
            maybeLoadMoreRadioQueue()
        }
    }

    /**
     * Gerbang Active-Track-First: menahan seluruh tugas latar belakang (prefetch stream, pre-warm 192KB disk,
     * pre-decode cover, radio, & BPM MediaCodec) sampai lagu aktif benar-benar mulai berbunyi dan punya
     * buffer aman — sehingga 100% bandwidth jaringan difokuskan ke lagu yang baru ditekan pengguna!
     */
    private suspend fun awaitActiveTrackReady(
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
    private fun preResolveNextTrack() {
        if (MupaHyperEngineConfig.effectiveDataSaverEnabled) {
            preResolveJob?.cancel()
            return
        }
        val state = _uiState.value
        val activeTrackId = state.currentTrack?.id
        val prefetchCount = MupaHyperEngineConfig.queuePrefetchCount
        if (prefetchCount <= 0) return
        val lyricsCount = MupaHyperEngineConfig.lyricsPrefetchCount
        val headWarmCount = MupaHyperEngineConfig.audioHeadWarmCount
        val headWarmBytes = MupaHyperEngineConfig.audioHeadWarmBytes
        val upcoming = state.queue
            .drop(state.currentIndex + 1)
            .filter { it.sourceType == AudioSourceType.STREAMING }
            .take(prefetchCount)
        if (upcoming.isEmpty()) return
        preResolveJob?.cancel()
        preResolveJob = viewModelScope.launch(Dispatchers.IO) {
            // v6.3.2 Zero-Delay Next Engine: 450 ms skip-debounce (cukup untuk rapid skip, tapi langsung siapkan URL & head cache next+1!)
            kotlinx.coroutines.delay(450L)
            if (_uiState.value.currentTrack?.id != activeTrackId) return@launch
            val isBackgroundGameMode = !com.xeno.mupa.performance.MupaAppLifecycle.isForeground.value
            // Prioritas penuh untuk lagu aktif dulu sampai bunyi & aman di buffer!
            // Saat di background (mis. main Mobile Legends), tunggu buffer aktif >= 15 dtk agar 100% bandwidth untuk lagu aktif!
            val readyBufMs = when {
                isBackgroundGameMode -> 15_000L
                MupaHyperEngineConfig.isUnliActive || MupaHyperEngineConfig.isOverdriveAudioOn -> 1_200L
                else -> 1_800L
            }
            if (!awaitActiveTrackReady(activeTrackId, minBufferedMs = readyBufMs, maxWaitMs = if (isBackgroundGameMode) 12_000L else 5_500L)) {
                return@launch
            }
            // v5.2.1 + v5.4.0: Pra-muat thumbnail sampul antrian HANYA saat foreground (0 kompetisi bandwidth saat main game!)
            if (!isBackgroundGameMode) {
                val artWarmCount = if (MupaHyperEngineConfig.isOverdriveRenderOn) 16 else 10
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
            val effectiveUpcoming = if (isBackgroundGameMode) upcoming.take(1) else upcoming
            val effectiveHeadWarmCount = if (isBackgroundGameMode) minOf(headWarmCount, 1) else headWarmCount
            for ((idx, nextTrack) in effectiveUpcoming.withIndex()) {
                if (_uiState.value.currentTrack?.id != activeTrackId) return@launch
                if (_uiState.value.isBuffering) {
                    if (!awaitActiveTrackReady(activeTrackId, minBufferedMs = readyBufMs, maxWaitMs = 5_000L)) {
                        return@launch
                    }
                }
                val outcome = runCatching {
                    providerRegistry.resolve(
                        StreamLookupRequest(
                            trackId = nextTrack.id,
                            title = nextTrack.title,
                            artistName = nextTrack.artistName,
                            durationMs = nextTrack.durationMs,
                        ),
                    ).getOrNull()
                }.getOrNull()

                // Pra-hangatkan awal audio (256-640 KB) LANGSUNG ke SimpleCache disk begitu lagu aktif aman 2-3 dtk!
                if (outcome != null && idx < effectiveHeadWarmCount) {
                    val warmBufMs = when {
                        isBackgroundGameMode -> 18_000L
                        MupaHyperEngineConfig.isUnliActive -> 2_000L
                        else -> 3_000L
                    }
                    if (awaitActiveTrackReady(activeTrackId, minBufferedMs = warmBufMs, maxWaitMs = 8_000L)) {
                        val warmed = runCatching {
                            audioCache.warmAudioHead(
                                trackId = nextTrack.id,
                                streamUrl = outcome.stream.url,
                                headers = outcome.stream.headers,
                                httpClient = okHttpClient,
                                mimeType = outcome.stream.mimeType,
                                maxBytes = headWarmBytes,
                            )
                        }.getOrDefault(false)
                        if (warmed) {
                            MupaHyperEngineConfig.audioHeadPrefetchHits += 1L
                        }
                    }
                }

                if (!isBackgroundGameMode && idx < lyricsCount && _uiState.value.currentTrack?.id == activeTrackId && !_uiState.value.isBuffering) {
                    runCatching {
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
                }

                if (idx < upcoming.lastIndex) {
                    delay(if (MupaHyperEngineConfig.isUnliActive) 120L else 220L)
                }
            }
        }
    }

    private suspend fun buildOfflinePlayablePool(): List<Track> {
        val local = runCatching { localLibraryRepository.localTracksFlow.firstOrNull().orEmpty() }.getOrDefault(emptyList())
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
                val relatedFromCatalog = runCatching {
                    catalogAggregator.getSeedRelatedRadioTracks(curTrack, limit = 16)
                }.getOrDefault(emptyList())
                val ytNext = runCatching {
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
                runCatching { catalogAggregator.getSeedRelatedRadioTracks(seedTrack, limit = 16) }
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

    fun togglePlayPause() {
        val state = _uiState.value
        val current = state.currentTrack ?: return
        withController { ctrl ->
            if (ctrl.mediaItemCount == 0 && state.queue.isNotEmpty()) {
                _uiState.update {
                    it.copy(isBuffering = current.sourceType == AudioSourceType.STREAMING, errorMessage = null)
                }
                applyDesiredPlaybackParameters(ctrl)
                ctrl.setMediaItems(toMediaItems(state.queue), state.currentIndex, maxOf(state.positionMs, _playbackProgress.value.positionMs).coerceAtLeast(0L))
                ctrl.prepare()
                ctrl.play()
            } else if (ctrl.isPlaying || ctrl.playWhenReady) {
                awaitingNetworkResumeTrackId = null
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
                awaitingNetworkResumeTrackId = null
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
                val relatedFromCatalog = runCatching {
                    catalogAggregator.getSeedRelatedRadioTracks(seed, limit = 12)
                }.getOrDefault(emptyList())
                val ytNext = runCatching {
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
        }
    }

    fun selectQueueIndex(index: Int, autoPlay: Boolean = true) {
        val state = _uiState.value
        if (index !in state.queue.indices) return
        val track = state.queue[index].withFavoriteStatus()
        _uiState.update {
            it.copy(
                currentIndex = index,
                currentTrack = track,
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
            applyDesiredPlaybackParameters(ctrl)
            if (ctrl.mediaItemCount != state.queue.size) {
                ctrl.setMediaItems(toMediaItems(state.queue), index, 0L)
                ctrl.prepare()
            } else if (index == ctrl.currentMediaItemIndex + 1 && ctrl.hasNextMediaItem()) {
                // v6.3.2 Fast-Path: manfaatkan preloaded next period ExoPlayer tanpa reset pipeline
                ctrl.seekToNextMediaItem()
            } else if (index == ctrl.currentMediaItemIndex - 1 && ctrl.hasPreviousMediaItem()) {
                ctrl.seekToPreviousMediaItem()
            } else {
                ctrl.seekTo(index, 0L)
            }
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
        playQueue(shuffled, 0, resolvedSource)
        _uiState.update {
            it.copy(
                isShuffleEnabled = true,
                shuffleSeed = seed,
                originalQueueOrder = tracks,
            )
        }
        persistCurrentQueue()
    }

    fun toggleShuffle() {
        val state = _uiState.value
        if (state.queue.isEmpty() || state.currentIndex !in state.queue.indices) return
        val next = !state.isShuffleEnabled
        val manualEnd = (state.currentIndex + 1 + state.manualQueueCount).coerceIn(state.currentIndex + 1, state.queue.size)
        val lockedPrefix = state.queue.take(manualEnd)
        val contextTail = state.queue.drop(manualEnd)
        if (next) {
            val seed = System.nanoTime()
            val original = state.originalQueueOrder.ifEmpty { state.queue }
            // Spotify-style: zona prioritas "Antrean Berikutnya" TIDAK ikut teracak!
            val anchorTrack = lockedPrefix.lastOrNull()
            val shuffledTail = if (contextTail.size >= 2 && anchorTrack != null) {
                SmartShuffleEngine.shuffleUpcoming(
                    queue = listOf(anchorTrack) + contextTail,
                    currentIndex = 0,
                    seed = seed,
                ).drop(1)
            } else {
                contextTail
            }
            val shuffled = lockedPrefix + shuffledTail
            _uiState.update {
                it.copy(
                    queue = shuffled,
                    originalQueueOrder = original,
                    isShuffleEnabled = true,
                    shuffleSeed = seed,
                )
            }
            withController { ctrl ->
                ctrl.shuffleModeEnabled = false
                syncUpcomingControllerItems(ctrl, shuffled, state.currentIndex)
            }
        } else {
            val restored = SmartShuffleEngine.unshuffleRemaining(
                currentQueue = state.queue,
                originalOrder = state.originalQueueOrder.ifEmpty { state.queue },
                currentIndex = state.currentIndex,
            )
            _uiState.update {
                it.copy(
                    queue = restored,
                    isShuffleEnabled = false,
                )
            }
            withController { ctrl ->
                ctrl.shuffleModeEnabled = false
                syncUpcomingControllerItems(ctrl, restored, state.currentIndex)
            }
        }
        persistCurrentQueue()
    }

    /** Memperbarui item sesudah currentIndex di MediaController tanpa memotong lagu yang sedang diputar. */
    private fun syncUpcomingControllerItems(
        ctrl: MediaController,
        newQueue: List<Track>,
        currentIndex: Int,
    ) {
        if (currentIndex !in newQueue.indices) return
        val start = currentIndex + 1
        val existingCount = ctrl.mediaItemCount
        val upcomingItems = toMediaItems(newQueue.drop(start))
        if (existingCount > start) {
            ctrl.replaceMediaItems(start, existingCount, upcomingItems)
        } else if (existingCount == start && upcomingItems.isNotEmpty()) {
            ctrl.addMediaItems(upcomingItems)
        }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _uiState.update { it.copy(repeatMode = next) }
        withController { ctrl ->
            ctrl.repeatMode = when (next) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            }
        }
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

    private var activeDeviceProfileKey: String = "speaker"
    private var activeDeviceProfileKind: String = "speaker"
    private var audioDeviceCallback: android.media.AudioDeviceCallback? = null
    private var deviceRouteCheckJob: Job? = null

    private fun detectActiveAudioDevice(): MupaAudioDeviceProfileHelper.ResolvedAudioDevice =
        MupaAudioDeviceProfileHelper.detectActiveDevice(appContext)

    private fun scheduleAudioDeviceRouteCheck() {
        deviceRouteCheckJob?.cancel()
        deviceRouteCheckJob = viewModelScope.launch {
            val firstCheck = detectActiveAudioDevice()
            if (firstCheck.isGenericTransientName) {
                // Tunggu handshake Bluetooth stabil ~350 ms agar nama generik sementara tidak salah menulis/menimpa profil
                delay(350L)
                val stableCheck = detectActiveAudioDevice()
                if (stableCheck.isGenericTransientName && activeDeviceProfileKind == "bluetooth" && activeDeviceProfileKey != "bt_generic") {
                    return@launch
                }
                if (stableCheck.profileKey != activeDeviceProfileKey || stableCheck.displayLabel != _uiState.value.activeAudioProfileLabel) {
                    loadAndApplyDeviceAudioProfile(stableCheck)
                }
            } else {
                if (firstCheck.profileKey != activeDeviceProfileKey || firstCheck.displayLabel != _uiState.value.activeAudioProfileLabel) {
                    loadAndApplyDeviceAudioProfile(firstCheck)
                }
            }
        }
    }

    private fun refreshSavedAudioProfilesList(activeKey: String = activeDeviceProfileKey) {
        val saved = MupaAudioDeviceProfileHelper.listSavedProfiles(appContext).map {
            SavedAudioProfileOption(key = it.key, label = it.label, kind = it.kind)
        }
        val activeSaved = MupaAudioDeviceProfileHelper.hasSavedProfile(appContext, activeKey)
        _uiState.update {
            it.copy(
                isActiveAudioProfileSaved = activeSaved,
                savedAudioProfiles = saved,
            )
        }
    }

    private fun loadAndApplyDeviceAudioProfile(device: MupaAudioDeviceProfileHelper.ResolvedAudioDevice) {
        if (!device.isGenericTransientName) {
            MupaAudioDeviceProfileHelper.migrateLegacyBluetoothIfNeeded(appContext, device)
        }
        activeDeviceProfileKey = device.profileKey
        activeDeviceProfileKind = device.kind
        runCatching {
            val loaded = MupaAudioDeviceProfileHelper.loadProfile(appContext, device.profileKey)
            val loadedFx = com.xeno.mupa.data.audio.MupaAudioFxStore.load(appContext, device.profileKey)
            val savedList = MupaAudioDeviceProfileHelper.listSavedProfiles(appContext).map {
                SavedAudioProfileOption(key = it.key, label = it.label, kind = it.kind)
            }
            equalizerProcessor.setBandGains(loaded.gainsDb)
            equalizerProcessor.setSubBassPunchDb(loaded.subBassDb)
            equalizerProcessor.setVolumeBoostPercent(loaded.volumeBoostPercent)
            audioFxChainProcessor.updateConfig(loadedFx)
            MupaCrossfadeConfig.setUserPlaybackParameters(loaded.playbackSpeed, loaded.playbackPitch)
            com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
            _uiState.update {
                it.copy(
                    eqPreset = loaded.preset,
                    eqGainsDb = loaded.gainsDb,
                    eqSubBassDb = loaded.subBassDb,
                    volumeBoostPercent = loaded.volumeBoostPercent,
                    playbackSpeed = loaded.playbackSpeed,
                    playbackPitch = loaded.playbackPitch,
                    activeAutoEqName = loaded.activeAutoEqName,
                    activeAudioProfileKey = device.profileKey,
                    activeAudioProfileLabel = device.displayLabel,
                    activeAudioProfileKind = device.kind,
                    isActiveAudioProfileSaved = loaded.hasSavedData,
                    savedAudioProfiles = savedList,
                    audioFxConfig = loadedFx,
                )
            }
            if (!MupaMediaSessionBridge.dispatchPlaybackParameters(loaded.playbackSpeed, loaded.playbackPitch)) {
                withController { ctrl ->
                    ctrl.playbackParameters = androidx.media3.common.PlaybackParameters(loaded.playbackSpeed, loaded.playbackPitch)
                }
            }
            refreshOutputAudioInfo()
        }
    }

    fun copyAudioProfileFrom(sourceKey: String) {
        val st = _uiState.value
        val ok = MupaAudioDeviceProfileHelper.copyProfile(
            context = appContext,
            fromKey = sourceKey,
            toKey = activeDeviceProfileKey,
            toLabel = st.activeAudioProfileLabel,
            toKind = activeDeviceProfileKind,
        )
        if (ok) {
            loadAndApplyDeviceAudioProfile(
                MupaAudioDeviceProfileHelper.ResolvedAudioDevice(
                    profileKey = activeDeviceProfileKey,
                    displayLabel = st.activeAudioProfileLabel,
                    kind = activeDeviceProfileKind,
                ),
            )
        }
    }

    fun resetAndDeleteActiveAudioProfile() {
        val st = _uiState.value
        MupaAudioDeviceProfileHelper.deleteProfile(appContext, activeDeviceProfileKey)
        loadAndApplyDeviceAudioProfile(
            MupaAudioDeviceProfileHelper.ResolvedAudioDevice(
                profileKey = activeDeviceProfileKey,
                displayLabel = st.activeAudioProfileLabel,
                kind = activeDeviceProfileKind,
            ),
        )
    }

    fun updateAudioFxConfig(newConfig: MupaAudioFxConfig) {
        audioFxChainProcessor.updateConfig(newConfig)
        _uiState.update { it.copy(audioFxConfig = newConfig) }
        com.xeno.mupa.data.audio.MupaAudioFxStore.save(appContext, activeDeviceProfileKey, newConfig)
        MupaAudioDeviceProfileHelper.markFxSavedMetadata(
            context = appContext,
            profileKey = activeDeviceProfileKey,
            displayLabel = _uiState.value.activeAudioProfileLabel,
            kind = activeDeviceProfileKind,
        )
        refreshSavedAudioProfilesList(activeDeviceProfileKey)
    }

    fun applyFxScenePreset(scene: MupaFxScenePreset) {
        val next = scene.applyTo(_uiState.value.audioFxConfig)
        updateAudioFxConfig(next)
        scene.suggestedSpeed?.let { spd ->
            setPlaybackSpeed(spd)
        }
    }

    fun resetAudioFx() {
        val wasSlowedScene = _uiState.value.audioFxConfig.activeSceneId == MupaFxScenePreset.SLOWED_REVERB.id
        updateAudioFxConfig(MupaAudioFxConfig())
        if (wasSlowedScene) {
            setPlaybackSpeed(1.0f)
        }
    }

    private fun persistCurrentDeviceAudioProfile() {
        val st = _uiState.value
        val trackId = st.currentTrack?.id
        if (st.isPerSongTuningEnabled && !trackId.isNullOrBlank()) {
            songTuningStore.save(
                trackId,
                com.xeno.mupa.data.audio.PerSongAudioTuning(
                    speed = st.playbackSpeed,
                    pitch = st.playbackPitch,
                    bandGainsDb = st.eqGainsDb,
                    subBassDb = st.eqSubBassDb,
                ),
            )
            return
        }
        MupaAudioDeviceProfileHelper.saveProfile(
            context = appContext,
            profileKey = activeDeviceProfileKey,
            displayLabel = st.activeAudioProfileLabel,
            kind = activeDeviceProfileKind,
            preset = st.eqPreset,
            gainsDb = st.eqGainsDb,
            subBassDb = st.eqSubBassDb,
            volumeBoostPercent = st.volumeBoostPercent,
            playbackSpeed = st.playbackSpeed,
            playbackPitch = st.playbackPitch,
            activeAutoEqName = st.activeAutoEqName,
        )
        refreshSavedAudioProfilesList(activeDeviceProfileKey)
    }

    private fun applyPerSongOrDeviceTuning(trackId: String?) {
        val saved = songTuningStore.get(trackId)
        if (saved != null) {
            val bands = saved.bandGainsDb?.takeIf { it.size == 5 } ?: _uiState.value.eqGainsDb
            val sub = saved.subBassDb ?: _uiState.value.eqSubBassDb
            equalizerProcessor.setBandGains(bands)
            equalizerProcessor.setSubBassPunchDb(sub)
            MupaCrossfadeConfig.setUserPlaybackParameters(saved.speed, saved.pitch)
            _uiState.update {
                it.copy(
                    isPerSongTuningEnabled = true,
                    playbackSpeed = saved.speed,
                    playbackPitch = saved.pitch,
                    eqPreset = EqPreset.CUSTOM,
                    eqGainsDb = bands,
                    eqSubBassDb = sub,
                )
            }
            withController { it.playbackParameters = androidx.media3.common.PlaybackParameters(saved.speed, saved.pitch) }
        } else if (_uiState.value.isPerSongTuningEnabled) {
            _uiState.update { it.copy(isPerSongTuningEnabled = false) }
            loadAndApplyDeviceAudioProfile(
                MupaAudioDeviceProfileHelper.ResolvedAudioDevice(
                    profileKey = activeDeviceProfileKey,
                    displayLabel = _uiState.value.activeAudioProfileLabel,
                    kind = activeDeviceProfileKind,
                ),
            )
        }
    }

    fun togglePerSongTuning() {
        val st = _uiState.value
        val trackId = st.currentTrack?.id ?: return
        if (st.isPerSongTuningEnabled) {
            songTuningStore.clear(trackId)
            _uiState.update { it.copy(isPerSongTuningEnabled = false) }
            loadAndApplyDeviceAudioProfile(
                MupaAudioDeviceProfileHelper.ResolvedAudioDevice(
                    profileKey = activeDeviceProfileKey,
                    displayLabel = st.activeAudioProfileLabel,
                    kind = activeDeviceProfileKind,
                ),
            )
        } else {
            _uiState.update { it.copy(isPerSongTuningEnabled = true) }
            songTuningStore.save(
                trackId,
                com.xeno.mupa.data.audio.PerSongAudioTuning(
                    speed = st.playbackSpeed,
                    pitch = st.playbackPitch,
                    bandGainsDb = st.eqGainsDb,
                    subBassDb = st.eqSubBassDb,
                ),
            )
        }
    }

    fun onAutoEqQueryChange(query: String) {
        _uiState.update { it.copy(autoEqQuery = query) }
        autoEqSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(autoEqResults = emptyList(), isSearchingAutoEq = false) }
            return
        }
        _uiState.update { it.copy(isSearchingAutoEq = true) }
        autoEqSearchJob = viewModelScope.launch {
            delay(250L)
            val res = autoEqRepository.search(trimmed, limit = 15)
            _uiState.update {
                it.copy(
                    autoEqResults = res.getOrDefault(emptyList()),
                    isSearchingAutoEq = false,
                )
            }
        }
    }

    fun applyAutoEqEntry(entry: com.xeno.mupa.data.audio.AutoEqHeadphoneEntry) {
        _uiState.update { it.copy(isSearchingAutoEq = true) }
        viewModelScope.launch {
            autoEqRepository.fetchAndMapCurve(entry).onSuccess { curve ->
                equalizerProcessor.setBandGains(curve.bandGainsDb)
                equalizerProcessor.setSubBassPunchDb(curve.subBassDb)
                _uiState.update {
                    it.copy(
                        eqPreset = EqPreset.CUSTOM,
                        eqGainsDb = curve.bandGainsDb,
                        eqSubBassDb = curve.subBassDb,
                        activeAutoEqName = curve.headphoneName,
                        autoEqQuery = "",
                        autoEqResults = emptyList(),
                        isSearchingAutoEq = false,
                    )
                }
                persistCurrentDeviceAudioProfile()
            }.onFailure {
                _uiState.update { it.copy(isSearchingAutoEq = false) }
            }
        }
    }

    fun refreshOutputAudioInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            val info = com.xeno.mupa.data.audio.BluetoothCodecInspector.inspectActiveOutput(appContext)
            _uiState.update {
                it.copy(
                    activeOutputRouteName = info.routeName,
                    activeOutputCodecLabel = listOfNotNull(
                        info.codecLabel.takeIf { s -> s.isNotBlank() },
                        info.sampleRateLabel.takeIf { s -> s.isNotBlank() },
                    ).joinToString(" · "),
                )
            }
        }
    }

    fun selectEqPreset(preset: EqPreset) {
        equalizerProcessor.setBandGains(preset.gainsDb)
        _uiState.update { it.copy(eqPreset = preset, eqGainsDb = preset.gainsDb) }
        persistCurrentDeviceAudioProfile()
    }

    fun updateEqBand(bandIndex: Int, gainDb: Float) {
        val current = _uiState.value.eqGainsDb.toMutableList()
        if (bandIndex !in current.indices) return
        current[bandIndex] = gainDb.coerceIn(
            FiveBandEqualizerProcessor.MIN_GAIN_DB,
            FiveBandEqualizerProcessor.MAX_GAIN_DB,
        )
        equalizerProcessor.setBandGains(current)
        _uiState.update { it.copy(eqPreset = EqPreset.CUSTOM, eqGainsDb = current) }
        persistCurrentDeviceAudioProfile()
    }

    fun setSubBassPunchDb(gainDb: Float) {
        val clamped = gainDb.coerceIn(0f, FiveBandEqualizerProcessor.MAX_GAIN_DB)
        equalizerProcessor.setSubBassPunchDb(clamped)
        _uiState.update { it.copy(eqSubBassDb = clamped) }
        persistCurrentDeviceAudioProfile()
    }

    fun setVolumeBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(
            FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT,
            FiveBandEqualizerProcessor.MAX_VOLUME_BOOST_PERCENT,
        )
        equalizerProcessor.setVolumeBoostPercent(clamped)
        _uiState.update { it.copy(volumeBoostPercent = clamped) }
        persistCurrentDeviceAudioProfile()
    }

    fun resetEq() {
        _uiState.update { it.copy(activeAutoEqName = null) }
        selectEqPreset(EqPreset.FLAT)
        setSubBassPunchDb(0f)
        setVolumeBoostPercent(FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT)
        setPlaybackSpeed(1.0f)
    }

    fun fetchLyricsForCurrentTrack(forceRefresh: Boolean = false) {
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

    fun selectLyricsProvider(providerId: String) {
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

    fun importLyricsFromUri(uri: Uri) {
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

    fun optimizeQueueByBpm() {
        analyzeQueueBpm(autoReorder = true)
    }

    private fun analyzeQueueBpm(autoReorder: Boolean) {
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
            runCatching {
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

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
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
                runCatching { syncUpcomingControllerItems(ctrl, finalQueue, finalCurrentIndex) }
            }
        }
        persistCurrentQueue()
        preResolveNextTrack()
    }

    fun removeQueueItem(index: Int) {
        var removedOk = false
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
            removedOk = true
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
        if (!removedOk) return
        withController { ctrl ->
            runCatching {
                if (index in 0 until ctrl.mediaItemCount && ctrl.mediaItemCount > 1) {
                    ctrl.removeMediaItem(index)
                } else {
                    syncUpcomingControllerItems(ctrl, finalQueue, finalCurrentIndex)
                }
            }.onFailure {
                runCatching { syncUpcomingControllerItems(ctrl, finalQueue, finalCurrentIndex) }
            }
        }
        persistCurrentQueue()
        preResolveNextTrack()
    }

    fun clearUpcomingQueue() {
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
        MupaMediaSessionBridge.onStreamForbidden = null
        MupaMediaSessionBridge.onRotateStreamProfile = null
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
