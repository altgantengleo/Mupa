package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.xeno.mupa.core.model.quietly
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.ui.semantics.contentDescription
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE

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
        quietly {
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
