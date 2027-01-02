package com.xeno.mupa.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalSurface
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaSearchField
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.DownloadStatus
import com.xeno.mupa.data.lyrics.LyricsRepository
import com.xeno.mupa.data.offline.OfflineArtistBucket
import com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.isAutoOfflinePlaylistId
import com.xeno.mupa.ui.collection.fliesToPage
import com.xeno.mupa.ui.components.MiyuPose
import com.xeno.mupa.ui.components.MupaPoppingMascot

internal fun LazyListScope.libraryDownloadsItems(
    uiState: LibraryUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    effectiveOfflineQ: String,
    offlineSearchQuery: String,
    downloadsSubTab: Int,
    autoOfflineEnabled: Boolean,
    allKnownPlaylists: List<MupaUserPlaylist>,
    downloadArtistBuckets: List<OfflineArtistBucket>,
    libPrefsCtx: Context,
    isInlineSearchOpen: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)?,
    onDownloadMissingOfflineLyrics: (List<Track>) -> Unit,
    onCancelDownload: (String) -> Unit,
    onToggleDownloadsPaused: (resume: Boolean) -> Unit,
    onRetryFailedDownloads: () -> Unit,
    onDismissFailedDownloads: () -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onOpenClearDownloadsDialog: () -> Unit,
    onOpenMultiDownloadSheet: () -> Unit,
    onOpenOfflinePlaylistBuilder: () -> Unit,
    onSetOfflineBuilderInitialName: (String) -> Unit,
    onOfflineSearchQueryChange: (String) -> Unit,
    onDownloadsSubTabChange: (Int) -> Unit,
    onSort: () -> Unit,
    onOpenOfflineArtist: (Pair<Artist, List<Track>>) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onContextTrack: (Track) -> Unit,
) {
    val mbText = String.format(java.util.Locale.US, "%.1f MB", uiState.offlineTotalBytes / (1024.0 * 1024.0))
    val totalDurMs = uiState.offlineTracks.sumOf { it.durationMs.coerceAtLeast(0L) }
    val totalDurMins = (totalDurMs / 60_000L).toInt()
    val downloadedLyricsCount = uiState.offlineTracks.count { it.id in uiState.offlineLyricsTrackIds }
    val lyricEligibleOfflineTracks = uiState.offlineTracks.filterNot {
        LyricsRepository.isNoLyricsTrack(it.title, it.artistName)
    }
    val missingLyricsCount = lyricEligibleOfflineTracks.count { it.id !in uiState.offlineLyricsTrackIds }
    val filteredOffline = run {
        val matched = uiState.downloadsMatching(effectiveOfflineQ)
        when (uiState.sort) {
            LibrarySort.RECENT -> matched.sortedByDescending { it.dateAddedEpochMs }
            LibrarySort.TITLE_ASC -> matched.sortedBy {
                TrackDisplayRules.formatTrack(it, stripArtistName).title.lowercase()
            }
            LibrarySort.ARTIST -> matched.sortedWith(
                compareBy<Track> { it.artistName.lowercase() }
                    .thenBy { TrackDisplayRules.formatTrack(it, stripArtistName).title.lowercase() },
            )
            LibrarySort.MOST_PLAYED -> matched.sortedByDescending { it.playCount }
        }
    }

    if (uiState.offlineTracks.isEmpty() && uiState.activeDownloads.isEmpty() && uiState.failedDownloads.isEmpty()) {
        item(key = "lib_downloads_empty") {
            MupaEmptyState(
                icon = Icons.Rounded.DownloadForOffline,
                title = mupaTr(id = "Belum ada lagu diunduh", en = "No downloaded songs yet", zh = "暂无已下载歌曲"),
                subtitle = mupaTr(
                    id = "Unduh banyak lagu sekaligus dari Artis, Favorit, atau Playlist — atau ketuk menu ⋮ pada lagu streaming mana saja.",
                    en = "Download multiple songs from Artists, Favorites, or Playlists — or tap ⋮ on any streaming song.",
                    zh = "可从艺人、收藏或歌单批量下载歌曲，或在任意在线歌曲上点击 ⋮ 下载。",
                ),
                actionLabel = mupaTr(
                    id = "Unduh Massal (Artis / Playlist)",
                    en = "Batch Download (Artist / Playlist)",
                    zh = "批量下载（艺人 / 歌单）",
                ),
                onAction = { onOpenMultiDownloadSheet() },
            )
        }
    } else {
        // Hero Ringkasan Unduhan Offline — borderless tonal iOS 26
        item(key = "lib_downloads_summary") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaAppleCleanTokens.TonalCardShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                mupaAppleTonalFill(),
                                MupaPalette.WarmAmber.copy(alpha = 0.08f),
                            ),
                        ),
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FlightTakeoff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = mupaTr(
                                    id = "Siap Mode Pesawat · 0 Kuota",
                                    en = "Airplane Mode Ready · 0 Data",
                                    zh = "飞行模式可用 · 零流量",
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = mupaTr(
                                id = "${uiState.offlineTracks.size} lagu tersimpan offline",
                                en = "${uiState.offlineTracks.size} songs saved offline",
                                zh = "已离线保存 ${uiState.offlineTracks.size} 首歌曲",
                            ),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val dlSummaryUsed = mupaTr(
                            id = "$mbText terpakai",
                            en = "$mbText used",
                            zh = "已用 $mbText",
                        )
                        val dlSummaryLyrics = if (downloadedLyricsCount > 0) {
                            mupaTr(
                                id = " · $downloadedLyricsCount berlirik",
                                en = " · $downloadedLyricsCount with lyrics",
                                zh = " · $downloadedLyricsCount 首含歌词",
                            )
                        } else ""
                        val dlSummaryDur = if (totalDurMins > 0) {
                            mupaTr(
                                id = " · $totalDurMins mnt",
                                en = " · $totalDurMins min",
                                zh = " · $totalDurMins 分钟",
                            )
                        } else ""
                        Text(
                            text = "$dlSummaryUsed$dlSummaryLyrics$dlSummaryDur",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (uiState.offlineTracks.isNotEmpty()) {
                        MupaGlassIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = mupaTr(
                                id = "Hapus semua unduhan",
                                en = "Delete all downloads",
                                zh = "删除全部下载",
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = onOpenClearDownloadsDialog,
                        )
                    }
                }

                if (filteredOffline.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaAppleActionButton(
                            text = mupaTr(id = "Putar Semua", en = "Play All", zh = "播放全部"),
                            icon = Icons.Rounded.PlayArrow,
                            filledPrimary = true,
                            onClick = { onPlayTrack(filteredOffline, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaAppleActionButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                            icon = Icons.Rounded.Shuffle,
                            filledPrimary = false,
                            onClick = {
                                if (onPlayShuffled != null) {
                                    onPlayShuffled(filteredOffline, QueueSource.Local("Unduhan Offline"))
                                } else {
                                    onPlayTrack(filteredOffline.shuffled(), 0)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MupaAppleTonalPill(
                        label = mupaTr(id = "Unduh Massal", en = "Batch Download", zh = "批量下载"),
                        selected = false,
                        leadingIcon = Icons.Rounded.DownloadForOffline,
                        onClick = onOpenMultiDownloadSheet,
                        modifier = Modifier.weight(1f),
                    )
                    MupaAppleTonalPill(
                        label = mupaTr(id = "Playlist Offline", en = "Offline Playlist", zh = "离线歌单"),
                        selected = false,
                        leadingIcon = Icons.Rounded.Add,
                        onClick = {
                            onSetOfflineBuilderInitialName("")
                            onOpenOfflinePlaylistBuilder()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Akses cepat Playlist Otomatis Offline dari ringkasan Unduhan
                if (uiState.offlineTracks.isNotEmpty() && downloadsSubTab != 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(mupaAppleTonalFill(strong = true))
                            .clickable { onDownloadsSubTabChange(2) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = mupaTr(
                                    id = "Playlist Otomatis Offline",
                                    en = "Auto Offline Playlists",
                                    zh = "自动离线歌单",
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (autoOfflineEnabled) {
                                mupaTr(id = "Aktif · Lihat", en = "On · View", zh = "已开启 · 查看")
                            } else {
                                mupaTr(id = "Mati · Atur", en = "Off · Setup", zh = "已关闭 · 设置")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (autoOfflineEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }

                // Tombol 1-ketuk lengkapi lirik offline untuk lagu unduhan lama yang belum punya lirik
                val backfill = uiState.lyricsBackfillProgress
                if (backfill != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = mupaTr(
                                id = "Mengunduh lirik offline ${backfill.first}/${backfill.second}...",
                                en = "Downloading offline lyrics ${backfill.first}/${backfill.second}...",
                                zh = "正在下载离线歌词 ${backfill.first}/${backfill.second}...",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else if (missingLyricsCount > 0) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable { onDownloadMissingOfflineLyrics(lyricEligibleOfflineTracks) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = mupaTr(
                                id = "Lengkapi $missingLyricsCount lirik",
                                en = "Fetch $missingLyricsCount lyrics",
                                zh = "补全 $missingLyricsCount 首LRC歌词",
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Sedang Mengunduh (Live Progress per lagu + tombol Batal)
        if (uiState.activeDownloads.isNotEmpty()) {
            item(key = "lib_downloads_active_hdr") {
                val count = uiState.activeDownloads.size
                val headerStatus = uiState.activeDownloads.first().status
                val needsResume = headerStatus == DownloadStatus.PAUSED || headerStatus == DownloadStatus.WAITING_WIFI
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (headerStatus) {
                            DownloadStatus.PAUSED, DownloadStatus.WAITING_WIFI, DownloadStatus.WAITING_NETWORK ->
                                "${downloadStatusLabel(headerStatus)} ($count)"
                            else -> mupaTr(
                                id = "Sedang Mengunduh ($count)",
                                en = "Downloading ($count)",
                                zh = "正在下载 ($count)",
                            )
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    MupaTextButton(
                        text = when {
                            headerStatus == DownloadStatus.WAITING_WIFI ->
                                mupaTr(id = "Pakai data seluler", en = "Use mobile data", zh = "使用移动数据")
                            needsResume -> mupaTr(id = "Lanjut semua", en = "Resume all", zh = "全部继续")
                            else -> mupaTr(id = "Jeda semua", en = "Pause all", zh = "全部暂停")
                        },
                        accent = needsResume,
                        onClick = { onToggleDownloadsPaused(needsResume) },
                    )
                }
            }
            items(
                items = uiState.activeDownloads,
                key = { "dl_act_${it.track.id}" },
            ) { item ->
                val isDownloading = item.status == DownloadStatus.DOWNLOADING
                val pct = (item.progress * 100f).toInt().coerceIn(1, 99)
                MupaAppleTonalSurface(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = item.track.artworkUrl,
                            contentDescription = item.track.title,
                            size = 44.dp,
                            shape = MupaAppleCleanTokens.RowArtworkShape,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = item.track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (isDownloading) "$pct%" else downloadStatusLabel(item.status),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                    ),
                                    color = if (isDownloading) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            if (isDownloading) {
                                LinearProgressIndicator(
                                    progress = { item.progress.coerceIn(0.03f, 0.99f) },
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = mupaAppleTonalFill(strong = true),
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(MupaRadii.Pill),
                                )
                            }
                        }
                        IconButton(
                            onClick = { onCancelDownload(item.track.id) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = mupaTr(
                                    id = "Batalkan unduhan",
                                    en = "Cancel download",
                                    zh = "取消下载",
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Unduhan Gagal (Tombol Ulangi Semua 1-tap)
        if (uiState.failedDownloads.isNotEmpty()) {
            item(key = "lib_downloads_failed_banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MupaPalette.ErrorContainer.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = mupaTr(
                            id = "${uiState.failedDownloads.size} unduhan gagal",
                            en = "${uiState.failedDownloads.size} downloads failed",
                            zh = "${uiState.failedDownloads.size} 项下载失败",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MupaPalette.OnErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        MupaTextButton(
                            text = mupaTr(id = "Ulangi", en = "Retry", zh = "重试"),
                            accent = true,
                            onClick = onRetryFailedDownloads,
                        )
                        MupaTextButton(
                            text = mupaTr(id = "Tutup", en = "Close", zh = "关闭"),
                            onClick = onDismissFailedDownloads,
                        )
                    }
                }
            }
        }

        // Kotak Cari Instan borderless di dalam Unduhan Offline (disembunyikan saat pencarian header inline aktif)
        if (uiState.offlineTracks.size >= 4 && !isInlineSearchOpen) {
            item(key = "lib_downloads_search") {
                MupaSearchField(
                    query = offlineSearchQuery,
                    onQueryChange = onOfflineSearchQueryChange,
                    placeholder = mupaTr(
                        id = "Cari di unduhan offline...",
                        en = "Search offline downloads...",
                        zh = "搜索离线下载...",
                    ),
                )
            }
        }

        // Gabungkan playlist Lokal & Streaming agar playlist yang berisi lagu unduhan TETAP tampil di Mode Ponsel maupun Awan
        val qPl = effectiveOfflineQ
        val downloadPlaylists = allKnownPlaylists
            .filter { pl ->
                val isOfflineOrHasDownloaded = pl.sourceType == AudioSourceType.LOCAL ||
                    pl.tracks.any { it.id in uiState.offlineTrackIds }
                val matchesQ = qPl.isEmpty() || pl.name.lowercase().contains(qPl)
                isOfflineOrHasDownloaded && matchesQ
            }
        if (uiState.offlineTracks.isNotEmpty() || downloadPlaylists.isNotEmpty()) {
            item(key = "lib_downloads_subtabs") {
                val subTabLabels = listOf(
                    mupaTr(
                        id = "Lagu (${filteredOffline.size})",
                        en = "Songs (${filteredOffline.size})",
                        zh = "歌曲 (${filteredOffline.size})",
                    ),
                    mupaTr(
                        id = "Artis (${downloadArtistBuckets.size})",
                        en = "Artists (${downloadArtistBuckets.size})",
                        zh = "艺人 (${downloadArtistBuckets.size})",
                    ),
                    mupaTr(
                        id = "Playlist (${downloadPlaylists.size})",
                        en = "Playlists (${downloadPlaylists.size})",
                        zh = "歌单 (${downloadPlaylists.size})",
                    ),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            val fadePx = 28.dp.toPx().coerceAtMost(size.width * 0.25f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startX = size.width - fadePx,
                                    endX = size.width,
                                ),
                                topLeft = Offset(size.width - fadePx, 0f),
                                size = Size(fadePx, size.height),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(subTabLabels) { idx, label ->
                        MupaAppleTonalPill(
                            label = label,
                            selected = downloadsSubTab.coerceIn(0, 2) == idx,
                            onClick = { onDownloadsSubTabChange(idx) },
                        )
                    }
                    item(key = "dl_subtab_trailing_pad") {
                        Spacer(modifier = Modifier.width(16.dp))
                    }
                }
                LibrarySortButton(isFiltered = false, onClick = onSort)
                }
            }
        }

        if (downloadsSubTab == 2) {
            item(key = "lib_downloads_create_playlist_btn") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MupaAppleActionButton(
                        text = mupaTr(
                            id = "Buat Playlist Offline Manual",
                            en = "Create Manual Offline Playlist",
                            zh = "手动创建离线歌单",
                        ),
                        icon = Icons.Rounded.Add,
                        filledPrimary = false,
                        onClick = {
                            onSetOfflineBuilderInitialName("")
                            onOpenOfflinePlaylistBuilder()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MupaAppleTonalSurface(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                AutoOfflinePlaylistPrefs.setEnabled(
                                    libPrefsCtx,
                                    !autoOfflineEnabled,
                                )
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mupaTr(
                                        id = "Playlist Otomatis Offline",
                                        en = "Auto Offline Playlists",
                                        zh = "自动离线歌单",
                                    ),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = mupaTr(
                                        id = "Favorit Offline & Unduhan Terbaru otomatis",
                                        en = "Auto Offline Favorites & Recent Downloads",
                                        zh = "自动生成离线收藏与最近下载",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Switch(
                                checked = autoOfflineEnabled,
                                onCheckedChange = { enabled ->
                                    AutoOfflinePlaylistPrefs.setEnabled(
                                        libPrefsCtx,
                                        enabled,
                                    )
                                },
                            )
                        }
                    }
                }
            }
            if (downloadPlaylists.isEmpty()) {
                item(key = "lib_downloads_playlists_empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MupaPoppingMascot(
                            pose = MiyuPose.CHIBI_BOX,
                            size = 118.dp,
                        )
                        MupaEmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = mupaTr(
                                id = "Belum ada playlist unduhan",
                                en = "No offline playlists yet",
                                zh = "暂无离线歌单",
                            ),
                            subtitle = mupaTr(
                                id = "Susun sendiri playlist offline manual dari lagu unduhan & folder lokalmu di sini.",
                                en = "Build custom offline playlists from your downloads & local folders here.",
                                zh = "在这里用已下载歌曲和本地文件夹创建你的离线歌单。",
                            ),
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = downloadPlaylists,
                    key = { _, pl -> "dl_pl_${pl.id}" },
                ) { idx, pl ->
                    val isAutoPl = isAutoOfflinePlaylistId(pl.id)
                    val offlineReadyTracks = pl.tracks.filter {
                        it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds
                    }
                    val readyCount = offlineReadyTracks.size
                    val totalCount = pl.tracks.size
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenPlaylist(pl.id) }
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (!pl.customCoverPath.isNullOrBlank()) {
                                MupaArtworkBox(
                                    artworkUrl = pl.customCoverPath,
                                    contentDescription = pl.name,
                                    size = 52.dp,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fliesToPage(pl.id, 10.dp),
                                )
                            } else {
                                MupaCollageCover(
                                    artworkUrls = pl.tracks.map { it.artworkUrl },
                                    size = 52.dp,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fliesToPage(pl.id, 10.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when {
                                        isAutoPl && totalCount > 0 -> mupaTr(
                                            id = "Otomatis · $totalCount lagu · 100% Siap Offline",
                                            en = "Auto · $totalCount songs · 100% Ready Offline",
                                            zh = "自动 · $totalCount 首 · 100% 已离线",
                                        )
                                        totalCount == 0 -> mupaTr(
                                            id = "Playlist kosong",
                                            en = "Empty playlist",
                                            zh = "空歌单",
                                        )
                                        readyCount == totalCount -> mupaTr(
                                            id = "$totalCount lagu · 100% Siap Offline",
                                            en = "$totalCount songs · 100% Ready Offline",
                                            zh = "$totalCount 首 · 100% 已离线",
                                        )
                                        else -> mupaTr(
                                            id = "$totalCount lagu · $readyCount/$totalCount siap offline",
                                            en = "$totalCount songs · $readyCount/$totalCount ready offline",
                                            zh = "$totalCount 首 · $readyCount/$totalCount 已离线",
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (totalCount > 0 && (isAutoPl || readyCount == totalCount)) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (offlineReadyTracks.isNotEmpty()) {
                                MupaGlassIconButton(
                                    icon = Icons.Rounded.PlayArrow,
                                    contentDescription = mupaTr(
                                        id = "Putar playlist",
                                        en = "Play playlist",
                                        zh = "播放歌单",
                                    ),
                                    tint = MaterialTheme.colorScheme.primary,
                                    size = 36.dp,
                                    onClick = { onPlayTrack(offlineReadyTracks, 0) },
                                )
                            }
                        }
                        if (idx < downloadPlaylists.lastIndex) {
                            MupaHairlineDivider(startIndent = 68.dp)
                        }
                    }
                }
            }
        } else if (downloadsSubTab == 1) {
            if (downloadArtistBuckets.isEmpty()) {
                item(key = "lib_downloads_artists_empty") {
                    MupaEmptyState(
                        icon = Icons.Rounded.Person,
                        title = mupaTr(
                            id = "Belum ada artis unduhan",
                            en = "No downloaded artists yet",
                            zh = "暂无已下载艺人",
                        ),
                        subtitle = mupaTr(
                            id = "Unduh lagu agar daftar artis unduhan tampil di sini.",
                            en = "Download songs to see downloaded artists here.",
                            zh = "下载歌曲后即可在此查看对应艺人。",
                        ),
                    )
                }
            } else {
                itemsIndexed(
                    items = downloadArtistBuckets,
                    key = { _, bucket -> "dl_art_${bucket.artist.id}" },
                ) { idx, bucket ->
                    val artMb = String.format(java.util.Locale.US, "%.1f MB", bucket.totalBytes / (1024.0 * 1024.0))
                    val artBase = mupaTr(
                        id = "${bucket.tracks.size} lagu unduhan",
                        en = "${bucket.tracks.size} downloaded songs",
                        zh = "${bucket.tracks.size} 首已下载",
                    )
                    val artLyrics = if (bucket.lyricsCount > 0) {
                        mupaTr(
                            id = " · ${bucket.lyricsCount} berlirik",
                            en = " · ${bucket.lyricsCount} with lyrics",
                            zh = " · ${bucket.lyricsCount} 首含歌词",
                        )
                    } else ""
                    val artSize = if (bucket.totalBytes > 0L) " · $artMb" else ""
                    OfflineArtistRowItem(
                        bucket = bucket,
                        subtitle = "$artBase$artLyrics$artSize",
                        showDivider = idx < downloadArtistBuckets.lastIndex,
                        onClick = { onOpenOfflineArtist(bucket.artist to bucket.tracks) },
                    )
                }
            }
        } else {
            itemsIndexed(
                items = filteredOffline,
                key = { _, tr -> "off_${tr.id}" },
            ) { idx, tr ->
                val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                val sizeBytes = uiState.offlineTrackSizes[tr.id] ?: 0L
                val sizeLabel = if (sizeBytes > 0L) {
                    String.format(java.util.Locale.US, "%.1f MB · ", sizeBytes / (1024.0 * 1024.0))
                } else {
                    ""
                }
                val lyrLabel = if (tr.id in uiState.offlineLyricsTrackIds) {
                    mupaTr(id = "Lirik · ", en = "Lyrics · ", zh = "歌词 · ")
                } else ""
                val offLabel = mupaTr(id = "Offline · ", en = "Offline · ", zh = "离线 · ")
                MupaTrackRow(
                    title = disp.title,
                    subtitle = "${sizeLabel}${lyrLabel}${offLabel}${disp.subtitle}",
                    durationText = disp.durationText,
                    artworkUrl = tr.artworkUrl,
                    isPlaying = tr.id == currentPlayingTrackId,
                    showHairlineDivider = idx < filteredOffline.lastIndex,
                    onClick = { onPlayTrack(filteredOffline, idx) },
                    onMoreClick = { onContextTrack(tr) },
                    onSwipePlayNext = { onPlayNext(tr) },
                    onSwipeAddToQueue = { onAddToQueue(tr) },
                )
            }
        }
    }
}

@Composable
private fun downloadStatusLabel(status: DownloadStatus): String = when (status) {
    DownloadStatus.DOWNLOADING -> mupaTr(id = "Mengunduh", en = "Downloading", zh = "正在下载")
    DownloadStatus.WAITING -> mupaTr(id = "Menunggu", en = "Waiting", zh = "等待中")
    DownloadStatus.WAITING_WIFI -> mupaTr(id = "Menunggu Wi-Fi", en = "Waiting for Wi-Fi", zh = "等待 Wi-Fi")
    DownloadStatus.WAITING_NETWORK -> mupaTr(id = "Menunggu jaringan", en = "Waiting for network", zh = "等待网络")
    DownloadStatus.PAUSED -> mupaTr(id = "Dijeda", en = "Paused", zh = "已暂停")
}
