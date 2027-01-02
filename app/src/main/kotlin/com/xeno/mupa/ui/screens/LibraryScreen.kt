package com.xeno.mupa.ui.screens

import androidx.compose.foundation.rememberScrollState
import com.xeno.mupa.data.playlists.SmartRule
import com.xeno.mupa.data.playlists.SmartPlaylist
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.offline.OfflineArtistOriginFilter
import com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.buildAutoOfflinePlaylists
import com.xeno.mupa.navigation.LocalIsPlayerOpen
import com.xeno.mupa.ui.collection.rememberCollectionPageState
import com.xeno.mupa.ui.components.MupaAddToPlaylistSheet
import com.xeno.mupa.ui.spotify.MupaSpotifyConnectDialog
import com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs

/**
 * Layar Pustaka bergaya **Hybrid Cepat Apple-Clean** (iOS 26 Ultra-Clean):
 * - Header Large Title `Pustaka` + switch Awan/Ponsel + tombol kaca bulat (Cari, Urutkan, Grid/List, `+`)
 *   + baris chip filter horizontal borderless (`MupaAppleTonalPill` + trailing fade mask `28.dp` `BlendMode.DstIn`)
 *   ikut scroll alami di dalam `LazyColumn` (BUKAN sticky overlay).
 * - Halaman `Semua` (`ALL`) langsung menampilkan konten nyata tanpa ekstra tap:
 *   Kartu Favorit cepat, Unduhan Offline, Playlist Kamu (playlist pengguna & tersimpan),
 *   Koleksi Tersimpan / Album (`156.dp`), Baru Diputar, & Baru Ditambahkan.
 * - Playlist Otomatis Offline (`Favorit Offline` & `Unduhan Terbaru` + toggle ON/OFF) berada eksklusif di tab `Unduhan`.
 * - Tab lain (`Unduhan`, `Playlist`, `Artis`, `Album`, `Lagu`, `Folder`) berpindah lewat liquid scale + fade `AnimatedContent`,
 *   serta mempertahankan posisi scroll per tab (`tabListStates` rememberSaveable — fix 8d38b7c).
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
    onToggleFavoriteTrack: (Track) -> Unit,
    onRemoveFavoritesBatch: (Set<String>) -> Unit = {},
    onAddTracksToPlaylist: (String, List<Track>) -> Unit = { _, _ -> },
    onCreatePlaylist: (String) -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onRetry: () -> Unit,
    onDeletePlaylist: (String) -> Unit = {},
    onSaveSmartPlaylist: (id: String?, name: String, rules: List<SmartRule>) -> Unit = { _, _, _ -> },
    onDeleteSmartPlaylist: (String) -> Unit = {},
    onCountSmartMatches: suspend (List<SmartRule>) -> Int = { 0 },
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
    onToggleDownloadsPaused: (resume: Boolean) -> Unit = {},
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
    val chipScroll = rememberScrollState()
    var showSortSheet by remember { mutableStateOf(false) }
    var showNewPlaylistSheet by remember { mutableStateOf(false) }
    var showSpotifyImport by remember { mutableStateOf(false) }
    var showLinkImportDialog by remember { mutableStateOf(false) }
    var linkImportInput by rememberSaveable { mutableStateOf("") }
    var showClearDownloadsDialog by remember { mutableStateOf(false) }
    var showMultiDownloadSheet by remember { mutableStateOf(false) }
    var showOfflinePlaylistBuilder by remember { mutableStateOf(false) }
    var offlineBuilderInitialName by remember { mutableStateOf("") }
    var openOfflineArtist by remember { mutableStateOf<Pair<Artist, List<Track>>?>(null) }
    var openFolderDetail by remember { mutableStateOf<Pair<String, List<Track>>?>(null) }
    var downloadsSubTab by remember { mutableIntStateOf(0) }
    var offlineArtistOrigin by remember { mutableStateOf(OfflineArtistOriginFilter.ALL) }
    val page = rememberCollectionPageState()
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
    var offlineSearchQuery by remember { mutableStateOf("") }
    var isInlineSearchOpen by remember { mutableStateOf(false) }
    var inlineSearchQuery by remember { mutableStateOf("") }
    val activeFilter = uiState.activeFilter
    val isGridView = uiState.isGridView
    var contextTrack by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var showAddTracksPickerForPlaylistId by remember { mutableStateOf<String?>(null) }

    val showFoldersChip = uiState.activeSource == AudioSourceType.LOCAL ||
        uiState.connectedFolders.isNotEmpty() ||
        uiState.localTracksByFolder.isNotEmpty()
    val visibleChips = if (showFoldersChip) {
        LibraryFilterChip.entries
    } else {
        LibraryFilterChip.entries.filterNot { it == LibraryFilterChip.FOLDERS }
    }
    val effectiveActiveFilter = if (activeFilter in visibleChips) activeFilter else LibraryFilterChip.ALL

    val libPrefsCtx = LocalContext.current
    LaunchedEffect(libPrefsCtx) {
        AutoOfflinePlaylistPrefs.ensureLoaded(libPrefsCtx)
        MupaSpotifyUiPrefs.ensureLoaded(libPrefsCtx)
    }
    val offersSpotifyImport by MupaSpotifyUiPrefs.showHeaderButton.collectAsStateWithLifecycle()
    val autoOfflineEnabled by AutoOfflinePlaylistPrefs.enabledFlow.collectAsStateWithLifecycle()
    val autoFavOfflineLabel = mupaTr(id = "Favorit Offline", en = "Offline Favorites", zh = "离线收藏")
    val autoRecentOfflineLabel = mupaTr(id = "Unduhan Terbaru", en = "Recent Downloads", zh = "最近下载")
    val autoOfflinePlaylists = remember(
        autoOfflineEnabled,
        uiState.offlineTracks,
        uiState.favoriteSongs,
        autoFavOfflineLabel,
        autoRecentOfflineLabel,
    ) {
        if (!autoOfflineEnabled) {
            emptyList()
        } else {
            buildAutoOfflinePlaylists(
                offlineTracks = uiState.offlineTracks,
                favorites = uiState.favoriteSongs,
                favoritesLabel = autoFavOfflineLabel,
                recentLabel = autoRecentOfflineLabel,
            )
        }
    }
    val allKnownPlaylists = remember(autoOfflinePlaylists, uiState.userPlaylists, uiState.streamingPlaylists) {
        (autoOfflinePlaylists + uiState.userPlaylists + uiState.streamingPlaylists).distinctBy { it.id }
    }
    // Di mode offline hanya lagu yang ada di HP yang bisa diputar.
    val smartPlaylists = remember(uiState.smartPlaylists, uiState.activeSource, uiState.offlineTrackIds, LocalMupaLanguage.current) {
        val named = uiState.smartPlaylists.map { pl -> readySmartName(pl.id)?.let { pl.copy(name = it) } ?: pl }
        if (uiState.activeSource != AudioSourceType.LOCAL) {
            named
        } else {
            named.map { pl -> pl.copy(tracks = pl.tracks.filter { it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds }) }
                .filter { it.tracks.isNotEmpty() }
        }
    }
    val openablePlaylists = smartPlaylists + allKnownPlaylists
    var showSmartEditor by remember { mutableStateOf(false) }
    var smartBeingEdited by remember { mutableStateOf<SmartPlaylist?>(null) }
    if (showSmartEditor) {
        SmartPlaylistSheet(
            editing = smartBeingEdited,
            onCount = onCountSmartMatches,
            onSave = onSaveSmartPlaylist,
            onDelete = onDeleteSmartPlaylist,
            onDismiss = { showSmartEditor = false },
        )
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
        val activePl = if (page.isOpen) allKnownPlaylists.firstOrNull { it.id == page.shownId && it.isOwn() } else null
        MupaTrackContextSheet(
            visible = true,
            title = disp.title,
            subtitle = disp.subtitle,
            artworkUrl = tr.artworkUrl,
            isFavorite = tr in uiState.favoriteSongs,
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

    val isPlayerOpen = LocalIsPlayerOpen.current
    BackHandler(
        enabled = !isPlayerOpen() &&
            (uiState.openCategory != null || isInlineSearchOpen || effectiveActiveFilter != LibraryFilterChip.ALL),
    ) {
        when {
            uiState.openCategory != null -> onCloseCategory()
            isInlineSearchOpen -> {
                isInlineSearchOpen = false
                inlineSearchQuery = ""
            }
            effectiveActiveFilter != LibraryFilterChip.ALL -> onSelectFilterChip(LibraryFilterChip.ALL)
        }
    }

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > lastHandledScrollToTopSignal) {
            lastHandledScrollToTopSignal = scrollToTopSignal
            page.close(canFly = true)
            if (uiState.openCategory != null) onCloseCategory()
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.mupaSmoothScrollToTop()
            }
            val activeTabState = tabListStates[effectiveActiveFilter]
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
                    page.open(createdId)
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

    if (showNewPlaylistSheet) {
        NewPlaylistSheet(
            showsSpotify = offersSpotifyImport,
            onCreate = onCreatePlaylist,
            onCreateSmart = {
                smartBeingEdited = null
                showSmartEditor = true
            },
            onImportSpotify = { showSpotifyImport = true },
            onImportLink = {
                onClearPlaylistImportFeedback()
                showLinkImportDialog = true
            },
            onDismiss = { showNewPlaylistSheet = false },
        )
    }
    if (showSpotifyImport) MupaSpotifyConnectDialog(onDismiss = { showSpotifyImport = false })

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

    val favoritesOnlyApplies = when (uiState.openCategory) {
        null -> effectiveActiveFilter !in setOf(LibraryFilterChip.PLAYLISTS, LibraryFilterChip.DOWNLOADS, LibraryFilterChip.FOLDERS)
        else -> uiState.openCategory != LibraryTileCategory.FAVORITES
    }
    if (showSortSheet) {
        LibrarySortSheet(
            sort = uiState.sort,
            isGrid = isGridView.takeIf { uiState.openCategory == null && effectiveActiveFilter !in setOf(LibraryFilterChip.SONGS, LibraryFilterChip.DOWNLOADS) },
            favoritesOnly = uiState.favoritesOnlyInList.takeIf { favoritesOnlyApplies },
            onSort = onSelectSort,
            onToggleGrid = onToggleGridView,
            onFavoritesOnly = onSetFavoritesOnly,
            onDismiss = { showSortSheet = false },
        )
    }
    val sortHead: @Composable (String, (() -> Unit)?) -> Unit = { title, onOpen ->
        LibrarySortHead(title, isFiltered = favoritesOnlyApplies && uiState.favoritesOnlyInList, onSort = { showSortSheet = true }, onOpen = onOpen)
    }

    LibraryBehindPage(
        page = page,
        modifier = modifier,
        front = {
            LibraryCollectionHost(
                page = page,
                playlists = openablePlaylists,
                uiState = uiState,
                stripArtistName = stripArtistName,
                playingTrackId = currentPlayingTrackId,
                contentPadding = contentPadding,
                onPlay = onPlayTrack,
                onShuffle = onPlayShuffled,
                onDownload = onDownloadTracks,
                onTrackMore = { contextTrack = it },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddSongs = { showAddTracksPickerForPlaylistId = it },
                onEditRules = {
                    smartBeingEdited = it
                    showSmartEditor = true
                },
                onMoveTrack = onMoveTrackInPlaylist,
                onTogglePinPlaylist = onTogglePinPlaylist,
                onRename = onRenamePlaylist,
                onPickCover = {
                    playlistPendingCoverId = it
                    playlistCoverPicker.launch(arrayOf("image/*"))
                },
                onDeletePlaylist = onDeletePlaylist,
                onTogglePinSaved = onTogglePinCollection,
                onCopySaved = onCloneSavedCollection,
                onRemoveSaved = onRemoveSavedCollection,
            )
        },
    ) {
    AnimatedContent(
        targetState = uiState.openCategory,
        transitionSpec = { MupaMotion.hierarchicalContentTransform(forward = targetState != null) },
        label = "library_category_transition",
        modifier = Modifier.fillMaxSize(),
    ) { openCategory ->
        if (openCategory != null) {
            LibraryCategoryDetailList(
                category = openCategory,
                uiState = uiState,
                stripArtistName = stripArtistName,
                currentPlayingTrackId = currentPlayingTrackId,
                contentPadding = contentPadding,
                onBack = onCloseCategory,
                onOpenFilter = { showSortSheet = true },
                onPlayTrack = onPlayTrack,
                onPlayShuffled = onPlayShuffled,
                onTrackMore = { contextTrack = it },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onRemoveFavoritesBatch = onRemoveFavoritesBatch,
                onAddTracksToPlaylist = onAddTracksToPlaylist,
                onDownloadTracks = onDownloadTracks,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val activeInlineQuery = if (isInlineSearchOpen) inlineSearchQuery.trim() else ""
            val inlineQ = activeInlineQuery.lowercase()
            val effectiveOfflineQ = if (inlineQ.isNotEmpty()) inlineQ else offlineSearchQuery.trim().lowercase()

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
            val sortedPlaylists = remember(
                uiState.userPlaylists,
                uiState.streamingPlaylists,
                uiState.offlineTrackIds,
                uiState.activeSource,
                uiState.sort,
            ) {
                val streamingForMode = if (uiState.activeSource == AudioSourceType.LOCAL) {
                    uiState.streamingPlaylists.filter { pl ->
                        pl.tracks.any { it.id in uiState.offlineTrackIds }
                    }
                } else {
                    uiState.streamingPlaylists
                }
                val basePlaylists = (uiState.userPlaylists + streamingForMode)
                    .distinctBy { it.id }
                when (uiState.sort) {
                    LibrarySort.TITLE_ASC, LibrarySort.ARTIST -> basePlaylists.sortedBy { it.name.lowercase() }
                    LibrarySort.MOST_PLAYED -> basePlaylists.sortedByDescending { it.tracks.size }
                    LibrarySort.RECENT -> basePlaylists
                }
            }
            val favoriteTracksForAll = remember(uiState.tracks, uiState.favoriteIds, uiState.streamingFavorites, uiState.activeSource) {
                val localFavs = uiState.favoriteTracks
                if (uiState.activeSource == AudioSourceType.STREAMING && localFavs.isEmpty()) {
                    uiState.streamingFavorites
                } else {
                    localFavs
                }
            }
            val recentPlayedPool = remember(uiState.recentlyPlayedTracks, uiState.activeSource) {
                uiState.recentlyPlayedTracks
                    .filter { it.sourceType == uiState.activeSource }
                    .ifEmpty { uiState.recentlyPlayedTracks }
            }

            val onCreatePlaylistTrigger: () -> Unit = {
                if (uiState.activeSource == AudioSourceType.LOCAL) {
                    offlineBuilderInitialName = ""
                    showOfflinePlaylistBuilder = true
                } else {
                    showNewPlaylistSheet = true
                }
            }
            val layoutDir = androidx.compose.ui.platform.LocalLayoutDirection.current
            val endPad = contentPadding.calculateEndPadding(layoutDir)
            val header: @Composable (hasContent: Boolean) -> Unit = { hasContent ->
                LibraryHeader(
                    uiState = uiState,
                    hasContent = hasContent,
                    chips = visibleChips,
                    selectedChip = effectiveActiveFilter,
                    chipScroll = chipScroll,
                    isSearching = isInlineSearchOpen,
                    query = inlineSearchQuery,
                    endEdge = endPad,
                    onSearchingChange = { isOpen ->
                        isInlineSearchOpen = isOpen
                        if (!isOpen) inlineSearchQuery = ""
                    },
                    onQueryChange = { inlineSearchQuery = it },
                    onAdd = onCreatePlaylistTrigger,
                    onSwitchSource = onSwitchSource,
                    onSelectChip = onSelectFilterChip,
                )
            }

            if (!showLibraryContent) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item(key = "lib_header") { header(false) }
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
                val topPad = contentPadding.calculateTopPadding()
                val startPad = contentPadding.calculateStartPadding(layoutDir)
                val bottomPad = contentPadding.calculateBottomPadding()
                var prevFilterOrdinal by remember { mutableIntStateOf(effectiveActiveFilter.ordinal) }
                val tabGlidePx = remember { Animatable(0f) }
                val glideOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
                LaunchedEffect(effectiveActiveFilter) {
                    val prev = prevFilterOrdinal
                    val curr = effectiveActiveFilter.ordinal
                    if (prev != curr) {
                        prevFilterOrdinal = curr
                        val dir = if (curr > prev) 1f else -1f
                        tabGlidePx.snapTo(glideOffsetPx * dir)
                        tabGlidePx.animateTo(0f, animationSpec = MupaMotion.spatialFastSpring())
                    }
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    // v8.3.0 Zero-Blink: Header + 1 LazyColumn persisten tanpa AnimatedContent teardown/fade-out,
                    // digerakkan micro-glide draw-phase murni pada alpha 1.0f sambil menjaga tabListStates per tab!
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = startPad, end = endPad, top = topPad, bottom = 10.dp),
                    ) {
                        header(true)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clipToBounds()
                            .meltsAtTop(tabListStates.getValue(effectiveActiveFilter))
                            .graphicsLayer { translationX = tabGlidePx.value },
                    ) {
                    val tabFilter = effectiveActiveFilter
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
                        if (tabFilter != LibraryFilterChip.ALBUMS && tabFilter != LibraryFilterChip.ALL) {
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

                    val recentTracksPool = remember(uiState.tracks) {
                        uiState.tracks.sortedByDescending { it.dateAddedEpochMs }
                    }
                    val recentlyAddedEntries = remember(
                        tabFilter,
                        inlineQ,
                        sortedPlaylists,
                        uiState.savedCollections,
                        recentTracksPool,
                        stripArtistName,
                    ) {
                        if (tabFilter != LibraryFilterChip.ALL || inlineQ.isNotEmpty()) {
                            return@remember emptyList<LibraryRecentGridEntry>()
                        }
                        val combined = mutableListOf<LibraryRecentGridEntry>()
                        sortedPlaylists.take(6).forEach { pl ->
                            combined.add(LibraryRecentGridEntry.UserPlaylistEntry(pl))
                        }
                        uiState.savedCollections.take(4).forEach { col ->
                            combined.add(LibraryRecentGridEntry.SavedCollectionEntry(col))
                        }
                        val albumBuckets = recentTracksPool
                            .filter { !it.albumTitle.isNullOrBlank() }
                            .groupBy { "${it.albumTitle!!.trim().lowercase()}|${it.artistName.lowercase()}" }
                            .values
                            .map { grp ->
                                val first = grp.first()
                                LibraryRecentGridEntry.AlbumEntry(
                                    albumTitle = first.albumTitle!!.trim(),
                                    artistName = first.artistName.trim(),
                                    artworkUrl = grp.firstNotNullOfOrNull { it.artworkUrl },
                                    tracks = grp,
                                    sortTimestamp = grp.maxOfOrNull { it.dateAddedEpochMs } ?: 0L,
                                )
                            }
                            .sortedByDescending { it.sortTimestamp }
                            .take(6)
                        val coveredAlbumTrackIds = albumBuckets.flatMapTo(HashSet()) { alb ->
                            alb.tracks.map { it.id }
                        }
                        combined.addAll(albumBuckets)

                        recentTracksPool.forEachIndexed { idx, tr ->
                            if (combined.size < 16 && (tr.id !in coveredAlbumTrackIds || albumBuckets.size < 2)) {
                                val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                                combined.add(
                                    LibraryRecentGridEntry.TrackEntry(
                                        track = tr,
                                        title = disp.title,
                                        subtitle = disp.subtitle,
                                        indexInRecentPool = idx,
                                    ),
                                )
                            }
                        }
                        combined
                            .sortedWith(
                                compareByDescending<LibraryRecentGridEntry> { it.isPinned }
                                    .thenByDescending { it.sortTimestamp },
                            )
                            .take(16)
                    }

                    val allTabHasNoMatches = tabFilter == LibraryFilterChip.ALL && inlineQ.isNotEmpty() &&
                        filteredPlaylists.isEmpty() &&
                        filteredSavedPublicPlaylists.isEmpty() &&
                        filteredSavedAlbums.isEmpty() &&
                        filteredTracks.isEmpty()

                    LazyColumn(
                        state = tabListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = startPad,
                            end = endPad,
                            top = 4.dp,
                            bottom = bottomPad,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (uiState.activeSource == AudioSourceType.LOCAL && (uiState.importProgress.isRunning || !uiState.importProgress.message.isNullOrBlank())) {
                            item(key = "lib_import_status") {
                                LibraryImportStatusCard(importProgress = uiState.importProgress)
                            }
                        }

                        if (tabFilter == LibraryFilterChip.ALL && inlineQ.isEmpty()) {
                            libraryAllHybridItems(
                                uiState = uiState,
                                isGridView = isGridView,
                                stripArtistName = stripArtistName,
                                currentPlayingTrackId = currentPlayingTrackId,
                                favoriteTracks = favoriteTracksForAll,
                                playlists = sortedPlaylists,
                                savedPublicPlaylists = uiState.savedPublicPlaylists,
                                savedAlbums = uiState.savedAlbums,
                                derivedAlbums = albumGroups,
                                recentPlayedTracks = recentPlayedPool,
                                recentAddedTracks = recentTracksPool,
                                recentlyAddedEntries = recentlyAddedEntries,
                                sortHead = sortHead,
                                onSelectFilterChip = onSelectFilterChip,
                                onOpenCategory = onOpenCategory,
                                onOpenPage = page::open,
                                onAddTracksToPlaylistClick = { showAddTracksPickerForPlaylistId = it },
                                onCreatePlaylistClick = onCreatePlaylistTrigger,
                                onPlayTrack = onPlayTrack,
                                onTrackMore = { contextTrack = it },
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                            )
                        }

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
                                onToggleDownloadsPaused = onToggleDownloadsPaused,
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
                                onSort = { showSortSheet = true },
                                onOpenOfflineArtist = { openOfflineArtist = it },
                                onOpenPlaylist = page::open,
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

                        if (tabFilter == LibraryFilterChip.PLAYLISTS && inlineQ.isEmpty()) {
                            librarySmartPlaylistItems(
                                playlists = smartPlaylists,
                                onOpen = page::open,
                                onCreate = {
                                    smartBeingEdited = null
                                    showSmartEditor = true
                                },
                            )
                        }

                        libraryPinnedAndPlaylistsItems(
                            tabFilter = tabFilter,
                            isGridView = isGridView,
                            inlineQ = inlineQ,
                            activeInlineQuery = activeInlineQuery,
                            allTabHasNoMatches = allTabHasNoMatches,
                            filteredPlaylists = filteredPlaylists,
                            filteredSavedPublicPlaylists = filteredSavedPublicPlaylists,
                            sortHead = sortHead,
                            onOpenPage = page::open,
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
                                isFiltered = uiState.favoritesOnlyInList,
                                sortHead = sortHead,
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
                            sortHead = sortHead,
                            onOpenPage = page::open,
                            onClearInlineSearch = { inlineSearchQuery = "" },
                            onPlayTrack = onPlayTrack,
                            onPlayShuffled = onPlayShuffled,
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
    }
}
