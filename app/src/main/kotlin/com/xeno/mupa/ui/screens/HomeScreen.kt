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
import com.xeno.mupa.data.streaming.StreamingMusicSource
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
private fun HomeMood.localizedLabel(): String = when (this) {
    HomeMood.FOR_YOU -> mupaTr(id = "Untukmu", en = "For You", zh = "为你推荐")
    HomeMood.CHILL -> mupaTr(id = "Santai", en = "Chill", zh = "放松")
    HomeMood.ENERGETIC -> mupaTr(id = "Energi", en = "Energy", zh = "活力")
    HomeMood.VIRAL -> mupaTr(id = "Viral", en = "Viral", zh = "热门")
    HomeMood.FOCUS -> mupaTr(id = "Fokus", en = "Focus", zh = "专注")
    HomeMood.INDIE -> mupaTr(id = "Indie", en = "Indie", zh = "独立")
}

@Composable
private fun com.xeno.mupa.data.offline.OfflineArtistOriginFilter.localizedLabel(): String = when (this) {
    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.ALL -> mupaTr(id = "Semua", en = "All", zh = "全部")
    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.DOWNLOADS -> mupaTr(id = "Unduhan", en = "Downloads", zh = "已下载")
    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.FOLDERS -> mupaTr(id = "Folder", en = "Folders", zh = "文件夹")
}

@Composable
private fun localizeHomeGreeting(raw: String): String = when (raw) {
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
private fun localizeHomeError(raw: String?): String? = when (raw) {
    "Gagal memuat beranda.", "Failed to load Home.", "加载首页失败。" -> mupaTr(
        id = "Gagal memuat beranda.",
        en = "Failed to load Home.",
        zh = "加载首页失败。",
    )
    else -> raw
}

@Composable
private fun localizeHomeShelfTitle(shelf: Playlist): String = when {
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
private fun localizeHomeShelfSubtitle(shelf: Playlist): String {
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
    val dailyMixes: List<com.xeno.mupa.data.brain.MupaDailyMixCluster> = emptyList(),
)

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
) : ViewModel() {

    private val initialSlot = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 3

    private val _uiState = MutableStateFlow(
        HomeUiState(
            greeting = computeGreeting(),
            isOffline = !networkMonitor.checkCurrentlyOnline(),
            refreshNonce = initialSlot,
        ),
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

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
            brainEngine.dailyMixes.collect { mixes ->
                _uiState.update { it.copy(dailyMixes = mixes) }
            }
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
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                val wasOffline = _uiState.value.isOffline
                _uiState.update { it.copy(isOffline = !online) }
                if (online && wasOffline && _uiState.value.activeSource == AudioSourceType.STREAMING &&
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
                    val localRecent = stats.recentlyPlayed
                        .filter { it.sourceType == AudioSourceType.LOCAL || it.id in offlineIds }
                        .take(12)
                    val cloudRecent = stats.recentlyPlayed
                        .filter { it.sourceType == AudioSourceType.STREAMING }
                        .take(12)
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
                    recent = cachedLocalSnapshot?.recentlyPlayed ?: _uiState.value.recentlyPlayedTracks,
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
                    val topTaste = listeningStatsRepository.stats.value.tasteProfile.topGenres.firstOrNull()
                    val tasteShelf = if (source == AudioSourceType.STREAMING && topTaste != null && mood == HomeMood.FOR_YOU) {
                        val tasteTracks = runCatching {
                            val rawTaste = musicSource.searchTracks(topTaste.scene.searchQuery, AudioSourceType.STREAMING)
                                .getOrDefault(emptyList())
                                .take(18)
                            brainEngine.rerankTracks(
                                tracks = rawTaste,
                                surface = com.xeno.mupa.data.brain.MupaBrainSurface.DISCOVER,
                            ).take(14)
                        }.getOrDefault(emptyList())
                        if (tasteTracks.size >= 3) {
                            Playlist(
                                id = "shelf_taste_${topTaste.scene.name.lowercase()}",
                                title = mupaText(
                                    id = "Sesuai Seleramu · ${topTaste.scene.label}",
                                    en = "Your Taste · ${topTaste.scene.label}",
                                    zh = "符合口味 · ${topTaste.scene.label}",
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

/**
 * Layar Beranda Mupa (Fase 2S — C):
 * - Hero edge-to-edge di bagian atas (~54% tinggi layar, maks 440dp) menjangkau tepi atas di bawah status bar.
 * - Carousel manual (tanpa auto-advance) hingga 3 halaman: Mix Mupa, Sorotan Artis (bergilir harian), Lanjutkan.
 * - Warna Ultra Dynamic berpindah mulus mengikuti halaman aktif; parallax 0,5x di graphicsLayer.
 * - Maksimal 3 shelf di bawah Hero dengan lagu unik per layar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    stripArtistName: Boolean,
    contentPadding: PaddingValues,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onReshuffleMix: () -> Unit,
    onRetry: () -> Unit,
    onSelectMood: (HomeMood) -> Unit = {},
    onRefreshRecommendations: () -> Unit = {},
    onOpenArtist: (Artist) -> Unit = {},
    onImportLocalFiles: () -> Unit = {},
    onImportLocalFolder: () -> Unit = {},
    onToggleSource: ((AudioSourceType) -> Unit)? = null,
    onPlaySingleRadio: ((Track) -> Unit)? = null,
    onToggleFavoriteTrack: (Track) -> Unit = {},
    onToggleDownloadTrack: (Track) -> Unit = {},
    onAddTrackToPlaylist: (String, Track) -> Unit = { _, _ -> },
    onCreatePlaylistWithTrack: (String, Track) -> Unit = { _, _ -> },
    onCreateOfflinePlaylist: (String, List<Track>) -> Unit = { _, _ -> },
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    continueTrack: Track? = null,
    continueQueue: List<Track> = emptyList(),
    continueIndex: Int = 0,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    isDeviceOffline: Boolean = false,
    pagePalettes: Map<String, UltraDynamicPalette> = emptyMap(),
    scrollToTopSignal: Int = 0,
    modifier: Modifier = Modifier,
) {
    val topInset = contentPadding.calculateTopPadding()
    val bottomInset = contentPadding.calculateBottomPadding()
    val listState = rememberLazyListState()
    var openOfflineArtist by remember { mutableStateOf<OfflineArtistGroup?>(null) }
    var openOfflinePlaylist by remember { mutableStateOf<com.xeno.mupa.data.playlists.MupaUserPlaylist?>(null) }
    var showOfflinePlaylistBuilder by remember { mutableStateOf(false) }
    var contextTrack by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }

    // v5.7.0: Pembuat Playlist Khusus Mode Offline langsung dari Beranda
    if (showOfflinePlaylistBuilder) {
        val offlineDownloaded = remember(uiState.allOfflinePlayableTracks, uiState.offlineTrackIds) {
            uiState.allOfflinePlayableTracks.filter { it.id in uiState.offlineTrackIds }
        }
        val offlineFolders = remember(uiState.allOfflinePlayableTracks, uiState.offlineTrackIds) {
            uiState.allOfflinePlayableTracks.filter { it.sourceType == AudioSourceType.LOCAL && it.id !in uiState.offlineTrackIds }
        }
        OfflinePlaylistBuilderSheet(
            downloadedTracks = offlineDownloaded,
            localFolderTracks = offlineFolders,
            stripArtistName = stripArtistName,
            onCreateAndSave = { name, selected, playNow ->
                onCreateOfflinePlaylist(name, selected)
                showOfflinePlaylistBuilder = false
                if (playNow && selected.isNotEmpty()) {
                    onPlayTrack(selected, 0)
                }
            },
            onDismiss = { showOfflinePlaylistBuilder = false },
        )
    }

    // v5.3.0: Menu aksi lagu saat menahan (long-press) sampul lagu di Beranda (Favorit, Putar Berikutnya, Antrean, Playlist, Unduh)
    contextTrack?.let { tr ->
        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
        val isFav = tr.isFavorite ||
            tr.id in uiState.favoriteTrackIds ||
            OfflineDownloadRepository.buildDuplicateKeys(tr).any { it in uiState.favoriteMatchKeys }
        com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet(
            visible = true,
            title = disp.title,
            subtitle = disp.subtitle,
            artworkUrl = tr.artworkUrl,
            isFavorite = isFav,
            onDismiss = { contextTrack = null },
            onToggleFavorite = { onToggleFavoriteTrack(tr) },
            onAddToPlaylist = { trackForPlaylistSheet = tr },
            isDownloaded = tr.id in uiState.offlineTrackIds,
            onToggleDownload = if (tr.sourceType == AudioSourceType.STREAMING) {
                { onToggleDownloadTrack(tr) }
            } else {
                null
            },
            onPlayNext = { onPlayNext(tr) },
            onAddToQueue = { onAddToQueue(tr) },
            onOpenArtist = {
                onOpenArtist(
                    Artist(
                        id = "home_art_${tr.artistName.lowercase().hashCode()}",
                        name = tr.artistName,
                        artworkUrl = tr.artworkUrl,
                        sourceType = tr.sourceType,
                    ),
                )
            },
        )
    }
    com.xeno.mupa.ui.components.MupaAddToPlaylistSheet(
        track = trackForPlaylistSheet,
        playlists = uiState.userPlaylists.filter {
            val targetSrc = trackForPlaylistSheet?.sourceType ?: uiState.activeSource
            it.sourceType == targetSrc
        },
        onDismiss = { trackForPlaylistSheet = null },
        onSelectPlaylist = onAddTrackToPlaylist,
        onCreatePlaylistWithTrack = onCreatePlaylistWithTrack,
    )

    // Sheet detail "Playlist Offline Kamu" — ketuk kartu di Beranda membuka daftar lagu (bukan langsung memutar)
    openOfflinePlaylist?.let { pl ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val offlineReadyTracks = remember(pl.tracks, uiState.offlineTrackIds) {
            pl.tracks.filter {
                it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds
            }
        }
        val displayTracks = offlineReadyTracks.ifEmpty { pl.tracks }
        ModalBottomSheet(
            onDismissRequest = { openOfflinePlaylist = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (!pl.customCoverPath.isNullOrBlank()) {
                        MupaArtworkBox(
                            artworkUrl = pl.customCoverPath,
                            contentDescription = pl.name,
                            size = 64.dp,
                            shape = MupaRadii.ArtworkSmall,
                        )
                    } else {
                        com.xeno.mupa.core.designsystem.component.MupaCollageCover(
                            artworkUrls = displayTracks.map { it.artworkUrl },
                            size = 64.dp,
                            shape = MupaRadii.ArtworkSmall,
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = mupaTr(
                                id = "PLAYLIST OFFLINE · ${displayTracks.size} LAGU",
                                en = "OFFLINE PLAYLIST · ${displayTracks.size} SONGS",
                                zh = "离线歌单 · ${displayTracks.size} 首歌曲",
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = pl.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = mupaTr(
                                id = "Siap diputar tanpa koneksi internet",
                                en = "Ready to play without internet",
                                zh = "无需联网即可播放",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (displayTracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaPrimaryButton(
                            text = mupaTr(id = "Putar Semua", en = "Play All", zh = "播放全部"),
                            icon = Icons.Rounded.PlayArrow,
                            onClick = {
                                onPlayTrack(displayTracks, 0)
                                openOfflinePlaylist = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                            icon = Icons.Rounded.Shuffle,
                            onClick = {
                                onPlayTrack(displayTracks.shuffled(), 0)
                                openOfflinePlaylist = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(
                            items = displayTracks,
                            key = { idx, tr -> "off_pl_trk_${pl.id}_${tr.id}_$idx" },
                        ) { idx, tr ->
                            val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                            val tag = if (tr.sourceType == AudioSourceType.LOCAL) mupaTr(id = "Lokal", en = "Local", zh = "本地") else mupaTr(id = "Offline", en = "Offline", zh = "离线")
                            MupaTrackRow(
                                title = disp.title,
                                subtitle = "$tag · ${disp.subtitle}",
                                durationText = disp.durationText,
                                artworkUrl = tr.artworkUrl,
                                onClick = {
                                    onPlayTrack(displayTracks, idx)
                                    openOfflinePlaylist = null
                                },
                                onMoreClick = { contextTrack = tr },
                                onSwipePlayNext = { onPlayNext(tr) },
                                onSwipeAddToQueue = { onAddToQueue(tr) },
                            )
                        }
                    }
                } else {
                    MupaEmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = mupaTr(
                            id = "Playlist belum memiliki lagu offline",
                            en = "No offline songs in this playlist",
                            zh = "此歌单暂无离线歌曲",
                        ),
                        subtitle = mupaTr(
                            id = "Unduh lagu atau tambahkan file lokal ke playlist ini.",
                            en = "Download songs or add local files to this playlist.",
                            zh = "请下载歌曲或向此歌单添加本地文件。",
                        ),
                    )
                }
            }
        }
    }

    // Sheet detail "Artis di Perangkatmu" — hanya menampilkan lagu milik artis tsb yang tersimpan di perangkat (bukan katalog resmi online)
    openOfflineArtist?.let { group ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { openOfflineArtist = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = group.artist.artworkUrl,
                        contentDescription = group.artist.name,
                        size = 64.dp,
                        shape = CircleShape,
                        iconSize = 24.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = mupaTr(
                                id = "DI PERANGKATMU · ${group.tracks.size} LAGU",
                                en = "ON DEVICE · ${group.tracks.size} SONGS",
                                zh = "设备本地 · ${group.tracks.size} 首歌曲",
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = group.artist.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = mupaTr(
                                id = "Hanya lagu offline & impor yang tersimpan di HP ini",
                                en = "Only offline & imported songs stored on this device",
                                zh = "仅显示保存在此设备上的离线与导入歌曲",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaPrimaryButton(
                        text = mupaTr(id = "Putar Semua", en = "Play All", zh = "播放全部"),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = {
                            onPlayTrack(group.tracks, 0)
                            openOfflineArtist = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                    MupaSecondaryButton(
                        text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                        icon = Icons.Rounded.Shuffle,
                        onClick = {
                            onPlayTrack(group.tracks.shuffled(), 0)
                            openOfflineArtist = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(
                        items = group.tracks,
                        key = { _, tr -> "off_art_trk_${tr.id}" },
                    ) { idx, tr ->
                        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                        val tag = if (tr.sourceType == AudioSourceType.LOCAL) mupaTr(id = "Lokal", en = "Local", zh = "本地") else mupaTr(id = "Offline", en = "Offline", zh = "离线")
                        MupaTrackRow(
                            title = disp.title,
                            subtitle = "$tag · ${disp.subtitle}",
                            durationText = disp.durationText,
                            artworkUrl = tr.artworkUrl,
                            onClick = {
                                onPlayTrack(group.tracks, idx)
                                openOfflineArtist = null
                            },
                            onSwipePlayNext = { onPlayNext(tr) },
                            onSwipeAddToQueue = { onAddToQueue(tr) },
                        )
                    }
                }
            }
        }
    }
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0 && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.mupaSmoothScrollToTop()
        }
    }
    val bgColor = MaterialTheme.colorScheme.background

    val topBlurAlphaState = com.xeno.mupa.core.designsystem.theme.LocalMupaHomeTopBlurAlpha.current
    val statusScrimAlpha by remember(listState) {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / 240f).coerceIn(0f, 1f)
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(statusScrimAlpha, topBlurAlphaState) {
        topBlurAlphaState?.floatValue = statusScrimAlpha
    }

    val appLanguage = LocalMupaLanguage.current
    val localizedGreeting = localizeHomeGreeting(uiState.greeting)
    val heroPages = remember(uiState.mixHero, uiState.shelves, uiState.recentlyPlayedTracks, continueTrack, continueQueue, continueIndex, stripArtistName, appLanguage) {
        // Hero Beranda menampilkan HANYA lagu terakhir yang diputar (bukan Mix Mupa) sesuai arahan user.
        // Bila belum ada lagu yang diputar pada sesi ini, fallback ke lagu pertama yang tersedia agar Hero tetap rapi.
        val fallbackPool = uiState.mixHero?.tracks?.takeIf { it.isNotEmpty() }
            ?: uiState.shelves.firstOrNull { it.tracks.isNotEmpty() }?.tracks
            ?: uiState.recentlyPlayedTracks.takeIf { it.isNotEmpty() }
            ?: emptyList()
        val targetTrack = continueTrack ?: fallbackPool.firstOrNull()

        if (targetTrack == null) {
            emptyList()
        } else {
            val display = TrackDisplayRules.formatTrack(targetTrack, stripArtistName)
            val queueToPlay = if (continueTrack != null) {
                continueQueue.ifEmpty { listOf(continueTrack) }
            } else {
                fallbackPool.ifEmpty { listOf(targetTrack) }
            }
            val safeIdx = if (continueTrack != null) {
                continueIndex.coerceIn(0, (queueToPlay.size - 1).coerceAtLeast(0))
            } else {
                0
            }
            listOf(
                HomeHeroPage(
                    id = "hero_last_played_${targetTrack.id}",
                    trackId = targetTrack.id,
                    kind = HomeHeroKind.CONTINUE_LISTENING,
                    kicker = if (continueTrack != null) {
                        mupaText(id = "TERAKHIR DIPUTAR", en = "LAST PLAYED", zh = "最近播放")
                    } else {
                        mupaText(id = "SIAP DIPUTAR", en = "READY TO PLAY", zh = "随时可播")
                    },
                    title = display.title,
                    subtitle = if (continueTrack != null) {
                        mupaText(
                            id = "Lanjutkan mendengarkan · ${display.subtitle}",
                            en = "Continue listening · ${display.subtitle}",
                            zh = "继续收听 · ${display.subtitle}",
                        )
                    } else {
                        mupaText(
                            id = "${display.subtitle} · Putar sekarang",
                            en = "${display.subtitle} · Play now",
                            zh = "${display.subtitle} · 立即播放",
                        )
                    },
                    artworkUrl = targetTrack.artworkUrl,
                    tracks = queueToPlay,
                    initialTrackIndex = safeIdx,
                    canReshuffle = false,
                ),
            )
        }
    }

    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val heroHeight = (screenHeightDp * 0.54f).coerceIn(340.dp, 440.dp)

    val isCloudOffline = (uiState.isOffline || isDeviceOffline) && uiState.activeSource == AudioSourceType.STREAMING
    val hasContent = heroPages.isNotEmpty() || uiState.shelves.isNotEmpty()
    val appearance = LocalMupaAppearance.current
    val homeBaseBg = if (appearance.isOledMode) Color.Black else bgColor
    val homePrefsCtx = LocalContext.current
    LaunchedEffect(homePrefsCtx) {
        com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.ensureLoaded(homePrefsCtx)
    }
    val autoOfflineEnabled by com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.enabledFlow.collectAsStateWithLifecycle()
    val autoFavOfflineLabel = mupaTr(id = "Favorit Offline", en = "Offline Favorites", zh = "离线收藏")
    val autoRecentOfflineLabel = mupaTr(id = "Unduhan Terbaru", en = "Recent Downloads", zh = "最近下载")
    val offlinePlaylists = remember(
        uiState.userPlaylists,
        uiState.offlineTrackIds,
        uiState.allOfflinePlayableTracks,
        uiState.favoriteTrackIds,
        uiState.favoriteMatchKeys,
        autoOfflineEnabled,
        autoFavOfflineLabel,
        autoRecentOfflineLabel,
    ) {
        val manual = uiState.userPlaylists.filter { pl ->
            pl.sourceType == AudioSourceType.LOCAL || pl.tracks.any { it.id in uiState.offlineTrackIds }
        }
        val auto = if (autoOfflineEnabled) {
            val downloadedOnly = uiState.allOfflinePlayableTracks.filter { it.id in uiState.offlineTrackIds }
            val favMatchSet = buildSet {
                addAll(uiState.favoriteMatchKeys)
                downloadedOnly.filter { it.isFavorite || it.id in uiState.favoriteTrackIds }.forEach {
                    add(com.xeno.mupa.core.model.SmartQueueFilter.canonicalTrackKey(it))
                }
            }
            com.xeno.mupa.data.playlists.buildAutoOfflinePlaylists(
                offlineTracks = downloadedOnly,
                favoriteTrackIds = uiState.favoriteTrackIds,
                favoriteCanonicalKeys = favMatchSet,
                favoritesLabel = autoFavOfflineLabel,
                recentLabel = autoRecentOfflineLabel,
            )
        } else {
            emptyList()
        }
        (auto + manual).distinctBy { it.id }
    }
    val quickAccessTracks = remember(
        uiState.recentlyPlayedTracks,
        uiState.onRepeatTracks,
        uiState.mixHero,
        uiState.shelves,
        uiState.allOfflinePlayableTracks,
    ) {
        buildList {
            addAll(uiState.recentlyPlayedTracks)
            addAll(uiState.onRepeatTracks)
            uiState.mixHero?.tracks?.let { addAll(it) }
            if (size < 12) {
                uiState.shelves.forEach { addAll(it.tracks) }
            }
            if (size < 12) {
                addAll(uiState.allOfflinePlayableTracks)
            }
        }.distinctBy {
            com.xeno.mupa.core.model.SmartQueueFilter.canonicalTrackKey(it, preserveOfficialVariants = true)
        }.take(6)
    }
    val visibleShelves = remember(uiState.shelves, uiState.onRepeatTracks) {
        uiState.shelves
            .filterNot { it.id == "shelf_repeat" && uiState.onRepeatTracks.isNotEmpty() }
            .take(6)
    }

    // v7.3.8 Overdraw Diet: warna dasar layar sudah digambar 1x oleh inner Box MupaApp (isOledMode ? Black : bgColor).
    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 0.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(MupaSpacing.SectionGap),
        ) {
            when {
                isCloudOffline -> {
                    if (heroPages.isNotEmpty()) {
                        item(key = "home_hero_carousel", contentType = "home_hero") {
                            HomeEdgeToEdgeHeroCarousel(
                                pages = heroPages,
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                heroHeight = heroHeight,
                                topInset = topInset,
                                scrollOffsetProvider = {
                                    if (listState.firstVisibleItemIndex == 0) {
                                        listState.firstVisibleItemScrollOffset.toFloat()
                                    } else {
                                        0f
                                    }
                                },
                                pagePalettes = pagePalettes,
                                continueQueue = continueQueue,
                                continueIndex = continueIndex,
                                canSwipeTracks = continueTrack != null && continueQueue.size > 1,
                                onSkipNext = onSkipNext,
                                onSkipPrevious = onSkipPrevious,
                                onSwitchSource = onToggleSource,
                                onPlayPage = { page -> onPlayTrack(page.tracks, page.initialTrackIndex) },
                                onReshuffleMix = onReshuffleMix,
                            )
                        }
                    } else {
                        item(key = "home_offline_topbar") {
                            HomeFallbackTopBar(
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                topInset = topInset,
                                onSwitchSource = onToggleSource,
                            )
                        }
                    }
                    item(key = "home_no_internet_notice") {
                        HomeNoInternetNotice(
                            onSwitchToLocal = { onToggleSource?.invoke(AudioSourceType.LOCAL) },
                            onRetry = onRetry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 12.dp),
                        )
                    }
                }

                uiState.isLoading && !hasContent -> {
                    item(key = "home_loading_hero") {
                        Column {
                            HomeFallbackTopBar(
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                topInset = topInset,
                                onSwitchSource = onToggleSource,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            MupaSkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = MupaSpacing.ScreenHorizontal)
                                    .height(260.dp),
                                shape = MupaRadii.Card,
                            )
                        }
                    }
                    item(key = "home_loading_shelf") {
                        Column(
                            modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            MupaSkeletonBox(modifier = Modifier.width(120.dp).height(20.dp), shape = CircleShape)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                repeat(3) { MupaCoverCardSkeleton() }
                            }
                        }
                    }
                }

                uiState.errorMessage != null && !hasContent -> {
                    item(key = "home_error_top") {
                        HomeFallbackTopBar(
                            greeting = localizedGreeting,
                            activeSource = uiState.activeSource,
                            topInset = topInset,
                            onSwitchSource = onToggleSource,
                        )
                    }
                    item(key = "home_error") {
                        MupaErrorState(
                            message = localizeHomeError(uiState.errorMessage).orEmpty(),
                            onRetry = onRetry,
                            modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                        )
                    }
                }

                !hasContent -> {
                    item(key = "home_empty_top") {
                        HomeFallbackTopBar(
                            greeting = localizedGreeting,
                            activeSource = uiState.activeSource,
                            topInset = topInset,
                            onSwitchSource = onToggleSource,
                        )
                    }
                    item(key = "home_empty") {
                        Box(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                            if (uiState.activeSource == AudioSourceType.LOCAL) {
                                MupaEmptyState(
                                    icon = Icons.Rounded.LibraryMusic,
                                    title = mupaTr(
                                        id = "Pustaka lokal masih kosong",
                                        en = "Local library is empty",
                                        zh = "本地曲库为空",
                                    ),
                                    subtitle = mupaTr(
                                        id = "Import file audio atau folder musik dari perangkatmu untuk mulai meracik Mix Mupa offline.",
                                        en = "Import audio files or a music folder from your device to build your offline Mupa Mix.",
                                        zh = "从设备导入音频文件或音乐文件夹，开启 Mupa 离线混音。",
                                    ),
                                    actionLabel = mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲"),
                                    onAction = onImportLocalFiles,
                                    secondaryActionLabel = mupaTr(id = "Import Folder", en = "Import Folder", zh = "导入文件夹"),
                                    onSecondaryAction = onImportLocalFolder,
                                )
                            } else {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Cloud,
                                    title = mupaTr(
                                        id = "Belum ada rekomendasi",
                                        en = "No recommendations yet",
                                        zh = "暂无推荐",
                                    ),
                                    subtitle = mupaTr(
                                        id = "Periksa koneksi internetmu atau muat ulang Beranda.",
                                        en = "Check your internet connection or reload Home.",
                                        zh = "请检查网络连接或刷新首页。",
                                    ),
                                    actionLabel = mupaTr(id = "Coba lagi", en = "Try again", zh = "重试"),
                                    onAction = onRetry,
                                )
                            }
                        }
                    }
                }

                else -> {
                    if (heroPages.isNotEmpty()) {
                        item(key = "home_hero_carousel", contentType = "home_hero") {
                            HomeEdgeToEdgeHeroCarousel(
                                pages = heroPages,
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                heroHeight = heroHeight,
                                topInset = topInset,
                                scrollOffsetProvider = {
                                    if (listState.firstVisibleItemIndex == 0) {
                                        listState.firstVisibleItemScrollOffset.toFloat()
                                    } else {
                                        0f
                                    }
                                },
                                pagePalettes = pagePalettes,
                                continueQueue = continueQueue,
                                continueIndex = continueIndex,
                                canSwipeTracks = continueTrack != null && continueQueue.size > 1,
                                onSkipNext = onSkipNext,
                                onSkipPrevious = onSkipPrevious,
                                onSwitchSource = onToggleSource,
                                onPlayPage = { page -> onPlayTrack(page.tracks, page.initialTrackIndex) },
                                onReshuffleMix = onReshuffleMix,
                            )
                        }
                    } else {
                        item(key = "home_header_fallback") {
                            HomeFallbackTopBar(
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                topInset = topInset,
                                onSwitchSource = onToggleSource,
                            )
                        }
                    }

                    // Bar Aksi Cepat / Mood atas (proporsi identik di Awan & Offline tepat di bawah Hero)
                    if (uiState.activeSource == AudioSourceType.LOCAL) {
                        item(key = "home_offline_quick_bar", contentType = "chip_bar") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (uiState.allOfflinePlayableTracks.isNotEmpty()) {
                                    item(key = "off_shuffle_all") {
                                        MupaFilterChip(
                                            label = mupaTr(
                                                id = "Acak Offline (${uiState.allOfflinePlayableTracks.size})",
                                                en = "Shuffle Offline (${uiState.allOfflinePlayableTracks.size})",
                                                zh = "离线随机 (${uiState.allOfflinePlayableTracks.size})",
                                            ),
                                            selected = true,
                                            leadingIcon = Icons.Rounded.Shuffle,
                                            onClick = { onPlayTrack(uiState.allOfflinePlayableTracks.shuffled(), 0) },
                                        )
                                    }
                                }
                                item(key = "off_import_files") {
                                    MupaFilterChip(
                                        label = mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲"),
                                        selected = false,
                                        leadingIcon = Icons.Rounded.FileUpload,
                                        onClick = onImportLocalFiles,
                                    )
                                }
                                item(key = "off_import_folder") {
                                    MupaFilterChip(
                                        label = mupaTr(id = "Import Folder", en = "Import Folder", zh = "导入文件夹"),
                                        selected = false,
                                        leadingIcon = Icons.Rounded.CreateNewFolder,
                                        onClick = onImportLocalFolder,
                                    )
                                }
                                item(key = "off_create_playlist") {
                                    MupaFilterChip(
                                        label = mupaTr(id = "+ Playlist Offline", en = "+ Offline Playlist", zh = "+ 离线歌单"),
                                        selected = false,
                                        leadingIcon = Icons.Rounded.LibraryMusic,
                                        onClick = { showOfflinePlaylistBuilder = true },
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "home_mood_bar", contentType = "chip_bar") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = MupaSpacing.ScreenHorizontal),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MupaChipRow(modifier = Modifier.weight(1f)) {
                                        MupaSegmentedTabs(
                                            items = HomeMood.entries.map { it.localizedLabel() },
                                            selectedIndex = HomeMood.entries.indexOf(uiState.selectedMood).coerceAtLeast(0),
                                            onSelect = { idx ->
                                                HomeMood.entries.getOrNull(idx)?.let(onSelectMood)
                                            },
                                            minimal = true,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                            .clickable(enabled = !uiState.isRefreshing, onClick = onRefreshRecommendations),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = mupaTr(
                                                id = "Segarkan rekomendasi",
                                                en = "Refresh recommendations",
                                                zh = "刷新推荐",
                                            ),
                                            tint = if (uiState.isRefreshing) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                if (uiState.isRefreshing) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = MupaSpacing.ScreenHorizontal)
                                            .height(2.dp)
                                            .clip(CircleShape),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                }
                            }
                        }
                    }

                    // Mupa v6.1.0: Grid Lompat Cepat 2-kolom ala flagship (posisi konsisten tepat di bawah chip bar untuk Awan & Offline!)
                    if (quickAccessTracks.size >= 2) {
                        item(key = "home_quick_access_grid", contentType = "quick_grid") {
                            HomeQuickAccessGrid(
                                tracks = quickAccessTracks,
                                stripArtistName = stripArtistName,
                                onPlay = { idx, tr ->
                                    if (uiState.activeSource == AudioSourceType.STREAMING && onPlaySingleRadio != null) {
                                        onPlaySingleRadio(tr)
                                    } else {
                                        onPlayTrack(quickAccessTracks, idx)
                                    }
                                },
                                onLongClick = { contextTrack = it },
                                modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                            )
                        }
                    }

                    // Rak Baru Diputar (tersedia di Mode Streaming & Mode Lokal!)
                    if (uiState.recentlyPlayedTracks.isNotEmpty()) {
                        item(key = "home_recently_played", contentType = "shelf_row") {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Baru Diputar", en = "Recently Played", zh = "最近播放"),
                                    subtitle = if (uiState.activeSource == AudioSourceType.LOCAL) {
                                        mupaTr(
                                            id = "Riwayat putar lokal terbarumu",
                                            en = "Your latest local listening history",
                                            zh = "你最近的本地播放记录",
                                        )
                                    } else {
                                        mupaTr(
                                            id = "Lagu yang baru saja kamu dengarkan",
                                            en = "Songs you listened to recently",
                                            zh = "你刚刚听过的歌曲",
                                        )
                                    },
                                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    itemsIndexed(
                                        items = uiState.recentlyPlayedTracks,
                                        key = { _, track -> "home_recent_${track.id}" },
                                    ) { index, track ->
                                        val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                                        MupaCoverCard(
                                            title = display.title,
                                            subtitle = display.subtitle,
                                            artworkUrl = track.artworkUrl,
                                            onClick = {
                                                // Mupa v3.5.0: Di mode Streaming, ketuk 1 lagu dari Baru Diputar memulai Radio selaras vibe (bukan mengantrekan seluruh riwayat campur aduk)
                                                if (uiState.activeSource == AudioSourceType.STREAMING && onPlaySingleRadio != null) {
                                                    onPlaySingleRadio(track)
                                                } else {
                                                    onPlayTrack(uiState.recentlyPlayedTracks, index)
                                                }
                                            },
                                            onLongClick = { contextTrack = track },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Koleksi Utama: Daily Mix (Awan) / Playlist Offline Kamu (Lokal) — ritme proporsional sejajar!
                    if (uiState.activeSource == AudioSourceType.LOCAL && offlinePlaylists.isNotEmpty()) {
                        item(key = "home_offline_playlists", contentType = "playlist_row") {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Playlist Offline Kamu", en = "Your Offline Playlists", zh = "你的离线歌单"),
                                    subtitle = mupaTr(
                                        id = "${offlinePlaylists.size} playlist siap diputar · Ketuk untuk buka daftar lagu",
                                        en = "${offlinePlaylists.size} playlists ready · Tap to view songs",
                                        zh = "${offlinePlaylists.size} 个歌单可播放 · 点击查看曲目",
                                    ),
                                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(
                                        items = offlinePlaylists,
                                        key = { "home_off_pl_${it.id}" },
                                    ) { pl ->
                                        val offlineReadyTracks = remember(pl.tracks, uiState.offlineTrackIds) {
                                            pl.tracks.filter {
                                                it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds
                                            }
                                        }
                                        val previewTracks = offlineReadyTracks.ifEmpty { pl.tracks }
                                        Column(
                                            modifier = Modifier
                                                .width(136.dp)
                                                .clip(MupaRadii.ArtworkMedium)
                                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                                                .clickable { openOfflinePlaylist = pl }
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            if (!pl.customCoverPath.isNullOrBlank()) {
                                                MupaArtworkBox(
                                                    artworkUrl = pl.customCoverPath,
                                                    contentDescription = pl.name,
                                                    size = 116.dp,
                                                    shape = MupaRadii.ArtworkSmall,
                                                )
                                            } else {
                                                com.xeno.mupa.core.designsystem.component.MupaCollageCover(
                                                    artworkUrls = previewTracks.map { it.artworkUrl },
                                                    size = 116.dp,
                                                    shape = MupaRadii.ArtworkSmall,
                                                )
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = pl.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = mupaTr(
                                                        id = "${offlineReadyTracks.size.takeIf { it > 0 } ?: pl.tracks.size} lagu · Offline",
                                                        en = "${offlineReadyTracks.size.takeIf { it > 0 } ?: pl.tracks.size} songs · Offline",
                                                        zh = "${offlineReadyTracks.size.takeIf { it > 0 } ?: pl.tracks.size} 首 · 离线",
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Mupa v6.1.0: Daily Mix otomatis 100% on-device dengan kartu Kolase Mozaik 2×2 & aksen warna
                    if (uiState.activeSource == AudioSourceType.STREAMING && uiState.dailyMixes.isNotEmpty()) {
                        item(key = "home_mupa_daily_mixes", contentType = "daily_mix_row") {
                            val allKnownTracks = remember(
                                uiState.recentlyPlayedTracks,
                                uiState.onRepeatTracks,
                                uiState.shelves,
                                uiState.mixHero,
                            ) {
                                buildList {
                                    addAll(uiState.recentlyPlayedTracks)
                                    addAll(uiState.onRepeatTracks)
                                    uiState.mixHero?.tracks?.let { addAll(it) }
                                    uiState.shelves.forEach { addAll(it.tracks) }
                                }.associateBy { it.id }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Daily Mix Untukmu", en = "Daily Mix for You", zh = "每日推荐混音"),
                                    subtitle = mupaTr(
                                        id = "Diracik otomatis on-device dari pola dengarmu",
                                        en = "Curated on-device from your listening habits",
                                        zh = "根据你的听歌习惯在本地自动生成",
                                    ),
                                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    itemsIndexed(
                                        items = uiState.dailyMixes,
                                        key = { _, mix -> mix.id },
                                    ) { mixIdx, mix ->
                                        HomeDailyMixMosaicCard(
                                            index = mixIdx,
                                            mix = mix,
                                            onClick = {
                                                val seedTracks = mix.seedTrackIds.mapNotNull { allKnownTracks[it] }
                                                when {
                                                    seedTracks.size >= 2 -> onPlayTrack(seedTracks, 0)
                                                    seedTracks.size == 1 && onPlaySingleRadio != null -> onPlaySingleRadio(seedTracks.first())
                                                    seedTracks.size == 1 -> onPlayTrack(seedTracks, 0)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rak Putar Lagi / On Repeat (tersedia di Mode Streaming & Mode Lokal!)
                    if (uiState.onRepeatTracks.isNotEmpty()) {
                        item(key = "home_on_repeat", contentType = "shelf_row") {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Sering Kamu Putar", en = "On Repeat", zh = "常听推荐"),
                                    subtitle = mupaTr(
                                        id = "Lagu favorit yang paling sering kamu ulang saat ini",
                                        en = "Favorite songs you replay the most right now",
                                        zh = "你最近单曲循环最多的喜爱歌曲",
                                    ),
                                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    itemsIndexed(
                                        items = uiState.onRepeatTracks,
                                        key = { _, track -> "home_repeat_${track.id}" },
                                    ) { index, track ->
                                        val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                                        MupaCoverCard(
                                            title = display.title,
                                            subtitle = display.subtitle,
                                            artworkUrl = track.artworkUrl,
                                            onClick = {
                                                if (uiState.activeSource == AudioSourceType.STREAMING && onPlaySingleRadio != null) {
                                                    onPlaySingleRadio(track)
                                                } else {
                                                    onPlayTrack(uiState.onRepeatTracks, index)
                                                }
                                            },
                                            onLongClick = { contextTrack = track },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Strip Cerdas "Semua Artis Offline" (sejajar dengan Artis & Rak di Mode Awan, dengan proporsi ringkas)
                    if (uiState.activeSource == AudioSourceType.LOCAL && uiState.offlineArtists.isNotEmpty()) {
                        item(key = "home_offline_artists", contentType = "artist_row") {
                            var homeOfflineOrigin by remember { mutableStateOf(com.xeno.mupa.data.offline.OfflineArtistOriginFilter.ALL) }
                            val filteredHomeArtists = remember(uiState.offlineArtists, homeOfflineOrigin) {
                                when (homeOfflineOrigin) {
                                    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.ALL -> uiState.offlineArtists
                                    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.DOWNLOADS -> uiState.offlineArtists.mapNotNull { grp ->
                                        val dlOnly = grp.tracks.filter { it.sourceType == AudioSourceType.STREAMING }
                                        if (dlOnly.isEmpty()) null else grp.copy(tracks = dlOnly)
                                    }
                                    com.xeno.mupa.data.offline.OfflineArtistOriginFilter.FOLDERS -> uiState.offlineArtists.mapNotNull { grp ->
                                        val localOnly = grp.tracks.filter { it.sourceType == AudioSourceType.LOCAL }
                                        if (localOnly.isEmpty()) null else grp.copy(tracks = localOnly)
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Artis di Perangkatmu", en = "Artists on Device", zh = "设备上的艺人"),
                                    subtitle = mupaTr(
                                        id = "${filteredHomeArtists.size} artis siap offline · Ketuk untuk lihat lagunya",
                                        en = "${filteredHomeArtists.size} artists ready offline · Tap to view songs",
                                        zh = "${filteredHomeArtists.size} 位离线艺人 · 点击查看歌曲",
                                    ),
                                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                )
                                Box(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                                    MupaSegmentedTabs(
                                        items = com.xeno.mupa.data.offline.OfflineArtistOriginFilter.entries.map { it.localizedLabel() },
                                        selectedIndex = homeOfflineOrigin.ordinal,
                                        onSelect = { idx ->
                                            com.xeno.mupa.data.offline.OfflineArtistOriginFilter.entries.getOrNull(idx)?.let { homeOfflineOrigin = it }
                                        },
                                        minimal = true,
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(
                                        items = filteredHomeArtists,
                                        key = { "home_off_art_${homeOfflineOrigin.name}_${it.artist.id}" },
                                    ) { group ->
                                        val hasDl = group.tracks.any { it.sourceType == AudioSourceType.STREAMING }
                                        val hasLocal = group.tracks.any { it.sourceType == AudioSourceType.LOCAL }
                                        val originTag = when {
                                            hasDl && hasLocal -> mupaTr(id = "Unduhan · Folder", en = "Downloads · Folders", zh = "下载 · 文件夹")
                                            hasDl -> mupaTr(id = "Unduhan", en = "Downloads", zh = "已下载")
                                            else -> mupaTr(id = "Folder", en = "Folders", zh = "文件夹")
                                        }
                                        Column(
                                            modifier = Modifier
                                                .width(88.dp)
                                                .clip(MupaRadii.ArtworkSmall)
                                                .clickable { openOfflineArtist = group }
                                                .padding(vertical = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            MupaArtworkBox(
                                                artworkUrl = group.artist.artworkUrl,
                                                contentDescription = group.artist.name,
                                                size = 78.dp,
                                                shape = CircleShape,
                                                iconSize = 26.dp,
                                            )
                                            Text(
                                                text = group.artist.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            Text(
                                                text = "${group.tracks.size} · $originTag",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // v5.9.0: Rak Personal Spotify ("Lanjut dari Spotify" & "Favoritmu di Spotify", hanya saat Streaming & login aktif)
                    if (uiState.activeSource == AudioSourceType.STREAMING && uiState.spotifyRecentlyPlayed.isNotEmpty()) {
                        item(key = "home_spotify_recent") {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Lanjut dari Spotify", en = "Continue from Spotify", zh = "继续播放 Spotify"),
                                    subtitle = mupaTr(
                                        id = "Baru diputar di akun Spotify-mu · putar instan di Mupa",
                                        en = "Recently played on Spotify · play instantly in Mupa",
                                        zh = "Spotify 最近播放 · 在 Mupa 即刻收听",
                                    ),
                                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    itemsIndexed(
                                        items = uiState.spotifyRecentlyPlayed,
                                        key = { _, track -> "home_sp_rec_${track.id}" },
                                    ) { index, track ->
                                        val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                                        MupaCoverCard(
                                            title = display.title,
                                            subtitle = display.subtitle,
                                            artworkUrl = track.artworkUrl,
                                            onClick = {
                                                if (onPlaySingleRadio != null) onPlaySingleRadio(track)
                                                else onPlayTrack(uiState.spotifyRecentlyPlayed, index)
                                            },
                                            onLongClick = { contextTrack = track },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.activeSource == AudioSourceType.STREAMING && uiState.spotifyTopTracks.isNotEmpty()) {
                        item(key = "home_spotify_top") {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Favoritmu di Spotify", en = "Your Spotify Favorites", zh = "你在 Spotify 的最爱"),
                                    subtitle = mupaTr(
                                        id = "Top Tracks pilihan dari riwayat dengarmu di Spotify",
                                        en = "Top tracks picked from your Spotify listening history",
                                        zh = "精选自你的 Spotify 听歌记录",
                                    ),
                                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    itemsIndexed(
                                        items = uiState.spotifyTopTracks,
                                        key = { _, track -> "home_sp_top_${track.id}" },
                                    ) { index, track ->
                                        val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                                        MupaCoverCard(
                                            title = display.title,
                                            subtitle = display.subtitle,
                                            artworkUrl = track.artworkUrl,
                                            onClick = {
                                                if (onPlaySingleRadio != null) onPlaySingleRadio(track)
                                                else onPlayTrack(uiState.spotifyTopTracks, index)
                                            },
                                            onLongClick = { contextTrack = track },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rak rekomendasi dinamis (hingga 6 shelf, menghindari duplikasi dengan On Repeat Lokal)
                    visibleShelves.forEachIndexed { shelfIdx, shelf ->
                        item(key = shelf.id, contentType = "shelf_row") {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                MupaSectionHeader(
                                    title = localizeHomeShelfTitle(shelf),
                                    subtitle = localizeHomeShelfSubtitle(shelf),
                                    actionText = if (shelfIdx == 0 && uiState.activeSource == AudioSourceType.STREAMING) {
                                        if (uiState.isRefreshing) {
                                            mupaTr(id = "Memuat…", en = "Loading…", zh = "加载中…")
                                        } else {
                                            mupaTr(id = "Segarkan", en = "Refresh", zh = "刷新")
                                        }
                                    } else {
                                        null
                                    },
                                    onActionClick = if (shelfIdx == 0 && uiState.activeSource == AudioSourceType.STREAMING) {
                                        onRefreshRecommendations
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    itemsIndexed(
                                        items = shelf.tracks,
                                        key = { _, track -> "${shelf.id}_${track.id}" },
                                    ) { index, track ->
                                        val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                                        MupaCoverCard(
                                            title = display.title,
                                            subtitle = display.subtitle,
                                            artworkUrl = track.artworkUrl,
                                            onClick = { onPlayTrack(shelf.tracks, index) },
                                            onLongClick = { contextTrack = track },
                                        )
                                    }
                                }
                            }
                        }

                        // Sisipkan strip "Artis Serupa & Temuan Baru" tepat setelah rak pertama agar Beranda terasa hidup
                        if (shelfIdx == 0 && uiState.activeSource == AudioSourceType.STREAMING && uiState.relatedArtists.isNotEmpty()) {
                            item(key = "home_related_artists") {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    MupaSectionHeader(
                                        title = mupaTr(id = "Artis Mirip Favoritmu", en = "Artists Like Your Favorites", zh = "类似你喜欢的艺人"),
                                        subtitle = mupaTr(
                                            id = "Ketuk untuk melihat diskografi resmi mereka",
                                            en = "Tap to explore their official discography",
                                            zh = "点击查看他们的官方作品集",
                                        ),
                                        modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        items(
                                            items = uiState.relatedArtists,
                                            key = { "home_rel_${it.id}" },
                                        ) { artist ->
                                            Column(
                                                modifier = Modifier
                                                    .width(88.dp)
                                                    .clip(MupaRadii.ArtworkSmall)
                                                    .clickable { onOpenArtist(artist) }
                                                    .padding(vertical = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                MupaArtworkBox(
                                                    artworkUrl = artist.artworkUrl,
                                                    contentDescription = artist.name,
                                                    size = 80.dp,
                                                    shape = CircleShape,
                                                    iconSize = 28.dp,
                                                )
                                                Text(
                                                    text = artist.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeQuickAccessGrid(
    tracks: List<Track>,
    stripArtistName: Boolean,
    onPlay: (Int, Track) -> Unit,
    onLongClick: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(tracks) { tracks.chunked(2) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEachIndexed { rowIdx, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEachIndexed { colIdx, track ->
                    val globalIdx = rowIdx * 2 + colIdx
                    val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                            .border(
                                1.dp,
                                Color.White.copy(alpha = 0.08f),
                                androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            )
                            .combinedClickable(
                                onClick = { onPlay(globalIdx, track) },
                                onLongClick = { onLongClick(track) },
                            )
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = track.artworkUrl,
                            contentDescription = disp.title,
                            size = 54.dp,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(
                                topStart = 12.dp,
                                bottomStart = 12.dp,
                            ),
                            iconSize = 20.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = disp.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (disp.subtitle.isNotBlank()) {
                                Text(
                                    text = disp.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeDailyMixMosaicCard(
    index: Int,
    mix: com.xeno.mupa.data.brain.MupaDailyMixCluster,
    onClick: () -> Unit,
) {
    val accentPalette = remember(index) {
        when (index % 4) {
            0 -> Color(0xFF1DB954) to Color(0xFF0A2E1A) // Emerald
            1 -> Color(0xFF3B82F6) to Color(0xFF0D2042) // Sapphire
            2 -> Color(0xFFA855F7) to Color(0xFF281040) // Violet
            else -> Color(0xFFF59E0B) to Color(0xFF3A2306) // Amber
        }
    }
    val (accent, deepTint) = accentPalette
    val arts = mix.coverArtworkUrls
    val cardShape = MupaRadii.ArtworkLarge

    Box(
        modifier = Modifier
            .width(172.dp)
            .height(210.dp)
            .clip(cardShape)
            .background(deepTint)
            .border(1.dp, accent.copy(alpha = 0.42f), cardShape)
            .clickable(onClick = onClick),
    ) {
        // 2x2 Mosaic Cover Collage (atau 2-split / 1-cover fallback)
        when {
            arts.size >= 4 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        HomeMosaicTile(arts[0], Modifier.weight(1f).fillMaxSize())
                        HomeMosaicTile(arts[1], Modifier.weight(1f).fillMaxSize())
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        HomeMosaicTile(arts[2], Modifier.weight(1f).fillMaxSize())
                        HomeMosaicTile(arts[3], Modifier.weight(1f).fillMaxSize())
                    }
                }
            }
            arts.size >= 2 -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    HomeMosaicTile(arts[0], Modifier.weight(1f).fillMaxSize())
                    HomeMosaicTile(arts[1], Modifier.weight(1f).fillMaxSize())
                }
            }
            else -> {
                HomeMosaicTile(arts.firstOrNull(), Modifier.fillMaxSize())
            }
        }

        // Gradient editorial scrim dengan sentuhan warna jewel-tone
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.28f),
                            0.42f to deepTint.copy(alpha = 0.25f),
                            0.74f to deepTint.copy(alpha = 0.84f),
                            1.0f to Color(0xFF0A0C10).copy(alpha = 0.96f),
                        ),
                    ),
                ),
        )

        // Badge nomor mix di kiri atas
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(MupaRadii.Pill)
                .background(Color.Black.copy(alpha = 0.52f))
                .border(0.8.dp, accent.copy(alpha = 0.75f), MupaRadii.Pill)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = "MIX 0${index + 1}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
        }

        // Judul + jajaran artis + tombol Play mengambang di bawah
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = mix.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = mupaTr(id = "Putar ${mix.title}", en = "Play ${mix.title}", zh = "播放 ${mix.title}"),
                    tint = Color.Black,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeMosaicTile(
    url: String?,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = ImageRequest.Builder(ctx)
                .data(url)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun HomeNoInternetNotice(
    onSwitchToLocal: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .mupaThemeCardSurface(shape = MupaRadii.ArtworkLarge)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (com.xeno.mupa.core.designsystem.theme.LocalMupaMascotEnabled.current) {
                com.xeno.mupa.ui.components.MupaPoppingMascot(
                    pose = com.xeno.mupa.ui.components.MiyuPose.CHIBI_BOX,
                    size = 74.dp,
                    quips = listOf(
                        mupaTr(id = "Offline aman! :3", en = "Offline ready! :3", zh = "离线安心听！:3"),
                        mupaTr(id = "Putar unduhanmu~", en = "Play your downloads~", zh = "播放你的下载吧~"),
                        mupaTr(id = "Sinyal lagi istirahat", en = "Signal's taking a nap", zh = "信号正在休息"),
                    ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                        .border(1.dp, Color(0xFFF87171).copy(alpha = 0.34f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = mupaTr(id = "Tidak ada internet", en = "No internet", zh = "无网络连接"),
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = mupaTr(id = "Kamu sedang offline", en = "You're offline", zh = "当前处于离线状态"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = mupaTr(
                        id = "Mode Awan butuh internet. Beralih ke Ponsel untuk putar lagu lokal & unduhan offline.",
                        en = "Cloud mode needs internet. Switch to Device for local songs & offline downloads.",
                        zh = "云端模式需要联网，切换至本地模式可播放本地与已下载歌曲。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(MupaRadii.Pill)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onSwitchToLocal)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mupaTr(id = "Pindah ke Ponsel", en = "Switch to Device", zh = "切换至本地"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mupaTr(id = "Coba Lagi", en = "Try Again", zh = "重试"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun HomeFallbackTopBar(
    greeting: String,
    activeSource: AudioSourceType,
    topInset: Dp,
    onSwitchSource: ((AudioSourceType) -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = MupaSpacing.ScreenHorizontal,
                end = MupaSpacing.ScreenHorizontal,
                top = topInset + 12.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            MupaLogoGlyph(size = 26.dp)
            Text(
                text = greeting,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MupaSourceSwitch(
            activeSource = activeSource,
            onSwitch = { onSwitchSource?.invoke(it) },
        )
    }
}

@Composable
private fun HomeEdgeToEdgeHeroCarousel(
    pages: List<HomeHeroPage>,
    greeting: String,
    activeSource: AudioSourceType,
    heroHeight: Dp,
    topInset: Dp,
    scrollOffsetProvider: () -> Float,
    pagePalettes: Map<String, UltraDynamicPalette>,
    continueQueue: List<Track> = emptyList(),
    continueIndex: Int = 0,
    canSwipeTracks: Boolean = false,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSwitchSource: ((AudioSourceType) -> Unit)?,
    onPlayPage: (HomeHeroPage) -> Unit,
    onReshuffleMix: () -> Unit,
) {
    val context = LocalContext.current
    val appearance = LocalMupaAppearance.current
    val density = LocalDensity.current
    val haptics = LocalMupaHaptics.current
    val bgColor = MaterialTheme.colorScheme.background
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val extractedPalettes = remember { mutableStateMapOf<String, UltraDynamicPalette>() }
    val heroScope = rememberCoroutineScope()
    val heroWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)

    // Tetangga antrean untuk live preview sampul saat Hero digeser kiri (Next) / kanan (Prev)
    val nextHeroTrack = remember(continueQueue, continueIndex) {
        continueQueue.getOrNull(continueIndex + 1)
    }
    val prevHeroTrack = remember(continueQueue, continueIndex) {
        continueQueue.getOrNull(continueIndex - 1)
    }

    // Lacak arah perpindahan lagu Hero (+1 = berikutnya, -1 = sebelumnya) untuk animasi geser editorial
    val firstPageId = pages.firstOrNull()?.id.orEmpty()
    var heroTransitionDir by remember { mutableIntStateOf(1) }
    var lastHeroPageId by remember { mutableStateOf(firstPageId) }
    var lastHeroIndex by remember { mutableIntStateOf(continueIndex) }
    if (firstPageId != lastHeroPageId) {
        if (continueIndex != lastHeroIndex) {
            heroTransitionDir = if (continueIndex > lastHeroIndex) 1 else -1
        }
        lastHeroPageId = firstPageId
        lastHeroIndex = continueIndex
    }

    // State drag & handoff 0ms sinkron (dibaca HANYA di fase graphicsLayer -> 0ms lag & 0 recomposition!)
    val heroDragAnim = remember { Animatable(0f) }
    val heroDragLivePx = remember { mutableFloatStateOf(0f) }
    val isHeroPointerActive = remember { mutableStateOf(false) }
    var heroSwipeStartProgress by remember { mutableFloatStateOf(0f) }
    val heroDeadZonePx = with(density) { 8.dp.toPx() }
    val heroSkipThresholdPx = with(density) { 56.dp.toPx() }
    val heroMaxDragPx = (heroWidthPx * 0.92f).coerceAtLeast(with(density) { 260.dp.toPx() })
    val latestSkipNext by rememberUpdatedState(onSkipNext)
    val latestSkipPrev by rememberUpdatedState(onSkipPrevious)
    val latestNextHeroTrack by rememberUpdatedState(nextHeroTrack)
    val latestPrevHeroTrack by rememberUpdatedState(prevHeroTrack)
    var settledHeroPageState by remember { mutableStateOf(pages.first()) }
    var incomingHeroPageState by remember { mutableStateOf<HomeHeroPage?>(null) }
    var incomingHeroReadyState by remember { mutableStateOf(false) }
    val heroCoverAnim = remember { Animatable(1f) }

    // Ekstraksi palet Ultra Dynamic asinkron per halaman Hero di background thread (memakai SingletonImageLoader!)
    LaunchedEffect(pages) {
        val loader = SingletonImageLoader.get(context)
        pages.forEach { page ->
            if (page.palette != null || pagePalettes.containsKey(page.id) || extractedPalettes.containsKey(page.id)) {
                return@forEach
            }
            val art = page.artworkUrl
            if (art.isNullOrBlank()) {
                extractedPalettes[page.id] = UltraDynamicPalette.BrandNoCover
            } else {
                val palette = withContext(Dispatchers.IO) {
                    val dataModel: Any = if (art.startsWith("/")) File(art) else art
                    val req = ImageRequest.Builder(context)
                        .data(dataModel)
                        .size(128)
                        .allowHardware(false)
                        .build()
                    val result = runCatching { loader.execute(req) }.getOrNull()
                    val bmp: Bitmap? = (result as? SuccessResult)?.image?.toBitmap()
                    UltraDynamicPaletteCache.extractOrGet(
                        key = "hero_${page.id}_$art",
                        bitmap = bmp,
                    )
                }
                extractedPalettes[page.id] = palette
            }
        }
    }

    val currentPageIndex = pagerState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val activePage = pages[currentPageIndex]
    val activeHeroPalette = activePage.palette
        ?: pagePalettes[activePage.id]
        ?: extractedPalettes[activePage.id]
        ?: appearance.effectiveUltraDynamicPalette

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
            .testTag("mupa_home_hero"),
    ) {
        // HorizontalPager manual (bila 1 halaman & antrean > 1 lagu, geser kiri/kanan 1:1 sinkron + handoff 0ms!)
        val heroSwipeModifier = if (pages.size == 1 && canSwipeTracks) {
            Modifier.pointerInput(canSwipeTracks, heroWidthPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    var lockedHorizontal = false
                    var lockedVertical = false
                    var currentDragDx = 0f
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (lockedHorizontal) {
                                    val finalDx = currentDragDx
                                    val releaseP = (abs(finalDx) / heroWidthPx).coerceIn(0.05f, 0.92f)
                                    isHeroPointerActive.value = false
                                    if (finalDx <= -heroSkipThresholdPx) {
                                        heroTransitionDir = 1
                                        heroSwipeStartProgress = releaseP
                                        val nextT = latestNextHeroTrack
                                        if (nextT != null) {
                                            incomingHeroPageState = settledHeroPageState.copy(
                                                id = "hero_last_played_${nextT.id}",
                                                trackId = nextT.id,
                                                artworkUrl = nextT.artworkUrl,
                                                title = nextT.title,
                                            )
                                            incomingHeroReadyState = true
                                        }
                                        heroDragLivePx.floatValue = 0f
                                        heroScope.launch { heroDragAnim.snapTo(0f) }
                                        haptics.tick()
                                        latestSkipNext()
                                    } else if (finalDx >= heroSkipThresholdPx) {
                                        heroTransitionDir = -1
                                        heroSwipeStartProgress = releaseP
                                        val prevT = latestPrevHeroTrack
                                        if (prevT != null) {
                                            incomingHeroPageState = settledHeroPageState.copy(
                                                id = "hero_last_played_${prevT.id}",
                                                trackId = prevT.id,
                                                artworkUrl = prevT.artworkUrl,
                                                title = prevT.title,
                                            )
                                            incomingHeroReadyState = true
                                        }
                                        heroDragLivePx.floatValue = 0f
                                        heroScope.launch { heroDragAnim.snapTo(0f) }
                                        haptics.tick()
                                        latestSkipPrev()
                                    } else {
                                        heroDragLivePx.floatValue = 0f
                                        heroScope.launch {
                                            heroDragAnim.snapTo(finalDx)
                                            heroDragAnim.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMediumLow,
                                                ),
                                            )
                                        }
                                    }
                                }
                                break
                            }
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!lockedHorizontal && !lockedVertical) {
                                if (abs(dx) >= heroDeadZonePx && abs(dx) > abs(dy) * 1.35f) {
                                    lockedHorizontal = true
                                    isHeroPointerActive.value = true
                                } else if (abs(dy) >= heroDeadZonePx && abs(dy) > abs(dx) * 1.25f) {
                                    lockedVertical = true
                                }
                            }
                            if (lockedHorizontal) {
                                change.consume()
                                currentDragDx = dx.coerceIn(-heroMaxDragPx, heroMaxDragPx)
                                // Tulis langsung sinkron tanpa coroutine dispatch agar 0ms tertinggal dari jari!
                                heroDragLivePx.floatValue = currentDragDx
                            } else if (lockedVertical) {
                                break
                            }
                        }
                    } finally {
                        if (isHeroPointerActive.value) {
                            isHeroPointerActive.value = false
                            val leftDx = currentDragDx
                            heroDragLivePx.floatValue = 0f
                            if (leftDx != 0f && incomingHeroPageState == null) {
                                heroScope.launch {
                                    heroDragAnim.snapTo(leftDx)
                                    heroDragAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Modifier
        }

        HorizontalPager(
            state = pagerState,
            userScrollEnabled = pages.size > 1,
            modifier = Modifier
                .fillMaxSize()
                .then(heroSwipeModifier)
                .testTag("mupa_home_hero_pager"),
        ) { pageIdx ->
            val page = pages[pageIdx]
            val heroBottomBg = if (appearance.isOledMode) Color.Black else bgColor
            val silkyEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

            // Deck 2-lapis Wait-for-Ready + Handoff 0ms dari geseran jari:
            LaunchedEffect(page.id, page.artworkUrl) {
                val activeIncoming = incomingHeroPageState
                if (activeIncoming != null && activeIncoming.id == page.id) {
                    // Handoff dari jari sedang berjalan menuju halaman ini — jangan reset animasi!
                    incomingHeroPageState = page
                } else if (page.id == settledHeroPageState.id && page.artworkUrl == settledHeroPageState.artworkUrl) {
                    settledHeroPageState = page
                    incomingHeroPageState = null
                } else {
                    val startP = heroSwipeStartProgress
                    heroSwipeStartProgress = 0f
                    incomingHeroPageState = page
                    incomingHeroReadyState = page.artworkUrl.isNullOrBlank() || page.artworkUrl == settledHeroPageState.artworkUrl
                    heroCoverAnim.snapTo(startP)
                }
            }

            LaunchedEffect(incomingHeroPageState?.id, incomingHeroReadyState) {
                val target = incomingHeroPageState
                if (target != null && incomingHeroReadyState) {
                    val startP = heroSwipeStartProgress.coerceIn(0f, 0.92f)
                    heroSwipeStartProgress = 0f
                    if (startP > 0f) heroCoverAnim.snapTo(startP)
                    heroCoverAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                    settledHeroPageState = target
                    incomingHeroPageState = null
                    heroCoverAnim.snapTo(1f)
                }
            }

            // Transisi teks 1-lapis sekuensial (tanpa tumpukan 2 judul putih bersamaan & tanpa lompatan tinggi SizeTransform!)
            var displayedTextPage by remember { mutableStateOf(page) }
            val heroTextAlpha = remember { Animatable(1f) }
            val heroTextSlidePx = remember { Animatable(0f) }
            val textOutPx = with(density) { 14.dp.toPx() }
            val textInPx = with(density) { 20.dp.toPx() }

            LaunchedEffect(page.id, page.title, page.subtitle) {
                if (page.id == displayedTextPage.id) {
                    displayedTextPage = page
                } else {
                    val dir = heroTransitionDir.toFloat()
                    coroutineScope {
                        launch {
                            heroTextAlpha.animateTo(0f, tween(durationMillis = 85))
                        }
                        launch {
                            heroTextSlidePx.animateTo(-textOutPx * dir, tween(durationMillis = 85))
                        }
                    }
                    displayedTextPage = page
                    heroTextSlidePx.snapTo(textInPx * dir)
                    coroutineScope {
                        launch {
                            heroTextAlpha.animateTo(1f, tween(durationMillis = 220, easing = silkyEase))
                        }
                        launch {
                            heroTextSlidePx.animateTo(0f, tween(durationMillis = 240, easing = silkyEase))
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(heroBottomBg),
            ) {
                val incoming = incomingHeroPageState
                val rightHeroArtUrl = if (incoming != null && heroTransitionDir > 0) incoming.artworkUrl else nextHeroTrack?.artworkUrl
                val rightHeroTrackId = if (incoming != null && heroTransitionDir > 0) incoming.trackId else nextHeroTrack?.id
                val leftHeroArtUrl = if (incoming != null && heroTransitionDir < 0) incoming.artworkUrl else prevHeroTrack?.artworkUrl
                val leftHeroTrackId = if (incoming != null && heroTransitionDir < 0) incoming.trackId else prevHeroTrack?.id

                // Lapis 1 (Dasar): Sampul aktif — membaca drag sinkron & spring HANYA di graphicsLayer (0ms lag, 120fps)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = scrollOffsetProvider() * 0.5f
                            val slideActive = incomingHeroPageState != null && incomingHeroReadyState
                            val baseOffset = if (slideActive) {
                                -heroCoverAnim.value * heroWidthPx * heroTransitionDir.toFloat()
                            } else {
                                val d = if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value
                                val hasNeighbor = (d < 0f && !rightHeroArtUrl.isNullOrBlank()) || (d > 0f && !leftHeroArtUrl.isNullOrBlank())
                                if (hasNeighbor) d else d * 0.25f
                            }
                            translationX = baseOffset
                        },
                ) {
                    val baseArt = settledHeroPageState.artworkUrl
                    if (!baseArt.isNullOrBlank()) {
                        val dataModel: Any = if (baseArt.startsWith("/")) File(baseArt) else baseArt
                        val cacheKey = settledHeroPageState.trackId?.let { "mupa_cover_$it" }
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(dataModel)
                                .size(768)
                                .apply {
                                    if (cacheKey != null) {
                                        memoryCacheKey(cacheKey)
                                        placeholderMemoryCacheKey(cacheKey)
                                    }
                                }
                                .crossfade(false)
                                .build(),
                            contentDescription = settledHeroPageState.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MupaPalette.TextPrimary.copy(alpha = 0.14f),
                                modifier = Modifier.size(96.dp),
                            )
                        }
                    }
                }

                // Lapis 2 (Preview Kanan / Next): langsung muncul mengikuti jari 1:1 tanpa jeda saat Hero digeser ke kiri!
                if (!rightHeroArtUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = scrollOffsetProvider() * 0.5f
                                val slideActive = incomingHeroPageState != null && incomingHeroReadyState && heroTransitionDir > 0
                                val baseOffset = if (slideActive) {
                                    -heroCoverAnim.value * heroWidthPx
                                } else {
                                    (if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value).coerceAtMost(0f)
                                }
                                alpha = if (baseOffset < -0.5f || slideActive) 1f else 0f
                                translationX = baseOffset + heroWidthPx
                            },
                    ) {
                        val dataModel: Any = if (rightHeroArtUrl.startsWith("/")) File(rightHeroArtUrl) else rightHeroArtUrl
                        val cacheKey = rightHeroTrackId?.let { "mupa_cover_$it" }
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(dataModel)
                                .size(768)
                                .apply {
                                    if (cacheKey != null) {
                                        memoryCacheKey(cacheKey)
                                        placeholderMemoryCacheKey(cacheKey)
                                    }
                                }
                                .crossfade(false)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            onSuccess = {
                                if (incoming != null && incoming.trackId == rightHeroTrackId) {
                                    incomingHeroReadyState = true
                                }
                            },
                            onError = {
                                if (incoming != null && incoming.trackId == rightHeroTrackId) {
                                    incomingHeroReadyState = true
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Lapis 3 (Preview Kiri / Prev): langsung muncul mengikuti jari 1:1 tanpa jeda saat Hero digeser ke kanan!
                if (!leftHeroArtUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = scrollOffsetProvider() * 0.5f
                                val slideActive = incomingHeroPageState != null && incomingHeroReadyState && heroTransitionDir < 0
                                val baseOffset = if (slideActive) {
                                    heroCoverAnim.value * heroWidthPx
                                } else {
                                    (if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value).coerceAtLeast(0f)
                                }
                                alpha = if (baseOffset > 0.5f || slideActive) 1f else 0f
                                translationX = baseOffset - heroWidthPx
                            },
                    ) {
                        val dataModel: Any = if (leftHeroArtUrl.startsWith("/")) File(leftHeroArtUrl) else leftHeroArtUrl
                        val cacheKey = leftHeroTrackId?.let { "mupa_cover_$it" }
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(dataModel)
                                .size(768)
                                .apply {
                                    if (cacheKey != null) {
                                        memoryCacheKey(cacheKey)
                                        placeholderMemoryCacheKey(cacheKey)
                                    }
                                }
                                .crossfade(false)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            onSuccess = {
                                if (incoming != null && incoming.trackId == leftHeroTrackId) {
                                    incomingHeroReadyState = true
                                }
                            },
                            onError = {
                                if (incoming != null && incoming.trackId == leftHeroTrackId) {
                                    incomingHeroReadyState = true
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Glow Ultra Dynamic halus (statis di luar layer cover)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (appearance.isOledMode) 0.22f else 0.28f },
                ) {
                    UltraDynamicBackground(
                        palette = activeHeroPalette,
                        headerOnly = true,
                    )
                }

                // Scrim status bar di atas + gradasi berlapis rapat ke heroBottomBg di bawah
                // sehingga area dekat bar Mood (Untukmu, Santai, Energi, Viral) 100% bebas kilatan putih
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.60f),
                                0.20f to Color.Black.copy(alpha = 0.22f),
                                0.46f to heroBottomBg.copy(alpha = 0.52f),
                                0.70f to heroBottomBg.copy(alpha = 0.90f),
                                0.86f to heroBottomBg.copy(alpha = 0.98f),
                                1.0f to heroBottomBg,
                            ),
                        ),
                )

                // Konten kiri-bawah Hero: sapaan, kicker berjarak, judul 32/36 Bold, subjudul 14, Putar + Racik ulang
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(
                            start = MupaSpacing.ScreenHorizontal,
                            end = MupaSpacing.ScreenHorizontal,
                            bottom = 20.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.labelLarge,
                        color = MupaPalette.TextPrimary.copy(alpha = 0.78f),
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer {
                            val d = if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value
                            val dragFrac = (abs(d) / heroWidthPx).coerceIn(0f, 1f)
                            alpha = (1f - 0.55f * dragFrac).coerceIn(0.25f, 1f)
                            translationX = d * 0.65f + heroTextSlidePx.value * 0.65f
                        },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val d = if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value
                                val dragFrac = (abs(d) / heroWidthPx).coerceIn(0f, 1f)
                                alpha = heroTextAlpha.value * (1f - 0.55f * dragFrac).coerceIn(0.25f, 1f)
                                translationX = heroTextSlidePx.value + d * 0.65f
                            },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = displayedTextPage.kicker,
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.6.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = activeHeroPalette.onAccent,
                            maxLines = 1,
                        )
                        Text(
                            text = displayedTextPage.title,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 32.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MupaPalette.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = displayedTextPage.subtitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = MupaPalette.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MupaPrimaryButton(
                                text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                                icon = Icons.Rounded.PlayArrow,
                                onClick = { onPlayPage(page) },
                            )
                            if (page.canReshuffle) {
                                IconButton(
                                    onClick = onReshuffleMix,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(MupaPalette.Background.copy(alpha = 0.65f))
                                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = mupaTr(
                                            id = "Racik ulang Mix Mupa",
                                            en = "Remix Mupa Mix",
                                            zh = "重新生成 Mupa 混音",
                                        ),
                                        tint = MupaPalette.TextPrimary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }

                        // Spacer kanan untuk titik paginasi yang melayang di sudut kanan-bawah
                        Spacer(modifier = Modifier.width(56.dp))
                    }
                }
            }
        }

        // Bar atas tetap di dalam Hero: logo glyph kiri-atas + MupaSourceSwitch kanan-atas
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(
                    start = MupaSpacing.ScreenHorizontal,
                    end = MupaSpacing.ScreenHorizontal,
                    top = topInset + 12.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MupaLogoGlyph(size = 28.dp)
            MupaSourceSwitch(
                activeSource = activeSource,
                onSwitch = { onSwitchSource?.invoke(it) },
                onDarkOverlay = true,
            )
        }

        // Titik paginasi kanan-bawah (hanya saat > 1 halaman)
        if (pages.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = MupaSpacing.ScreenHorizontal, bottom = 32.dp)
                    .testTag("mupa_hero_dots"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pages.forEachIndexed { idx, _ ->
                    val active = idx == currentPageIndex
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 20.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary else MupaPalette.TextPrimary.copy(alpha = 0.35f),
                            ),
                    )
                }
            }
        }
    }
}
