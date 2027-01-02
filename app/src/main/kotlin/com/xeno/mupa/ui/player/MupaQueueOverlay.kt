package com.xeno.mupa.ui.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private data class UpcomingEntry(
    val originalQueueIndex: Int,
    val track: Track,
    val stableKey: String,
)

/**
 * Sheet Antrean Putar Mupa V2.0 (Stabil & Bebas Freeze):
 * - Gestur drag dijalankan pada koordinat STASIONER `LazyColumn` (bukan pada baris yang ikut bergeser `graphicsLayer`),
 *   sehingga koordinat jari 1:1 tanpa feedback loop, tanpa bergetar, dan mustahil freeze!
 * - Sentuh langsung pegangan `≡` di sisi kanan untuk drag instan (0-slop), atau tahan lama di baris mana pun.
 * - Auto-scroll tepi proporsional & commit aman ke ExoPlayer saat jari dilepas.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MupaQueueOverlay(
    queue: List<Track>,
    currentIndex: Int,
    stripArtistName: Boolean = true,
    queueSourceLabel: String? = null,
    trackBpms: Map<String, Float> = emptyMap(),
    isOptimizingQueueBpm: Boolean = false,
    onOptimizeQueueByBpm: () -> Unit = {},
    manualQueueCount: Int = 0,
    smartPickIds: Set<String> = emptySet(),
    isSmartPickerEnabled: Boolean = false,
    isSmartPickerLoading: Boolean = false,
    onToggleSmartPicker: () -> Unit = {},
    onClearManualQueue: () -> Unit = {},
    onSelectIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val haptics = LocalMupaHaptics.current
    val density = LocalDensity.current
    val primaryAccent = MaterialTheme.colorScheme.primary
    val useGlassPills = !appearance.isOledMode &&
        appearance.glassStyle != com.xeno.mupa.core.model.GlassStyle.SOLID
    val backgroundColor = when {
        appearance.isOledMode -> MupaPalette.OledBackground
        appearance.shouldRenderUltraDynamic -> appearance.effectiveUltraDynamicPalette.bgDeep
        else -> MaterialTheme.colorScheme.background
    }
    val cardGlassFill = if (useGlassPills) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainer
    val pillGlassFill = if (useGlassPills) Color.White.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer
    val pillGlassBorder = if (useGlassPills) Color.White.copy(alpha = 0.24f) else MaterialTheme.colorScheme.outlineVariant
    val dividerGlassColor = MaterialTheme.colorScheme.outlineVariant
    val currentTrack = queue.getOrNull(currentIndex)
    val upcomingStartQueueIdx = (currentIndex + 1).coerceAtLeast(0)

    val baseUpcoming = remember(queue, currentIndex) {
        val seenCount = HashMap<String, Int>()
        val list = ArrayList<UpcomingEntry>()
        for (idx in upcomingStartQueueIdx until queue.size) {
            val track = queue[idx]
            val occ = (seenCount[track.id] ?: 0) + 1
            seenCount[track.id] = occ
            list.add(UpcomingEntry(idx, track, "${track.id}#$occ"))
        }
        list.toList()
    }

    var localUpcoming by remember { mutableStateOf(baseUpcoming) }
    val listState = rememberLazyListState()
    val fallbackRowHeightPx = with(density) { 64.dp.toPx() }
    val itemSpacingPx = with(density) { 4.dp.toPx() }
    val edgeScrollZonePx = with(density) { 88.dp.toPx() }
    val handleHitZoneWidthPx = with(density) { 78.dp.toPx() }

    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragStartQueueIdx by remember { mutableIntStateOf(-1) }
    var dragCurrentListIdx by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(baseUpcoming, draggingKey) {
        if (draggingKey == null) {
            localUpcoming = baseUpcoming
        }
    }

    val latestOnMoveItem by rememberUpdatedState(onMoveItem)
    val latestOnRemoveItem by rememberUpdatedState(onRemoveItem)
    val latestBaseUpcoming by rememberUpdatedState(baseUpcoming)
    val latestUpcomingStartQueueIdx by rememberUpdatedState(upcomingStartQueueIdx)
    val latestQueueSize by rememberUpdatedState(queue.size)

    fun performMidpointSwaps() {
        val info = listState.layoutInfo
        var guard = 0
        while (guard++ < 16) {
            val curIdx = dragCurrentListIdx
            val currentList = localUpcoming
            if (curIdx !in currentList.indices) break

            if (dragOffsetY > 0f && curIdx < currentList.lastIndex) {
                val nextItem = info.visibleItemsInfo.firstOrNull { it.index == curIdx + 1 }
                val stepPx = ((nextItem?.size?.toFloat() ?: fallbackRowHeightPx) + itemSpacingPx)
                    .coerceAtLeast(24f)
                if (dragOffsetY >= stepPx * 0.48f) {
                    val to = curIdx + 1
                    val updated = currentList.toMutableList()
                    val moved = updated.removeAt(curIdx)
                    updated.add(to, moved)
                    localUpcoming = updated
                    dragCurrentListIdx = to
                    dragOffsetY -= stepPx
                    haptics.tick()
                    continue
                }
            } else if (dragOffsetY < 0f && curIdx > 0) {
                val prevItem = info.visibleItemsInfo.firstOrNull { it.index == curIdx - 1 }
                val stepPx = ((prevItem?.size?.toFloat() ?: fallbackRowHeightPx) + itemSpacingPx)
                    .coerceAtLeast(24f)
                if (dragOffsetY <= -stepPx * 0.48f) {
                    val to = curIdx - 1
                    val updated = currentList.toMutableList()
                    val moved = updated.removeAt(curIdx)
                    updated.add(to, moved)
                    localUpcoming = updated
                    dragCurrentListIdx = to
                    dragOffsetY += stepPx
                    haptics.tick()
                    continue
                }
            }
            break
        }
    }

    fun startDragAtListIndex(listIdx: Int): Boolean {
        val entry = localUpcoming.getOrNull(listIdx) ?: return false
        draggingKey = entry.stableKey
        dragCurrentListIdx = listIdx
        dragStartQueueIdx = entry.originalQueueIndex
        dragOffsetY = 0f
        haptics.heavy()
        return true
    }

    fun finishDrag(commit: Boolean) {
        val fromQueue = dragStartQueueIdx
        val finalListIdx = dragCurrentListIdx
        val wasDragging = draggingKey != null
        draggingKey = null
        dragOffsetY = 0f
        dragCurrentListIdx = -1
        dragStartQueueIdx = -1
        if (!wasDragging) return
        if (commit && fromQueue >= 0 && finalListIdx >= 0 && latestQueueSize > 1) {
            val minUpcomingIdx = latestUpcomingStartQueueIdx.coerceIn(0, latestQueueSize - 1)
            val targetQueue = (latestUpcomingStartQueueIdx + finalListIdx)
                .coerceIn(minUpcomingIdx, latestQueueSize - 1)
            if (fromQueue != targetQueue && fromQueue in 0 until latestQueueSize) {
                latestOnMoveItem(fromQueue, targetQueue)
            } else {
                localUpcoming = latestBaseUpcoming
            }
        } else {
            localUpcoming = latestBaseUpcoming
        }
    }

    // Auto-scroll tepi proporsional saat kartu diseret mendekati atas/bawah viewport
    LaunchedEffect(draggingKey) {
        if (draggingKey == null) return@LaunchedEffect
        while (draggingKey != null) {
            val idx = dragCurrentListIdx
            val info = listState.layoutInfo
            val draggedItemInfo = info.visibleItemsInfo.firstOrNull { it.index == idx }
            if (draggedItemInfo != null) {
                val itemTop = draggedItemInfo.offset + dragOffsetY
                val itemBottom = itemTop + draggedItemInfo.size
                val viewportStart = info.viewportStartOffset
                val viewportEnd = info.viewportEndOffset
                val scrollDelta = when {
                    itemBottom > viewportEnd - edgeScrollZonePx -> {
                        val depth = ((itemBottom - (viewportEnd - edgeScrollZonePx)) / edgeScrollZonePx)
                            .coerceIn(0.15f, 1.4f)
                        22f * depth
                    }
                    itemTop < viewportStart + edgeScrollZonePx -> {
                        val depth = (((viewportStart + edgeScrollZonePx) - itemTop) / edgeScrollZonePx)
                            .coerceIn(0.15f, 1.4f)
                        -22f * depth
                    }
                    else -> 0f
                }
                if (scrollDelta != 0f) {
                    val consumed = listState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        dragOffsetY += consumed
                        performMidpointSwaps()
                    }
                }
            }
            delay(16L)
        }
    }

    val totalDurationMs = queue.sumOf { it.durationMs.coerceAtLeast(0L) }
    val totalDurationLabel = TrackDisplayRules.formatDuration(totalDurationMs)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mupaTr(id = "Antrean", en = "Queue", zh = "播放队列"),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val localizedSource = queueSourceLabel?.takeIf { it.isNotBlank() }?.let { raw ->
                    when {
                        raw == "Pustaka Lokal" -> mupaTr(id = "Pustaka Lokal", en = "Local Library", zh = "本地音乐库")
                        raw.startsWith("Radio dari '") && raw.endsWith("'") -> {
                            val seed = raw.removePrefix("Radio dari '").removeSuffix("'")
                            mupaTr(id = raw, en = "Radio from '$seed'", zh = "'$seed' 电台")
                        }
                        else -> raw
                    }
                }
                val trackCountLabel = mupaTr(
                    id = "${queue.size} lagu",
                    en = "${queue.size} tracks",
                    zh = "${queue.size} 首",
                )
                val summary = buildString {
                    if (!localizedSource.isNullOrBlank()) {
                        append("$localizedSource · ")
                    }
                    append(trackCountLabel)
                    if (!totalDurationLabel.isNullOrBlank()) {
                        append(" · $totalDurationLabel")
                    }
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = TABULAR_NUMS_FEATURE,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = mupaTr(id = "Tutup antrean", en = "Close queue", zh = "关闭队列"),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        // Lagu sekarang tersemat di atas
        if (currentTrack != null) {
            val disp = TrackDisplayRules.formatTrack(currentTrack, stripArtistName)
            val currentBpm = trackBpms[currentTrack.id]
            val subtitleWithBpm = if (currentBpm != null) {
                "${disp.subtitle} · ${currentBpm.roundToInt()} BPM"
            } else {
                disp.subtitle
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = mupaTr(id = "Sedang diputar", en = "Now playing", zh = "正在播放"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.ArtworkMedium)
                        .background(cardGlassFill)
                        .border(
                            width = 1.dp,
                            color = if (useGlassPills) primaryAccent.copy(alpha = 0.45f) else primaryAccent.copy(alpha = 0.35f),
                            shape = MupaRadii.ArtworkMedium,
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = currentTrack.artworkUrl,
                        contentDescription = disp.title,
                        size = 48.dp,
                        shape = MupaRadii.ArtworkSmall,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = disp.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = primaryAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitleWithBpm,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    disp.durationText?.let { dur ->
                        Text(
                            text = dur,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Spotify-style Smart Picker & Antrean Prioritas strip (100% Gratis)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(
                        if (isSmartPickerEnabled) primaryAccent.copy(alpha = 0.20f)
                        else pillGlassFill,
                    )
                    .border(
                        width = 1.dp,
                        color = if (isSmartPickerEnabled) primaryAccent.copy(alpha = 0.55f)
                        else pillGlassBorder,
                        shape = MupaRadii.Pill,
                    )
                    .clickable(onClick = onToggleSmartPicker)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(
                            if (isSmartPickerEnabled) primaryAccent
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        ),
                )
                Text(
                    text = when {
                        isSmartPickerLoading -> mupaTr(
                            id = "Mencari lagu...",
                            en = "Finding tracks...",
                            zh = "正在推荐...",
                        )
                        isSmartPickerEnabled -> mupaTr(
                            id = "Pilihan Pintar · Aktif",
                            en = "Smart Picks · On",
                            zh = "智能推荐 · 开启",
                        )
                        else -> mupaTr(id = "Pilihan Pintar", en = "Smart Picks", zh = "智能推荐")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSmartPickerEnabled) primaryAccent else MaterialTheme.colorScheme.onSurface,
                )
            }

            if (manualQueueCount > 0) {
                Row(
                    modifier = Modifier
                        .clip(MupaRadii.Pill)
                        .background(pillGlassFill)
                        .border(1.dp, pillGlassBorder, MupaRadii.Pill)
                        .clickable(onClick = onClearManualQueue)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = mupaTr(
                            id = "Prioritas ($manualQueueCount) · Hapus",
                            en = "Priority ($manualQueueCount) · Clear",
                            zh = "优先 ($manualQueueCount) · 清空",
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Header Berikutnya + Susun Tempo + Bersihkan
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = mupaTr(
                    id = "Berikutnya (${localUpcoming.size})",
                    en = "Up Next (${localUpcoming.size})",
                    zh = "接下来 (${localUpcoming.size})",
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (localUpcoming.size >= 2) {
                    MupaTextButton(
                        text = if (isOptimizingQueueBpm) {
                            mupaTr(id = "Menyusun...", en = "Sorting...", zh = "排序中...")
                        } else {
                            mupaTr(id = "Susun Tempo", en = "Sort Tempo", zh = "按节奏排序")
                        },
                        accent = true,
                        onClick = onOptimizeQueueByBpm,
                    )
                }
                if (localUpcoming.isNotEmpty()) {
                    MupaTextButton(
                        text = mupaTr(id = "Bersihkan", en = "Clear", zh = "清空"),
                        onClick = onClearUpcoming,
                    )
                }
            }
        }

        HorizontalDivider(
            color = dividerGlassColor,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        if (localUpcoming.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mupaTr(
                        id = "Tidak ada lagu berikutnya di antrean.",
                        en = "No upcoming tracks in queue.",
                        zh = "队列中没有待播放歌曲。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            // Gestur drag di koordinat STASIONER LazyColumn (bebas feedback loop graphicsLayer!)
            LazyColumn(
                state = listState,
                userScrollEnabled = draggingKey == null,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        val touchSlop = viewConfiguration.touchSlop
                        val longPressMs = viewConfiguration.longPressTimeoutMillis
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val layoutInfo = listState.layoutInfo
                            val hitItem = layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                val top = item.offset + layoutInfo.beforeContentPadding
                                val bottom = top + item.size
                                down.position.y >= top && down.position.y <= bottom
                            } ?: return@awaitEachGesture

                            val inHandleZone = down.position.x >= (size.width - handleHitZoneWidthPx)
                            var dragActive = false
                            var lastViewportY = down.position.y
                            var completedCleanly = false

                            if (inHandleZone) {
                                // Sentuh pegangan `≡`: langsung ambil alih drag 0-slop sebelum scroll/swipe!
                                down.consume()
                                dragActive = startDragAtListIndex(hitItem.index)
                            } else {
                                // Sentuh badan baris: tunggu long-press tanpa mengganggu scroll/klik/swipe!
                                val startTime = down.uptimeMillis
                                val startX = down.position.x
                                val startY = down.position.y
                                while (!dragActive) {
                                    val elapsed = android.os.SystemClock.uptimeMillis() - startTime
                                    val remaining = (longPressMs - elapsed).coerceAtLeast(1L)
                                    val event = withTimeoutOrNull(remaining) {
                                        awaitPointerEvent(pass = PointerEventPass.Initial)
                                    }
                                    if (event == null) {
                                        // Long-press tercapai!
                                        dragActive = startDragAtListIndex(hitItem.index)
                                        break
                                    }
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        return@awaitEachGesture
                                    }
                                    val moved = abs(change.position.x - startX) > touchSlop ||
                                        abs(change.position.y - startY) > touchSlop
                                    if (moved) {
                                        // Pengguna memilih scroll / swipe / geser -> serahkan ke LazyColumn & SwipeToDismiss
                                        return@awaitEachGesture
                                    }
                                    lastViewportY = change.position.y
                                }
                            }

                            if (!dragActive) return@awaitEachGesture

                            try {
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        completedCleanly = true
                                        break
                                    }
                                    val dy = change.position.y - lastViewportY
                                    lastViewportY = change.position.y
                                    change.consume()
                                    if (dy != 0f) {
                                        dragOffsetY += dy
                                        performMidpointSwaps()
                                    }
                                }
                            } finally {
                                finishDrag(commit = completedCleanly)
                            }
                        }
                    },
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(
                    items = localUpcoming,
                    key = { _, entry -> entry.stableKey },
                ) { listIdx, entry ->
                    val track = entry.track
                    val isManualPriority = listIdx < manualQueueCount
                    val isSmartPick = !isManualPriority && track.id in smartPickIds
                    val currentQueueIdx by rememberUpdatedState(entry.originalQueueIndex)
                    // Satu lambda tetap per baris; yang berganti-ganti akan dijalankan ulang dan menghapus lagu kedua.
                    val removeSwiped = remember<(SwipeToDismissBoxValue) -> Unit> { { latestOnRemoveItem(currentQueueIdx) } }
                    val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
                    val trackBpm = trackBpms[track.id]
                    val prioritySuffix = mupaTr(
                        id = " · Antrean Berikutnya",
                        en = " · Playing Next",
                        zh = " · 优先播放",
                    )
                    val smartPickSuffix = mupaTr(
                        id = " · Pilihan Pintar",
                        en = " · Smart Pick",
                        zh = " · 智能推荐",
                    )
                    val subtitleText = buildString {
                        append(disp.subtitle)
                        if (trackBpm != null) append(" · ${trackBpm.roundToInt()} BPM")
                        if (isManualPriority) append(prioritySuffix)
                        else if (isSmartPick) append(smartPickSuffix)
                    }
                    val isDraggingThis = draggingKey == entry.stableKey
                    val elevationDp by animateDpAsState(
                        targetValue = if (isDraggingThis) 10.dp else 0.dp,
                        animationSpec = MupaMotion.standardTween(140),
                        label = "queueDragElev",
                    )
                    val swipeThreshold = SwipeToDismissBoxDefaults.positionalThreshold
                    // Sengaja tidak disimpan: lagu yang diurungkan kembali dengan kunci yang sama dan harus mulai dari posisi diam.
                    val dismissState = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, swipeThreshold) }

                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = draggingKey == null,
                        onDismiss = removeSwiped,
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = if (isDraggingThis) null else tween<IntOffset>(160),
                            )
                            .zIndex(if (isDraggingThis) 10f else 0f)
                            .graphicsLayer {
                                if (isDraggingThis) {
                                    translationY = dragOffsetY
                                    scaleX = 1.025f
                                    scaleY = 1.025f
                                    shadowElevation = elevationDp.toPx()
                                }
                            },
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(MupaRadii.ArtworkSmall)
                                    .background(MupaPalette.ErrorContainer)
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = mupaTr(
                                        id = "Hapus dari antrean",
                                        en = "Remove from queue",
                                        zh = "从队列移除",
                                    ),
                                    tint = MupaPalette.OnErrorContainer,
                                )
                            }
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .background(
                                    if (isDraggingThis) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        backgroundColor
                                    },
                                )
                                .then(
                                    if (isDraggingThis) {
                                        Modifier.border(
                                            1.dp,
                                            primaryAccent.copy(alpha = 0.55f),
                                            MupaRadii.ArtworkSmall,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(enabled = draggingKey == null) { onSelectIndex(currentQueueIdx) }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MupaArtworkBox(
                                artworkUrl = track.artworkUrl,
                                contentDescription = disp.title,
                                size = 44.dp,
                                shape = MupaRadii.ArtworkSmall,
                                iconSize = 18.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = disp.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            disp.durationText?.let { dur ->
                                Text(
                                    text = dur,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = mupaTr(
                                        id = "Seret untuk ubah urutan ${disp.title}",
                                        en = "Drag to reorder ${disp.title}",
                                        zh = "拖动调整 ${disp.title} 顺序",
                                    ),
                                    tint = if (isDraggingThis) primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Mupa Queue Overlay", showBackground = true)
@Composable
private fun MupaQueueOverlayPreview() {
    MupaTheme(appearance = MupaAppearance()) {
        Surface {
            MupaQueueOverlay(
                queue = listOf(
                    Track(id = "1", title = "blue", artistName = "yung kai", durationMs = 214_000L),
                    Track(id = "2", title = "Bertaut", artistName = "Nadin Amizah", durationMs = 256_000L),
                ),
                currentIndex = 0,
                trackBpms = mapOf("1" to 97f, "2" to 101f),
                onSelectIndex = {},
                onMoveItem = { _, _ -> },
                onRemoveItem = {},
                onClose = {},
            )
        }
    }
}
