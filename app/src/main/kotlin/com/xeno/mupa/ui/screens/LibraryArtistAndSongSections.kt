package com.xeno.mupa.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.OfflineArtistBucket
import com.xeno.mupa.data.offline.OfflineArtistOriginFilter
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.ui.collection.fliesToPage

internal fun LazyListScope.libraryArtistsSectionItems(
    activeSource: AudioSourceType,
    isGridView: Boolean,
    inlineQ: String,
    activeInlineQuery: String,
    offlineArtistOrigin: OfflineArtistOriginFilter,
    offlineOriginArtistBuckets: List<OfflineArtistBucket>,
    artistGroups: List<Triple<Artist, Int, List<Track>>>,
    isFiltered: Boolean,
    sortHead: @Composable (title: String, onOpen: (() -> Unit)?) -> Unit,
    onSelectOfflineArtistOrigin: (OfflineArtistOriginFilter) -> Unit,
    onClearInlineSearch: () -> Unit,
    onOpenOfflineArtist: (Pair<Artist, List<Track>>) -> Unit,
    onOpenArtist: (Artist) -> Unit,
) {
    val count = if (activeSource == AudioSourceType.LOCAL) offlineOriginArtistBuckets.size else artistGroups.size
    // Saringan yang mengosongkan daftar harus tetap bisa dimatikan dari sini.
    if (count > 0 || isFiltered) {
        item(key = "lib_artists_head") { sortHead(mupaTr("$count artis", if (count == 1) "1 artist" else "$count artists", "$count 位艺人"), null) }
    }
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
    sortHead: @Composable (title: String, onOpen: (() -> Unit)?) -> Unit,
    onOpenPage: (String) -> Unit,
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
                        .clickable { onOpenPage(col.id) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = col.artworkUrl,
                        contentDescription = col.title,
                        size = 54.dp,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fliesToPage(col.id, 10.dp),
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
        val count = filteredSavedAlbums.size + albumGroups.size
        if (count > 0 || uiState.favoritesOnlyInList) {
            item(key = "lib_albums_head") { sortHead(mupaTr("$count album", if (count == 1) "1 album" else "$count albums", "$count 张专辑"), null) }
        }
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
                            .clickable { onOpenPage(col.id) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = col.artworkUrl,
                            contentDescription = col.title,
                            size = 56.dp,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fliesToPage(col.id, 10.dp),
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
                        val pageId = songAlbumId(albumTitle, artistName)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenPage(pageId) },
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
                                    modifier = Modifier.fliesToPage(pageId, 14.dp),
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
                val pageId = songAlbumId(albumTitle, artistName)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenPage(pageId) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = grpTracks.firstNotNullOfOrNull { it.artworkUrl },
                            contentDescription = albumTitle,
                            size = 56.dp,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fliesToPage(pageId, 10.dp),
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
        if (tabFilter == LibraryFilterChip.SONGS && (filteredTracks.isNotEmpty() || uiState.favoritesOnlyInList)) {
            val count = filteredTracks.size
            item(key = "lib_songs_head") { sortHead(mupaTr("$count lagu", if (count == 1) "1 song" else "$count songs", "$count 首歌曲"), null) }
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
