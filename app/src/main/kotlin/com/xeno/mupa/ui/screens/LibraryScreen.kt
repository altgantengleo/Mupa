package com.xeno.mupa.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.offline.OfflineArtistOriginFilter
import com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.buildAutoOfflinePlaylists
import com.xeno.mupa.ui.components.MupaAddToPlaylistSheet
import com.xeno.mupa.ui.spotify.MupaSpotifyConnectDialog
import com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs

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
    onRemoveFavoritesBatch: (Set<String>) -> Unit = {},
    onAddTracksToPlaylist: (String, List<Track>) -> Unit = { _, _ -> },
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
    onCreateOfflinePlaylist: (String, List<Track>) -> Unit = { _, _ -> },
    onPlaylistAddQueryChange: (String) -> Unit = {},
    onClearPlaylistAddSearch: () -> Unit = {},
    onImportPlaylistFromLink: (String, (String) -> Unit) -> Unit = { _, _ -> },
    onClearPlaylistImportFeedback: () -> Unit = {},
    onToggleDownloadTrack: (Track) -> Unit = {},
    onDownloadTracks: (List<Track>) -> Unit = {},
    onDownloadMissingOfflineLyrics: (List<Track>) -> Unit = {},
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
    val tabListStates = rememberSaveable(
        saver = Saver<Map<LibraryFilterChip, LazyListState>, IntArray>(
            save = { map ->
                val entries = LibraryFilterChip.entries
                IntArray(entries.size * 2) { i ->
                    val state = map[entries[i / 2]]
                    if (i % 2 == 0) state?.firstVisibleItemIndex ?: 0 else state?.firstVisibleItemScrollOffset ?: 0
                }
            },
            restore = { saved ->
                LibraryFilterChip.entries.mapIndexed { idx, chip ->
                    val firstIdx = saved.getOrElse(idx * 2) { 0 }.coerceAtLeast(0)
                    val offset = saved.getOrElse(idx * 2 + 1) { 0 }.coerceAtLeast(0)
                    chip to LazyListState(firstVisibleItemIndex = firstIdx, firstVisibleItemScrollOffset = offset)
                }.toMap()
            },
        ),
    ) {
        LibraryFilterChip.entries.associateWith { LazyListState() }
    }
    var lastHandledScrollToTopSignal by rememberSaveable { mutableIntStateOf(scrollToTopSignal) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var showLinkImportDialog by remember { mutableStateOf(false) }
    var linkImportInput by remember { mutableStateOf("") }
    var showClearDownloadsDialog by remember { mutableStateOf(false) }
    var showMultiDownloadSheet by remember { mutableStateOf(false) }
    var showOfflinePlaylistBuilder by remember { mutableStateOf(false) }
    var offlineBuilderInitialName by remember { mutableStateOf("") }
    var openOfflineArtist by remember { mutableStateOf<Pair<Artist, List<Track>>?>(null) }
    var openFolderDetail by remember { mutableStateOf<Pair<String, List<Track>>?>(null) }
    var downloadsSubTab by remember { mutableIntStateOf(0) }
    var offlineArtistOrigin by remember { mutableStateOf(OfflineArtistOriginFilter.ALL) }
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
    var isInlineSearchOpen by remember { mutableStateOf(false) }
    var inlineSearchQuery by remember { mutableStateOf("") }
    val activeFilter = uiState.activeFilter
    val isGridView = uiState.isGridView
    var contextTrack by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }
    var showAddTracksPickerForPlaylistId by remember { mutableStateOf<String?>(null) }

    val libPrefsCtx = LocalContext.current
    LaunchedEffect(libPrefsCtx) {
        AutoOfflinePlaylistPrefs.ensureLoaded(libPrefsCtx)
    }
    val autoOfflineEnabled by AutoOfflinePlaylistPrefs.enabledFlow.collectAsStateWithLifecycle()
    val autoFavOfflineLabel = mupaTr(id = "Favorit Offline", en = "Offline Favorites", zh = "离线收藏")
    val autoRecentOfflineLabel = mupaTr(id = "Unduhan Terbaru", en = "Recent Downloads", zh = "最近下载")
    val autoOfflinePlaylists = remember(
        autoOfflineEnabled,
        uiState.offlineTracks,
        uiState.streamingFavorites,
        uiState.tracks,
        autoFavOfflineLabel,
        autoRecentOfflineLabel,
    ) {
        if (!autoOfflineEnabled) {
            emptyList()
        } else {
            val favSources = uiState.streamingFavorites + uiState.tracks.filter { it.isFavorite }
            val favIds = favSources.mapTo(HashSet()) { it.id }
            val favCanonKeys = favSources.mapTo(HashSet()) { SmartQueueFilter.canonicalTrackKey(it) }
            buildAutoOfflinePlaylists(
                offlineTracks = uiState.offlineTracks,
                favoriteTrackIds = favIds,
                favoriteCanonicalKeys = favCanonKeys,
                favoritesLabel = autoFavOfflineLabel,
                recentLabel = autoRecentOfflineLabel,
            )
        }
    }
    val allKnownPlaylists = remember(autoOfflinePlaylists, uiState.userPlaylists, uiState.streamingPlaylists) {
        (autoOfflinePlaylists + uiState.userPlaylists + uiState.streamingPlaylists).distinctBy { it.id }
    }
    val openPlaylist = remember(allKnownPlaylists, openPlaylistId) {
        openPlaylistId?.let { id -> allKnownPlaylists.firstOrNull { it.id == id } }
    }

    MupaAddToPlaylistSheet(
        track = trackForPlaylistSheet,
        playlists = uiState.userPlaylists,
        onDismiss = { trackForPlaylistSheet = null },
        onSelectPlaylist = onAddTrackToPlaylist,
        onCreatePlaylistWithTrack = onCreatePlaylistWithTrack,
    )

    val pickerPlaylist = remember(allKnownPlaylists, showAddTracksPickerForPlaylistId) {
        showAddTracksPickerForPlaylistId?.let { id -> allKnownPlaylists.firstOrNull { it.id == id } }
    }
    if (pickerPlaylist != null) {
        LibraryAddSongsToPlaylistSheet(
            playlist = pickerPlaylist,
            availableTracks = if (uiState.activeSource == AudioSourceType.LOCAL) {
                (uiState.offlineTracks + uiState.tracks).distinctBy { it.id }
            } else {
                (uiState.tracks + uiState.recentlyPlayedTracks.filter { it.sourceType == uiState.activeSource })
                    .distinctBy { it.id }
            },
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
            removeLabel = if (activePl != null) {
                mupaTr(
                    id = "Hapus dari ${activePl.name}",
                    en = "Remove from ${activePl.name}",
                    zh = "从 ${activePl.name} 移除",
                )
            } else {
                mupaTr(
                    id = "Hapus dari pustaka lokal",
                    en = "Remove from local library",
                    zh = "从本地曲库移除",
                )
            },
        )
    }

    BackHandler(enabled = openPlaylist != null || uiState.openCategory != null || isInlineSearchOpen) {
        when {
            openPlaylist != null -> openPlaylistId = null
            uiState.openCategory != null -> onCloseCategory()
            else -> {
                isInlineSearchOpen = false
                inlineSearchQuery = ""
            }
        }
    }

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > lastHandledScrollToTopSignal) {
            lastHandledScrollToTopSignal = scrollToTopSignal
            if (openPlaylistId != null) openPlaylistId = null
            if (uiState.openCategory != null) onCloseCategory()
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.mupaSmoothScrollToTop()
            }
            val showFolders = uiState.activeSource == AudioSourceType.LOCAL ||
                uiState.connectedFolders.isNotEmpty() ||
                uiState.localTracksByFolder.isNotEmpty()
            val targetFilter = if (uiState.activeFilter == LibraryFilterChip.FOLDERS && !showFolders) {
                LibraryFilterChip.ALL
            } else {
                uiState.activeFilter
            }
            val activeTabState = tabListStates[targetFilter]
            if (activeTabState != null &&
                (activeTabState.firstVisibleItemIndex > 0 || activeTabState.firstVisibleItemScrollOffset > 0)
            ) {
                activeTabState.mupaSmoothScrollToTop()
            }
        }
    }

    if (showLinkImportDialog) {
        LibraryLinkImportDialog(
            uiState = uiState,
            linkImportInput = linkImportInput,
            onLinkInputChange = { linkImportInput = it },
            onImport = {
                onImportPlaylistFromLink(linkImportInput) { createdId ->
                    linkImportInput = ""
                    showLinkImportDialog = false
                    openPlaylistId = createdId
                }
            },
            onDismiss = {
                if (!uiState.isImportingPlaylistLink) {
                    showLinkImportDialog = false
                    onClearPlaylistImportFeedback()
                }
            },
        )
    }

    if (showNewPlaylistDialog) {
        LibraryNewPlaylistDialog(
            activeSource = uiState.activeSource,
            newPlaylistName = newPlaylistName,
            onNameChange = { newPlaylistName = it },
            onOpenLinkImport = {
                showNewPlaylistDialog = false
                onClearPlaylistImportFeedback()
                showLinkImportDialog = true
            },
            onCreate = {
                onCreatePlaylist(newPlaylistName)
                newPlaylistName = ""
                showNewPlaylistDialog = false
            },
            onDismiss = { showNewPlaylistDialog = false },
        )
    }

    if (showClearDownloadsDialog) {
        LibraryClearDownloadsDialog(
            offlineTracksCount = uiState.offlineTracks.size,
            offlineTotalBytes = uiState.offlineTotalBytes,
            onConfirmClear = {
                onClearAllDownloads()
                offlineSearchQuery = ""
                showClearDownloadsDialog = false
            },
            onDismiss = { showClearDownloadsDialog = false },
        )
    }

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

    openFolderDetail?.let { (folderTitle, folderTracks) ->
        LibraryFolderDetailSheet(
            folderTitle = folderTitle,
            tracks = folderTracks,
            offlineLyricsTrackIds = uiState.offlineLyricsTrackIds,
            lyricsBackfillProgress = uiState.lyricsBackfillProgress,
            stripArtistName = stripArtistName,
            currentPlayingTrackId = currentPlayingTrackId,
            onPlayTrack = { list, idx ->
                onPlayTrack(list, idx)
                openFolderDetail = null
            },
            onPlayShuffled = { list ->
                if (onPlayShuffled != null) {
                    onPlayShuffled(list, QueueSource.Local(folderTitle))
                } else {
                    onPlayTrack(list.shuffled(), 0)
                }
                openFolderDetail = null
            },
            onOpenArtist = { artist, artistTracks ->
                openFolderDetail = null
                openOfflineArtist = artist to artistTracks
            },
            onDownloadMissingLyrics = { onDownloadMissingOfflineLyrics(folderTracks) },
            onSaveAsOfflinePlaylist = { title, list ->
                onCreateOfflinePlaylist(title, list)
                openFolderDetail = null
            },
            onTrackMore = { tr -> contextTrack = tr },
            onDismiss = { openFolderDetail = null },
        )
    }

    if (showOfflinePlaylistBuilder) {
        OfflinePlaylistBuilderSheet(
            downloadedTracks = uiState.offlineTracks,
            localFolderTracks = uiState.tracks.filter { it.sourceType == AudioSourceType.LOCAL },
            stripArtistName = stripArtistName,
            initialName = offlineBuilderInitialName,
            onCreateAndSave = { name, selected, playNow ->
                onCreateOfflinePlaylist(name, selected)
                showOfflinePlaylistBuilder = false
                offlineBuilderInitialName = ""
                if (playNow && selected.isNotEmpty()) {
                    onPlayTrack(selected, 0)
                }
            },
            onDismiss = {
                showOfflinePlaylistBuilder = false
                offlineBuilderInitialName = ""
            },
        )
    }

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
        title = mupaTr(id = "Urutkan & Filter", en = "Sort & Filter", zh = "排序与筛选"),
        options = LibrarySort.entries.map { it.localizedLabel() },
        selectedIndex = uiState.sort.ordinal,
        onSelect = { idx -> onSelectSort(LibrarySort.entries[idx]) },
        onDismiss = { showFilterSheet = false },
        extraToggleLabel = mupaTr(id = "Hanya Favorit", en = "Favorites Only", zh = "仅看收藏"),
        extraToggleChecked = uiState.favoritesOnlyInList,
        onExtraToggleChange = onSetFavoritesOnly,
    )

    AnimatedContent(
        targetState = Pair(uiState.openCategory, openPlaylist?.id),
        transitionSpec = {
            val openingDetail = targetState.first != null || targetState.second != null
            MupaMotion.hierarchicalContentTransform(forward = openingDetail)
        },
        label = "library_category_transition",
        modifier = modifier.fillMaxSize(),
    ) { (openCategory, activePlaylistId) ->
        val activePlaylist = activePlaylistId?.let { id -> allKnownPlaylists.firstOrNull { it.id == id } }

        openSavedCollection?.let { saved ->
            val liveSaved = uiState.savedCollections.firstOrNull { it.id == saved.id } ?: saved
            LibrarySavedCollectionSheet(
                saved = liveSaved,
                stripArtistName = stripArtistName,
                currentPlayingTrackId = currentPlayingTrackId,
                onTogglePin = { onTogglePinCollection(liveSaved.id) },
                onRemove = { onRemoveSavedCollection(liveSaved.id) },
                onPlayTrack = onPlayTrack,
                onDownloadTracks = onDownloadTracks,
                onClone = { onCloneSavedCollection(liveSaved) },
                onTrackMore = { contextTrack = it },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onDismiss = { openSavedCollection = null },
            )
        }

        if (activePlaylist != null) {
            LibraryPlaylistDetailView(
                playlist = activePlaylist,
                offlineTrackIds = uiState.offlineTrackIds,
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
                onRemoveFavoritesBatch = onRemoveFavoritesBatch,
                onAddTracksToPlaylist = onAddTracksToPlaylist,
                onDownloadTracks = onDownloadTracks,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val isOled = LocalMupaAppearance.current.isOledMode
            val activeInlineQuery = if (isInlineSearchOpen) inlineSearchQuery.trim() else ""
            val inlineQ = activeInlineQuery.lowercase()
            val effectiveOfflineQ = if (inlineQ.isNotEmpty()) inlineQ else offlineSearchQuery.trim().lowercase()

            val showFoldersChip = uiState.activeSource == AudioSourceType.LOCAL ||
                uiState.connectedFolders.isNotEmpty() ||
                uiState.localTracksByFolder.isNotEmpty()
            val visibleChips = if (showFoldersChip) {
                LibraryFilterChip.entries
            } else {
                LibraryFilterChip.entries.filterNot { it == LibraryFilterChip.FOLDERS }
            }
            val effectiveActiveFilter = if (activeFilter in visibleChips) activeFilter else LibraryFilterChip.ALL
            val showLibraryContent = !uiState.isLoading &&
                !(uiState.errorMessage != null && uiState.tracks.isEmpty()) &&
                !(uiState.activeSource == AudioSourceType.LOCAL && uiState.tracks.isEmpty() && uiState.offlineTracks.isEmpty() && uiState.activeDownloads.isEmpty())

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
            val sortedPlaylists = remember(uiState.userPlaylists, autoOfflinePlaylists, uiState.activeSource, uiState.sort) {
                val basePlaylists = if (uiState.activeSource == AudioSourceType.LOCAL) {
                    (autoOfflinePlaylists + uiState.userPlaylists).distinctBy { it.id }
                } else {
                    uiState.userPlaylists
                }
                when (uiState.sort) {
                    LibrarySort.TITLE_ASC, LibrarySort.ARTIST -> basePlaylists.sortedBy { it.name.lowercase() }
                    LibrarySort.MOST_PLAYED -> basePlaylists.sortedByDescending { it.tracks.size }
                    LibrarySort.RECENT -> basePlaylists
                }
            }
            val recentPool = remember(uiState.recentlyPlayedTracks, uiState.tracks, uiState.activeSource) {
                val playedForSource = uiState.recentlyPlayedTracks.filter { it.sourceType == uiState.activeSource }
                playedForSource.ifEmpty { uiState.tracks.sortedByDescending { it.dateAddedEpochMs }.take(30) }
            }
            val cachedFavoriteTracks = remember(uiState.tracks) { uiState.tracks.filter { it.isFavorite } }
            val hasRecentPlayed = remember(uiState.recentlyPlayedTracks, uiState.activeSource) {
                uiState.recentlyPlayedTracks.any { it.sourceType == uiState.activeSource }
            }

            val libCtx = LocalContext.current
            LaunchedEffect(libCtx) {
                MupaSpotifyUiPrefs.ensureLoaded(libCtx)
            }
            val showSpotifyHeaderBtn by MupaSpotifyUiPrefs.showHeaderButton.collectAsStateWithLifecycle()
            var showSpotifyImport by remember { mutableStateOf(false) }
            if (showSpotifyImport) {
                MupaSpotifyConnectDialog(onDismiss = { showSpotifyImport = false })
            }

            val searchFocusRequester = remember { FocusRequester() }
            LaunchedEffect(isInlineSearchOpen) {
                if (isInlineSearchOpen) {
                    runCatching { searchFocusRequester.requestFocus() }
                }
            }

            val onCreatePlaylistTrigger: () -> Unit = {
                if (uiState.activeSource == AudioSourceType.LOCAL) {
                    offlineBuilderInitialName = ""
                    showOfflinePlaylistBuilder = true
                } else {
                    showNewPlaylistDialog = true
                }
            }

            val libHeader: @Composable () -> Unit = {
                LibraryHeaderSection(
                    uiState = uiState,
                    isOled = isOled,
                    isInlineSearchOpen = isInlineSearchOpen,
                    inlineSearchQuery = inlineSearchQuery,
                    searchFocusRequester = searchFocusRequester,
                    showSpotifyHeaderBtn = showSpotifyHeaderBtn,
                    showLibraryContent = showLibraryContent,
                    visibleChips = visibleChips,
                    effectiveActiveFilter = effectiveActiveFilter,
                    isGridView = isGridView,
                    onToggleInlineSearch = {
                        if (isInlineSearchOpen) {
                            isInlineSearchOpen = false
                            inlineSearchQuery = ""
                        } else {
                            isInlineSearchOpen = true
                        }
                    },
                    onInlineSearchQueryChange = { inlineSearchQuery = it },
                    onCloseInlineSearch = {
                        isInlineSearchOpen = false
                        inlineSearchQuery = ""
                    },
                    onOpenSpotifyImport = { showSpotifyImport = true },
                    onCreatePlaylistClick = onCreatePlaylistTrigger,
                    onSwitchSource = onSwitchSource,
                    onSelectFilterChip = onSelectFilterChip,
                    onToggleGridView = onToggleGridView,
                )
            }

            if (!showLibraryContent) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item(key = "lib_header") { libHeader() }
                    if (uiState.activeSource == AudioSourceType.LOCAL && (uiState.importProgress.isRunning || !uiState.importProgress.message.isNullOrBlank())) {
                        item(key = "lib_import_status") {
                            LibraryImportStatusCard(importProgress = uiState.importProgress)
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
                        else -> {
                            item(key = "lib_local_empty") {
                                MupaEmptyState(
                                    icon = Icons.Rounded.LibraryMusic,
                                    title = mupaTr(
                                        id = "Belum ada lagu lokal di-import",
                                        en = "No local songs imported yet",
                                        zh = "尚未导入本地歌曲",
                                    ),
                                    subtitle = mupaTr(
                                        id = "Mupa tidak memindai audio sistem secara liar. Pilih file lagu atau folder musikmu sendiri agar pustaka tetap bersih.",
                                        en = "Mupa doesn't scan system audio automatically. Pick your own audio files or music folder to keep your library tidy.",
                                        zh = "Mupa 不会自动扫描系统音频，请手动选择歌曲或音乐文件夹以保持曲库整洁。",
                                    ),
                                    actionLabel = mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲"),
                                    onAction = onImportLocalFiles,
                                    secondaryActionLabel = mupaTr(id = "Import Folder", en = "Import Folder", zh = "导入文件夹"),
                                    onSecondaryAction = onImportLocalFolder,
                                )
                            }
                        }
                    }
                }
            } else {
                AnimatedContent(
                    targetState = effectiveActiveFilter,
                    transitionSpec = {
                        fadeIn(animationSpec = MupaMotion.standardTween(200)) togetherWith
                            fadeOut(animationSpec = MupaMotion.standardTween(160))
                    },
                    label = "library_filter_crossfade",
                    modifier = Modifier.fillMaxSize(),
                ) { tabFilter ->
                    val tabListState = tabListStates.getValue(tabFilter)

                    val filteredTracks = remember(sortedTracks, inlineQ, stripArtistName) {
                        if (inlineQ.isEmpty()) {
                            sortedTracks
                        } else {
                            sortedTracks.filter { tr ->
                                val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                                tr.title.lowercase().contains(inlineQ) ||
                                    tr.artistName.lowercase().contains(inlineQ) ||
                                    tr.albumTitle.orEmpty().lowercase().contains(inlineQ) ||
                                    disp.title.lowercase().contains(inlineQ) ||
                                    disp.subtitle.lowercase().contains(inlineQ)
                            }
                        }
                    }
                    val artistGroups = remember(tabFilter, filteredTracks, uiState.offlineTracks, uiState.activeSource, uiState.sort, inlineQ) {
                        if (tabFilter != LibraryFilterChip.ARTISTS) {
                            return@remember emptyList()
                        }
                        val pool = if (uiState.activeSource == AudioSourceType.LOCAL) {
                            (filteredTracks + uiState.offlineTracks.filter { tr ->
                                inlineQ.isEmpty() ||
                                    tr.title.lowercase().contains(inlineQ) ||
                                    tr.artistName.lowercase().contains(inlineQ)
                            }).distinctBy { it.id }
                        } else {
                            filteredTracks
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
                                if (inlineQ.isNotEmpty() && !name.lowercase().contains(inlineQ)) continue
                                val key = name.lowercase()
                                val ex = buckets[key]
                                if (ex == null) {
                                    buckets[key] = name to mutableListOf(tr)
                                } else if (ex.second.none { it.id == tr.id }) {
                                    ex.second.add(tr)
                                }
                            }
                        }
                        val rawGroups = buckets.values.map { (displayName, grp) ->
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
                    val downloadArtistBuckets = remember(
                        tabFilter,
                        uiState.offlineTracks,
                        uiState.offlineTrackIds,
                        uiState.offlineLyricsTrackIds,
                        uiState.offlineTrackSizes,
                        effectiveOfflineQ,
                        uiState.sort,
                    ) {
                        if (tabFilter != LibraryFilterChip.DOWNLOADS) {
                            return@remember emptyList()
                        }
                        OfflineArtistGrouping.groupArtists(
                            tracks = uiState.offlineTracks,
                            downloadedTrackIds = uiState.offlineTrackIds,
                            offlineLyricsTrackIds = uiState.offlineLyricsTrackIds,
                            trackSizes = uiState.offlineTrackSizes,
                            sortAlphabetical = uiState.sort == LibrarySort.TITLE_ASC || uiState.sort == LibrarySort.ARTIST,
                        ).filter { bucket ->
                            effectiveOfflineQ.isEmpty() || bucket.artist.name.lowercase().contains(effectiveOfflineQ)
                        }
                    }
                    val offlineOriginArtistBuckets = remember(
                        tabFilter,
                        uiState.activeSource,
                        sortedTracks,
                        uiState.offlineTracks,
                        uiState.offlineTrackIds,
                        uiState.offlineLyricsTrackIds,
                        uiState.offlineTrackSizes,
                        offlineArtistOrigin,
                        inlineQ,
                        uiState.sort,
                    ) {
                        if (tabFilter != LibraryFilterChip.ARTISTS || uiState.activeSource != AudioSourceType.LOCAL) {
                            return@remember emptyList()
                        }
                        val pool = when (offlineArtistOrigin) {
                            OfflineArtistOriginFilter.ALL -> (uiState.offlineTracks + sortedTracks).distinctBy { it.id }
                            OfflineArtistOriginFilter.DOWNLOADS -> uiState.offlineTracks
                            OfflineArtistOriginFilter.FOLDERS -> sortedTracks.filter { it.sourceType == AudioSourceType.LOCAL }
                        }
                        OfflineArtistGrouping.groupArtists(
                            tracks = pool,
                            downloadedTrackIds = uiState.offlineTrackIds,
                            offlineLyricsTrackIds = uiState.offlineLyricsTrackIds,
                            trackSizes = uiState.offlineTrackSizes,
                            sortAlphabetical = uiState.sort == LibrarySort.TITLE_ASC || uiState.sort == LibrarySort.ARTIST,
                        ).filter { bucket ->
                            inlineQ.isEmpty() || bucket.artist.name.lowercase().contains(inlineQ)
                        }
                    }
                    val albumGroups = remember(tabFilter, sortedTracks, uiState.sort, inlineQ) {
                        if (tabFilter != LibraryFilterChip.ALBUMS) {
                            return@remember emptyList()
                        }
                        val rawAlbums = sortedTracks
                            .filter { !it.albumTitle.isNullOrBlank() }
                            .groupBy { "${it.albumTitle!!.trim().lowercase()}|${it.artistName.lowercase()}" }
                            .values
                            .map { grp ->
                                val first = grp.first()
                                Triple(first.albumTitle!!.trim(), first.artistName.trim(), grp)
                            }
                            .filter { (albumTitle, artistName, grp) ->
                                inlineQ.isEmpty() ||
                                    albumTitle.lowercase().contains(inlineQ) ||
                                    artistName.lowercase().contains(inlineQ) ||
                                    grp.any { it.title.lowercase().contains(inlineQ) }
                            }
                        when (uiState.sort) {
                            LibrarySort.TITLE_ASC -> rawAlbums.sortedBy { it.first.lowercase() }
                            LibrarySort.ARTIST -> rawAlbums.sortedWith(
                                compareBy<Triple<String, String, List<Track>>> { it.second.lowercase() }
                                    .thenBy { it.first.lowercase() },
                            )
                            LibrarySort.MOST_PLAYED -> rawAlbums.sortedByDescending { it.third.sumOf { t -> t.playCount } }
                            LibrarySort.RECENT -> rawAlbums.sortedByDescending { it.third.maxOfOrNull { t -> t.dateAddedEpochMs } ?: 0L }
                        }
                    }
                    val filteredPlaylists = remember(sortedPlaylists, inlineQ) {
                        if (inlineQ.isEmpty()) {
                            sortedPlaylists
                        } else {
                            sortedPlaylists.filter { pl ->
                                pl.name.lowercase().contains(inlineQ) ||
                                    pl.tracks.any {
                                        it.title.lowercase().contains(inlineQ) ||
                                            it.artistName.lowercase().contains(inlineQ)
                                    }
                            }
                        }
                    }
                    val filteredSavedPublicPlaylists = remember(uiState.savedPublicPlaylists, inlineQ) {
                        if (inlineQ.isEmpty()) {
                            uiState.savedPublicPlaylists
                        } else {
                            uiState.savedPublicPlaylists.filter { col ->
                                col.title.lowercase().contains(inlineQ) ||
                                    col.subtitle.lowercase().contains(inlineQ)
                            }
                        }
                    }
                    val filteredSavedAlbums = remember(uiState.savedAlbums, inlineQ) {
                        if (inlineQ.isEmpty()) {
                            uiState.savedAlbums
                        } else {
                            uiState.savedAlbums.filter { col ->
                                col.title.lowercase().contains(inlineQ) ||
                                    col.subtitle.lowercase().contains(inlineQ)
                            }
                        }
                    }
                    val filteredPinnedPlaylists = remember(filteredPlaylists) {
                        filteredPlaylists.filter { it.isPinned }
                    }
                    val filteredPinnedCollections = remember(uiState.savedCollections, inlineQ) {
                        uiState.savedCollections.filter { col ->
                            col.isPinned && (
                                inlineQ.isEmpty() ||
                                    col.title.lowercase().contains(inlineQ) ||
                                    col.subtitle.lowercase().contains(inlineQ)
                            )
                        }
                    }
                    val recentCovers = recentPool.mapNotNull { it.artworkUrl }.distinct()
                    val allTabHasNoMatches = tabFilter == LibraryFilterChip.ALL && inlineQ.isNotEmpty() &&
                        filteredPinnedPlaylists.isEmpty() &&
                        filteredPinnedCollections.isEmpty() &&
                        filteredPlaylists.isEmpty() &&
                        filteredSavedPublicPlaylists.isEmpty() &&
                        filteredSavedAlbums.isEmpty() &&
                        filteredTracks.isEmpty()

                    LazyColumn(
                        state = tabListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = contentPadding,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item(key = "lib_header") { libHeader() }
                        if (uiState.activeSource == AudioSourceType.LOCAL && (uiState.importProgress.isRunning || !uiState.importProgress.message.isNullOrBlank())) {
                            item(key = "lib_import_status") {
                                LibraryImportStatusCard(importProgress = uiState.importProgress)
                            }
                        }

                        libraryPinnedHeroAndControlsItems(
                            uiState = uiState,
                            tabFilter = tabFilter,
                            inlineQ = inlineQ,
                            activeInlineQuery = activeInlineQuery,
                            cachedFavoriteTracks = cachedFavoriteTracks,
                            hasRecentPlayed = hasRecentPlayed,
                            recentPool = recentPool,
                            recentCovers = recentCovers,
                            filteredPlaylistsCount = filteredPlaylists.size,
                            filteredSavedPublicPlaylistsCount = filteredSavedPublicPlaylists.size,
                            offlineOriginArtistCount = offlineOriginArtistBuckets.size,
                            artistGroupsCount = artistGroups.size,
                            albumGroupsCount = albumGroups.size,
                            filteredSavedAlbumsCount = filteredSavedAlbums.size,
                            filteredTracksCount = filteredTracks.size,
                            onOpenCategory = onOpenCategory,
                            onPlayTrack = onPlayTrack,
                            onSelectFilterChip = onSelectFilterChip,
                            onOpenFilterSheet = { showFilterSheet = true },
                        )

                        if (tabFilter == LibraryFilterChip.DOWNLOADS) {
                            libraryDownloadsItems(
                                uiState = uiState,
                                stripArtistName = stripArtistName,
                                currentPlayingTrackId = currentPlayingTrackId,
                                effectiveOfflineQ = effectiveOfflineQ,
                                offlineSearchQuery = offlineSearchQuery,
                                downloadsSubTab = downloadsSubTab,
                                autoOfflineEnabled = autoOfflineEnabled,
                                allKnownPlaylists = allKnownPlaylists,
                                downloadArtistBuckets = downloadArtistBuckets,
                                libPrefsCtx = libPrefsCtx,
                                isInlineSearchOpen = isInlineSearchOpen,
                                onPlayTrack = onPlayTrack,
                                onPlayShuffled = onPlayShuffled,
                                onDownloadMissingOfflineLyrics = onDownloadMissingOfflineLyrics,
                                onCancelDownload = onCancelDownload,
                                onRetryFailedDownloads = onRetryFailedDownloads,
                                onDismissFailedDownloads = onDismissFailedDownloads,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onOpenClearDownloadsDialog = { showClearDownloadsDialog = true },
                                onOpenMultiDownloadSheet = { showMultiDownloadSheet = true },
                                onOpenOfflinePlaylistBuilder = { showOfflinePlaylistBuilder = true },
                                onSetOfflineBuilderInitialName = { offlineBuilderInitialName = it },
                                onOfflineSearchQueryChange = { offlineSearchQuery = it },
                                onDownloadsSubTabChange = { downloadsSubTab = it },
                                onOpenOfflineArtist = { openOfflineArtist = it },
                                onOpenPlaylist = { openPlaylistId = it },
                                onContextTrack = { contextTrack = it },
                            )
                        }

                        if (tabFilter == LibraryFilterChip.FOLDERS) {
                            libraryFoldersSectionItems(
                                uiState = uiState,
                                inlineQ = inlineQ,
                                activeInlineQuery = activeInlineQuery,
                                onImportLocalFolder = onImportLocalFolder,
                                onRescanFolders = onRescanFolders,
                                onClearInlineSearch = { inlineSearchQuery = "" },
                                onOpenFolderDetail = { openFolderDetail = it },
                                onPlayTrack = onPlayTrack,
                            )
                        }

                        libraryPinnedAndPlaylistsItems(
                            tabFilter = tabFilter,
                            activeSource = uiState.activeSource,
                            inlineQ = inlineQ,
                            activeInlineQuery = activeInlineQuery,
                            allTabHasNoMatches = allTabHasNoMatches,
                            autoOfflineEnabled = autoOfflineEnabled,
                            libPrefsCtx = libPrefsCtx,
                            pinnedPlaylists = filteredPinnedPlaylists,
                            pinnedCollections = filteredPinnedCollections,
                            filteredPlaylists = filteredPlaylists,
                            filteredSavedPublicPlaylists = filteredSavedPublicPlaylists,
                            onOpenPlaylist = { openPlaylistId = it },
                            onOpenSavedCollection = { openSavedCollection = it },
                            onAddTracksToPlaylistClick = { showAddTracksPickerForPlaylistId = it },
                            onClearInlineSearch = { inlineSearchQuery = "" },
                            onCreatePlaylistClick = onCreatePlaylistTrigger,
                        )

                        if (tabFilter == LibraryFilterChip.ARTISTS) {
                            libraryArtistsSectionItems(
                                activeSource = uiState.activeSource,
                                isGridView = isGridView,
                                inlineQ = inlineQ,
                                activeInlineQuery = activeInlineQuery,
                                offlineArtistOrigin = offlineArtistOrigin,
                                offlineOriginArtistBuckets = offlineOriginArtistBuckets,
                                artistGroups = artistGroups,
                                onSelectOfflineArtistOrigin = { offlineArtistOrigin = it },
                                onClearInlineSearch = { inlineSearchQuery = "" },
                                onOpenOfflineArtist = { openOfflineArtist = it },
                                onOpenArtist = onOpenArtist,
                            )
                        }

                        libraryAlbumsAndSongsItems(
                            uiState = uiState,
                            tabFilter = tabFilter,
                            isGridView = isGridView,
                            inlineQ = inlineQ,
                            activeInlineQuery = activeInlineQuery,
                            allTabHasNoMatches = allTabHasNoMatches,
                            stripArtistName = stripArtistName,
                            currentPlayingTrackId = currentPlayingTrackId,
                            filteredSavedAlbums = filteredSavedAlbums,
                            albumGroups = albumGroups,
                            filteredTracks = filteredTracks,
                            onOpenSavedCollection = { openSavedCollection = it },
                            onClearInlineSearch = { inlineSearchQuery = "" },
                            onPlayTrack = onPlayTrack,
                            onOpenCategory = onOpenCategory,
                            onTrackMore = { contextTrack = it },
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onImportLocalFiles = onImportLocalFiles,
                            onImportLocalFolder = onImportLocalFolder,
                            onRemoveFolder = onRemoveFolder,
                            onRescanFolders = onRescanFolders,
                            onResetLocalLibrary = onResetLocalLibrary,
                        )
                    }
                }
            }
        }
    }
}
