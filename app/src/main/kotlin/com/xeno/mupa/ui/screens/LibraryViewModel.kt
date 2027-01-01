package com.xeno.mupa.ui.screens

import com.xeno.mupa.data.playlists.SmartRule
import com.xeno.mupa.data.playlists.SmartPlaylistRepository
import com.xeno.mupa.data.playlists.SmartPlaylist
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
import com.xeno.mupa.streaming.api.runSuspendCatching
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
    FOLDERS("Folder"),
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
    val offlineLyricsTrackIds: Set<String> = emptySet(),
    val lyricsBackfillProgress: Pair<Int, Int>? = null,
    val localTracksByFolder: Map<String, List<Track>> = emptyMap(),
    val batchArtistQuery: String = "",
    val batchArtists: List<Artist> = emptyList(),
    val batchSelectedArtist: Artist? = null,
    val batchArtistTracks: List<Track> = emptyList(),
    val isBatchLoading: Boolean = false,
    val streamingFavorites: List<Track> = emptyList(),
    /** ID di daftar Favorit; null sebelum daftarnya terbaca. */
    val favoriteIds: Set<String>? = null,
    val streamingPlaylists: List<MupaUserPlaylist> = emptyList(),
    val playlists: List<UserPlaylistEntity> = emptyList(),
    val userPlaylists: List<MupaUserPlaylist> = emptyList(),
    val smartPlaylists: List<MupaUserPlaylist> = emptyList(),
    val customSmartPlaylists: List<SmartPlaylist> = emptyList(),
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
        get() = tracks.filter(::isInFavorites)

    /** Hati bisa menyala di lagu yang sama dengan ID lain; yang masuk daftar hanya satu. */
    private fun isInFavorites(track: Track): Boolean = favoriteIds?.contains(track.id) ?: track.isFavorite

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
    private val smartPlaylistRepository: SmartPlaylistRepository,
    private val offlineDownloadRepository: OfflineDownloadRepository,
    private val publicPlaylistLinkImporter: com.xeno.mupa.data.playlist.PublicPlaylistLinkImporter,
) : ViewModel() {

    private val libraryPrefs by lazy {
        appContext.getSharedPreferences("mupa_library_prefs", android.content.Context.MODE_PRIVATE)
    }

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var cachedStreamingTracks: List<Track> = emptyList()
    private var cachedStreamingMergedTracks: List<Track> = emptyList()
    private var cachedLocalMergedTracks: List<Track> = emptyList()
    private var cachedStreamingPlaylists: List<MupaUserPlaylist> = emptyList()
    private var cachedLocalPlaylists: List<MupaUserPlaylist> = emptyList()
    private val importedLegacySources = java.util.Collections.synchronizedSet(HashSet<AudioSourceType>())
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
                offlineDownloadRepository.offlineLyricsTrackIds,
                offlineDownloadRepository.lyricsBackfillProgress,
                localLibraryRepository.localTracksByFolderFlow,
            ) { lyrIds, backfill, folderMap ->
                Triple(lyrIds, backfill, folderMap)
            }.collect { (lyrIds, backfill, folderMap) ->
                _uiState.update {
                    it.copy(
                        offlineLyricsTrackIds = lyrIds,
                        lyricsBackfillProgress = backfill,
                        localTracksByFolder = folderMap,
                    )
                }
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
                val localPls = allPlaylists.filter { it.sourceType == AudioSourceType.LOCAL }
                val streamingPls = allPlaylists.filter { it.sourceType == AudioSourceType.STREAMING }
                Triple(src, localPls, streamingPls)
            }.collect { (src, localPls, streamingPls) ->
                cachedLocalPlaylists = localPls
                cachedStreamingPlaylists = streamingPls
                val filtered = if (src == AudioSourceType.LOCAL) localPls else streamingPls
                _uiState.update { it.copy(userPlaylists = filtered, streamingPlaylists = streamingPls) }
            }
        }
        viewModelScope.launch {
            combine(smartPlaylistRepository.playlists, smartPlaylistRepository.custom, ::Pair).collect { (playlists, custom) ->
                _uiState.update { it.copy(smartPlaylists = playlists, customSmartPlaylists = custom) }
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
                    it.copy(
                        streamingFavorites = allFavs.filter { t -> t.sourceType == AudioSourceType.STREAMING },
                        favoriteIds = allFavs.mapTo(HashSet(allFavs.size)) { t -> t.id },
                    )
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
                // Bangun kedua snapshot (Lokal & Streaming) di Dispatchers.Default agar pindah Awan <-> Lokal 0 ms!
                val prepared = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val favIdSet = allFavs.mapTo(HashSet()) { it.id }
                    val localFavs = allFavs.filter { it.sourceType == AudioSourceType.LOCAL }
                    val streamingFavs = allFavs.filter { it.sourceType == AudioSourceType.STREAMING }
                    val mergedLocalMap = LinkedHashMap<String, Track>(localTracks.size + localFavs.size)
                    localTracks.forEach { t ->
                        mergedLocalMap[t.id] = t.copy(
                            isFavorite = t.isFavorite || t.id in favIdSet || favoritesRepository.isTrackFavorited(t),
                        )
                    }
                    localFavs.forEach { fav ->
                        mergedLocalMap.putIfAbsent(fav.id, fav.copy(isFavorite = true))
                    }
                    val mergedLocalList = mergedLocalMap.values.toList()
                    val mergedStreamingList = if (lastLoadedStreaming) {
                        buildStreamingTracksWithFavorites(cachedStreamingTracks, streamingFavs, favIdSet)
                    } else {
                        null
                    }
                    Triple(mergedLocalList, mergedStreamingList, streamingFavs to favIdSet)
                }
                val (localMerged, streamingMerged, streamingMeta) = prepared
                cachedLocalMergedTracks = localMerged
                if (streamingMerged != null) {
                    cachedStreamingMergedTracks = streamingMerged
                }
                if (source == AudioSourceType.LOCAL) {
                    _uiState.update {
                        it.copy(
                            activeSource = AudioSourceType.LOCAL,
                            connectedFolders = folders,
                            importProgress = progress,
                            tracks = localMerged,
                            userPlaylists = cachedLocalPlaylists,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                } else if (streamingMerged != null) {
                    _uiState.update {
                        it.copy(
                            activeSource = AudioSourceType.STREAMING,
                            connectedFolders = folders,
                            importProgress = progress,
                            tracks = streamingMerged,
                            userPlaylists = cachedStreamingPlaylists,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            activeSource = AudioSourceType.STREAMING,
                            connectedFolders = folders,
                            importProgress = progress,
                        )
                    }
                    loadStreamingLibrary(streamingMeta.first, streamingMeta.second)
                }
                observePlaylistsFor(source)
            }
        }
    }

    private fun buildStreamingTracksWithFavorites(
        baseTracks: List<Track>,
        streamingFavs: List<Track>,
        favIdSet: Set<String>,
    ): List<Track> {
        val merged = LinkedHashMap<String, Track>(baseTracks.size + streamingFavs.size)
        // Pastikan setiap lagu streaming favorit SELALU muncul di Pustaka & Favorit
        streamingFavs.forEach { fav ->
            merged[fav.id] = fav.copy(isFavorite = true)
        }
        baseTracks.forEach { t ->
            merged.putIfAbsent(t.id, t.copy(isFavorite = t.id in favIdSet || favoritesRepository.isTrackFavorited(t)))
        }
        return merged.values.toList()
    }

    private fun applyStreamingTracksWithFavorites(
        baseTracks: List<Track>,
        streamingFavs: List<Track>,
        favIdSet: Set<String>,
    ) {
        viewModelScope.launch {
            val list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                buildStreamingTracksWithFavorites(baseTracks, streamingFavs, favIdSet)
            }
            cachedStreamingMergedTracks = list
            if (_uiState.value.activeSource == AudioSourceType.STREAMING) {
                _uiState.update {
                    it.copy(
                        tracks = list,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
            }
        }
    }

    private var playlistsJob: kotlinx.coroutines.Job? = null

    private fun observePlaylistsFor(source: AudioSourceType) {
        playlistsJob?.cancel()
        playlistsJob = viewModelScope.launch {
            localLibraryRepository.observePlaylists(source).collect { pls ->
                _uiState.update { it.copy(playlists = pls) }
                if (pls.isNotEmpty() && importedLegacySources.add(source)) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        userPlaylistStore.ensureLegacyPlaylistsImported(
                            pls.map { Triple(it.id, it.name, source) },
                        )
                    }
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

    fun toggleDownloadsPaused(resume: Boolean) {
        if (resume) offlineDownloadRepository.resumeDownloads() else offlineDownloadRepository.pauseDownloads()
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
            val found = runSuspendCatching { catalogAggregator.getArtistsMerged(trimmed, limit = 16) }
                .getOrDefault(emptyList())
            _uiState.update { it.copy(batchArtists = found, isBatchLoading = false) }
        }
    }

    fun selectBatchArtist(artist: Artist) {
        _uiState.update { it.copy(batchSelectedArtist = artist, batchArtistTracks = emptyList(), isBatchLoading = true) }
        batchTracksLoadJob?.cancel()
        batchTracksLoadJob = viewModelScope.launch {
            val top = runSuspendCatching {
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
        if (_uiState.value.activeSource == source && _uiState.value.openCategory == null) return
        val instantTracks = if (source == AudioSourceType.LOCAL) {
            cachedLocalMergedTracks
        } else {
            cachedStreamingMergedTracks.ifEmpty { _uiState.value.tracks }
        }
        val instantPlaylists = if (source == AudioSourceType.LOCAL) {
            cachedLocalPlaylists
        } else {
            cachedStreamingPlaylists
        }
        _uiState.update {
            it.copy(
                activeSource = source,
                openCategory = null,
                tracks = instantTracks,
                userPlaylists = instantPlaylists,
                isLoading = false,
                errorMessage = null,
            )
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { preferencesRepository.setActiveSource(source) }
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

    fun removeFavoritesBatch(trackIds: Set<String>) {
        favoritesRepository.removeFavoritesBatch(trackIds)
    }

    fun addTracksToPlaylist(playlistId: String, tracks: List<Track>) {
        tracks.forEach { tr -> userPlaylistStore.addTrackToPlaylist(playlistId, tr) }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        userPlaylistStore.createPlaylist(trimmed, _uiState.value.activeSource)
    }

    fun saveSmartPlaylist(id: String?, name: String, rules: List<SmartRule>) = smartPlaylistRepository.save(id, name, rules)

    fun deleteSmartPlaylist(id: String) = smartPlaylistRepository.delete(id)

    suspend fun countSmartMatches(rules: List<SmartRule>): Int = smartPlaylistRepository.count(rules)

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
        userPlaylistStore.createPlaylistWithTracks(name, _uiState.value.activeSource, listOf(track))
    }

    /** v5.7.0: Buat Playlist Khusus Mode Offline dari pilihan lagu Unduhan + Folder Lokal. */
    fun createOfflinePlaylist(name: String, tracks: List<Track>): MupaUserPlaylist? {
        return userPlaylistStore.createPlaylistWithTracks(name, AudioSourceType.LOCAL, tracks)
    }

    /** v5.7.0: Unduh massal lagu yang belum tersedia offline dalam 1 ketukan. */
    fun downloadTracksBatch(tracks: List<Track>) {
        val offlineIds = _uiState.value.offlineTrackIds
        val missing = tracks.filter { it.sourceType == AudioSourceType.STREAMING && it.id !in offlineIds }
        if (missing.isEmpty()) return
        offlineDownloadRepository.downloadTracks(missing)
    }

    /** v3.8.0 — Live Search lagu (global 4-provider untuk Streaming & filter instan Lokal+Unduhan untuk Offline) di dalam sheet Tambah Lagu ke Playlist. */
    fun onPlaylistAddQueryChange(query: String) {
        _uiState.update { it.copy(playlistAddQuery = query) }
        playlistAddSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(playlistAddResults = emptyList(), isSearchingPlaylistAdd = false) }
            return
        }
        val state = _uiState.value
        val localPool = if (state.activeSource == AudioSourceType.LOCAL) {
            (state.offlineTracks + state.tracks).distinctBy { it.id }
        } else {
            (state.tracks + state.recentlyPlayedTracks.filter { it.sourceType == state.activeSource })
                .distinctBy { it.id }
        }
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

    fun downloadMissingOfflineLyrics(tracks: List<Track>) {
        offlineDownloadRepository.downloadMissingOfflineLyrics(tracks)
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
