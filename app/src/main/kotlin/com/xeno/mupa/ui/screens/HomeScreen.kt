package com.xeno.mupa.ui.screens
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.component.MupaCoverCardSkeleton
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaSkeletonBox
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.stats.DayMemory
import com.xeno.mupa.ui.mix.BehindDailyMix
import com.xeno.mupa.ui.mix.DailyMixActions
import com.xeno.mupa.ui.mix.DailyMixPage
import com.xeno.mupa.ui.mix.rememberDailyMixPageState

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
        OfflinePlaylistSheet(
            uiState = uiState,
            stripArtistName = stripArtistName,
            onPlayTrack = onPlayTrack,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            pl = pl,
            onDismiss = { openOfflinePlaylist = null },
            onTrackMore = { contextTrack = it },
        )
    }

    // Sheet detail "Artis di Perangkatmu" — hanya menampilkan lagu milik artis tsb yang tersimpan di perangkat (bukan katalog resmi online)
    openOfflineArtist?.let { group ->
        OfflineArtistSheet(
            stripArtistName = stripArtistName,
            onPlayTrack = onPlayTrack,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            group = group,
            onDismiss = { openOfflineArtist = null },
        )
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

                    homeQuickBar(
                        uiState = uiState,
                        onPlayTrack = onPlayTrack,
                        onSelectMood = onSelectMood,
                        onImportLocalFiles = onImportLocalFiles,
                        onImportLocalFolder = onImportLocalFolder,
                        onOpenPlaylistBuilder = { showOfflinePlaylistBuilder = true },
                    )

                    // Mupa v6.1.0 + v8.3 Zero-Blink Liquid Glide: Grid Lompat Cepat 2-kolom tanpa AnimatedContent fade-out blink
                    if (quickAccessTracks.size >= 2) {
                        homeQuickAccess(
                            uiState = uiState,
                            stripArtistName = stripArtistName,
                            onPlayTrack = onPlayTrack,
                            onPlaySingleRadio = onPlaySingleRadio,
                            quickAccessTracks = quickAccessTracks,
                            onTrackMore = { contextTrack = it },
                        )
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
                        homeRecentlyPlayed(
                            uiState = uiState,
                            stripArtistName = stripArtistName,
                            onPlayTrack = onPlayTrack,
                            onPlaySingleRadio = onPlaySingleRadio,
                            onTrackMore = { contextTrack = it },
                        )
                    }

                    // Koleksi Utama: Daily Mix (Awan) / Playlist Offline Kamu (Lokal) — ritme proporsional sejajar!
                    if (uiState.activeSource == AudioSourceType.LOCAL && offlinePlaylists.isNotEmpty()) {
                        homeOfflinePlaylists(
                            uiState = uiState,
                            offlinePlaylists = offlinePlaylists,
                            onOpenPlaylist = { openOfflinePlaylist = it },
                        )
                    }

                    // Mupa v6.1.0: Daily Mix otomatis 100% on-device dengan kartu Kolase Mozaik 2×2 & aksen warna
                    if (uiState.activeSource == AudioSourceType.STREAMING && uiState.dailyMixes.isNotEmpty()) {
                        homeDailyMixes(
                            uiState = uiState,
                            onPlayTrack = onPlayTrack,
                            onOpenMixKita = onOpenMixKita,
                            mixPage = mixPage,
                        )
                    }

                    // Rak Putar Lagi / On Repeat (tersedia di Mode Streaming & Mode Lokal!)
                    if (uiState.onRepeatTracks.isNotEmpty()) {
                        homeOnRepeat(
                            uiState = uiState,
                            stripArtistName = stripArtistName,
                            onPlayTrack = onPlayTrack,
                            onPlaySingleRadio = onPlaySingleRadio,
                            onTrackMore = { contextTrack = it },
                        )
                    }

                    // Strip Cerdas "Semua Artis Offline" (sejajar dengan Artis & Rak di Mode Awan, dengan proporsi ringkas)
                    if (uiState.activeSource == AudioSourceType.LOCAL && uiState.offlineArtists.isNotEmpty()) {
                        homeOfflineArtists(
                            uiState = uiState,
                            onOpenOfflineArtist = { openOfflineArtist = it },
                        )
                    }

                    homeSpotifyShelves(
                        uiState = uiState,
                        stripArtistName = stripArtistName,
                        onPlayTrack = onPlayTrack,
                        onPlaySingleRadio = onPlaySingleRadio,
                        onTrackMore = { contextTrack = it },
                    )

                    homeShelves(
                        uiState = uiState,
                        stripArtistName = stripArtistName,
                        onPlayTrack = onPlayTrack,
                        onRefreshRecommendations = onRefreshRecommendations,
                        onOpenArtist = onOpenArtist,
                        visibleShelves = visibleShelves,
                        onTrackMore = { contextTrack = it },
                    )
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

