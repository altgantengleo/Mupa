@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.xeno.mupa.ui.screens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaRankedTrackRow
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules

internal fun LazyListScope.searchDiscovery(
    uiState: SearchUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onSubmitQuery: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onRemoveRecentTrack: (String) -> Unit,
    onClearAllRecent: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayFromSearch: ((Track) -> Unit)?,
    onOpenArtist: (Artist) -> Unit,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    favoriteArtists: List<Artist>,
) {
    // 1. Riwayat Pencarian ala Spotify: Lagu yang baru dicari & diputar + chip kata kunci
    if (uiState.recentTracks.isNotEmpty() || uiState.recentQueries.isNotEmpty()) {
        item(key = "recent_header") {
            MupaSectionHeader(
                title = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.recentSearches,
                actionText = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.clearAction,
                onActionClick = onClearAllRecent,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
        }
    }
    if (uiState.recentTracks.isNotEmpty()) {
        val recentTracksToShow = uiState.recentTracks.take(6)
        itemsIndexed(
            items = recentTracksToShow,
            key = { _, track -> "recent_track_${track.id}" },
            contentType = { _, _ -> "recent_track" },
        ) { idx, recentTrack ->
            val disp = TrackDisplayRules.formatTrack(recentTrack, stripArtistName)
            val rowHaptics = com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics.current
            com.xeno.mupa.core.designsystem.component.MupaSwipeToQueueRow(
                onSwipePlayNext = { onPlayNext(recentTrack) },
                onSwipeAddToQueue = { onAddToQueue(recentTrack) },
            ) { swipeMod ->
            Column(modifier = swipeMod.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onClick = {
                                if (onPlayFromSearch != null) {
                                    onPlayFromSearch(recentTrack)
                                } else {
                                    onPlayTrack(listOf(recentTrack), 0)
                                }
                            },
                            onLongClick = {
                                rowHaptics.tick()
                                onTrackMore(recentTrack)
                            },
                        )
                        .padding(vertical = 8.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = recentTrack.artworkUrl,
                        contentDescription = disp.title,
                        size = 46.dp,
                        shape = MupaAppleCleanTokens.RowArtworkShape,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = disp.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (recentTrack.id == currentPlayingTrackId) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = mupaTr(
                                id = "Lagu · ${disp.subtitle}",
                                en = "Song · ${disp.subtitle}",
                                zh = "歌曲 · ${disp.subtitle}",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = { onTrackMore(recentTrack) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = mupaTr(
                                    id = "Opsi ${disp.title}",
                                    en = "Options for ${disp.title}",
                                    zh = "${disp.title} 的选项",
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { onRemoveRecentTrack(recentTrack.id) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = mupaTr(
                                    id = "Hapus ${disp.title}",
                                    en = "Remove ${disp.title}",
                                    zh = "移除 ${disp.title}",
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (idx < recentTracksToShow.lastIndex) {
                    MupaHairlineDivider(startIndent = 60.dp)
                }
            }
            }
        }
    }
    if (uiState.recentQueries.isNotEmpty()) {
        item(key = "recent_chips_row") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 2.dp),
            ) {
                items(
                    items = uiState.recentQueries,
                    key = { "recent_chip_$it" },
                ) { recent ->
                    Row(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(mupaAppleTonalFill())
                            .clickable { onSubmitQuery(recent) }
                            .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = recent,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable { onRemoveRecent(recent) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = mupaTr(
                                    id = "Hapus $recent",
                                    en = "Remove $recent",
                                    zh = "移除 $recent",
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // 2. Pintasan Artis Favorit (avatar bulat langsung ke profil diskografi resmi)
    if (favoriteArtists.isNotEmpty()) {
        item(key = "search_fav_artists_header") {
            MupaSectionHeader(
                title = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.favoriteArtistsTitle,
                subtitle = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.favoriteArtistsSubtitle,
                showChevron = true,
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
            )
        }
        item(key = "search_fav_artists_row") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(
                    items = favoriteArtists,
                    key = { "fav_shortcut_${it.id}" },
                ) { artist ->
                    ArtistAvatarTile(
                        artist = artist,
                        onClick = { onOpenArtist(artist) },
                    )
                }
            }
        }
    }

    // 2.5. Tagar Scene Personal (berbasis Taste Profile on-device, seperti #phonk #montagem #anime)
    if (uiState.personalSceneTags.isNotEmpty()) {
        item(key = "personal_scene_tags") {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaSectionHeader(
                    title = mupaTr(id = "Scene Untukmu", en = "Scenes for You", zh = "为你推荐场景"),
                    subtitle = mupaTr(
                        id = "Dibentuk otomatis dari seleramu di perangkat",
                        en = "Built on-device from your listening taste",
                        zh = "根据你的本地听歌偏好自动生成",
                    ),
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = uiState.personalSceneTags,
                        key = { "scene_tag_$it" },
                    ) { tag ->
                        MupaAppleTonalPill(
                            label = tag,
                            selected = false,
                            onClick = { onSubmitQuery(tag.removePrefix("#")) },
                        )
                    }
                }
            }
        }
    }

    // 4. Top 10 Artis Terkenal (tangga artis global live -> buka profil diskografi resmi!)
    if (uiState.trendingArtists.isNotEmpty()) {
        item(key = "top10_famous_artists_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Top 10 Artis Terkenal", en = "Top 10 Popular Artists", zh = "热门艺人 Top 10"),
                subtitle = mupaTr(
                    id = "Artis paling populer sekarang · ketuk untuk diskografi resmi",
                    en = "Trending artists now · tap for official discography",
                    zh = "当前热门艺人 · 点击查看官方作品",
                ),
                showChevron = true,
                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
            )
        }
        item(key = "top10_famous_artists_row") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                itemsIndexed(
                    items = uiState.trendingArtists.take(10),
                    key = { _, artist -> "top10_art_${artist.id}" },
                ) { idx, artist ->
                    Column(
                        modifier = Modifier
                            .width(86.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenArtist(artist) }
                            .padding(horizontal = 2.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            MupaArtworkBox(
                                artworkUrl = artist.artworkUrl,
                                contentDescription = artist.name,
                                size = 74.dp,
                                shape = CircleShape,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (idx < 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    )
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (idx < 3) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    // 5. Top 10 Lagu Teratas (Tangga Lagu Terkenal)
    if (uiState.trendingTracks.isNotEmpty()) {
        item(key = "trending_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Top 10 Lagu Teratas", en = "Top 10 Songs", zh = "热门歌曲 Top 10"),
                subtitle = mupaTr(
                    id = "Hits terkenal global saat ini · ketuk untuk putar",
                    en = "Top global hits right now · tap to play",
                    zh = "当前全球热门金曲 · 点击播放",
                ),
                actionText = mupaTr(id = "Putar semua", en = "Play all", zh = "播放全部"),
                onActionClick = { onPlayTrack(uiState.trendingTracks, 0) },
                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
            )
        }
        val topTrending = uiState.trendingTracks.take(10)
        itemsIndexed(
            items = topTrending,
            key = { _, track -> "trend_${track.id}" },
            contentType = { _, _ -> "ranked_track" },
        ) { idx, track ->
            val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
            Column(modifier = Modifier.fillMaxWidth()) {
                MupaRankedTrackRow(
                    rank = idx + 1,
                    title = disp.title,
                    subtitle = disp.subtitle,
                    artworkUrl = track.artworkUrl,
                    trailingMeta = disp.durationText,
                    isPlaying = track.id == currentPlayingTrackId,
                    onClick = { onPlayTrack(uiState.trendingTracks, idx) },
                    onMoreClick = { onTrackMore(track) },
                )
                if (idx < topTrending.lastIndex) {
                    MupaHairlineDivider(startIndent = 86.dp)
                }
            }
        }
    }
}
