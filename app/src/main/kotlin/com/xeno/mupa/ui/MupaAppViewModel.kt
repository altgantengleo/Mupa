package com.xeno.mupa.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import com.xeno.mupa.core.designsystem.theme.DynamicCoverAccent
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPaletteCache
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.artwork.ArtworkRepairProgress
import com.xeno.mupa.data.artwork.MupaArtworkSelfHealer
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.local.db.LyricsCacheDao
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.performance.FlagshipHardwareProfile
import com.xeno.mupa.performance.FlagshipHyperEngine
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import com.xeno.mupa.playback.MupaCrossfadeConfig
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.ProviderPrewarmer
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject

@Immutable
data class MupaAppUiState(
    val isReady: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val favoriteArtists: List<Artist> = emptyList(),
    val followedArtists: List<Artist> = emptyList(),
    val activeSourceTracks: List<com.xeno.mupa.core.model.Track> = emptyList(),
    val favoriteTracks: List<com.xeno.mupa.core.model.Track> = emptyList(),
    val totalTracksCount: Int = 0,
    val favoriteTracksCount: Int = 0,
    val connectedFoldersCount: Int = 0,
    val audioCacheBytes: Long = 0L,
    val settingsStatusMessage: String? = null,
    val isEditingFavoriteArtists: Boolean = false,
    val listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot(),
    val hardwareProfile: FlagshipHardwareProfile = FlagshipHyperEngine.currentProfile(),
    val isDeviceOffline: Boolean = false,
    val connectivityNotice: String? = null,
    val artworkRepairProgress: ArtworkRepairProgress? = null,
) {
    val appearance: MupaAppearance
        get() = MupaAppearance(
            glassStyle = preferences.glassStyle,
            crystalFrostIntensity = preferences.crystalFrostIntensity,
            crystalTintIntensity = preferences.crystalTintIntensity,
            crystalGlareProtection = preferences.crystalGlareProtection,
            themePreset = preferences.themePreset,
            isOledMode = preferences.isOledMode,
            isUltraDynamicEnabled = preferences.isAuroraEnabled,
            isPerformanceMode = preferences.isPerformanceMode,
            dynamicCoverAccent = DynamicCoverAccent.Default,
        )
}

@HiltViewModel
class MupaAppViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val preferencesRepository: PreferencesRepository,
    private val artistRepository: ArtistRepository,
    private val musicSource: MusicSource,
    private val localLibraryRepository: LocalLibraryRepository,
    private val favoritesRepository: FavoritesRepository,
    private val userPlaylistStore: UserPlaylistStore,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val lyricsCacheDao: LyricsCacheDao,
    private val okHttpClient: OkHttpClient,
    private val catalogAggregator: MultiProviderCatalogAggregator,
    private val networkMonitor: NetworkConnectivityMonitor,
    private val listenBrainzClient: com.xeno.mupa.data.streaming.ListenBrainzClient,
    private val audioCache: com.xeno.mupa.playback.MupaAudioCache,
    private val offlineDownloadRepository: OfflineDownloadRepository,
    private val artworkSelfHealer: MupaArtworkSelfHealer,
) : ViewModel() {

    val mobileDownloadRequest = offlineDownloadRepository.mobileDownloadRequest

    fun answerMobileDownload(choice: com.xeno.mupa.data.offline.MobileDownloadChoice?, remember: Boolean = false) =
        offlineDownloadRepository.answerMobileDownload(choice, remember)

    private val _uiState = MutableStateFlow(MupaAppUiState())
    val uiState: StateFlow<MupaAppUiState> = _uiState.asStateFlow()
    private var statusAutoClearJob: Job? = null
    private var connectivityNoticeJob: Job? = null
    private var offlineSwitchDebounceJob: Job? = null
    private var crystalTuningPersistJob: Job? = null
    @Volatile
    private var pendingCrystalTuning: Triple<Float, Float, Float>? = null
    @Volatile
    private var autoSwitchedToLocalByOffline: Boolean = false
    private var lastCacheBytesComputedMs: Long = 0L
    private var lastLoadedFavArtistIds: Set<String>? = null
    private var lastLoadedFollowedArtistIds: Set<String>? = null
    private var cachedFavArtists: List<Artist> = emptyList()
    private var cachedFollowedArtists: List<Artist> = emptyList()

    private fun postConnectivityNotice(message: String, durationMs: Long = 3_800L) {
        _uiState.update { it.copy(connectivityNotice = message) }
        connectivityNoticeJob?.cancel()
        connectivityNoticeJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update {
                if (it.connectivityNotice == message) it.copy(connectivityNotice = null) else it
            }
        }
    }

    private fun postTransientSettingsStatus(message: String) {
        _uiState.update { it.copy(settingsStatusMessage = message) }
        statusAutoClearJob?.cancel()
        statusAutoClearJob = viewModelScope.launch {
            delay(3_200L)
            _uiState.update {
                if (it.settingsStatusMessage == message) it.copy(settingsStatusMessage = null) else it
            }
        }
    }

    init {
        // Deteksi otomatis koneksi mati -> alihkan nyaman ke Lokal (dan kembali ke Streaming saat sinyal pulih)
        // (Cold-start & reconnect ProviderPrewarmer dimiliki tunggal oleh MupaApplication + MupaNetworkStateCoordinator)
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                offlineSwitchDebounceJob?.cancel()
                if (!online) {
                    offlineSwitchDebounceJob = viewModelScope.launch {
                        // Tunggu 650ms sebelum menampilkan banner offline agar 400ms RECOVERING handover tidak berkedip
                        delay(650L)
                        if (networkMonitor.checkCurrentlyOnline()) {
                            _uiState.update { it.copy(isDeviceOffline = false) }
                            return@launch
                        }
                        _uiState.update { it.copy(isDeviceOffline = true) }
                        // Tunggu total 1,6 dtk agar perpindahan Wi-Fi <-> 5G sesaat tidak salah dianggap mati
                        delay(950L)
                        if (networkMonitor.checkCurrentlyOnline()) {
                            _uiState.update { it.copy(isDeviceOffline = false) }
                            return@launch
                        }
                        if (_uiState.value.preferences.activeSource == AudioSourceType.STREAMING) {
                            autoSwitchedToLocalByOffline = true
                            preferencesRepository.setActiveSource(AudioSourceType.LOCAL)
                            postConnectivityNotice("Koneksi terputus · Dialihkan otomatis ke Lokal & Unduhan")
                        }
                    }
                } else {
                    _uiState.update { it.copy(isDeviceOffline = false) }
                    if (autoSwitchedToLocalByOffline && _uiState.value.preferences.activeSource == AudioSourceType.LOCAL) {
                        autoSwitchedToLocalByOffline = false
                        preferencesRepository.setActiveSource(AudioSourceType.STREAMING)
                        postConnectivityNotice("Koneksi kembali · Beralih ke Streaming", durationMs = 3_000L)
                    }
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            // v2.4 Battery: Hanya polling kuota saat UI foreground (15 dtk; grafik di Settings polling 3 dtk saat terlihat).
            // Saat layar mati / background -> 0 CPU wakeup! Kernel TrafficStats tetap menghitung semua byte otomatis.
            com.xeno.mupa.performance.MupaAppLifecycle.isForeground.collectLatest { isForeground ->
                com.xeno.mupa.data.stats.MupaDataUsageTracker.sampleNow(appContext)
                if (isForeground) {
                    while (true) {
                        delay(15_000L)
                        com.xeno.mupa.data.stats.MupaDataUsageTracker.sampleNow(appContext)
                    }
                }
            }
        }
        viewModelScope.launch {
            listeningStatsRepository.stats.collectLatest { snapshot ->
                _uiState.update { it.copy(listeningStats = snapshot) }
            }
        }
        viewModelScope.launch {
            artworkSelfHealer.progress.collectLatest { prog ->
                _uiState.update { it.copy(artworkRepairProgress = prog) }
            }
        }
        // v7.0.0 Post-Cold-Start Self-Healing Artwork: cek cepat di IO setelah UI siap (<1ms scan),
        // pulihkan otomatis bila ada path lokal /mupa_offline_covers/ mati dari cadangan lama.
        viewModelScope.launch(Dispatchers.IO) {
            delay(1_800L)
            if (artworkSelfHealer.hasBrokenArtworkQuickCheck()) {
                artworkSelfHealer.healAllMissingArtwork(
                    allowNetworkLookup = networkMonitor.checkCurrentlyOnline(),
                    pinOfflinePlaylistCovers = true,
                )
            }
        }
        // Fast-path Splash release: segera tampilkan frame 1 segera setelah preferensi DataStore terbaca
        // tanpa menunggu pembukaan Room DB (`localTracksFlow` / `localFoldersFlow`).
        viewModelScope.launch {
            val firstPrefs = preferencesRepository.userPreferences.first()
            MupaCrossfadeConfig.setDurationSeconds(firstPrefs.crossfadeSeconds)
            MupaCrossfadeConfig.setSuperCrossfadeEnabled(firstPrefs.superCrossfadeEnabled)
            _uiState.update { current ->
                if (current.isReady) {
                    current
                } else {
                    current.copy(
                        isReady = true,
                        preferences = firstPrefs,
                        hardwareProfile = FlagshipHyperEngine.currentProfile(),
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                preferencesRepository.userPreferences,
                localLibraryRepository.localTracksFlow,
                localLibraryRepository.localFoldersFlow,
                favoritesRepository.favorites,
            ) { prefs, localTracks, folders, allFavs ->
                Quad4(prefs, localTracks, folders, allFavs)
            }.collectLatest { (prefs, localTracks, folders, allFavs) ->
                MupaCrossfadeConfig.setDurationSeconds(prefs.crossfadeSeconds)
                MupaCrossfadeConfig.setSuperCrossfadeEnabled(prefs.superCrossfadeEnabled)
                // Segera pancarkan preferensi terbaru tanpa tertahan I/O disk agar tombol Hapus/Sembunyikan/Toggle instan 0ms!
                // Lindungi drag slider Crystal Glass yang sedang berjalan dari timpaan DataStore stale.
                val pendingTuning = pendingCrystalTuning
                val effectivePrefs = if (pendingTuning != null) {
                    prefs.copy(
                        crystalFrostIntensity = pendingTuning.first,
                        crystalTintIntensity = pendingTuning.second,
                        crystalGlareProtection = pendingTuning.third,
                    )
                } else {
                    prefs
                }
                val prevUi = _uiState.value
                if (!prevUi.isReady || prevUi.preferences != effectivePrefs || prevUi.connectedFoldersCount != folders.size) {
                    _uiState.update {
                        it.copy(
                            isReady = true,
                            preferences = effectivePrefs,
                            connectedFoldersCount = folders.size,
                            hardwareProfile = FlagshipHyperEngine.currentProfile(),
                        )
                    }
                }
                val computed = withContext(Dispatchers.Default) {
                    val artists = if (prefs.favoriteArtistIds == lastLoadedFavArtistIds) {
                        cachedFavArtists
                    } else {
                        artistRepository.getArtistsByIds(prefs.favoriteArtistIds).getOrDefault(emptyList()).also {
                            lastLoadedFavArtistIds = prefs.favoriteArtistIds
                            cachedFavArtists = it
                        }
                    }
                    val followed = if (prefs.followedArtistIds == lastLoadedFollowedArtistIds) {
                        cachedFollowedArtists
                    } else {
                        artistRepository.getArtistsByIds(prefs.followedArtistIds).getOrDefault(emptyList()).also {
                            lastLoadedFollowedArtistIds = prefs.followedArtistIds
                            cachedFollowedArtists = it
                        }
                    }
                    val sourceFavs = allFavs.filter { it.sourceType == prefs.activeSource }
                    val favIdSet = sourceFavs.mapTo(HashSet()) { it.id }
                    val activeTracks = if (prefs.activeSource == AudioSourceType.LOCAL) {
                        localTracks.map { if (it.id in favIdSet) it.copy(isFavorite = true) else it }
                    } else {
                        val base = musicSource.getLibraryTracks(AudioSourceType.STREAMING).getOrDefault(emptyList())
                        val merged = LinkedHashMap<String, com.xeno.mupa.core.model.Track>()
                        sourceFavs.forEach { merged[it.id] = it.copy(isFavorite = true) }
                        base.forEach { t ->
                            merged.putIfAbsent(t.id, t.copy(isFavorite = t.id in favIdSet))
                        }
                        merged.values.toList()
                    }
                    val favTracks = activeTracks.filter { t -> t.isFavorite }
                    Triple(artists to followed, activeTracks, favTracks)
                }
                val nowMs = System.currentTimeMillis()
                val cacheBytes = if (nowMs - lastCacheBytesComputedMs >= 30_000L || _uiState.value.audioCacheBytes == 0L) {
                    lastCacheBytesComputedMs = nowMs
                    withContext(Dispatchers.IO) { computeAudioCacheBytes() }
                } else {
                    _uiState.value.audioCacheBytes
                }
                val cur = _uiState.value
                val newTracks = computed.second
                val newFavs = computed.third
                if (cur.favoriteArtists != computed.first.first ||
                    cur.followedArtists != computed.first.second ||
                    cur.activeSourceTracks != newTracks ||
                    cur.favoriteTracks != newFavs ||
                    cur.totalTracksCount != newTracks.size ||
                    cur.favoriteTracksCount != newFavs.size ||
                    cur.audioCacheBytes != cacheBytes
                ) {
                    _uiState.update {
                        it.copy(
                            favoriteArtists = computed.first.first,
                            followedArtists = computed.first.second,
                            activeSourceTracks = newTracks,
                            favoriteTracks = newFavs,
                            totalTracksCount = newTracks.size,
                            favoriteTracksCount = newFavs.size,
                            audioCacheBytes = cacheBytes,
                            hardwareProfile = FlagshipHyperEngine.currentProfile(),
                        )
                    }
                }
            }
        }
    }

    fun setGlassStyle(style: GlassStyle) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(glassStyle = style),
            )
        }
        viewModelScope.launch { preferencesRepository.setGlassStyle(style) }
    }

    fun setCrystalGlassTuning(
        frostIntensity: Float,
        tintIntensity: Float,
        glareProtection: Float,
        persist: Boolean = true,
    ) {
        val safeFrost = if (frostIntensity.isFinite()) frostIntensity.coerceIn(0f, 1f) else 0.50f
        val safeTint = if (tintIntensity.isFinite()) tintIntensity.coerceIn(0f, 1f) else 0.50f
        val safeGlare = if (glareProtection.isFinite()) glareProtection.coerceIn(0f, 1f) else 0.50f
        val target = Triple(safeFrost, safeTint, safeGlare)
        pendingCrystalTuning = target
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(
                    crystalFrostIntensity = safeFrost,
                    crystalTintIntensity = safeTint,
                    crystalGlareProtection = safeGlare,
                ),
            )
        }
        crystalTuningPersistJob?.cancel()
        crystalTuningPersistJob = viewModelScope.launch {
            if (!persist) {
                delay(350L)
            }
            preferencesRepository.setCrystalGlassTuning(safeFrost, safeTint, safeGlare)
            if (pendingCrystalTuning == target) {
                pendingCrystalTuning = null
            }
        }
    }

    fun setThemePreset(preset: MupaThemePreset) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(
                    themePreset = preset,
                    mascotEnabled = if (preset == MupaThemePreset.MIYU_EDITION) true else it.preferences.mascotEnabled,
                ),
            )
        }
        viewModelScope.launch {
            preferencesRepository.setThemePreset(preset)
            if (preset == MupaThemePreset.MIYU_EDITION) {
                preferencesRepository.setMascotEnabled(true)
            }
        }
    }

    fun setMascotEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(mascotEnabled = enabled),
            )
        }
        viewModelScope.launch { preferencesRepository.setMascotEnabled(enabled) }
    }

    fun setAppIconStyle(style: com.xeno.mupa.core.model.MupaAppIconStyle) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(appIconStyle = style),
            )
        }
        viewModelScope.launch { preferencesRepository.setAppIconStyle(style) }
    }

    fun setFullPlayerStyle(style: FullPlayerStyle) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(fullPlayerStyle = style),
            )
        }
        viewModelScope.launch { preferencesRepository.setFullPlayerStyle(style) }
    }

    fun setTopSheetStyle(style: TopSheetStyle) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(topSheetStyle = style),
            )
        }
        viewModelScope.launch { preferencesRepository.setTopSheetStyle(style) }
    }

    fun setSearchRegion(region: SearchRegion) {
        com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion = region
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(searchRegion = region),
            )
        }
        viewModelScope.launch { preferencesRepository.setSearchRegion(region) }
    }

    fun setAppLanguage(language: com.xeno.mupa.core.model.MupaAppLanguage) {
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(appLanguage = language),
            )
        }
        viewModelScope.launch { preferencesRepository.setAppLanguage(language) }
    }

    fun setOledMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setOledMode(enabled) }
    }

    fun setAuroraEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAuroraEnabled(enabled) }
    }

    fun setPerformanceMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setPerformanceMode(enabled) }
    }

    fun setStripArtistName(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setStripArtistName(enabled) }
    }

    fun setActiveSource(source: AudioSourceType) {
        if (_uiState.value.preferences.activeSource == source) return
        // Pilihan manual pengguna selalu dihormati (batalkan auto-return sebelumnya)
        autoSwitchedToLocalByOffline = false
        if (source == AudioSourceType.STREAMING && !networkMonitor.checkCurrentlyOnline()) {
            _uiState.update { it.copy(isDeviceOffline = true) }
            postConnectivityNotice("Tidak ada internet · Mode Awan dipaksa aktif", durationMs = 2_800L)
        }
        // Update optimistik 0 ms agar seluruh UI langsung berpindah tanpa menunggu fsync DataStore
        _uiState.update { it.copy(preferences = it.preferences.copy(activeSource = source)) }
        viewModelScope.launch(Dispatchers.IO) { preferencesRepository.setActiveSource(source) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(MupaCrossfadeConfig.MIN_SECONDS, MupaCrossfadeConfig.MAX_SECONDS)
        MupaCrossfadeConfig.setDurationSeconds(clamped)
        if (clamped <= 0 && _uiState.value.preferences.superCrossfadeEnabled) {
            MupaCrossfadeConfig.setSuperCrossfadeEnabled(false)
        }
        viewModelScope.launch {
            preferencesRepository.setCrossfadeSeconds(clamped)
            if (clamped <= 0 && _uiState.value.preferences.superCrossfadeEnabled) {
                preferencesRepository.setSuperCrossfadeEnabled(false)
            }
        }
    }

    fun setSuperCrossfadeEnabled(enabled: Boolean) {
        MupaCrossfadeConfig.setSuperCrossfadeEnabled(enabled)
        viewModelScope.launch {
            preferencesRepository.setSuperCrossfadeEnabled(enabled)
            if (enabled && _uiState.value.preferences.crossfadeSeconds <= 0) {
                MupaCrossfadeConfig.setDurationSeconds(5)
                preferencesRepository.setCrossfadeSeconds(5)
            }
        }
    }

    fun setHapticEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHapticEnabled(enabled) }
    }

    fun setHapticIntensity(intensity: com.xeno.mupa.core.model.HapticIntensity) {
        viewModelScope.launch { preferencesRepository.setHapticIntensity(intensity) }
    }

    fun setPlayerSwipeSensitivity(level: Int) {
        viewModelScope.launch { preferencesRepository.setPlayerSwipeSensitivity(level.coerceIn(0, 2)) }
    }

    fun setSplashScreenEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSplashScreenEnabled(enabled) }
    }

    fun connectListenBrainzToken(rawToken: String) {
        val cleaned = rawToken.trim()
        if (cleaned.isBlank()) {
            postTransientSettingsStatus("Masukkan User Token ListenBrainz terlebih dahulu.")
            return
        }
        postTransientSettingsStatus("Memverifikasi token ListenBrainz…")
        viewModelScope.launch {
            listenBrainzClient.validateToken(cleaned)
                .onSuccess { username ->
                    val curScrobble = _uiState.value.preferences.listenBrainzScrobbleEnabled
                    preferencesRepository.setListenBrainzConfig(
                        token = cleaned,
                        username = username,
                        scrobbleEnabled = curScrobble,
                    )
                    postTransientSettingsStatus("ListenBrainz terhubung sebagai @$username — Scrobble & Weekly Exploration aktif!")
                }
                .onFailure { err ->
                    postTransientSettingsStatus("Gagal verifikasi ListenBrainz: ${err.message ?: "token tidak valid"}")
                }
        }
    }

    fun disconnectListenBrainz() {
        viewModelScope.launch {
            preferencesRepository.setListenBrainzConfig(token = "", username = "", scrobbleEnabled = true)
            postTransientSettingsStatus("Koneksi akun ListenBrainz diputuskan (mode publik tetap aktif).")
        }
    }

    fun setListenBrainzScrobbleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val prefs = _uiState.value.preferences
            preferencesRepository.setListenBrainzConfig(
                token = prefs.listenBrainzToken,
                username = prefs.listenBrainzUsername,
                scrobbleEnabled = enabled,
            )
            postTransientSettingsStatus(
                if (enabled) "Scrobble otomatis ListenBrainz diaktifkan."
                else "Scrobble otomatis ListenBrainz dijeda.",
            )
        }
    }

    private fun syncOkHttpDispatcherLimits() {
        runCatching {
            okHttpClient.dispatcher.maxRequests = com.xeno.mupa.core.model.MupaHyperEngineConfig.okHttpMaxRequests
            okHttpClient.dispatcher.maxRequestsPerHost = com.xeno.mupa.core.model.MupaHyperEngineConfig.okHttpMaxPerHost
        }
    }

    fun setFlagshipHyperEngineEnabled(enabled: Boolean) {
        FlagshipHyperEngine.setEnabled(appContext, enabled)
        syncOkHttpDispatcherLimits()
        if (!enabled) {
            // Segera pangkas cache UI & SQLite agar mematikan MupaEngine langsung menurunkan pemakaian RAM
            com.xeno.mupa.MupaApplication.trimHiddenUiMemory(appContext, aggressive = true)
        }
        val profile = FlagshipHyperEngine.currentProfile()
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(flagshipHyperEngineEnabled = enabled),
                hardwareProfile = profile,
            )
        }
        postTransientSettingsStatus(
            if (enabled) {
                "MupaEngine AKTIF (${profile.peakRefreshRateHz} Hz · DNS 0ms · 5× Prefetch · Cache 1.5 GB)."
            } else {
                "MupaEngine dimatikan — kembali ke profil standar."
            },
        )
        viewModelScope.launch {
            preferencesRepository.setFlagshipHyperEngineEnabled(enabled)
        }
    }

    fun setDataSaverEnabled(enabled: Boolean) {
        val previousSaverState = _uiState.value.preferences.dataSaverEnabled
        FlagshipHyperEngine.setDataSaverEnabled(appContext, enabled)
        syncOkHttpDispatcherLimits()
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(dataSaverEnabled = enabled),
                hardwareProfile = FlagshipHyperEngine.currentProfile(),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            com.xeno.mupa.data.stats.MupaDataUsageTracker.sampleNow(appContext, isDataSaverActive = previousSaverState)
        }
        viewModelScope.launch {
            preferencesRepository.setDataSaverEnabled(enabled)
        }
    }

    fun setMupaEngineHidden(hidden: Boolean) {
        FlagshipHyperEngine.setHiddenInSettings(appContext, hidden)
        _uiState.update {
            it.copy(preferences = it.preferences.copy(mupaEngineHiddenInSettings = hidden))
        }
        viewModelScope.launch {
            preferencesRepository.setMupaEngineHidden(hidden)
        }
    }

    fun unlockSecretFlagshipWithCode(rawCode: String): Boolean {
        val code = rawCode.trim()
        if (code.equals(com.xeno.mupa.core.model.MupaHyperEngineConfig.UNLI_UNLOCK_CODE, ignoreCase = true)) {
            FlagshipHyperEngine.unlockUnliMode(appContext)
            syncOkHttpDispatcherLimits()
            val profile = FlagshipHyperEngine.currentProfile()
            _uiState.update {
                it.copy(
                    preferences = it.preferences.copy(
                        flagshipHyperEngineEnabled = true,
                        mupaEngineHiddenInSettings = false,
                    ),
                    hardwareProfile = profile,
                )
            }
            postTransientSettingsStatus("Kode UNLI diterima! Cache hingga ${profile.unliAudioCacheGb} GB & Jaringan Ultra-Agresif aktif.")
            viewModelScope.launch {
                preferencesRepository.setFlagshipHyperEngineEnabled(true)
                preferencesRepository.setMupaEngineHidden(false)
            }
            return true
        }
        val valid = code.equals(com.xeno.mupa.core.model.MupaHyperEngineConfig.SECRET_UNLOCK_CODE, ignoreCase = true)
        if (!valid) return false
        FlagshipHyperEngine.unlockSecretFlagship(appContext)
        syncOkHttpDispatcherLimits()
        val profile = FlagshipHyperEngine.currentProfile()
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(
                    flagshipHyperEngineEnabled = true,
                    mupaEngineHiddenInSettings = false,
                    secretFlagshipUnlocked = true,
                    secretFlagshipActive = true,
                ),
                hardwareProfile = profile,
            )
        }
        postTransientSettingsStatus("Kode FLAGSHIPMUPA diterima! Pengaturan Flagship Overdrive aktif.")
        viewModelScope.launch {
            preferencesRepository.setMupaEngineHidden(false)
            preferencesRepository.setSecretFlagshipUnlocked(unlocked = true, active = true)
        }
        return true
    }

    fun setUnliModeActive(active: Boolean) {
        FlagshipHyperEngine.setUnliModeActive(appContext, active)
        syncOkHttpDispatcherLimits()
        val profile = FlagshipHyperEngine.currentProfile()
        _uiState.update { it.copy(hardwareProfile = profile) }
        postTransientSettingsStatus(
            if (active) "Mode UNLI aktif · Cache ${profile.unliAudioCacheGb} GB & jaringan ultra-agresif!"
            else "Mode UNLI dijeda.",
        )
    }

    fun setUnliAudioCacheGb(cacheGb: Int) {
        FlagshipHyperEngine.setUnliAudioCacheGb(appContext, cacheGb)
        val profile = FlagshipHyperEngine.currentProfile()
        _uiState.update { it.copy(hardwareProfile = profile) }
        postTransientSettingsStatus("Batas cache audio UNLI diatur ke ${profile.unliAudioCacheGb} GB (berlaku penuh setelah buka ulang app).")
    }

    fun removeUnliMode() {
        FlagshipHyperEngine.removeUnliMode(appContext)
        syncOkHttpDispatcherLimits()
        _uiState.update { it.copy(hardwareProfile = FlagshipHyperEngine.currentProfile()) }
        postTransientSettingsStatus("Mode UNLI dihapus.")
    }

    fun setAutoDataSaverOnCellular(enabled: Boolean) {
        FlagshipHyperEngine.setAutoDataSaverOnCellular(appContext, enabled)
        syncOkHttpDispatcherLimits()
        _uiState.update { it.copy(hardwareProfile = FlagshipHyperEngine.currentProfile()) }
        postTransientSettingsStatus(
            if (enabled) "Hemat Kuota otomatis aktif saat memakai data seluler 4G/5G."
            else "Hemat Kuota otomatis di data seluler dimatikan.",
        )
    }

    fun setSecretFlagshipActive(active: Boolean) {
        FlagshipHyperEngine.setSecretFlagshipActive(appContext, active)
        syncOkHttpDispatcherLimits()
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(secretFlagshipActive = active),
                hardwareProfile = FlagshipHyperEngine.currentProfile(),
            )
        }
        postTransientSettingsStatus(
            if (active) {
                "Flagship Overdrive AKTIF (6× Prefetch · 0ms Snap · Cache 2 GB · Network WakeLock)."
            } else {
                "Flagship Overdrive dijeda (MupaEngine standar tetap berjalan)."
            },
        )
        viewModelScope.launch {
            preferencesRepository.setSecretFlagshipActive(active)
        }
    }

    fun removeSecretFlagship() {
        FlagshipHyperEngine.removeSecretFlagship(appContext)
        syncOkHttpDispatcherLimits()
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(
                    secretFlagshipUnlocked = false,
                    secretFlagshipActive = false,
                ),
                hardwareProfile = FlagshipHyperEngine.currentProfile(),
            )
        }
        postTransientSettingsStatus("Panel Flagship Overdrive berhasil dihapus.")
        viewModelScope.launch {
            preferencesRepository.setSecretFlagshipUnlocked(unlocked = false, active = false)
        }
    }

    fun setOverdriveFlags(
        audioPrefetch: Boolean,
        zeroCrossfade: Boolean,
        searchBoost: Boolean,
        @Suppress("UNUSED_PARAMETER") networkLock: Boolean = false,
    ) {
        FlagshipHyperEngine.setOverdriveFlags(
            context = appContext,
            audioPrefetch = audioPrefetch,
            zeroCrossfade = zeroCrossfade,
            searchBoost = searchBoost,
        )
        syncOkHttpDispatcherLimits()
        _uiState.update {
            it.copy(
                preferences = it.preferences.copy(
                    overdriveAudioPrefetch = audioPrefetch,
                    overdriveZeroCrossfade = zeroCrossfade,
                    overdriveSearchBoost = searchBoost,
                ),
                hardwareProfile = FlagshipHyperEngine.currentProfile(),
            )
        }
        viewModelScope.launch {
            preferencesRepository.setOverdriveFlags(audioPrefetch, zeroCrossfade, searchBoost, false)
        }
    }

    fun optimizeHyperEngineNow() {
        viewModelScope.launch {
            if (!networkMonitor.checkCurrentlyOnline()) {
                postTransientSettingsStatus("Sedang offline · Sambungkan internet untuk menghangatkan koneksi.")
                return@launch
            }
            if (com.xeno.mupa.core.model.MupaHyperEngineConfig.effectiveDataSaverEnabled) {
                postTransientSettingsStatus("Mode Hemat Kuota aktif · Prewarm jaringan dilewati agar hemat data.")
                return@launch
            }
            _uiState.update { it.copy(settingsStatusMessage = "MupaEngine sedang mereset circuit breaker & menghangatkan jalur stream...") }
            val elapsedMs = withContext(Dispatchers.IO) {
                val t0 = android.os.SystemClock.elapsedRealtime()
                catalogAggregator.resetCircuitBreakers()
                ProviderPrewarmer.prewarm(okHttpClient)
                (android.os.SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
            }
            com.xeno.mupa.core.model.MupaHyperEngineConfig.lastWarmupMs = elapsedMs
            val profile = FlagshipHyperEngine.currentProfile()
            _uiState.update { it.copy(hardwareProfile = profile) }
            postTransientSettingsStatus(
                "MupaEngine optimal · ${ProviderPrewarmer.hostCount} host hangat ${elapsedMs} ms · ${profile.peakRefreshRateHz} Hz.",
            )
        }
    }

    fun setProfileIdentity(displayName: String, accentIndex: Int) {
        viewModelScope.launch { preferencesRepository.setProfileIdentity(displayName, accentIndex) }
    }

    fun setProfileAvatarUri(uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                    val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                    var sample = 1
                    while (maxDim / sample > 768) {
                        sample *= 2
                    }
                    val decoded = BitmapFactory.decodeByteArray(
                        rawBytes,
                        0,
                        rawBytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sample },
                    ) ?: return@runCatching null

                    // Crop persegi di tengah dan perkecil maks 512px agar ringan & tajam
                    val side = minOf(decoded.width, decoded.height)
                    val left = (decoded.width - side) / 2
                    val top = (decoded.height - side) / 2
                    val square = Bitmap.createBitmap(decoded, left, top, side, side)
                    val targetSide = side.coerceAtMost(512)
                    val finalBmp = if (side > targetSide) {
                        Bitmap.createScaledBitmap(square, targetSide, targetSide, true)
                    } else {
                        square
                    }
                    // Hapus avatar lama agar tidak menumpuk
                    appContext.filesDir.listFiles { f -> f.name.startsWith("mupa_profile_avatar_") }
                        ?.forEach { runCatching { it.delete() } }
                    val outFile = File(appContext.filesDir, "mupa_profile_avatar_${System.currentTimeMillis()}.jpg")
                    outFile.outputStream().use { out ->
                        finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    if (finalBmp !== square) finalBmp.recycle()
                    if (square !== decoded) square.recycle()
                    decoded.recycle()
                    outFile.absolutePath
                }.getOrNull()
            }
            if (savedPath != null) {
                preferencesRepository.setProfileAvatarPath(savedPath)
            }
        }
    }

    fun clearProfileAvatar() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                appContext.filesDir.listFiles { f -> f.name.startsWith("mupa_profile_avatar_") }
                    ?.forEach { runCatching { it.delete() } }
            }
            preferencesRepository.setProfileAvatarPath(null)
        }
    }

    fun toggleFollowArtist(artist: Artist) {
        viewModelScope.launch {
            // Ikuti Artis (followedArtistIds) terpisah dari Artis Disukai/Pilihan (favoriteArtistIds maks. 8) -> TANPA BATAS!
            val currentIds = _uiState.value.preferences.followedArtistIds
            val currentArtists = _uiState.value.followedArtists
            val normTarget = artist.name.trim().lowercase()
            val matchingIds = buildSet {
                if (artist.id in currentIds) add(artist.id)
                currentArtists
                    .filter { it.name.trim().equals(normTarget, ignoreCase = true) }
                    .forEach { add(it.id) }
            }
            val isCurrentlyFollowed = matchingIds.isNotEmpty()
            val updated = if (isCurrentlyFollowed) {
                currentIds - matchingIds
            } else {
                // Simpan metadata lengkap artis (nama + foto HD) ke cache disk SEBELUM menambah ID ke DataStore!
                artistRepository.rememberArtist(artist)
                currentIds + artist.id
            }
            preferencesRepository.updateFollowedArtists(updated)
        }
    }

    fun importLocalFiles(uris: List<Uri>) {
        viewModelScope.launch { localLibraryRepository.importAudioFiles(uris) }
    }

    fun importLocalFolder(treeUri: Uri) {
        viewModelScope.launch { localLibraryRepository.importAudioFolder(treeUri) }
    }

    fun rescanLocalFolders() {
        viewModelScope.launch {
            val summary = localLibraryRepository.rescanFolders()
            _uiState.update {
                it.copy(
                    settingsStatusMessage = "Pemindaian selesai: +${summary.importedCount} lagu baru.",
                )
            }
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { computeAudioCacheBytes() }
            _uiState.update { it.copy(audioCacheBytes = bytes) }
        }
    }

    fun clearAudioCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                audioCache.clearAll()
            }
            val remaining = withContext(Dispatchers.IO) { computeAudioCacheBytes() }
            _uiState.update {
                it.copy(
                    audioCacheBytes = remaining,
                    settingsStatusMessage = "Cache audio berhasil dibersihkan.",
                )
            }
        }
    }

    fun clearImageAndLyricsCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val loader = SingletonImageLoader.get(appContext)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
                UltraDynamicPaletteCache.clear()
                runSuspendCatching { lyricsCacheDao.deleteAll() }
            }
            _uiState.update {
                it.copy(settingsStatusMessage = "Cache gambar, palet UD, dan lirik dibersihkan.")
            }
        }
    }

    fun repairMissingArtworks() {
        viewModelScope.launch {
            val online = withContext(Dispatchers.IO) { networkMonitor.checkCurrentlyOnline() }
            val result = artworkSelfHealer.healAllMissingArtwork(
                allowNetworkLookup = online,
                pinOfflinePlaylistCovers = online,
            )
            val msg = when {
                result.brokenTracksFound == 0 && result.pinnedOfflineCovers > 0 ->
                    "Semua sampul sehat · ${result.pinnedOfflineCovers} sampul playlist offline disiapkan untuk mode offline."
                result.brokenTracksFound == 0 ->
                    "Semua sampul lagu di playlist, favorit, & riwayat sudah lengkap."
                result.uniqueTracksHealed > 0 ->
                    "Sampul dipulihkan: ${result.uniqueTracksHealed}/${result.brokenTracksFound} lagu (${result.totalSlotsUpdated} entri diperbarui)."
                !online ->
                    "Ditemukan ${result.brokenTracksFound} sampul hilang. Sambungkan internet sebentar lalu ketuk lagi untuk memulihkan."
                else ->
                    "Pemindaian selesai (${result.brokenTracksFound} lagu tidak memiliki sampul sumber)."
            }
            postTransientSettingsStatus(msg)
        }
    }

    fun exportBackupToUri(
        uri: Uri,
        eqPreset: EqPreset,
        eqGainsDb: List<Float>,
    ) {
        viewModelScope.launch {
            val prefs = _uiState.value.preferences
            val rawPlaylists = userPlaylistStore.playlists.value
            val rawFavoriteTracks = favoritesRepository.favorites.value
            val rawSavedCollections = userPlaylistStore.savedCollections.value
            val rawListeningEvents = listeningStatsRepository.exportPlayEventsForBackup()
            val listeningArchive = listeningStatsRepository.exportArchiveForBackup()

            // v7.0.0 Portable Backup Sanitizer: konversi path lokal privat (/mupa_offline_covers/)
            // kembali ke URL HTTPS portabel sebelum menulis JSON agar cadangan tidak pernah kehilangan art.
            val (playlists, favoriteTracks, savedCollections, listeningEvents) = withContext(Dispatchers.Default) {
                fun sanitizeTrack(tr: com.xeno.mupa.core.model.Track): com.xeno.mupa.core.model.Track {
                    val portable = offlineDownloadRepository.resolvePortableArtworkUrl(
                        trackId = tr.id,
                        currentUrl = tr.artworkUrl,
                        title = tr.title,
                        artistName = tr.artistName,
                    )
                    return if (portable != tr.artworkUrl) tr.copy(artworkUrl = portable) else tr
                }
                val cleanPlaylists = rawPlaylists.map { pl ->
                    pl.copy(tracks = pl.tracks.map(::sanitizeTrack))
                }
                val cleanFavs = rawFavoriteTracks.map(::sanitizeTrack)
                val cleanCols = rawSavedCollections.map { col ->
                    val cleanTracks = col.tracks.map(::sanitizeTrack)
                    val cleanColCover = offlineDownloadRepository.resolvePortableArtworkUrl(
                        trackId = col.id,
                        currentUrl = col.artworkUrl,
                        title = col.title,
                        artistName = col.subtitle,
                    ) ?: cleanTracks.firstNotNullOfOrNull { it.artworkUrl }
                    col.copy(artworkUrl = cleanColCover, tracks = cleanTracks)
                }
                val cleanEvents = rawListeningEvents.map { ev ->
                    val portable = offlineDownloadRepository.resolvePortableArtworkUrl(
                        trackId = ev.trackId,
                        currentUrl = ev.artworkUrl,
                        title = ev.title,
                        artistName = ev.artistName,
                    )
                    if (portable != ev.artworkUrl) ev.copy(artworkUrl = portable) else ev
                }
                Quad4(cleanPlaylists, cleanFavs, cleanCols, cleanEvents)
            }

            val payload = MupaBackupCodec.exportJson(
                preferences = prefs,
                eqPreset = eqPreset,
                eqGainsDb = eqGainsDb,
                playlists = playlists,
                favoriteTracks = favoriteTracks,
                savedCollections = savedCollections,
                listeningEvents = listeningEvents,
                listeningArchive = listeningArchive,
            )
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = appContext.contentResolver.openOutputStream(uri, "wt")
                        ?: appContext.contentResolver.openOutputStream(uri)
                        ?: error("Tidak dapat membuka berkas tujuan.")
                    stream.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
            }
            postTransientSettingsStatus(
                if (result.isSuccess) {
                    "Cadangan tersimpan (${playlists.size} playlist, ${favoriteTracks.size} favorit & pengaturan)."
                } else {
                    "Gagal menyimpan berkas cadangan: ${result.exceptionOrNull()?.localizedMessage ?: "izin berkas ditolak"}."
                },
            )
        }
    }

    fun importBackupFromUri(
        uri: Uri,
        onRestoreEq: (EqPreset, List<Float>) -> Unit,
    ) {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    }
                }.getOrNull()
            }
            if (raw.isNullOrBlank()) {
                postTransientSettingsStatus("Berkas cadangan kosong atau tidak dapat dibaca.")
                return@launch
            }
            MupaBackupCodec.importJson(raw).fold(
                onSuccess = { restored ->
                    if (restored.listeningEvents.isNotEmpty()) {
                        listeningStatsRepository.restorePlayEventsFromBackup(
                            incoming = restored.listeningEvents,
                            replaceExisting = restored.replaceExistingStats,
                            incomingArchive = restored.listeningArchive,
                        )
                    }
                    if (restored.savedCollections.isNotEmpty()) {
                        userPlaylistStore.restoreSavedCollectionsFromBackup(restored.savedCollections)
                    }
                    if (!restored.statsOnlyImport) {
                        applyRestoredBackup(restored)
                        onRestoreEq(restored.eqPreset, restored.eqGainsDb)
                        postTransientSettingsStatus(
                            "Pulih: ${restored.playlists.size} playlist, ${restored.favoriteTracks.size} favorit, ${restored.listeningEvents.size} riwayat putar.",
                        )
                    } else {
                        postTransientSettingsStatus(
                            "Statistik dengar dipulihkan (${restored.listeningEvents.size} riwayat putar).",
                        )
                        viewModelScope.launch(Dispatchers.IO) {
                            if (artworkSelfHealer.hasBrokenArtworkQuickCheck()) {
                                artworkSelfHealer.healAllMissingArtwork(
                                    allowNetworkLookup = networkMonitor.checkCurrentlyOnline(),
                                    pinOfflinePlaylistCovers = true,
                                )
                            }
                        }
                    }
                },
                onFailure = { err ->
                    postTransientSettingsStatus(err.message ?: "Berkas cadangan tidak valid.")
                },
            )
        }
    }

    fun openEditFavoriteArtists() {
        _uiState.update { it.copy(isEditingFavoriteArtists = true) }
    }

    fun closeEditFavoriteArtists() {
        _uiState.update { it.copy(isEditingFavoriteArtists = false) }
    }

    fun applyRestoredBackup(
        restored: MupaBackupCodec.RestoredBackup,
    ) {
        crystalTuningPersistJob?.cancel()
        pendingCrystalTuning = null
        viewModelScope.launch {
            val p = restored.preferences
            preferencesRepository.setGlassStyle(p.glassStyle)
            preferencesRepository.setCrystalGlassTuning(
                frostIntensity = p.crystalFrostIntensity,
                tintIntensity = p.crystalTintIntensity,
                glareProtection = p.crystalGlareProtection,
            )
            preferencesRepository.setThemePreset(p.themePreset)
            preferencesRepository.setFullPlayerStyle(p.fullPlayerStyle)
            preferencesRepository.setTopSheetStyle(p.topSheetStyle)
            preferencesRepository.setSearchRegion(p.searchRegion)
            preferencesRepository.setOledMode(p.isOledMode)
            preferencesRepository.setAuroraEnabled(p.isAuroraEnabled)
            preferencesRepository.setPerformanceMode(p.isPerformanceMode)
            preferencesRepository.setStripArtistName(p.stripArtistName)
            preferencesRepository.setCrossfadeSeconds(p.crossfadeSeconds)
            preferencesRepository.setSuperCrossfadeEnabled(p.superCrossfadeEnabled)
            preferencesRepository.setHapticEnabled(p.hapticEnabled)
            preferencesRepository.setHapticIntensity(p.hapticIntensity)
            preferencesRepository.setPlayerSwipeSensitivity(p.playerSwipeSensitivity)
            preferencesRepository.setSplashScreenEnabled(p.splashScreenEnabled)
            preferencesRepository.setDataSaverEnabled(p.dataSaverEnabled)
            preferencesRepository.setProfileIdentity(p.profileDisplayName, p.profileAccentIndex)
            preferencesRepository.setMascotEnabled(p.mascotEnabled)
            preferencesRepository.setAppIconStyle(p.appIconStyle)
            if (p.favoriteArtistIds.size >= 2) {
                preferencesRepository.setOnboardingCompleted(p.favoriteArtistIds)
            } else if (p.favoriteArtistIds.isNotEmpty()) {
                preferencesRepository.updateFavoriteArtists(p.favoriteArtistIds)
            }
            if (p.followedArtistIds.isNotEmpty()) {
                preferencesRepository.updateFollowedArtists(p.followedArtistIds)
            }
            if (restored.favoriteTracks.isNotEmpty()) {
                favoritesRepository.addFavoritesBatch(restored.favoriteTracks)
            }
            restored.playlists.forEach { pl ->
                userPlaylistStore.upsertImportedPlaylist(
                    name = pl.name,
                    tracks = pl.tracks,
                    source = pl.sourceType,
                )
            }
            // v7.0.0: Otomatis pulihkan sampul mati/hilang pada playlist offline & favorit hasil restore
            viewModelScope.launch(Dispatchers.IO) {
                if (artworkSelfHealer.hasBrokenArtworkQuickCheck()) {
                    artworkSelfHealer.healAllMissingArtwork(
                        allowNetworkLookup = networkMonitor.checkCurrentlyOnline(),
                        pinOfflinePlaylistCovers = true,
                    )
                }
            }
        }
    }

    private data class Quad4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private fun computeAudioCacheBytes(): Long {
        val dir = File(appContext.cacheDir, "mupa_audio_cache")
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
