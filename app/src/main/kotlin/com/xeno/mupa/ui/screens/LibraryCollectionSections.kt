package com.xeno.mupa.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalSurface
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaCoverCard
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.OfflineArtistBucket
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.offline.OfflineArtistOriginFilter
import com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.isAutoOfflinePlaylistId

/**
 * Item gabungan untuk Grid 2-Kolom `Baru Ditambahkan` pada halaman root Pustaka (Pure Apple Music Library).
 */
internal sealed interface LibraryRecentGridEntry {
    val key: String
    val sortTimestamp: Long
    val isPinned: Boolean

    data class UserPlaylistEntry(
        val playlist: MupaUserPlaylist,
    ) : LibraryRecentGridEntry {
        override val key: String get() = "rec_pl_${playlist.id}"
        override val sortTimestamp: Long get() = playlist.createdAtEpochMs
        override val isPinned: Boolean get() = playlist.isPinned
    }

    data class SavedCollectionEntry(
        val collection: MupaSavedCollection,
    ) : LibraryRecentGridEntry {
        override val key: String get() = "rec_col_${collection.id}"
        override val sortTimestamp: Long get() = collection.savedAtEpochMs
        override val isPinned: Boolean get() = collection.isPinned
    }

    data class AlbumEntry(
        val albumTitle: String,
        val artistName: String,
        val artworkUrl: String?,
        val tracks: List<Track>,
        override val sortTimestamp: Long,
    ) : LibraryRecentGridEntry {
        override val key: String get() = "rec_alb_${albumTitle.lowercase()}_${artistName.lowercase()}"
        override val isPinned: Boolean get() = false
    }

    data class TrackEntry(
        val track: Track,
        val title: String,
        val subtitle: String,
        val indexInRecentPool: Int,
    ) : LibraryRecentGridEntry {
        override val key: String get() = "rec_trk_${track.id}"
        override val sortTimestamp: Long get() = track.dateAddedEpochMs
        override val isPinned: Boolean get() = false
    }
}

/**
 * Halaman Root `Semua` (`LibraryFilterChip.ALL`) — **Hybrid Cepat Apple-Clean**:
 * Akses langsung 1-ketuk tanpa ekstra tap sub-halaman:
 * 1. Kartu **Favorit** cepat (borderless tonal editorial + aksen hati + tombol Putar cepat).
 * 2. Ringkasan cepat **Unduhan Offline** (bila ada lagu unduhan / sedang mengunduh).
 * 3. Seksi **Playlist Kamu** (termasuk Playlist Otomatis Offline `Favorit Offline` & `Unduhan Terbaru`
 *    + toggle ON/OFF-nya saat mode Ponsel/Lokal atau memiliki lagu offline).
 * 4. Seksi **Koleksi Tersimpan** (album & rilisan borderless `156.dp`, `MupaSectionHeader(..., showChevron = true)`).
 * 5. Seksi **Baru Diputar** (shelf borderless `156.dp`) & **Baru Ditambahkan** (grid 2-kolom atau daftar borderless).
 */
internal fun LazyListScope.libraryAllHybridItems(
    uiState: LibraryUiState,
    isGridView: Boolean,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    favoriteTracks: List<Track>,
    autoOfflineEnabled: Boolean,
    libPrefsCtx: Context,
    playlists: List<MupaUserPlaylist>,
    savedPublicPlaylists: List<MupaSavedCollection>,
    savedAlbums: List<MupaSavedCollection>,
    derivedAlbums: List<Triple<String, String, List<Track>>>,
    recentPlayedTracks: List<Track>,
    recentAddedTracks: List<Track>,
    recentlyAddedEntries: List<LibraryRecentGridEntry>,
    onSelectFilterChip: (LibraryFilterChip) -> Unit,
    onOpenCategory: (LibraryTileCategory) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenSavedCollection: (MupaSavedCollection) -> Unit,
    onAddTracksToPlaylistClick: (String) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    // 1. Kartu Favorit Cepat (borderless tonal editorial + aksen hati + Putar cepat)
    item(key = "lib_all_favorites_card") {
        LibraryFavoriteQuickCard(
            favoriteCount = favoriteTracks.size,
            onOpenFavorites = { onOpenCategory(LibraryTileCategory.FAVORITES) },
            onQuickPlay = if (favoriteTracks.isNotEmpty()) {
                { onPlayTrack(favoriteTracks, 0) }
            } else {
                null
            },
        )
    }

    // 2. Ringkasan Cepat Unduhan Offline (hanya saat ada unduhan / proses unduh aktif)
    if (uiState.offlineTracks.isNotEmpty() || uiState.activeDownloads.isNotEmpty()) {
        item(key = "lib_all_downloads_banner") {
            val mbStr = String.format(java.util.Locale.US, "%.1f MB", uiState.offlineTotalBytes / (1024.0 * 1024.0))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaAppleCleanTokens.TonalCardShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                mupaAppleTonalFill(),
                            ),
                        ),
                    )
                    .clickable { onSelectFilterChip(LibraryFilterChip.DOWNLOADS) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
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
                        text = mupaTr(id = "Unduhan Offline", en = "Offline Downloads", zh = "离线下载"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val baseInfo = mupaTr(
                        id = "${uiState.offlineTracks.size} lagu · $mbStr · Siap tanpa internet",
                        en = "${uiState.offlineTracks.size} songs · $mbStr · Ready offline",
                        zh = "${uiState.offlineTracks.size} 首 · $mbStr · 可离线播放",
                    )
                    val activeInfo = if (uiState.activeDownloads.isNotEmpty()) {
                        mupaTr(
                            id = " · Mengunduh ${uiState.activeDownloads.size}",
                            en = " · Downloading ${uiState.activeDownloads.size}",
                            zh = " · 正在下载 ${uiState.activeDownloads.size}",
                        )
                    } else ""
                    Text(
                        text = "$baseInfo$activeInfo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (uiState.offlineTracks.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { onPlayTrack(uiState.offlineTracks, 0) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = mupaTr(
                                id = "Putar unduhan offline",
                                en = "Play offline downloads",
                                zh = "播放离线下载",
                            ),
                            tint = MupaPalette.LogoCharcoal,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    // 3. Seksi Playlist Kamu (termasuk Playlist Otomatis Offline + toggle ON/OFF di mode Lokal/Offline)
    val orderedPlaylists = playlists.sortedByDescending { it.isPinned }
    val orderedSavedPlaylists = savedPublicPlaylists.sortedByDescending { it.isPinned }
    val totalPlaylistsCount = orderedPlaylists.size + orderedSavedPlaylists.size

    item(key = "lib_all_playlists_header") {
        MupaSectionHeader(
            title = mupaTr(id = "Playlist Kamu", en = "Your Playlists", zh = "你的歌单"),
            showChevron = true,
            modifier = Modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSelectFilterChip(LibraryFilterChip.PLAYLISTS) }
                .padding(vertical = 2.dp),
        )
    }

    if (uiState.activeSource == AudioSourceType.LOCAL || uiState.offlineTracks.isNotEmpty()) {
        item(key = "lib_all_auto_offline_toggle") {
            LibraryAutoOfflineToggleCard(
                autoOfflineEnabled = autoOfflineEnabled,
                onToggle = { enabled -> AutoOfflinePlaylistPrefs.setEnabled(libPrefsCtx, enabled) },
            )
        }
    }

    if (totalPlaylistsCount == 0) {
        item(key = "lib_all_playlists_cta") {
            MupaAppleTonalSurface(
                shape = MupaAppleCleanTokens.TonalCardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCreatePlaylistClick),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = mupaTr(id = "Buat Playlist Pertamamu", en = "Create Your First Playlist", zh = "创建你的第一个歌单"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = mupaTr(
                                id = "Susun lagu favorit atau impor dari link publik",
                                en = "Organize favorite tracks or import from public links",
                                zh = "整理喜爱的歌曲或从公开链接导入",
                            ),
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
            }
        }
    } else if (isGridView) {
        item(key = "lib_all_playlists_shelf") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    items = orderedPlaylists.take(8),
                    key = { pl -> "lib_all_pl_card_${pl.id}" },
                ) { pl ->
                    val isAutoPl = isAutoOfflinePlaylistId(pl.id)
                    val subtitle = when {
                        isAutoPl -> mupaTr(
                            id = "Otomatis · ${pl.tracks.size} lagu",
                            en = "Auto · ${pl.tracks.size} songs",
                            zh = "自动 · ${pl.tracks.size} 首",
                        )
                        pl.isPinned -> mupaTr(
                            id = "Disematkan · ${pl.tracks.size} lagu",
                            en = "Pinned · ${pl.tracks.size} songs",
                            zh = "已置顶 · ${pl.tracks.size} 首",
                        )
                        else -> mupaTr(
                            id = "${pl.tracks.size} lagu",
                            en = "${pl.tracks.size} songs",
                            zh = "${pl.tracks.size} 首歌曲",
                        )
                    }
                    Column(
                        modifier = Modifier
                            .width(156.dp)
                            .clip(MupaAppleCleanTokens.ShelfArtworkShape)
                            .clickable { onOpenPlaylist(pl.id) },
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (!pl.customCoverPath.isNullOrBlank()) {
                            MupaArtworkBox(
                                artworkUrl = pl.customCoverPath,
                                contentDescription = pl.name,
                                size = 156.dp,
                                shape = MupaAppleCleanTokens.ShelfArtworkShape,
                            )
                        } else {
                            MupaCollageCover(
                                artworkUrls = pl.tracks.map { it.artworkUrl },
                                size = 156.dp,
                                shape = MupaAppleCleanTokens.ShelfArtworkShape,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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
                items(
                    items = orderedSavedPlaylists.take(4),
                    key = { col -> "lib_all_saved_pl_card_${col.id}" },
                ) { col ->
                    MupaCoverCard(
                        title = col.title,
                        subtitle = col.subtitle.ifBlank {
                            mupaTr(id = "Playlist Tersimpan", en = "Saved Playlist", zh = "已保存歌单")
                        },
                        artworkUrl = col.artworkUrl,
                        size = 156.dp,
                        onClick = { onOpenSavedCollection(col) },
                    )
                }
            }
        }
    } else {
        val previewUserPlaylists = orderedPlaylists.take(5)
        val previewSavedPlaylists = orderedSavedPlaylists.take((6 - previewUserPlaylists.size).coerceAtLeast(0))
        itemsIndexed(
            items = previewUserPlaylists,
            key = { _, pl -> "lib_all_pl_${pl.id}" },
            contentType = { _, _ -> "lib_playlist" },
        ) { idx, pl ->
            LibraryPlaylistRowItem(
                playlist = pl,
                showDivider = idx < previewUserPlaylists.lastIndex || previewSavedPlaylists.isNotEmpty(),
                onOpen = { onOpenPlaylist(pl.id) },
                onAddSongs = { onAddTracksToPlaylistClick(pl.id) },
            )
        }
        itemsIndexed(
            items = previewSavedPlaylists,
            key = { _, col -> "lib_all_spl_${col.id}" },
            contentType = { _, _ -> "lib_saved_playlist" },
        ) { idx, col ->
            LibrarySavedPlaylistRowItem(
                collection = col,
                showDivider = idx < previewSavedPlaylists.lastIndex,
                onOpen = { onOpenSavedCollection(col) },
            )
        }
        val shownPlCount = previewUserPlaylists.size + previewSavedPlaylists.size
        if (totalPlaylistsCount > shownPlCount) {
            item(key = "lib_all_playlists_more") {
                MupaAppleTonalPill(
                    label = mupaTr(
                        id = "Lihat semua ($totalPlaylistsCount)",
                        en = "See all ($totalPlaylistsCount)",
                        zh = "查看全部 ($totalPlaylistsCount)",
                    ),
                    selected = false,
                    onClick = { onSelectFilterChip(LibraryFilterChip.PLAYLISTS) },
                )
            }
        }
    }

    // 4. Seksi Koleksi Tersimpan / Album (borderless 156.dp horizontal shelf)
    val orderedSavedAlbums = savedAlbums.sortedByDescending { it.isPinned }
    if (orderedSavedAlbums.isNotEmpty() || derivedAlbums.isNotEmpty()) {
        item(key = "lib_all_saved_collections_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Koleksi Tersimpan", en = "Saved Collections", zh = "已保存合集"),
                showChevron = true,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectFilterChip(LibraryFilterChip.ALBUMS) }
                    .padding(vertical = 2.dp),
            )
        }
        item(key = "lib_all_saved_collections_shelf") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    items = orderedSavedAlbums.take(8),
                    key = { col -> "lib_all_col_${col.id}" },
                ) { col ->
                    MupaCoverCard(
                        title = col.title,
                        subtitle = col.subtitle.ifBlank { localizeCollectionType(col.collectionType) },
                        artworkUrl = col.artworkUrl,
                        size = 156.dp,
                        onClick = { onOpenSavedCollection(col) },
                    )
                }
                items(
                    items = derivedAlbums.take(8),
                    key = { (albumTitle, artistName, _) -> "lib_all_alb_${albumTitle.lowercase()}_${artistName.lowercase()}" },
                ) { (albumTitle, artistName, grpTracks) ->
                    MupaCoverCard(
                        title = albumTitle,
                        subtitle = artistName,
                        artworkUrl = grpTracks.firstNotNullOfOrNull { it.artworkUrl },
                        size = 156.dp,
                        onClick = { onPlayTrack(grpTracks, 0) },
                    )
                }
            }
        }
    }

    // 5. Seksi Baru Diputar (borderless 156.dp horizontal shelf)
    if (recentPlayedTracks.isNotEmpty()) {
        item(key = "lib_all_recent_played_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Baru Diputar", en = "Recently Played", zh = "最近播放"),
                showChevron = true,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenCategory(LibraryTileCategory.RECENTLY_PLAYED) }
                    .padding(vertical = 2.dp),
            )
        }
        item(key = "lib_all_recent_played_shelf") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    items = recentPlayedTracks.take(12),
                    key = { idx, tr -> "lib_all_rp_${idx}_${tr.id}" },
                ) { idx, tr ->
                    val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                    MupaCoverCard(
                        title = disp.title,
                        subtitle = disp.subtitle,
                        artworkUrl = tr.artworkUrl,
                        size = 156.dp,
                        onClick = { onPlayTrack(recentPlayedTracks, idx) },
                        onLongClick = { onTrackMore(tr) },
                    )
                }
            }
        }
    }

    // 6. Seksi Baru Ditambahkan (mendukung toggle Grid 2-Kolom vs List borderless ber-hairline)
    if (recentAddedTracks.isNotEmpty() || recentlyAddedEntries.isNotEmpty()) {
        item(key = "lib_recently_added_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Baru Ditambahkan", en = "Recently Added", zh = "最近添加"),
                showChevron = true,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenCategory(LibraryTileCategory.RECENTLY_ADDED) }
                    .padding(vertical = 2.dp),
            )
        }

        if (isGridView && recentlyAddedEntries.isNotEmpty()) {
            items(
                items = recentlyAddedEntries.take(10).chunked(2),
                key = { row -> "lib_rec_row_${row.first().key}" },
                contentType = { "lib_recent_grid_row" },
            ) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { entry ->
                        LibraryRecentGridTile(
                            entry = entry,
                            onClick = {
                                when (entry) {
                                    is LibraryRecentGridEntry.UserPlaylistEntry -> onOpenPlaylist(entry.playlist.id)
                                    is LibraryRecentGridEntry.SavedCollectionEntry -> onOpenSavedCollection(entry.collection)
                                    is LibraryRecentGridEntry.AlbumEntry -> onPlayTrack(entry.tracks, 0)
                                    is LibraryRecentGridEntry.TrackEntry -> {
                                        val idx = entry.indexInRecentPool.coerceIn(0, recentAddedTracks.lastIndex.coerceAtLeast(0))
                                        if (recentAddedTracks.isNotEmpty()) {
                                            onPlayTrack(recentAddedTracks, idx)
                                        } else {
                                            onPlayTrack(listOf(entry.track), 0)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            val previewAdded = recentAddedTracks.take(8)
            itemsIndexed(
                items = previewAdded,
                key = { _, tr -> "lib_all_added_${tr.id}" },
                contentType = { _, _ -> "lib_track" },
            ) { idx, tr ->
                val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                MupaTrackRow(
                    title = disp.title,
                    subtitle = disp.subtitle,
                    durationText = disp.durationText,
                    artworkUrl = tr.artworkUrl,
                    isPlaying = tr.id == currentPlayingTrackId,
                    showHairlineDivider = idx < previewAdded.lastIndex,
                    onClick = { onPlayTrack(recentAddedTracks, idx) },
                    onMoreClick = { onTrackMore(tr) },
                    onSwipePlayNext = { onPlayNext(tr) },
                    onSwipeAddToQueue = { onAddToQueue(tr) },
                )
            }
        }
    }
}

/**
 * Kartu Favorit cepat borderless tonal editorial untuk halaman `Semua` Pustaka.
 * Ketuk kartu langsung buka daftar Favorit; tombol Putar cepat di kanan memutar Favorit 1-ketuk.
 */
@Composable
private fun LibraryFavoriteQuickCard(
    favoriteCount: Int,
    onOpenFavorites: () -> Unit,
    onQuickPlay: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MupaAppleCleanTokens.TonalCardShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFFE11D48).copy(alpha = 0.16f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
                        mupaAppleTonalFill(),
                    ),
                ),
            )
            .clickable(onClick = onOpenFavorites)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFFFB7185).copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color(0xFFFF4D6D),
                modifier = Modifier.size(25.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = mupaTr(id = "Favorit", en = "Favorites", zh = "收藏"),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (favoriteCount > 0) {
                    mupaTr(
                        id = "$favoriteCount lagu tersimpan",
                        en = "$favoriteCount saved songs",
                        zh = "$favoriteCount 首收藏歌曲",
                    )
                } else {
                    mupaTr(
                        id = "Ketuk ikon hati pada lagu untuk menyimpan",
                        en = "Tap the heart on any song to save it here",
                        zh = "点击歌曲上的红心即可收藏于此",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onQuickPlay != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onQuickPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = mupaTr(id = "Putar Favorit", en = "Play Favorites", zh = "播放收藏"),
                    tint = MupaPalette.LogoCharcoal,
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LibraryAutoOfflineToggleCard(
    autoOfflineEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    MupaAppleTonalSurface(
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!autoOfflineEnabled) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mupaTr(id = "Playlist Otomatis Offline", en = "Auto Offline Playlists", zh = "自动离线歌单"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = mupaTr(
                        id = "Favorit Offline & Unduhan Terbaru otomatis",
                        en = "Auto Offline Favorites & Recent Downloads",
                        zh = "自动生成离线收藏与最近下载",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = autoOfflineEnabled,
                onCheckedChange = onToggle,
            )
        }
    }
}

@Composable
private fun LibraryPlaylistRowItem(
    playlist: MupaUserPlaylist,
    showDivider: Boolean,
    onOpen: () -> Unit,
    onAddSongs: () -> Unit,
) {
    val isAutoPl = isAutoOfflinePlaylistId(playlist.id)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpen)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!playlist.customCoverPath.isNullOrBlank()) {
                MupaArtworkBox(
                    artworkUrl = playlist.customCoverPath,
                    contentDescription = playlist.name,
                    size = 56.dp,
                    shape = RoundedCornerShape(10.dp),
                )
            } else {
                MupaCollageCover(
                    artworkUrls = playlist.tracks.map { it.artworkUrl },
                    size = 56.dp,
                    shape = RoundedCornerShape(10.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        isAutoPl -> mupaTr(
                            id = "Otomatis · ${playlist.tracks.size} lagu",
                            en = "Auto · ${playlist.tracks.size} songs",
                            zh = "自动 · ${playlist.tracks.size} 首歌曲",
                        )
                        playlist.isPinned -> mupaTr(
                            id = "Disematkan · ${playlist.tracks.size} lagu",
                            en = "Pinned · ${playlist.tracks.size} songs",
                            zh = "已置顶 · ${playlist.tracks.size} 首歌曲",
                        )
                        else -> mupaTr(
                            id = "Playlist · ${playlist.tracks.size} lagu",
                            en = "Playlist · ${playlist.tracks.size} songs",
                            zh = "歌单 · ${playlist.tracks.size} 首歌曲",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!isAutoPl) {
                IconButton(
                    onClick = onAddSongs,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = mupaTr(
                            id = "Tambah lagu ke ${playlist.name}",
                            en = "Add songs to ${playlist.name}",
                            zh = "向 ${playlist.name} 添加歌曲",
                        ),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (showDivider) {
            MupaHairlineDivider(startIndent = 72.dp)
        }
    }
}

@Composable
private fun LibrarySavedPlaylistRowItem(
    collection: MupaSavedCollection,
    showDivider: Boolean,
    onOpen: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpen)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MupaArtworkBox(
                artworkUrl = collection.artworkUrl,
                contentDescription = collection.title,
                size = 56.dp,
                shape = RoundedCornerShape(10.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = collection.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (collection.isPinned) {
                        mupaTr(
                            id = "Disematkan · Playlist Tersimpan · ${collection.subtitle}",
                            en = "Pinned · Saved Playlist · ${collection.subtitle}",
                            zh = "已置顶 · 已保存歌单 · ${collection.subtitle}",
                        )
                    } else {
                        mupaTr(
                            id = "Playlist Tersimpan · ${collection.subtitle}",
                            en = "Saved Playlist · ${collection.subtitle}",
                            zh = "已保存歌单 · ${collection.subtitle}",
                        )
                    },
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
            MupaHairlineDivider(startIndent = 72.dp)
        }
    }
}

@Composable
private fun LibraryRecentGridTile(
    entry: LibraryRecentGridEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title: String
    val subtitle: String
    when (entry) {
        is LibraryRecentGridEntry.UserPlaylistEntry -> {
            title = entry.playlist.name
            subtitle = mupaTr(
                id = "Playlist · ${entry.playlist.tracks.size} lagu",
                en = "Playlist · ${entry.playlist.tracks.size} songs",
                zh = "歌单 · ${entry.playlist.tracks.size} 首",
            )
        }
        is LibraryRecentGridEntry.SavedCollectionEntry -> {
            title = entry.collection.title
            subtitle = entry.collection.subtitle.ifBlank {
                localizeCollectionType(entry.collection.collectionType)
            }
        }
        is LibraryRecentGridEntry.AlbumEntry -> {
            title = entry.albumTitle
            subtitle = entry.artistName
        }
        is LibraryRecentGridEntry.TrackEntry -> {
            title = entry.title
            subtitle = entry.subtitle
        }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            val coverSize = maxWidth
            when (entry) {
                is LibraryRecentGridEntry.UserPlaylistEntry -> {
                    val pl = entry.playlist
                    if (!pl.customCoverPath.isNullOrBlank()) {
                        MupaArtworkBox(
                            artworkUrl = pl.customCoverPath,
                            contentDescription = pl.name,
                            size = coverSize,
                            shape = MupaAppleCleanTokens.ShelfArtworkShape,
                        )
                    } else {
                        MupaCollageCover(
                            artworkUrls = pl.tracks.map { it.artworkUrl },
                            size = coverSize,
                            shape = MupaAppleCleanTokens.ShelfArtworkShape,
                        )
                    }
                }
                is LibraryRecentGridEntry.SavedCollectionEntry -> {
                    MupaArtworkBox(
                        artworkUrl = entry.collection.artworkUrl,
                        contentDescription = entry.collection.title,
                        size = coverSize,
                        shape = MupaAppleCleanTokens.ShelfArtworkShape,
                    )
                }
                is LibraryRecentGridEntry.AlbumEntry -> {
                    MupaArtworkBox(
                        artworkUrl = entry.artworkUrl,
                        contentDescription = entry.albumTitle,
                        size = coverSize,
                        shape = MupaAppleCleanTokens.ShelfArtworkShape,
                    )
                }
                is LibraryRecentGridEntry.TrackEntry -> {
                    MupaArtworkBox(
                        artworkUrl = entry.track.artworkUrl,
                        contentDescription = entry.title,
                        size = coverSize,
                        shape = MupaAppleCleanTokens.ShelfArtworkShape,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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

internal fun LazyListScope.libraryFoldersSectionItems(
    uiState: LibraryUiState,
    inlineQ: String,
    activeInlineQuery: String,
    onImportLocalFolder: () -> Unit,
    onRescanFolders: () -> Unit,
    onClearInlineSearch: () -> Unit,
    onOpenFolderDetail: (Pair<String, List<Track>>) -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
) {
    val singleImportsLabel = mupaText(id = "Impor Satuan", en = "Single Imports", zh = "单个导入")
    val folderEntries = buildList {
        uiState.connectedFolders.forEach { folder ->
            val trks = uiState.localTracksByFolder[folder.treeUriString].orEmpty()
            add(Triple(folder.treeUriString, folder.displayName, trks))
        }
        val singleTracks = uiState.localTracksByFolder[OfflineArtistGrouping.SINGLE_IMPORTS_FOLDER_KEY].orEmpty()
        if (singleTracks.isNotEmpty()) {
            add(Triple(OfflineArtistGrouping.SINGLE_IMPORTS_FOLDER_KEY, singleImportsLabel, singleTracks))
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
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MupaAppleActionButton(
                text = mupaTr(id = "Impor Folder", en = "Import Folder", zh = "导入文件夹"),
                icon = Icons.Rounded.CreateNewFolder,
                filledPrimary = true,
                onClick = onImportLocalFolder,
                modifier = Modifier.weight(1f),
            )
            MupaAppleActionButton(
                text = mupaTr(id = "Pindai Ulang", en = "Rescan", zh = "重新扫描"),
                icon = Icons.Rounded.Refresh,
                filledPrimary = false,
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
                    title = mupaTr(id = "Folder tidak ditemukan", en = "Folder not found", zh = "未找到文件夹"),
                    subtitle = mupaTr(
                        id = "Tidak ada folder yang cocok dengan \"$activeInlineQuery\".",
                        en = "No folders match \"$activeInlineQuery\".",
                        zh = "没有匹配 \"$activeInlineQuery\" 的文件夹。",
                    ),
                    actionLabel = mupaTr(id = "Hapus pencarian", en = "Clear search", zh = "清除搜索"),
                    onAction = onClearInlineSearch,
                )
            } else {
                MupaEmptyState(
                    icon = Icons.Rounded.Folder,
                    title = mupaTr(id = "Belum ada folder lokal", en = "No local folders yet", zh = "暂无本地文件夹"),
                    subtitle = mupaTr(
                        id = "Pilih folder musik di perangkatmu untuk langsung melihat daftar lagu & artis di dalamnya.",
                        en = "Pick a music folder on your device to see its songs & artists right away.",
                        zh = "选择设备上的音乐文件夹，立即浏览其中的歌曲与艺人。",
                    ),
                    actionLabel = mupaTr(id = "Impor Folder", en = "Import Folder", zh = "导入文件夹"),
                    onAction = onImportLocalFolder,
                )
            }
        }
    } else {
        itemsIndexed(
            items = folderEntries,
            key = { _, item -> "lib_folder_${item.first}" },
        ) { idx, (_, folderName, folderTracks) ->
            val folderArtists = remember(folderTracks) {
                OfflineArtistGrouping.groupArtists(folderTracks)
            }
            val folderLyricsCount = folderTracks.count { it.id in uiState.offlineLyricsTrackIds }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenFolderDetail(folderName to folderTracks) }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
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
                        val fldBase = mupaTr(
                            id = "${folderTracks.size} lagu · ${folderArtists.size} artis",
                            en = "${folderTracks.size} songs · ${folderArtists.size} artists",
                            zh = "${folderTracks.size} 首 · ${folderArtists.size} 位艺人",
                        )
                        val fldLyrics = if (folderLyricsCount > 0) {
                            mupaTr(
                                id = " · $folderLyricsCount berlirik",
                                en = " · $folderLyricsCount with lyrics",
                                zh = " · $folderLyricsCount 首含歌词",
                            )
                        } else ""
                        Text(
                            text = "$fldBase$fldLyrics",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (folderTracks.isNotEmpty()) {
                        MupaGlassIconButton(
                            icon = Icons.Rounded.PlayArrow,
                            contentDescription = mupaTr(id = "Putar folder", en = "Play folder", zh = "播放文件夹"),
                            tint = MaterialTheme.colorScheme.primary,
                            size = 36.dp,
                            onClick = { onPlayTrack(folderTracks, 0) },
                        )
                    }
                }
                if (idx < folderEntries.lastIndex) {
                    MupaHairlineDivider(startIndent = 64.dp)
                }
            }
        }
    }
}

internal fun LazyListScope.libraryPinnedAndPlaylistsItems(
    tabFilter: LibraryFilterChip,
    isGridView: Boolean,
    activeSource: AudioSourceType,
    hasOfflineTracks: Boolean,
    inlineQ: String,
    activeInlineQuery: String,
    allTabHasNoMatches: Boolean,
    autoOfflineEnabled: Boolean,
    libPrefsCtx: Context,
    filteredPlaylists: List<MupaUserPlaylist>,
    filteredSavedPublicPlaylists: List<MupaSavedCollection>,
    onOpenPlaylist: (String) -> Unit,
    onOpenSavedCollection: (MupaSavedCollection) -> Unit,
    onAddTracksToPlaylistClick: (String) -> Unit,
    onClearInlineSearch: () -> Unit,
    onCreatePlaylistClick: () -> Unit,
) {
    if (allTabHasNoMatches) {
        item(key = "lib_all_search_empty") {
            MupaEmptyState(
                icon = Icons.Rounded.Search,
                title = mupaTr(id = "Tidak ada hasil di Pustaka", en = "No Library results", zh = "曲库中无结果"),
                subtitle = mupaTr(
                    id = "Tidak ditemukan playlist, album, atau lagu yang cocok dengan \"$activeInlineQuery\".",
                    en = "No playlists, albums, or songs match \"$activeInlineQuery\".",
                    zh = "没有匹配 \"$activeInlineQuery\" 的歌单、专辑或歌曲。",
                ),
                actionLabel = mupaTr(id = "Hapus pencarian", en = "Clear search", zh = "清除搜索"),
                onAction = onClearInlineSearch,
            )
        }
        return
    }

    val showOnRootSearch = tabFilter == LibraryFilterChip.ALL && inlineQ.isNotEmpty()
    val showOnPlaylistsSubPage = tabFilter == LibraryFilterChip.PLAYLISTS

    if (!showOnRootSearch && !showOnPlaylistsSubPage) return

    if (showOnPlaylistsSubPage && (activeSource == AudioSourceType.LOCAL || hasOfflineTracks)) {
        item(key = "lib_auto_offline_toggle_pl_tab") {
            LibraryAutoOfflineToggleCard(
                autoOfflineEnabled = autoOfflineEnabled,
                onToggle = { enabled -> AutoOfflinePlaylistPrefs.setEnabled(libPrefsCtx, enabled) },
            )
        }
    }

    if (filteredPlaylists.isEmpty() && filteredSavedPublicPlaylists.isEmpty() && showOnPlaylistsSubPage) {
        item(key = "lib_playlists_empty") {
            if (inlineQ.isNotEmpty()) {
                MupaEmptyState(
                    icon = Icons.Rounded.Search,
                    title = mupaTr(id = "Playlist tidak ditemukan", en = "Playlist not found", zh = "未找到歌单"),
                    subtitle = mupaTr(
                        id = "Tidak ada playlist yang cocok dengan \"$activeInlineQuery\".",
                        en = "No playlists match \"$activeInlineQuery\".",
                        zh = "没有匹配 \"$activeInlineQuery\" 的歌单。",
                    ),
                    actionLabel = mupaTr(id = "Hapus pencarian", en = "Clear search", zh = "清除搜索"),
                    onAction = onClearInlineSearch,
                )
            } else {
                MupaEmptyState(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = mupaTr(id = "Belum ada playlist", en = "No playlists yet", zh = "暂无歌单"),
                    subtitle = mupaTr(
                        id = "Ketuk tombol + di kanan atas untuk membuat playlist pertamamu, atau simpan Playlist Publik dari Cari.",
                        en = "Tap + at top right to create your first playlist, or save a Public Playlist from Search.",
                        zh = "点击右上角 + 创建你的第一个歌单，或在搜索中保存公开歌单。",
                    ),
                    actionLabel = mupaTr(id = "Buat Playlist", en = "Create Playlist", zh = "创建歌单"),
                    onAction = onCreatePlaylistClick,
                )
            }
        }
    } else {
        if (showOnRootSearch && (filteredPlaylists.isNotEmpty() || filteredSavedPublicPlaylists.isNotEmpty())) {
            item(key = "lib_search_pl_header") {
                MupaAppleSectionHeader(
                    title = mupaTr(id = "Playlist Kamu", en = "Your Playlists", zh = "你的歌单"),
                )
            }
        }
        val orderedPlaylists = filteredPlaylists.sortedByDescending { it.isPinned }
        val orderedSavedPlaylists = filteredSavedPublicPlaylists.sortedByDescending { it.isPinned }

        if (showOnPlaylistsSubPage && isGridView) {
            val gridEntries = buildList<LibraryRecentGridEntry> {
                orderedPlaylists.forEach { add(LibraryRecentGridEntry.UserPlaylistEntry(it)) }
                orderedSavedPlaylists.forEach { add(LibraryRecentGridEntry.SavedCollectionEntry(it)) }
            }
            items(
                items = gridEntries.chunked(2),
                key = { row -> "lib_pl_grid_${row.first().key}" },
                contentType = { "lib_playlist_grid_row" },
            ) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { entry ->
                        LibraryRecentGridTile(
                            entry = entry,
                            onClick = {
                                when (entry) {
                                    is LibraryRecentGridEntry.UserPlaylistEntry -> onOpenPlaylist(entry.playlist.id)
                                    is LibraryRecentGridEntry.SavedCollectionEntry -> onOpenSavedCollection(entry.collection)
                                    else -> Unit
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
            if (orderedPlaylists.isNotEmpty()) {
                itemsIndexed(
                    items = orderedPlaylists,
                    key = { _, pl -> "lib_pl_${pl.id}" },
                    contentType = { _, _ -> "lib_playlist" },
                ) { idx, pl ->
                    LibraryPlaylistRowItem(
                        playlist = pl,
                        showDivider = idx < orderedPlaylists.lastIndex || orderedSavedPlaylists.isNotEmpty(),
                        onOpen = { onOpenPlaylist(pl.id) },
                        onAddSongs = { onAddTracksToPlaylistClick(pl.id) },
                    )
                }
            }
            if (orderedSavedPlaylists.isNotEmpty()) {
                itemsIndexed(
                    items = orderedSavedPlaylists,
                    key = { _, col -> "lib_saved_pl_${col.id}" },
                    contentType = { _, _ -> "lib_saved_playlist" },
                ) { idx, col ->
                    LibrarySavedPlaylistRowItem(
                        collection = col,
                        showDivider = idx < orderedSavedPlaylists.lastIndex,
                        onOpen = { onOpenSavedCollection(col) },
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.libraryArtistsSectionItems(
    activeSource: AudioSourceType,
    isGridView: Boolean,
    inlineQ: String,
    activeInlineQuery: String,
    offlineArtistOrigin: OfflineArtistOriginFilter,
    offlineOriginArtistBuckets: List<OfflineArtistBucket>,
    artistGroups: List<Triple<Artist, Int, List<Track>>>,
    onSelectOfflineArtistOrigin: (OfflineArtistOriginFilter) -> Unit,
    onClearInlineSearch: () -> Unit,
    onOpenOfflineArtist: (Pair<Artist, List<Track>>) -> Unit,
    onOpenArtist: (Artist) -> Unit,
) {
    if (activeSource == AudioSourceType.LOCAL) {
        item(key = "lib_offline_artist_origin_filter") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(OfflineArtistOriginFilter.entries) { origin ->
                    MupaAppleTonalPill(
                        label = origin.localizedLabel(),
                        selected = offlineArtistOrigin == origin,
                        onClick = { onSelectOfflineArtistOrigin(origin) },
                    )
                }
            }
        }

        if (offlineOriginArtistBuckets.isEmpty()) {
            item(key = "lib_offline_artists_empty") {
                if (inlineQ.isNotEmpty()) {
                    MupaEmptyState(
                        icon = Icons.Rounded.Search,
                        title = mupaTr(id = "Artis tidak ditemukan", en = "Artist not found", zh = "未找到艺人"),
                        subtitle = mupaTr(
                            id = "Tidak ada artis yang cocok dengan \"$activeInlineQuery\".",
                            en = "No artists match \"$activeInlineQuery\".",
                            zh = "没有匹配 \"$activeInlineQuery\" 的艺人。",
                        ),
                        actionLabel = mupaTr(id = "Hapus pencarian", en = "Clear search", zh = "清除搜索"),
                        onAction = onClearInlineSearch,
                    )
                } else {
                    MupaEmptyState(
                        icon = Icons.Rounded.Person,
                        title = mupaTr(
                            id = "Belum ada artis di kategori ini",
                            en = "No artists in this category",
                            zh = "此分类暂无艺人",
                        ),
                        subtitle = when (offlineArtistOrigin) {
                            OfflineArtistOriginFilter.DOWNLOADS -> mupaTr(
                                id = "Unduh lagu terlebih dahulu untuk melihat daftar artis unduhan.",
                                en = "Download songs first to see downloaded artists.",
                                zh = "请先下载歌曲以查看已下载艺人。",
                            )
                            OfflineArtistOriginFilter.FOLDERS -> mupaTr(
                                id = "Impor folder atau file audio lokal untuk melihat daftar artis folder.",
                                en = "Import a folder or local audio files to see folder artists.",
                                zh = "导入文件夹或本地音频文件以查看文件夹艺人。",
                            )
                            OfflineArtistOriginFilter.ALL -> mupaTr(
                                id = "Artis dari unduhan & folder lokalmu akan tampil di sini.",
                                en = "Artists from your downloads & local folders appear here.",
                                zh = "来自已下载与本地文件夹的艺人会显示在此处。",
                            )
                        },
                    )
                }
            }
        } else if (isGridView) {
            items(
                items = offlineOriginArtistBuckets.chunked(3),
                key = { row -> "off_art_grid_${row.first().artist.id}" },
            ) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { bucket ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MupaRadii.ArtworkMedium)
                                .clickable { onOpenOfflineArtist(bucket.artist to bucket.tracks) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MupaArtworkBox(
                                artworkUrl = bucket.artist.artworkUrl,
                                contentDescription = bucket.artist.name,
                                size = 86.dp,
                                shape = CircleShape,
                                iconSize = 26.dp,
                            )
                            Text(
                                text = bucket.artist.name,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = mupaTr(
                                    id = "${bucket.tracks.size} lagu · ${localizeOfflineSourceBadge(bucket.sourceBadge)}",
                                    en = "${bucket.tracks.size} songs · ${localizeOfflineSourceBadge(bucket.sourceBadge)}",
                                    zh = "${bucket.tracks.size} 首 · ${localizeOfflineSourceBadge(bucket.sourceBadge)}",
                                ),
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
            itemsIndexed(
                items = offlineOriginArtistBuckets,
                key = { _, bucket -> "off_art_row_${bucket.artist.id}" },
            ) { idx, bucket ->
                val rowBase = mupaTr(
                    id = "${bucket.tracks.size} lagu · ${localizeOfflineSourceBadge(bucket.sourceBadge)}",
                    en = "${bucket.tracks.size} songs · ${localizeOfflineSourceBadge(bucket.sourceBadge)}",
                    zh = "${bucket.tracks.size} 首 · ${localizeOfflineSourceBadge(bucket.sourceBadge)}",
                )
                val rowLyrics = if (bucket.lyricsCount > 0) {
                    mupaTr(
                        id = " · ${bucket.lyricsCount} berlirik",
                        en = " · ${bucket.lyricsCount} with lyrics",
                        zh = " · ${bucket.lyricsCount} 首含歌词",
                    )
                } else ""
                OfflineArtistRowItem(
                    bucket = bucket,
                    subtitle = "$rowBase$rowLyrics",
                    showDivider = idx < offlineOriginArtistBuckets.lastIndex,
                    onClick = { onOpenOfflineArtist(bucket.artist to bucket.tracks) },
                )
            }
        }
    } else if (artistGroups.isEmpty()) {
        item(key = "lib_artists_empty") {
            if (inlineQ.isNotEmpty()) {
                MupaEmptyState(
                    icon = Icons.Rounded.Search,
                    title = mupaTr(id = "Artis tidak ditemukan", en = "Artist not found", zh = "未找到艺人"),
                    subtitle = mupaTr(
                        id = "Tidak ada artis yang cocok dengan \"$activeInlineQuery\".",
                        en = "No artists match \"$activeInlineQuery\".",
                        zh = "没有匹配 \"$activeInlineQuery\" 的艺人。",
                    ),
                    actionLabel = mupaTr(id = "Hapus pencarian", en = "Clear search", zh = "清除搜索"),
                    onAction = onClearInlineSearch,
                )
            } else {
                MupaEmptyState(
                    icon = Icons.Rounded.Person,
                    title = mupaTr(id = "Belum ada artis", en = "No artists yet", zh = "暂无艺人"),
                    subtitle = mupaTr(
                        id = "Artis dari lagumu akan tampil di sini.",
                        en = "Artists from your songs will appear here.",
                        zh = "你歌曲中的艺人会显示在此处。",
                    ),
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { (artist, count, grpTracks) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MupaRadii.ArtworkMedium)
                            .clickable {
                                if (artist.sourceType == AudioSourceType.STREAMING && activeSource == AudioSourceType.STREAMING) {
                                    onOpenArtist(artist)
                                } else {
                                    onOpenOfflineArtist(artist to grpTracks)
                                }
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = artist.artworkUrl,
                            contentDescription = artist.name,
                            size = 86.dp,
                            shape = CircleShape,
                            iconSize = 26.dp,
                        )
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = mupaTr(id = "$count lagu", en = "$count songs", zh = "$count 首歌曲"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    } else {
        itemsIndexed(
            items = artistGroups,
            key = { _, item -> "lib_art_${item.first.id}" },
        ) { idx, (artist, count, grpTracks) ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (artist.sourceType == AudioSourceType.STREAMING && activeSource == AudioSourceType.STREAMING) {
                                onOpenArtist(artist)
                            } else {
                                onOpenOfflineArtist(artist to grpTracks)
                            }
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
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
                            text = mupaTr(id = "Artis · $count lagu", en = "Artist · $count songs", zh = "艺人 · $count 首歌曲"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (idx < artistGroups.lastIndex) {
                    MupaHairlineDivider(startIndent = 68.dp)
                }
            }
        }
    }
}

internal fun LazyListScope.libraryAlbumsAndSongsItems(
    uiState: LibraryUiState,
    tabFilter: LibraryFilterChip,
    isGridView: Boolean,
    inlineQ: String,
    activeInlineQuery: String,
    allTabHasNoMatches: Boolean,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    filteredSavedAlbums: List<MupaSavedCollection>,
    albumGroups: List<Triple<String, String, List<Track>>>,
    filteredTracks: List<Track>,
    onOpenSavedCollection: (MupaSavedCollection) -> Unit,
    onClearInlineSearch: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)? = null,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onImportLocalFiles: () -> Unit,
    onImportLocalFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onRescanFolders: () -> Unit,
    onResetLocalLibrary: () -> Unit,
) {
    val showOnRootSearch = tabFilter == LibraryFilterChip.ALL && inlineQ.isNotEmpty()

    if (!allTabHasNoMatches && showOnRootSearch && filteredSavedAlbums.isNotEmpty()) {
        item(key = "lib_search_alb_header") {
            MupaAppleSectionHeader(
                title = mupaTr(id = "Album", en = "Albums", zh = "专辑"),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        val orderedSaved = filteredSavedAlbums.sortedByDescending { it.isPinned }
        itemsIndexed(
            items = orderedSaved,
            key = { _, col -> "lib_all_saved_alb_${col.id}" },
        ) { idx, col ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenSavedCollection(col) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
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
                            text = if (col.isPinned) {
                                mupaTr(
                                    id = "Disematkan · ${col.collectionType} Tersimpan · ${col.subtitle}",
                                    en = "Pinned · Saved ${localizeCollectionType(col.collectionType)} · ${col.subtitle}",
                                    zh = "已置顶 · 已保存${localizeCollectionType(col.collectionType)} · ${col.subtitle}",
                                )
                            } else {
                                mupaTr(
                                    id = "${col.collectionType} Tersimpan · ${col.subtitle}",
                                    en = "Saved ${localizeCollectionType(col.collectionType)} · ${col.subtitle}",
                                    zh = "已保存${localizeCollectionType(col.collectionType)} · ${col.subtitle}",
                                )
                            },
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
                if (idx < orderedSaved.lastIndex) {
                    MupaHairlineDivider(startIndent = 70.dp)
                }
            }
        }
    }

    if (tabFilter == LibraryFilterChip.ALBUMS) {
        val orderedSaved = filteredSavedAlbums.sortedByDescending { it.isPinned }
        if (orderedSaved.isNotEmpty()) {
            itemsIndexed(
                items = orderedSaved,
                key = { _, col -> "lib_saved_alb_${col.id}" },
            ) { idx, col ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenSavedCollection(col) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = col.artworkUrl,
                            contentDescription = col.title,
                            size = 56.dp,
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
                                text = mupaTr(
                                    id = "${col.collectionType} Tersimpan · ${col.subtitle} · ${col.tracks.size} lagu",
                                    en = "Saved ${localizeCollectionType(col.collectionType)} · ${col.subtitle} · ${col.tracks.size} songs",
                                    zh = "已保存${localizeCollectionType(col.collectionType)} · ${col.subtitle} · ${col.tracks.size} 首歌曲",
                                ),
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
                    if (idx < orderedSaved.lastIndex || (!isGridView && albumGroups.isNotEmpty())) {
                        MupaHairlineDivider(startIndent = 72.dp)
                    }
                }
            }
        }
        if (albumGroups.isEmpty() && filteredSavedAlbums.isEmpty()) {
            item(key = "lib_albums_empty") {
                if (inlineQ.isNotEmpty()) {
                    MupaEmptyState(
                        icon = Icons.Rounded.Search,
                        title = mupaTr(id = "Album tidak ditemukan", en = "Album not found", zh = "未找到专辑"),
                        subtitle = mupaTr(
                            id = "Tidak ada album yang cocok dengan \"$activeInlineQuery\".",
                            en = "No albums match \"$activeInlineQuery\".",
                            zh = "没有匹配 \"$activeInlineQuery\" 的专辑。",
                        ),
                        actionLabel = mupaTr(id = "Hapus pencarian", en = "Clear search", zh = "清除搜索"),
                        onAction = onClearInlineSearch,
                    )
                } else {
                    MupaEmptyState(
                        icon = Icons.Rounded.Album,
                        title = mupaTr(id = "Belum ada album", en = "No albums yet", zh = "暂无专辑"),
                        subtitle = mupaTr(
                            id = "Album dari koleksi lagumu akan tampil di sini.",
                            en = "Albums from your collection will appear here.",
                            zh = "你曲库中的专辑会显示在此处。",
                        ),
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
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { (albumTitle, artistName, grpTracks) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onPlayTrack(grpTracks, 0) },
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = grpTracks.firstNotNullOfOrNull { it.artworkUrl },
                                    contentDescription = albumTitle,
                                    size = maxWidth,
                                    shape = MupaAppleCleanTokens.ShelfArtworkShape,
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = albumTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = mupaTr(
                                        id = "$artistName · ${grpTracks.size} lagu",
                                        en = "$artistName · ${grpTracks.size} songs",
                                        zh = "$artistName · ${grpTracks.size} 首",
                                    ),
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
            itemsIndexed(
                items = albumGroups,
                key = { _, item -> "lib_alb_${item.first}_${item.second}" },
            ) { idx, (albumTitle, artistName, grpTracks) ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPlayTrack(grpTracks, 0) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = grpTracks.firstNotNullOfOrNull { it.artworkUrl },
                            contentDescription = albumTitle,
                            size = 56.dp,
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
                                text = mupaTr(
                                    id = "$artistName · ${grpTracks.size} lagu",
                                    en = "$artistName · ${grpTracks.size} songs",
                                    zh = "$artistName · ${grpTracks.size} 首歌曲",
                                ),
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
                    if (idx < albumGroups.lastIndex) {
                        MupaHairlineDivider(startIndent = 72.dp)
                    }
                }
            }
        }
    }

    if (!allTabHasNoMatches && (showOnRootSearch || tabFilter == LibraryFilterChip.SONGS)) {
        if (showOnRootSearch && filteredTracks.isNotEmpty()) {
            item(key = "lib_songs_subhead") {
                MupaAppleSectionHeader(
                    title = mupaTr(id = "Lagu", en = "Songs", zh = "歌曲"),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (tabFilter == LibraryFilterChip.SONGS && filteredTracks.isNotEmpty()) {
            item(key = "lib_songs_play_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaAppleActionButton(
                        text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                        icon = Icons.Rounded.PlayArrow,
                        filledPrimary = true,
                        onClick = { onPlayTrack(filteredTracks, 0) },
                        modifier = Modifier.weight(1f),
                    )
                    MupaAppleActionButton(
                        text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                        icon = Icons.Rounded.Shuffle,
                        filledPrimary = false,
                        onClick = {
                            val src = if (uiState.activeSource == AudioSourceType.LOCAL) {
                                QueueSource.Local("Lagu Lokal")
                            } else {
                                QueueSource.PlaylistOrAlbum("library_songs", "Pustaka")
                            }
                            if (onPlayShuffled != null) {
                                onPlayShuffled(filteredTracks, src)
                            } else {
                                onPlayTrack(filteredTracks.shuffled(), 0)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (filteredTracks.isEmpty()) {
            if (inlineQ.isNotEmpty() || tabFilter == LibraryFilterChip.SONGS) {
                item(key = "lib_songs_empty") {
                    if (inlineQ.isNotEmpty()) {
                        MupaEmptyState(
                            icon = Icons.Rounded.Search,
                            title = mupaTr(id = "Lagu tidak ditemukan", en = "Song not found", zh = "未找到歌曲"),
                            subtitle = mupaTr(
                                id = "Tidak ada lagu yang cocok dengan \"$activeInlineQuery\".",
                                en = "No songs match \"$activeInlineQuery\".",
                                zh = "没有匹配 \"$activeInlineQuery\" 的歌曲。",
                            ),
                            actionLabel = mupaTr(id = "Hapus pencarian", en = "Clear search", zh = "清除搜索"),
                            onAction = onClearInlineSearch,
                        )
                    } else {
                        MupaEmptyState(
                            icon = Icons.Rounded.MusicNote,
                            title = mupaTr(id = "Belum ada lagu", en = "No songs yet", zh = "暂无歌曲"),
                            subtitle = mupaTr(
                                id = "Lagu yang kamu favoritkan atau impor akan muncul di sini.",
                                en = "Songs you favorite or import will appear here.",
                                zh = "你收藏或导入的歌曲会显示在此处。",
                            ),
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = filteredTracks,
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
                    showHairlineDivider = index < filteredTracks.lastIndex,
                    onClick = { onPlayTrack(filteredTracks, index) },
                    onMoreClick = { onTrackMore(track) },
                    onSwipePlayNext = { onPlayNext(track) },
                    onSwipeAddToQueue = { onAddToQueue(track) },
                )
            }
        }
    }

    if (uiState.activeSource == AudioSourceType.LOCAL && (tabFilter == LibraryFilterChip.ALL || tabFilter == LibraryFilterChip.SONGS || tabFilter == LibraryFilterChip.FOLDERS)) {
        item(key = "lib_local_actions") {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaAppleActionButton(
                        text = mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲"),
                        icon = Icons.Rounded.FileUpload,
                        filledPrimary = false,
                        onClick = onImportLocalFiles,
                        modifier = Modifier.weight(1f),
                    )
                    MupaAppleActionButton(
                        text = mupaTr(id = "Import Folder", en = "Import Folder", zh = "导入文件夹"),
                        icon = Icons.Rounded.CreateNewFolder,
                        filledPrimary = false,
                        onClick = onImportLocalFolder,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (uiState.connectedFolders.isNotEmpty()) {
                    MupaAppleTonalSurface(
                        shape = MupaAppleCleanTokens.TonalCardShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = mupaTr(
                                    id = "FOLDER TERHUBUNG (${uiState.connectedFolders.size})",
                                    en = "CONNECTED FOLDERS (${uiState.connectedFolders.size})",
                                    zh = "已关联文件夹 (${uiState.connectedFolders.size})",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            uiState.connectedFolders.forEachIndexed { idx, folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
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
                                            text = mupaTr(
                                                id = "${folder.trackCount} lagu · hapus untuk auto-reset",
                                                en = "${folder.trackCount} songs · remove to auto-reset",
                                                zh = "${folder.trackCount} 首 · 移除将自动重置",
                                            ),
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
                                            contentDescription = mupaTr(
                                                id = "Hapus folder ${folder.displayName}",
                                                en = "Remove folder ${folder.displayName}",
                                                zh = "移除文件夹 ${folder.displayName}",
                                            ),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                                if (idx < uiState.connectedFolders.lastIndex) {
                                    MupaHairlineDivider(startIndent = 28.dp)
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaAppleTonalPill(
                            label = mupaTr(id = "Pindai Ulang", en = "Rescan", zh = "重新扫描"),
                            selected = false,
                            leadingIcon = Icons.Rounded.Refresh,
                            onClick = onRescanFolders,
                            modifier = Modifier.weight(1f),
                        )
                        MupaAppleTonalPill(
                            label = mupaTr(id = "Reset Lokal", en = "Reset Local", zh = "重置本地"),
                            selected = false,
                            leadingIcon = Icons.Rounded.DeleteOutline,
                            onClick = onResetLocalLibrary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else if (uiState.tracks.isNotEmpty()) {
                    MupaAppleTonalPill(
                        label = mupaTr(id = "Reset Pustaka Lokal", en = "Reset Local Library", zh = "重置本地曲库"),
                        selected = false,
                        leadingIcon = Icons.Rounded.DeleteOutline,
                        onClick = onResetLocalLibrary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
