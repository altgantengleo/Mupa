package com.xeno.mupa.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import kotlin.math.abs
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.ui.semantics.contentDescription
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import java.io.File

/**
 * v3.4 Flagship Silky Scroll-to-Top (setara iOS UIScrollView scrollsToTop):
 * - Satu loop kontinu berbasis `withFrameNanos` yang membaca posisi & offset nyata tiap frame (60/120Hz),
 *   sehingga item bervariasi tinggi (seperti Hero 420dp di Beranda) meluncur mulus tanpa jeda tengah,
 *   tanpa loncatan 2-tahap, dan tanpa overshoot.
 */
suspend fun LazyListState.mupaSmoothScrollToTop() {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0) return
    if (firstVisibleItemIndex > 12) {
        scrollToItem(index = 8, scrollOffset = 0)
    }
    scroll {
        var lastFrameNanos = 0L
        var safetyFrames = 0
        while ((firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0) && safetyFrames++ < 220) {
            val frameNanos = androidx.compose.runtime.withFrameNanos { it }
            val dtSec = if (lastFrameNanos == 0L) {
                0.016f
            } else {
                ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.004f, 0.033f)
            }
            lastFrameNanos = frameNanos

            val visible = layoutInfo.visibleItemsInfo
            val avgPx = if (visible.isNotEmpty()) {
                (visible.sumOf { it.size }.toFloat() / visible.size.toFloat()).coerceAtLeast(120f)
            } else {
                260f
            }
            val approxRemainingPx = (firstVisibleItemIndex * avgPx + firstVisibleItemScrollOffset).coerceAtLeast(1f)
            // Kurva redaman eksponensial halus: cepat di awal, melambat sangat lembut mendekati puncak 0px
            val desiredStep = (approxRemainingPx * (1f - kotlin.math.exp(-9.5f * dtSec)))
                .coerceAtLeast(3.5f * (dtSec / 0.016f))
                .coerceAtMost(approxRemainingPx)
            val consumed = scrollBy(-desiredStep)
            if (kotlin.math.abs(consumed) < 0.25f) break
        }
    }
    if (firstVisibleItemIndex != 0 || firstVisibleItemScrollOffset != 0) {
        scrollToItem(0, 0)
    }
}

/**
 * Thumbnail cover art reusable dengan decode Coil terukur (tidak pernah decode bitmap penuh)
 * dan placeholder tenang berbasis Surface2.
 */
@Composable
fun MupaArtworkBox(
    artworkUrl: String?,
    contentDescription: String?,
    size: Dp,
    shape: Shape = MupaRadii.ArtworkSmall,
    iconSize: Dp = (size * 0.40f).coerceIn(18.dp, 48.dp),
    memoryCacheKey: String? = null,
    enableCrossfade: Boolean = true,
    decodeSizePxOverride: Int? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val maxCap = com.xeno.mupa.core.model.MupaHyperEngineConfig.artworkMaxDecodePx
    val defaultUpperBound = if (size <= 160.dp) 384 else 768
    val decodePx = (decodeSizePxOverride ?: with(LocalDensity.current) { size.roundToPx().coerceIn(96, defaultUpperBound) })
        .coerceAtMost(maxCap)
    val crossfadeDuration = com.xeno.mupa.core.model.MupaHyperEngineConfig.imageCrossfadeMs

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(iconSize),
        )
        if (!artworkUrl.isNullOrBlank()) {
            val imageRequest = remember(
                context,
                artworkUrl,
                decodePx,
                memoryCacheKey,
                enableCrossfade,
                crossfadeDuration,
            ) {
                val dataModel: Any = if (artworkUrl.startsWith("/")) File(artworkUrl) else artworkUrl
                ImageRequest.Builder(context)
                    .data(dataModel)
                    .size(decodePx)
                    .apply {
                        // v8.3.0: selalu set memoryCacheKey + placeholderMemoryCacheKey agar Coil 3 me-render
                        // cover dari RAM secara sinkron di Frame 0 (0 kedipan abu-abu 1-frame saat ganti chip/tab!).
                        val effectiveCacheKey = memoryCacheKey?.takeIf { it.isNotBlank() }
                            ?: "mupa_art_${decodePx}_$artworkUrl"
                        memoryCacheKey(effectiveCacheKey)
                        placeholderMemoryCacheKey(effectiveCacheKey)
                        if (enableCrossfade && crossfadeDuration > 0) {
                            crossfade(crossfadeDuration)
                        } else {
                            crossfade(false)
                        }
                    }
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun MupaSectionHeader(
    title: String,
    subtitle: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    showChevron: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MupaAppleCleanTokens.SectionTitleStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showChevron) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actionText != null && onActionClick != null) {
            MupaTextButton(text = actionText, onClick = onActionClick)
        }
    }
}

/**
 * Kartu cover shelf 158dp Apple-Clean (borderless, sudut 14dp):
 * - Clip HANYA pada kotak cover, TIDAK pada teks judul/subjudul.
 * - Lebar teks = lebar kartu, 1 baris Ellipsis.End tanpa fade/mask horizontal.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MupaCoverCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = MupaAppleCleanTokens.ShelfArtworkSize,
    onLongClick: (() -> Unit)? = null,
    coverModifier: Modifier = Modifier,
) {
    val cardInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val haptics = com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics.current
    Column(
        modifier = modifier
            .width(size)
            .mupaTactilePress(cardInteraction, pressedScale = 0.965f)
            .combinedClickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick?.let { cb ->
                    {
                        haptics.confirm()
                        cb()
                    }
                },
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = artworkUrl,
            contentDescription = title,
            size = size,
            shape = MupaAppleCleanTokens.ShelfArtworkShape,
            iconSize = 36.dp,
            modifier = coverModifier,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
