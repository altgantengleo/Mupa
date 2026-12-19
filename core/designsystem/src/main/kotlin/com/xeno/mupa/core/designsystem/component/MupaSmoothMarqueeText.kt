package com.xeno.mupa.core.designsystem.component

import android.os.Build
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver

/**
 * Mupa v7.2.4 — Mochy-Matched GPU Sub-Pixel Marquee Text (`basicMarquee`):
 * - Jika teks muat di layar: render statis biasa (**0** animasi, **0** offscreen layer, **0%** CPU).
 * - Jika teks terpotong: tahan `initialDelayMs` (**2,5 dtk**) -> geser GPU sub-pixel `Float` halus
 *   (`velocity = 26.dp/s`, identik Mochy `MorphingSongInfo`) -> diam `endPauseMs` (**2,5 dtk**) -> ulang.
 * - Tanpa rewind cepat & tanpa jitter snapping piksel `Int` dari `ScrollState.animateScrollTo`.
 * - Soft trailing edge fade (`BlendMode.DstIn`) aktif hanya ketika teks benar-benar terpotong.
 * - Otomatis berhenti saat paused / Mode Performa / Thermal Saver aktif.
 */
@Composable
fun MupaSmoothMarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Start,
    initialDelayMs: Long = 2_500L,
    endPauseMs: Long = 2_500L,
    scrollSpeedDpPerSec: Dp = 26.dp,
    @Suppress("UNUSED_PARAMETER") returnSpeedDpPerSec: Dp = 26.dp,
    edgeFadeWidth: Dp = 14.dp,
    isActive: Boolean = true,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    val allowMotion = isActive && !appearance.isPerformanceMode && !isThermalSaver && !isRobolectric

    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fadeWidthPx = with(density) { edgeFadeWidth.toPx() }.coerceAtLeast(8f)

    // Lebar teks penuh hasil layout tanpa terpotong (`basicMarquee` melonggarkan maxWidth saat mengukur).
    var fullWidth by remember(text, style) { mutableIntStateOf(0) }

    val boxAlignment = when (textAlign) {
        TextAlign.Center -> Alignment.Center
        TextAlign.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }

    val safeInitialDelay = initialDelayMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    val safeRepeatDelay = endPauseMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    Box(
        modifier = modifier,
        contentAlignment = boxAlignment,
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            textAlign = textAlign,
            onTextLayout = { fullWidth = it.size.width },
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = if (fullWidth > size.width + 0.5f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .drawWithCache {
                    val fadeW = fadeWidthPx.coerceAtMost(size.width * 0.25f)
                    val trailingBrush = if (isRtl) {
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startX = 0f,
                            endX = fadeW.coerceAtLeast(1f),
                        )
                    } else {
                        val startX = (size.width - fadeW).coerceAtLeast(0f)
                        Brush.horizontalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startX = startX,
                            endX = size.width.coerceAtLeast(startX + 1f),
                        )
                    }
                    onDrawWithContent {
                        drawContent()
                        if (fullWidth <= size.width + 0.5f || fadeW <= 1f) return@onDrawWithContent
                        if (isRtl) {
                            drawRect(
                                brush = trailingBrush,
                                topLeft = Offset.Zero,
                                size = Size(fadeW, size.height),
                                blendMode = BlendMode.DstIn,
                            )
                        } else {
                            val startX = (size.width - fadeW).coerceAtLeast(0f)
                            drawRect(
                                brush = trailingBrush,
                                topLeft = Offset(startX, 0f),
                                size = Size(fadeW, size.height),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    }
                }
                .basicMarquee(
                    iterations = if (allowMotion) Int.MAX_VALUE else 0,
                    initialDelayMillis = safeInitialDelay,
                    repeatDelayMillis = safeRepeatDelay,
                    velocity = scrollSpeedDpPerSec,
                ),
        )
    }
}
