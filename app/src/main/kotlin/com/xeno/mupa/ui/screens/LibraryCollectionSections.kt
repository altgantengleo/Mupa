package com.xeno.mupa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalSurface
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaCoverCard
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaFullBleed
import com.xeno.mupa.core.designsystem.component.mupaHorizontalShelfItemMotion
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.ui.collection.fliesToPage

/**
 * Item gabungan untuk Grid 2-Kolom `Baru Ditambahkan` pada halaman root Pustaka (Pure Apple Music Library).
 */
internal sealed interface LibraryRecentGridEntry {
    val key: String

    /** Halaman yang dibuka kartu ini; kosong untuk lagu tunggal, yang langsung diputar. */
    val pageId: String? get() = null
    val sortTimestamp: Long
    val isPinned: Boolean

    data class UserPlaylistEntry(
        val playlist: MupaUserPlaylist,
    ) : LibraryRecentGridEntry {
        override val key: String get() = "rec_pl_${playlist.id}"
        override val pageId: String get() = playlist.id
        override val sortTimestamp: Long get() = playlist.createdAtEpochMs
        override val isPinned: Boolean get() = playlist.isPinned
    }

    data class SavedCollectionEntry(
        val collection: MupaSavedCollection,
    ) : LibraryRecentGridEntry {
        override val key: String get() = "rec_col_${collection.id}"
        override val pageId: String get() = collection.id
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
        override val pageId: String get() = songAlbumId(albumTitle, artistName)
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
 * 3. Seksi **Playlist Kamu** (playlist pengguna & playlist tersimpan; Playlist Otomatis Offline berada eksklusif di tab `Unduhan`).
 * 4. Seksi **Koleksi Tersimpan** (album & rilisan borderless `156.dp`, `MupaSectionHeader(..., showChevron = true)`).
 * 5. Seksi **Baru Diputar** (shelf borderless `156.dp`) & **Baru Ditambahkan** (grid 2-kolom atau daftar borderless).
 */
internal fun LazyListScope.libraryAllHybridItems(
    uiState: LibraryUiState,
    isGridView: Boolean,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    favoriteTracks: List<Track>,
    playlists: List<MupaUserPlaylist>,
    savedPublicPlaylists: List<MupaSavedCollection>,
    savedAlbums: List<MupaSavedCollection>,
    derivedAlbums: List<Triple<String, String, List<Track>>>,
    recentPlayedTracks: List<Track>,
    recentAddedTracks: List<Track>,
    recentlyAddedEntries: List<LibraryRecentGridEntry>,
    sortHead: @Composable (title: String, onOpen: (() -> Unit)?) -> Unit,
    onSelectFilterChip: (LibraryFilterChip) -> Unit,
    onOpenCategory: (LibraryTileCategory) -> Unit,
    onOpenPage: (String) -> Unit,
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

    // 3. Seksi Playlist Kamu (playlist pengguna & tersimpan)
    val orderedPlaylists = playlists.sortedByDescending { it.isPinned }
    val orderedSavedPlaylists = savedPublicPlaylists.sortedByDescending { it.isPinned }
    val totalPlaylistsCount = orderedPlaylists.size + orderedSavedPlaylists.size

    item(key = "lib_all_playlists_header") {
        sortHead(mupaTr(id = "Playlist Kamu", en = "Your Playlists", zh = "你的歌单")) { onSelectFilterChip(LibraryFilterChip.PLAYLISTS) }
    }

    if (totalPlaylistsCount == 0) {
        item(key = "lib_all_playlists_cta") {
            MupaAppleTonalSurface(
                shape = MupaAppleCleanTokens.TonalCardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaAppleCleanTokens.TonalCardShape)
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
            val plRowState = rememberLazyListState()
            LazyRow(
                state = plRowState,
                modifier = Modifier.mupaFullBleed(),
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    items = orderedPlaylists.take(8),
                    key = { pl -> "lib_all_pl_card_${pl.id}" },
                ) { pl ->
                    val itemKey = "lib_all_pl_card_${pl.id}"
                    val subtitle = if (pl.isPinned) {
                        mupaTr(
                            id = "Disematkan · ${pl.tracks.size} lagu",
                            en = "Pinned · ${pl.tracks.size} songs",
                            zh = "已置顶 · ${pl.tracks.size} 首",
                        )
                    } else {
                        mupaTr(
                            id = "${pl.tracks.size} lagu",
                            en = "${pl.tracks.size} songs",
                            zh = "${pl.tracks.size} 首歌曲",
                        )
                    }
                    Column(
                        modifier = Modifier
                            .animateItem(placementSpec = MupaMotion.spatialDefaultSpring())
                            .mupaHorizontalShelfItemMotion(plRowState, itemKey)
                            .width(156.dp)
                            .clip(MupaAppleCleanTokens.ShelfArtworkShape)
                            .clickable { onOpenPage(pl.id) },
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (!pl.customCoverPath.isNullOrBlank()) {
                            MupaArtworkBox(
                                artworkUrl = pl.customCoverPath,
                                contentDescription = pl.name,
                                size = 156.dp,
                                shape = MupaAppleCleanTokens.ShelfArtworkShape,
                                modifier = Modifier.fliesToPage(pl.id, 14.dp),
                            )
                        } else {
                            MupaCollageCover(
                                artworkUrls = pl.tracks.map { it.artworkUrl },
                                size = 156.dp,
                                shape = MupaAppleCleanTokens.ShelfArtworkShape,
                                modifier = Modifier.fliesToPage(pl.id, 14.dp),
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
                        onClick = { onOpenPage(col.id) },
                        coverModifier = Modifier.fliesToPage(col.id, 14.dp),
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
                onOpen = { onOpenPage(pl.id) },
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
                onOpen = { onOpenPage(col.id) },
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
            val colRowState = rememberLazyListState()
            LazyRow(
                state = colRowState,
                modifier = Modifier.mupaFullBleed(),
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    items = orderedSavedAlbums.take(8),
                    key = { col -> "lib_all_col_${col.id}" },
                ) { col ->
                    val itemKey = "lib_all_col_${col.id}"
                    MupaCoverCard(
                        title = col.title,
                        subtitle = col.subtitle.ifBlank { localizeCollectionType(col.collectionType) },
                        artworkUrl = col.artworkUrl,
                        size = 156.dp,
                        modifier = Modifier
                            .animateItem(placementSpec = MupaMotion.spatialDefaultSpring())
                            .mupaHorizontalShelfItemMotion(colRowState, itemKey),
                        onClick = { onOpenPage(col.id) },
                        coverModifier = Modifier.fliesToPage(col.id, 14.dp),
                    )
                }
                items(
                    items = derivedAlbums.take(8),
                    key = { (albumTitle, artistName, _) -> "lib_all_alb_${albumTitle.lowercase()}_${artistName.lowercase()}" },
                ) { (albumTitle, artistName, grpTracks) ->
                    val itemKey = "lib_all_alb_${albumTitle.lowercase()}_${artistName.lowercase()}"
                    val pageId = songAlbumId(albumTitle, artistName)
                    MupaCoverCard(
                        title = albumTitle,
                        subtitle = artistName,
                        artworkUrl = grpTracks.firstNotNullOfOrNull { it.artworkUrl },
                        size = 156.dp,
                        modifier = Modifier
                            .animateItem(placementSpec = MupaMotion.spatialDefaultSpring())
                            .mupaHorizontalShelfItemMotion(colRowState, itemKey),
                        onClick = { onOpenPage(pageId) },
                        coverModifier = Modifier.fliesToPage(pageId, 14.dp),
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
            val rpRowState = rememberLazyListState()
            LazyRow(
                state = rpRowState,
                modifier = Modifier.mupaFullBleed(),
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    items = recentPlayedTracks.take(12),
                    key = { idx, tr -> "lib_all_rp_${idx}_${tr.id}" },
                ) { idx, tr ->
                    val itemKey = "lib_all_rp_${idx}_${tr.id}"
                    val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                    MupaCoverCard(
                        title = disp.title,
                        subtitle = disp.subtitle,
                        artworkUrl = tr.artworkUrl,
                        size = 156.dp,
                        modifier = Modifier
                            .animateItem(placementSpec = MupaMotion.spatialDefaultSpring())
                            .mupaHorizontalShelfItemMotion(rpRowState, itemKey),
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
                                    is LibraryRecentGridEntry.UserPlaylistEntry,
                                    is LibraryRecentGridEntry.SavedCollectionEntry,
                                    is LibraryRecentGridEntry.AlbumEntry,
                                    -> entry.pageId?.let(onOpenPage)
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
