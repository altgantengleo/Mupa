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
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import java.util.Locale
import kotlin.math.roundToInt


/**
 * Mupa v3.9.0 — Mode Landscape Split-Pane Now Playing (terinspirasi Mochy FlagshipLandscape, anti-overflow):
 * - Kolom Kiri (45%): Header ringkas + Cover adaptif + Judul/Artis/Like + Seekbar + Transport + Aksi Cepat.
 * - Kolom Kanan (55%): Lirik Sinkron Live lengkap dengan tombol cepat Terjemahan ID, Romaji, & Sumber Lirik.
 */
@Composable
internal fun MupaLandscapeNowPlayingContent(
    track: Track,
    dispTitle: String,
    dispSubtitle: String,
    dispSourceLabel: String,
    playerState: MupaPlayerUiState,
    coverSize: Dp,
    isFullBleed: Boolean,
    fullPlayerStyle: FullPlayerStyle = if (isFullBleed) FullPlayerStyle.FULL_BLEED else FullPlayerStyle.MUPA_AURA,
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
    onAutoSyncLyricsOffset: () -> Unit = {},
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
                        contentDescription = mupaTr(
                            id = "Ciutkan pemutar",
                            en = "Collapse player",
                            zh = "收起播放器",
                        ),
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
                            contentDescription = mupaTr(
                                id = "Output Audio",
                                en = "Audio Output",
                                zh = "音频输出",
                            ),
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    val isPlayingFlacLandscape = com.xeno.mupa.playback.MupaMediaSessionBridge.latestAudioStats.let { st ->
                        st.mediaId == track.id && st.mimeType.contains("flac", ignoreCase = true)
                    }
                    val sourceOrDeviceText = if (audioOutput.isExternalConnected) {
                        when (audioOutput.activeDevice.name) {
                            "Headset Kabel" -> mupaTr(id = "Headset Kabel", en = "Wired Headset", zh = "有线耳机")
                            "Audio Bluetooth" -> mupaTr(id = "Audio Bluetooth", en = "Bluetooth Audio", zh = "蓝牙音频")
                            else -> audioOutput.activeDevice.name
                        }
                    } else {
                        localizedQueueSourceLabel(playerState.queueSource).ifBlank { dispSourceLabel }
                    }
                    Text(
                        text = buildString {
                            append(sourceOrDeviceText)
                            if (isPlayingFlacLandscape) append(" · FLAC")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (audioOutput.isExternalConnected) Color(0xFF34D399) else MupaPalette.LogoCream.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val studioBadge = formatStudioSpeedPitchBadge(
                    speed = playerState.playbackSpeed,
                    pitch = playerState.playbackPitch,
                )
                if (studioBadge != null) {
                    Box(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(if (showBleedVisual) Color.Black.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.14f))
                            .clickable {
                                haptics.tick()
                                onOpenEqualizer()
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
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
                        com.xeno.mupa.core.designsystem.component.MupaSmoothMarqueeText(
                            text = dispTitle,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MupaPalette.LogoCream,
                            isActive = playerState.isPlaying,
                            modifier = Modifier.fillMaxWidth(),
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
                        com.xeno.mupa.core.designsystem.component.MupaSmoothMarqueeText(
                            text = dispTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MupaPalette.LogoCream,
                            isActive = playerState.isPlaying,
                            modifier = Modifier.fillMaxWidth(),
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
                        contentDescription = mupaTr(id = "Mode acak", en = "Shuffle", zh = "随机播放"),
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
                        contentDescription = mupaTr(id = "Sebelumnya", en = "Previous", zh = "上一首"),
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
                        contentDescription = if (playerState.isPlaying) {
                            mupaTr(id = "Jeda", en = "Pause", zh = "暂停")
                        } else {
                            mupaTr(id = "Putar", en = "Play", zh = "播放")
                        },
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
                        contentDescription = mupaTr(id = "Berikutnya", en = "Next", zh = "下一首"),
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
                        contentDescription = mupaTr(id = "Mode ulangi", en = "Repeat", zh = "循环模式"),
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
                    label = mupaTr(id = "Antrean", en = "Queue", zh = "队列"),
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
                    label = mupaTr(id = "Cinema", en = "Cinema", zh = "影院"),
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
                    label = when (fullPlayerStyle) {
                        FullPlayerStyle.FULL_BLEED -> "Bleed"
                        FullPlayerStyle.MUPA_AURA -> "Aura"
                        FullPlayerStyle.VINYL_TURNTABLE -> "Vinyl"
                    },
                    active = fullPlayerStyle != FullPlayerStyle.MUPA_AURA,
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
                        text = mupaTr(id = "Lirik", en = "Lyrics", zh = "歌词"),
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
                                contentDescription = mupaTr(
                                    id = "Terjemahkan lirik",
                                    en = "Translate lyrics",
                                    zh = "翻译歌词",
                                ),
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
                                    text = mupaTr(id = "Romaji", en = "Romaji", zh = "罗马音"),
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
                                contentDescription = mupaTr(
                                    id = "Muat ulang lirik",
                                    en = "Reload lyrics",
                                    zh = "重新加载歌词",
                                ),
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
                                contentDescription = mupaTr(
                                    id = "Sumber & offset lirik",
                                    en = "Lyrics sources & offset",
                                    zh = "歌词来源与偏移",
                                ),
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
                            contentDescription = mupaTr(
                                id = "Menu lainnya",
                                en = "More menu",
                                zh = "更多菜单",
                            ),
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
                    contentDescription = mupaTr(
                        id = "Tersimpan offline",
                        en = "Saved offline",
                        zh = "已离线缓存",
                    ),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.DownloadForOffline,
                    contentDescription = mupaTr(
                        id = "Unduh lagu",
                        en = "Download track",
                        zh = "下载歌曲",
                    ),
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
        translucentBackdrop -> Color.White.copy(alpha = 0.13f)
        else -> Color.White.copy(alpha = 0.09f)
    }
    val borderColor = when {
        active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        translucentBackdrop -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(MupaRadii.Pill)
            .background(bgColor)
            .border(0.75.dp, borderColor, MupaRadii.Pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.90f),
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = if (active) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.92f),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (badgeCount != null && badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        else Color.White.copy(alpha = 0.14f),
                    )
                    .padding(horizontal = 4.5.dp, vertical = 0.5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
