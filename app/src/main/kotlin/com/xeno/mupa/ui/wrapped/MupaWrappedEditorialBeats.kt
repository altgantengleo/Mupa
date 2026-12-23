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

@Composable
internal fun BeatOpeningEditorial(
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
internal fun BeatTimeRhythmEditorial(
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
internal fun BeatTopArtistsEditorial(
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
internal fun BeatHeroTrackVinylEditorial(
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
internal fun BeatTopTracksAndObsessionEditorial(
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
internal fun BeatTasteDnaEditorial(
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
internal fun EditorialSpectrumRow(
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

