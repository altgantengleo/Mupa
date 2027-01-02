package com.xeno.mupa.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPaletteCache
import java.io.File

/** Gambar yang dipakai sebagai sampul: satu gambar penuh, atau kolase dua kali dua dari lagu-lagunya. */
internal fun coverPictures(own: String?, songs: List<String?>): List<String> {
    own?.takeIf { it.isNotBlank() }?.let { return listOf(it) }
    val different = songs.asSequence().filterNotNull().filter { it.isNotBlank() }.distinct().take(4).toList()
    return if (different.size < 2) different else List(4) { different[it % different.size] }
}

/**
 * Sampul halaman. Ia juga yang terbang dari daftar, jadi gambar pertamanya sama persis dengan yang disentuh, lalu
 * bagian bawahnya melebur ke warna halaman. Posisinya hanya berubah di tahap gambar, tanpa menyusun ulang apa pun.
 */
@Composable
internal fun CollectionCover(
    page: CollectionPageState,
    pictures: List<String>,
    hero: Size,
    tint: () -> Color,
    scrollPx: () -> Float,
) {
    val side = maxOf(hero.width, hero.height)
    val density = LocalDensity.current
    val sideDp = with(density) { side.toDp() }
    Box(
        Modifier
            .requiredSize(sideDp)
            .graphicsLayer {
                val scroll = scrollPx()
                // Gambar naik lebih pelan daripada isinya, tetapi tidak pernah lewat di belakang baris lagu.
                val place = page.coverRect(Rect(Offset(0f, -scroll * (1f - DRIFT)), hero))
                val visible = Rect(place.left, place.top, place.right, minOf(place.bottom, (place.top + place.height) - scroll * DRIFT))
                val zoom = maxOf(place.width, place.height) / side
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = zoom
                scaleY = zoom
                translationX = place.center.x - side * zoom / 2f
                translationY = place.center.y - side * zoom / 2f
                alpha = page.coverAlpha * (1f - (scroll / (hero.height * 0.8f)).coerceIn(0f, 1f) * 0.75f)
                shape = Window(
                    Rect((visible.topLeft - Offset(translationX, translationY)) / zoom, Size(visible.width, visible.height.coerceAtLeast(0f)) / zoom),
                    page.coverRadius / zoom,
                )
                clip = true
            }
            .drawWithContent {
                drawContent()
                val scroll = scrollPx()
                val melt = page.melt
                val top = (side - hero.height) / 2f
                val bottom = top + hero.height - scroll * DRIFT
                val color = tint()
                // Jam dan tombol di atas tetap terbaca di sampul yang terang.
                drawRect(
                    Brush.verticalGradient(listOf(Shade, Color.Transparent), startY = top, endY = top + 110.dp.toPx()),
                    alpha = melt,
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to color.copy(alpha = 0f),
                        0.5f to color.copy(alpha = 0.42f),
                        1f to color,
                        startY = bottom - hero.height * 0.62f,
                        endY = bottom,
                    ),
                    topLeft = Offset(0f, bottom - hero.height * 0.62f),
                    size = Size(side, hero.height * 0.62f + 1f),
                    alpha = melt,
                )
            },
    ) {
        Pictures(pictures, sideDp)
    }
}

/** Bagian gambar yang terlihat. */
private data class Window(val rect: Rect, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        if (radius < 0.5f) Outline.Rectangle(rect) else Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
}

@Composable
private fun Pictures(pictures: List<String>, side: Dp) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        when (pictures.size) {
            0 -> Icon(
                Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(side * 0.3f),
            )
            1 -> Picture(pictures[0], Modifier.fillMaxSize(), side)
            else -> Box(Modifier.fillMaxSize()) {
                pictures.forEachIndexed { i, url ->
                    Picture(url, Modifier.offset(side / 2 * (i % 2), side / 2 * (i / 2)).size(side / 2), side / 2)
                }
            }
        }
    }
}

/** Gambar kecil dari daftar (sudah di memori) tampil di frame pertama, yang tajam menyusul di atasnya. */
@Composable
private fun Picture(url: String, modifier: Modifier, side: Dp) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { side.roundToPx() }.coerceIn(256, SHARP_PX)
    val data: Any = remember(url) { if (url.startsWith("/")) File(url) else url }
    Box(modifier) {
        for (size in intArrayOf(THUMB_PX, px)) {
            AsyncImage(
                model = remember(url, size) { ImageRequest.Builder(context).data(data).size(size).crossfade(if (size == px) 180 else 0).build() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Warna halaman diambil dari sampulnya; tema OLED tetap hitam. */
@Composable
internal fun rememberCoverTint(picture: String?): Color {
    val base = MaterialTheme.colorScheme.background
    val context = LocalContext.current
    val isOled = LocalMupaAppearance.current.isOledMode
    val key = "page_$picture"
    var tint by remember(key, base) { mutableStateOf(UltraDynamicPaletteCache.get(key)?.bgDeep) }
    LaunchedEffect(key) {
        if (tint != null || picture == null || isOled) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(if (picture.startsWith("/")) File(picture) else picture)
            .size(128)
            .allowHardware(false)
            .build()
        val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap() ?: return@LaunchedEffect
        tint = UltraDynamicPaletteCache.extractOrGet(key, bitmap).bgDeep
    }
    return if (isOled) base else tint ?: base
}

private const val DRIFT = 0.42f
private const val THUMB_PX = 182
private const val SHARP_PX = 1080
private val Shade = Color(0x8008080C)
