package com.xeno.mupa.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Kepala halaman bertingkat: judul besar yang mengecil saat isinya digulir, dan isi yang melebur ke latar di tepi atas dan
 * bawah. Isinya digambar setinggi layar di belakang kepala ini, jadi tidak pernah terpotong garis lurus.
 */
object MupaFoldingPage {
    val HeaderHeight: Dp = 64.dp
    private val FoldDistance = 56.dp
    private const val SMALLEST = 0.58f

    /** Jarak isi dari tepi layar supaya baris pertama berada di bawah judul dan baris terakhir di atas navigasi. */
    @Composable
    fun contentPadding(horizontal: Dp, bottomExtra: Dp = 32.dp): PaddingValues = PaddingValues(
        start = horizontal,
        end = horizontal,
        top = statusBar() + HeaderHeight + 8.dp,
        bottom = navigationBar() + bottomExtra,
    )

    /** 0 di paling atas, 1 setelah digulir sejauh tinggi judul. Baca di tahap menggambar. */
    fun LazyListState.fold(density: Density): Float =
        if (firstVisibleItemIndex > 0) 1f else (firstVisibleItemScrollOffset / with(density) { FoldDistance.toPx() }).coerceIn(0f, 1f)

    /** Leburan tepi. Letakkan sesudah daftarnya, di dalam kotak yang sama. */
    @Composable
    fun BoxScope.Edges(list: LazyListState, background: Color = MaterialTheme.colorScheme.background) {
        val clear = background.copy(alpha = 0f)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusBar() + HeaderHeight + 20.dp)
                // Di paling atas belum ada yang lewat di belakang judul.
                .graphicsLayer { alpha = list.fold(this) }
                .background(Brush.verticalGradient(0f to background, 0.62f to background.copy(alpha = 0.95f), 1f to clear)),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(navigationBar() + 44.dp)
                .background(Brush.verticalGradient(0f to clear, 0.72f to background.copy(alpha = 0.94f), 1f to background)),
        )
    }

    @Composable
    fun Header(
        horizontal: Dp,
        modifier: Modifier = Modifier,
        navigation: @Composable () -> Unit,
        actions: @Composable RowScope.() -> Unit = {},
        title: @Composable () -> Unit = {},
    ) {
        Row(
            modifier.fillMaxWidth().padding(top = statusBar()).height(HeaderHeight).padding(horizontal = horizontal),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            navigation()
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { title() }
            actions()
        }
    }

    @Composable
    fun Title(text: String, list: LazyListState, modifier: Modifier = Modifier) {
        Text(
            text,
            modifier
                .semantics { heading() }
                .graphicsLayer {
                    val scale = 1f - (1f - SMALLEST) * list.fold(this)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
            style = MupaAppleCleanTokens.LargeTitleStyle,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    @Composable
    private fun statusBar(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    @Composable
    private fun navigationBar(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
}
