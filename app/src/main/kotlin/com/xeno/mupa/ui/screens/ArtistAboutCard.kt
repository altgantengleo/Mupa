package com.xeno.mupa.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val ARTIST_ABOUT_KEY = "artist_about_section"
private const val COLLAPSED_LINES = 3
private const val FLING_PX_PER_SECOND = 600f

/** Seberapa terbuka biografi: 0 = tiga baris, 1 = penuh. Hanya dibaca saat layout dan gambar. */
@Stable
internal class ArtistAboutState {
    val open = Animatable(0f).apply { updateBounds(0f, 1f) }

    /** Selisih tinggi teks penuh dan tiga baris. Nol bila biografinya memang pendek. */
    var rangePx by mutableFloatStateOf(0f)

    fun toggle(scope: CoroutineScope, list: LazyListState, topInsetPx: Float) =
        settle(scope, list, topInsetPx, if (open.targetValue < 0.5f) 1f else 0f, 0f)

    fun dragBy(scope: CoroutineScope, deltaPx: Float) {
        if (rangePx > 0f) scope.launch { open.snapTo(open.value + deltaPx / rangePx) }
    }

    fun release(scope: CoroutineScope, list: LazyListState, topInsetPx: Float, velocityPx: Float) {
        if (rangePx <= 0f) return
        val target = when {
            velocityPx > FLING_PX_PER_SECOND -> 1f
            velocityPx < -FLING_PX_PER_SECOND -> 0f
            else -> if (open.value >= 0.5f) 1f else 0f
        }
        settle(scope, list, topInsetPx, target, velocityPx / rangePx)
    }

    private fun settle(scope: CoroutineScope, list: LazyListState, topInsetPx: Float, target: Float, velocity: Float) {
        scope.launch {
            val from = open.value
            // Saat menutup teks panjang, atas kartu bisa sudah lewat dari layar. Daftar ikut turun supaya kartunya tetap terlihat.
            val top = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == ARTIST_ABOUT_KEY }?.offset
            val hidden = if (target == 0f && top != null) (topInsetPx - top).coerceAtLeast(0f) else 0f
            var moved = 0f
            open.animateTo(target, spring(Spring.DampingRatioNoBouncy, 320f), velocity) {
                if (hidden > 0f && from > 0f && !list.isScrollInProgress) {
                    val want = hidden * (1f - value / from).coerceIn(0f, 1f)
                    list.dispatchRawDelta(moved - want)
                    moved = want
                }
            }
        }
    }
}

/**
 * Kartu Tentang Artis. Teks penuh disusun sekali; membuka dan menutup hanya mengubah tinggi potongannya.
 * Gagang di bawah mengikuti jari, dan gerakannya bisa ditangkap kapan saja.
 */
@Composable
internal fun ArtistAboutCard(
    artist: Artist,
    primaryStat: String?,
    secondaryStat: String?,
    biography: String?,
    state: ArtistAboutState,
    listState: LazyListState,
    topInset: Dp,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val topInsetPx = with(LocalDensity.current) { topInset.toPx() }
    val canOpen by remember(state) { derivedStateOf { state.rangePx > 0f } }
    val isOpen by remember(state) { derivedStateOf { state.open.targetValue >= 0.5f } }
    val fill = mupaAppleTonalFill()
    val background = MaterialTheme.colorScheme.background
    val toggleLabel = if (isOpen) {
        mupaTr(id = "Lebih sedikit", en = "Less", zh = "收起")
    } else {
        mupaTr(id = "Selengkapnya", en = "More", zh = "展开")
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(fill)
            .clickable(enabled = canOpen, onClickLabel = toggleLabel) { state.toggle(scope, listState, topInsetPx) }
            .testTag("artist_about_card"),
    ) {
        if (!artist.artworkUrl.isNullOrBlank()) {
            // Ukurannya tetap, jadi foto tidak diskalakan ulang di setiap frame.
            Box(
                Modifier
                    .matchParentSize()
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .aspectRatio(1.4f),
            ) {
                val context = LocalContext.current
                AsyncImage(
                    model = remember(artist.artworkUrl) {
                        ImageRequest.Builder(context).data(artist.artworkUrl).size(512).crossfade(200).build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            alpha = 0.16f
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                        },
                )
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, background.copy(alpha = 0.40f), Color.Transparent)),
                    ),
                )
            }
        }

        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MupaArtworkBox(
                    artworkUrl = artist.artworkUrl,
                    contentDescription = artist.name,
                    size = 52.dp,
                    shape = CircleShape,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = primaryStat ?: artist.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (primaryStat != null) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (secondaryStat != null) {
                        Text(
                            text = secondaryStat,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (biography != null) {
                Spacer(Modifier.height(12.dp))
                Biography(biography, state)
            }
            if (biography != null && canOpen) {
                DragHandle(toggleLabel, state, scope, listState, topInsetPx)
            } else {
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun Biography(text: String, state: ArtistAboutState) {
    val laidOut = remember { arrayOfNulls<TextLayoutResult>(1) }
    Layout(
        content = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                onTextLayout = { laidOut[0] = it },
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("artist_about_text")
            .clipToBounds()
            .graphicsLayer {
                // Lapisan terpisah hanya perlu selama ujung teksnya memudar.
                val fading = state.rangePx > 0f && state.open.value < 1f
                compositingStrategy = if (fading) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent {
                drawContent()
                val open = state.open.value
                if (state.rangePx > 0f && open < 1f) {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black,
                            1f to Color.Black.copy(alpha = open),
                            startY = size.height - 34.dp.toPx(),
                            endY = size.height,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    ) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints.copy(minHeight = 0))
        val lines = laidOut[0]
        val collapsed = if (lines != null && lines.lineCount > COLLAPSED_LINES) {
            lines.getLineBottom(COLLAPSED_LINES - 1).roundToInt().coerceAtMost(placeable.height)
        } else {
            placeable.height
        }
        val range = (placeable.height - collapsed).toFloat()
        if (state.rangePx != range) state.rangePx = range
        layout(placeable.width, collapsed + (range * state.open.value).roundToInt()) { placeable.place(0, 0) }
    }
}

@Composable
private fun DragHandle(
    label: String,
    state: ArtistAboutState,
    scope: CoroutineScope,
    listState: LazyListState,
    topInsetPx: Float,
) {
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("artist_about_handle")
            .onPlaced { placed[0] = it }
            .pointerInput(state, topInsetPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Gagang ikut bergerak bersama kartu, jadi jarak jari diukur terhadap layar.
                    fun screenY(y: Float) = placed[0]?.takeIf { it.isAttached }
                        ?.localToRoot(Offset(0f, y))?.y ?: y
                    val velocity = VelocityTracker()
                    var last = 0f
                    val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                        last = screenY(change.position.y)
                        velocity.addPosition(change.uptimeMillis, Offset(0f, last))
                    } ?: return@awaitEachGesture
                    val finished = verticalDrag(start.id) { change ->
                        val y = screenY(change.position.y)
                        velocity.addPosition(change.uptimeMillis, Offset(0f, y))
                        state.dragBy(scope, y - last)
                        last = y
                        change.consume()
                    }
                    state.release(scope, listState, topInsetPx, if (finished) velocity.calculateVelocity().y else 0f)
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            Modifier
                .size(width = 36.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f), CircleShape),
        )
    }
}
