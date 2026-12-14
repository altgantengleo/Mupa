package com.xeno.mupa.core.designsystem.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.xeno.mupa.core.designsystem.theme.LookScreenOverlay
import com.xeno.mupa.core.designsystem.theme.MupaLookSpec

/**
 * Lapisan tekstur layar 100% draw-phase (0 alokasi per-frame, 120 Hz friendly, tidak menghalangi sentuhan).
 * Memberi nuansa CRT Scanlines, Manga Halftone, atau Analog Film Grain sesuai Look Theme aktif.
 */
@Composable
fun MupaScreenLookOverlay(
    lookSpec: MupaLookSpec,
    modifier: Modifier = Modifier,
) {
    if (lookSpec.screenOverlay == LookScreenOverlay.NONE) return

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val vignetteBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.24f),
                    ),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = (maxOf(w, h) * 0.72f).coerceAtLeast(1f),
                )
                val scanStepPx = 3.5f * density
                val dotStepPx = 11f * density
                onDrawBehind {
                    when (lookSpec.screenOverlay) {
                        LookScreenOverlay.CRT_SCANLINES -> {
                            val lineColor = Color(0xFF39FF88).copy(alpha = 0.032f)
                            val darkLine = Color.Black.copy(alpha = 0.085f)
                            var y = 0f
                            var idx = 0
                            while (y < h) {
                                drawRect(
                                    color = if (idx % 2 == 0) darkLine else lineColor,
                                    topLeft = Offset(0f, y),
                                    size = Size(w, 1f * density),
                                )
                                y += scanStepPx
                                idx++
                            }
                            drawRect(brush = vignetteBrush)
                        }
                        LookScreenOverlay.MANGA_HALFTONE -> {
                            // Titik halftone komik halus hanya di sudut kanan atas & kiri bawah
                            val dotColor = Color.White.copy(alpha = 0.055f)
                            val cornerW = w * 0.36f
                            val cornerH = h * 0.16f
                            var y = dotStepPx * 0.5f
                            while (y < cornerH) {
                                val fadeY = 1f - (y / cornerH)
                                var x = w - cornerW
                                while (x < w) {
                                    val fadeX = ((x - (w - cornerW)) / cornerW).coerceIn(0f, 1f)
                                    val r = (1.6f * density * fadeX * fadeY).coerceAtLeast(0f)
                                    if (r > 0.45f) {
                                        drawCircle(color = dotColor, radius = r, center = Offset(x, y))
                                    }
                                    x += dotStepPx
                                }
                                y += dotStepPx
                            }
                        }
                        LookScreenOverlay.ANALOG_GRAIN -> {
                            // Garis brushed horizontal super halus + tepi hangat ala panel Walkman Hi-Fi
                            val grainColor = Color(0xFFFFD8A8).copy(alpha = 0.018f)
                            val step = 6f * density
                            var y = 0f
                            while (y < h) {
                                drawRect(
                                    color = grainColor,
                                    topLeft = Offset(0f, y),
                                    size = Size(w, 0.75f * density),
                                )
                                y += step
                            }
                            drawRect(brush = vignetteBrush)
                        }
                        LookScreenOverlay.NONE -> Unit
                    }
                }
            },
    )
}
