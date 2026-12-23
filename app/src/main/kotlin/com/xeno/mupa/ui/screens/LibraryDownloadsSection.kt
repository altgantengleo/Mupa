package com.xeno.mupa.ui.screens

import android.net.Uri
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.QueueSource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.local.LocalImportProgress
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.local.db.LocalFolderEntity
import com.xeno.mupa.data.local.db.UserPlaylistEntity
import com.xeno.mupa.data.offline.ActiveDownloadItem
import com.xeno.mupa.data.offline.OfflineArtistBucket
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.offline.OfflineArtistOriginFilter
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.ui.components.MupaAddToPlaylistSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.xeno.mupa.core.model.Playlist
import androidx.compose.foundation.lazy.LazyListScope

internal fun LazyListScope.libraryDownloadsItems(
    uiState: LibraryUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    effectiveOfflineQ: String,
    offlineSearchQuery: String,
    downloadsSubTab: Int,
    autoOfflineEnabled: Boolean,
    allKnownPlaylists: List<MupaUserPlaylist>,
    downloadArtistBuckets: List<com.xeno.mupa.data.offline.OfflineArtistBucket>,
    libPrefsCtx: android.content.Context,
    isInlineSearchOpen: Boolean,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)?,
    onDownloadMissingOfflineLyrics: (List<Track>) -> Unit,
    onCancelDownload: (String) -> Unit,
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
    onOpenOfflineArtist: (Pair<Artist, List<Track>>) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onContextTrack: (Track) -> Unit,
) {
    val mbText = String.format(java.util.Locale.US, "%.1f MB", uiState.offlineTotalBytes / (1024.0 * 1024.0))
    val totalDurMs = uiState.offlineTracks.sumOf { it.durationMs.coerceAtLeast(0L) }
    val totalDurMins = (totalDurMs / 60_000L).toInt()
    val downloadedLyricsCount = uiState.offlineTracks.count { it.id in uiState.offlineLyricsTrackIds }
    val lyricEligibleOfflineTracks = uiState.offlineTracks.filterNot {
        com.xeno.mupa.data.lyrics.LyricsRepository.isNoLyricsTrack(it.title, it.artistName)
    }
    val missingLyricsCount = lyricEligibleOfflineTracks.count { it.id !in uiState.offlineLyricsTrackIds }
    val filteredOffline = run {
        val q = effectiveOfflineQ
        val matched = uiState.offlineTracks.filter { tr ->
            val matchesQ = q.isEmpty() ||
                tr.title.lowercase().contains(q) ||
                tr.artistName.lowercase().contains(q)
            val matchesFav = !uiState.favoritesOnlyInList || tr.isFavorite
            matchesQ && matchesFav
        }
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
        // Hero Ringkasan Unduhan Offline
        item(key = "lib_downloads_summary") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.ArtworkLarge)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                                MaterialTheme.colorScheme.surfaceContainer,
                                MupaPalette.WarmAmber.copy(alpha = 0.12f),
                            ),
                        ),
                    )
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), MupaRadii.ArtworkLarge)
                    .padding(14.dp),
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
                        IconButton(
                            onClick = { onOpenClearDownloadsDialog() },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = mupaTr(
                                    id = "Hapus semua unduhan",
                                    en = "Delete all downloads",
                                    zh = "删除全部下载",
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (filteredOffline.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaPrimaryButton(
                            text = mupaTr(id = "Putar Semua", en = "Play All", zh = "播放全部"),
                            icon = Icons.Rounded.PlayArrow,
                            onClick = { onPlayTrack(filteredOffline, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                            icon = Icons.Rounded.Shuffle,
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
                    MupaSecondaryButton(
                        text = mupaTr(id = "Unduh Massal", en = "Batch Download", zh = "批量下载"),
                        icon = Icons.Rounded.DownloadForOffline,
                        onClick = { onOpenMultiDownloadSheet() },
                        modifier = Modifier.weight(1f),
                    )
                    MupaSecondaryButton(
                        text = mupaTr(id = "Playlist Offline", en = "Offline Playlist", zh = "离线歌单"),
                        icon = Icons.Rounded.Add,
                        onClick = {
                            onSetOfflineBuilderInitialName("")
                            onOpenOfflinePlaylistBuilder()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                // v5.0.0: Tombol 1-ketuk lengkapi lirik offline untuk lagu unduhan lama yang belum punya lirik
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
                            .clip(MupaRadii.Pill)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.32f),
                                MupaRadii.Pill,
                            )
                            .clickable { onDownloadMissingOfflineLyrics(lyricEligibleOfflineTracks) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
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
                Text(
                    text = mupaTr(
                        id = "Sedang Mengunduh (${uiState.activeDownloads.size})",
                        en = "Downloading (${uiState.activeDownloads.size})",
                        zh = "正在下载 (${uiState.activeDownloads.size})",
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items(
                items = uiState.activeDownloads,
                key = { "dl_act_${it.track.id}" },
            ) { item ->
                val pct = (item.progress * 100f).toInt().coerceIn(1, 99)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.ArtworkMedium)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), MupaRadii.ArtworkMedium)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = item.track.artworkUrl,
                        contentDescription = item.track.title,
                        size = 44.dp,
                        shape = MupaRadii.ArtworkSmall,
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
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { item.progress.coerceIn(0.03f, 0.99f) },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(MupaRadii.Pill),
                        )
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

        // Unduhan Gagal (Tombol Ulangi Semua 1-tap)
        if (uiState.failedDownloads.isNotEmpty()) {
            item(key = "lib_downloads_failed_banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.ArtworkMedium)
                        .background(MupaPalette.ErrorContainer.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = mupaTr(
                            id = "${uiState.failedDownloads.size} unduhan gagal karena jaringan",
                            en = "${uiState.failedDownloads.size} downloads failed due to network",
                            zh = "${uiState.failedDownloads.size} 项下载因网络问题失败",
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

        // Kotak Cari Instan di dalam Unduhan Offline (disembunyikan saat pencarian header inline aktif)
        if (uiState.offlineTracks.size >= 4 && !isInlineSearchOpen) {
            item(key = "lib_downloads_search") {
                OutlinedTextField(
                    value = offlineSearchQuery,
                    onValueChange = { onOfflineSearchQueryChange(it) },
                    placeholder = {
                        Text(
                            mupaTr(
                                id = "Cari di unduhan offline...",
                                en = "Search offline downloads...",
                                zh = "搜索离线下载...",
                            ),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = if (offlineSearchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onOfflineSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = mupaTr(
                                        id = "Bersihkan pencarian",
                                        en = "Clear search",
                                        zh = "清除搜索",
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = MupaRadii.Pill,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // v5.8.0 + v6.1.0 Fix: gabungkan playlist Lokal & Streaming agar playlist yang berisi lagu unduhan TETAP tampil di Mode Ponsel maupun Awan!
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
                MupaSegmentedTabs(
                    items = listOf(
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
                    ),
                    selectedIndex = downloadsSubTab.coerceIn(0, 2),
                    onSelect = { onDownloadsSubTabChange(it) },
                    minimal = true,
                )
            }
        }

        if (downloadsSubTab == 2) {
            item(key = "lib_downloads_create_playlist_btn") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MupaSecondaryButton(
                        text = mupaTr(
                            id = "Buat Playlist Offline Manual",
                            en = "Create Manual Offline Playlist",
                            zh = "手动创建离线歌单",
                        ),
                        icon = Icons.Rounded.Add,
                        onClick = {
                            onSetOfflineBuilderInitialName("")
                            onOpenOfflinePlaylistBuilder()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.ArtworkMedium)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                            .clickable {
                                com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.setEnabled(
                                    libPrefsCtx,
                                    !autoOfflineEnabled,
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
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
                        androidx.compose.material3.Switch(
                            checked = autoOfflineEnabled,
                            onCheckedChange = { enabled ->
                                com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.setEnabled(
                                    libPrefsCtx,
                                    enabled,
                                )
                            },
                        )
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
                        com.xeno.mupa.ui.components.MupaPoppingMascot(
                            pose = com.xeno.mupa.ui.components.MiyuPose.CHIBI_BOX,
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
                items(
                    items = downloadPlaylists,
                    key = { "dl_pl_${it.id}" },
                ) { pl ->
                    val offlineReadyTracks = pl.tracks.filter {
                        it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds
                    }
                    val readyCount = offlineReadyTracks.size
                    val totalCount = pl.tracks.size
                    val coverUrl = pl.customCoverPath
                        ?: pl.tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.ArtworkMedium)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { onOpenPlaylist(pl.id) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = coverUrl,
                            contentDescription = pl.name,
                            size = 50.dp,
                            shape = MupaRadii.ArtworkSmall,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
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
                                color = if (totalCount > 0 && readyCount == totalCount) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (offlineReadyTracks.isNotEmpty()) {
                            IconButton(
                                onClick = { onPlayTrack(offlineReadyTracks, 0) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = mupaTr(
                                        id = "Putar playlist",
                                        en = "Play playlist",
                                        zh = "播放歌单",
                                    ),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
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
                items(
                    items = downloadArtistBuckets,
                    key = { "dl_art_${it.artist.id}" },
                ) { bucket ->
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
                    onClick = { onPlayTrack(filteredOffline, idx) },
                    onMoreClick = { onContextTrack(tr) },
                    onSwipePlayNext = { onPlayNext(tr) },
                    onSwipeAddToQueue = { onAddToQueue(tr) },
                )
            }
        }
    }
}
