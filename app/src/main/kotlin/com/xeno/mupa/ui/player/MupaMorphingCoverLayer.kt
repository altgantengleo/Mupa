package com.xeno.mupa.ui.player

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.component.UltraDynamicBackground
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.artwork.AnimatedArtworkConfig
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Latar Ultra Dynamic Full Now Playing + panggung Portrait Vinyl + kanvas ambient pre-blur Full Bleed.
 */
@Composable
internal fun MupaFullPlayerBackdropLayer(
    track: Track,
    settledCoverTrack: Track,
    playerState: MupaPlayerUiState,
    sheetState: MupaPlayerSheetState,
    appearance: MupaAppearance,
    isThermalSaver: Boolean,
    isFullBleedMode: Boolean,
    isPortraitVinylMode: Boolean,
    isLandscapeLayout: Boolean,
    showInlineLyrics: Boolean,
    statusBarTopDp: Dp,
    trackTransitionDir: Int,
    vinylCarouselState: MupaVinylCarouselState,
    prevPreviewTrack: Track?,
    nextPreviewTrack: Track?,
    vinylDiscAngle: MutableFloatState,
    coverLyricsAlpha: Float,
    ambientBleedBitmap: Bitmap?,
    fullCoverDragAnim: Animatable<Float, AnimationVector1D>,
    progressProvider: () -> Float,
    fullDragDownModifier: Modifier,
) {
    val udPalette = appearance.effectiveUltraDynamicPalette
    val useOledBlackPlayer = appearance.isOledMode && !appearance.isUltraDynamicEnabled
    val meltBaseColor = if (useOledBlackPlayer) Color.Black else udPalette.bgDeep
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = MupaPlayerMorphMath.udBackdropAlpha(progressProvider())
            }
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
            enableDrift = !isThermalSaver &&
                playerState.isPlaying &&
                !(isFullBleedMode && sheetState.isSettledExpanded && (!showInlineLyrics || isLandscapeLayout)) &&
                !(isPortraitVinylMode && sheetState.isSettledExpanded && !showInlineLyrics),
            isPlaying = playerState.isPlaying,
        )

        if (isPortraitVinylMode) {
            MupaVinylTurntableStage(
                artworkUrl = settledCoverTrack.artworkUrl,
                title = settledCoverTrack.title,
                isPlaying = playerState.isPlaying,
                progressFraction = playerState.progressFraction,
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
                if (isLandscapeLayout) {
                    val leftAlpha = if (useOledBlackPlayer) 0.18f else 0.12f
                    val midAlpha = if (useOledBlackPlayer) 0.44f else 0.34f
                    val rightAlpha = if (useOledBlackPlayer) 0.70f else 0.58f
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
                    val midAlpha = if (useOledBlackPlayer) 0.42f else 0.34f
                    val lowAlpha = if (useOledBlackPlayer) 0.72f else 0.64f
                    val botAlpha = if (useOledBlackPlayer) 0.88f else 0.80f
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

/**
 * 1-Geometri Terpadu Cover Morphing (`mupa_morphing_cover`):
 * Mini 44x44 (12dp) <-> Mupa Aura 3-Card Carousel / Full Bleed (0..70% DstOut) / Portrait Vinyl `key(slot.uid)`.
 */
@Composable
internal fun MupaMorphingCoverLayer(
    coverContext: Context,
    density: Density,
    playerState: MupaPlayerUiState,
    sheetState: MupaPlayerSheetState,
    appearance: MupaAppearance,
    settledCoverTrack: Track,
    incomingCoverTrack: Track?,
    incomingCoverReady: Boolean,
    onIncomingCoverReady: () -> Unit,
    nextPreviewTrack: Track?,
    prevPreviewTrack: Track?,
    trackTransitionDir: Int,
    miniCoverSizeDp: Dp,
    fullCoverSizeDp: Dp,
    fullWidthPx: Float,
    fullHeightPx: Float,
    statusTopPx: Float,
    defaultMiniX: Float,
    defaultMiniY: Float,
    defaultFullX: Float,
    defaultFullY: Float,
    measuredMiniX: Float,
    measuredMiniY: Float,
    measuredFullX: Float,
    measuredFullY: Float,
    bleedTargetW: Float,
    bleedTargetH: Float,
    coverCardGapPx: Float,
    coverLyricsAlpha: Float,
    coverPlayBreath: Float,
    isBleedMorphActive: Boolean,
    isVinylMode: Boolean,
    isPortraitVinylMode: Boolean,
    isLandscapeLayout: Boolean,
    showInlineLyrics: Boolean,
    isThermalSaver: Boolean,
    isAppForeground: Boolean,
    vinylCarouselState: MupaVinylCarouselState,
    vinylDiscAngle: MutableFloatState,
    vinylCollapseStartDeg: Float,
    fullCoverDragAnim: Animatable<Float, AnimationVector1D>,
    coverCarouselAnim: Animatable<Float, AnimationVector1D>,
    quinticBottomEraseMask: Brush,
    quinticRightEraseMask: Brush,
    progressProvider: () -> Float,
) {
    val incoming = incomingCoverTrack
    val rightCardTrack = if (incoming != null && trackTransitionDir > 0) incoming else nextPreviewTrack
    val leftCardTrack = if (incoming != null && trackTransitionDir < 0) incoming else prevPreviewTrack
    val isExpandedNow = sheetState.isExpanded
    val miniSizePx = with(density) { miniCoverSizeDp.toPx() }
    val auraSizePx = with(density) { fullCoverSizeDp.toPx() }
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
                val sx = if (!measuredMiniX.isNaN()) measuredMiniX else defaultMiniX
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
        if (isPortraitVinylMode) {
            val vinylSlots = vinylCarouselState.slots
            for (slot in vinylSlots) {
                key(slot.uid) {
                    val isCurrentSlot = slot.step == vinylCarouselState.settledStep
                    val pinnedArt = remember { arrayOfNulls<String>(1) }
                    if (pinnedArt[0].isNullOrBlank()) pinnedArt[0] = slot.track.artworkUrl
                    val slotArt = pinnedArt[0] ?: slot.track.artworkUrl
                    val slotTitle = slot.track.title
                    val slotTrackId = slot.track.id
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                val offsetSteps = vinylCarouselState.offsetOf(slot.step)
                                if (isCurrentSlot) {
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
                                    shadowElevation = (14.dp * sin(m * PI.toFloat()).coerceAtLeast(0f)).toPx()
                                    ambientShadowColor = Color.Black.copy(alpha = 0.54f)
                                    spotShadowColor = Color.Black.copy(alpha = 0.64f)
                                    compositingStrategy = CompositingStrategy.Auto
                                } else {
                                    val visible = m > 0.60f && abs(offsetSteps) < 1.25f
                                    alpha = if (!visible) 0f else ((m - 0.60f) / 0.35f).coerceIn(0f, 1f)
                                    translationX = offsetSteps * vinylDiscSpacingPx * m
                                    translationY = 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                    shadowElevation = 0f
                                    shape = CircleShape
                                    clip = true
                                    compositingStrategy = CompositingStrategy.Auto
                                }
                            }
                            .background(Color(0xFF1A1E26)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!slotArt.isNullOrBlank()) {
                            val dataModel: Any = if (slotArt.startsWith("/")) File(slotArt) else slotArt
                            val cacheKey = "mupa_cover_$slotTrackId"
                            val labelRequest = remember(slotTrackId, slotArt) {
                                ImageRequest.Builder(coverContext)
                                    .data(dataModel)
                                    .size(768)
                                    .memoryCacheKey(cacheKey)
                                    .placeholderMemoryCacheKey(cacheKey)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = labelRequest,
                                contentDescription = slotTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (isCurrentSlot) {
                                            val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                            val spinDeg = if (m >= 0.99f) {
                                                vinylDiscAngle.floatValue
                                            } else {
                                                val spinT = ((m - 0.15f) / 0.80f).coerceIn(0f, 1f)
                                                vinylCollapseStartDeg * spinT * spinT * (3f - 2f * spinT)
                                            }
                                            rotationZ = spinDeg
                                        } else {
                                            rotationZ = vinylDiscAngle.floatValue
                                        }
                                    },
                            )
                        }
                        Spacer(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val m = MupaPlayerMorphMath.coverMorphFraction(progressProvider())
                                    alpha = if (isCurrentSlot) ((m - 0.45f) / 0.48f).coerceIn(0f, 1f) else 1f
                                }
                                .drawBehind { drawVinylLabelFinishOverlay() },
                        )
                    }
                }
            }
        } else {
            // Kartu Tengah (Aktif)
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
                            val frac = (abs(baseOffset) / stridePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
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
                    .background(
                        if (isBleedMorphActive || (isVinylMode && isLandscapeLayout && sheetState.progress > 0.72f)) {
                            Color.Transparent
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!isBleedMorphActive && !(isVinylMode && isLandscapeLayout)) {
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
                                    } else {
                                        rotationZ = 0f
                                    }
                                },
                        )
                    }
                }
                val animArtworkUrl = if (isBleedMorphActive && !isLandscapeLayout) {
                    playerState.animatedArtworkTallUrl ?: playerState.animatedArtworkSquareUrl
                } else {
                    playerState.animatedArtworkSquareUrl ?: playerState.animatedArtworkTallUrl
                }
                val canPlayAnimArt = !animArtworkUrl.isNullOrBlank() &&
                    AnimatedArtworkConfig.isEnabled &&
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
            }

            // Kartu Kanan (Next Preview / Incoming Next)
            if ((!isBleedMorphActive || !isLandscapeLayout) && isExpandedNow && rightCardTrack != null) {
                MupaNeighborCoverCard(
                    cardTrack = rightCardTrack,
                    isRightSide = true,
                    coverContext = coverContext,
                    incomingCoverTrack = incomingCoverTrack,
                    incomingCoverReady = incomingCoverReady,
                    onIncomingCoverReady = onIncomingCoverReady,
                    trackTransitionDir = trackTransitionDir,
                    miniCoverSizeDp = miniCoverSizeDp,
                    fullCoverSizeDp = fullCoverSizeDp,
                    fullWidthPx = fullWidthPx,
                    coverCardGapPx = coverCardGapPx,
                    coverPlayBreath = coverPlayBreath,
                    isBleedMorphActive = isBleedMorphActive,
                    isLandscapeLayout = isLandscapeLayout,
                    fullCoverDragAnim = fullCoverDragAnim,
                    coverCarouselAnim = coverCarouselAnim,
                    quinticBottomEraseMask = quinticBottomEraseMask,
                    progressProvider = progressProvider,
                )
            }

            // Kartu Kiri (Prev Preview / Incoming Prev)
            if ((!isBleedMorphActive || !isLandscapeLayout) && isExpandedNow && leftCardTrack != null) {
                MupaNeighborCoverCard(
                    cardTrack = leftCardTrack,
                    isRightSide = false,
                    coverContext = coverContext,
                    incomingCoverTrack = incomingCoverTrack,
                    incomingCoverReady = incomingCoverReady,
                    onIncomingCoverReady = onIncomingCoverReady,
                    trackTransitionDir = trackTransitionDir,
                    miniCoverSizeDp = miniCoverSizeDp,
                    fullCoverSizeDp = fullCoverSizeDp,
                    fullWidthPx = fullWidthPx,
                    coverCardGapPx = coverCardGapPx,
                    coverPlayBreath = coverPlayBreath,
                    isBleedMorphActive = isBleedMorphActive,
                    isLandscapeLayout = isLandscapeLayout,
                    fullCoverDragAnim = fullCoverDragAnim,
                    coverCarouselAnim = coverCarouselAnim,
                    quinticBottomEraseMask = quinticBottomEraseMask,
                    progressProvider = progressProvider,
                )
            }
        }
    }
}

@Composable
private fun MupaNeighborCoverCard(
    cardTrack: Track,
    isRightSide: Boolean,
    coverContext: Context,
    incomingCoverTrack: Track?,
    incomingCoverReady: Boolean,
    onIncomingCoverReady: () -> Unit,
    trackTransitionDir: Int,
    miniCoverSizeDp: Dp,
    fullCoverSizeDp: Dp,
    fullWidthPx: Float,
    coverCardGapPx: Float,
    coverPlayBreath: Float,
    isBleedMorphActive: Boolean,
    isLandscapeLayout: Boolean,
    fullCoverDragAnim: Animatable<Float, AnimationVector1D>,
    coverCarouselAnim: Animatable<Float, AnimationVector1D>,
    quinticBottomEraseMask: Brush,
    progressProvider: () -> Float,
) {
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
                val slideActive = incomingCoverTrack != null && incomingCoverReady &&
                    if (isRightSide) trackTransitionDir > 0 else trackTransitionDir < 0
                val baseOffset = if (isRightSide) {
                    if (slideActive) -coverCarouselAnim.value * stridePx else fullCoverDragAnim.value.coerceAtMost(0f)
                } else {
                    if (slideActive) coverCarouselAnim.value * stridePx else fullCoverDragAnim.value.coerceAtLeast(0f)
                }
                val visible = m > 0.6f && ((if (isRightSide) baseOffset < -0.5f else baseOffset > 0.5f) || slideActive)
                val frac = ((if (isRightSide) -baseOffset else baseOffset) / stridePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                alpha = when {
                    !visible -> 0f
                    isLandscapeLayout -> (0.35f + 0.65f * frac).coerceIn(0f, 1f)
                    else -> 1f
                }
                translationX = if (isRightSide) baseOffset + stridePx else baseOffset - stridePx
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
        val art = cardTrack.artworkUrl
        if (!art.isNullOrBlank()) {
            val dataModel: Any = if (art.startsWith("/")) File(art) else art
            val cacheKey = "mupa_cover_${cardTrack.id}"
            AsyncImage(
                model = ImageRequest.Builder(coverContext)
                    .data(dataModel)
                    .size(if (isBleedMorphActive) 1024 else 768)
                    .memoryCacheKey(cacheKey)
                    .placeholderMemoryCacheKey(cacheKey)
                    .crossfade(false)
                    .build(),
                contentDescription = cardTrack.title,
                contentScale = ContentScale.Crop,
                onSuccess = {
                    if (incomingCoverTrack != null && incomingCoverTrack.id == cardTrack.id) {
                        onIncomingCoverReady()
                    }
                },
                onError = {
                    if (incomingCoverTrack != null && incomingCoverTrack.id == cardTrack.id) {
                        onIncomingCoverReady()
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
                        } else {
                            rotationZ = 0f
                        }
                    },
            )
        }
    }
}

/** Scrim atas & scrim bawah Landscape Full Bleed untuk menjaga kontras teks statusbar dan kontrol. */
@Composable
internal fun BoxScope.MupaFullPlayerScrimsLayer(
    track: Track,
    appearance: MupaAppearance,
    isFullBleedMode: Boolean,
    isLandscapeLayout: Boolean,
    statusBarTopDp: Dp,
    progressProvider: () -> Float,
) {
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
        val meltScrimColor = if (appearance.isOledMode && !appearance.isUltraDynamicEnabled) Color.Black else appearance.effectiveUltraDynamicPalette.bgDeep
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

@Composable
internal fun MupaVinylTonearmLiveHost(
    isPlaying: Boolean,
    fallbackProgressFraction: Float,
    fallbackDurationMs: Long,
    trackKey: String,
    accentColor: Color,
    statusBarTopDp: Dp,
    carouselState: MupaVinylCarouselState,
    morphProgressProvider: () -> Float,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liveProg by LocalPlaybackProgressFlow.current.collectAsStateWithLifecycle()
    val effectiveVinylProgress = if (liveProg.durationMs > 0L) {
        liveProg.progressFraction
    } else {
        fallbackProgressFraction
    }
    val effectiveDurationMs = if (liveProg.durationMs > 0L) {
        liveProg.durationMs
    } else {
        fallbackDurationMs
    }
    MupaVinylTonearmOverlay(
        isPlaying = isPlaying,
        progressFraction = effectiveVinylProgress,
        durationMs = effectiveDurationMs,
        trackKey = trackKey,
        accentColor = accentColor,
        statusBarTopDp = statusBarTopDp,
        isPreview = false,
        carouselState = carouselState,
        morphProgressProvider = morphProgressProvider,
        onSeekTo = onSeekTo,
        modifier = modifier,
    )
}
