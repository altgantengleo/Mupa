package com.xeno.mupa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaKineticSavePillButton
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.streaming.aggregator.CatalogRelease

@Composable
internal fun SearchReleaseDetailView(
    release: CatalogRelease,
    tracks: List<Track>,
    isLoading: Boolean,
    isSaved: Boolean = false,
    onToggleSave: () -> Unit = {},
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onDownloadAll: () -> Unit = {},
    onPlayAll: (List<Track>, Int) -> Unit,
    onPlayShuffled: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = MupaSpacing.ScreenHorizontal,
            end = MupaSpacing.ScreenHorizontal,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "rel_detail_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MupaGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = mupaTr(id = "Kembali", en = "Back", zh = "返回"),
                    onClick = onBack,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Text(
                    text = release.releaseType,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                MupaKineticSavePillButton(
                    isSaved = isSaved,
                    onToggle = onToggleSave,
                    savedLabel = mupaTr(id = "Tersimpan", en = "Saved", zh = "已保存"),
                    unsavedLabel = mupaTr(id = "Simpan", en = "Save", zh = "保存"),
                )
            }
        }

        item(key = "rel_detail_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaAppleCleanTokens.TonalCardShape)
                    .background(mupaAppleTonalFill())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = release.artworkUrl,
                        contentDescription = release.title,
                        size = 96.dp,
                        shape = MupaAppleCleanTokens.ShelfArtworkShape,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = release.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = release.artistName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val count = tracks.size.takeIf { it > 0 } ?: release.trackCount
                        val countLabel = if (count > 0) {
                            mupaTr(id = "$count lagu", en = "$count songs", zh = "$count 首歌曲")
                        } else {
                            null
                        }
                        val meta = buildString {
                            append(release.releaseType)
                            if (!release.releaseYear.isNullOrBlank()) {
                                append(" · ")
                                append(release.releaseYear)
                            }
                            if (countLabel != null) {
                                append(" · ")
                                append(countLabel)
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaPrimaryButton(
                            text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                            icon = Icons.Rounded.PlayArrow,
                            onClick = { onPlayAll(tracks, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                            icon = Icons.Rounded.Shuffle,
                            onClick = { onPlayShuffled(tracks) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaGlassIconButton(
                            icon = Icons.Rounded.DownloadForOffline,
                            contentDescription = mupaTr(
                                id = "Unduh semua lagu album",
                                en = "Download all album songs",
                                zh = "下载专辑全部歌曲",
                            ),
                            onClick = onDownloadAll,
                            size = 44.dp,
                            iconSize = 22.dp,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        if (isLoading && tracks.isEmpty()) {
            items(5) { MupaTrackRowSkeleton() }
        } else if (tracks.isEmpty()) {
            item(key = "rel_tracks_empty") {
                MupaEmptyState(
                    icon = Icons.Rounded.Album,
                    title = mupaTr(id = "Daftar lagu belum tersedia", en = "Tracklist unavailable", zh = "曲目列表暂不可用"),
                    subtitle = mupaTr(
                        id = "Rilisan ini belum mengembalikan daftar lagu.",
                        en = "This release didn't return a tracklist.",
                        zh = "该发行暂未返回曲目列表。",
                    ),
                )
            }
        } else {
            itemsIndexed(
                items = tracks,
                key = { idx, track -> "rel_trk_${idx}_${track.id}" },
            ) { idx, track ->
                val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                MupaTrackRow(
                    title = "${idx + 1}. ${display.title}",
                    subtitle = display.subtitle,
                    durationText = display.durationText,
                    artworkUrl = track.artworkUrl ?: release.artworkUrl,
                    isPlaying = track.id == currentPlayingTrackId,
                    onClick = { onPlayAll(tracks, idx) },
                    onMoreClick = { onTrackMore(track) },
                    showHairlineDivider = idx < tracks.lastIndex,
                )
            }
        }
    }
}
