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

private const val BEAT_COUNT = 7
private const val BEAT_DURATION_MS = 6_600L

private val ObsidianCanvas = Color(0xFF0A0A0C)
private val DotInk = Color(0xFF1A1A20)
private val EditorialCream = Color(0xFFF4F2EC)
private val EditorialMuted = Color(0x8CF4F2EC)
private val PaperBg = Color(0xFFEEECE6)
private val PaperInk = Color(0xFF17171B)
private val PaperMuted = Color(0xFF62605A)

private val EditorialEase = CubicBezierEasing(0.18f, 0f, 0f, 1f)

private fun easeOutCubic(t: Float): Float {
    val c = 1f - t.coerceIn(0f, 1f)
    return 1f - c * c * c
}

private fun stagger(progress: Float, index: Int, count: Int, window: Float = 0.52f): Float {
    if (count <= 1) return progress.coerceIn(0f, 1f)
    val start = index * (1f - window) / (count - 1)
    return ((progress - start) / window).coerceIn(0f, 1f)
}

private fun Modifier.staggeredRise(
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

private fun Modifier.mupaDotMatrix(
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

private object ZigzagReceiptShape : Shape {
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

    // v4.6.0 GPU Diet: throttle clock ke ~30 fps (hemat 4x GPU fill-rate di layar 120 Hz, vinyl & EQ tetap mulus!)
    var clockNanos by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(isPaused) {
        while (true) {
            if (!isPaused) {
                clockNanos = System.nanoTime()
                delay(33L)
            } else {
                delay(80L)
            }
        }
    }

    LaunchedEffect(currentBeat) {
        beatEnterAnim.snapTo(0f)
        beatEnterAnim.animateTo(1f, tween(durationMillis = 820, easing = EditorialEase))
    }

    LaunchedEffect(currentBeat, isPaused) {
        if (currentBeat >= BEAT_COUNT - 1) {
            beatBarProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (beatBarProgress.value >= 0.99f) beatBarProgress.snapTo(0f)
        while (!isPaused && beatBarProgress.value < 1f) {
            val stepMs = 40L
            delay(stepMs)
            val next = (beatBarProgress.value + stepMs.toFloat() / BEAT_DURATION_MS).coerceAtMost(1f)
            beatBarProgress.snapTo(next)
            if (next >= 1f) {
                currentBeat = (currentBeat + 1).coerceAtMost(BEAT_COUNT - 1)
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
                                dragOffsetX.animateTo(0f, tween(220, easing = EditorialEase))
                            }
                            if (dx <= -68f) nextBeat()
                            else if (dx >= 68f) prevBeat()
                        },
                        onDragCancel = {
                            isPaused = false
                            scope.launch { dragOffsetX.animateTo(0f, tween(180)) }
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
                                .background(Color.White.copy(alpha = 0.16f)),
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
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup Kilas Balik",
                            tint = EditorialCream,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // 3. Choreographed Editorial Beat Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    AnimatedContent(
                        targetState = currentBeat,
                        transitionSpec = {
                            fadeIn(tween(240)) togetherWith fadeOut(tween(180))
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

                // 4. Live Soundtrack Strip di bagian bawah (menampilkan lagu pembuka yang sedang diputar)
                val playingTrack = activeSoundtrack
                if (playingTrack != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.Pill)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.10f), MupaRadii.Pill)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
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
private fun MupaOdometerNumber(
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

@Composable
private fun BeatOpeningEditorial(
    stats: ListeningStatsSnapshot,
    displayName: String,
    avatarFile: File?,
    initials: String,
    accent: Color,
    enterProgress: () -> Float,
    dragX: () -> Float,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .staggeredRise(enterProgress, 0, 4, riseDp = 18f, dragX = dragX)
                .clip(CircleShape)
                .background(MupaPalette.Surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (avatarFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(avatarFile).size(256).crossfade(140).build(),
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                    color = EditorialCream,
                )
            }
        }

        Text(
            text = "Hai, ${displayName.ifBlank { "Pendengar" }}.\nIni catatan musikmu.",
            style = TextStyle(
                fontSize = 34.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.2).sp,
            ),
            color = EditorialCream,
            modifier = Modifier.staggeredRise(enterProgress, 1, 4, dragX = dragX),
        )

        Column(
            modifier = Modifier.staggeredRise(enterProgress, 2, 4, dragX = dragX),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                MupaOdometerNumber(
                    targetNumber = if (stats.totalMinutes > 0) stats.totalMinutes else stats.totalPlays,
                    style = TextStyle(
                        fontSize = 72.sp,
                        lineHeight = 72.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-3).sp,
                    ),
                    color = accent,
                    progress = enterProgress,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (stats.totalMinutes > 0) "menit." else "putar.",
                    style = TextStyle(
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1).sp,
                    ),
                    color = EditorialCream,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
        }

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.14f),
            modifier = Modifier.staggeredRise(enterProgress, 3, 4, riseDp = 12f, dragX = dragX),
        )

        Text(
            text = if (stats.totalPlays > 0) {
                "${stats.totalPlays} SESI PUTAR  ·  ${stats.uniqueTrackCount} JUDUL  ·  ${stats.uniqueArtistCount} ARTIS"
            } else {
                "BELUM ADA RIWAYAT · PUTAR LAGU UNTUK MULAI MEREKAM"
            },
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                letterSpacing = 0.8.sp,
                fontFeatureSettings = TABULAR_NUMS_FEATURE,
            ),
            color = EditorialMuted,
            modifier = Modifier.staggeredRise(enterProgress, 3, 4, dragX = dragX),
        )
    }
}

@Composable
private fun BeatTimeRhythmEditorial(
    stats: ListeningStatsSnapshot,
    accent: Color,
    enterProgress: () -> Float,
    dragX: () -> Float,
) {
    val haptics = LocalMupaHaptics.current
    val peakHourText = String.format("%02d:00", stats.peakHour)
    val dayShort = remember { listOf("SEN", "SEL", "RAB", "KAM", "JUM", "SAB", "MIN") }
    val dayFull = remember { listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu") }
    val maxDay = (stats.weekdayMinutes.maxOrNull() ?: 1).coerceAtLeast(1)
    val peakDayIdx = stats.weekdayMinutes.indices.maxByOrNull { stats.weekdayMinutes[it] } ?: 5
    var inspectedDayIdx by remember { mutableIntStateOf(peakDayIdx) }
    val maxHour = (stats.hourlyMinutes.maxOrNull() ?: 1).coerceAtLeast(1)

    val inspectedMinutes = stats.weekdayMinutes.getOrElse(inspectedDayIdx) { 0 }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            modifier = Modifier.staggeredRise(enterProgress, 0, 4, dragX = dragX),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "WAKTU PALING AKTIF · KETUK BAR HARI",
                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.3.sp),
                color = EditorialMuted,
            )
            Text(
                text = "${dayFull[inspectedDayIdx]},\n${if (inspectedDayIdx == peakDayIdx) "sekitar jam $peakHourText." else "$inspectedMinutes menit."}",
                style = TextStyle(
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.3).sp,
                ),
                color = EditorialCream,
            )
        }

        // Bar 7-hari interaktif (ketuk bar mana pun untuk highlight & cek menit!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .staggeredRise(enterProgress, 1, 4, dragX = dragX),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            dayShort.forEachIndexed { idx, label ->
                val mins = stats.weekdayMinutes.getOrElse(idx) { 0 }
                val targetFrac = ((mins.toFloat() / maxDay.toFloat()).coerceIn(0.08f, 1f)) * easeOutCubic(enterProgress())
                val isSelected = idx == inspectedDayIdx
                val barScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.0f else 0.82f,
                    animationSpec = MupaMotion.emphasizedTween(200),
                    label = "dayBarScale_$idx",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptics.tick()
                            inspectedDayIdx = idx
                        }
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f * barScale)
                                .fillMaxHeight(targetFrac)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(
                                    when {
                                        isSelected -> accent
                                        idx == peakDayIdx && mins > 0 -> EditorialCream.copy(alpha = 0.55f)
                                        else -> Color.White.copy(alpha = 0.22f)
                                    },
                                ),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = label,
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = if (isSelected) accent else EditorialMuted,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredRise(enterProgress, 2, 4, dragX = dragX),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
            ) {
                val p = easeOutCubic(enterProgress())
                val stepX = size.width / 24f
                for (h in 0 until 24) {
                    val v = stats.hourlyMinutes.getOrElse(h) { 0 }.toFloat()
                    val ratio = (v / maxHour.toFloat()).coerceIn(0.10f, 1f) * p
                    val x = h * stepX + stepX / 2f
                    val isPeak = h == stats.peakHour && v > 0f
                    drawLine(
                        color = if (isPeak) accent else Color.White.copy(alpha = if (v > 0f) 0.45f else 0.14f),
                        start = Offset(x, size.height),
                        end = Offset(x, size.height * (1f - ratio)),
                        strokeWidth = if (isPeak) 6f else 3f,
                        cap = StrokeCap.Round,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach { tick ->
                    Text(
                        text = tick,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                        color = EditorialMuted,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredRise(enterProgress, 3, 4, dragX = dragX),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "STREAK TERPANJANG",
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp),
                    color = EditorialMuted,
                )
                Text(
                    text = "${stats.longestStreakDays} hari berturut-turut",
                    style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = EditorialCream,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "DOMINAN",
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp),
                    color = EditorialMuted,
                )
                Text(
                    text = stats.dominantTimeOfDay,
                    style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = accent,
                )
            }
        }
    }
}

@Composable
private fun BeatTopArtistsEditorial(
    stats: ListeningStatsSnapshot,
    accent: Color,
    enterProgress: () -> Float,
    dragX: () -> Float,
) {
    val context = LocalContext.current
    val top = stats.topArtists.firstOrNull()
    val totalPlays = stats.totalPlays.coerceAtLeast(1)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = "ARTIS TERATAS",
            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 1.4.sp),
            color = EditorialMuted,
            modifier = Modifier.staggeredRise(enterProgress, 0, 5, dragX = dragX),
        )

        if (top != null) {
            val pct = ((top.playCount.toFloat() / totalPlays) * 100f).roundToInt().coerceIn(1, 100)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredRise(enterProgress, 1, 5, dragX = dragX),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .background(MupaPalette.Surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!top.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(top.artworkUrl).size(360).crossfade(160).build(),
                            contentDescription = top.artistName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = EditorialCream, modifier = Modifier.size(44.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "#01",
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = accent,
                    )
                    Text(
                        text = top.artistName,
                        style = TextStyle(
                            fontSize = 30.sp,
                            lineHeight = 33.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-1).sp,
                        ),
                        color = EditorialCream,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${top.playCount}× putar · $pct% dari seluruh waktumu",
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        color = EditorialMuted,
                    )
                }
            }

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.staggeredRise(enterProgress, 2, 5, riseDp = 8f, dragX = dragX),
            )

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                stats.topArtists.drop(1).take(4).forEachIndexed { i, artist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .staggeredRise(enterProgress, (i + 2).coerceAtMost(4), 5, riseDp = 16f, dragX = dragX),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "0${i + 2}",
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                ),
                                color = EditorialMuted,
                            )
                            Text(
                                text = artist.artistName,
                                style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
                                color = EditorialCream,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${artist.playCount}×",
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                            ),
                            color = EditorialMuted,
                        )
                    }
                }
            }
        } else {
            Text(
                text = "Putar beberapa lagu dulu supaya daftar artis teratasmu muncul di sini.",
                style = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
                color = EditorialCream,
            )
        }
    }
}

@Composable
private fun BeatHeroTrackVinylEditorial(
    stats: ListeningStatsSnapshot,
    accent: Color,
    enterProgress: () -> Float,
    dragX: () -> Float,
    clockNanosProvider: () -> Long,
    onPlayTrack: (Track) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalMupaHaptics.current
    val scope = rememberCoroutineScope()
    val hero = stats.topTracks.firstOrNull()
    val interactiveSpin = remember { Animatable(0f) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Text(
            text = "LAGU #1 · KETUK PIRINGAN UNTUK PUTAR",
            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.3.sp),
            color = EditorialMuted,
            modifier = Modifier.staggeredRise(enterProgress, 0, 4, dragX = dragX),
        )

        if (hero != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp)
                    .staggeredRise(enterProgress, 1, 4, riseDp = 22f, dragX = dragX)
                    .clickable {
                        haptics.confirm()
                        onPlayTrack(hero.track)
                        scope.launch {
                            interactiveSpin.animateTo(
                                targetValue = interactiveSpin.value + 360f,
                                animationSpec = tween(720, easing = EditorialEase),
                            )
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                // Piringan vinyl terus berputar pelan (33 RPM feel) + bonus putaran interaktif saat diketuk!
                Canvas(
                    modifier = Modifier
                        .size(196.dp)
                        .graphicsLayer {
                            val slide = easeOutCubic(stagger(enterProgress(), 1, 3, window = 0.65f))
                            val sec = ((clockNanosProvider() % 1_000_000_000_000L) / 1_000_000_000.0).toFloat()
                            translationX = 96.dp.toPx() * slide + 10.dp.toPx()
                            rotationZ = sec * 26f + interactiveSpin.value
                        },
                ) {
                    val r = size.minDimension / 2f
                    val c = Offset(r, r)
                    drawCircle(color = Color(0xFF141418), radius = r, center = c)
                    drawCircle(color = Color.White.copy(alpha = 0.09f), radius = r * 0.84f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
                    drawCircle(color = Color.White.copy(alpha = 0.06f), radius = r * 0.66f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f))
                    // Refleksi cahaya vinyl agar rotasi terlihat nyata!
                    drawLine(
                        color = Color.White.copy(alpha = 0.14f),
                        start = Offset(c.x - r * 0.72f, c.y - r * 0.45f),
                        end = Offset(c.x - r * 0.32f, c.y - r * 0.20f),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(color = accent, radius = r * 0.34f, center = c)
                    drawCircle(color = ObsidianCanvas, radius = r * 0.09f, center = c)
                }

                Box(
                    modifier = Modifier
                        .size(204.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MupaPalette.Surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!hero.track.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(hero.track.artworkUrl).size(512).crossfade(160).build(),
                            contentDescription = hero.track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = EditorialCream, modifier = Modifier.size(64.dp))
                    }
                }
            }

            Column(
                modifier = Modifier.staggeredRise(enterProgress, 2, 4, dragX = dragX),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = hero.track.title,
                    style = TextStyle(
                        fontSize = 32.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-1.1).sp,
                    ),
                    color = EditorialCream,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = hero.track.artistName,
                    style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium),
                    color = EditorialMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredRise(enterProgress, 3, 4, dragX = dragX),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    MupaOdometerNumber(
                        targetNumber = hero.playCount,
                        style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp),
                        color = accent,
                        progress = enterProgress,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "kali diputar",
                        style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
                        color = EditorialMuted,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(MupaRadii.Pill)
                        .background(EditorialCream)
                        .clickable {
                            haptics.tick()
                            onPlayTrack(hero.track)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ObsidianCanvas, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Putar Ulang",
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        color = ObsidianCanvas,
                    )
                }
            }
        } else {
            Text(
                text = "Belum ada lagu teratas — putar lagu favoritmu dulu.",
                style = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
                color = EditorialCream,
            )
        }
    }
}

@Composable
private fun BeatTopTracksAndObsessionEditorial(
    stats: ListeningStatsSnapshot,
    accent: Color,
    enterProgress: () -> Float,
    dragX: () -> Float,
    onPlayTrack: (Track) -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = "TOP 05 LAGU · KETUK UNTUK PUTAR",
            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.3.sp),
            color = EditorialMuted,
            modifier = Modifier.staggeredRise(enterProgress, 0, 6, dragX = dragX),
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            stats.topTracks.take(5).forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredRise(enterProgress, (idx + 1).coerceAtMost(5), 6, riseDp = 16f, dragX = dragX)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onPlayTrack(item.track) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "0${idx + 1}",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = if (idx == 0) accent else EditorialMuted,
                        modifier = Modifier.width(24.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MupaPalette.Surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!item.track.artworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(item.track.artworkUrl).size(160).crossfade(140).build(),
                                contentDescription = item.track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = EditorialMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.track.title,
                            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
                            color = EditorialCream,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.track.artistName,
                            style = TextStyle(fontSize = 13.sp),
                            color = EditorialMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "${item.playCount}×",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = if (idx == 0) accent else EditorialMuted,
                    )
                }
            }
        }

        val obs = stats.obsessionTrack
        if (obs != null && stats.obsessionSingleDayPlays >= 2) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
            Column(
                modifier = Modifier.staggeredRise(enterProgress, 5, 6, dragX = dragX),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "REKOR DALAM SATU HARI",
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.2.sp),
                    color = accent,
                )
                Text(
                    text = "\"${obs.track.title}\" pernah kamu putar ${stats.obsessionSingleDayPlays}× dalam sehari.",
                    style = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                    color = EditorialCream,
                )
            }
        }
    }
}

@Composable
private fun BeatTasteDnaEditorial(
    stats: ListeningStatsSnapshot,
    accent: Color,
    enterProgress: () -> Float,
    dragX: () -> Float,
) {
    val taste = stats.tasteProfile
    val genres = taste.topGenres.take(4)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "DNA SELERA · ON-DEVICE",
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp,
            ),
            color = accent,
            modifier = Modifier.staggeredRise(enterProgress, 0, 5, dragX = dragX),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = taste.tasteSignature,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Black,
                lineHeight = 34.sp,
                letterSpacing = (-0.6).sp,
            ),
            color = EditorialCream,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.staggeredRise(enterProgress, 1, 5, dragX = dragX),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (taste.prefersSlowedOrSpedUp) {
                "Mupa mendeteksi kamu gemar eksplorasi versi Slowed / Sped Up / Varian EP."
            } else {
                "Dihitung langsung di perangkatmu dari durasi dengar, repeat, dan skip cepat."
            },
            style = MaterialTheme.typography.bodySmall,
            color = EditorialMuted,
            modifier = Modifier.staggeredRise(enterProgress, 1, 5, dragX = dragX),
        )

        Spacer(modifier = Modifier.height(22.dp))

        // Top 4 Genre / Scene editorial bars
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredRise(enterProgress, 2, 5, dragX = dragX),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (genres.isEmpty()) {
                Text(
                    text = "Putar lebih banyak lagu agar Mupa memetakan DNA genre kamu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EditorialMuted,
                )
            } else {
                genres.forEachIndexed { idx, g ->
                    val frac = (g.percentage / 100f).coerceIn(0.06f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "0${idx + 1}",
                                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                    color = if (idx == 0) accent else EditorialMuted,
                                )
                                Text(
                                    text = "${g.scene.label}  ${g.scene.tag}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = EditorialCream,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${g.percentage}%",
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                ),
                                color = if (idx == 0) accent else EditorialCream.copy(alpha = 0.85f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(MupaRadii.Pill)
                                .background(Color.White.copy(alpha = 0.08f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac)
                                    .clip(MupaRadii.Pill)
                                    .background(if (idx == 0) accent else EditorialCream.copy(alpha = 0.48f)),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
        Spacer(modifier = Modifier.height(16.dp))

        // Editorial Spectrum: Energi & Suasana
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredRise(enterProgress, 3, 5, dragX = dragX),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EditorialSpectrumRow(
                leftLabel = "TENANG",
                rightLabel = "ADRENALIN",
                valuePct = taste.energyScore,
                accent = accent,
            )
            EditorialSpectrumRow(
                leftLabel = "MELANKOLIS",
                rightLabel = "EUFORIA",
                valuePct = taste.moodValence,
                accent = EditorialCream,
            )
        }
    }
}

@Composable
private fun EditorialSpectrumRow(
    leftLabel: String,
    rightLabel: String,
    valuePct: Int,
    accent: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = leftLabel,
                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp),
                color = EditorialMuted,
            )
            Text(
                text = "$valuePct%",
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                ),
                color = EditorialCream,
            )
            Text(
                text = rightLabel,
                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp),
                color = EditorialMuted,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(MupaRadii.Pill)
                .background(Color.White.copy(alpha = 0.10f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth((valuePct / 100f).coerceIn(0.05f, 1f))
                    .clip(MupaRadii.Pill)
                    .background(accent),
            )
        }
    }
}

private enum class WrappedReceiptTheme(
    val label: String,
    val paperColor: Color,
    val inkColor: Color,
    val mutedColor: Color,
    val paperArgb: Int,
    val inkArgb: Int,
    val mutedArgb: Int,
    val canvasArgb: Int,
    val dotArgb: Int,
) {
    THERMAL(
        label = "Thermal",
        paperColor = Color(0xFFEEECE6),
        inkColor = Color(0xFF17171B),
        mutedColor = Color(0xFF62605A),
        paperArgb = 0xFFEEECE6.toInt(),
        inkArgb = 0xFF17171B.toInt(),
        mutedArgb = 0xFF62605A.toInt(),
        canvasArgb = 0xFF0A0A0C.toInt(),
        dotArgb = 0xFF1A1A20.toInt(),
    ),
    OBSIDIAN(
        label = "Obsidian",
        paperColor = Color(0xFF121216),
        inkColor = Color(0xFFF6F2EA),
        mutedColor = Color(0xFFA1A1AA),
        paperArgb = 0xFF121216.toInt(),
        inkArgb = 0xFFF6F2EA.toInt(),
        mutedArgb = 0xFFA1A1AA.toInt(),
        canvasArgb = 0xFF050507.toInt(),
        dotArgb = 0xFF22222A.toInt(),
    ),
    EDITORIAL(
        label = "Krem",
        paperColor = Color(0xFFF6EFE4),
        inkColor = Color(0xFF261E18),
        mutedColor = Color(0xFF7C6D5E),
        paperArgb = 0xFFF6EFE4.toInt(),
        inkArgb = 0xFF261E18.toInt(),
        mutedArgb = 0xFF7C6D5E.toInt(),
        canvasArgb = 0xFF16110E.toInt(),
        dotArgb = 0xFF2A211B.toInt(),
    ),
}

@Composable
private fun BeatThermalReceiptEditorial(
    stats: ListeningStatsSnapshot,
    displayName: String,
    yearLabel: String,
    theme: WrappedReceiptTheme,
    onSelectTheme: (WrappedReceiptTheme) -> Unit,
    enterProgress: () -> Float,
    isSharing: Boolean,
    onPlayTop5: (() -> Unit)?,
    onShareReceipt: () -> Unit,
) {
    val peakHourText = String.format("%02d:00", stats.peakHour)
    val receiptMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = theme.inkColor,
        fontFeatureSettings = TABULAR_NUMS_FEATURE,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Pemilih 3 Tema Struk Editorial (Thermal / Obsidian / Krem)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WrappedReceiptTheme.entries.forEach { option ->
                val selected = option == theme
                Box(
                    modifier = Modifier
                        .clip(MupaRadii.Pill)
                        .background(if (selected) EditorialCream else Color.White.copy(alpha = 0.08f))
                        .border(
                            1.dp,
                            if (selected) EditorialCream else Color.White.copy(alpha = 0.14f),
                            MupaRadii.Pill,
                        )
                        .clickable { onSelectTheme(option) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = option.label,
                        style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        color = if (selected) ObsidianCanvas else EditorialCream.copy(alpha = 0.82f),
                    )
                }
            }
        }

        // Efek thermal printer: kertas dicetak turun secara halus + meluncur ke tempatnya
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val reveal = easeOutCubic(enterProgress())
                    clipRect(top = 0f, bottom = size.height * reveal.coerceIn(0.02f, 1f)) {
                        this@drawWithContent.drawContent()
                    }
                }
                .graphicsLayer {
                    val e = easeOutCubic(enterProgress())
                    translationY = (1f - e) * 44.dp.toPx()
                }
                .clip(ZigzagReceiptShape)
                .background(theme.paperColor)
                .padding(horizontal = 20.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "MUPA AUDIO RECEIPT",
                    style = receiptMono.copy(fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp),
                )
                Text(
                    text = "ORDER #$yearLabel-${stats.totalPlays.toString().padStart(4, '0')} · ${displayName.ifBlank { "GUEST" }.uppercase().take(18)}",
                    style = receiptMono.copy(fontSize = 11.sp, color = theme.mutedColor),
                )
            }

            ReceiptDashedLine(color = theme.mutedColor.copy(alpha = 0.45f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("QTY  ITEM", style = receiptMono.copy(fontSize = 11.sp, color = theme.mutedColor, fontWeight = FontWeight.Bold))
                Text("PLAYS", style = receiptMono.copy(fontSize = 11.sp, color = theme.mutedColor, fontWeight = FontWeight.Bold))
            }

            if (stats.topTracks.isEmpty()) {
                Text("01   BELUM ADA DATA LAGU", style = receiptMono)
            } else {
                stats.topTracks.take(5).forEachIndexed { idx, t ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "0${idx + 1}   ${t.track.title.uppercase()}",
                                style = receiptMono.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "     ${t.track.artistName}",
                                style = receiptMono.copy(fontSize = 11.sp, color = theme.mutedColor),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${t.playCount}x",
                            style = receiptMono.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }

            ReceiptDashedLine(color = theme.mutedColor.copy(alpha = 0.45f))

            ReceiptKeyValRow("TOTAL TIME", "${stats.totalMinutes} MIN", receiptMono)
            ReceiptKeyValRow("TOP ARTIST", (stats.topArtists.firstOrNull()?.artistName ?: "-").uppercase().take(18), receiptMono)
            ReceiptKeyValRow(
                "TOP SCENE",
                (stats.tasteProfile.topGenres.firstOrNull()?.let { "${it.scene.tag} ${it.percentage}%" } ?: "#MUPA").uppercase(),
                receiptMono,
            )
            ReceiptKeyValRow("PEAK TIME", "${stats.favoriteWeekdayLabel.uppercase()} $peakHourText", receiptMono)
            ReceiptKeyValRow("STREAK", "${stats.longestStreakDays} DAYS", receiptMono)

            ReceiptDashedLine(color = theme.mutedColor.copy(alpha = 0.45f))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(horizontal = 12.dp),
            ) {
                var seed = (stats.totalPlays * 7919 + stats.totalMinutes * 104729 + 0x4D555041)
                var x = 0f
                while (x < size.width) {
                    seed = seed * 1664525 + 1013904223
                    val barW = ((seed ushr 24) % 4 + 1) * 2.2f
                    val gapW = ((seed ushr 16) % 3 + 1) * 2.0f
                    if (x + barW <= size.width) {
                        drawRect(color = theme.inkColor, topLeft = Offset(x, 0f), size = Size(barW, size.height))
                    }
                    x += barW + gapW
                }
            }

            Text(
                text = "THANK YOU FOR LISTENING · MUPA BY KOVA",
                style = receiptMono.copy(fontSize = 10.sp, color = theme.mutedColor, letterSpacing = 1.sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MupaRadii.Pill)
                .background(EditorialCream)
                .clickable(enabled = !isSharing, onClick = onShareReceipt)
                .padding(horizontal = 20.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, tint = ObsidianCanvas, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isSharing) "Menyiapkan Struk PNG..." else "Bagikan Struk ${theme.label} (PNG)",
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = ObsidianCanvas,
            )
        }

        if (onPlayTop5 != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Pill)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), MupaRadii.Pill)
                    .clickable(onClick = onPlayTop5)
                    .padding(horizontal = 20.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = EditorialCream, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Putar Top 5 Saya",
                    style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                    color = EditorialCream,
                )
            }
        }
    }
}

@Composable
private fun ReceiptDashedLine(color: Color = PaperMuted.copy(alpha = 0.45f)) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        var x = 0f
        while (x < size.width) {
            drawLine(
                color = color,
                start = Offset(x, 0f),
                end = Offset((x + 8f).coerceAtMost(size.width), 0f),
                strokeWidth = 2f,
            )
            x += 14f
        }
    }
}

@Composable
private fun ReceiptKeyValRow(key: String, value: String, style: TextStyle) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = key, style = style.copy(color = PaperMuted))
        Text(text = value, style = style.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
fun MupaWrappedBannerCard(
    stats: ListeningStatsSnapshot,
    onOpenWrapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val year = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val shape = MupaRadii.Card

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF131317))
            .mupaDotMatrix(dotColor = Color(0xFF22222A), spacing = 14.dp, radius = 1.dp)
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onOpenWrapped)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "KILAS BALIK · $year",
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                ),
                color = MupaPalette.LogoCoral,
            )
            Text(
                text = "Struk & Rekap Musikmu",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = EditorialCream,
            )
            Text(
                text = if (stats.totalPlays > 0) {
                    "${stats.totalMinutes} menit · ${stats.topArtists.firstOrNull()?.artistName ?: "${stats.totalPlays} putar"}"
                } else {
                    "Riwayat lokal, top lagu, ritme jam & struk audio"
                },
                style = MaterialTheme.typography.bodySmall,
                color = EditorialMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MupaPalette.LogoCoral),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowForward,
                contentDescription = "Buka Kilas Balik",
                tint = MupaPalette.LogoCharcoal,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

private suspend fun shareThermalReceiptPng(
    context: Context,
    stats: ListeningStatsSnapshot,
    displayName: String,
    yearLabel: String,
    theme: WrappedReceiptTheme = WrappedReceiptTheme.THERMAL,
): Boolean = runCatching {
    val file = withContext(Dispatchers.Default) {
        val w = 1080
        val h = 1720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)

        canvas.drawColor(theme.canvasArgb)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.dotArgb }
        var gx = 24f
        while (gx < w) {
            var gy = 24f
            while (gy < h) {
                canvas.drawCircle(gx, gy, 2.2f, dotPaint)
                gy += 36f
            }
            gx += 36f
        }

        val left = 100f
        val right = w - 100f
        val top = 110f
        val bottom = h - 110f
        val teeth = 20
        val step = (right - left) / teeth
        val toothH = 22f
        val paperPath = AndroidPath().apply {
            moveTo(left, top + toothH)
            for (i in 0 until teeth) {
                lineTo(left + i * step + step / 2f, top)
                lineTo(left + (i + 1) * step, top + toothH)
            }
            lineTo(right, bottom - toothH)
            for (i in teeth downTo 1) {
                lineTo(left + i * step - step / 2f, bottom)
                lineTo(left + (i - 1) * step, bottom - toothH)
            }
            close()
        }
        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.paperArgb }
        canvas.drawPath(paperPath, paperPaint)

        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val monoReg = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.inkArgb
            textSize = 44f
            typeface = monoBold
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedArgb
            textSize = 27f
            typeface = monoReg
            textAlign = Paint.Align.CENTER
        }
        val rowBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.inkArgb
            textSize = 31f
            typeface = monoBold
        }
        val rowMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedArgb
            textSize = 26f
            typeface = monoReg
        }
        val rowRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.inkArgb
            textSize = 31f
            typeface = monoBold
            textAlign = Paint.Align.RIGHT
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (theme.mutedArgb and 0x00FFFFFF) or 0x88000000.toInt()
            strokeWidth = 3f
        }

        val cx = w / 2f
        val xL = left + 64f
        val xR = right - 64f

        fun drawDash(y: Float) {
            var dx = xL
            while (dx < xR) {
                canvas.drawLine(dx, y, (dx + 16f).coerceAtMost(xR), y, dashPaint)
                dx += 26f
            }
        }

        canvas.drawText("MUPA AUDIO RECEIPT", cx, top + 118f, headerPaint)
        canvas.drawText(
            "ORDER #$yearLabel-${stats.totalPlays.toString().padStart(4, '0')} · ${displayName.ifBlank { "GUEST" }.uppercase().take(18)}",
            cx,
            top + 166f,
            subPaint,
        )
        drawDash(top + 210f)

        var y = top + 276f
        if (stats.topTracks.isEmpty()) {
            canvas.drawText("01  BELUM ADA DATA LAGU", xL, y, rowBold)
        } else {
            stats.topTracks.take(5).forEachIndexed { idx, t ->
                canvas.drawText("0${idx + 1}  ${t.track.title.uppercase().take(22)}", xL, y, rowBold)
                canvas.drawText("${t.playCount}x", xR, y, rowRight)
                canvas.drawText("    ${t.track.artistName.take(28)}", xL, y + 36f, rowMuted)
                y += 108f
            }
        }

        val summaryTop = (y + 36f).coerceAtLeast(top + 860f)
        drawDash(summaryTop)
        val peakHourText = String.format("%02d:00", stats.peakHour)
        val rows = listOf(
            "TOTAL TIME" to "${stats.totalMinutes} MIN",
            "TOTAL PLAYS" to "${stats.totalPlays}x",
            "TOP ARTIST" to (stats.topArtists.firstOrNull()?.artistName ?: "-").uppercase().take(18),
            "TOP SCENE" to (stats.tasteProfile.topGenres.firstOrNull()?.let { "${it.scene.tag} ${it.percentage}%" } ?: "#MUPA").uppercase(),
            "PEAK TIME" to "${stats.favoriteWeekdayLabel.uppercase()} $peakHourText",
            "STREAK" to "${stats.longestStreakDays} DAYS",
        )
        var sy = summaryTop + 56f
        rows.forEach { (k, v) ->
            canvas.drawText(k, xL, sy, rowMuted)
            canvas.drawText(v, xR, sy, rowRight)
            sy += 52f
        }

        drawDash(sy + 14f)

        val barTop = sy + 54f
        val barH = 104f
        val barPaint = Paint().apply { color = theme.inkArgb }
        var seed = (stats.totalPlays * 7919 + stats.totalMinutes * 104729 + 0x4D555041)
        var bx = xL + 16f
        while (bx < xR - 16f) {
            seed = seed * 1664525 + 1013904223
            val bw = ((seed ushr 24) % 4 + 1) * 5.2f
            val gw = ((seed ushr 16) % 3 + 1) * 4.5f
            if (bx + bw <= xR - 16f) {
                canvas.drawRect(bx, barTop, bx + bw, barTop + barH, barPaint)
            }
            bx += bw + gw
        }

        canvas.drawText("THANK YOU FOR LISTENING · MUPA BY KOVA", cx, bottom - 68f, subPaint)

        val dir = File(context.cacheDir, "wrapped").apply { mkdirs() }
        val out = File(dir, "mupa_receipt_$yearLabel.png")
        FileOutputStream(out).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bmp.recycle()
        out
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "Struk Musik Mupa by KOVA $yearLabel — ${stats.totalMinutes} menit mendengarkan!")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, "Bagikan Struk Musik Mupa").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
    true
}.getOrDefault(false)
