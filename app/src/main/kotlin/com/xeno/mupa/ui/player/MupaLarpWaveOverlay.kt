package com.xeno.mupa.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.xeno.mupa.performance.MupaAppLifecycle
import com.xeno.mupa.playback.LarpPreset
import kotlin.math.PI
import kotlin.math.sin

/**
 * Visual gelombang reaktif untuk LARP Mode v2.5 (Snowman Wave emerald hijau, Slowed biru, Nightcore pink, Warm Tape amber).
 * Otomatis berhenti saat dijeda atau layar mati (`MupaAppLifecycle.isForeground`) agar 0% baterai di background.
 */
@Composable
fun MupaLarpWaveOverlay(
    preset: LarpPreset,
    isPlaying: Boolean,
    alphaProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val isForeground by MupaAppLifecycle.isForeground.collectAsState()
    val animate = isPlaying && isForeground
    val phase = if (animate) {
        val transition = rememberInfiniteTransition(label = "larpWave")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (preset == LarpPreset.NIGHTCORE) 2400 else 3800,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "larpPhase",
        )
        value
    } else {
        0.6f
    }

    val waveColor = Color(preset.waveColorArgb)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = alphaProvider().coerceIn(0f, 1f) },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Aura lembut di bagian bawah layar
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.56f to Color.Transparent,
                    0.82f to waveColor.copy(alpha = 0.08f),
                    1.0f to waveColor.copy(alpha = 0.18f),
                ),
            ),
        )

        // 3 lapis gelombang sinus halus (efek Snowman Wave / ambient ribbon)
        val layers = listOf(
            Triple(0.76f, 18f, 0.30f),
            Triple(0.81f, 24f, 0.20f),
            Triple(0.86f, 14f, 0.14f),
        )
        layers.forEachIndexed { idx, (yFrac, ampPx, layerAlpha) ->
            val path = Path()
            val baseY = h * yFrac
            val freq = 1.6f + idx * 0.45f
            val layerPhase = phase * (if (idx % 2 == 0) 1f else -0.85f) + idx * 1.4f
            val steps = 42
            for (s in 0..steps) {
                val t = s.toFloat() / steps.toFloat()
                val x = w * t
                val envelope = sin(t * PI).toFloat()
                val y = baseY + sin(t * freq * 2.0 * PI + layerPhase).toFloat() * ampPx * envelope
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = waveColor.copy(alpha = layerAlpha),
                style = Stroke(width = (3.2f - idx * 0.7f), cap = StrokeCap.Round),
            )
        }
    }
}
