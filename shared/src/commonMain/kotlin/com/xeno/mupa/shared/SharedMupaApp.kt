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
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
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
    AUDIO("Audio & LARP", Icons.Rounded.GraphicEq),
    LIBRARY("Pustaka & Wilayah", Icons.Rounded.LibraryMusic),
    ABOUT("Tentang & Lainnya", Icons.Rounded.Info),
}

@Composable
fun SharedMupaApp() {
    val scope = rememberCoroutineScope()
    val client = remember { SharedStreamingClient() }
    val audioEngine = remember { PlatformAudioEngine() }
    val playback by audioEngine.state.collectAsState()
    val hazeState = remember { HazeState() }

    var themePreset by remember { mutableStateOf(SharedThemePreset.AMBER) }
    var fullPlayerStyle by remember { mutableStateOf(SharedFullPlayerStyle.FULL_BLEED) }
    var searchRegion by remember { mutableStateOf(SharedSearchRegion.INDONESIA) }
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
                larpEnabled = true
                larpPreset = SharedLarpPreset.SNOWMAN_WAVE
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
        val contentBottomPad = navBottom + (if (isSettingsOpen) 28.dp else 78.dp) + if (hasMini) 68.dp else 0.dp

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
                                    updateStatusText = "Gagal menghubungi GitHub CDN"
                                }
                            }
                        },
                    )
                } else {
                    when (currentTab) {
                        SharedTab.HOME -> SharedHomeScreen(
                            tracks = homeTracks,
                            currentTrack = currentTrack,
                            isLoading = isHomeLoading,
                            preset = themePreset,
                            topPad = statusTop,
                            bottomPad = contentBottomPad,
                            scrollToTopSignal = homeScrollSignal,
                            onPlay = { list, idx -> playFromList(list, idx, fromSearch = false) },
                            onOpenFullPlayer = { isFullPlayerOpen = true },
                        )
                        SharedTab.SEARCH -> SharedSearchScreen(
                            client = client,
                            region = searchRegion,
                            preset = themePreset,
                            homeTracks = homeTracks,
                            recentSearchedTracks = recentSearchedTracks,
                            topPad = statusTop,
                            bottomPad = contentBottomPad,
                            scrollToTopSignal = searchScrollSignal,
                            onSelectRegion = { searchRegion = it },
                            onRemoveRecentTrack = { id -> recentSearchedTracks.removeAll { it.id == id } },
                            onClearAllRecentTracks = { recentSearchedTracks.clear() },
                            onPlay = { list, idx -> playFromList(list, idx, fromSearch = true) },
                        )
                        SharedTab.LIBRARY -> SharedLibraryScreen(
                            favorites = favorites,
                            recentTracks = recentTracks,
                            homeTracks = homeTracks,
                            preset = themePreset,
                            topPad = statusTop,
                            bottomPad = contentBottomPad,
                            scrollToTopSignal = libraryScrollSignal,
                            onPlay = { list, idx -> playFromList(list, idx, fromSearch = false) },
                        )
                        SharedTab.ACCOUNT -> SharedAccountScreen(
                            preset = themePreset,
                            larpEnabled = larpEnabled,
                            larpPreset = larpPreset,
                            favoritesCount = favorites.size,
                            recentCount = recentTracks.size,
                            artistsCount = homeTracks.map { it.artistName }.distinct().size,
                            updateStatus = updateStatusText,
                            topPad = statusTop,
                            bottomPad = contentBottomPad,
                            scrollToTopSignal = accountScrollSignal,
                            onOpenSettings = { isSettingsOpen = true },
                            onToggleLarp = { larpEnabled = !larpEnabled },
                        )
                    }
                }
            }

            // Floating Mini Player Pill tepat di atas Floating Glass Bottom Bar
            if (currentTrack != null && !isFullPlayerOpen && !isSettingsOpen) {
                val frac = if (playback.durationMs > 0L) {
                    playback.positionMs.toFloat() / playback.durationMs.toFloat()
                } else 0f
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
                        .padding(start = 14.dp, end = 14.dp, bottom = navBottom + 74.dp),
                )
            }

            // Floating Liquid-Glass Bottom Bar 4 Tab (tipis & elegan, dengan smooth slow scroll-to-top saat re-tap!)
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

            // Full Now Playing Overlay (Zero-Seam 2-Layer BlendMode.DstOut Full Bleed + Mupa Aura + LARP Wave)
            AnimatedVisibility(
                visible = isFullPlayerOpen && currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
            ) {
                if (currentTrack != null) {
                    SharedFullPlayerOverlay(
                        track = currentTrack,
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

@Composable
private fun SharedHomeScreen(
    tracks: List<SharedTrack>,
    currentTrack: SharedTrack?,
    isLoading: Boolean,
    preset: SharedThemePreset,
    topPad: Dp,
    bottomPad: Dp,
    scrollToTopSignal: Int,
    onPlay: (List<SharedTrack>, Int) -> Unit,
    onOpenFullPlayer: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.sharedSmoothScrollToTop()
    }

    val distinctArtists = remember(tracks) {
        tracks.distinctBy { it.artistName.lowercase() }.take(8)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "home_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SharedMupaBrandMark(accentColor = preset.primary, size = 28.dp)
                    Column {
                        Text(
                            text = "Selamat Mendengarkan",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = SharedMupaColors.LogoCream,
                        )
                        Text(
                            text = "Mupa v${platformAppVersion()} · Pure Kotlin",
                            style = MaterialTheme.typography.labelSmall,
                            color = SharedMupaColors.TextSecondary,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(preset.primary.copy(alpha = 0.16f))
                        .border(1.dp, preset.primary.copy(alpha = 0.30f), CircleShape)
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "Streaming",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = preset.primary,
                    )
                }
            }
        }

        // Hero Card: Lanjutkan Mendengarkan
        val heroTrack = currentTrack ?: tracks.firstOrNull()
        if (heroTrack != null) {
            item(key = "home_hero") {
                val heroAccent = deriveOrbAccent(heroTrack.id, preset.primary)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(heroAccent.copy(alpha = 0.26f), preset.surface1),
                            ),
                        )
                        .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                        .clickable {
                            if (currentTrack != null) onOpenFullPlayer()
                            else onPlay(tracks, 0)
                        }
                        .padding(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SharedArtworkBox(
                            artworkUrl = heroTrack.artworkUrl,
                            title = heroTrack.title,
                            size = 82.dp,
                            cornerRadius = 16.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "LANJUTKAN MENDENGARKAN",
                                fontSize = 10.sp,
                                letterSpacing = 1.1.sp,
                                fontWeight = FontWeight.Bold,
                                color = preset.primary,
                            )
                            Text(
                                text = heroTrack.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SharedMupaColors.LogoCream,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = heroTrack.artistName,
                                style = MaterialTheme.typography.bodySmall,
                                color = SharedMupaColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(preset.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Putar",
                                tint = SharedMupaColors.LogoCharcoal,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }
        }

        if (isLoading) {
            item(key = "home_loading") {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = preset.primary)
                }
            }
        } else {
            // 2-Column Quick Picks Compact Tiles (identik Mupa Android!)
            if (tracks.size >= 4) {
                item(key = "home_quick_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tracks.take(4).chunked(2).forEachIndexed { rowIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEachIndexed { colIdx, tr ->
                                    val idx = rowIdx * 2 + colIdx
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(preset.surface1.copy(alpha = 0.88f))
                                            .border(0.8.dp, SharedMupaColors.Hairline, RoundedCornerShape(14.dp))
                                            .clickable { onPlay(tracks, idx) }
                                            .padding(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    ) {
                                        SharedArtworkBox(
                                            artworkUrl = tr.artworkUrl,
                                            title = tr.title,
                                            size = 44.dp,
                                            cornerRadius = 10.dp,
                                        )
                                        Text(
                                            text = tr.title,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = SharedMupaColors.LogoCream,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Artis Favorit Bulat (identik Mupa Android!)
            if (distinctArtists.isNotEmpty()) {
                item(key = "home_artists_header") {
                    Text(
                        text = "Artis Pilihan",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SharedMupaColors.LogoCream,
                    )
                }
                item(key = "home_artists_row") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(distinctArtists, key = { "home_art_${it.id}" }) { tr ->
                            Column(
                                modifier = Modifier
                                    .width(74.dp)
                                    .clickable {
                                        val idx = tracks.indexOfFirst { it.id == tr.id }.coerceAtLeast(0)
                                        onPlay(tracks, idx)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SharedArtworkBox(
                                    artworkUrl = tr.artworkUrl,
                                    title = tr.artistName,
                                    size = 68.dp,
                                    cornerRadius = 34.dp,
                                )
                                Text(
                                    text = tr.artistName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SharedMupaColors.LogoCream,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "home_pop_header") {
                Text(
                    text = "Populer Hari Ini",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = SharedMupaColors.LogoCream,
                )
            }

            itemsIndexed(tracks, key = { _, t -> "row_${t.id}" }) { idx, track ->
                SharedTrackRow(
                    track = track,
                    isActive = track.id == currentTrack?.id,
                    preset = preset,
                    onClick = { onPlay(tracks, idx) },
                )
            }
        }
    }
}

@Composable
private fun SharedSearchScreen(
    client: SharedStreamingClient,
    region: SharedSearchRegion,
    preset: SharedThemePreset,
    homeTracks: List<SharedTrack>,
    recentSearchedTracks: List<SharedTrack>,
    topPad: Dp,
    bottomPad: Dp,
    scrollToTopSignal: Int,
    onSelectRegion: (SharedSearchRegion) -> Unit,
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
        Triple("Santai", "chill acoustic lofi", Color(0xFF225B58) to Icons.Rounded.Headphones),
        Triple("Galau", "lagu pop galau indonesia", Color(0xFF6B2D4A) to Icons.Rounded.Nightlight),
        Triple("Phonk & Drift", "phonk drift funk", Color(0xFF8C3123) to Icons.Rounded.Whatshot),
        Triple("Indie Lokal", "indie indonesia terbaik", Color(0xFF7B4C1D) to Icons.Rounded.MusicNote),
        Triple("Energi", "electronic workout hype hits", Color(0xFF3F3578) to Icons.Rounded.Bolt),
        Triple("K-Pop & Hits", "kpop global hits", Color(0xFF2A4D7C) to Icons.Rounded.AutoAwesome),
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "search_title") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Cari",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = SharedMupaColors.LogoCream,
                )
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(preset.primary.copy(alpha = 0.16f))
                        .border(1.dp, preset.primary.copy(alpha = 0.30f), CircleShape)
                        .clickable {
                            val all = SharedSearchRegion.entries
                            onSelectRegion(all[(all.indexOf(region) + 1) % all.size])
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = preset.primary, modifier = Modifier.size(14.dp))
                    Text(
                        text = region.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = preset.primary,
                    )
                }
            }
        }

        item(key = "search_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(preset.surface2)
                    .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = SharedMupaColors.TextSecondary, modifier = Modifier.size(20.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Cari lagu, artis, atau album...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SharedMupaColors.TextSecondary,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = SharedMupaColors.LogoCream, fontSize = 15.sp),
                        cursorBrush = SolidColor(preset.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotBlank()) {
                    Text(
                        text = "Cari",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = preset.primary,
                        modifier = Modifier.clickable { submitSearch(query) },
                    )
                }
            }
        }

        if (searching) {
            item(key = "search_loading") {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = preset.primary)
                }
            }
        } else if (results.isNotEmpty()) {
            itemsIndexed(results, key = { _, t -> "sr_${t.id}" }) { idx, track ->
                SharedTrackRow(track = track, isActive = false, preset = preset) {
                    onPlay(results, idx)
                }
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
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SharedMupaColors.LogoCream,
                        )
                        Text(
                            text = "Hapus",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = preset.primary,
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
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SharedArtworkBox(artworkUrl = tr.artworkUrl, title = tr.title, size = 46.dp, cornerRadius = 10.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = tr.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = SharedMupaColors.LogoCream,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Lagu · ${tr.artistName}",
                                style = MaterialTheme.typography.bodySmall,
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

            // 2. Grid 2-Kolom Jelajahi Mood & Genre (identik Mupa Android!)
            item(key = "mood_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Jelajahi Mood & Genre",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SharedMupaColors.LogoCream,
                    )
                    Text(
                        text = "Temukan suasana baru dengan satu ketukan",
                        style = MaterialTheme.typography.bodySmall,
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
                                                listOf(accent.copy(alpha = 0.72f), preset.surface1),
                                            ),
                                        )
                                        .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                                        .clickable { submitSearch(hint) }
                                        .padding(14.dp),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.28f),
                                        modifier = Modifier.align(Alignment.TopEnd).size(24.dp),
                                    )
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = SharedMupaColors.LogoCream,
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

@Composable
private fun SharedLibraryScreen(
    favorites: List<SharedTrack>,
    recentTracks: List<SharedTrack>,
    homeTracks: List<SharedTrack>,
    preset: SharedThemePreset,
    topPad: Dp,
    bottomPad: Dp,
    scrollToTopSignal: Int,
    onPlay: (List<SharedTrack>, Int) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.sharedSmoothScrollToTop()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "lib_title") {
            Text(
                text = "Pustaka",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = SharedMupaColors.LogoCream,
            )
        }
        item(key = "lib_cards") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SharedCategoryTile(
                    icon = Icons.Rounded.Favorite,
                    title = "Favorit",
                    subtitle = "${favorites.size} lagu",
                    accent = preset.primary,
                    surface = preset.surface1,
                    modifier = Modifier.weight(1f),
                    onClick = { if (favorites.isNotEmpty()) onPlay(favorites, 0) },
                )
                SharedCategoryTile(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Baru Diputar",
                    subtitle = "${recentTracks.size} lagu",
                    accent = preset.secondary,
                    surface = preset.surface1,
                    modifier = Modifier.weight(1f),
                    onClick = { if (recentTracks.isNotEmpty()) onPlay(recentTracks, 0) },
                )
            }
        }
        val list = if (favorites.isNotEmpty()) favorites else if (recentTracks.isNotEmpty()) recentTracks else homeTracks.take(8)
        item(key = "lib_list_header") {
            Text(
                text = if (favorites.isNotEmpty()) "Lagu Favoritmu" else "Rekomendasi Pustaka",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = SharedMupaColors.LogoCream,
            )
        }
        itemsIndexed(list, key = { _, t -> "lib_${t.id}" }) { idx, track ->
            SharedTrackRow(track = track, isActive = false, preset = preset) {
                onPlay(list, idx)
            }
        }
    }
}

/**
 * Tab Akun 1:1 Mupa Android (Kartu Profil + 3 Kartu Statistik + Pintasan Pengaturan 2-Kolom!).
 */
@Composable
private fun SharedAccountScreen(
    preset: SharedThemePreset,
    larpEnabled: Boolean,
    larpPreset: SharedLarpPreset,
    favoritesCount: Int,
    recentCount: Int,
    artistsCount: Int,
    updateStatus: String,
    topPad: Dp,
    bottomPad: Dp,
    scrollToTopSignal: Int,
    onOpenSettings: () -> Unit,
    onToggleLarp: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.sharedSmoothScrollToTop()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "account_top") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Akun",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = SharedMupaColors.LogoCream,
                )
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(preset.surface1)
                        .border(0.8.dp, SharedMupaColors.Hairline, CircleShape),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Pengaturan", tint = SharedMupaColors.LogoCream, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Kartu Profil Mupa
        item(key = "account_profile") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(listOf(preset.primary.copy(alpha = 0.20f), preset.surface1)),
                    )
                    .border(0.8.dp, SharedMupaColors.Hairline, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(preset.primary.copy(alpha = 0.18f))
                        .border(1.5.dp, preset.primary.copy(alpha = 0.50f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    SharedMupaBrandMark(accentColor = preset.primary, size = 30.dp)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Pendengar Mupa",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SharedMupaColors.LogoCream,
                    )
                    Text(
                        text = "Tema ${preset.displayName} · v${platformAppVersion()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SharedMupaColors.TextSecondary,
                    )
                }
            }
        }

        // 3 Kartu Statistik Ringkas
        item(key = "account_stats") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    Triple("$recentCount", "Diputar", preset.primary),
                    Triple("$favoritesCount", "Favorit", preset.secondary),
                    Triple("$artistsCount", "Artis", Color(0xFF34D399)),
                ).forEach { (num, label, color) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(preset.surface1.copy(alpha = 0.88f))
                            .border(0.8.dp, SharedMupaColors.Hairline, RoundedCornerShape(18.dp))
                            .padding(vertical = 14.dp, horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = num,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = color,
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = SharedMupaColors.TextSecondary,
                        )
                    }
                }
            }
        }

        // Pintasan Cepat (identik Akun Mupa Android!)
        item(key = "account_shortcuts") {
            SharedSettingsCard(title = "Pintasan Cepat", surface = preset.surface1) {
                SharedActionRow(
                    icon = Icons.Rounded.Settings,
                    title = "Pengaturan",
                    subtitle = "Tema ${preset.displayName}, Full Bleed, Wilayah & GitHub Update",
                    accent = preset.primary,
                    onClick = onOpenSettings,
                )
                SharedActionRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "LARP Mode",
                    subtitle = if (larpEnabled) "Aktif · ${larpPreset.label}" else "Nonaktif · Ketuk untuk mengaktifkan",
                    accent = larpPreset.waveColor,
                    onClick = onToggleLarp,
                )
                SharedActionRow(
                    icon = Icons.Rounded.CloudSync,
                    title = "Pembaruan GitHub",
                    subtitle = updateStatus,
                    accent = preset.secondary,
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

/**
 * Hub Pengaturan 2-Kolom Kategori + Sub-Halaman (1:1 identik dengan SettingsScreen Mupa Android!).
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
    var activeCategory by remember { mutableStateOf<SharedSettingsCategory?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topPad + 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "settings_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconButton(
                    onClick = {
                        if (activeCategory != null) activeCategory = null else onBack()
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(preset.surface1),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = SharedMupaColors.LogoCream)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeCategory?.title ?: "Pengaturan",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = SharedMupaColors.LogoCream,
                    )
                    Text(
                        text = if (activeCategory == null) "Mupa v${platformAppVersion()} · ${if (isIosPlatform()) "iOS KMP" else "Android KMP"}"
                        else "Pengaturan",
                        style = MaterialTheme.typography.labelSmall,
                        color = SharedMupaColors.TextSecondary,
                    )
                }
            }
        }

        if (activeCategory == null) {
            // Grid 2-Kolom Kategori Pengaturan persis Mupa Android!
            item(key = "settings_hub_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SharedSettingsCategory.entries.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { cat ->
                                val summary = when (cat) {
                                    SharedSettingsCategory.APPEARANCE -> "${preset.displayName} · ${fullPlayerStyle.displayName}"
                                    SharedSettingsCategory.AUDIO -> if (larpEnabled) "LARP · ${larpPreset.label}" else "LARP Mode & Audio"
                                    SharedSettingsCategory.LIBRARY -> "Wilayah ${region.label}"
                                    SharedSettingsCategory.ABOUT -> "v${platformAppVersion()} · GitHub Update"
                                }
                                SharedCategoryTile(
                                    icon = cat.icon,
                                    title = cat.title,
                                    subtitle = summary,
                                    accent = preset.primary,
                                    surface = preset.surface1,
                                    modifier = Modifier.weight(1f),
                                    onClick = { activeCategory = cat },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeCategory == null || activeCategory == SharedSettingsCategory.APPEARANCE) {
            item(key = "settings_themes") {
                SharedSettingsCard(title = "3 Tema Kurasi & Gaya Full Player", surface = preset.surface1) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SharedThemePreset.entries.forEach { tp ->
                            val selected = tp == preset
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(listOf(tp.previewStart, tp.previewMid, tp.previewEnd)))
                                    .border(
                                        width = if (selected) 1.6.dp else 0.8.dp,
                                        color = if (selected) tp.primary else Color.White.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(16.dp),
                                    )
                                    .clickable { onSelectTheme(tp) }
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(tp.primary))
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = tp.primary, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Text(
                                    text = tp.displayName,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = SharedMupaColors.LogoCream,
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SharedFullPlayerStyle.entries.forEach { st ->
                            val active = st == fullPlayerStyle
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (active) preset.primary.copy(alpha = 0.18f) else preset.surface2)
                                    .border(0.8.dp, if (active) preset.primary.copy(alpha = 0.45f) else SharedMupaColors.Hairline, CircleShape)
                                    .clickable { onSelectPlayerStyle(st) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = st.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (active) preset.primary else SharedMupaColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeCategory == SharedSettingsCategory.AUDIO) {
            item(key = "settings_larp") {
                SharedSettingsCard(title = "Eksperimental · LARP Mode", surface = preset.surface1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "LARP Mode",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = SharedMupaColors.LogoCream,
                            )
                            Text(
                                text = if (larpEnabled) "${larpPreset.label} · ${larpPreset.subtitle}"
                                else "Ubah tempo & tampilkan gelombang visual di Full Player",
                                style = MaterialTheme.typography.bodySmall,
                                color = SharedMupaColors.TextSecondary,
                            )
                        }
                        Switch(
                            checked = larpEnabled,
                            onCheckedChange = onToggleLarp,
                            colors = SwitchDefaults.colors(checkedTrackColor = preset.primary),
                        )
                    }
                    if (larpEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SharedLarpPreset.entries.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { lp ->
                                        val selected = lp == larpPreset
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (selected) lp.waveColor.copy(alpha = 0.16f) else preset.surface2)
                                                .border(
                                                    1.dp,
                                                    if (selected) lp.waveColor.copy(alpha = 0.72f) else SharedMupaColors.Hairline,
                                                    RoundedCornerShape(14.dp),
                                                )
                                                .clickable { onSelectLarpPreset(lp) }
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(lp.waveColor))
                                            Text(
                                                text = lp.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) lp.waveColor else SharedMupaColors.LogoCream,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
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

        if (activeCategory == SharedSettingsCategory.LIBRARY) {
            item(key = "settings_region") {
                SharedSettingsCard(title = "Wilayah Pencarian", surface = preset.surface1) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SharedSearchRegion.entries.forEach { reg ->
                            val active = reg == region
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) preset.primary.copy(alpha = 0.18f) else preset.surface2)
                                    .border(0.8.dp, if (active) preset.primary.copy(alpha = 0.45f) else SharedMupaColors.Hairline, CircleShape)
                                    .clickable { onSelectRegion(reg) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = reg.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) preset.primary else SharedMupaColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeCategory == null || activeCategory == SharedSettingsCategory.ABOUT) {
            item(key = "settings_about") {
                SharedSettingsCard(title = "Tentang & Pembaruan GitHub", surface = preset.surface1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = preset.primary, modifier = Modifier.size(22.dp))
                            Column {
                                Text(
                                    text = "Mupa v${platformAppVersion()}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = SharedMupaColors.LogoCream,
                                )
                                Text(
                                    text = updateStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SharedMupaColors.TextSecondary,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(preset.primary.copy(alpha = 0.18f))
                                .border(0.8.dp, preset.primary.copy(alpha = 0.4f), CircleShape)
                                .clickable(onClick = onCheckUpdateNow)
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "Cek",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = preset.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedFullPlayerOverlay(
    track: SharedTrack,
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
    val trackAccent = deriveOrbAccent(track.id, preset.primary)
    val isFullBleed = style == SharedFullPlayerStyle.FULL_BLEED

    Box(modifier = Modifier.fillMaxSize().background(preset.background)) {
        // Lapis 1: Latar Ultra Dynamic penuh (0..100%)
        SharedUltraDynamicBackdrop(preset = preset, seedKey = track.id)

        // Lapis 2: Zero-Seam Full Bleed menggunakan BlendMode.DstOut quintic mask (identik Android v2.2+!)
        if (isFullBleed && !showLyrics && !track.artworkUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.72f)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        // Meleleh mulus ke 100% transparan pada 86% tinggi kontainer -> 0 garis potong!
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.34f to Color.Transparent,
                                0.50f to Color.Black.copy(alpha = 0.14f),
                                0.66f to Color.Black.copy(alpha = 0.56f),
                                0.78f to Color.Black.copy(alpha = 0.90f),
                                0.86f to Color.Black,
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
            // Scrim halus bagian atas agar status bar & top controls selalu terbaca
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topPad + 96.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent),
                        ),
                    ),
            )
        }

        // Lapis 3: LARP Mode Snowman Wave (Gelombang hijau emerald halus!)
        if (larpEnabled) {
            SharedLarpWaveOverlay(preset = larpPreset, isPlaying = playback.isPlaying)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPad + 8.dp, bottom = bottomPad + 16.dp, start = 22.dp, end = 22.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = SharedMupaColors.LogoCream, modifier = Modifier.size(30.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (larpEnabled) "LARP · ${larpPreset.label.uppercase()}" else "SEDANG DIPUTAR",
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (larpEnabled) larpPreset.waveColor else SharedMupaColors.LogoCream.copy(alpha = 0.78f),
                    )
                    Text(
                        text = style.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = SharedMupaColors.TextSecondary,
                    )
                }
                IconButton(onClick = onToggleStyle) {
                    Icon(Icons.Rounded.Palette, contentDescription = "Gaya", tint = SharedMupaColors.LogoCream, modifier = Modifier.size(22.dp))
                }
            }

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
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SharedMupaColors.TextSecondary,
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
                                    color = if (active) SharedMupaColors.LogoCream else SharedMupaColors.LogoCream.copy(alpha = 0.42f),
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
                        cornerRadius = 26.dp,
                        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp)),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = SharedMupaColors.LogoCream,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artistName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = SharedMupaColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorit",
                            tint = if (isFavorite) preset.primary else SharedMupaColors.LogoCream,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                val dur = playback.durationMs.coerceAtLeast(1_000L)
                val prog = (playback.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(prog)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(if (larpEnabled) larpPreset.waveColor else trackAccent),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatMs(playback.positionMs), fontSize = 11.sp, color = SharedMupaColors.TextSecondary)
                        Text(formatMs(dur), fontSize = 11.sp, color = SharedMupaColors.TextSecondary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Acak",
                            tint = if (isShuffle) preset.primary else SharedMupaColors.LogoCream.copy(alpha = 0.72f),
                        )
                    }
                    IconButton(onClick = onSkipPrev, modifier = Modifier.size(50.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = SharedMupaColors.LogoCream, modifier = Modifier.size(34.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(SharedMupaColors.LogoCream)
                            .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Putar/Jeda",
                            tint = SharedMupaColors.LogoCharcoal,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(50.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = SharedMupaColors.LogoCream, modifier = Modifier.size(34.dp))
                    }
                    IconButton(onClick = onToggleRepeat) {
                        Icon(
                            if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Ulangi",
                            tint = if (repeatOne) preset.primary else SharedMupaColors.LogoCream.copy(alpha = 0.72f),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SharedPlayerChip(
                        icon = Icons.Rounded.Lyrics,
                        label = "Lirik",
                        active = showLyrics,
                        activeColor = preset.primary,
                        onClick = { showLyrics = !showLyrics },
                    )
                    SharedPlayerChip(
                        icon = Icons.Rounded.AutoAwesome,
                        label = "LARP",
                        active = larpEnabled,
                        activeColor = larpPreset.waveColor,
                        onClick = onToggleLarp,
                    )
                    SharedPlayerChip(
                        icon = Icons.Rounded.Tune,
                        label = if (isFullBleed) "Bleed" else "Aura",
                        active = isFullBleed,
                        activeColor = preset.primary,
                        onClick = onToggleStyle,
                    )
                }
            }
        }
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
                .background(preset.surface1)
                .border(1.dp, preset.primary.copy(alpha = 0.34f), RoundedCornerShape(26.dp))
                .clickable(enabled = false) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = manifest.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = SharedMupaColors.LogoCream,
            )
            Text(
                text = "v${platformAppVersion()} → ${manifest.tag}",
                style = MaterialTheme.typography.labelMedium,
                color = preset.primary,
            )
            manifest.changelog.take(4).forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.bodySmall,
                    color = SharedMupaColors.TextSecondary,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!manifest.forceUpdate) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(preset.surface2)
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    ) {
                        Text("Nanti", style = MaterialTheme.typography.labelLarge, color = SharedMupaColors.TextSecondary)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(preset.primary)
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
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = SharedMupaColors.LogoCharcoal,
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = SharedMupaColors.LogoCream)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SharedMupaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = SharedMupaColors.TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SharedTrackRow(
    track: SharedTrack,
    isActive: Boolean,
    preset: SharedThemePreset,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) preset.primary.copy(alpha = 0.14f) else preset.surface1.copy(alpha = 0.72f))
            .border(
                0.8.dp,
                if (isActive) preset.primary.copy(alpha = 0.35f) else SharedMupaColors.Hairline,
                RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SharedArtworkBox(artworkUrl = track.artworkUrl, title = track.title, size = 48.dp, cornerRadius = 12.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isActive) preset.primary else SharedMupaColors.LogoCream,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artistName,
                style = MaterialTheme.typography.bodySmall,
                color = SharedMupaColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = if (isActive) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = if (isActive) preset.primary else SharedMupaColors.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SharedCategoryTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    surface: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(surface.copy(alpha = 0.85f))
            .border(0.8.dp, SharedMupaColors.Hairline, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
        }
        Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = SharedMupaColors.LogoCream, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = SharedMupaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SharedSettingsCard(
    title: String,
    surface: Color,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(surface.copy(alpha = 0.86f))
            .border(0.8.dp, SharedMupaColors.Hairline, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = SharedMupaColors.TextSecondary,
        )
        content()
    }
}

@Composable
private fun SharedPlayerChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) activeColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, if (active) activeColor.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.10f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = if (active) activeColor else SharedMupaColors.LogoCream, modifier = Modifier.size(16.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (active) activeColor else SharedMupaColors.LogoCream)
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "$m:${if (s < 10) "0$s" else "$s"}"
}
