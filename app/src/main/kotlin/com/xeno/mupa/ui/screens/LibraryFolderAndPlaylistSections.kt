package com.xeno.mupa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist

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
    inlineQ: String,
    activeInlineQuery: String,
    allTabHasNoMatches: Boolean,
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
