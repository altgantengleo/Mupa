package com.xeno.mupa.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.OfflineArtistBucket
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.offline.OfflineArtistOriginFilter
import com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist

internal fun LazyListScope.libraryPinnedHeroAndControlsItems(
    uiState: LibraryUiState,
    tabFilter: LibraryFilterChip,
    inlineQ: String,
    activeInlineQuery: String,
    cachedFavoriteTracks: List<Track>,
    hasRecentPlayed: Boolean,
    recentPool: List<Track>,
    recentCovers: List<String>,
    filteredPlaylistsCount: Int,
    filteredSavedPublicPlaylistsCount: Int,
    offlineOriginArtistCount: Int,
    artistGroupsCount: Int,
    albumGroupsCount: Int,
    filteredSavedAlbumsCount: Int,
    filteredTracksCount: Int,
    onOpenCategory: (LibraryTileCategory) -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onSelectFilterChip: (LibraryFilterChip) -> Unit,
    onOpenFilterSheet: () -> Unit,
) {
    if (tabFilter == LibraryFilterChip.ALL && inlineQ.isEmpty()) {
        item(key = "lib_pinned_hero_row") {
            val libAppearance = LocalMupaAppearance.current
            val favHeroSpec = libAppearance.themePreset.paletteSpec()
            val favHeroGradient = when {
                libAppearance.isOledMode -> listOf(Color(0xFF15151C), Color(0xFF0A0A0E))
                libAppearance.themePreset == MupaThemePreset.AMBER ->
                    listOf(Color(0xFFA63A27), Color(0xFF5E221D), Color(0xFF28161A))
                else ->
                    listOf(favHeroSpec.previewBgMid, favHeroSpec.previewBgStart, favHeroSpec.previewBgEnd)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
                                text = mupaTr(id = "Favorit", en = "Favorites", zh = "收藏"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MupaPalette.LogoCream,
                            )
                        }
                        Text(
                            text = mupaTr(
                                id = "${cachedFavoriteTracks.size} lagu tersimpan",
                                en = "${cachedFavoriteTracks.size} saved songs",
                                zh = "${cachedFavoriteTracks.size} 首收藏歌曲",
                            ),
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
                                contentDescription = mupaTr(id = "Putar Favorit", en = "Play Favorites", zh = "播放收藏"),
                                tint = MupaPalette.LogoCharcoal,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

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
                            text = if (hasRecentPlayed) {
                                mupaTr(id = "Baru Diputar", en = "Recently Played", zh = "最近播放")
                            } else {
                                mupaTr(id = "Terbaru", en = "Recent", zh = "最新")
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = mupaTr(
                                id = "${recentPool.size} lagu",
                                en = "${recentPool.size} songs",
                                zh = "${recentPool.size} 首歌曲",
                            ),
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
                            text = mupaTr(id = "Unduhan Offline", en = "Offline Downloads", zh = "离线下载"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val offlineBannerBase = mupaTr(
                            id = "${uiState.offlineTracks.size} lagu · $mbStr · Siap tanpa internet",
                            en = "${uiState.offlineTracks.size} songs · $mbStr · Ready offline",
                            zh = "${uiState.offlineTracks.size} 首 · $mbStr · 可离线播放",
                        )
                        val offlineBannerActive = if (uiState.activeDownloads.isNotEmpty()) {
                            mupaTr(
                                id = " · Mengunduh ${uiState.activeDownloads.size}",
                                en = " · Downloading ${uiState.activeDownloads.size}",
                                zh = " · 正在下载 ${uiState.activeDownloads.size}",
                            )
                        } else ""
                        Text(
                            text = "$offlineBannerBase$offlineBannerActive",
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
    }

    item(key = "lib_collection_controls") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = when (tabFilter) {
                        LibraryFilterChip.ALL -> if (inlineQ.isNotEmpty()) {
                            mupaTr(
                                id = "Hasil untuk \"$activeInlineQuery\"",
                                en = "Results for \"$activeInlineQuery\"",
                                zh = "\"$activeInlineQuery\" 的结果",
                            )
                        } else {
                            mupaTr(id = "Koleksimu", en = "Your Collection", zh = "你的收藏")
                        }
                        LibraryFilterChip.DOWNLOADS -> mupaTr(
                            id = "Unduhan Offline (${uiState.offlineTracks.size})",
                            en = "Offline Downloads (${uiState.offlineTracks.size})",
                            zh = "离线下载 (${uiState.offlineTracks.size})",
                        )
                        LibraryFilterChip.FOLDERS -> mupaTr(
                            id = "Folder Perangkat (${uiState.connectedFolders.size})",
                            en = "Device Folders (${uiState.connectedFolders.size})",
                            zh = "设备文件夹 (${uiState.connectedFolders.size})",
                        )
                        LibraryFilterChip.PLAYLISTS -> mupaTr(
                            id = "Playlist (${filteredPlaylistsCount + filteredSavedPublicPlaylistsCount})",
                            en = "Playlists (${filteredPlaylistsCount + filteredSavedPublicPlaylistsCount})",
                            zh = "歌单 (${filteredPlaylistsCount + filteredSavedPublicPlaylistsCount})",
                        )
                        LibraryFilterChip.ARTISTS -> {
                            val artCount = if (uiState.activeSource == AudioSourceType.LOCAL) offlineOriginArtistCount else artistGroupsCount
                            mupaTr(id = "Artis ($artCount)", en = "Artists ($artCount)", zh = "艺人 ($artCount)")
                        }
                        LibraryFilterChip.ALBUMS -> mupaTr(
                            id = "Album (${albumGroupsCount + filteredSavedAlbumsCount})",
                            en = "Albums (${albumGroupsCount + filteredSavedAlbumsCount})",
                            zh = "专辑 (${albumGroupsCount + filteredSavedAlbumsCount})",
                        )
                        LibraryFilterChip.SONGS -> mupaTr(
                            id = "Semua Lagu ($filteredTracksCount)",
                            en = "All Songs ($filteredTracksCount)",
                            zh = "全部歌曲 ($filteredTracksCount)",
                        )
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${uiState.sort.localizedLabel()}${if (uiState.favoritesOnlyInList) mupaTr(id = " · Favorit saja", en = " · Favorites only", zh = " · 仅收藏") else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MupaFilterChip(
                    label = mupaTr(id = "Urutkan", en = "Sort", zh = "排序"),
                    selected = uiState.favoritesOnlyInList,
                    leadingIcon = Icons.Rounded.Tune,
                    onClick = onOpenFilterSheet,
                )
            }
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MupaPrimaryButton(
                text = mupaTr(id = "Impor Folder", en = "Import Folder", zh = "导入文件夹"),
                icon = Icons.Rounded.CreateNewFolder,
                onClick = onImportLocalFolder,
                modifier = Modifier.weight(1f),
            )
            MupaSecondaryButton(
                text = mupaTr(id = "Pindai Ulang", en = "Rescan", zh = "重新扫描"),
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
                    .clickable { onOpenFolderDetail(folderName to folderTracks) }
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
                    IconButton(
                        onClick = { onPlayTrack(folderTracks, 0) },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = mupaTr(id = "Putar folder", en = "Play folder", zh = "播放文件夹"),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.libraryPinnedAndPlaylistsItems(
    tabFilter: LibraryFilterChip,
    activeSource: AudioSourceType,
    inlineQ: String,
    activeInlineQuery: String,
    allTabHasNoMatches: Boolean,
    autoOfflineEnabled: Boolean,
    libPrefsCtx: Context,
    pinnedPlaylists: List<MupaUserPlaylist>,
    pinnedCollections: List<MupaSavedCollection>,
    filteredPlaylists: List<MupaUserPlaylist>,
    filteredSavedPublicPlaylists: List<MupaSavedCollection>,
    onOpenPlaylist: (String) -> Unit,
    onOpenSavedCollection: (MupaSavedCollection) -> Unit,
    onAddTracksToPlaylistClick: (String) -> Unit,
    onClearInlineSearch: () -> Unit,
    onCreatePlaylistClick: () -> Unit,
) {
    if (tabFilter == LibraryFilterChip.ALL && (pinnedPlaylists.isNotEmpty() || pinnedCollections.isNotEmpty())) {
        item(key = "lib_pinned_section") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = mupaTr(id = "DISEMATKAN", en = "PINNED", zh = "已置顶"),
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
                                .clickable { onOpenPlaylist(pl.id) }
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
                                    text = mupaTr(
                                        id = "Playlist · ${pl.tracks.size} lagu",
                                        en = "Playlist · ${pl.tracks.size} songs",
                                        zh = "歌单 · ${pl.tracks.size} 首歌曲",
                                    ),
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
                                .clickable { onOpenSavedCollection(col) }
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
                                    text = mupaTr(
                                        id = "${col.collectionType} · ${col.tracks.size} lagu",
                                        en = "${localizeCollectionType(col.collectionType)} · ${col.tracks.size} songs",
                                        zh = "${localizeCollectionType(col.collectionType)} · ${col.tracks.size} 首歌曲",
                                    ),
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
    }

    if (!allTabHasNoMatches && (tabFilter == LibraryFilterChip.ALL || tabFilter == LibraryFilterChip.PLAYLISTS)) {
        if (tabFilter == LibraryFilterChip.PLAYLISTS && activeSource == AudioSourceType.LOCAL) {
            item(key = "lib_auto_offline_toggle_pl_tab") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.ArtworkMedium)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                        .clickable {
                            AutoOfflinePlaylistPrefs.setEnabled(libPrefsCtx, !autoOfflineEnabled)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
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
                        onCheckedChange = { enabled ->
                            AutoOfflinePlaylistPrefs.setEnabled(libPrefsCtx, enabled)
                        },
                    )
                }
            }
        }
        if (filteredPlaylists.isEmpty() && filteredSavedPublicPlaylists.isEmpty() && tabFilter == LibraryFilterChip.PLAYLISTS) {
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
                            .clickable { onOpenPlaylist(pl.id) }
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
                                text = if (pl.isPinned) {
                                    mupaTr(
                                        id = "Disematkan · Playlist · ${pl.tracks.size} lagu",
                                        en = "Pinned · Playlist · ${pl.tracks.size} songs",
                                        zh = "已置顶 · 歌单 · ${pl.tracks.size} 首歌曲",
                                    )
                                } else {
                                    mupaTr(
                                        id = "Playlist · ${pl.tracks.size} lagu",
                                        en = "Playlist · ${pl.tracks.size} songs",
                                        zh = "歌单 · ${pl.tracks.size} 首歌曲",
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onAddTracksToPlaylistClick(pl.id) },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = mupaTr(
                                    id = "Tambah lagu ke ${pl.name}",
                                    en = "Add songs to ${pl.name}",
                                    zh = "向 ${pl.name} 添加歌曲",
                                ),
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
                            .clickable { onOpenSavedCollection(col) }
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
                                text = if (col.isPinned) {
                                    mupaTr(
                                        id = "Disematkan · Playlist Tersimpan · ${col.subtitle}",
                                        en = "Pinned · Saved Playlist · ${col.subtitle}",
                                        zh = "已置顶 · 已保存歌单 · ${col.subtitle}",
                                    )
                                } else {
                                    mupaTr(
                                        id = "Playlist Tersimpan · ${col.subtitle}",
                                        en = "Saved Playlist · ${col.subtitle}",
                                        zh = "已保存歌单 · ${col.subtitle}",
                                    )
                                },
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
            MupaSegmentedTabs(
                items = OfflineArtistOriginFilter.entries.map { it.localizedLabel() },
                selectedIndex = offlineArtistOrigin.ordinal,
                onSelect = { idx ->
                    OfflineArtistOriginFilter.entries.getOrNull(idx)?.let(onSelectOfflineArtistOrigin)
                },
                minimal = true,
            )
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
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
            items(
                items = offlineOriginArtistBuckets,
                key = { "off_art_row_${it.artist.id}" },
            ) { bucket ->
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
        items(
            items = artistGroups,
            key = { "lib_art_${it.first.id}" },
        ) { (artist, count, grpTracks) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.ArtworkMedium)
                    .clickable {
                        if (artist.sourceType == AudioSourceType.STREAMING && activeSource == AudioSourceType.STREAMING) {
                            onOpenArtist(artist)
                        } else {
                            onOpenOfflineArtist(artist to grpTracks)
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
                        text = mupaTr(id = "Artis · $count lagu", en = "Artist · $count songs", zh = "艺人 · $count 首歌曲"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
    onOpenCategory: (LibraryTileCategory) -> Unit,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onImportLocalFiles: () -> Unit,
    onImportLocalFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onRescanFolders: () -> Unit,
    onResetLocalLibrary: () -> Unit,
) {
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
                    .clickable { onOpenSavedCollection(col) }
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
                        .clickable { onOpenSavedCollection(col) }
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
                }
            }
        }
    }

    if (!allTabHasNoMatches && (tabFilter == LibraryFilterChip.ALL || tabFilter == LibraryFilterChip.SONGS)) {
        if (tabFilter == LibraryFilterChip.ALL && filteredTracks.isNotEmpty()) {
            item(key = "lib_songs_subhead") {
                MupaSectionHeader(
                    title = mupaTr(id = "Lagu di Pustaka", en = "Songs in Library", zh = "曲库歌曲"),
                    subtitle = mupaTr(
                        id = "${filteredTracks.size} lagu siap diputar",
                        en = "${filteredTracks.size} songs ready to play",
                        zh = "${filteredTracks.size} 首歌曲可播放",
                    ),
                    actionText = if (filteredTracks.size > 10 && inlineQ.isEmpty()) {
                        mupaTr(id = "Lihat semua", en = "See all", zh = "查看全部")
                    } else null,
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
                    onMoreClick = { onTrackMore(track) },
                    onSwipePlayNext = { onPlayNext(track) },
                    onSwipeAddToQueue = { onAddToQueue(track) },
                )
            }
        }
    }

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
                        text = mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲"),
                        icon = Icons.Rounded.FileUpload,
                        onClick = onImportLocalFiles,
                        modifier = Modifier.weight(1f),
                    )
                    MupaSecondaryButton(
                        text = mupaTr(id = "Import Folder", en = "Import Folder", zh = "导入文件夹"),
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
                            text = mupaTr(
                                id = "FOLDER TERHUBUNG (${uiState.connectedFolders.size})",
                                en = "CONNECTED FOLDERS (${uiState.connectedFolders.size})",
                                zh = "已关联文件夹 (${uiState.connectedFolders.size})",
                            ),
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
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaSecondaryButton(
                            text = mupaTr(id = "Pindai Ulang", en = "Rescan", zh = "重新扫描"),
                            icon = Icons.Rounded.Refresh,
                            onClick = onRescanFolders,
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = mupaTr(id = "Reset Lokal", en = "Reset Local", zh = "重置本地"),
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = onResetLocalLibrary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else if (uiState.tracks.isNotEmpty()) {
                    MupaSecondaryButton(
                        text = mupaTr(id = "Reset Pustaka Lokal", en = "Reset Local Library", zh = "重置本地曲库"),
                        icon = Icons.Rounded.DeleteOutline,
                        onClick = onResetLocalLibrary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
