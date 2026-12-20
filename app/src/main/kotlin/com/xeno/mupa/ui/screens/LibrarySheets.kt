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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryAddSongsToPlaylistSheet(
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
                        text = mupaTr(
                            id = "Tambah ke ${playlist.name}",
                            en = "Add to ${playlist.name}",
                            zh = "添加到 ${playlist.name}",
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isStreamingMode) {
                            mupaTr(
                                id = "Cari lagu apa pun secara langsung atau pilih dari pustakamu",
                                en = "Search any song directly or pick from your library",
                                zh = "直接搜索任意歌曲或从曲库中选择",
                            )
                        } else {
                            mupaTr(
                                id = "Cari lagu lokal berdasarkan judul, artis, atau album",
                                en = "Search local songs by title, artist, or album",
                                zh = "按标题、艺人或专辑搜索本地歌曲",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MupaTextButton(
                    text = mupaTr(id = "Selesai", en = "Done", zh = "完成"),
                    accent = true,
                    onClick = onDismiss,
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        if (isStreamingMode) {
                            mupaTr(
                                id = "Cari lagu, artis, phonk, anime...",
                                en = "Search songs, artists, phonk, anime...",
                                zh = "搜索歌曲、艺人、phonk、动漫...",
                            )
                        } else {
                            mupaTr(
                                id = "Cari lagu lokal...",
                                en = "Search local songs...",
                                zh = "搜索本地歌曲...",
                            )
                        },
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
                                contentDescription = mupaTr(
                                    id = "Hapus pencarian",
                                    en = "Clear search",
                                    zh = "清除搜索",
                                ),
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
                    text = if (hasQuery) {
                        mupaTr(
                            id = "HASIL PENCARIAN (${displayedTracks.size})",
                            en = "SEARCH RESULTS (${displayedTracks.size})",
                            zh = "搜索结果 (${displayedTracks.size})",
                        )
                    } else {
                        mupaTr(
                            id = "SARAN DARI PUSTAKA (${displayedTracks.size})",
                            en = "FROM YOUR LIBRARY (${displayedTracks.size})",
                            zh = "曲库推荐 (${displayedTracks.size})",
                        )
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = mupaTr(
                        id = "${playlist.tracks.size} lagu di playlist",
                        en = "${playlist.tracks.size} songs in playlist",
                        zh = "歌单内 ${playlist.tracks.size} 首歌曲",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (displayedTracks.isEmpty() && !isSearching) {
                Text(
                    text = if (hasQuery) {
                        mupaTr(
                            id = "Lagu \"$searchQuery\" tidak ditemukan. Coba kata kunci judul atau artis lain.",
                            en = "Song \"$searchQuery\" not found. Try another title or artist.",
                            zh = "未找到歌曲 \"$searchQuery\"，请尝试其他歌名或艺人。",
                        )
                    } else {
                        mupaTr(
                            id = "Ketik judul lagu atau artis di kolom cari di atas untuk langsung menambahkannya ke playlist.",
                            en = "Type a song title or artist above to add it directly to this playlist.",
                            zh = "在上方搜索框输入歌名或艺人，即可直接添加到此歌单。",
                        )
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
                                contentDescription = if (inside) {
                                    mupaTr(id = "Sudah ditambahkan", en = "Added", zh = "已添加")
                                } else {
                                    mupaTr(id = "Tambahkan", en = "Add", zh = "添加")
                                },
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
internal fun LibraryOfflineArtistSheet(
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
                        text = mupaTr(
                            id = "DI PERANGKATMU · ${tracks.size} LAGU",
                            en = "ON DEVICE · ${tracks.size} SONGS",
                            zh = "设备本地 · ${tracks.size} 首歌曲",
                        ),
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
                        text = mupaTr(
                            id = "Hanya lagu impor & unduhan offline yang tersimpan di HP ini",
                            en = "Only imported & offline songs stored on this device",
                            zh = "仅显示保存在此设备上的导入与离线歌曲",
                        ),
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
                        text = mupaTr(id = "Putar Semua", en = "Play All", zh = "播放全部"),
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
                    val tag = if (tr.sourceType == AudioSourceType.LOCAL) {
                        mupaTr(id = "Lokal", en = "Local", zh = "本地")
                    } else {
                        mupaTr(id = "Offline", en = "Offline", zh = "离线")
                    }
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
internal fun LibraryMultiDownloadSheet(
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
                        text = mupaTr(id = "Unduh Massal Offline", en = "Batch Offline Download", zh = "批量离线下载"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = mupaTr(
                            id = "Pilih dari Artis, Favorit, atau Playlist (paralel 4-segmen)",
                            en = "Pick from Artists, Favorites, or Playlists (4-segment parallel)",
                            zh = "从艺人、收藏或歌单选择（4 分段并发下载）",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = mupaTr(id = "Tutup", en = "Close", zh = "关闭"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    mupaTr(id = "Artis", en = "Artists", zh = "艺人"),
                    mupaTr(
                        id = "Favorit (${uiState.streamingFavorites.size})",
                        en = "Favorites (${uiState.streamingFavorites.size})",
                        zh = "收藏 (${uiState.streamingFavorites.size})",
                    ),
                    mupaTr(
                        id = "Playlist (${uiState.streamingPlaylists.size})",
                        en = "Playlists (${uiState.streamingPlaylists.size})",
                        zh = "歌单 (${uiState.streamingPlaylists.size})",
                    ),
                )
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
                            placeholder = {
                                Text(
                                    mupaTr(
                                        id = "Cari artis (mis. yung kai, Hindia, Billie Eilish)...",
                                        en = "Search artists (e.g. yung kai, Hindia, Billie Eilish)...",
                                        zh = "搜索艺人（例如 yung kai、Hindia、Billie Eilish）...",
                                    ),
                                )
                            },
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
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = mupaTr(id = "Bersihkan", en = "Clear", zh = "清除"),
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = MupaRadii.Pill,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Text(
                            text = if (uiState.batchArtistQuery.isBlank()) {
                                mupaTr(id = "Artis Favoritmu", en = "Your Favorite Artists", zh = "你关注的艺人")
                            } else {
                                mupaTr(id = "Hasil Pencarian Artis", en = "Artist Search Results", zh = "艺人搜索结果")
                            },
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
                                text = mupaTr(
                                    id = "Ketik nama artis di atas untuk mencari dan mengunduh banyak lagunya sekaligus.",
                                    en = "Type an artist name above to search and download multiple songs at once.",
                                    zh = "在上方输入艺人名称，即可搜索并批量下载其歌曲。",
                                ),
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
                                                text = mupaTr(
                                                    id = "Ketuk untuk pilih lagu yang ingin diunduh",
                                                    en = "Tap to select songs to download",
                                                    zh = "点击选择要下载的歌曲",
                                                ),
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
                                        contentDescription = mupaTr(id = "Ganti artis", en = "Change artist", zh = "切换艺人"),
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
                                    text = if (allSelected) {
                                        mupaTr(id = "Batal Semua", en = "Deselect All", zh = "取消全选")
                                    } else {
                                        mupaTr(id = "Pilih Semua", en = "Select All", zh = "全选")
                                    },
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
                                                text = if (already) {
                                                    mupaTr(
                                                        id = "Sudah ada di perangkat ✓",
                                                        en = "Already on device ✓",
                                                        zh = "已保存在设备 ✓",
                                                    )
                                                } else disp.subtitle,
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
                                text = if (pickedTracks.isEmpty()) {
                                    mupaTr(id = "Pilih Lagu Dulu", en = "Select Songs First", zh = "请先选择歌曲")
                                } else {
                                    mupaTr(
                                        id = "Unduh ${pickedTracks.size} Lagu Sekarang",
                                        en = "Download ${pickedTracks.size} Songs Now",
                                        zh = "立即下载 ${pickedTracks.size} 首歌曲",
                                    )
                                },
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
                            text = mupaTr(
                                id = "Belum ada lagu streaming di Favoritmu.",
                                en = "No streaming songs in your Favorites yet.",
                                zh = "你的收藏中暂无在线歌曲。",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    } else if (notDownloadedFavs.isEmpty()) {
                        Text(
                            text = mupaTr(
                                id = "Semua ${uiState.streamingFavorites.size} lagu favoritmu sudah tersimpan offline!",
                                en = "All ${uiState.streamingFavorites.size} favorite songs are already saved offline!",
                                zh = "全部 ${uiState.streamingFavorites.size} 首收藏歌曲已离线保存！",
                            ),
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
                            text = mupaTr(
                                id = "Unduh ${pickedFavs.size} Lagu Favorit",
                                en = "Download ${pickedFavs.size} Favorites",
                                zh = "下载 ${pickedFavs.size} 首收藏歌曲",
                            ),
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
                            text = mupaTr(
                                id = "Belum ada playlist streaming. Buat playlist di Pustaka terlebih dahulu.",
                                en = "No streaming playlists yet. Create one in Library first.",
                                zh = "暂无在线歌单，请先在曲库中创建歌单。",
                            ),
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
                                                mupaTr(
                                                    id = "$pendingCount dari ${pl.tracks.size} lagu belum ada di perangkat",
                                                    en = "$pendingCount of ${pl.tracks.size} songs not yet on device",
                                                    zh = "${pl.tracks.size} 首中有 $pendingCount 首尚未下载",
                                                )
                                            } else {
                                                mupaTr(
                                                    id = "Semua ${pl.tracks.size} lagu sudah ada di perangkat ✓",
                                                    en = "All ${pl.tracks.size} songs already on device ✓",
                                                    zh = "全部 ${pl.tracks.size} 首已保存在设备 ✓",
                                                )
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (pendingCount > 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (pendingCount > 0) {
                                        MupaTextButton(
                                            text = mupaTr(
                                                id = "Unduh ($pendingCount)",
                                                en = "Download ($pendingCount)",
                                                zh = "下载 ($pendingCount)",
                                            ),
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

/**
 * Pembuat Playlist Khusus Mode Offline v5.7.0:
 * - Memilih banyak lagu sekaligus dari gabungan Unduhan + Folder Lokal dengan filter & pencarian instan.
 * - Otomatis tersimpan di `AudioSourceType.LOCAL` sehingga 100% muncul di Mode Offline & siap putar tanpa internet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OfflinePlaylistBuilderSheet(
    downloadedTracks: List<Track>,
    localFolderTracks: List<Track>,
    stripArtistName: Boolean,
    initialName: String = "",
    onCreateAndSave: (name: String, tracks: List<Track>, playNow: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var playlistName by remember(initialName) { mutableStateOf(initialName) }
    var searchQuery by remember { mutableStateOf("") }
    var sourceFilter by remember { mutableStateOf(0) } // 0 = Semua, 1 = Unduhan, 2 = Folder Lokal
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }

    val downloadedIdSet = remember(downloadedTracks) { downloadedTracks.mapTo(HashSet()) { it.id } }
    val allOfflinePool = remember(downloadedTracks, localFolderTracks) {
        val merged = LinkedHashMap<String, Track>(downloadedTracks.size + localFolderTracks.size)
        downloadedTracks.forEach { merged[it.id] = it }
        localFolderTracks.forEach { merged.putIfAbsent(it.id, it) }
        merged.values.toList()
    }
    val filteredPool = remember(allOfflinePool, downloadedTracks, localFolderTracks, sourceFilter, searchQuery) {
        val base = when (sourceFilter) {
            1 -> downloadedTracks
            2 -> localFolderTracks
            else -> allOfflinePool
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) base
        else base.filter { tr ->
            tr.title.contains(q, ignoreCase = true) ||
                tr.artistName.contains(q, ignoreCase = true) ||
                (tr.albumTitle?.contains(q, ignoreCase = true) == true)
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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = mupaTr(id = "Buat Playlist Offline", en = "Create Offline Playlist", zh = "创建离线歌单"),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = mupaTr(
                        id = "Gabungkan lagu Unduhan & Folder Lokal ke playlist khusus offline",
                        en = "Combine Downloads & Local Folders into an offline playlist",
                        zh = "将已下载和本地文件夹歌曲合并为离线歌单",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = playlistName,
                onValueChange = { playlistName = it },
                singleLine = true,
                placeholder = {
                    Text(
                        mupaTr(
                            id = "Nama playlist (mis. Perjalanan, Santai Offline)",
                            en = "Playlist name (e.g. Road Trip, Offline Chill)",
                            zh = "歌单名称（例如 通勤、离线放松）",
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = MupaRadii.ArtworkMedium,
            )

            MupaSegmentedTabs(
                items = listOf(
                    mupaTr(
                        id = "Semua (${allOfflinePool.size})",
                        en = "All (${allOfflinePool.size})",
                        zh = "全部 (${allOfflinePool.size})",
                    ),
                    mupaTr(
                        id = "Unduhan (${downloadedTracks.size})",
                        en = "Downloads (${downloadedTracks.size})",
                        zh = "已下载 (${downloadedTracks.size})",
                    ),
                    mupaTr(
                        id = "Folder (${localFolderTracks.size})",
                        en = "Folders (${localFolderTracks.size})",
                        zh = "文件夹 (${localFolderTracks.size})",
                    ),
                ),
                selectedIndex = sourceFilter,
                onSelect = { sourceFilter = it },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            mupaTr(
                                id = "Cari judul, artis, atau album...",
                                en = "Search title, artist, or album...",
                                zh = "搜索歌名、艺人或专辑...",
                            ),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    modifier = Modifier.weight(1f),
                    shape = MupaRadii.Pill,
                )
                if (filteredPool.isNotEmpty()) {
                    val allVisibleSelected = filteredPool.all { it.id in selectedIds }
                    MupaTextButton(
                        text = if (allVisibleSelected) {
                            mupaTr(id = "Batal", en = "Clear", zh = "取消")
                        } else {
                            mupaTr(id = "Semua", en = "All", zh = "全选")
                        },
                        accent = true,
                        onClick = {
                            selectedIds = if (allVisibleSelected) {
                                selectedIds - filteredPool.mapTo(HashSet()) { it.id }
                            } else {
                                selectedIds + filteredPool.mapTo(HashSet()) { it.id }
                            }
                        },
                    )
                }
            }

            if (filteredPool.isEmpty()) {
                Text(
                    text = if (allOfflinePool.isEmpty()) {
                        mupaTr(
                            id = "Belum ada lagu offline. Unduh lagu atau hubungkan folder lokal terlebih dahulu.",
                            en = "No offline songs yet. Download songs or connect a local folder first.",
                            zh = "暂无离线歌曲，请先下载歌曲或关联本地文件夹。",
                        )
                    } else {
                        mupaTr(
                            id = "Tidak ada lagu offline yang cocok dengan pencarianmu.",
                            en = "No offline songs match your search.",
                            zh = "没有匹配搜索条件的离线歌曲。",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filteredPool, key = { "off_pl_pick_${it.id}" }) { tr ->
                        val checked = tr.id in selectedIds
                        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                        val isDownloaded = tr.id in downloadedIdSet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .clickable {
                                    selectedIds = if (checked) selectedIds - tr.id else selectedIds + tr.id
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedIds = if (isChecked) selectedIds + tr.id else selectedIds - tr.id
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
                                    text = "${disp.subtitle} · ${if (isDownloaded) mupaTr(id = "Unduhan", en = "Downloaded", zh = "已下载") else mupaTr(id = "Folder", en = "Folder", zh = "文件夹")}",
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

            val pickedTracks = remember(allOfflinePool, selectedIds) {
                allOfflinePool.filter { it.id in selectedIds }
            }
            val canSave = playlistName.trim().isNotEmpty()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaSecondaryButton(
                    text = if (pickedTracks.isEmpty()) {
                        mupaTr(id = "Simpan Kosong", en = "Save Empty", zh = "保存空歌单")
                    } else {
                        mupaTr(
                            id = "Simpan (${pickedTracks.size})",
                            en = "Save (${pickedTracks.size})",
                            zh = "保存 (${pickedTracks.size})",
                        )
                    },
                    enabled = canSave,
                    onClick = { onCreateAndSave(playlistName.trim(), pickedTracks, false) },
                    modifier = Modifier.weight(1f),
                )
                MupaPrimaryButton(
                    text = mupaTr(id = "Simpan & Putar", en = "Save & Play", zh = "保存并播放"),
                    icon = Icons.Rounded.PlayArrow,
                    enabled = canSave && pickedTracks.isNotEmpty(),
                    onClick = { onCreateAndSave(playlistName.trim(), pickedTracks, true) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
