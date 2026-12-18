package com.xeno.mupa.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.component.UltraDynamicBackground
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import java.io.File

/**
 * Host pratinjau Live Style Selector & overlay finishing label piringan Vinyl (v6.3.0 modular).
 */
@Composable
internal fun MupaStyleSelectorPreviewHost(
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
    val previewMeltBase = if (appearance.isOledMode && !appearance.isUltraDynamicEnabled) Color.Black else previewUdPalette.bgDeep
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

internal fun DrawScope.drawVinylLabelFinishOverlay() {
    val r = size.minDimension * 0.5f
    if (r <= 1f) return
    val c = Offset(r, r)
    // Rim tepi halus label
    drawCircle(
        color = Color.White.copy(alpha = 0.20f),
        radius = (r - 0.5.dp.toPx()).coerceAtLeast(1f),
        center = c,
        style = Stroke(width = 1.dp.toPx()),
    )
    // Cincin tekan kertas label tengah
    val paperR = r * 0.28f
    drawCircle(
        color = Color.Black.copy(alpha = 0.28f),
        radius = paperR,
        center = c,
        style = Stroke(width = 1.dp.toPx()),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.12f),
        radius = (paperR - 1.dp.toPx()).coerceAtLeast(1f),
        center = c,
        style = Stroke(width = 0.6.dp.toPx()),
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
        style = Stroke(width = 0.85.dp.toPx()),
    )
    drawCircle(
        color = Color(0xFF070709),
        radius = spindleInnerR,
        center = c,
    )
}
