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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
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
    val LogoCream = Color(0xFFF6F4EF)
    val LogoCharcoal = Color(0xFF16161A)
    val LogoCoral = Color(0xFFFF5A3C)
    val TextSecondary = Color(0x9EF6F4EF)
    val Hairline = Color(0x17FFFFFF)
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
        outline = Color(0x26FFFFFF),
        outlineVariant = SharedMupaColors.Hairline,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

/**
 * Glyph "m" Mupa identik dengan Android (badan krem #F6F4EF + kaki koral aksen #FF5A3C).
 */
@Composable
fun SharedMupaBrandMark(
    accentColor: Color = SharedMupaColors.LogoCoral,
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
            color = SharedMupaColors.LogoCream,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Kaki kanan koral khas Mupa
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
 * Latar Ultra Dynamic 3-orb khas Mupa yang berubah harmonis sesuai tema & lagu aktif.
 */
@Composable
fun SharedUltraDynamicBackdrop(
    preset: SharedThemePreset,
    seedKey: String?,
    modifier: Modifier = Modifier,
) {
    val dynamicOrb = deriveOrbAccent(seedKey, preset.primary)
    val animatedOrb by animateColorAsState(
        targetValue = dynamicOrb,
        animationSpec = tween(durationMillis = 520, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
        label = "udOrb",
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = preset.background)
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(animatedOrb.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(w * 0.18f, h * 0.12f),
                radius = w * 0.88f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(preset.secondary.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(w * 0.86f, h * 0.34f),
                radius = w * 0.74f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(preset.previewMid.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(w * 0.48f, h * 0.88f),
                radius = w * 0.92f,
            ),
        )
    }
}

fun deriveOrbAccent(seedKey: String?, fallback: Color): Color {
    if (seedKey.isNullOrBlank()) return fallback
    val palette = listOf(
        Color(0xFFFF5A3C),
        Color(0xFF56B4FF),
        Color(0xFF34D399),
        Color(0xFFA78BFA),
        Color(0xFFF472B6),
        Color(0xFFF59E0B),
    )
    return palette[abs(seedKey.hashCode()) % palette.size]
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
    val seedColor = deriveOrbAccent(title, SharedMupaColors.LogoCoral)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(seedColor.copy(alpha = 0.42f), Color(0xFF1F2028)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = SharedMupaColors.LogoCream.copy(alpha = 0.55f),
            modifier = Modifier.size(size * 0.38f),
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
 * Floating Liquid-Glass Bottom Navigation 4 Tab (proporsi tipis & halus 1:1 Mupa Android v2.6!).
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
    val pillShape = RoundedCornerShape(30.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(pillShape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = preset.surface1,
                    tints = listOf(HazeTint(preset.surface1.copy(alpha = 0.76f))),
                    blurRadius = 26.dp,
                ),
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.03f)),
                ),
                shape = pillShape,
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SharedTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val icon = when (tab) {
                SharedTab.HOME -> Icons.Rounded.Home
                SharedTab.SEARCH -> Icons.Rounded.Search
                SharedTab.LIBRARY -> Icons.Rounded.LibraryMusic
                SharedTab.ACCOUNT -> Icons.Rounded.Person
            }
            val contentColor = if (selected) preset.primary else SharedMupaColors.TextSecondary
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (selected) preset.primary.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable {
                        if (selected) onReselectTab(tab) else onSelectTab(tab)
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp),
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
 * Floating Mini Player Glass Pill 60dp mengambang tepat di atas Floating Bottom Bar (1:1 Mupa Android!).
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
    val shape = RoundedCornerShape(20.dp)
    val trackTint = deriveOrbAccent(track.id, preset.primary)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(shape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = preset.surface1,
                    tints = listOf(
                        HazeTint(preset.surface1.copy(alpha = 0.80f)),
                        HazeTint(trackTint.copy(alpha = 0.16f)),
                    ),
                    blurRadius = 26.dp,
                ),
            )
            .border(
                width = 0.8.dp,
                brush = Brush.horizontalGradient(
                    listOf(trackTint.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f)),
                ),
                shape = shape,
            )
            .clickable(onClick = onExpand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SharedArtworkBox(
                artworkUrl = track.artworkUrl,
                title = track.title,
                size = 44.dp,
                cornerRadius = 12.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = SharedMupaColors.LogoCream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = SharedMupaColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                    tint = SharedMupaColors.LogoCream,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = onSkipNext, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Berikutnya",
                    tint = SharedMupaColors.LogoCream.copy(alpha = 0.86f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        // Garis progres tipis di tepi bawah pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(2.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(preset.primary),
            )
        }
    }
}

/**
 * Visual gelombang reaktif LARP Mode lintas platform (Snowman Wave emerald hijau di Full Player!).
 */
@Composable
fun SharedLarpWaveOverlay(
    preset: SharedLarpPreset,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val phase = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "sharedLarpWave")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(if (preset == SharedLarpPreset.NIGHTCORE) 2400 else 3800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sharedLarpPhase",
        )
        p
    } else {
        0.8f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color.Transparent,
                0.58f to Color.Transparent,
                0.85f to preset.waveColor.copy(alpha = 0.09f),
                1.0f to preset.waveColor.copy(alpha = 0.20f),
            ),
        )
        val layers = listOf(
            Triple(0.75f, 18f, 0.34f),
            Triple(0.80f, 24f, 0.22f),
            Triple(0.85f, 14f, 0.14f),
        )
        layers.forEachIndexed { idx, (yFrac, ampPx, layerAlpha) ->
            val path = Path()
            val baseY = h * yFrac
            val freq = 1.6f + idx * 0.45f
            val layerPhase = phase * (if (idx % 2 == 0) 1f else -0.85f) + idx * 1.4f
            val steps = 40
            for (s in 0..steps) {
                val t = s.toFloat() / steps.toFloat()
                val x = w * t
                val env = sin(t * PI).toFloat()
                val y = baseY + sin(t * freq * 2.0 * PI + layerPhase).toFloat() * ampPx * env
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = preset.waveColor.copy(alpha = layerAlpha),
                style = Stroke(width = 3.2f - idx * 0.7f, cap = StrokeCap.Round),
            )
        }
    }
}
