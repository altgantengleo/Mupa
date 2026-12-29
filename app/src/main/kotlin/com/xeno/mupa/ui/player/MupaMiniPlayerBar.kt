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
import com.xeno.mupa.core.designsystem.component.mupaInteractiveLiquidTouch
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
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
    streamIssue: com.xeno.mupa.playback.MupaStreamIssue = com.xeno.mupa.playback.MupaStreamIssue.NONE,
    showArtwork: Boolean = true,
    swipeContentOffsetPx: Float = 0f,
    trackTransitionDir: Int = 1,
    onArtworkSlotPositioned: ((Float, Float) -> Unit)? = null,
) {
    val disp = remember(track, stripArtistName) { TrackDisplayRules.formatTrack(track, stripArtistName) }
    val appearance = LocalMupaAppearance.current
    val lookSpec = com.xeno.mupa.core.designsystem.theme.LocalMupaLookSpec.current
    val udPalette = appearance.effectiveUltraDynamicPalette
    val miniCornerDp = if (lookSpec.usesSharpGeometry) {
        (lookSpec.cardCornerDp + 2.dp).coerceIn(4.dp, 10.dp)
    } else {
        22.dp
    }
    val miniShape = if (lookSpec.usesSharpGeometry) RoundedCornerShape(miniCornerDp) else MupaRadii.MiniPlayer
    val miniPlayerContentDesc = mupaTr(
        id = "Mini player: ${disp.title}, ${disp.subtitle}. Ketuk untuk membuka pemutar penuh",
        en = "Mini player: ${disp.title}, ${disp.subtitle}. Tap to open full player",
        zh = "迷你播放器：${disp.title}，${disp.subtitle}。轻点展开完整播放器",
    )

    MupaGlassSurface(
        shape = miniShape,
        cornerRadiusDp = miniCornerDp,
        interactive = true,
        pressedScale = 1.0f,
        modifier = modifier
            .testTag("mupa_mini_player")
            .semantics { contentDescription = miniPlayerContentDesc }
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

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            clip = true
                            translationX = swipeContentOffsetPx
                        },
                ) {
                    AnimatedContent(
                        targetState = Pair(track.id, disp),
                        transitionSpec = {
                            val dir = if (trackTransitionDir >= 0) 1 else -1
                            (slideInHorizontally(
                                animationSpec = MupaMotion.spatialFastSpring(),
                                initialOffsetX = { (it * 0.22f * dir).toInt() },
                            ) + fadeIn(
                                animationSpec = MupaMotion.effectsFastSpring(),
                            ) + scaleIn(
                                initialScale = 0.96f,
                                animationSpec = MupaMotion.spatialFastSpring(),
                            )) togetherWith (slideOutHorizontally(
                                animationSpec = MupaMotion.spatialFastSpring(),
                                targetOffsetX = { (-it * 0.16f * dir).toInt() },
                            ) + fadeOut(
                                animationSpec = MupaMotion.effectsFastSpring(),
                            ))
                        },
                        contentKey = { it.first },
                        label = "miniPlayerTrackMorph",
                    ) { (_, itemDisp) ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = itemDisp.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val issueText = streamIssueText(streamIssue)
                            Text(
                                text = issueText ?: itemDisp.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (issueText != null) {
                                    MupaPalette.CoralSoft
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                val playInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .mupaTactilePress(playInteraction, pressedScale = 0.89f)
                        .clip(CircleShape)
                        .mupaInteractiveLiquidTouch(causticColor = Color.White)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            onClick = onTogglePlayPause,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = MupaPalette.LogoCharcoal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else if (streamIssue.isFailed) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = streamRetryLabel(),
                            tint = MupaPalette.LogoCharcoal,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (scaleIn(
                                    initialScale = 0.72f,
                                    animationSpec = MupaMotion.spatialFastSpring(),
                                ) + fadeIn(MupaMotion.effectsFastSpring())) togetherWith
                                    (scaleOut(
                                        targetScale = 0.72f,
                                        animationSpec = MupaMotion.effectsFastSpring(),
                                    ) + fadeOut(MupaMotion.effectsFastSpring()))
                            },
                            label = "miniPlayPauseMorph",
                        ) { playingNow ->
                            Icon(
                                imageVector = if (playingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playingNow) {
                                    mupaTr(id = "Jeda", en = "Pause", zh = "暂停")
                                } else {
                                    mupaTr(id = "Putar", en = "Play", zh = "播放")
                                },
                                tint = MupaPalette.LogoCharcoal,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                val nextInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onSkipNext,
                    interactionSource = nextInteraction,
                    modifier = Modifier
                        .size(40.dp)
                        .mupaTactilePress(nextInteraction, pressedScale = 0.88f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = mupaTr(id = "Lagu berikutnya", en = "Next track", zh = "下一首"),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // v6.3.0 Zero-Recomposition Progress Hairline: baca progress State HANYA di draw-phase!
            MupaMiniPlayerProgressHairline(
                fallbackProgressFraction = progressFraction,
                isWalkman = appearance.themePreset == com.xeno.mupa.core.model.MupaThemePreset.ANALOG_WALKMAN,
                hairlineAccent = if (appearance.shouldRenderUltraDynamic && udPalette.glowIntensity > 0.08f) {
                    udPalette.glow1
                } else {
                    MaterialTheme.colorScheme.primary
                },
                walkmanAmber = MaterialTheme.colorScheme.primary,
                walkmanPeak = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(if (appearance.themePreset == com.xeno.mupa.core.model.MupaThemePreset.ANALOG_WALKMAN) 3.dp else 2.4.dp),
            )
        }
    }
}

@Composable
private fun MupaMiniPlayerProgressHairline(
    fallbackProgressFraction: Float,
    isWalkman: Boolean,
    hairlineAccent: Color,
    walkmanAmber: Color,
    walkmanPeak: Color,
    modifier: Modifier = Modifier,
) {
    val liveProgressState = LocalPlaybackProgressFlow.current.collectAsStateWithLifecycle()
    val hairlineBrush = remember(hairlineAccent) {
        Brush.horizontalGradient(
            0.0f to hairlineAccent.copy(alpha = 0.85f),
            0.82f to hairlineAccent,
            1.0f to MupaPalette.LogoCream,
        )
    }
    Box(
        modifier = modifier.drawBehind {
            drawRect(color = Color.White.copy(alpha = 0.08f))
            val live = liveProgressState.value
            val fraction = (if (live.durationMs > 0L) live.progressFraction else fallbackProgressFraction)
                .coerceIn(0f, 1f)
            if (isWalkman) {
                val segments = 32
                val gap = 2.dp.toPx()
                val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(1f)
                val litCount = (fraction * segments).toInt()
                for (i in 0 until segments) {
                    val x = i * (segW + gap)
                    val segColor = when {
                        i >= litCount -> walkmanAmber.copy(alpha = 0.14f)
                        i >= (segments * 0.82f).toInt() -> walkmanPeak
                        else -> walkmanAmber
                    }
                    drawRect(
                        color = segColor,
                        topLeft = Offset(x, 0f),
                        size = androidx.compose.ui.geometry.Size(segW, size.height),
                    )
                }
            } else {
                val fillW = size.width * fraction
                if (fillW > 0.5f) {
                    drawRoundRect(
                        brush = hairlineBrush,
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(fillW, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }
        },
    )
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
