package com.xeno.mupa.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.haptic.rememberMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaHapticEnabled
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.HapticIntensity
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin

/**
 * Overlay pemilih gaya Full Player bergaya iOS Lock-Screen (Mupa v6.2.0).
 *
 * Dipicu ketika pengguna menekan lama (long-press) area sampul pada Full Player.
 * Seluruh interpolasi skala/alfa kartu berjalan di dalam `graphicsLayer` agar tetap 120 Hz
 * tanpa memicu rekomposisi berlebih saat menggeser `HorizontalPager`.
 */
@Composable
fun MupaFullPlayerStylePickerOverlay(
    currentStyle: FullPlayerStyle,
    artworkUrl: String?,
    trackTitle: String,
    artistName: String,
    accentColor: Color,
    onSelectStyle: (FullPlayerStyle) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val styles = remember { FullPlayerStyle.entries }
    val initialPage = remember(currentStyle) {
        currentStyle.ordinal.coerceIn(0, styles.lastIndex)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { styles.size }
    val haptics = rememberMupaHaptics(
        enabled = LocalMupaHapticEnabled.current,
        intensity = HapticIntensity.MID,
    )
    val coroutineScope = rememberCoroutineScope()

    // Animasi masuk halus (fade + scale) pada render thread via graphicsLayer.
    val entranceProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entranceProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        )
    }

    // Detak haptik setiap kali halaman yang menetap (settledPage) berpindah.
    var lastSettledPage by remember { mutableIntStateOf(initialPage) }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != lastSettledPage) {
            lastSettledPage = pagerState.settledPage
            haptics.tick()
        }
    }

    val selectedStyle by remember {
        derivedStateOf {
            styles[pagerState.currentPage.coerceIn(0, styles.lastIndex)]
        }
    }
    val safeTitle = trackTitle.ifBlank { "Now Playing" }
    val safeArtist = artistName.ifBlank { "Mupa Audio" }
    val pillContentColor = remember(accentColor) {
        if (accentColor.luminance() > 0.55f) Color(0xFF0E1116) else Color.White
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = entranceProgress.value
            }
            .background(Color.Black.copy(alpha = 0.78f))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.22f),
                        Color.Transparent,
                    ),
                    radius = 900f,
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = entranceProgress.value
                    val s = lerp(0.94f, 1.0f, p)
                    scaleX = s
                    scaleY = s
                }
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Gaya Pemutar",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Geser kiri/kanan lalu ketuk untuk menerapkan",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )
            }

            // Carousel Gaya (iOS Lock-Screen style peek kiri & kanan)
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 44.dp),
                pageSpacing = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(vertical = 12.dp),
            ) { page ->
                val style = styles[page]
                val isCurrentActive = style == currentStyle

                StylePickerPreviewCard(
                    style = style,
                    isCurrentActive = isCurrentActive,
                    artworkUrl = artworkUrl,
                    trackTitle = safeTitle,
                    artistName = safeArtist,
                    accentColor = accentColor,
                    onClick = {
                        haptics.confirm()
                        onSelectStyle(style)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val pageOffset = (
                                (pagerState.currentPage - page) +
                                    pagerState.currentPageOffsetFraction
                                ).absoluteValue.coerceIn(0f, 1f)
                            val focus = 1f - pageOffset
                            val scale = lerp(0.90f, 1.0f, focus)
                            scaleX = scale
                            scaleY = scale
                            alpha = lerp(0.62f, 1.0f, focus)
                        },
                )
            }

            // Bottom row: Pager dot indicators + Primary pill button + Batal
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    styles.forEachIndexed { index, _ ->
                        val isSelected = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (isSelected) 22.dp else 7.dp,
                            animationSpec = tween(durationMillis = 200),
                            label = "styleDotWidth",
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (isSelected) accentColor else Color.White.copy(alpha = 0.34f),
                            animationSpec = tween(durationMillis = 200),
                            label = "styleDotColor",
                        )
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            haptics.confirm()
                            onSelectStyle(selectedStyle)
                            onDismiss()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = pillContentColor,
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                        modifier = Modifier.widthIn(min = 196.dp),
                    ) {
                        Text(
                            text = "Pakai ${selectedStyle.displayName}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = Color.White.copy(alpha = 0.80f),
                        ),
                    ) {
                        Text(
                            text = "Batal",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StylePickerPreviewCard(
    style: FullPlayerStyle,
    isCurrentActive: Boolean,
    artworkUrl: String?,
    trackTitle: String,
    artistName: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(28.dp)
    val borderColor = if (isCurrentActive) {
        accentColor.copy(alpha = 0.85f)
    } else {
        Color.White.copy(alpha = 0.16f)
    }

    Surface(
        onClick = onClick,
        shape = cardShape,
        color = Color(0xFF151820).copy(alpha = 0.94f),
        border = BorderStroke(if (isCurrentActive) 1.5.dp else 1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 18.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Mini Mockup Viewport (proporsi layar pemutar portret)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.76f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0C0E13))
                    .border(
                        width = 0.75.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(20.dp),
                    ),
            ) {
                when (style) {
                    FullPlayerStyle.MUPA_AURA -> MiniMupaAuraMockup(
                        artworkUrl = artworkUrl,
                        trackTitle = trackTitle,
                        artistName = artistName,
                        accentColor = accentColor,
                    )
                    FullPlayerStyle.FULL_BLEED -> MiniFullBleedMockup(
                        artworkUrl = artworkUrl,
                        trackTitle = trackTitle,
                        artistName = artistName,
                        accentColor = accentColor,
                    )
                    FullPlayerStyle.VINYL_TURNTABLE -> MiniVinylTurntableMockup(
                        artworkUrl = artworkUrl,
                        trackTitle = trackTitle,
                        artistName = artistName,
                        accentColor = accentColor,
                    )
                    FullPlayerStyle.CASSETTE_DECK -> MiniCassetteDeckMockup(
                        artworkUrl = artworkUrl,
                        trackTitle = trackTitle,
                        artistName = artistName,
                        accentColor = accentColor,
                    )
                }

                // Active checkmark badge di sudut kanan atas preview
                if (isCurrentActive) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val badgeTint = if (accentColor.luminance() > 0.55f) {
                            Color(0xFF0E1116)
                        } else {
                            Color.White
                        }
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Aktif",
                            tint = badgeTint,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Aktif",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            ),
                            color = badgeTint,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Info gaya
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = style.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = style.description,
                style = MaterialTheme.typography.bodySmall.copy(
                    lineHeight = 16.sp,
                ),
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun MiniMupaAuraMockup(
    artworkUrl: String?,
    trackTitle: String,
    artistName: String,
    accentColor: Color,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.42f),
                        Color(0xFF121620),
                        Color(0xFF0A0C10),
                    ),
                ),
            ),
    ) {
        // Aura glow melingkar di belakang sampul
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.48f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.38f),
                    radius = size.minDimension * 0.62f,
                ),
                center = Offset(size.width * 0.5f, size.height * 0.38f),
                radius = size.minDimension * 0.62f,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Handle bar mini
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.35f)),
            )

            // Framed rounded artwork
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center,
            ) {
                MupaArtworkBox(
                    artworkUrl = artworkUrl,
                    contentDescription = trackTitle,
                    size = maxWidth,
                    shape = RoundedCornerShape(18.dp),
                    decodeSizePxOverride = 256,
                    enableCrossfade = false,
                )
            }

            MiniPlayerControlsFooter(
                trackTitle = trackTitle,
                artistName = artistName,
                accentColor = accentColor,
            )
        }
    }
}

@Composable
private fun MiniFullBleedMockup(
    artworkUrl: String?,
    trackTitle: String,
    artistName: String,
    accentColor: Color,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Sampul penuh tepi-ke-tepi di bagian atas
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.74f)
                .align(Alignment.TopCenter),
            contentAlignment = Alignment.TopCenter,
        ) {
            val coverSize = maxOf(maxWidth, maxHeight)
            MupaArtworkBox(
                artworkUrl = artworkUrl,
                contentDescription = trackTitle,
                size = coverSize,
                shape = RectangleShape,
                decodeSizePxOverride = 256,
                enableCrossfade = false,
            )
        }

        // Gradien meleleh mulus dari sampul ke panel kontrol bawah
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.14f),
                        0.40f to Color.Transparent,
                        0.66f to Color(0xFF0E1016).copy(alpha = 0.84f),
                        0.82f to Color(0xFF0A0C10),
                        1.0f to Color(0xFF0A0C10),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.55f)),
            )

            MiniPlayerControlsFooter(
                trackTitle = trackTitle,
                artistName = artistName,
                accentColor = accentColor,
            )
        }
    }
}

@Composable
private fun MiniVinylTurntableMockup(
    artworkUrl: String?,
    trackTitle: String,
    artistName: String,
    accentColor: Color,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.28f),
                        Color(0xFF111319),
                        Color(0xFF090A0E),
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.30f)),
            )

            // Piringan hitam + label sampul tengah + jarum tonearm
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center,
            ) {
                val discDiameter = maxWidth * 0.90f
                val centerLabelSize = discDiameter * 0.42f

                // Piringan hitam & alur groove
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.46f, size.height * 0.52f)
                    val radius = size.minDimension * 0.44f

                    // Base disc
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF23262E),
                                Color(0xFF0D0E12),
                                Color(0xFF181A20),
                            ),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )

                    // Specular sheen diagonal
                    drawArc(
                        color = Color.White.copy(alpha = 0.14f),
                        startAngle = -52f,
                        sweepAngle = 44f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius * 0.82f, center.y - radius * 0.82f),
                        size = Size(radius * 1.64f, radius * 1.64f),
                        style = Stroke(width = radius * 0.14f, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = Color.White.copy(alpha = 0.09f),
                        startAngle = 128f,
                        sweepAngle = 44f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius * 0.82f, center.y - radius * 0.82f),
                        size = Size(radius * 1.64f, radius * 1.64f),
                        style = Stroke(width = radius * 0.12f, cap = StrokeCap.Round),
                    )

                    // Concentric vinyl grooves
                    val grooveRatios = floatArrayOf(0.56f, 0.66f, 0.76f, 0.86f, 0.95f)
                    for (ratio in grooveRatios) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = radius * ratio,
                            center = center,
                            style = Stroke(width = 1f),
                        )
                    }

                    // Outer rim
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.5f),
                    )
                }

                // Center artwork label + spindle hole (sejajar tepat dengan pusat piringan 0.46f, 0.52f)
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = (-maxWidth * 0.04f).toPx()
                            translationY = (maxHeight * 0.02f).toPx()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    MupaArtworkBox(
                        artworkUrl = artworkUrl,
                        contentDescription = trackTitle,
                        size = centerLabelSize,
                        shape = CircleShape,
                        decodeSizePxOverride = 192,
                        enableCrossfade = false,
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0E1015))
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                    )
                }

                // Tonearm di sisi kanan atas
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pivot = Offset(size.width * 0.86f, size.height * 0.18f)
                    val elbow = Offset(size.width * 0.81f, size.height * 0.54f)
                    val stylus = Offset(size.width * 0.66f, size.height * 0.68f)

                    // Pivot base
                    drawCircle(
                        color = Color(0xFF2B303A),
                        radius = size.minDimension * 0.075f,
                        center = pivot,
                    )
                    drawCircle(
                        color = Color(0xFFD5DCE6),
                        radius = size.minDimension * 0.042f,
                        center = pivot,
                    )

                    // Arm shaft
                    drawLine(
                        color = Color(0xFFD5DCE6),
                        start = pivot,
                        end = elbow,
                        strokeWidth = 3.2f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color(0xFFD5DCE6),
                        start = elbow,
                        end = stylus,
                        strokeWidth = 3.0f,
                        cap = StrokeCap.Round,
                    )

                    // Headshell + accent tip
                    drawCircle(
                        color = accentColor,
                        radius = 4.2f,
                        center = stylus,
                    )
                }
            }

            MiniPlayerControlsFooter(
                trackTitle = trackTitle,
                artistName = artistName,
                accentColor = accentColor,
            )
        }
    }
}

@Composable
private fun MiniCassetteDeckMockup(
    artworkUrl: String?,
    trackTitle: String,
    artistName: String,
    accentColor: Color,
) {
    val amberVu = Color(0xFFFFB74D)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1F1B18),
                        Color(0xFF121114),
                        Color(0xFF0A0A0D),
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f)),
            )

            // Mini Cassette Shell + Dual Reels + VU-Meter Amber
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .aspectRatio(1.52f),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val shellRadius = CornerRadius(w * 0.08f, w * 0.08f)

                        // Cangkang kaset
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF2E3138),
                                    Color(0xFF1B1D22),
                                ),
                            ),
                            cornerRadius = shellRadius,
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.20f),
                            cornerRadius = shellRadius,
                            style = Stroke(width = 1.4f),
                        )

                        // Strip label kaset bagian atas
                        val labelMarginX = w * 0.08f
                        val labelTop = h * 0.11f
                        val labelH = h * 0.56f
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.82f),
                                    accentColor.copy(alpha = 0.45f),
                                ),
                            ),
                            topLeft = Offset(labelMarginX, labelTop),
                            size = Size(w - labelMarginX * 2f, labelH),
                            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                        )

                        // Jendela pita gelap tengah
                        val winW = w * 0.62f
                        val winH = h * 0.28f
                        val winLeft = (w - winW) * 0.5f
                        val winTop = h * 0.34f
                        drawRoundRect(
                            color = Color(0xFF0E1014),
                            topLeft = Offset(winLeft, winTop),
                            size = Size(winW, winH),
                            cornerRadius = CornerRadius(winH * 0.45f, winH * 0.45f),
                        )

                        // Dual reels (kiri & kanan)
                        val reelRadius = winH * 0.36f
                        val leftReel = Offset(winLeft + winW * 0.26f, winTop + winH * 0.5f)
                        val rightReel = Offset(winLeft + winW * 0.74f, winTop + winH * 0.5f)

                        // Jembatan pita di antara kedua reel
                        drawLine(
                            color = Color(0xFF4A3728),
                            start = Offset(leftReel.x, leftReel.y + reelRadius * 0.55f),
                            end = Offset(rightReel.x, rightReel.y + reelRadius * 0.55f),
                            strokeWidth = 3f,
                        )

                        for (reelCenter in listOf(leftReel, rightReel)) {
                            // Gulungan pita coklat gelap
                            drawCircle(
                                color = Color(0xFF3A2A1E),
                                radius = reelRadius * 1.22f,
                                center = reelCenter,
                            )
                            // Hub putih-perak
                            drawCircle(
                                color = Color(0xFFE6E9EF),
                                radius = reelRadius * 0.68f,
                                center = reelCenter,
                            )
                            // Gigi reel (6 spoke)
                            for (i in 0 until 6) {
                                val angle = (i * 60.0) * (PI / 180.0)
                                val sx = reelCenter.x + (cos(angle) * reelRadius * 0.25f).toFloat()
                                val sy = reelCenter.y + (sin(angle) * reelRadius * 0.25f).toFloat()
                                val ex = reelCenter.x + (cos(angle) * reelRadius * 0.60f).toFloat()
                                val ey = reelCenter.y + (sin(angle) * reelRadius * 0.60f).toFloat()
                                drawLine(
                                    color = Color(0xFF1A1C22),
                                    start = Offset(sx, sy),
                                    end = Offset(ex, ey),
                                    strokeWidth = 1.6f,
                                    cap = StrokeCap.Round,
                                )
                            }
                            drawCircle(
                                color = Color(0xFF121419),
                                radius = reelRadius * 0.26f,
                                center = reelCenter,
                            )
                        }

                        // Trapesium head bay di bagian bawah kaset
                        val trapPath = Path().apply {
                            moveTo(w * 0.24f, h * 0.96f)
                            lineTo(w * 0.30f, h * 0.75f)
                            lineTo(w * 0.70f, h * 0.75f)
                            lineTo(w * 0.76f, h * 0.96f)
                            close()
                        }
                        drawPath(path = trapPath, color = Color(0xFF121419))

                        // 4 baut sudut
                        val screwInsetX = w * 0.06f
                        val screwInsetY = h * 0.09f
                        val screws = listOf(
                            Offset(screwInsetX, screwInsetY),
                            Offset(w - screwInsetX, screwInsetY),
                            Offset(screwInsetX, h - screwInsetY),
                            Offset(w - screwInsetX, h - screwInsetY),
                        )
                        for (s in screws) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.26f),
                                radius = 2.2f,
                                center = s,
                            )
                        }
                    }

                    // Mini thumbnail sampul di sudut kiri atas label kaset
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 14.dp, top = 11.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = artworkUrl,
                            contentDescription = trackTitle,
                            size = 20.dp,
                            shape = RoundedCornerShape(4.dp),
                            decodeSizePxOverride = 96,
                            enableCrossfade = false,
                        )
                    }
                }

                // Mini VU-Meter amber retro
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF181512))
                        .border(0.6.dp, amberVu.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "VU",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = amberVu,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    val activeBars = 7
                    for (i in 0 until 10) {
                        val barColor = when {
                            i >= activeBars -> amberVu.copy(alpha = 0.18f)
                            i >= 8 -> Color(0xFFFF5252)
                            else -> amberVu
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(barColor),
                        )
                    }
                }
            }

            MiniPlayerControlsFooter(
                trackTitle = trackTitle,
                artistName = artistName,
                accentColor = accentColor,
            )
        }
    }
}

@Composable
private fun MiniPlayerControlsFooter(
    trackTitle: String,
    artistName: String,
    accentColor: Color,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = trackTitle,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = artistName,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
            ),
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Mini progress track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.42f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(accentColor),
            )
        }

        // Mini playback controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(top = 2.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(14.dp),
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color(0xFF0E1116),
                    modifier = Modifier.size(14.dp),
                )
            }
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
