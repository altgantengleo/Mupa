package com.xeno.mupa.ui.player

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.model.LyricsLine
import kotlinx.coroutines.delay
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min

/**
 * Renderer Karaoke Sweep fase-draw dengan feathered gradient mask (`BlendMode.DstIn`) per baris visual (v5.0.1):
 * - Menjalankan frame-clock PLL 60/120 Hz (`withFrameNanos`) untuk Word-Sync MAUPUN Line-Sync
 *   tanpa pernah memutus coroutine saat progres berjalan (0 rekomposisi Compose per frame!).
 * - Tepi kanan sapuan menggunakan gradasi halus (feathered light sweep ~22dp) agar huruf Hangul/CJK/Latin
 *   menyala lembut seperti cahaya cair, bukan terpotong tajam seperti pisau.
 * - Otomatis membeku saat jeda/background/Thermal Saver.
 */
internal fun estimateLineVocalSpanMs(text: String, rawSpanMs: Long): Long {
    val safeRaw = rawSpanMs.coerceAtLeast(450L)
    if (text.isBlank()) return safeRaw
    var estimatedMs = 0L
    for (ch in text) {
        val c = ch.code
        estimatedMs += when {
            ch.isWhitespace() -> 28L
            c in 0xAC00..0xD7A3 -> 245L // Suku kata Hangul Korea
            c in 0x3040..0x30FF -> 215L // Hiragana / Katakana Jepang
            c in 0x4E00..0x9FFF -> 265L // Kanji / Hanzi CJK
            else -> 76L // Karakter alfabet Latin / lainnya
        }
    }
    // Jaga agar baris yang diikuti jeda instrumental panjang tetap selesai tepat saat vokal berakhir
    val upperBound = (estimatedMs + 900L).coerceAtLeast(1_200L)
    return safeRaw.coerceAtMost(upperBound).coerceAtLeast(min(safeRaw, 700L))
}

internal fun resolveLyricLineBaseAlpha(
    isPlain: Boolean,
    isActive: Boolean,
    isNext: Boolean,
    isPast: Boolean,
    lineDistance: Int,
    userScrolledAway: Boolean,
    isLandscapeMode: Boolean,
    isCinemaScale: Boolean,
    isBackgroundVocal: Boolean,
): Float {
    val landscape = isLandscapeMode && !isCinemaScale
    val base = when {
        isPlain -> 0.92f
        isActive -> if (landscape) 0.66f else 0.62f
        userScrolledAway -> if (landscape) 0.56f else 0.52f
        isNext -> if (landscape) 0.44f else 0.38f
        isPast -> if (landscape) 0.24f else 0.22f
        lineDistance == 2 -> if (landscape) 0.32f else 0.26f
        else -> if (landscape) 0.24f else 0.20f
    }
    return if (isBackgroundVocal && !isPlain) {
        (base * 0.78f).coerceIn(0.14f, 0.50f)
    } else {
        base
    }
}

@Composable
internal fun MupaKaraokeSweepText(
    line: LyricsLine,
    isActive: Boolean,
    isPast: Boolean,
    nextLineTimestampMs: Long?,
    positionProvider: () -> Long,
    offsetMs: Long,
    playbackSpeed: Float,
    isPlaying: Boolean,
    isAppForeground: Boolean,
    isThermalSaver: Boolean,
    litColor: Color,
    baseColor: Color,
    textStyle: TextStyle,
    glowShadow: Shadow,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
) {
    val displayText = remember(line) { line.canonicalDisplayText() }

    val litCharFloatState = remember(line) { mutableFloatStateOf(0f) }
    var textLayout by remember(displayText) { mutableStateOf<TextLayoutResult?>(null) }
    val hostView = LocalView.current

    // Fade-in cepat saat baris aktif (200 ms) & fade-out halus saat baris selesai (420 ms), 100% draw-phase.
    val glowAlphaState = animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isActive) 200 else 420,
            easing = FastOutSlowInEasing,
        ),
        label = "lyrGlowAlpha",
    )
    val isGlowVisible by remember {
        derivedStateOf { glowAlphaState.value > 0.005f }
    }
    val showLitLayer = isActive || isGlowVisible

    val lineVocalSpanMs = remember(line, nextLineTimestampMs, displayText) {
        val explicitEnd = line.endTimestampMs?.takeIf { it > line.timestampMs + 250L }
        val fallbackEnd = explicitEnd ?: nextLineTimestampMs ?: (line.timestampMs + 3_500L)
        val rawSpan = (fallbackEnd - line.timestampMs).coerceAtLeast(450L)
        if (explicitEnd != null) rawSpan else estimateLineVocalSpanMs(displayText, rawSpan)
    }

    LaunchedEffect(isActive, isPast, line, nextLineTimestampMs, offsetMs, playbackSpeed, isPlaying, isAppForeground, isThermalSaver) {
        val safeSpeed = playbackSpeed.coerceIn(0.50f, 2.0f).toDouble()
        val totalChars = displayText.length.toFloat()
        if (totalChars <= 0f) {
            litCharFloatState.floatValue = 0f
            return@LaunchedEffect
        }
        if (!isActive) {
            if (isPast && litCharFloatState.floatValue > 0f) {
                // Selesaikan sapuan baris yang baru saja aktif agar seluruh baris memudar halus bersama glow
                litCharFloatState.floatValue = totalChars
            } else {
                litCharFloatState.floatValue = 0f
            }
            return@LaunchedEffect
        }
        val computeLitChars = { effMs: Double ->
            val words = line.wordTimings
            if (words.isNotEmpty()) {
                var cursor = 0f
                var lit = 0f
                for (idx in words.indices) {
                    val w = words[idx]
                    if (idx > 0 && !w.attachToPrevious) cursor += 1f
                    val len = w.text.length.toFloat()
                    when {
                        effMs >= w.endMs.toDouble() -> {
                            lit = cursor + len
                            val nextWord = words.getOrNull(idx + 1)
                            if (nextWord != null && effMs < nextWord.startMs.toDouble()) {
                                val gapMs = (nextWord.startMs - w.endMs).toDouble()
                                if (gapMs > 0.0 && !nextWord.attachToPrevious) {
                                    val t = ((effMs - w.endMs.toDouble()) / gapMs).toFloat().coerceIn(0f, 1f)
                                    lit = cursor + len + (t * t * (3f - 2f * t))
                                }
                                break
                            }
                        }
                        effMs <= w.startMs.toDouble() -> {
                            lit = lit.coerceAtLeast(cursor)
                            break
                        }
                        else -> {
                            val frac = ((effMs - w.startMs.toDouble()) / (w.endMs - w.startMs).coerceAtLeast(1L).toDouble())
                                .toFloat()
                                .coerceIn(0f, 1f)
                            lit = cursor + len * frac
                            break
                        }
                    }
                    cursor += len
                }
                lit.coerceIn(0f, totalChars)
            } else {
                val elapsed = (effMs - line.timestampMs.toDouble()).coerceAtLeast(0.0)
                val linear = (elapsed / lineVocalSpanMs.toDouble()).toFloat().coerceIn(0f, 1f)
                (totalChars * linear).coerceIn(0f, totalChars)
            }
        }

        // Evaluasi instan saat baris baru aktif / jeda / seek
        var smoothPosMs = (positionProvider() + offsetMs).coerceAtLeast(0L).toDouble()
        litCharFloatState.floatValue = computeLitChars(smoothPosMs)

        // Frame-clock sweep halus 60/120 Hz hanya pada perangkat nyata saat memutar & foreground
        // (lewati infinite Choreographer loop pada Robolectric test harness)
        val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        if (!isPlaying || !isAppForeground || !hostView.isHardwareAccelerated || isRobolectric) {
            return@LaunchedEffect
        }

        var lastFrameNs = withFrameNanos { it }
        var lastReportedMs = smoothPosMs
        var lastReportChangeNs = lastFrameNs
        var stalledMs = 0.0
        var thermalSkip = false
        while (true) {
            val nowNs = withFrameNanos { it }
            val dtMs = ((nowNs - lastFrameNs) / 1_000_000.0).coerceIn(0.0, 64.0)
            lastFrameNs = nowNs
            if (isThermalSaver) {
                thermalSkip = !thermalSkip
                if (thermalSkip) {
                    smoothPosMs += dtMs * safeSpeed
                    continue
                }
            }
            val reportedMs = (positionProvider() + offsetMs).coerceAtLeast(0L).toDouble()
            if (kotlin.math.abs(reportedMs - lastReportedMs) < 0.5) {
                stalledMs += dtMs
            } else {
                // Mid-interval carry ala Mochy PlaybackClock: tempatkan perubahan posisi di tengah jeda antar frame
                lastReportedMs = reportedMs
                lastReportChangeNs = nowNs - ((dtMs * 0.5) * 1_000_000.0).toLong()
                stalledMs = 0.0
            }
            val carryMs = ((nowNs - lastReportChangeNs) / 1_000_000.0).coerceIn(0.0, 2_000.0)
            val heardMs = reportedMs + carryMs * safeSpeed
            // Periksa stall buffering PALING ATAS agar carryMs tidak memicu snap maju di atas guard buffering!
            smoothPosMs = if (stalledMs >= 320.0) {
                reportedMs
            } else if (kotlin.math.abs(heardMs - smoothPosMs) > 250.0) {
                heardMs
            } else {
                val predicted = smoothPosMs + dtMs * safeSpeed
                val alpha = 1.0 - exp(-dtMs / 60.0)
                predicted + (heardMs - predicted) * alpha
            }
            val nextLit = computeLitChars(smoothPosMs)
            litCharFloatState.floatValue = nextLit
            // Hemat Choreographer wakeup saat buffering atau baris sudah 100% menyala penuh
            if (stalledMs >= 320.0 || (nextLit >= totalChars && reportedMs >= line.timestampMs + lineVocalSpanMs)) {
                delay(160L)
                lastFrameNs = System.nanoTime()
                lastReportChangeNs = lastFrameNs
            }
        }
    }

    Box(modifier = modifier) {
        // Satu-satunya layout dasar (selalu aktif untuk semua status -> 0 reflow!)
        Text(
            text = displayText,
            style = textStyle,
            color = baseColor,
            textAlign = textAlign,
            onTextLayout = { textLayout = it },
            modifier = Modifier.fillMaxWidth(),
        )
        // Lapisan lit + glow hanya aktif saat baris sedang menyala atau sedang memudar halus (draw-phase alpha!)
        if (showLitLayer) {
            Text(
                text = displayText,
                style = textStyle.copy(shadow = glowShadow),
                color = litColor,
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mupa_lyrics_glow_layer")
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = glowAlphaState.value
                    }
                    .drawWithContent {
                    val layout = textLayout
                    val litChars = litCharFloatState.floatValue
                    val totalLen = displayText.length
                    if (layout == null || totalLen == 0) {
                        drawContent()
                        return@drawWithContent
                    }
                    if (litChars <= 0.005f) return@drawWithContent
                    if (litChars >= totalLen - 0.005f) {
                        drawContent()
                        return@drawWithContent
                    }

                    drawContent()

                    val pad = 20f
                    val featherPx = 22.dp.toPx().coerceAtLeast(14f)
                    for (lineIdx in 0 until layout.lineCount) {
                        val lineStart = layout.getLineStart(lineIdx)
                        val lineEnd = layout.getLineEnd(lineIdx, visibleEnd = true)
                        val top = if (lineIdx == 0) -pad else layout.getLineTop(lineIdx)
                        val bottom = if (lineIdx == layout.lineCount - 1) size.height + pad else layout.getLineBottom(lineIdx)
                        val bandHeight = (bottom - top).coerceAtLeast(1f)

                        if (litChars >= lineEnd.toFloat()) {
                            // Baris ini sudah 100% menyala — pertahankan penuh
                            continue
                        } else if (litChars <= lineStart.toFloat()) {
                            // Baris ini belum tersentuh — hapus bersih dari lapisan lit
                            drawRect(
                                color = Color.Transparent,
                                topLeft = Offset(-pad, top),
                                size = androidx.compose.ui.geometry.Size(size.width + pad * 2f, bandHeight),
                                blendMode = BlendMode.Clear,
                            )
                        } else {
                            // Baris sedang disapu kiri -> kanan dengan tepi gradasi halus (liquid feather)
                            val isRtlLine = layout.getParagraphDirection(
                                lineStart.coerceIn(0, (totalLen - 1).coerceAtLeast(0)),
                            ) == androidx.compose.ui.text.style.ResolvedTextDirection.Rtl
                            val charFloor = floor(litChars).toInt().coerceIn(lineStart, (lineEnd - 1).coerceAtLeast(lineStart))
                            val charFrac = (litChars - charFloor.toFloat()).coerceIn(0f, 1f)
                            val box = layout.getBoundingBox(charFloor)
                            val charLeft = min(box.left, box.right)
                            val charRight = kotlin.math.max(box.left, box.right)
                            val charWidth = charRight - charLeft

                            if (isRtlLine) {
                                val sweepX = charRight - charWidth * charFrac
                                val fadeStart = (sweepX - featherPx * 0.45f).coerceAtLeast(-pad)
                                val fadeEnd = (sweepX + featherPx * 0.55f).coerceAtLeast(fadeStart + 2f)
                                // Bersihkan sisi kiri yang belum tersapu (RTL)
                                val clearLeftWidth = (fadeStart + pad).coerceAtLeast(0f)
                                if (clearLeftWidth > 0f) {
                                    drawRect(
                                        color = Color.Transparent,
                                        topLeft = Offset(-pad, top),
                                        size = androidx.compose.ui.geometry.Size(clearLeftWidth, bandHeight),
                                        blendMode = BlendMode.Clear,
                                    )
                                }
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Black),
                                        startX = fadeStart,
                                        endX = fadeEnd,
                                    ),
                                    topLeft = Offset(fadeStart, top),
                                    size = androidx.compose.ui.geometry.Size((fadeEnd - fadeStart).coerceAtLeast(1f), bandHeight),
                                    blendMode = BlendMode.DstIn,
                                )
                            } else {
                                val sweepX = charLeft + charWidth * charFrac
                                val fadeStart = (sweepX - featherPx * 0.55f).coerceAtLeast(-pad)
                                val fadeEnd = (sweepX + featherPx * 0.45f).coerceAtLeast(fadeStart + 2f)
                                // Gradasi lembut pada zona sapuan
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Black, Color.Transparent),
                                        startX = fadeStart,
                                        endX = fadeEnd,
                                    ),
                                    topLeft = Offset(fadeStart, top),
                                    size = androidx.compose.ui.geometry.Size((fadeEnd - fadeStart).coerceAtLeast(1f), bandHeight),
                                    blendMode = BlendMode.DstIn,
                                )
                                // Bersihkan sisi kanan setelah fadeEnd
                                val clearRightWidth = (size.width + pad - fadeEnd).coerceAtLeast(0f)
                                if (clearRightWidth > 0f) {
                                    drawRect(
                                        color = Color.Transparent,
                                        topLeft = Offset(fadeEnd, top),
                                        size = androidx.compose.ui.geometry.Size(clearRightWidth, bandHeight),
                                        blendMode = BlendMode.Clear,
                                    )
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
internal fun InstrumentalPulseDots(
    tint: Color,
    centered: Boolean,
    progress: Float = 0f,
    isPlaying: Boolean = true,
) {
    val phase = if (isPlaying) {
        val infinite = rememberInfiniteTransition(label = "instrumental_dots")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_500, easing = androidx.compose.animation.core.LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "interludePhase",
        ).value
    } else {
        0f
    }
    val finalePulse = if (progress >= 0.88f) {
        1f + 0.18f * kotlin.math.sin(((progress - 0.88f) / 0.12f) * Math.PI).toFloat().coerceAtLeast(0f)
    } else {
        1f
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = if (centered) Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            // Pengisian sekuensial 3 titik berdasarkan progres jeda (terinspirasi Mochy v10 LyricsInterludeDots)
            val dotStart = i / 3f
            val dotFill = ((progress - dotStart) * 3f).coerceIn(0f, 1f)
            val bobY = kotlin.math.sin(phase + i * 1.15f) * 2.2f
            val dotAlpha = (0.28f + 0.72f * dotFill).coerceIn(0.28f, 1f)
            val dotScale = (0.86f + 0.24f * dotFill) * finalePulse
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        alpha = dotAlpha
                        scaleX = dotScale
                        scaleY = dotScale
                        translationY = bobY
                    }
                    .clip(CircleShape)
                    .background(tint),
            )
        }
    }
}
