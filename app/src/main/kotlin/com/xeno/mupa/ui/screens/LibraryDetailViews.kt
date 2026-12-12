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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.PlaylistAdd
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.xeno.mupa.data.offline.OfflineArtistBucket
import com.xeno.mupa.data.offline.OfflineArtistGrouping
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
 * Tile Pustaka kategori kompak bergaya Mupa Calm (perbaikan N6):
 * - Tinggi kompak 92dp, angka krem tabular.
 * - Saat count == 0: tampilkan ikon kategori tenang, BUKAN kolase sampul lagu palsu.
 */
@Composable
internal fun LibraryOverviewTile(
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryCategoryDetailList(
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
    onRemoveFavoritesBatch: (Set<String>) -> Unit = {},
    onAddTracksToPlaylist: (String, List<Track>) -> Unit = { _, _ -> },
    onDownloadTracks: (List<Track>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val allTracks = uiState.tracksForOpenCategory()
    val isFavorites = category == LibraryTileCategory.FAVORITES
    var searchQuery by remember(category) { mutableStateOf("") }
    var selectionMode by remember(category) { mutableStateOf(false) }
    var selectedIds by remember(category) { mutableStateOf<Set<String>>(emptySet()) }
    var showConfirmUnfavoriteDialog by remember { mutableStateOf(false) }
    var showAddSelectedToPlaylistDialog by remember { mutableStateOf(false) }

    val tracks = remember(allTracks, searchQuery, isFavorites) {
        val q = searchQuery.trim().lowercase()
        if (!isFavorites || q.isEmpty()) allTracks
        else allTracks.filter {
            it.title.lowercase().contains(q) || it.artistName.lowercase().contains(q)
        }
    }
    val selectedTracks = remember(tracks, selectedIds) {
        tracks.filter { it.id in selectedIds }
    }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
    }

    if (showConfirmUnfavoriteDialog && selectedIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showConfirmUnfavoriteDialog = false },
            title = { Text("Hapus ${selectedIds.size} lagu dari Favorit?") },
            text = { Text("Lagu yang dipilih akan dihapus dari daftar Favoritmu. File audio tidak ikut terhapus.") },
            confirmButton = {
                MupaTextButton(
                    text = "Hapus Favorit",
                    accent = true,
                    onClick = {
                        onRemoveFavoritesBatch(selectedIds)
                        selectedIds = emptySet()
                        selectionMode = false
                        showConfirmUnfavoriteDialog = false
                    },
                )
            },
            dismissButton = {
                MupaTextButton(
                    text = "Batal",
                    onClick = { showConfirmUnfavoriteDialog = false },
                )
            },
        )
    }

    if (showAddSelectedToPlaylistDialog && selectedTracks.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showAddSelectedToPlaylistDialog = false },
            title = { Text("Masukkan ${selectedTracks.size} lagu ke Playlist") },
            text = {
                if (uiState.userPlaylists.isEmpty()) {
                    Text("Belum ada playlist. Buat playlist dulu di halaman Pustaka.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.userPlaylists.take(12).forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkSmall)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable {
                                        onAddTracksToPlaylist(pl.id, selectedTracks)
                                        selectedIds = emptySet()
                                        selectionMode = false
                                        showAddSelectedToPlaylistDialog = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${pl.tracks.size} lagu",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                MupaTextButton(
                    text = "Tutup",
                    onClick = { showAddSelectedToPlaylistDialog = false },
                )
            },
        )
    }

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
                    IconButton(
                        onClick = {
                            if (selectionMode) {
                                selectionMode = false
                                selectedIds = emptySet()
                            } else {
                                onBack()
                            }
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = if (selectionMode) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (selectionMode) "Keluar mode pilih" else "Kembali ke Pustaka",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Column {
                        Text(
                            text = if (selectionMode) "${selectedIds.size} dipilih" else category.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (selectionMode) {
                                "Ketuk lagu untuk memilih / batal"
                            } else {
                                "${tracks.size} lagu · ${uiState.sort.label}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (selectionMode) {
                        val allSelected = tracks.isNotEmpty() && tracks.all { it.id in selectedIds }
                        MupaTextButton(
                            text = if (allSelected) "Batal Semua" else "Pilih Semua",
                            accent = true,
                            onClick = {
                                selectedIds = if (allSelected) emptySet() else tracks.mapTo(HashSet()) { it.id }
                            },
                        )
                    } else {
                        if (tracks.isNotEmpty()) {
                            IconButton(
                                onClick = { onPlayTrack(tracks, 0) },
                                modifier = Modifier.size(40.dp),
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
                                    .size(40.dp)
                                    .testTag("library_shuffle_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Acak ${category.label}",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (isFavorites && allTracks.isNotEmpty()) {
                            MupaSecondaryButton(
                                text = "Pilih",
                                icon = Icons.Rounded.Check,
                                onClick = { selectionMode = true },
                            )
                        } else {
                            MupaSecondaryButton(
                                text = "Urutkan",
                                icon = Icons.Rounded.Tune,
                                onClick = onOpenFilter,
                            )
                        }
                    }
                }
            }
        }

        // Bilah Aksi Multi-Select Favorit (v5.8.0: Multi-Unfavorite, Tambah ke Playlist, Unduh, Putar)
        if (isFavorites && selectionMode) {
            item(key = "fav_multi_action_bar") {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "act_unfav") {
                        MupaSecondaryButton(
                            text = "Hapus Favorit (${selectedIds.size})",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = { if (selectedIds.isNotEmpty()) showConfirmUnfavoriteDialog = true },
                        )
                    }
                    item(key = "act_playlist") {
                        MupaSecondaryButton(
                            text = "Ke Playlist",
                            icon = Icons.Rounded.PlaylistAdd,
                            onClick = { if (selectedTracks.isNotEmpty()) showAddSelectedToPlaylistDialog = true },
                        )
                    }
                    if (uiState.activeSource == AudioSourceType.STREAMING) {
                        item(key = "act_download") {
                            MupaSecondaryButton(
                                text = "Unduh",
                                icon = Icons.Rounded.DownloadForOffline,
                                onClick = {
                                    if (selectedTracks.isNotEmpty()) {
                                        onDownloadTracks(selectedTracks)
                                        selectedIds = emptySet()
                                        selectionMode = false
                                    }
                                },
                            )
                        }
                    }
                    item(key = "act_play") {
                        MupaPrimaryButton(
                            text = "Putar",
                            icon = Icons.Rounded.PlayArrow,
                            onClick = {
                                if (selectedTracks.isNotEmpty()) {
                                    onPlayTrack(selectedTracks, 0)
                                    selectedIds = emptySet()
                                    selectionMode = false
                                }
                            },
                        )
                    }
                }
            }
        }

        // Kotak Cari Instan di dalam Favorit (muncul saat >= 5 lagu) + tombol Urutkan
        if (isFavorites && allTracks.size >= 5) {
            item(key = "fav_search_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari di Favorit...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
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
                        modifier = Modifier.weight(1f),
                    )
                    if (!selectionMode) {
                        IconButton(
                            onClick = onOpenFilter,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Urutkan",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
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
                if (isFavorites && selectionMode) {
                    val isChecked = track.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.ArtworkSmall)
                            .background(
                                if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else Color.Transparent,
                            )
                            .clickable {
                                selectedIds = if (isChecked) selectedIds - track.id else selectedIds + track.id
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + track.id else selectedIds - track.id
                            },
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            MupaTrackRow(
                                title = display.title,
                                subtitle = display.subtitle,
                                durationText = display.durationText,
                                artworkUrl = track.artworkUrl,
                                isPlaying = track.id == currentPlayingTrackId,
                                onClick = {
                                    selectedIds = if (isChecked) selectedIds - track.id else selectedIds + track.id
                                },
                                onMoreClick = null,
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = if (isFavorites) {
                            Modifier.combinedClickable(
                                onClick = { onPlayTrack(tracks, index) },
                                onLongClick = {
                                    selectionMode = true
                                    selectedIds = selectedIds + track.id
                                },
                            )
                        } else {
                            Modifier
                        },
                    ) {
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
    }
}

@Composable
internal fun LibraryPlaylistDetailView(
    playlist: MupaUserPlaylist,
    offlineTrackIds: Set<String> = emptySet(),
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
                        val readyOfflineCount = remember(playlist.tracks, offlineTrackIds) {
                            playlist.tracks.count { it.sourceType == AudioSourceType.LOCAL || it.id in offlineTrackIds }
                        }
                        val allOfflineReady = playlist.tracks.isNotEmpty() && readyOfflineCount == playlist.tracks.size
                        Text(
                            text = "${playlist.tracks.size} lagu · ${if (playlist.sourceType == AudioSourceType.LOCAL) "Playlist Offline" else "Awan"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (playlist.tracks.isNotEmpty()) {
                            Text(
                                text = if (allOfflineReady) {
                                    "100% Siap Offline ✓"
                                } else {
                                    "$readyOfflineCount/${playlist.tracks.size} Siap Offline"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (allOfflineReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                        val missingOfflineCount = remember(playlist.tracks, offlineTrackIds) {
                            playlist.tracks.count { it.sourceType == AudioSourceType.STREAMING && it.id !in offlineTrackIds }
                        }
                        if (missingOfflineCount > 0) {
                            MupaSecondaryButton(
                                text = "Unduh ($missingOfflineCount)",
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

@Composable
internal fun OfflineArtistRowItem(
    bucket: OfflineArtistBucket,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MupaRadii.ArtworkMedium)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = bucket.artist.artworkUrl,
            contentDescription = bucket.artist.name,
            size = 52.dp,
            shape = CircleShape,
            iconSize = 24.dp,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = bucket.artist.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Sheet Detail Folder Lokal (Mupa v5.0.0):
 * Menampilkan daftar Lagu & daftar Artis yang berada di dalam folder perangkat terpilih,
 * plus tombol Putar, Acak, dan Lengkapi Lirik Offline untuk lagu dalam folder tersebut.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryFolderDetailSheet(
    folderTitle: String,
    tracks: List<Track>,
    offlineLyricsTrackIds: Set<String>,
    lyricsBackfillProgress: Pair<Int, Int>?,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: (List<Track>) -> Unit,
    onOpenArtist: (Artist, List<Track>) -> Unit,
    onDownloadMissingLyrics: () -> Unit,
    onSaveAsOfflinePlaylist: ((String, List<Track>) -> Unit)? = null,
    onTrackMore: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var folderSubTab by remember { mutableIntStateOf(0) }
    val folderArtists = remember(tracks, offlineLyricsTrackIds) {
        OfflineArtistGrouping.groupArtists(
            tracks = tracks,
            offlineLyricsTrackIds = offlineLyricsTrackIds,
        )
    }
    val lyricsCount = tracks.count { it.id in offlineLyricsTrackIds }
    val missingLyrics = tracks.count {
        it.id !in offlineLyricsTrackIds &&
            !com.xeno.mupa.data.lyrics.LyricsRepository.isNoLyricsTrack(it.title, it.artistName)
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(MupaRadii.ArtworkMedium)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = folderTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append("${tracks.size} lagu · ${folderArtists.size} artis")
                            if (lyricsCount > 0) append(" · $lyricsCount berlirik")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (onSaveAsOfflinePlaylist != null && tracks.isNotEmpty()) {
                MupaSecondaryButton(
                    text = "Jadikan Playlist Offline",
                    icon = Icons.Rounded.Add,
                    onClick = { onSaveAsOfflinePlaylist(folderTitle, tracks) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (tracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MupaPrimaryButton(
                        text = "Putar",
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
                if (lyricsBackfillProgress != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Mengunduh lirik ${lyricsBackfillProgress.first}/${lyricsBackfillProgress.second}...",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else if (missingLyrics > 0) {
                    Row(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.32f),
                                MupaRadii.Pill,
                            )
                            .clickable(onClick = onDownloadMissingLyrics)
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
                            text = "Lengkapi $missingLyrics lirik",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            MupaSegmentedTabs(
                items = listOf("Lagu (${tracks.size})", "Artis (${folderArtists.size})"),
                selectedIndex = folderSubTab.coerceIn(0, 1),
                onSelect = { folderSubTab = it },
                minimal = true,
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (folderSubTab == 1) {
                    if (folderArtists.isEmpty()) {
                        item(key = "folder_artists_empty") {
                            MupaEmptyState(
                                icon = Icons.Rounded.Person,
                                title = "Tidak ada tag artis di folder ini",
                                subtitle = "Lagu di folder ini belum memiliki metadata nama artis.",
                            )
                        }
                    } else {
                        items(
                            items = folderArtists,
                            key = { "fld_art_${it.artist.id}" },
                        ) { bucket ->
                            OfflineArtistRowItem(
                                bucket = bucket,
                                subtitle = buildString {
                                    append("${bucket.tracks.size} lagu di $folderTitle")
                                    if (bucket.lyricsCount > 0) append(" · ${bucket.lyricsCount} berlirik")
                                },
                                onClick = { onOpenArtist(bucket.artist, bucket.tracks) },
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = tracks,
                        key = { _, tr -> "fld_tr_${tr.id}" },
                    ) { idx, tr ->
                        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                        val lyrPrefix = if (tr.id in offlineLyricsTrackIds) "Lirik · " else ""
                        MupaTrackRow(
                            title = disp.title,
                            subtitle = "${lyrPrefix}${disp.subtitle}",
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
}

