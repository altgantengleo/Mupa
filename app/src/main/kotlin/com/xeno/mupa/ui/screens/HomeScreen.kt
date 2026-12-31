package com.xeno.mupa.ui.screens

import android.graphics.Bitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaLiquidSlidingPillBar
import com.xeno.mupa.core.designsystem.component.mupaHorizontalShelfItemMotion
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaCoverCard
import com.xeno.mupa.core.designsystem.component.MupaCoverCardSkeleton
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaLogoGlyph
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSkeletonBox
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.UltraDynamicBackground
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPaletteCache
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.data.stats.DayMemory
import androidx.compose.runtime.withFrameNanos
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.streaming.StreamingMusicSource
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import com.xeno.mupa.ui.mix.DailyMixActions
import com.xeno.mupa.ui.mix.DailyMixCard
import com.xeno.mupa.ui.mix.BehindDailyMix
import com.xeno.mupa.ui.mix.DailyMixPage
import com.xeno.mupa.ui.mix.rememberDailyMixPageState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import javax.inject.Inject


/**
 * Layar Beranda Mupa (Fase 2S — C):
 * - Hero edge-to-edge di bagian atas (~54% tinggi layar, maks 440dp) menjangkau tepi atas di bawah status bar.
 * - Carousel manual (tanpa auto-advance) hingga 3 halaman: Mix Mupa, Sorotan Artis (bergilir harian), Lanjutkan.
 * - Warna Ultra Dynamic berpindah mulus mengikuti halaman aktif; parallax 0,5x di graphicsLayer.
 * - Maksimal 3 shelf di bawah Hero dengan lagu unik per layar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    stripArtistName: Boolean,
    contentPadding: PaddingValues,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onReshuffleMix: () -> Unit,
    onRetry: () -> Unit,
    onSelectMood: (HomeMood) -> Unit = {},
    onRefreshRecommendations: () -> Unit = {},
    onOpenArtist: (Artist) -> Unit = {},
    onImportLocalFiles: () -> Unit = {},
    onImportLocalFolder: () -> Unit = {},
    onToggleSource: ((AudioSourceType) -> Unit)? = null,
    onPlaySingleRadio: ((Track) -> Unit)? = null,
    onToggleFavoriteTrack: (Track) -> Unit = {},
    onToggleDownloadTrack: (Track) -> Unit = {},
    onAddTrackToPlaylist: (String, Track) -> Unit = { _, _ -> },
    onCreatePlaylistWithTrack: (String, Track) -> Unit = { _, _ -> },
    onCreateOfflinePlaylist: (String, List<Track>) -> Unit = { _, _ -> },
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    continueTrack: Track? = null,
    continueQueue: List<Track> = emptyList(),
    continueIndex: Int = 0,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    isDeviceOffline: Boolean = false,
    pagePalettes: Map<String, UltraDynamicPalette> = emptyMap(),
    scrollToTopSignal: Int = 0,
    onRefreshMix: (String) -> Unit = {},
    onSaveMix: (String, List<Track>) -> Unit = { _, _ -> },
    onDownloadTracks: (List<Track>) -> Unit = {},
    onMixOpened: (String) -> Unit = {},
    onMixClosed: () -> Unit = {},
    isPlayerOpen: () -> Boolean = { false },
    isPlayingNow: Boolean = false,
    isLoadingNow: Boolean = false,
    onPause: () -> Unit = {},
    onResume: () -> Unit = {},
    dayMemory: DayMemory? = null,
    onOpenDayMemory: (DayMemory) -> Unit = {},
    onHideDayMemory: () -> Unit = {},
    opensFirstMix: Boolean = false,
    onFirstMixOpened: () -> Unit = {},
    onOpenMixKita: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val mixPage = rememberDailyMixPageState()
    val isShowingNowPlaying = isPlayingNow && continueTrack != null
    val firstMix = uiState.dailyMixes.firstOrNull()
    LaunchedEffect(opensFirstMix, firstMix != null) {
        if (opensFirstMix && firstMix != null) {
            // Ukuran layar baru diketahui setelah frame pertama.
            withFrameNanos { }
            withFrameNanos { }
            mixPage.open(firstMix)
            onFirstMixOpened()
        }
    }
    val topInset = contentPadding.calculateTopPadding()
    val bottomInset = contentPadding.calculateBottomPadding()
    val listState = rememberLazyListState()
    var openOfflineArtist by remember { mutableStateOf<OfflineArtistGroup?>(null) }
    var openOfflinePlaylist by remember { mutableStateOf<com.xeno.mupa.data.playlists.MupaUserPlaylist?>(null) }
    var showOfflinePlaylistBuilder by remember { mutableStateOf(false) }
    var contextTrack by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }

    // v5.7.0: Pembuat Playlist Khusus Mode Offline langsung dari Beranda
    if (showOfflinePlaylistBuilder) {
        val offlineDownloaded = remember(uiState.allOfflinePlayableTracks, uiState.offlineTrackIds) {
            uiState.allOfflinePlayableTracks.filter { it.id in uiState.offlineTrackIds }
        }
        val offlineFolders = remember(uiState.allOfflinePlayableTracks, uiState.offlineTrackIds) {
            uiState.allOfflinePlayableTracks.filter { it.sourceType == AudioSourceType.LOCAL && it.id !in uiState.offlineTrackIds }
        }
        OfflinePlaylistBuilderSheet(
            downloadedTracks = offlineDownloaded,
            localFolderTracks = offlineFolders,
            stripArtistName = stripArtistName,
            onCreateAndSave = { name, selected, playNow ->
                onCreateOfflinePlaylist(name, selected)
                showOfflinePlaylistBuilder = false
                if (playNow && selected.isNotEmpty()) {
                    onPlayTrack(selected, 0)
                }
            },
            onDismiss = { showOfflinePlaylistBuilder = false },
        )
    }

    // v5.3.0: Menu aksi lagu saat menahan (long-press) sampul lagu di Beranda (Favorit, Putar Berikutnya, Antrean, Playlist, Unduh)
    contextTrack?.let { tr ->
        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
        val isFav = tr.isFavorite ||
            tr.id in uiState.favoriteTrackIds ||
            OfflineDownloadRepository.buildDuplicateKeys(tr).any { it in uiState.favoriteMatchKeys }
        com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet(
            visible = true,
            title = disp.title,
            subtitle = disp.subtitle,
            artworkUrl = tr.artworkUrl,
            isFavorite = isFav,
            onDismiss = { contextTrack = null },
            onToggleFavorite = { onToggleFavoriteTrack(tr) },
            onAddToPlaylist = { trackForPlaylistSheet = tr },
            isDownloaded = tr.id in uiState.offlineTrackIds,
            onToggleDownload = if (tr.sourceType == AudioSourceType.STREAMING) {
                { onToggleDownloadTrack(tr) }
            } else {
                null
            },
            onPlayNext = { onPlayNext(tr) },
            onAddToQueue = { onAddToQueue(tr) },
            onOpenArtist = {
                onOpenArtist(
                    Artist(
                        id = "home_art_${tr.artistName.lowercase().hashCode()}",
                        name = tr.artistName,
                        artworkUrl = tr.artworkUrl,
                        sourceType = tr.sourceType,
                    ),
                )
            },
        )
    }
    com.xeno.mupa.ui.components.MupaAddToPlaylistSheet(
        track = trackForPlaylistSheet,
        playlists = uiState.userPlaylists.filter {
            val targetSrc = trackForPlaylistSheet?.sourceType ?: uiState.activeSource
            it.sourceType == targetSrc
        },
        onDismiss = { trackForPlaylistSheet = null },
        onSelectPlaylist = onAddTrackToPlaylist,
        onCreatePlaylistWithTrack = onCreatePlaylistWithTrack,
    )

    // Sheet detail "Playlist Offline Kamu" — ketuk kartu di Beranda membuka daftar lagu (bukan langsung memutar)
    openOfflinePlaylist?.let { pl ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val offlineReadyTracks = remember(pl.tracks, uiState.offlineTrackIds) {
            pl.tracks.filter {
                it.sourceType == AudioSourceType.LOCAL || it.id in uiState.offlineTrackIds
            }
        }
        val displayTracks = offlineReadyTracks.ifEmpty { pl.tracks }
        ModalBottomSheet(
            onDismissRequest = { openOfflinePlaylist = null },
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
                                openOfflinePlaylist = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                            icon = Icons.Rounded.Shuffle,
                            onClick = {
                                onPlayTrack(displayTracks.shuffled(), 0)
                                openOfflinePlaylist = null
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
                                    openOfflinePlaylist = null
                                },
                                onMoreClick = { contextTrack = tr },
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

    // Sheet detail "Artis di Perangkatmu" — hanya menampilkan lagu milik artis tsb yang tersimpan di perangkat (bukan katalog resmi online)
    openOfflineArtist?.let { group ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { openOfflineArtist = null },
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
                            openOfflineArtist = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                    MupaSecondaryButton(
                        text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                        icon = Icons.Rounded.Shuffle,
                        onClick = {
                            onPlayTrack(group.tracks.shuffled(), 0)
                            openOfflineArtist = null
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
                                openOfflineArtist = null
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
    var handledTopSignal by remember { mutableIntStateOf(scrollToTopSignal) }
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal != handledTopSignal) {
            handledTopSignal = scrollToTopSignal
            // Ketuk Beranda saat mix terbuka: tutup mix dulu, posisi Beranda dibiarkan.
            if (mixPage.isOpen) {
                val open = uiState.dailyMixes.firstOrNull { it.id == mixPage.shownId }
                mixPage.close(open, open?.tracks.orEmpty())
                return@LaunchedEffect
            }
        }
        if (scrollToTopSignal > 0 && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.mupaSmoothScrollToTop()
        }
    }
    val bgColor = MaterialTheme.colorScheme.background

    val topBlurAlphaState = com.xeno.mupa.core.designsystem.theme.LocalMupaHomeTopBlurAlpha.current
    val statusScrimAlpha by remember(listState) {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / 240f).coerceIn(0f, 1f)
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(statusScrimAlpha, topBlurAlphaState) {
        topBlurAlphaState?.floatValue = statusScrimAlpha
    }

    val appLanguage = LocalMupaLanguage.current
    val localizedGreeting = localizeHomeGreeting(uiState.greeting)
    val heroPages = remember(uiState.mixHero, uiState.shelves, uiState.recentlyPlayedTracks, continueTrack, continueQueue, continueIndex, stripArtistName, appLanguage, isShowingNowPlaying) {
        // Hero Beranda menampilkan HANYA lagu terakhir yang diputar (bukan Mix Mupa) sesuai arahan user.
        // Bila belum ada lagu yang diputar pada sesi ini, fallback ke lagu pertama yang tersedia agar Hero tetap rapi.
        val fallbackPool = uiState.mixHero?.tracks?.takeIf { it.isNotEmpty() }
            ?: uiState.shelves.firstOrNull { it.tracks.isNotEmpty() }?.tracks
            ?: uiState.recentlyPlayedTracks.takeIf { it.isNotEmpty() }
            ?: emptyList()
        val targetTrack = continueTrack ?: fallbackPool.firstOrNull()

        if (targetTrack == null) {
            emptyList()
        } else {
            val display = TrackDisplayRules.formatTrack(targetTrack, stripArtistName)
            val queueToPlay = if (continueTrack != null) {
                continueQueue.ifEmpty { listOf(continueTrack) }
            } else {
                fallbackPool.ifEmpty { listOf(targetTrack) }
            }
            val safeIdx = if (continueTrack != null) {
                continueIndex.coerceIn(0, (queueToPlay.size - 1).coerceAtLeast(0))
            } else {
                0
            }
            listOf(
                HomeHeroPage(
                    id = "hero_last_played_${targetTrack.id}",
                    trackId = targetTrack.id,
                    kind = HomeHeroKind.CONTINUE_LISTENING,
                    kicker = if (isShowingNowPlaying) {
                        mupaText(id = "SEDANG DIPUTAR", en = "NOW PLAYING", zh = "正在播放")
                    } else if (continueTrack != null) {
                        mupaText(id = "TERAKHIR DIPUTAR", en = "LAST PLAYED", zh = "最近播放")
                    } else {
                        mupaText(id = "SIAP DIPUTAR", en = "READY TO PLAY", zh = "随时可播")
                    },
                    title = display.title,
                    subtitle = if (isShowingNowPlaying) {
                        display.subtitle
                    } else if (continueTrack != null) {
                        mupaText(
                            id = "Lanjutkan mendengarkan · ${display.subtitle}",
                            en = "Continue listening · ${display.subtitle}",
                            zh = "继续收听 · ${display.subtitle}",
                        )
                    } else {
                        mupaText(
                            id = "${display.subtitle} · Putar sekarang",
                            en = "${display.subtitle} · Play now",
                            zh = "${display.subtitle} · 立即播放",
                        )
                    },
                    artworkUrl = targetTrack.artworkUrl,
                    tracks = queueToPlay,
                    initialTrackIndex = safeIdx,
                    canReshuffle = false,
                ),
            )
        }
    }

    // Lagu tetangga di antrean, sudah ditulis seperti saat nanti diputar.
    val heroPageAt = remember(continueQueue, stripArtistName, appLanguage) {
        { index: Int ->
            continueQueue.getOrNull(index)?.let { track ->
                val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                HomeHeroPage(
                    id = "hero_last_played_${track.id}",
                    trackId = track.id,
                    kind = HomeHeroKind.CONTINUE_LISTENING,
                    kicker = mupaText(id = "SEDANG DIPUTAR", en = "NOW PLAYING", zh = "正在播放"),
                    title = display.title,
                    subtitle = display.subtitle,
                    artworkUrl = track.artworkUrl,
                    tracks = continueQueue,
                    initialTrackIndex = index,
                )
            }
        }
    }

    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val heroHeight = (screenHeightDp * 0.47f).coerceIn(320.dp, 400.dp)

    val isCloudOffline = (uiState.isOffline || isDeviceOffline) && uiState.activeSource == AudioSourceType.STREAMING
    val hasContent = heroPages.isNotEmpty() || uiState.shelves.isNotEmpty()
    val appearance = LocalMupaAppearance.current
    val homeBaseBg = if (appearance.isOledMode) Color.Black else bgColor
    val homePrefsCtx = LocalContext.current
    LaunchedEffect(homePrefsCtx) {
        com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.ensureLoaded(homePrefsCtx)
    }
    val autoOfflineEnabled by com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.enabledFlow.collectAsStateWithLifecycle()
    val autoFavOfflineLabel = mupaTr(id = "Favorit Offline", en = "Offline Favorites", zh = "离线收藏")
    val autoRecentOfflineLabel = mupaTr(id = "Unduhan Terbaru", en = "Recent Downloads", zh = "最近下载")
    val offlinePlaylists = remember(
        uiState.userPlaylists,
        uiState.offlineTrackIds,
        uiState.allOfflinePlayableTracks,
        uiState.favoriteTrackIds,
        uiState.favoriteMatchKeys,
        autoOfflineEnabled,
        autoFavOfflineLabel,
        autoRecentOfflineLabel,
    ) {
        val manual = uiState.userPlaylists.filter { pl ->
            pl.sourceType == AudioSourceType.LOCAL || pl.tracks.any { it.id in uiState.offlineTrackIds }
        }
        val auto = if (autoOfflineEnabled) {
            val downloadedOnly = uiState.allOfflinePlayableTracks.filter { it.id in uiState.offlineTrackIds }
            val favMatchSet = buildSet {
                addAll(uiState.favoriteMatchKeys)
                downloadedOnly.filter { it.isFavorite || it.id in uiState.favoriteTrackIds }.forEach {
                    add(com.xeno.mupa.core.model.SmartQueueFilter.canonicalTrackKey(it))
                }
            }
            com.xeno.mupa.data.playlists.buildAutoOfflinePlaylists(
                offlineTracks = downloadedOnly,
                favoriteTrackIds = uiState.favoriteTrackIds,
                favoriteCanonicalKeys = favMatchSet,
                favoritesLabel = autoFavOfflineLabel,
                recentLabel = autoRecentOfflineLabel,
            )
        } else {
            emptyList()
        }
        (auto + manual).distinctBy { it.id }
    }
    val quickAccessTracks = remember(
        uiState.recentlyPlayedTracks,
        uiState.onRepeatTracks,
        uiState.mixHero,
        uiState.shelves,
        uiState.allOfflinePlayableTracks,
        heroPages,
    ) {
        val heroTracks = heroPages.mapNotNull { it.tracks.getOrNull(it.initialTrackIndex) }
        quickAccessTracks(uiState, heroTracks)
    }
    val visibleShelves = remember(uiState.shelves, uiState.onRepeatTracks) {
        uiState.shelves
            .filterNot { it.id == "shelf_repeat" && uiState.onRepeatTracks.isNotEmpty() }
            .take(6)
    }

    // v7.3.8 Overdraw Diet: warna dasar layar sudah digambar 1x oleh inner Box MupaApp (isOledMode ? Black : bgColor).
    val pullState = rememberPullToRefreshState()
    Box(
        modifier = modifier
            .fillMaxSize()
            .pullToRefresh(
                isRefreshing = uiState.isRefreshing,
                state = pullState,
                enabled = uiState.activeSource == AudioSourceType.STREAMING && hasContent,
                onRefresh = { if (!uiState.isRefreshing) onRefreshRecommendations() },
            ),
    ) {
        BehindDailyMix(mixPage) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 0.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(MupaSpacing.SectionGap),
        ) {
            when {
                isCloudOffline && !hasContent -> {
                    if (heroPages.isNotEmpty()) {
                        item(key = "home_hero_carousel", contentType = "home_hero") {
                            HomeEdgeToEdgeHeroCarousel(
                                page = heroPages.first(),
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                heroHeight = heroHeight,
                                topInset = topInset,
                                scrollOffsetProvider = {
                                    if (listState.firstVisibleItemIndex == 0) {
                                        listState.firstVisibleItemScrollOffset.toFloat()
                                    } else {
                                        0f
                                    }
                                },
                                pagePalettes = pagePalettes,
                                queueIndex = continueIndex,
                                pageAtQueueIndex = heroPageAt,
                                canSwipeTracks = continueTrack != null && continueQueue.size > 1,
                                onSkipNext = onSkipNext,
                                onSkipPrevious = onSkipPrevious,
                                onSwitchSource = onToggleSource,
                                onPlayPage = { page ->
                                    if (continueTrack != null) onResume() else onPlayTrack(page.tracks, page.initialTrackIndex)
                                },
                                onReshuffleMix = onReshuffleMix,
                                isPlayingNow = isShowingNowPlaying,
                                isLoadingNow = isLoadingNow,
                                onPause = onPause,
                            )
                        }
                    } else {
                        item(key = "home_offline_topbar") {
                            HomeFallbackTopBar(
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                topInset = topInset,
                                onSwitchSource = onToggleSource,
                            )
                        }
                    }
                    item(key = "home_no_internet_notice") {
                        HomeNoInternetNotice(
                            onSwitchToLocal = { onToggleSource?.invoke(AudioSourceType.LOCAL) },
                            onRetry = onRetry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 12.dp),
                        )
                    }
                }

                uiState.isLoading && !hasContent -> {
                    item(key = "home_loading_hero") {
                        Column {
                            HomeFallbackTopBar(
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                topInset = topInset,
                                onSwitchSource = onToggleSource,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            MupaSkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = MupaSpacing.ScreenHorizontal)
                                    .height(260.dp),
                                shape = MupaRadii.Card,
                            )
                        }
                    }
                    item(key = "home_loading_shelf") {
                        Column(
                            modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            MupaSkeletonBox(modifier = Modifier.width(120.dp).height(20.dp), shape = CircleShape)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                repeat(3) { MupaCoverCardSkeleton() }
                            }
                        }
                    }
                }

                uiState.errorMessage != null && !hasContent -> {
                    item(key = "home_error_top") {
                        HomeFallbackTopBar(
                            greeting = localizedGreeting,
                            activeSource = uiState.activeSource,
                            topInset = topInset,
                            onSwitchSource = onToggleSource,
                        )
                    }
                    item(key = "home_error") {
                        MupaErrorState(
                            message = localizeHomeError(uiState.errorMessage).orEmpty(),
                            onRetry = onRetry,
                            modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
                        )
                    }
                }

                !hasContent -> {
                    item(key = "home_empty_top") {
                        HomeFallbackTopBar(
                            greeting = localizedGreeting,
                            activeSource = uiState.activeSource,
                            topInset = topInset,
                            onSwitchSource = onToggleSource,
                        )
                    }
                    item(key = "home_empty") {
                        Box(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                            if (uiState.activeSource == AudioSourceType.LOCAL) {
                                MupaEmptyState(
                                    icon = Icons.Rounded.LibraryMusic,
                                    title = mupaTr(
                                        id = "Pustaka lokal masih kosong",
                                        en = "Local library is empty",
                                        zh = "本地曲库为空",
                                    ),
                                    subtitle = mupaTr(
                                        id = "Import file audio atau folder musik dari perangkatmu untuk mulai meracik Mix Mupa offline.",
                                        en = "Import audio files or a music folder from your device to build your offline Mupa Mix.",
                                        zh = "从设备导入音频文件或音乐文件夹，开启 Mupa 离线混音。",
                                    ),
                                    actionLabel = mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲"),
                                    onAction = onImportLocalFiles,
                                    secondaryActionLabel = mupaTr(id = "Import Folder", en = "Import Folder", zh = "导入文件夹"),
                                    onSecondaryAction = onImportLocalFolder,
                                )
                            } else {
                                MupaEmptyState(
                                    icon = Icons.Rounded.Cloud,
                                    title = mupaTr(
                                        id = "Belum ada rekomendasi",
                                        en = "No recommendations yet",
                                        zh = "暂无推荐",
                                    ),
                                    subtitle = mupaTr(
                                        id = "Periksa koneksi internetmu atau muat ulang Beranda.",
                                        en = "Check your internet connection or reload Home.",
                                        zh = "请检查网络连接或刷新首页。",
                                    ),
                                    actionLabel = mupaTr(id = "Coba lagi", en = "Try again", zh = "重试"),
                                    onAction = onRetry,
                                )
                            }
                        }
                    }
                }

                else -> {
                    if (heroPages.isNotEmpty()) {
                        item(key = "home_hero_carousel", contentType = "home_hero") {
                            HomeEdgeToEdgeHeroCarousel(
                                page = heroPages.first(),
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                heroHeight = heroHeight,
                                topInset = topInset,
                                scrollOffsetProvider = {
                                    if (listState.firstVisibleItemIndex == 0) {
                                        listState.firstVisibleItemScrollOffset.toFloat()
                                    } else {
                                        0f
                                    }
                                },
                                pagePalettes = pagePalettes,
                                queueIndex = continueIndex,
                                pageAtQueueIndex = heroPageAt,
                                canSwipeTracks = continueTrack != null && continueQueue.size > 1,
                                onSkipNext = onSkipNext,
                                onSkipPrevious = onSkipPrevious,
                                onSwitchSource = onToggleSource,
                                onPlayPage = { page ->
                                    if (continueTrack != null) onResume() else onPlayTrack(page.tracks, page.initialTrackIndex)
                                },
                                onReshuffleMix = onReshuffleMix,
                                isPlayingNow = isShowingNowPlaying,
                                isLoadingNow = isLoadingNow,
                                onPause = onPause,
                            )
                        }
                    } else {
                        item(key = "home_header_fallback") {
                            HomeFallbackTopBar(
                                greeting = localizedGreeting,
                                activeSource = uiState.activeSource,
                                topInset = topInset,
                                onSwitchSource = onToggleSource,
                            )
                        }
                    }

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
                                        onClick = { showOfflinePlaylistBuilder = true },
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

                    // Mupa v6.1.0 + v8.3 Zero-Blink Liquid Glide: Grid Lompat Cepat 2-kolom tanpa AnimatedContent fade-out blink
                    if (quickAccessTracks.size >= 2) {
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
                                onLongClick = { contextTrack = it },
                                modifier = Modifier
                                    .padding(horizontal = MupaSpacing.ScreenHorizontal)
                                    .graphicsLayer { translationX = moodGlidePx.value },
                            )
                        }
                    }

                    if (dayMemory != null) {
                        item(key = "home_day_memory", contentType = "day_memory") {
                            HomeDayMemoryCard(
                                memory = dayMemory,
                                stripArtistName = stripArtistName,
                                onOpen = { onOpenDayMemory(dayMemory) },
                                onHide = onHideDayMemory,
                                modifier = Modifier
                                    .animateItem()
                                    .padding(horizontal = MupaSpacing.ScreenHorizontal),
                            )
                        }
                    }

                    // Rak Baru Diputar (tersedia di Mode Streaming & Mode Lokal!)
                    if (uiState.recentlyPlayedTracks.isNotEmpty()) {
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
                                            onLongClick = { contextTrack = track },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Koleksi Utama: Daily Mix (Awan) / Playlist Offline Kamu (Lokal) — ritme proporsional sejajar!
                    if (uiState.activeSource == AudioSourceType.LOCAL && offlinePlaylists.isNotEmpty()) {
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
                                                .clickable { openOfflinePlaylist = pl },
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

                    // Mupa v6.1.0: Daily Mix otomatis 100% on-device dengan kartu Kolase Mozaik 2×2 & aksen warna
                    if (uiState.activeSource == AudioSourceType.STREAMING && uiState.dailyMixes.isNotEmpty()) {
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

                    // Rak Putar Lagi / On Repeat (tersedia di Mode Streaming & Mode Lokal!)
                    if (uiState.onRepeatTracks.isNotEmpty()) {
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
                                            onLongClick = { contextTrack = track },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Strip Cerdas "Semua Artis Offline" (sejajar dengan Artis & Rak di Mode Awan, dengan proporsi ringkas)
                    if (uiState.activeSource == AudioSourceType.LOCAL && uiState.offlineArtists.isNotEmpty()) {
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
                                                .clickable { openOfflineArtist = group }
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
                                            onLongClick = { contextTrack = track },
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
                                            onLongClick = { contextTrack = track },
                                        )
                                    }
                                }
                            }
                        }
                    }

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
                                            onLongClick = { contextTrack = track },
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
            }
        }

        }

        PullToRefreshDefaults.Indicator(
            state = pullState,
            isRefreshing = uiState.isRefreshing,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topInset),
        )

        DailyMixPage(
            page = mixPage,
            mixes = uiState.dailyMixes,
            refreshingId = uiState.refreshingMixId,
            offlineTrackIds = uiState.offlineTrackIds,
            downloads = uiState.downloads,
            isOffline = uiState.isOffline || isDeviceOffline,
            playingTrackId = continueTrack?.id,
            stripArtistName = stripArtistName,
            contentPadding = contentPadding,
            isPlayerOpen = isPlayerOpen,
            actions = DailyMixActions(
                onPlay = onPlayTrack,
                onRefresh = onRefreshMix,
                onSave = onSaveMix,
                onDownload = onDownloadTracks,
                onMore = { contextTrack = it },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onOpened = onMixOpened,
                onClosed = onMixClosed,
            ),
        )
    }
}

