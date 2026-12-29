package com.xeno.mupa.core.designsystem.component

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaBackdropState
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.model.GlassStyle
import kotlin.math.abs
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.model.AudioSourceType
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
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

/**
 * Baris lagu standar Mupa Apple-Clean:
 * - Cover 48dp radius 8–10dp (borderless), 2 baris teks, durasi angka tabular, opsional hairline inset 0.5dp.
 * - Baris yang sedang diputar: judul aksen + indikator batang animasi sederhana (tanpa overshoot).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MupaTrackRow(
    title: String,
    subtitle: String,
    durationText: String?,
    artworkUrl: String?,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    onSwipePlayNext: (() -> Unit)? = null,
    onSwipeAddToQueue: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    showHairlineDivider: Boolean = false,
    artworkShape: Shape = MupaAppleCleanTokens.RowArtworkShape,
) {
    val hasSwipeActions = onSwipePlayNext != null || onSwipeAddToQueue != null
    val rowHaptics = LocalMupaHaptics.current
    val rowContent: @Composable (Modifier) -> Unit = { rowModifier ->
        val rowInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Column(modifier = rowModifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 62.dp)
                    .mupaTactilePress(rowInteraction, pressedScale = 0.985f)
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(
                        interactionSource = rowInteraction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = onClick,
                        onLongClick = onMoreClick?.let { cb ->
                            {
                                rowHaptics.tick()
                                cb()
                            }
                        },
                    )
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MupaArtworkBox(
                    artworkUrl = artworkUrl,
                    contentDescription = title,
                    size = 48.dp,
                    shape = artworkShape,
                    iconSize = 20.dp,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isPlaying) {
                            MupaActiveTrackMicroEq(tint = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!durationText.isNullOrBlank()) {
                    Text(
                        text = durationText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                if (onMoreClick != null) {
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr("Opsi lainnya untuk $title", "More options for $title", "$title 的更多选项"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (showHairlineDivider) {
                MupaHairlineDivider(startIndent = 64.dp)
            }
        }
    }

    if (!hasSwipeActions) {
        rowContent(modifier)
        return
    }

    MupaSwipeToQueueRow(
        onSwipePlayNext = onSwipePlayNext,
        onSwipeAddToQueue = onSwipeAddToQueue,
        modifier = modifier,
        content = rowContent,
    )
}

private object MupaSwipeHintPrefs {
    private const val PREFS_NAME = "mupa_ui_hints"
    private const val KEY_SWIPE_COUNT = "swipe_queue_hint_count"
    private const val MAX_LABEL_SHOWS = 3

    @Volatile
    private var loaded = false
    val swipeCount = androidx.compose.runtime.mutableIntStateOf(0)

    fun ensureLoaded(context: android.content.Context) {
        if (loaded) return
        loaded = true
        val saved = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
                .getInt(KEY_SWIPE_COUNT, 0)
        }.getOrDefault(0)
        swipeCount.intValue = saved
    }

    fun recordSwipe(context: android.content.Context) {
        val next = (swipeCount.intValue + 1).coerceAtMost(MAX_LABEL_SHOWS + 1)
        if (next == swipeCount.intValue) return
        swipeCount.intValue = next
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_SWIPE_COUNT, next)
                .apply()
        }
    }

    fun shouldShowLabel(): Boolean = swipeCount.intValue < MAX_LABEL_SHOWS
}

/**
 * Container geser 120 Hz reusable (geser kanan = Putar Berikutnya, geser kiri = Tambah ke Antrean)
 * untuk `MupaTrackRow` & baris riwayat pencarian.
 * Menampilkan ikon + label teks pada 3 kali geser/pratinjau pertama, lalu otomatis berubah menjadi ikon saja yang ultra-bersih.
 */
@Composable
fun MupaSwipeToQueueRow(
    onSwipePlayNext: (() -> Unit)? = null,
    onSwipeAddToQueue: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    if (onSwipePlayNext == null && onSwipeAddToQueue == null) {
        content(modifier)
        return
    }
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(context) {
        MupaSwipeHintPrefs.ensureLoaded(context)
    }
    val showSwipeLabel = MupaSwipeHintPrefs.shouldShowLabel()
    // v6.3.0 Swipe-to-Queue 120 Hz: geser kanan = Putar Berikutnya, geser kiri = Tambah ke Antrean (0 overshoot)
    val swipeScope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = LocalMupaHaptics.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val triggerPx = with(density) { 68.dp.toPx() }
    val previewCountPx = with(density) { 24.dp.toPx() }
    val maxDragPx = with(density) { 108.dp.toPx() }
    val swipeOffset = remember { Animatable(0f) }
    val latestPlayNext = androidx.compose.runtime.rememberUpdatedState(onSwipePlayNext)
    val latestAddQueue = androidx.compose.runtime.rememberUpdatedState(onSwipeAddToQueue)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MupaRadii.ArtworkMedium),
    ) {
        val currentDx = swipeOffset.value
        if (currentDx > 1f && onSwipePlayNext != null) {
            val progress = (currentDx / triggerPx).coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f + 0.16f * progress))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.QueuePlayNext,
                    contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr("Berikutnya", "Play Next", "下一首"),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f + 0.45f * progress),
                    modifier = Modifier.size(if (showSwipeLabel) 20.dp else 22.dp),
                )
                if (showSwipeLabel) {
                    Text(
                        text = com.xeno.mupa.core.designsystem.theme.mupaTr("Berikutnya", "Play Next", "下一首"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f + 0.45f * progress),
                    )
                }
            }
        } else if (currentDx < -1f && onSwipeAddToQueue != null) {
            val progress = (-currentDx / triggerPx).coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f + 0.16f * progress))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                if (showSwipeLabel) {
                    Text(
                        text = com.xeno.mupa.core.designsystem.theme.mupaTr("Antrean", "Queue", "队列"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f + 0.45f * progress),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Icon(
                    imageVector = Icons.Rounded.AddToQueue,
                    contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr("Antrean", "Queue", "队列"),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f + 0.45f * progress),
                    modifier = Modifier.size(if (showSwipeLabel) 20.dp else 22.dp),
                )
            }
        }

        content(
            Modifier
                .graphicsLayer { translationX = swipeOffset.value }
                .pointerInput(Unit) {
                    var crossedThreshold = false
                    var maxSeenAbsDx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            crossedThreshold = false
                            maxSeenAbsDx = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            val rawNext = swipeOffset.value + dragAmount
                            val minAllowed = if (latestAddQueue.value != null) -maxDragPx else 0f
                            val maxAllowed = if (latestPlayNext.value != null) maxDragPx else 0f
                            val clamped = rawNext.coerceIn(minAllowed, maxAllowed)
                            if (clamped != swipeOffset.value) {
                                change.consume()
                                swipeScope.launch { swipeOffset.snapTo(clamped) }
                                val absDx = abs(clamped)
                                if (absDx > maxSeenAbsDx) maxSeenAbsDx = absDx
                                val nowCrossed = absDx >= triggerPx
                                if (nowCrossed && !crossedThreshold) {
                                    crossedThreshold = true
                                    haptics.tick()
                                } else if (!nowCrossed && crossedThreshold) {
                                    crossedThreshold = false
                                }
                            }
                        },
                        onDragEnd = {
                            val finalDx = swipeOffset.value
                            if (maxSeenAbsDx >= previewCountPx) {
                                MupaSwipeHintPrefs.recordSwipe(context)
                            }
                            if (finalDx >= triggerPx && latestPlayNext.value != null) {
                                haptics.confirm()
                                latestPlayNext.value?.invoke()
                            } else if (finalDx <= -triggerPx && latestAddQueue.value != null) {
                                haptics.confirm()
                                latestAddQueue.value?.invoke()
                            }
                            swipeScope.launch {
                                swipeOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = 0.96f,
                                        stiffness = 460f,
                                    ),
                                )
                            }
                        },
                        onDragCancel = {
                            if (maxSeenAbsDx >= previewCountPx) {
                                MupaSwipeHintPrefs.recordSwipe(context)
                            }
                            swipeScope.launch {
                                swipeOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = 0.96f,
                                        stiffness = 460f,
                                    ),
                                )
                            }
                        },
                    )
                },
        )
    }
}

@Composable
private fun PlayingBarsIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "playingBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "bar1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "bar2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "bar3",
    )

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(bar1, bar2, bar3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(14.dp * fraction)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
fun MupaSegmentedTabs(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minimal: Boolean = false,
) {
    val density = LocalDensity.current
    val haptics = LocalMupaHaptics.current
    val safeSelected = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val tabBounds = remember(items.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val indicatorLeftPx = remember { Animatable(0f) }
    val indicatorWidthPx = remember { Animatable(0f) }
    var hasInitializedIndicator by remember(items.size) { mutableStateOf(false) }

    val targetBounds = tabBounds[safeSelected]
    LaunchedEffect(safeSelected, targetBounds) {
        val bounds = targetBounds ?: return@LaunchedEffect
        if (!hasInitializedIndicator) {
            indicatorLeftPx.snapTo(bounds.first)
            indicatorWidthPx.snapTo(bounds.second)
            hasInitializedIndicator = true
        } else {
            coroutineScope {
                launch {
                    indicatorLeftPx.animateTo(
                        targetValue = bounds.first,
                        animationSpec = MupaMotion.emphasizedTween(280),
                    )
                }
                launch {
                    indicatorWidthPx.animateTo(
                        targetValue = bounds.second,
                        animationSpec = MupaMotion.emphasizedTween(280),
                    )
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val appearance = com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance.current
    val isLiquidFeel = !appearance.isOledMode &&
        (appearance.glassStyle == com.xeno.mupa.core.model.GlassStyle.LIQUID_PLUS ||
            appearance.themePreset == com.xeno.mupa.core.model.MupaThemePreset.LIQUID)

    val containerModifier = if (minimal) {
        // Gaya strip filter tenang tanpa kotak/bingkai berat (ideal untuk Beranda, Pustaka & Pencarian)
        modifier.padding(vertical = 2.dp)
    } else {
        modifier
            .mupaThemeCardSurface(shape = MupaRadii.Pill)
            .padding(4.dp)
    }

    Box(modifier = containerModifier) {
        // Kapsul indikator geser fluid (mengukur posisi & lebar tiap tab, meluncur halus tanpa overshoot)
        if (hasInitializedIndicator && indicatorWidthPx.value > 0f) {
            val pillWidthDp = with(density) { indicatorWidthPx.value.toDp() }
            val pillHeight = if (minimal) 36.dp else 38.dp
            Box(
                modifier = Modifier
                    .offset { IntOffset(x = indicatorLeftPx.value.roundToInt(), y = 0) }
                    .width(pillWidthDp)
                    .height(pillHeight)
                    .clip(MupaRadii.Pill)
                    .then(
                        when {
                            minimal && isLiquidFeel -> Modifier
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.White.copy(alpha = 0.14f),
                                            0.45f to primaryColor.copy(alpha = 0.14f),
                                            1.0f to Color.White.copy(alpha = 0.08f),
                                        ),
                                    ),
                                )
                                .border(
                                    width = 0.9.dp,
                                    brush = Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.60f),
                                            Color.White.copy(alpha = 0.10f),
                                            Color.White.copy(alpha = 0.36f),
                                        ),
                                    ),
                                    shape = MupaRadii.Pill,
                                )
                            minimal -> Modifier
                                .background(primaryColor.copy(alpha = 0.16f))
                                .border(1.dp, primaryColor.copy(alpha = 0.36f), MupaRadii.Pill)
                            isLiquidFeel -> Modifier
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to primaryColor.copy(alpha = 0.96f),
                                            0.55f to primaryColor.copy(alpha = 0.88f),
                                            1.0f to primaryColor.copy(alpha = 0.95f),
                                        ),
                                    ),
                                )
                                .border(
                                    width = 0.8.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.65f),
                                            Color.White.copy(alpha = 0.12f),
                                        ),
                                    ),
                                    shape = MupaRadii.Pill,
                                )
                            else -> Modifier.background(primaryColor)
                        },
                    ),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(if (minimal) 6.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, label ->
                val isSelected = index == safeSelected
                val targetFg = when {
                    minimal && isSelected -> if (isLiquidFeel) Color.White else primaryColor
                    minimal -> MaterialTheme.colorScheme.onSurfaceVariant
                    isSelected -> MupaPalette.LogoCharcoal
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val fg by animateColorAsState(
                    targetValue = targetFg,
                    animationSpec = MupaMotion.standardTween(190),
                    label = "segFg_$index",
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = if (minimal) 36.dp else 38.dp)
                        .onGloballyPositioned { coords ->
                            val x = coords.positionInParent().x
                            val w = coords.size.width.toFloat()
                            val prev = tabBounds[index]
                            if (prev == null || prev.first != x || prev.second != w) {
                                tabBounds[index] = x to w
                            }
                        }
                        .clip(MupaRadii.Pill)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.Tab) {
                            if (index != safeSelected) {
                                haptics.tick()
                            }
                            onSelect(index)
                        }
                        .padding(horizontal = if (minimal) 14.dp else 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Kontrol sumber tunggal (Streaming | Lokal) untuk Beranda, Cari, dan Pustaka (perbaikan N5).
 * Dilengkapi kapsul geser fluid halus kiri <-> kanan.
 */
@Composable
fun MupaSourceSwitch(
    activeSource: AudioSourceType,
    onSwitch: (AudioSourceType) -> Unit,
    modifier: Modifier = Modifier,
    onDarkOverlay: Boolean = false,
    useBackdropGlass: Boolean = false,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val haptics = LocalMupaHaptics.current
    val density = LocalDensity.current

    val containerTop = if (onDarkOverlay) {
        Color.White.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    }
    val containerBottom = if (onDarkOverlay) {
        Color.White.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)
    }
    val containerBorderTop = if (onDarkOverlay) {
        Color.White.copy(alpha = 0.44f)
    } else {
        Color.White.copy(alpha = 0.20f)
    }
    val containerBorderBottom = Color.White.copy(alpha = if (onDarkOverlay) 0.10f else 0.04f)
    val selectedIndex = if (activeSource == AudioSourceType.STREAMING) 0 else 1
    val dragPhysics = rememberMupaLiquidDragPhysics(
        initialValue = selectedIndex.toFloat(),
        valueRange = 0f..1f,
        pressedScale = 1.06f,
    )
    LaunchedEffect(selectedIndex) {
        if (kotlin.math.abs(dragPhysics.targetValue - selectedIndex.toFloat()) > 0.01f) {
            dragPhysics.animateTo(selectedIndex.toFloat(), withPulse = false)
        }
    }

    val latestActiveSource by androidx.compose.runtime.rememberUpdatedState(activeSource)
    val latestOnSwitch by androidx.compose.runtime.rememberUpdatedState(onSwitch)
    val travelPx = with(density) { 46.dp.toPx() }
    val dragSlopPx = with(density) { 5.dp.toPx() }
    val useLiquidThumb = appearance.glassStyle == GlassStyle.LIQUID_PLUS && !isThermalSaver
    val primaryColor = MaterialTheme.colorScheme.primary

    val switchInner: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .pointerInput(travelPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startFraction = dragPhysics.value
                        var didDrag = false
                        var latestFraction = startFraction
                        dragPhysics.onPressStart()

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    val targetSource = if (didDrag) {
                                        if (latestFraction >= 0.5f) AudioSourceType.LOCAL else AudioSourceType.STREAMING
                                    } else {
                                        val halfW = size.width / 2f
                                        if (change.position.x >= halfW) AudioSourceType.LOCAL else AudioSourceType.STREAMING
                                    }
                                    val targetIdx = if (targetSource == AudioSourceType.STREAMING) 0f else 1f
                                    dragPhysics.onRelease(targetIdx)
                                    if (targetSource != latestActiveSource) {
                                        haptics.tick()
                                        latestOnSwitch(targetSource)
                                    }
                                    break
                                }
                                val dx = change.position.x - startX
                                if (!didDrag && abs(dx) >= dragSlopPx) {
                                    didDrag = true
                                }
                                if (didDrag) {
                                    change.consume()
                                    latestFraction = (startFraction + dx / travelPx).coerceIn(0f, 1f)
                                    dragPhysics.onDragTo(latestFraction, change.uptimeMillis)
                                }
                            }
                        } catch (_: Throwable) {
                            dragPhysics.onRelease(if (latestActiveSource == AudioSourceType.STREAMING) 0f else 1f)
                        }
                    }
                }
                .padding(3.dp),
        ) {
            // Draw-phase only (0 rekomposisi/frame di 120 Hz!) — pil kaca cair + gel-squish
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = dragPhysics.value * travelPx
                        scaleX = dragPhysics.squishedScaleX(maxStretch = 0.12f)
                        scaleY = dragPhysics.squishedScaleY(maxSquish = 0.10f)
                    }
                    .size(width = 44.dp, height = 36.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        val pressP = dragPhysics.pressProgress
                        if (useLiquidThumb && pressP > 0.02f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.White.copy(alpha = (0.34f + 0.50f * (1f - pressP)).coerceIn(0f, 1f)),
                                        0.45f to primaryColor.copy(alpha = (1f - pressP * 0.60f).coerceIn(0.36f, 1f)),
                                        1.0f to Color(0xFFC6EEFF).copy(alpha = (0.28f + 0.40f * (1f - pressP)).coerceIn(0f, 1f)),
                                    ),
                                ),
                            )
                            val strokePx = 1.dp.toPx()
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.85f * pressP),
                                        primaryColor.copy(alpha = 0.35f * pressP),
                                        Color(0xFFC6EEFF).copy(alpha = 0.45f * pressP),
                                    ),
                                ),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                                style = Stroke(width = strokePx),
                            )
                        } else {
                            drawRect(color = primaryColor)
                        }
                    },
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val streamingDesc = com.xeno.mupa.core.designsystem.theme.mupaTr("Mode Streaming (Awan)", "Streaming Mode (Cloud)", "在线模式（云端）")
                val localDesc = com.xeno.mupa.core.designsystem.theme.mupaTr("Mode Lokal (Ponsel)", "Local Mode (Device)", "本地模式（设备）")
                val options = remember(streamingDesc, localDesc) {
                    listOf(
                        AudioSourceType.STREAMING to Pair(Icons.Rounded.Cloud, streamingDesc),
                        AudioSourceType.LOCAL to Pair(Icons.Rounded.Smartphone, localDesc),
                    )
                }
                options.forEach { (source, pair) ->
                    val isSelected = activeSource == source
                    val tint by animateColorAsState(
                        targetValue = when {
                            isSelected -> MupaPalette.LogoCharcoal
                            onDarkOverlay -> MupaPalette.TextPrimary.copy(alpha = 0.86f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = MupaMotion.standardTween(160),
                        label = "mupaSourceTint_${source.name}",
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 36.dp)
                            .clip(CircleShape)
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                                contentDescription = pair.second
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = pair.first,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }

    if (useBackdropGlass) {
        MupaGlassSurface(
            modifier = modifier.testTag("mupa_source_switch"),
            shape = CircleShape,
            cornerRadiusDp = 21.dp,
            interactive = true,
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0C1018).copy(alpha = 0.36f),
                                    Color(0xFF07090F).copy(alpha = 0.44f),
                                ),
                            ),
                        )
                    },
            )
            switchInner()
        }
    } else {
        Box(
            modifier = modifier
                .testTag("mupa_source_switch")
                .clip(CircleShape)
                .drawBehind {
                    val r = size.height / 2f
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(containerTop, containerBottom)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(containerBorderTop, containerBorderBottom)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                        style = Stroke(width = 0.65.dp.toPx()),
                    )
                },
        ) {
            switchInner()
        }
    }
}

/** Satu baris chip yang dapat di-scroll horizontal (perbaikan B9: tidak pernah membungkus ke baris kedua). */
@Composable
fun MupaChipRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun MupaFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    val unselectedBg = mupaAppleTonalFill()
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else unselectedBg,
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "chipBg_$label",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "chipFg_$label",
    )
    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(MupaRadii.Pill)
            .background(bg)
            .semantics { this.selected = selected }
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaFilterSheet(
    visible: Boolean,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    extraToggleLabel: String? = null,
    extraToggleChecked: Boolean = false,
    onExtraToggleChange: ((Boolean) -> Unit)? = null,
) {
    if (!visible) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            if (extraToggleLabel != null && onExtraToggleChange != null) {
                MupaSettingRow(
                    title = extraToggleLabel,
                    subtitle = null,
                    checked = extraToggleChecked,
                    onCheckedChange = onExtraToggleChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            options.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MupaRadii.ArtworkSmall)
                        .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable {
                            onSelect(idx)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr("Dipilih", "Selected", "已选中"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MupaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MupaRadii.Pill,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MupaPalette.LogoCharcoal,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MupaSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = MupaRadii.Pill,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MupaTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** StatTile tenang: angka KREM (bukan oranye, perbaikan B8) dengan angka tabular. */
@Composable
fun MupaStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .mupaPress3D(maxTiltDeg = 5f)
            .clip(MupaRadii.ArtworkMedium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        MupaOdometerText(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFeatureSettings = TABULAR_NUMS_FEATURE,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MupaSettingRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = LocalMupaHaptics.current
    val handleToggle: (Boolean) -> Unit = { next ->
        haptics.click()
        onCheckedChange(next)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled) { handleToggle(!checked) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = handleToggle,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MupaPalette.LogoCharcoal,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )
    }
}

@Composable
fun MupaSkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = MupaRadii.ArtworkSmall,
) {
    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val shimmerProgress by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250),
            repeatMode = RepeatMode.Restart,
        ),
        label = "skeletonSweep",
    )
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlightColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val startX = w * shimmerProgress
                val brush = Brush.linearGradient(
                    colors = listOf(
                        baseColor.copy(alpha = 0.55f),
                        highlightColor,
                        baseColor.copy(alpha = 0.55f),
                    ),
                    start = Offset(startX - w * 0.45f, 0f),
                    end = Offset(startX + w * 0.45f, h),
                )
                onDrawBehind {
                    drawRect(brush = brush)
                }
            },
    )
}

@Composable
fun MupaTrackRowSkeleton(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MupaSkeletonBox(modifier = Modifier.size(48.dp), shape = MupaRadii.ArtworkSmall)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MupaSkeletonBox(modifier = Modifier.fillMaxWidth(0.62f).height(14.dp), shape = CircleShape)
            MupaSkeletonBox(modifier = Modifier.fillMaxWidth(0.38f).height(12.dp), shape = CircleShape)
        }
    }
}

@Composable
fun MupaCoverCardSkeleton(
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
) {
    Column(
        modifier = modifier.width(size),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MupaSkeletonBox(modifier = Modifier.size(size), shape = MupaRadii.ArtworkMedium)
        MupaSkeletonBox(modifier = Modifier.width(size * 0.75f).height(14.dp), shape = CircleShape)
        MupaSkeletonBox(modifier = Modifier.width(size * 0.48f).height(12.dp), shape = CircleShape)
    }
}

@Composable
fun MupaEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MupaRadii.Card)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MupaPrimaryButton(text = actionLabel, onClick = onAction)
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    MupaSecondaryButton(text = secondaryActionLabel, onClick = onSecondaryAction)
                }
            }
        }
    }
}

@Composable
fun MupaErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MupaEmptyState(
        icon = Icons.Rounded.ErrorOutline,
        title = com.xeno.mupa.core.designsystem.theme.mupaTr("Terjadi kendala", "Something went wrong", "出错了"),
        subtitle = message,
        actionLabel = com.xeno.mupa.core.designsystem.theme.mupaTr("Coba lagi", "Try again", "重试"),
        onAction = onRetry,
        modifier = modifier,
    )
}

@Preview(name = "Mupa Calm Components", showBackground = true, backgroundColor = 0xFF16161A)
@Composable
private fun MupaComponentsPreview() {
    MupaTheme(appearance = MupaAppearance()) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                MupaSectionHeader(title = "Untukmu", subtitle = "Berdasarkan artis pilihan", actionText = "Lihat semua", onActionClick = {})
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MupaCoverCard(title = "blue", subtitle = "yung kai", artworkUrl = null, onClick = {})
                    MupaCoverCard(title = "Bertaut", subtitle = "Nadin Amizah", artworkUrl = null, onClick = {})
                }
                MupaTrackRow(
                    title = "blue",
                    subtitle = "yung kai",
                    durationText = "3:34",
                    artworkUrl = null,
                    isPlaying = true,
                    onClick = {},
                    onMoreClick = {},
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MupaStatTile(label = "Lagu", value = "42", modifier = Modifier.weight(1f))
                    MupaStatTile(label = "Favorit", value = "12", modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
