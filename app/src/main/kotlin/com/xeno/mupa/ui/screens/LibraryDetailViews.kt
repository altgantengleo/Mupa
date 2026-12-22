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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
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
import com.xeno.mupa.core.designsystem.theme.mupaTr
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
private fun LibraryTileCategory.localizedLabel(): String = when (this) {
    LibraryTileCategory.SONGS -> mupaTr(id = "Lagu", en = "Songs", zh = "歌曲")
    LibraryTileCategory.PLAYLISTS -> mupaTr(id = "Playlist", en = "Playlists", zh = "歌单")
    LibraryTileCategory.ALBUMS -> mupaTr(id = "Album", en = "Albums", zh = "专辑")
    LibraryTileCategory.ARTISTS -> mupaTr(id = "Artis", en = "Artists", zh = "艺人")
    LibraryTileCategory.RECENTLY_PLAYED -> mupaTr(id = "Baru Diputar", en = "Recently Played", zh = "最近播放")
    LibraryTileCategory.RECENTLY_ADDED -> mupaTr(id = "Baru ditambahkan", en = "Recently Added", zh = "最近添加")
    LibraryTileCategory.FAVORITES -> mupaTr(id = "Favorit", en = "Favorites", zh = "收藏")
}

@Composable
private fun LibrarySort.localizedLabel(): String = when (this) {
    LibrarySort.RECENT -> mupaTr(id = "Terbaru", en = "Recent", zh = "最近")
    LibrarySort.TITLE_ASC -> mupaTr(id = "A–Z", en = "A–Z", zh = "A–Z")
    LibrarySort.ARTIST -> mupaTr(id = "Artis", en = "Artist", zh = "艺人")
    LibrarySort.MOST_PLAYED -> mupaTr(id = "Sering diputar", en = "Most Played", zh = "最多播放")
}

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
            title = {
                Text(
                    mupaTr(
                        id = "Hapus ${selectedIds.size} lagu dari Favorit?",
                        en = "Remove ${selectedIds.size} songs from Favorites?",
                        zh = "要从收藏中移除 ${selectedIds.size} 首歌曲吗？",
                    ),
                )
            },
            text = {
                Text(
                    mupaTr(
                        id = "Lagu yang dipilih akan dihapus dari daftar Favoritmu. File audio tidak ikut terhapus.",
                        en = "Selected songs will be removed from Favorites. Audio files won't be deleted.",
                        zh = "所选歌曲将从收藏列表中移除，音频文件不会被删除。",
                    ),
                )
            },
            confirmButton = {
                MupaTextButton(
                    text = mupaTr(id = "Hapus Favorit", en = "Remove Favorites", zh = "取消收藏"),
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
                    text = mupaTr(id = "Batal", en = "Cancel", zh = "取消"),
                    onClick = { showConfirmUnfavoriteDialog = false },
                )
            },
        )
    }

    if (showAddSelectedToPlaylistDialog && selectedTracks.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showAddSelectedToPlaylistDialog = false },
            title = {
                Text(
                    mupaTr(
                        id = "Masukkan ${selectedTracks.size} lagu ke Playlist",
                        en = "Add ${selectedTracks.size} songs to Playlist",
                        zh = "将 ${selectedTracks.size} 首歌曲添加到歌单",
                    ),
                )
            },
            text = {
                if (uiState.userPlaylists.isEmpty()) {
                    Text(
                        mupaTr(
                            id = "Belum ada playlist. Buat playlist dulu di halaman Pustaka.",
                            en = "No playlists yet. Create one in Library first.",
                            zh = "暂无歌单，请先在曲库中创建歌单。",
                        ),
                    )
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
                                    text = mupaTr(
                                        id = "${pl.tracks.size} lagu",
                                        en = "${pl.tracks.size} songs",
                                        zh = "${pl.tracks.size} 首歌曲",
                                    ),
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
                    text = mupaTr(id = "Tutup", en = "Close", zh = "关闭"),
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
                            contentDescription = if (selectionMode) {
                                mupaTr(id = "Keluar mode pilih", en = "Exit selection mode", zh = "退出选择模式")
                            } else {
                                mupaTr(id = "Kembali ke Pustaka", en = "Back to Library", zh = "返回曲库")
                            },
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Column {
                        Text(
                            text = if (selectionMode) {
                                mupaTr(
                                    id = "${selectedIds.size} dipilih",
                                    en = "${selectedIds.size} selected",
                                    zh = "已选 ${selectedIds.size} 项",
                                )
                            } else {
                                category.localizedLabel()
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (selectionMode) {
                                mupaTr(
                                    id = "Ketuk lagu untuk memilih / batal",
                                    en = "Tap songs to select or deselect",
                                    zh = "点击歌曲选择 / 取消选择",
                                )
                            } else {
                                mupaTr(
                                    id = "${tracks.size} lagu · ${uiState.sort.localizedLabel()}",
                                    en = "${tracks.size} songs · ${uiState.sort.localizedLabel()}",
                                    zh = "${tracks.size} 首 · ${uiState.sort.localizedLabel()}",
                                )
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
                            text = if (allSelected) {
                                mupaTr(id = "Batal Semua", en = "Deselect All", zh = "取消全选")
                            } else {
                                mupaTr(id = "Pilih Semua", en = "Select All", zh = "全选")
                            },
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
                                    contentDescription = mupaTr(
                                        id = "Putar ${category.localizedLabel()}",
                                        en = "Play ${category.localizedLabel()}",
                                        zh = "播放 ${category.localizedLabel()}",
                                    ),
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
                                    contentDescription = mupaTr(
                                        id = "Acak ${category.localizedLabel()}",
                                        en = "Shuffle ${category.localizedLabel()}",
                                        zh = "随机播放 ${category.localizedLabel()}",
                                    ),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (isFavorites && allTracks.isNotEmpty()) {
                            MupaSecondaryButton(
                                text = mupaTr(id = "Pilih", en = "Select", zh = "选择"),
                                icon = Icons.Rounded.Check,
                                onClick = { selectionMode = true },
                            )
                        } else {
                            MupaSecondaryButton(
                                text = mupaTr(id = "Urutkan", en = "Sort", zh = "排序"),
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
                            text = mupaTr(
                                id = "Hapus Favorit (${selectedIds.size})",
                                en = "Unfavorite (${selectedIds.size})",
                                zh = "取消收藏 (${selectedIds.size})",
                            ),
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = { if (selectedIds.isNotEmpty()) showConfirmUnfavoriteDialog = true },
                        )
                    }
                    item(key = "act_playlist") {
                        MupaSecondaryButton(
                            text = mupaTr(id = "Ke Playlist", en = "To Playlist", zh = "添加到歌单"),
                            icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            onClick = { if (selectedTracks.isNotEmpty()) showAddSelectedToPlaylistDialog = true },
                        )
                    }
                    if (uiState.activeSource == AudioSourceType.STREAMING) {
                        item(key = "act_download") {
                            MupaSecondaryButton(
                                text = mupaTr(id = "Unduh", en = "Download", zh = "下载"),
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
                            text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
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
                        placeholder = { Text(mupaTr(id = "Cari di Favorit...", en = "Search Favorites...", zh = "搜索收藏...")) },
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
                                        contentDescription = mupaTr(id = "Bersihkan pencarian", en = "Clear search", zh = "清除搜索"),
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
                                contentDescription = mupaTr(id = "Urutkan", en = "Sort", zh = "排序"),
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
                        title = mupaTr(id = "Belum ada playlist", en = "No playlists yet", zh = "暂无歌单"),
                        subtitle = mupaTr(
                            id = "Gunakan tombol Playlist Baru di halaman Pustaka untuk membuat playlist pertamamu.",
                            en = "Use New Playlist on the Library page to create your first playlist.",
                            zh = "点击曲库中的“新建歌单”创建你的第一个歌单。",
                        ),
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
                            text = if (uiState.activeSource == AudioSourceType.LOCAL) {
                                mupaTr(id = "Lokal", en = "Local", zh = "本地")
                            } else {
                                mupaTr(id = "Streaming", en = "Streaming", zh = "在线")
                            },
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
                    title = mupaTr(
                        id = "Belum ada lagu di ${category.localizedLabel()}",
                        en = "No songs in ${category.localizedLabel()}",
                        zh = "${category.localizedLabel()} 中暂无歌曲",
                    ),
                    subtitle = mupaTr(
                        id = "Lagu yang sesuai akan tampil otomatis di sini.",
                        en = "Matching songs will appear here automatically.",
                        zh = "符合条件的歌曲会自动显示在此处。",
                    ),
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
    val isAutoPlaylist = com.xeno.mupa.data.playlists.isAutoOfflinePlaylistId(playlist.id)
    var isReorderMode by remember { mutableStateOf(false) }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(mupaTr(id = "Ubah Nama Playlist", en = "Rename Playlist", zh = "重命名歌单")) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    placeholder = { Text(mupaTr(id = "Nama playlist baru", en = "New playlist name", zh = "新歌单名称")) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                MupaTextButton(
                    text = mupaTr(id = "Simpan", en = "Save", zh = "保存"),
                    accent = true,
                    onClick = {
                        onRenamePlaylist(renameText)
                        showRenameDialog = false
                    },
                )
            },
            dismissButton = {
                MupaTextButton(
                    text = mupaTr(id = "Batal", en = "Cancel", zh = "取消"),
                    onClick = { showRenameDialog = false },
                )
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
                            contentDescription = mupaTr(id = "Kembali", en = "Back", zh = "返回"),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        text = mupaTr(id = "Playlist", en = "Playlist", zh = "歌单"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!isAutoPlaylist) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePin, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = if (playlist.isPinned) {
                                mupaTr(id = "Lepas pin", en = "Unpin", zh = "取消置顶")
                            } else {
                                mupaTr(id = "Sematkan", en = "Pin", zh = "置顶")
                            },
                            tint = if (playlist.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showRenameDialog = true }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = mupaTr(id = "Ubah nama playlist", en = "Rename playlist", zh = "重命名歌单"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onPickCustomCover, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = mupaTr(id = "Ganti sampul playlist", en = "Change playlist cover", zh = "更换歌单封面"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDeletePlaylist, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = mupaTr(id = "Hapus playlist", en = "Delete playlist", zh = "删除歌单"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                            text = if (playlist.sourceType == AudioSourceType.LOCAL) {
                                mupaTr(
                                    id = "${playlist.tracks.size} lagu · Playlist Offline",
                                    en = "${playlist.tracks.size} songs · Offline Playlist",
                                    zh = "${playlist.tracks.size} 首 · 离线歌单",
                                )
                            } else {
                                mupaTr(
                                    id = "${playlist.tracks.size} lagu · Awan",
                                    en = "${playlist.tracks.size} songs · Cloud",
                                    zh = "${playlist.tracks.size} 首 · 云端",
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (playlist.tracks.isNotEmpty()) {
                            Text(
                                text = if (allOfflineReady) {
                                    mupaTr(id = "100% Siap Offline ✓", en = "100% Ready Offline ✓", zh = "100% 已离线 ✓")
                                } else {
                                    mupaTr(
                                        id = "$readyOfflineCount/${playlist.tracks.size} Siap Offline",
                                        en = "$readyOfflineCount/${playlist.tracks.size} Ready Offline",
                                        zh = "$readyOfflineCount/${playlist.tracks.size} 已离线",
                                    )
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
                            text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                            icon = Icons.Rounded.PlayArrow,
                            onClick = { onPlayTrack(playlist.tracks, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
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
                            text = mupaTr(id = "Tambah Lagu", en = "Add Songs", zh = "添加歌曲"),
                            icon = Icons.Rounded.Add,
                            onClick = onAddSongs,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (!isAutoPlaylist && playlist.tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MupaSecondaryButton(
                            text = mupaTr(id = "Tambah Lagu", en = "Add Songs", zh = "添加歌曲"),
                            icon = Icons.Rounded.Add,
                            onClick = onAddSongs,
                            modifier = Modifier.weight(1f),
                        )
                        val missingOfflineCount = remember(playlist.tracks, offlineTrackIds) {
                            playlist.tracks.count { it.sourceType == AudioSourceType.STREAMING && it.id !in offlineTrackIds }
                        }
                        if (missingOfflineCount > 0) {
                            MupaSecondaryButton(
                                text = mupaTr(
                                    id = "Unduh ($missingOfflineCount)",
                                    en = "Download ($missingOfflineCount)",
                                    zh = "下载 ($missingOfflineCount)",
                                ),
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
                    title = mupaTr(id = "Playlist masih kosong", en = "Playlist is empty", zh = "歌单还是空的"),
                    subtitle = mupaTr(
                        id = "Ketuk Tambah Lagu di atas, atau ketuk menu ⋮ pada lagu mana saja di Cari/Pustaka lalu pilih Tambahkan ke Playlist.",
                        en = "Tap Add Songs above, or tap ⋮ on any song in Search/Library and select Add to Playlist.",
                        zh = "点击上方“添加歌曲”，或在搜索/曲库中点击任意歌曲的 ⋮ 选择添加到歌单。",
                    ),
                    actionLabel = mupaTr(id = "Tambah Lagu", en = "Add Songs", zh = "添加歌曲"),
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
                            text = if (isReorderMode) {
                                mupaTr(
                                    id = "Geser urutan lagu dengan panah",
                                    en = "Reorder songs using the arrows",
                                    zh = "使用箭头调整歌曲顺序",
                                )
                            } else {
                                mupaTr(
                                    id = "${playlist.tracks.size} lagu",
                                    en = "${playlist.tracks.size} songs",
                                    zh = "${playlist.tracks.size} 首歌曲",
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MupaFilterChip(
                            label = if (isReorderMode) {
                                mupaTr(id = "Selesai Urut", en = "Done Sorting", zh = "完成排序")
                            } else {
                                mupaTr(id = "Atur Urutan", en = "Reorder", zh = "调整顺序")
                            },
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
                                contentDescription = mupaTr(id = "Naikkan", en = "Move up", zh = "上移"),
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
                                contentDescription = mupaTr(id = "Turunkan", en = "Move down", zh = "下移"),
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
                    val folderSummaryBase = mupaTr(
                        id = "${tracks.size} lagu · ${folderArtists.size} artis",
                        en = "${tracks.size} songs · ${folderArtists.size} artists",
                        zh = "${tracks.size} 首 · ${folderArtists.size} 位艺人",
                    )
                    val folderSummaryLyrics = if (lyricsCount > 0) {
                        mupaTr(
                            id = " · $lyricsCount berlirik",
                            en = " · $lyricsCount with lyrics",
                            zh = " · $lyricsCount 首含歌词",
                        )
                    } else ""
                    Text(
                        text = "$folderSummaryBase$folderSummaryLyrics",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (onSaveAsOfflinePlaylist != null && tracks.isNotEmpty()) {
                MupaSecondaryButton(
                    text = mupaTr(id = "Jadikan Playlist Offline", en = "Save as Offline Playlist", zh = "保存为离线歌单"),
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
                        text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = { onPlayTrack(tracks, 0) },
                        modifier = Modifier.weight(1f),
                    )
                    MupaSecondaryButton(
                        text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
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
                            text = mupaTr(
                                id = "Mengunduh lirik ${lyricsBackfillProgress.first}/${lyricsBackfillProgress.second}...",
                                en = "Downloading lyrics ${lyricsBackfillProgress.first}/${lyricsBackfillProgress.second}...",
                                zh = "正在下载歌词 ${lyricsBackfillProgress.first}/${lyricsBackfillProgress.second}...",
                            ),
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
                            text = mupaTr(
                                id = "Lengkapi $missingLyrics lirik",
                                en = "Fetch $missingLyrics lyrics",
                                zh = "补全 $missingLyrics 首LRC歌词",
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            MupaSegmentedTabs(
                items = listOf(
                    mupaTr(id = "Lagu (${tracks.size})", en = "Songs (${tracks.size})", zh = "歌曲 (${tracks.size})"),
                    mupaTr(id = "Artis (${folderArtists.size})", en = "Artists (${folderArtists.size})", zh = "艺人 (${folderArtists.size})"),
                ),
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
                                title = mupaTr(
                                    id = "Tidak ada tag artis di folder ini",
                                    en = "No artist tags in this folder",
                                    zh = "此文件夹无艺人标签",
                                ),
                                subtitle = mupaTr(
                                    id = "Lagu di folder ini belum memiliki metadata nama artis.",
                                    en = "Songs in this folder don't have artist metadata yet.",
                                    zh = "此文件夹中的歌曲暂无艺人信息。",
                                ),
                            )
                        }
                    } else {
                        items(
                            items = folderArtists,
                            key = { "fld_art_${it.artist.id}" },
                        ) { bucket ->
                            val bucketBase = mupaTr(
                                id = "${bucket.tracks.size} lagu di $folderTitle",
                                en = "${bucket.tracks.size} songs in $folderTitle",
                                zh = "$folderTitle 中的 ${bucket.tracks.size} 首歌曲",
                            )
                            val bucketLyrics = if (bucket.lyricsCount > 0) {
                                mupaTr(
                                    id = " · ${bucket.lyricsCount} berlirik",
                                    en = " · ${bucket.lyricsCount} with lyrics",
                                    zh = " · ${bucket.lyricsCount} 首含歌词",
                                )
                            } else ""
                            OfflineArtistRowItem(
                                bucket = bucket,
                                subtitle = "$bucketBase$bucketLyrics",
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
                        val lyrPrefix = if (tr.id in offlineLyricsTrackIds) {
                            mupaTr(id = "Lirik · ", en = "Lyrics · ", zh = "歌词 · ")
                        } else ""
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

