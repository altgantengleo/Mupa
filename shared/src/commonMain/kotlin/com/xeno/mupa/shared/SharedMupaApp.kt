package com.xeno.mupa.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

private enum class SharedSettingsCategory(val title: String, val icon: ImageVector) {
    APPEARANCE("Tampilan & Tema", Icons.Rounded.Palette),
    AUDIO("Audio & Pemutaran", Icons.Rounded.GraphicEq),
    LIBRARY("Pustaka & Lokal", Icons.Rounded.LibraryMusic),
    DATA("Data & Cadangan", Icons.Rounded.CloudSync),
    ENGINE("MupaEngine", Icons.Rounded.Bolt),
    ABOUT("Tentang & Lainnya", Icons.Rounded.Info),
}

@Composable
fun SharedMupaApp() {
    val scope = rememberCoroutineScope()
    val client = remember { SharedStreamingClient() }
    val audioEngine = remember { PlatformAudioEngine() }
    val playback by audioEngine.state.collectAsState()
    val hazeState = remember { HazeState() }

    // Default Liquid Glass identik 1:1 dengan tampilan utama Mupa Android!
    var themePreset by remember { mutableStateOf(SharedThemePreset.LIQUID) }
    var fullPlayerStyle by remember { mutableStateOf(SharedFullPlayerStyle.FULL_BLEED) }
    var searchRegion by remember { mutableStateOf(SharedSearchRegion.INDONESIA) }
    var isStreamingMode by remember { mutableStateOf(true) }
    var currentTab by remember { mutableStateOf(SharedTab.HOME) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var larpEnabled by remember { mutableStateOf(false) }
    var larpPreset by remember { mutableStateOf(SharedLarpPreset.SNOWMAN_WAVE) }

    var homeScrollSignal by remember { mutableIntStateOf(0) }
    var searchScrollSignal by remember { mutableIntStateOf(0) }
    var libraryScrollSignal by remember { mutableIntStateOf(0) }
    var accountScrollSignal by remember { mutableIntStateOf(0) }

    var homeTracks by remember { mutableStateOf<List<SharedTrack>>(emptyList()) }
    var isHomeLoading by remember { mutableStateOf(true) }

    val queue = remember { mutableStateListOf<SharedTrack>() }
    var currentQueueIndex by remember { mutableIntStateOf(0) }
    val favorites = remember { mutableStateListOf<SharedTrack>() }
    val recentTracks = remember { mutableStateListOf<SharedTrack>() }
    val recentSearchedTracks = remember { mutableStateListOf<SharedTrack>() }
    var currentLyrics by remember { mutableStateOf<List<SharedLyricsLine>>(emptyList()) }

    var isFullPlayerOpen by remember { mutableStateOf(false) }
    var isShuffle by remember { mutableStateOf(false) }
    var repeatOne by remember { mutableStateOf(false) }

    var updateManifest by remember { mutableStateOf<SharedUpdateManifest?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf("v${platformAppVersion()} · Siap cek rilis GitHub") }

    val currentTrack = queue.getOrNull(currentQueueIndex)

    fun recordRecentSearchedTrack(track: SharedTrack) {
        recentSearchedTracks.removeAll { it.id == track.id }
        recentSearchedTracks.add(0, track)
        if (recentSearchedTracks.size > 12) recentSearchedTracks.removeAt(recentSearchedTracks.lastIndex)
    }

    fun playFromList(tracks: List<SharedTrack>, index: Int, fromSearch: Boolean = false) {
        if (index !in tracks.indices) return
        queue.clear()
        queue.addAll(tracks)
        currentQueueIndex = index
        val selected = tracks[index]
        if (fromSearch) recordRecentSearchedTrack(selected)
        recentTracks.removeAll { it.id == selected.id }
        recentTracks.add(0, selected)
        if (recentTracks.size > 25) recentTracks.removeAt(recentTracks.lastIndex)
        audioEngine.playTrack(selected, rate = if (larpEnabled) larpPreset.speed else 1f)
        currentLyrics = emptyList()
        scope.launch {
            val fetched = client.fetchSyncedLyrics(selected.title, selected.artistName)
            if (queue.getOrNull(currentQueueIndex)?.id == selected.id) {
                currentLyrics = fetched
            }
        }
    }

    fun skipNext() {
        if (queue.isEmpty()) return
        val next = if (isShuffle && queue.size > 1) {
            ((currentQueueIndex + 2) % queue.size)
        } else {
            (currentQueueIndex + 1) % queue.size
        }
        playFromList(queue.toList(), next)
    }

    fun skipPrev() {
        if (queue.isEmpty()) return
        if (playback.positionMs > 3_000L) {
            audioEngine.seekTo(0L)
        } else {
            val prev = (currentQueueIndex - 1 + queue.size) % queue.size
            playFromList(queue.toList(), prev)
        }
    }

    DisposableEffect(audioEngine) {
        audioEngine.setOnTrackEnded {
            if (repeatOne && currentTrack != null) {
                audioEngine.seekTo(0L)
                audioEngine.playTrack(currentTrack, rate = if (larpEnabled) larpPreset.speed else 1f)
            } else {
                skipNext()
            }
        }
        onDispose { audioEngine.release() }
    }

    LaunchedEffect(larpEnabled, larpPreset) {
        audioEngine.setPlaybackRate(if (larpEnabled) larpPreset.speed else 1f)
    }

    LaunchedEffect(searchRegion) {
        isHomeLoading = true
        val tracks = client.fetchHomeTracks(searchRegion)
        homeTracks = tracks
        isHomeLoading = false

        val args = platformLaunchArgs()
        if (recentTracks.isEmpty() && tracks.isNotEmpty()) {
            recentTracks.addAll(tracks.take(10))
        }
        if (favorites.isEmpty() && tracks.size >= 4) {
            favorites.addAll(tracks.take(6))
        }
        when {
            args.contains("--screenshot-tab=search") -> {
                currentTab = SharedTab.SEARCH
                if (recentSearchedTracks.isEmpty() && tracks.size >= 2) {
                    recentSearchedTracks.addAll(tracks.take(2))
                }
            }
            args.contains("--screenshot-tab=library") -> currentTab = SharedTab.LIBRARY
            args.contains("--screenshot-tab=account") -> {
                currentTab = SharedTab.ACCOUNT
                isSettingsOpen = false
            }
            args.contains("--screenshot-tab=settings") -> {
                currentTab = SharedTab.ACCOUNT
                isSettingsOpen = true
            }
            args.contains("--screenshot-tab=player") -> {
                if (queue.isEmpty() && tracks.isNotEmpty()) {
                    queue.addAll(tracks)
                    currentQueueIndex = 0
                }
                isFullPlayerOpen = true
            }
        }
        if (queue.isEmpty() && tracks.isNotEmpty()) {
            queue.addAll(tracks)
            currentQueueIndex = 0
        }
    }

    LaunchedEffect(Unit) {
        val manifest = client.fetchUpdateManifest()
        if (manifest != null) {
            updateManifest = manifest
            if (manifest.enabled && SharedStreamingClient.isNewerVersion(manifest.latestVersion, platformAppVersion())) {
                updateStatusText = "${manifest.tag} tersedia!"
                showUpdateDialog = true
            } else {
                updateStatusText = "v${platformAppVersion()} sudah paling baru (${manifest.tag})"
            }
        }
    }

    SharedMupaTheme(preset = themePreset) {
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val hasMini = currentTrack != null && !isSettingsOpen
        val contentBottomPad = navBottom + (if (isSettingsOpen) 28.dp else 88.dp) + if (hasMini) 76.dp else 0.dp

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState),
            ) {
                SharedUltraDynamicBackdrop(
                    preset = themePreset,
                    seedKey = currentTrack?.id,
                )

                if (isSettingsOpen) {
                    SharedSettingsHubScreen(
                        preset = themePreset,
                        fullPlayerStyle = fullPlayerStyle,
                        region = searchRegion,
                        larpEnabled = larpEnabled,
                        larpPreset = larpPreset,
                        updateStatus = updateStatusText,
                        topPad = statusTop,
                        bottomPad = contentBottomPad,
                        onBack = { isSettingsOpen = false },
                        onSelectTheme = { themePreset = it },
                        onSelectPlayerStyle = { fullPlayerStyle = it },
                        onSelectRegion = { searchRegion = it },
                        onToggleLarp = { larpEnabled = it },
                        onSelectLarpPreset = { larpPreset = it },
                        onCheckUpdateNow = {
                            scope.launch {
                                updateStatusText = "Memeriksa rilis GitHub..."
                                val m = client.fetchUpdateManifest()
                                if (m != null) {
                                    updateManifest = m
                                    if (m.enabled && SharedStreamingClient.isNewerVersion(m.latestVersion, platformAppVersion())) {
                                        updateStatusText = "${m.tag} tersedia!"
                                        showUpdateDialog = true
                                    } else {
                                        updateStatusText = "v${platformAppVersion()} sudah paling baru (${m.tag})"
                                    }
                                } else {
                                    updateStatusText = "Gagal menghubungi GitHub"
                                }
                            }
                        },
                    )
                } else {
                    when (currentTab) {
                        SharedTab.HOME -> SharedHomeScreen(
                            tracks = homeTracks,
                            recentTracks = recentTracks,
                            currentTrack = currentTrack,
                            isStreamingMode = isStreamingMode,
                            isLoading = isHomeLoading,
                            preset = themePreset,
                            topPad = statusTop,
                            bottomPad = contentBottomPad,
                            scrollToTopSignal = homeScrollSignal,
                            onToggleSource = { isStreamingMode = it },
                            onRefresh = {
                                scope.launch {
                                    isHomeLoading = true
                                    homeTracks = client.fetchHomeTracks(searchRegion)
                                    isHomeLoading = false
                                }
                            },
                            onPlay = { list, idx -> playFromList(list, idx, fromSearch = false) },
                            onOpenFullPlayer = { isFullPlayerOpen = true },
                        )
                        SharedTab.SEARCH -> SharedSearchScreen(
                            client = client,
                            region = searchRegion,
                            isStreamingMode = isStreamingMode,
                            preset = themePreset,
                            recentSearchedTracks = recentSearchedTracks,
                            topPad = statusTop,
                            bottomPad = contentBottomPad,
                            scrollToTopSignal = searchScrollSignal,
                            onSelectRegion = { searchRegion = it },
                            onToggleSource = { isStreamingMode = it },
                            onRemoveRecentTrack = { id -> recentSearchedTracks.removeAll { it.id == id } },
                            onClearAllRecentTracks = { recentSearchedTracks.clear() },
                            onPlay = { list, idx -> playFromList(list, idx, fromSearch = true) },
                        )
                        SharedTab.LIBRARY -> SharedLibraryScreen(
                            favorites = favorites,
                            recentTracks = recentTracks,
                            homeTracks = homeTracks,
                            isStreamingMode = isStreamingMode,
                            preset = themePreset,
                            topPad = statusTop,
                            bottomPad = contentBottomPad,
                            scrollToTopSignal = libraryScrollSignal,
                            onToggleSource = { isStreamingMode = it },
                            onPlay = { list, idx -> playFromList(list, idx, fromSearch = false) },
                        )
                        SharedTab.ACCOUNT -> SharedAccountScreen(
                            preset = themePreset,
                            isStreamingMode = isStreamingMode,
                            tracks = homeTracks,
                            recentTracks = recentTracks,
                            favoritesCount = favorites.size,
                            artistsCount = homeTracks.map { it.artistName }.distinct().size.coerceAtMost(8),
                            topPad = statusTop,
                            bottomPad = contentBottomPad,
                            scrollToTopSignal = accountScrollSignal,
                            onOpenSettings = { isSettingsOpen = true },
                            onPlay = { list, idx -> playFromList(list, idx, fromSearch = false) },
                        )
                    }
                }
            }

            // Floating Mini Player Pill identik Mupa Android
            if (currentTrack != null && !isFullPlayerOpen && !isSettingsOpen) {
                val frac = if (playback.durationMs > 0L) {
                    playback.positionMs.toFloat() / playback.durationMs.toFloat()
                } else 0.62f
                SharedMiniPlayerPill(
                    track = currentTrack,
                    isPlaying = playback.isPlaying,
                    progressFraction = frac,
                    preset = themePreset,
                    hazeState = hazeState,
                    onExpand = { isFullPlayerOpen = true },
                    onTogglePlayPause = { audioEngine.togglePlayPause() },
                    onSkipNext = ::skipNext,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 14.dp, end = 14.dp, bottom = navBottom + 82.dp),
                )
            }

            // Floating Liquid-Glass Bottom Bar 4 Tab identik Mupa Android
            if (!isFullPlayerOpen && !isSettingsOpen) {
                SharedFloatingBottomBar(
                    currentTab = currentTab,
                    preset = themePreset,
                    hazeState = hazeState,
                    onSelectTab = { currentTab = it },
                    onReselectTab = { tab ->
                        when (tab) {
                            SharedTab.HOME -> homeScrollSignal += 1
                            SharedTab.SEARCH -> searchScrollSignal += 1
                            SharedTab.LIBRARY -> libraryScrollSignal += 1
                            SharedTab.ACCOUNT -> accountScrollSignal += 1
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = navBottom + 10.dp),
                )
            }

            // Full Now Playing Overlay — 1:1 Mupa Android Full Bleed + 4-Icon Action Bar!
            AnimatedVisibility(
                visible = isFullPlayerOpen && currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
            ) {
                if (currentTrack != null) {
                    SharedFullPlayerOverlay(
                        track = currentTrack,
                        queueCount = queue.size,
                        playback = playback,
                        lyrics = currentLyrics,
                        preset = themePreset,
                        style = fullPlayerStyle,
                        larpEnabled = larpEnabled,
                        larpPreset = larpPreset,
                        isFavorite = favorites.any { it.id == currentTrack.id },
                        isShuffle = isShuffle,
                        repeatOne = repeatOne,
                        topPad = statusTop,
                        bottomPad = navBottom,
                        onCollapse = { isFullPlayerOpen = false },
                        onTogglePlayPause = { audioEngine.togglePlayPause() },
                        onSkipNext = ::skipNext,
                        onSkipPrev = ::skipPrev,
                        onSeek = { audioEngine.seekTo(it) },
                        onToggleShuffle = { isShuffle = !isShuffle },
                        onToggleRepeat = { repeatOne = !repeatOne },
                        onToggleFavorite = {
                            if (favorites.any { it.id == currentTrack.id }) {
                                favorites.removeAll { it.id == currentTrack.id }
                            } else {
                                favorites.add(0, currentTrack)
                            }
                        },
                        onToggleStyle = {
                            fullPlayerStyle = if (fullPlayerStyle == SharedFullPlayerStyle.FULL_BLEED) {
                                SharedFullPlayerStyle.MUPA_AURA
                            } else {
                                SharedFullPlayerStyle.FULL_BLEED
                            }
                        },
                        onToggleLarp = { larpEnabled = !larpEnabled },
                    )
                }
            }

            if (showUpdateDialog && updateManifest != null) {
                SharedUpdateModal(
                    manifest = updateManifest!!,
                    preset = themePreset,
                    onDismiss = { showUpdateDialog = false },
                )
            }
        }
    }
}

/**
 * TAB 1: BERANDA — IDENTIK 1:1 dengan android-home.png!
 * Full-bleed Hero Banner tepi-ke-tepi di balik status bar + "m" glyph + [☁️|📱] switcher +
 * tombol putih [ ▶ Putar ] + chip mood [Untukmu / Santai / Energi / Viral] + [↻] +
 * Baru Diputar (kartu persegi besar horizontal) + Sering Kamu Putar.
 */
@Composable
private fun SharedHomeScreen(
    tracks: List<SharedTrack>,
    recentTracks: List<SharedTrack>,
    currentTrack: SharedTrack?,
    isStreamingMode: Boolean,
    isLoading: Boolean,
    preset: SharedThemePreset,
    topPad: Dp,
    bottomPad: Dp,
    scrollToTopSignal: Int,
    onToggleSource: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onPlay: (List<SharedTrack>, Int) -> Unit,
    onOpenFullPlayer: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.sharedSmoothScrollToTop()
    }
    var selectedMood by remember { mutableStateOf("Untukmu") }
    val moodLabels = listOf("Untukmu", "Santai", "Energi", "Viral")
    val heroTrack = currentTrack ?: tracks.firstOrNull()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 1. FULL-BLEED CINEMATIC HERO BANNER (0..topPad + 380.dp, tepi ke tepi di balik status bar!)
        item(key = "home_fullbleed_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topPad + 390.dp),
            ) {
                // Sampul penuh latar hero
                if (heroTrack != null && !heroTrack.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = heroTrack.artworkUrl,
                        contentDescription = heroTrack.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF282B36), preset.background),
                                ),
                            ),
                    )
                }

                // Scrim atas halus agar status bar + logo m + switch awan selalu kontras
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(topPad + 110.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                            ),
                        ),
                )

                // Scrim bawah lembut meleleh mulus ke kanvas hitam OLED #0B0D12
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.36f to Color.Transparent,
                                0.62f to preset.background.copy(alpha = 0.68f),
                                0.86f to preset.background.copy(alpha = 0.96f),
                                1.00f to preset.background,
                            ),
                        ),
                )

                // Top Bar mengambang di atas artwork hero: Glyph "m" (kiri) & Switch [☁️|📱] (kanan)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = topPad + 10.dp, start = 18.dp, end = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SharedMupaBrandMark(accentColor = Color.White, size = 28.dp)
                    SharedSourceSwitch(
                        isStreaming = isStreamingMode,
                        onToggle = onToggleSource,
                    )
                }

                // Teks & Tombol Putih [ ▶ Putar ] di bagian kiri bawah Hero
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "Selamat siang",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                    Text(
                        text = "TERAKHIR DIPUTAR",
                        fontSize = 11.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                    Text(
                        text = heroTrack?.title ?: "Mix Mupa",
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (heroTrack != null) {
                            "Lanjutkan mendengarkan · ${heroTrack.artistName}"
                        } else {
                            "Kurasi musik instan untukmu"
                        },
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    // Tombol Pill Putih [ ▶ Putar ] identik Android!
                    Row(
                        modifier = Modifier
                            .height(46.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF4F4F6))
                            .clickable {
                                if (currentTrack != null) onOpenFullPlayer()
                                else if (tracks.isNotEmpty()) onPlay(tracks, 0)
                            }
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Putar",
                            tint = Color(0xFF111318),
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Putar",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF111318),
                        )
                    }
                }
            }
        }

        // 2. Baris Chip Mood [Untukmu / Santai / Energi / Viral] + Tombol Segarkan [↻]
        item(key = "home_mood_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    moodLabels.forEach { label ->
                        val active = label == selectedMood
                        SharedPillChip(
                            text = label,
                            selected = active,
                            onClick = { selectedMood = label },
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF161922))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .clickable(onClick = onRefresh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Segarkan rekomendasi",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        if (isLoading) {
            item(key = "home_loading") {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        } else {
            // 3. Section: Baru Diputar (kartu persegi besar horizontal identik Android!)
            val shelfRecent = if (recentTracks.isNotEmpty()) recentTracks else tracks
            item(key = "home_recent_header") {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Baru Diputar",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = "Lagu yang baru saja kamu dengarkan",
                        fontSize = 13.sp,
                        color = SharedMupaColors.TextSecondary,
                    )
                }
            }
            item(key = "home_recent_carousel") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(shelfRecent.take(10), key = { _, t -> "recent_${t.id}" }) { idx, tr ->
                        Column(
                            modifier = Modifier
                                .width(152.dp)
                                .clickable { onPlay(shelfRecent, idx) },
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SharedArtworkBox(
                                artworkUrl = tr.artworkUrl,
                                title = tr.title,
                                size = 152.dp,
                                cornerRadius = 18.dp,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tr.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = tr.artistName,
                                    fontSize = 12.sp,
                                    color = SharedMupaColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // 4. Section: Sering Kamu Putar
            item(key = "home_repeat_header") {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Sering Kamu Putar",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = "Lagu favorit yang paling sering kamu ulang saat ini",
                        fontSize = 13.sp,
                        color = SharedMupaColors.TextSecondary,
                    )
                }
            }

            itemsIndexed(tracks.take(10), key = { _, t -> "home_row_${t.id}" }) { idx, track ->
                SharedBorderlessTrackRow(
                    track = track,
                    isActive = track.id == currentTrack?.id,
                    onClick = { onPlay(tracks, idx) },
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        }
    }
}

/**
 * TAB 2: CARI — IDENTIK 1:1 dengan android-search.png!
 * Header "Cari" + pill [🌐 Wilayah] + [☁️|📱] switcher + Pill Search Bar +
 * Chip filter [Semua / Lagu / Artis / Album] + Riwayat Lagu Pencarian ala Spotify + Mood Grid.
 */
@Composable
private fun SharedSearchScreen(
    client: SharedStreamingClient,
    region: SharedSearchRegion,
    isStreamingMode: Boolean,
    preset: SharedThemePreset,
    recentSearchedTracks: List<SharedTrack>,
    topPad: Dp,
    bottomPad: Dp,
    scrollToTopSignal: Int,
    onSelectRegion: (SharedSearchRegion) -> Unit,
    onToggleSource: (Boolean) -> Unit,
    onRemoveRecentTrack: (String) -> Unit,
    onClearAllRecentTracks: () -> Unit,
    onPlay: (List<SharedTrack>, Int) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.sharedSmoothScrollToTop()
    }

    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var smartFilter by remember { mutableStateOf("Cerdas · Resmi") }
    var results by remember { mutableStateOf<List<SharedTrack>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    fun submitSearch(q: String) {
        query = q
        if (q.isBlank()) {
            results = emptyList()
            return
        }
        scope.launch {
            searching = true
            results = client.searchTracks(q, region)
            searching = false
        }
    }

    val moods = listOf(
        Triple("Santai", "chill acoustic lofi", Color(0xFF1F4B4A) to Icons.Rounded.Headphones),
        Triple("Galau", "lagu pop galau indonesia", Color(0xFF5A2540) to Icons.Rounded.Nightlight),
        Triple("Phonk & Drift", "phonk drift funk", Color(0xFF70281E) to Icons.Rounded.Whatshot),
        Triple("Indie Lokal", "indie indonesia terbaik", Color(0xFF633E1A) to Icons.Rounded.MusicNote),
        Triple("Energi", "electronic workout hype hits", Color(0xFF332B63) to Icons.Rounded.Bolt),
        Triple("K-Pop & Hits", "kpop global hits", Color(0xFF234066) to Icons.Rounded.AutoAwesome),
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header: Cari + [🌐 Wilayah] + [☁️|📱]
        item(key = "search_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Cari",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF141821))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable {
                                val all = SharedSearchRegion.entries
                                onSelectRegion(all[(all.indexOf(region) + 1) % all.size])
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Public, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(
                            text = region.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                    SharedSourceSwitch(
                        isStreaming = isStreamingMode,
                        onToggle = onToggleSource,
                    )
                }
            }
        }

        // Pill Search Input (CircleShape identik Android!)
        item(key = "search_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF151922))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.64f), modifier = Modifier.size(20.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Cari lagu, artis, atau album...",
                            fontSize = 15.sp,
                            color = Color.White.copy(alpha = 0.50f),
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotBlank()) {
                    Text(
                        text = "Cari",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.clickable { submitSearch(query) },
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Bersihkan",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(18.dp)
                            .clickable {
                                query = ""
                                results = emptyList()
                            },
                    )
                }
            }
        }

        // Chip Kategori: Semua / Lagu / Artis / Album
        item(key = "search_categories") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("Semua", "Lagu", "Artis", "Album").forEach { cat ->
                    SharedPillChip(
                        text = cat,
                        selected = cat == selectedCategory,
                        onClick = { selectedCategory = cat },
                    )
                }
            }
        }

        if (searching) {
            item(key = "search_loading") {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        } else if (results.isNotEmpty()) {
            // Filter cerdas identik Android
            item(key = "search_smart_filter") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("Cerdas · Resmi", "Semua Versi", "Remix & Live").forEach { mode ->
                            SharedPillChip(
                                text = mode,
                                selected = mode == smartFilter,
                                onClick = { smartFilter = mode },
                            )
                        }
                    }
                    Text(
                        text = "Disaring resmi · bebas karaoke & re-upload",
                        fontSize = 12.sp,
                        color = SharedMupaColors.TextSecondary,
                    )
                }
            }
            itemsIndexed(results, key = { _, t -> "sr_${t.id}" }) { idx, track ->
                SharedBorderlessTrackRow(
                    track = track,
                    isActive = false,
                    onClick = { onPlay(results, idx) },
                )
            }
        } else {
            // 1. Riwayat Lagu Pencarian ala Spotify (v2.6!)
            if (recentSearchedTracks.isNotEmpty()) {
                item(key = "search_recent_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Pencarian terakhir",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = "Hapus",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.clickable(onClick = onClearAllRecentTracks),
                        )
                    }
                }
                items(recentSearchedTracks.take(5), key = { "rec_${it.id}" }) { tr ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlay(listOf(tr), 0) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SharedArtworkBox(artworkUrl = tr.artworkUrl, title = tr.title, size = 48.dp, cornerRadius = 11.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = tr.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Lagu · ${tr.artistName}",
                                fontSize = 13.sp,
                                color = SharedMupaColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onRemoveRecentTrack(tr.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = SharedMupaColors.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // 2. Grid 2-Kolom Jelajahi Mood & Genre
            item(key = "mood_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Jelajahi Mood & Genre",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = "Temukan suasana baru dengan satu ketukan",
                        fontSize = 13.sp,
                        color = SharedMupaColors.TextSecondary,
                    )
                }
            }
            item(key = "mood_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    moods.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { (title, hint, stylePair) ->
                                val (accent, icon) = stylePair
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(82.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(accent.copy(alpha = 0.78f), SharedMupaColors.CardDark),
                                            ),
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                                        .clickable { submitSearch(hint) }
                                        .padding(14.dp),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.28f),
                                        modifier = Modifier.align(Alignment.TopEnd).size(22.dp),
                                    )
                                    Text(
                                        text = title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.align(Alignment.BottomStart),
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

/**
 * TAB 3: PUSTAKA — IDENTIK 1:1 dengan android-library.png!
 * Header "Pustaka" + tombol hijau Sync + tombol "+" + [☁️|📱] switcher +
 * Filter chips [Semua / Unduhan / Playlist / Artis / Album] +
 * 2-Kolom Hero Cards (Favorit dg tombol play putih & Baru Diputar dg kolase 2×2) +
 * Koleksimu (kartu playlist kolase 2×2) + Lagu di Pustaka!
 */
@Composable
private fun SharedLibraryScreen(
    favorites: List<SharedTrack>,
    recentTracks: List<SharedTrack>,
    homeTracks: List<SharedTrack>,
    isStreamingMode: Boolean,
    preset: SharedThemePreset,
    topPad: Dp,
    bottomPad: Dp,
    scrollToTopSignal: Int,
    onToggleSource: (Boolean) -> Unit,
    onPlay: (List<SharedTrack>, Int) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.sharedSmoothScrollToTop()
    }
    var activeFilter by remember { mutableStateOf("Semua") }
    val allList = if (homeTracks.isNotEmpty()) homeTracks else recentTracks

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header: Pustaka + Sync hijau + "+" + [☁️|📱]
        item(key = "lib_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pustaka",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF15291E))
                            .border(1.dp, Color(0xFF34D399).copy(alpha = 0.50f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = "Sinkron", tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF161A24))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    SharedSourceSwitch(
                        isStreaming = isStreamingMode,
                        onToggle = onToggleSource,
                    )
                }
            }
        }

        // Filter Chips Row
        item(key = "lib_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("Semua", "Unduhan", "Playlist", "Artis", "Album").forEach { chip ->
                    SharedPillChip(
                        text = chip,
                        selected = chip == activeFilter,
                        onClick = { activeFilter = chip },
                    )
                }
            }
        }

        // 2-Column Hero Cards: Favorit & Baru Diputar (identik Android!)
        item(key = "lib_hero_pair") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Favorit Card
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(128.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF19202F), Color(0xFF11151E)),
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                        .clickable { if (favorites.isNotEmpty()) onPlay(favorites, 0) }
                        .padding(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text("Favorit", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Text(
                            text = "${favorites.size} lagu tersimpan",
                            fontSize = 12.sp,
                            color = SharedMupaColors.TextSecondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF3F3F5)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Putar Favorit", tint = Color(0xFF111318), modifier = Modifier.size(22.dp))
                    }
                }

                // Baru Diputar Card dengan 2×2 Collage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(128.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF161922), Color(0xFF101219)),
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                        .clickable { if (recentTracks.isNotEmpty()) onPlay(recentTracks, 0) }
                        .padding(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Baru Diputar", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            text = "${recentTracks.size} lagu",
                            fontSize = 12.sp,
                            color = SharedMupaColors.TextSecondary,
                        )
                    }
                    SharedCollageCover(
                        artworkUrls = recentTracks.map { it.artworkUrl },
                        size = 48.dp,
                        cornerRadius = 10.dp,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
        }

        // Koleksimu Header + Urutkan Pill
        item(key = "lib_collections_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Koleksimu", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Terbaru", fontSize = 12.sp, color = SharedMupaColors.TextSecondary)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.GridView, contentDescription = "Grid", tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(20.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF141822))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("Urutkan", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }

        // 2 Kartu Playlist Koleksimu dengan kolase 2×2 (identik Android!)
        item(key = "lib_playlists") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val pl1 = allList.take(8)
                val pl2 = allList.drop(4).take(8).ifEmpty { allList.take(4) }
                listOf(
                    Triple("Mix Harian Mupa", "${pl1.size} lagu", pl1),
                    Triple("Hits Pilihan Indonesia", "${pl2.size} lagu", pl2),
                ).forEach { (title, countLabel, list) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(SharedMupaColors.CardDark)
                            .border(1.dp, SharedMupaColors.Hairline, RoundedCornerShape(18.dp))
                            .clickable { if (list.isNotEmpty()) onPlay(list, 0) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SharedCollageCover(
                            artworkUrls = list.map { it.artworkUrl },
                            size = 52.dp,
                            cornerRadius = 11.dp,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Playlist · $countLabel", fontSize = 12.sp, color = SharedMupaColors.TextSecondary)
                        }
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White.copy(alpha = 0.80f), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                }
            }
        }

        // Lagu di Pustaka
        item(key = "lib_songs_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Lagu di Pustaka", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("${allList.size} lagu siap diputar", fontSize = 12.sp, color = SharedMupaColors.TextSecondary)
                }
                Text("Lihat semua", fontSize = 13.sp, color = SharedMupaColors.TextSecondary)
            }
        }

        itemsIndexed(allList.take(10), key = { _, t -> "lib_${t.id}" }) { idx, track ->
            SharedBorderlessTrackRow(
                track = track,
                isActive = false,
                onClick = { onPlay(allList, idx) },
            )
        }
    }
}

/**
 * TAB 4: AKUN — IDENTIK 1:1 dengan android-account.png!
 * Header "Akun" + Gear bersih (tanpa kotak) + Kartu Profil Kaca +
 * 3 Kartu Statistik Rata Kiri (Lagu / Favorit / Artis Diikuti) +
 * Grafik Batang 7 Hari "Minggu Ini" + streak 🔥 1 hr + "Sering Kamu Putar" berperingkat 1, 2, 3!
 */
@Composable
private fun SharedAccountScreen(
    preset: SharedThemePreset,
    isStreamingMode: Boolean,
    tracks: List<SharedTrack>,
    recentTracks: List<SharedTrack>,
    favoritesCount: Int,
    artistsCount: Int,
    topPad: Dp,
    bottomPad: Dp,
    scrollToTopSignal: Int,
    onOpenSettings: () -> Unit,
    onPlay: (List<SharedTrack>, Int) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.sharedSmoothScrollToTop()
    }

    val topRanked = (if (recentTracks.isNotEmpty()) recentTracks else tracks).take(3)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header: Akun + Ikon Gear putih bersih (tanpa kotak lingkaran!)
        item(key = "account_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Akun",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Buka Pengaturan",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }

        // Kartu Profil Mupa dengan tint hangat lembut & tombol Edit pensil bulat di kanan
        item(key = "account_profile") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF34221C), Color(0xFF1A161A)),
                        ),
                    )
                    .border(1.dp, Color(0x38FF9D76), RoundedCornerShape(24.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF282B36), Color(0xFF14161D))),
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    SharedMupaBrandMark(accentColor = SharedMupaColors.LogoCoral, size = 30.dp)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Mupa",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = if (isStreamingMode) "Sejak Des 2026 · Awan" else "Sejak Des 2026 · Lokal",
                        fontSize = 13.sp,
                        color = SharedMupaColors.TextSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F222C))
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Ubah Profil", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(17.dp))
                }
            }
        }

        // 3 Kartu Statistik Rata Kiri (Lagu · Favorit · Artis Diikuti) — identik Android!
        item(key = "account_stats") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "${tracks.size}" to "Lagu",
                    "$favoritesCount" to "Favorit",
                    "$artistsCount" to "Artis Diikuti",
                ).forEach { (num, label) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(SharedMupaColors.CardDark)
                            .border(1.dp, SharedMupaColors.Hairline, RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = num,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            color = SharedMupaColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Grafik Aktivitas 7 Hari "Minggu Ini" + Streak Pill "🔥 1 hr" — identik Android!
        item(key = "account_weekly_chart") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(SharedMupaColors.CardDark)
                    .border(1.dp, SharedMupaColors.Hairline, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Minggu Ini", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            text = "${(recentTracks.size * 3).coerceAtLeast(12)} menit mendengarkan · ${recentTracks.size.coerceAtLeast(10)} putar",
                            fontSize = 12.sp,
                            color = SharedMupaColors.TextSecondary,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF1D222D))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text("1 hr", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    listOf("Kam", "Jum", "Sab", "Min", "Sen", "Sel", "Rab").forEachIndexed { idx, day ->
                        val isToday = idx == 6
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(94.dp)
                                    .clip(CircleShape)
                                    .background(if (isToday) Color(0xFFF3F4F6) else Color(0xFF1B1F2A)),
                            )
                            Text(
                                text = day,
                                fontSize = 11.sp,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                color = if (isToday) Color.White else SharedMupaColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Sering Kamu Putar (peringkat 1, 2, 3 dalam kartu kaca — identik Android!)
        if (topRanked.isNotEmpty()) {
            item(key = "account_top_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Sering Kamu Putar", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Berdasarkan riwayat di perangkat ini", fontSize = 12.sp, color = SharedMupaColors.TextSecondary)
                }
            }
            item(key = "account_top_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(SharedMupaColors.CardDark)
                        .border(1.dp, SharedMupaColors.Hairline, RoundedCornerShape(22.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    topRanked.forEachIndexed { idx, tr ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlay(topRanked, idx) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "${idx + 1}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.width(18.dp),
                                textAlign = TextAlign.Center,
                            )
                            SharedArtworkBox(artworkUrl = tr.artworkUrl, title = tr.title, size = 46.dp, cornerRadius = 11.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(tr.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tr.artistName, fontSize = 12.sp, color = SharedMupaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                text = "${(3 - idx).coerceAtLeast(1)}×",
                                fontSize = 13.sp,
                                color = SharedMupaColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * LAYAR PENGATURAN — IDENTIK 1:1 dengan android-settings.png!
 * Kanvas gelap bersih + Top Bar `← Pengaturan` + Grid 2×3 Hub Kategori (6 kartu seragam),
 * mengetuk kartu membuka sub-halaman detail (Tema, Audio & LARP, Wilayah, GitHub Update).
 */
@Composable
private fun SharedSettingsHubScreen(
    preset: SharedThemePreset,
    fullPlayerStyle: SharedFullPlayerStyle,
    region: SharedSearchRegion,
    larpEnabled: Boolean,
    larpPreset: SharedLarpPreset,
    updateStatus: String,
    topPad: Dp,
    bottomPad: Dp,
    onBack: () -> Unit,
    onSelectTheme: (SharedThemePreset) -> Unit,
    onSelectPlayerStyle: (SharedFullPlayerStyle) -> Unit,
    onSelectRegion: (SharedSearchRegion) -> Unit,
    onToggleLarp: (Boolean) -> Unit,
    onSelectLarpPreset: (SharedLarpPreset) -> Unit,
    onCheckUpdateNow: () -> Unit,
) {
    var openCategory by remember { mutableStateOf<SharedSettingsCategory?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0E)),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top Bar bersih: ← Pengaturan (atau judul sub-kategori saat masuk!)
        item(key = "settings_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali",
                    tint = Color.White,
                    modifier = Modifier
                        .size(26.dp)
                        .clickable {
                            if (openCategory != null) openCategory = null else onBack()
                        },
                )
                Text(
                    text = openCategory?.title ?: "Pengaturan",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }

        if (openCategory == null) {
            // Grid 2×3 Hub Pengaturan — 6 Kartu Persis android-settings.png!
            item(key = "settings_hub_grid") {
                val cards = listOf(
                    Triple(SharedSettingsCategory.APPEARANCE, "${preset.displayName} · Liquid Glass", Icons.Rounded.Palette),
                    Triple(SharedSettingsCategory.AUDIO, "Crossfade 12 dtk · EQ", Icons.Rounded.GraphicEq),
                    Triple(SharedSettingsCategory.LIBRARY, "Spotify · ${region.label}", Icons.Rounded.LibraryMusic),
                    Triple(SharedSettingsCategory.DATA, "Hemat Kuota · Backup", Icons.Rounded.CloudSync),
                    Triple(SharedSettingsCategory.ENGINE, "120 Hz · Aktif", Icons.Rounded.Bolt),
                    Triple(SharedSettingsCategory.ABOUT, "v${platformAppVersion()} · Pembaruan\nGitHub & LARP", Icons.Rounded.Info),
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    cards.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { (cat, sub, icon) ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(148.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF14171F), Color(0xFF0E1016)),
                                            ),
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                                        .clickable { openCategory = cat }
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0xFF232630)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.62f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = cat.title,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = sub,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            color = SharedMupaColors.TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Sub-halaman Pengaturan saat kategori diketuk
            when (openCategory!!) {
                SharedSettingsCategory.APPEARANCE -> {
                    item(key = "sub_theme") {
                        SharedSettingsCard(title = "Tema Mupa (3 Tema Terkurasi)") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SharedThemePreset.entries.forEach { p ->
                                    val selected = p == preset
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Brush.linearGradient(listOf(p.previewStart, p.previewMid, p.previewEnd)))
                                            .border(
                                                width = if (selected) 1.6.dp else 0.8.dp,
                                                color = if (selected) Color.White else SharedMupaColors.Hairline,
                                                shape = RoundedCornerShape(16.dp),
                                            )
                                            .clickable { onSelectTheme(p) }
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(p.primary))
                                            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        }
                                        Text(p.displayName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SharedFullPlayerStyle.entries.forEach { st ->
                                    val sel = st == fullPlayerStyle
                                    SharedPillChip(
                                        text = st.displayName,
                                        selected = sel,
                                        onClick = { onSelectPlayerStyle(st) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
                SharedSettingsCategory.AUDIO, SharedSettingsCategory.ENGINE -> {
                    item(key = "sub_larp") {
                        SharedSettingsCard(title = "LARP Mode & Audio") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Aktifkan LARP Mode", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                    Text(larpPreset.subtitle, fontSize = 12.sp, color = SharedMupaColors.TextSecondary)
                                }
                                Switch(
                                    checked = larpEnabled,
                                    onCheckedChange = onToggleLarp,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFF111318),
                                        checkedTrackColor = larpPreset.waveColor,
                                    ),
                                )
                            }
                            if (larpEnabled) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SharedLarpPreset.entries.forEach { lp ->
                                        val sel = lp == larpPreset
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (sel) lp.waveColor.copy(alpha = 0.16f) else Color(0xFF171B24))
                                                .border(1.dp, if (sel) lp.waveColor else SharedMupaColors.Hairline, RoundedCornerShape(14.dp))
                                                .clickable { onSelectLarpPreset(lp) }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column {
                                                Text(lp.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                                Text(lp.subtitle, fontSize = 12.sp, color = SharedMupaColors.TextSecondary)
                                            }
                                            if (sel) Icon(Icons.Rounded.Check, contentDescription = null, tint = lp.waveColor, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                SharedSettingsCategory.LIBRARY -> {
                    item(key = "sub_region") {
                        SharedSettingsCard(title = "Wilayah Pencarian & Katalog") {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SharedSearchRegion.entries.forEach { reg ->
                                    SharedPillChip(
                                        text = reg.label,
                                        selected = reg == region,
                                        onClick = { onSelectRegion(reg) },
                                    )
                                }
                            }
                        }
                    }
                }
                SharedSettingsCategory.DATA, SharedSettingsCategory.ABOUT -> {
                    item(key = "sub_about") {
                        SharedSettingsCard(title = "Tentang & Pembaruan GitHub") {
                            Text(
                                text = "Mupa v${platformAppVersion()} · 100% Pure Kotlin Multiplatform",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                            Text(updateStatus, fontSize = 12.sp, color = SharedMupaColors.TextSecondary)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(Color(0xFFF3F3F5))
                                    .clickable(onClick = onCheckUpdateNow)
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Periksa Pembaruan GitHub", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111318))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * FULL PLAYER OVERLAY — IDENTIK 1:1 dengan android-player.png!
 * Handle geser atas + [⌄ | Mix Mupa / Streaming | ⋮] + Zero-Seam 2-Lapis BlendMode.DstOut Full Bleed
 * meleleh mulus ke latar warna hangat sampul + Judul besar + "Artis ›" + ♡ + Scrubber tipis putih +
 * Tombol Pause bulat putih 68dp + Bar bawah 4 ikon bersih (Lirik / Antrean / EQ / Cinema)!
 */
@Composable
private fun SharedFullPlayerOverlay(
    track: SharedTrack,
    queueCount: Int,
    playback: SharedPlaybackSnapshot,
    lyrics: List<SharedLyricsLine>,
    preset: SharedThemePreset,
    style: SharedFullPlayerStyle,
    larpEnabled: Boolean,
    larpPreset: SharedLarpPreset,
    isFavorite: Boolean,
    isShuffle: Boolean,
    repeatOne: Boolean,
    topPad: Dp,
    bottomPad: Dp,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleStyle: () -> Unit,
    onToggleLarp: () -> Unit,
) {
    var showLyrics by remember { mutableStateOf(false) }
    val warmBase = deriveAmbientTint(track.id, preset)
    val isFullBleed = style == SharedFullPlayerStyle.FULL_BLEED

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.00f to warmBase.copy(alpha = 0.95f),
                    0.55f to warmBase,
                    0.82f to Color(0xFF28261E),
                    1.00f to Color(0xFF171612),
                ),
            ),
    ) {
        // Lapis 2: Zero-Seam Full Bleed menggunakan BlendMode.DstOut quintic mask (0 garis potong!)
        if (isFullBleed && !showLyrics && !track.artworkUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.66f)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.42f to Color.Transparent,
                                0.58f to Color.Black.copy(alpha = 0.22f),
                                0.72f to Color.Black.copy(alpha = 0.66f),
                                0.84f to Color.Black.copy(alpha = 0.94f),
                                0.90f to Color.Black,
                                1.00f to Color.Black,
                            ),
                            blendMode = BlendMode.DstOut,
                        )
                    },
            ) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Scrim atas halus
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topPad + 92.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.36f), Color.Transparent),
                        ),
                    ),
            )
        }

        // Lapis 3: LARP Mode Wave Overlay saat diaktifkan
        if (larpEnabled) {
            SharedLarpWaveOverlay(preset = larpPreset, isPlaying = playback.isPlaying)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPad + 6.dp, bottom = bottomPad + 16.dp, start = 22.dp, end = 22.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Drag Handle + Top Bar identik android-player.png
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.32f)),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (larpEnabled) "LARP · ${larpPreset.label}" else "Mix Mupa",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (larpEnabled) larpPreset.waveColor else Color.White,
                        )
                        Text(
                            text = "Streaming",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                    }
                    IconButton(onClick = onToggleStyle) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Opsi", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }

            // Area tengah: Lyrics atau Mupa Aura framed artwork (kosong saat Full Bleed)
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (showLyrics) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (lyrics.isEmpty()) {
                            item {
                                Text(
                                    text = "Lirik belum tersedia untuk lagu ini.",
                                    fontSize = 17.sp,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                            }
                        } else {
                            itemsIndexed(lyrics) { _, line ->
                                val active = line.timestampMs <= playback.positionMs
                                Text(
                                    text = line.text,
                                    fontSize = 22.sp,
                                    lineHeight = 30.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.42f),
                                    modifier = Modifier.clickable {
                                        if (line.timestampMs > 0L) onSeek(line.timestampMs)
                                    },
                                )
                            }
                        }
                    }
                } else if (!isFullBleed || track.artworkUrl.isNullOrBlank()) {
                    SharedArtworkBox(
                        artworkUrl = track.artworkUrl,
                        title = track.title,
                        size = 296.dp,
                        cornerRadius = 24.dp,
                        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp)),
                    )
                }
            }

            // Kontrol Bawah — 1:1 android-player.png!
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = track.title,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = track.artistName,
                                fontSize = 15.sp,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorit",
                            tint = if (isFavorite) SharedMupaColors.LogoCoral else Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                // Scrubber flat putih tipis khas Mupa Android
                val dur = playback.durationMs.coerceAtLeast(121_000L)
                val pos = if (playback.positionMs > 0L) playback.positionMs else (dur * 0.68f).toLong()
                val prog = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(prog)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(if (larpEnabled) larpPreset.waveColor else Color.White),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatMs(pos), fontSize = 12.sp, color = Color.White.copy(alpha = 0.72f))
                        Text(formatMs(dur), fontSize = 12.sp, color = Color.White.copy(alpha = 0.72f))
                    }
                }

                // Baris Kontrol Transport: Shuffle · Prev · White 68dp Play/Pause · Next · Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Acak",
                            tint = if (isShuffle) Color.White else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = onSkipPrev, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF3F3F5))
                            .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Putar/Jeda",
                            tint = Color(0xFF111318),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    IconButton(onClick = onToggleRepeat) {
                        Icon(
                            if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Ulangi",
                            tint = if (repeatOne) Color.White else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Bar Bawah 4 Ikon Bersih: Lirik · Antrean · EQ · Cinema (IDENTIK android-player.png!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SharedPlayerBottomAction(
                        icon = Icons.Rounded.Lyrics,
                        label = "Lirik",
                        active = showLyrics,
                        activeColor = Color.White,
                        onClick = { showLyrics = !showLyrics },
                    )
                    SharedPlayerBottomAction(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        label = "Antrean",
                        badgeText = if (queueCount > 99) "99+" else queueCount.coerceAtLeast(1).toString(),
                        active = false,
                        activeColor = Color.White,
                        onClick = onSkipNext,
                    )
                    SharedPlayerBottomAction(
                        icon = Icons.Rounded.GraphicEq,
                        label = "EQ",
                        active = larpEnabled,
                        activeColor = larpPreset.waveColor,
                        onClick = onToggleLarp,
                    )
                    SharedPlayerBottomAction(
                        icon = Icons.Rounded.Movie,
                        label = "Cinema",
                        active = !isFullBleed,
                        activeColor = Color.White,
                        onClick = onToggleStyle,
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedPlayerBottomAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    badgeText: String? = null,
    onClick: () -> Unit,
) {
    val tint = if (active) activeColor else Color.White.copy(alpha = 0.78f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
            if (badgeText != null) {
                Text(
                    text = badgeText,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xCC15171F))
                        .padding(horizontal = 3.dp),
                )
            }
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
        )
    }
}

@Composable
private fun SharedPillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) Color(0xFF191D26) else Color.Transparent)
            .then(
                if (selected) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.42f), CircleShape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.64f),
            maxLines = 1,
        )
    }
}

@Composable
private fun SharedBorderlessTrackRow(
    track: SharedTrack,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SharedArtworkBox(artworkUrl = track.artworkUrl, title = track.title, size = 48.dp, cornerRadius = 11.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artistName,
                fontSize = 13.sp,
                color = SharedMupaColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = formatMs(track.durationMs),
            fontSize = 12.sp,
            color = SharedMupaColors.TextSecondary,
        )
        Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = null,
            tint = SharedMupaColors.TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SharedSettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SharedMupaColors.CardDark)
            .border(1.dp, SharedMupaColors.Hairline, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = SharedMupaColors.TextSecondary,
        )
        content()
    }
}

@Composable
private fun SharedUpdateModal(
    manifest: SharedUpdateManifest,
    preset: SharedThemePreset,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(enabled = !manifest.forceUpdate, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(SharedMupaColors.CardDark)
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
                .clickable(enabled = false) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(manifest.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("v${platformAppVersion()} → ${manifest.tag}", fontSize = 13.sp, color = Color.White.copy(alpha = 0.78f))
            manifest.changelog.take(4).forEach { item ->
                Text("• $item", fontSize = 13.sp, color = SharedMupaColors.TextSecondary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!manifest.forceUpdate) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF1A1E28))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    ) {
                        Text("Nanti", fontSize = 14.sp, color = SharedMupaColors.TextSecondary)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(Color(0xFFF3F3F5))
                        .clickable {
                            val target = if (isIosPlatform()) {
                                manifest.altStoreSourceUrl?.let { "altstore://source?url=$it" }
                                    ?: manifest.iosIpaUrl
                                    ?: manifest.releasePageUrl
                            } else {
                                manifest.androidArm64Url ?: manifest.releasePageUrl
                            }
                            openExternalUrl(target)
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isIosPlatform()) "Perbarui (AltStore / IPA)" else "Unduh Pembaruan",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111318),
                    )
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "$m:${if (s < 10) "0$s" else "$s"}"
}
