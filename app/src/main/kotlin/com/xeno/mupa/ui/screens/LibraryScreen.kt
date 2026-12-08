package com.xeno.mupa.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.QueueSource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.local.LocalImportProgress
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.local.db.LocalFolderEntity
import com.xeno.mupa.data.local.db.UserPlaylistEntity
import com.xeno.mupa.data.offline.ActiveDownloadItem
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.ui.components.MupaAddToPlaylistSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibraryTileCategory(val label: String) {
    SONGS("Lagu"),
    PLAYLISTS("Playlist"),
    ALBUMS("Album"),
    ARTISTS("Artis"),
    RECENTLY_PLAYED("Baru Diputar"),
    RECENTLY_ADDED("Baru ditambahkan"),
    FAVORITES("Favorit"),
}

enum class LibrarySort(val label: String) {
    RECENT("Terbaru"),
    TITLE_ASC("A–Z"),
    ARTIST("Artis"),
    MOST_PLAYED("Sering diputar"),
}

enum class LibraryFilterChip(val label: String) {
    ALL("Semua"),
    DOWNLOADS("Unduhan"),
    PLAYLISTS("Playlist"),
    ARTISTS("Artis"),
    ALBUMS("Album"),
    SONGS("Lagu"),
}

/** Menyimpan chip filter, urutan, & mode grid Pustaka selama sesi app agar pindah tab bawah tidak pernah mereset. */
private object LibrarySessionMemory {
    @Volatile
    var activeFilter: LibraryFilterChip = LibraryFilterChip.ALL

    @Volatile
    var isGridView: Boolean = false

    @Volatile
    var sort: LibrarySort = LibrarySort.RECENT

    @Volatile
    var favoritesOnlyInList: Boolean = false
}

@Immutable
data class LibraryUiState(
    val activeSource: AudioSourceType = AudioSourceType.STREAMING,
    val activeFilter: LibraryFilterChip = LibrarySessionMemory.activeFilter,
    val isGridView: Boolean = LibrarySessionMemory.isGridView,
    val openCategory: LibraryTileCategory? = null,
    val sort: LibrarySort = LibrarySessionMemory.sort,
    val favoritesOnlyInList: Boolean = LibrarySessionMemory.favoritesOnlyInList,
    val tracks: List<Track> = emptyList(),
    val recentlyPlayedTracks: List<Track> = emptyList(),
    val offlineTracks: List<Track> = emptyList(),
    val offlineTrackIds: Set<String> = emptySet(),
    val onDeviceTrackKeys: Set<String> = emptySet(),
    val localImportTrackKeys: Set<String> = emptySet(),
    val downloadProgress: Map<String, Float> = emptyMap(),
    val activeDownloads: List<ActiveDownloadItem> = emptyList(),
    val failedDownloads: List<Track> = emptyList(),
    val offlineTrackSizes: Map<String, Long> = emptyMap(),
    val offlineTotalBytes: Long = 0L,
    val batchArtistQuery: String = "",
    val batchArtists: List<Artist> = emptyList(),
    val batchSelectedArtist: Artist? = null,
    val batchArtistTracks: List<Track> = emptyList(),
    val isBatchLoading: Boolean = false,
    val streamingFavorites: List<Track> = emptyList(),
    val streamingPlaylists: List<MupaUserPlaylist> = emptyList(),
    val playlists: List<UserPlaylistEntity> = emptyList(),
    val userPlaylists: List<MupaUserPlaylist> = emptyList(),
    val savedCollections: List<MupaSavedCollection> = emptyList(),
    val connectedFolders: List<LocalFolderEntity> = emptyList(),
    val importProgress: LocalImportProgress = LocalImportProgress(),
    val playlistAddQuery: String = "",
    val playlistAddResults: List<Track> = emptyList(),
    val isSearchingPlaylistAdd: Boolean = false,
    val isImportingPlaylistLink: Boolean = false,
    val playlistImportStatus: String? = null,
    val playlistImportProgress: Float = 0f,
    val playlistImportError: String? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
) {
    val savedAlbums: List<MupaSavedCollection>
        get() = savedCollections.filterNot { it.isPublicPlaylist }
    val savedPublicPlaylists: List<MupaSavedCollection>
        get() = savedCollections.filter { it.isPublicPlaylist }
    val albumsCount: Int
        get() = (tracks.mapNotNull { it.albumTitle?.trim()?.takeIf { a -> a.isNotBlank() } }.distinct().size) + savedAlbums.size
    val artistsCount: Int
        get() = tracks.map { it.artistName.trim() }.filter { it.isNotBlank() }.distinct().size
    val recentlyAddedTracks: List<Track>
        get() = tracks.sortedByDescending { it.dateAddedEpochMs }.take(30)
    val favoriteTracks: List<Track>
        get() = tracks.filter { it.isFavorite }

    fun tracksForOpenCategory(): List<Track> {
        val base = when (openCategory) {
            LibraryTileCategory.SONGS, LibraryTileCategory.ALBUMS, LibraryTileCategory.ARTISTS, null -> tracks
            LibraryTileCategory.RECENTLY_PLAYED ->
                recentlyPlayedTracks.filter { it.sourceType == activeSource }.ifEmpty { recentlyPlayedTracks }
            LibraryTileCategory.RECENTLY_ADDED -> recentlyAddedTracks
            LibraryTileCategory.FAVORITES -> favoriteTracks
            LibraryTileCategory.PLAYLISTS -> tracks
        }.let { list ->
            if (favoritesOnlyInList) list.filter { it.isFavorite } else list
        }

        // Untuk "Baru Diputar" pada sort Terbaru, pertahankan urutan paling baru diputar persis
        if (openCategory == LibraryTileCategory.RECENTLY_PLAYED && sort == LibrarySort.RECENT) {
            return base
        }

        return when (sort) {
            LibrarySort.RECENT -> base.sortedByDescending { it.dateAddedEpochMs }
            LibrarySort.TITLE_ASC -> base.sortedBy { TrackDisplayRules.formatTrack(it, stripArtistName = true).title.lowercase() }
            LibrarySort.ARTIST -> base.sortedWith(
                compareBy<Track> { it.artistName.lowercase() }
                    .thenBy { TrackDisplayRules.formatTrack(it, stripArtistName = true).title.lowercase() },
            )
            LibrarySort.MOST_PLAYED -> base.sortedByDescending { it.playCount }
        }
    }

    fun isTrackAlreadyOnDevice(track: Track): Boolean {
        if (track.id in offlineTrackIds) return true
        return OfflineDownloadRepository.buildDuplicateKeys(track).any { it in onDeviceTrackKeys }
    }

    fun isTrackInLocalImports(track: Track): Boolean {
        if (track.sourceType == AudioSourceType.LOCAL) return true
        return OfflineDownloadRepository.buildDuplicateKeys(track).any { it in localImportTrackKeys }
    }
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val musicSource: MusicSource,
    private val artistRepository: ArtistRepository,
    private val catalogAggregator: MultiProviderCatalogAggregator,
    private val preferencesRepository: PreferencesRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val favoritesRepository: FavoritesRepository,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val userPlaylistStore: UserPlaylistStore,
    private val offlineDownloadRepository: OfflineDownloadRepository,
    private val publicPlaylistLinkImporter: com.xeno.mupa.data.playlist.PublicPlaylistLinkImporter,
) : ViewModel() {

    private val libraryPrefs by lazy {
        appContext.getSharedPreferences("mupa_library_prefs", android.content.Context.MODE_PRIVATE)
    }

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var cachedStreamingTracks: List<Track> = emptyList()
    private var lastLoadedStreaming: Boolean = false
    private var favoriteArtistsCache: List<Artist> = emptyList()
    private var batchArtistSearchJob: kotlinx.coroutines.Job? = null
    private var batchTracksLoadJob: kotlinx.coroutines.Job? = null
    private var playlistAddSearchJob: kotlinx.coroutines.Job? = null
    private var playlistLinkImportJob: kotlinx.coroutines.Job? = null

    init {
        val savedSort = libraryPrefs.getString("library_sort", null)?.let { raw ->
            runCatching { LibrarySort.valueOf(raw) }.getOrNull()
        }
        val savedFavOnly = libraryPrefs.getBoolean("library_favorites_only", false)
        if (savedSort != null) {
            LibrarySessionMemory.sort = savedSort
        }
        LibrarySessionMemory.favoritesOnlyInList = savedFavOnly
        if (savedSort != null || savedFavOnly) {
            _uiState.update {
                it.copy(
                    sort = savedSort ?: it.sort,
                    favoritesOnlyInList = savedFavOnly,
                )
            }
        }
        viewModelScope.launch {
            listeningStatsRepository.stats.collect { snap ->
                _uiState.update { it.copy(recentlyPlayedTracks = snap.recentlyPlayed) }
            }
        }
        viewModelScope.launch {
            combine(
                offlineDownloadRepository.offlineTracks,
                offlineDownloadRepository.offlineTrackIds,
                offlineDownloadRepository.activeProgress,
                offlineDownloadRepository.totalBytes,
            ) { tracks, ids, prog, bytes ->
                QuadOff(tracks, ids, prog, bytes)
            }.collect { (tracks, ids, prog, bytes) ->
                _uiState.update {
                    it.copy(
                        offlineTracks = tracks,
                        offlineTrackIds = ids,
                        downloadProgress = prog,
                        offlineTotalBytes = bytes,
                    )
                }
            }
        }
        viewModelScope.launch {
            offlineDownloadRepository.localImportTrackKeys.collect { localKeys ->
                _uiState.update { it.copy(localImportTrackKeys = localKeys) }
            }
        }
        viewModelScope.launch {
            combine(
                offlineDownloadRepository.activeDownloads,
                offlineDownloadRepository.failedDownloads,
                offlineDownloadRepository.trackFileSizes,
                offlineDownloadRepository.onDeviceTrackKeys,
            ) { active, failed, sizes, onDevKeys ->
                QuadOff(active, failed, sizes, onDevKeys)
            }.collect { (active, failed, sizes, onDevKeys) ->
                _uiState.update {
                    it.copy(
                        activeDownloads = active,
                        failedDownloads = failed,
                        offlineTrackSizes = sizes,
                        onDeviceTrackKeys = onDevKeys,
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                userPlaylistStore.playlists,
                preferencesRepository.userPreferences.map { it.activeSource }.distinctUntilChanged(),
            ) { allPlaylists, src ->
                allPlaylists.filter { it.sourceType == src } to allPlaylists.filter { it.sourceType == AudioSourceType.STREAMING }
            }.collect { (filtered, streamingPls) ->
                _uiState.update { it.copy(userPlaylists = filtered, streamingPlaylists = streamingPls) }
            }
        }
        viewModelScope.launch {
            userPlaylistStore.savedCollections.collect { saved ->
                _uiState.update { it.copy(savedCollections = saved) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.userPreferences
                .map { it.followedArtistIds + it.favoriteArtistIds }
                .distinctUntilChanged()
                .collect { ids ->
                    val allArtists = artistRepository.getArtistsByIds(ids).getOrDefault(emptyList())
                    favoriteArtistsCache = allArtists
                    if (_uiState.value.batchArtistQuery.isBlank()) {
                        _uiState.update { it.copy(batchArtists = allArtists) }
                    }
                }
        }
        viewModelScope.launch {
            favoritesRepository.favorites.collect { allFavs ->
                _uiState.update {
                    it.copy(streamingFavorites = allFavs.filter { t -> t.sourceType == AudioSourceType.STREAMING })
                }
            }
        }
        viewModelScope.launch {
            combine(
                preferencesRepository.userPreferences.map { it.activeSource }.distinctUntilChanged(),
                localLibraryRepository.localTracksFlow,
                localLibraryRepository.localFoldersFlow,
                localLibraryRepository.importProgress,
                favoritesRepository.favorites,
            ) { source, localTracks, folders, progress, allFavs ->
                Penta(source, localTracks, folders, progress, allFavs)
            }.collect { (source, localTracks, folders, progress, allFavs) ->
                val favIdSet = allFavs.mapTo(HashSet()) { it.id }
                val sourceFavs = allFavs.filter { it.sourceType == source }
                _uiState.update {
                    it.copy(
                        activeSource = source,
                        connectedFolders = folders,
                        importProgress = progress,
                    )
                }
                if (source == AudioSourceType.LOCAL) {
                    val mergedLocal = LinkedHashMap<String, Track>()
                    localTracks.forEach { t ->
                        mergedLocal[t.id] = t.copy(isFavorite = t.isFavorite || t.id in favIdSet)
                    }
                    sourceFavs.forEach { fav ->
                        mergedLocal.putIfAbsent(fav.id, fav.copy(isFavorite = true))
                    }
                    _uiState.update {
                        it.copy(
                            tracks = mergedLocal.values.toList(),
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                } else {
                    if (lastLoadedStreaming) {
                        applyStreamingTracksWithFavorites(cachedStreamingTracks, sourceFavs, favIdSet)
                    } else {
                        loadStreamingLibrary(sourceFavs, favIdSet)
                    }
                }
                observePlaylistsFor(source)
            }
        }
    }

    private fun applyStreamingTracksWithFavorites(
        baseTracks: List<Track>,
        streamingFavs: List<Track>,
        favIdSet: Set<String>,
    ) {
        val merged = LinkedHashMap<String, Track>()
        // Pastikan setiap lagu streaming favorit SELALU muncul di Pustaka & Favorit
        streamingFavs.forEach { fav ->
            merged[fav.id] = fav.copy(isFavorite = true)
        }
        baseTracks.forEach { t ->
            merged.putIfAbsent(t.id, t.copy(isFavorite = t.id in favIdSet))
        }
        _uiState.update {
            it.copy(
                tracks = merged.values.toList(),
                isLoading = false,
                errorMessage = null,
            )
        }
    }

    private var playlistsJob: kotlinx.coroutines.Job? = null

    private fun observePlaylistsFor(source: AudioSourceType) {
        playlistsJob?.cancel()
        playlistsJob = viewModelScope.launch {
            localLibraryRepository.observePlaylists(source).collect { pls ->
                _uiState.update { it.copy(playlists = pls) }
                if (pls.isNotEmpty()) {
                    userPlaylistStore.ensureLegacyPlaylistsImported(
                        pls.map { Triple(it.id, it.name, source) },
                    )
                }
            }
        }
    }

    private fun loadStreamingLibrary(
        initialFavs: List<Track> = favoritesRepository.favorites.value.filter { it.sourceType == AudioSourceType.STREAMING },
        initialFavIds: Set<String> = favoritesRepository.favoriteIds.value,
    ) {
        viewModelScope.launch {
            if (initialFavs.isNotEmpty()) {
                applyStreamingTracksWithFavorites(cachedStreamingTracks, initialFavs, initialFavIds)
            } else {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            musicSource.getLibraryTracks(AudioSourceType.STREAMING)
                .onSuccess { list ->
                    cachedStreamingTracks = list
                    lastLoadedStreaming = true
                    val latestFavs = favoritesRepository.favorites.value.filter { it.sourceType == AudioSourceType.STREAMING }
                    val latestIds = favoritesRepository.favoriteIds.value
                    applyStreamingTracksWithFavorites(list, latestFavs, latestIds)
                }
                .onFailure { err ->
                    if (initialFavs.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "Gagal memuat koleksi streaming.",
                            )
                        }
                    }
                }
        }
    }

    fun selectFilterChip(chip: LibraryFilterChip) {
        LibrarySessionMemory.activeFilter = chip
        _uiState.update { it.copy(activeFilter = chip) }
    }

    fun toggleGridView() {
        val next = !_uiState.value.isGridView
        LibrarySessionMemory.isGridView = next
        _uiState.update { it.copy(isGridView = next) }
    }

    fun cancelDownload(trackId: String) {
        offlineDownloadRepository.cancelDownload(trackId)
    }

    fun retryFailedDownloads() {
        offlineDownloadRepository.retryFailedDownloads()
    }

    fun dismissFailedDownloads() {
        offlineDownloadRepository.dismissFailedDownloads()
    }

    fun onBatchArtistQueryChange(query: String) {
        _uiState.update { it.copy(batchArtistQuery = query, batchSelectedArtist = null, batchArtistTracks = emptyList()) }
        batchArtistSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(batchArtists = favoriteArtistsCache, isBatchLoading = false) }
            return
        }
        batchArtistSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isBatchLoading = true) }
            kotlinx.coroutines.delay(260L)
            val found = runCatching { catalogAggregator.getArtistsMerged(trimmed, limit = 16) }
                .getOrDefault(emptyList())
            _uiState.update { it.copy(batchArtists = found, isBatchLoading = false) }
        }
    }

    fun selectBatchArtist(artist: Artist) {
        _uiState.update { it.copy(batchSelectedArtist = artist, batchArtistTracks = emptyList(), isBatchLoading = true) }
        batchTracksLoadJob?.cancel()
        batchTracksLoadJob = viewModelScope.launch {
            val top = runCatching {
                catalogAggregator.getOfficialTopTracksForArtist(artist.id, artist.name, limit = 25)
            }.getOrDefault(emptyList())
            val finalTracks = top.ifEmpty {
                catalogAggregator.searchTracksMerged(artist.name, limit = 20).getOrDefault(emptyList())
            }
            _uiState.update { it.copy(batchArtistTracks = finalTracks, isBatchLoading = false) }
        }
    }

    fun clearBatchArtistSelection() {
        batchTracksLoadJob?.cancel()
        _uiState.update { it.copy(batchSelectedArtist = null, batchArtistTracks = emptyList(), isBatchLoading = false) }
    }

    fun switchSource(source: AudioSourceType) {
        _uiState.update { it.copy(openCategory = null) }
        viewModelScope.launch { preferencesRepository.setActiveSource(source) }
    }

    fun openCategory(category: LibraryTileCategory) {
        _uiState.update { it.copy(openCategory = category) }
    }

    fun closeCategory() {
        _uiState.update { it.copy(openCategory = null, favoritesOnlyInList = false) }
    }

    fun selectSort(sort: LibrarySort) {
        LibrarySessionMemory.sort = sort
        libraryPrefs.edit().putString("library_sort", sort.name).apply()
        _uiState.update { it.copy(sort = sort) }
    }

    fun setFavoritesOnly(enabled: Boolean) {
        LibrarySessionMemory.favoritesOnlyInList = enabled
        libraryPrefs.edit().putBoolean("library_favorites_only", enabled).apply()
        _uiState.update { it.copy(favoritesOnlyInList = enabled) }
    }

    fun importFiles(uris: List<Uri>) {
        viewModelScope.launch { localLibraryRepository.importAudioFiles(uris) }
    }

    fun importFolder(treeUri: Uri) {
        viewModelScope.launch { localLibraryRepository.importAudioFolder(treeUri) }
    }

    fun rescanFolders() {
        viewModelScope.launch { localLibraryRepository.rescanFolders() }
    }

    fun removeFolder(treeUriString: String) {
        viewModelScope.launch { localLibraryRepository.removeLocalFolder(treeUriString) }
    }

    fun resetLocalLibrary() {
        viewModelScope.launch { localLibraryRepository.resetAllLocalLibrary() }
    }

    fun removeLocalTrack(trackId: String) {
        viewModelScope.launch { localLibraryRepository.removeTrackFromLibrary(trackId) }
    }

    fun toggleLocalFavorite(trackId: String) {
        val track = _uiState.value.tracks.firstOrNull { it.id == trackId }
        favoritesRepository.toggleFavoriteById(trackId, fallbackTrack = track)
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        userPlaylistStore.createPlaylist(trimmed, _uiState.value.activeSource)
    }

    fun deletePlaylist(playlistId: String) {
        userPlaylistStore.deletePlaylist(playlistId)
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        userPlaylistStore.renamePlaylist(playlistId, newName)
    }

    fun togglePinPlaylist(playlistId: String) {
        userPlaylistStore.togglePinPlaylist(playlistId)
    }

    fun setPlaylistCustomCover(playlistId: String, uri: Uri) {
        userPlaylistStore.setPlaylistCustomCover(playlistId, uri)
    }

    fun moveTrackInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        userPlaylistStore.moveTrackInPlaylist(playlistId, fromIndex, toIndex)
    }

    fun togglePinCollection(collectionId: String) {
        userPlaylistStore.togglePinCollection(collectionId)
    }

    fun removeSavedCollection(collectionId: String) {
        userPlaylistStore.removeSavedCollection(collectionId)
    }

    fun cloneSavedCollectionToPlaylist(collection: MupaSavedCollection) {
        userPlaylistStore.cloneCollectionToUserPlaylist(collection)
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        userPlaylistStore.addTrackToPlaylist(playlistId, track)
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        userPlaylistStore.removeTrackFromPlaylist(playlistId, trackId)
    }

    fun createPlaylistWithTrack(name: String, track: Track) {
        val created = userPlaylistStore.createPlaylist(name, _uiState.value.activeSource) ?: return
        userPlaylistStore.addTrackToPlaylist(created.id, track)
    }

    /** v3.8.0 — Live Search lagu (global 4-provider untuk Streaming & filter instan untuk Lokal) di dalam sheet Tambah Lagu ke Playlist. */
    fun onPlaylistAddQueryChange(query: String) {
        _uiState.update { it.copy(playlistAddQuery = query) }
        playlistAddSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(playlistAddResults = emptyList(), isSearchingPlaylistAdd = false) }
            return
        }
        val state = _uiState.value
        val localPool = (state.tracks + state.recentlyPlayedTracks.filter { it.sourceType == state.activeSource })
            .distinctBy { it.id }
        val localMatches = localPool.filter { tr ->
            tr.title.contains(trimmed, ignoreCase = true) ||
                tr.artistName.contains(trimmed, ignoreCase = true) ||
                (tr.albumTitle?.contains(trimmed, ignoreCase = true) == true)
        }
        if (state.activeSource == AudioSourceType.LOCAL) {
            _uiState.update { it.copy(playlistAddResults = localMatches, isSearchingPlaylistAdd = false) }
            return
        }
        _uiState.update { it.copy(playlistAddResults = localMatches, isSearchingPlaylistAdd = true) }
        playlistAddSearchJob = viewModelScope.launch {
            kotlinx.coroutines.delay(260L)
            try {
                catalogAggregator.searchTracksProgressive(trimmed, limit = 30).collect { remoteRaw ->
                    val filteredRemote = catalogAggregator.applySmartFilter(
                        query = trimmed,
                        tracks = remoteRaw,
                        filter = com.xeno.mupa.streaming.aggregator.SearchSmartFilter.OFFICIAL_CLEAN,
                    )
                    val combined = (filteredRemote + localMatches).distinctBy { it.id }
                    _uiState.update { it.copy(playlistAddResults = combined) }
                }
            } catch (_: Throwable) {
                // Pertahankan hasil cocok lokal bila pencarian daring terputus
            } finally {
                _uiState.update { it.copy(isSearchingPlaylistAdd = false) }
            }
        }
    }

    fun clearPlaylistAddSearch() {
        playlistAddSearchJob?.cancel()
        _uiState.update { it.copy(playlistAddQuery = "", playlistAddResults = emptyList(), isSearchingPlaylistAdd = false) }
    }

    /** v3.8.0 — Import Playlist dari Link Publik (Spotify / Apple Music / Deezer / YTM / SoundCloud) tanpa login. */
    fun importPlaylistFromLink(rawUrlText: String, onImported: (String) -> Unit = {}) {
        if (rawUrlText.isBlank()) return
        playlistLinkImportJob?.cancel()
        _uiState.update {
            it.copy(
                isImportingPlaylistLink = true,
                playlistImportStatus = "Menyiapkan impor link...",
                playlistImportProgress = 0.05f,
                playlistImportError = null,
            )
        }
        playlistLinkImportJob = viewModelScope.launch {
            val res = publicPlaylistLinkImporter.importFromText(
                rawText = rawUrlText,
                maxTracks = 60,
                onProgress = { done, total, status ->
                    val frac = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0.05f, 1f) else 0.12f
                    _uiState.update {
                        it.copy(
                            playlistImportStatus = status,
                            playlistImportProgress = frac,
                        )
                    }
                },
            )
            res.onSuccess { imported ->
                val created = userPlaylistStore.createPlaylist(imported.playlistTitle, AudioSourceType.STREAMING)
                if (created != null) {
                    imported.matchedTracks.forEach { tr ->
                        userPlaylistStore.addTrackToPlaylist(created.id, tr)
                    }
                    _uiState.update {
                        it.copy(
                            isImportingPlaylistLink = false,
                            playlistImportStatus = "Berhasil impor ${imported.matchedTracks.size}/${imported.totalFound} lagu dari ${imported.sourcePlatform}!",
                            playlistImportProgress = 1f,
                            playlistImportError = null,
                        )
                    }
                    onImported(created.id)
                } else {
                    _uiState.update {
                        it.copy(
                            isImportingPlaylistLink = false,
                            playlistImportError = "Gagal membuat playlist baru.",
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImportingPlaylistLink = false,
                        playlistImportStatus = null,
                        playlistImportError = err.message ?: "Gagal membaca link playlist.",
                    )
                }
            }
        }
    }

    fun clearPlaylistImportFeedback() {
        _uiState.update {
            it.copy(
                playlistImportStatus = null,
                playlistImportProgress = 0f,
                playlistImportError = null,
            )
        }
    }

    fun toggleDownloadTrack(track: Track) {
        if (offlineDownloadRepository.isDownloaded(track.id)) {
            offlineDownloadRepository.deleteDownload(track.id)
        } else {
            offlineDownloadRepository.downloadTrack(track)
        }
    }

    fun downloadTracks(tracks: List<Track>) {
        offlineDownloadRepository.downloadTracks(tracks)
    }

    fun clearAllDownloads() {
        offlineDownloadRepository.clearAllDownloads()
    }

    fun retry() {
        if (_uiState.value.activeSource == AudioSourceType.STREAMING) {
            loadStreamingLibrary()
        } else {
            rescanFolders()
        }
    }

    private data class Penta<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
    private data class QuadOff<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}

/**
 * Layar Pustaka bergaya Mupa Calm dengan struktur tile kategori + switch Awan/Ponsel (perbaikan B7 & B12).
 * - Switch Awan (Streaming) / Ponsel (Lokal) di header memisahkan sumber secara nyata.
 * - Mode Lokal memiliki tombol eksplisit Import Lagu, Import Folder, dan Pindai Ulang Folder.
 * - Drill-down daftar memakai SATU tombol Urutkan/Filter (MupaFilterSheet), bukan 3 baris chip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onSwitchSource: (AudioSourceType) -> Unit,
    onOpenCategory: (LibraryTileCategory) -> Unit,
    onCloseCategory: () -> Unit,
    onSelectSort: (LibrarySort) -> Unit,
    onSetFavoritesOnly: (Boolean) -> Unit,
    onImportLocalFiles: () -> Unit,
    onImportLocalFolder: () -> Unit,
    onRescanFolders: () -> Unit,
    onRemoveFolder: (String) -> Unit = {},
    onResetLocalLibrary: () -> Unit = {},
    onRemoveLocalTrack: (String) -> Unit,
    onToggleFavoriteTrack: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onRetry: () -> Unit,
    onDeletePlaylist: (String) -> Unit = {},
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onTogglePinPlaylist: (String) -> Unit = {},
    onSetPlaylistCover: (String, Uri) -> Unit = { _, _ -> },
    onMoveTrackInPlaylist: (String, Int, Int) -> Unit = { _, _, _ -> },
    onTogglePinCollection: (String) -> Unit = {},
    onRemoveSavedCollection: (String) -> Unit = {},
    onCloneSavedCollection: (MupaSavedCollection) -> Unit = {},
    onAddTrackToPlaylist: (String, Track) -> Unit = { _, _ -> },
    onRemoveTrackFromPlaylist: (String, String) -> Unit = { _, _ -> },
    onCreatePlaylistWithTrack: (String, Track) -> Unit = { _, _ -> },
    onPlaylistAddQueryChange: (String) -> Unit = {},
    onClearPlaylistAddSearch: () -> Unit = {},
    onImportPlaylistFromLink: (String, (String) -> Unit) -> Unit = { _, _ -> },
    onClearPlaylistImportFeedback: () -> Unit = {},
    onToggleDownloadTrack: (Track) -> Unit = {},
    onDownloadTracks: (List<Track>) -> Unit = {},
    onClearAllDownloads: () -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onRetryFailedDownloads: () -> Unit = {},
    onDismissFailedDownloads: () -> Unit = {},
    onBatchArtistQueryChange: (String) -> Unit = {},
    onSelectBatchArtist: (Artist) -> Unit = {},
    onClearBatchArtistSelection: () -> Unit = {},
    onSelectFilterChip: (LibraryFilterChip) -> Unit = {},
    onToggleGridView: () -> Unit = {},
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)? = null,
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onOpenArtist: (Artist) -> Unit = {},
    scrollToTopSignal: Int = 0,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var showFilterSheet by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var showLinkImportDialog by remember { mutableStateOf(false) }
    var linkImportInput by remember { mutableStateOf("") }
    var showClearDownloadsDialog by remember { mutableStateOf(false) }
    var showMultiDownloadSheet by remember { mutableStateOf(false) }
    var openOfflineArtist by remember { mutableStateOf<Pair<Artist, List<Track>>?>(null) }
    var openSavedCollection by remember { mutableStateOf<MupaSavedCollection?>(null) }
    var playlistPendingCoverId by remember { mutableStateOf<String?>(null) }
    val playlistCoverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val targetId = playlistPendingCoverId
        playlistPendingCoverId = null
        if (uri != null && targetId != null) {
            onSetPlaylistCover(targetId, uri)
        }
    }
    var newPlaylistName by remember { mutableStateOf("") }
    var offlineSearchQuery by remember { mutableStateOf("") }
    val activeFilter = uiState.activeFilter
    val isGridView = uiState.isGridView
    var contextTrack by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }
    var showAddTracksPickerForPlaylistId by remember { mutableStateOf<String?>(null) }

    val openPlaylist = remember(uiState.userPlaylists, openPlaylistId) {
        openPlaylistId?.let { id -> uiState.userPlaylists.firstOrNull { it.id == id } }
    }

    MupaAddToPlaylistSheet(
        track = trackForPlaylistSheet,
        playlists = uiState.userPlaylists,
        onDismiss = { trackForPlaylistSheet = null },
        onSelectPlaylist = onAddTrackToPlaylist,
        onCreatePlaylistWithTrack = onCreatePlaylistWithTrack,
    )

    val pickerPlaylist = remember(uiState.userPlaylists, showAddTracksPickerForPlaylistId) {
        showAddTracksPickerForPlaylistId?.let { id -> uiState.userPlaylists.firstOrNull { it.id == id } }
    }
    if (pickerPlaylist != null) {
        LibraryAddSongsToPlaylistSheet(
            playlist = pickerPlaylist,
            availableTracks = (uiState.tracks + uiState.recentlyPlayedTracks.filter { it.sourceType == uiState.activeSource })
                .distinctBy { it.id },
            searchQuery = uiState.playlistAddQuery,
            searchResults = uiState.playlistAddResults,
            isSearching = uiState.isSearchingPlaylistAdd,
            isStreamingMode = uiState.activeSource == AudioSourceType.STREAMING,
            stripArtistName = stripArtistName,
            onSearchQueryChange = onPlaylistAddQueryChange,
            onToggleTrack = { tr, alreadyInside ->
                if (alreadyInside) {
                    onRemoveTrackFromPlaylist(pickerPlaylist.id, tr.id)
                } else {
                    onAddTrackToPlaylist(pickerPlaylist.id, tr)
                }
            },
            onDismiss = {
                onClearPlaylistAddSearch()
                showAddTracksPickerForPlaylistId = null
            },
        )
    }

    contextTrack?.let { tr ->
        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
        val activePl = openPlaylist
        MupaTrackContextSheet(
            visible = true,
            title = disp.title,
            subtitle = disp.subtitle,
            artworkUrl = tr.artworkUrl,
            isFavorite = tr.isFavorite,
            onDismiss = { contextTrack = null },
            onToggleFavorite = { onToggleFavoriteTrack(tr.id) },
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
            onOpenArtist = if (tr.sourceType == AudioSourceType.STREAMING) {
                {
                    onOpenArtist(
                        Artist(
                            id = "lib_art_${tr.artistName.lowercase().hashCode()}",
                            name = tr.artistName,
                            artworkUrl = tr.artworkUrl,
                            sourceType = tr.sourceType,
                        ),
                    )
                }
            } else {
                null
            },
            onRemoveLocal = when {
                activePl != null -> ({ onRemoveTrackFromPlaylist(activePl.id, tr.id) })
                tr.sourceType == AudioSourceType.LOCAL -> ({ onRemoveLocalTrack(tr.id) })
                else -> null
            },
            removeLabel = if (activePl != null) "Hapus dari ${activePl.name}" else "Hapus dari pustaka lokal",
        )
    }

    BackHandler(enabled = openPlaylist != null || uiState.openCategory != null) {
        when {
            openPlaylist != null -> openPlaylistId = null
            else -> onCloseCategory()
        }
    }

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            if (openPlaylistId != null) openPlaylistId = null
            if (uiState.openCategory != null) onCloseCategory()
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.mupaSmoothScrollToTop()
            }
        }
    }

    if (showLinkImportDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isImportingPlaylistLink) {
                    showLinkImportDialog = false
                    onClearPlaylistImportFeedback()
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text("Impor Playlist dari Link", color = MaterialTheme.colorScheme.onSurface)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Tempel link playlist/album publik dari Spotify, Deezer, Apple Music, YouTube Music, atau SoundCloud (tanpa login).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = linkImportInput,
                        onValueChange = { linkImportInput = it },
                        placeholder = { Text("https://open.spotify.com/playlist/...") },
                        singleLine = false,
                        maxLines = 3,
                        enabled = !uiState.isImportingPlaylistLink,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (uiState.isImportingPlaylistLink) {
                        LinearProgressIndicator(
                            progress = { uiState.playlistImportProgress },
                            modifier = Modifier.fillMaxWidth().clip(MupaRadii.Pill),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    uiState.playlistImportStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    uiState.playlistImportError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                MupaPrimaryButton(
                    text = if (uiState.isImportingPlaylistLink) "Mengimpor..." else "Impor",
                    enabled = !uiState.isImportingPlaylistLink && linkImportInput.isNotBlank(),
                    onClick = {
                        onImportPlaylistFromLink(linkImportInput) { createdId ->
                            linkImportInput = ""
                            showLinkImportDialog = false
                            openPlaylistId = createdId
                        }
                    },
                )
            },
            dismissButton = {
                MupaTextButton(
                    text = "Tutup",
                    onClick = {
                        if (!uiState.isImportingPlaylistLink) {
                            showLinkImportDialog = false
                            onClearPlaylistImportFeedback()
                        }
                    },
                )
            },
        )
    }

    if (showNewPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Playlist Baru", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        placeholder = { Text("Nama playlist...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (uiState.activeSource == AudioSourceType.STREAMING) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkSmall)
                                .clickable {
                                    showNewPlaylistDialog = false
                                    onClearPlaylistImportFeedback()
                                    showLinkImportDialog = true
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Impor dari Link Publik",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Spotify, Apple Music, Deezer, YTM, SoundCloud",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                MupaPrimaryButton(
                    text = "Buat",
                    onClick = {
                        onCreatePlaylist(newPlaylistName)
                        newPlaylistName = ""
                        showNewPlaylistDialog = false
                    },
                )
            },
            dismissButton = {
                MupaTextButton(text = "Batal", onClick = { showNewPlaylistDialog = false })
            },
        )
    }

    if (showClearDownloadsDialog) {
        AlertDialog(
            onDismissRequest = { showClearDownloadsDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Hapus Semua Unduhan?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                val mb = String.format(java.util.Locale.US, "%.1f MB", uiState.offlineTotalBytes / (1024.0 * 1024.0))
                Text(
                    text = "${uiState.offlineTracks.size} lagu offline ($mb) akan dihapus dari penyimpanan perangkat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                MupaPrimaryButton(
                    text = "Hapus Semua",
                    onClick = {
                        onClearAllDownloads()
                        offlineSearchQuery = ""
                        showClearDownloadsDialog = false
                    },
                )
            },
            dismissButton = {
                MupaTextButton(text = "Batal", onClick = { showClearDownloadsDialog = false })
            },
        )
    }

    // Sheet Multi-Download Massal (Dari Artis / Favorit / Playlist) — Mupa V2.1
    if (showMultiDownloadSheet) {
        LibraryMultiDownloadSheet(
            uiState = uiState,
            stripArtistName = stripArtistName,
            onQueryChange = onBatchArtistQueryChange,
            onSelectArtist = onSelectBatchArtist,
            onClearArtist = onClearBatchArtistSelection,
            onDownloadSelected = { selected ->
                onDownloadTracks(selected)
                showMultiDownloadSheet = false
            },
            onDismiss = { showMultiDownloadSheet = false },
        )
    }

    // Sheet "Artis di Perangkatmu" — menampilkan HANYA lagu milik artis tsb yang tersimpan di perangkat (bukan katalog resmi)
    openOfflineArtist?.let { (artist, artistTracks) ->
        LibraryOfflineArtistSheet(
            artist = artist,
            tracks = artistTracks,
            stripArtistName = stripArtistName,
            currentPlayingTrackId = currentPlayingTrackId,
            onPlayTrack = { list, idx ->
                onPlayTrack(list, idx)
                openOfflineArtist = null
            },
            onPlayShuffled = { list ->
                if (onPlayShuffled != null) {
                    onPlayShuffled(list, QueueSource.Local(artist.name))
                } else {
                    onPlayTrack(list.shuffled(), 0)
                }
                openOfflineArtist = null
            },
            onTrackMore = { tr -> contextTrack = tr },
            onDismiss = { openOfflineArtist = null },
        )
    }

    MupaFilterSheet(
        visible = showFilterSheet,
        title = "Urutkan & Filter",
        options = LibrarySort.entries.map { it.label },
        selectedIndex = uiState.sort.ordinal,
        onSelect = { idx -> onSelectSort(LibrarySort.entries[idx]) },
        onDismiss = { showFilterSheet = false },
        extraToggleLabel = "Hanya Favorit",
        extraToggleChecked = uiState.favoritesOnlyInList,
        onExtraToggleChange = onSetFavoritesOnly,
    )

    AnimatedContent(
        targetState = Pair(uiState.openCategory, openPlaylist?.id),
        transitionSpec = {
            val openingDetail = targetState.first != null || targetState.second != null
            if (openingDetail) {
                (slideInHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(300),
                    initialOffsetX = { fullWidth -> (fullWidth * 0.24f).toInt() },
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
                        targetOffsetX = { fullWidth -> (fullWidth * 0.24f).toInt() },
                    ) + fadeOut(animationSpec = MupaMotion.standardTween(160)))
            }
        },
        label = "library_category_transition",
        modifier = modifier.fillMaxSize(),
    ) { (openCategory, activePlaylistId) ->
        val activePlaylist = activePlaylistId?.let { id -> uiState.userPlaylists.firstOrNull { it.id == id } }
    // Sheet detail untuk Album / EP / Playlist Publik yang Disimpan (Pilar 1 v3.7.0)
    openSavedCollection?.let { saved ->
        val liveSaved = uiState.savedCollections.firstOrNull { it.id == saved.id } ?: saved
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { openSavedCollection = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = liveSaved.artworkUrl,
                        contentDescription = liveSaved.title,
                        size = 68.dp,
                        shape = MupaRadii.ArtworkMedium,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "${liveSaved.collectionType.uppercase()} · ${liveSaved.tracks.size} LAGU",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = liveSaved.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (liveSaved.subtitle.isNotBlank()) {
                            Text(
                                text = liveSaved.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = { onTogglePinCollection(liveSaved.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = if (liveSaved.isPinned) "Lepas pin" else "Sematkan ke puncak",
                            tint = if (liveSaved.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            onRemoveSavedCollection(liveSaved.id)
                            openSavedCollection = null
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus dari simpanan",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MupaPrimaryButton(
                        text = "Putar",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = {
                            if (liveSaved.tracks.isNotEmpty()) onPlayTrack(liveSaved.tracks, 0)
                            openSavedCollection = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                    MupaSecondaryButton(
                        text = "Acak",
                        icon = Icons.Rounded.Shuffle,
                        onClick = {
                            if (liveSaved.tracks.isNotEmpty()) onPlayTrack(liveSaved.tracks.shuffled(), 0)
                            openSavedCollection = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { onDownloadTracks(liveSaved.tracks) },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadForOffline,
                            contentDescription = "Unduh semua",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (liveSaved.isPublicPlaylist) {
                        IconButton(
                            onClick = {
                                onCloneSavedCollection(liveSaved)
                                openSavedCollection = null
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Salin ke Playlist Saya",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(
                        items = liveSaved.tracks,
                        key = { idx, tr -> "saved_col_trk_${idx}_${tr.id}" },
                    ) { idx, tr ->
                        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                        MupaTrackRow(
                            title = disp.title,
                            subtitle = disp.subtitle,
                            durationText = disp.durationText,
                            artworkUrl = tr.artworkUrl ?: liveSaved.artworkUrl,
                            isPlaying = tr.id == currentPlayingTrackId,
                            onClick = {
                                onPlayTrack(liveSaved.tracks, idx)
                                openSavedCollection = null
                            },
                            onMoreClick = { contextTrack = tr },
                        )
                    }
                }
            }
        }
    }

    if (activePlaylist != null) {
            LibraryPlaylistDetailView(
                playlist = activePlaylist,
                stripArtistName = stripArtistName,
                currentPlayingTrackId = currentPlayingTrackId,
                contentPadding = contentPadding,
                onBack = { openPlaylistId = null },
                onAddSongs = { showAddTracksPickerForPlaylistId = activePlaylist.id },
                onDownloadAll = { onDownloadTracks(activePlaylist.tracks) },
                onTogglePin = { onTogglePinPlaylist(activePlaylist.id) },
                onRenamePlaylist = { newName -> onRenamePlaylist(activePlaylist.id, newName) },
                onPickCustomCover = {
                    playlistPendingCoverId = activePlaylist.id
                    playlistCoverPicker.launch(arrayOf("image/*"))
                },
                onMoveTrack = { fromIdx, toIdx -> onMoveTrackInPlaylist(activePlaylist.id, fromIdx, toIdx) },
                onDeletePlaylist = {
                    onDeletePlaylist(activePlaylist.id)
                    openPlaylistId = null
                },
                onPlayTrack = onPlayTrack,
                onPlayShuffled = onPlayShuffled,
                onTrackMore = { contextTrack = it },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (openCategory != null) {
            LibraryCategoryDetailList(
                category = openCategory,
                uiState = uiState,
                stripArtistName = stripArtistName,
                currentPlayingTrackId = currentPlayingTrackId,
                contentPadding = contentPadding,
                onBack = onCloseCategory,
                onOpenFilter = { showFilterSheet = true },
                onPlayTrack = onPlayTrack,
                onPlayShuffled = onPlayShuffled,
                onTrackMore = { contextTrack = it },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val sortedTracks = remember(uiState.tracks, uiState.sort, uiState.favoritesOnlyInList, stripArtistName) {
                val base = if (uiState.favoritesOnlyInList) uiState.tracks.filter { it.isFavorite } else uiState.tracks
                when (uiState.sort) {
                    LibrarySort.RECENT -> base.sortedByDescending { it.dateAddedEpochMs }
                    LibrarySort.TITLE_ASC -> base.sortedBy {
                        TrackDisplayRules.formatTrack(it, stripArtistName).title.lowercase()
                    }
                    LibrarySort.ARTIST -> base.sortedWith(
                        compareBy<Track> { it.artistName.lowercase() }
                            .thenBy { TrackDisplayRules.formatTrack(it, stripArtistName).title.lowercase() },
                    )
                    LibrarySort.MOST_PLAYED -> base.sortedByDescending { it.playCount }
                }
            }
            val artistGroups = remember(sortedTracks, uiState.offlineTracks, uiState.activeSource, uiState.sort) {
                val pool = if (uiState.activeSource == AudioSourceType.LOCAL) {
                    (sortedTracks + uiState.offlineTracks).distinctBy { it.id }
                } else {
                    sortedTracks
                }
                val splitRegex = Regex("""(?i)\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|×|;)\s*""")
                val ignored = setOf("", "unknown", "<unknown>", "artis tidak diketahui", "unknown artist", "various artists")
                val buckets = LinkedHashMap<String, Pair<String, MutableList<Track>>>()
                for (tr in pool) {
                    val parts = tr.artistName.split(splitRegex).map { it.trim() }.filter { it.lowercase() !in ignored }
                    val names = parts.ifEmpty {
                        val c = tr.artistName.trim()
                        if (c.lowercase() !in ignored) listOf(c) else emptyList()
                    }
                    for (name in names) {
                        val key = name.lowercase()
                        val ex = buckets[key]
                        if (ex == null) {
                            buckets[key] = name to mutableListOf(tr)
                        } else if (ex.second.none { it.id == tr.id }) {
                            ex.second.add(tr)
                        }
                    }
                }
                val rawGroups = buckets.values
                    .map { (displayName, grp) ->
                        val first = grp.first()
                        Triple(
                            Artist(
                                id = "lib_artist_${displayName.lowercase().hashCode()}",
                                name = displayName,
                                artworkUrl = grp.firstNotNullOfOrNull { it.artworkUrl },
                                sourceType = if (uiState.activeSource == AudioSourceType.LOCAL) AudioSourceType.LOCAL else first.sourceType,
                            ),
                            grp.size,
                            grp.toList(),
                        )
                    }
                when (uiState.sort) {
                    LibrarySort.TITLE_ASC, LibrarySort.ARTIST -> rawGroups.sortedBy { it.first.name.lowercase() }
                    LibrarySort.MOST_PLAYED -> rawGroups.sortedWith(
                        compareByDescending<Triple<Artist, Int, List<Track>>> { (_, _, grp) -> grp.sumOf { it.playCount } }
                            .thenByDescending { it.second },
                    )
                    LibrarySort.RECENT -> rawGroups.sortedWith(
                        compareByDescending<Triple<Artist, Int, List<Track>>> { (_, count, grp) ->
                            grp.sumOf { it.playCount } * 3 + count * 2
                        }.thenBy { it.first.name.lowercase() },
                    )
                }
            }
            val albumGroups = remember(sortedTracks, uiState.sort) {
                val rawAlbums = sortedTracks
                    .filter { !it.albumTitle.isNullOrBlank() }
                    .groupBy { "${it.albumTitle!!.trim().lowercase()}|${it.artistName.lowercase()}" }
                    .values
                    .map { grp ->
                        val first = grp.first()
                        Triple(
                            first.albumTitle!!.trim(),
                            first.artistName.trim(),
                            grp,
                        )
                    }
                when (uiState.sort) {
                    LibrarySort.TITLE_ASC -> rawAlbums.sortedBy { it.first.lowercase() }
                    LibrarySort.ARTIST -> rawAlbums.sortedWith(compareBy<Triple<String, String, List<Track>>> { it.second.lowercase() }.thenBy { it.first.lowercase() })
                    LibrarySort.MOST_PLAYED -> rawAlbums.sortedByDescending { it.third.sumOf { t -> t.playCount } }
                    LibrarySort.RECENT -> rawAlbums.sortedByDescending { it.third.maxOfOrNull { t -> t.dateAddedEpochMs } ?: 0L }
                }
            }
            val sortedPlaylists = remember(uiState.userPlaylists, uiState.sort) {
                when (uiState.sort) {
                    LibrarySort.TITLE_ASC, LibrarySort.ARTIST -> uiState.userPlaylists.sortedBy { it.name.lowercase() }
                    LibrarySort.MOST_PLAYED -> uiState.userPlaylists.sortedByDescending { it.tracks.size }
                    LibrarySort.RECENT -> uiState.userPlaylists
                }
            }
            val recentPool = remember(uiState.recentlyPlayedTracks, uiState.recentlyAddedTracks, uiState.activeSource) {
                val playedForSource = uiState.recentlyPlayedTracks.filter { it.sourceType == uiState.activeSource }
                playedForSource.ifEmpty { uiState.recentlyAddedTracks }
            }
            val hasRecentPlayed = remember(uiState.recentlyPlayedTracks, uiState.activeSource) {
                uiState.recentlyPlayedTracks.any { it.sourceType == uiState.activeSource }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
        // Header Pustaka + tombol Impor Spotify (opsional, bisa disembunyikan di Pengaturan) + Playlist Baru + Switch Awan/Ponsel
        item(key = "lib_header") {
            val libCtx = LocalContext.current
            LaunchedEffect(libCtx) {
                com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.ensureLoaded(libCtx)
            }
            val showSpotifyHeaderBtn by com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.showHeaderButton.collectAsStateWithLifecycle()
            var showSpotifyImport by remember { mutableStateOf(false) }
            if (showSpotifyImport) {
                com.xeno.mupa.ui.spotify.MupaSpotifyConnectDialog(
                    onDismiss = { showSpotifyImport = false },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Pustaka",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (uiState.activeSource == AudioSourceType.STREAMING && showSpotifyHeaderBtn) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1DB954).copy(alpha = 0.14f))
                                .border(1.dp, Color(0xFF34D399).copy(alpha = 0.42f), CircleShape)
                                .clickable { showSpotifyImport = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudSync,
                                contentDescription = "Impor dari Spotify",
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable { showNewPlaylistDialog = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Buat playlist baru",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    MupaSourceSwitch(
                        activeSource = uiState.activeSource,
                        onSwitch = onSwitchSource,
                    )
                }
            }
        }

        // Progres / ringkasan import lokal bila berjalan
        if (uiState.activeSource == AudioSourceType.LOCAL && (uiState.importProgress.isRunning || !uiState.importProgress.message.isNullOrBlank())) {
            item(key = "lib_import_status") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.ArtworkMedium)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.importProgress.isRunning) {
                        val total = uiState.importProgress.total.coerceAtLeast(1)
                        Text(
                            text = "Mengimpor lagu lokal (${uiState.importProgress.processed}/$total)...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        LinearProgressIndicator(
                            progress = { uiState.importProgress.processed.toFloat() / total.toFloat() },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (!uiState.importProgress.message.isNullOrBlank()) {
                        Text(
                            text = uiState.importProgress.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        when {
            uiState.isLoading -> {
                items(count = 4, key = { "lib_skel_$it" }, contentType = { "skeleton" }) { MupaTrackRowSkeleton() }
            }

            uiState.errorMessage != null && uiState.tracks.isEmpty() -> {
                item(key = "lib_error") {
                    MupaErrorState(message = uiState.errorMessage, onRetry = onRetry)
                }
            }

            uiState.activeSource == AudioSourceType.LOCAL && uiState.tracks.isEmpty() && uiState.offlineTracks.isEmpty() && uiState.activeDownloads.isEmpty() -> {
                item(key = "lib_local_empty") {
                    MupaEmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "Belum ada lagu lokal di-import",
                        subtitle = "Mupa tidak memindai audio sistem secara liar. Pilih file lagu atau folder musikmu sendiri agar pustaka tetap bersih.",
                        actionLabel = "Import Lagu",
                        onAction = onImportLocalFiles,
                        secondaryActionLabel = "Import Folder",
                        onSecondaryAction = onImportLocalFolder,
                    )
                }
            }

            else -> {
                val covers = uiState.tracks.mapNotNull { it.artworkUrl }.distinct()
                val recentCovers = recentPool.mapNotNull { it.artworkUrl }.distinct()

                // 1. Chip filter cepat (tersimpan lintas tab bawah — tidak pernah balik ke Semua!)
                item(key = "lib_filter_chips") {
                    val chipLabels = LibraryFilterChip.entries.map { chip ->
                        when (chip) {
                            LibraryFilterChip.DOWNLOADS -> when {
                                uiState.activeDownloads.isNotEmpty() -> "Unduhan · ↓${uiState.activeDownloads.size}"
                                uiState.offlineTracks.isNotEmpty() -> "Unduhan (${uiState.offlineTracks.size})"
                                else -> chip.label
                            }
                            else -> chip.label
                        }
                    }
                    MupaChipRow {
                        MupaSegmentedTabs(
                            items = chipLabels,
                            selectedIndex = LibraryFilterChip.entries.indexOf(activeFilter).coerceAtLeast(0),
                            onSelect = { idx ->
                                LibraryFilterChip.entries.getOrNull(idx)?.let(onSelectFilterChip)
                            },
                            minimal = true,
                        )
                    }
                }

                // 2. Pinned Hero Row (Favorit Hero harmonis mengikuti Tema + Baru Diputar/Ditambahkan) saat filter Semua
                if (activeFilter == LibraryFilterChip.ALL) {
                    item(key = "lib_pinned_hero_row") {
                        val libAppearance = com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance.current
                        val favHeroGradient = when {
                            libAppearance.isOledMode -> listOf(Color(0xFF15151C), Color(0xFF0A0A0E))
                            libAppearance.themePreset == com.xeno.mupa.core.model.MupaThemePreset.FROSTED ->
                                listOf(Color(0xFF21425E), Color(0xFF172C40), Color(0xFF111D2B))
                            libAppearance.themePreset == com.xeno.mupa.core.model.MupaThemePreset.LIQUID ->
                                listOf(Color(0xFF232B3A), Color(0xFF151A25), Color(0xFF0D1018))
                            else ->
                                listOf(Color(0xFFA63A27), Color(0xFF5E221D), Color(0xFF28161A))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Hero Tile Favorit tenang & harmonis dengan tema aktif + tombol Putar cepat
                            Box(
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(116.dp)
                                    .clip(MupaRadii.ArtworkLarge)
                                    .background(Brush.linearGradient(colors = favHeroGradient))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), MupaRadii.ArtworkLarge)
                                    .clickable { onOpenCategory(LibraryTileCategory.FAVORITES) }
                                    .padding(14.dp),
                            ) {
                                Column(
                                    modifier = Modifier.align(Alignment.TopStart),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = MupaPalette.LogoCream,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "Favorit",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MupaPalette.LogoCream,
                                        )
                                    }
                                    Text(
                                        text = "${uiState.favoriteTracks.size} lagu tersimpan",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MupaPalette.LogoCream.copy(alpha = 0.82f),
                                    )
                                }
                                if (uiState.favoriteTracks.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MupaPalette.LogoCream)
                                            .clickable { onPlayTrack(uiState.favoriteTracks, 0) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Putar Favorit",
                                            tint = MupaPalette.LogoCharcoal,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }

                            // Tile Pendamping: Baru Diputar / Baru Ditambahkan -> buka daftar playlistnya!
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(116.dp)
                                    .clip(MupaRadii.ArtworkLarge)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkLarge)
                                    .clickable {
                                        onOpenCategory(
                                            if (hasRecentPlayed) LibraryTileCategory.RECENTLY_PLAYED else LibraryTileCategory.RECENTLY_ADDED,
                                        )
                                    }
                                    .padding(14.dp),
                            ) {
                                Column(
                                    modifier = Modifier.align(Alignment.TopStart),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = if (hasRecentPlayed) "Baru Diputar" else "Terbaru",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${recentPool.size} lagu",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                                    MupaCollageCover(
                                        artworkUrls = recentCovers,
                                        size = 46.dp,
                                        shape = RoundedCornerShape(10.dp),
                                        emptyIcon = Icons.Rounded.History,
                                    )
                                }
                            }
                        }
                    }
                    // Kartu cepat Unduhan Offline pada tab Semua (selalu bisa diakses termasuk saat mode Lokal/Offline!)
                    if (uiState.offlineTracks.isNotEmpty() || uiState.activeDownloads.isNotEmpty()) {
                        item(key = "lib_all_downloads_banner") {
                            val mbStr = String.format(java.util.Locale.US, "%.1f MB", uiState.offlineTotalBytes / (1024.0 * 1024.0))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkMedium)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                MaterialTheme.colorScheme.surfaceContainer,
                                            ),
                                        ),
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), MupaRadii.ArtworkMedium)
                                    .clickable { onSelectFilterChip(LibraryFilterChip.DOWNLOADS) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DownloadDone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Unduhan Offline",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = buildString {
                                            append("${uiState.offlineTracks.size} lagu · $mbStr · Siap tanpa internet")
                                            if (uiState.activeDownloads.isNotEmpty()) {
                                                append(" · Mengunduh ${uiState.activeDownloads.size}")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (uiState.offlineTracks.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .clickable { onPlayTrack(uiState.offlineTracks, 0) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Putar unduhan offline",
                                            tint = MupaPalette.LogoCharcoal,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Bar Kontrol Koleksimu (Toggle Grid/List + Urutkan)
                item(key = "lib_collection_controls") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = when (activeFilter) {
                                    LibraryFilterChip.ALL -> "Koleksimu"
                                    LibraryFilterChip.DOWNLOADS -> "Unduhan Offline (${uiState.offlineTracks.size})"
                                    LibraryFilterChip.PLAYLISTS -> "Playlist (${uiState.userPlaylists.size + uiState.savedPublicPlaylists.size})"
                                    LibraryFilterChip.ARTISTS -> "Artis (${artistGroups.size})"
                                    LibraryFilterChip.ALBUMS -> "Album (${albumGroups.size + uiState.savedAlbums.size})"
                                    LibraryFilterChip.SONGS -> "Semua Lagu (${sortedTracks.size})"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "${uiState.sort.label}${if (uiState.favoritesOnlyInList) " · Favorit saja" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (activeFilter != LibraryFilterChip.SONGS && activeFilter != LibraryFilterChip.DOWNLOADS) {
                                IconButton(
                                    onClick = onToggleGridView,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                        contentDescription = if (isGridView) "Tampilan daftar" else "Tampilan grid",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            MupaFilterChip(
                                label = "Urutkan",
                                selected = uiState.favoritesOnlyInList,
                                leadingIcon = Icons.Rounded.Tune,
                                onClick = { showFilterSheet = true },
                            )
                        }
                    }
                }

                // 3B. Pusat Unduhan Offline Upgraded (Hero Summary + Progres Live + Retry Gagal + Cari Offline + Ukuran File)
                if (activeFilter == LibraryFilterChip.DOWNLOADS) {
                    val mbText = String.format(java.util.Locale.US, "%.1f MB", uiState.offlineTotalBytes / (1024.0 * 1024.0))
                    val totalDurMs = uiState.offlineTracks.sumOf { it.durationMs.coerceAtLeast(0L) }
                    val totalDurMins = (totalDurMs / 60_000L).toInt()
                    val filteredOffline = run {
                        val q = offlineSearchQuery.trim().lowercase()
                        val matched = uiState.offlineTracks.filter { tr ->
                            val matchesQ = q.isEmpty() ||
                                tr.title.lowercase().contains(q) ||
                                tr.artistName.lowercase().contains(q)
                            val matchesFav = !uiState.favoritesOnlyInList || tr.isFavorite
                            matchesQ && matchesFav
                        }
                        when (uiState.sort) {
                            LibrarySort.RECENT -> matched.sortedByDescending { it.dateAddedEpochMs }
                            LibrarySort.TITLE_ASC -> matched.sortedBy {
                                TrackDisplayRules.formatTrack(it, stripArtistName).title.lowercase()
                            }
                            LibrarySort.ARTIST -> matched.sortedWith(
                                compareBy<Track> { it.artistName.lowercase() }
                                    .thenBy { TrackDisplayRules.formatTrack(it, stripArtistName).title.lowercase() },
                            )
                            LibrarySort.MOST_PLAYED -> matched.sortedByDescending { it.playCount }
                        }
                    }

                    if (uiState.offlineTracks.isEmpty() && uiState.activeDownloads.isEmpty() && uiState.failedDownloads.isEmpty()) {
                        item(key = "lib_downloads_empty") {
                            MupaEmptyState(
                                icon = Icons.Rounded.DownloadForOffline,
                                title = "Belum ada lagu diunduh",
                                subtitle = "Unduh banyak lagu sekaligus dari Artis, Favorit, atau Playlist — atau ketuk menu ⋮ pada lagu streaming mana saja.",
                                actionLabel = "Unduh Massal (Artis / Playlist)",
                                onAction = { showMultiDownloadSheet = true },
                            )
                        }
                    } else {
                        // Hero Ringkasan Unduhan Offline
                        item(key = "lib_downloads_summary") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkLarge)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                                                MaterialTheme.colorScheme.surfaceContainer,
                                                MupaPalette.WarmAmber.copy(alpha = 0.12f),
                                            ),
                                        ),
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), MupaRadii.ArtworkLarge)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.FlightTakeoff,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "Siap Mode Pesawat · 0 Kuota",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Text(
                                            text = "${uiState.offlineTracks.size} lagu tersimpan offline",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = if (totalDurMins > 0) "$mbText terpakai · $totalDurMins menit audio" else "$mbText terpakai di perangkat",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (uiState.offlineTracks.isNotEmpty()) {
                                        IconButton(
                                            onClick = { showClearDownloadsDialog = true },
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Hapus semua unduhan",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                if (filteredOffline.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        MupaPrimaryButton(
                                            text = "Putar Semua",
                                            icon = Icons.Rounded.PlayArrow,
                                            onClick = { onPlayTrack(filteredOffline, 0) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        MupaSecondaryButton(
                                            text = "Acak",
                                            icon = Icons.Rounded.Shuffle,
                                            onClick = {
                                                if (onPlayShuffled != null) {
                                                    onPlayShuffled(filteredOffline, QueueSource.Local("Unduhan Offline"))
                                                } else {
                                                    onPlayTrack(filteredOffline.shuffled(), 0)
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }

                                MupaSecondaryButton(
                                    text = "Unduh Massal (Artis / Favorit / Playlist)",
                                    icon = Icons.Rounded.DownloadForOffline,
                                    onClick = { showMultiDownloadSheet = true },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        // Sedang Mengunduh (Live Progress per lagu + tombol Batal)
                        if (uiState.activeDownloads.isNotEmpty()) {
                            item(key = "lib_downloads_active_hdr") {
                                Text(
                                    text = "Sedang Mengunduh (${uiState.activeDownloads.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            items(
                                items = uiState.activeDownloads,
                                key = { "dl_act_${it.track.id}" },
                            ) { item ->
                                val pct = (item.progress * 100f).toInt().coerceIn(1, 99)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MupaRadii.ArtworkMedium)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), MupaRadii.ArtworkMedium)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    MupaArtworkBox(
                                        artworkUrl = item.track.artworkUrl,
                                        contentDescription = item.track.title,
                                        size = 44.dp,
                                        shape = MupaRadii.ArtworkSmall,
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = item.track.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = "$pct%",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { item.progress.coerceIn(0.03f, 0.99f) },
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(MupaRadii.Pill),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCancelDownload(item.track.id) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Batalkan unduhan",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Unduhan Gagal (Tombol Ulangi Semua 1-tap)
                        if (uiState.failedDownloads.isNotEmpty()) {
                            item(key = "lib_downloads_failed_banner") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MupaRadii.ArtworkMedium)
                                        .background(MupaPalette.ErrorContainer.copy(alpha = 0.65f))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${uiState.failedDownloads.size} unduhan gagal karena jaringan",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MupaPalette.OnErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        MupaTextButton(
                                            text = "Ulangi",
                                            accent = true,
                                            onClick = onRetryFailedDownloads,
                                        )
                                        MupaTextButton(
                                            text = "Tutup",
                                            onClick = onDismissFailedDownloads,
                                        )
                                    }
                                }
                            }
                        }

                        // Kotak Cari Instan di dalam Unduhan Offline (muncul saat >= 4 lagu)
                        if (uiState.offlineTracks.size >= 4) {
                            item(key = "lib_downloads_search") {
                                OutlinedTextField(
                                    value = offlineSearchQuery,
                                    onValueChange = { offlineSearchQuery = it },
                                    placeholder = { Text("Cari di unduhan offline...") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                    trailingIcon = if (offlineSearchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { offlineSearchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Bersihkan pencarian",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    } else null,
                                    singleLine = true,
                                    shape = MupaRadii.Pill,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        itemsIndexed(
                            items = filteredOffline,
                            key = { _, tr -> "off_${tr.id}" },
                        ) { idx, tr ->
                            val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                            val sizeBytes = uiState.offlineTrackSizes[tr.id] ?: 0L
                            val sizeLabel = if (sizeBytes > 0L) {
                                String.format(java.util.Locale.US, "%.1f MB · ", sizeBytes / (1024.0 * 1024.0))
                            } else {
                                ""
                            }
                            MupaTrackRow(
                                title = disp.title,
                                subtitle = "${sizeLabel}Offline · ${disp.subtitle}",
                                durationText = disp.durationText,
                                artworkUrl = tr.artworkUrl,
                                isPlaying = tr.id == currentPlayingTrackId,
                                onClick = { onPlayTrack(filteredOffline, idx) },
                                onMoreClick = { contextTrack = tr },
                            )
                        }
                    }
                }

                // 3C. Disematkan / Pinned Strip (maks 4 Album/Playlist favorit di puncak Pustaka ala Spotify)
                val pinnedPlaylists = uiState.userPlaylists.filter { it.isPinned }
                val pinnedCollections = uiState.savedCollections.filter { it.isPinned }
                if (activeFilter == LibraryFilterChip.ALL && (pinnedPlaylists.isNotEmpty() || pinnedCollections.isNotEmpty())) {
                    item(key = "lib_pinned_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "DISEMATKAN",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(pinnedPlaylists, key = { "pin_pl_${it.id}" }) { pl ->
                                    Row(
                                        modifier = Modifier
                                            .width(200.dp)
                                            .clip(MupaRadii.ArtworkMedium)
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), MupaRadii.ArtworkMedium)
                                            .clickable { openPlaylistId = pl.id }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (!pl.customCoverPath.isNullOrBlank()) {
                                            MupaArtworkBox(
                                                artworkUrl = pl.customCoverPath,
                                                contentDescription = pl.name,
                                                size = 44.dp,
                                                shape = RoundedCornerShape(8.dp),
                                            )
                                        } else {
                                            MupaCollageCover(
                                                artworkUrls = pl.tracks.map { it.artworkUrl },
                                                size = 44.dp,
                                                shape = RoundedCornerShape(8.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pl.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "Playlist · ${pl.tracks.size} lagu",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                items(pinnedCollections, key = { "pin_col_${it.id}" }) { col ->
                                    Row(
                                        modifier = Modifier
                                            .width(200.dp)
                                            .clip(MupaRadii.ArtworkMedium)
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), MupaRadii.ArtworkMedium)
                                            .clickable { openSavedCollection = col }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        MupaArtworkBox(
                                            artworkUrl = col.artworkUrl,
                                            contentDescription = col.title,
                                            size = 44.dp,
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = col.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${col.collectionType} · ${col.tracks.size} lagu",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Playlist (Kolase 2×2 otomatis atau Sampul Custom + Playlist Publik Tersimpan)
                if (activeFilter == LibraryFilterChip.ALL || activeFilter == LibraryFilterChip.PLAYLISTS) {
                    if (uiState.userPlaylists.isEmpty() && uiState.savedPublicPlaylists.isEmpty() && activeFilter == LibraryFilterChip.PLAYLISTS) {
                        item(key = "lib_playlists_empty") {
                            MupaEmptyState(
                                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                title = "Belum ada playlist",
                                subtitle = "Ketuk tombol + di kanan atas untuk membuat playlist pertamamu, atau simpan Playlist Publik dari Cari.",
                                actionLabel = "Buat Playlist",
                                onAction = { showNewPlaylistDialog = true },
                            )
                        }
                    } else {
                        if (sortedPlaylists.isNotEmpty()) {
                            items(
                                items = sortedPlaylists.sortedByDescending { it.isPinned },
                                key = { "lib_pl_${it.id}" },
                                contentType = { "lib_playlist" },
                            ) { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MupaRadii.ArtworkMedium)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                                        .clickable { openPlaylistId = pl.id }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (!pl.customCoverPath.isNullOrBlank()) {
                                        MupaArtworkBox(
                                            artworkUrl = pl.customCoverPath,
                                            contentDescription = pl.name,
                                            size = 54.dp,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                    } else {
                                        MupaCollageCover(
                                            artworkUrls = pl.tracks.map { it.artworkUrl },
                                            size = 54.dp,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${if (pl.isPinned) "Disematkan · " else ""}Playlist · ${pl.tracks.size} lagu",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { showAddTracksPickerForPlaylistId = pl.id },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Tambah lagu ke ${pl.name}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (uiState.savedPublicPlaylists.isNotEmpty()) {
                            items(
                                items = uiState.savedPublicPlaylists.sortedByDescending { it.isPinned },
                                key = { "lib_saved_pl_${it.id}" },
                                contentType = { "lib_saved_playlist" },
                            ) { col ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MupaRadii.ArtworkMedium)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                                        .clickable { openSavedCollection = col }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    MupaArtworkBox(
                                        artworkUrl = col.artworkUrl,
                                        contentDescription = col.title,
                                        size = 54.dp,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = col.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${if (col.isPinned) "Disematkan · " else ""}Playlist Tersimpan · ${col.subtitle}",
                                            style = MaterialTheme.typography.bodySmall,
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

                // 5. Artis di Koleksi
                if (activeFilter == LibraryFilterChip.ARTISTS) {
                    if (artistGroups.isEmpty()) {
                        item(key = "lib_artists_empty") {
                            MupaEmptyState(
                                icon = Icons.Rounded.Person,
                                title = "Belum ada artis",
                                subtitle = "Artis dari lagumu akan tampil di sini.",
                            )
                        }
                    } else if (isGridView) {
                        items(
                            items = artistGroups.chunked(3),
                            key = { row -> "art_grid_${row.first().first.id}" },
                        ) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEach { (artist, count, grpTracks) ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(MupaRadii.ArtworkMedium)
                                            .clickable {
                                                if (artist.sourceType == AudioSourceType.STREAMING && uiState.activeSource == AudioSourceType.STREAMING) {
                                                    onOpenArtist(artist)
                                                } else {
                                                    openOfflineArtist = artist to grpTracks
                                                }
                                            }
                                            .padding(vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        MupaArtworkBox(
                                            artworkUrl = artist.artworkUrl,
                                            contentDescription = artist.name,
                                            size = 82.dp,
                                            shape = CircleShape,
                                            iconSize = 26.dp,
                                        )
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                        Text(
                                            text = "$count lagu",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                    } else {
                        items(
                            items = artistGroups,
                            key = { "lib_art_${it.first.id}" },
                        ) { (artist, count, grpTracks) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkMedium)
                                    .clickable {
                                        if (artist.sourceType == AudioSourceType.STREAMING && uiState.activeSource == AudioSourceType.STREAMING) {
                                            onOpenArtist(artist)
                                        } else {
                                            openOfflineArtist = artist to grpTracks
                                        }
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    size = 52.dp,
                                    shape = CircleShape,
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Artis · $count lagu",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Album di Koleksi (termasuk Album & EP yang Disimpan dari Pencarian!)
                if (activeFilter == LibraryFilterChip.ALL && uiState.savedAlbums.isNotEmpty()) {
                    items(
                        items = uiState.savedAlbums.sortedByDescending { it.isPinned },
                        key = { "lib_all_saved_alb_${it.id}" },
                    ) { col ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkMedium)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                                .clickable { openSavedCollection = col }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MupaArtworkBox(
                                artworkUrl = col.artworkUrl,
                                contentDescription = col.title,
                                size = 54.dp,
                                shape = RoundedCornerShape(10.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = col.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${if (col.isPinned) "Disematkan · " else ""}${col.collectionType} Tersimpan · ${col.subtitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (activeFilter == LibraryFilterChip.ALBUMS) {
                    if (uiState.savedAlbums.isNotEmpty()) {
                        items(
                            items = uiState.savedAlbums.sortedByDescending { it.isPinned },
                            key = { "lib_saved_alb_${it.id}" },
                        ) { col ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkMedium)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                                    .clickable { openSavedCollection = col }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = col.artworkUrl,
                                    contentDescription = col.title,
                                    size = 54.dp,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = col.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${col.collectionType} Tersimpan · ${col.subtitle} · ${col.tracks.size} lagu",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    if (albumGroups.isEmpty() && uiState.savedAlbums.isEmpty()) {
                        item(key = "lib_albums_empty") {
                            MupaEmptyState(
                                icon = Icons.Rounded.Album,
                                title = "Belum ada album",
                                subtitle = "Album dari koleksi lagumu akan tampil di sini.",
                            )
                        }
                    } else if (isGridView) {
                        items(
                            items = albumGroups.chunked(2),
                            key = { row -> "alb_grid_${row.first().first}_${row.first().second}" },
                        ) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                row.forEach { (albumTitle, artistName, grpTracks) ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(MupaRadii.ArtworkMedium)
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                                            .clickable { onPlayTrack(grpTracks, 0) }
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        MupaArtworkBox(
                                            artworkUrl = grpTracks.firstNotNullOfOrNull { it.artworkUrl },
                                            contentDescription = albumTitle,
                                            size = 128.dp,
                                            shape = MupaRadii.ArtworkSmall,
                                            modifier = Modifier.align(Alignment.CenterHorizontally),
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = albumTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "$artistName · ${grpTracks.size} lagu",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    } else {
                        items(
                            items = albumGroups,
                            key = { "lib_alb_${it.first}_${it.second}" },
                        ) { (albumTitle, artistName, grpTracks) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkMedium)
                                    .clickable { onPlayTrack(grpTracks, 0) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = grpTracks.firstNotNullOfOrNull { it.artworkUrl },
                                    contentDescription = albumTitle,
                                    size = 54.dp,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = albumTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$artistName · ${grpTracks.size} lagu",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // 7. Daftar Lagu Langsung (Semua atau tab Lagu) dengan Context Sheet seragam
                if (activeFilter == LibraryFilterChip.ALL || activeFilter == LibraryFilterChip.SONGS) {
                    if (activeFilter == LibraryFilterChip.ALL && sortedTracks.isNotEmpty()) {
                        item(key = "lib_songs_subhead") {
                            MupaSectionHeader(
                                title = "Lagu di Pustaka",
                                subtitle = "${sortedTracks.size} lagu siap diputar",
                                actionText = if (sortedTracks.size > 10) "Lihat semua" else null,
                                onActionClick = if (sortedTracks.size > 10) {
                                    { onOpenCategory(LibraryTileCategory.SONGS) }
                                } else {
                                    null
                                },
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    val displayTracks = if (activeFilter == LibraryFilterChip.ALL) sortedTracks.take(12) else sortedTracks
                    if (displayTracks.isEmpty()) {
                        item(key = "lib_songs_empty") {
                            MupaEmptyState(
                                icon = Icons.Rounded.MusicNote,
                                title = "Belum ada lagu",
                                subtitle = "Lagu yang kamu favoritkan atau impor akan muncul di sini.",
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = displayTracks,
                            key = { _, track -> "lib_trk_${track.id}" },
                            contentType = { _, _ -> "lib_track" },
                        ) { index, track ->
                            val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                            MupaTrackRow(
                                title = display.title,
                                subtitle = display.subtitle,
                                durationText = display.durationText,
                                artworkUrl = track.artworkUrl,
                                isPlaying = track.id == currentPlayingTrackId,
                                onClick = { onPlayTrack(sortedTracks, index) },
                                onMoreClick = { contextTrack = track },
                            )
                        }
                    }
                }

                // Baris aksi lokal di bawah (khusus mode Ponsel)
                if (uiState.activeSource == AudioSourceType.LOCAL) {
                    item(key = "lib_local_actions") {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MupaSecondaryButton(
                                    text = "Import Lagu",
                                    icon = Icons.Rounded.FileUpload,
                                    onClick = onImportLocalFiles,
                                    modifier = Modifier.weight(1f),
                                )
                                MupaSecondaryButton(
                                    text = "Import Folder",
                                    icon = Icons.Rounded.CreateNewFolder,
                                    onClick = onImportLocalFolder,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (uiState.connectedFolders.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "FOLDER TERHUBUNG (${uiState.connectedFolders.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    uiState.connectedFolders.forEach { folder ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MupaRadii.Tile)
                                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Tile)
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CreateNewFolder,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = folder.displayName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${folder.trackCount} lagu · hapus untuk auto-reset",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveFolder(folder.treeUriString) },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Hapus folder ${folder.displayName}",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MupaSecondaryButton(
                                        text = "Pindai Ulang",
                                        icon = Icons.Rounded.Refresh,
                                        onClick = onRescanFolders,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MupaSecondaryButton(
                                        text = "Reset Lokal",
                                        icon = Icons.Rounded.DeleteOutline,
                                        onClick = onResetLocalLibrary,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            } else if (uiState.tracks.isNotEmpty()) {
                                MupaSecondaryButton(
                                    text = "Reset Pustaka Lokal",
                                    icon = Icons.Rounded.DeleteOutline,
                                    onClick = onResetLocalLibrary,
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

/**
 * Tile Pustaka kategori kompak bergaya Mupa Calm (perbaikan N6):
 * - Tinggi kompak 92dp, angka krem tabular.
 * - Saat count == 0: tampilkan ikon kategori tenang, BUKAN kolase sampul lagu palsu.
 */
@Composable
private fun LibraryOverviewTile(
    title: String,
    count: Int,
    emptyIcon: ImageVector,
    artworkBack: String?,
    artworkFront: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    circularFront: Boolean = false,
    showHeartBadge: Boolean = false,
) {
    val hasItems = count > 0
    Box(
        modifier = modifier
            .height(92.dp)
            .clip(MupaRadii.Tile)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Tile)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, top = 12.dp, end = 12.dp, bottom = 10.dp),
    ) {
        Column(
            modifier = Modifier.align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        if (!hasItems) {
            // State kosong jujur (N6): hanya ikon halus, nol kolase sampul
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = emptyIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f),
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            // Tumpukan dua cover miring di sudut kanan bawah (hanya saat count > 0)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 4.dp, y = 6.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                if (artworkBack != null) {
                    MupaArtworkBox(
                        artworkUrl = artworkBack,
                        contentDescription = null,
                        size = 44.dp,
                        shape = RoundedCornerShape(9.dp),
                        iconSize = 16.dp,
                        modifier = Modifier
                            .offset(x = (-20).dp, y = 2.dp)
                            .graphicsLayer { rotationZ = -9f },
                    )
                }
                if (showHeartBadge) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer { rotationZ = 6f }
                            .clip(RoundedCornerShape(10.dp))
                            .background(MupaPalette.CoralContainer)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    MupaArtworkBox(
                        artworkUrl = artworkFront,
                        contentDescription = null,
                        size = 44.dp,
                        shape = if (circularFront) CircleShape else RoundedCornerShape(9.dp),
                        iconSize = 16.dp,
                        modifier = Modifier.graphicsLayer { rotationZ = 6f },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryCategoryDetailList(
    category: LibraryTileCategory,
    uiState: LibraryUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpenFilter: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)? = null,
    onTrackMore: (Track) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tracks = uiState.tracksForOpenCategory()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "detail_topbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali ke Pustaka",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Column {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${tracks.size} lagu · ${uiState.sort.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // SATU tombol Urutkan/Filter yang membuka MupaFilterSheet (bukan 3 baris chip)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (tracks.isNotEmpty()) {
                        IconButton(
                            onClick = { onPlayTrack(tracks, 0) },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Putar ${category.label}",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = {
                                val source = if (uiState.activeSource == AudioSourceType.LOCAL) {
                                    QueueSource.Local(category.label)
                                } else {
                                    QueueSource.PlaylistOrAlbum(category.name.lowercase(), category.label)
                                }
                                if (onPlayShuffled != null) {
                                    onPlayShuffled(tracks, source)
                                } else {
                                    onPlayTrack(tracks, 0)
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("library_shuffle_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Acak ${category.label}",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    MupaSecondaryButton(
                        text = "Urutkan",
                        icon = Icons.Rounded.Tune,
                        onClick = onOpenFilter,
                    )
                }
            }
        }

        if (category == LibraryTileCategory.PLAYLISTS) {
            if (uiState.playlists.isEmpty()) {
                item(key = "pl_empty") {
                    MupaEmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "Belum ada playlist",
                        subtitle = "Gunakan tombol Playlist Baru di halaman Pustaka untuk membuat playlist pertamamu.",
                    )
                }
            } else {
                items(uiState.playlists, key = { it.id }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.ArtworkMedium)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                            .clickable { if (tracks.isNotEmpty()) onPlayTrack(tracks, 0) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = pl.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (uiState.activeSource == AudioSourceType.LOCAL) "Lokal" else "Streaming",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else if (tracks.isEmpty()) {
            item(key = "detail_empty") {
                MupaEmptyState(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Belum ada lagu di ${category.label}",
                    subtitle = "Lagu yang sesuai akan tampil otomatis di sini.",
                )
            }
        } else {
            itemsIndexed(
                items = tracks,
                key = { _, track -> "det_${track.id}" },
            ) { index, track ->
                val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                MupaTrackRow(
                    title = display.title,
                    subtitle = display.subtitle,
                    durationText = display.durationText,
                    artworkUrl = track.artworkUrl,
                    isPlaying = track.id == currentPlayingTrackId,
                    onClick = { onPlayTrack(tracks, index) },
                    onMoreClick = { onTrackMore(track) },
                )
            }
        }
    }
}

@Composable
private fun LibraryPlaylistDetailView(
    playlist: MupaUserPlaylist,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onAddSongs: () -> Unit,
    onDownloadAll: () -> Unit,
    onTogglePin: () -> Unit = {},
    onRenamePlaylist: (String) -> Unit = {},
    onPickCustomCover: () -> Unit = {},
    onMoveTrack: (Int, Int) -> Unit = { _, _ -> },
    onDeletePlaylist: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)?,
    onTrackMore: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember(playlist.name) { mutableStateOf(playlist.name) }
    var isReorderMode by remember { mutableStateOf(false) }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Ubah Nama Playlist") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    placeholder = { Text("Nama playlist baru") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                MupaTextButton(
                    text = "Simpan",
                    accent = true,
                    onClick = {
                        onRenamePlaylist(renameText)
                        showRenameDialog = false
                    },
                )
            },
            dismissButton = {
                MupaTextButton(text = "Batal", onClick = { showRenameDialog = false })
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "pl_detail_top") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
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
                        text = "Playlist",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePin, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = if (playlist.isPinned) "Lepas pin" else "Sematkan",
                            tint = if (playlist.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showRenameDialog = true }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Ubah nama playlist",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onPickCustomCover, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = "Ganti sampul playlist",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDeletePlaylist, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus playlist",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item(key = "pl_detail_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.ArtworkLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkLarge)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(modifier = Modifier.clickable(onClick = onPickCustomCover)) {
                        if (!playlist.customCoverPath.isNullOrBlank()) {
                            MupaArtworkBox(
                                artworkUrl = playlist.customCoverPath,
                                contentDescription = playlist.name,
                                size = 86.dp,
                                shape = MupaRadii.ArtworkMedium,
                            )
                        } else {
                            MupaCollageCover(
                                artworkUrls = playlist.tracks.map { it.artworkUrl },
                                size = 86.dp,
                                shape = MupaRadii.ArtworkMedium,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${playlist.tracks.size} lagu · ${if (playlist.sourceType == AudioSourceType.LOCAL) "Ponsel" else "Awan"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (playlist.tracks.isNotEmpty()) {
                        MupaPrimaryButton(
                            text = "Putar",
                            icon = Icons.Rounded.PlayArrow,
                            onClick = { onPlayTrack(playlist.tracks, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = "Acak",
                            icon = Icons.Rounded.Shuffle,
                            onClick = {
                                val src = QueueSource.PlaylistOrAlbum(playlist.id, playlist.name)
                                if (onPlayShuffled != null) {
                                    onPlayShuffled(playlist.tracks, src)
                                } else {
                                    onPlayTrack(playlist.tracks.shuffled(), 0)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        MupaPrimaryButton(
                            text = "Tambah Lagu",
                            icon = Icons.Rounded.Add,
                            onClick = onAddSongs,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (playlist.tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MupaSecondaryButton(
                            text = "Tambah Lagu",
                            icon = Icons.Rounded.Add,
                            onClick = onAddSongs,
                            modifier = Modifier.weight(1f),
                        )
                        if (playlist.sourceType == AudioSourceType.STREAMING) {
                            MupaSecondaryButton(
                                text = "Unduh Semua",
                                icon = Icons.Rounded.DownloadForOffline,
                                onClick = onDownloadAll,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        if (playlist.tracks.isEmpty()) {
            item(key = "pl_detail_empty") {
                MupaEmptyState(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = "Playlist masih kosong",
                    subtitle = "Ketuk Tambah Lagu di atas, atau ketuk menu ⋮ pada lagu mana saja di Cari/Pustaka lalu pilih Tambahkan ke Playlist.",
                    actionLabel = "Tambah Lagu",
                    onAction = onAddSongs,
                )
            }
        } else {
            if (playlist.tracks.size >= 2) {
                item(key = "pl_reorder_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isReorderMode) "Geser urutan lagu dengan panah" else "${playlist.tracks.size} lagu",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MupaFilterChip(
                            label = if (isReorderMode) "Selesai Urut" else "Atur Urutan",
                            selected = isReorderMode,
                            onClick = { isReorderMode = !isReorderMode },
                        )
                    }
                }
            }
            itemsIndexed(
                items = playlist.tracks,
                key = { idx, tr -> "pl_trk_${idx}_${tr.id}" },
            ) { idx, tr ->
                val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MupaTrackRow(
                        title = disp.title,
                        subtitle = disp.subtitle,
                        durationText = disp.durationText,
                        artworkUrl = tr.artworkUrl,
                        isPlaying = tr.id == currentPlayingTrackId,
                        onClick = { onPlayTrack(playlist.tracks, idx) },
                        onMoreClick = if (isReorderMode) null else ({ onTrackMore(tr) }),
                        modifier = Modifier.weight(1f),
                    )
                    if (isReorderMode) {
                        IconButton(
                            onClick = { if (idx > 0) onMoveTrack(idx, idx - 1) },
                            enabled = idx > 0,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Naikkan",
                                tint = if (idx > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { if (idx < playlist.tracks.lastIndex) onMoveTrack(idx, idx + 1) },
                            enabled = idx < playlist.tracks.lastIndex,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = "Turunkan",
                                tint = if (idx < playlist.tracks.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryAddSongsToPlaylistSheet(
    playlist: MupaUserPlaylist,
    availableTracks: List<Track>,
    searchQuery: String,
    searchResults: List<Track>,
    isSearching: Boolean,
    isStreamingMode: Boolean,
    stripArtistName: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onToggleTrack: (Track, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inPlaylistIds = remember(playlist.tracks) { playlist.tracks.mapTo(HashSet()) { it.id } }
    val hasQuery = searchQuery.isNotBlank()
    val displayedTracks = if (hasQuery) searchResults else availableTracks

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tambah ke ${playlist.name}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isStreamingMode) {
                            "Cari lagu apa pun secara langsung atau pilih dari pustakamu"
                        } else {
                            "Cari lagu lokal berdasarkan judul, artis, atau album"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MupaTextButton(text = "Selesai", accent = true, onClick = onDismiss)
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        if (isStreamingMode) "Cari lagu, artis, phonk, anime..." else "Cari lagu lokal...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (hasQuery) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hapus pencarian",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MupaRadii.Pill,
                modifier = Modifier.fillMaxWidth(),
            )

            if (isSearching) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.Pill),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (hasQuery) "HASIL PENCARIAN (${displayedTracks.size})" else "SARAN DARI PUSTAKA (${displayedTracks.size})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${playlist.tracks.size} lagu di playlist",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (displayedTracks.isEmpty() && !isSearching) {
                Text(
                    text = if (hasQuery) {
                        "Lagu \"$searchQuery\" tidak ditemukan. Coba kata kunci judul atau artis lain."
                    } else {
                        "Ketik judul lagu atau artis di kolom cari di atas untuk langsung menambahkannya ke playlist."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        items = displayedTracks,
                        key = { "pick_${it.id}" },
                    ) { tr ->
                        val inside = tr.id in inPlaylistIds
                        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .clickable { onToggleTrack(tr, inside) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MupaArtworkBox(
                                artworkUrl = tr.artworkUrl,
                                contentDescription = disp.title,
                                size = 44.dp,
                                shape = MupaRadii.ArtworkSmall,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = disp.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = disp.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = if (inside) Icons.Rounded.Check else Icons.Rounded.Add,
                                contentDescription = if (inside) "Sudah ditambahkan" else "Tambahkan",
                                tint = if (inside) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}


/**
 * Sheet "Artis di Perangkatmu" — menampilkan HANYA lagu milik artis tersebut yang benar-benar ada di perangkat
 * (lagu lokal impor + unduhan offline), BUKAN katalog resmi online.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryOfflineArtistSheet(
    artist: Artist,
    tracks: List<Track>,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                    artworkUrl = artist.artworkUrl,
                    contentDescription = artist.name,
                    size = 64.dp,
                    shape = CircleShape,
                    iconSize = 24.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "DI PERANGKATMU · ${tracks.size} LAGU",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Hanya lagu impor & unduhan offline yang tersimpan di HP ini",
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
                        text = "Putar Semua",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = { onPlayTrack(tracks, 0) },
                        modifier = Modifier.weight(1f),
                    )
                    MupaSecondaryButton(
                        text = "Acak",
                        icon = Icons.Rounded.Shuffle,
                        onClick = { onPlayShuffled(tracks) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(
                    items = tracks,
                    key = { _, tr -> "lib_off_art_trk_${tr.id}" },
                ) { idx, tr ->
                    val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                    val tag = if (tr.sourceType == AudioSourceType.LOCAL) "Lokal" else "Offline"
                    MupaTrackRow(
                        title = disp.title,
                        subtitle = "$tag · ${disp.subtitle}",
                        durationText = disp.durationText,
                        artworkUrl = tr.artworkUrl,
                        isPlaying = tr.id == currentPlayingTrackId,
                        onClick = { onPlayTrack(tracks, idx) },
                        onMoreClick = { onTrackMore(tr) },
                    )
                }
            }
        }
    }
}

/**
 * Sheet Multi-Download Massal Mupa V2.1:
 * Unduh banyak lagu sekaligus dari:
 * 1) Artis (Artis Favorit + Cari Artis bebas -> pilih lagu dengan checkbox / Pilih Semua)
 * 2) Favorit Streamingmu (centang / Unduh Semua Favorit)
 * 3) Playlist Streamingmu (1-tap Unduh satu playlist penuh!)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryMultiDownloadSheet(
    uiState: LibraryUiState,
    stripArtistName: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectArtist: (Artist) -> Unit,
    onClearArtist: () -> Unit,
    onDownloadSelected: (List<Track>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableStateOf(0) } // 0 = Artis, 1 = Favorit, 2 = Playlist
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(uiState.batchSelectedArtist?.id, uiState.batchArtistTracks, uiState.onDeviceTrackKeys) {
        // Otomatis centang 10 lagu terpopuler yang BELUM ada di perangkat (lewati yang sudah diimpor / diunduh!)
        if (uiState.batchSelectedArtist != null && uiState.batchArtistTracks.isNotEmpty()) {
            selectedTrackIds = uiState.batchArtistTracks
                .filter { !uiState.isTrackAlreadyOnDevice(it) && !uiState.downloadProgress.containsKey(it.id) }
                .take(10)
                .mapTo(LinkedHashSet()) { it.id }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Unduh Massal Offline",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Pilih dari Artis, Favorit, atau Playlist (paralel 4-segmen)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Tutup",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Artis", "Favorit (${uiState.streamingFavorites.size})", "Playlist (${uiState.streamingPlaylists.size})")
                    .forEachIndexed { idx, label ->
                        MupaFilterChip(
                            label = label,
                            selected = activeTab == idx,
                            onClick = {
                                activeTab = idx
                                selectedTrackIds = emptySet()
                            },
                        )
                    }
            }

            when (activeTab) {
                0 -> {
                    val chosenArtist = uiState.batchSelectedArtist
                    if (chosenArtist == null) {
                        OutlinedTextField(
                            value = uiState.batchArtistQuery,
                            onValueChange = onQueryChange,
                            placeholder = { Text("Cari artis (mis. yung kai, Hindia, Billie Eilish)...") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingIcon = if (uiState.batchArtistQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { onQueryChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Bersihkan")
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = MupaRadii.Pill,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Text(
                            text = if (uiState.batchArtistQuery.isBlank()) "Artis Favoritmu" else "Hasil Pencarian Artis",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (uiState.isBatchLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.5.dp)
                            }
                        } else if (uiState.batchArtists.isEmpty()) {
                            Text(
                                text = "Ketik nama artis di atas untuk mencari dan mengunduh banyak lagunya sekaligus.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 330.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(
                                    items = uiState.batchArtists,
                                    key = { "batch_art_${it.id}_${it.name}" },
                                ) { artist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MupaRadii.ArtworkMedium)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                                            .clickable { onSelectArtist(artist) }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        MupaArtworkBox(
                                            artworkUrl = artist.artworkUrl,
                                            contentDescription = artist.name,
                                            size = 44.dp,
                                            shape = CircleShape,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = artist.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "Ketuk untuk pilih lagu yang ingin diunduh",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.DownloadForOffline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Tampilan pilih lagu dari Artis yang dipilih
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onClearArtist),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Ganti artis",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                MupaArtworkBox(
                                    artworkUrl = chosenArtist.artworkUrl,
                                    contentDescription = chosenArtist.name,
                                    size = 36.dp,
                                    shape = CircleShape,
                                )
                                Text(
                                    text = chosenArtist.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val downloadable = uiState.batchArtistTracks.filter { !uiState.isTrackAlreadyOnDevice(it) }
                            if (downloadable.isNotEmpty()) {
                                val allSelected = downloadable.all { it.id in selectedTrackIds }
                                MupaTextButton(
                                    text = if (allSelected) "Batal Semua" else "Pilih Semua",
                                    accent = true,
                                    onClick = {
                                        selectedTrackIds = if (allSelected) {
                                            emptySet()
                                        } else {
                                            downloadable.mapTo(LinkedHashSet()) { it.id }
                                        }
                                    },
                                )
                            }
                        }

                        if (uiState.isBatchLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.5.dp)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                items(
                                    items = uiState.batchArtistTracks,
                                    key = { "ba_trk_${it.id}" },
                                ) { tr ->
                                    val already = uiState.isTrackAlreadyOnDevice(tr)
                                    val checked = already || tr.id in selectedTrackIds
                                    val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MupaRadii.ArtworkSmall)
                                            .clickable(enabled = !already) {
                                                selectedTrackIds = if (tr.id in selectedTrackIds) {
                                                    selectedTrackIds - tr.id
                                                } else {
                                                    selectedTrackIds + tr.id
                                                }
                                            }
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            enabled = !already,
                                            onCheckedChange = { isChecked ->
                                                selectedTrackIds = if (isChecked) {
                                                    selectedTrackIds + tr.id
                                                } else {
                                                    selectedTrackIds - tr.id
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = MaterialTheme.colorScheme.primary,
                                                checkmarkColor = MupaPalette.LogoCharcoal,
                                            ),
                                        )
                                        MupaArtworkBox(
                                            artworkUrl = tr.artworkUrl,
                                            contentDescription = disp.title,
                                            size = 40.dp,
                                            shape = MupaRadii.ArtworkSmall,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = disp.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = if (already) "Sudah ada di perangkat ✓" else disp.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (already) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            val pickedTracks = uiState.batchArtistTracks.filter {
                                it.id in selectedTrackIds && !uiState.isTrackAlreadyOnDevice(it)
                            }
                            MupaPrimaryButton(
                                text = if (pickedTracks.isEmpty()) "Pilih Lagu Dulu" else "Unduh ${pickedTracks.size} Lagu Sekarang",
                                icon = Icons.Rounded.DownloadForOffline,
                                enabled = pickedTracks.isNotEmpty(),
                                onClick = { onDownloadSelected(pickedTracks) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                1 -> {
                    val notDownloadedFavs = uiState.streamingFavorites.filter { !uiState.isTrackAlreadyOnDevice(it) }
                    if (uiState.streamingFavorites.isEmpty()) {
                        Text(
                            text = "Belum ada lagu streaming di Favoritmu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    } else if (notDownloadedFavs.isEmpty()) {
                        Text(
                            text = "Semua ${uiState.streamingFavorites.size} lagu favoritmu sudah tersimpan offline!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 20.dp),
                        )
                    } else {
                        val effectiveSelected = selectedTrackIds.ifEmpty { notDownloadedFavs.mapTo(LinkedHashSet()) { it.id } }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(notDownloadedFavs, key = { "bfav_${it.id}" }) { tr ->
                                val checked = tr.id in effectiveSelected
                                val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MupaRadii.ArtworkSmall)
                                        .clickable {
                                            selectedTrackIds = if (checked) effectiveSelected - tr.id else effectiveSelected + tr.id
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedTrackIds = if (isChecked) effectiveSelected + tr.id else effectiveSelected - tr.id
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MaterialTheme.colorScheme.primary,
                                            checkmarkColor = MupaPalette.LogoCharcoal,
                                        ),
                                    )
                                    MupaArtworkBox(
                                        artworkUrl = tr.artworkUrl,
                                        contentDescription = disp.title,
                                        size = 40.dp,
                                        shape = MupaRadii.ArtworkSmall,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = disp.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = disp.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        val pickedFavs = notDownloadedFavs.filter { it.id in effectiveSelected }
                        MupaPrimaryButton(
                            text = "Unduh ${pickedFavs.size} Lagu Favorit",
                            icon = Icons.Rounded.DownloadForOffline,
                            enabled = pickedFavs.isNotEmpty(),
                            onClick = { onDownloadSelected(pickedFavs) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                else -> {
                    if (uiState.streamingPlaylists.isEmpty()) {
                        Text(
                            text = "Belum ada playlist streaming. Buat playlist di Pustaka terlebih dahulu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(uiState.streamingPlaylists, key = { "bpl_${it.id}" }) { pl ->
                                val pendingTracks = pl.tracks.filter { !uiState.isTrackAlreadyOnDevice(it) }
                                val pendingCount = pendingTracks.size
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MupaRadii.ArtworkMedium)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                                        .clickable(enabled = pendingCount > 0) {
                                            onDownloadSelected(pendingTracks)
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    MupaCollageCover(
                                        artworkUrls = pl.tracks.map { it.artworkUrl },
                                        size = 48.dp,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (pendingCount > 0) {
                                                "$pendingCount dari ${pl.tracks.size} lagu belum ada di perangkat"
                                            } else {
                                                "Semua ${pl.tracks.size} lagu sudah ada di perangkat ✓"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (pendingCount > 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (pendingCount > 0) {
                                        MupaTextButton(
                                            text = "Unduh ($pendingCount)",
                                            accent = true,
                                            onClick = { onDownloadSelected(pendingTracks) },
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
