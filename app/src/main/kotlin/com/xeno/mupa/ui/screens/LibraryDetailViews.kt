package com.xeno.mupa.ui.screens

import com.xeno.mupa.ui.mix.travelState
import com.xeno.mupa.ui.mix.travelLabel
import com.xeno.mupa.data.offline.DownloadStatus
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleLargeTitle
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalSurface
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.PlusJakartaSansFontFamily
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.lyrics.LyricsRepository
import com.xeno.mupa.data.offline.OfflineArtistBucket
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.isAutoOfflinePlaylistId

@Composable
private fun LibraryTileCategory.localizedLabel(): String = when (this) {
    LibraryTileCategory.SONGS -> mupaTr(id = "Lagu", en = "Songs", zh = "歌曲")
    LibraryTileCategory.PLAYLISTS -> mupaTr(id = "Playlist", en = "Playlists", zh = "歌单")
    LibraryTileCategory.ALBUMS -> mupaTr(id = "Album", en = "Albums", zh = "专辑")
    LibraryTileCategory.ARTISTS -> mupaTr(id = "Artis", en = "Artists", zh = "艺人")
    LibraryTileCategory.RECENTLY_PLAYED -> mupaTr(id = "Baru Diputar", en = "Recently Played", zh = "最近播放")
    LibraryTileCategory.RECENTLY_ADDED -> mupaTr(id = "Baru Ditambahkan", en = "Recently Added", zh = "最近添加")
    LibraryTileCategory.FAVORITES -> mupaTr(id = "Favorit", en = "Favorites", zh = "收藏")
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
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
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
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                            MupaAppleTonalSurface(
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddTracksToPlaylist(pl.id, selectedTracks)
                                        selectedIds = emptySet()
                                        selectionMode = false
                                        showAddSelectedToPlaylistDialog = false
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "detail_topbar") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MupaGlassIconButton(
                        icon = if (selectionMode) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (selectionMode) {
                            mupaTr(id = "Keluar mode pilih", en = "Exit selection mode", zh = "退出选择模式")
                        } else {
                            mupaTr(id = "Kembali ke Pustaka", en = "Back to Library", zh = "返回曲库")
                        },
                        onClick = {
                            if (selectionMode) {
                                selectionMode = false
                                selectedIds = emptySet()
                            } else {
                                onBack()
                            }
                        },
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            MupaGlassIconButton(
                                icon = Icons.Rounded.Tune,
                                contentDescription = mupaTr(id = "Urutkan", en = "Sort", zh = "排序"),
                                active = uiState.favoritesOnlyInList,
                                onClick = onOpenFilter,
                            )
                            if (isFavorites && allTracks.isNotEmpty()) {
                                MupaAppleTonalPill(
                                    label = mupaTr(id = "Pilih", en = "Select", zh = "选择"),
                                    selected = false,
                                    leadingIcon = Icons.Rounded.Check,
                                    onClick = { selectionMode = true },
                                )
                            }
                        }
                    }
                }

                MupaAppleLargeTitle(
                    text = if (selectionMode) {
                        mupaTr(
                            id = "${selectedIds.size} dipilih",
                            en = "${selectedIds.size} selected",
                            zh = "已选 ${selectedIds.size} 项",
                        )
                    } else {
                        category.localizedLabel()
                    },
                    subtitle = if (selectionMode) {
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
                )

                if (!selectionMode && tracks.isNotEmpty() && category != LibraryTileCategory.PLAYLISTS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaAppleActionButton(
                            text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                            icon = Icons.Rounded.PlayArrow,
                            filledPrimary = true,
                            onClick = { onPlayTrack(tracks, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaAppleActionButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                            icon = Icons.Rounded.Shuffle,
                            filledPrimary = false,
                            onClick = {
                                val source = if (uiState.activeSource == AudioSourceType.LOCAL) {
                                    QueueSource.Local(category.label)
                                } else {
                                    QueueSource.PlaylistOrAlbum(category.name.lowercase(), category.label)
                                }
                                if (onPlayShuffled != null) {
                                    onPlayShuffled(tracks, source)
                                } else {
                                    onPlayTrack(tracks.shuffled(), 0)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_shuffle_button"),
                        )
                    }
                }
            }
        }

        // Bilah Aksi Multi-Select Favorit — borderless tonal pills
        if (isFavorites && selectionMode) {
            item(key = "fav_multi_action_bar") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "act_unfav") {
                        MupaAppleTonalPill(
                            label = mupaTr(
                                id = "Hapus Favorit (${selectedIds.size})",
                                en = "Unfavorite (${selectedIds.size})",
                                zh = "取消收藏 (${selectedIds.size})",
                            ),
                            selected = false,
                            leadingIcon = Icons.Rounded.DeleteOutline,
                            onClick = { if (selectedIds.isNotEmpty()) showConfirmUnfavoriteDialog = true },
                        )
                    }
                    item(key = "act_playlist") {
                        MupaAppleTonalPill(
                            label = mupaTr(id = "Ke Playlist", en = "To Playlist", zh = "添加到歌单"),
                            selected = false,
                            leadingIcon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            onClick = { if (selectedTracks.isNotEmpty()) showAddSelectedToPlaylistDialog = true },
                        )
                    }
                    if (uiState.activeSource == AudioSourceType.STREAMING) {
                        item(key = "act_download") {
                            MupaAppleTonalPill(
                                label = mupaTr(id = "Unduh", en = "Download", zh = "下载"),
                                selected = false,
                                leadingIcon = Icons.Rounded.DownloadForOffline,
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
                        MupaAppleTonalPill(
                            label = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                            selected = true,
                            leadingIcon = Icons.Rounded.PlayArrow,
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

        // Kotak Cari Instan borderless di dalam Favorit (muncul saat >= 5 lagu)
        if (isFavorites && allTracks.size >= 5) {
            item(key = "fav_search_bar") {
                LibraryAppleTonalSearchCapsule(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = mupaTr(id = "Cari di Favorit...", en = "Search Favorites...", zh = "搜索收藏..."),
                )
            }
        }

        if (category == LibraryTileCategory.PLAYLISTS) {
            if (uiState.playlists.isEmpty()) {
                item(key = "pl_empty") {
                    MupaEmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = mupaTr(id = "Belum ada playlist", en = "No playlists yet", zh = "暂无歌单"),
                        subtitle = mupaTr(
                            id = "Gunakan tombol + di halaman Pustaka untuk membuat playlist pertamamu.",
                            en = "Use + on the Library page to create your first playlist.",
                            zh = "点击曲库中的 + 创建你的第一个歌单。",
                        ),
                    )
                }
            } else {
                itemsIndexed(uiState.playlists, key = { _, it -> it.id }) { idx, pl ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { if (tracks.isNotEmpty()) onPlayTrack(tracks, 0) }
                                .padding(horizontal = 4.dp, vertical = 14.dp),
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
                        if (idx < uiState.playlists.lastIndex) {
                            MupaHairlineDivider()
                        }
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
                                showHairlineDivider = index < tracks.lastIndex,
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
                            showHairlineDivider = index < tracks.lastIndex,
                            onClick = { onPlayTrack(tracks, index) },
                            onMoreClick = { onTrackMore(track) },
                            onSwipePlayNext = { onPlayNext(track) },
                            onSwipeAddToQueue = { onAddToQueue(track) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Detail Playlist bergaya **Apple Music Detail**:
 * - Baris atas: tombol kembali kaca bulat (`MupaGlassIconButton`) + aksi opsi (`Pin`, `+`, menu `...`).
 * - Sampul besar terpusat (`232.dp`, `RoundedCornerShape(16.dp)`, shadow lembut, 0 border kasar).
 * - Judul `24.sp Bold` + metadata & status offline terpusat di bawah cover.
 * - 2 tombol kapsul lebar penuh sejajar (`Putar` & `Acak` memakai `MupaAppleActionButton`).
 * - Daftar lagu 100% borderless dengan `MupaTrackRow(..., showHairlineDivider = true)`.
 */
@Composable
internal fun LibraryPlaylistDetailView(
    playlist: MupaUserPlaylist,
    offlineTrackIds: Set<String> = emptySet(),
    /** Terisi untuk Playlist Pintar: cara lagunya dipilih. */
    smartSummary: String? = null,
    downloads: Map<String, DownloadStatus> = emptyMap(),
    onEditSmart: (() -> Unit)? = null,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onAddSongs: () -> Unit,
    onDownloadAll: () -> Unit,
    onTogglePin: () -> Unit = {},
    onRenamePlaylist: (String) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onPickCustomCover: () -> Unit = {},
    onMoveTrack: (Int, Int) -> Unit = { _, _ -> },
    onDeletePlaylist: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)?,
    onTrackMore: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var showOptionsMenu by remember { mutableStateOf(false) }
    var renameText by remember(playlist.name) { mutableStateOf(playlist.name) }
    val isSmart = smartSummary != null
    val isAutoPlaylist = isSmart || isAutoOfflinePlaylistId(playlist.id)
    var isReorderMode by remember { mutableStateOf(false) }

    val readyOfflineCount = remember(playlist.tracks, offlineTrackIds) {
        playlist.tracks.count { it.sourceType == AudioSourceType.LOCAL || it.id in offlineTrackIds }
    }
    val allOfflineReady = playlist.tracks.isNotEmpty() && readyOfflineCount == playlist.tracks.size
    val missingOfflineCount = remember(playlist.tracks, offlineTrackIds) {
        playlist.tracks.count { it.sourceType == AudioSourceType.STREAMING && it.id !in offlineTrackIds }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "pl_detail_top") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MupaGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = mupaTr(id = "Kembali", en = "Back", zh = "返回"),
                    onClick = onBack,
                )

                if (onEditSmart != null) {
                    MupaGlassIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = mupaTr(id = "Ubah syarat", en = "Edit rules", zh = "编辑条件"),
                        onClick = onEditSmart,
                    )
                }
                if (!isAutoPlaylist) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MupaGlassIconButton(
                            icon = Icons.Rounded.PushPin,
                            contentDescription = if (playlist.isPinned) {
                                mupaTr(id = "Lepas pin", en = "Unpin", zh = "取消置顶")
                            } else {
                                mupaTr(id = "Sematkan", en = "Pin", zh = "置顶")
                            },
                            active = playlist.isPinned,
                            onClick = onTogglePin,
                        )
                        MupaGlassIconButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = mupaTr(id = "Tambah Lagu", en = "Add Songs", zh = "添加歌曲"),
                            onClick = onAddSongs,
                        )
                        Box {
                            MupaGlassIconButton(
                                icon = Icons.Rounded.MoreHoriz,
                                contentDescription = mupaTr(id = "Opsi playlist", en = "Playlist options", zh = "歌单选项"),
                                onClick = { showOptionsMenu = true },
                            )
                            DropdownMenu(
                                expanded = showOptionsMenu,
                                onDismissRequest = { showOptionsMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            mupaTr(id = "Ubah Nama", en = "Rename", zh = "重命名"),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                    onClick = {
                                        showOptionsMenu = false
                                        showRenameDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            mupaTr(id = "Ganti Sampul", en = "Change Cover", zh = "更换封面"),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                    onClick = {
                                        showOptionsMenu = false
                                        onPickCustomCover()
                                    },
                                )
                                if (missingOfflineCount > 0) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                mupaTr(
                                                    id = "Unduh ($missingOfflineCount)",
                                                    en = "Download ($missingOfflineCount)",
                                                    zh = "下载 ($missingOfflineCount)",
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.DownloadForOffline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            showOptionsMenu = false
                                            onDownloadAll()
                                        },
                                    )
                                }
                                if (playlist.tracks.size >= 2) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isReorderMode) {
                                                    mupaTr(id = "Selesai Urut", en = "Done Reordering", zh = "完成排序")
                                                } else {
                                                    mupaTr(id = "Atur Urutan", en = "Reorder Songs", zh = "调整顺序")
                                                },
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapVert,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        onClick = {
                                            showOptionsMenu = false
                                            isReorderMode = !isReorderMode
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            mupaTr(id = "Hapus Playlist", en = "Delete Playlist", zh = "删除歌单"),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showOptionsMenu = false
                                        onDeletePlaylist()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Apple Music Centered Detail Hero — Sampul besar 232dp + shadow lembut, 0 border kasar
        item(key = "pl_detail_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .shadow(
                            elevation = 18.dp,
                            shape = MupaAppleCleanTokens.DetailArtworkShape,
                            ambientColor = Color.Black.copy(alpha = 0.28f),
                            spotColor = Color.Black.copy(alpha = 0.34f),
                        )
                        .clip(MupaAppleCleanTokens.DetailArtworkShape)
                        .then(
                            if (!isAutoPlaylist) Modifier.clickable(onClick = onPickCustomCover) else Modifier,
                        ),
                ) {
                    if (!playlist.customCoverPath.isNullOrBlank()) {
                        MupaArtworkBox(
                            artworkUrl = playlist.customCoverPath,
                            contentDescription = playlist.name,
                            size = MupaAppleCleanTokens.DetailArtworkSize,
                            shape = MupaAppleCleanTokens.DetailArtworkShape,
                        )
                    } else {
                        MupaCollageCover(
                            artworkUrls = playlist.tracks.map { it.artworkUrl },
                            size = MupaAppleCleanTokens.DetailArtworkSize,
                            shape = MupaAppleCleanTokens.DetailArtworkShape,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 23.sp,
                            lineHeight = 29.sp,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            isSmart -> mupaTr(
                                id = "${playlist.tracks.size} lagu · Playlist Pintar",
                                en = "${playlist.tracks.size} songs · Smart Playlist",
                                zh = "${playlist.tracks.size} 首 · 智能歌单",
                            )
                            isAutoPlaylist -> mupaTr(
                                id = "${playlist.tracks.size} lagu · Playlist Otomatis Offline",
                                en = "${playlist.tracks.size} songs · Auto Offline Playlist",
                                zh = "${playlist.tracks.size} 首 · 自动离线歌单",
                            )
                            playlist.sourceType == AudioSourceType.LOCAL -> mupaTr(
                                id = "${playlist.tracks.size} lagu · Playlist Offline",
                                en = "${playlist.tracks.size} songs · Offline Playlist",
                                zh = "${playlist.tracks.size} 首 · 离线歌单",
                            )
                            else -> mupaTr(
                                id = "${playlist.tracks.size} lagu · Awan",
                                en = "${playlist.tracks.size} songs · Cloud",
                                zh = "${playlist.tracks.size} 首 · 云端",
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (!smartSummary.isNullOrEmpty()) {
                        Text(
                            text = smartSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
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
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // 2 tombol kapsul lebar penuh sejajar (Putar & Acak)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (playlist.tracks.isNotEmpty()) {
                        MupaAppleActionButton(
                            text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                            icon = Icons.Rounded.PlayArrow,
                            filledPrimary = true,
                            onClick = { onPlayTrack(playlist.tracks, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaAppleActionButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                            icon = Icons.Rounded.Shuffle,
                            filledPrimary = false,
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
                    } else if (!isAutoPlaylist) {
                        MupaAppleActionButton(
                            text = mupaTr(id = "Tambah Lagu", en = "Add Songs", zh = "添加歌曲"),
                            icon = Icons.Rounded.Add,
                            filledPrimary = true,
                            onClick = onAddSongs,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (isSmart && playlist.tracks.isNotEmpty()) {
                    val missing = remember(playlist.tracks, offlineTrackIds) {
                        playlist.tracks.filter { it.sourceType == AudioSourceType.STREAMING && it.id !in offlineTrackIds }
                    }
                    MupaAppleTonalPill(
                        label = travelLabel(travelState(missing, downloads), ready = readyOfflineCount, total = playlist.tracks.size),
                        selected = false,
                        leadingIcon = if (missing.isEmpty()) Icons.Rounded.Check else Icons.Rounded.DownloadForOffline,
                        onClick = { if (missing.any { it.id !in downloads }) onDownloadAll() },
                    )
                }

                if (!isAutoPlaylist && playlist.tracks.isNotEmpty() && (missingOfflineCount > 0 || isReorderMode)) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        if (missingOfflineCount > 0) {
                            item(key = "pl_pill_dl") {
                                MupaAppleTonalPill(
                                    label = mupaTr(
                                        id = "Unduh ($missingOfflineCount)",
                                        en = "Download ($missingOfflineCount)",
                                        zh = "下载 ($missingOfflineCount)",
                                    ),
                                    selected = false,
                                    leadingIcon = Icons.Rounded.DownloadForOffline,
                                    onClick = onDownloadAll,
                                )
                            }
                        }
                        if (isReorderMode) {
                            item(key = "pl_pill_done_reorder") {
                                MupaAppleTonalPill(
                                    label = mupaTr(id = "Selesai Urut", en = "Done Reordering", zh = "完成排序"),
                                    selected = true,
                                    leadingIcon = Icons.Rounded.Check,
                                    onClick = { isReorderMode = false },
                                )
                            }
                        }
                    }
                }

                if (playlist.tracks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    MupaHairlineDivider()
                }
            }
        }

        if (playlist.tracks.isEmpty()) {
            item(key = "pl_detail_empty") {
                MupaEmptyState(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = mupaTr(id = "Playlist masih kosong", en = "Playlist is empty", zh = "歌单还是空的"),
                    subtitle = if (isSmart) mupaTr(
                        id = "Belum ada lagu yang cocok. Playlist ini terisi sendiri begitu ada yang memenuhi syaratnya.",
                        en = "No songs match yet. This playlist fills itself as soon as some do.",
                        zh = "暂无匹配歌曲，有符合条件的歌曲时会自动填充。",
                    ) else mupaTr(
                        id = "Ketuk Tambah Lagu di atas, atau ketuk menu ⋮ pada lagu mana saja di Cari/Pustaka lalu pilih Tambahkan ke Playlist.",
                        en = "Tap Add Songs above, or tap ⋮ on any song in Search/Library and select Add to Playlist.",
                        zh = "点击上方“添加歌曲”，或在搜索/曲库中点击任意歌曲的 ⋮ 选择添加到歌单。",
                    ),
                    actionLabel = if (!isAutoPlaylist) mupaTr(id = "Tambah Lagu", en = "Add Songs", zh = "添加歌曲") else null,
                    onAction = if (!isAutoPlaylist) onAddSongs else null,
                )
            }
        } else {
            if (isReorderMode && playlist.tracks.size >= 2) {
                item(key = "pl_reorder_hint") {
                    Text(
                        text = mupaTr(
                            id = "Geser urutan lagu dengan panah naik / turun",
                            en = "Reorder songs using the up / down arrows",
                            zh = "使用上下箭头调整歌曲顺序",
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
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
                        showHairlineDivider = idx < playlist.tracks.lastIndex,
                        onClick = { onPlayTrack(playlist.tracks, idx) },
                        onMoreClick = if (isReorderMode) null else ({ onTrackMore(tr) }),
                        onSwipePlayNext = if (isReorderMode) null else ({ onPlayNext(tr) }),
                        onSwipeAddToQueue = if (isReorderMode) null else ({ onAddToQueue(tr) }),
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
                                tint = if (idx > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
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
                                tint = if (idx < playlist.tracks.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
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
    showDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp, horizontal = 4.dp),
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
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                modifier = Modifier.size(20.dp),
            )
        }
        if (showDivider) {
            MupaHairlineDivider(startIndent = 68.dp)
        }
    }
}

/**
 * Sheet Detail Folder Lokal:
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
            !LyricsRepository.isNoLyricsTrack(it.title, it.artistName)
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
                        .clip(RoundedCornerShape(14.dp))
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

            if (tracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaAppleActionButton(
                        text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                        icon = Icons.Rounded.PlayArrow,
                        filledPrimary = true,
                        onClick = { onPlayTrack(tracks, 0) },
                        modifier = Modifier.weight(1f),
                    )
                    MupaAppleActionButton(
                        text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                        icon = Icons.Rounded.Shuffle,
                        filledPrimary = false,
                        onClick = { onPlayShuffled(tracks) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onSaveAsOfflinePlaylist != null) {
                    MupaAppleTonalPill(
                        label = mupaTr(id = "Jadikan Playlist Offline", en = "Save as Offline Playlist", zh = "保存为离线歌单"),
                        selected = false,
                        leadingIcon = Icons.Rounded.Add,
                        onClick = { onSaveAsOfflinePlaylist(folderTitle, tracks) },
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
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable(onClick = onDownloadMissingLyrics)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaAppleTonalPill(
                    label = mupaTr(id = "Lagu (${tracks.size})", en = "Songs (${tracks.size})", zh = "歌曲 (${tracks.size})"),
                    selected = folderSubTab == 0,
                    onClick = { folderSubTab = 0 },
                )
                MupaAppleTonalPill(
                    label = mupaTr(id = "Artis (${folderArtists.size})", en = "Artists (${folderArtists.size})", zh = "艺人 (${folderArtists.size})"),
                    selected = folderSubTab == 1,
                    onClick = { folderSubTab = 1 },
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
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
                        itemsIndexed(
                            items = folderArtists,
                            key = { _, bucket -> "fld_art_${bucket.artist.id}" },
                        ) { idx, bucket ->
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
                                showDivider = idx < folderArtists.lastIndex,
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
                            showHairlineDivider = idx < tracks.lastIndex,
                            onClick = { onPlayTrack(tracks, idx) },
                            onMoreClick = { onTrackMore(tr) },
                        )
                    }
                }
            }
        }
    }
}
