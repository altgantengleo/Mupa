package com.xeno.mupa.ui.screens

import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaInteractiveLiquidTouch
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.streaming.aggregator.CatalogRelease

@Composable
internal fun SearchTrackItemRow(
    track: Track,
    index: Int,
    allTracks: List<Track>,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayFromSearch: ((Track) -> Unit)?,
    onMoreClick: (() -> Unit)? = null,
    onSwipePlayNext: (() -> Unit)? = null,
    onSwipeAddToQueue: (() -> Unit)? = null,
    showHairlineDivider: Boolean = true,
) {
    val display = TrackDisplayRules.formatTrack(track, stripArtistName)
    MupaTrackRow(
        title = display.title,
        subtitle = display.subtitle,
        durationText = display.durationText,
        artworkUrl = track.artworkUrl,
        isPlaying = track.id == currentPlayingTrackId,
        onClick = {
            if (track.sourceType == AudioSourceType.STREAMING) {
                if (onPlayFromSearch != null) {
                    onPlayFromSearch(track)
                } else {
                    onPlayTrack(listOf(track), 0)
                }
            } else {
                onPlayTrack(allTracks, index)
            }
        },
        onMoreClick = onMoreClick,
        onSwipePlayNext = onSwipePlayNext,
        onSwipeAddToQueue = onSwipeAddToQueue,
        showHairlineDivider = showHairlineDivider,
    )
}

@Composable
internal fun TopArtistSpotlightCard(
    artist: Artist,
    releasesCount: Int,
    isFollowed: Boolean = false,
    onToggleFollow: () -> Unit = {},
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MupaAppleCleanTokens.TonalCardShape)
            .background(mupaAppleTonalFill())
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                ),
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MupaArtworkBox(
                artworkUrl = artist.artworkUrl,
                contentDescription = artist.name,
                size = 76.dp,
                shape = CircleShape,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = mupaTr(id = "HASIL TERBAIK · ARTIS", en = "TOP RESULT · ARTIST", zh = "最佳结果 · 艺人"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (releasesCount > 0) {
                        mupaTr(
                            id = "Artis · $releasesCount rilisan · Ketuk untuk profil",
                            en = "Artist · $releasesCount releases · Tap for profile",
                            zh = "艺人 · $releasesCount 张发行 · 点击查看主页",
                        )
                    } else {
                        mupaTr(
                            id = "Artis · Ketuk untuk lagu & rilisan",
                            en = "Artist · Tap for songs & releases",
                            zh = "艺人 · 点击查看歌曲与发行",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MupaGlassIconButton(
                icon = Icons.Rounded.PlayArrow,
                contentDescription = mupaTr(
                    id = "Putar ${artist.name}",
                    en = "Play ${artist.name}",
                    zh = "播放 ${artist.name}",
                ),
                onClick = onPlay,
                size = 46.dp,
                iconSize = 24.dp,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MupaAppleTonalPill(
                label = if (isFollowed) {
                    mupaTr(id = "Diikuti", en = "Following", zh = "已关注")
                } else {
                    mupaTr(id = "Ikuti", en = "Follow", zh = "关注")
                },
                selected = isFollowed,
                leadingIcon = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.FavoriteBorder,
                onClick = onToggleFollow,
            )
        }
    }
}

@Composable
internal fun TopTrackSpotlightCard(
    track: Track,
    stripArtistName: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MupaAppleCleanTokens.TonalCardShape)
            .background(mupaAppleTonalFill())
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                ),
            )
            .clickable(onClick = onPlay)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = track.artworkUrl,
            contentDescription = disp.title,
            size = 76.dp,
            shape = RoundedCornerShape(12.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = if (isPlaying) {
                    mupaTr(id = "SEDANG DIPUTAR · HASIL TERBAIK", en = "NOW PLAYING · TOP RESULT", zh = "正在播放 · 最佳结果")
                } else {
                    mupaTr(id = "HASIL TERBAIK · LAGU", en = "TOP RESULT · SONG", zh = "最佳结果 · 歌曲")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = disp.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(disp.subtitle)
                if (!disp.durationText.isNullOrBlank()) {
                    append(" · ")
                    append(disp.durationText)
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = mupaTr(
                    id = "Opsi ${disp.title}",
                    en = "Options for ${disp.title}",
                    zh = "${disp.title} 的选项",
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MupaGlassIconButton(
            icon = Icons.Rounded.PlayArrow,
            contentDescription = mupaTr(
                id = "Putar ${disp.title}",
                en = "Play ${disp.title}",
                zh = "播放 ${disp.title}",
            ),
            onClick = onPlay,
            size = 46.dp,
            iconSize = 24.dp,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
internal fun ModeMaxSearchFooterCard(
    resultCount: Int,
    isMaxModeActive: Boolean,
    isLoadingMax: Boolean,
    onTriggerMaxSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MupaAppleCleanTokens.TonalCardShape)
            .background(
                if (isMaxModeActive) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                } else {
                    mupaAppleTonalFill()
                },
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.TravelExplore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMaxModeActive) {
                        mupaTr(id = "Mode Max Search Aktif", en = "Max Search Mode Active", zh = "最大搜索模式已开启")
                    } else {
                        mupaTr(id = "Belum menemukan lagumu?", en = "Can't find your song?", zh = "没找到想听的歌？")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        isLoadingMax -> mupaTr(
                            id = "Menyisir hingga 120 hasil lintas Deezer, iTunes, YouTube Music & Audius...",
                            en = "Scanning up to 120 results across Deezer, iTunes, YouTube Music & Audius...",
                            zh = "正在 Deezer、iTunes、YouTube Music 和 Audius 中扫描最多 120 条结果...",
                        )
                        isMaxModeActive -> mupaTr(
                            id = "Menampilkan $resultCount hasil terdalam (maks. 120 lagu lintas semua katalog).",
                            en = "Showing $resultCount deep results (up to 120 songs across all catalogs).",
                            zh = "已显示 $resultCount 条深度结果（跨曲库最多 120 首）。",
                        )
                        else -> mupaTr(
                            id = "Aktifkan Mode Max Search untuk menggali hingga 120 lagu lintas semua katalog.",
                            en = "Enable Max Search Mode to explore up to 120 songs across all catalogs.",
                            zh = "开启最大搜索模式，跨曲库挖掘最多 120 首歌曲。",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!isMaxModeActive || isLoadingMax) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Pill)
                    .background(
                        if (isLoadingMax) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                    )
                    .clickable(enabled = !isLoadingMax, onClick = onTriggerMaxSearch)
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (isLoadingMax) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = mupaTr(
                            id = "Menyisir hingga 120 hasil...",
                            en = "Scanning up to 120 results...",
                            zh = "正在扫描最多 120 条结果...",
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        text = mupaTr(
                            id = "Mode Max Search (Hingga 120)",
                            en = "Max Search Mode (Up to 120)",
                            zh = "最大搜索模式（最多 120 首）",
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReleaseCardCompact(
    release: CatalogRelease,
    onClick: () -> Unit,
    cardWidth: Dp = 152.dp,
) {
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(14.dp))
            .mupaInteractiveLiquidTouch()
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = release.artworkUrl,
            contentDescription = release.title,
            size = cardWidth,
            shape = MupaAppleCleanTokens.ShelfArtworkShape,
        )
        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(release.releaseType)
                if (!release.releaseYear.isNullOrBlank()) {
                    append(" · ")
                    append(release.releaseYear)
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ArtistAvatarTile(
    artist: Artist,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(90.dp)
            .clip(RoundedCornerShape(10.dp))
            .mupaInteractiveLiquidTouch()
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = artist.artworkUrl,
            contentDescription = artist.name,
            size = 76.dp,
            shape = CircleShape,
        )
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ArtistListRow(
    artist: Artist,
    onClick: () -> Unit,
    showHairlineDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 9.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MupaArtworkBox(
                artworkUrl = artist.artworkUrl,
                contentDescription = artist.name,
                size = 54.dp,
                shape = CircleShape,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist.genre?.takeIf { it.isNotBlank() }?.let {
                        mupaTr(id = "Artis · $it", en = "Artist · $it", zh = "艺人 · $it")
                    } ?: mupaTr(id = "Artis", en = "Artist", zh = "艺人"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
        if (showHairlineDivider) {
            MupaHairlineDivider(startIndent = 70.dp)
        }
    }
}

@Composable
internal fun ReleaseListRow(
    release: CatalogRelease,
    onClick: () -> Unit,
    showHairlineDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 9.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MupaArtworkBox(
                artworkUrl = release.artworkUrl,
                contentDescription = release.title,
                size = 56.dp,
                shape = RoundedCornerShape(12.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = release.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = buildString {
                    append(release.artistName)
                    append(" · ")
                    append(release.releaseType)
                    if (!release.releaseYear.isNullOrBlank()) {
                        append(" · ")
                        append(release.releaseYear)
                    }
                }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
        if (showHairlineDivider) {
            MupaHairlineDivider(startIndent = 72.dp)
        }
    }
}
