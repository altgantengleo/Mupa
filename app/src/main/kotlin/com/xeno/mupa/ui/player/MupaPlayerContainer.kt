package com.xeno.mupa.ui.player

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.audio.AutoEqHeadphoneEntry
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.performance.MupaAppLifecycle
import com.xeno.mupa.performance.MupaThermalGovernor
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Container terpadu Mini Player <-> Full Now Playing <-> Cinema (Fase 2S — S2):
 * - SATU composable cover (`MupaMorphingCoverLayer`, `testTag = "mupa_morphing_cover"`) yang posisi,
 *   ukuran (44dp -> lebar-48dp), radius (12dp -> 28dp), dan bayangannya di-lerp simetris oleh satu progres 0..1.
 * - Koreografi progres: isi mini memudar 0-25%; cover 0-100%; latar UD 0-70% (edge-to-edge + scrim status bar);
 *   header/judul/seekbar/kontrol masuk 35-100% bertahap (fade + 16dp slide).
 * - Saat Mini ciut (p == 0), NOL pointerInput/touch-blocker layar penuh -> scroll layar belakang 100% bebas.
 */
@Composable
fun MupaPlayerOverlayHost(
    playerState: MupaPlayerUiState,
    sheetState: MupaPlayerSheetState,
    stripArtistName: Boolean,
    bottomBarClearance: Dp,
    positionProvider: () -> Long,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSwipeSkipPrevious: () -> Unit = onSkipPrevious,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownloadCurrent: () -> Unit = {},
    onOpenOverlay: (PlayerOverlayPane) -> Unit,
    onCloseOverlay: () -> Unit,
    onOpenCinema: () -> Unit,
    onCloseCinema: () -> Unit,
    onRetryLyrics: () -> Unit = {},
    onSelectLyricsProvider: (String) -> Unit = {},
    onImportLyricsUri: (Uri) -> Unit = {},
    onAdjustLyricsOffset: (Long) -> Unit,
    onResetLyricsOffset: () -> Unit,
    onAutoSyncLyricsOffset: () -> Unit = {},
    onCycleSleepTimer: () -> Unit,
    onSetSleepTimerMinutes: (Int?) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onAdjustSleepTimer: (Int) -> Unit = {},
    onToggleSleepTimerPaused: () -> Unit = {},
    onCyclePlaybackSpeed: () -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onSetPlaybackPitch: (Float) -> Unit = {},
    onApplySpeedAndPitch: (Float, Float) -> Unit = { _, _ -> },
    onSubBassPunchChange: (Float) -> Unit = {},
    onVolumeBoostChange: (Int) -> Unit = {},
    onSelectEqPreset: (EqPreset) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onResetEq: () -> Unit,
    onTogglePerSongTuning: () -> Unit = {},
    onAutoEqQueryChange: (String) -> Unit = {},
    onApplyAutoEqEntry: (AutoEqHeadphoneEntry) -> Unit = {},
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
    onOptimizeQueueByBpm: () -> Unit = {},
    onToggleSmartPicker: () -> Unit = {},
    onClearManualQueue: () -> Unit = {},
    onOpenArtist: (Artist) -> Unit = {},
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot(),
    onStartSimilarRadio: (Track) -> Unit = {},
    swipeSensitivity: Int = 1,
    fullPlayerStyle: FullPlayerStyle = FullPlayerStyle.MUPA_AURA,
    onSelectFullPlayerStyle: (FullPlayerStyle) -> Unit = {},
    onToggleFullPlayerStyle: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val track = playerState.currentTrack ?: return
    val appearance = LocalMupaAppearance.current
    val density = LocalDensity.current
    val haptics = LocalMupaHaptics.current
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var trackTransitionDir by remember { mutableIntStateOf(1) }
    var lastObservedTrackId by remember { mutableStateOf(track.id) }
    var lastObservedIndex by remember { mutableIntStateOf(playerState.currentIndex) }
    if (track.id != lastObservedTrackId) {
        if (playerState.currentIndex != lastObservedIndex) {
            trackTransitionDir = if (playerState.currentIndex > lastObservedIndex) 1 else -1
        }
        lastObservedTrackId = track.id
        lastObservedIndex = playerState.currentIndex
    }

    var vinylOptimisticSkipHook by remember { mutableStateOf<((Int, () -> Unit) -> Boolean)?>(null) }

    val skipNextWithDir: () -> Unit = {
        trackTransitionDir = 1
        val handledByVinylGlide = vinylOptimisticSkipHook?.invoke(1, onSkipNext) == true
        if (!handledByVinylGlide) {
            onSkipNext()
        }
    }
    val skipPreviousWithDir: () -> Unit = {
        trackTransitionDir = -1
        onSkipPrevious()
    }
    val latestSkipNext by rememberUpdatedState(skipNextWithDir)
    val latestSkipPrev by rememberUpdatedState(skipPreviousWithDir)
    val latestRawSkipNext by rememberUpdatedState(onSkipNext)
    val latestSwipeSkipPrev by rememberUpdatedState(onSwipeSkipPrevious)

    PredictiveBackHandler(enabled = playerState.isCinemaMode || sheetState.isExpanded) { progressFlow ->
        val isDirectFullCollapse = !playerState.isCinemaMode && playerState.activeOverlay == PlayerOverlayPane.NONE
        try {
            progressFlow.collect { backEvent ->
                if (isDirectFullCollapse) {
                    sheetState.snapPredictiveBackProgress(backEvent.progress)
                }
            }
            when {
                playerState.isCinemaMode -> onCloseCinema()
                playerState.activeOverlay != PlayerOverlayPane.NONE -> onCloseOverlay()
                else -> sheetState.collapse()
            }
        } catch (_: CancellationException) {
            if (isDirectFullCollapse) {
                sheetState.expand()
            }
        }
    }

    var renderedSheetOverlay by remember { mutableStateOf(PlayerOverlayPane.NONE) }
    var sheetOverlayVisible by remember { mutableStateOf(false) }
    LaunchedEffect(playerState.activeOverlay) {
        val target = playerState.activeOverlay
        if (target == PlayerOverlayPane.QUEUE || target == PlayerOverlayPane.EQUALIZER) {
            renderedSheetOverlay = target
            withFrameNanos { }
            withFrameNanos { }
            sheetOverlayVisible = true
        } else {
            sheetOverlayVisible = false
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerMaxWidth = maxWidth
        val containerMaxHeight = maxHeight
        val isLandscapeLayout = containerMaxWidth > containerMaxHeight && containerMaxWidth >= 560.dp
        val fullWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val fullHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val miniHeightPx = with(density) { MupaPlayerSheetState.MiniPlayerHeight.toPx() }
        val bottomClearancePx = with(density) { bottomBarClearance.toPx() }
        val statusTopPx = with(density) { statusBarTopDp.toPx() }
        sheetState.travelDistancePx = (fullHeightPx - bottomClearancePx - miniHeightPx).coerceAtLeast(1f)

        val progressProvider = remember(sheetState) { { sheetState.progress } }
        val showFullLayer = sheetState.isVisible || playerState.isCinemaMode
        // Isi pemutar masih transparan sampai progres 35%, jadi disusun satu frame setelah latar
        // supaya frame pertama animasi tidak menanggung semuanya sekaligus.
        var fullContentReady by remember { mutableStateOf(showFullLayer && !sheetState.isCollapsed) }
        LaunchedEffect(showFullLayer) {
            if (showFullLayer) withFrameNanos { }
            fullContentReady = showFullLayer
        }
        val showInlineLyrics = playerState.activeOverlay == PlayerOverlayPane.LYRICS
        KeepScreenOnForLyrics(isReading = showInlineLyrics && showFullLayer && playerState.isPlaying)

        val miniCoverSizeDp = 44.dp
        val fullCoverSizeDp = if (isLandscapeLayout) {
            (containerMaxHeight - 268.dp).coerceIn(88.dp, 144.dp)
        } else {
            (containerMaxWidth - 48.dp).coerceIn(220.dp, 340.dp)
        }
        val defaultMiniX = with(density) { (20.dp + 10.dp).toPx() }
        val defaultMiniY = (fullHeightPx - bottomClearancePx - miniHeightPx + with(density) { 10.dp.toPx() }).coerceAtLeast(0f)
        val defaultFullX = ((fullWidthPx - with(density) { fullCoverSizeDp.toPx() }) / 2f).coerceAtLeast(0f)
        val defaultFullY = statusTopPx + with(density) { 104.dp.toPx() }

        var hostOriginX by remember(isLandscapeLayout, containerMaxWidth, containerMaxHeight) { mutableFloatStateOf(0f) }
        var hostOriginY by remember(isLandscapeLayout, containerMaxWidth, containerMaxHeight) { mutableFloatStateOf(0f) }
        var measuredMiniX by remember(isLandscapeLayout, containerMaxWidth, containerMaxHeight) { mutableFloatStateOf(Float.NaN) }
        var measuredMiniY by remember(isLandscapeLayout, containerMaxWidth, containerMaxHeight) { mutableFloatStateOf(Float.NaN) }
        var measuredFullX by remember(isLandscapeLayout, containerMaxWidth, containerMaxHeight) { mutableFloatStateOf(Float.NaN) }
        var measuredFullY by remember(isLandscapeLayout, containerMaxWidth, containerMaxHeight) { mutableFloatStateOf(Float.NaN) }
        val styleSelectorState = rememberMupaStyleSelectorState()
        val activeFullPlayerStyle = styleSelectorState.pendingCommittedStyle ?: fullPlayerStyle
        val latestActiveFullPlayerStyle by rememberUpdatedState(activeFullPlayerStyle)
        LaunchedEffect(fullPlayerStyle) {
            if (styleSelectorState.pendingCommittedStyle == fullPlayerStyle) {
                styleSelectorState.pendingCommittedStyle = null
            }
        }
        val isThermalSaver by MupaThermalGovernor.isThermalSaverActive.collectAsStateWithLifecycle()
        val isAppForeground by MupaAppLifecycle.isForeground.collectAsStateWithLifecycle()

        var miniSwipeDragPx by remember { mutableFloatStateOf(0f) }
        val animatedMiniSwipePx by animateFloatAsState(
            targetValue = miniSwipeDragPx,
            animationSpec = MupaMotion.standardTween(160),
            label = "miniSwipeOffset",
        )
        val isCinemaModeLatest by rememberUpdatedState(playerState.isCinemaMode)
        val miniGestureModifier = buildMiniPlayerGestureModifier(
            sheetState = sheetState,
            fullHeightPx = fullHeightPx,
            haptics = haptics,
            miniDeadZonePx = with(density) { 12.dp.toPx() },
            miniSkipThresholdPx = with(density) { 46.dp.toPx() },
            miniMaxOffsetPx = with(density) { 58.dp.toPx() },
            isCinemaModeProvider = { isCinemaModeLatest },
            miniSwipeDragProvider = { miniSwipeDragPx },
            onMiniSwipeDragChange = { miniSwipeDragPx = it },
            onSkipNext = { latestSkipNext() },
            onSkipPrev = { latestSkipPrev() },
        )

        val safeMinDownDragPx = with(density) {
            when (swipeSensitivity) {
                0 -> 42.dp.toPx()
                2 -> 14.dp.toPx()
                else -> 28.dp.toPx()
            }
        }
        val collapseVelocityThreshold = when (swipeSensitivity) {
            0 -> 1250f
            2 -> 620f
            else -> 950f
        }
        val stayExpandedThreshold = when (swipeSensitivity) {
            0 -> 0.55f
            2 -> 0.78f
            else -> 0.65f
        }
        val topHeaderSafeZonePx = statusTopPx + with(density) { 108.dp.toPx() }
        val fullDragDownModifier = buildFullPlayerDragDownModifier(
            sheetState = sheetState,
            fullHeightPx = fullHeightPx,
            topHeaderSafeZonePx = topHeaderSafeZonePx,
            safeMinDownDragPx = safeMinDownDragPx,
            collapseVelocityThreshold = collapseVelocityThreshold,
            stayExpandedThreshold = stayExpandedThreshold,
            sheetOverlayVisible = sheetOverlayVisible,
            isCinemaMode = playerState.isCinemaMode,
            showInlineLyrics = showInlineLyrics,
            swipeSensitivity = swipeSensitivity,
            styleSelectorVisibleProvider = { styleSelectorState.isVisible },
        )

        val fullCoverSizePx = with(density) { fullCoverSizeDp.toPx() }.coerceAtLeast(1f)
        val coverScope = rememberCoroutineScope()
        val fullCoverDragAnim = remember { Animatable(0f) }
        var swipeReleaseStartProgress by remember { mutableFloatStateOf(0f) }
        val coverSwipeDeadZonePx = with(density) { 8.dp.toPx() }
        val coverSkipThresholdPx = with(density) { 42.dp.toPx() }
        val coverCardGapPx = with(density) { 18.dp.toPx() }
        val coverSlideStridePx = fullCoverSizePx + coverCardGapPx
        val coverMaxDragPx = (coverSlideStridePx * 0.92f).coerceAtLeast(with(density) { 200.dp.toPx() })

        val nextPreviewTrack = remember(playerState.queue, playerState.currentIndex, playerState.repeatMode) {
            val q = playerState.queue
            val idx = playerState.currentIndex
            when {
                q.size <= 1 -> null
                idx + 1 in q.indices -> q[idx + 1]
                playerState.repeatMode == RepeatMode.ALL -> q.firstOrNull()
                else -> null
            }
        }
        val prevPreviewTrack = remember(playerState.queue, playerState.currentIndex, playerState.repeatMode) {
            val q = playerState.queue
            val idx = playerState.currentIndex
            when {
                q.size <= 1 -> null
                idx - 1 in q.indices -> q[idx - 1]
                playerState.repeatMode == RepeatMode.ALL -> q.lastOrNull()
                else -> null
            }
        }
        val latestNextPreview by rememberUpdatedState(nextPreviewTrack)
        val latestPrevPreview by rememberUpdatedState(prevPreviewTrack)
        val latestTrack by rememberUpdatedState(track)
        val latestTrackArtUrl by rememberUpdatedState(track.artworkUrl)
        val latestPlayerIsPlaying by rememberUpdatedState(playerState.isPlaying)
        val latestPlayerDurationMs by rememberUpdatedState(playerState.durationMs)
        val latestPlayerProgressFraction by rememberUpdatedState(playerState.progressFraction)
        val latestOnSeekTo by rememberUpdatedState(onSeekTo)
        var gestureZoneOffsetX by remember { mutableFloatStateOf(0f) }
        var gestureZoneOffsetY by remember { mutableFloatStateOf(0f) }
        val vinylDiscAngle = remember { mutableFloatStateOf(0f) }
        var vinylCollapseStartDeg by remember { mutableFloatStateOf(0f) }
        val vinylCarouselState = remember(coverScope) { MupaVinylCarouselState(coverScope) }
        vinylCarouselState.syncQueue(
            currentTrack = track,
            prevTrack = prevPreviewTrack,
            nextTrack = nextPreviewTrack,
            dirHint = trackTransitionDir,
        )
        LaunchedEffect(sheetState.isSettledExpanded, sheetState.isCollapsed) {
            if (sheetState.isCollapsed) {
                vinylDiscAngle.floatValue = 0f
                vinylCollapseStartDeg = 0f
                vinylCarouselState.snapReset()
            } else if (!sheetState.isSettledExpanded) {
                val rawDeg = ((vinylDiscAngle.floatValue % 360f) + 360f) % 360f
                vinylCollapseStartDeg = if (rawDeg > 180f) rawDeg - 360f else rawDeg
            }
        }

        val coverContext = LocalContext.current
        val coverSilkyEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
        var settledCoverTrack by remember { mutableStateOf(track) }
        var incomingCoverTrack by remember { mutableStateOf<Track?>(null) }
        var incomingCoverReady by remember { mutableStateOf(false) }
        var pendingCoverStartProgress by remember { mutableFloatStateOf(0f) }
        var pendingCoverReleaseVelocity by remember { mutableFloatStateOf(0f) }
        var carouselHandoffToken by remember { mutableIntStateOf(0) }
        val coverCarouselAnim = remember { Animatable(1f) }

        LaunchedEffect(nextPreviewTrack?.id, prevPreviewTrack?.id, sheetState.isExpanded) {
            if (!sheetState.isExpanded) return@LaunchedEffect
            val loader = SingletonImageLoader.get(coverContext)
            listOfNotNull(nextPreviewTrack, prevPreviewTrack).forEach { neighbor ->
                val art = neighbor.artworkUrl
                if (!art.isNullOrBlank()) {
                    val dataModel: Any = if (art.startsWith("/")) File(art) else art
                    val cacheKey = "mupa_cover_${neighbor.id}"
                    if (loader.memoryCache?.get(MemoryCache.Key(cacheKey)) == null) {
                        loader.enqueue(
                            ImageRequest.Builder(coverContext)
                                .data(dataModel)
                                .size(768)
                                .memoryCacheKey(cacheKey)
                                .build(),
                        )
                    }
                }
            }
        }

        SideEffect {
            vinylOptimisticSkipHook = { dir, executeSkip ->
                val isPortraitVinylNow = latestActiveFullPlayerStyle == FullPlayerStyle.VINYL_TURNTABLE && !isLandscapeLayout
                val targetNeighbor = latestNextPreview
                if (isPortraitVinylNow && sheetState.isExpanded && !styleSelectorState.isVisible && dir > 0 && targetNeighbor != null) {
                    vinylCarouselState.triggerOptimisticSkip(
                        dir = 1,
                        expectedTrackId = targetNeighbor.id,
                        leadInDelayMs = 0L,
                        glideOmega = 18f,
                        onSettledSkip = executeSkip,
                    )
                    true
                } else {
                    false
                }
            }
        }

        val fullCoverGestureModifier = buildFullCoverGestureModifier(
            sheetState = sheetState,
            density = density,
            haptics = haptics,
            coverScope = coverScope,
            styleSelectorState = styleSelectorState,
            vinylCarouselState = vinylCarouselState,
            fullCoverDragAnim = fullCoverDragAnim,
            coverCarouselAnim = coverCarouselAnim,
            fullWidthPx = fullWidthPx,
            fullHeightPx = fullHeightPx,
            statusTopPx = statusTopPx,
            fullCoverSizePx = fullCoverSizePx,
            coverSlideStridePx = coverSlideStridePx,
            coverMaxDragPx = coverMaxDragPx,
            coverSwipeDeadZonePx = coverSwipeDeadZonePx,
            coverSkipThresholdPx = coverSkipThresholdPx,
            safeMinDownDragPx = safeMinDownDragPx,
            collapseVelocityThreshold = collapseVelocityThreshold,
            stayExpandedThreshold = stayExpandedThreshold,
            isLandscapeLayout = isLandscapeLayout,
            sheetOverlayVisible = sheetOverlayVisible,
            isCinemaMode = playerState.isCinemaMode,
            showInlineLyrics = showInlineLyrics,
            swipeSensitivity = swipeSensitivity,
            hostOriginXProvider = { hostOriginX },
            hostOriginYProvider = { hostOriginY },
            gestureZoneOffsetXProvider = { gestureZoneOffsetX },
            gestureZoneOffsetYProvider = { gestureZoneOffsetY },
            onGestureZoneOffset = { gx, gy ->
                gestureZoneOffsetX = gx
                gestureZoneOffsetY = gy
            },
            activeFullPlayerStyleProvider = { latestActiveFullPlayerStyle },
            nextPreviewProvider = { latestNextPreview },
            prevPreviewProvider = { latestPrevPreview },
            trackArtUrlProvider = { latestTrackArtUrl },
            playerIsPlayingProvider = { latestPlayerIsPlaying },
            playerDurationMsProvider = { latestPlayerDurationMs },
            playerProgressFractionProvider = { latestPlayerProgressFraction },
            hasIncomingCoverProvider = { incomingCoverTrack != null },
            onSetTransitionDir = { trackTransitionDir = it },
            onStartCarouselHandoff = { releaseP, releaseVel, preview ->
                pendingCoverStartProgress = releaseP
                pendingCoverReleaseVelocity = releaseVel
                incomingCoverTrack = preview
                incomingCoverReady = true
                carouselHandoffToken++
            },
            onSetFallbackSwipeStart = { releaseP, releaseVel ->
                swipeReleaseStartProgress = releaseP
                pendingCoverReleaseVelocity = releaseVel
            },
            onRawSkipNext = { latestRawSkipNext() },
            onRawSkipPrev = { latestSwipeSkipPrev() },
            onSeekTo = { latestOnSeekTo(it) },
        )

        val coverLyricsAlpha by animateFloatAsState(
            targetValue = if (showInlineLyrics && sheetState.isExpanded && !isLandscapeLayout) 0f else 1f,
            animationSpec = MupaMotion.standardTween(220),
            label = "singleCoverLyricsFade",
        )
        val isFullBleedMode = activeFullPlayerStyle == FullPlayerStyle.FULL_BLEED
        val isVinylMode = activeFullPlayerStyle == FullPlayerStyle.VINYL_TURNTABLE
        val isPortraitVinylMode = isVinylMode && !isLandscapeLayout
        val bleedContext = LocalContext.current
        val bleedArtUrl = track.artworkUrl
        var ambientBleedBitmap by remember { mutableStateOf<Bitmap?>(null) }
        val shouldPrepareBleedBitmap = isFullBleedMode || styleSelectorState.isVisible
        LaunchedEffect(bleedArtUrl, shouldPrepareBleedBitmap, isAppForeground) {
            if (!isAppForeground) {
                ambientBleedBitmap = null
                return@LaunchedEffect
            }
            if (!shouldPrepareBleedBitmap || bleedArtUrl.isNullOrBlank()) {
                if (bleedArtUrl.isNullOrBlank()) ambientBleedBitmap = null
                return@LaunchedEffect
            }
            val computed = withContext(Dispatchers.IO) {
                runSuspendCatching {
                    val model: Any = if (bleedArtUrl.startsWith("/")) File(bleedArtUrl) else bleedArtUrl
                    val loader = SingletonImageLoader.get(bleedContext)
                    val req = ImageRequest.Builder(bleedContext)
                        .data(model)
                        .size(96)
                        .allowHardware(false)
                        .build()
                    val raw = loader.execute(req).image?.toBitmap() ?: return@runSuspendCatching null
                    fastBoxBlurOnce(raw, radius = 9)
                }.getOrNull()
            }
            if (computed != null) {
                ambientBleedBitmap = computed
            }
        }

        val quinticBottomEraseMask = remember {
            val stops = Array(15) { idx ->
                when (idx) {
                    0 -> 0.0f to Color.Transparent
                    1 -> 0.46f to Color.Transparent
                    14 -> 1.0f to Color.Black
                    else -> {
                        val t = (idx - 1) / 12f
                        val pos = 0.46f + t * 0.40f
                        val eased = t * t * t * (t * (t * 6f - 15f) + 10f)
                        pos to Color.Black.copy(alpha = eased.coerceIn(0f, 1f))
                    }
                }
            }
            Brush.verticalGradient(colorStops = stops)
        }
        val quinticRightEraseMask = remember {
            val stops = Array(15) { idx ->
                when (idx) {
                    0 -> 0.0f to Color.Transparent
                    1 -> 0.42f to Color.Transparent
                    14 -> 1.0f to Color.Black
                    else -> {
                        val t = (idx - 1) / 12f
                        val pos = 0.42f + t * 0.52f
                        val eased = t * t * t * (t * (t * 6f - 15f) + 10f)
                        pos to Color.Black.copy(alpha = eased.coerceIn(0f, 1f))
                    }
                }
            }
            Brush.horizontalGradient(colorStops = stops)
        }

        var topMenuOpen by remember { mutableStateOf(false) }
        var showSongDnaSheet by remember { mutableStateOf(false) }
        var showLyricsSourcesSheet by remember { mutableStateOf(false) }
        var showLyricsTranslation by remember(track.id) { mutableStateOf(false) }
        var showLyricsRomaji by remember(track.id) { mutableStateOf(false) }
        var showSleepTimerSheet by remember { mutableStateOf(false) }
        LaunchedEffect(showInlineLyrics) {
            if (!showInlineLyrics) showLyricsSourcesSheet = false
        }
        LaunchedEffect(sheetState.isExpanded) {
            if (!sheetState.isExpanded) {
                topMenuOpen = false
                showSleepTimerSheet = false
                showSongDnaSheet = false
                sheetOverlayVisible = false
                onCloseOverlay()
                styleSelectorState.snapReset()
            }
        }
        BackHandler(enabled = topMenuOpen) {
            topMenuOpen = false
        }

        if (showSleepTimerSheet) {
            MupaSleepTimerProSheet(
                playerState = playerState,
                onSelectMinutes = onSetSleepTimerMinutes,
                onEndOfTrack = {
                    onSetSleepTimerEndOfTrack()
                    showSleepTimerSheet = false
                },
                onAdjustSeconds = onAdjustSleepTimer,
                onTogglePaused = onToggleSleepTimerPaused,
                onDismiss = { showSleepTimerSheet = false },
            )
        }

        val isBleedMorphActive = isFullBleedMode && !settledCoverTrack.artworkUrl.isNullOrBlank()
        val bleedTargetW = if (isLandscapeLayout) {
            (fullWidthPx * 0.58f).coerceAtLeast(fullHeightPx * 0.92f).coerceAtMost(fullWidthPx * 0.66f).coerceAtLeast(1f)
        } else {
            fullWidthPx
        }
        val bleedTargetH = if (isLandscapeLayout) {
            fullHeightPx
        } else {
            (fullHeightPx * 0.70f).coerceAtLeast(fullWidthPx).coerceAtLeast(1f)
        }
        val coverPlayBreath by animateFloatAsState(
            targetValue = when {
                !sheetState.isExpanded -> 1f
                isBleedMorphActive -> if (playerState.isPlaying) 1.035f else 1.0f
                else -> if (playerState.isPlaying) 1f else 0.95f
            },
            animationSpec = MupaMotion.emphasizedTween(300),
            label = "singleCoverBreath",
        )

        LaunchedEffect(sheetState.isExpanded) {
            settledCoverTrack = track
            incomingCoverTrack = null
            incomingCoverReady = false
            swipeReleaseStartProgress = 0f
            pendingCoverStartProgress = 0f
            fullCoverDragAnim.snapTo(0f)
            coverCarouselAnim.snapTo(1f)
        }

        LaunchedEffect(activeFullPlayerStyle) {
            settledCoverTrack = track
            incomingCoverTrack = null
            incomingCoverReady = false
            swipeReleaseStartProgress = 0f
            pendingCoverStartProgress = 0f
            fullCoverDragAnim.snapTo(0f)
            coverCarouselAnim.snapTo(1f)
        }

        LaunchedEffect(track.id, track.artworkUrl, isFullBleedMode, isPortraitVinylMode, isLandscapeLayout) {
            if (!sheetState.isExpanded || (isFullBleedMode && isLandscapeLayout)) {
                settledCoverTrack = track
                incomingCoverTrack = null
                incomingCoverReady = false
                swipeReleaseStartProgress = 0f
                pendingCoverStartProgress = 0f
                pendingCoverReleaseVelocity = 0f
                coverCarouselAnim.snapTo(1f)
                vinylCarouselState.snapReset()
                return@LaunchedEffect
            }
            if (isPortraitVinylMode) {
                if (track.id != settledCoverTrack.id || track.artworkUrl != settledCoverTrack.artworkUrl) {
                    settledCoverTrack = track
                }
                incomingCoverTrack = null
                incomingCoverReady = false
                coverCarouselAnim.snapTo(1f)
                return@LaunchedEffect
            }
            val activeIncoming = incomingCoverTrack
            if (activeIncoming != null && activeIncoming.id == track.id) {
                incomingCoverTrack = track
            } else if (track.id == settledCoverTrack.id && track.artworkUrl == settledCoverTrack.artworkUrl) {
                settledCoverTrack = track
                incomingCoverTrack = null
                incomingCoverReady = false
                fullCoverDragAnim.snapTo(0f)
                coverCarouselAnim.snapTo(1f)
            } else {
                if (activeIncoming != null && activeIncoming.id != track.id && coverCarouselAnim.value > 0.30f) {
                    settledCoverTrack = activeIncoming
                }
                val startP = swipeReleaseStartProgress
                swipeReleaseStartProgress = 0f
                pendingCoverStartProgress = startP
                fullCoverDragAnim.snapTo(0f)
                coverCarouselAnim.snapTo(startP)
                incomingCoverTrack = track
                incomingCoverReady = true
                carouselHandoffToken++
            }
        }

        LaunchedEffect(carouselHandoffToken) {
            val target = incomingCoverTrack
            if (target != null && incomingCoverReady && sheetState.isExpanded) {
                val startP = pendingCoverStartProgress.coerceIn(0f, 0.92f)
                val releaseVel = pendingCoverReleaseVelocity
                pendingCoverStartProgress = 0f
                pendingCoverReleaseVelocity = 0f
                fullCoverDragAnim.snapTo(0f)
                if (abs(coverCarouselAnim.value - startP) > 0.01f) {
                    coverCarouselAnim.snapTo(startP)
                }
                if (releaseVel > 0.05f) {
                    coverCarouselAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.96f, stiffness = 420f),
                        initialVelocity = releaseVel,
                    )
                } else {
                    coverCarouselAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 320, easing = coverSilkyEase),
                    )
                }
                settledCoverTrack = latestTrack
                incomingCoverTrack = null
                incomingCoverReady = false
                fullCoverDragAnim.snapTo(0f)
                coverCarouselAnim.snapTo(1f)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    hostOriginX = pos.x
                    hostOriginY = pos.y
                },
        ) {
            MupaStyleSelectorBackdrop(
                selectorState = styleSelectorState,
                accentColor = appearance.effectiveUltraDynamicPalette.glow1,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .mupaStyleSelectorLivePlayerLayer(styleSelectorState),
            ) {
                if (showFullLayer) {
                    MupaFullPlayerBackdropLayer(
                        track = track,
                        settledCoverTrack = settledCoverTrack,
                        playerState = playerState,
                        sheetState = sheetState,
                        appearance = appearance,
                        isThermalSaver = isThermalSaver,
                        isFullBleedMode = isFullBleedMode,
                        isPortraitVinylMode = isPortraitVinylMode,
                        isLandscapeLayout = isLandscapeLayout,
                        showInlineLyrics = showInlineLyrics,
                        statusBarTopDp = statusBarTopDp,
                        trackTransitionDir = trackTransitionDir,
                        vinylCarouselState = vinylCarouselState,
                        prevPreviewTrack = prevPreviewTrack,
                        nextPreviewTrack = nextPreviewTrack,
                        vinylDiscAngle = vinylDiscAngle,
                        coverLyricsAlpha = coverLyricsAlpha,
                        ambientBleedBitmap = ambientBleedBitmap,
                        fullCoverDragAnim = fullCoverDragAnim,
                        progressProvider = progressProvider,
                        fullDragDownModifier = fullDragDownModifier,
                    )
                }

                if (!sheetState.isSettledExpanded) {
                    MiniPlayerBar(
                        track = track,
                        stripArtistName = stripArtistName,
                        isPlaying = playerState.showsPause,
                        isBuffering = playerState.showsBuffering && playerState.showsPause,
                        streamIssue = playerState.streamIssue,
                        progressFraction = playerState.progressFraction,
                        showArtwork = false,
                        swipeContentOffsetPx = animatedMiniSwipePx,
                        trackTransitionDir = trackTransitionDir,
                        onArtworkSlotPositioned = { rootX, rootY ->
                            measuredMiniX = rootX - hostOriginX
                            measuredMiniY = rootY - hostOriginY
                        },
                        onExpand = { sheetState.expand() },
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = skipNextWithDir,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .displayCutoutPadding()
                            .padding(start = 14.dp, end = 14.dp, bottom = bottomBarClearance)
                            .fillMaxWidth()
                            .height(MupaPlayerSheetState.MiniPlayerHeight)
                            .then(miniGestureModifier)
                            .graphicsLayer {
                                val miniP = MupaPlayerMorphMath.miniContentAlpha(progressProvider())
                                alpha = miniP * miniP * (3f - 2f * miniP)
                            },
                    )
                }

                if (!playerState.isCinemaMode && !sheetOverlayVisible) {
                    MupaMorphingCoverLayer(
                        coverContext = coverContext,
                        density = density,
                        playerState = playerState,
                        sheetState = sheetState,
                        appearance = appearance,
                        settledCoverTrack = settledCoverTrack,
                        incomingCoverTrack = incomingCoverTrack,
                        incomingCoverReady = incomingCoverReady,
                        onIncomingCoverReady = { incomingCoverReady = true },
                        nextPreviewTrack = nextPreviewTrack,
                        prevPreviewTrack = prevPreviewTrack,
                        trackTransitionDir = trackTransitionDir,
                        miniCoverSizeDp = miniCoverSizeDp,
                        fullCoverSizeDp = fullCoverSizeDp,
                        fullWidthPx = fullWidthPx,
                        fullHeightPx = fullHeightPx,
                        statusTopPx = statusTopPx,
                        defaultMiniX = defaultMiniX,
                        defaultMiniY = defaultMiniY,
                        defaultFullX = defaultFullX,
                        defaultFullY = defaultFullY,
                        measuredMiniX = measuredMiniX,
                        measuredMiniY = measuredMiniY,
                        measuredFullX = measuredFullX,
                        measuredFullY = measuredFullY,
                        bleedTargetW = bleedTargetW,
                        bleedTargetH = bleedTargetH,
                        coverCardGapPx = coverCardGapPx,
                        coverLyricsAlpha = coverLyricsAlpha,
                        coverPlayBreath = coverPlayBreath,
                        isBleedMorphActive = isBleedMorphActive,
                        isVinylMode = isVinylMode,
                        isPortraitVinylMode = isPortraitVinylMode,
                        isLandscapeLayout = isLandscapeLayout,
                        showInlineLyrics = showInlineLyrics,
                        isThermalSaver = isThermalSaver,
                        isAppForeground = isAppForeground,
                        vinylCarouselState = vinylCarouselState,
                        vinylDiscAngle = vinylDiscAngle,
                        vinylCollapseStartDeg = vinylCollapseStartDeg,
                        fullCoverDragAnim = fullCoverDragAnim,
                        coverCarouselAnim = coverCarouselAnim,
                        quinticBottomEraseMask = quinticBottomEraseMask,
                        quinticRightEraseMask = quinticRightEraseMask,
                        progressProvider = progressProvider,
                    )
                }

                if (showFullLayer) {
                    MupaFullPlayerScrimsLayer(
                        track = track,
                        appearance = appearance,
                        isFullBleedMode = isFullBleedMode,
                        isLandscapeLayout = isLandscapeLayout,
                        statusBarTopDp = statusBarTopDp,
                        progressProvider = progressProvider,
                    )
                }

                if (showFullLayer && fullContentReady) {
                    FullNowPlayingContent(
                        track = track,
                        stripArtistName = stripArtistName,
                        playerState = playerState,
                        progressProvider = progressProvider,
                        positionProvider = positionProvider,
                        maxWidthDp = containerMaxWidth,
                        maxHeightDp = containerMaxHeight,
                        renderEmbeddedCover = false,
                        onCoverSlotPositioned = { rootX, rootY ->
                            if (!styleSelectorState.isVisible) {
                                measuredFullX = rootX - hostOriginX
                                measuredFullY = rootY - hostOriginY
                            }
                        },
                        onCollapse = { sheetState.collapse() },
                        onTogglePlayPause = onTogglePlayPause,
                        onSeekTo = onSeekTo,
                        onSkipNext = skipNextWithDir,
                        onSkipPrevious = skipPreviousWithDir,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleFavorite = onToggleFavorite,
                        onToggleDownloadCurrent = onToggleDownloadCurrent,
                        onToggleLyrics = { onOpenOverlay(PlayerOverlayPane.LYRICS) },
                        onRetryLyrics = onRetryLyrics,
                        onSelectLyricsProvider = onSelectLyricsProvider,
                        onImportLyricsUri = onImportLyricsUri,
                        onOpenQueue = { onOpenOverlay(PlayerOverlayPane.QUEUE) },
                        onOpenEqualizer = { onOpenOverlay(PlayerOverlayPane.EQUALIZER) },
                        onOpenCinema = onOpenCinema,
                        onAdjustLyricsOffset = onAdjustLyricsOffset,
                        onResetLyricsOffset = onResetLyricsOffset,
                        onAutoSyncLyricsOffset = onAutoSyncLyricsOffset,
                        onCycleSleepTimer = onCycleSleepTimer,
                        onCyclePlaybackSpeed = onCyclePlaybackSpeed,
                        onOpenArtist = { artist ->
                            sheetState.collapse()
                            onOpenArtist(artist)
                        },
                        trackTransitionDir = trackTransitionDir,
                        fullPlayerStyle = activeFullPlayerStyle,
                        onToggleFullPlayerStyle = onToggleFullPlayerStyle,
                        onLongPressCover = {
                            coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                            haptics.confirm()
                            styleSelectorState.open(activeFullPlayerStyle)
                        },
                        bleedSwipeModifier = if (sheetState.isExpanded && !styleSelectorState.isVisible && (!showInlineLyrics || isLandscapeLayout)) {
                            fullCoverGestureModifier
                        } else {
                            Modifier
                        },
                        showLyricsSourcesSheet = showLyricsSourcesSheet,
                        onOpenLyricsSourcesSheet = { showLyricsSourcesSheet = true },
                        onDismissLyricsSourcesSheet = { showLyricsSourcesSheet = false },
                        showLyricsTranslation = showLyricsTranslation,
                        onToggleLyricsTranslation = { showLyricsTranslation = !showLyricsTranslation },
                        showLyricsRomaji = showLyricsRomaji,
                        onToggleLyricsRomaji = { showLyricsRomaji = !showLyricsRomaji },
                        onOpenTopMenu = { topMenuOpen = !topMenuOpen },
                        modifier = Modifier
                            .fillMaxSize()
                            .then(fullDragDownModifier),
                    )

                    if (isPortraitVinylMode && !showInlineLyrics && !playerState.isCinemaMode && !sheetOverlayVisible) {
                        MupaVinylTonearmLiveHost(
                            isPlaying = playerState.isPlaying,
                            fallbackProgressFraction = playerState.progressFraction,
                            fallbackDurationMs = playerState.durationMs,
                            trackKey = track.id,
                            accentColor = appearance.effectiveUltraDynamicPalette.glow1,
                            statusBarTopDp = statusBarTopDp,
                            carouselState = vinylCarouselState,
                            morphProgressProvider = progressProvider,
                            onSeekTo = onSeekTo,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = coverLyricsAlpha
                                },
                        )
                    }
                }
            }

            MupaPlayerModalOverlays(
                track = track,
                stripArtistName = stripArtistName,
                playerState = playerState,
                sheetState = sheetState,
                styleSelectorState = styleSelectorState,
                activeFullPlayerStyle = activeFullPlayerStyle,
                isLandscapeLayout = isLandscapeLayout,
                showInlineLyrics = showInlineLyrics,
                topMenuOpen = topMenuOpen,
                showSongDnaSheet = showSongDnaSheet,
                sheetOverlayVisible = sheetOverlayVisible,
                renderedSheetOverlay = renderedSheetOverlay,
                containerMaxWidth = containerMaxWidth,
                containerMaxHeight = containerMaxHeight,
                statusBarTopDp = statusBarTopDp,
                ambientBleedBitmap = ambientBleedBitmap,
                quinticBottomEraseMask = quinticBottomEraseMask,
                quinticRightEraseMask = quinticRightEraseMask,
                listeningStats = listeningStats,
                positionProvider = positionProvider,
                onDismissTopMenu = { topMenuOpen = false },
                onOpenStyleSelector = {
                    coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                    haptics.confirm()
                    styleSelectorState.open(activeFullPlayerStyle)
                },
                onOpenSleepTimerSheet = { showSleepTimerSheet = true },
                onOpenEqualizer = { onOpenOverlay(PlayerOverlayPane.EQUALIZER) },
                onToggleDownloadCurrent = onToggleDownloadCurrent,
                onOpenLyricsSourcesSheet = { showLyricsSourcesSheet = true },
                onOpenSongDnaSheet = { showSongDnaSheet = true },
                onDismissSongDnaSheet = { showSongDnaSheet = false },
                onStartSimilarRadio = onStartSimilarRadio,
                onSelectFullPlayerStyle = onSelectFullPlayerStyle,
                onOpenCinema = onOpenCinema,
                onCloseCinema = onCloseCinema,
                onCloseOverlay = onCloseOverlay,
                onTogglePlayPause = onTogglePlayPause,
                onSeekTo = onSeekTo,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                onOptimizeQueueByBpm = onOptimizeQueueByBpm,
                onToggleSmartPicker = onToggleSmartPicker,
                onClearManualQueue = onClearManualQueue,
                onSelectQueueIndex = onSelectQueueIndex,
                onMoveQueueItem = onMoveQueueItem,
                onRemoveQueueItem = onRemoveQueueItem,
                onClearUpcomingQueue = onClearUpcomingQueue,
                onSelectEqPreset = onSelectEqPreset,
                onEqBandChange = onEqBandChange,
                onResetEq = onResetEq,
                onSubBassPunchChange = onSubBassPunchChange,
                onVolumeBoostChange = onVolumeBoostChange,
                onSetPlaybackSpeed = onSetPlaybackSpeed,
                onSetPlaybackPitch = onSetPlaybackPitch,
                onApplySpeedAndPitch = onApplySpeedAndPitch,
                onTogglePerSongTuning = onTogglePerSongTuning,
                onAutoEqQueryChange = onAutoEqQueryChange,
                onApplyAutoEqEntry = onApplyAutoEqEntry,
            )
        }
    }
}
