package com.xeno.mupa.core.designsystem.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.LookScreenOverlay
import com.xeno.mupa.core.designsystem.theme.MupaLookSpec

/**
 * Lapisan tekstur layar 100% draw-phase dengan 1× drawRect memakai cached tiled ShaderBrush:
 * - 0 loop per-frame, 0 alokasi di 120 Hz.
 * - Otomatis nonaktif saat Performance Mode atau Thermal Saver aktif.
 * - Tanpa vignette hitam di atas artwork Full Player.
 */
@Composable
fun MupaScreenLookOverlay(
    lookSpec: MupaLookSpec,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val overlayType = lookSpec.screenOverlay
    if (overlayType == LookScreenOverlay.NONE || appearance.isPerformanceMode || isThermalSaver) return

    val tiledBrush = remember(overlayType) { buildOverlayTileBrush(overlayType) }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(brush = tiledBrush)
            },
    )
}

private fun buildOverlayTileBrush(overlayType: LookScreenOverlay): ShaderBrush {
    val tile = when (overlayType) {
        LookScreenOverlay.CRT_SCANLINES -> {
            // 4x8px tile: 1px gelap + 1px fosfor hijau super halus
            val bmp = ImageBitmap(4, 8)
            val c = Canvas(bmp)
            val darkPaint = Paint().apply { color = Color.Black.copy(alpha = 0.08f) }
            val greenPaint = Paint().apply { color = Color(0xFF39FF88).copy(alpha = 0.028f) }
            c.drawRect(0f, 0f, 4f, 2f, darkPaint)
            c.drawRect(0f, 4f, 4f, 5f, greenPaint)
            bmp
        }
        LookScreenOverlay.MANGA_HALFTONE -> {
            // 20x20px comic halftone dot tile (halus, tidak mengganggu keterbacaan)
            val bmp = ImageBitmap(20, 20)
            val c = Canvas(bmp)
            val dotPaint = Paint().apply { color = Color.White.copy(alpha = 0.026f) }
            c.drawCircle(androidx.compose.ui.geometry.Offset(5f, 5f), 1.4f, dotPaint)
            c.drawCircle(androidx.compose.ui.geometry.Offset(15f, 15f), 1.4f, dotPaint)
            bmp
        }
        LookScreenOverlay.ANALOG_GRAIN -> {
            // 16x16px brushed titanium + subtle warm analog grain tile
            val bmp = ImageBitmap(16, 16)
            val c = Canvas(bmp)
            val linePaint = Paint().apply { color = Color(0xFFFFD8A8).copy(alpha = 0.018f) }
            val speckPaint = Paint().apply { color = Color.White.copy(alpha = 0.014f) }
            c.drawRect(0f, 0f, 16f, 1f, linePaint)
            c.drawRect(0f, 8f, 16f, 9f, linePaint)
            c.drawRect(3f, 4f, 4f, 5f, speckPaint)
            c.drawRect(11f, 12f, 12f, 13f, speckPaint)
            bmp
        }
        LookScreenOverlay.NONE -> ImageBitmap(2, 2)
    }
    return ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}
