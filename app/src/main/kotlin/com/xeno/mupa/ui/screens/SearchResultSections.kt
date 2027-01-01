@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.xeno.mupa.ui.screens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.CatalogRelease
import com.xeno.mupa.streaming.aggregator.SearchSmartFilter

internal fun LazyListScope.searchEmptyResult(
    uiState: SearchUiState,
    onTriggerMaxSearch: () -> Unit,
    onImportLocalFiles: () -> Unit,
) {
    item(key = "search_empty") {
        if (uiState.source == AudioSourceType.LOCAL) {
            MupaEmptyState(
                icon = Icons.Rounded.LibraryMusic,
                title = if (uiState.query.isBlank()) {
                    mupaTr(id = "Pustaka lokal kosong", en = "Local library is empty", zh = "本地曲库为空")
                } else {
                    mupaTr(id = "Tidak ditemukan di Lokal", en = "Not found in Local", zh = "本地未找到")
                },
                subtitle = if (uiState.query.isBlank()) {
                    mupaTr(
                        id = "Belum ada lagu lokal yang di-import ke Mupa.",
                        en = "No local songs imported into Mupa yet.",
                        zh = "尚未向 Mupa 导入本地歌曲。",
                    )
                } else {
                    mupaTr(
                        id = "Tidak ada lagu lokal yang cocok dengan \"${uiState.query}\".",
                        en = "No local songs match \"${uiState.query}\".",
                        zh = "没有匹配 \"${uiState.query}\" 的本地歌曲。",
                    )
                },
                actionLabel = if (uiState.query.isBlank()) {
                    mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲")
                } else null,
                onAction = if (uiState.query.isBlank()) onImportLocalFiles else null,
                modifier = Modifier.padding(top = 16.dp),
            )
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 16.dp),
            ) {
                com.xeno.mupa.ui.components.MupaPoppingMascot(
                    pose = com.xeno.mupa.ui.components.MiyuPose.CHIBI_BOX,
                    size = 92.dp,
                    quips = listOf(
                        mupaTr(id = "Gak ketemu nih~", en = "Not found~", zh = "没找到呢~"),
                        mupaTr(id = "Coba Mode Max Search!", en = "Try Max Search!", zh = "试试最大搜索！"),
                        ":3",
                    ),
                )
                MupaEmptyState(
                    icon = Icons.Rounded.Search,
                    title = mupaTr(id = "Tidak ada hasil standar", en = "No standard results", zh = "无标准搜索结果"),
                    subtitle = mupaTr(
                        id = "Coba kata kunci lain atau aktifkan Mode Max Search untuk menyisir hingga 120 hasil lintas semua katalog.",
                        en = "Try another keyword or enable Max Search Mode to scan up to 120 results across all catalogs.",
                        zh = "换个关键词，或开启最大搜索模式跨曲库扫描最多 120 条结果。",
                    ),
                )
                if (uiState.query.isNotBlank()) {
                    ModeMaxSearchFooterCard(
                        resultCount = 0,
                        isMaxModeActive = uiState.isMaxSearchMode,
                        isLoadingMax = uiState.isLoadingMaxSearch,
                        onTriggerMaxSearch = onTriggerMaxSearch,
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.searchCorrections(
    uiState: SearchUiState,
    onSubmitQuery: (String) -> Unit,
    liveSuggestions: List<String>,
    showLiveSuggestions: Boolean,
) {
    // Banner Koreksi Cerdas ala Spotify (mis. "justin biber" -> "Justin Bieber")
    val corrected = uiState.correctedQuery
    if (!corrected.isNullOrBlank() && uiState.source == AudioSourceType.STREAMING) {
        item(key = "smart_autocorrect_banner") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .clickable { onSubmitQuery(corrected) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = mupaTr(
                        id = "Menampilkan hasil untuk \"$corrected\"",
                        en = "Showing results for \"$corrected\"",
                        zh = "显示 \"$corrected\" 的结果",
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    // Saran pintar ala Spotify (hindari duplikasi dengan strip autocomplete live di atas)
    val shownLiveLower = if (showLiveSuggestions) {
        liveSuggestions.mapTo(HashSet()) { it.lowercase() }
    } else {
        emptySet()
    }
    val extraSmartSuggestions = uiState.smartSuggestions.filterNot {
        it.trim().lowercase() in shownLiveLower
    }
    if (extraSmartSuggestions.isNotEmpty() && uiState.query.isNotBlank() && uiState.source == AudioSourceType.STREAMING) {
        item(key = "smart_suggestions_strip") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(
                    items = extraSmartSuggestions,
                    key = { "smart_sug_$it" },
                ) { sug ->
                    Row(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(mupaAppleTonalFill())
                            .clickable { onSubmitQuery(sug) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = sug,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.searchAllResults(
    uiState: SearchUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onSelectScope: (SearchScope) -> Unit,
    onTriggerMaxSearch: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayFromSearch: ((Track) -> Unit)?,
    onOpenArtist: (Artist) -> Unit,
    onOpenRelease: (CatalogRelease) -> Unit,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    favoriteArtists: List<Artist>,
    followedArtistIds: Set<String>,
    onToggleFollowArtist: (Artist) -> Unit,
) {
    // 1. Kartu Hasil Terbaik ala Spotify (Artis Teratas ATAU Lagu Teratas!)
    val topArtist = uiState.topArtist
    val topTrack = uiState.topTrack
    if (topArtist != null) {
        item(key = "top_artist_${topArtist.id}") {
            val artistTracks = uiState.results.filter {
                it.artistName.contains(topArtist.name, ignoreCase = true)
            }.ifEmpty { uiState.results }
            val isTopArtistFollowed = topArtist.id in followedArtistIds ||
                favoriteArtists.any { it.name.trim().equals(topArtist.name.trim(), ignoreCase = true) }
            TopArtistSpotlightCard(
                artist = topArtist,
                releasesCount = uiState.releases.count {
                    it.artistName.contains(topArtist.name, ignoreCase = true)
                },
                isFollowed = isTopArtistFollowed,
                onToggleFollow = { onToggleFollowArtist(topArtist) },
                onClick = { onOpenArtist(topArtist) },
                onPlay = {
                    if (artistTracks.isNotEmpty()) {
                        onPlayTrack(artistTracks, 0)
                    }
                },
            )
        }
    } else if (topTrack != null) {
        item(key = "top_track_${topTrack.id}") {
            TopTrackSpotlightCard(
                track = topTrack,
                stripArtistName = stripArtistName,
                isPlaying = topTrack.id == currentPlayingTrackId,
                onPlay = {
                    if (topTrack.sourceType == AudioSourceType.STREAMING && onPlayFromSearch != null) {
                        onPlayFromSearch(topTrack)
                    } else {
                        onPlayTrack(uiState.results, 0)
                    }
                },
                onMoreClick = { onTrackMore(topTrack) },
            )
        }
    }

    // 2. Lagu Teratas (4 pilihan paling relevan tepat di bawah Hasil Terbaik, ala Spotify!)
    val quickTopTracks = uiState.results
        .filterNot { topTrack != null && it.id == topTrack.id }
        .take(4)
    if (quickTopTracks.isNotEmpty()) {
        item(key = "quick_top_tracks_header") {
            MupaSectionHeader(
                title = if (topArtist != null) {
                    mupaTr(
                        id = "Lagu Populer ${topArtist.name}",
                        en = "Popular by ${topArtist.name}",
                        zh = "${topArtist.name} 的热门歌曲",
                    )
                } else {
                    mupaTr(id = "Lagu Teratas", en = "Top Songs", zh = "热门歌曲")
                },
                subtitle = if (uiState.smartFilter == SearchSmartFilter.OFFICIAL_CLEAN) {
                    mupaTr(
                        id = "Disaring resmi · bebas karaoke & re-upload",
                        en = "Official filter · no karaoke or re-uploads",
                        zh = "已过滤非官方版本 · 去除伴奏与搬运",
                    )
                } else {
                    uiState.smartFilter.localizedLabel()
                },
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            )
        }
        itemsIndexed(
            items = quickTopTracks,
            key = { _, track -> "sr_top4_${track.id}" },
        ) { rowIdx, track ->
            val origIdx = uiState.results.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            SearchTrackItemRow(
                track = track,
                index = origIdx,
                allTracks = uiState.results,
                stripArtistName = stripArtistName,
                currentPlayingTrackId = currentPlayingTrackId,
                onPlayTrack = onPlayTrack,
                onPlayFromSearch = onPlayFromSearch,
                onMoreClick = { onTrackMore(track) },
                onSwipePlayNext = { onPlayNext(track) },
                onSwipeAddToQueue = { onAddToQueue(track) },
                showHairlineDivider = rowIdx < quickTopTracks.lastIndex,
            )
        }
    }

    // 3. Segmen Artis (selalu tampil bila ada artis lain yang relevan, seperti Spotify!)
    val otherArtists = uiState.artists.filter { it.id != topArtist?.id }.take(10)
    if (otherArtists.isNotEmpty()) {
        item(key = "artists_strip_header") {
            MupaSectionHeader(
                title = if (topArtist != null) {
                    mupaTr(id = "Artis Terkait", en = "Related Artists", zh = "相关艺人")
                } else {
                    mupaTr(id = "Artis", en = "Artists", zh = "艺人")
                },
                showChevron = true,
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
        }
        item(key = "artists_strip") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(
                    items = otherArtists,
                    key = { "art_chip_${it.id}" },
                ) { artist ->
                    ArtistAvatarTile(
                        artist = artist,
                        onClick = { onOpenArtist(artist) },
                    )
                }
            }
        }
    }

    // 4. Segmen Rilisan & Album (karusel horizontal)
    if (uiState.releases.isNotEmpty()) {
        item(key = "releases_header") {
            MupaSectionHeader(
                title = mupaTr(
                    id = "Album & EP (${uiState.releases.size})",
                    en = "Albums & EPs (${uiState.releases.size})",
                    zh = "专辑与 EP (${uiState.releases.size})",
                ),
                subtitle = if (topArtist != null) {
                    mupaTr(
                        id = "Album, EP & single terkait ${topArtist.name}",
                        en = "Albums, EPs & singles by ${topArtist.name}",
                        zh = "${topArtist.name} 的相关专辑、EP 与单曲",
                    )
                } else {
                    "Deezer · iTunes · YouTube Music · Audius"
                },
                actionText = if (uiState.releases.size > 6) {
                    mupaTr(id = "Semua", en = "All", zh = "全部")
                } else null,
                onActionClick = if (uiState.releases.size > 6) ({ onSelectScope(SearchScope.ALBUMS) }) else null,
                showChevron = true,
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
        }
        item(key = "releases_carousel") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(
                    items = uiState.releases.take(20),
                    key = { "rel_${it.id}" },
                ) { release ->
                    ReleaseCardCompact(
                        release = release,
                        onClick = { onOpenRelease(release) },
                    )
                }
            }
        }
    }

    // 4.5. Segmen Playlist Publik Komunitas (Deezer + YouTube Music + Audius) ala Spotify!
    if (uiState.publicPlaylists.isNotEmpty()) {
        item(key = "public_playlists_header") {
            MupaSectionHeader(
                title = mupaTr(
                    id = "Playlist Publik (${uiState.publicPlaylists.size})",
                    en = "Public Playlists (${uiState.publicPlaylists.size})",
                    zh = "公开歌单 (${uiState.publicPlaylists.size})",
                ),
                subtitle = mupaTr(
                    id = "Kurasi komunitas siap putar penuh",
                    en = "Community playlists ready to play",
                    zh = "社区精选，立即可播",
                ),
                actionText = if (uiState.publicPlaylists.size > 4) {
                    mupaTr(id = "Semua", en = "All", zh = "全部")
                } else null,
                onActionClick = if (uiState.publicPlaylists.size > 4) ({ onSelectScope(SearchScope.PLAYLISTS) }) else null,
                showChevron = true,
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
        }
        item(key = "public_playlists_carousel") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(
                    items = uiState.publicPlaylists.take(12),
                    key = { "pl_${it.id}" },
                ) { pl ->
                    val asRelease = CatalogRelease(
                        id = pl.id,
                        title = pl.title,
                        artistName = pl.creatorName,
                        artworkUrl = pl.artworkUrl,
                        releaseType = mupaTr(id = "Playlist", en = "Playlist", zh = "歌单"),
                        trackCount = pl.trackCount,
                    )
                    ReleaseCardCompact(
                        release = asRelease,
                        onClick = { onOpenRelease(asRelease) },
                    )
                }
            }
        }
    }

    // 5. Segmen Lagu Lainnya (hingga 60 standar / hingga 120 Mode Max!)
    val shownTopIds = buildSet {
        topTrack?.id?.let { add(it) }
        quickTopTracks.forEach { add(it.id) }
    }
    val remainingTracks = uiState.results.filterNot { it.id in shownTopIds }
    if (remainingTracks.isNotEmpty()) {
        item(key = "tracks_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Lagu Lainnya", en = "More Songs", zh = "更多歌曲"),
                subtitle = if (uiState.isMaxSearchMode) {
                    mupaTr(
                        id = "${uiState.results.size} total lagu · Mode Max Search",
                        en = "${uiState.results.size} total songs · Max Search Mode",
                        zh = "共 ${uiState.results.size} 首歌曲 · 最大搜索模式",
                    )
                } else {
                    mupaTr(
                        id = "${uiState.results.size} lagu tersaring cerdas",
                        en = "${uiState.results.size} smart-filtered songs",
                        zh = "${uiState.results.size} 首智能筛选歌曲",
                    )
                },
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
            )
        }
        itemsIndexed(
            items = remainingTracks,
            key = { _, track -> "sr_all_${track.id}" },
            contentType = { _, _ -> "search_track" },
        ) { rowIdx, track ->
            val origIdx = uiState.results.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            SearchTrackItemRow(
                track = track,
                index = origIdx,
                allTracks = uiState.results,
                stripArtistName = stripArtistName,
                currentPlayingTrackId = currentPlayingTrackId,
                onPlayTrack = onPlayTrack,
                onPlayFromSearch = onPlayFromSearch,
                onMoreClick = { onTrackMore(track) },
                onSwipePlayNext = { onPlayNext(track) },
                onSwipeAddToQueue = { onAddToQueue(track) },
                showHairlineDivider = rowIdx < remainingTracks.lastIndex,
            )
        }
    }

    // 5. Kartu Mode Max Search (Up to 120) di PALING BAWAH halaman hasil cari!
    if (uiState.source == AudioSourceType.STREAMING && uiState.query.isNotBlank()) {
        item(key = "max_search_footer_all") {
            ModeMaxSearchFooterCard(
                resultCount = uiState.results.size,
                isMaxModeActive = uiState.isMaxSearchMode,
                isLoadingMax = uiState.isLoadingMaxSearch,
                onTriggerMaxSearch = onTriggerMaxSearch,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
            )
        }
    }
}

internal fun LazyListScope.searchSongResults(
    uiState: SearchUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onTriggerMaxSearch: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayFromSearch: ((Track) -> Unit)?,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    item(key = "songs_only_header") {
        MupaSectionHeader(
            title = mupaTr(id = "Lagu", en = "Songs", zh = "歌曲"),
            subtitle = if (uiState.isMaxSearchMode) {
                mupaTr(
                    id = "${uiState.results.size} hasil · Mode Max Search",
                    en = "${uiState.results.size} results · Max Search Mode",
                    zh = "${uiState.results.size} 条结果 · 最大搜索模式",
                )
            } else {
                mupaTr(
                    id = "${uiState.results.size} hasil",
                    en = "${uiState.results.size} results",
                    zh = "${uiState.results.size} 条结果",
                )
            },
            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
        )
    }
    itemsIndexed(
        items = uiState.results,
        key = { _, track -> "sr_song_${track.id}" },
        contentType = { _, _ -> "search_track" },
    ) { index, track ->
        SearchTrackItemRow(
            track = track,
            index = index,
            allTracks = uiState.results,
            stripArtistName = stripArtistName,
            currentPlayingTrackId = currentPlayingTrackId,
            onPlayTrack = onPlayTrack,
            onPlayFromSearch = onPlayFromSearch,
            onMoreClick = { onTrackMore(track) },
            onSwipePlayNext = { onPlayNext(track) },
            onSwipeAddToQueue = { onAddToQueue(track) },
            showHairlineDivider = index < uiState.results.lastIndex,
        )
    }
    if (uiState.source == AudioSourceType.STREAMING && uiState.query.isNotBlank()) {
        item(key = "max_search_footer_songs") {
            ModeMaxSearchFooterCard(
                resultCount = uiState.results.size,
                isMaxModeActive = uiState.isMaxSearchMode,
                isLoadingMax = uiState.isLoadingMaxSearch,
                onTriggerMaxSearch = onTriggerMaxSearch,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
            )
        }
    }
}

internal fun LazyListScope.searchArtistResults(
    uiState: SearchUiState,
    onOpenArtist: (Artist) -> Unit,
) {
    if (uiState.artists.isEmpty()) {
        item(key = "artists_empty") {
            MupaEmptyState(
                icon = Icons.Rounded.Person,
                title = mupaTr(id = "Artis tidak ditemukan", en = "Artist not found", zh = "未找到艺人"),
                subtitle = mupaTr(
                    id = "Coba ketik nama artis lengkap untuk \"${uiState.query}\".",
                    en = "Try typing the full artist name for \"${uiState.query}\".",
                    zh = "请尝试输入 \"${uiState.query}\" 的完整艺人名称。",
                ),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    } else {
        itemsIndexed(
            items = uiState.artists,
            key = { _, artist -> "sr_art_${artist.id}" },
        ) { idx, artist ->
            ArtistListRow(
                artist = artist,
                onClick = { onOpenArtist(artist) },
                showHairlineDivider = idx < uiState.artists.lastIndex,
            )
        }
    }
}

internal fun LazyListScope.searchAlbumResults(
    uiState: SearchUiState,
    onOpenRelease: (CatalogRelease) -> Unit,
) {
    if (uiState.releases.isEmpty()) {
        item(key = "albums_empty") {
            MupaEmptyState(
                icon = Icons.Rounded.Album,
                title = mupaTr(id = "Rilisan / album tidak ditemukan", en = "No releases or albums found", zh = "未找到发行 / 专辑"),
                subtitle = mupaTr(
                    id = "Belum ada album atau EP yang cocok untuk \"${uiState.query}\".",
                    en = "No albums or EPs match \"${uiState.query}\".",
                    zh = "没有匹配 \"${uiState.query}\" 的专辑或 EP。",
                ),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    } else {
        item(key = "albums_count_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Album & EP", en = "Albums & EPs", zh = "专辑与 EP"),
                subtitle = mupaTr(
                    id = "${uiState.releases.size} rilisan dari 4 sumber katalog",
                    en = "${uiState.releases.size} releases from 4 catalog sources",
                    zh = "来自 4 个曲库的 ${uiState.releases.size} 张发行",
                ),
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
        }
        itemsIndexed(
            items = uiState.releases,
            key = { _, release -> "sr_rel_${release.id}" },
        ) { idx, release ->
            ReleaseListRow(
                release = release,
                onClick = { onOpenRelease(release) },
                showHairlineDivider = idx < uiState.releases.lastIndex,
            )
        }
    }
}

internal fun LazyListScope.searchPlaylistResults(
    uiState: SearchUiState,
    onOpenRelease: (CatalogRelease) -> Unit,
) {
    if (uiState.publicPlaylists.isEmpty()) {
        item(key = "playlists_empty") {
            MupaEmptyState(
                icon = Icons.Rounded.LibraryMusic,
                title = mupaTr(id = "Playlist publik tidak ditemukan", en = "No public playlists found", zh = "未找到公开歌单"),
                subtitle = mupaTr(
                    id = "Coba cari genre seperti phonk, montagem, anime, atau galau.",
                    en = "Try genres like phonk, montagem, anime, or chill.",
                    zh = "试试搜索 phonk、montagem、动漫或抒情等曲风。",
                ),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    } else {
        item(key = "playlists_count_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Playlist Publik", en = "Public Playlists", zh = "公开歌单"),
                subtitle = mupaTr(
                    id = "${uiState.publicPlaylists.size} playlist komunitas siap dibuka",
                    en = "${uiState.publicPlaylists.size} community playlists ready to open",
                    zh = "${uiState.publicPlaylists.size} 个社区歌单可打开",
                ),
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
        }
        itemsIndexed(
            items = uiState.publicPlaylists,
            key = { _, pl -> "sr_pl_${pl.id}" },
        ) { idx, pl ->
            val asRelease = CatalogRelease(
                id = pl.id,
                title = pl.title,
                artistName = pl.creatorName,
                artworkUrl = pl.artworkUrl,
                releaseType = mupaTr(id = "Playlist", en = "Playlist", zh = "歌单"),
                trackCount = pl.trackCount,
            )
            ReleaseListRow(
                release = asRelease,
                onClick = { onOpenRelease(asRelease) },
                showHairlineDivider = idx < uiState.publicPlaylists.lastIndex,
            )
        }
    }
}
