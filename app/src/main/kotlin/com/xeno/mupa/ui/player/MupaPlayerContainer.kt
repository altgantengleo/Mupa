package com.xeno.mupa.ui.player

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaKineticFavoriteButton
import com.xeno.mupa.core.designsystem.component.MupaGlassSurface
import com.xeno.mupa.core.designsystem.component.UltraDynamicBackground
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Container terpadu Mini Player <-> Full Now Playing <-> Cinema (Fase 2S — S2):
 * - SATU composable cover (MupaArtworkBox dengan crossfade=false & shared memoryCacheKey) yang
 *   posisi, ukuran (44dp -> lebar-48dp), radius (12dp -> 28dp), dan bayangannya di-lerp simetris
 *   oleh satu progres 0..1 (buka 520 ms, tutup 440 ms, cubic-bezier(0.2, 0, 0, 1)).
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
    onImportLyricsUri: (android.net.Uri) -> Unit = {},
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
    onSelectEqPreset: (com.xeno.mupa.playback.eq.EqPreset) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onResetEq: () -> Unit,
    onTogglePerSongTuning: () -> Unit = {},
    onAutoEqQueryChange: (String) -> Unit = {},
    onApplyAutoEqEntry: (com.xeno.mupa.data.audio.AutoEqHeadphoneEntry) -> Unit = {},
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
    onOptimizeQueueByBpm: () -> Unit = {},
    onToggleSmartPicker: () -> Unit = {},
    onClearManualQueue: () -> Unit = {},
    onOpenArtist: (com.xeno.mupa.core.model.Artist) -> Unit = {},
    listeningStats: com.xeno.mupa.data.stats.ListeningStatsSnapshot = com.xeno.mupa.data.stats.ListeningStatsSnapshot(),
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

    // Arah perpindahan lagu (+1 = berikutnya / geser kiri, -1 = sebelumnya / geser kanan)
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

    var vinylOptimisticSkipHook by remember { mutableStateOf<((Int) -> Unit)?>(null) }

    val skipNextWithDir: () -> Unit = {
        trackTransitionDir = 1
        onSkipNext()
        vinylOptimisticSkipHook?.invoke(1)
    }
    val skipPreviousWithDir: () -> Unit = {
        trackTransitionDir = -1
        onSkipPrevious()
        vinylOptimisticSkipHook?.invoke(-1)
    }
    val latestSkipNext by rememberUpdatedState(skipNextWithDir)
    val latestSkipPrev by rememberUpdatedState(skipPreviousWithDir)
    val latestRawSkipNext by rememberUpdatedState(onSkipNext)
    val latestRawSkipPrev by rememberUpdatedState(onSkipPrevious)

    // v5.5.0 Native Predictive Back (Android 14–16 / HyperOS 3.0):
    // Geser tepi layar meluncurkan Full Player mengikuti jari secara real-time, lalu tutup mulus saat dilepas!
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

    // 2-frame pre-mount warm-up untuk sheet berat (Queue / EQ)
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
        val showInlineLyrics = playerState.activeOverlay == PlayerOverlayPane.LYRICS

        // Koordinat slot cover mini & full (diukur langsung agar 0.0px jump pada layar apa pun!)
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
        val isThermalSaver by com.xeno.mupa.performance.MupaThermalGovernor.isThermalSaverActive.collectAsStateWithLifecycle()
        val isAppForeground by com.xeno.mupa.performance.MupaAppLifecycle.isForeground.collectAsStateWithLifecycle()

        var miniSwipeDragPx by remember { mutableFloatStateOf(0f) }
        val animatedMiniSwipePx by animateFloatAsState(
            targetValue = miniSwipeDragPx,
            animationSpec = MupaMotion.standardTween(160),
            label = "miniSwipeOffset",
        )
        val miniDeadZonePx = with(density) { 12.dp.toPx() }
        val miniSkipThresholdPx = with(density) { 46.dp.toPx() }
        val miniMaxOffsetPx = with(density) { 58.dp.toPx() }

        // Gestur Mini Player dengan dead zone 12dp + kunci arah:
        // - Geser kiri/kanan -> Next / Prev lagu
        // - Geser naik -> langsung buka Full Now Playing
        val miniGestureModifier = Modifier.pointerInput(sheetState, fullHeightPx) {
            val velocityTracker = VelocityTracker()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (sheetState.progress >= 0.5f || playerState.isCinemaMode) return@awaitEachGesture
                val startX = down.position.x
                val startY = down.position.y
                var lastY = startY
                var lockMode = 0 // 0=belum terkunci, 1=vertikal (buka full), 2=horizontal (skip)
                var miniThresholdTicked = false
                velocityTracker.resetTracking()
                velocityTracker.addPosition(down.uptimeMillis, down.position)

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (lockMode == 1) {
                            sheetState.onDragEnd(velocityTracker.calculateVelocity().y)
                        } else if (lockMode == 2) {
                            val finalDx = miniSwipeDragPx
                            miniSwipeDragPx = 0f
                            if (finalDx <= -miniSkipThresholdPx) {
                                if (!miniThresholdTicked) haptics.tick()
                                latestSkipNext()
                            } else if (finalDx >= miniSkipThresholdPx) {
                                if (!miniThresholdTicked) haptics.tick()
                                latestSkipPrev()
                            }
                        }
                        break
                    }
                    val totalDx = change.position.x - startX
                    val totalDy = change.position.y - startY
                    if (lockMode == 0) {
                        val absDx = kotlin.math.abs(totalDx)
                        val absDy = kotlin.math.abs(totalDy)
                        if (absDx >= miniDeadZonePx && absDx > absDy * 1.25f) {
                            lockMode = 2
                        } else if (-totalDy >= miniDeadZonePx && absDy > absDx * 1.25f) {
                            lockMode = 1
                            lastY = change.position.y
                            sheetState.onDragStart()
                        }
                    }
                    if (lockMode == 1) {
                        change.consume()
                        val dy = change.position.y - lastY
                        lastY = change.position.y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        sheetState.onDragDelta(dy)
                    } else if (lockMode == 2) {
                        change.consume()
                        val nextMiniDrag = (totalDx * 0.65f).coerceIn(-miniMaxOffsetPx, miniMaxOffsetPx)
                        miniSwipeDragPx = nextMiniDrag
                        val absMini = kotlin.math.abs(nextMiniDrag)
                        if (!miniThresholdTicked && absMini >= miniSkipThresholdPx) {
                            miniThresholdTicked = true
                            haptics.tick()
                        } else if (miniThresholdTicked && absMini < miniSkipThresholdPx * 0.72f) {
                            miniThresholdTicked = false
                        }
                    }
                }
            }
        }

        // Gestur seret ke bawah aman sesuai sensitivitas di Pengaturan (0 = Rendah/Aman, 1 = Sedang, 2 = Cepat)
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
        val fullDragDownModifier = Modifier.pointerInput(sheetState, fullHeightPx, sheetOverlayVisible, playerState.isCinemaMode, showInlineLyrics, swipeSensitivity) {
            val velocityTracker = VelocityTracker()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (sheetState.progress < 0.2f || playerState.isCinemaMode || sheetOverlayVisible || styleSelectorState.isVisible) {
                    return@awaitEachGesture
                }
                // Area aman: saat Lirik terbuka hanya pegangan/header atas; saat Cover tampil hanya area atas-cover (bukan area seekbar/kontrol bawah)
                val maxDragStartY = if (showInlineLyrics) topHeaderSafeZonePx else fullHeightPx * 0.66f
                if (down.position.y > maxDragStartY) {
                    return@awaitEachGesture
                }
                val startX = down.position.x
                val startY = down.position.y
                var lastY = startY
                velocityTracker.resetTracking()
                velocityTracker.addPosition(down.uptimeMillis, down.position)
                val dragChange = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                    if (over > 0f) {
                        change.consume()
                    }
                }
                if (dragChange != null) {
                    var dragStarted = false
                    verticalDrag(dragChange.id) { change ->
                        val totalDy = change.position.y - startY
                        val totalDx = kotlin.math.abs(change.position.x - startX)
                        if (!dragStarted) {
                            if (totalDy >= safeMinDownDragPx && totalDy > totalDx * 1.35f) {
                                dragStarted = true
                                lastY = change.position.y
                                sheetState.onDragStart()
                            } else {
                                return@verticalDrag
                            }
                        }
                        change.consume()
                        val dy = change.position.y - lastY
                        lastY = change.position.y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        sheetState.onDragDelta(dy)
                    }
                    if (dragStarted) {
                        sheetState.onDragEnd(
                            velocityYPxPerSec = velocityTracker.calculateVelocity().y,
                            collapseVelocityThreshold = collapseVelocityThreshold,
                            stayExpandedMinProgress = stayExpandedThreshold,
                        )
                    }
                }
            }
        }

        // Gestur 2-arah terkunci khusus cover di mode Full (100% Zero-Recomposition GPU 120fps):
        // - Geser kiri/kanan -> Animatable fullCoverDragAnim dibaca HANYA di fase graphicsLayer (0 recomposition!)
        // - Tarik ke bawah -> ciutkan ke Mini Player mengikuti sensitivitas Pengaturan
        val fullCoverSizePx = with(density) { fullCoverSizeDp.toPx() }.coerceAtLeast(1f)
        val coverScope = rememberCoroutineScope()
        val fullCoverDragAnim = remember { Animatable(0f) }
        var swipeReleaseStartProgress by remember { mutableFloatStateOf(0f) }
        val coverSwipeDeadZonePx = with(density) { 8.dp.toPx() }
        val coverSkipThresholdPx = with(density) { 52.dp.toPx() }
        val coverCardGapPx = with(density) { 18.dp.toPx() }
        val coverSlideStridePx = fullCoverSizePx + coverCardGapPx
        val coverMaxDragPx = (coverSlideStridePx * 0.92f).coerceAtLeast(with(density) { 200.dp.toPx() })

        // Tetangga antrean untuk live preview sampul saat digeser kiri (Next) atau kanan (Prev)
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
        val latestTrackId by rememberUpdatedState(track.id)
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

        // State deck carousel dideklarasikan sebelum gesture modifier agar saat jari dilepas bisa langsung handoff 0ms!
        val coverContext = LocalContext.current
        val coverSilkyEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
        var settledCoverTrack by remember { mutableStateOf(track) }
        var incomingCoverTrack by remember { mutableStateOf<Track?>(null) }
        var incomingCoverReady by remember { mutableStateOf(false) }
        var pendingCoverStartProgress by remember { mutableFloatStateOf(0f) }
        var pendingCoverReleaseVelocity by remember { mutableFloatStateOf(0f) }
        val coverCarouselAnim = remember { Animatable(1f) }

        // Proactive Coil RAM pre-warm untuk lagu tetangga agar Next/Prev di Vinyl, Aura, & Full Bleed selalu 0ms RAM hit!
        LaunchedEffect(nextPreviewTrack?.id, prevPreviewTrack?.id, sheetState.isExpanded) {
            if (!sheetState.isExpanded) return@LaunchedEffect
            val loader = SingletonImageLoader.get(coverContext)
            listOfNotNull(nextPreviewTrack, prevPreviewTrack).forEach { neighbor ->
                val art = neighbor.artworkUrl
                if (!art.isNullOrBlank()) {
                    val dataModel: Any = if (art.startsWith("/")) File(art) else art
                    val cacheKey = "mupa_cover_${neighbor.id}"
                    if (loader.memoryCache?.get(coil3.memory.MemoryCache.Key(cacheKey)) == null) {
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

        // Hook Music-First + Silky Relaxed LP Glide saat tombol Next/Prev ditekan (musik langsung jalan 0ms, piringan meluncur halus 120 FPS!)
        SideEffect {
            vinylOptimisticSkipHook = { dir ->
                val isPortraitVinylNow = latestActiveFullPlayerStyle == FullPlayerStyle.VINYL_TURNTABLE && !isLandscapeLayout
                if (isPortraitVinylNow && sheetState.isExpanded && !styleSelectorState.isVisible) {
                    val targetNeighbor = if (dir >= 0) latestNextPreview else latestPrevPreview
                    if (targetNeighbor != null) {
                        vinylCarouselState.triggerOptimisticSkip(
                            dir = dir,
                            expectedTrackId = targetNeighbor.id,
                            leadInDelayMs = 65L,
                            glideOmega = 11.5f,
                        )
                    }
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
            },
            onSetFallbackSwipeStart = { releaseP, releaseVel ->
                swipeReleaseStartProgress = releaseP
                pendingCoverReleaseVelocity = releaseVel
            },
            onRawSkipNext = { latestRawSkipNext() },
            onRawSkipPrev = { latestRawSkipPrev() },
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
        // Pre-warm bitmap ambient blur 96px DI LUAR showFullLayer agar sudah siap di RAM sebelum jari menyentuh Mini Player (0 lag frame-1!)
        val bleedArtUrl = track.artworkUrl
        var ambientBleedBitmap by remember { mutableStateOf<Bitmap?>(null) }
        val shouldPrepareBleedBitmap = isFullBleedMode || styleSelectorState.isVisible
        LaunchedEffect(bleedArtUrl, shouldPrepareBleedBitmap) {
            if (!shouldPrepareBleedBitmap || bleedArtUrl.isNullOrBlank()) return@LaunchedEffect
            val computed = withContext(Dispatchers.IO) {
                runCatching {
                    val model: Any = if (bleedArtUrl.startsWith("/")) File(bleedArtUrl) else bleedArtUrl
                    val loader = SingletonImageLoader.get(bleedContext)
                    val req = ImageRequest.Builder(bleedContext)
                        .data(model)
                        .size(96)
                        .allowHardware(false)
                        .build()
                    val raw = loader.execute(req).image?.toBitmap() ?: return@runCatching null
                    fastBoxBlurOnce(raw, radius = 9)
                }.getOrNull()
            }
            if (computed != null) {
                ambientBleedBitmap = computed
            }
        }
        // Masker erase quintic S-curve vertikal (Portrait Full Bleed):
        // 0..46% = 100% tajam utuh | 46..86% = luluh S-curve mulus | 86..100% = 100% terhapus (0 garis tepi!)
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
        // Masker erase quintic S-curve horizontal (Landscape Full Bleed kiri -> kanan):
        // 0..42% = 100% tajam utuh | 42..94% = luluh S-curve mulus ke panel lirik | 94..100% = 100% terhapus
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
                styleSelectorState.snapReset()
            }
        }
        BackHandler(enabled = topMenuOpen) {
            topMenuOpen = false
        }

        if (showSleepTimerSheet) {
            MupaSleepTimerProSheet(
                playerState = playerState,
                onSelectMinutes = { mins ->
                    onSetSleepTimerMinutes(mins)
                },
                onEndOfTrack = {
                    onSetSleepTimerEndOfTrack()
                    showSleepTimerSheet = false
                },
                onAdjustSeconds = onAdjustSleepTimer,
                onTogglePaused = onToggleSleepTimerPaused,
                onDismiss = { showSleepTimerSheet = false },
            )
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
            // 0. Latar belakang panggung Live Style Selector (di belakang kartu Full Player yang mengecil)
            MupaStyleSelectorBackdrop(
                selectorState = styleSelectorState,
                accentColor = appearance.effectiveUltraDynamicPalette.glow1,
                modifier = Modifier.fillMaxSize(),
            )

            // Wrapper Live Full Player yang mengecil mulus (0.72x) menjadi kartu hidup saat Style Selector terbuka (0 overhead saat ditutup!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .mupaStyleSelectorLivePlayerLayer(styleSelectorState),
            ) {
            // 1. Latar Ultra Dynamic Full Now Playing (+ kanvas ambient pre-blur Full Bleed 0..100% layar + panggung Vinyl Half-Left)
            if (showFullLayer) {
                val udPalette = appearance.effectiveUltraDynamicPalette
                val meltBaseColor = if (appearance.isOledMode) Color.Black else udPalette.bgDeep
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = MupaPlayerMorphMath.udBackdropAlpha(progressProvider())
                        }
                        // Touch blocker non-semantik agar layar belakang tidak tersentuh saat Full terbuka
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent()
                                }
                            }
                        }
                        .then(fullDragDownModifier),
                ) {
                    UltraDynamicBackground(
                        palette = udPalette,
                        headerOnly = false,
                        // Hentikan animasi drift saat Full Bleed menutup layar penuh, dijeda, atau Thermal Saver aktif (v4.4.0)
                        enableDrift = !isThermalSaver &&
                            playerState.isPlaying &&
                            !(isFullBleedMode && sheetState.isSettledExpanded && (!showInlineLyrics || isLandscapeLayout)),
                        isPlaying = playerState.isPlaying,
                    )

                    if (isPortraitVinylMode) {
                        val liveProg by LocalPlaybackProgressFlow.current.collectAsStateWithLifecycle()
                        val effectiveVinylProgress = if (liveProg.durationMs > 0L) {
                            liveProg.progressFraction
                        } else {
                            playerState.progressFraction
                        }
                        MupaVinylTurntableStage(
                            artworkUrl = settledCoverTrack.artworkUrl,
                            title = settledCoverTrack.title,
                            isPlaying = playerState.isPlaying,
                            progressFraction = effectiveVinylProgress,
                            accentColor = udPalette.glow1,
                            statusBarTopDp = statusBarTopDp,
                            renderCenterLabel = false,
                            renderTonearm = false,
                            trackKey = track.id,
                            transitionDir = trackTransitionDir,
                            carouselState = vinylCarouselState,
                            hasPrevDisc = prevPreviewTrack != null,
                            hasNextDisc = nextPreviewTrack != null,
                            morphProgressProvider = progressProvider,
                            sharedDiscAngle = vinylDiscAngle,
                            isSettledExpanded = sheetState.isSettledExpanded,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = coverLyricsAlpha
                                },
                        )
                    }

                    if (isFullBleedMode && !track.artworkUrl.isNullOrBlank()) {
                        // LAYER 1: Kanvas ambient blur penuh 0..100% layar (utuh tanpa potongan, 0 live GPU blur!)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = progressProvider()
                                    val bleedAmbientCollapse = ((p - 0.15f) / 0.55f).coerceIn(0f, 1f)
                                    alpha = coverLyricsAlpha * bleedAmbientCollapse
                                },
                        ) {
                            AnimatedContent(
                                targetState = ambientBleedBitmap,
                                transitionSpec = {
                                    fadeIn(animationSpec = MupaMotion.standardTween(320)) togetherWith
                                        fadeOut(animationSpec = MupaMotion.standardTween(260))
                                },
                                label = "fullBleedAmbientCrossfade",
                                modifier = Modifier.fillMaxSize(),
                            ) { bmp ->
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                scaleX = 1.12f
                                                scaleY = 1.12f
                                                translationX = fullCoverDragAnim.value * 0.14f
                                            },
                                    )
                                }
                            }
                            // Veil atmosferik halus: horizontal di Landscape (panel lirik kanan tajam), vertikal di Portrait
                            if (isLandscapeLayout) {
                                val leftAlpha = if (appearance.isOledMode) 0.24f else 0.12f
                                val midAlpha = if (appearance.isOledMode) 0.56f else 0.34f
                                val rightAlpha = if (appearance.isOledMode) 0.84f else 0.58f
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                0.0f to meltBaseColor.copy(alpha = leftAlpha),
                                                0.45f to meltBaseColor.copy(alpha = midAlpha),
                                                0.78f to meltBaseColor.copy(alpha = rightAlpha),
                                                1.0f to meltBaseColor.copy(alpha = (rightAlpha + 0.08f).coerceAtMost(0.94f)),
                                            ),
                                        ),
                                )
                            } else {
                                val midAlpha = if (appearance.isOledMode) 0.58f else 0.34f
                                val lowAlpha = if (appearance.isOledMode) 0.88f else 0.64f
                                val botAlpha = if (appearance.isOledMode) 0.96f else 0.80f
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to Color.Transparent,
                                                0.42f to Color.Transparent,
                                                0.58f to meltBaseColor.copy(alpha = midAlpha),
                                                0.78f to meltBaseColor.copy(alpha = lowAlpha),
                                                1.0f to meltBaseColor.copy(alpha = botAlpha),
                                            ),
                                        ),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Mini Player (floating pill + geser kiri/kanan skip + geser naik buka Full Now Playing)
            if (!sheetState.isSettledExpanded) {
                MiniPlayerBar(
                    track = track,
                    stripArtistName = stripArtistName,
                    isPlaying = playerState.isPlaying,
                    isBuffering = playerState.isBuffering,
                    progressFraction = playerState.progressFraction,
                    showArtwork = false,
                    swipeContentOffsetPx = animatedMiniSwipePx,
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
                            // Smoothstep alpha tanpa geser/skala agar mupa_morphing_cover mendarat 0.0px presisi ke slot Mini Player!
                            alpha = miniP * miniP * (3f - 2f * miniP)
                        },
                )
            }

            // 3. SATU COMPOSABLE COVER MORPHING TERPADU (0 handoff, 0 blink, 0 re-mount — untuk Mupa Aura & Full Bleed!)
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
            // Saat membuka/menutup Full Mode (termasuk setelah tekan Next di Mini Player):
            // kunci cover pada lagu aktif tanpa sisa geseran horizontal!
            // Animasi geser kartu HANYA berjalan ketika Full Mode sudah terbuka dan pengguna menekan Next/Prev atau swipe di Full.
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
                    // Di Mini Player atau Landscape Full Bleed: perbarui cover langsung di tempat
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
                    // Vinyl Turntable 2.0: 0ms single-timeline confirmation (0 tunggu onSuccess, 0 jump koordinat!)
                    if (track.id != settledCoverTrack.id) {
                        vinylCarouselState.onTrackConfirmed(track.id, trackTransitionDir)
                        settledCoverTrack = track
                    } else if (track.artworkUrl != settledCoverTrack.artworkUrl) {
                        settledCoverTrack = track
                    }
                    incomingCoverTrack = null
                    incomingCoverReady = false
                    coverCarouselAnim.snapTo(1f)
                    return@LaunchedEffect
                }
                val activeIncoming = incomingCoverTrack
                if (activeIncoming != null && activeIncoming.id == track.id) {
                    // Handoff dari swipe jari sedang berjalan menuju lagu ini — perbarui metadata tanpa me-reset progres animasi
                    incomingCoverTrack = track
                } else if (track.id == settledCoverTrack.id && track.artworkUrl == settledCoverTrack.artworkUrl) {
                    settledCoverTrack = track
                    incomingCoverTrack = null
                } else {
                    // Rapid Next/Prev tap protection: jika slide sebelumnya sudah melewati 30%, promosikan dulu agar tidak flash balik!
                    if (activeIncoming != null && activeIncoming.id != track.id && coverCarouselAnim.value > 0.30f) {
                        settledCoverTrack = activeIncoming
                    }
                    val startP = swipeReleaseStartProgress
                    swipeReleaseStartProgress = 0f
                    pendingCoverStartProgress = startP
                    coverCarouselAnim.snapTo(startP)
                    incomingCoverTrack = track
                    val inRamCache = SingletonImageLoader.get(coverContext).memoryCache
                        ?.get(coil3.memory.MemoryCache.Key("mupa_cover_${track.id}")) != null
                    incomingCoverReady = inRamCache ||
                        track.artworkUrl.isNullOrBlank() ||
                        track.artworkUrl == settledCoverTrack.artworkUrl ||
                        startP > 0.01f
                }
            }

            // Watchdog anti-beku: jika gambar incoming tidak kunjung memanggil onSuccess/onError dalam 1,2 detik, paksa siap!
            LaunchedEffect(incomingCoverTrack?.id, incomingCoverReady) {
                if (incomingCoverTrack != null && !incomingCoverReady) {
                    delay(1_200L)
                    incomingCoverReady = true
                }
            }

            LaunchedEffect(incomingCoverTrack?.id, incomingCoverReady) {
                val target = incomingCoverTrack
                if (target != null && incomingCoverReady && sheetState.isExpanded) {
                    val startP = pendingCoverStartProgress.coerceIn(0f, 0.92f)
                    val releaseVel = pendingCoverReleaseVelocity
                    pendingCoverStartProgress = 0f
                    pendingCoverReleaseVelocity = 0f
                    if (kotlin.math.abs(coverCarouselAnim.value - startP) > 0.01f) {
                        coverCarouselAnim.snapTo(startP)
                    }
                    coverCarouselAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.96f,
                            stiffness = 340f,
                        ),
                        initialVelocity = releaseVel,
                    )
                    settledCoverTrack = target
                    incomingCoverTrack = null
                    coverCarouselAnim.snapTo(1f)
                }
            }

            if (!playerState.isCinemaMode && !sheetOverlayVisible) {
                // 1-Geometri Terpadu (Mini 44×44, 12dp <-> Mupa Aura 3-Card Carousel ATAU Full Bleed 0..70% DstOut)
                // SELALU terpasang (0 handoff, 0 alpha-dip, 0 re-decode saat expand/collapse!)
                val incoming = incomingCoverTrack
                val rightCardTrack = if (incoming != null && trackTransitionDir > 0) incoming else nextPreviewTrack
                val leftCardTrack = if (incoming != null && trackTransitionDir < 0) incoming else prevPreviewTrack
                val isExpandedNow = sheetState.isExpanded
                val miniSizePx = with(density) { miniCoverSizeDp.toPx() }
                val auraSizePx = with(density) { fullCoverSizeDp.toPx() }
                // Koordinat & ukuran presisi label lingkaran tengah Vinyl Stage untuk shared-element morph langsung ke Mini Player!
                val vinylDiscDiameterPx = minOf(fullWidthPx * 1.24f, fullHeightPx * 0.64f).coerceAtLeast(1f)
                val vinylDiscRadiusPx = vinylDiscDiameterPx * 0.5f
                val vinylCenterX = fullWidthPx * 0.14f
                val vinylCenterY = statusTopPx + (fullHeightPx - statusTopPx) * 0.395f
                val vinylLabelSizePx = (vinylDiscDiameterPx * 0.48f).coerceAtLeast(1f)
                val vinylLabelX = vinylCenterX - vinylLabelSizePx * 0.5f
                val vinylLabelY = vinylCenterY - vinylLabelSizePx * 0.5f
                val vinylDiscSpacingPx = computeVinylDiscSpacingPx(fullWidthPx, vinylCenterX, vinylDiscRadiusPx)

                Box(
                    modifier = Modifier
                        .testTag("mupa_morphing_cover")
                        .offset {
                            val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                            val miniSwipeShift = animatedMiniSwipePx * (1f - m) * 0.25f
                            val sx = (if (!measuredMiniX.isNaN()) measuredMiniX else defaultMiniX) + miniSwipeShift
                            val sy = if (!measuredMiniY.isNaN()) measuredMiniY else defaultMiniY
                            if (isBleedMorphActive) {
                                IntOffset((sx * (1f - m)).roundToInt(), (sy * (1f - m)).roundToInt())
                            } else if (isPortraitVinylMode) {
                                IntOffset(
                                    (sx + (vinylLabelX - sx) * m).roundToInt(),
                                    (sy + (vinylLabelY - sy) * m).roundToInt(),
                                )
                            } else {
                                val ex = if (!measuredFullX.isNaN()) measuredFullX else defaultFullX
                                val ey = if (!measuredFullY.isNaN()) measuredFullY else defaultFullY
                                IntOffset((sx + (ex - sx) * m).roundToInt(), (sy + (ey - sy) * m).roundToInt())
                            }
                        }
                        .layout { measurable, _ ->
                            val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                            val wPx: Int
                            val hPx: Int
                            if (isBleedMorphActive) {
                                wPx = (miniSizePx + (bleedTargetW - miniSizePx) * m).roundToInt().coerceAtLeast(1)
                                hPx = (miniSizePx + (bleedTargetH - miniSizePx) * m).roundToInt().coerceAtLeast(1)
                            } else if (isPortraitVinylMode) {
                                val sizePx = (miniSizePx + (vinylLabelSizePx - miniSizePx) * m).roundToInt().coerceAtLeast(1)
                                wPx = sizePx
                                hPx = sizePx
                            } else {
                                val sizePx = (miniSizePx + (auraSizePx - miniSizePx) * m).roundToInt().coerceAtLeast(1)
                                wPx = sizePx
                                hPx = sizePx
                            }
                            val placeable = measurable.measure(Constraints.fixed(wPx, hPx))
                            layout(wPx, hPx) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                        .graphicsLayer {
                            val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                            alpha = coverLyricsAlpha
                            if (isPortraitVinylMode) {
                                // Di mode Vinyl 2.0: masing-masing kartu LP (Kiri / Tengah / Kanan) meng-clip & bergerak 1:1 bersama piringannya!
                                translationX = 0f
                                scaleX = 1f
                                scaleY = 1f
                                shadowElevation = 0f
                                clip = false
                            } else if (!isBleedMorphActive) {
                                translationX = 0f
                                val breathScale = 1f + (coverPlayBreath - 1f) * m
                                scaleX = breathScale
                                scaleY = breathScale
                                shadowElevation = 0f
                                if (isLandscapeLayout) {
                                    // Di Landscape Aura: clip di batas bingkai cover agar kartu Next/Prev meluncur rapi tanpa menabrak teks judul/artis!
                                    val cornerPx = lerp(12.dp, 28.dp, m).toPx()
                                    shape = RoundedCornerShape(cornerPx)
                                    clip = true
                                } else {
                                    clip = false
                                }
                            } else {
                                translationX = 0f
                                scaleX = 1f
                                scaleY = 1f
                                shadowElevation = 0f
                                clip = false
                            }
                        }
                        .then(
                            if (isExpandedNow) {
                                Modifier
                            } else {
                                Modifier.clickable(
                                    enabled = coverLyricsAlpha > 0.5f,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    sheetState.expand()
                                }
                            },
                        ),
                ) {
                    // Kartu Tengah (Aktif): selalu terpasang, membaca offset HANYA di graphicsLayer (120fps)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                if (isBleedMorphActive) {
                                    val dissolve = ((m - 0.14f) / 0.56f).coerceIn(0f, 1f)
                                    val slideActive = incomingCoverTrack != null && incomingCoverReady
                                    val bleedStride = if (!isLandscapeLayout) fullWidthPx else fullWidthPx * 0.35f
                                    val baseOffset = if (slideActive) {
                                        -coverCarouselAnim.value * bleedStride * trackTransitionDir.toFloat() * m
                                    } else {
                                        val d = fullCoverDragAnim.value
                                        val hasNeighbor = (d < 0f && rightCardTrack != null) || (d > 0f && leftCardTrack != null)
                                        (if (!isLandscapeLayout && hasNeighbor) d else d * 0.42f) * m
                                    }
                                    translationX = baseOffset
                                    // Sudut Full Bleed membulat mulus sejak awal tarikan (tanpa shadow pop di m=0.14!)
                                    val cornerT = (1f - m).coerceIn(0f, 1f)
                                    val cornerPx = (12.dp * (1f - (1f - cornerT) * (1f - cornerT))).toPx()
                                    shadowElevation = 0f
                                    shape = RoundedCornerShape(cornerPx)
                                    clip = true
                                    compositingStrategy = if (dissolve > 0.004f) {
                                        CompositingStrategy.Offscreen
                                    } else {
                                        CompositingStrategy.Auto
                                    }
                                } else if (isPortraitVinylMode) {
                                    // Label aktif terkunci 1:1 (0.0px) ke piringan Vinyl aktif pada timeline kontinu + morph C2 Circle -> 12dp ke Mini!
                                    val offsetSteps = vinylCarouselState.offsetOf(vinylCarouselState.settledStep)
                                    translationX = offsetSteps * vinylDiscSpacingPx * m
                                    translationY = 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                    alpha = 1f
                                    val currentSizePx = miniSizePx + (vinylLabelSizePx - miniSizePx) * m
                                    val miniCornerPx = 12.dp.toPx()
                                    val circleCornerPx = currentSizePx * 0.5f
                                    val ct = ((m - 0.08f) / 0.84f).coerceIn(0f, 1f)
                                    val smoothCt = ct * ct * (3f - 2f * ct)
                                    val cornerPx = miniCornerPx + (circleCornerPx - miniCornerPx) * smoothCt
                                    shape = RoundedCornerShape(cornerPx)
                                    clip = true
                                    shadowElevation = (14.dp * kotlin.math.sin(m * kotlin.math.PI.toFloat()).coerceAtLeast(0f)).toPx()
                                    ambientShadowColor = Color.Black.copy(alpha = 0.54f)
                                    spotShadowColor = Color.Black.copy(alpha = 0.64f)
                                    compositingStrategy = CompositingStrategy.Auto
                                } else {
                                    val currentSizePx = lerp(miniCoverSizeDp, fullCoverSizeDp, m).toPx()
                                    val stridePx = if (isLandscapeLayout) currentSizePx else currentSizePx + coverCardGapPx * m
                                    val slideActive = incomingCoverTrack != null && incomingCoverReady
                                    val baseOffset = if (slideActive) {
                                        -coverCarouselAnim.value * stridePx * trackTransitionDir.toFloat() * m
                                    } else {
                                        val d = fullCoverDragAnim.value
                                        val hasNeighbor = (d < 0f && rightCardTrack != null) || (d > 0f && leftCardTrack != null)
                                        (if (hasNeighbor) d else d * 0.28f) * m
                                    }
                                    translationX = baseOffset
                                    val frac = (kotlin.math.abs(baseOffset) / stridePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    val s = 1f - (0.06f * frac * m)
                                    scaleX = s
                                    scaleY = s
                                    if (isLandscapeLayout) {
                                        alpha = (1f - 0.28f * frac * m).coerceIn(0f, 1f)
                                    }
                                    val cornerPx = lerp(12.dp, 28.dp, m).toPx()
                                    val showBoxChrome = !(isVinylMode && m > 0.72f)
                                    val elevationPx = if (showBoxChrome) {
                                        (22.dp * MupaPlayerMorphMath.coverShadowFraction(m)).toPx()
                                    } else {
                                        0f
                                    }
                                    shadowElevation = elevationPx
                                    ambientShadowColor = Color.Black.copy(alpha = 0.62f)
                                    spotShadowColor = Color.Black.copy(alpha = 0.70f)
                                    shape = RoundedCornerShape(cornerPx)
                                    clip = showBoxChrome
                                    compositingStrategy = CompositingStrategy.Auto
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                if (isBleedMorphActive) {
                                    val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                    val dissolve = ((m - 0.14f) / 0.56f).coerceIn(0f, 1f)
                                    if (dissolve > 0.004f) {
                                        drawRect(
                                            brush = if (isLandscapeLayout) quinticRightEraseMask else quinticBottomEraseMask,
                                            alpha = dissolve,
                                            blendMode = BlendMode.DstOut,
                                        )
                                    }
                                }
                            }
                            .background(if (isBleedMorphActive) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!isBleedMorphActive) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(52.dp),
                            )
                        }
                        val baseArt = settledCoverTrack.artworkUrl
                        if (!baseArt.isNullOrBlank()) {
                        if (isExpandedNow && isVinylMode && isLandscapeLayout) {
                            MupaVinylTurntableArtwork(
                                artworkUrl = settledCoverTrack.artworkUrl,
                                title = settledCoverTrack.title,
                                isPlaying = playerState.isPlaying,
                                accentColor = appearance.effectiveUltraDynamicPalette.glow1,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            val dataModel: Any = if (baseArt.startsWith("/")) File(baseArt) else baseArt
                            val cacheKey = "mupa_cover_${settledCoverTrack.id}"
                            AsyncImage(
                                model = ImageRequest.Builder(coverContext)
                                    .data(dataModel)
                                    .size(if (isBleedMorphActive) 1024 else 768)
                                    .memoryCacheKey(cacheKey)
                                    .placeholderMemoryCacheKey(cacheKey)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = settledCoverTrack.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (isBleedMorphActive) {
                                            val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                            val s = 1f + (coverPlayBreath - 1f) * m
                                            scaleX = s
                                            scaleY = s
                                            rotationZ = 0f
                                        } else if (isPortraitVinylMode) {
                                            val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                            val spinDeg = if (m >= 0.99f) {
                                                vinylDiscAngle.floatValue + vinylCarouselState.scratchAngleDeg
                                            } else {
                                                val spinT = ((m - 0.15f) / 0.80f).coerceIn(0f, 1f)
                                                vinylCollapseStartDeg * spinT * spinT * (3f - 2f * spinT)
                                            }
                                            rotationZ = spinDeg
                                        } else {
                                            rotationZ = 0f
                                        }
                                    },
                            )
                        }
                        }
                        // v5.1.0: Apple Music Animated Artwork (HLS muted TextureView di atas cover statis)
                        val animArtworkUrl = if (isBleedMorphActive && !isLandscapeLayout) {
                            playerState.animatedArtworkTallUrl ?: playerState.animatedArtworkSquareUrl
                        } else {
                            playerState.animatedArtworkSquareUrl ?: playerState.animatedArtworkTallUrl
                        }
                        val canPlayAnimArt = !animArtworkUrl.isNullOrBlank() &&
                            com.xeno.mupa.data.artwork.AnimatedArtworkConfig.isEnabled &&
                            isExpandedNow &&
                            !isVinylMode &&
                            playerState.isPlaying &&
                            !playerState.isBuffering &&
                            !showInlineLyrics &&
                            !appearance.isPerformanceMode &&
                            !isThermalSaver &&
                            isAppForeground
                        if (canPlayAnimArt) {
                            MupaAnimatedArtworkOverlay(
                                hlsUrl = animArtworkUrl,
                                shouldPlay = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (isPortraitVinylMode) {
                            Spacer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                        alpha = ((m - 0.45f) / 0.48f).coerceIn(0f, 1f)
                                    }
                                    .drawBehind { drawVinylLabelFinishOverlay() },
                            )
                        }
                    }

                    // Kartu Kanan (Next Preview / Incoming Next): aktif di Aura (Portrait & Landscape), Portrait Full Bleed, & Portrait Vinyl!
                    if ((!isBleedMorphActive || !isLandscapeLayout) && isExpandedNow && rightCardTrack != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                    if (isPortraitVinylMode) {
                                        val offsetSteps = vinylCarouselState.offsetOf(vinylCarouselState.settledStep + 1)
                                        val visible = m > 0.60f && kotlin.math.abs(offsetSteps) < 1.25f
                                        alpha = if (!visible) 0f else ((m - 0.60f) / 0.35f).coerceIn(0f, 1f)
                                        translationX = offsetSteps * vinylDiscSpacingPx * m
                                        translationY = 0f
                                        scaleX = 1f
                                        scaleY = 1f
                                        shadowElevation = 0f
                                        shape = CircleShape
                                        clip = true
                                        compositingStrategy = CompositingStrategy.Auto
                                        return@graphicsLayer
                                    }
                                    val currentSizePx = lerp(miniCoverSizeDp, fullCoverSizeDp, m).toPx()
                                    val stridePx = when {
                                        isBleedMorphActive -> fullWidthPx
                                        isLandscapeLayout -> currentSizePx
                                        else -> currentSizePx + coverCardGapPx * m
                                    }
                                    val slideActive = incomingCoverTrack != null && incomingCoverReady && trackTransitionDir > 0
                                    val baseOffset = if (slideActive) {
                                        -coverCarouselAnim.value * stridePx
                                    } else {
                                        fullCoverDragAnim.value.coerceAtMost(0f)
                                    }
                                    val visible = m > 0.6f && (baseOffset < -0.5f || slideActive)
                                    val frac = ((-baseOffset) / stridePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    alpha = when {
                                        !visible -> 0f
                                        isLandscapeLayout -> (0.35f + 0.65f * frac).coerceIn(0f, 1f)
                                        else -> 1f
                                    }
                                    translationX = baseOffset + stridePx
                                    if (isBleedMorphActive) {
                                        val dissolve = ((m - 0.14f) / 0.56f).coerceIn(0f, 1f)
                                        shape = RoundedCornerShape(0.dp)
                                        clip = true
                                        compositingStrategy = if (visible && dissolve > 0.004f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                                    } else {
                                        val s = 0.93f + (0.07f * frac)
                                        scaleX = s
                                        scaleY = s
                                        val cornerPx = lerp(12.dp, 28.dp, m).toPx()
                                        shadowElevation = if (isLandscapeLayout) 0f else (20.dp * m).toPx()
                                        ambientShadowColor = Color.Black.copy(alpha = 0.60f)
                                        spotShadowColor = Color.Black.copy(alpha = 0.68f)
                                        shape = RoundedCornerShape(cornerPx)
                                        clip = true
                                        compositingStrategy = CompositingStrategy.Auto
                                    }
                                }
                                .drawWithContent {
                                    drawContent()
                                    if (isBleedMorphActive) {
                                        val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                        val dissolve = ((m - 0.14f) / 0.56f).coerceIn(0f, 1f)
                                        if (dissolve > 0.004f) {
                                            drawRect(
                                                brush = quinticBottomEraseMask,
                                                alpha = dissolve,
                                                blendMode = BlendMode.DstOut,
                                            )
                                        }
                                    }
                                }
                                .background(if (isBleedMorphActive) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!isBleedMorphActive) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.size(52.dp),
                                )
                            }
                            val art = rightCardTrack.artworkUrl
                            if (!art.isNullOrBlank()) {
                                val dataModel: Any = if (art.startsWith("/")) File(art) else art
                                val cacheKey = "mupa_cover_${rightCardTrack.id}"
                                AsyncImage(
                                    model = ImageRequest.Builder(coverContext)
                                        .data(dataModel)
                                        .size(if (isBleedMorphActive) 1024 else 768)
                                        .memoryCacheKey(cacheKey)
                                        .placeholderMemoryCacheKey(cacheKey)
                                        .crossfade(false)
                                        .build(),
                                    contentDescription = rightCardTrack.title,
                                    contentScale = ContentScale.Crop,
                                    onSuccess = {
                                        if (incoming != null && incoming.id == rightCardTrack.id) {
                                            incomingCoverReady = true
                                        }
                                    },
                                    onError = {
                                        if (incoming != null && incoming.id == rightCardTrack.id) {
                                            incomingCoverReady = true
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            if (isBleedMorphActive) {
                                                val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                                val s = 1f + (coverPlayBreath - 1f) * m
                                                scaleX = s
                                                scaleY = s
                                                rotationZ = 0f
                                            } else if (isPortraitVinylMode) {
                                                rotationZ = vinylDiscAngle.floatValue + vinylCarouselState.scratchAngleDeg
                                            } else {
                                                rotationZ = 0f
                                            }
                                        },
                                )
                            }
                            if (isPortraitVinylMode) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawBehind { drawVinylLabelFinishOverlay() },
                                )
                            }
                        }
                    }

                    // Kartu Kiri (Prev Preview / Incoming Prev): aktif di Aura (Portrait & Landscape), Portrait Full Bleed, & Portrait Vinyl!
                    if ((!isBleedMorphActive || !isLandscapeLayout) && isExpandedNow && leftCardTrack != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                    if (isPortraitVinylMode) {
                                        val offsetSteps = vinylCarouselState.offsetOf(vinylCarouselState.settledStep - 1)
                                        val visible = m > 0.60f && kotlin.math.abs(offsetSteps) < 1.25f
                                        alpha = if (!visible) 0f else ((m - 0.60f) / 0.35f).coerceIn(0f, 1f)
                                        translationX = offsetSteps * vinylDiscSpacingPx * m
                                        translationY = 0f
                                        scaleX = 1f
                                        scaleY = 1f
                                        shadowElevation = 0f
                                        shape = CircleShape
                                        clip = true
                                        compositingStrategy = CompositingStrategy.Auto
                                        return@graphicsLayer
                                    }
                                    val currentSizePx = lerp(miniCoverSizeDp, fullCoverSizeDp, m).toPx()
                                    val stridePx = when {
                                        isBleedMorphActive -> fullWidthPx
                                        isLandscapeLayout -> currentSizePx
                                        else -> currentSizePx + coverCardGapPx * m
                                    }
                                    val slideActive = incomingCoverTrack != null && incomingCoverReady && trackTransitionDir < 0
                                    val baseOffset = if (slideActive) {
                                        coverCarouselAnim.value * stridePx
                                    } else {
                                        fullCoverDragAnim.value.coerceAtLeast(0f)
                                    }
                                    val visible = m > 0.6f && (baseOffset > 0.5f || slideActive)
                                    val frac = (baseOffset / stridePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    alpha = when {
                                        !visible -> 0f
                                        isLandscapeLayout -> (0.35f + 0.65f * frac).coerceIn(0f, 1f)
                                        else -> 1f
                                    }
                                    translationX = baseOffset - stridePx
                                    if (isBleedMorphActive) {
                                        val dissolve = ((m - 0.14f) / 0.56f).coerceIn(0f, 1f)
                                        shape = RoundedCornerShape(0.dp)
                                        clip = true
                                        compositingStrategy = if (visible && dissolve > 0.004f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                                    } else {
                                        val s = 0.93f + (0.07f * frac)
                                        scaleX = s
                                        scaleY = s
                                        val cornerPx = lerp(12.dp, 28.dp, m).toPx()
                                        shadowElevation = if (isLandscapeLayout) 0f else (20.dp * m).toPx()
                                        ambientShadowColor = Color.Black.copy(alpha = 0.60f)
                                        spotShadowColor = Color.Black.copy(alpha = 0.68f)
                                        shape = RoundedCornerShape(cornerPx)
                                        clip = true
                                        compositingStrategy = CompositingStrategy.Auto
                                    }
                                }
                                .drawWithContent {
                                    drawContent()
                                    if (isBleedMorphActive) {
                                        val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                        val dissolve = ((m - 0.14f) / 0.56f).coerceIn(0f, 1f)
                                        if (dissolve > 0.004f) {
                                            drawRect(
                                                brush = quinticBottomEraseMask,
                                                alpha = dissolve,
                                                blendMode = BlendMode.DstOut,
                                            )
                                        }
                                    }
                                }
                                .background(if (isBleedMorphActive) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!isBleedMorphActive) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.size(52.dp),
                                )
                            }
                            val art = leftCardTrack.artworkUrl
                            if (!art.isNullOrBlank()) {
                                val dataModel: Any = if (art.startsWith("/")) File(art) else art
                                val cacheKey = "mupa_cover_${leftCardTrack.id}"
                                AsyncImage(
                                    model = ImageRequest.Builder(coverContext)
                                        .data(dataModel)
                                        .size(if (isBleedMorphActive) 1024 else 768)
                                        .memoryCacheKey(cacheKey)
                                        .placeholderMemoryCacheKey(cacheKey)
                                        .crossfade(false)
                                        .build(),
                                    contentDescription = leftCardTrack.title,
                                    contentScale = ContentScale.Crop,
                                    onSuccess = {
                                        if (incoming != null && incoming.id == leftCardTrack.id) {
                                            incomingCoverReady = true
                                        }
                                    },
                                    onError = {
                                        if (incoming != null && incoming.id == leftCardTrack.id) {
                                            incomingCoverReady = true
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            if (isBleedMorphActive) {
                                                val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                                val s = 1f + (coverPlayBreath - 1f) * m
                                                scaleX = s
                                                scaleY = s
                                                rotationZ = 0f
                                            } else if (isPortraitVinylMode) {
                                                rotationZ = vinylDiscAngle.floatValue + vinylCarouselState.scratchAngleDeg
                                            } else {
                                                rotationZ = 0f
                                            }
                                        },
                                )
                            }
                            if (isPortraitVinylMode) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawBehind { drawVinylLabelFinishOverlay() },
                                )
                            }
                        }
                    }
                }
            }

            // 3.5 Scrim atas (+ scrim bawah lembut di Landscape Full Bleed agar judul & kontrol 100% kontras)
            if (showFullLayer) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusBarTopDp + if (isFullBleedMode) (if (isLandscapeLayout) 56.dp else 88.dp) else 36.dp)
                        .graphicsLayer {
                            val p = progressProvider()
                            alpha = if (isFullBleedMode) {
                                ((p - 0.45f) / 0.45f).coerceIn(0f, 1f)
                            } else {
                                MupaPlayerMorphMath.udBackdropAlpha(p)
                            }
                        }
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = if (isFullBleedMode) 0.54f else 0.42f),
                                0.55f to Color.Black.copy(alpha = if (isFullBleedMode) 0.22f else 0.12f),
                                1.0f to Color.Transparent,
                            ),
                        ),
                )
                if (isLandscapeLayout && isFullBleedMode && !track.artworkUrl.isNullOrBlank()) {
                    val meltScrimColor = if (appearance.isOledMode) Color.Black else appearance.effectiveUltraDynamicPalette.bgDeep
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(0.68f)
                            .graphicsLayer {
                                alpha = MupaPlayerMorphMath.udBackdropAlpha(progressProvider())
                            }
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.32f to meltScrimColor.copy(alpha = 0.28f),
                                    0.64f to meltScrimColor.copy(alpha = 0.68f),
                                    1.0f to meltScrimColor.copy(alpha = 0.88f),
                                ),
                            ),
                    )
                }
            }

            // 4. Full Now Playing Content (elemen masuk bertahap 35..100% fade + geser 16dp, simetris saat tutup!)
            if (showFullLayer) {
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

                // 4.2 Interactive Scrubbable Vinyl Tonearm Overlay (di atas piringan & cover agar fisik akurat & bisa ditarik untuk seek!)
                if (isPortraitVinylMode && !showInlineLyrics && !playerState.isCinemaMode && !sheetOverlayVisible) {
                    val liveProg by LocalPlaybackProgressFlow.current.collectAsStateWithLifecycle()
                    val effectiveVinylProgress = if (liveProg.durationMs > 0L) {
                        liveProg.progressFraction
                    } else {
                        playerState.progressFraction
                    }
                    val effectiveDurationMs = if (liveProg.durationMs > 0L) {
                        liveProg.durationMs
                    } else {
                        playerState.durationMs
                    }
                    MupaVinylTonearmOverlay(
                        isPlaying = playerState.isPlaying,
                        progressFraction = effectiveVinylProgress,
                        durationMs = effectiveDurationMs,
                        trackKey = track.id,
                        accentColor = appearance.effectiveUltraDynamicPalette.glow1,
                        statusBarTopDp = statusBarTopDp,
                        isPreview = false,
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
            } // Akhir wrapper Live Full Player (mupaStyleSelectorLivePlayerLayer)

            // 4.5 Menu Titik Tiga (⋮) Full Mode — ringkas, proporsional, & dirender DI ATAS mupa_morphing_cover!
            AnimatedVisibility(
                visible = topMenuOpen && sheetState.isExpanded,
                enter = fadeIn(animationSpec = MupaMotion.standardTween(150)),
                exit = fadeOut(animationSpec = MupaMotion.standardTween(120)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.34f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { topMenuOpen = false },
                        ),
                )
            }

            AnimatedVisibility(
                visible = topMenuOpen && sheetState.isExpanded,
                enter = scaleIn(
                    initialScale = 0.86f,
                    transformOrigin = TransformOrigin(1f, 0f),
                    animationSpec = MupaMotion.emphasizedTween(210),
                ) + fadeIn(animationSpec = MupaMotion.standardTween(150)),
                exit = scaleOut(
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(1f, 0f),
                    animationSpec = MupaMotion.standardTween(130),
                ) + fadeOut(animationSpec = MupaMotion.standardTween(110)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = if (isLandscapeLayout) 46.dp else 56.dp, end = 16.dp),
            ) {
                val menuShape = RoundedCornerShape(18.dp)
                Column(
                    modifier = Modifier
                        .widthIn(min = 204.dp, max = 234.dp)
                        .mupaThemeCardSurface(shape = menuShape)
                        .background(Color(0xFF0E111A).copy(alpha = 0.78f))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Buka langsung Live Full-Screen Style Selector dari titik 3 (Mupa Aura / Full Bleed / Vinyl Turntable)
                    FullPlayerMenuActionRow(
                        icon = Icons.Rounded.Layers,
                        title = "Gaya",
                        badgeText = activeFullPlayerStyle.displayName,
                        active = activeFullPlayerStyle != FullPlayerStyle.MUPA_AURA,
                        onClick = {
                            topMenuOpen = false
                            coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                            haptics.confirm()
                            styleSelectorState.open(activeFullPlayerStyle)
                        },
                    )

                    val sleepBadge = when {
                        playerState.sleepTimerEndOfTrack -> "Akhir Lagu"
                        playerState.sleepTimerRemainingSeconds != null -> {
                            val rem = playerState.sleepTimerRemainingSeconds
                            val base = if (rem >= 60) "${(rem + 59) / 60}m" else "0:${rem.toString().padStart(2, '0')}"
                            if (playerState.sleepTimerPaused) "$base · Jeda" else base
                        }
                        playerState.sleepTimerMinutes != null -> "${playerState.sleepTimerMinutes}m"
                        else -> "Mati"
                    }
                    FullPlayerMenuActionRow(
                        icon = Icons.Rounded.Timer,
                        title = "Timer tidur Pro",
                        badgeText = sleepBadge,
                        active = playerState.sleepTimerMinutes != null || playerState.sleepTimerEndOfTrack,
                        onClick = {
                            topMenuOpen = false
                            showSleepTimerSheet = true
                        },
                    )

                    val studioBadge = formatStudioSpeedPitchBadge(
                        speed = playerState.playbackSpeed,
                        pitch = playerState.playbackPitch,
                    )
                    FullPlayerMenuActionRow(
                        icon = Icons.Rounded.Speed,
                        title = "Kecepatan & Nada",
                        badgeText = studioBadge ?: "1.0×",
                        active = studioBadge != null,
                        onClick = {
                            topMenuOpen = false
                            onOpenOverlay(PlayerOverlayPane.EQUALIZER)
                        },
                    )

                    if (track.sourceType == AudioSourceType.STREAMING) {
                        val prog = playerState.currentTrackDownloadProgress
                        val dlTitle = when {
                            prog != null -> "Unduh ${(prog * 100).toInt().coerceIn(1, 99)}%"
                            playerState.isCurrentTrackDownloaded -> "Hapus Offline"
                            playerState.isCurrentTrackInLocalImports -> "Di Perangkat"
                            else -> "Simpan Offline"
                        }
                        val dlBadge = when {
                            prog != null -> null
                            playerState.isCurrentTrackDownloaded -> "Aktif"
                            playerState.isCurrentTrackInLocalImports -> "Lokal"
                            else -> null
                        }
                        FullPlayerMenuActionRow(
                            icon = if (playerState.isCurrentTrackDownloaded || playerState.isCurrentTrackInLocalImports) {
                                Icons.Rounded.DownloadDone
                            } else {
                                Icons.Rounded.DownloadForOffline
                            },
                            title = dlTitle,
                            badgeText = dlBadge,
                            active = playerState.isCurrentTrackDownloaded || playerState.isCurrentTrackInLocalImports,
                            onClick = {
                                topMenuOpen = false
                                if (prog == null) onToggleDownloadCurrent()
                            },
                        )
                    }

                    if (showInlineLyrics) {
                        FullPlayerMenuActionRow(
                            icon = Icons.Rounded.Lyrics,
                            title = "Sumber Lirik",
                            badgeText = if (playerState.lyricsOffsetMs != 0L) "${playerState.lyricsOffsetMs}ms" else null,
                            active = playerState.lyricsOffsetMs != 0L,
                            onClick = {
                                topMenuOpen = false
                                showLyricsSourcesSheet = true
                            },
                        )
                    }

                    FullPlayerMenuActionRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Equalizer",
                        badgeText = playerState.eqPreset.takeIf { it != com.xeno.mupa.playback.eq.EqPreset.FLAT }?.label,
                        active = playerState.eqPreset != com.xeno.mupa.playback.eq.EqPreset.FLAT,
                        onClick = {
                            topMenuOpen = false
                            onOpenOverlay(PlayerOverlayPane.EQUALIZER)
                        },
                    )

                    FullPlayerMenuActionRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "DNA Lagu",
                        badgeText = null,
                        active = showSongDnaSheet,
                        onClick = {
                            topMenuOpen = false
                            showSongDnaSheet = true
                        },
                    )

                    FullPlayerMenuActionRow(
                        icon = Icons.Rounded.Movie,
                        title = "Cinema",
                        badgeText = null,
                        active = playerState.isCinemaMode,
                        onClick = {
                            topMenuOpen = false
                            onOpenCinema()
                        },
                    )
                }
            }

                if (showSongDnaSheet) {
                    MupaSongDnaSheet(
                        track = track,
                        listeningStats = listeningStats,
                        isDownloadedOffline = playerState.isCurrentTrackDownloaded,
                        onDismiss = { showSongDnaSheet = false },
                        onStartSimilarRadio = { onStartSimilarRadio(track) },
                    )
                }

                if (styleSelectorState.isVisible && sheetState.isExpanded) {
                    MupaStyleSelectorPreviewHost(
                        styleSelectorState = styleSelectorState,
                        activeFullPlayerStyle = activeFullPlayerStyle,
                        track = track,
                        stripArtistName = stripArtistName,
                        playerState = playerState,
                        positionProvider = positionProvider,
                        containerMaxWidth = containerMaxWidth,
                        containerMaxHeight = containerMaxHeight,
                        statusBarTopDp = statusBarTopDp,
                        isLandscapeLayout = isLandscapeLayout,
                        ambientBleedBitmap = ambientBleedBitmap,
                        quinticBottomEraseMask = quinticBottomEraseMask,
                        quinticRightEraseMask = quinticRightEraseMask,
                        onSelectFullPlayerStyle = onSelectFullPlayerStyle,
                    )
                }

                // 5. Sheet Antrean & Equalizer (2-frame pre-mount warm-up, Emphasized Decelerate)
            AnimatedVisibility(
                visible = sheetOverlayVisible && sheetState.isExpanded,
                enter = slideInVertically(
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationSheetMs),
                    initialOffsetY = { it / 6 },
                ) + fadeIn(MupaMotion.standardTween(MupaMotion.DurationShortMs)),
                exit = slideOutVertically(
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationShortMs),
                    targetOffsetY = { it / 8 },
                ) + fadeOut(MupaMotion.standardTween(MupaMotion.DurationShortMs)),
            ) {
                when (renderedSheetOverlay) {
                    PlayerOverlayPane.QUEUE -> MupaQueueOverlay(
                        queue = playerState.queue,
                        currentIndex = playerState.currentIndex,
                        stripArtistName = stripArtistName,
                        queueSourceLabel = playerState.queueSource.displayLabel,
                        trackBpms = playerState.trackBpms,
                        superCrossfadeEnabled = playerState.superCrossfadeEnabled,
                        superCrossfadeStatusLabel = playerState.superCrossfadeStatusLabel,
                        isOptimizingQueueBpm = playerState.isOptimizingQueueBpm,
                        onOptimizeQueueByBpm = onOptimizeQueueByBpm,
                        manualQueueCount = playerState.manualQueueCount,
                        smartPickIds = playerState.smartPickIds,
                        isSmartPickerEnabled = playerState.isSmartPickerEnabled,
                        isSmartPickerLoading = playerState.isSmartPickerLoading,
                        onToggleSmartPicker = onToggleSmartPicker,
                        onClearManualQueue = onClearManualQueue,
                        onSelectIndex = onSelectQueueIndex,
                        onMoveItem = onMoveQueueItem,
                        onRemoveItem = onRemoveQueueItem,
                        onClearUpcoming = onClearUpcomingQueue,
                        onClose = onCloseOverlay,
                    )
                    PlayerOverlayPane.EQUALIZER -> MupaEqualizerOverlay(
                        activePreset = playerState.eqPreset,
                        bandGainsDb = playerState.eqGainsDb,
                        onSelectPreset = onSelectEqPreset,
                        onBandGainChange = onEqBandChange,
                        onReset = onResetEq,
                        onClose = onCloseOverlay,
                        subBassPunchDb = playerState.eqSubBassDb,
                        onSubBassPunchChange = onSubBassPunchChange,
                        activeAudioProfileLabel = playerState.activeAudioProfileLabel,
                        volumeBoostPercent = playerState.volumeBoostPercent,
                        onVolumeBoostChange = onVolumeBoostChange,
                        playbackSpeed = playerState.playbackSpeed,
                        onPlaybackSpeedChange = onSetPlaybackSpeed,
                        playbackPitch = playerState.playbackPitch,
                        onPlaybackPitchChange = onSetPlaybackPitch,
                        onApplySpeedAndPitch = onApplySpeedAndPitch,
                        isPerSongTuningEnabled = playerState.isPerSongTuningEnabled,
                        onTogglePerSongTuning = onTogglePerSongTuning,
                        autoEqQuery = playerState.autoEqQuery,
                        autoEqResults = playerState.autoEqResults,
                        isSearchingAutoEq = playerState.isSearchingAutoEq,
                        activeAutoEqName = playerState.activeAutoEqName,
                        onAutoEqQueryChange = onAutoEqQueryChange,
                        onApplyAutoEqEntry = onApplyAutoEqEntry,
                        activeOutputRouteName = playerState.activeOutputRouteName,
                        activeOutputCodecLabel = playerState.activeOutputCodecLabel,
                    )
                    else -> Unit
                }
            }

            // 6. Mode Cinema Layar Penuh
            AnimatedVisibility(
                visible = playerState.isCinemaMode,
                enter = fadeIn(MupaMotion.emphasizedTween(280)),
                exit = fadeOut(MupaMotion.standardTween(200)),
            ) {
                MupaCinemaOverlay(
                    track = track,
                    stripArtistName = stripArtistName,
                    playerState = playerState,
                    positionProvider = positionProvider,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSkipNext = onSkipNext,
                    onSkipPrevious = onSkipPrevious,
                    onExitCinema = onCloseCinema,
                )
            }
        }
    }
}

private fun buildFullCoverGestureModifier(
    sheetState: MupaPlayerSheetState,
    density: androidx.compose.ui.unit.Density,
    haptics: com.xeno.mupa.core.designsystem.haptic.MupaHaptics,
    coverScope: kotlinx.coroutines.CoroutineScope,
    styleSelectorState: MupaStyleSelectorState,
    vinylCarouselState: MupaVinylCarouselState,
    fullCoverDragAnim: Animatable<Float, *>,
    coverCarouselAnim: Animatable<Float, *>,
    fullWidthPx: Float,
    fullHeightPx: Float,
    statusTopPx: Float,
    fullCoverSizePx: Float,
    coverSlideStridePx: Float,
    coverMaxDragPx: Float,
    coverSwipeDeadZonePx: Float,
    coverSkipThresholdPx: Float,
    safeMinDownDragPx: Float,
    collapseVelocityThreshold: Float,
    stayExpandedThreshold: Float,
    isLandscapeLayout: Boolean,
    sheetOverlayVisible: Boolean,
    isCinemaMode: Boolean,
    showInlineLyrics: Boolean,
    swipeSensitivity: Int,
    hostOriginXProvider: () -> Float,
    hostOriginYProvider: () -> Float,
    gestureZoneOffsetXProvider: () -> Float,
    gestureZoneOffsetYProvider: () -> Float,
    onGestureZoneOffset: (Float, Float) -> Unit,
    activeFullPlayerStyleProvider: () -> FullPlayerStyle,
    nextPreviewProvider: () -> Track?,
    prevPreviewProvider: () -> Track?,
    trackArtUrlProvider: () -> String?,
    playerIsPlayingProvider: () -> Boolean,
    playerDurationMsProvider: () -> Long,
    playerProgressFractionProvider: () -> Float,
    hasIncomingCoverProvider: () -> Boolean,
    onSetTransitionDir: (Int) -> Unit,
    onStartCarouselHandoff: (Float, Float, Track) -> Unit,
    onSetFallbackSwipeStart: (Float, Float) -> Unit,
    onRawSkipNext: () -> Unit,
    onRawSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
): Modifier = Modifier
    .onGloballyPositioned { coords ->
        val pos = coords.positionInRoot()
        onGestureZoneOffset(pos.x - hostOriginXProvider(), pos.y - hostOriginYProvider())
    }
    .pointerInput(
        sheetState,
        fullWidthPx,
        fullHeightPx,
        fullCoverSizePx,
        isLandscapeLayout,
        sheetOverlayVisible,
        isCinemaMode,
        showInlineLyrics,
        swipeSensitivity,
    ) {
        val velocityTracker = VelocityTracker()
        val topBarClearancePx = with(density) { 104.dp.toPx() }
        val tonearmGrabRadiusPx = with(density) { 26.dp.toPx() }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.isConsumed || sheetState.progress < 0.5f || isCinemaMode || sheetOverlayVisible || showInlineLyrics || styleSelectorState.isVisible) {
                return@awaitEachGesture
            }
            val isPortraitVinylAtDown = activeFullPlayerStyleProvider() == FullPlayerStyle.VINYL_TURNTABLE && !isLandscapeLayout
            val durAtDown = playerDurationMsProvider()
            if (isPortraitVinylAtDown && sheetState.progress >= 0.92f && durAtDown > 0L) {
                val rootDownPos = Offset(down.position.x + gestureZoneOffsetXProvider(), down.position.y + gestureZoneOffsetYProvider())
                val metrics = computeVinylStageMetrics(
                    maxWidthPx = fullWidthPx,
                    maxHeightPx = fullHeightPx,
                    statusBarTopPx = statusTopPx,
                    topBarClearancePx = topBarClearancePx,
                )
                val curArmAngle = if (playerIsPlayingProvider()) {
                    metrics.leadInAngle + (metrics.leadOutAngle - metrics.leadInAngle) * playerProgressFractionProvider().coerceIn(0f, 1f)
                } else {
                    -14f
                }
                if (isPointOnVinylTonearm(rootDownPos, metrics, curArmAngle, tonearmGrabRadiusPx)) {
                    down.consume()
                    val startAngle = curArmAngle.coerceIn(metrics.leadInAngle, metrics.leadOutAngle)
                    val initialFingerAngle = tonearmPointerAngleDeg(rootDownPos, metrics.pivotOffset)
                    val grabOffset = startAngle - initialFingerAngle
                    val span = (metrics.leadOutAngle - metrics.leadInAngle).coerceAtLeast(1f)
                    var lastTickBucket = -1L
                    vinylCarouselState.isTonearmScrubbing = true
                    vinylCarouselState.tonearmScrubAngleDeg = startAngle
                    vinylCarouselState.tonearmScrubMs = (((startAngle - metrics.leadInAngle) / span).coerceIn(0f, 1f) * durAtDown).toLong()
                    haptics.confirm()
                    val heldAnimJob = coverScope.launch {
                        val anim = Animatable(vinylCarouselState.tonearmScrubHeld)
                        anim.animateTo(1f, tween(160)) { vinylCarouselState.tonearmScrubHeld = value }
                    }
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            ch.consume()
                            val pt = Offset(ch.position.x + gestureZoneOffsetXProvider(), ch.position.y + gestureZoneOffsetYProvider())
                            val nextAngle = (tonearmPointerAngleDeg(pt, metrics.pivotOffset) + grabOffset)
                                .coerceIn(metrics.leadInAngle, metrics.leadOutAngle)
                            vinylCarouselState.tonearmScrubAngleDeg = nextAngle
                            val frac = ((nextAngle - metrics.leadInAngle) / span).coerceIn(0f, 1f)
                            val ms = (frac * durAtDown).toLong()
                            vinylCarouselState.tonearmScrubMs = ms
                            val bucket = ms / 10_000L
                            if (bucket != lastTickBucket) {
                                if (lastTickBucket >= 0L) haptics.tick()
                                lastTickBucket = bucket
                            }
                        }
                    } finally {
                        heldAnimJob.cancel()
                        val finalMs = vinylCarouselState.tonearmScrubMs.coerceIn(0L, durAtDown)
                        onSeekTo(finalMs)
                        vinylCarouselState.isTonearmScrubbing = false
                        coverScope.launch {
                            delay(360L)
                            val anim = Animatable(vinylCarouselState.tonearmScrubHeld)
                            anim.animateTo(0f, tween(280)) { vinylCarouselState.tonearmScrubHeld = value }
                            if (!vinylCarouselState.isTonearmScrubbing) {
                                vinylCarouselState.tonearmScrubMs = -1L
                            }
                        }
                    }
                    return@awaitEachGesture
                }
            }
            val startX = down.position.x
            val startY = down.position.y
            val downUptimeMs = down.uptimeMillis
            val longPressTimeoutMs = 460L
            val longPressSlopPx = with(density) { 14.dp.toPx() }
            var lastY = startY
            var currentDragDx = 0f
            var lockMode = 0
            var longPressTriggered = false
            var thresholdHapticFired = false
            var vinylSkipDispatched = false
            velocityTracker.resetTracking()
            velocityTracker.addPosition(down.uptimeMillis, down.position)

            try {
                while (true) {
                    val event = if (lockMode == 0 && !longPressTriggered) {
                        val elapsed = android.os.SystemClock.uptimeMillis() - downUptimeMs
                        val remaining = (longPressTimeoutMs - elapsed).coerceAtLeast(1L)
                        val timedEvent = withTimeoutOrNull(remaining) { awaitPointerEvent() }
                        if (timedEvent == null) {
                            longPressTriggered = true
                            currentDragDx = 0f
                            lockMode = 0
                            coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                            haptics.confirm()
                            styleSelectorState.open(activeFullPlayerStyleProvider())
                            break
                        }
                        timedEvent
                    } else {
                        awaitPointerEvent()
                    }
                    if (styleSelectorState.isVisible) {
                        currentDragDx = 0f
                        lockMode = 0
                        coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val activeStyleNow = activeFullPlayerStyleProvider()
                    val isPortraitVinylNow = activeStyleNow == FullPlayerStyle.VINYL_TURNTABLE && !isLandscapeLayout
                    val isPortraitBleedNow = activeStyleNow == FullPlayerStyle.FULL_BLEED &&
                        !isLandscapeLayout &&
                        !trackArtUrlProvider().isNullOrBlank()
                    val activeStridePx = if (isPortraitBleedNow) fullWidthPx else coverSlideStridePx
                    val activeMaxDragPx = (activeStridePx * 0.94f).coerceAtLeast(coverMaxDragPx)
                    if (!change.pressed) {
                        val vel = velocityTracker.calculateVelocity()
                        if (lockMode == 1) {
                            sheetState.onDragEnd(
                                velocityYPxPerSec = vel.y,
                                collapseVelocityThreshold = collapseVelocityThreshold,
                                stayExpandedMinProgress = stayExpandedThreshold,
                            )
                        } else if (lockMode == 2) {
                            val finalDx = currentDragDx
                            val releaseP = (kotlin.math.abs(finalDx) / activeStridePx.coerceAtLeast(1f)).coerceIn(0.05f, 0.92f)
                            val triggerNext = (finalDx <= -coverSkipThresholdPx || (finalDx < -coverSwipeDeadZonePx && vel.x <= -550f))
                            val triggerPrev = (finalDx >= coverSkipThresholdPx || (finalDx > coverSwipeDeadZonePx && vel.x >= 550f))

                            if (triggerNext) {
                                onSetTransitionDir(1)
                                val preview = nextPreviewProvider()
                                if (!thresholdHapticFired) haptics.tick()
                                if (isPortraitVinylNow) {
                                    val vinylDiscDiameter = minOf(fullWidthPx * 1.24f, fullHeightPx * 0.64f).coerceAtLeast(1f)
                                    val vinylStridePx = computeVinylDiscSpacingPx(fullWidthPx, fullWidthPx * 0.14f, vinylDiscDiameter * 0.5f)
                                    val releaseVelSteps = (-vel.x / vinylStridePx.coerceAtLeast(1f)).coerceIn(0f, 5.5f)
                                    vinylSkipDispatched = true
                                    if (preview != null) {
                                        vinylCarouselState.triggerOptimisticSkip(
                                            dir = 1,
                                            velocityStepsPerSec = releaseVelSteps,
                                            expectedTrackId = preview.id,
                                        )
                                        onRawSkipNext()
                                    } else {
                                        vinylCarouselState.cancelDrag(velocityStepsPerSec = releaseVelSteps)
                                    }
                                } else {
                                    val releaseVelNorm = (-vel.x / activeStridePx.coerceAtLeast(1f)).coerceIn(0f, 5.5f)
                                    if (preview != null) {
                                        coverScope.launch {
                                            coverCarouselAnim.snapTo(releaseP)
                                            onStartCarouselHandoff(releaseP, releaseVelNorm, preview)
                                            fullCoverDragAnim.snapTo(0f)
                                        }
                                    } else {
                                        onSetFallbackSwipeStart(releaseP, releaseVelNorm)
                                        coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                                    }
                                    onRawSkipNext()
                                }
                            } else if (triggerPrev) {
                                onSetTransitionDir(-1)
                                val preview = prevPreviewProvider()
                                if (!thresholdHapticFired) haptics.tick()
                                if (isPortraitVinylNow) {
                                    val vinylDiscDiameter = minOf(fullWidthPx * 1.24f, fullHeightPx * 0.64f).coerceAtLeast(1f)
                                    val vinylStridePx = computeVinylDiscSpacingPx(fullWidthPx, fullWidthPx * 0.14f, vinylDiscDiameter * 0.5f)
                                    val releaseVelSteps = (-vel.x / vinylStridePx.coerceAtLeast(1f)).coerceIn(-5.5f, 0f)
                                    vinylSkipDispatched = true
                                    if (preview != null) {
                                        vinylCarouselState.triggerOptimisticSkip(
                                            dir = -1,
                                            velocityStepsPerSec = releaseVelSteps,
                                            expectedTrackId = preview.id,
                                        )
                                        onRawSkipPrev()
                                    } else {
                                        vinylCarouselState.cancelDrag(velocityStepsPerSec = releaseVelSteps)
                                    }
                                } else {
                                    val releaseVelNorm = (vel.x / activeStridePx.coerceAtLeast(1f)).coerceIn(0f, 5.5f)
                                    if (preview != null) {
                                        coverScope.launch {
                                            coverCarouselAnim.snapTo(releaseP)
                                            onStartCarouselHandoff(releaseP, releaseVelNorm, preview)
                                            fullCoverDragAnim.snapTo(0f)
                                        }
                                    } else {
                                        onSetFallbackSwipeStart(releaseP, releaseVelNorm)
                                        coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                                    }
                                    onRawSkipPrev()
                                }
                            } else {
                                if (isPortraitVinylNow) {
                                    val vinylDiscDiameter = minOf(fullWidthPx * 1.24f, fullHeightPx * 0.64f).coerceAtLeast(1f)
                                    val vinylStridePx = computeVinylDiscSpacingPx(fullWidthPx, fullWidthPx * 0.14f, vinylDiscDiameter * 0.5f)
                                    vinylCarouselState.cancelDrag(
                                        velocityStepsPerSec = (-vel.x / vinylStridePx.coerceAtLeast(1f)).coerceIn(-4f, 4f),
                                    )
                                } else {
                                    coverScope.launch {
                                        fullCoverDragAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.96f,
                                                stiffness = 380f,
                                            ),
                                            initialVelocity = vel.x,
                                        )
                                    }
                                }
                            }
                        }
                        break
                    }
                    val totalDx = change.position.x - startX
                    val totalDy = change.position.y - startY
                    if (lockMode == 0) {
                        val absDx = kotlin.math.abs(totalDx)
                        val absDy = kotlin.math.abs(totalDy)
                        if (absDx >= coverSwipeDeadZonePx && absDx > absDy * 1.25f) {
                            lockMode = 2
                            if (isPortraitVinylNow) {
                                vinylCarouselState.beginDrag()
                            }
                        } else if (totalDy >= safeMinDownDragPx && totalDy > absDx * 1.35f) {
                            lockMode = 1
                            lastY = change.position.y
                            sheetState.onDragStart()
                        } else if (absDx > longPressSlopPx || absDy > longPressSlopPx) {
                            longPressTriggered = true
                        }
                    }
                    if (lockMode == 1) {
                        change.consume()
                        val dy = change.position.y - lastY
                        lastY = change.position.y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        sheetState.onDragDelta(dy)
                    } else if (lockMode == 2) {
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        currentDragDx = totalDx.coerceIn(-activeMaxDragPx, activeMaxDragPx)
                        val absDrag = kotlin.math.abs(currentDragDx)
                        if (!thresholdHapticFired && absDrag >= coverSkipThresholdPx) {
                            thresholdHapticFired = true
                            haptics.tick()
                        } else if (thresholdHapticFired && absDrag < coverSkipThresholdPx * 0.72f) {
                            thresholdHapticFired = false
                        }
                        if (isPortraitVinylNow) {
                            val vinylDiscDiameter = minOf(fullWidthPx * 1.24f, fullHeightPx * 0.64f).coerceAtLeast(1f)
                            val vinylStridePx = computeVinylDiscSpacingPx(fullWidthPx, fullWidthPx * 0.14f, vinylDiscDiameter * 0.5f)
                            vinylCarouselState.updateDrag(
                                totalDxPx = currentDragDx,
                                stridePx = vinylStridePx,
                                hasPrev = prevPreviewProvider() != null,
                                hasNext = nextPreviewProvider() != null,
                                discDiameterPx = vinylDiscDiameter,
                            )
                        } else {
                            coverScope.launch { fullCoverDragAnim.snapTo(currentDragDx) }
                        }
                    }
                }
            } finally {
                if (vinylCarouselState.isDragging && !vinylSkipDispatched) {
                    vinylCarouselState.cancelDrag()
                }
                if (lockMode == 2 && currentDragDx != 0f && !hasIncomingCoverProvider() && !vinylSkipDispatched) {
                    coverScope.launch {
                        fullCoverDragAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    }
                }
            }
        }
    }

@Composable
private fun MupaStyleSelectorPreviewHost(
    styleSelectorState: MupaStyleSelectorState,
    activeFullPlayerStyle: FullPlayerStyle,
    track: Track,
    stripArtistName: Boolean,
    playerState: MupaPlayerUiState,
    positionProvider: () -> Long,
    containerMaxWidth: Dp,
    containerMaxHeight: Dp,
    statusBarTopDp: Dp,
    isLandscapeLayout: Boolean,
    ambientBleedBitmap: Bitmap?,
    quinticBottomEraseMask: Brush,
    quinticRightEraseMask: Brush,
    onSelectFullPlayerStyle: (FullPlayerStyle) -> Unit,
) {
    val appearance = LocalMupaAppearance.current
    val coverContext = LocalContext.current
    val previewUdPalette = appearance.effectiveUltraDynamicPalette
    val previewMeltBase = if (appearance.isOledMode) Color.Black else previewUdPalette.bgDeep
    val previewPlayerState = remember(playerState) {
        playerState.copy(activeOverlay = PlayerOverlayPane.NONE, isCinemaMode = false)
    }
    MupaFullPlayerStylePickerOverlay(
        selectorState = styleSelectorState,
        currentStyle = activeFullPlayerStyle,
        accentColor = previewUdPalette.glow1,
        onSelectStyle = onSelectFullPlayerStyle,
        previewContent = { previewStyle ->
            Box(modifier = Modifier.fillMaxSize()) {
                UltraDynamicBackground(
                    palette = previewUdPalette,
                    headerOnly = false,
                    enableDrift = false,
                    isPlaying = false,
                )

                when (previewStyle) {
                    FullPlayerStyle.FULL_BLEED -> {
                        val artUrl = track.artworkUrl
                        if (!artUrl.isNullOrBlank()) {
                            ambientBleedBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    filterQuality = FilterQuality.Low,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = 1.12f
                                            scaleY = 1.12f
                                        },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        if (isLandscapeLayout) {
                                            Brush.horizontalGradient(
                                                0.0f to previewMeltBase.copy(alpha = 0.16f),
                                                0.45f to previewMeltBase.copy(alpha = 0.38f),
                                                0.80f to previewMeltBase.copy(alpha = 0.68f),
                                                1.0f to previewMeltBase.copy(alpha = 0.80f),
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                0.0f to Color.Transparent,
                                                0.42f to Color.Transparent,
                                                0.58f to previewMeltBase.copy(alpha = 0.36f),
                                                0.78f to previewMeltBase.copy(alpha = 0.68f),
                                                1.0f to previewMeltBase.copy(alpha = 0.84f),
                                            )
                                        },
                                    ),
                            )
                            val dataModel: Any = if (artUrl.startsWith("/")) File(artUrl) else artUrl
                            val cacheKey = "mupa_cover_${track.id}"
                            AsyncImage(
                                model = ImageRequest.Builder(coverContext)
                                    .data(dataModel)
                                    .size(768)
                                    .memoryCacheKey(cacheKey)
                                    .placeholderMemoryCacheKey(cacheKey)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .then(
                                        if (isLandscapeLayout) {
                                            Modifier
                                                .fillMaxWidth(0.58f)
                                                .fillMaxHeight()
                                        } else {
                                            Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight(0.70f)
                                        },
                                    )
                                    .graphicsLayer {
                                        compositingStrategy = CompositingStrategy.Offscreen
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = if (isLandscapeLayout) quinticRightEraseMask else quinticBottomEraseMask,
                                            blendMode = BlendMode.DstOut,
                                        )
                                    },
                            )
                        }
                    }

                    FullPlayerStyle.VINYL_TURNTABLE -> {
                        if (!isLandscapeLayout) {
                            MupaVinylTurntableStage(
                                artworkUrl = track.artworkUrl,
                                title = track.title,
                                isPlaying = true,
                                progressFraction = playerState.progressFraction.coerceIn(0.15f, 0.75f),
                                accentColor = previewUdPalette.glow1,
                                statusBarTopDp = statusBarTopDp,
                                isPreview = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    FullPlayerStyle.MUPA_AURA -> Unit
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusBarTopDp + if (previewStyle == FullPlayerStyle.FULL_BLEED) 88.dp else 36.dp)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = if (previewStyle == FullPlayerStyle.FULL_BLEED) 0.54f else 0.42f),
                                0.55f to Color.Black.copy(alpha = if (previewStyle == FullPlayerStyle.FULL_BLEED) 0.22f else 0.12f),
                                1.0f to Color.Transparent,
                            ),
                        ),
                )

                FullNowPlayingContent(
                    track = track,
                    stripArtistName = stripArtistName,
                    playerState = previewPlayerState,
                    progressProvider = { 1f },
                    positionProvider = positionProvider,
                    maxWidthDp = containerMaxWidth,
                    maxHeightDp = containerMaxHeight,
                    renderEmbeddedCover = previewStyle == FullPlayerStyle.MUPA_AURA ||
                        (previewStyle == FullPlayerStyle.VINYL_TURNTABLE && isLandscapeLayout),
                    onCollapse = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFavorite = {},
                    onToggleLyrics = {},
                    onOpenQueue = {},
                    onOpenEqualizer = {},
                    onOpenCinema = {},
                    onAdjustLyricsOffset = {},
                    onResetLyricsOffset = {},
                    onCycleSleepTimer = {},
                    fullPlayerStyle = previewStyle,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVinylLabelFinishOverlay() {
    val r = size.minDimension * 0.5f
    if (r <= 1f) return
    val c = Offset(r, r)
    // Rim tepi halus label
    drawCircle(
        color = Color.White.copy(alpha = 0.20f),
        radius = (r - 0.5.dp.toPx()).coerceAtLeast(1f),
        center = c,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
    )
    // Cincin tekan kertas label tengah
    val paperR = r * 0.28f
    drawCircle(
        color = Color.Black.copy(alpha = 0.28f),
        radius = paperR,
        center = c,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.12f),
        radius = (paperR - 1.dp.toPx()).coerceAtLeast(1f),
        center = c,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.6.dp.toPx()),
    )
    // Spindle logam tengah
    val spindleOuterR = (size.minDimension * 0.048f).coerceIn(4.5.dp.toPx(), 9.dp.toPx())
    val spindleInnerR = spindleOuterR * 0.44f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFECEDF2), Color(0xFF8C909C), Color(0xFF32353F)),
            center = c,
            radius = spindleOuterR,
        ),
        radius = spindleOuterR,
        center = c,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.42f),
        radius = spindleOuterR,
        center = c,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.85.dp.toPx()),
    )
    drawCircle(
        color = Color(0xFF070709),
        radius = spindleInnerR,
        center = c,
    )
}
