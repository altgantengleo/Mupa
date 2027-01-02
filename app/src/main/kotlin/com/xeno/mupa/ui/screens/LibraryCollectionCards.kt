package com.xeno.mupa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.ui.collection.fliesToPage

/**
 * Kartu Favorit cepat borderless tonal editorial untuk halaman `Semua` Pustaka.
 * Ketuk kartu langsung buka daftar Favorit; tombol Putar cepat di kanan memutar Favorit 1-ketuk.
 */
@Composable
internal fun LibraryFavoriteQuickCard(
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
internal fun LibraryPlaylistRowItem(
    playlist: MupaUserPlaylist,
    showDivider: Boolean,
    onOpen: () -> Unit,
    onAddSongs: () -> Unit,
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
            if (!playlist.customCoverPath.isNullOrBlank()) {
                MupaArtworkBox(
                    artworkUrl = playlist.customCoverPath,
                    contentDescription = playlist.name,
                    size = 56.dp,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fliesToPage(playlist.id, 10.dp),
                )
            } else {
                MupaCollageCover(
                    artworkUrls = playlist.tracks.map { it.artworkUrl },
                    size = 56.dp,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fliesToPage(playlist.id, 10.dp),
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
                    text = if (playlist.isPinned) {
                        mupaTr(
                            id = "Disematkan · ${playlist.tracks.size} lagu",
                            en = "Pinned · ${playlist.tracks.size} songs",
                            zh = "已置顶 · ${playlist.tracks.size} 首歌曲",
                        )
                    } else {
                        mupaTr(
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
        }
        if (showDivider) {
            MupaHairlineDivider(startIndent = 72.dp)
        }
    }
}

@Composable
internal fun LibrarySavedPlaylistRowItem(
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
                modifier = Modifier.fliesToPage(collection.id, 10.dp),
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
internal fun LibraryRecentGridTile(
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
                .aspectRatio(1f)
                .then(entry.pageId?.let { Modifier.fliesToPage(it, 14.dp) } ?: Modifier),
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
