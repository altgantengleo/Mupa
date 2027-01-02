package com.xeno.mupa.ui.screens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.rememberMupaSheetState
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.Track

internal enum class AccountStatSheetType {
    RECENTLY_PLAYED,
    FAVORITES,
    FOLLOWED_ARTISTS,
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AccountStatDetailSheet(
    type: AccountStatSheetType,
    tracks: List<Track>,
    favorites: List<Track>,
    followedArtists: List<Artist>,
    stripArtistName: Boolean,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onToggleFollowArtist: (Artist) -> Unit,
    onDismiss: () -> Unit,
) {
    val isOled = com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance.current.isOledMode
    val sheetBg = if (isOled) Color(0xFF0C0E14) else Color(0xFF131620)
    val sheetState = rememberMupaSheetState()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = sheetBg,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        val title = when (type) {
            AccountStatSheetType.RECENTLY_PLAYED -> mupaTr(id = "Riwayat Diputar (${tracks.size})", en = "Recently Played (${tracks.size})", zh = "最近播放 (${tracks.size})")
            AccountStatSheetType.FAVORITES -> mupaTr(id = "Lagu Favorit (${favorites.size})", en = "Favorites (${favorites.size})", zh = "收藏歌曲 (${favorites.size})")
            AccountStatSheetType.FOLLOWED_ARTISTS -> mupaTr(id = "Artis Diikuti (${followedArtists.size})", en = "Following (${followedArtists.size})", zh = "已关注艺人 (${followedArtists.size})")
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            MupaHairlineDivider()

            when (type) {
                AccountStatSheetType.FOLLOWED_ARTISTS -> {
                    if (followedArtists.isEmpty()) {
                        Text(
                            text = mupaTr(
                                id = "Belum ada artis yang diikuti. Buka halaman artis lalu ketuk ikon hati untuk mengikuti.",
                                en = "No followed artists yet. Open any artist page and tap the heart icon to follow.",
                                zh = "尚未关注艺人。打开任意艺人主页并轻点爱心即可关注。",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 18.dp),
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(followedArtists, key = { "acc_sheet_art_${it.id}" }) { artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpenArtist(artist) }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    MupaArtworkBox(
                                        artworkUrl = artist.artworkUrl,
                                        contentDescription = artist.name,
                                        size = 46.dp,
                                        shape = CircleShape,
                                        iconSize = 20.dp,
                                    )
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MupaAppleTonalPill(
                                        label = mupaTr(id = "Mengikuti", en = "Following", zh = "已关注"),
                                        selected = false,
                                        onClick = { onToggleFollowArtist(artist) },
                                    )
                                }
                                MupaHairlineDivider(startIndent = 62.dp)
                            }
                        }
                    }
                }
                AccountStatSheetType.FAVORITES, AccountStatSheetType.RECENTLY_PLAYED -> {
                    val itemsList = if (type == AccountStatSheetType.FAVORITES) favorites else tracks
                    if (itemsList.isEmpty()) {
                        Text(
                            text = if (type == AccountStatSheetType.FAVORITES) {
                                mupaTr(
                                    id = "Belum ada lagu favorit di sumber aktif.",
                                    en = "No favorite songs in the active source yet.",
                                    zh = "当前来源暂无收藏歌曲。",
                                )
                            } else {
                                mupaTr(
                                    id = "Belum ada riwayat putar. Putar lagu favoritmu untuk mulai mencatat riwayat.",
                                    en = "No playback history yet. Play a song to start tracking.",
                                    zh = "暂无播放记录。播放一首歌曲即可开始记录。",
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 18.dp),
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MupaAppleActionButton(
                                text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                                icon = Icons.Rounded.PlayArrow,
                                filledPrimary = true,
                                onClick = { onPlayTracks(itemsList, 0) },
                                modifier = Modifier.weight(1f),
                            )
                            MupaAppleActionButton(
                                text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                                icon = Icons.Rounded.Shuffle,
                                filledPrimary = false,
                                onClick = { onPlayTracks(itemsList.shuffled(), 0) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            itemsIndexed(
                                items = itemsList,
                                key = { idx, tr -> "acc_sheet_tr_${idx}_${tr.id}" },
                            ) { idx, tr ->
                                val disp = com.xeno.mupa.core.model.TrackDisplayRules.formatTrack(tr, stripArtistName)
                                MupaTrackRow(
                                    title = disp.title,
                                    subtitle = disp.subtitle,
                                    durationText = disp.durationText,
                                    artworkUrl = tr.artworkUrl,
                                    showHairlineDivider = idx < itemsList.lastIndex,
                                    onClick = { onPlayTracks(itemsList, idx) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
