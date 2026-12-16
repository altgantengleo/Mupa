package com.xeno.mupa.ui.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val VinylBlack = Color(0xFF0B0B0E)
private val VinylEdgeHighlight = Color(0xFF282832)
private val CassetteShellDark = Color(0xFF18181D)
private val CassetteShellTop = Color(0xFF22222A)
private val CassetteShellBottom = Color(0xFF121217)
private val CassetteWindowBg = Color(0xFF0A0A0E)
private val MagneticTapeColor = Color(0xFF1F1815)
private val VuAmber = Color(0xFFFFB340)
private val VuOrange = Color(0xFFFF7A29)
private val VuPeakRed = Color(0xFFFF4747)

/**
 * Flagship 120 Hz spinning vinyl turntable artwork deck.
 *
 * Uses a `withFrameNanos` loop updating a `MutableFloatState` read exclusively inside
 * `Modifier.graphicsLayer { rotationZ = ... }` for zero recompositions per frame.
 * Pauses seamlessly at its current angle when playback pauses or thermal/performance mode activates.
 */
@Composable
fun MupaVinylTurntableArtwork(
    artworkUrl: String?,
    title: String,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val allowMotion = !appearance.isPerformanceMode && !isThermalSaver

    val discAngle = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, allowMotion) {
        if (!isPlaying || !allowMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    discAngle.floatValue = (discAngle.floatValue + dtSec * 36f) % 360f
                }
                lastNanos = frameNanos
            }
        }
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 2f else -22f,
        animationSpec = if (allowMotion) {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow,
            )
        } else {
            snap()
        },
        label = "mupaVinylTonearmAngle",
    )

    BoxWithConstraints(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight)
        val discSize = side * 0.90f
        val labelSize = discSize * 0.44f

        // Stationary plinth ambient shadow & subtle metallic platter recess
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val outerRadius = size.minDimension * 0.485f

                    // Ambient plinth drop glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.62f),
                                Color.Black.copy(alpha = 0.24f),
                                Color.Transparent,
                            ),
                            center = Offset(center.x, center.y + size.minDimension * 0.028f),
                            radius = outerRadius * 1.06f,
                        ),
                        radius = outerRadius * 1.06f,
                        center = Offset(center.x, center.y + size.minDimension * 0.028f),
                    )

                    // Subtle accent aura when playing
                    if (isPlaying) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.16f),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = outerRadius * 1.03f,
                            ),
                            radius = outerRadius * 1.03f,
                            center = center,
                        )
                    }

                    // Recessed brushed platter rim
                    drawCircle(
                        color = Color(0xFF191920),
                        radius = size.minDimension * 0.468f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                },
        )

        // Rotating vinyl disc + center album label
        Box(
            modifier = Modifier
                .size(discSize)
                .graphicsLayer {
                    rotationZ = discAngle.floatValue
                }
                .drawBehind {
                    drawVinylDiscGrooves(accentColor = accentColor)
                },
            contentAlignment = Alignment.Center,
        ) {
            // Center circular album artwork (~44% of disc diameter)
            MupaArtworkBox(
                artworkUrl = artworkUrl,
                contentDescription = title,
                size = labelSize,
                shape = CircleShape,
                modifier = Modifier.border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.18f),
                    shape = CircleShape,
                ),
            )

            // Tiny metallic center spindle hole
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFE0E2E8),
                                Color(0xFF7B7E88),
                                Color(0xFF2B2D35),
                            ),
                        ),
                    )
                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0A0A0D)),
                )
            }
        }

        // Stationary diagonal specular sheen over the spinning vinyl grooves
        Spacer(
            modifier = Modifier
                .size(discSize)
                .drawBehind {
                    val radius = size.minDimension * 0.5f
                    val center = Offset(radius, radius)
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.08f to Color.White.copy(alpha = 0.09f),
                            0.14f to Color.White.copy(alpha = 0.16f),
                            0.21f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.58f to Color.White.copy(alpha = 0.08f),
                            0.64f to Color.White.copy(alpha = 0.14f),
                            0.72f to Color.Transparent,
                            1.00f to Color.Transparent,
                            center = center,
                        ),
                        radius = radius * 0.985f,
                        center = center,
                    )
                },
        )

        // Animated tonearm anchored at top-right corner
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = tonearmAngle
                    transformOrigin = TransformOrigin(0.85f, 0.12f)
                }
                .drawBehind {
                    drawTonearm(
                        isPlaying = isPlaying,
                        accentColor = accentColor,
                    )
                },
        )
    }
}

private fun DrawScope.drawVinylDiscGrooves(accentColor: Color) {
    val radius = size.minDimension * 0.5f
    val center = Offset(radius, radius)

    // Glossy obsidian vinyl base
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF14141A),
                VinylBlack,
                Color(0xFF07070A),
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )

    // Outer bevel edge highlight
    drawCircle(
        color = VinylEdgeHighlight,
        radius = radius - 1.dp.toPx(),
        center = center,
        style = Stroke(width = 1.4.dp.toPx()),
    )

    // Concentric micro-grooves across the playing band (49% .. 95% of disc radius)
    val grooveCount = 28
    val innerR = radius * 0.49f
    val outerR = radius * 0.955f
    val step = (outerR - innerR) / grooveCount
    val strokePx = 0.65.dp.toPx()

    for (i in 0..grooveCount) {
        val r = innerR + step * i
        val isTrackDivider = i == 0 || i == 9 || i == 19 || i == grooveCount
        val grooveAlpha = if (isTrackDivider) 0.12f else if (i % 2 == 0) 0.055f else 0.028f
        drawCircle(
            color = Color.White.copy(alpha = grooveAlpha),
            radius = r,
            center = center,
            style = Stroke(width = if (isTrackDivider) strokePx * 1.35f else strokePx),
        )
    }

    // Subtle accent micro-glint along the lead-out groove around the label
    drawCircle(
        color = accentColor.copy(alpha = 0.22f),
        radius = radius * 0.462f,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
    )
}

private fun DrawScope.drawTonearm(
    isPlaying: Boolean,
    accentColor: Color,
) {
    val w = size.width
    val h = size.height
    val pivot = Offset(w * 0.85f, h * 0.12f)
    val elbow = Offset(w * 0.80f, h * 0.45f)
    val headshellStart = Offset(w * 0.72f, h * 0.62f)
    val headshellEnd = Offset(w * 0.685f, h * 0.685f)
    val counterweight = Offset(w * 0.865f, h * 0.055f)

    val armStroke = (w * 0.018f).coerceAtLeast(3.dp.toPx())
    val shadowOffset = Offset(2.dp.toPx(), 4.dp.toPx())

    // Soft cast shadow under tonearm
    drawLine(
        color = Color.Black.copy(alpha = 0.42f),
        start = pivot + shadowOffset,
        end = elbow + shadowOffset,
        strokeWidth = armStroke * 1.15f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.Black.copy(alpha = 0.42f),
        start = elbow + shadowOffset,
        end = headshellEnd + shadowOffset,
        strokeWidth = armStroke * 1.15f,
        cap = StrokeCap.Round,
    )

    // Counterweight stem + cylinder
    drawLine(
        color = Color(0xFF9EA2AE),
        start = counterweight,
        end = pivot,
        strokeWidth = armStroke * 0.9f,
        cap = StrokeCap.Round,
    )
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF494C56), Color(0xFF1F2128)),
        ),
        radius = w * 0.032f,
        center = counterweight,
    )

    // Metallic tonearm shaft (pivot -> elbow -> headshell)
    val shaftBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFE6E8EF),
            Color(0xFF8F94A3),
            Color(0xFFD2D5DF),
        ),
        start = pivot,
        end = headshellStart,
    )
    drawLine(
        brush = shaftBrush,
        start = pivot,
        end = elbow,
        strokeWidth = armStroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        brush = shaftBrush,
        start = elbow,
        end = headshellStart,
        strokeWidth = armStroke * 0.92f,
        cap = StrokeCap.Round,
    )

    // Headshell & cartridge
    drawLine(
        color = Color(0xFF20222A),
        start = headshellStart,
        end = headshellEnd,
        strokeWidth = armStroke * 2.15f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.White.copy(alpha = 0.35f),
        start = headshellStart,
        end = headshellEnd,
        strokeWidth = armStroke * 0.55f,
        cap = StrokeCap.Round,
    )

    // Pivot gimbal base housing
    val baseRadius = w * 0.068f
    drawCircle(
        color = Color.Black.copy(alpha = 0.45f),
        radius = baseRadius * 1.08f,
        center = Offset(pivot.x, pivot.y + 2.dp.toPx()),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF3A3D48),
                Color(0xFF1E2027),
                Color(0xFF131419),
            ),
            center = pivot,
            radius = baseRadius,
        ),
        radius = baseRadius,
        center = pivot,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.22f),
        radius = baseRadius,
        center = pivot,
        style = Stroke(width = 1.dp.toPx()),
    )
    drawCircle(
        color = Color(0xFFC8CCD6),
        radius = baseRadius * 0.42f,
        center = pivot,
    )
    drawCircle(
        color = if (isPlaying) accentColor else Color(0xFF4B4E59),
        radius = baseRadius * 0.16f,
        center = pivot,
    )
}

/**
 * Retro-modern Hi-Fi Cassette Deck artwork display.
 *
 * Features a brushed obsidian/titanium shell, top label band with album thumbnail,
 * dual spinning reels driven by `withFrameNanos` inside `graphicsLayer`, tape packs
 * dynamically scaled by `progressFraction`, and a bottom trapezoid deck bridge with
 * a live 12-segment Amber/Accent VU-Meter drawn in `drawBehind`.
 */
@Composable
fun MupaCassetteDeckArtwork(
    artworkUrl: String?,
    title: String,
    artistName: String,
    isPlaying: Boolean,
    progressFraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val allowMotion = !appearance.isPerformanceMode && !isThermalSaver
    val clampedProgress = progressFraction.coerceIn(0f, 1f)

    val reelAngle = remember { mutableFloatStateOf(0f) }
    val vuPhase = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, allowMotion) {
        if (!isPlaying || !allowMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    reelAngle.floatValue = (reelAngle.floatValue - dtSec * 84f) % 360f
                    vuPhase.floatValue = (vuPhase.floatValue + dtSec * 8.2f) % 628.3185f
                }
                lastNanos = frameNanos
            }
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val shellShape = RoundedCornerShape(16.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.48f)
                .drawBehind {
                    drawCassetteShell(accentColor = accentColor)
                }
                .clip(shellShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // 1. Top Label Band
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF25252E),
                                    Color(0xFF1D1D24),
                                ),
                            ),
                        )
                        .border(
                            width = 0.75.dp,
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(9.dp),
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MupaArtworkBox(
                        artworkUrl = artworkUrl,
                        contentDescription = title,
                        size = 38.dp,
                        shape = RoundedCornerShape(6.dp),
                    )
                    Spacer(modifier = Modifier.width(9.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (isPlaying) accentColor else Color(0xFF6A6D78)),
                            )
                            Text(
                                text = "SIDE A · HI-FI",
                                color = accentColor.copy(alpha = 0.92f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.9.sp,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = title.ifBlank { "Untitled Track" },
                            color = Color(0xFFF3F4F8),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = artistName.ifBlank { "Unknown Artist" },
                            color = Color(0xFFA7ABB8),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 2. Center Translucent Tape Window with 2 Spinning Reels
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CassetteWindowBg)
                        .border(
                            width = 0.85.dp,
                            color = Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(10.dp),
                        )
                        .drawBehind {
                            drawTapeWindowBackdrop(progressFraction = clampedProgress)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Left supply reel (tape shrinks as progress increases)
                        CassetteReelHub(
                            tapePackFill = 1f - clampedProgress * 0.46f,
                            angleProvider = { reelAngle.floatValue },
                            modifier = Modifier.size(48.dp),
                        )

                        // Center translucent tape gauge window
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp)
                                .padding(horizontal = 10.dp)
                                .drawBehind {
                                    // Subtle center tape measurement ticks
                                    val ticks = 9
                                    val yBottom = size.height * 0.88f
                                    for (i in 0 until ticks) {
                                        val x = size.width * (i.toFloat() / (ticks - 1))
                                        val isCenter = i == ticks / 2
                                        val tickH = if (isCenter) size.height * 0.42f else size.height * 0.24f
                                        drawLine(
                                            color = Color.White.copy(alpha = if (isCenter) 0.36f else 0.16f),
                                            start = Offset(x, yBottom - tickH),
                                            end = Offset(x, yBottom),
                                            strokeWidth = if (isCenter) 1.4.dp.toPx() else 0.9.dp.toPx(),
                                        )
                                    }
                                    // Progress hairline indicator
                                    val indicatorX = size.width * clampedProgress
                                    drawLine(
                                        color = accentColor.copy(alpha = 0.85f),
                                        start = Offset(indicatorX, size.height * 0.16f),
                                        end = Offset(indicatorX, yBottom),
                                        strokeWidth = 1.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                },
                        )

                        // Right take-up reel (tape grows as progress increases)
                        CassetteReelHub(
                            tapePackFill = 0.54f + clampedProgress * 0.46f,
                            angleProvider = { reelAngle.floatValue * 1.06f },
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }

                // 3. Bottom Trapezoid Deck Bridge + 12-Segment Amber/Accent VU-Meter
                val bridgePath = remember { Path() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .drawBehind {
                            drawTrapezoidDeckBridge(
                                bridgePath = bridgePath,
                                isPlaying = isPlaying && allowMotion,
                                vuPhase = vuPhase.floatValue,
                                accentColor = accentColor,
                            )
                        },
                )
            }
        }
    }
}

@Composable
private fun CassetteReelHub(
    tapePackFill: Float,
    angleProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.drawBehind {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val maxPackRadius = size.minDimension * 0.66f
            val hubRadius = size.minDimension * 0.34f
            val packRadius = hubRadius + (maxPackRadius - hubRadius) * tapePackFill.coerceIn(0.15f, 1f)

            // Dark magnetic tape pack wound around reel
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2B211C),
                        MagneticTapeColor,
                        Color(0xFF140F0D),
                    ),
                    center = center,
                    radius = packRadius,
                ),
                radius = packRadius,
                center = center,
            )

            // Subtle concentric tape winding grooves
            val rings = 4
            for (i in 1..rings) {
                val r = hubRadius + (packRadius - hubRadius) * (i.toFloat() / (rings + 1))
                drawCircle(
                    color = Color.White.copy(alpha = 0.045f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 0.75.dp.toPx()),
                )
            }

            // Outer tape rim highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.09f),
                radius = packRadius,
                center = center,
                style = Stroke(width = 0.8.dp.toPx()),
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        // Spinning 6-tooth cassette sprocket hub (0 recompositions per frame)
        Spacer(
            modifier = Modifier
                .fillMaxSize(0.68f)
                .graphicsLayer {
                    rotationZ = angleProvider()
                }
                .drawBehind {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val outerR = size.minDimension * 0.48f
                    val innerR = outerR * 0.58f

                    // White/titanium sprocket flange
                    drawCircle(
                        color = Color(0xFFD9DCE4),
                        radius = outerR,
                        center = center,
                    )
                    drawCircle(
                        color = Color(0xFF131318),
                        radius = innerR,
                        center = center,
                    )

                    // 6 inward drive teeth
                    val toothCount = 6
                    for (i in 0 until toothCount) {
                        val rad = (i * (360.0 / toothCount)) * (PI / 180.0)
                        val start = Offset(
                            x = center.x + (innerR * 0.64f * cos(rad)).toFloat(),
                            y = center.y + (innerR * 0.64f * sin(rad)).toFloat(),
                        )
                        val end = Offset(
                            x = center.x + (outerR * 0.92f * cos(rad)).toFloat(),
                            y = center.y + (outerR * 0.92f * sin(rad)).toFloat(),
                        )
                        drawLine(
                            color = Color(0xFFD9DCE4),
                            start = start,
                            end = end,
                            strokeWidth = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Center spindle dark hole
                    drawCircle(
                        color = Color(0xFF0A0A0E),
                        radius = innerR * 0.46f,
                        center = center,
                    )
                },
        )
    }
}

private fun DrawScope.drawCassetteShell(accentColor: Color) {
    val corner = CornerRadius(16.dp.toPx(), 16.dp.toPx())

    // Soft ambient shadow behind shell
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.50f),
        topLeft = Offset(0f, 5.dp.toPx()),
        size = size,
        cornerRadius = corner,
    )

    // Brushed obsidian/titanium shell body
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                CassetteShellTop,
                CassetteShellDark,
                CassetteShellBottom,
            ),
        ),
        cornerRadius = corner,
    )

    // Subtle diagonal metallic sheen
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.06f),
                Color.Transparent,
                accentColor.copy(alpha = 0.05f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        cornerRadius = corner,
    )

    // Metallic outer chamfer border
    drawRoundRect(
        color = Color.White.copy(alpha = 0.16f),
        cornerRadius = corner,
        style = Stroke(width = 1.dp.toPx()),
    )

    // Inner recessed bevel outline
    val inset = 4.dp.toPx()
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2f, size.height - inset * 2f),
        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
        style = Stroke(width = 0.9.dp.toPx()),
    )

    // 4 tiny corner screw dots
    val screwOffset = 9.dp.toPx()
    val screwRadius = 2.6.dp.toPx()
    val screws = listOf(
        Offset(screwOffset, screwOffset),
        Offset(size.width - screwOffset, screwOffset),
        Offset(screwOffset, size.height - screwOffset),
        Offset(size.width - screwOffset, size.height - screwOffset),
    )
    for (pt in screws) {
        drawCircle(
            color = Color(0xFF0B0B0E),
            radius = screwRadius * 1.25f,
            center = pt,
        )
        drawCircle(
            color = Color(0xFF6B6F7C),
            radius = screwRadius,
            center = pt,
        )
        // Micro screw slot
        drawLine(
            color = Color(0xFF18181D),
            start = Offset(pt.x - screwRadius * 0.65f, pt.y - screwRadius * 0.65f),
            end = Offset(pt.x + screwRadius * 0.65f, pt.y + screwRadius * 0.65f),
            strokeWidth = 0.85.dp.toPx(),
        )
    }
}

private fun DrawScope.drawTapeWindowBackdrop(progressFraction: Float) {
    // Horizontal magnetic tape ribbon spanning across the bottom of the window
    val ribbonY = size.height * 0.78f
    drawLine(
        color = Color(0xFF2D231E),
        start = Offset(size.width * 0.12f, ribbonY),
        end = Offset(size.width * 0.88f, ribbonY),
        strokeWidth = 2.5.dp.toPx(),
    )

    // Subtle glass reflection across translucent tape window
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.08f),
                Color.Transparent,
                Color.White.copy(alpha = 0.03f),
            ),
            start = Offset(0f, 0f),
            end = Offset(size.width * 0.75f, size.height),
        ),
    )

    // Subtle progress glow along bottom glass edge
    if (progressFraction > 0.001f) {
        drawLine(
            color = Color.White.copy(alpha = 0.12f),
            start = Offset(0f, size.height - 0.75.dp.toPx()),
            end = Offset(size.width * progressFraction, size.height - 0.75.dp.toPx()),
            strokeWidth = 1.2.dp.toPx(),
        )
    }
}

private fun DrawScope.drawTrapezoidDeckBridge(
    bridgePath: Path,
    isPlaying: Boolean,
    vuPhase: Float,
    accentColor: Color,
) {
    val w = size.width
    val h = size.height
    val topInset = w * 0.14f
    val bottomInset = w * 0.08f

    bridgePath.reset()
    bridgePath.moveTo(topInset, 0f)
    bridgePath.lineTo(w - topInset, 0f)
    bridgePath.lineTo(w - bottomInset, h)
    bridgePath.lineTo(bottomInset, h)
    bridgePath.close()

    drawPath(
        path = bridgePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF24242D),
                Color(0xFF15151B),
            ),
        ),
    )
    drawPath(
        path = bridgePath,
        color = Color.White.copy(alpha = 0.13f),
        style = Stroke(width = 0.9.dp.toPx()),
    )

    // Two classic capstan alignment holes inside the trapezoid flanks
    val holeY = h * 0.68f
    val holeRadius = 2.6.dp.toPx()
    drawCircle(
        color = Color(0xFF0A0A0D),
        radius = holeRadius,
        center = Offset(w * 0.21f, holeY),
    )
    drawCircle(
        color = Color(0xFF0A0A0D),
        radius = holeRadius,
        center = Offset(w * 0.79f, holeY),
    )

    // 12-segment Amber/Accent VU-Meter centered inside the trapezoid bridge
    val segmentCount = 12
    val meterWidth = w * 0.48f
    val meterLeft = (w - meterWidth) * 0.5f
    val meterTop = h * 0.24f
    val meterHeight = h * 0.42f
    val gap = 2.5.dp.toPx()
    val segWidth = (meterWidth - gap * (segmentCount - 1)) / segmentCount

    // Smooth deterministic analog-style VU level (0..12) when playing, low standby when paused
    val activeLevel = if (isPlaying) {
        val wave = 0.58f +
            0.22f * sin(vuPhase.toDouble()).toFloat() +
            0.14f * sin((vuPhase * 2.35f + 1.1f).toDouble()).toFloat() +
            0.09f * cos((vuPhase * 3.7f).toDouble()).toFloat()
        (wave.coerceIn(0.18f, 1.0f) * segmentCount)
    } else {
        1.2f
    }

    val segCorner = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
    val blendedBase = lerp(VuAmber, accentColor, 0.35f)

    for (i in 0 until segmentCount) {
        val x = meterLeft + i * (segWidth + gap)
        val segColor = when {
            i >= 10 -> VuPeakRed
            i >= 8 -> VuOrange
            else -> blendedBase
        }
        val litFraction = (activeLevel - i).coerceIn(0f, 1f)
        val drawColor = if (litFraction > 0.05f) {
            segColor.copy(alpha = 0.28f + 0.72f * litFraction)
        } else {
            segColor.copy(alpha = 0.14f)
        }

        drawRoundRect(
            color = drawColor,
            topLeft = Offset(x, meterTop),
            size = Size(segWidth, meterHeight),
            cornerRadius = segCorner,
        )
    }
}
