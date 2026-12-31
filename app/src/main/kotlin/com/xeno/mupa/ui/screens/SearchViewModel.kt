package com.xeno.mupa.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import com.xeno.mupa.data.recognition.MupaSongRecognizer
import com.xeno.mupa.data.recognition.SongRecognitionPhase
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaGenreCard
import com.xeno.mupa.core.designsystem.component.MupaKineticSavePillButton
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaRankedTrackRow
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaSearchRegionConfig
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.CatalogRelease
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.SearchSmartFilter
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.ui.components.MupaAddToPlaylistSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

enum class SearchScope(val label: String) {
    ALL("Semua"),
    SONGS("Lagu"),
    ALBUMS("Album"),
    PLAYLISTS("Playlist"),
    ARTISTS("Artis"),
}

@Immutable
data class SearchUiState(
    val query: String = "",
    val activeScope: SearchScope = SearchScope.ALL,
    val smartFilter: SearchSmartFilter = SearchSmartFilter.OFFICIAL_CLEAN,
    val searchRegion: SearchRegion = MupaSearchRegionConfig.activeRegion,
    val source: AudioSourceType = AudioSourceType.STREAMING,
    val results: List<Track> = emptyList(),
    val topArtist: Artist? = null,
    val topTrack: Track? = null,
    val smartSuggestions: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val correctedQuery: String? = null,
    val artists: List<Artist> = emptyList(),
    val releases: List<CatalogRelease> = emptyList(),
    val publicPlaylists: List<RemotePublicPlaylistItem> = emptyList(),
    val personalSceneTags: List<String> = listOf("#phonk", "#montagem", "#anime", "#indogalau", "#chill"),
    val openArtist: Artist? = null,
    val artistTopTracks: List<Track> = emptyList(),
    val artistReleases: List<CatalogRelease> = emptyList(),
    val artistRelated: List<Artist> = emptyList(),
    val openArtistMonthlyListeners: String? = null,
    val openArtistSubscribers: String? = null,
    val openArtistFanCount: Int = 0,
    val openArtistBiography: String? = null,
    val openArtistBannerUrl: String? = null,
    val isArtistLoading: Boolean = false,
    val openRelease: CatalogRelease? = null,
    val releaseTracks: List<Track> = emptyList(),
    val isReleaseLoading: Boolean = false,
    val recentQueries: List<String> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    val trendingTracks: List<Track> = emptyList(),
    val trendingArtists: List<Artist> = emptyList(),
    val favoriteTrackIds: Set<String> = emptySet(),
    val favoriteMatchKeys: Set<String> = emptySet(),
    val savedCollectionIds: Set<String> = emptySet(),
    val offlineTrackIds: Set<String> = emptySet(),
    val localImportTrackKeys: Set<String> = emptySet(),
    val downloadProgress: Map<String, Float> = emptyMap(),
    val userPlaylists: List<MupaUserPlaylist> = emptyList(),
    val isLoading: Boolean = false,
    val isMaxSearchMode: Boolean = false,
    val isLoadingMaxSearch: Boolean = false,
    val isSpotifyConnected: Boolean = false,
    val spotifyOnlyFilter: Boolean = false,
    val hasSearched: Boolean = false,
    val errorMessage: String? = null,
) {
    fun isTrackInLocalImports(track: Track): Boolean {
        if (track.sourceType == AudioSourceType.LOCAL) return true
        return OfflineDownloadRepository.buildDuplicateKeys(track).any { it in localImportTrackKeys }
    }

    fun filteredForDisplay(): SearchUiState {
        if (!spotifyOnlyFilter) return this
        val spTracks = results.filter { it.id.startsWith("sp_") }
        val spArtists = artists.filter { it.id.startsWith("sp_art_") }
        val spReleases = releases.filter { it.id.startsWith("sp_alb_") }
        val spPlaylists = publicPlaylists.filter { it.id.startsWith("sp_pl_") }
        return copy(
            results = spTracks,
            artists = spArtists,
            releases = spReleases,
            publicPlaylists = spPlaylists,
            topArtist = topArtist?.takeIf { it.id.startsWith("sp_art_") } ?: spArtists.firstOrNull(),
            topTrack = topTrack?.takeIf { it.id.startsWith("sp_") } ?: spTracks.firstOrNull(),
        )
    }
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val musicSource: MusicSource,
    private val catalogAggregator: MultiProviderCatalogAggregator,
    private val preferencesRepository: PreferencesRepository,
    private val favoritesRepository: FavoritesRepository,
    private val userPlaylistStore: UserPlaylistStore,
    private val offlineDownloadRepository: OfflineDownloadRepository,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val networkMonitor: com.xeno.mupa.performance.NetworkConnectivityMonitor,
) : ViewModel() {

    private val recentStoreFile = File(appContext.filesDir, "mupa_recent_searches.json")
    private val recentTracksStoreFile = File(appContext.filesDir, "mupa_recent_search_tracks.json")
    private val recentJson = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private var detailJob: Job? = null
    private data class LocalSearchBundle(
        val tracks: List<Track>,
        val artists: List<Artist>,
        val releases: List<CatalogRelease>,
    )
    @Volatile
    private var cachedLocalAllBundle: LocalSearchBundle? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = runCatching {
                if (recentStoreFile.exists()) {
                    recentJson.decodeFromString<List<String>>(recentStoreFile.readText()).take(10)
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
            val savedTracks = loadRecentTracksFromDisk()
            if (saved.isNotEmpty() || savedTracks.isNotEmpty()) {
                _uiState.update { it.copy(recentQueries = saved, recentTracks = savedTracks) }
            }
        }
        viewModelScope.launch {
            favoritesRepository.favoriteIds.collect { ids ->
                _uiState.update { it.copy(favoriteTrackIds = ids) }
            }
        }
        viewModelScope.launch {
            favoritesRepository.favoriteMatchKeys.collect { keys ->
                _uiState.update { it.copy(favoriteMatchKeys = keys) }
            }
        }
        viewModelScope.launch {
            offlineDownloadRepository.offlineTrackIds.collect { ids ->
                _uiState.update { it.copy(offlineTrackIds = ids) }
            }
        }
        viewModelScope.launch {
            offlineDownloadRepository.localImportTrackKeys.collect { keys ->
                _uiState.update { it.copy(localImportTrackKeys = keys) }
            }
        }
        viewModelScope.launch {
            com.xeno.mupa.data.spotify.MupaSpotifyAuthStore.state.collect { auth ->
                val connected = auth.isSignedIn && !auth.isTokenExpired
                _uiState.update { st ->
                    st.copy(
                        isSpotifyConnected = connected,
                        spotifyOnlyFilter = if (connected) st.spotifyOnlyFilter else false,
                    )
                }
            }
        }
        viewModelScope.launch {
            offlineDownloadRepository.activeProgress.collect { map ->
                _uiState.update { it.copy(downloadProgress = map) }
            }
        }
        viewModelScope.launch {
            userPlaylistStore.savedCollections
                .map { cols -> cols.mapTo(HashSet()) { it.id } }
                .distinctUntilChanged()
                .collect { ids ->
                    _uiState.update { it.copy(savedCollectionIds = ids) }
                }
        }
        viewModelScope.launch {
            listeningStatsRepository.stats
                .map { it.tasteProfile.sceneTags }
                .distinctUntilChanged()
                .collect { tags ->
                    if (tags.isNotEmpty()) {
                        _uiState.update { it.copy(personalSceneTags = tags) }
                    }
                }
        }
        viewModelScope.launch {
            userPlaylistStore.playlists.collect { pls ->
                _uiState.update { it.copy(userPlaylists = pls) }
            }
        }
        // v5.4.0 Multi-Regional Cold-Start Fix: tunggu emisi pertama searchRegion dari DataStore
        // sebelum memuat trendingTracks & trendingArtists (tidak lagi salah memuat ID saat user pilih JP/KR/US!)
        // dan ikut segarkan trendingArtists saat user mengganti region!
        var initializedRegion = false
        viewModelScope.launch {
            preferencesRepository.userPreferences
                .map { it.searchRegion }
                .distinctUntilChanged()
                .collect { region ->
                    MupaSearchRegionConfig.activeRegion = region
                    val firstEmit = !initializedRegion
                    initializedRegion = true
                    _uiState.update { it.copy(searchRegion = region) }
                    launch {
                        val refreshedCharts = runSuspendCatching { catalogAggregator.getLiveChartTracks(limit = 10) }
                            .getOrDefault(emptyList())
                        if (refreshedCharts.isNotEmpty()) {
                            _uiState.update { it.copy(trendingTracks = refreshedCharts) }
                        }
                    }
                    launch {
                        val refreshedArtists = runSuspendCatching { catalogAggregator.getLiveChartArtists(limit = 10) }
                            .getOrDefault(emptyList())
                        if (refreshedArtists.isNotEmpty()) {
                            _uiState.update { it.copy(trendingArtists = refreshedArtists) }
                        }
                    }
                    if (!firstEmit) {
                        val st = _uiState.value
                        if (st.query.isNotBlank() && st.source == AudioSourceType.STREAMING) {
                            triggerSearch(
                                query = st.query,
                                scope = st.activeScope,
                                source = st.source,
                                immediate = true,
                                maxMode = st.isMaxSearchMode,
                                smartFilter = st.smartFilter,
                            )
                        }
                    }
                }
        }
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                if (online) {
                    if (_uiState.value.trendingTracks.isEmpty()) {
                        launch {
                            val refreshedCharts = runSuspendCatching { catalogAggregator.getLiveChartTracks(limit = 10) }
                                .getOrDefault(emptyList())
                            if (refreshedCharts.isNotEmpty()) {
                                _uiState.update { it.copy(trendingTracks = refreshedCharts) }
                            }
                        }
                    }
                    if (_uiState.value.trendingArtists.isEmpty()) {
                        launch {
                            val refreshedArtists = runSuspendCatching { catalogAggregator.getLiveChartArtists(limit = 10) }
                                .getOrDefault(emptyList())
                            if (refreshedArtists.isNotEmpty()) {
                                _uiState.update { it.copy(trendingArtists = refreshedArtists) }
                            }
                        }
                    }
                }
            }
        }
        var initializedSource = false
        viewModelScope.launch {
            preferencesRepository.userPreferences
                .map { it.activeSource }
                .distinctUntilChanged()
                .collect { src ->
                    val firstEmit = !initializedSource
                    initializedSource = true
                    if (_uiState.value.source != src) {
                        val instantLocal = if (src == AudioSourceType.LOCAL && _uiState.value.query.isBlank()) cachedLocalAllBundle else null
                        _uiState.update {
                            it.copy(
                                source = src,
                                openArtist = if (firstEmit) it.openArtist else null,
                                openRelease = if (firstEmit) it.openRelease else null,
                                results = instantLocal?.tracks ?: if (src == AudioSourceType.STREAMING && it.query.isBlank()) emptyList() else it.results,
                                artists = instantLocal?.artists ?: if (src == AudioSourceType.STREAMING && it.query.isBlank()) emptyList() else it.artists,
                                releases = instantLocal?.releases ?: if (src == AudioSourceType.STREAMING && it.query.isBlank()) emptyList() else it.releases,
                                isLoading = false,
                            )
                        }
                        if (_uiState.value.openArtist == null && (_uiState.value.query.isNotBlank() || src == AudioSourceType.LOCAL)) {
                            kotlinx.coroutines.yield()
                            triggerSearch(_uiState.value.query, _uiState.value.activeScope, src, immediate = true)
                        }
                    }
                }
        }
    }

    fun onQueryChange(query: String) {
        val trimmed = query.trim()
        val stateBefore = _uiState.value
        val localSuggestions = if (trimmed.isNotEmpty()) {
            buildLocalSuggestions(trimmed, stateBefore.recentQueries, stateBefore.recentTracks)
        } else {
            emptyList()
        }
        _uiState.update {
            it.copy(
                query = query,
                suggestions = localSuggestions,
                openArtist = null,
                openRelease = null,
                isMaxSearchMode = false,
                isLoadingMaxSearch = false,
            )
        }
        val state = _uiState.value
        if (query.isBlank()) {
            suggestJob?.cancel()
            if (state.source == AudioSourceType.STREAMING) {
                searchJob?.cancel()
                _uiState.update {
                    it.copy(
                        results = emptyList(),
                        topArtist = null,
                        topTrack = null,
                        smartSuggestions = emptyList(),
                        suggestions = emptyList(),
                        artists = emptyList(),
                        releases = emptyList(),
                        publicPlaylists = emptyList(),
                        isLoading = false,
                        isMaxSearchMode = false,
                        isLoadingMaxSearch = false,
                        hasSearched = false,
                        errorMessage = null,
                    )
                }
                return
            }
        } else if (state.source == AudioSourceType.STREAMING && trimmed.length >= 2) {
            requestLiveSuggestions(trimmed, localSuggestions)
        } else {
            suggestJob?.cancel()
        }
        triggerSearch(
            query = query,
            scope = state.activeScope,
            source = state.source,
            immediate = state.source == AudioSourceType.LOCAL,
            maxMode = false,
        )
    }

    fun dismissSuggestions() {
        suggestJob?.cancel()
        _uiState.update { it.copy(suggestions = emptyList()) }
    }

    private fun requestLiveSuggestions(trimmedQuery: String, localFallback: List<String>) {
        suggestJob?.cancel()
        suggestJob = viewModelScope.launch {
            delay(180L)
            val remote = runSuspendCatching {
                withTimeoutOrNull(1_500L) {
                    catalogAggregator.fetchLiveAutocomplete(trimmedQuery, limit = 6)
                }.orEmpty()
            }.getOrDefault(emptyList())
            val current = _uiState.value
            if (current.query.trim() != trimmedQuery || current.source != AudioSourceType.STREAMING) {
                return@launch
            }
            val recentPrefix = current.recentQueries.filter {
                it.startsWith(trimmedQuery, ignoreCase = true) && !it.equals(trimmedQuery, ignoreCase = true)
            }
            val merged = mergeSuggestions(
                primary = recentPrefix + remote,
                secondary = localFallback,
                query = trimmedQuery,
                limit = 6,
            )
            _uiState.update { it.copy(suggestions = merged) }
        }
    }

    private fun buildLocalSuggestions(
        query: String,
        recentQueries: List<String>,
        recentTracks: List<Track>,
    ): List<String> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val matchingRecent = recentQueries.filter { it.contains(trimmed, ignoreCase = true) }
            .sortedByDescending { it.startsWith(trimmed, ignoreCase = true) }
        val matchingTracks = buildList {
            recentTracks.forEach { tr ->
                if (tr.title.contains(trimmed, ignoreCase = true)) add(tr.title)
                if (tr.artistName.contains(trimmed, ignoreCase = true)) add(tr.artistName)
            }
        }
        val matchingTags = CURATED_SUGGESTION_TAGS.filter { it.contains(trimmed, ignoreCase = true) }
        return mergeSuggestions(
            primary = matchingRecent + matchingTracks,
            secondary = matchingTags,
            query = trimmed,
            limit = 6,
        )
    }

    private fun mergeSuggestions(
        primary: List<String>,
        secondary: List<String>,
        query: String,
        limit: Int = 6,
    ): List<String> {
        val trimmed = query.trim()
        val seen = HashSet<String>()
        val result = ArrayList<String>(limit)
        for (candidate in primary + secondary) {
            val clean = candidate.trim()
            if (clean.isEmpty() || clean.equals(trimmed, ignoreCase = true)) continue
            if (seen.add(clean.lowercase())) {
                result.add(clean)
                if (result.size >= limit) break
            }
        }
        return result
    }

    fun onSelectScope(scope: SearchScope) {
        _uiState.update { it.copy(activeScope = scope) }
    }

    fun onSelectSearchRegion(region: SearchRegion) {
        if (_uiState.value.searchRegion == region) return
        MupaSearchRegionConfig.activeRegion = region
        _uiState.update { it.copy(searchRegion = region) }
        viewModelScope.launch { preferencesRepository.setSearchRegion(region) }
    }

    fun onSelectSmartFilter(filter: SearchSmartFilter) {
        if (_uiState.value.smartFilter == filter) return
        _uiState.update { it.copy(smartFilter = filter) }
        val st = _uiState.value
        if (st.query.isNotBlank() && st.source == AudioSourceType.STREAMING) {
            triggerSearch(
                query = st.query,
                scope = st.activeScope,
                source = st.source,
                immediate = true,
                maxMode = st.isMaxSearchMode,
                smartFilter = filter,
            )
        }
    }

    fun onToggleSpotifyOnlyFilter() {
        _uiState.update { it.copy(spotifyOnlyFilter = !it.spotifyOnlyFilter) }
    }

    fun onToggleSource() {
        val next = if (_uiState.value.source == AudioSourceType.STREAMING) {
            AudioSourceType.LOCAL
        } else {
            AudioSourceType.STREAMING
        }
        onSwitchSource(next)
    }

    fun onSwitchSource(next: AudioSourceType) {
        if (_uiState.value.source == next) return
        suggestJob?.cancel()
        val instantLocal = if (next == AudioSourceType.LOCAL && _uiState.value.query.isBlank()) cachedLocalAllBundle else null
        _uiState.update {
            it.copy(
                source = next,
                suggestions = emptyList(),
                errorMessage = null,
                openArtist = null,
                openRelease = null,
                results = instantLocal?.tracks ?: if (next == AudioSourceType.STREAMING && it.query.isBlank()) emptyList() else it.results,
                artists = instantLocal?.artists ?: if (next == AudioSourceType.STREAMING && it.query.isBlank()) emptyList() else it.artists,
                releases = instantLocal?.releases ?: if (next == AudioSourceType.STREAMING && it.query.isBlank()) emptyList() else it.releases,
                isLoading = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { preferencesRepository.setActiveSource(next) }
        if (_uiState.value.query.isNotBlank() || next == AudioSourceType.LOCAL) {
            triggerSearch(_uiState.value.query, _uiState.value.activeScope, next, immediate = true)
        } else {
            _uiState.update {
                it.copy(
                    results = emptyList(),
                    topArtist = null,
                    artists = emptyList(),
                    releases = emptyList(),
                    publicPlaylists = emptyList(),
                    isLoading = false,
                    hasSearched = false,
                )
            }
        }
    }

    private fun persistRecentQueries(list: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { recentStoreFile.writeText(recentJson.encodeToString(list)) }
        }
    }

    private fun loadRecentTracksFromDisk(): List<Track> = runCatching {
        if (!recentTracksStoreFile.exists()) return emptyList()
        val arr = org.json.JSONArray(recentTracksStoreFile.readText())
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = obj.optString("title").takeIf { it.isNotBlank() } ?: continue
                val artist = obj.optString("artistName").ifBlank { "Mupa" }
                val sourceRaw = obj.optString("sourceType")
                val source = AudioSourceType.entries.firstOrNull { it.name == sourceRaw } ?: AudioSourceType.STREAMING
                add(
                    Track(
                        id = id,
                        title = title,
                        artistName = artist,
                        albumTitle = obj.optString("albumTitle").takeIf { it.isNotBlank() },
                        durationMs = obj.optLong("durationMs", 0L),
                        artworkUrl = obj.optString("artworkUrl").takeIf { it.isNotBlank() },
                        sourceType = source,
                    ),
                )
            }
        }.take(12)
    }.getOrDefault(emptyList())

    private fun persistRecentTracks(list: List<Track>) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val arr = org.json.JSONArray()
                list.take(12).forEach { t ->
                    arr.put(
                        org.json.JSONObject().apply {
                            put("id", t.id)
                            put("title", t.title)
                            put("artistName", t.artistName)
                            put("albumTitle", t.albumTitle.orEmpty())
                            put("durationMs", t.durationMs)
                            put("artworkUrl", t.artworkUrl.orEmpty())
                            put("sourceType", t.sourceType.name)
                        },
                    )
                }
                recentTracksStoreFile.writeText(arr.toString())
            }
        }
    }

    /** v2.6 Spotify-style Search Track History: simpan lagu yang diketuk setelah mencari! */
    fun recordRecentTrack(track: Track) {
        val updated = (listOf(track) + _uiState.value.recentTracks.filterNot { it.id == track.id }).take(12)
        _uiState.update { it.copy(recentTracks = updated) }
        persistRecentTracks(updated)
    }

    fun onRemoveRecentTrack(trackId: String) {
        val updated = _uiState.value.recentTracks.filterNot { it.id == trackId }
        _uiState.update { it.copy(recentTracks = updated) }
        persistRecentTracks(updated)
    }

    fun onSubmitQuery(query: String) {
        suggestJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            val updated = (listOf(trimmed) + _uiState.value.recentQueries.filterNot { it.equals(trimmed, true) }).take(10)
            _uiState.update { state ->
                state.copy(
                    query = trimmed,
                    recentQueries = updated,
                    suggestions = emptyList(),
                    openArtist = null,
                    openRelease = null,
                    isMaxSearchMode = false,
                    isLoadingMaxSearch = false,
                )
            }
            persistRecentQueries(updated)
        } else {
            _uiState.update { it.copy(suggestions = emptyList()) }
        }
        triggerSearch(trimmed, _uiState.value.activeScope, _uiState.value.source, immediate = true, maxMode = false)
    }

    /** Mode Max Search: menyisir mendalam hingga 120 hasil lintas semua katalog saat hasil standar belum cukup. */
    fun triggerMaxSearch() {
        val state = _uiState.value
        val trimmed = state.query.trim()
        if (trimmed.isEmpty() || state.source != AudioSourceType.STREAMING || state.isLoadingMaxSearch) return
        triggerSearch(
            query = trimmed,
            scope = state.activeScope,
            source = AudioSourceType.STREAMING,
            immediate = true,
            maxMode = true,
        )
    }

    fun onRemoveRecent(query: String) {
        val updated = _uiState.value.recentQueries.filterNot { it == query }
        _uiState.update { it.copy(recentQueries = updated) }
        persistRecentQueries(updated)
    }

    fun onClearAllRecent() {
        _uiState.update { it.copy(recentQueries = emptyList(), recentTracks = emptyList()) }
        persistRecentQueries(emptyList())
        persistRecentTracks(emptyList())
    }

    fun toggleFavoriteTrack(track: Track) {
        favoritesRepository.toggleFavorite(track)
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        userPlaylistStore.addTrackToPlaylist(playlistId, track)
    }

    fun createPlaylistWithTrack(name: String, track: Track) {
        val created = userPlaylistStore.createPlaylist(name, track.sourceType) ?: return
        userPlaylistStore.addTrackToPlaylist(created.id, track)
    }

    fun toggleDownloadTrack(track: Track) {
        if (offlineDownloadRepository.isDownloaded(track.id)) {
            offlineDownloadRepository.deleteDownload(track.id)
        } else {
            offlineDownloadRepository.downloadTrack(track, showFeedback = true)
        }
    }

    fun downloadTracks(tracks: List<Track>) {
        offlineDownloadRepository.downloadTracks(tracks)
    }

    fun openArtist(artist: Artist) {
        detailJob?.cancel()
        val streamingArtist = artist.copy(sourceType = AudioSourceType.STREAMING)
        val initialReleases = _uiState.value.releases.filter {
            !it.id.startsWith("local_album_") && it.artistName.equals(streamingArtist.name, ignoreCase = true)
        }
        _uiState.update {
            it.copy(
                openArtist = streamingArtist,
                openRelease = null,
                artistTopTracks = emptyList(),
                artistReleases = initialReleases,
                artistRelated = emptyList(),
                openArtistMonthlyListeners = null,
                openArtistSubscribers = null,
                openArtistFanCount = 0,
                openArtistBiography = null,
                openArtistBannerUrl = null,
                isArtistLoading = true,
            )
        }
        detailJob = viewModelScope.launch {
            val profile = catalogAggregator.getArtistProfile(streamingArtist)
            _uiState.update { state ->
                if (state.openArtist?.id != streamingArtist.id) return@update state
                state.copy(
                    artistTopTracks = profile.topTracks,
                    artistReleases = profile.releases.ifEmpty { initialReleases },
                    artistRelated = profile.relatedArtists,
                    openArtistMonthlyListeners = profile.monthlyListenerCount,
                    openArtistSubscribers = profile.subscriberCountText,
                    openArtistFanCount = profile.deezerFanCount,
                    openArtistBiography = profile.biography,
                    openArtistBannerUrl = profile.bannerArtworkUrl,
                    isArtistLoading = false,
                )
            }
        }
    }

    fun openRelease(release: CatalogRelease) {
        detailJob?.cancel()
        _uiState.update {
            it.copy(
                openRelease = release,
                releaseTracks = release.cachedTracks,
                isReleaseLoading = true,
            )
        }
        detailJob = viewModelScope.launch {
            val tracks = catalogAggregator.getReleaseTracks(release)
            _uiState.update { state ->
                if (state.openRelease?.id != release.id) return@update state
                state.copy(
                    releaseTracks = tracks.ifEmpty { release.cachedTracks },
                    isReleaseLoading = false,
                )
            }
        }
    }

    /** Mupa v3.7.0 (Pilar 1): Simpan / Batal Simpan Album, EP, atau Playlist Publik ke Pustaka. */
    fun toggleSaveRelease(release: CatalogRelease, tracks: List<Track>) {
        userPlaylistStore.toggleSaveCollection(
            id = release.id,
            title = release.title,
            subtitle = release.artistName,
            artworkUrl = release.artworkUrl,
            collectionType = release.releaseType,
            releaseYear = release.releaseYear,
            tracks = tracks.ifEmpty { release.cachedTracks },
        )
    }

    fun closeDetail() {
        detailJob?.cancel()
        _uiState.update { state ->
            when {
                state.openRelease != null -> state.copy(
                    openRelease = null,
                    releaseTracks = emptyList(),
                    isReleaseLoading = false,
                )
                state.openArtist != null -> state.copy(
                    openArtist = null,
                    artistTopTracks = emptyList(),
                    artistReleases = emptyList(),
                    artistRelated = emptyList(),
                    openArtistMonthlyListeners = null,
                    openArtistSubscribers = null,
                    openArtistFanCount = 0,
                    openArtistBiography = null,
                    openArtistBannerUrl = null,
                    isArtistLoading = false,
                )
                else -> state
            }
        }
    }

    fun retry() {
        triggerSearch(_uiState.value.query, _uiState.value.activeScope, _uiState.value.source, immediate = true)
    }

    private fun triggerSearch(
        query: String,
        scope: SearchScope,
        source: AudioSourceType,
        immediate: Boolean,
        maxMode: Boolean = false,
        smartFilter: SearchSmartFilter = _uiState.value.smartFilter,
    ) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (!immediate && source == AudioSourceType.STREAMING) {
                delay(240L)
            }
            if (maxMode) {
                _uiState.update { it.copy(isLoadingMaxSearch = true, errorMessage = null) }
            } else {
                _uiState.update { it.copy(isLoading = true, isMaxSearchMode = false, isLoadingMaxSearch = false, errorMessage = null) }
            }
            if (source == AudioSourceType.LOCAL) {
                musicSource.searchTracks(query, AudioSourceType.LOCAL)
                    .onSuccess { list ->
                        val bundle = kotlinx.coroutines.withContext(Dispatchers.Default) {
                            val localArtists = list
                                .groupBy { it.artistName.trim().lowercase() }
                                .values
                                .mapNotNull { grp ->
                                    val first = grp.firstOrNull() ?: return@mapNotNull null
                                    Artist(
                                        id = "local_artist_${first.artistName.lowercase().hashCode()}",
                                        name = first.artistName,
                                        artworkUrl = grp.firstNotNullOfOrNull { it.artworkUrl },
                                        sourceType = AudioSourceType.LOCAL,
                                    )
                                }
                            val localReleases = list
                                .filter { !it.albumTitle.isNullOrBlank() }
                                .groupBy { "${it.albumTitle!!.trim().lowercase()}|${it.artistName.lowercase()}" }
                                .values
                                .map { grp ->
                                    val first = grp.first()
                                    CatalogRelease(
                                        id = "local_album_${first.albumTitle.hashCode()}",
                                        title = first.albumTitle ?: "Album",
                                        artistName = first.artistName,
                                        artworkUrl = grp.firstNotNullOfOrNull { it.artworkUrl },
                                        releaseType = if (grp.size <= 1) "Single" else "Album",
                                        trackCount = grp.size,
                                        cachedTracks = grp,
                                    )
                                }
                            LocalSearchBundle(list, localArtists, localReleases)
                        }
                        if (query.isBlank()) {
                            cachedLocalAllBundle = bundle
                        }
                        _uiState.update {
                            it.copy(
                                results = bundle.tracks,
                                topArtist = null,
                                topTrack = bundle.tracks.firstOrNull()?.takeIf { query.trim().length >= 2 },
                                smartSuggestions = emptyList(),
                                artists = bundle.artists,
                                releases = bundle.releases,
                                isLoading = false,
                                isMaxSearchMode = false,
                                isLoadingMaxSearch = false,
                                hasSearched = true,
                                errorMessage = null,
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isLoadingMaxSearch = false,
                                hasSearched = true,
                                errorMessage = err.message ?: "Pencarian lokal gagal.",
                            )
                        }
                    }
                return@launch
            }

            // Streaming: aliran progresif lintas 4 provider (standar hingga 60 lagu, Mode Max hingga 120 lagu!)
            val targetLimit = if (maxMode) MAX_DEEP_SEARCH_TRACKS else MAX_SEARCH_TRACKS
            var emittedAny = false
            catalogAggregator.observeSearchRichProgressive(
                query = query,
                trackLimit = targetLimit,
                maxMode = maxMode,
                smartFilter = smartFilter,
            )
                .collect { bundle ->
                    emittedAny = true
                    _uiState.update {
                        it.copy(
                            results = bundle.tracks,
                            topArtist = bundle.topArtist,
                            topTrack = bundle.topTrack,
                            smartSuggestions = bundle.smartSuggestions,
                            correctedQuery = bundle.correctedQuery,
                            artists = bundle.artists,
                            releases = bundle.releases,
                            publicPlaylists = bundle.publicPlaylists,
                            isLoading = false,
                            isMaxSearchMode = maxMode || bundle.isMaxMode,
                            hasSearched = true,
                            errorMessage = null,
                        )
                    }
                }
            _uiState.update { it.copy(isLoading = false, isLoadingMaxSearch = false) }
            if (!emittedAny && !maxMode) {
                _uiState.update {
                    it.copy(
                        results = emptyList(),
                        topArtist = null,
                        topTrack = null,
                        smartSuggestions = emptyList(),
                        artists = emptyList(),
                        releases = emptyList(),
                        isLoading = false,
                        isLoadingMaxSearch = false,
                        hasSearched = true,
                        errorMessage = null,
                    )
                }
            }
        }
    }

    companion object {
        const val MAX_SEARCH_TRACKS = 60
        const val MAX_DEEP_SEARCH_TRACKS = 120
        private val CURATED_SUGGESTION_TAGS = listOf(
            "Chill",
            "Fokus",
            "J-Pop",
            "Slowed",
            "Akustik",
            "Viral",
            "Phonk",
            "Lo-Fi",
            "Anime OST",
            "Indo Galau",
            "Indie",
            "K-Pop",
        )
    }
}

