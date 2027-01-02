package com.xeno.mupa.core.designsystem.component

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Deretan yang bisa digeser melebur di tepi yang masih ada isinya, jadi chip terakhir tidak tampak terpotong. */
fun Modifier.mupaFadingEdges(scroll: ScrollState, width: Dp = 22.dp): Modifier = this
    .graphicsLayer {
        val canScroll = scroll.maxValue in 1 until Int.MAX_VALUE
        compositingStrategy = if (canScroll) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }
    .drawWithContent {
        drawContent()
        if (scroll.maxValue !in 1 until Int.MAX_VALUE) return@drawWithContent
        // Lebar leburannya ikut sisa gulir, supaya muncul dan hilang tanpa lompat.
        val start = minOf(scroll.value.toFloat(), width.toPx())
        val end = minOf((scroll.maxValue - scroll.value).toFloat(), width.toPx())
        if (start > 0f) {
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, start), size = Size(start, size.height), blendMode = BlendMode.DstIn)
        }
        if (end > 0f) {
            val x = size.width - end
            drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), x, size.width), Offset(x, 0f), Size(end, size.height), blendMode = BlendMode.DstIn)
        }
    }
