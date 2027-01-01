package com.xeno.mupa.ui.screens
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaCoverCard
import com.xeno.mupa.core.designsystem.component.MupaLiquidSlidingPillBar
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.mupaHorizontalShelfItemMotion
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.ui.mix.DailyMixCard
import com.xeno.mupa.ui.mix.DailyMixPageState
import kotlinx.coroutines.flow.map

internal fun LazyListScope.homeQuickBar(
    uiState: HomeUiState,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onSelectMood: (HomeMood) -> Unit,
    onImportLocalFiles: () -> Unit,
    onImportLocalFolder: () -> Unit,
    onOpenPlaylistBuilder: () -> Unit,
) {
    // Bar Aksi Cepat / Mood atas (100% borderless MupaAppleTonalPill)
    if (uiState.activeSource == AudioSourceType.LOCAL) {
        item(key = "home_offline_quick_bar", contentType = "chip_bar") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (uiState.allOfflinePlayableTracks.isNotEmpty()) {
                    item(key = "off_shuffle_all") {
                        MupaAppleTonalPill(
                            label = mupaTr(
                                id = "Acak Offline (${uiState.allOfflinePlayableTracks.size})",
                                en = "Shuffle Offline (${uiState.allOfflinePlayableTracks.size})",
                                zh = "离线随机 (${uiState.allOfflinePlayableTracks.size})",
                            ),
                            selected = true,
                            leadingIcon = Icons.Rounded.Shuffle,
                            onClick = { onPlayTrack(uiState.allOfflinePlayableTracks.shuffled(), 0) },
                        )
                    }
                }
                item(key = "off_import_files") {
                    MupaAppleTonalPill(
                        label = mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲"),
                        selected = false,
                        leadingIcon = Icons.Rounded.FileUpload,
                        onClick = onImportLocalFiles,
                    )
                }
                item(key = "off_import_folder") {
                    MupaAppleTonalPill(
                        label = mupaTr(id = "Import Folder", en = "Import Folder", zh = "导入文件夹"),
                        selected = false,
                        leadingIcon = Icons.Rounded.CreateNewFolder,
                        onClick = onImportLocalFolder,
                    )
                }
                item(key = "off_create_playlist") {
                    MupaAppleTonalPill(
                        label = mupaTr(id = "+ Playlist Offline", en = "+ Offline Playlist", zh = "+ 离线歌单"),
                        selected = false,
                        leadingIcon = Icons.Rounded.LibraryMusic,
                        onClick = onOpenPlaylistBuilder,
                    )
                }
            }
        }
    } else {
        item(key = "home_mood_bar", contentType = "chip_bar") {
            // Segarkan rekomendasi: tarik Beranda ke bawah.
            MupaLiquidSlidingPillBar(
                items = HomeMood.entries,
                selectedItem = uiState.selectedMood,
                labelOf = { it.localizedLabel() },
                onSelect = onSelectMood,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MupaSpacing.ScreenHorizontal),
            )
        }
    }
}

internal fun LazyListScope.homeQuickAccess(
    uiState: HomeUiState,
    stripArtistName: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlaySingleRadio: ((Track) -> Unit)?,
    quickAccessTracks: List<Track>,
    onTrackMore: (Track) -> Unit,
) {
    item(key = "home_quick_access_grid", contentType = "quick_grid") {
        var prevMoodOrdinal by remember { androidx.compose.runtime.mutableIntStateOf(uiState.selectedMood.ordinal) }
        val moodGlidePx = remember { androidx.compose.animation.core.Animatable(0f) }
        val moodOffsetPx = with(LocalDensity.current) { 10.dp.toPx() }
        LaunchedEffect(uiState.selectedMood) {
            val prev = prevMoodOrdinal
            val curr = uiState.selectedMood.ordinal
            if (prev != curr) {
                prevMoodOrdinal = curr
                val dir = if (curr > prev) 1f else -1f
                moodGlidePx.snapTo(moodOffsetPx * dir)
                moodGlidePx.animateTo(0f, animationSpec = MupaMotion.spatialFastSpring())
            }
        }
        HomeQuickAccessGrid(
            tracks = quickAccessTracks,
            stripArtistName = stripArtistName,
            onPlay = { idx, tr ->
                if (uiState.activeSource == AudioSourceType.STREAMING && onPlaySingleRadio != null) {
                    onPlaySingleRadio(tr)
                } else {
                    onPlayTrack(quickAccessTracks, idx)
                }
            },
            onLongClick = onTrackMore,
            modifier = Modifier
                .padding(horizontal = MupaSpacing.ScreenHorizontal)
                .graphicsLayer { translationX = moodGlidePx.value },
        )
    }
}

internal fun LazyListScope.homeRecentlyPlayed(
    uiState: HomeUiState,
    stripArtistName: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlaySingleRadio: ((Track) -> Unit)?,
    onTrackMore: (Track) -> Unit,
) {
    item(key = "home_recently_played", contentType = "shelf_row") {
        val recentRowState = rememberLazyListState()
        val topRecentId = uiState.recentlyPlayedTracks.firstOrNull()?.id
        // v8.3.0: auto-pin kamera/viewport ke indeks 0 saat lagu baru masuk di depan
        LaunchedEffect(topRecentId) {
            if (topRecentId != null && recentRowState.firstVisibleItemIndex <= 1) {
                recentRowState.animateScrollToItem(0)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MupaSectionHeader(
                title = mupaTr(id = "Baru Diputar", en = "Recently Played", zh = "最近播放"),
                subtitle = if (uiState.activeSource == AudioSourceType.LOCAL) {
                    mupaTr(
                        id = "Riwayat putar lokal terbarumu",
                        en = "Your latest local listening history",
                        zh = "你最近的本地播放记录",
                    )
                } else {
                    mupaTr(
                        id = "Lagu yang baru saja kamu dengarkan",
                        en = "Songs you listened to recently",
                        zh = "你刚刚听过的歌曲",
                    )
                },
                showChevron = true,
                modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
            )
            LazyRow(
                state = recentRowState,
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(
                    items = uiState.recentlyPlayedTracks,
                    key = { _, track -> "home_recent_${track.id}" },
                ) { index, track ->
                    val itemKey = "home_recent_${track.id}"
                    val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                    MupaCoverCard(
                        title = display.title,
                        subtitle = display.subtitle,
                        artworkUrl = track.artworkUrl,
                        modifier = Modifier
                            .animateItem(
                                placementSpec = MupaMotion.spatialDefaultSpring(),
                            )
                            .mupaHorizontalShelfItemMotion(recentRowState, itemKey),
                        onClick = {
                            // Mupa v3.5.0: Di mode Streaming, ketuk 1 lagu dari Baru Diputar memulai Radio selaras vibe (bukan mengantrekan seluruh riwayat campur aduk)
                            if (uiState.activeSource == AudioSourceType.STREAMING && onPlaySingleRadio != null) {
                                onPlaySingleRadio(track)
                            } else {
                                onPlayTrack(uiState.recentlyPlayedTracks, index)
                            }
                        },
                        onLongClick = { onTrackMore(track) },
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.homeOfflinePlaylists(
    uiState: HomeUiState,
    offlinePlaylists: List<com.xeno.mupa.data.playlists.MupaUserPlaylist>,
    onOpenPlaylist: (com.xeno.mupa.data.playlists.MupaUserPlaylist) -> Unit,
) {
    item(key = "home_offline_playlists", contentType = "playlist_row") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MupaSectionHeader(
                title = mupaTr(id = "Playlist Offline Kamu", en = "Your Offline Playlists", zh = "你的离线歌单"),
                subtitle = mupaTr(
                    id = "${offlinePlaylists.size} playlist siap diputar · Ketuk untuk buka daftar lagu",
                    en = "${offlinePlaylists.size} playlists ready · Tap to view songs",
                    zh = "${offlinePlaylists.size} 个歌单可播放 · 点击查看曲目",
                ),
                showChevron = true,
                modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(
                    items = offlinePlaylists,
                    key = { "home_off_pl_${it.id}" },
                ) { pl ->
                    val offlineReadyTracks = remember(pl.tracks, uiState.offlineTrackIds) {
                        pl.tracks.filter {
                            it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds
                        }
                    }
                    val previewTracks = offlineReadyTracks.ifEmpty { pl.tracks }
                    Column(
                        modifier = Modifier
                            .width(MupaAppleCleanTokens.ShelfArtworkSize)
                            .clickable { onOpenPlaylist(pl) },
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!pl.customCoverPath.isNullOrBlank()) {
                            MupaArtworkBox(
                                artworkUrl = pl.customCoverPath,
                                contentDescription = pl.name,
                                size = MupaAppleCleanTokens.ShelfArtworkSize,
                                shape = MupaAppleCleanTokens.ShelfArtworkShape,
                            )
                        } else {
                            com.xeno.mupa.core.designsystem.component.MupaCollageCover(
                                artworkUrls = previewTracks.map { it.artworkUrl },
                                size = MupaAppleCleanTokens.ShelfArtworkSize,
                                shape = MupaAppleCleanTokens.ShelfArtworkShape,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = mupaTr(
                                    id = "${offlineReadyTracks.size.takeIf { it > 0 } ?: pl.tracks.size} lagu · Offline",
                                    en = "${offlineReadyTracks.size.takeIf { it > 0 } ?: pl.tracks.size} songs · Offline",
                                    zh = "${offlineReadyTracks.size.takeIf { it > 0 } ?: pl.tracks.size} 首 · 离线",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.homeDailyMixes(
    uiState: HomeUiState,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onOpenMixKita: (() -> Unit)?,
    mixPage: DailyMixPageState,
) {
    item(key = "home_mupa_daily_mixes", contentType = "daily_mix_row") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MupaSectionHeader(
                title = mupaTr(id = "Daily Mix Untukmu", en = "Daily Mix for You", zh = "每日推荐混音"),
                subtitle = mupaTr(
                    id = "Diracik otomatis on-device dari pola dengarmu",
                    en = "Curated on-device from your listening habits",
                    zh = "根据你的听歌习惯在本地自动生成",
                ),
                showChevron = true,
                modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
            )
            val dailyMixRowState = rememberLazyListState()
            LazyRow(
                state = dailyMixRowState,
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(
                    items = uiState.dailyMixes,
                    key = { _, mix -> mix.id },
                ) { mixIdx, mix ->
                    Box(
                        modifier = Modifier
                            .animateItem(placementSpec = MupaMotion.spatialDefaultSpring())
                            .mupaHorizontalShelfItemMotion(dailyMixRowState, mix.id),
                    ) {
                        DailyMixCard(
                            index = mixIdx,
                            mix = mix,
                            page = mixPage,
                            onOpen = { mixPage.open(mix) },
                            onPlay = { onPlayTrack(mix.tracks, 0) },
                        )
                    }
                }
                if (onOpenMixKita != null) {
                    item(key = "mix_kita") { com.xeno.mupa.ui.kita.MixKitaCard(onOpenMixKita) }
                }
            }
        }
    }
}

internal fun LazyListScope.homeOnRepeat(
    uiState: HomeUiState,
    stripArtistName: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlaySingleRadio: ((Track) -> Unit)?,
    onTrackMore: (Track) -> Unit,
) {
    item(key = "home_on_repeat", contentType = "shelf_row") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MupaSectionHeader(
                title = mupaTr(id = "Sering Kamu Putar", en = "On Repeat", zh = "常听推荐"),
                subtitle = mupaTr(
                    id = "Lagu favorit yang paling sering kamu ulang saat ini",
                    en = "Favorite songs you replay the most right now",
                    zh = "你最近单曲循环最多的喜爱歌曲",
                ),
                showChevron = true,
                modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
            )
            val repeatRowState = rememberLazyListState()
            LazyRow(
                state = repeatRowState,
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(
                    items = uiState.onRepeatTracks,
                    key = { _, track -> "home_repeat_${track.id}" },
                ) { index, track ->
                    val itemKey = "home_repeat_${track.id}"
                    val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                    MupaCoverCard(
                        title = display.title,
                        subtitle = display.subtitle,
                        artworkUrl = track.artworkUrl,
                        modifier = Modifier
                            .animateItem(placementSpec = MupaMotion.spatialDefaultSpring())
                            .mupaHorizontalShelfItemMotion(repeatRowState, itemKey),
                        onClick = {
                            if (uiState.activeSource == AudioSourceType.STREAMING && onPlaySingleRadio != null) {
                                onPlaySingleRadio(track)
                            } else {
                                onPlayTrack(uiState.onRepeatTracks, index)
                            }
                        },
                        onLongClick = { onTrackMore(track) },
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.homeOfflineArtists(
    uiState: HomeUiState,
    onOpenOfflineArtist: (OfflineArtistGroup) -> Unit,
) {
    item(key = "home_offline_artists", contentType = "artist_row") {
        var homeOfflineOrigin by remember { mutableStateOf(com.xeno.mupa.data.offline.OfflineArtistOriginFilter.ALL) }
        val filteredHomeArtists = remember(uiState.offlineArtists, homeOfflineOrigin) {
            when (homeOfflineOrigin) {
                com.xeno.mupa.data.offline.OfflineArtistOriginFilter.ALL -> uiState.offlineArtists
                com.xeno.mupa.data.offline.OfflineArtistOriginFilter.DOWNLOADS -> uiState.offlineArtists.mapNotNull { grp ->
                    val dlOnly = grp.tracks.filter { it.sourceType == AudioSourceType.STREAMING }
                    if (dlOnly.isEmpty()) null else grp.copy(tracks = dlOnly)
                }
                com.xeno.mupa.data.offline.OfflineArtistOriginFilter.FOLDERS -> uiState.offlineArtists.mapNotNull { grp ->
                    val localOnly = grp.tracks.filter { it.sourceType == AudioSourceType.LOCAL }
                    if (localOnly.isEmpty()) null else grp.copy(tracks = localOnly)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MupaSectionHeader(
                title = mupaTr(id = "Artis di Perangkatmu", en = "Artists on Device", zh = "设备上的艺人"),
                subtitle = mupaTr(
                    id = "${filteredHomeArtists.size} artis siap offline · Ketuk untuk lihat lagunya",
                    en = "${filteredHomeArtists.size} artists ready offline · Tap to view songs",
                    zh = "${filteredHomeArtists.size} 位离线艺人 · 点击查看歌曲",
                ),
                showChevron = true,
                modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
            )
            MupaChipRow(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                com.xeno.mupa.data.offline.OfflineArtistOriginFilter.entries.forEach { origin ->
                    MupaAppleTonalPill(
                        label = origin.localizedLabel(),
                        selected = homeOfflineOrigin == origin,
                        onClick = { homeOfflineOrigin = origin },
                    )
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(
                    items = filteredHomeArtists,
                    key = { "home_off_art_${homeOfflineOrigin.name}_${it.artist.id}" },
                ) { group ->
                    val hasDl = group.tracks.any { it.sourceType == AudioSourceType.STREAMING }
                    val hasLocal = group.tracks.any { it.sourceType == AudioSourceType.LOCAL }
                    val originTag = when {
                        hasDl && hasLocal -> mupaTr(id = "Unduhan · Folder", en = "Downloads · Folders", zh = "下载 · 文件夹")
                        hasDl -> mupaTr(id = "Unduhan", en = "Downloads", zh = "已下载")
                        else -> mupaTr(id = "Folder", en = "Folders", zh = "文件夹")
                    }
                    Column(
                        modifier = Modifier
                            .width(88.dp)
                            .clip(MupaRadii.ArtworkSmall)
                            .clickable { onOpenOfflineArtist(group) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = group.artist.artworkUrl,
                            contentDescription = group.artist.name,
                            size = 78.dp,
                            shape = CircleShape,
                            iconSize = 26.dp,
                        )
                        Text(
                            text = group.artist.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "${group.tracks.size} · $originTag",
                            style = MaterialTheme.typography.labelSmall,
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

internal fun LazyListScope.homeSpotifyShelves(
    uiState: HomeUiState,
    stripArtistName: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlaySingleRadio: ((Track) -> Unit)?,
    onTrackMore: (Track) -> Unit,
) {
    // v5.9.0: Rak Personal Spotify ("Lanjut dari Spotify" & "Favoritmu di Spotify", hanya saat Streaming & login aktif)
    if (uiState.activeSource == AudioSourceType.STREAMING && uiState.spotifyRecentlyPlayed.isNotEmpty()) {
        item(key = "home_spotify_recent") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MupaSectionHeader(
                    title = mupaTr(id = "Lanjut dari Spotify", en = "Continue from Spotify", zh = "继续播放 Spotify"),
                    subtitle = mupaTr(
                        id = "Baru diputar di akun Spotify-mu · putar instan di Mupa",
                        en = "Recently played on Spotify · play instantly in Mupa",
                        zh = "Spotify 最近播放 · 在 Mupa 即刻收听",
                    ),
                    showChevron = true,
                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(
                        items = uiState.spotifyRecentlyPlayed,
                        key = { _, track -> "home_sp_rec_${track.id}" },
                    ) { index, track ->
                        val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                        MupaCoverCard(
                            title = display.title,
                            subtitle = display.subtitle,
                            artworkUrl = track.artworkUrl,
                            onClick = {
                                if (onPlaySingleRadio != null) onPlaySingleRadio(track)
                                else onPlayTrack(uiState.spotifyRecentlyPlayed, index)
                            },
                            onLongClick = { onTrackMore(track) },
                        )
                    }
                }
            }
        }
    }

    if (uiState.activeSource == AudioSourceType.STREAMING && uiState.spotifyTopTracks.isNotEmpty()) {
        item(key = "home_spotify_top") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MupaSectionHeader(
                    title = mupaTr(id = "Favoritmu di Spotify", en = "Your Spotify Favorites", zh = "你在 Spotify 的最爱"),
                    subtitle = mupaTr(
                        id = "Top Tracks pilihan dari riwayat dengarmu di Spotify",
                        en = "Top tracks picked from your Spotify listening history",
                        zh = "精选自你的 Spotify 听歌记录",
                    ),
                    showChevron = true,
                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(
                        items = uiState.spotifyTopTracks,
                        key = { _, track -> "home_sp_top_${track.id}" },
                    ) { index, track ->
                        val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                        MupaCoverCard(
                            title = display.title,
                            subtitle = display.subtitle,
                            artworkUrl = track.artworkUrl,
                            onClick = {
                                if (onPlaySingleRadio != null) onPlaySingleRadio(track)
                                else onPlayTrack(uiState.spotifyTopTracks, index)
                            },
                            onLongClick = { onTrackMore(track) },
                        )
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.homeShelves(
    uiState: HomeUiState,
    stripArtistName: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onRefreshRecommendations: () -> Unit,
    onOpenArtist: (Artist) -> Unit,
    visibleShelves: List<Playlist>,
    onTrackMore: (Track) -> Unit,
) {
    // Rak rekomendasi dinamis (hingga 6 shelf, menghindari duplikasi dengan On Repeat Lokal)
    visibleShelves.forEachIndexed { shelfIdx, shelf ->
        item(key = shelf.id, contentType = "shelf_row") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MupaSectionHeader(
                    title = localizeHomeShelfTitle(shelf),
                    subtitle = localizeHomeShelfSubtitle(shelf),
                    actionText = if (shelfIdx == 0 && uiState.activeSource == AudioSourceType.STREAMING) {
                        if (uiState.isRefreshing) {
                            mupaTr(id = "Memuat…", en = "Loading…", zh = "加载中…")
                        } else {
                            mupaTr(id = "Segarkan", en = "Refresh", zh = "刷新")
                        }
                    } else {
                        null
                    },
                    onActionClick = if (shelfIdx == 0 && uiState.activeSource == AudioSourceType.STREAMING) {
                        onRefreshRecommendations
                    } else {
                        null
                    },
                    showChevron = true,
                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                )
                val shelfRowState = rememberLazyListState()
                LazyRow(
                    state = shelfRowState,
                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(
                        items = shelf.tracks,
                        key = { _, track -> "${shelf.id}_${track.id}" },
                    ) { index, track ->
                        val itemKey = "${shelf.id}_${track.id}"
                        val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                        MupaCoverCard(
                            title = display.title,
                            subtitle = display.subtitle,
                            artworkUrl = track.artworkUrl,
                            modifier = Modifier
                                .animateItem(placementSpec = MupaMotion.spatialDefaultSpring())
                                .mupaHorizontalShelfItemMotion(shelfRowState, itemKey),
                            onClick = { onPlayTrack(shelf.tracks, index) },
                            onLongClick = { onTrackMore(track) },
                        )
                    }
                }
            }
        }

        // Sisipkan strip "Artis Serupa & Temuan Baru" tepat setelah rak pertama agar Beranda terasa hidup
        if (shelfIdx == 0 && uiState.activeSource == AudioSourceType.STREAMING && uiState.relatedArtists.isNotEmpty()) {
            item(key = "home_related_artists") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    MupaSectionHeader(
                        title = mupaTr(id = "Artis Mirip Favoritmu", en = "Artists Like Your Favorites", zh = "类似你喜欢的艺人"),
                        subtitle = mupaTr(
                            id = "Ketuk untuk melihat diskografi resmi mereka",
                            en = "Tap to explore their official discography",
                            zh = "点击查看他们的官方作品集",
                        ),
                        showChevron = true,
                        modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(
                            items = uiState.relatedArtists,
                            key = { "home_rel_${it.id}" },
                        ) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(88.dp)
                                    .clip(MupaRadii.ArtworkSmall)
                                    .clickable { onOpenArtist(artist) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    size = 80.dp,
                                    shape = CircleShape,
                                    iconSize = 28.dp,
                                )
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
