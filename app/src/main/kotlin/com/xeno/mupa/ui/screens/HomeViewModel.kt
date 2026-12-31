package com.xeno.mupa.ui.screens

import android.graphics.Bitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaCoverCard
import com.xeno.mupa.core.designsystem.component.MupaCoverCardSkeleton
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaLogoGlyph
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSkeletonBox
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.UltraDynamicBackground
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPaletteCache
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.data.genre.localizedLabel
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.streaming.StreamingMusicSource
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import javax.inject.Inject


enum class HomeMood(val id: String, val label: String) {
    FOR_YOU("for_you", "Untukmu"),
    CHILL("chill", "Santai"),
    ENERGETIC("energetic", "Energi"),
    VIRAL("viral", "Viral"),
    FOCUS("focus", "Fokus"),
    INDIE("indie", "Indie"),
}

@Composable
internal fun HomeMood.localizedLabel(): String = when (this) {
    HomeMood.FOR_YOU -> mupaTr(id = "Untukmu", en = "For You", zh = "为你推荐")
    HomeMood.CHILL -> mupaTr(id = "Santai", en = "Chill", zh = "放松")
    HomeMood.ENERGETIC -> mupaTr(id = "Energi", en = "Energy", zh = "活力")
    HomeMood.VIRAL -> mupaTr(id = "Viral", en = "Viral", zh = "热门")
    HomeMood.FOCUS -> mupaTr(id = "Fokus", en = "Focus", zh = "专注")
    HomeMood.INDIE -> mupaTr(id = "Indie", en = "Indie", zh = "独立")
}

@Composable
internal fun com.xeno.mupa.data.offline.OfflineArtistOriginFilter.localizedLabel(): String = when (this) {
    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.ALL -> mupaTr(id = "Semua", en = "All", zh = "全部")
    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.DOWNLOADS -> mupaTr(id = "Unduhan", en = "Downloads", zh = "已下载")
    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.FOLDERS -> mupaTr(id = "Folder", en = "Folders", zh = "文件夹")
}

@Composable
internal fun localizeHomeGreeting(raw: String): String = when (raw) {
    "Selamat datang", "Welcome", "欢迎" -> mupaTr(id = "Selamat datang", en = "Welcome", zh = "欢迎")
    "Selamat pagi", "Selamat siang", "Selamat sore", "Selamat malam",
    "Good morning", "Good afternoon", "Good evening",
    "早上好", "中午好", "下午好", "晚上好",
    -> when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 4..10 -> mupaTr(id = "Selamat pagi", en = "Good morning", zh = "早上好")
        in 11..14 -> mupaTr(id = "Selamat siang", en = "Good afternoon", zh = "中午好")
        in 15..17 -> mupaTr(id = "Selamat sore", en = "Good afternoon", zh = "下午好")
        else -> mupaTr(id = "Selamat malam", en = "Good evening", zh = "晚上好")
    }
    else -> raw
}

@Composable
internal fun localizeHomeError(raw: String?): String? = when (raw) {
    "Gagal memuat beranda.", "Failed to load Home.", "加载首页失败。" -> mupaTr(
        id = "Gagal memuat beranda.",
        en = "Failed to load Home.",
        zh = "加载首页失败。",
    )
    else -> raw
}

@Composable
internal fun localizeHomeShelfTitle(shelf: Playlist): String = when {
    shelf.id == "shelf_mix_mupa" -> mupaTr(id = "Mix Offline Mupa", en = "Mupa Offline Mix", zh = "Mupa 离线混音")
    shelf.id == "shelf_offline_downloads" -> mupaTr(id = "Unduhan Offline", en = "Offline Downloads", zh = "离线下载")
    shelf.id == "shelf_local_imported" -> mupaTr(id = "Lagu Diimpor", en = "Imported Songs", zh = "已导入歌曲")
    shelf.id == "shelf_offline_favorites" -> mupaTr(id = "Favorit Offline", en = "Offline Favorites", zh = "离线收藏")
    shelf.id == "shelf_offline_top_artist" -> {
        val artistName = shelf.title
            .removePrefix("Pilihan ")
            .removePrefix("Top Pick: ")
            .removePrefix("精选 · ")
        mupaTr(id = "Pilihan $artistName", en = "Top Pick: $artistName", zh = "精选 · $artistName")
    }
    shelf.id.startsWith("shelf_taste_") -> {
        val sceneLabel = shelf.title.substringAfter(" · ", shelf.title)
        mupaTr(id = "Sesuai Seleramu · $sceneLabel", en = "Your Taste · $sceneLabel", zh = "符合口味 · $sceneLabel")
    }
    else -> shelf.title
}

@Composable
internal fun localizeHomeShelfSubtitle(shelf: Playlist): String {
    val rawSubtitle = shelf.subtitle.orEmpty()
    val countStr = Regex("\\d+").find(rawSubtitle)?.value ?: "${shelf.tracks.size}"
    return when {
        shelf.id == "shelf_mix_mupa" -> mupaTr(
            id = "$countStr lagu siap putar tanpa internet",
            en = "$countStr songs ready to play offline",
            zh = "$countStr 首歌曲可离线播放",
        )
        shelf.id == "shelf_offline_downloads" -> mupaTr(
            id = "$countStr lagu tersimpan · 0 kuota",
            en = "$countStr songs saved · 0 data used",
            zh = "已保存 $countStr 首 · 零流量",
        )
        shelf.id == "shelf_local_imported" -> mupaTr(
            id = "$countStr file audio lokal dari perangkatmu",
            en = "$countStr local audio files from your device",
            zh = "$countStr 个设备本地音频文件",
        )
        shelf.id == "shelf_offline_top_artist" -> mupaTr(
            id = "$countStr lagu offline dari artis teratasmu",
            en = "$countStr offline songs from your top artist",
            zh = "来自你最常听艺人的 $countStr 首离线歌曲",
        )
        shelf.id == "shelf_offline_favorites" -> mupaTr(
            id = "$countStr lagu kesukaanmu yang siap diputar",
            en = "$countStr favorite songs ready to play",
            zh = "$countStr 首收藏歌曲随时可播",
        )
        shelf.id.startsWith("shelf_taste_") -> {
            val tag = rawSubtitle.substringBefore(" (")
            val pct = Regex("(\\d+)%").find(rawSubtitle)?.groupValues?.get(1)
            if (pct != null) {
                mupaTr(
                    id = "$tag ($pct% di DNA seleramu)",
                    en = "$tag ($pct% of your taste DNA)",
                    zh = "$tag（占你音乐偏好 $pct%）",
                )
            } else {
                rawSubtitle
            }
        }
        else -> rawSubtitle
    }
}

enum class HomeHeroKind {
    MIX_MUPA,
    ARTIST_SPOTLIGHT,
    CONTINUE_LISTENING,
}

@Immutable
data class HomeHeroPage(
    val id: String,
    val trackId: String? = null,
    val kind: HomeHeroKind,
    val kicker: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val tracks: List<Track>,
    val initialTrackIndex: Int = 0,
    val canReshuffle: Boolean = false,
    val palette: UltraDynamicPalette? = null,
)

@Immutable
data class OfflineArtistGroup(
    val artist: Artist,
    val tracks: List<Track>,
)

@Immutable
data class HomeUiState(
    val greeting: String = "Selamat datang",
    val activeSource: AudioSourceType = AudioSourceType.STREAMING,
    val selectedMood: HomeMood = HomeMood.FOR_YOU,
    val mixHero: Playlist? = null,
    val artistSpotlight: HomeHeroPage? = null,
    val recentlyPlayedTracks: List<Track> = emptyList(),
    val onRepeatTracks: List<Track> = emptyList(),
    val shelves: List<Playlist> = emptyList(),
    val relatedArtists: List<Artist> = emptyList(),
    val offlineArtists: List<OfflineArtistGroup> = emptyList(),
    val allOfflinePlayableTracks: List<Track> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val errorMessage: String? = null,
    val mixSeed: Int = 0,
    val refreshNonce: Int = 0,
    val favoriteTrackIds: Set<String> = emptySet(),
    val favoriteMatchKeys: Set<String> = emptySet(),
    val offlineTrackIds: Set<String> = emptySet(),
    val userPlaylists: List<com.xeno.mupa.data.playlists.MupaUserPlaylist> = emptyList(),
    val spotifyRecentlyPlayed: List<Track> = emptyList(),
    val spotifyTopTracks: List<Track> = emptyList(),
    val dailyMixes: List<com.xeno.mupa.data.mix.DailyMix> = emptyList(),
    /** Id mix yang sedang disegarkan. */
    val refreshingMixId: String? = null,
    /** Lagu di antrean unduhan. */
    val downloads: Map<String, com.xeno.mupa.data.offline.DownloadStatus> = emptyMap(),
)

/**
 * Enam lagu di grid Beranda: riwayat terbaru dulu, termasuk lagu yang sedang diputar, supaya grid langsung berubah
 * begitu lagu berganti. Hanya lagu pengisi yang tidak boleh sama dengan [heroTracks].
 */
internal fun quickAccessTracks(state: HomeUiState, heroTracks: List<Track>): List<Track> {
    fun key(track: Track) = com.xeno.mupa.core.model.SmartQueueFilter.canonicalTrackKey(track, preserveOfficialVariants = true)
    val recent = state.recentlyPlayedTracks.distinctBy(::key)
    if (recent.size >= QUICK_ACCESS_COUNT) return recent.take(QUICK_ACCESS_COUNT)
    val heroKeys = heroTracks.mapTo(HashSet(), ::key)
    val fillers = sequence {
        yieldAll(state.onRepeatTracks)
        state.mixHero?.let { yieldAll(it.tracks) }
        state.shelves.forEach { yieldAll(it.tracks) }
        yieldAll(state.allOfflinePlayableTracks)
    }.filter { key(it) !in heroKeys }
    return (recent.asSequence() + fillers).distinctBy(::key).take(QUICK_ACCESS_COUNT).toList()
}

private const val QUICK_ACCESS_COUNT = 6

private fun ListeningStatsSnapshot.cloudRecent(): List<Track> =
    recentlyPlayed.filter { it.sourceType == AudioSourceType.STREAMING }.take(12)

private fun ListeningStatsSnapshot.localRecent(offlineIds: Set<String>): List<Track> =
    recentlyPlayed.filter { it.sourceType == AudioSourceType.LOCAL || it.id in offlineIds }.take(12)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val musicSource: MusicSource,
    private val artistRepository: ArtistRepository,
    private val preferencesRepository: PreferencesRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val offlineDownloadRepository: OfflineDownloadRepository,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val networkMonitor: NetworkConnectivityMonitor,
    private val favoritesRepository: com.xeno.mupa.data.favorites.FavoritesRepository,
    private val userPlaylistStore: com.xeno.mupa.data.playlists.UserPlaylistStore,
    private val spotifyPersonalRepository: com.xeno.mupa.data.spotify.MupaSpotifyPersonalRepository,
    private val brainEngine: com.xeno.mupa.data.brain.MupaBrainEngine,
    private val dailyMixRepository: com.xeno.mupa.data.mix.DailyMixRepository,
) : ViewModel() {

    private val initialSlot = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 3

    private val _uiState = MutableStateFlow(
        HomeUiState(
            greeting = computeGreeting(),
            isOffline = !networkMonitor.checkCurrentlyOnline(),
            refreshNonce = initialSlot,
            // Riwayat singkat sudah ada sejak frame pertama, jadi grid tidak muncul belakangan.
            recentlyPlayedTracks = listeningStatsRepository.stats.value.cloudRecent(),
        ),
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val today = MutableStateFlow(java.time.LocalDate.now())

    /** Kartu "Hari ini, dulu"; null bila tidak ada kenangan atau sudah ditutup hari ini. */
    val dayMemory: StateFlow<com.xeno.mupa.data.stats.DayMemory?> =
        combine(listeningStatsRepository.stats, today, com.xeno.mupa.data.stats.DayMemoryCardPrefs.hiddenDay) { stats, day, hidden ->
            if (hidden == day.toEpochDay()) null else com.xeno.mupa.data.stats.findDayMemory(stats.days, day)
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000L), null)

    private var latestSeeds: Set<String> = emptySet()
    private var latestSource: AudioSourceType = AudioSourceType.STREAMING
    private var loadJob: Job? = null
    private var offlineBuildJob: Job? = null
    private var cachedStreamingHero: Playlist? = null
    private var cachedStreamingSpotlight: HomeHeroPage? = null
    private var cachedStreamingShelves: List<Playlist> = emptyList()
    private var cachedStreamingRelatedArtists: List<Artist> = emptyList()
    private var cachedStreamingRecent: List<Track> = emptyList()
    private var cachedStreamingRepeat: List<Track> = emptyList()

    private data class CachedLocalHomeSnapshot(
        val mixHero: Playlist?,
        val shelves: List<Playlist>,
        val offlineArtists: List<OfflineArtistGroup>,
        val allOfflinePlayableTracks: List<Track>,
        val recentlyPlayed: List<Track>,
        val onRepeat: List<Track>,
    )

    @Volatile
    private var cachedLocalSnapshot: CachedLocalHomeSnapshot? = null
    private val artistSplitRegex = Regex("""(?i)\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|×|;)\s*""")
    private val ignoredArtistTokens = setOf("", "unknown", "<unknown>", "artis tidak diketahui", "unknown artist", "various artists")

    init {
        viewModelScope.launch {
            brainEngine.ensureInitialized()
            combine(dailyMixRepository.mixes, dailyMixRepository.refreshing) { mixes, refreshing -> mixes to refreshing }
                .collect { (mixes, refreshing) -> _uiState.update { it.copy(dailyMixes = mixes, refreshingMixId = refreshing) } }
        }
        viewModelScope.launch {
            // Persentase tiap lagu berubah terus; Beranda hanya perlu tahu lagu mana dan statusnya.
            offlineDownloadRepository.activeDownloads
                .map { items -> items.associate { it.track.id to it.status } }
                .distinctUntilChanged()
                .collect { downloads -> _uiState.update { it.copy(downloads = downloads) } }
        }
        viewModelScope.launch {
            combine(
                favoritesRepository.favoriteIds,
                favoritesRepository.favoriteMatchKeys,
                offlineDownloadRepository.offlineTrackIds,
                userPlaylistStore.playlists,
            ) { favs, favKeys, offIds, pls -> arrayOf<Any>(favs, favKeys, offIds, pls) }.collect { arr ->
                @Suppress("UNCHECKED_CAST")
                val favs = arr[0] as Set<String>
                @Suppress("UNCHECKED_CAST")
                val favKeys = arr[1] as Set<String>
                @Suppress("UNCHECKED_CAST")
                val offIds = arr[2] as Set<String>
                @Suppress("UNCHECKED_CAST")
                val pls = arr[3] as List<com.xeno.mupa.data.playlists.MupaUserPlaylist>
                _uiState.update {
                    it.copy(
                        favoriteTrackIds = favs,
                        favoriteMatchKeys = favKeys,
                        offlineTrackIds = offIds,
                        userPlaylists = pls,
                    )
                }
            }
        }
        viewModelScope.launch {
            spotifyPersonalRepository.snapshot.collect { spSnap ->
                _uiState.update {
                    it.copy(
                        spotifyRecentlyPlayed = spSnap.recentlyPlayed,
                        spotifyTopTracks = spSnap.topTracks,
                    )
                }
            }
        }
        viewModelScope.launch {
            com.xeno.mupa.data.spotify.MupaSpotifyAuthStore.state.collect { auth ->
                if (auth.isSignedIn && !auth.isTokenExpired && latestSource == AudioSourceType.STREAMING && !_uiState.value.isOffline) {
                    spotifyPersonalRepository.refreshIfStale(force = false)
                } else if (!auth.isSignedIn) {
                    spotifyPersonalRepository.clearCache()
                }
            }
        }
        var homeOfflineDebounceJob: Job? = null
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                homeOfflineDebounceJob?.cancel()
                if (!online) {
                    homeOfflineDebounceJob = viewModelScope.launch {
                        kotlinx.coroutines.delay(650L)
                        if (!networkMonitor.checkCurrentlyOnline()) {
                            _uiState.update { it.copy(isOffline = true) }
                        }
                    }
                } else {
                    val wasOffline = _uiState.value.isOffline
                    _uiState.update { it.copy(isOffline = false) }
                    if (wasOffline && _uiState.value.activeSource == AudioSourceType.STREAMING &&
                        (_uiState.value.shelves.isEmpty() || _uiState.value.errorMessage != null)
                    ) {
                        val state = _uiState.value
                        loadShelves(
                            seedIds = latestSeeds,
                            source = AudioSourceType.STREAMING,
                            seed = state.mixSeed,
                            mood = state.selectedMood,
                            refreshNonce = state.refreshNonce,
                            forceRefresh = false,
                            keepExistingContent = false,
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            combine(
                listeningStatsRepository.stats,
                localLibraryRepository.localTracksFlow,
                offlineDownloadRepository.offlineTracks,
            ) { stats, localTracks, offlineTracks ->
                Triple(stats, localTracks, offlineTracks)
            }.flowOn(kotlinx.coroutines.Dispatchers.Default).collect { (stats, localTracks, offlineTracks) ->
                val computed = withContext(Dispatchers.Default) {
                    val offlineIds = offlineTracks.mapTo(HashSet()) { it.id }
                    val localRecent = stats.localRecent(offlineIds)
                    val cloudRecent = stats.cloudRecent()
                    val localTopFromStats = stats.topTracks
                        .map { it.track }
                        .filter { it.sourceType == AudioSourceType.LOCAL || it.id in offlineIds }
                    val localTop = localTracks
                        .filter { it.playCount > 0 }
                        .sortedByDescending { it.playCount }
                        .take(12)
                    val localRepeat = (localTopFromStats + localTop).distinctBy { it.id }.take(12)
                    val cloudRepeat = stats.topTracks
                        .map { it.track }
                        .filter { it.sourceType == AudioSourceType.STREAMING }
                        .take(12)
                    val localBuilt = computeSmartOfflineSnapshot(
                        localTracks = localTracks,
                        offlineTracks = offlineTracks,
                        seed = _uiState.value.mixSeed,
                        recent = localRecent,
                        repeat = localRepeat,
                    )
                    Triple(cloudRecent to cloudRepeat, localBuilt, Unit)
                }
                val (cloudPair, localBuilt, _) = computed
                cachedStreamingRecent = cloudPair.first
                cachedStreamingRepeat = cloudPair.second
                cachedLocalSnapshot = localBuilt
                if (latestSource == AudioSourceType.LOCAL) {
                    _uiState.update {
                        it.copy(
                            greeting = computeGreeting(),
                            activeSource = AudioSourceType.LOCAL,
                            mixHero = localBuilt.mixHero,
                            shelves = localBuilt.shelves,
                            relatedArtists = emptyList(),
                            offlineArtists = localBuilt.offlineArtists,
                            allOfflinePlayableTracks = localBuilt.allOfflinePlayableTracks,
                            recentlyPlayedTracks = localBuilt.recentlyPlayed,
                            onRepeatTracks = localBuilt.onRepeat,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            recentlyPlayedTracks = cloudPair.first,
                            onRepeatTracks = cloudPair.second,
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            preferencesRepository.userPreferences
                .map { it.favoriteArtistIds to it.activeSource }
                .distinctUntilChanged()
                .collect { (seeds, source) ->
                    latestSeeds = seeds
                    latestSource = source
                    val state = _uiState.value
                    if (source == AudioSourceType.LOCAL) {
                        loadJob?.cancel()
                        val snap = cachedLocalSnapshot
                        if (snap != null) {
                            // 0 ms single atomic snapshot swap (0 intermediate recomposition waves!)
                            _uiState.update {
                                it.copy(
                                    greeting = computeGreeting(),
                                    activeSource = AudioSourceType.LOCAL,
                                    mixHero = snap.mixHero,
                                    shelves = snap.shelves,
                                    relatedArtists = emptyList(),
                                    offlineArtists = snap.offlineArtists,
                                    allOfflinePlayableTracks = snap.allOfflinePlayableTracks,
                                    recentlyPlayedTracks = snap.recentlyPlayed,
                                    onRepeatTracks = snap.onRepeat,
                                    isLoading = false,
                                    isRefreshing = false,
                                    errorMessage = null,
                                )
                            }
                        } else {
                            buildSmartOfflineHome(
                                localLibraryRepository.getAllLocalTracks(),
                                offlineDownloadRepository.offlineTracks.value,
                                state.mixSeed,
                            )
                        }
                    } else {
                        // Pulihkan snapshot Cloud instan dalam 1 atomic update (0 ms, tanpa flash skeleton)
                        val hasCachedCloud = cachedStreamingHero != null || cachedStreamingShelves.isNotEmpty()
                        if (hasCachedCloud && state.activeSource == AudioSourceType.LOCAL) {
                            _uiState.update {
                                it.copy(
                                    greeting = computeGreeting(),
                                    activeSource = AudioSourceType.STREAMING,
                                    mixHero = cachedStreamingHero,
                                    artistSpotlight = cachedStreamingSpotlight,
                                    shelves = cachedStreamingShelves,
                                    relatedArtists = cachedStreamingRelatedArtists,
                                    recentlyPlayedTracks = cachedStreamingRecent.ifEmpty { it.recentlyPlayedTracks },
                                    onRepeatTracks = cachedStreamingRepeat.ifEmpty { it.onRepeatTracks },
                                    isOffline = !networkMonitor.checkCurrentlyOnline(),
                                    isLoading = false,
                                    isRefreshing = false,
                                    errorMessage = null,
                                )
                            }
                        } else {
                            loadShelves(
                                seedIds = seeds,
                                source = source,
                                seed = state.mixSeed,
                                mood = state.selectedMood,
                                refreshNonce = state.refreshNonce,
                                forceRefresh = false,
                                keepExistingContent = hasCachedCloud,
                            )
                        }
                    }
                }
        }
    }

    private fun computeSmartOfflineSnapshot(
        localTracks: List<Track>,
        offlineTracks: List<Track>,
        seed: Int,
        recent: List<Track>,
        repeat: List<Track>,
    ): CachedLocalHomeSnapshot {
        val combined = (offlineTracks + localTracks).distinctBy { it.id }
        val heroPool = buildList {
            val maxLen = maxOf(offlineTracks.size, localTracks.size)
            for (i in 0 until maxLen) {
                if (i < offlineTracks.size) add(offlineTracks[i])
                if (i < localTracks.size) add(localTracks[i])
            }
        }.distinctBy { it.id }.let { list ->
            if (seed > 0 && list.size > 1) {
                val shift = seed % list.size
                list.drop(shift) + list.take(shift)
            } else {
                list
            }
        }

        val mixHero = if (heroPool.isNotEmpty()) {
            Playlist(
                id = "shelf_mix_mupa",
                title = mupaText(id = "Mix Offline Mupa", en = "Mupa Offline Mix", zh = "Mupa 离线混音"),
                subtitle = mupaText(
                    id = "${heroPool.size} lagu siap putar tanpa internet",
                    en = "${heroPool.size} songs ready to play offline",
                    zh = "${heroPool.size} 首歌曲可离线播放",
                ),
                tracks = heroPool.take(24),
                isSystemGenerated = true,
            )
        } else {
            null
        }

        val artistBuckets = LinkedHashMap<String, Pair<String, MutableList<Track>>>()
        for (track in combined) {
            val rawArtists = track.artistName
                .split(artistSplitRegex)
                .map { it.trim() }
                .filter { it.lowercase() !in ignoredArtistTokens }
            val namesToUse = rawArtists.ifEmpty {
                val clean = track.artistName.trim()
                if (clean.lowercase() !in ignoredArtistTokens) listOf(clean) else emptyList()
            }
            for (name in namesToUse) {
                val key = name.lowercase()
                val existing = artistBuckets[key]
                if (existing == null) {
                    artistBuckets[key] = name to mutableListOf(track)
                } else if (existing.second.none { it.id == track.id }) {
                    existing.second.add(track)
                }
            }
        }
        val smartOfflineArtists = artistBuckets.values
            .sortedWith(
                compareByDescending<Pair<String, MutableList<Track>>> { (_, trks) ->
                    trks.sumOf { it.playCount } * 3 + trks.size * 2
                }.thenBy { it.first.lowercase() },
            )
            .take(24)
            .map { (displayName, trks) ->
                OfflineArtistGroup(
                    artist = Artist(
                        id = "off_art_${displayName.lowercase().hashCode()}",
                        name = displayName,
                        artworkUrl = trks.firstNotNullOfOrNull { it.artworkUrl },
                        sourceType = AudioSourceType.LOCAL,
                    ),
                    tracks = trks.toList(),
                )
            }

        val shelves = buildList {
            if (offlineTracks.isNotEmpty()) {
                add(
                    Playlist(
                        id = "shelf_offline_downloads",
                        title = mupaText(id = "Unduhan Offline", en = "Offline Downloads", zh = "离线下载"),
                        subtitle = mupaText(
                            id = "${offlineTracks.size} lagu tersimpan · 0 kuota",
                            en = "${offlineTracks.size} songs saved · 0 data used",
                            zh = "已保存 ${offlineTracks.size} 首 · 零流量",
                        ),
                        tracks = offlineTracks.take(20),
                        isSystemGenerated = true,
                    ),
                )
            }
            if (localTracks.isNotEmpty()) {
                val newestImported = localTracks.sortedByDescending { it.dateAddedEpochMs }
                add(
                    Playlist(
                        id = "shelf_local_imported",
                        title = mupaText(id = "Lagu Diimpor", en = "Imported Songs", zh = "已导入歌曲"),
                        subtitle = mupaText(
                            id = "${localTracks.size} file audio lokal dari perangkatmu",
                            en = "${localTracks.size} local audio files from your device",
                            zh = "${localTracks.size} 个设备本地音频文件",
                        ),
                        tracks = newestImported.take(20),
                        isSystemGenerated = true,
                    ),
                )
            }
            val topLocalArtist = smartOfflineArtists.firstOrNull { it.tracks.size >= 2 }
            if (topLocalArtist != null) {
                add(
                    Playlist(
                        id = "shelf_offline_top_artist",
                        title = mupaText(
                            id = "Pilihan ${topLocalArtist.artist.name}",
                            en = "Top Pick: ${topLocalArtist.artist.name}",
                            zh = "精选 · ${topLocalArtist.artist.name}",
                        ),
                        subtitle = mupaText(
                            id = "${topLocalArtist.tracks.size} lagu offline dari artis teratasmu",
                            en = "${topLocalArtist.tracks.size} offline songs from your top artist",
                            zh = "来自你最常听艺人的 ${topLocalArtist.tracks.size} 首离线歌曲",
                        ),
                        tracks = topLocalArtist.tracks.take(15),
                        isSystemGenerated = true,
                    ),
                )
            }
            val favOffline = combined.filter { it.isFavorite }
            if (favOffline.isNotEmpty()) {
                add(
                    Playlist(
                        id = "shelf_offline_favorites",
                        title = mupaText(id = "Favorit Offline", en = "Offline Favorites", zh = "离线收藏"),
                        subtitle = mupaText(
                            id = "${favOffline.size} lagu kesukaanmu yang siap diputar",
                            en = "${favOffline.size} favorite songs ready to play",
                            zh = "${favOffline.size} 首收藏歌曲随时可播",
                        ),
                        tracks = favOffline.take(20),
                        isSystemGenerated = true,
                    ),
                )
            }
        }
        return CachedLocalHomeSnapshot(
            mixHero = mixHero,
            shelves = shelves,
            offlineArtists = smartOfflineArtists,
            allOfflinePlayableTracks = combined,
            recentlyPlayed = recent,
            onRepeat = repeat,
        )
    }

    /**
     * Meracik Beranda Mode Offline / Lokal di Dispatchers.Default (0 ms blokir Main UI Thread!):
     */
    private fun buildSmartOfflineHome(
        localTracks: List<Track>,
        offlineTracks: List<Track>,
        seed: Int,
    ) {
        loadJob?.cancel()
        offlineBuildJob?.cancel()
        offlineBuildJob = viewModelScope.launch {
            val built = withContext(Dispatchers.Default) {
                computeSmartOfflineSnapshot(
                    localTracks = localTracks,
                    offlineTracks = offlineTracks,
                    seed = seed,
                    recent = cachedLocalSnapshot?.recentlyPlayed
                        ?: listeningStatsRepository.stats.value.localRecent(offlineTracks.mapTo(HashSet()) { it.id }),
                    repeat = cachedLocalSnapshot?.onRepeat ?: _uiState.value.onRepeatTracks,
                )
            }
            cachedLocalSnapshot = built
            if (latestSource != AudioSourceType.LOCAL) return@launch
            _uiState.update {
                it.copy(
                    greeting = computeGreeting(),
                    activeSource = AudioSourceType.LOCAL,
                    mixHero = built.mixHero,
                    shelves = built.shelves,
                    relatedArtists = emptyList(),
                    offlineArtists = built.offlineArtists,
                    allOfflinePlayableTracks = built.allOfflinePlayableTracks,
                    recentlyPlayedTracks = built.recentlyPlayed,
                    onRepeatTracks = built.onRepeat,
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = null,
                )
            }
        }
    }

    fun selectMood(mood: HomeMood) {
        val current = _uiState.value
        if (current.selectedMood == mood && current.shelves.isNotEmpty()) return
        _uiState.update { it.copy(selectedMood = mood) }
        loadShelves(
            seedIds = latestSeeds,
            source = latestSource,
            seed = current.mixSeed,
            mood = mood,
            refreshNonce = current.refreshNonce,
            forceRefresh = false,
            keepExistingContent = true,
        )
    }

    fun refreshRecommendations() {
        val current = _uiState.value
        val nextNonce = current.refreshNonce + 1
        _uiState.update { it.copy(refreshNonce = nextNonce) }
        loadShelves(
            seedIds = latestSeeds,
            source = latestSource,
            seed = current.mixSeed + 1,
            mood = current.selectedMood,
            refreshNonce = nextNonce,
            forceRefresh = true,
            keepExistingContent = true,
        )
    }

    fun reshuffleMix() {
        val nextSeed = _uiState.value.mixSeed + 1
        _uiState.update { state ->
            val currentHero = state.mixHero
            val rotatedHero = if (currentHero != null && currentHero.tracks.size > 1) {
                val shift = nextSeed % currentHero.tracks.size
                currentHero.copy(tracks = currentHero.tracks.drop(shift) + currentHero.tracks.take(shift))
            } else {
                currentHero
            }
            state.copy(mixSeed = nextSeed, mixHero = rotatedHero)
        }
    }

    fun retry() {
        val state = _uiState.value
        loadShelves(
            seedIds = latestSeeds,
            source = latestSource,
            seed = state.mixSeed,
            mood = state.selectedMood,
            refreshNonce = state.refreshNonce,
            forceRefresh = true,
            keepExistingContent = false,
        )
    }

    fun onHomeShown() {
        dailyMixRepository.onHomeShown()
        today.value = java.time.LocalDate.now()
    }

    val listeningStats: StateFlow<ListeningStatsSnapshot> = listeningStatsRepository.stats

    fun onMixOpened(id: String) = dailyMixRepository.onOpened(id)

    fun onMixClosed() = dailyMixRepository.onClosed()

    fun refreshMix(id: String) = dailyMixRepository.refresh(id)

    fun saveMix(name: String, tracks: List<Track>) {
        viewModelScope.launch(Dispatchers.IO) {
            userPlaylistStore.createPlaylistWithTracks(name, AudioSourceType.STREAMING, tracks)
        }
    }

    fun downloadTracks(tracks: List<Track>) = offlineDownloadRepository.downloadTracks(tracks)

    fun toggleFavoriteTrack(track: Track) {
        favoritesRepository.toggleFavorite(track)
    }

    fun toggleDownloadTrack(track: Track) {
        viewModelScope.launch(Dispatchers.IO) {
            if (track.id in _uiState.value.offlineTrackIds) {
                offlineDownloadRepository.deleteDownload(track.id)
            } else {
                offlineDownloadRepository.downloadTrack(track)
            }
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        userPlaylistStore.addTrackToPlaylist(playlistId, track)
    }

    fun createPlaylistWithTrack(name: String, track: Track) {
        // v5.7.0 Fix: hormati activeSource saat ini agar lagu Unduhan di Mode Offline tetap masuk Playlist Offline (LOCAL)!
        val targetSource = _uiState.value.activeSource
        userPlaylistStore.createPlaylistWithTracks(name, targetSource, listOf(track))
    }

    fun createOfflinePlaylist(name: String, tracks: List<Track>) {
        userPlaylistStore.createPlaylistWithTracks(name, AudioSourceType.LOCAL, tracks)
    }

    private fun loadShelves(
        seedIds: Set<String>,
        source: AudioSourceType,
        seed: Int,
        mood: HomeMood,
        refreshNonce: Int,
        forceRefresh: Boolean,
        keepExistingContent: Boolean,
    ) {
        if (source == AudioSourceType.STREAMING && !networkMonitor.checkCurrentlyOnline()) {
            loadJob?.cancel()
            _uiState.update {
                it.copy(
                    greeting = computeGreeting(),
                    activeSource = source,
                    selectedMood = mood,
                    isLoading = false,
                    isRefreshing = false,
                    isOffline = true,
                    errorMessage = null,
                )
            }
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !keepExistingContent || it.shelves.isEmpty(),
                    isRefreshing = keepExistingContent && it.shelves.isNotEmpty(),
                    activeSource = source,
                    selectedMood = mood,
                    errorMessage = null,
                )
            }
            val favoriteArtists = artistRepository.getArtistsByIds(seedIds).getOrDefault(emptyList())
            val dynamicResult = if (musicSource is StreamingMusicSource) {
                musicSource.getDynamicHomeRecommendations(
                    seedArtistIds = seedIds,
                    source = source,
                    moodId = mood.id,
                    refreshNonce = refreshNonce,
                    forceRefresh = forceRefresh,
                )
            } else {
                musicSource.getHomeRecommendations(seedIds, source)
                    .map { StreamingMusicSource.DynamicHomeBundle(playlists = it) }
            }

            dynamicResult
                .onSuccess { bundle ->
                    val raw = bundle.playlists
                    val rawHero = raw.firstOrNull { it.id == "shelf_mix_mupa" }
                    val adjustedHero = if (rawHero != null && seed > 0 && rawHero.tracks.size > 1) {
                        val shift = seed % rawHero.tracks.size
                        rawHero.copy(tracks = rawHero.tracks.drop(shift) + rawHero.tracks.take(shift))
                    } else {
                        rawHero
                    }?.let { hero ->
                        val rerankedHero = brainEngine.rerankTracks(
                            tracks = hero.tracks,
                            surface = com.xeno.mupa.data.brain.MupaBrainSurface.HOME_PICKS,
                        )
                        hero.copy(tracks = rerankedHero.ifEmpty { hero.tracks })
                    }
                    // Mupa v3.6.0: Rak adaptif berbasis Taste Profile on-device ("Sesuai Seleramu · [Top Genre]")
                    val taste = listeningStatsRepository.stats.value.tasteProfile
                    val topTaste = taste.topGenres.firstOrNull()
                    val tasteShelf = if (source == AudioSourceType.STREAMING && topTaste != null && mood == HomeMood.FOR_YOU) {
                        val tasteTracks = runSuspendCatching {
                            val shownElsewhere = raw.flatMapTo(HashSet()) { shelf -> shelf.tracks.map { it.id } }
                            val rawTaste = if (musicSource is StreamingMusicSource) {
                                musicSource.getTracksForTaste(topTaste.scene, taste.topGenreArtists).filterNot { it.id in shownElsewhere }
                            } else {
                                musicSource.searchTracks(topTaste.scene.searchQuery, AudioSourceType.STREAMING).getOrDefault(emptyList())
                            }
                            brainEngine.rerankTracks(
                                tracks = rawTaste,
                                surface = com.xeno.mupa.data.brain.MupaBrainSurface.DISCOVER,
                            ).take(14)
                        }.getOrDefault(emptyList())
                        if (tasteTracks.size >= 3) {
                            Playlist(
                                id = "shelf_taste_${topTaste.scene.name.lowercase()}",
                                title = mupaText(
                                    id = "Sesuai Seleramu · ${topTaste.scene.localizedLabel}",
                                    en = "Your Taste · ${topTaste.scene.localizedLabel}",
                                    zh = "符合口味 · ${topTaste.scene.localizedLabel}",
                                ),
                                subtitle = mupaText(
                                    id = "${topTaste.scene.tag} (${topTaste.percentage}% di DNA seleramu)",
                                    en = "${topTaste.scene.tag} (${topTaste.percentage}% of your taste DNA)",
                                    zh = "${topTaste.scene.tag}（占你音乐偏好 ${topTaste.percentage}%）",
                                ),
                                tracks = tasteTracks,
                                isSystemGenerated = true,
                            )
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                    // Hingga 6 shelf dinamis di bawah Hero (mendukung Beranda Lokal yang kaya & bisa di-scroll)
                    val nonHeroShelves = buildList {
                        tasteShelf?.let { add(it) }
                        raw.filterNot { it.id == "shelf_mix_mupa" }
                            .filter { it.tracks.isNotEmpty() }
                            .forEach { add(it) }
                    }.take(6)

                    val allPool = buildList {
                        adjustedHero?.tracks?.let { addAll(it) }
                        nonHeroShelves.forEach { addAll(it.tracks) }
                    }.distinctBy { it.id }

                    val spotlight = buildDailyArtistSpotlight(favoriteArtists, allPool)
                    val related = if (source == AudioSourceType.STREAMING) bundle.relatedArtists else emptyList()
                    if (source == AudioSourceType.STREAMING) {
                        cachedStreamingHero = adjustedHero
                        cachedStreamingSpotlight = spotlight
                        cachedStreamingShelves = nonHeroShelves
                        cachedStreamingRelatedArtists = related
                    }

                    _uiState.update {
                        it.copy(
                            greeting = computeGreeting(),
                            activeSource = source,
                            selectedMood = mood,
                            mixHero = adjustedHero,
                            artistSpotlight = spotlight,
                            shelves = nonHeroShelves,
                            relatedArtists = related,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            activeSource = source,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = err.message ?: mupaText(
                                id = "Gagal memuat beranda.",
                                en = "Failed to load Home.",
                                zh = "加载首页失败。",
                            ),
                        )
                    }
                }
        }
    }

    private fun buildDailyArtistSpotlight(
        favoriteArtists: List<Artist>,
        pool: List<Track>,
    ): HomeHeroPage? {
        if (favoriteArtists.isEmpty() || pool.isEmpty()) return null
        val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val spotlightArtist = favoriteArtists[dayOfYear % favoriteArtists.size]
        val matchingTracks = pool.filter {
            it.artistName.contains(spotlightArtist.name, ignoreCase = true)
        }
        val tracks = matchingTracks.ifEmpty { pool.take(8) }
        if (tracks.isEmpty()) return null
        return HomeHeroPage(
            id = "hero_artist_${spotlightArtist.id}",
            kind = HomeHeroKind.ARTIST_SPOTLIGHT,
            kicker = mupaText(id = "SOROTAN ARTIS", en = "ARTIST SPOTLIGHT", zh = "艺人精选"),
            title = spotlightArtist.name,
            subtitle = mupaText(
                id = "${tracks.size} lagu pilihan · Bergilir harian dari artis favoritmu",
                en = "${tracks.size} picked songs · Rotates daily from your favorite artists",
                zh = "${tracks.size} 首精选歌曲 · 每日从你关注的艺人中轮换",
            ),
            artworkUrl = spotlightArtist.artworkUrl ?: tracks.firstOrNull()?.artworkUrl,
            tracks = tracks,
            canReshuffle = false,
        )
    }

    private fun computeGreeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 4..10 -> mupaText(id = "Selamat pagi", en = "Good morning", zh = "早上好")
            in 11..14 -> mupaText(id = "Selamat siang", en = "Good afternoon", zh = "中午好")
            in 15..17 -> mupaText(id = "Selamat sore", en = "Good afternoon", zh = "下午好")
            else -> mupaText(id = "Selamat malam", en = "Good evening", zh = "晚上好")
        }
    }
}
