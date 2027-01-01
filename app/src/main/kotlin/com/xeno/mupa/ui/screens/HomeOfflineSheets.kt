package com.xeno.mupa.ui.screens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import kotlinx.coroutines.flow.map

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun OfflinePlaylistSheet(
    uiState: HomeUiState,
    stripArtistName: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    pl: com.xeno.mupa.data.playlists.MupaUserPlaylist,
    onDismiss: () -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val offlineReadyTracks = remember(pl.tracks, uiState.offlineTrackIds) {
        pl.tracks.filter {
            it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds
        }
    }
    val displayTracks = offlineReadyTracks.ifEmpty { pl.tracks }
    ModalBottomSheet(
        onDismissRequest = { onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!pl.customCoverPath.isNullOrBlank()) {
                    MupaArtworkBox(
                        artworkUrl = pl.customCoverPath,
                        contentDescription = pl.name,
                        size = 64.dp,
                        shape = MupaRadii.ArtworkSmall,
                    )
                } else {
                    com.xeno.mupa.core.designsystem.component.MupaCollageCover(
                        artworkUrls = displayTracks.map { it.artworkUrl },
                        size = 64.dp,
                        shape = MupaRadii.ArtworkSmall,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = mupaTr(
                            id = "PLAYLIST OFFLINE · ${displayTracks.size} LAGU",
                            en = "OFFLINE PLAYLIST · ${displayTracks.size} SONGS",
                            zh = "离线歌单 · ${displayTracks.size} 首歌曲",
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = pl.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = mupaTr(
                            id = "Siap diputar tanpa koneksi internet",
                            en = "Ready to play without internet",
                            zh = "无需联网即可播放",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (displayTracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaPrimaryButton(
                        text = mupaTr(id = "Putar Semua", en = "Play All", zh = "播放全部"),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = {
                            onPlayTrack(displayTracks, 0)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    MupaSecondaryButton(
                        text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                        icon = Icons.Rounded.Shuffle,
                        onClick = {
                            onPlayTrack(displayTracks.shuffled(), 0)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    itemsIndexed(
                        items = displayTracks,
                        key = { idx, tr -> "off_pl_trk_${pl.id}_${tr.id}_$idx" },
                    ) { idx, tr ->
                        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                        val tag = if (tr.sourceType == AudioSourceType.LOCAL) mupaTr(id = "Lokal", en = "Local", zh = "本地") else mupaTr(id = "Offline", en = "Offline", zh = "离线")
                        MupaTrackRow(
                            title = disp.title,
                            subtitle = "$tag · ${disp.subtitle}",
                            durationText = disp.durationText,
                            artworkUrl = tr.artworkUrl,
                            onClick = {
                                onPlayTrack(displayTracks, idx)
                                onDismiss()
                            },
                            onMoreClick = { onTrackMore(tr) },
                            onSwipePlayNext = { onPlayNext(tr) },
                            onSwipeAddToQueue = { onAddToQueue(tr) },
                            showHairlineDivider = idx < displayTracks.lastIndex,
                        )
                    }
                }
            } else {
                MupaEmptyState(
                    icon = Icons.Rounded.LibraryMusic,
                    title = mupaTr(
                        id = "Playlist belum memiliki lagu offline",
                        en = "No offline songs in this playlist",
                        zh = "此歌单暂无离线歌曲",
                    ),
                    subtitle = mupaTr(
                        id = "Unduh lagu atau tambahkan file lokal ke playlist ini.",
                        en = "Download songs or add local files to this playlist.",
                        zh = "请下载歌曲或向此歌单添加本地文件。",
                    ),
                )
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun OfflineArtistSheet(
    stripArtistName: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    group: OfflineArtistGroup,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MupaArtworkBox(
                    artworkUrl = group.artist.artworkUrl,
                    contentDescription = group.artist.name,
                    size = 64.dp,
                    shape = CircleShape,
                    iconSize = 24.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = mupaTr(
                            id = "DI PERANGKATMU · ${group.tracks.size} LAGU",
                            en = "ON DEVICE · ${group.tracks.size} SONGS",
                            zh = "设备本地 · ${group.tracks.size} 首歌曲",
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = group.artist.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = mupaTr(
                            id = "Hanya lagu offline & impor yang tersimpan di HP ini",
                            en = "Only offline & imported songs stored on this device",
                            zh = "仅显示保存在此设备上的离线与导入歌曲",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MupaPrimaryButton(
                    text = mupaTr(id = "Putar Semua", en = "Play All", zh = "播放全部"),
                    icon = Icons.Rounded.PlayArrow,
                    onClick = {
                        onPlayTrack(group.tracks, 0)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
                MupaSecondaryButton(
                    text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                    icon = Icons.Rounded.Shuffle,
                    onClick = {
                        onPlayTrack(group.tracks.shuffled(), 0)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(320.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                itemsIndexed(
                    items = group.tracks,
                    key = { _, tr -> "off_art_trk_${tr.id}" },
                ) { idx, tr ->
                    val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                    val tag = if (tr.sourceType == AudioSourceType.LOCAL) mupaTr(id = "Lokal", en = "Local", zh = "本地") else mupaTr(id = "Offline", en = "Offline", zh = "离线")
                    MupaTrackRow(
                        title = disp.title,
                        subtitle = "$tag · ${disp.subtitle}",
                        durationText = disp.durationText,
                        artworkUrl = tr.artworkUrl,
                        onClick = {
                            onPlayTrack(group.tracks, idx)
                            onDismiss()
                        },
                        onSwipePlayNext = { onPlayNext(tr) },
                        onSwipeAddToQueue = { onAddToQueue(tr) },
                        showHairlineDivider = idx < group.tracks.lastIndex,
                    )
                }
            }
        }
    }
}
