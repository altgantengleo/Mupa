package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.UltraDynamicExtractor
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin


internal const val BEAT_COUNT = 7
internal const val BEAT_DURATION_MS = 6_600L

internal val ObsidianCanvas = Color(0xFF0A0A0C)
internal val DotInk = Color(0xFF1A1A20)
internal val EditorialCream = Color(0xFFF4F2EC)
internal val EditorialMuted = Color(0x8CF4F2EC)
internal val PaperBg = Color(0xFFEEECE6)
internal val PaperInk = Color(0xFF17171B)
internal val PaperMuted = Color(0xFF62605A)

internal val EditorialEase = CubicBezierEasing(0.18f, 0f, 0f, 1f)

internal fun easeOutCubic(t: Float): Float {
    val c = 1f - t.coerceIn(0f, 1f)
    return 1f - c * c * c
}

internal fun stagger(progress: Float, index: Int, count: Int, window: Float = 0.52f): Float {
    if (count <= 1) return progress.coerceIn(0f, 1f)
    val start = index * (1f - window) / (count - 1)
    return ((progress - start) / window).coerceIn(0f, 1f)
}

internal fun Modifier.staggeredRise(
    progress: () -> Float,
    index: Int,
    count: Int,
    riseDp: Float = 26f,
    dragX: () -> Float = { 0f },
): Modifier = graphicsLayer {
    val e = easeOutCubic(stagger(progress(), index, count))
    alpha = e
    translationY = (1f - e) * riseDp.dp.toPx()
    translationX = dragX() * (0.28f + index * 0.05f)
}

internal fun Modifier.mupaDotMatrix(
    dotColor: Color = DotInk,
    spacing: Dp = 18.dp,
    radius: Dp = 1.15.dp,
): Modifier = drawWithCache {
    val step = spacing.toPx().roundToInt().coerceAtLeast(6)
    val tile = ImageBitmap(step, step)
    androidx.compose.ui.graphics.Canvas(tile).drawCircle(
        center = Offset(step / 2f, step / 2f),
        radius = radius.toPx(),
        paint = androidx.compose.ui.graphics.Paint().apply {
            color = dotColor
            isAntiAlias = true
        },
    )
    val shaderBrush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    onDrawBehind {
        drawRect(brush = shaderBrush)
    }
}

internal object ZigzagReceiptShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val toothW = with(density) { 18.dp.toPx() }
        val toothH = with(density) { 8.dp.toPx() }
        val teeth = (size.width / toothW).roundToInt().coerceAtLeast(8)
        val step = size.width / teeth
        val path = Path().apply {
            moveTo(0f, toothH)
            for (i in 0 until teeth) {
                lineTo(i * step + step / 2f, 0f)
                lineTo((i + 1) * step, toothH)
            }
            lineTo(size.width, size.height - toothH)
            for (i in teeth downTo 1) {
                lineTo(i * step - step / 2f, size.height)
                lineTo((i - 1) * step, size.height - toothH)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * Mupa Kilas Balik (Wrapped) v3.4 — Editorial Kinetik + Auto-Play Soundtrack + Interaksi Sentuh:
 * - Langsung memutar lagu teratas (#1) sebagai soundtrack pembuka begitu story dibuka!
 * - Geser horizontal (swipe + live parallax) atau ketuk sisi layar untuk navigasi antar-beat, tahan untuk jeda.
 * - Bar hari interaktif di Beat 2, piringan vinyl bisa diputar sentuh di Beat 4, serta efek print struk thermal di Beat 6.
 */
@Composable
fun MupaWrappedStoryDialog(
    stats: ListeningStatsSnapshot,
    displayName: String,
    avatarFile: File?,
    initials: String,
    onPlayTrack: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalMupaHaptics.current
    val scope = rememberCoroutineScope()
    val yearLabel = remember { Calendar.getInstance().get(Calendar.YEAR).toString() }

    var currentBeat by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    var isSharingReceipt by remember { mutableStateOf(false) }
    var receiptTheme by remember { mutableStateOf(WrappedReceiptTheme.THERMAL) }
    val beatBarProgress = remember { Animatable(0f) }
    val beatEnterAnim = remember { Animatable(0f) }
    val dragOffsetX = remember { Animatable(0f) }

    // Soundtrack pembuka: otomatis putar lagu #1 (atau lagu terakhir diputar) begitu Kilas Balik dibuka!
    val soundtrackTrack = remember(stats) {
        stats.topTracks.firstOrNull()?.track ?: stats.recentlyPlayed.firstOrNull()
    }
    var activeSoundtrack by remember(soundtrackTrack) { mutableStateOf(soundtrackTrack) }
    LaunchedEffect(soundtrackTrack?.id) {
        if (soundtrackTrack != null) {
            onPlayTrack(soundtrackTrack)
        }
    }

    // Ekstrak warna editorial asli dari cover lagu/artis #1 lewat OKLab UltraDynamicExtractor
    var extractedAccent by remember { mutableStateOf(MupaPalette.LogoCoral) }
    val heroArtUrl = stats.topTracks.firstOrNull()?.track?.artworkUrl
        ?: stats.topArtists.firstOrNull()?.artworkUrl
    LaunchedEffect(heroArtUrl) {
        if (heroArtUrl.isNullOrBlank()) {
            extractedAccent = MupaPalette.LogoCoral
            return@LaunchedEffect
        }
        val picked = withContext(Dispatchers.IO) {
            runCatching {
                val loader = SingletonImageLoader.get(context)
                val req = ImageRequest.Builder(context)
                    .data(heroArtUrl)
                    .size(160)
                    .allowHardware(false)
                    .build()
                val bmp = loader.execute(req).image?.toBitmap() ?: return@runCatching null
                val pal = UltraDynamicExtractor.extractFromBitmap(bmp)
                if (pal.glowIntensity > 0.08f) pal.glow1 else MupaPalette.LogoCoral
            }.getOrNull()
        }
        if (picked != null) extractedAccent = picked
    }

    val activeAccent by animateColorAsState(
        targetValue = when (currentBeat) {
            0 -> MupaPalette.LogoCoral
            5 -> PaperBg
            else -> extractedAccent
        },
        animationSpec = MupaMotion.standardTween(620),
        label = "wrappedEditorialAccent",
    )

    // v4.6.0 GPU Diet + v8.1.1 Hardening: berhenti total saat paused (0 wakeup/CPU) & lanjut halus tanpa lompat
    var clockNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPaused) {
        if (isPaused) return@LaunchedEffect
        var lastNanos = System.nanoTime()
        while (true) {
            delay(33L)
            val now = System.nanoTime()
            clockNanos += (now - lastNanos).coerceIn(0L, 100_000_000L)
            lastNanos = now
        }
    }

    LaunchedEffect(currentBeat) {
        beatEnterAnim.snapTo(0f)
        beatEnterAnim.animateTo(1f, tween(durationMillis = 820, easing = EditorialEase))
    }

    var lastBeatForBar by remember { mutableIntStateOf(currentBeat) }
    LaunchedEffect(currentBeat, isPaused) {
        if (lastBeatForBar != currentBeat) {
            lastBeatForBar = currentBeat
            beatBarProgress.snapTo(0f)
        }
        if (currentBeat >= BEAT_COUNT - 1) {
            beatBarProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (isPaused) return@LaunchedEffect
        if (beatBarProgress.value >= 0.99f) beatBarProgress.snapTo(0f)
        while (beatBarProgress.value < 1f) {
            val stepMs = 40L
            delay(stepMs)
            val next = (beatBarProgress.value + stepMs.toFloat() / BEAT_DURATION_MS).coerceAtMost(1f)
            beatBarProgress.snapTo(next)
            if (next >= 1f) {
                currentBeat = (currentBeat + 1).coerceAtMost(BEAT_COUNT - 1)
                lastBeatForBar = currentBeat
                beatBarProgress.snapTo(0f)
                break
            }
        }
    }

    fun nextBeat() {
        haptics.tick()
        if (currentBeat < BEAT_COUNT - 1) {
            currentBeat++
            scope.launch { beatBarProgress.snapTo(0f) }
        } else {
            onDismiss()
        }
    }

    fun prevBeat() {
        haptics.tick()
        if (currentBeat > 0) {
            currentBeat--
            scope.launch { beatBarProgress.snapTo(0f) }
        } else {
            scope.launch { beatBarProgress.snapTo(0f) }
        }
    }

    val watermarkWord = remember(currentBeat, stats, yearLabel) {
        when (currentBeat) {
            0 -> yearLabel
            1 -> stats.favoriteWeekdayLabel.uppercase()
            2 -> (stats.topArtists.firstOrNull()?.artistName ?: "ARTIS").uppercase().take(12)
            3 -> (stats.topTracks.firstOrNull()?.track?.title ?: "LAGU").uppercase().take(12)
            4 -> "TOP 05"
            else -> "KOVA"
        }
    }

    val textMeasurer = rememberTextMeasurer()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("wrapped_story_root")
                .background(ObsidianCanvas)
                .mupaDotMatrix()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to activeAccent.copy(alpha = if (currentBeat == 5) 0.08f else 0.22f),
                            0.42f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.45f),
                        ),
                    )
                    val sec = ((clockNanos % 1_000_000_000_000L) / 1_000_000_000.0).toFloat()
                    val layoutResult = textMeasurer.measure(
                        text = watermarkWord,
                        style = TextStyle(
                            fontSize = 112.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-4).sp,
                            color = Color.White.copy(alpha = 0.032f),
                        ),
                        maxLines = 1,
                    )
                    val rowH = layoutResult.size.height * 0.92f
                    val scrollOffset = (sec * 22f) % rowH.coerceAtLeast(1f)
                    var y = -rowH + scrollOffset
                    while (y < size.height + rowH) {
                        drawText(
                            textLayoutResult = layoutResult,
                            topLeft = Offset(x = -12f + dragOffsetX.value * 0.16f, y = y),
                        )
                        y += rowH
                    }
                }
                .pointerInput(currentBeat) {
                    detectHorizontalDragGestures(
                        onDragStart = { isPaused = true },
                        onHorizontalDrag = { _, dragAmount ->
                            scope.launch {
                                val nextX = (dragOffsetX.value + dragAmount).coerceIn(-160f, 160f)
                                dragOffsetX.snapTo(nextX)
                            }
                        },
                        onDragEnd = {
                            isPaused = false
                            val dx = dragOffsetX.value
                            scope.launch {
                                dragOffsetX.animateTo(0f, MupaMotion.spatialFastSpring())
                            }
                            if (dx <= -68f) nextBeat()
                            else if (dx >= 68f) prevBeat()
                        },
                        onDragCancel = {
                            isPaused = false
                            scope.launch { dragOffsetX.animateTo(0f, MupaMotion.spatialFastSpring()) }
                        },
                    )
                }
                .pointerInput(currentBeat) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onLongPress = {
                            // Tahan lama = jeda baca tanpa melompati beat saat jari dilepas
                        },
                        onTap = { pos ->
                            if (pos.x < size.width * 0.30f) prevBeat() else nextBeat()
                        },
                    )
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                // 1. Segmented Progress Hairlines
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (i in 0 until BEAT_COUNT) {
                        val fill = when {
                            i < currentBeat -> 1f
                            i == currentBeat -> beatBarProgress.value
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .testTag("wrapped_beat_progress_$i")
                                .semantics {
                                    progressBarRangeInfo = ProgressBarRangeInfo(fill.coerceIn(0f, 1f), 0f..1f)
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fill.coerceIn(0f, 1f))
                                    .background(EditorialCream),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2. Minimal Monospace Top Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "MUPA BY KOVA // $yearLabel · 0${currentBeat + 1}/0$BEAT_COUNT",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp,
                        ),
                        color = EditorialMuted,
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr(
                                id = "Tutup Kilas Balik",
                                en = "Close Replay",
                                zh = "关闭年度回顾",
                            ),
                            tint = EditorialCream,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // 3. Choreographed Editorial Beat Body (v8.3.0 Silky Spatial Spring directional glide)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    AnimatedContent(
                        targetState = currentBeat,
                        transitionSpec = {
                            val dir = if (targetState >= initialState) 1 else -1
                            (androidx.compose.animation.slideInHorizontally(
                                animationSpec = MupaMotion.spatialDefaultSpring(),
                                initialOffsetX = { (it * 0.08f * dir).toInt() },
                            ) + fadeIn(
                                animationSpec = MupaMotion.effectsDefaultSpring(),
                            )) togetherWith (androidx.compose.animation.slideOutHorizontally(
                                animationSpec = MupaMotion.spatialDefaultSpring(),
                                targetOffsetX = { (-it * 0.05f * dir).toInt() },
                            ) + fadeOut(
                                animationSpec = MupaMotion.effectsFastSpring(),
                            ))
                        },
                        label = "wrappedEditorialBeat",
                    ) { beat ->
                        val p = { beatEnterAnim.value }
                        val dx = { dragOffsetX.value }
                        when (beat) {
                            0 -> BeatOpeningEditorial(
                                stats = stats,
                                displayName = displayName,
                                avatarFile = avatarFile,
                                initials = initials,
                                accent = activeAccent,
                                enterProgress = p,
                                dragX = dx,
                            )
                            1 -> BeatTimeRhythmEditorial(
                                stats = stats,
                                accent = activeAccent,
                                enterProgress = p,
                                dragX = dx,
                            )
                            2 -> BeatTopArtistsEditorial(
                                stats = stats,
                                accent = activeAccent,
                                enterProgress = p,
                                dragX = dx,
                            )
                            3 -> BeatHeroTrackVinylEditorial(
                                stats = stats,
                                accent = activeAccent,
                                enterProgress = p,
                                dragX = dx,
                                clockNanosProvider = { clockNanos },
                                onPlayTrack = { t ->
                                    activeSoundtrack = t
                                    onPlayTrack(t)
                                },
                            )
                            4 -> BeatTopTracksAndObsessionEditorial(
                                stats = stats,
                                accent = activeAccent,
                                enterProgress = p,
                                dragX = dx,
                                onPlayTrack = { t ->
                                    activeSoundtrack = t
                                    onPlayTrack(t)
                                    Toast.makeText(context, "Memutar ${t.title}", Toast.LENGTH_SHORT).show()
                                },
                            )
                            5 -> BeatTasteDnaEditorial(
                                stats = stats,
                                accent = activeAccent,
                                enterProgress = p,
                                dragX = dx,
                            )
                            else -> BeatThermalReceiptEditorial(
                                stats = stats,
                                displayName = displayName,
                                yearLabel = yearLabel,
                                theme = receiptTheme,
                                onSelectTheme = { receiptTheme = it },
                                enterProgress = p,
                                isSharing = isSharingReceipt,
                                onPlayTop5 = stats.topTracks.firstOrNull()?.track?.let { top1 ->
                                    {
                                        haptics.confirm()
                                        activeSoundtrack = top1
                                        onPlayTrack(top1)
                                    }
                                },
                                onShareReceipt = {
                                    if (!isSharingReceipt) {
                                        isSharingReceipt = true
                                        scope.launch {
                                            val ok = shareThermalReceiptPng(
                                                context = context,
                                                stats = stats,
                                                displayName = displayName,
                                                yearLabel = yearLabel,
                                                theme = receiptTheme,
                                            )
                                            isSharingReceipt = false
                                            if (!ok) {
                                                Toast.makeText(context, "Gagal menyiapkan struk PNG", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                // 4. Live Soundtrack Strip Soft Glass borderless di bagian bawah
                val playingTrack = activeSoundtrack
                if (playingTrack != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.Pill)
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // 3-bar equalizer minimalis berbasis clockNanos (0 rekomposisi)
                        Canvas(modifier = Modifier.size(width = 14.dp, height = 12.dp)) {
                            val t = ((clockNanos % 1_000_000_000_000L) / 1_000_000_000.0).toFloat()
                            val barW = size.width / 5f
                            for (i in 0..2) {
                                val wave = (0.35f + 0.65f * abs(sin(t * (4.2f + i * 1.1f) + i * 1.3f)))
                                val h = size.height * wave
                                drawLine(
                                    color = activeAccent,
                                    start = Offset(x = barW * (i * 2 + 0.5f), y = size.height),
                                    end = Offset(x = barW * (i * 2 + 0.5f), y = size.height - h),
                                    strokeWidth = barW,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        Text(
                            text = "${playingTrack.title} — ${playingTrack.artistName}",
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                            ),
                            color = EditorialCream.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MupaOdometerNumber(
    targetNumber: Int,
    style: TextStyle,
    color: Color,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val value = (targetNumber * easeOutCubic(progress())).roundToInt()
    Text(
        text = value.toString(),
        style = style.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
        color = color,
        modifier = modifier,
    )
}

