package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val TAU = (2 * PI).toFloat()

/** Gambar kecil satu efek. Bentuk dan geraknya memakai nilai yang sedang diatur; saat mati ia abu dan diam. */
internal enum class LabGlyph {
    REVERB {
        override fun DrawScope.paint(config: MupaAudioFxConfig, ink: Color, time: Float, energy: Float) {
            val c = Offset(13f, 31f)
            val reach = 11f + 13f * config.reverb.mix
            drawCircle(ink, 2.8f, c)
            for (i in 0 until 3) {
                val p = if (energy > 0.02f) (time * 0.3f + i / 3f) % 1f else (i + 0.6f) / 3.4f
                val r = 6f + p * reach
                val alpha = 0.55f + ((1f - p) * min(1f, p * 6f) - 0.55f) * energy
                drawArc(ink, -90f, 90f, false, c - Offset(r, r), Size(r * 2, r * 2), alpha, LINE)
            }
        }
    },
    SPATIAL {
        override fun DrawScope.paint(config: MupaAudioFxConfig, ink: Color, time: Float, energy: Float) {
            drawCircle(ink, 3.6f, MIDDLE)
            val away = 3f + energy * config.spatial.amount * (3f + 2.9f * sin(time * 1.3f))
            for (side in -1..1 step 2) {
                for (k in 0..1) {
                    val c = MIDDLE + Offset(side * (away + k * 4.5f), 0f)
                    drawArc(ink, if (side > 0) -51f else 129f, 102f, false, c - Offset(7f, 7f), Size(14f, 14f), if (k == 0) 1f else 0.45f, LINE)
                }
            }
        }
    },
    ORBIT {
        override fun DrawScope.paint(config: MupaAudioFxConfig, ink: Color, time: Float, energy: Float) {
            val angle = time * TAU * config.eightD.rotationSpeedHz + 0.8f
            val rx = 8f + 7f * config.eightD.depth
            val dot = Offset(22f + cos(angle) * rx, 22f + sin(angle) * 5.5f)
            rotate(-11f, MIDDLE) {
                drawOval(ink, Offset(22f - rx, 16.5f), Size(rx * 2, 11f), 0.45f, THIN)
                if (sin(angle) < 0) drawCircle(ink, 3.2f + sin(angle), dot)
                drawCircle(ink, 4.6f, MIDDLE)
                if (sin(angle) >= 0) drawCircle(ink, 3.2f + sin(angle), dot)
            }
        }
    },
    LOUDNESS {
        override fun DrawScope.paint(config: MupaAudioFxConfig, ink: Color, time: Float, energy: Float) {
            val push = 0.3f + 0.3f * (config.loudness.boostDb / 6f).coerceIn(0f, 1f)
            for (i in 0 until 4) {
                val v = 0.42f + push * energy * (0.5f + 0.5f * sin(time * (2.1f + i * 0.5f) + i * 1.4f)) + 0.1f * (i % 2)
                val x = 12f + i * 6.7f
                drawLine(ink, Offset(x, 32f), Offset(x, 32f - v * 20f), 3.6f, StrokeCap.Round)
            }
        }
    },
    SEAT {
        override fun DrawScope.paint(config: MupaAudioFxConfig, ink: Color, time: Float, energy: Float) {
            drawLine(ink, Offset(11f, 28f), Offset(33f, 28f), 2f, StrokeCap.Round, alpha = 0.45f)
            for (x in intArrayOf(11, 33)) drawRoundRect(ink, Offset(x - 2.5f, 11f), Size(5f, 8f), CornerRadius(2f))
            drawCircle(ink, 4f, Offset(22f + 9f * config.seatPan.pan.coerceIn(-1f, 1f) * energy, 28f - 4f * config.seatPan.depth.coerceIn(-1f, 1f) * energy))
        }
    }, ;

    /** Digambar di kotak 44 × 44. */
    protected abstract fun DrawScope.paint(config: MupaAudioFxConfig, ink: Color, time: Float, energy: Float)

    fun DrawScope.render(config: MupaAudioFxConfig, time: Float, energy: Float) {
        scale(size.minDimension / 44f, Offset.Zero) { paint(config, labGlyphColor(energy), time, energy) }
    }

    private companion object {
        val MIDDLE = Offset(22f, 22f)
        val LINE = Stroke(2f, cap = StrokeCap.Round)
        val THIN = Stroke(1.8f)
    }
}

@Composable
internal fun LabGlyphBox(glyph: LabGlyph, config: MupaAudioFxConfig, isOn: Boolean, ticker: FxStageTicker, modifier: Modifier = Modifier) {
    val energy by animateFloatAsState(if (isOn) 1f else 0f, tween(360), label = "glyphEnergy")
    Canvas(
        modifier
            .size(44.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    ) {
        // Jamnya hanya dibaca saat menyala, jadi efek yang mati tidak digambar ulang.
        val time = if (energy > 0f) ticker.read().timeSec else 0f
        with(glyph) { render(config, time + 2f + glyph.ordinal, energy) }
    }
}
