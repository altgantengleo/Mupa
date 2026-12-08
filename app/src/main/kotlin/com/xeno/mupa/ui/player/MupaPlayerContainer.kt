package com.xeno.mupa.ui.player

import androidx.activity.compose.BackHandler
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
    onCycleSleepTimer: () -> Unit,
    onSetSleepTimerMinutes: (Int?) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onAdjustSleepTimer: (Int) -> Unit = {},
    onToggleSleepTimerPaused: () -> Unit = {},
    onCyclePlaybackSpeed: () -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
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
    swipeSensitivity: Int = 1,
    fullPlayerStyle: FullPlayerStyle = FullPlayerStyle.MUPA_AURA,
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

    val skipNextWithDir: () -> Unit = {
        trackTransitionDir = 1
        onSkipNext()
    }
    val skipPreviousWithDir: () -> Unit = {
        trackTransitionDir = -1
        onSkipPrevious()
    }
    val latestSkipNext by rememberUpdatedState(skipNextWithDir)
    val latestSkipPrev by rememberUpdatedState(skipPreviousWithDir)

    // Back bertahap: Cinema -> Overlay (Queue/EQ/Lyrics) -> Full -> Mini
    BackHandler(enabled = playerState.isCinemaMode || sheetState.isExpanded) {
        when {
            playerState.isCinemaMode -> onCloseCinema()
            playerState.activeOverlay != PlayerOverlayPane.NONE -> onCloseOverlay()
            else -> sheetState.collapse()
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
        val isThermalSaver by com.xeno.mupa.performance.MupaThermalGovernor.isThermalSaverActive.collectAsStateWithLifecycle()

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
                                latestSkipNext()
                            } else if (finalDx >= miniSkipThresholdPx) {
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
                        miniSwipeDragPx = (totalDx * 0.65f).coerceIn(-miniMaxOffsetPx, miniMaxOffsetPx)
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
                if (sheetState.progress < 0.2f || playerState.isCinemaMode || sheetOverlayVisible) {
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

        // State deck carousel dideklarasikan sebelum gesture modifier agar saat jari dilepas bisa langsung handoff 0ms!
        val coverContext = LocalContext.current
        val coverSilkyEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
        var settledCoverTrack by remember { mutableStateOf(track) }
        var incomingCoverTrack by remember { mutableStateOf<Track?>(null) }
        var incomingCoverReady by remember { mutableStateOf(false) }
        var pendingCoverStartProgress by remember { mutableFloatStateOf(0f) }
        val coverCarouselAnim = remember { Animatable(1f) }

        val fullCoverGestureModifier = Modifier.pointerInput(
            sheetState,
            fullHeightPx,
            fullCoverSizePx,
            sheetOverlayVisible,
            playerState.isCinemaMode,
            showInlineLyrics,
            swipeSensitivity,
        ) {
            val velocityTracker = VelocityTracker()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (sheetState.progress < 0.5f || playerState.isCinemaMode || sheetOverlayVisible || showInlineLyrics) {
                    return@awaitEachGesture
                }
                val startX = down.position.x
                val startY = down.position.y
                var lastY = startY
                var currentDragDx = 0f
                var lockMode = 0 // 0=belum terkunci, 1=vertikal (ciutkan), 2=horizontal (next/prev)
                velocityTracker.resetTracking()
                velocityTracker.addPosition(down.uptimeMillis, down.position)

                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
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
                                val releaseP = (kotlin.math.abs(finalDx) / coverSlideStridePx).coerceIn(0.05f, 0.92f)
                                val triggerNext = (finalDx <= -coverSkipThresholdPx || (finalDx < -coverSwipeDeadZonePx && vel.x <= -550f))
                                val triggerPrev = (finalDx >= coverSkipThresholdPx || (finalDx > coverSwipeDeadZonePx && vel.x >= 550f))

                                if (triggerNext) {
                                    trackTransitionDir = 1
                                    val preview = latestNextPreview
                                    haptics.tick()
                                    if (preview != null) {
                                        // v2.8 Aura Zero-Blink Fix: snap coverCarouselAnim ke releaseP SEBELUM
                                        // mengaktifkan slideActive & mereset fullCoverDragAnim agar 0-frame loncat/blink!
                                        coverScope.launch {
                                            coverCarouselAnim.snapTo(releaseP)
                                            pendingCoverStartProgress = releaseP
                                            incomingCoverTrack = preview
                                            incomingCoverReady = true
                                            fullCoverDragAnim.snapTo(0f)
                                        }
                                    } else {
                                        swipeReleaseStartProgress = releaseP
                                        coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                                    }
                                    latestSkipNext()
                                } else if (triggerPrev) {
                                    trackTransitionDir = -1
                                    val preview = latestPrevPreview
                                    haptics.tick()
                                    if (preview != null) {
                                        coverScope.launch {
                                            coverCarouselAnim.snapTo(releaseP)
                                            pendingCoverStartProgress = releaseP
                                            incomingCoverTrack = preview
                                            incomingCoverReady = true
                                            fullCoverDragAnim.snapTo(0f)
                                        }
                                    } else {
                                        swipeReleaseStartProgress = releaseP
                                        coverScope.launch { fullCoverDragAnim.snapTo(0f) }
                                    }
                                    latestSkipPrev()
                                } else {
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
                            break
                        }
                        val totalDx = change.position.x - startX
                        val totalDy = change.position.y - startY
                        if (lockMode == 0) {
                            val absDx = kotlin.math.abs(totalDx)
                            val absDy = kotlin.math.abs(totalDy)
                            if (absDx >= coverSwipeDeadZonePx && absDx > absDy * 1.25f) {
                                lockMode = 2
                            } else if (totalDy >= safeMinDownDragPx && totalDy > absDx * 1.35f) {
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
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            currentDragDx = totalDx.coerceIn(-coverMaxDragPx, coverMaxDragPx)
                            coverScope.launch { fullCoverDragAnim.snapTo(currentDragDx) }
                        }
                    }
                } finally {
                    if (lockMode == 2 && currentDragDx != 0f && incomingCoverTrack == null) {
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

        val coverLyricsAlpha by animateFloatAsState(
            targetValue = if (showInlineLyrics && sheetState.isExpanded && !isLandscapeLayout) 0f else 1f,
            animationSpec = MupaMotion.standardTween(220),
            label = "singleCoverLyricsFade",
        )
        val isFullBleedMode = fullPlayerStyle == FullPlayerStyle.FULL_BLEED
        val bleedContext = LocalContext.current
        // Pre-warm bitmap ambient blur 96px DI LUAR showFullLayer agar sudah siap di RAM sebelum jari menyentuh Mini Player (0 lag frame-1!)
        val bleedArtUrl = track.artworkUrl
        var ambientBleedBitmap by remember { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(bleedArtUrl, isFullBleedMode) {
            if (!isFullBleedMode || bleedArtUrl.isNullOrBlank()) return@LaunchedEffect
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
            // 1. Latar Ultra Dynamic Full Now Playing (+ kanvas ambient pre-blur Full Bleed 0..100% layar)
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

                    if (isFullBleedMode && !track.artworkUrl.isNullOrBlank()) {
                        // LAYER 1: Kanvas ambient blur penuh 0..100% layar (utuh tanpa potongan, 0 live GPU blur!)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = coverLyricsAlpha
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
                            alpha = MupaPlayerMorphMath.miniContentAlpha(progressProvider())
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

            LaunchedEffect(track.id, track.artworkUrl, isFullBleedMode, isLandscapeLayout) {
                if (!sheetState.isExpanded || (isFullBleedMode && isLandscapeLayout)) {
                    // Di Mini Player atau Landscape Full Bleed: perbarui cover langsung di tempat
                    settledCoverTrack = track
                    incomingCoverTrack = null
                    incomingCoverReady = false
                    swipeReleaseStartProgress = 0f
                    pendingCoverStartProgress = 0f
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
                    val startP = swipeReleaseStartProgress
                    swipeReleaseStartProgress = 0f
                    pendingCoverStartProgress = startP
                    coverCarouselAnim.snapTo(startP)
                    incomingCoverTrack = track
                    incomingCoverReady = track.artworkUrl.isNullOrBlank() ||
                        track.artworkUrl == settledCoverTrack.artworkUrl ||
                        startP > 0.01f
                }
            }

            LaunchedEffect(incomingCoverTrack?.id, incomingCoverReady) {
                val target = incomingCoverTrack
                if (target != null && incomingCoverReady && sheetState.isExpanded) {
                    val startP = pendingCoverStartProgress.coerceIn(0f, 0.92f)
                    pendingCoverStartProgress = 0f
                    if (kotlin.math.abs(coverCarouselAnim.value - startP) > 0.01f) {
                        coverCarouselAnim.snapTo(startP)
                    }
                    coverCarouselAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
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

                Box(
                    modifier = Modifier
                        .testTag("mupa_morphing_cover")
                        .layout { measurable, _ ->
                            val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                            val sx = if (!measuredMiniX.isNaN()) measuredMiniX else defaultMiniX
                            val sy = if (!measuredMiniY.isNaN()) measuredMiniY else defaultMiniY
                            val wPx: Int
                            val hPx: Int
                            val x: Int
                            val y: Int
                            if (isBleedMorphActive) {
                                wPx = (miniSizePx + (bleedTargetW - miniSizePx) * m).roundToInt().coerceAtLeast(1)
                                hPx = (miniSizePx + (bleedTargetH - miniSizePx) * m).roundToInt().coerceAtLeast(1)
                                x = (sx * (1f - m)).roundToInt()
                                y = (sy * (1f - m)).roundToInt()
                            } else {
                                val sizePx = (miniSizePx + (auraSizePx - miniSizePx) * m).roundToInt().coerceAtLeast(1)
                                wPx = sizePx
                                hPx = sizePx
                                val ex = if (!measuredFullX.isNaN()) measuredFullX else defaultFullX
                                val ey = if (!measuredFullY.isNaN()) measuredFullY else defaultFullY
                                x = (sx + (ex - sx) * m).roundToInt()
                                y = (sy + (ey - sy) * m).roundToInt()
                            }
                            val placeable = measurable.measure(Constraints.fixed(wPx, hPx))
                            layout(0, 0) {
                                placeable.placeRelative(x, y)
                            }
                        }
                        .graphicsLayer {
                            val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                            alpha = coverLyricsAlpha
                            if (!isBleedMorphActive) {
                                val breathScale = 1f + (coverPlayBreath - 1f) * m
                                scaleX = breathScale
                                scaleY = breathScale
                                if (isLandscapeLayout) {
                                    // Di Landscape Aura: clip di batas bingkai cover agar kartu Next/Prev meluncur rapi tanpa menabrak teks judul/artis!
                                    val cornerPx = lerp(12.dp, 28.dp, m).toPx()
                                    shape = RoundedCornerShape(cornerPx)
                                    clip = true
                                } else {
                                    clip = false
                                }
                            } else {
                                clip = false
                            }
                        }
                        .then(
                            if (isExpandedNow) {
                                fullCoverGestureModifier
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
                                    val cornerPx = lerp(12.dp, 0.dp, m).toPx()
                                    shape = RoundedCornerShape(cornerPx)
                                    clip = true
                                    compositingStrategy = if (dissolve > 0.004f) {
                                        CompositingStrategy.Offscreen
                                    } else {
                                        CompositingStrategy.Auto
                                    }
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
                                    val elevationPx = (22.dp * MupaPlayerMorphMath.coverShadowFraction(m)).toPx()
                                    shadowElevation = elevationPx
                                    ambientShadowColor = Color.Black.copy(alpha = 0.62f)
                                    spotShadowColor = Color.Black.copy(alpha = 0.70f)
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
                                        }
                                    },
                            )
                        }
                    }

                    // Kartu Kanan (Next Preview / Incoming Next): aktif di Aura (Portrait & Landscape) + Portrait Full Bleed!
                    if ((!isBleedMorphActive || !isLandscapeLayout) && isExpandedNow && rightCardTrack != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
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
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }

                    // Kartu Kiri (Prev Preview / Incoming Prev): aktif di Aura (Portrait & Landscape) + Portrait Full Bleed!
                    if ((!isBleedMorphActive || !isLandscapeLayout) && isExpandedNow && leftCardTrack != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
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
                                    modifier = Modifier.fillMaxSize(),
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
                            alpha = MupaPlayerMorphMath.udBackdropAlpha(progressProvider())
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
                        measuredFullX = rootX - hostOriginX
                        measuredFullY = rootY - hostOriginY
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
                    onCycleSleepTimer = onCycleSleepTimer,
                    onCyclePlaybackSpeed = onCyclePlaybackSpeed,
                    onOpenArtist = { artist ->
                        sheetState.collapse()
                        onOpenArtist(artist)
                    },
                    trackTransitionDir = trackTransitionDir,
                    fullPlayerStyle = fullPlayerStyle,
                    onToggleFullPlayerStyle = onToggleFullPlayerStyle,
                    bleedSwipeModifier = if (sheetState.isExpanded && (!showInlineLyrics || isLandscapeLayout)) {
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
            }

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
                    // Ganti cepat gaya Full Player langsung dari titik 3 (Mupa Aura <-> Full Bleed)
                    FullPlayerMenuActionRow(
                        icon = Icons.Rounded.Layers,
                        title = "Gaya",
                        badgeText = fullPlayerStyle.displayName,
                        active = isFullBleedMode,
                        onClick = {
                            topMenuOpen = false
                            onToggleFullPlayerStyle()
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

                    val speedLabel = when (playerState.playbackSpeed) {
                        in 0.95f..1.05f -> "1.0×"
                        in 1.20f..1.30f -> "1.25×"
                        in 1.45f..1.55f -> "1.5×"
                        in 1.95f..2.05f -> "2.0×"
                        else -> "0.75×"
                    }
                    FullPlayerMenuActionRow(
                        icon = Icons.Rounded.Speed,
                        title = "Kecepatan putar",
                        badgeText = speedLabel,
                        active = playerState.playbackSpeed !in 0.95f..1.05f,
                        onClick = {
                            topMenuOpen = false
                            onCyclePlaybackSpeed()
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

/**
 * Mini Player Mupa Calm dengan tint Ultra Dynamic tipis di sudut & progres 2dp.
 */
@Composable
fun MiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    progressFraction: Float,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    stripArtistName: Boolean = true,
    isBuffering: Boolean = false,
    showArtwork: Boolean = true,
    swipeContentOffsetPx: Float = 0f,
    onArtworkSlotPositioned: ((Float, Float) -> Unit)? = null,
) {
    val disp = remember(track, stripArtistName) { TrackDisplayRules.formatTrack(track, stripArtistName) }
    val appearance = LocalMupaAppearance.current
    val udPalette = appearance.effectiveUltraDynamicPalette

    MupaGlassSurface(
        shape = MupaRadii.MiniPlayer,
        modifier = modifier
            .testTag("mupa_mini_player")
            .semantics { contentDescription = "Mini player: ${disp.title}, ${disp.subtitle}. Ketuk untuk membuka pemutar penuh" }
            .clickable(onClick = onExpand),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (appearance.shouldRenderUltraDynamic && udPalette.glowIntensity > 0.05f) {
                        val isLiquid = appearance.glassStyle == com.xeno.mupa.core.model.GlassStyle.LIQUID_PLUS
                        val g1Alpha = if (isLiquid) 0.20f else 0.22f
                        val g2Alpha = if (isLiquid) 0.14f else 0.15f
                        if (isLiquid) {
                            // Wash tipis Ultra Dynamic di atas kaca bening agar nuansa warna album terasa tanpa keruh
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        udPalette.glow1.copy(alpha = 0.07f),
                                        udPalette.glow2.copy(alpha = 0.05f),
                                    ),
                                ),
                            )
                        }
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(udPalette.glow1.copy(alpha = g1Alpha), Color.Transparent),
                                center = Offset(size.width * 0.08f, 0f),
                                radius = size.width * 0.68f,
                            ),
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(udPalette.glow2.copy(alpha = g2Alpha), Color.Transparent),
                                center = Offset(size.width * 0.94f, size.height),
                                radius = size.width * 0.58f,
                            ),
                        )
                    }
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            onArtworkSlotPositioned?.invoke(pos.x, pos.y)
                        },
                ) {
                    if (showArtwork) {
                        MupaArtworkBox(
                            artworkUrl = track.artworkUrl,
                            contentDescription = disp.title,
                            size = 44.dp,
                            shape = MupaRadii.ArtworkSmall,
                            iconSize = 20.dp,
                            memoryCacheKey = "mupa_cover_${track.id}",
                            enableCrossfade = false,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { translationX = swipeContentOffsetPx },
                ) {
                    Text(
                        text = disp.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = disp.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = MupaPalette.LogoCharcoal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Jeda" else "Putar",
                            tint = MupaPalette.LogoCharcoal,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Lagu berikutnya",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.4.dp)
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                val liveProgress by LocalPlaybackProgressFlow.current.collectAsStateWithLifecycle()
                val effectiveFraction = if (liveProgress.durationMs > 0L) liveProgress.progressFraction else progressFraction
                val hairlineAccent = if (appearance.shouldRenderUltraDynamic && udPalette.glowIntensity > 0.08f) {
                    udPalette.glow1
                } else {
                    MaterialTheme.colorScheme.primary
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(effectiveFraction.coerceIn(0f, 1f))
                        .height(2.4.dp)
                        .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                        .background(
                            Brush.horizontalGradient(
                                0.0f to hairlineAccent.copy(alpha = 0.85f),
                                0.82f to hairlineAccent,
                                1.0f to MupaPalette.LogoCream,
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
internal fun FullNowPlayingContent(
    track: Track,
    stripArtistName: Boolean,
    playerState: MupaPlayerUiState,
    progressProvider: () -> Float,
    positionProvider: () -> Long,
    maxWidthDp: Dp,
    maxHeightDp: Dp = 800.dp,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownloadCurrent: () -> Unit = {},
    onToggleLyrics: () -> Unit,
    onRetryLyrics: () -> Unit = {},
    onSelectLyricsProvider: (String) -> Unit = {},
    onImportLyricsUri: (android.net.Uri) -> Unit = {},
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenCinema: () -> Unit,
    onAdjustLyricsOffset: (Long) -> Unit,
    onResetLyricsOffset: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCyclePlaybackSpeed: () -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onSubBassPunchChange: (Float) -> Unit = {},
    onVolumeBoostChange: (Int) -> Unit = {},
    onOpenArtist: (com.xeno.mupa.core.model.Artist) -> Unit = {},
    trackTransitionDir: Int = 1,
    fullPlayerStyle: FullPlayerStyle = FullPlayerStyle.MUPA_AURA,
    onToggleFullPlayerStyle: () -> Unit = {},
    bleedSwipeModifier: Modifier = Modifier,
    showLyricsSourcesSheet: Boolean = false,
    onOpenLyricsSourcesSheet: () -> Unit = {},
    onDismissLyricsSourcesSheet: () -> Unit = {},
    showLyricsTranslation: Boolean = false,
    onToggleLyricsTranslation: () -> Unit = {},
    showLyricsRomaji: Boolean = false,
    onToggleLyricsRomaji: () -> Unit = {},
    onOpenTopMenu: () -> Unit = {},
    modifier: Modifier = Modifier,
    renderEmbeddedCover: Boolean = true,
    onCoverSlotPositioned: ((Float, Float) -> Unit)? = null,
) {
    val disp = remember(track, stripArtistName) { TrackDisplayRules.formatTrack(track, stripArtistName) }
    val showInlineLyrics = playerState.activeOverlay == PlayerOverlayPane.LYRICS
    val isLandscapeLayout = maxWidthDp > maxHeightDp && maxWidthDp >= 560.dp
    val coverSize = if (isLandscapeLayout) {
        (maxHeightDp - 268.dp).coerceIn(88.dp, 144.dp)
    } else {
        (maxWidthDp - 48.dp).coerceIn(220.dp, 340.dp)
    }
    val isFullBleed = fullPlayerStyle == FullPlayerStyle.FULL_BLEED

    if (isLandscapeLayout) {
        MupaLandscapeNowPlayingContent(
            track = track,
            dispTitle = disp.title,
            dispSubtitle = disp.subtitle,
            dispSourceLabel = disp.sourceLabel,
            playerState = playerState,
            coverSize = coverSize,
            isFullBleed = isFullBleed,
            bleedSwipeModifier = bleedSwipeModifier,
            progressProvider = progressProvider,
            positionProvider = positionProvider,
            renderEmbeddedCover = renderEmbeddedCover,
            onCoverSlotPositioned = onCoverSlotPositioned,
            onCollapse = onCollapse,
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onToggleFavorite = onToggleFavorite,
            onToggleDownloadCurrent = onToggleDownloadCurrent,
            onCyclePlaybackSpeed = onCyclePlaybackSpeed,
            onToggleFullPlayerStyle = onToggleFullPlayerStyle,
            onOpenQueue = onOpenQueue,
            onOpenEqualizer = onOpenEqualizer,
            onOpenCinema = onOpenCinema,
            onOpenArtist = onOpenArtist,
            onAdjustLyricsOffset = onAdjustLyricsOffset,
            onResetLyricsOffset = onResetLyricsOffset,
            onRetryLyrics = onRetryLyrics,
            onSelectLyricsProvider = onSelectLyricsProvider,
            onImportLyricsUri = onImportLyricsUri,
            showLyricsSourcesSheet = showLyricsSourcesSheet,
            onOpenLyricsSourcesSheet = onOpenLyricsSourcesSheet,
            onDismissLyricsSourcesSheet = onDismissLyricsSourcesSheet,
            showLyricsTranslation = showLyricsTranslation,
            onToggleLyricsTranslation = onToggleLyricsTranslation,
            showLyricsRomaji = showLyricsRomaji,
            onToggleLyricsRomaji = onToggleLyricsRomaji,
            onOpenTopMenu = onOpenTopMenu,
            modifier = modifier,
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("mupa_full_now_playing")
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
            // Step 0 (35..100%): Pegangan + Top Bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = progressProvider()
                        alpha = MupaPlayerMorphMath.staggeredElementProgress(p, stepIndex = 0)
                        translationY = MupaPlayerMorphMath.staggeredSlideDp(p, stepIndex = 0).dp.toPx()
                    },
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onCollapse,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Ciutkan pemutar",
                                tint = MupaPalette.LogoCream,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        if (showInlineLyrics) {
                            if (playerState.lyrics.isNotEmpty()) {
                                IconButton(
                                    onClick = onToggleLyricsTranslation,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Translate,
                                        contentDescription = if (showLyricsTranslation) "Matikan terjemahan lirik" else "Terjemahkan lirik ke Indonesia",
                                        tint = if (showLyricsTranslation) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MupaPalette.LogoCream.copy(alpha = 0.78f)
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(40.dp))
                            }
                        }
                    }

                    val headerContext = LocalContext.current
                    val headerHaptics = LocalMupaHaptics.current
                    val (audioOutput, refreshAudioOutput) = rememberMupaAudioOutputState()
                    var showFallbackOutputSheet by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .clip(CircleShape)
                            .pointerInput(headerContext) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var triggeredLongPress = false
                                    val releasedBeforeHold = withTimeoutOrNull(950L) {
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            if (ev.changes.all { !it.pressed }) break
                                        }
                                        true
                                    } ?: false
                                    if (!releasedBeforeHold) {
                                        triggeredLongPress = true
                                        headerHaptics.confirm()
                                        openBluetoothSettings(headerContext)
                                        // Tunggu jari dilepas agar tidak memicu tap
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            if (ev.changes.all { !it.pressed }) break
                                        }
                                    }
                                    if (!triggeredLongPress) {
                                        refreshAudioOutput()
                                        val shown = openSystemAudioOutputSwitcher(headerContext)
                                        if (!shown) showFallbackOutputSheet = true
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = playerState.queueSource.displayLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MupaPalette.LogoCream.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (audioOutput.isExternalConnected) {
                                Icon(
                                    imageVector = audioOutput.icon,
                                    contentDescription = "Output Audio",
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Text(
                                text = if (audioOutput.isExternalConnected) {
                                    audioOutput.activeDevice.name
                                } else {
                                    disp.sourceLabel
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (audioOutput.isExternalConnected) {
                                    Color(0xFF34D399)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (showFallbackOutputSheet) {
                        MupaAudioOutputSheet(
                            snapshot = audioOutput,
                            onRefresh = refreshAudioOutput,
                            onDismiss = { showFallbackOutputSheet = false },
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (playerState.playbackSpeed !in 0.95f..1.05f) {
                            val activeSpeedLabel = when (playerState.playbackSpeed) {
                                in 1.20f..1.30f -> "1.25×"
                                in 1.45f..1.55f -> "1.5×"
                                in 1.95f..2.05f -> "2.0×"
                                else -> "0.75×"
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable(onClick = onCyclePlaybackSpeed)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = activeSpeedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MupaPalette.LogoCream,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (showInlineLyrics) {
                            IconButton(
                                onClick = { if (!playerState.lyricsLoading) onRetryLyrics() },
                                modifier = Modifier.size(40.dp),
                            ) {
                                if (playerState.lyricsLoading) {
                                    CircularProgressIndicator(
                                        color = MupaPalette.LogoCream,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Muat ulang lirik",
                                        tint = MupaPalette.LogoCream.copy(alpha = 0.88f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onOpenTopMenu,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Menu pemutar",
                                tint = MupaPalette.LogoCream,
                            )
                        }
                    }
                }
            }

            // Area Slot Cover / Panel Lirik Inline
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .then(bleedSwipeModifier),
                contentAlignment = Alignment.Center,
            ) {
                // Slot anchor presisi untuk cover tunggal
                Box(
                    modifier = Modifier
                        .size(coverSize)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            onCoverSlotPositioned?.invoke(pos.x, pos.y)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (renderEmbeddedCover && !showInlineLyrics && (!isFullBleed || track.artworkUrl.isNullOrBlank())) {
                        MupaArtworkBox(
                            artworkUrl = track.artworkUrl,
                            contentDescription = disp.title,
                            size = coverSize,
                            shape = MupaRadii.ArtworkLarge,
                            iconSize = 68.dp,
                            memoryCacheKey = "mupa_cover_${track.id}",
                            enableCrossfade = false,
                            decodeSizePxOverride = 768,
                        )
                    }
                }

            if (showInlineLyrics) {
                MupaInlineLyricsPanel(
                    playerState = playerState,
                    positionProvider = positionProvider,
                    onSeekTo = onSeekTo,
                    onAdjustOffset = onAdjustLyricsOffset,
                    onResetOffset = onResetLyricsOffset,
                    onRetry = onRetryLyrics,
                    onSelectProvider = onSelectLyricsProvider,
                    onImportLyricsUri = onImportLyricsUri,
                    showSourcesSheet = showLyricsSourcesSheet,
                    onOpenSourcesSheet = onOpenLyricsSourcesSheet,
                    onDismissSourcesSheet = onDismissLyricsSourcesSheet,
                    showTranslation = showLyricsTranslation,
                    onToggleTranslation = onToggleLyricsTranslation,
                    showRomaji = showLyricsRomaji,
                    onToggleRomaji = onToggleLyricsRomaji,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = MupaPlayerMorphMath.staggeredElementProgress(progressProvider(), stepIndex = 1)
                        },
                )
            }
        }

        // Step 1: Judul + Artis + Favorit (transisi 1-lapis sekuensial tanpa tumpukan 2 judul bersamaan)
        val titleDensity = LocalDensity.current
        val titleSilkyEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
        var displayedTitleTrackId by remember { mutableStateOf(track.id) }
        var displayedDisp by remember { mutableStateOf(disp) }
        val fullTitleAlpha = remember { Animatable(1f) }
        val fullTitleSlidePx = remember { Animatable(0f) }
        val titleOutPx = with(titleDensity) { 12.dp.toPx() }
        val titleInPx = with(titleDensity) { 18.dp.toPx() }

        LaunchedEffect(track.id, disp.title, disp.subtitle) {
            if (track.id == displayedTitleTrackId) {
                displayedDisp = disp
            } else {
                val dir = trackTransitionDir.toFloat()
                coroutineScope {
                    launch { fullTitleAlpha.animateTo(0f, tween(durationMillis = 80)) }
                    launch { fullTitleSlidePx.animateTo(-titleOutPx * dir, tween(durationMillis = 80)) }
                }
                displayedTitleTrackId = track.id
                displayedDisp = disp
                fullTitleSlidePx.snapTo(titleInPx * dir)
                coroutineScope {
                    launch { fullTitleAlpha.animateTo(1f, tween(durationMillis = 210, easing = titleSilkyEase)) }
                    launch { fullTitleSlidePx.animateTo(0f, tween(durationMillis = 230, easing = titleSilkyEase)) }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = progressProvider()
                    alpha = MupaPlayerMorphMath.staggeredElementProgress(p, stepIndex = 1)
                    translationY = MupaPlayerMorphMath.staggeredSlideDp(p, stepIndex = 1).dp.toPx()
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
                    .graphicsLayer {
                        alpha = fullTitleAlpha.value
                        translationX = fullTitleSlidePx.value
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayedDisp.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MupaPalette.LogoCream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val primaryArtistName = remember(track.artistName) {
                    track.artistName
                        .split(Regex("""(?i)\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|×|\+)\s*"""))
                        .firstOrNull { it.isNotBlank() }
                        ?.trim()
                        .orEmpty()
                }
                val canOpenArtistCatalog = primaryArtistName.isNotBlank() &&
                    !primaryArtistName.equals("Artis Tidak Diketahui", ignoreCase = true)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = canOpenArtistCatalog) {
                            onOpenArtist(
                                com.xeno.mupa.core.model.Artist(
                                    id = "player_art_${primaryArtistName.lowercase().hashCode()}",
                                    name = primaryArtistName,
                                    artworkUrl = track.artworkUrl,
                                    sourceType = AudioSourceType.STREAMING,
                                ),
                            )
                        }
                        .padding(vertical = 2.dp),
                ) {
                    Text(
                        text = displayedDisp.subtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MupaPalette.LogoCream.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (canOpenArtistCatalog) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Buka katalog $primaryArtistName",
                            tint = MupaPalette.LogoCream.copy(alpha = 0.58f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            MupaKineticFavoriteButton(
                isFavorite = track.isFavorite,
                onToggle = onToggleFavorite,
                activeColor = MaterialTheme.colorScheme.primary,
                inactiveColor = MupaPalette.LogoCream.copy(alpha = 0.78f),
                iconSize = 26.dp,
                touchSize = 48.dp,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Step 2: Seekbar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = progressProvider()
                    alpha = MupaPlayerMorphMath.staggeredElementProgress(p, stepIndex = 2)
                    translationY = MupaPlayerMorphMath.staggeredSlideDp(p, stepIndex = 2).dp.toPx()
                },
        ) {
            val liveProgress by LocalPlaybackProgressFlow.current.collectAsStateWithLifecycle()
            val effectiveDurMs = liveProgress.durationMs.takeIf { it > 0L } ?: playerState.durationMs
            val effectivePosMs = if (liveProgress.durationMs > 0L) liveProgress.positionMs else playerState.positionMs
            val effectiveProg = if (liveProgress.durationMs > 0L) liveProgress.progressFraction else playerState.progressFraction
            val effectiveBuf = if (liveProgress.durationMs > 0L) liveProgress.bufferedFraction else playerState.bufferedFraction
            MupaCustomSeekbar(
                progress = effectiveProg,
                bufferedFraction = effectiveBuf,
                showBuffer = track.sourceType == AudioSourceType.STREAMING,
                positionMs = effectivePosMs,
                durationMs = effectiveDurMs,
                onSeekTo = onSeekTo,
            )

            playerState.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MupaPalette.CoralSoft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Step 3: Transport Utama (tombol Play/Pause KREM #F6F4EF kontras di atas warna dinamis apa pun) + Baris Aksi Berlabel (N9)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = progressProvider()
                    alpha = MupaPlayerMorphMath.staggeredElementProgress(p, stepIndex = 3)
                    translationY = MupaPlayerMorphMath.staggeredSlideDp(p, stepIndex = 3).dp.toPx()
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val transportHaptics = LocalMupaHaptics.current
                IconButton(
                    onClick = {
                        transportHaptics.tick()
                        onToggleShuffle()
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Mode acak",
                        tint = if (playerState.isShuffleEnabled) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.72f),
                    )
                }
                IconButton(
                    onClick = {
                        transportHaptics.tick()
                        onSkipPrevious()
                    },
                    modifier = Modifier.size(52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Lagu sebelumnya",
                        tint = MupaPalette.LogoCream,
                        modifier = Modifier.size(34.dp),
                    )
                }
                val playInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val playPressed by playInteraction.collectIsPressedAsState()
                val playScale by animateFloatAsState(
                    targetValue = if (playPressed) 0.93f else 1f,
                    animationSpec = tween(durationMillis = 100),
                    label = "fullPlayScale",
                )
                Box(
                    modifier = Modifier
                        .size(70.dp)
                        .graphicsLayer {
                            scaleX = playScale
                            scaleY = playScale
                        }
                        .clip(CircleShape)
                        .background(MupaPalette.LogoCream)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = null,
                            onClick = {
                                transportHaptics.click()
                                onTogglePlayPause()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (playerState.isBuffering) {
                        CircularProgressIndicator(
                            color = MupaPalette.LogoCharcoal,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playerState.isPlaying) "Jeda" else "Putar",
                            tint = MupaPalette.LogoCharcoal,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        transportHaptics.tick()
                        onSkipNext()
                    },
                    modifier = Modifier.size(52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Lagu berikutnya",
                        tint = MupaPalette.LogoCream,
                        modifier = Modifier.size(34.dp),
                    )
                }
                IconButton(
                    onClick = {
                        transportHaptics.tick()
                        onCycleRepeat()
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    val repeatIcon = if (playerState.repeatMode == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    }
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Mode ulangi",
                        tint = if (playerState.repeatMode != RepeatMode.OFF) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MupaPalette.LogoCream.copy(alpha = 0.72f)
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Baris Aksi Bawah tetap 4 ikon bersih (Lirik · Antrean · EQ · Cinema)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NowPlayingActionButton(
                    icon = Icons.Rounded.Lyrics,
                    label = "Lirik",
                    contentDesc = "Lirik",
                    active = showInlineLyrics,
                    onClick = onToggleLyrics,
                )
                NowPlayingActionButton(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Antrean",
                    contentDesc = "Antrean putar",
                    active = playerState.activeOverlay == PlayerOverlayPane.QUEUE,
                    badgeCount = playerState.queue.size.takeIf { it > 0 },
                    onClick = onOpenQueue,
                )
                NowPlayingActionButton(
                    icon = Icons.Rounded.GraphicEq,
                    label = "EQ",
                    contentDesc = "Equalizer 5-band",
                    active = playerState.activeOverlay == PlayerOverlayPane.EQUALIZER ||
                        playerState.eqPreset != com.xeno.mupa.playback.eq.EqPreset.FLAT,
                    onClick = onOpenEqualizer,
                )
                NowPlayingActionButton(
                    icon = Icons.Rounded.Movie,
                    label = "Cinema",
                    contentDesc = "Mode Cinema",
                    active = playerState.isCinemaMode,
                    onClick = onOpenCinema,
                )
            }
        }
    }
}

/**
 * Mupa v3.9.0 — Mode Landscape Split-Pane Now Playing (terinspirasi Mochy FlagshipLandscape, anti-overflow):
 * - Kolom Kiri (45%): Header ringkas + Cover adaptif + Judul/Artis/Like + Seekbar + Transport + Aksi Cepat.
 * - Kolom Kanan (55%): Lirik Sinkron Live lengkap dengan tombol cepat Terjemahan ID, Romaji, & Sumber Lirik.
 */
@Composable
private fun MupaLandscapeNowPlayingContent(
    track: Track,
    dispTitle: String,
    dispSubtitle: String,
    dispSourceLabel: String,
    playerState: MupaPlayerUiState,
    coverSize: Dp,
    isFullBleed: Boolean,
    bleedSwipeModifier: Modifier,
    progressProvider: () -> Float,
    positionProvider: () -> Long,
    renderEmbeddedCover: Boolean,
    onCoverSlotPositioned: ((Float, Float) -> Unit)?,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownloadCurrent: () -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onToggleFullPlayerStyle: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenCinema: () -> Unit,
    onOpenArtist: (com.xeno.mupa.core.model.Artist) -> Unit,
    onAdjustLyricsOffset: (Long) -> Unit,
    onResetLyricsOffset: () -> Unit,
    onRetryLyrics: () -> Unit,
    onSelectLyricsProvider: (String) -> Unit,
    onImportLyricsUri: (android.net.Uri) -> Unit,
    showLyricsSourcesSheet: Boolean,
    onOpenLyricsSourcesSheet: () -> Unit,
    onDismissLyricsSourcesSheet: () -> Unit,
    showLyricsTranslation: Boolean,
    onToggleLyricsTranslation: () -> Unit,
    showLyricsRomaji: Boolean,
    onToggleLyricsRomaji: () -> Unit,
    onOpenTopMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalMupaHaptics.current
    val headerContext = LocalContext.current
    val (audioOutput, refreshAudioOutput) = rememberMupaAudioOutputState()
    var showFallbackOutputSheet by remember { mutableStateOf(false) }
    val hasCjkOrKorean = remember(playerState.lyrics) {
        com.xeno.mupa.data.lyrics.MupaLyricsRomanizer.hasRomanizableScript(playerState.lyrics)
    }
    val showBleedVisual = isFullBleed && !track.artworkUrl.isNullOrBlank()
    val primaryArtistName = remember(track.artistName) {
        track.artistName
            .split(Regex("""(?i)\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|×|\+)\s*"""))
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
    }
    val canOpenArtistCatalog = primaryArtistName.isNotBlank() &&
        !primaryArtistName.equals("Artis Tidak Diketahui", ignoreCase = true)

    if (showFallbackOutputSheet) {
        MupaAudioOutputSheet(
            snapshot = audioOutput,
            onRefresh = refreshAudioOutput,
            onDismiss = { showFallbackOutputSheet = false },
        )
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .testTag("mupa_full_now_playing")
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // KOLOM KIRI (44%): 3 Zona Tegas — Top Utility · Stage (Cover/Bleed + Metadata) · Control Dock
        Column(
            modifier = Modifier
                .weight(0.44f)
                .fillMaxHeight()
                .graphicsLayer {
                    val p = progressProvider()
                    alpha = MupaPlayerMorphMath.staggeredElementProgress(p, stepIndex = 0)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header Kiri: Ciutkan + Audio Output Switcher interaktif + Speed pill (bila aktif)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (showBleedVisual) Color.Black.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.08f))
                        .clickable {
                            haptics.tick()
                            onCollapse()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Ciutkan pemutar",
                        tint = MupaPalette.LogoCream,
                        modifier = Modifier.size(24.dp),
                    )
                }

                // Output Audio & Sumber Antrean interaktif (tap ganti output, tahan lama buka Bluetooth)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MupaRadii.Pill)
                        .background(if (showBleedVisual) Color.Black.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                        .pointerInput(headerContext) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var triggeredLongPress = false
                                val releasedBeforeHold = withTimeoutOrNull(950L) {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        if (ev.changes.all { !it.pressed }) break
                                    }
                                    true
                                } ?: false
                                if (!releasedBeforeHold) {
                                    triggeredLongPress = true
                                    haptics.confirm()
                                    openBluetoothSettings(headerContext)
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        if (ev.changes.all { !it.pressed }) break
                                    }
                                }
                                if (!triggeredLongPress) {
                                    haptics.tick()
                                    refreshAudioOutput()
                                    val shown = openSystemAudioOutputSwitcher(headerContext)
                                    if (!shown) showFallbackOutputSheet = true
                                }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (audioOutput.isExternalConnected) {
                        Icon(
                            imageVector = audioOutput.icon,
                            contentDescription = "Output Audio",
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = if (audioOutput.isExternalConnected) {
                            audioOutput.activeDevice.name
                        } else {
                            playerState.queueSource.displayLabel.ifBlank { dispSourceLabel }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (audioOutput.isExternalConnected) Color(0xFF34D399) else MupaPalette.LogoCream.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (playerState.playbackSpeed !in 0.95f..1.05f) {
                    val activeSpeedLabel = when (playerState.playbackSpeed) {
                        in 1.20f..1.30f -> "1.25×"
                        in 1.45f..1.55f -> "1.5×"
                        in 1.95f..2.05f -> "2.0×"
                        else -> "0.75×"
                    }
                    Box(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(if (showBleedVisual) Color.Black.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.14f))
                            .clickable {
                                haptics.tick()
                                onCyclePlaybackSpeed()
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = activeSpeedLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MupaPalette.LogoCream,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (showBleedVisual) {
                // MODE FULL BLEED LANDSCAPE: panggung atas terbuka penuh memamerkan artwork tajam + swipe ganti lagu!
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(bleedSwipeModifier),
                )

                // Info Lagu Full-Width + Favorit & Unduh rapi di atas scrim lembut
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = dispTitle,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MupaPalette.LogoCream,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = canOpenArtistCatalog) {
                                    onOpenArtist(
                                        com.xeno.mupa.core.model.Artist(
                                            id = "player_art_${primaryArtistName.lowercase().hashCode()}",
                                            name = primaryArtistName,
                                            artworkUrl = track.artworkUrl,
                                            sourceType = AudioSourceType.STREAMING,
                                        ),
                                    )
                                },
                        ) {
                            Text(
                                text = dispSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MupaPalette.LogoCream.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (track.sourceType == AudioSourceType.STREAMING) {
                            LandscapeDownloadButton(
                                isDownloaded = playerState.isCurrentTrackDownloaded,
                                downloadProgress = playerState.currentTrackDownloadProgress,
                                onClick = {
                                    haptics.tick()
                                    onToggleDownloadCurrent()
                                },
                            )
                        }
                        MupaKineticFavoriteButton(
                            isFavorite = track.isFavorite,
                            onToggle = onToggleFavorite,
                            activeColor = MaterialTheme.colorScheme.primary,
                            inactiveColor = MupaPalette.LogoCream.copy(alpha = 0.86f),
                            iconSize = 23.dp,
                            touchSize = 38.dp,
                        )
                    }
                }
            } else {
                // MODE MUPA AURA LANDSCAPE: Cover persegi ter-morph presisi + Info lagu lega + Favorit & Unduh
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(coverSize)
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInRoot()
                                onCoverSlotPositioned?.invoke(pos.x, pos.y)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (renderEmbeddedCover) {
                            MupaArtworkBox(
                                artworkUrl = track.artworkUrl,
                                contentDescription = dispTitle,
                                size = coverSize,
                                shape = MupaRadii.ArtworkLarge,
                                iconSize = 48.dp,
                                memoryCacheKey = "mupa_cover_${track.id}",
                                enableCrossfade = false,
                                decodeSizePxOverride = 512,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = dispTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MupaPalette.LogoCream,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = canOpenArtistCatalog) {
                                    onOpenArtist(
                                        com.xeno.mupa.core.model.Artist(
                                            id = "player_art_${primaryArtistName.lowercase().hashCode()}",
                                            name = primaryArtistName,
                                            artworkUrl = track.artworkUrl,
                                            sourceType = AudioSourceType.STREAMING,
                                        ),
                                    )
                                },
                        ) {
                            Text(
                                text = dispSubtitle,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MupaPalette.LogoCream.copy(alpha = 0.76f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MupaKineticFavoriteButton(
                                isFavorite = track.isFavorite,
                                onToggle = onToggleFavorite,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = MupaPalette.LogoCream.copy(alpha = 0.80f),
                                iconSize = 22.dp,
                                touchSize = 36.dp,
                            )
                            if (track.sourceType == AudioSourceType.STREAMING) {
                                LandscapeDownloadButton(
                                    isDownloaded = playerState.isCurrentTrackDownloaded,
                                    downloadProgress = playerState.currentTrackDownloadProgress,
                                    onClick = {
                                        haptics.tick()
                                        onToggleDownloadCurrent()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Seekbar
            val liveProgress by LocalPlaybackProgressFlow.current.collectAsStateWithLifecycle()
            val effectiveDurMs = liveProgress.durationMs.takeIf { it > 0L } ?: playerState.durationMs
            val effectivePosMs = if (liveProgress.durationMs > 0L) liveProgress.positionMs else playerState.positionMs
            val effectiveProg = if (liveProgress.durationMs > 0L) liveProgress.progressFraction else playerState.progressFraction
            val effectiveBuf = if (liveProgress.durationMs > 0L) liveProgress.bufferedFraction else playerState.bufferedFraction
            MupaCustomSeekbar(
                progress = effectiveProg,
                bufferedFraction = effectiveBuf,
                showBuffer = track.sourceType == AudioSourceType.STREAMING,
                positionMs = effectivePosMs,
                durationMs = effectiveDurMs,
                onSeekTo = onSeekTo,
            )

            playerState.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MupaPalette.CoralSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Transport Controls seimbang (Shuffle · Prev · Play/Pause · Next · Repeat)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tick()
                            onToggleShuffle()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Mode acak",
                        tint = if (playerState.isShuffleEnabled) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.76f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tick()
                            onSkipPrevious()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Sebelumnya",
                        tint = MupaPalette.LogoCream,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(MupaPalette.LogoCream)
                        .clickable {
                            haptics.click()
                            onTogglePlayPause()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Jeda" else "Putar",
                        tint = MupaPalette.LogoCharcoal,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tick()
                            onSkipNext()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Berikutnya",
                        tint = MupaPalette.LogoCream,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tick()
                            onCycleRepeat()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playerState.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Mode ulangi",
                        tint = if (playerState.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.76f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Secondary Action Dock seragam & anti-overflow (4 slot merata: Antrean · EQ · Cinema · Aura/Bleed)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LandscapeMiniActionChip(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Antrean",
                    badgeCount = playerState.queue.size.takeIf { it > 0 },
                    active = playerState.activeOverlay == PlayerOverlayPane.QUEUE,
                    translucentBackdrop = showBleedVisual,
                    onClick = {
                        haptics.tick()
                        onOpenQueue()
                    },
                    modifier = Modifier.weight(1.18f),
                )
                LandscapeMiniActionChip(
                    icon = Icons.Rounded.GraphicEq,
                    label = "EQ",
                    active = playerState.activeOverlay == PlayerOverlayPane.EQUALIZER ||
                        playerState.eqPreset != com.xeno.mupa.playback.eq.EqPreset.FLAT,
                    translucentBackdrop = showBleedVisual,
                    onClick = {
                        haptics.tick()
                        onOpenEqualizer()
                    },
                    modifier = Modifier.weight(0.82f),
                )
                LandscapeMiniActionChip(
                    icon = Icons.Rounded.Movie,
                    label = "Cinema",
                    active = playerState.isCinemaMode,
                    translucentBackdrop = showBleedVisual,
                    onClick = {
                        haptics.tick()
                        onOpenCinema()
                    },
                    modifier = Modifier.weight(1f),
                )
                LandscapeMiniActionChip(
                    icon = Icons.Rounded.Layers,
                    label = if (isFullBleed) "Bleed" else "Aura",
                    active = isFullBleed,
                    translucentBackdrop = showBleedVisual,
                    onClick = {
                        haptics.tick()
                        onToggleFullPlayerStyle()
                    },
                    modifier = Modifier.weight(0.95f),
                )
            }
        }

        // KOLOM KANAN (56%): Panel Lirik Live bersih — aksi lirik & menu global dipisahkan oleh divider halus
        val lyricsPanelShape = RoundedCornerShape(24.dp)
        val hasLyricsSourcePill = !playerState.lyricsProviderLabel.isNullOrBlank() && playerState.lyrics.isNotEmpty()
        Column(
            modifier = Modifier
                .weight(0.56f)
                .fillMaxHeight()
                .graphicsLayer {
                    val p = progressProvider()
                    alpha = MupaPlayerMorphMath.staggeredElementProgress(p, stepIndex = 1)
                }
                .clip(lyricsPanelShape)
                .then(
                    if (showBleedVisual) {
                        Modifier.background(Color.Black.copy(alpha = 0.16f))
                    } else {
                        Modifier
                            .background(Color.White.copy(alpha = 0.045f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), lyricsPanelShape)
                    },
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Lirik",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MupaPalette.LogoCream.copy(alpha = 0.94f),
                        maxLines = 1,
                    )
                    if (hasLyricsSourcePill) {
                        val src = playerState.lyricsProviderLabel.orEmpty()
                        Box(
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable {
                                    haptics.tick()
                                    onOpenLyricsSourcesSheet()
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = src,
                                style = MaterialTheme.typography.labelSmall,
                                color = MupaPalette.LogoCream.copy(alpha = 0.76f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Aksi Lirik kontekstual | divider tipis | Menu Global Pemutar (⋮) sejajar popup kanan atas
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (playerState.lyrics.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (showLyricsTranslation) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable {
                                    haptics.tick()
                                    onToggleLyricsTranslation()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = "Terjemahkan lirik",
                                tint = if (showLyricsTranslation) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (hasCjkOrKorean) {
                            Box(
                                modifier = Modifier
                                    .clip(MupaRadii.Pill)
                                    .background(if (showLyricsRomaji) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                                    .clickable {
                                        haptics.tick()
                                        onToggleLyricsRomaji()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Romaji",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (showLyricsRomaji) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.84f),
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !playerState.lyricsLoading) {
                                haptics.tick()
                                onRetryLyrics()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playerState.lyricsLoading) {
                            CircularProgressIndicator(
                                color = MupaPalette.LogoCream,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Muat ulang lirik",
                                tint = MupaPalette.LogoCream.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (!hasLyricsSourcePill) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.tick()
                                    onOpenLyricsSourcesSheet()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Sumber & offset lirik",
                                tint = MupaPalette.LogoCream.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .width(1.dp)
                            .height(18.dp)
                            .background(Color.White.copy(alpha = 0.16f)),
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (showBleedVisual) Color.Black.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                haptics.tick()
                                onOpenTopMenu()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Menu lainnya",
                            tint = MupaPalette.LogoCream,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            MupaInlineLyricsPanel(
                playerState = playerState,
                positionProvider = positionProvider,
                onSeekTo = onSeekTo,
                onAdjustOffset = onAdjustLyricsOffset,
                onResetOffset = onResetLyricsOffset,
                onRetry = onRetryLyrics,
                onSelectProvider = onSelectLyricsProvider,
                onImportLyricsUri = onImportLyricsUri,
                showSourcesSheet = showLyricsSourcesSheet,
                onOpenSourcesSheet = onOpenLyricsSourcesSheet,
                onDismissSourcesSheet = onDismissLyricsSourcesSheet,
                showTranslation = showLyricsTranslation,
                onToggleTranslation = onToggleLyricsTranslation,
                showRomaji = showLyricsRomaji,
                onToggleRomaji = onToggleLyricsRomaji,
                isLandscapeMode = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .graphicsLayer {
                        alpha = MupaPlayerMorphMath.staggeredElementProgress(progressProvider(), stepIndex = 1)
                    },
            )
        }
    }
}

@Composable
private fun LandscapeDownloadButton(
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            downloadProgress != null -> {
                CircularProgressIndicator(
                    progress = { downloadProgress.coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            }
            isDownloaded -> {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Tersimpan offline",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.DownloadForOffline,
                    contentDescription = "Unduh lagu",
                    tint = MupaPalette.LogoCream.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun LandscapeMiniActionChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    translucentBackdrop: Boolean = false,
    badgeCount: Int? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = when {
        active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
        translucentBackdrop -> Color.Black.copy(alpha = 0.34f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(MupaRadii.Pill)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.88f),
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = if (active) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.90f),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (badgeCount != null && badgeCount > 0) {
            Text(
                text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (active) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.68f),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun FullPlayerMenuActionRow(
    icon: ImageVector,
    title: String,
    badgeText: String?,
    active: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 39.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (active) accent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) accent else MupaPalette.LogoCream.copy(alpha = 0.90f),
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = MupaPalette.LogoCream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (active) accent else MupaPalette.LogoCream.copy(alpha = 0.68f),
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(if (active) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun NowPlayingActionButton(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    active: Boolean,
    onClick: () -> Unit,
    badgeCount: Int? = null,
) {
    val tint = if (active) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.78f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentDesc }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
            if (badgeCount != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(if (active) MaterialTheme.colorScheme.primary else MupaPalette.Surface2)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = if (active) MupaPalette.LogoCharcoal else MupaPalette.LogoCream,
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * Seekbar custom Mupa Calm:
 * - Track 4dp (idle) -> 6dp (saat drag); thumb 12dp muncul halus saat drag.
 * - Segmen buffer samar HANYA untuk Streaming; disembunyikan untuk Lokal.
 * - Waktu angka tabular; total durasi disembunyikan jika <= 0ms.
 */
@Composable
fun MupaCustomSeekbar(
    progress: Float,
    bufferedFraction: Float,
    showBuffer: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var draftFraction by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableFloatStateOf(1f) }

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "seekbarHeight",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "seekbarThumbAlpha",
    )

    // v2.8 Smooth 120 FPS Progress Glide: haluskan pergerakan maju antar tick 250ms,
    // namun langsung snap instan (0 loncatan aneh!) saat seek, pindah lagu, atau kembali dari background.
    val smoothProgressAnim = remember { Animatable(progress.coerceIn(0f, 1f)) }
    LaunchedEffect(progress, isDragging) {
        val target = progress.coerceIn(0f, 1f)
        if (isDragging) {
            smoothProgressAnim.snapTo(target)
        } else {
            val delta = target - smoothProgressAnim.value
            if (delta in 0.0001f..0.045f) {
                smoothProgressAnim.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 240, easing = androidx.compose.animation.core.LinearEasing),
                )
            } else {
                smoothProgressAnim.snapTo(target)
            }
        }
    }

    val displayedFraction = (if (isDragging) draftFraction else smoothProgressAnim.value).coerceIn(0f, 1f)
    val displayedPosMs = if (isDragging) (draftFraction * durationMs).toLong() else positionMs

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0L) {
                            val frac = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            onSeekTo((frac * durationMs).toLong())
                        }
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            draftFraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            draftFraction = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (durationMs > 0L) {
                                onSeekTo((draftFraction * durationMs).toLong())
                            }
                            isDragging = false
                        },
                        onDragCancel = { isDragging = false },
                    )
                }
                .drawBehind {
                    val h = trackHeight.toPx()
                    val y = (size.height - h) / 2f
                    val radius = CornerRadius(h / 2f, h / 2f)

                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.16f),
                        topLeft = Offset(0f, y),
                        size = Size(size.width, h),
                        cornerRadius = radius,
                    )

                    if (showBuffer && bufferedFraction > 0f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.28f),
                            topLeft = Offset(0f, y),
                            size = Size(size.width * bufferedFraction.coerceIn(0f, 1f), h),
                            cornerRadius = radius,
                        )
                    }

                    val activeW = size.width * displayedFraction
                    if (activeW > 0f) {
                        drawRoundRect(
                            color = MupaPalette.LogoCream,
                            topLeft = Offset(0f, y),
                            size = Size(activeW, h),
                            cornerRadius = radius,
                        )
                    }

                    if (thumbAlpha > 0.01f) {
                        drawCircle(
                            color = MupaPalette.LogoCream.copy(alpha = thumbAlpha),
                            radius = 6.dp.toPx(),
                            center = Offset(activeW.coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), size.height / 2f),
                        )
                    }
                },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDurationMs(displayedPosMs),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                color = MupaPalette.LogoCream.copy(alpha = 0.72f),
            )
            TrackDisplayRules.formatDuration(durationMs)?.let { total ->
                Text(
                    text = total,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                    color = MupaPalette.LogoCream.copy(alpha = 0.72f),
                )
            }
        }
    }
}

@Composable
fun TrackArtworkTile(
    track: Track,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
) {
    MupaArtworkBox(
        artworkUrl = track.artworkUrl,
        contentDescription = track.title,
        size = 48.dp,
        iconSize = iconSize,
        modifier = modifier,
    )
}

fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@Preview(name = "Mupa Mini Player Calm", showBackground = true, backgroundColor = 0xFF16161A)
@Composable
private fun MiniPlayerPreview() {
    MupaTheme(appearance = MupaAppearance()) {
        Box(modifier = Modifier.padding(16.dp)) {
            MiniPlayerBar(
                track = Track(id = "1", title = "blue", artistName = "yung kai"),
                isPlaying = true,
                progressFraction = 0.42f,
                onExpand = {},
                onTogglePlayPause = {},
                onSkipNext = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MupaPlayerSheetState.MiniPlayerHeight),
            )
        }
    }
}
