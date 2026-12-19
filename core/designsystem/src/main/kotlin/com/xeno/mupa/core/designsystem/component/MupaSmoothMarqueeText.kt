package com.xeno.mupa.core.designsystem.component

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Mupa v7.2.2 — Smooth Pause-Loop Marquee Text untuk judul lagu panjang:
 * - Jika teks muat di layar: render statis biasa (**0** animasi, **0** offscreen layer, **0%** CPU).
 * - Jika teks terpotong: tahan `initialDelayMs` (2,2 dtk) -> geser halus kecepatan konstan (`scrollSpeedDpPerSec`)
 *   sampai 100% akhir judul terlihat -> **diam `endPauseMs` (2,6 dtk)** -> geser halus kembali ke awal -> ulang.
 * - Soft edge fade (`BlendMode.DstIn`) muncul hanya pada sisi yang benar-benar terpotong.
 * - Otomatis berhenti saat Mode Performa / Thermal Saver aktif agar hemat baterai & bebas jitter.
 */
@Composable
fun MupaSmoothMarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Start,
    initialDelayMs: Long = 2_200L,
    endPauseMs: Long = 2_600L,
    scrollSpeedDpPerSec: Dp = 36.dp,
    returnSpeedDpPerSec: Dp = 54.dp,
    edgeFadeWidth: Dp = 18.dp,
    isActive: Boolean = true,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    val allowMotion = isActive && !appearance.isPerformanceMode && !isThermalSaver && !isRobolectric

    val density = LocalDensity.current
    val forwardPxPerSec = with(density) { scrollSpeedDpPerSec.toPx() }.coerceAtLeast(16f)
    val returnPxPerSec = with(density) { returnSpeedDpPerSec.toPx() }.coerceAtLeast(24f)
    val fadeWidthPx = with(density) { edgeFadeWidth.toPx() }.coerceAtLeast(8f)

    val scrollState = rememberScrollState()
    val maxScrollPx by remember {
        derivedStateOf {
            val raw = scrollState.maxValue
            if (raw == Int.MAX_VALUE) 0 else raw.coerceAtLeast(0)
        }
    }

    LaunchedEffect(text, style, maxScrollPx, allowMotion) {
        scrollState.scrollTo(0)
        val dist = maxScrollPx
        if (!allowMotion || dist <= 1) return@LaunchedEffect

        val forwardMs = ((dist / forwardPxPerSec) * 1_000f).roundToInt().coerceIn(900, 14_000)
        val returnMs = ((dist / returnPxPerSec) * 1_000f).roundToInt().coerceIn(700, 8_000)

        while (true) {
            delay(initialDelayMs)
            scrollState.animateScrollTo(
                value = dist,
                animationSpec = tween(durationMillis = forwardMs, easing = LinearEasing),
            )
            // Tahan 2-3 detik setelah seluruh ujung judul terlihat agar mudah dibaca
            delay(endPauseMs)
            scrollState.animateScrollTo(
                value = 0,
                animationSpec = tween(durationMillis = returnMs, easing = LinearEasing),
            )
        }
    }

    val boxAlignment = when (textAlign) {
        TextAlign.Center -> Alignment.Center
        TextAlign.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = if (maxScrollPx > 1) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                drawContent()
                val maxOff = maxScrollPx.toFloat()
                if (maxOff <= 1f) return@drawWithContent
                val curOffset = scrollState.value.toFloat()
                val leftFrac = (curOffset / fadeWidthPx).coerceIn(0f, 1f)
                val rightFrac = ((maxOff - curOffset) / fadeWidthPx).coerceIn(0f, 1f)
                val fadeW = fadeWidthPx.coerceAtMost(size.width * 0.25f)
                if (leftFrac > 0.01f && fadeW > 1f) {
                    val lw = fadeW * leftFrac
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startX = 0f,
                            endX = lw,
                        ),
                        size = Size(lw, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (rightFrac > 0.01f && fadeW > 1f) {
                    val rw = fadeW * rightFrac
                    val startX = (size.width - rw).coerceAtLeast(0f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startX = startX,
                            endX = size.width,
                        ),
                        topLeft = Offset(startX, 0f),
                        size = Size(rw, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
        contentAlignment = boxAlignment,
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            textAlign = textAlign,
            modifier = Modifier.horizontalScroll(scrollState, enabled = false),
        )
    }
}
