package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private const val WRAPPED_SLIDE_COUNT = 7
private const val SLIDE_DURATION_MS = 6_800L

/**
 * Mupa Wrapped 3.3 — Pengalaman Story Interaktif Layar Penuh (7 Slide Sinematik):
 * - 100% data lokal di perangkat (tanpa login, tanpa kunci tunggu tanggal 3 / minimal 10 lagu).
 * - Living 4-Orb Holographic Aurora Canvas yang berubah palet per slide.
 * - Radar 24 Jam Circadian, Top Artis & Lagu + Putar Langsung, Ritme Mingguan & Rekor Obsesi,
 *   Aura Warna Musik (Eksplorasi vs Loyalitas), dan Kartu Kolektor 3D Holografik yang bisa di-share PNG!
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
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var currentSlide by remember { mutableIntStateOf(0) }
    var slideDirection by remember { mutableIntStateOf(1) }
    var isPaused by remember { mutableStateOf(false) }
    var isSharingCard by remember { mutableStateOf(false) }
    val slideProgress = remember { Animatable(0f) }

    val personaColors = remember(stats.personaAuraArgb) {
        val raw = stats.personaAuraArgb.map { Color(it) }
        if (raw.size >= 3) raw else listOf(Color(0xFFFF5A3C), Color(0xFFFFB067), Color(0xFF7C3AED))
    }

    // Palet warna sinematik per slide (morph halus 750ms)
    val slidePalette = remember(currentSlide, personaColors) {
        when (currentSlide) {
            0 -> Triple(personaColors[0], personaColors[1], personaColors[2])
            1 -> Triple(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFF43F5E))
            2 -> Triple(Color(0xFFFF5A3C), Color(0xFFF59E0B), Color(0xFFEC4899))
            3 -> Triple(Color(0xFF10B981), Color(0xFF06B6D4), Color(0xFF6366F1))
            4 -> Triple(Color(0xFFF97316), Color(0xFFEF4444), Color(0xFFA855F7))
            5 -> Triple(personaColors[2], personaColors[0], personaColors[1])
            else -> Triple(personaColors[0], Color(0xFF38BDF8), personaColors[2])
        }
    }

    val c1 by animateColorAsState(slidePalette.first, MupaMotion.standardTween(750), label = "wrC1")
    val c2 by animateColorAsState(slidePalette.second, MupaMotion.standardTween(750), label = "wrC2")
    val c3 by animateColorAsState(slidePalette.third, MupaMotion.standardTween(750), label = "wrC3")

    // Auto-advance untuk slide 0..5; slide terakhir (Kartu Kolektor) berhenti agar user bebas tilt & share
    LaunchedEffect(currentSlide, isPaused) {
        if (currentSlide >= WRAPPED_SLIDE_COUNT - 1) {
            slideProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (slideProgress.value >= 0.99f) slideProgress.snapTo(0f)
        while (!isPaused && slideProgress.value < 1f) {
            val stepMs = 40L
            delay(stepMs)
            val next = (slideProgress.value + stepMs.toFloat() / SLIDE_DURATION_MS).coerceAtMost(1f)
            slideProgress.snapTo(next)
            if (next >= 1f) {
                slideDirection = 1
                currentSlide = (currentSlide + 1).coerceAtMost(WRAPPED_SLIDE_COUNT - 1)
                slideProgress.snapTo(0f)
                break
            }
        }
    }

    fun goNext() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (currentSlide < WRAPPED_SLIDE_COUNT - 1) {
            slideDirection = 1
            currentSlide++
            scope.launch { slideProgress.snapTo(0f) }
        } else {
            onDismiss()
        }
    }

    fun goPrev() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (currentSlide > 0) {
            slideDirection = -1
            currentSlide--
            scope.launch { slideProgress.snapTo(0f) }
        } else {
            scope.launch { slideProgress.snapTo(0f) }
        }
    }

    val yearLabel = remember { Calendar.getInstance().get(Calendar.YEAR).toString() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val infinite = rememberInfiniteTransition(label = "wrappedAurora")
        val drift by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12_000, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "wrappedDrift",
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF05060A))
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    val maxDim = max(w, h)
                    val ang = (drift - 0.5f) * PI.toFloat()
                    val dx1 = sin(ang) * w * 0.14f
                    val dy1 = cos(ang * 1.3f) * h * 0.08f
                    val dx2 = -sin(ang * 1.1f) * w * 0.13f
                    val dy2 = -cos(ang) * h * 0.07f

                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(c1.copy(alpha = 0.52f), c1.copy(alpha = 0.12f), Color.Transparent),
                            center = Offset(w * 0.16f + dx1, h * 0.12f + dy1),
                            radius = maxDim * 0.78f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(c2.copy(alpha = 0.44f), c2.copy(alpha = 0.10f), Color.Transparent),
                            center = Offset(w * 0.88f + dx2, h * 0.82f + dy2),
                            radius = maxDim * 0.74f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(c3.copy(alpha = 0.30f), Color.Transparent),
                            center = Offset(w * 0.52f - dx1 * 0.5f, h * 0.46f + dy1 * 0.5f),
                            radius = maxDim * 0.62f,
                        ),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.42f),
                            0.25f to Color.Transparent,
                            0.78f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.55f),
                        ),
                    )
                }
                .pointerInput(currentSlide) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.30f) {
                                goPrev()
                            } else {
                                goNext()
                            }
                        },
                    )
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                // 1. Segmented Story Progress Bars
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (i in 0 until WRAPPED_SLIDE_COUNT) {
                        val fill = when {
                            i < currentSlide -> 1f
                            i == currentSlide -> slideProgress.value
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fill.coerceIn(0f, 1f))
                                    .clip(CircleShape)
                                    .background(Color.White),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 2. Top Story Header (Brand + Slide Label + Close)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MupaPalette.LogoCream,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "MUPA WRAPPED $yearLabel",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.4.sp,
                                ),
                                color = Color.White,
                            )
                            Text(
                                text = "${currentSlide + 1} / $WRAPPED_SLIDE_COUNT · ${if (isPaused) "Dijeda" else "Ketuk sisi untuk lanjut"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup Mupa Wrapped",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                // 3. Animated Story Slide Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = currentSlide,
                        transitionSpec = {
                            val dir = slideDirection
                            (fadeIn(MupaMotion.standardTween(320)) +
                                slideInHorizontally(MupaMotion.emphasizedTween(340)) { it / 6 * dir })
                                .togetherWith(
                                    fadeOut(MupaMotion.standardTween(220)) +
                                        slideOutHorizontally(MupaMotion.standardTween(240)) { -it / 8 * dir },
                                )
                        },
                        label = "wrappedSlideContent",
                    ) { slide ->
                        when (slide) {
                            0 -> SlideIntroTotalMinutes(
                                stats = stats,
                                displayName = displayName,
                                avatarFile = avatarFile,
                                initials = initials,
                                accent = c1,
                            )
                            1 -> SlidePersonaAndRadar24h(
                                stats = stats,
                                accent1 = c1,
                                accent2 = c2,
                            )
                            2 -> SlideTopArtists(
                                stats = stats,
                                accent = c1,
                            )
                            3 -> SlideTopSongs(
                                stats = stats,
                                accent = c1,
                                onPlayTrack = { track ->
                                    onPlayTrack(track)
                                    Toast.makeText(context, "Memutar ${track.title}", Toast.LENGTH_SHORT).show()
                                },
                            )
                            4 -> SlideWeeklyRhythmAndObsession(
                                stats = stats,
                                accent = c1,
                            )
                            5 -> SlideAudioAuraSphere(
                                stats = stats,
                                c1 = c1,
                                c2 = c2,
                                c3 = c3,
                            )
                            else -> SlideCollectorCard(
                                stats = stats,
                                displayName = displayName,
                                avatarFile = avatarFile,
                                initials = initials,
                                yearLabel = yearLabel,
                                c1 = c1,
                                c2 = c2,
                                c3 = c3,
                                isSharing = isSharingCard,
                                onShareCard = {
                                    if (!isSharingCard) {
                                        isSharingCard = true
                                        scope.launch {
                                            val ok = shareWrappedCollectorCardPng(
                                                context = context,
                                                stats = stats,
                                                displayName = displayName,
                                                yearLabel = yearLabel,
                                                c1 = c1,
                                                c2 = c2,
                                                c3 = c3,
                                            )
                                            isSharingCard = false
                                            if (!ok) {
                                                Toast.makeText(context, "Gagal menyiapkan kartu bagikan", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlideIntroTotalMinutes(
    stats: ListeningStatsSnapshot,
    displayName: String,
    avatarFile: File?,
    initials: String,
    accent: Color,
) {
    val context = LocalContext.current
    val countAnim = remember { Animatable(0f) }
    LaunchedEffect(stats.totalMinutes, stats.totalPlays) {
        countAnim.snapTo(0f)
        countAnim.animateTo(1f, tween(durationMillis = 1_050, easing = EaseInOutSine))
    }

    val animatedMinutes = (stats.totalMinutes * countAnim.value).roundToInt()
    val animatedPlays = (stats.totalPlays * countAnim.value).roundToInt()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent, Color(0xFFFFB067))))
                .border(2.dp, Color.White.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (avatarFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(avatarFile).size(256).crossfade(160).build(),
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = MupaPalette.LogoCharcoal,
                )
            }
        }

        Text(
            text = "Hai, ${displayName.ifBlank { "Pendengar Mupa" }}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.82f),
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (stats.totalMinutes > 0) "$animatedMinutes" else "$animatedPlays",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-2).sp,
                ),
                color = Color.White,
            )
            Text(
                text = if (stats.totalMinutes > 0) "MENIT BERSAMA MUSIK" else "KALI PUTAR LAGU",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp,
                ),
                color = accent,
            )
        }

        Text(
            text = if (stats.totalPlays > 0) {
                "Kamu sudah memutar $animatedPlays sesi lagu dari ${stats.uniqueTrackCount} judul dan ${stats.uniqueArtistCount} artis unik."
            } else {
                "Mulai putar lagu favoritmu di Mupa — setiap detik akan langsung terekam secara lokal di perangkatmu."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.78f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WrappedGlassMiniStat(
                label = "Total Putar",
                value = "${stats.totalPlays}",
                modifier = Modifier.weight(1f),
            )
            WrappedGlassMiniStat(
                label = "Lagu Unik",
                value = "${stats.uniqueTrackCount}",
                modifier = Modifier.weight(1f),
            )
            WrappedGlassMiniStat(
                label = "Artis Unik",
                value = "${stats.uniqueArtistCount}",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SlidePersonaAndRadar24h(
    stats: ListeningStatsSnapshot,
    accent1: Color,
    accent2: Color,
) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(950, easing = EaseInOutSine))
    }

    val peakLabel = String.format("%02d:00", stats.peakHour)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier
                .clip(MupaRadii.Pill)
                .background(Color.White.copy(alpha = 0.12f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), MupaRadii.Pill)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = accent1, modifier = Modifier.size(15.dp))
            Text(
                text = "RADAR 24 JAM · PUNCAK $peakLabel",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                color = Color.White,
            )
        }

        // Custom 24-Hour Circadian Soundwave Clock Canvas
        Box(
            modifier = Modifier.size(230.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val innerR = size.minDimension * 0.23f
                val maxBarLen = size.minDimension * 0.22f
                val maxVal = (stats.hourlyMinutes.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()

                // Ring referensi kaca
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f),
                    radius = innerR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = innerR + maxBarLen,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1f),
                )

                for (hour in 0 until 24) {
                    val angleRad = ((hour / 24.0) * 2.0 * PI - PI / 2.0)
                    val value = stats.hourlyMinutes.getOrElse(hour) { 0 }.toFloat()
                    val ratio = (value / maxVal).coerceIn(0.08f, 1f) * reveal.value
                    val isPeak = hour == stats.peakHour && value > 0f
                    val len = maxBarLen * ratio

                    val start = Offset(
                        x = cx + (cos(angleRad) * (innerR + 4f)).toFloat(),
                        y = cy + (sin(angleRad) * (innerR + 4f)).toFloat(),
                    )
                    val end = Offset(
                        x = cx + (cos(angleRad) * (innerR + 4f + len)).toFloat(),
                        y = cy + (sin(angleRad) * (innerR + 4f + len)).toFloat(),
                    )
                    drawLine(
                        color = when {
                            isPeak -> Color.White
                            value > 0f -> androidx.compose.ui.graphics.lerp(accent2, accent1, ratio)
                            else -> Color.White.copy(alpha = 0.16f)
                        },
                        start = start,
                        end = end,
                        strokeWidth = if (isPeak) 10f else 6.5f,
                        cap = StrokeCap.Round,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = peakLabel,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                    color = Color.White,
                )
                Text(
                    text = stats.dominantTimeOfDay,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent1,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(MupaRadii.ArtworkLarge)
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), MupaRadii.ArtworkLarge)
                .padding(18.dp),
        ) {
            Text(
                text = "PERSONA MUSIKMU",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold),
                color = accent1,
            )
            Text(
                text = stats.personaTitle,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stats.personaTagline,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SlideTopArtists(
    stats: ListeningStatsSnapshot,
    accent: Color,
) {
    val context = LocalContext.current
    val top = stats.topArtists.firstOrNull()
    val totalPlays = stats.totalPlays.coerceAtLeast(1)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "ARTIS #1 YANG MENGUASAI HARIMU",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
            color = accent,
        )

        if (top != null) {
            val sharePct = ((top.playCount.toFloat() / totalPlays) * 100f).roundToInt().coerceIn(1, 100)
            Box(
                modifier = Modifier
                    .size(146.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.20f))
                    .border(2.5.dp, accent.copy(alpha = 0.85f), CircleShape)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!top.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(top.artworkUrl).size(384).crossfade(180).build(),
                            contentDescription = top.artistName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(54.dp))
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = top.artistName,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${top.playCount}× diputar · $sharePct% dari seluruh waktumu",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.ArtworkLarge)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), MupaRadii.ArtworkLarge)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val maxCount = top.playCount.coerceAtLeast(1).toFloat()
                stats.topArtists.take(5).forEachIndexed { idx, artist ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "#${idx + 1}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                            color = if (idx == 0) accent else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.width(28.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = artist.artistName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${artist.playCount}×",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.70f),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((artist.playCount / maxCount).coerceIn(0.12f, 1f))
                                        .clip(CircleShape)
                                        .background(if (idx == 0) accent else Color.White.copy(alpha = 0.65f)),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Text(
                text = "Belum ada artis teratas—putar beberapa lagu dulu untuk membuka podium artismu!",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SlideTopSongs(
    stats: ListeningStatsSnapshot,
    accent: Color,
    onPlayTrack: (Track) -> Unit,
) {
    val context = LocalContext.current
    val anthem = stats.topTracks.firstOrNull()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "LAGU ANTHEM #1 MILIKMU",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
            color = accent,
        )

        if (anthem != null) {
            Box(
                modifier = Modifier
                    .size(152.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.40f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (!anthem.track.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(anthem.track.artworkUrl).size(512).crossfade(180).build(),
                        contentDescription = anthem.track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(56.dp))
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = anthem.track.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${anthem.track.artistName} · Diputar ${anthem.playCount}×",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 1-Tap Play Anthem right inside Mupa Wrapped!
            Row(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(Color.White)
                    .clickable { onPlayTrack(anthem.track) }
                    .padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF0E1016), modifier = Modifier.size(18.dp))
                Text(
                    text = "Putar Anthem Ini",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF0E1016),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.ArtworkLarge)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), MupaRadii.ArtworkLarge)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stats.topTracks.take(5).forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPlayTrack(item.track) }
                            .padding(vertical = 3.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                            color = if (idx == 0) accent else Color.White.copy(alpha = 0.52f),
                            modifier = Modifier.width(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.track.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.track.artistName,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.62f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${item.playCount}×",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (idx == 0) accent else Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        } else {
            Text(
                text = "Putar lagu favoritmu untuk melihat daftar Top 5 Anthem Mupa Wrapped!",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SlideWeeklyRhythmAndObsession(
    stats: ListeningStatsSnapshot,
    accent: Color,
) {
    val barReveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        barReveal.snapTo(0f)
        barReveal.animateTo(1f, tween(850, easing = EaseInOutSine))
    }

    val dayLabels = remember { listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min") }
    val maxDay = (stats.weekdayMinutes.maxOrNull() ?: 1).coerceAtLeast(1)
    val peakIdx = stats.weekdayMinutes.indices.maxByOrNull { stats.weekdayMinutes[it] } ?: 5

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "RITME MINGGUAN & REKOR",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
            color = accent,
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stats.favoriteWeekdayLabel,
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                color = Color.White,
            )
            Text(
                text = "adalah hari paling musik dalam minggumu",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.76f),
            )
        }

        // Animated 7-day vertical glass bar chart
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
                .clip(MupaRadii.ArtworkLarge)
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), MupaRadii.ArtworkLarge)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            dayLabels.forEachIndexed { idx, label ->
                val mins = stats.weekdayMinutes.getOrElse(idx) { 0 }
                val frac = ((mins.toFloat() / maxDay.toFloat()).coerceIn(0.10f, 1f)) * barReveal.value
                val isPeak = idx == peakIdx && mins > 0
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .fillMaxHeight(frac)
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                .background(
                                    if (isPeak) {
                                        Brush.verticalGradient(listOf(Color.White, accent))
                                    } else {
                                        Brush.verticalGradient(
                                            listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.18f)),
                                        )
                                    },
                                ),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isPeak) Color.White else Color.White.copy(alpha = 0.62f),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(MupaRadii.Card)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), MupaRadii.Card)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text("Rekor Streak", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                }
                Text(
                    text = "${stats.longestStreakDays} Hari",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                    color = Color.White,
                )
                Text(
                    text = "Aktif beruntun",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.58f),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(MupaRadii.Card)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), MupaRadii.Card)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text("Momen Obsesi", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                }
                Text(
                    text = stats.obsessionTrack?.track?.title ?: "—",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (stats.obsessionSingleDayPlays > 0) "${stats.obsessionSingleDayPlays}× dalam 1 hari" else "Belum tercatat",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
            }
        }
    }
}

@Composable
private fun SlideAudioAuraSphere(
    stats: ListeningStatsSnapshot,
    c1: Color,
    c2: Color,
    c3: Color,
) {
    val gaugeAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        gaugeAnim.snapTo(0f)
        gaugeAnim.animateTo(1f, tween(900, easing = EaseInOutSine))
    }
    val infinite = rememberInfiniteTransition(label = "auraSphere")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2_800, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "auraPulse",
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = "AURA WARNA MUSIKMU",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
            color = c1,
        )

        // Holographic Breathing Audio Aura Orb
        Box(
            modifier = Modifier.size(196.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    },
            ) {
                val r = size.minDimension * 0.48f
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c1.copy(alpha = 0.85f), c2.copy(alpha = 0.42f), Color.Transparent),
                        center = Offset(center.x - r * 0.25f, center.y - r * 0.22f),
                        radius = r * 1.15f,
                    ),
                    radius = r,
                    center = center,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c3.copy(alpha = 0.72f), c1.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(center.x + r * 0.28f, center.y + r * 0.24f),
                        radius = r * 1.05f,
                    ),
                    radius = r * 0.92f,
                    center = center,
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.70f), Color.White.copy(alpha = 0.08f), c2.copy(alpha = 0.48f)),
                    ),
                    radius = r * 0.86f,
                    center = center,
                    style = Stroke(width = 2.5f),
                )
            }
            Text(
                text = stats.personaTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MupaRadii.ArtworkLarge)
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.20f), MupaRadii.ArtworkLarge)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WrappedGaugeRow(
                label = "Skor Eksplorasi (Ragam Lagu Baru)",
                percent = stats.explorationScore,
                progress = (stats.explorationScore / 100f) * gaugeAnim.value,
                color = c2,
            )
            WrappedGaugeRow(
                label = "Skor Loyalitas (Kesetiaan ke Favorit)",
                percent = stats.loyaltyScore,
                progress = (stats.loyaltyScore / 100f) * gaugeAnim.value,
                color = c1,
            )
        }
    }
}

@Composable
private fun WrappedGaugeRow(
    label: String,
    percent: Int,
    progress: Float,
    color: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                color = color,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.78f), Color.White))),
            )
        }
    }
}

@Composable
private fun SlideCollectorCard(
    stats: ListeningStatsSnapshot,
    displayName: String,
    avatarFile: File?,
    initials: String,
    yearLabel: String,
    c1: Color,
    c2: Color,
    c3: Color,
    isSharing: Boolean,
    onShareCard: () -> Unit,
) {
    val context = LocalContext.current
    var targetTiltX by remember { mutableFloatStateOf(0f) }
    var targetTiltY by remember { mutableFloatStateOf(0f) }
    val tiltX by animateFloatAsState(targetTiltX, MupaMotion.standardTween(140), label = "cardTiltX")
    val tiltY by animateFloatAsState(targetTiltY, MupaMotion.standardTween(140), label = "cardTiltY")

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "KARTU KOLEKTOR · GESER UNTUK EFEK 3D",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp),
            color = Color.White.copy(alpha = 0.76f),
        )

        // 3D Interactive Holographic Liquid Glass Collector Card
        val cardShape = RoundedCornerShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    rotationX = tiltX
                    rotationY = tiltY
                    cameraDistance = 14f * density
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = {
                            targetTiltX = 0f
                            targetTiltY = 0f
                        },
                        onDragCancel = {
                            targetTiltX = 0f
                            targetTiltY = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            targetTiltY = (targetTiltY + dragAmount.x * 0.08f).coerceIn(-12f, 12f)
                            targetTiltX = (targetTiltX - dragAmount.y * 0.08f).coerceIn(-12f, 12f)
                        },
                    )
                }
                .clip(cardShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            c1.copy(alpha = 0.34f),
                            Color(0xFF0E111B).copy(alpha = 0.90f),
                            c3.copy(alpha = 0.32f),
                        ),
                    ),
                )
                .drawBehind {
                    // Holographic specular shimmer mengikuti kemiringan 3D kartu
                    val shimmerX = size.width * (0.5f + tiltY / 24f)
                    val shimmerY = size.height * (0.35f - tiltX / 24f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.24f), c2.copy(alpha = 0.12f), Color.Transparent),
                            center = Offset(shimmerX, shimmerY),
                            radius = size.width * 0.78f,
                        ),
                    )
                }
                .border(
                    width = 1.4.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.85f),
                            c1.copy(alpha = 0.45f),
                            c2.copy(alpha = 0.45f),
                            Color.White.copy(alpha = 0.65f),
                        ),
                    ),
                    shape = cardShape,
                )
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Header kartu (Avatar + Nama + Persona)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(c1, c2)))
                            .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatarFile != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(avatarFile).size(192).crossfade(150).build(),
                                contentDescription = displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                color = MupaPalette.LogoCharcoal,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName.ifBlank { "Pendengar Mupa" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${stats.personaTitle} · Wrapped $yearLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = c1,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "MUPA",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.6.sp,
                        ),
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }

                // 2 Kolom Top 3 Artis & Top 3 Lagu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "TOP ARTIS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                            color = Color.White.copy(alpha = 0.58f),
                        )
                        if (stats.topArtists.isEmpty()) {
                            Text("—", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                        } else {
                            stats.topArtists.take(3).forEachIndexed { idx, artist ->
                                Text(
                                    text = "${idx + 1}. ${artist.artistName}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "TOP LAGU",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                            color = Color.White.copy(alpha = 0.58f),
                        )
                        if (stats.topTracks.isEmpty()) {
                            Text("—", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                        } else {
                            stats.topTracks.take(3).forEachIndexed { idx, track ->
                                Text(
                                    text = "${idx + 1}. ${track.track.title}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Ringkasan angka bawah
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("MENIT", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
                        Text(
                            text = "${stats.totalMinutes}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = Color.White,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("PUTAR", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
                        Text(
                            text = "${stats.totalPlays}×",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = Color.White,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("STREAK", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
                        Text(
                            text = "${stats.longestStreakDays} hr",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = c1,
                        )
                    }
                }
            }
        }

        // 1-Tap Share Collector Card PNG
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MupaRadii.Pill)
                .background(Color.White)
                .clickable(enabled = !isSharing, onClick = onShareCard)
                .padding(horizontal = 20.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, tint = Color(0xFF0E1016), modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isSharing) "Menyiapkan Kartu PNG..." else "Bagikan Kartu Mupa Wrapped",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFF0E1016),
            )
        }
    }
}

@Composable
private fun WrappedGlassMiniStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(MupaRadii.Card)
            .background(Color.White.copy(alpha = 0.09f))
            .border(1.dp, Color.White.copy(alpha = 0.20f), MupaRadii.Card)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
            color = Color.White,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.68f),
            maxLines = 1,
        )
    }
}

/**
 * Kartu banner Holografik Mupa Wrapped di halaman Akun (1 ketukan untuk buka story layar penuh).
 */
@Composable
fun MupaWrappedBannerCard(
    stats: ListeningStatsSnapshot,
    onOpenWrapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val aura = remember(stats.personaAuraArgb) {
        val raw = stats.personaAuraArgb.map { Color(it) }
        if (raw.size >= 3) raw else listOf(Color(0xFFFF5A3C), Color(0xFFFFB067), Color(0xFF7C3AED))
    }
    val year = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val shape = MupaRadii.ArtworkLarge

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        aura[0].copy(alpha = 0.32f),
                        aura[2].copy(alpha = 0.24f),
                        Color(0xFF10131C).copy(alpha = 0.88f),
                    ),
                ),
            )
            .border(
                width = 1.15.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.55f),
                        aura[0].copy(alpha = 0.45f),
                        aura[1].copy(alpha = 0.35f),
                        Color.White.copy(alpha = 0.35f),
                    ),
                ),
                shape = shape,
            )
            .clickable(onClick = onOpenWrapped)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(aura[0], aura[1]))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "Mupa Wrapped",
                tint = Color(0xFF121218),
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Mupa Wrapped $year",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                color = Color.White,
            )
            Text(
                text = if (stats.totalPlays > 0) {
                    "${stats.personaTitle} · ${stats.totalMinutes} mnt · ${stats.topArtists.firstOrNull()?.artistName ?: "${stats.totalPlays} putar"}"
                } else {
                    "Kilas balik story interaktif · Aura, Radar 24 Jam & Kartu 3D"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier
                .clip(MupaRadii.Pill)
                .background(Color.White.copy(alpha = 0.16f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Buka",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Merender Kartu Kolektor Mupa Wrapped beresolusi tinggi (1080×1520 PNG) ke cacheDir/wrapped/
 * dan langsung membuka Android Share Sheet lewat FileProvider.
 */
private suspend fun shareWrappedCollectorCardPng(
    context: Context,
    stats: ListeningStatsSnapshot,
    displayName: String,
    yearLabel: String,
    c1: Color,
    c2: Color,
    c3: Color,
): Boolean = runCatching {
    val file = withContext(Dispatchers.Default) {
        val w = 1080
        val h = 1520
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)

        // Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF0A0B12.toInt(), c3.copy(alpha = 0.65f).toArgb(), 0xFF07080D.toInt()),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Glowing orb accent
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(
                w * 0.20f, h * 0.16f, w * 0.68f,
                intArrayOf(c1.copy(alpha = 0.52f).toArgb(), 0x00000000),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), orbPaint)

        // Glass card panel
        val cardRect = RectF(72f, 110f, w - 72f, h - 110f)
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC111420.toInt()
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardFill)
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(0xCCFFFFFF.toInt(), c1.toArgb(), c2.toArgb(), 0xAAFFFFFF.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardBorder)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 94f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = c1.toArgb()
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xAAFFFFFF.toInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val left = 132f
        canvas.drawText("MUPA WRAPPED $yearLabel", left, 212f, accentPaint)
        canvas.drawText(displayName.ifBlank { "Pendengar Mupa" }.take(24), left, 276f, titlePaint)
        canvas.drawText(stats.personaTitle, left, 330f, labelPaint)

        canvas.drawText("${stats.totalMinutes} MENIT", left, 470f, bigPaint)
        canvas.drawText("${stats.totalPlays} putar · ${stats.uniqueTrackCount} lagu unik · Rekor ${stats.longestStreakDays} hari", left, 526f, labelPaint)

        canvas.drawText("TOP ARTIS", left, 640f, accentPaint)
        var y = 700f
        if (stats.topArtists.isEmpty()) {
            canvas.drawText("Belum ada data artis", left, y, itemPaint)
        } else {
            stats.topArtists.take(5).forEachIndexed { i, a ->
                canvas.drawText("${i + 1}. ${a.artistName.take(28)} (${a.playCount}×)", left, y, itemPaint)
                y += 54f
            }
        }

        canvas.drawText("TOP LAGU", left, 1020f, accentPaint)
        y = 1080f
        if (stats.topTracks.isEmpty()) {
            canvas.drawText("Belum ada data lagu", left, y, itemPaint)
        } else {
            stats.topTracks.take(5).forEachIndexed { i, t ->
                canvas.drawText("${i + 1}. ${t.track.title.take(28)} (${t.playCount}×)", left, y, itemPaint)
                y += 54f
            }
        }

        canvas.drawText("mupa · pure kotlin music player", left, h - 160f, labelPaint)

        val dir = File(context.cacheDir, "wrapped").apply { mkdirs() }
        val out = File(dir, "mupa_wrapped_$yearLabel.png")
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
        putExtra(Intent.EXTRA_TEXT, "Mupa Wrapped $yearLabel — ${stats.personaTitle} (${stats.totalMinutes} menit mendengarkan)!")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, "Bagikan Mupa Wrapped").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
    true
}.getOrDefault(false)
