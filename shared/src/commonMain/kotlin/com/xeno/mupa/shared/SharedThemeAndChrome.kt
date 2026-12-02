package com.xeno.mupa.shared

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

object SharedMupaColors {
    val LogoCream = Color(0xFFF6F6F8)
    val LogoCharcoal = Color(0xFF121318)
    val LogoCoral = Color(0xFFFF5A3C)
    val TextSecondary = Color(0x9EF4F4F7)
    val TextTertiary = Color(0x66F4F4F7)
    val Hairline = Color(0x1CFFFFFF)
    val CardDark = Color(0xFF10131A)
    val CardElevated = Color(0xFF161A23)
}

@Composable
fun SharedMupaTheme(
    preset: SharedThemePreset,
    content: @Composable () -> Unit,
) {
    val scheme = darkColorScheme(
        primary = preset.primary,
        onPrimary = SharedMupaColors.LogoCharcoal,
        secondary = preset.surface2,
        onSecondary = SharedMupaColors.LogoCream,
        tertiary = preset.secondary,
        background = preset.background,
        onBackground = SharedMupaColors.LogoCream,
        surface = preset.background,
        onSurface = SharedMupaColors.LogoCream,
        surfaceVariant = preset.surface2,
        onSurfaceVariant = SharedMupaColors.TextSecondary,
        surfaceContainer = preset.surface1,
        surfaceContainerHigh = preset.surface2,
        surfaceContainerHighest = preset.surface3,
        outline = Color(0x28FFFFFF),
        outlineVariant = SharedMupaColors.Hairline,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

/**
 * Glyph "m" Mupa identik dengan Android (putih bersih + kaki kanan aksen halus).
 */
@Composable
fun SharedMupaBrandMark(
    accentColor: Color = SharedMupaColors.LogoCream,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = w * 0.145f
        val bodyPath = Path().apply {
            moveTo(w * 0.18f, h * 0.78f)
            lineTo(w * 0.18f, h * 0.36f)
            cubicTo(w * 0.18f, h * 0.18f, w * 0.50f, h * 0.18f, w * 0.50f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.76f)
            moveTo(w * 0.50f, h * 0.38f)
            cubicTo(w * 0.50f, h * 0.18f, w * 0.82f, h * 0.18f, w * 0.82f, h * 0.36f)
        }
        drawPath(
            path = bodyPath,
            color = Color.White,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawLine(
            color = accentColor,
            start = Offset(w * 0.82f, h * 0.38f),
            end = Offset(w * 0.82f, h * 0.78f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Latar Ultra Dynamic khas Mupa Android: kanvas hitam pekat OLED dengan pendar ambient halus
 * di bagian atas layar sesuai warna sampul lagu aktif (tidak mencolok / tidak keruh).
 */
@Composable
fun SharedUltraDynamicBackdrop(
    preset: SharedThemePreset,
    seedKey: String?,
    modifier: Modifier = Modifier,
) {
    val dynamicOrb = deriveAmbientTint(seedKey, preset)
    val animatedOrb by animateColorAsState(
        targetValue = dynamicOrb,
        animationSpec = tween(durationMillis = 560, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
        label = "udOrb",
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = preset.background)
        val w = size.width
        val h = size.height
        // Pendar ambient lembut di bagian atas (identik Android Liquid Glass!)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(animatedOrb.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(w * 0.32f, h * 0.06f),
                radius = w * 1.15f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(animatedOrb.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(w * 0.82f, h * 0.16f),
                radius = w * 0.82f,
            ),
        )
    }
}

fun deriveAmbientTint(seedKey: String?, preset: SharedThemePreset): Color {
    if (preset == SharedThemePreset.AMBER) return Color(0xFF7B3E2B)
    if (preset == SharedThemePreset.FROSTED) return Color(0xFF3E6385)
    if (seedKey.isNullOrBlank()) return Color(0xFF56583A)
    val palette = listOf(
        Color(0xFF5E5A3B), // Warm olive charcoal (seperti screenshot Android)
        Color(0xFF425468), // Deep slate blue
        Color(0xFF5B434E), // Muted plum
        Color(0xFF3B574C), // Deep forest sage
        Color(0xFF5D4C38), // Warm bronze
    )
    return palette[abs(seedKey.hashCode()) % palette.size]
}

fun deriveOrbAccent(seedKey: String?, fallback: Color): Color {
    if (seedKey.isNullOrBlank()) return fallback
    val palette = listOf(
        Color(0xFF6B6548),
        Color(0xFF4D6278),
        Color(0xFF466B5D),
        Color(0xFF6A5068),
        Color(0xFF705842),
    )
    return palette[abs(seedKey.hashCode()) % palette.size]
}

/**
 * Tombol switch sumber [ (☁️) | 📱 ] identik 1:1 dengan Mupa Android!
 */
@Composable
fun SharedSourceSwitch(
    isStreaming: Boolean = true,
    onToggle: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(Color(0xB8161922))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(if (isStreaming) Color.White else Color.Transparent)
                .clickable { onToggle(true) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Cloud,
                contentDescription = "Mode Streaming (Awan)",
                tint = if (isStreaming) Color(0xFF111318) else Color.White.copy(alpha = 0.66f),
                modifier = Modifier.size(18.dp),
            )
        }
        Box(
            modifier = Modifier
                .width(40.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(if (!isStreaming) Color.White else Color.Transparent)
                .clickable { onToggle(false) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Smartphone,
                contentDescription = "Mode Lokal (Ponsel)",
                tint = if (!isStreaming) Color(0xFF111318) else Color.White.copy(alpha = 0.66f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
fun SharedArtworkBox(
    artworkUrl: String?,
    title: String,
    size: Dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val seedColor = deriveOrbAccent(title, Color(0xFF3E4452))
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(seedColor.copy(alpha = 0.72f), Color(0xFF181B22)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = SharedMupaColors.LogoCream.copy(alpha = 0.45f),
            modifier = Modifier.size(size * 0.36f),
        )
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Kolase sampul 2×2 identik dengan kartu Pustaka & Playlist Mupa Android!
 */
@Composable
fun SharedCollageCover(
    artworkUrls: List<String?>,
    size: Dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier,
) {
    val urls = artworkUrls.filterNotNull().take(4)
    val shape = RoundedCornerShape(cornerRadius)
    if (urls.size < 4) {
        SharedArtworkBox(
            artworkUrl = urls.firstOrNull(),
            title = "Kolase",
            size = size,
            cornerRadius = cornerRadius,
            modifier = modifier,
        )
        return
    }
    Column(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color(0xFF161922)),
    ) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AsyncImage(model = urls[0], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
            AsyncImage(model = urls[1], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AsyncImage(model = urls[2], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
            AsyncImage(model = urls[3], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/**
 * v2.6 Silky Slow Scroll-to-Top lintas platform (Android & iOS) saat mengetuk ulang tab bottom bar aktif.
 */
suspend fun LazyListState.sharedSmoothScrollToTop() {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0) return
    val visible = layoutInfo.visibleItemsInfo
    val avgItemPx = if (visible.isNotEmpty()) {
        (visible.sumOf { it.size }.toFloat() / visible.size.toFloat()).coerceAtLeast(96f)
    } else {
        180f
    }
    if (firstVisibleItemIndex > 14) {
        scrollToItem(index = 10, scrollOffset = 0)
    }
    val distancePx = (firstVisibleItemIndex * avgItemPx + firstVisibleItemScrollOffset).coerceAtLeast(1f)
    val durationMs = (460 + (distancePx / 16f).toInt()).coerceIn(520, 760)
    animateScrollBy(
        value = -(distancePx * 1.12f),
        animationSpec = tween(
            durationMillis = durationMs,
            easing = CubicBezierEasing(0.18f, 0.90f, 0.26f, 1f),
        ),
    )
    if (firstVisibleItemIndex != 0 || firstVisibleItemScrollOffset != 0) {
        val remPx = (firstVisibleItemIndex * avgItemPx + firstVisibleItemScrollOffset).coerceAtLeast(1f)
        animateScrollBy(
            value = -remPx * 1.05f,
            animationSpec = tween(
                durationMillis = 220,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            ),
        )
    }
}

/**
 * Floating Liquid-Glass Bottom Navigation 4 Tab — IDENTIK 1:1 dengan Mupa Android!
 * Kapsul penuh CircleShape dengan rim kaca putih tipis + cincin pill kaca aktif melingkari tab terpilih.
 */
@Composable
fun SharedFloatingBottomBar(
    currentTab: SharedTab,
    preset: SharedThemePreset,
    hazeState: HazeState,
    onSelectTab: (SharedTab) -> Unit,
    onReselectTab: (SharedTab) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val activeAccent = if (preset == SharedThemePreset.LIQUID) Color.White else preset.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(CircleShape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = Color(0xFF14161D),
                    tints = listOf(
                        HazeTint(Color(0x9912151C)),
                        HazeTint(Color.White.copy(alpha = 0.04f)),
                    ),
                    blurRadius = 26.dp,
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.12f)),
                ),
                shape = CircleShape,
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SharedTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val icon = when (tab) {
                SharedTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                SharedTab.SEARCH -> Icons.Rounded.Search
                SharedTab.LIBRARY -> if (selected) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic
                SharedTab.ACCOUNT -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
            }
            val contentColor = if (selected) activeAccent else Color.White.copy(alpha = 0.62f)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .then(
                        if (selected) {
                            Modifier
                                .background(Color.White.copy(alpha = 0.11f))
                                .border(
                                    width = 0.9.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            activeAccent.copy(alpha = 0.42f),
                                            activeAccent.copy(alpha = 0.16f),
                                        ),
                                    ),
                                    shape = CircleShape,
                                )
                        } else {
                            Modifier
                        },
                    )
                    .clickable {
                        if (selected) onReselectTab(tab) else onSelectTab(tab)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = tab.label,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Floating Liquid-Glass Mini Player Pill — IDENTIK 1:1 dengan Mupa Android!
 * Kaca buram Haze + rim kaca putih tipis + tombol Play/Pause bulat putih bersih + garis progres bawah.
 */
@Composable
fun SharedMiniPlayerPill(
    track: SharedTrack,
    isPlaying: Boolean,
    progressFraction: Float,
    preset: SharedThemePreset,
    hazeState: HazeState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    val trackTint = deriveAmbientTint(track.id, preset)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(shape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = Color(0xFF15171F),
                    tints = listOf(
                        HazeTint(Color(0x9E14161D)),
                        HazeTint(trackTint.copy(alpha = 0.34f)),
                    ),
                    blurRadius = 26.dp,
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.12f)),
                ),
                shape = shape,
            )
            .clickable(onClick = onExpand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            SharedArtworkBox(
                artworkUrl = track.artworkUrl,
                title = track.title,
                size = 46.dp,
                cornerRadius = 12.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = track.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artistName,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Tombol Play/Pause bulat putih bersih khas Mupa Android!
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF3F3F5))
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                    tint = Color(0xFF111318),
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = onSkipNext, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Berikutnya",
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        // Garis progres putih bersih tepat di tepi bawah pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .height(2.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(Color.White),
            )
        }
    }
}

/**
 * LARP Mode Reactive Wave Overlay (Snowman Wave hijau emerald + 3 preset lainnya) — 1:1 Android!
 */
@Composable
fun SharedLarpWaveOverlay(
    preset: SharedLarpPreset,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "sharedLarpWave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 3200 else 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "larpPhase",
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val baseY = h * 0.72f
        val waveColor = preset.waveColor
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.55f to waveColor.copy(alpha = 0.08f),
                1f to waveColor.copy(alpha = 0.22f),
            ),
        )
        listOf(
            Triple(0.32f, 16f, 1.0f),
            Triple(0.20f, 24f, 1.45f),
            Triple(0.14f, 11f, 0.72f),
        ).forEachIndexed { idx, (alpha, amp, freq) ->
            val path = Path()
            val yCenter = baseY + idx * 24f
            val steps = 48
            for (s in 0..steps) {
                val x = (s.toFloat() / steps) * w
                val rad = (s.toFloat() / steps) * (2f * PI.toFloat() * freq) + phase * (if (idx % 2 == 0) 1f else -1.15f)
                val y = yCenter + sin(rad.toDouble()).toFloat() * amp
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = waveColor.copy(alpha = alpha),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round),
            )
        }
    }
}
