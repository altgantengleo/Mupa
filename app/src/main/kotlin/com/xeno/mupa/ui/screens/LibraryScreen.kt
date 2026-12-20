package com.xeno.mupa.ui.screens

import android.net.Uri
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.xeno.mupa.data.offline.OfflineArtistBucket
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.offline.OfflineArtistOriginFilter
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

    val allKnownPlaylists = remember(uiState.userPlaylists, uiState.streamingPlaylists) {
        (uiState.userPlaylists + uiState.streamingPlaylists).distinctBy { it.id }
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
            removeLabel = if (activePl != null) "Hapus dari ${activePl.name}" else "Hapus dari pustaka lokal",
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

    // Sheet Detail Folder Lokal (Lagu | Artis di dalam folder tersebut) — Mupa v5.0.0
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

    // Sheet Pembuat Playlist Khusus Offline (Unduhan + Folder Lokal dalam 1 tempat) — v5.7.0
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
            MupaMotion.hierarchicalContentTransform(forward = openingDetail)
        },
        label = "library_category_transition",
        modifier = modifier.fillMaxSize(),
    ) { (openCategory, activePlaylistId) ->
        val activePlaylist = activePlaylistId?.let { id -> allKnownPlaylists.firstOrNull { it.id == id } }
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
                            onSwipePlayNext = { onPlayNext(tr) },
                            onSwipeAddToQueue = { onAddToQueue(tr) },
                        )
                    }
                }
            }
        }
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
            val layoutDir = LocalLayoutDirection.current
            val topPad = contentPadding.calculateTopPadding()
            val startPad = contentPadding.calculateStartPadding(layoutDir)
            val endPad = contentPadding.calculateEndPadding(layoutDir)
            val bottomPad = contentPadding.calculateBottomPadding()
            val isOled = com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance.current.isOledMode
            val pinnedBg = if (isOled) Color.Black else MaterialTheme.colorScheme.background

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
            val sortedPlaylists = remember(uiState.userPlaylists, uiState.sort) {
                when (uiState.sort) {
                    LibrarySort.TITLE_ASC, LibrarySort.ARTIST -> uiState.userPlaylists.sortedBy { it.name.lowercase() }
                    LibrarySort.MOST_PLAYED -> uiState.userPlaylists.sortedByDescending { it.tracks.size }
                    LibrarySort.RECENT -> uiState.userPlaylists
                }
            }
            val recentPool = remember(uiState.recentlyPlayedTracks, uiState.tracks, uiState.activeSource) {
                val playedForSource = uiState.recentlyPlayedTracks.filter { it.sourceType == uiState.activeSource }
                playedForSource.ifEmpty { uiState.tracks.sortedByDescending { it.dateAddedEpochMs }.take(30) }
            }
            val cachedFavoriteTracks = remember(uiState.tracks) {
                uiState.tracks.filter { it.isFavorite }
            }
            val hasRecentPlayed = remember(uiState.recentlyPlayedTracks, uiState.activeSource) {
                uiState.recentlyPlayedTracks.any { it.sourceType == uiState.activeSource }
            }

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

            var isActiveTabScrolled by remember { mutableStateOf(false) }
            val showHeaderScrim = isActiveTabScrolled || isInlineSearchOpen
            val headerScrimAlpha by animateFloatAsState(
                targetValue = if (showHeaderScrim) 0.94f else 0f,
                animationSpec = MupaMotion.standardTween(180),
                label = "lib_pinned_scrim_alpha",
            )
            val dividerAlpha by animateFloatAsState(
                targetValue = if (isActiveTabScrolled) 0.24f else 0f,
                animationSpec = MupaMotion.standardTween(160),
                label = "lib_pinned_divider_alpha",
            )
            val density = LocalDensity.current
            var headerHeightPx by remember { mutableIntStateOf(0) }
            val measuredHeaderTopDp = if (headerHeightPx > 0) {
                with(density) { headerHeightPx.toDp() }
            } else {
                topPad + 114.dp
            }
            val searchFocusRequester = remember { FocusRequester() }
            LaunchedEffect(isInlineSearchOpen) {
                if (isInlineSearchOpen) {
                    runCatching { searchFocusRequester.requestFocus() }
                }
            }

            val listContentPadding = PaddingValues(
                start = startPad,
                end = endPad,
                top = measuredHeaderTopDp + 4.dp,
                bottom = bottomPad,
            )

            Box(modifier = Modifier.fillMaxSize()) {
                if (!showLibraryContent) {
                    val emptyScrolled by remember(listState) {
                        derivedStateOf {
                            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
                        }
                    }
                    LaunchedEffect(emptyScrolled) {
                        isActiveTabScrolled = emptyScrolled
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listContentPadding,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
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
                            else -> {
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
                        val tabListState = rememberLazyListState()
                        val tabScrolled by remember(tabListState) {
                            derivedStateOf {
                                tabListState.firstVisibleItemIndex > 0 || tabListState.firstVisibleItemScrollOffset > 8
                            }
                        }
                        LaunchedEffect(tabScrolled, tabFilter, effectiveActiveFilter) {
                            if (tabFilter == effectiveActiveFilter) {
                                isActiveTabScrolled = tabScrolled
                            }
                        }
                        LaunchedEffect(scrollToTopSignal) {
                            if (scrollToTopSignal > 0 && tabFilter == effectiveActiveFilter &&
                                (tabListState.firstVisibleItemIndex > 0 || tabListState.firstVisibleItemScrollOffset > 0)
                            ) {
                                tabListState.mupaSmoothScrollToTop()
                            }
                        }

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
                                    Triple(
                                        first.albumTitle!!.trim(),
                                        first.artistName.trim(),
                                        grp,
                                    )
                                }
                                .filter { (albumTitle, artistName, grp) ->
                                    inlineQ.isEmpty() ||
                                        albumTitle.lowercase().contains(inlineQ) ||
                                        artistName.lowercase().contains(inlineQ) ||
                                        grp.any { it.title.lowercase().contains(inlineQ) }
                                }
                            when (uiState.sort) {
                                LibrarySort.TITLE_ASC -> rawAlbums.sortedBy { it.first.lowercase() }
                                LibrarySort.ARTIST -> rawAlbums.sortedWith(compareBy<Triple<String, String, List<Track>>> { it.second.lowercase() }.thenBy { it.first.lowercase() })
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
                        val covers = uiState.tracks.mapNotNull { it.artworkUrl }.distinct()
                        val recentCovers = recentPool.mapNotNull { it.artworkUrl }.distinct()

                        LazyColumn(
                            state = tabListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = listContentPadding,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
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
                            run {
                // 2. Pinned Hero Row (Favorit Hero harmonis mengikuti Tema + Baru Diputar/Ditambahkan) saat filter Semua tanpa pencarian
                if (tabFilter == LibraryFilterChip.ALL && inlineQ.isEmpty()) {
                    item(key = "lib_pinned_hero_row") {
                        val libAppearance = com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance.current
                        val favHeroSpec = libAppearance.themePreset.paletteSpec()
                        val favHeroGradient = when {
                            libAppearance.isOledMode -> listOf(Color(0xFF15151C), Color(0xFF0A0A0E))
                            libAppearance.themePreset == com.xeno.mupa.core.model.MupaThemePreset.AMBER ->
                                listOf(Color(0xFFA63A27), Color(0xFF5E221D), Color(0xFF28161A))
                            else ->
                                listOf(favHeroSpec.previewBgMid, favHeroSpec.previewBgStart, favHeroSpec.previewBgEnd)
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
                                        text = "${cachedFavoriteTracks.size} lagu tersimpan",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MupaPalette.LogoCream.copy(alpha = 0.82f),
                                    )
                                }
                                if (cachedFavoriteTracks.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MupaPalette.LogoCream)
                                            .clickable { onPlayTrack(cachedFavoriteTracks, 0) },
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
                                text = when (tabFilter) {
                                    LibraryFilterChip.ALL -> if (inlineQ.isNotEmpty()) "Hasil untuk \"$activeInlineQuery\"" else "Koleksimu"
                                    LibraryFilterChip.DOWNLOADS -> "Unduhan Offline (${uiState.offlineTracks.size})"
                                    LibraryFilterChip.FOLDERS -> "Folder Perangkat (${uiState.connectedFolders.size})"
                                    LibraryFilterChip.PLAYLISTS -> "Playlist (${filteredPlaylists.size + filteredSavedPublicPlaylists.size})"
                                    LibraryFilterChip.ARTISTS -> "Artis (${if (uiState.activeSource == AudioSourceType.LOCAL) offlineOriginArtistBuckets.size else artistGroups.size})"
                                    LibraryFilterChip.ALBUMS -> "Album (${albumGroups.size + filteredSavedAlbums.size})"
                                    LibraryFilterChip.SONGS -> "Semua Lagu (${filteredTracks.size})"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                            MupaFilterChip(
                                label = "Urutkan",
                                selected = uiState.favoritesOnlyInList,
                                leadingIcon = Icons.Rounded.Tune,
                                onClick = { showFilterSheet = true },
                            )
                        }
                    }
                }

                // 3B. Pusat Unduhan Offline Pro (v5.0.0: Switch Lagu | Artis + Auto-Lirik Sinkron + Backfill Lirik)
                if (tabFilter == LibraryFilterChip.DOWNLOADS) {
                    val mbText = String.format(java.util.Locale.US, "%.1f MB", uiState.offlineTotalBytes / (1024.0 * 1024.0))
                    val totalDurMs = uiState.offlineTracks.sumOf { it.durationMs.coerceAtLeast(0L) }
                    val totalDurMins = (totalDurMs / 60_000L).toInt()
                    val downloadedLyricsCount = uiState.offlineTracks.count { it.id in uiState.offlineLyricsTrackIds }
                    val lyricEligibleOfflineTracks = uiState.offlineTracks.filterNot {
                        com.xeno.mupa.data.lyrics.LyricsRepository.isNoLyricsTrack(it.title, it.artistName)
                    }
                    val missingLyricsCount = lyricEligibleOfflineTracks.count { it.id !in uiState.offlineLyricsTrackIds }
                    val filteredOffline = run {
                        val q = effectiveOfflineQ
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
                                            text = buildString {
                                                append("$mbText terpakai")
                                                if (downloadedLyricsCount > 0) append(" · $downloadedLyricsCount berlirik")
                                                if (totalDurMins > 0) append(" · $totalDurMins mnt")
                                            },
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MupaSecondaryButton(
                                        text = "Unduh Massal",
                                        icon = Icons.Rounded.DownloadForOffline,
                                        onClick = { showMultiDownloadSheet = true },
                                        modifier = Modifier.weight(1f),
                                    )
                                    MupaSecondaryButton(
                                        text = "Playlist Offline",
                                        icon = Icons.Rounded.Add,
                                        onClick = {
                                            offlineBuilderInitialName = ""
                                            showOfflinePlaylistBuilder = true
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                // v5.0.0: Tombol 1-ketuk lengkapi lirik offline untuk lagu unduhan lama yang belum punya lirik
                                val backfill = uiState.lyricsBackfillProgress
                                if (backfill != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = "Mengunduh lirik offline ${backfill.first}/${backfill.second}...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else if (missingLyricsCount > 0) {
                                    Row(
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.32f),
                                                MupaRadii.Pill,
                                            )
                                            .clickable { onDownloadMissingOfflineLyrics(lyricEligibleOfflineTracks) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lyrics,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Lengkapi $missingLyricsCount lirik",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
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

                        // Kotak Cari Instan di dalam Unduhan Offline (disembunyikan saat pencarian header inline aktif)
                        if (uiState.offlineTracks.size >= 4 && !isInlineSearchOpen) {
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

                        // v5.8.0 + v6.1.0 Fix: gabungkan playlist Lokal & Streaming agar playlist yang berisi lagu unduhan TETAP tampil di Mode Ponsel maupun Awan!
                        val qPl = effectiveOfflineQ
                        val downloadPlaylists = allKnownPlaylists
                            .filter { pl ->
                                val isOfflineOrHasDownloaded = pl.sourceType == AudioSourceType.LOCAL ||
                                    pl.tracks.any { it.id in uiState.offlineTrackIds }
                                val matchesQ = qPl.isEmpty() || pl.name.lowercase().contains(qPl)
                                isOfflineOrHasDownloaded && matchesQ
                            }
                        if (uiState.offlineTracks.isNotEmpty() || downloadPlaylists.isNotEmpty()) {
                            item(key = "lib_downloads_subtabs") {
                                MupaSegmentedTabs(
                                    items = listOf(
                                        "Lagu (${filteredOffline.size})",
                                        "Artis (${downloadArtistBuckets.size})",
                                        "Playlist (${downloadPlaylists.size})",
                                    ),
                                    selectedIndex = downloadsSubTab.coerceIn(0, 2),
                                    onSelect = { downloadsSubTab = it },
                                    minimal = true,
                                )
                            }
                        }

                        if (downloadsSubTab == 2) {
                            item(key = "lib_downloads_create_playlist_btn") {
                                MupaSecondaryButton(
                                    text = "Buat Playlist Offline Manual",
                                    icon = Icons.Rounded.Add,
                                    onClick = {
                                        offlineBuilderInitialName = ""
                                        showOfflinePlaylistBuilder = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (downloadPlaylists.isEmpty()) {
                                item(key = "lib_downloads_playlists_empty") {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        com.xeno.mupa.ui.components.MupaPoppingMascot(
                                            pose = com.xeno.mupa.ui.components.MiyuPose.CHIBI_BOX,
                                            size = 118.dp,
                                        )
                                        MupaEmptyState(
                                            icon = Icons.Rounded.LibraryMusic,
                                            title = "Belum ada playlist unduhan",
                                            subtitle = "Susun sendiri playlist offline manual dari lagu unduhan & folder lokalmu di sini.",
                                        )
                                    }
                                }
                            } else {
                                items(
                                    items = downloadPlaylists,
                                    key = { "dl_pl_${it.id}" },
                                ) { pl ->
                                    val offlineReadyTracks = pl.tracks.filter {
                                        it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds
                                    }
                                    val readyCount = offlineReadyTracks.size
                                    val totalCount = pl.tracks.size
                                    val coverUrl = pl.customCoverPath
                                        ?: pl.tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MupaRadii.ArtworkMedium)
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .clickable { openPlaylistId = pl.id }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        MupaArtworkBox(
                                            artworkUrl = coverUrl,
                                            contentDescription = pl.name,
                                            size = 50.dp,
                                            shape = MupaRadii.ArtworkSmall,
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = pl.name,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = when {
                                                    totalCount == 0 -> "Playlist kosong"
                                                    readyCount == totalCount -> "$totalCount lagu · 100% Siap Offline"
                                                    else -> "$totalCount lagu · $readyCount/$totalCount siap offline"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (totalCount > 0 && readyCount == totalCount) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (offlineReadyTracks.isNotEmpty()) {
                                            IconButton(
                                                onClick = { onPlayTrack(offlineReadyTracks, 0) },
                                                modifier = Modifier.size(36.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = "Putar playlist",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (downloadsSubTab == 1) {
                            if (downloadArtistBuckets.isEmpty()) {
                                item(key = "lib_downloads_artists_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Person,
                                        title = "Belum ada artis unduhan",
                                        subtitle = "Unduh lagu agar daftar artis unduhan tampil di sini.",
                                    )
                                }
                            } else {
                                items(
                                    items = downloadArtistBuckets,
                                    key = { "dl_art_${it.artist.id}" },
                                ) { bucket ->
                                    val artMb = String.format(java.util.Locale.US, "%.1f MB", bucket.totalBytes / (1024.0 * 1024.0))
                                    OfflineArtistRowItem(
                                        bucket = bucket,
                                        subtitle = buildString {
                                            append("${bucket.tracks.size} lagu unduhan")
                                            if (bucket.lyricsCount > 0) append(" · ${bucket.lyricsCount} berlirik")
                                            if (bucket.totalBytes > 0L) append(" · $artMb")
                                        },
                                        onClick = { openOfflineArtist = bucket.artist to bucket.tracks },
                                    )
                                }
                            }
                        } else {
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
                                val lyrLabel = if (tr.id in uiState.offlineLyricsTrackIds) "Lirik · " else ""
                                MupaTrackRow(
                                    title = disp.title,
                                    subtitle = "${sizeLabel}${lyrLabel}Offline · ${disp.subtitle}",
                                    durationText = disp.durationText,
                                    artworkUrl = tr.artworkUrl,
                                    isPlaying = tr.id == currentPlayingTrackId,
                                    onClick = { onPlayTrack(filteredOffline, idx) },
                                    onMoreClick = { contextTrack = tr },
                                    onSwipePlayNext = { onPlayNext(tr) },
                                    onSwipeAddToQueue = { onAddToQueue(tr) },
                                )
                            }
                        }
                    }
                }

                // 3B2. Jelajah Folder Lokal dengan Daftar Artis di Dalam Tiap Folder (Mupa v5.0.0)
                if (tabFilter == LibraryFilterChip.FOLDERS) {
                    val folderEntries = buildList {
                        uiState.connectedFolders.forEach { folder ->
                            val trks = uiState.localTracksByFolder[folder.treeUriString].orEmpty()
                            add(Triple(folder.treeUriString, folder.displayName, trks))
                        }
                        val singleTracks = uiState.localTracksByFolder[OfflineArtistGrouping.SINGLE_IMPORTS_FOLDER_KEY].orEmpty()
                        if (singleTracks.isNotEmpty()) {
                            add(Triple(OfflineArtistGrouping.SINGLE_IMPORTS_FOLDER_KEY, "Impor Satuan", singleTracks))
                        }
                    }.filter { (_, folderName, folderTracks) ->
                        inlineQ.isEmpty() ||
                            folderName.lowercase().contains(inlineQ) ||
                            folderTracks.any {
                                it.title.lowercase().contains(inlineQ) ||
                                    it.artistName.lowercase().contains(inlineQ)
                            }
                    }

                    item(key = "lib_folders_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MupaPrimaryButton(
                                text = "Impor Folder",
                                icon = Icons.Rounded.CreateNewFolder,
                                onClick = onImportLocalFolder,
                                modifier = Modifier.weight(1f),
                            )
                            MupaSecondaryButton(
                                text = "Pindai Ulang",
                                icon = Icons.Rounded.Refresh,
                                onClick = onRescanFolders,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (folderEntries.isEmpty()) {
                        item(key = "lib_folders_empty") {
                            if (inlineQ.isNotEmpty()) {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Folder tidak ditemukan",
                                    subtitle = "Tidak ada folder yang cocok dengan \"$activeInlineQuery\".",
                                    actionLabel = "Hapus pencarian",
                                    onAction = { inlineSearchQuery = "" },
                                )
                            } else {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Folder,
                                    title = "Belum ada folder lokal",
                                    subtitle = "Pilih folder musik di perangkatmu untuk langsung melihat daftar lagu & artis di dalamnya.",
                                    actionLabel = "Impor Folder",
                                    onAction = onImportLocalFolder,
                                )
                            }
                        }
                    } else {
                        items(
                            items = folderEntries,
                            key = { "lib_folder_${it.first}" },
                        ) { (_, folderName, folderTracks) ->
                            val folderArtists = remember(folderTracks) {
                                OfflineArtistGrouping.groupArtists(folderTracks)
                            }
                            val folderLyricsCount = folderTracks.count { it.id in uiState.offlineLyricsTrackIds }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkMedium)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), MupaRadii.ArtworkMedium)
                                    .clickable { openFolderDetail = folderName to folderTracks }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(MupaRadii.ArtworkSmall)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = folderName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = buildString {
                                            append("${folderTracks.size} lagu · ${folderArtists.size} artis")
                                            if (folderLyricsCount > 0) append(" · $folderLyricsCount berlirik")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (folderTracks.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onPlayTrack(folderTracks, 0) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Putar folder",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3C. Disematkan / Pinned Strip (maks 4 Album/Playlist favorit di puncak Pustaka ala Spotify)
                val pinnedPlaylists = filteredPinnedPlaylists
                val pinnedCollections = filteredPinnedCollections
                if (tabFilter == LibraryFilterChip.ALL && (pinnedPlaylists.isNotEmpty() || pinnedCollections.isNotEmpty())) {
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
                val allTabHasNoMatches = tabFilter == LibraryFilterChip.ALL && inlineQ.isNotEmpty() &&
                    filteredPinnedPlaylists.isEmpty() &&
                    filteredPinnedCollections.isEmpty() &&
                    filteredPlaylists.isEmpty() &&
                    filteredSavedPublicPlaylists.isEmpty() &&
                    filteredSavedAlbums.isEmpty() &&
                    filteredTracks.isEmpty()
                if (allTabHasNoMatches) {
                    item(key = "lib_all_search_empty") {
                        MupaEmptyState(
                            icon = Icons.Rounded.Search,
                            title = "Tidak ada hasil di Pustaka",
                            subtitle = "Tidak ditemukan playlist, album, atau lagu yang cocok dengan \"$activeInlineQuery\".",
                            actionLabel = "Hapus pencarian",
                            onAction = { inlineSearchQuery = "" },
                        )
                    }
                }
                if (!allTabHasNoMatches && (tabFilter == LibraryFilterChip.ALL || tabFilter == LibraryFilterChip.PLAYLISTS)) {
                    if (filteredPlaylists.isEmpty() && filteredSavedPublicPlaylists.isEmpty() && tabFilter == LibraryFilterChip.PLAYLISTS) {
                        item(key = "lib_playlists_empty") {
                            if (inlineQ.isNotEmpty()) {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Playlist tidak ditemukan",
                                    subtitle = "Tidak ada playlist yang cocok dengan \"$activeInlineQuery\".",
                                    actionLabel = "Hapus pencarian",
                                    onAction = { inlineSearchQuery = "" },
                                )
                            } else {
                                MupaEmptyState(
                                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    title = "Belum ada playlist",
                                    subtitle = "Ketuk tombol + di kanan atas untuk membuat playlist pertamamu, atau simpan Playlist Publik dari Cari.",
                                    actionLabel = "Buat Playlist",
                                    onAction = {
                                        if (uiState.activeSource == AudioSourceType.LOCAL) {
                                            offlineBuilderInitialName = ""
                                            showOfflinePlaylistBuilder = true
                                        } else {
                                            showNewPlaylistDialog = true
                                        }
                                    },
                                )
                            }
                        }
                    } else {
                        if (filteredPlaylists.isNotEmpty()) {
                            items(
                                items = filteredPlaylists.sortedByDescending { it.isPinned },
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
                        if (filteredSavedPublicPlaylists.isNotEmpty()) {
                            items(
                                items = filteredSavedPublicPlaylists.sortedByDescending { it.isPinned },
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

                // 5. Artis di Koleksi (di Mode Offline: filter Semua | Unduhan | Folder + badge sumber!)
                if (tabFilter == LibraryFilterChip.ARTISTS) {
                    val originBuckets = offlineOriginArtistBuckets
                    if (uiState.activeSource == AudioSourceType.LOCAL) {

                        item(key = "lib_offline_artist_origin_filter") {
                            MupaSegmentedTabs(
                                items = OfflineArtistOriginFilter.entries.map { it.label },
                                selectedIndex = offlineArtistOrigin.ordinal,
                                onSelect = { idx ->
                                    OfflineArtistOriginFilter.entries.getOrNull(idx)?.let { offlineArtistOrigin = it }
                                },
                                minimal = true,
                            )
                        }

                        if (originBuckets.isEmpty()) {
                            item(key = "lib_offline_artists_empty") {
                                if (inlineQ.isNotEmpty()) {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Search,
                                        title = "Artis tidak ditemukan",
                                        subtitle = "Tidak ada artis yang cocok dengan \"$activeInlineQuery\".",
                                        actionLabel = "Hapus pencarian",
                                        onAction = { inlineSearchQuery = "" },
                                    )
                                } else {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Person,
                                        title = "Belum ada artis di kategori ini",
                                        subtitle = when (offlineArtistOrigin) {
                                            OfflineArtistOriginFilter.DOWNLOADS -> "Unduh lagu terlebih dahulu untuk melihat daftar artis unduhan."
                                            OfflineArtistOriginFilter.FOLDERS -> "Impor folder atau file audio lokal untuk melihat daftar artis folder."
                                            OfflineArtistOriginFilter.ALL -> "Artis dari unduhan & folder lokalmu akan tampil di sini."
                                        },
                                    )
                                }
                            }
                        } else if (isGridView) {
                            items(
                                items = originBuckets.chunked(3),
                                key = { row -> "off_art_grid_${row.first().artist.id}" },
                            ) { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    row.forEach { bucket ->
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(MupaRadii.ArtworkMedium)
                                                .clickable { openOfflineArtist = bucket.artist to bucket.tracks }
                                                .padding(vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            MupaArtworkBox(
                                                artworkUrl = bucket.artist.artworkUrl,
                                                contentDescription = bucket.artist.name,
                                                size = 82.dp,
                                                shape = CircleShape,
                                                iconSize = 26.dp,
                                            )
                                            Text(
                                                text = bucket.artist.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                            Text(
                                                text = "${bucket.tracks.size} lagu · ${bucket.sourceBadge}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                                }
                            }
                        } else {
                            items(
                                items = originBuckets,
                                key = { "off_art_row_${it.artist.id}" },
                            ) { bucket ->
                                OfflineArtistRowItem(
                                    bucket = bucket,
                                    subtitle = buildString {
                                        append("${bucket.tracks.size} lagu · ${bucket.sourceBadge}")
                                        if (bucket.lyricsCount > 0) append(" · ${bucket.lyricsCount} berlirik")
                                    },
                                    onClick = { openOfflineArtist = bucket.artist to bucket.tracks },
                                )
                            }
                        }
                    } else if (artistGroups.isEmpty()) {
                        item(key = "lib_artists_empty") {
                            if (inlineQ.isNotEmpty()) {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Artis tidak ditemukan",
                                    subtitle = "Tidak ada artis yang cocok dengan \"$activeInlineQuery\".",
                                    actionLabel = "Hapus pencarian",
                                    onAction = { inlineSearchQuery = "" },
                                )
                            } else {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Person,
                                    title = "Belum ada artis",
                                    subtitle = "Artis dari lagumu akan tampil di sini.",
                                )
                            }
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
                if (!allTabHasNoMatches && tabFilter == LibraryFilterChip.ALL && filteredSavedAlbums.isNotEmpty()) {
                    items(
                        items = filteredSavedAlbums.sortedByDescending { it.isPinned },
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
                if (tabFilter == LibraryFilterChip.ALBUMS) {
                    if (filteredSavedAlbums.isNotEmpty()) {
                        items(
                            items = filteredSavedAlbums.sortedByDescending { it.isPinned },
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
                    if (albumGroups.isEmpty() && filteredSavedAlbums.isEmpty()) {
                        item(key = "lib_albums_empty") {
                            if (inlineQ.isNotEmpty()) {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Album tidak ditemukan",
                                    subtitle = "Tidak ada album yang cocok dengan \"$activeInlineQuery\".",
                                    actionLabel = "Hapus pencarian",
                                    onAction = { inlineSearchQuery = "" },
                                )
                            } else {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Album,
                                    title = "Belum ada album",
                                    subtitle = "Album dari koleksi lagumu akan tampil di sini.",
                                )
                            }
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
                if (!allTabHasNoMatches && (tabFilter == LibraryFilterChip.ALL || tabFilter == LibraryFilterChip.SONGS)) {
                    if (tabFilter == LibraryFilterChip.ALL && filteredTracks.isNotEmpty()) {
                        item(key = "lib_songs_subhead") {
                            MupaSectionHeader(
                                title = "Lagu di Pustaka",
                                subtitle = "${filteredTracks.size} lagu siap diputar",
                                actionText = if (filteredTracks.size > 10 && inlineQ.isEmpty()) "Lihat semua" else null,
                                onActionClick = if (filteredTracks.size > 10 && inlineQ.isEmpty()) {
                                    { onOpenCategory(LibraryTileCategory.SONGS) }
                                } else {
                                    null
                                },
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    val displayTracks = if (tabFilter == LibraryFilterChip.ALL) filteredTracks.take(12) else filteredTracks
                    if (displayTracks.isEmpty()) {
                        if (inlineQ.isNotEmpty() || tabFilter == LibraryFilterChip.SONGS) {
                            item(key = "lib_songs_empty") {
                                if (inlineQ.isNotEmpty()) {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Search,
                                        title = "Lagu tidak ditemukan",
                                        subtitle = "Tidak ada lagu yang cocok dengan \"$activeInlineQuery\".",
                                        actionLabel = "Hapus pencarian",
                                        onAction = { inlineSearchQuery = "" },
                                    )
                                } else {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.MusicNote,
                                        title = "Belum ada lagu",
                                        subtitle = "Lagu yang kamu favoritkan atau impor akan muncul di sini.",
                                    )
                                }
                            }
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
                                onClick = { onPlayTrack(filteredTracks, index) },
                                onMoreClick = { contextTrack = track },
                                onSwipePlayNext = { onPlayNext(track) },
                                onSwipeAddToQueue = { onAddToQueue(track) },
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

                // Header sticky/pinned overlay: transparan saat di puncak (tanpa seam memotong aura UD!),
                // memudar mulus menjadi scrim gelap + divider tipis hanya ketika daftar di-scroll.
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to pinnedBg.copy(alpha = headerScrimAlpha),
                                0.86f to pinnedBg.copy(alpha = headerScrimAlpha * 0.92f),
                                1f to pinnedBg.copy(alpha = headerScrimAlpha * 0.72f),
                            ),
                        )
                        .onSizeChanged { headerHeightPx = it.height },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = startPad,
                                end = endPad,
                                top = topPad,
                                bottom = 10.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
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
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isInlineSearchOpen) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                        )
                                        .border(
                                            1.dp,
                                            if (isInlineSearchOpen) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            CircleShape,
                                        )
                                        .clickable {
                                            if (isInlineSearchOpen) {
                                                isInlineSearchOpen = false
                                                inlineSearchQuery = ""
                                            } else {
                                                isInlineSearchOpen = true
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = if (isInlineSearchOpen) "Tutup pencarian pustaka" else "Cari di pustaka",
                                        tint = if (isInlineSearchOpen) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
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
                                            modifier = Modifier.size(18.dp).offset(x = (-0.75).dp),
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                        .clickable {
                                            if (uiState.activeSource == AudioSourceType.LOCAL) {
                                                offlineBuilderInitialName = ""
                                                showOfflinePlaylistBuilder = true
                                            } else {
                                                showNewPlaylistDialog = true
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Buat playlist baru",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                MupaSourceSwitch(
                                    activeSource = uiState.activeSource,
                                    onSwitch = onSwitchSource,
                                )
                            }
                        }

                        // Input Pencarian Inline (gaya SearchInputPill, tenang & OLED-friendly)
                        AnimatedVisibility(
                            visible = isInlineSearchOpen,
                            enter = expandVertically(
                                animationSpec = MupaMotion.emphasizedTween(240),
                                expandFrom = Alignment.Top,
                            ) + fadeIn(animationSpec = MupaMotion.standardTween(160)),
                            exit = shrinkVertically(
                                animationSpec = MupaMotion.emphasizedTween(200),
                                shrinkTowards = Alignment.Top,
                            ) + fadeOut(animationSpec = MupaMotion.standardTween(140)),
                        ) {
                            BasicTextField(
                                value = inlineSearchQuery,
                                onValueChange = { inlineSearchQuery = it },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { }),
                                decorationBox = { inner ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .clip(MupaRadii.Pill)
                                            .background(
                                                if (isOled) Color(0xFF0E0E13) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            )
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                                            .padding(start = 4.dp, end = if (inlineSearchQuery.isNotEmpty()) 4.dp else 14.dp),
                                    ) {
                                        IconButton(
                                            onClick = {
                                                isInlineSearchOpen = false
                                                inlineSearchQuery = ""
                                            },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = "Tutup pencarian",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            if (inlineSearchQuery.isEmpty()) {
                                                Text(
                                                    text = "Cari playlist, artis, album, lagu...",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            inner()
                                        }
                                        if (inlineSearchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = { inlineSearchQuery = "" },
                                                modifier = Modifier.size(36.dp),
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

                        // Baris Filter Chip pinned + trailing fade mask (tanpa potongan keras) + tombol cepat Grid/List
                        if (showLibraryContent) {
                            val folderCount = uiState.connectedFolders.size +
                                if (uiState.localTracksByFolder[OfflineArtistGrouping.SINGLE_IMPORTS_FOLDER_KEY]?.isNotEmpty() == true) 1 else 0
                            val chipLabels = visibleChips.map { chip ->
                                when (chip) {
                                    LibraryFilterChip.DOWNLOADS -> when {
                                        uiState.activeDownloads.isNotEmpty() -> "Unduhan · ↓${uiState.activeDownloads.size}"
                                        uiState.offlineTracks.isNotEmpty() -> "Unduhan (${uiState.offlineTracks.size})"
                                        else -> chip.label
                                    }
                                    LibraryFilterChip.FOLDERS -> if (folderCount > 0) "Folder ($folderCount)" else chip.label
                                    else -> chip.label
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MupaChipRow(
                                    modifier = Modifier
                                        .weight(1f)
                                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                        .drawWithContent {
                                            drawContent()
                                            val fadePx = 28.dp.toPx().coerceAtMost(size.width * 0.25f)
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    colors = listOf(Color.Black, Color.Transparent),
                                                    startX = size.width - fadePx,
                                                    endX = size.width,
                                                ),
                                                topLeft = Offset(size.width - fadePx, 0f),
                                                size = androidx.compose.ui.geometry.Size(fadePx, size.height),
                                                blendMode = BlendMode.DstIn,
                                            )
                                        },
                                ) {
                                    MupaSegmentedTabs(
                                        items = chipLabels,
                                        selectedIndex = visibleChips.indexOf(effectiveActiveFilter).coerceAtLeast(0),
                                        onSelect = { idx ->
                                            visibleChips.getOrNull(idx)?.let(onSelectFilterChip)
                                        },
                                        minimal = true,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isGridView) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                        )
                                        .border(
                                            1.dp,
                                            if (isGridView) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            CircleShape,
                                        )
                                        .clickable(onClick = onToggleGridView),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                        contentDescription = if (isGridView) "Tampilan daftar" else "Tampilan grid",
                                        tint = if (isGridView) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = dividerAlpha),
                    )
                }
            }
        }
    }
}

