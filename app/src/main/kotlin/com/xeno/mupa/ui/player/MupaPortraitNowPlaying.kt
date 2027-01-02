package com.xeno.mupa.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaKineticFavoriteButton
import com.xeno.mupa.core.designsystem.component.MupaPlayPauseIcon
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.component.rememberPlayPauseSwap
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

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
    onAutoSyncLyricsOffset: () -> Unit = {},
    onCyclePlaybackSpeed: () -> Unit = {},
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
    val effectiveCoverSize = coverSize

    if (isLandscapeLayout) {
        MupaLandscapeNowPlayingContent(
            track = track,
            dispTitle = disp.title,
            dispSubtitle = disp.subtitle,
            dispSourceLabel = disp.sourceLabel,
            playerState = playerState,
            coverSize = coverSize,
            isFullBleed = isFullBleed,
            fullPlayerStyle = fullPlayerStyle,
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
            onAutoSyncLyricsOffset = onAutoSyncLyricsOffset,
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
        PortraitTopBar(
            playerState = playerState,
            sourceLabel = disp.sourceLabel,
            showInlineLyrics = showInlineLyrics,
            showLyricsTranslation = showLyricsTranslation,
            progressProvider = progressProvider,
            onCollapse = onCollapse,
            onToggleLyricsTranslation = onToggleLyricsTranslation,
            onOpenEqualizer = onOpenEqualizer,
            onRetryLyrics = onRetryLyrics,
            onOpenTopMenu = onOpenTopMenu,
        )

        // Area Slot Cover / Panel Lirik Inline (gestur swipe Next/Prev, tarik turun, & tahan 460ms Style Selector terpadu di bleedSwipeModifier)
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
                    .size(effectiveCoverSize)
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
                        size = effectiveCoverSize,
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
                    onAutoSyncOffset = onAutoSyncLyricsOffset,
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

        PortraitTitle(
            track = track,
            disp = disp,
            isPlaying = playerState.isPlaying,
            trackTransitionDir = trackTransitionDir,
            progressProvider = progressProvider,
            onOpenArtist = onOpenArtist,
            onToggleFavorite = onToggleFavorite,
        )

        Spacer(modifier = Modifier.height(14.dp))

        PortraitTimeline(
            playerState = playerState,
            showBuffer = track.sourceType == AudioSourceType.STREAMING,
            progressProvider = progressProvider,
            onSeekTo = onSeekTo,
            onTogglePlayPause = onTogglePlayPause,
        )

        Spacer(modifier = Modifier.height(14.dp))

        PortraitControls(
            playerState = playerState,
            showInlineLyrics = showInlineLyrics,
            progressProvider = progressProvider,
            onTogglePlayPause = onTogglePlayPause,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onToggleLyrics = onToggleLyrics,
            onOpenQueue = onOpenQueue,
            onOpenEqualizer = onOpenEqualizer,
            onOpenCinema = onOpenCinema,
        )
    }
}

/** Langkah 0 (35..100%): pegangan dan bilah atas. */
@Composable
private fun PortraitTopBar(
    playerState: MupaPlayerUiState,
    sourceLabel: String,
    showInlineLyrics: Boolean,
    showLyricsTranslation: Boolean,
    progressProvider: () -> Float,
    onCollapse: () -> Unit,
    onToggleLyricsTranslation: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onRetryLyrics: () -> Unit,
    onOpenTopMenu: () -> Unit,
) {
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
                        contentDescription = mupaTr(
                            id = "Ciutkan pemutar",
                            en = "Collapse player",
                            zh = "收起播放器",
                        ),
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
                                contentDescription = if (showLyricsTranslation) {
                                    mupaTr(
                                        id = "Matikan terjemahan lirik",
                                        en = "Hide lyrics translation",
                                        zh = "关闭歌词翻译",
                                    )
                                } else {
                                    mupaTr(
                                        id = "Terjemahkan lirik ke Indonesia",
                                        en = "Translate lyrics to Indonesian",
                                        zh = "翻译为印尼语",
                                    )
                                },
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
                    text = localizedQueueSourceLabel(playerState.queueSource),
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
                            contentDescription = mupaTr(
                                id = "Output Audio",
                                en = "Audio Output",
                                zh = "音频输出",
                            ),
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = if (audioOutput.isExternalConnected) {
                            when (audioOutput.activeDevice.name) {
                                "Headset Kabel" -> mupaTr(id = "Headset Kabel", en = "Wired Headset", zh = "有线耳机")
                                "Audio Bluetooth" -> mupaTr(id = "Audio Bluetooth", en = "Bluetooth Audio", zh = "蓝牙音频")
                                else -> audioOutput.activeDevice.name
                            }
                        } else {
                            sourceLabel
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
                val studioBadge = formatStudioSpeedPitchBadge(
                    speed = playerState.playbackSpeed,
                    pitch = playerState.playbackPitch,
                )
                if (studioBadge != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onOpenEqualizer)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = studioBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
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
                                contentDescription = mupaTr(
                                    id = "Muat ulang lirik",
                                    en = "Reload lyrics",
                                    zh = "重新加载歌词",
                                ),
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
                        contentDescription = mupaTr(
                            id = "Menu pemutar",
                            en = "Player menu",
                            zh = "播放器菜单",
                        ),
                        tint = MupaPalette.LogoCream,
                    )
                }
            }
        }
    }
}

/** Langkah 1: judul, artis, dan hati. Judul lama pergi dulu sebelum judul baru masuk, jadi tidak pernah bertumpuk. */
@Composable
private fun PortraitTitle(
    track: Track,
    disp: TrackDisplayRules.TrackDisplayParts,
    isPlaying: Boolean,
    trackTransitionDir: Int,
    progressProvider: () -> Float,
    onOpenArtist: (com.xeno.mupa.core.model.Artist) -> Unit,
    onToggleFavorite: () -> Unit,
) {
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
            com.xeno.mupa.core.designsystem.component.MupaSmoothMarqueeText(
                text = displayedDisp.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MupaPalette.LogoCream,
                isActive = isPlaying,
                modifier = Modifier.fillMaxWidth(),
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
                val isPlayingFlac = com.xeno.mupa.playback.MupaMediaSessionBridge.latestAudioStats.let { st ->
                    st.mediaId == track.id && st.mimeType.contains("flac", ignoreCase = true)
                }
                if (isPlayingFlac) {
                    Text(
                        text = "FLAC",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                if (canOpenArtistCatalog) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = mupaTr(
                            id = "Buka katalog $primaryArtistName",
                            en = "Open $primaryArtistName catalog",
                            zh = "查看 $primaryArtistName 作品",
                        ),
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
}

/** Langkah 2: bilah waktu dan pesan saat sinyal bermasalah. */
@Composable
private fun PortraitTimeline(
    playerState: MupaPlayerUiState,
    showBuffer: Boolean,
    progressProvider: () -> Float,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = progressProvider()
                alpha = MupaPlayerMorphMath.staggeredElementProgress(p, stepIndex = 2)
                translationY = MupaPlayerMorphMath.staggeredSlideDp(p, stepIndex = 2).dp.toPx()
            },
    ) {
        MupaLiveSeekbar(
            playerState = playerState,
            showBuffer = showBuffer,
            onSeekTo = onSeekTo,
        )

        MupaStreamIssueRow(
            playerState = playerState,
            onRetry = onTogglePlayPause,
            maxLines = 2,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Langkah 3: tombol putar dan empat tombol di bawahnya. */
@Composable
private fun PortraitControls(
    playerState: MupaPlayerUiState,
    showInlineLyrics: Boolean,
    progressProvider: () -> Float,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenCinema: () -> Unit,
) {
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
            MupaLiquidShuffleButton(
                isActive = playerState.isShuffleEnabled,
                onClick = {
                    transportHaptics.tick()
                    onToggleShuffle()
                },
                buttonSize = 48.dp,
                iconSize = 24.dp,
                inactiveAlpha = 0.72f,
            )
            IconButton(
                onClick = {
                    transportHaptics.tick()
                    onSkipPrevious()
                },
                modifier = Modifier.size(52.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = mupaTr(id = "Lagu sebelumnya", en = "Previous track", zh = "上一首"),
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
                val playPauseSwap = rememberPlayPauseSwap(playerState.showsPause)
                if (playerState.showsBuffering && playerState.showsPause) {
                    CircularProgressIndicator(
                        color = MupaPalette.LogoCharcoal,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp),
                    )
                } else {
                    MupaPlayPauseIcon(
                        swap = playPauseSwap,
                        contentDescription = if (playerState.showsPause) {
                            mupaTr(id = "Jeda", en = "Pause", zh = "暂停")
                        } else {
                            mupaTr(id = "Putar", en = "Play", zh = "播放")
                        },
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
                    contentDescription = mupaTr(id = "Lagu berikutnya", en = "Next track", zh = "下一首"),
                    tint = MupaPalette.LogoCream,
                    modifier = Modifier.size(34.dp),
                )
            }
            MupaLiquidRepeatButton(
                repeatMode = playerState.repeatMode,
                onClick = {
                    transportHaptics.tick()
                    onCycleRepeat()
                },
                buttonSize = 48.dp,
                iconSize = 24.dp,
                inactiveAlpha = 0.72f,
            )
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
                label = mupaTr(id = "Lirik", en = "Lyrics", zh = "歌词"),
                contentDesc = mupaTr(id = "Lirik", en = "Lyrics", zh = "歌词"),
                active = showInlineLyrics,
                onClick = onToggleLyrics,
            )
            NowPlayingActionButton(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = mupaTr(id = "Antrean", en = "Queue", zh = "队列"),
                contentDesc = mupaTr(id = "Antrean putar", en = "Play queue", zh = "播放队列"),
                active = playerState.activeOverlay == PlayerOverlayPane.QUEUE,
                badgeCount = playerState.queue.size.takeIf { it > 0 },
                onClick = onOpenQueue,
            )
            NowPlayingActionButton(
                icon = Icons.Rounded.GraphicEq,
                label = "EQ",
                contentDesc = mupaTr(id = "Equalizer 5-band", en = "5-band equalizer", zh = "5段均衡器"),
                active = playerState.activeOverlay == PlayerOverlayPane.EQUALIZER ||
                    playerState.eqPreset != com.xeno.mupa.playback.eq.EqPreset.FLAT,
                onClick = onOpenEqualizer,
            )
            NowPlayingActionButton(
                icon = Icons.Rounded.Movie,
                label = mupaTr(id = "Cinema", en = "Cinema", zh = "影院"),
                contentDesc = mupaTr(id = "Mode Cinema", en = "Cinema mode", zh = "影院模式"),
                active = playerState.isCinemaMode,
                onClick = onOpenCinema,
            )
        }
    }
}

@Composable
internal fun MupaLiquidShuffleButton(
    isActive: Boolean,
    onClick: () -> Unit,
    buttonSize: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    inactiveAlpha: Float = 0.72f,
) {
    val primary = MaterialTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    val activeProgress by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = MupaMotion.effectsFastSpring(),
        label = "appleShuffleActive",
    )
    val tint by androidx.compose.animation.animateColorAsState(
        targetValue = if (isActive) primary else MupaPalette.LogoCream.copy(alpha = inactiveAlpha),
        animationSpec = MupaMotion.effectsFastSpring(),
        label = "appleShuffleTint",
    )
    val desc = mupaTr(id = "Mode acak", en = "Shuffle", zh = "随机播放")

    Box(
        modifier = Modifier
            .size(buttonSize)
            .mupaTactilePress(interaction, pressedScale = 0.90f)
            .clip(CircleShape)
            .semantics { contentDescription = desc }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Shuffle,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
                .size(4.dp)
                .graphicsLayer {
                    val p = activeProgress.coerceIn(0f, 1f)
                    alpha = p
                    scaleX = p
                    scaleY = p
                }
                .clip(CircleShape)
                .background(primary),
        )
    }
}

@Composable
internal fun MupaLiquidRepeatButton(
    repeatMode: RepeatMode,
    onClick: () -> Unit,
    buttonSize: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    inactiveAlpha: Float = 0.72f,
) {
    val isActive = repeatMode != RepeatMode.OFF
    val primary = MaterialTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    val activeProgress by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = MupaMotion.effectsFastSpring(),
        label = "appleRepeatActive",
    )
    val tint by androidx.compose.animation.animateColorAsState(
        targetValue = if (isActive) primary else MupaPalette.LogoCream.copy(alpha = inactiveAlpha),
        animationSpec = MupaMotion.effectsFastSpring(),
        label = "appleRepeatTint",
    )
    val desc = mupaTr(id = "Mode ulangi", en = "Repeat", zh = "循环模式")

    Box(
        modifier = Modifier
            .size(buttonSize)
            .mupaTactilePress(interaction, pressedScale = 0.90f)
            .clip(CircleShape)
            .semantics { contentDescription = desc }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = repeatMode == RepeatMode.ONE,
            transitionSpec = {
                (fadeIn(MupaMotion.effectsFastSpring()) + scaleIn(
                    initialScale = 0.88f,
                    animationSpec = MupaMotion.spatialFastSpring(),
                )).togetherWith(
                    fadeOut(MupaMotion.effectsFastSpring()) + scaleOut(
                        targetScale = 0.88f,
                        animationSpec = MupaMotion.effectsFastSpring(),
                    ),
                )
            },
            label = "appleRepeatIconMorph",
        ) { isRepeatOne ->
            Icon(
                imageVector = if (isRepeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
                .size(4.dp)
                .graphicsLayer {
                    val p = activeProgress.coerceIn(0f, 1f)
                    alpha = p
                    scaleX = p
                    scaleY = p
                }
                .clip(CircleShape)
                .background(primary),
        )
    }
}

@Composable
internal fun localizedQueueSourceLabel(source: com.xeno.mupa.core.model.QueueSource): String = when (source) {
    is com.xeno.mupa.core.model.QueueSource.Radio -> mupaTr(
        id = source.displayLabel,
        en = "Radio from '${source.seedTitle}'",
        zh = "'${source.seedTitle}' 电台",
    )
    is com.xeno.mupa.core.model.QueueSource.Artist -> mupaTr(
        id = source.displayLabel,
        en = "${source.artistName} Radio",
        zh = "${source.artistName} 电台",
    )
    is com.xeno.mupa.core.model.QueueSource.Local -> if (source.label == "Pustaka Lokal") {
        mupaTr(id = source.displayLabel, en = "Local Library", zh = "本地音乐库")
    } else {
        source.displayLabel
    }
    else -> source.displayLabel
}
