package com.xeno.mupa.core.designsystem.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.xeno.mupa.core.designsystem.theme.MupaSpacing

/**
 * Deretan di dalam daftar yang berjarak tepi, tapi digulir sampai tepi layar. Pasangkan dengan `contentPadding` selebar
 * [edge] supaya kartu pertamanya tetap sejajar dengan isi halaman.
 */
fun Modifier.mupaFullBleed(edge: Dp = MupaSpacing.ScreenHorizontal): Modifier = layout { measurable, constraints ->
    val extra = edge.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}
