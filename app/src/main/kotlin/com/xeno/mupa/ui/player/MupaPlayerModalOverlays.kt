package com.xeno.mupa.ui.player

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Dp
import com.xeno.mupa.core.designsystem.haptic.MupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.audio.AutoEqHeadphoneEntry
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.playback.eq.EqPreset
import kotlin.math.abs

internal fun buildMiniPlayerGestureModifier(
    sheetState: MupaPlayerSheetState,
    fullHeightPx: Float,
    haptics: MupaHaptics,
    miniDeadZonePx: Float,
    miniSkipThresholdPx: Float,
    miniMaxOffsetPx: Float,
    isCinemaModeProvider: () -> Boolean,
    miniSwipeDragProvider: () -> Float,
    onMiniSwipeDragChange: (Float) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
): Modifier = Modifier.pointerInput(sheetState, fullHeightPx) {
    val velocityTracker = VelocityTracker()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (sheetState.progress >= 0.5f || isCinemaModeProvider()) return@awaitEachGesture
        val startX = down.position.x
        val startY = down.position.y
        var lastY = startY
        var lockMode = 0 // 0=belum terkunci, 1=vertikal (buka full), 2=horizontal (skip)
        var miniThresholdTicked = false
        velocityTracker.resetTracking()
        velocityTracker.addPosition(down.uptimeMillis, down.position)

        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (lockMode == 1) {
                        sheetState.onDragEnd(velocityTracker.calculateVelocity().y)
                    } else if (lockMode == 2) {
                        val finalDx = miniSwipeDragProvider()
                        onMiniSwipeDragChange(0f)
                        if (finalDx <= -miniSkipThresholdPx) {
                            if (!miniThresholdTicked) haptics.tick()
                            onSkipNext()
                        } else if (finalDx >= miniSkipThresholdPx) {
                            if (!miniThresholdTicked) haptics.tick()
                            onSkipPrev()
                        }
                    }
                    break
                }
                val totalDx = change.position.x - startX
                val totalDy = change.position.y - startY
                if (lockMode == 0) {
                    val absDx = abs(totalDx)
                    val absDy = abs(totalDy)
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
                    onMiniSwipeDragChange(nextMiniDrag)
                    val absMini = abs(nextMiniDrag)
                    if (!miniThresholdTicked && absMini >= miniSkipThresholdPx) {
                        miniThresholdTicked = true
                        haptics.tick()
                    } else if (miniThresholdTicked && absMini < miniSkipThresholdPx * 0.72f) {
                        miniThresholdTicked = false
                    }
                }
            }
        } finally {
            onMiniSwipeDragChange(0f)
        }
    }
}

internal fun buildFullPlayerDragDownModifier(
    sheetState: MupaPlayerSheetState,
    fullHeightPx: Float,
    topHeaderSafeZonePx: Float,
    safeMinDownDragPx: Float,
    collapseVelocityThreshold: Float,
    stayExpandedThreshold: Float,
    sheetOverlayVisible: Boolean,
    isCinemaMode: Boolean,
    showInlineLyrics: Boolean,
    swipeSensitivity: Int,
    styleSelectorVisibleProvider: () -> Boolean,
): Modifier = Modifier.pointerInput(sheetState, fullHeightPx, sheetOverlayVisible, isCinemaMode, showInlineLyrics, swipeSensitivity) {
    val velocityTracker = VelocityTracker()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (sheetState.progress < 0.2f || isCinemaMode || sheetOverlayVisible || styleSelectorVisibleProvider()) {
            return@awaitEachGesture
        }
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
                val totalDx = abs(change.position.x - startX)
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

/**
 * Seluruh modal overlay di atas Full Player: More Menu (⋮), Song DNA, Style Selector Preview,
 * Queue & Equalizer sheets, serta Mode Cinema Layar Penuh.
 */
@Composable
internal fun BoxScope.MupaPlayerModalOverlays(
    track: Track,
    stripArtistName: Boolean,
    playerState: MupaPlayerUiState,
    sheetState: MupaPlayerSheetState,
    styleSelectorState: MupaStyleSelectorState,
    activeFullPlayerStyle: FullPlayerStyle,
    isLandscapeLayout: Boolean,
    showInlineLyrics: Boolean,
    topMenuOpen: Boolean,
    showSongDnaSheet: Boolean,
    sheetOverlayVisible: Boolean,
    renderedSheetOverlay: PlayerOverlayPane,
    containerMaxWidth: Dp,
    containerMaxHeight: Dp,
    statusBarTopDp: Dp,
    ambientBleedBitmap: Bitmap?,
    quinticBottomEraseMask: Brush,
    quinticRightEraseMask: Brush,
    listeningStats: ListeningStatsSnapshot,
    positionProvider: () -> Long,
    onDismissTopMenu: () -> Unit,
    onOpenStyleSelector: () -> Unit,
    onOpenSleepTimerSheet: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleDownloadCurrent: () -> Unit,
    onOpenLyricsSourcesSheet: () -> Unit,
    onOpenSongDnaSheet: () -> Unit,
    onDismissSongDnaSheet: () -> Unit,
    onStartSimilarRadio: (Track) -> Unit,
    onSelectFullPlayerStyle: (FullPlayerStyle) -> Unit,
    onOpenCinema: () -> Unit,
    onCloseCinema: () -> Unit,
    onCloseOverlay: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onOptimizeQueueByBpm: () -> Unit,
    onToggleSmartPicker: () -> Unit,
    onClearManualQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onResetEq: () -> Unit,
    onSubBassPunchChange: (Float) -> Unit,
    onVolumeBoostChange: (Int) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetPlaybackPitch: (Float) -> Unit,
    onApplySpeedAndPitch: (Float, Float) -> Unit,
    onTogglePerSongTuning: () -> Unit,
    onAutoEqQueryChange: (String) -> Unit,
    onApplyAutoEqEntry: (AutoEqHeadphoneEntry) -> Unit,
) {
    MupaPlayerMoreMenuOverlay(
        visible = topMenuOpen && sheetState.isExpanded,
        isLandscapeLayout = isLandscapeLayout,
        track = track,
        playerState = playerState,
        activeFullPlayerStyle = activeFullPlayerStyle,
        showInlineLyrics = showInlineLyrics,
        showSongDnaSheet = showSongDnaSheet,
        onDismiss = onDismissTopMenu,
        onOpenStyleSelector = onOpenStyleSelector,
        onOpenSleepTimerSheet = onOpenSleepTimerSheet,
        onOpenEqualizer = onOpenEqualizer,
        onToggleDownloadCurrent = onToggleDownloadCurrent,
        onOpenLyricsSourcesSheet = onOpenLyricsSourcesSheet,
        onOpenSongDnaSheet = onOpenSongDnaSheet,
        onOpenCinema = onOpenCinema,
    )

    if (showSongDnaSheet) {
        MupaSongDnaSheet(
            track = track,
            listeningStats = listeningStats,
            isDownloadedOffline = playerState.isCurrentTrackDownloaded,
            onDismiss = onDismissSongDnaSheet,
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

    AnimatedVisibility(
        visible = sheetOverlayVisible && sheetState.isExpanded,
        enter = slideInVertically(
            animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationSheetMs),
            initialOffsetY = { it / 6 },
        ) + fadeIn(MupaMotion.standardTween(MupaMotion.DurationShortMs)),
        exit = slideOutVertically(
            animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationMediumMs),
            targetOffsetY = { it / 8 },
        ) + fadeOut(MupaMotion.standardTween(180)),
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
