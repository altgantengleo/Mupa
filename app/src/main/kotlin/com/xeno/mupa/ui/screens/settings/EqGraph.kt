package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.playback.MupaLiveSpectrum
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import kotlin.math.abs
import kotlin.math.roundToInt

private const val POINTS = 97
private const val RANGE_DB = 15f
private val LABELS = listOf("60", "250", "1k", "4k", "12k")

/**
 * Spektrum lagu yang sedang terdengar dengan kurva EQ di atasnya. Kurva dihitung dari filter yang dipakai mesin audio.
 * Bila [onGainChange] diisi, kelima titik bisa ditarik; ketuk dua kali mengembalikannya ke 0 dB.
 */
@Composable
internal fun EqGraph(
    gainsDb: List<Float>,
    subBassDb: Float,
    height: Dp,
    modifier: Modifier = Modifier,
    onGainChange: ((Int, Float) -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    val haptics = LocalMupaHaptics.current
    val latestGains by rememberUpdatedState(gainsDb)
    val latestChange by rememberUpdatedState(onGainChange)
    var activeBand by remember { mutableIntStateOf(-1) }
    var activeGain by remember { mutableFloatStateOf(0f) }

    val shown = List(FiveBandEqualizerProcessor.BAND_COUNT) { i ->
        animateFloatAsState(
            targetValue = if (activeBand == i) activeGain else gainsDb.getOrElse(i) { 0f },
            // Selama ditarik, titik harus menempel di jari.
            animationSpec = if (activeBand == i) spring(stiffness = Spring.StiffnessHigh) else spring(0.8f, Spring.StiffnessLow),
            label = "eqGain$i",
        )
    }
    val held = List(FiveBandEqualizerProcessor.BAND_COUNT) { i ->
        animateFloatAsState(if (activeBand == i) 1f else 0f, spring(0.6f, Spring.StiffnessMedium), label = "eqHeld$i")
    }
    val sub = animateFloatAsState(subBassDb, spring(0.9f, Spring.StiffnessLow), label = "eqSub")
    val frequencies = remember { FloatArray(POINTS) { MupaLiveSpectrum.frequencyAt(it / (POINTS - 1f)) } }
    val response = remember { FloatArray(POINTS) }
    val gains = remember { FloatArray(FiveBandEqualizerProcessor.BAND_COUNT) }
    val curve = remember { Path() }
    val area = remember { Path() }

    FxStageBox(modifier = modifier, height = height) {
        FxStageCanvas(
            animate = true,
            modifier = Modifier
                .testTag("eq_graph")
                .pointerInput(onGainChange != null) {
                    if (onGainChange == null) return@pointerInput
                    var tappedBand = -1
                    var tappedAt = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val band = ((down.position.x / size.width) * 5).toInt().coerceIn(0, 4)
                        val start = latestGains.getOrElse(band) { 0f }
                        val nodeY = size.height * (0.5f - start / RANGE_DB * 0.40f)
                        // Di luar jangkauan titik, sentuhan dibiarkan menggulir halaman.
                        if (abs(down.position.y - nodeY) > 52.dp.toPx()) return@awaitEachGesture
                        var overSlop = 0f
                        val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                            change.consume()
                            overSlop = over
                        }
                        if (drag == null) {
                            val isDouble = tappedBand == band && down.uptimeMillis - tappedAt < 320L
                            tappedBand = if (isDouble) -1 else band
                            tappedAt = down.uptimeMillis
                            if (isDouble && start != 0f) {
                                haptics.confirm()
                                latestChange?.invoke(band, 0f)
                            }
                            return@awaitEachGesture
                        }
                        activeGain = start
                        activeBand = band
                        fun moveBy(pixels: Float) {
                            val limit = FiveBandEqualizerProcessor.MAX_GAIN_DB
                            activeGain = (activeGain - pixels / (size.height * 0.40f) * RANGE_DB).coerceIn(-limit, limit)
                            val step = activeGain.roundToInt().toFloat()
                            if (step != latestGains.getOrElse(band) { 0f }) {
                                if (step == 0f) haptics.confirm() else haptics.tick()
                                latestChange?.invoke(band, step)
                            }
                        }
                        moveBy(overSlop)
                        try {
                            verticalDrag(drag.id) {
                                moveBy(it.positionChange().y)
                                it.consume()
                            }
                        } finally {
                            activeBand = -1
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            fun y(db: Float) = h * (0.5f - (db / RANGE_DB).coerceIn(-1.1f, 1.1f) * 0.40f)

            // Spektrum: batang membulat, makin tinggi makin terang.
            val slot = w / MupaLiveSpectrum.BANDS
            val bar = slot * 0.62f
            for (b in 0 until MupaLiveSpectrum.BANDS) {
                val level = MupaLiveSpectrum.bands[b]
                if (level < 0.01f) continue
                val tall = level * h * 0.86f
                drawRoundRect(
                    accent.copy(alpha = 0.10f + level * 0.26f),
                    Offset(b * slot + (slot - bar) / 2, h - tall),
                    Size(bar, tall + bar),
                    CornerRadius(bar / 2, bar / 2),
                )
            }

            if (onGainChange != null) {
                // Label frekuensi di bawah harus tetap terbaca di atas batang bass.
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, StageInk.copy(alpha = 0.9f)), startY = h - 56.dp.toPx(), endY = h))
            }

            for (db in intArrayOf(-10, 0, 10)) {
                drawLine(Color.White.copy(alpha = if (db == 0) 0.20f else 0.07f), Offset(0f, y(db.toFloat())), Offset(w, y(db.toFloat())), 1.dp.toPx())
            }

            for (i in gains.indices) gains[i] = shown[i].value
            FiveBandEqualizerProcessor.responseDb(gains, sub.value, frequencies, response)
            curve.rewind()
            area.rewind()
            area.moveTo(0f, y(0f))
            for (p in 0 until POINTS) {
                val x = w * p / (POINTS - 1f)
                val cy = y(response[p])
                if (p == 0) curve.moveTo(x, cy) else curve.lineTo(x, cy)
                area.lineTo(x, cy)
            }
            area.lineTo(w, y(0f))
            area.close()
            drawPath(area, accent.copy(alpha = 0.14f))
            drawPath(
                curve,
                Brush.horizontalGradient(0f to accent.copy(alpha = 0.35f), 0.08f to accent, 0.92f to accent, 1f to accent.copy(alpha = 0.35f)),
                style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            if (onGainChange != null) {
                for (i in gains.indices) {
                    val at = Offset(w * (0.1f + i * 0.2f), y(gains[i]))
                    drawLine(accent.copy(alpha = 0.35f), Offset(at.x, y(0f)), at, 1.5.dp.toPx())
                    val grown = held[i].value
                    if (grown > 0.01f) drawCircle(accent.copy(alpha = 0.22f * grown.coerceAtMost(1f)), (8f + 16f * grown).dp.toPx(), at)
                    drawCircle(StageInk, (11f + 2f * grown).dp.toPx(), at)
                    drawCircle(accent, (8f + 2f * grown).dp.toPx(), at)
                }
            }
        }
        if (onGainChange != null) {
            // Angka di atas, frekuensi di bawah. Tiap kolom juga bisa diatur lewat pembaca layar.
            Row(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                LABELS.forEachIndexed { i, label ->
                    val gain = gainsDb.getOrElse(i) { 0f }
                    val value = signedDb(gain)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("eq_band_$i")
                            .semantics(mergeDescendants = true) {
                                contentDescription = FiveBandEqualizerProcessor.BAND_LABELS[i]
                                stateDescription = "$value dB"
                                progressBarRangeInfo = ProgressBarRangeInfo(gain, -12f..12f, 23)
                                setProgress { wanted ->
                                    latestChange?.invoke(i, wanted.roundToInt().coerceIn(-12, 12).toFloat())
                                    true
                                }
                            },
                    ) {
                        Text(
                            value,
                            Modifier.fillMaxWidth().align(Alignment.TopCenter),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = if (gain.roundToInt() == 0) Color.White.copy(alpha = 0.6f) else accent,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            label,
                            Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

private val StageInk = Color(0xFF0B0D13)

internal fun signedDb(gain: Float): String {
    val whole = gain.roundToInt()
    return if (whole > 0) "+$whole" else "$whole"
}
