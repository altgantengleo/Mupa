package com.xeno.mupa.ui.mix

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.mix.DailyMix
import kotlinx.coroutines.launch
import java.io.File

private val MIX_COLORS = listOf(
    Color(0xFF1DB954) to Color(0xFF0A2E1A),
    Color(0xFF3B82F6) to Color(0xFF0D2042),
    Color(0xFFA855F7) to Color(0xFF281040),
    Color(0xFFF59E0B) to Color(0xFF3A2306),
)

/** Warna aksen dan warna gelap mix ke-[index]. */
internal fun mixColors(index: Int): Pair<Color, Color> = MIX_COLORS[index.coerceAtLeast(0) % MIX_COLORS.size]

/** Ketuk kartu untuk melihat isinya, ketuk tombol putar untuk langsung mendengarkan. */
@Composable
internal fun DailyMixCard(
    index: Int,
    mix: DailyMix,
    page: DailyMixPageState,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    // Dibaca saat menyusun, sama seperti sampul terbangnya, supaya keduanya bertukar di frame yang sama.
    val isEmpty = page.isCardEmpty(mix.id)
    PrepareExtraCovers(mix.tracks)
    Box(
        modifier = Modifier
            .width(168.dp)
            .height(206.dp)
            .onGloballyPositioned { page.placeCard(mix.id, it) }
            .graphicsLayer { alpha = if (isEmpty) 0f else 1f }
            .clip(MupaAppleCleanTokens.ShelfArtworkShape)
            .background(mixColors(index).second)
            .clickable(role = Role.Button, onClickLabel = mupaTr("Buka ${mix.title}", "Open ${mix.title}", "打开 ${mix.title}"), onClick = onOpen)
            .testTag("daily_mix_card_$index"),
    ) {
        Column(Modifier.fillMaxSize()) {
            for (line in 0..1) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (column in 0..1) MixArt(mix.tracks.getOrNull(line * 2 + column), Modifier.weight(1f).fillMaxSize())
                }
            }
        }
        DailyMixCardText(index, mix, onPlay)
    }
}

/** Lapisan tulisan di atas sampul; dipakai kartu dan awal animasi membuka. */
@Composable
internal fun DailyMixCardText(index: Int, mix: DailyMix, onPlay: () -> Unit) {
    val (accent, deepTint) = mixColors(index)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.28f),
                    0.42f to deepTint.copy(alpha = 0.25f),
                    0.74f to deepTint.copy(alpha = 0.84f),
                    1.0f to Color(0xFF0A0C10).copy(alpha = 0.96f),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .height(24.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF0C1018).copy(alpha = 0.72f), Color(0xFF06080E).copy(alpha = 0.80f))))
                .padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "MIX 0${index + 1}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = mix.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MupaGlassIconButton(
                icon = Icons.Rounded.PlayArrow,
                contentDescription = mupaTr("Putar ${mix.title}", "Play ${mix.title}", "播放 ${mix.title}"),
                onClick = onPlay,
                size = 36.dp,
                iconSize = 20.dp,
                onDarkOverlay = true,
                tint = Color.White,
            )
        }
    }
}

/**
 * Sampul di kartu; [MixCoverCanvas] memakai gambar yang sama di memori, jadi tidak berkedip saat berganti.
 */
@Composable
private fun MixArt(track: Track?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val url = track?.artworkUrl?.takeIf { it.isNotBlank() }
    val base = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
    if (url == null) {
        Box(base)
        return
    }
    val request = remember(url) { mixArtRequest(context, url, isExtra = false) }
    AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = base)
}

internal fun mixArtKey(url: String, px: Int) = "mupa_art_${px}_$url"

/** [isExtra] = sampul yang tidak ada di kartu, jadi cukup lebih kecil. */
internal fun mixArtRequest(context: Context, url: String, isExtra: Boolean): ImageRequest {
    val px = if (isExtra) 256 else 384
    val key = mixArtKey(url, px)
    return ImageRequest.Builder(context)
        .data(if (url.startsWith("/")) File(url) else url)
        .size(px)
        .memoryCacheKey(key)
        .placeholderMemoryCacheKey(key)
        .build()
}

/** Menyiapkan sampul yang ikut terbang selain empat di kartu. Tidak memakai kuota saat Penghemat Data aktif. */
@Composable
private fun PrepareExtraCovers(tracks: List<Track>) {
    val context = LocalContext.current
    LaunchedEffect(tracks) {
        if (MupaHyperEngineConfig.effectiveDataSaverEnabled) return@LaunchedEffect
        val loader = SingletonImageLoader.get(context)
        tracks.take(MixMotion.MAX).drop(4).forEach { track ->
            track.artworkUrl?.takeIf { it.isNotBlank() }?.let { url -> launch { loader.execute(mixArtRequest(context, url, isExtra = true)) } }
        }
    }
}
