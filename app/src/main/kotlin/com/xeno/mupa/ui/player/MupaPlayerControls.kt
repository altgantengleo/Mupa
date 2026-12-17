package com.xeno.mupa.ui.player

import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaKineticFavoriteButton
import com.xeno.mupa.core.designsystem.component.MupaGlassSurface
import com.xeno.mupa.core.designsystem.component.UltraDynamicBackground
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import java.util.Locale
import kotlin.math.roundToInt


@Composable
internal fun FullPlayerMenuActionRow(
    icon: ImageVector,
    title: String,
    badgeText: String?,
    active: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 39.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (active) accent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) accent else MupaPalette.LogoCream.copy(alpha = 0.90f),
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = MupaPalette.LogoCream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (active) accent else MupaPalette.LogoCream.copy(alpha = 0.68f),
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(if (active) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
internal fun NowPlayingActionButton(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    active: Boolean,
    onClick: () -> Unit,
    badgeCount: Int? = null,
) {
    val tint = if (active) MaterialTheme.colorScheme.primary else MupaPalette.LogoCream.copy(alpha = 0.78f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentDesc }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
            if (badgeCount != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 7.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                            else Color.White.copy(alpha = 0.16f),
                        )
                        .border(
                            width = 0.75.dp,
                            color = if (active) MaterialTheme.colorScheme.primary
                            else Color.White.copy(alpha = 0.30f),
                            shape = CircleShape,
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = if (active) MupaPalette.LogoCharcoal else Color.White,
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * Seekbar custom Mupa Calm:
 * - Track 4dp (idle) -> 6dp (saat drag); thumb 12dp muncul halus saat drag.
 * - Segmen buffer samar HANYA untuk Streaming; disembunyikan untuk Lokal.
 * - Waktu angka tabular; total durasi disembunyikan jika <= 0ms.
 */
@Composable
fun MupaCustomSeekbar(
    progress: Float,
    bufferedFraction: Float,
    showBuffer: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var draftFraction by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableFloatStateOf(1f) }

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "seekbarHeight",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "seekbarThumbAlpha",
    )

    // v2.8 Smooth 120 FPS Progress Glide: haluskan pergerakan maju antar tick 250ms,
    // namun langsung snap instan (0 loncatan aneh!) saat seek, pindah lagu, atau kembali dari background.
    val smoothProgressAnim = remember { Animatable(progress.coerceIn(0f, 1f)) }
    LaunchedEffect(progress, isDragging) {
        val target = progress.coerceIn(0f, 1f)
        if (isDragging) {
            smoothProgressAnim.snapTo(target)
        } else {
            val delta = target - smoothProgressAnim.value
            if (delta in 0.0001f..0.045f) {
                smoothProgressAnim.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 240, easing = androidx.compose.animation.core.LinearEasing),
                )
            } else {
                smoothProgressAnim.snapTo(target)
            }
        }
    }

    val displayedFraction = (if (isDragging) draftFraction else smoothProgressAnim.value).coerceIn(0f, 1f)
    val displayedPosMs = if (isDragging) (draftFraction * durationMs).toLong() else positionMs

    // v6.3.0 Organic Wave Seekbar 120 Hz: gelombang mikro hidup saat digeser, 0 GC alloc Path reuse!
    val wavePhase = remember { mutableFloatStateOf(0f) }
    val wavePath = remember { androidx.compose.ui.graphics.Path() }
    LaunchedEffect(isDragging) {
        if (!isDragging) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 0f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNs = ns
                wavePhase.floatValue = (wavePhase.floatValue + dt * 7.2f) % (kotlin.math.PI.toFloat() * 2f)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0L) {
                            val frac = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            onSeekTo((frac * durationMs).toLong())
                        }
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            draftFraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            draftFraction = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (durationMs > 0L) {
                                onSeekTo((draftFraction * durationMs).toLong())
                            }
                            isDragging = false
                        },
                        onDragCancel = { isDragging = false },
                    )
                }
                .drawBehind {
                    val h = trackHeight.toPx()
                    val y = (size.height - h) / 2f
                    val cy = size.height / 2f
                    val radius = CornerRadius(h / 2f, h / 2f)

                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.16f),
                        topLeft = Offset(0f, y),
                        size = Size(size.width, h),
                        cornerRadius = radius,
                    )

                    if (showBuffer && bufferedFraction > 0f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.28f),
                            topLeft = Offset(0f, y),
                            size = Size(size.width * bufferedFraction.coerceIn(0f, 1f), h),
                            cornerRadius = radius,
                        )
                    }

                    val activeW = size.width * displayedFraction
                    if (activeW > 0f) {
                        if (thumbAlpha > 0.04f && activeW > 12.dp.toPx()) {
                            // Organic Wave Seekbar 120 Hz (amplitudo bereaksi halus pada Sub-Bass & Mid-Vocal)
                            val nowNs = System.nanoTime()
                            val audioEnergy = (
                                com.xeno.mupa.core.model.MupaLiveAudioTelemetry.currentSubBass(nowNs) * 0.65f +
                                com.xeno.mupa.core.model.MupaLiveAudioTelemetry.currentMidVocal(nowNs) * 0.35f
                            ).coerceIn(0f, 1f)
                            val maxAmp = (2.6.dp.toPx() + audioEnergy * 2.2.dp.toPx()) * thumbAlpha
                            val waveLenPx = 22.dp.toPx().coerceAtLeast(8f)
                            val phase = wavePhase.floatValue
                            val stepPx = 4.dp.toPx().coerceAtLeast(2f)
                            wavePath.reset()
                            wavePath.moveTo(0f, cy)
                            var x = stepPx
                            while (x < activeW) {
                                val edgeFade = (minOf(x, activeW - x) / 14.dp.toPx()).coerceIn(0f, 1f)
                                val wy = cy + kotlin.math.sin((x / waveLenPx) * (kotlin.math.PI.toFloat() * 2f) - phase) * maxAmp * edgeFade
                                wavePath.lineTo(x, wy)
                                x += stepPx
                            }
                            wavePath.lineTo(activeW, cy)
                            drawPath(
                                path = wavePath,
                                color = MupaPalette.LogoCream,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = h * 0.85f,
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                                ),
                            )
                        } else {
                            drawRoundRect(
                                color = MupaPalette.LogoCream,
                                topLeft = Offset(0f, y),
                                size = Size(activeW, h),
                                cornerRadius = radius,
                            )
                        }
                    }

                    if (thumbAlpha > 0.01f) {
                        drawCircle(
                            color = MupaPalette.LogoCream.copy(alpha = thumbAlpha),
                            radius = 6.dp.toPx(),
                            center = Offset(activeW.coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), cy),
                        )
                    }
                },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDurationMs(displayedPosMs),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                color = MupaPalette.LogoCream.copy(alpha = 0.72f),
            )
            TrackDisplayRules.formatDuration(durationMs)?.let { total ->
                Text(
                    text = total,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                    color = MupaPalette.LogoCream.copy(alpha = 0.72f),
                )
            }
        }
    }
}

@Composable
fun TrackArtworkTile(
    track: Track,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
) {
    MupaArtworkBox(
        artworkUrl = track.artworkUrl,
        contentDescription = track.title,
        size = 48.dp,
        iconSize = iconSize,
        modifier = modifier,
    )
}

fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
