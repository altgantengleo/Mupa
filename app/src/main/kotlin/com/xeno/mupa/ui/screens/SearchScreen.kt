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
import javax.inject.Inject

enum class SearchScope(val label: String) {
    ALL("Semua"),
    SONGS("Lagu"),
    ALBUMS("Album"),
    PLAYLISTS("Playlist"),
    ARTISTS("Artis"),
}

private enum class SearchViewLayer {
    RESULTS,
    ARTIST_DETAIL,
    RELEASE_DETAIL,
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
    val correctedQuery: String? = null,
    val artists: List<Artist> = emptyList(),
    val releases: List<CatalogRelease> = emptyList(),
    val publicPlaylists: List<RemotePublicPlaylistItem> = emptyList(),
    val personalSceneTags: List<String> = listOf("#phonk", "#montagem", "#anime", "#indogalau", "#chill"),
    val openArtist: Artist? = null,
    val artistTopTracks: List<Track> = emptyList(),
    val artistReleases: List<CatalogRelease> = emptyList(),
    val artistRelated: List<Artist> = emptyList(),
    val isArtistLoading: Boolean = false,
    val openRelease: CatalogRelease? = null,
    val releaseTracks: List<Track> = emptyList(),
    val isReleaseLoading: Boolean = false,
    val recentQueries: List<String> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    val trendingTracks: List<Track> = emptyList(),
    val trendingArtists: List<Artist> = emptyList(),
    val favoriteTrackIds: Set<String> = emptySet(),
    val savedCollectionIds: Set<String> = emptySet(),
    val offlineTrackIds: Set<String> = emptySet(),
    val localImportTrackKeys: Set<String> = emptySet(),
    val downloadProgress: Map<String, Float> = emptyMap(),
    val userPlaylists: List<MupaUserPlaylist> = emptyList(),
    val isLoading: Boolean = false,
    val isMaxSearchMode: Boolean = false,
    val isLoadingMaxSearch: Boolean = false,
    val hasSearched: Boolean = false,
    val errorMessage: String? = null,
) {
    fun isTrackInLocalImports(track: Track): Boolean {
        if (track.sourceType == AudioSourceType.LOCAL) return true
        return OfflineDownloadRepository.buildDuplicateKeys(track).any { it in localImportTrackKeys }
    }
}

private data class ExploreGenreItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val query: String,
    val startColor: Color,
    val endColor: Color,
    val icon: ImageVector,
)

private val ExploreGenres = listOf(
    ExploreGenreItem("phonk", "Phonk & Drift", "Bass, drift & slowed", "phonk drift", Color(0xFF2B201F), Color(0xFF171519), Icons.Rounded.Whatshot),
    ExploreGenreItem("montagem", "Funk & Montagem", "Brazilian phonk & EP", "montagem phonk funk", Color(0xFF281F26), Color(0xFF16151B), Icons.Rounded.Bolt),
    ExploreGenreItem("anime", "J-Pop & Anime", "OST, Yoasobi & Radwimps", "anime ost jpop", Color(0xFF1E242E), Color(0xFF15161C), Icons.Rounded.Public),
    ExploreGenreItem("galau", "Indo Galau", "Pop & balada Indonesia", "lagu pop galau indonesia", Color(0xFF272125), Color(0xFF16151B), Icons.Rounded.Nightlight),
    ExploreGenreItem("chill", "Santai & Lo-Fi", "Akustik & chill beats", "chill acoustic lofi", Color(0xFF1F2729), Color(0xFF15181C), Icons.Rounded.Headphones),
    ExploreGenreItem("indie", "Indie & K-Pop", "Alternatif & populer Asia", "indie kpop hits", Color(0xFF26231D), Color(0xFF16161B), Icons.Rounded.MusicNote),
)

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
) : ViewModel() {

    private val recentStoreFile = File(appContext.filesDir, "mupa_recent_searches.json")
    private val recentTracksStoreFile = File(appContext.filesDir, "mupa_recent_search_tracks.json")
    private val recentJson = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var detailJob: Job? = null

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
        viewModelScope.launch {
            val charts = runCatching { catalogAggregator.getLiveChartTracks(limit = 10) }.getOrDefault(emptyList())
            if (charts.isNotEmpty()) {
                _uiState.update { it.copy(trendingTracks = charts) }
            }
        }
        viewModelScope.launch {
            val famousArtists = runCatching { catalogAggregator.getLiveChartArtists(limit = 10) }.getOrDefault(emptyList())
            if (famousArtists.isNotEmpty()) {
                _uiState.update { it.copy(trendingArtists = famousArtists) }
            }
        }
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
                    if (!firstEmit) {
                        val refreshedCharts = runCatching { catalogAggregator.getLiveChartTracks(limit = 10) }
                            .getOrDefault(emptyList())
                        if (refreshedCharts.isNotEmpty()) {
                            _uiState.update { it.copy(trendingTracks = refreshedCharts) }
                        }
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
        var initializedSource = false
        viewModelScope.launch {
            preferencesRepository.userPreferences
                .map { it.activeSource }
                .distinctUntilChanged()
                .collect { src ->
                    val firstEmit = !initializedSource
                    initializedSource = true
                    if (_uiState.value.source != src) {
                        _uiState.update {
                            it.copy(
                                source = src,
                                openArtist = if (firstEmit) it.openArtist else null,
                                openRelease = if (firstEmit) it.openRelease else null,
                            )
                        }
                        if (_uiState.value.openArtist == null && (_uiState.value.query.isNotBlank() || src == AudioSourceType.LOCAL)) {
                            triggerSearch(_uiState.value.query, _uiState.value.activeScope, src, immediate = true)
                        }
                    }
                }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update {
            it.copy(
                query = query,
                openArtist = null,
                openRelease = null,
                isMaxSearchMode = false,
                isLoadingMaxSearch = false,
            )
        }
        val state = _uiState.value
        if (query.isBlank() && state.source == AudioSourceType.STREAMING) {
            searchJob?.cancel()
            _uiState.update {
                it.copy(
                    results = emptyList(),
                    topArtist = null,
                    topTrack = null,
                    smartSuggestions = emptyList(),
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
        triggerSearch(
            query = query,
            scope = state.activeScope,
            source = state.source,
            immediate = state.source == AudioSourceType.LOCAL,
            maxMode = false,
        )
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
        _uiState.update {
            it.copy(
                source = next,
                errorMessage = null,
                openArtist = null,
                openRelease = null,
            )
        }
        viewModelScope.launch { preferencesRepository.setActiveSource(next) }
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
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            val updated = (listOf(trimmed) + _uiState.value.recentQueries.filterNot { it.equals(trimmed, true) }).take(10)
            _uiState.update { state ->
                state.copy(
                    query = trimmed,
                    recentQueries = updated,
                    openArtist = null,
                    openRelease = null,
                    isMaxSearchMode = false,
                    isLoadingMaxSearch = false,
                )
            }
            persistRecentQueries(updated)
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
                        _uiState.update {
                            it.copy(
                                results = list,
                                topArtist = null,
                                topTrack = list.firstOrNull()?.takeIf { query.trim().length >= 2 },
                                smartSuggestions = emptyList(),
                                artists = localArtists,
                                releases = localReleases,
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSelectScope: (SearchScope) -> Unit,
    onSelectSmartFilter: (SearchSmartFilter) -> Unit = {},
    onSelectSearchRegion: (SearchRegion) -> Unit = {},
    onToggleSource: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onTriggerMaxSearch: () -> Unit = {},
    onRemoveRecent: (String) -> Unit,
    onRemoveRecentTrack: (String) -> Unit = {},
    onPlayTrack: (List<Track>, Int) -> Unit,
    onRetry: () -> Unit,
    onClearAllRecent: () -> Unit = {},
    onImportLocalFiles: () -> Unit = {},
    onSwitchSource: ((AudioSourceType) -> Unit)? = null,
    onPlayFromSearch: ((Track) -> Unit)? = null,
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)? = null,
    onOpenArtist: (Artist) -> Unit = {},
    onOpenRelease: (CatalogRelease) -> Unit = {},
    onToggleSaveRelease: (CatalogRelease, List<Track>) -> Unit = { _, _ -> },
    onCloseDetail: () -> Unit = {},
    favoriteArtists: List<Artist> = emptyList(),
    followedArtistIds: Set<String> = emptySet(),
    onToggleFollowArtist: (Artist) -> Unit = {},
    onToggleFavoriteTrack: (Track) -> Unit = {},
    onAddTrackToPlaylist: (String, Track) -> Unit = { _, _ -> },
    onCreatePlaylistWithTrack: (String, Track) -> Unit = { _, _ -> },
    onToggleDownloadTrack: (Track) -> Unit = {},
    onDownloadTracks: (List<Track>) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    scrollToTopSignal: Int = 0,
    modifier: Modifier = Modifier,
) {
    var contextTrack by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var showRegionSheet by remember { mutableStateOf(false) }
    var showSongRecognitionSheet by remember { mutableStateOf(false) }
    val searchCtx = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showSongRecognitionSheet = true
        }
    }

    if (showSongRecognitionSheet) {
        MupaSongRecognitionSheet(
            onDismiss = { showSongRecognitionSheet = false },
            onUseMatchedQuery = { matchedQuery ->
                showSongRecognitionSheet = false
                if (uiState.source != AudioSourceType.STREAMING) {
                    if (onSwitchSource != null) onSwitchSource(AudioSourceType.STREAMING) else onToggleSource()
                }
                onQueryChange(matchedQuery)
                onSubmitQuery(matchedQuery)
            },
        )
    }

    MupaFilterSheet(
        visible = showRegionSheet,
        title = "Wilayah Pencarian",
        options = SearchRegion.entries.map { "${it.displayName} (${it.shortBadge})" },
        selectedIndex = SearchRegion.entries.indexOf(uiState.searchRegion).coerceAtLeast(0),
        onSelect = { idx ->
            SearchRegion.entries.getOrNull(idx)?.let(onSelectSearchRegion)
        },
        onDismiss = { showRegionSheet = false },
    )

    MupaAddToPlaylistSheet(
        track = trackForPlaylistSheet,
        playlists = uiState.userPlaylists.filter {
            val targetSrc = trackForPlaylistSheet?.sourceType ?: uiState.source
            it.sourceType == targetSrc
        },
        onDismiss = { trackForPlaylistSheet = null },
        onSelectPlaylist = onAddTrackToPlaylist,
        onCreatePlaylistWithTrack = onCreatePlaylistWithTrack,
    )

    contextTrack?.let { tr ->
        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
        val isFav = tr.isFavorite || tr.id in uiState.favoriteTrackIds
        MupaTrackContextSheet(
            visible = true,
            title = disp.title,
            subtitle = disp.subtitle,
            artworkUrl = tr.artworkUrl,
            isFavorite = isFav,
            onDismiss = { contextTrack = null },
            onToggleFavorite = { onToggleFavoriteTrack(tr) },
            onAddToPlaylist = { trackForPlaylistSheet = tr },
            isDownloaded = tr.id in uiState.offlineTrackIds,
            isAlreadyInLocal = tr.sourceType == AudioSourceType.STREAMING && uiState.isTrackInLocalImports(tr),
            downloadProgress = uiState.downloadProgress[tr.id],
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
                        id = "search_art_${tr.artistName.lowercase().hashCode()}",
                        name = tr.artistName,
                        artworkUrl = tr.artworkUrl,
                        sourceType = tr.sourceType,
                    ),
                )
            },
        )
    }
    val activeLayer = when {
        uiState.openRelease != null -> SearchViewLayer.RELEASE_DETAIL
        uiState.openArtist != null -> SearchViewLayer.ARTIST_DETAIL
        else -> SearchViewLayer.RESULTS
    }

    BackHandler(enabled = activeLayer != SearchViewLayer.RESULTS) {
        onCloseDetail()
    }

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0 && activeLayer != SearchViewLayer.RESULTS) {
            onCloseDetail()
        }
    }

    AnimatedContent(
        targetState = activeLayer,
        transitionSpec = {
            val goingDeeper = targetState.ordinal > initialState.ordinal
            if (goingDeeper) {
                (slideInHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(300),
                    initialOffsetX = { fullWidth -> (fullWidth * 0.26f).toInt() },
                ) + fadeIn(animationSpec = MupaMotion.standardTween(200))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = MupaMotion.emphasizedTween(300),
                        targetOffsetX = { fullWidth -> -(fullWidth * 0.10f).toInt() },
                    ) + fadeOut(animationSpec = MupaMotion.standardTween(160)))
            } else {
                (slideInHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(280),
                    initialOffsetX = { fullWidth -> -(fullWidth * 0.10f).toInt() },
                ) + fadeIn(animationSpec = MupaMotion.standardTween(200))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = MupaMotion.emphasizedTween(280),
                        targetOffsetX = { fullWidth -> (fullWidth * 0.26f).toInt() },
                    ) + fadeOut(animationSpec = MupaMotion.standardTween(160)))
            }
        },
        label = "search_detail_transition",
        modifier = modifier.fillMaxSize(),
    ) { layer ->
        when (layer) {
            SearchViewLayer.RELEASE_DETAIL -> {
                val release = uiState.openRelease
                if (release != null) {
                    SearchReleaseDetailView(
                        release = release,
                        tracks = uiState.releaseTracks,
                        isLoading = uiState.isReleaseLoading,
                        isSaved = release.id in uiState.savedCollectionIds,
                        onToggleSave = { onToggleSaveRelease(release, uiState.releaseTracks) },
                        stripArtistName = stripArtistName,
                        currentPlayingTrackId = currentPlayingTrackId,
                        contentPadding = contentPadding,
                        onBack = onCloseDetail,
                        onDownloadAll = { onDownloadTracks(uiState.releaseTracks) },
                        onPlayAll = { list, idx -> onPlayTrack(list, idx) },
                        onPlayShuffled = { list ->
                            if (onPlayShuffled != null) {
                                onPlayShuffled(
                                    list,
                                    QueueSource.PlaylistOrAlbum(
                                        collectionId = release.id,
                                        title = release.title,
                                        isAlbum = true,
                                    ),
                                )
                            } else {
                                onPlayTrack(list.shuffled(), 0)
                            }
                        },
                        onTrackMore = { contextTrack = it },
                    )
                }
            }

            SearchViewLayer.ARTIST_DETAIL -> {
                val artist = uiState.openArtist
                if (artist != null) {
                    val isArtistFollowed = artist.id in followedArtistIds ||
                        favoriteArtists.any { it.name.trim().equals(artist.name.trim(), ignoreCase = true) }
                    SearchArtistDetailView(
                        artist = artist,
                        topTracks = uiState.artistTopTracks,
                        releases = uiState.artistReleases,
                        relatedArtists = uiState.artistRelated,
                        isLoading = uiState.isArtistLoading,
                        isFollowed = isArtistFollowed,
                        stripArtistName = stripArtistName,
                        currentPlayingTrackId = currentPlayingTrackId,
                        contentPadding = contentPadding,
                        onBack = onCloseDetail,
                        onToggleFollow = { onToggleFollowArtist(artist) },
                        onOpenRelease = onOpenRelease,
                        onOpenRelatedArtist = onOpenArtist,
                        onDownloadAll = { onDownloadTracks(uiState.artistTopTracks) },
                        onPlayTrack = { list, idx -> onPlayTrack(list, idx) },
                        onPlayShuffled = { list ->
                            if (onPlayShuffled != null) {
                                onPlayShuffled(
                                    list,
                                    QueueSource.Artist(
                                        artistId = artist.id,
                                        artistName = artist.name,
                                    ),
                                )
                            } else {
                                onPlayTrack(list.shuffled(), 0)
                            }
                        },
                        onTrackMore = { contextTrack = it },
                    )
                }
            }

            SearchViewLayer.RESULTS -> {
                SearchMainResultsView(
                    uiState = uiState,
                    stripArtistName = stripArtistName,
                    currentPlayingTrackId = currentPlayingTrackId,
                    contentPadding = contentPadding,
                    onQueryChange = onQueryChange,
                    onSelectScope = onSelectScope,
                    onSelectSmartFilter = onSelectSmartFilter,
                    onOpenRegionPicker = { showRegionSheet = true },
                    onOpenSongRecognition = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            searchCtx,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            showSongRecognitionSheet = true
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onToggleSource = onToggleSource,
                    onSubmitQuery = onSubmitQuery,
                    onTriggerMaxSearch = onTriggerMaxSearch,
                    onRemoveRecent = onRemoveRecent,
                    onRemoveRecentTrack = onRemoveRecentTrack,
                    onClearAllRecent = onClearAllRecent,
                    onPlayTrack = onPlayTrack,
                    onRetry = onRetry,
                    onImportLocalFiles = onImportLocalFiles,
                    onSwitchSource = onSwitchSource,
                    onPlayFromSearch = onPlayFromSearch,
                    onOpenArtist = onOpenArtist,
                    onOpenRelease = onOpenRelease,
                    onTrackMore = { contextTrack = it },
                    favoriteArtists = favoriteArtists,
                    followedArtistIds = followedArtistIds,
                    onToggleFollowArtist = onToggleFollowArtist,
                    scrollToTopSignal = scrollToTopSignal,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchMainResultsView(
    uiState: SearchUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSelectScope: (SearchScope) -> Unit,
    onSelectSmartFilter: (SearchSmartFilter) -> Unit = {},
    onOpenRegionPicker: () -> Unit = {},
    onOpenSongRecognition: () -> Unit = {},
    onToggleSource: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onTriggerMaxSearch: () -> Unit = {},
    onRemoveRecent: (String) -> Unit,
    onRemoveRecentTrack: (String) -> Unit = {},
    onClearAllRecent: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onRetry: () -> Unit,
    onImportLocalFiles: () -> Unit,
    onSwitchSource: ((AudioSourceType) -> Unit)?,
    onPlayFromSearch: ((Track) -> Unit)?,
    onOpenArtist: (Artist) -> Unit,
    onOpenRelease: (CatalogRelease) -> Unit,
    onTrackMore: (Track) -> Unit,
    favoriteArtists: List<Artist>,
    followedArtistIds: Set<String> = emptySet(),
    onToggleFollowArtist: (Artist) -> Unit = {},
    scrollToTopSignal: Int = 0,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0 && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.mupaSmoothScrollToTop()
        }
    }
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Sticky header: judul + MupaSourceSwitch kanan-atas + input pencarian + SegmentedTabs penuh
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = MupaSpacing.ScreenHorizontal,
                    end = MupaSpacing.ScreenHorizontal,
                    top = contentPadding.calculateTopPadding(),
                    bottom = 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Cari",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.source == AudioSourceType.STREAMING) {
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(MupaRadii.Pill)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                                .clickable(onClick = onOpenRegionPicker)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = "Wilayah pencarian",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = uiState.searchRegion.shortBadge,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                    MupaSourceSwitch(
                        activeSource = uiState.source,
                        onSwitch = { target ->
                            if (onSwitchSource != null) {
                                onSwitchSource(target)
                            } else if (target != uiState.source) {
                                onToggleSource()
                            }
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchInputPill(
                    value = uiState.query,
                    placeholder = if (uiState.source == AudioSourceType.LOCAL) {
                        "Cari di pustaka lokal..."
                    } else {
                        "Judul lagu, artis, album, atau lirik..."
                    },
                    onValueChange = onQueryChange,
                    onSubmit = { onSubmitQuery(uiState.query) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onOpenSongRecognition,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Kenali lagu di sekitar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            MupaChipRow {
                MupaSegmentedTabs(
                    items = SearchScope.entries.map { it.label },
                    selectedIndex = uiState.activeScope.ordinal,
                    onSelect = { idx -> onSelectScope(SearchScope.entries[idx]) },
                    minimal = true,
                )
            }

            // Filter Cerdas (Resmi & Asli / Semua Versi / Remix & Live) memakai slider fluid seragam
            if (uiState.query.isNotBlank() && uiState.source == AudioSourceType.STREAMING) {
                MupaChipRow {
                    MupaSegmentedTabs(
                        items = SearchSmartFilter.entries.map { it.label },
                        selectedIndex = uiState.smartFilter.ordinal,
                        onSelect = { idx -> onSelectSmartFilter(SearchSmartFilter.entries[idx]) },
                        minimal = true,
                    )
                }
            }
        }

        // Daftar hasil terstruktur
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = MupaSpacing.ScreenHorizontal,
                end = MupaSpacing.ScreenHorizontal,
                top = 4.dp,
                bottom = maxOf(contentPadding.calculateBottomPadding(), imeBottom + 16.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when {
                uiState.isLoading -> {
                    items(count = 6, key = { "search_skel_$it" }, contentType = { "skeleton" }) { MupaTrackRowSkeleton() }
                }

                uiState.errorMessage != null -> {
                    item(key = "search_error") {
                        MupaErrorState(
                            message = uiState.errorMessage,
                            onRetry = onRetry,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }

                uiState.query.isBlank() && uiState.source == AudioSourceType.STREAMING -> {
                    // 1. Riwayat Pencarian ala Spotify: Lagu yang baru dicari & diputar + chip kata kunci
                    if (uiState.recentTracks.isNotEmpty() || uiState.recentQueries.isNotEmpty()) {
                        item(key = "recent_header") {
                            MupaSectionHeader(
                                title = "Pencarian terakhir",
                                actionText = "Hapus",
                                onActionClick = onClearAllRecent,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                            )
                        }
                    }
                    if (uiState.recentTracks.isNotEmpty()) {
                        items(
                            items = uiState.recentTracks.take(6),
                            key = { "recent_track_${it.id}" },
                            contentType = { "recent_track" },
                        ) { recentTrack ->
                            val disp = TrackDisplayRules.formatTrack(recentTrack, stripArtistName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkMedium)
                                    .clickable {
                                        if (onPlayFromSearch != null) {
                                            onPlayFromSearch(recentTrack)
                                        } else {
                                            onPlayTrack(listOf(recentTrack), 0)
                                        }
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = recentTrack.artworkUrl,
                                    contentDescription = disp.title,
                                    size = 46.dp,
                                    shape = MupaRadii.ArtworkSmall,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = disp.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (recentTrack.id == currentPlayingTrackId) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Lagu · ${disp.subtitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveRecentTrack(recentTrack.id) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Hapus ${disp.title}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (uiState.recentQueries.isNotEmpty()) {
                        item(key = "recent_chips_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                items(
                                    items = uiState.recentQueries,
                                    key = { "recent_chip_$it" },
                                ) { recent ->
                                    Row(
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                                            .clickable { onSubmitQuery(recent) }
                                            .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = recent,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .clickable { onRemoveRecent(recent) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Hapus $recent",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Pintasan Artis Favorit (avatar bulat langsung ke profil diskografi resmi)
                    if (favoriteArtists.isNotEmpty()) {
                        item(key = "search_fav_artists_header") {
                            MupaSectionHeader(
                                title = "Artis Favoritmu",
                                subtitle = "Ketuk langsung untuk diskografi resmi",
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                            )
                        }
                        item(key = "search_fav_artists_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                items(
                                    items = favoriteArtists,
                                    key = { "fav_shortcut_${it.id}" },
                                ) { artist ->
                                    ArtistAvatarTile(
                                        artist = artist,
                                        onClick = { onOpenArtist(artist) },
                                    )
                                }
                            }
                        }
                    }

                    // 2.5. Tagar Scene Personal (berbasis Taste Profile on-device, seperti #phonk #montagem #anime)
                    if (uiState.personalSceneTags.isNotEmpty()) {
                        item(key = "personal_scene_tags") {
                            Column(
                                modifier = Modifier.padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MupaSectionHeader(
                                    title = "Scene Untukmu",
                                    subtitle = "Dibentuk otomatis dari seleramu di perangkat",
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(
                                        items = uiState.personalSceneTags,
                                        key = { "scene_tag_$it" },
                                    ) { tag ->
                                        MupaFilterChip(
                                            label = tag,
                                            selected = false,
                                            onClick = { onSubmitQuery(tag.removePrefix("#")) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Grid Jelajahi Mood & Genre (2 kolom bergaya Ember Editorial)
                    item(key = "explore_genres_header") {
                        MupaSectionHeader(
                            title = "Jelajahi Mood & Genre",
                            subtitle = "Temukan suasana baru dengan satu ketukan",
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    item(key = "explore_genres_grid") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExploreGenres.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { genre ->
                                        MupaGenreCard(
                                            title = genre.title,
                                            subtitle = genre.subtitle,
                                            gradientStart = genre.startColor,
                                            gradientEnd = genre.endColor,
                                            icon = genre.icon,
                                            onClick = { onSubmitQuery(genre.query) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // 4. Top 10 Artis Terkenal (tangga artis global live -> buka profil diskografi resmi!)
                    if (uiState.trendingArtists.isNotEmpty()) {
                        item(key = "top10_famous_artists_header") {
                            MupaSectionHeader(
                                title = "Top 10 Artis Terkenal",
                                subtitle = "Artis paling populer sekarang · ketuk untuk diskografi resmi",
                                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                            )
                        }
                        item(key = "top10_famous_artists_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                itemsIndexed(
                                    items = uiState.trendingArtists.take(10),
                                    key = { _, artist -> "top10_art_${artist.id}" },
                                ) { idx, artist ->
                                    Column(
                                        modifier = Modifier
                                            .width(86.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenArtist(artist) }
                                            .padding(horizontal = 2.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            MupaArtworkBox(
                                                artworkUrl = artist.artworkUrl,
                                                contentDescription = artist.name,
                                                size = 74.dp,
                                                shape = CircleShape,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (idx < 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    )
                                                    .border(1.dp, MaterialTheme.colorScheme.background, CircleShape)
                                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = "#${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (idx < 3) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Top 10 Lagu Teratas (Tangga Lagu Terkenal)
                    if (uiState.trendingTracks.isNotEmpty()) {
                        item(key = "trending_header") {
                            MupaSectionHeader(
                                title = "Top 10 Lagu Teratas",
                                subtitle = "Hits terkenal global saat ini · ketuk untuk putar",
                                actionText = "Putar semua",
                                onActionClick = { onPlayTrack(uiState.trendingTracks, 0) },
                                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                            )
                        }
                        itemsIndexed(
                            items = uiState.trendingTracks.take(10),
                            key = { _, track -> "trend_${track.id}" },
                            contentType = { _, _ -> "ranked_track" },
                        ) { idx, track ->
                            val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
                            MupaRankedTrackRow(
                                rank = idx + 1,
                                title = disp.title,
                                subtitle = disp.subtitle,
                                artworkUrl = track.artworkUrl,
                                trailingMeta = disp.durationText,
                                isPlaying = track.id == currentPlayingTrackId,
                                onClick = { onPlayTrack(uiState.trendingTracks, idx) },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                    }
                }

                uiState.results.isEmpty() && uiState.artists.isEmpty() && uiState.releases.isEmpty() -> {
                    item(key = "search_empty") {
                        if (uiState.source == AudioSourceType.LOCAL) {
                            MupaEmptyState(
                                icon = Icons.Rounded.LibraryMusic,
                                title = if (uiState.query.isBlank()) "Pustaka lokal kosong" else "Tidak ditemukan di Lokal",
                                subtitle = if (uiState.query.isBlank()) {
                                    "Belum ada lagu lokal yang di-import ke Mupa."
                                } else {
                                    "Tidak ada lagu lokal yang cocok dengan \"${uiState.query}\"."
                                },
                                actionLabel = if (uiState.query.isBlank()) "Import Lagu" else null,
                                onAction = if (uiState.query.isBlank()) onImportLocalFiles else null,
                                modifier = Modifier.padding(top = 16.dp),
                            )
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(top = 16.dp),
                            ) {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Tidak ada hasil standar",
                                    subtitle = "Coba kata kunci lain atau aktifkan Mode Max Search untuk menyisir hingga 120 hasil lintas semua katalog.",
                                )
                                if (uiState.query.isNotBlank()) {
                                    ModeMaxSearchFooterCard(
                                        resultCount = 0,
                                        isMaxModeActive = uiState.isMaxSearchMode,
                                        isLoadingMax = uiState.isLoadingMaxSearch,
                                        onTriggerMaxSearch = onTriggerMaxSearch,
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Banner Koreksi Cerdas ala Spotify (mis. "justin biber" -> "Justin Bieber")
                    val corrected = uiState.correctedQuery
                    if (!corrected.isNullOrBlank() && uiState.source == AudioSourceType.STREAMING) {
                        item(key = "smart_autocorrect_banner") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkSmall)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), MupaRadii.ArtworkSmall)
                                    .clickable { onSubmitQuery(corrected) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Menampilkan hasil untuk \"$corrected\"",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Saran pintar ala Spotify (autocomplete / kueri terkait instan saat mencari)
                    if (uiState.smartSuggestions.isNotEmpty() && uiState.query.isNotBlank() && uiState.source == AudioSourceType.STREAMING) {
                        item(key = "smart_suggestions_strip") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                items(
                                    items = uiState.smartSuggestions,
                                    key = { "smart_sug_$it" },
                                ) { sug ->
                                    Row(
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                                            .clickable { onSubmitQuery(sug) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = sug,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (uiState.activeScope) {
                        SearchScope.ALL -> {
                            // 1. Kartu Hasil Terbaik ala Spotify (Artis Teratas ATAU Lagu Teratas!)
                            val topArtist = uiState.topArtist
                            val topTrack = uiState.topTrack
                            if (topArtist != null) {
                                item(key = "top_artist_${topArtist.id}") {
                                    val artistTracks = uiState.results.filter {
                                        it.artistName.contains(topArtist.name, ignoreCase = true)
                                    }.ifEmpty { uiState.results }
                                    val isTopArtistFollowed = topArtist.id in followedArtistIds ||
                                        favoriteArtists.any { it.name.trim().equals(topArtist.name.trim(), ignoreCase = true) }
                                    TopArtistSpotlightCard(
                                        artist = topArtist,
                                        releasesCount = uiState.releases.count {
                                            it.artistName.contains(topArtist.name, ignoreCase = true)
                                        },
                                        isFollowed = isTopArtistFollowed,
                                        onToggleFollow = { onToggleFollowArtist(topArtist) },
                                        onClick = { onOpenArtist(topArtist) },
                                        onPlay = {
                                            if (artistTracks.isNotEmpty()) {
                                                onPlayTrack(artistTracks, 0)
                                            }
                                        },
                                    )
                                }
                            } else if (topTrack != null) {
                                item(key = "top_track_${topTrack.id}") {
                                    TopTrackSpotlightCard(
                                        track = topTrack,
                                        stripArtistName = stripArtistName,
                                        isPlaying = topTrack.id == currentPlayingTrackId,
                                        onPlay = {
                                            if (topTrack.sourceType == AudioSourceType.STREAMING && onPlayFromSearch != null) {
                                                onPlayFromSearch(topTrack)
                                            } else {
                                                onPlayTrack(uiState.results, 0)
                                            }
                                        },
                                        onMoreClick = { onTrackMore(topTrack) },
                                    )
                                }
                            }

                            // 2. Lagu Teratas (4 pilihan paling relevan tepat di bawah Hasil Terbaik, ala Spotify!)
                            val quickTopTracks = uiState.results
                                .filterNot { topTrack != null && it.id == topTrack.id }
                                .take(4)
                            if (quickTopTracks.isNotEmpty()) {
                                item(key = "quick_top_tracks_header") {
                                    MupaSectionHeader(
                                        title = if (topArtist != null) "Lagu Populer ${topArtist.name}" else "Lagu Teratas",
                                        subtitle = if (uiState.smartFilter == SearchSmartFilter.OFFICIAL_CLEAN) {
                                            "Disaring resmi · bebas karaoke & re-upload"
                                        } else {
                                            uiState.smartFilter.label
                                        },
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                    )
                                }
                                itemsIndexed(
                                    items = quickTopTracks,
                                    key = { _, track -> "sr_top4_${track.id}" },
                                ) { _, track ->
                                    val origIdx = uiState.results.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    SearchTrackItemRow(
                                        track = track,
                                        index = origIdx,
                                        allTracks = uiState.results,
                                        stripArtistName = stripArtistName,
                                        currentPlayingTrackId = currentPlayingTrackId,
                                        onPlayTrack = onPlayTrack,
                                        onPlayFromSearch = onPlayFromSearch,
                                        onMoreClick = { onTrackMore(track) },
                                    )
                                }
                            }

                            // 3. Segmen Artis (selalu tampil bila ada artis lain yang relevan, seperti Spotify!)
                            val otherArtists = uiState.artists.filter { it.id != topArtist?.id }.take(10)
                            if (otherArtists.isNotEmpty()) {
                                item(key = "artists_strip_header") {
                                    MupaSectionHeader(
                                        title = if (topArtist != null) "Artis Terkait" else "Artis",
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                                    )
                                }
                                item(key = "artists_strip") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp),
                                    ) {
                                        items(
                                            items = otherArtists,
                                            key = { "art_chip_${it.id}" },
                                        ) { artist ->
                                            ArtistAvatarTile(
                                                artist = artist,
                                                onClick = { onOpenArtist(artist) },
                                            )
                                        }
                                    }
                                }
                            }

                            // 4. Segmen Rilisan & Album (karusel horizontal)
                            if (uiState.releases.isNotEmpty()) {
                                item(key = "releases_header") {
                                    MupaSectionHeader(
                                        title = "Album & EP (${uiState.releases.size})",
                                        subtitle = if (topArtist != null) "Album, EP & single terkait ${topArtist.name}" else "Deezer · iTunes · YouTube Music · Audius",
                                        actionText = if (uiState.releases.size > 6) "Semua" else null,
                                        onActionClick = if (uiState.releases.size > 6) ({ onSelectScope(SearchScope.ALBUMS) }) else null,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                                    )
                                }
                                item(key = "releases_carousel") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp),
                                    ) {
                                        items(
                                            items = uiState.releases.take(20),
                                            key = { "rel_${it.id}" },
                                        ) { release ->
                                            ReleaseCardCompact(
                                                release = release,
                                                onClick = { onOpenRelease(release) },
                                            )
                                        }
                                    }
                                }
                            }

                            // 4.5. Segmen Playlist Publik Komunitas (Deezer + YouTube Music + Audius) ala Spotify!
                            if (uiState.publicPlaylists.isNotEmpty()) {
                                item(key = "public_playlists_header") {
                                    MupaSectionHeader(
                                        title = "Playlist Publik (${uiState.publicPlaylists.size})",
                                        subtitle = "Kurasi komunitas siap putar penuh",
                                        actionText = if (uiState.publicPlaylists.size > 4) "Semua" else null,
                                        onActionClick = if (uiState.publicPlaylists.size > 4) ({ onSelectScope(SearchScope.PLAYLISTS) }) else null,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                                    )
                                }
                                item(key = "public_playlists_carousel") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp),
                                    ) {
                                        items(
                                            items = uiState.publicPlaylists.take(12),
                                            key = { "pl_${it.id}" },
                                        ) { pl ->
                                            val asRelease = CatalogRelease(
                                                id = pl.id,
                                                title = pl.title,
                                                artistName = pl.creatorName,
                                                artworkUrl = pl.artworkUrl,
                                                releaseType = "Playlist",
                                                trackCount = pl.trackCount,
                                            )
                                            ReleaseCardCompact(
                                                release = asRelease,
                                                onClick = { onOpenRelease(asRelease) },
                                            )
                                        }
                                    }
                                }
                            }

                            // 5. Segmen Lagu Lainnya (hingga 60 standar / hingga 120 Mode Max!)
                            val shownTopIds = buildSet {
                                topTrack?.id?.let { add(it) }
                                quickTopTracks.forEach { add(it.id) }
                            }
                            val remainingTracks = uiState.results.filterNot { it.id in shownTopIds }
                            if (remainingTracks.isNotEmpty()) {
                                item(key = "tracks_header") {
                                    MupaSectionHeader(
                                        title = "Lagu Lainnya",
                                        subtitle = if (uiState.isMaxSearchMode) {
                                            "${uiState.results.size} total lagu · Mode Max Search"
                                        } else {
                                            "${uiState.results.size} lagu tersaring cerdas"
                                        },
                                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                                    )
                                }
                                itemsIndexed(
                                    items = remainingTracks,
                                    key = { _, track -> "sr_all_${track.id}" },
                                    contentType = { _, _ -> "search_track" },
                                ) { _, track ->
                                    val origIdx = uiState.results.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    SearchTrackItemRow(
                                        track = track,
                                        index = origIdx,
                                        allTracks = uiState.results,
                                        stripArtistName = stripArtistName,
                                        currentPlayingTrackId = currentPlayingTrackId,
                                        onPlayTrack = onPlayTrack,
                                        onPlayFromSearch = onPlayFromSearch,
                                        onMoreClick = { onTrackMore(track) },
                                    )
                                }
                            }

                            // 5. Kartu Mode Max Search (Up to 120) di PALING BAWAH halaman hasil cari!
                            if (uiState.source == AudioSourceType.STREAMING && uiState.query.isNotBlank()) {
                                item(key = "max_search_footer_all") {
                                    ModeMaxSearchFooterCard(
                                        resultCount = uiState.results.size,
                                        isMaxModeActive = uiState.isMaxSearchMode,
                                        isLoadingMax = uiState.isLoadingMaxSearch,
                                        onTriggerMaxSearch = onTriggerMaxSearch,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                                    )
                                }
                            }
                        }

                        SearchScope.SONGS -> {
                            item(key = "songs_only_header") {
                                MupaSectionHeader(
                                    title = "Lagu",
                                    subtitle = if (uiState.isMaxSearchMode) {
                                        "${uiState.results.size} hasil · Mode Max Search"
                                    } else {
                                        "${uiState.results.size} hasil"
                                    },
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                )
                            }
                            itemsIndexed(
                                items = uiState.results,
                                key = { _, track -> "sr_song_${track.id}" },
                                contentType = { _, _ -> "search_track" },
                            ) { index, track ->
                                SearchTrackItemRow(
                                    track = track,
                                    index = index,
                                    allTracks = uiState.results,
                                    stripArtistName = stripArtistName,
                                    currentPlayingTrackId = currentPlayingTrackId,
                                    onPlayTrack = onPlayTrack,
                                    onPlayFromSearch = onPlayFromSearch,
                                    onMoreClick = { onTrackMore(track) },
                                )
                            }
                            if (uiState.source == AudioSourceType.STREAMING && uiState.query.isNotBlank()) {
                                item(key = "max_search_footer_songs") {
                                    ModeMaxSearchFooterCard(
                                        resultCount = uiState.results.size,
                                        isMaxModeActive = uiState.isMaxSearchMode,
                                        isLoadingMax = uiState.isLoadingMaxSearch,
                                        onTriggerMaxSearch = onTriggerMaxSearch,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                                    )
                                }
                            }
                        }

                        SearchScope.ARTISTS -> {
                            if (uiState.artists.isEmpty()) {
                                item(key = "artists_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Person,
                                        title = "Artis tidak ditemukan",
                                        subtitle = "Coba ketik nama artis lengkap untuk \"${uiState.query}\".",
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                items(
                                    items = uiState.artists,
                                    key = { "sr_art_${it.id}" },
                                ) { artist ->
                                    ArtistListRow(
                                        artist = artist,
                                        onClick = { onOpenArtist(artist) },
                                    )
                                }
                            }
                        }

                        SearchScope.ALBUMS -> {
                            if (uiState.releases.isEmpty()) {
                                item(key = "albums_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Album,
                                        title = "Rilisan / album tidak ditemukan",
                                        subtitle = "Belum ada album atau EP yang cocok untuk \"${uiState.query}\".",
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                item(key = "albums_count_header") {
                                    MupaSectionHeader(
                                        title = "Album & EP",
                                        subtitle = "${uiState.releases.size} rilisan dari 4 sumber katalog",
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                }
                                items(
                                    items = uiState.releases,
                                    key = { "sr_rel_${it.id}" },
                                ) { release ->
                                    ReleaseListRow(
                                        release = release,
                                        onClick = { onOpenRelease(release) },
                                    )
                                }
                            }
                        }

                        SearchScope.PLAYLISTS -> {
                            if (uiState.publicPlaylists.isEmpty()) {
                                item(key = "playlists_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.LibraryMusic,
                                        title = "Playlist publik tidak ditemukan",
                                        subtitle = "Coba cari genre seperti phonk, montagem, anime, atau galau.",
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                item(key = "playlists_count_header") {
                                    MupaSectionHeader(
                                        title = "Playlist Publik",
                                        subtitle = "${uiState.publicPlaylists.size} playlist komunitas siap dibuka",
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                }
                                items(
                                    items = uiState.publicPlaylists,
                                    key = { "sr_pl_${it.id}" },
                                ) { pl ->
                                    val asRelease = CatalogRelease(
                                        id = pl.id,
                                        title = pl.title,
                                        artistName = pl.creatorName,
                                        artworkUrl = pl.artworkUrl,
                                        releaseType = "Playlist",
                                        trackCount = pl.trackCount,
                                    )
                                    ReleaseListRow(
                                        release = asRelease,
                                        onClick = { onOpenRelease(asRelease) },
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

@Composable
private fun SearchTrackItemRow(
    track: Track,
    index: Int,
    allTracks: List<Track>,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayFromSearch: ((Track) -> Unit)?,
    onMoreClick: (() -> Unit)? = null,
) {
    val display = TrackDisplayRules.formatTrack(track, stripArtistName)
    MupaTrackRow(
        title = display.title,
        subtitle = display.subtitle,
        durationText = display.durationText,
        artworkUrl = track.artworkUrl,
        isPlaying = track.id == currentPlayingTrackId,
        onClick = {
            if (track.sourceType == AudioSourceType.STREAMING) {
                if (onPlayFromSearch != null) {
                    onPlayFromSearch(track)
                } else {
                    onPlayTrack(listOf(track), 0)
                }
            } else {
                onPlayTrack(allTracks, index)
            }
        },
        onMoreClick = onMoreClick,
    )
}

@Composable
private fun TopArtistSpotlightCard(
    artist: Artist,
    releasesCount: Int,
    isFollowed: Boolean = false,
    onToggleFollow: () -> Unit = {},
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .mupaThemeCardSurface(shape = MupaRadii.ArtworkLarge)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
                        Color.Transparent,
                    ),
                ),
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MupaArtworkBox(
                artworkUrl = artist.artworkUrl,
                contentDescription = artist.name,
                size = 64.dp,
                shape = CircleShape,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "HASIL TERBAIK · ARTIS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (releasesCount > 0) {
                        "Artis · $releasesCount rilisan · Ketuk untuk profil"
                    } else {
                        "Artis · Ketuk untuk lagu & rilisan"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Putar ${artist.name}",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MupaFilterChip(
                label = if (isFollowed) "Diikuti" else "Ikuti",
                selected = isFollowed,
                leadingIcon = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.FavoriteBorder,
                onClick = onToggleFollow,
            )
        }
    }
}

@Composable
private fun TopTrackSpotlightCard(
    track: Track,
    stripArtistName: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mupaThemeCardSurface(shape = MupaRadii.ArtworkLarge)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
                        Color.Transparent,
                    ),
                ),
            )
            .clickable(onClick = onPlay)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = track.artworkUrl,
            contentDescription = disp.title,
            size = 66.dp,
            shape = MupaRadii.ArtworkMedium,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = if (isPlaying) "SEDANG DIPUTAR · HASIL TERBAIK" else "HASIL TERBAIK · LAGU",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = disp.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(disp.subtitle)
                if (!disp.durationText.isNullOrBlank()) {
                    append(" · ")
                    append(disp.durationText)
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Opsi ${disp.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Putar ${disp.title}",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun ModeMaxSearchFooterCard(
    resultCount: Int,
    isMaxModeActive: Boolean,
    isLoadingMax: Boolean,
    onTriggerMaxSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MupaRadii.ArtworkLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                1.dp,
                if (isMaxModeActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.40f) else MaterialTheme.colorScheme.outlineVariant,
                MupaRadii.ArtworkLarge,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.TravelExplore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMaxModeActive) "Mode Max Search Aktif" else "Belum menemukan lagumu?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        isLoadingMax -> "Menyisir hingga 120 hasil lintas Deezer, iTunes, YouTube Music & Audius..."
                        isMaxModeActive -> "Menampilkan $resultCount hasil terdalam (maks. 120 lagu lintas semua katalog)."
                        else -> "Aktifkan Mode Max Search untuk menggali hingga 120 lagu lintas semua katalog."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!isMaxModeActive || isLoadingMax) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Pill)
                    .background(
                        if (isLoadingMax) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                    )
                    .clickable(enabled = !isLoadingMax, onClick = onTriggerMaxSearch)
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (isLoadingMax) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Menyisir hingga 120 hasil...",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        text = "Mode Max Search (Hingga 120)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReleaseCardCompact(
    release: CatalogRelease,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = release.artworkUrl,
            contentDescription = release.title,
            size = 136.dp,
            shape = MupaRadii.ArtworkMedium,
        )
        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(release.releaseType)
                if (!release.releaseYear.isNullOrBlank()) {
                    append(" · ")
                    append(release.releaseYear)
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ArtistAvatarTile(
    artist: Artist,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = artist.artworkUrl,
            contentDescription = artist.name,
            size = 72.dp,
            shape = CircleShape,
        )
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistListRow(
    artist: Artist,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MupaRadii.ArtworkMedium)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = artist.artworkUrl,
            contentDescription = artist.name,
            size = 54.dp,
            shape = CircleShape,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artist.genre?.takeIf { it.isNotBlank() }?.let { "Artis · $it" } ?: "Artis",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReleaseListRow(
    release: CatalogRelease,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MupaRadii.ArtworkMedium)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = release.artworkUrl,
            contentDescription = release.title,
            size = 56.dp,
            shape = RoundedCornerShape(10.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = buildString {
                append(release.artistName)
                append(" · ")
                append(release.releaseType)
                if (!release.releaseYear.isNullOrBlank()) {
                    append(" · ")
                    append(release.releaseYear)
                }
            }
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SearchArtistDetailView(
    artist: Artist,
    topTracks: List<Track>,
    releases: List<CatalogRelease>,
    relatedArtists: List<Artist>,
    isLoading: Boolean,
    isFollowed: Boolean,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenRelease: (CatalogRelease) -> Unit,
    onOpenRelatedArtist: (Artist) -> Unit,
    onDownloadAll: () -> Unit = {},
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    val context = LocalContext.current
    val bgColor = MaterialTheme.colorScheme.background
    var showAllTracks by remember(artist.id) { mutableStateOf(false) }
    var releaseFilter by remember(artist.id) { mutableStateOf(0) } // 0=Semua, 1=Album, 2=Single/EP

    val filteredReleases = remember(releases, releaseFilter) {
        when (releaseFilter) {
            1 -> releases.filter { it.releaseType.contains("album", ignoreCase = true) }
            2 -> releases.filterNot { it.releaseType.contains("album", ignoreCase = true) }
            else -> releases
        }
    }
    val visibleTracks = if (showAllTracks) topTracks else topTracks.take(5)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 0.dp,
            end = 0.dp,
            top = 0.dp,
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Full-Bleed Editorial Artist Hero Banner
        item(key = "artist_detail_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp + contentPadding.calculateTopPadding()),
            ) {
                if (!artist.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artist.artworkUrl)
                            .size(640)
                            .crossfade(220)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), bgColor),
                                ),
                            ),
                    )
                }

                // Scrim gradasi Editorial menuju latar gelap
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.52f),
                                0.38f to bgColor.copy(alpha = 0.45f),
                                0.78f to bgColor.copy(alpha = 0.92f),
                                1.0f to bgColor,
                            ),
                        ),
                )

                // Tombol kembali mengambang di kiri atas
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = contentPadding.calculateTopPadding() + 4.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f)),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali ke pencarian",
                        tint = MupaPalette.LogoCream,
                    )
                }

                // Identitas Artis & Tombol Aksi di bawah banner
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = artist.artworkUrl,
                            contentDescription = artist.name,
                            size = 76.dp,
                            shape = CircleShape,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "KATALOG RESMI",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = MupaPalette.LogoCream,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isLoading) {
                                    "Memuat diskografi resmi..."
                                } else {
                                    "${topTracks.size} lagu populer · ${releases.size} rilisan"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MupaPalette.LogoCream.copy(alpha = 0.75f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (topTracks.isNotEmpty()) {
                            MupaPrimaryButton(
                                text = "Putar",
                                icon = Icons.Rounded.PlayArrow,
                                onClick = { onPlayTrack(topTracks, 0) },
                                modifier = Modifier.weight(1f),
                            )
                            MupaSecondaryButton(
                                text = "Acak",
                                icon = Icons.Rounded.Shuffle,
                                onClick = { onPlayShuffled(topTracks) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        MupaFilterChip(
                            label = if (isFollowed) "Diikuti" else "Ikuti",
                            selected = isFollowed,
                            leadingIcon = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.FavoriteBorder,
                            onClick = onToggleFollow,
                        )
                        if (topTracks.isNotEmpty()) {
                            IconButton(
                                onClick = onDownloadAll,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DownloadForOffline,
                                    contentDescription = "Unduh semua lagu ${artist.name}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Lagu Populer (5 teratas + tombol Lihat Semua)
        item(key = "artist_songs_header") {
            MupaSectionHeader(
                title = "Lagu Populer",
                subtitle = if (isLoading && topTracks.isEmpty()) "Memuat lagu..." else "${topTracks.size} lagu resmi",
                actionText = if (topTracks.size > 5) {
                    if (showAllTracks) "Ringkas" else "Lihat semua"
                } else {
                    null
                },
                onActionClick = if (topTracks.size > 5) {
                    { showAllTracks = !showAllTracks }
                } else {
                    null
                },
                modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
            )
        }

        if (isLoading && topTracks.isEmpty()) {
            items(5) {
                Box(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                    MupaTrackRowSkeleton()
                }
            }
        } else if (topTracks.isEmpty()) {
            item(key = "artist_songs_empty") {
                Box(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                    MupaEmptyState(
                        icon = Icons.Rounded.Search,
                        title = "Belum ada lagu dimuat",
                        subtitle = "Coba kembali dan ketuk ulang artis ini.",
                    )
                }
            }
        } else {
            itemsIndexed(
                items = visibleTracks,
                key = { _, track -> "art_trk_${track.id}" },
            ) { idx, track ->
                val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                MupaRankedTrackRow(
                    rank = idx + 1,
                    title = display.title,
                    subtitle = display.subtitle,
                    artworkUrl = track.artworkUrl,
                    trailingMeta = display.durationText,
                    isPlaying = track.id == currentPlayingTrackId,
                    onClick = { onPlayTrack(topTracks, idx) },
                    onMoreClick = { onTrackMore(track) },
                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                )
            }
        }

        // Diskografi dengan filter Semua · Album · Single & EP
        if (releases.isNotEmpty()) {
            item(key = "artist_releases_header") {
                Column(
                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaSectionHeader(
                        title = "Diskografi",
                        subtitle = "${releases.size} album, EP & single resmi",
                    )
                    MupaChipRow {
                        listOf("Semua", "Album", "Single & EP").forEachIndexed { idx, label ->
                            MupaFilterChip(
                                label = label,
                                selected = releaseFilter == idx,
                                onClick = { releaseFilter = idx },
                            )
                        }
                    }
                }
            }
            item(key = "artist_releases_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = filteredReleases.ifEmpty { releases },
                        key = { "art_rel_${it.id}" },
                    ) { rel ->
                        ReleaseCardCompact(
                            release = rel,
                            onClick = { onOpenRelease(rel) },
                        )
                    }
                }
            }
        }

        if (relatedArtists.isNotEmpty()) {
            item(key = "artist_related_header") {
                MupaSectionHeader(
                    title = "Artis Serupa",
                    subtitle = "Penggemar ${artist.name} juga mendengarkan",
                    modifier = Modifier
                        .padding(horizontal = MupaSpacing.ScreenHorizontal)
                        .padding(top = 8.dp),
                )
            }
            item(key = "artist_related_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = relatedArtists,
                        key = { "rel_art_${it.id}" },
                    ) { relArtist ->
                        ArtistAvatarTile(
                            artist = relArtist,
                            onClick = { onOpenRelatedArtist(relArtist) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchReleaseDetailView(
    release: CatalogRelease,
    tracks: List<Track>,
    isLoading: Boolean,
    isSaved: Boolean = false,
    onToggleSave: () -> Unit = {},
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onDownloadAll: () -> Unit = {},
    onPlayAll: (List<Track>, Int) -> Unit,
    onPlayShuffled: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = MupaSpacing.ScreenHorizontal,
            end = MupaSpacing.ScreenHorizontal,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "rel_detail_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = release.releaseType,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                MupaKineticSavePillButton(
                    isSaved = isSaved,
                    onToggle = onToggleSave,
                    savedLabel = "Tersimpan",
                    unsavedLabel = "Simpan",
                )
            }
        }

        item(key = "rel_detail_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.ArtworkLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkLarge)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = release.artworkUrl,
                        contentDescription = release.title,
                        size = 96.dp,
                        shape = MupaRadii.ArtworkMedium,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = release.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = release.artistName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildString {
                            append(release.releaseType)
                            if (!release.releaseYear.isNullOrBlank()) {
                                append(" · ")
                                append(release.releaseYear)
                            }
                            val count = tracks.size.takeIf { it > 0 } ?: release.trackCount
                            if (count > 0) {
                                append(" · ")
                                append("$count lagu")
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaPrimaryButton(
                            text = "Putar",
                            icon = Icons.Rounded.PlayArrow,
                            onClick = { onPlayAll(tracks, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = "Acak",
                            icon = Icons.Rounded.Shuffle,
                            onClick = { onPlayShuffled(tracks) },
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onDownloadAll,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = "Unduh semua lagu album",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }

        if (isLoading && tracks.isEmpty()) {
            items(5) { MupaTrackRowSkeleton() }
        } else if (tracks.isEmpty()) {
            item(key = "rel_tracks_empty") {
                MupaEmptyState(
                    icon = Icons.Rounded.Album,
                    title = "Daftar lagu belum tersedia",
                    subtitle = "Rilisan ini belum mengembalikan daftar lagu.",
                )
            }
        } else {
            itemsIndexed(
                items = tracks,
                key = { idx, track -> "rel_trk_${idx}_${track.id}" },
            ) { idx, track ->
                val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                MupaTrackRow(
                    title = "${idx + 1}. ${display.title}",
                    subtitle = display.subtitle,
                    durationText = display.durationText,
                    artworkUrl = track.artworkUrl ?: release.artworkUrl,
                    isPlaying = track.id == currentPlayingTrackId,
                    onClick = { onPlayAll(tracks, idx) },
                    onMoreClick = { onTrackMore(track) },
                )
            }
        }
    }
}

@Composable
private fun SearchInputPill(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        modifier = modifier,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        decorationBox = { inner ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MupaRadii.Pill)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                    .padding(start = 16.dp, end = if (value.isNotEmpty()) 4.dp else 16.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Hapus kata kunci",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MupaSongRecognitionSheet(
    onDismiss: () -> Unit,
    onUseMatchedQuery: (String) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 0 = Dengarkan Musik (Akustik RAW 3-Window), 1 = Nyanyi / Ucapkan Lirik (Google Speech -> LRCLIB)
    var activeMode by remember { mutableStateOf(0) }
    var attemptNonce by remember { mutableStateOf(0) }
    var phase by remember { mutableStateOf<SongRecognitionPhase>(SongRecognitionPhase.Idle) }
    var voicePartialText by remember { mutableStateOf("") }
    var voiceStatus by remember { mutableStateOf("Nyanyikan atau ucapkan sepenggal lirik / judul...") }
    var voiceRms by remember { mutableStateOf(0.15f) }
    var voiceError by remember { mutableStateOf<String?>(null) }

    val googleHumIntent = remember(context) {
        MupaSongRecognizer.buildGoogleSongSearchIntent(context)
    }

    // Minta fokus audio sementara agar musik Mupa otomatis terjeda dan tidak ikut terekam mikrofon
    DisposableEffect(Unit) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        val focusReq = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .build()
        } else {
            null
        }
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && focusReq != null) {
                am?.requestAudioFocus(focusReq)
            } else {
                @Suppress("DEPRECATION")
                am?.requestAudioFocus(null, android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
        }
        onDispose {
            runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && focusReq != null) {
                    am?.abandonAudioFocusRequest(focusReq)
                }
            }
        }
    }

    // Mode 0: Pengenal Akustik RAW + Multi-Window
    LaunchedEffect(activeMode, attemptNonce) {
        if (activeMode != 0) return@LaunchedEffect
        phase = SongRecognitionPhase.Idle
        MupaSongRecognizer.listenAndRecognize { nextPhase ->
            phase = nextPhase
        }
    }

    // Mode 1: Pengenal Suara / Nyanyi Lirik bawaan Google SpeechRecognizer (langsung cari lirik & lagu di Mupa!)
    DisposableEffect(activeMode, attemptNonce) {
        if (activeMode != 1) return@DisposableEffect onDispose {}
        voicePartialText = ""
        voiceError = null
        voiceStatus = "Nyanyikan atau ucapkan sepenggal lirik / judul..."
        voiceRms = 0.15f
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            voiceError = "Layanan pengenal suara belum tersedia di perangkat ini."
            return@DisposableEffect onDispose {}
        }
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    voiceStatus = "Silakan nyanyikan atau ucapkan liriknya..."
                }
                override fun onBeginningOfSpeech() {
                    voiceStatus = "Mendengarkan suaramu..."
                }
                override fun onRmsChanged(rmsdB: Float) {
                    voiceRms = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1.0f)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    voiceStatus = "Mencari lagu yang cocok di Mupa..."
                }
                override fun onError(error: Int) {
                    voiceError = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "Suara belum terdengar jelas. Coba nyanyikan lebih dekat atau pakai Google Hum-to-Search."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Koneksi internet diperlukan untuk mengenali lirik suara."
                        else -> "Gagal mengenali suara (kode $error). Coba lagi."
                    }
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull { it.isNotBlank() }?.trim()
                    if (!best.isNullOrBlank()) {
                        voicePartialText = best
                        onUseMatchedQuery(best)
                    } else {
                        voiceError = "Tidak ada kata/lirik yang tertangkap. Coba ulangi."
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                    if (!p.isNullOrBlank()) voicePartialText = p
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            },
        )
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }
        runCatching { sr.startListening(intent) }.onFailure {
            voiceError = "Gagal membuka mikrofon suara: ${it.message}"
        }
        onDispose {
            runCatching { sr.stopListening() }
            runCatching { sr.destroy() }
        }
    }

    val ampTarget = if (activeMode == 1) {
        if (voiceError != null) 0.12f else voiceRms
    } else {
        when (val p = phase) {
            is SongRecognitionPhase.Listening -> p.amplitude
            is SongRecognitionPhase.Matching -> 0.55f
            else -> 0.15f
        }
    }
    val smoothAmp by animateFloatAsState(
        targetValue = ampTarget,
        animationSpec = tween(130),
        label = "shazamAmp",
    )
    val accent = MaterialTheme.colorScheme.primary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Kenali Lagu",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            MupaSegmentedTabs(
                items = listOf("Dengarkan Musik", "Nyanyi / Lirik"),
                selectedIndex = activeMode,
                onSelect = { idx ->
                    if (activeMode != idx) {
                        activeMode = idx
                        attemptNonce++
                    }
                },
                minimal = true,
            )

            if (activeMode == 0) {
                when (val current = phase) {
                    is SongRecognitionPhase.Idle,
                    is SongRecognitionPhase.Listening,
                    is SongRecognitionPhase.Matching -> {
                        Box(
                            modifier = Modifier.size(148.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val rBase = size.minDimension * 0.28f
                                for (ring in 1..3) {
                                    val r = rBase + (ring * 18.dp.toPx()) * (0.65f + 0.55f * smoothAmp)
                                    val alpha = ((0.55f - ring * 0.14f) * (0.5f + smoothAmp * 0.6f)).coerceIn(0.08f, 0.72f)
                                    drawCircle(
                                        color = accent.copy(alpha = alpha),
                                        radius = r.coerceAtMost(size.minDimension * 0.49f),
                                        style = Stroke(width = 1.6.dp.toPx()),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(74.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f))
                                    .border(1.5.dp, accent.copy(alpha = 0.75f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        val statusText = when (current) {
                            is SongRecognitionPhase.Listening -> current.status
                            is SongRecognitionPhase.Matching -> current.status
                            else -> "Menyiapkan mikrofon audio mentah..."
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    is SongRecognitionPhase.Matched -> {
                        val m = current.match
                        MupaArtworkBox(
                            artworkUrl = m.artworkUrl,
                            contentDescription = m.title,
                            size = 112.dp,
                            shape = MupaRadii.ArtworkLarge,
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = m.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(m.artist.takeIf { it.isNotBlank() }, m.albumTitle).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MupaSecondaryButton(
                                text = "Coba Lagi",
                                onClick = { attemptNonce++ },
                                modifier = Modifier.weight(1f),
                            )
                            MupaPrimaryButton(
                                text = "Cari di Mupa",
                                onClick = { onUseMatchedQuery(m.searchQuery) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is SongRecognitionPhase.Failed -> {
                        Text(
                            text = current.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MupaSecondaryButton(
                                text = "Nyanyi / Lirik",
                                onClick = {
                                    activeMode = 1
                                    attemptNonce++
                                },
                                modifier = Modifier.weight(1f),
                            )
                            MupaPrimaryButton(
                                text = "Dengarkan Lagi",
                                onClick = { attemptNonce++ },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                // Mode 1: Nyanyi / Ucapkan Lirik (Google SpeechRecognizer -> Pencarian Lirik Mupa)
                Box(
                    modifier = Modifier.size(136.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rBase = size.minDimension * 0.28f
                        for (ring in 1..3) {
                            val r = rBase + (ring * 16.dp.toPx()) * (0.65f + 0.55f * smoothAmp)
                            val alpha = ((0.55f - ring * 0.14f) * (0.5f + smoothAmp * 0.6f)).coerceIn(0.08f, 0.72f)
                            drawCircle(
                                color = accent.copy(alpha = alpha),
                                radius = r.coerceAtMost(size.minDimension * 0.49f),
                                style = Stroke(width = 1.6.dp.toPx()),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f))
                            .border(1.5.dp, accent.copy(alpha = 0.75f), CircleShape)
                            .clickable { attemptNonce++ },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Ulangi dengarkan lirik",
                            tint = accent,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                if (voicePartialText.isNotBlank()) {
                    Text(
                        text = "“$voicePartialText”",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = voiceError ?: voiceStatus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (voiceError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (voiceError != null) {
                    MupaPrimaryButton(
                        text = "Coba Lagi",
                        onClick = { attemptNonce++ },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (googleHumIntent != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.Pill)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                        .clickable {
                            runCatching { context.startActivity(googleHumIntent) }
                            onDismiss()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Buka Google Hum-to-Search (Senandung / Bersiul)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
