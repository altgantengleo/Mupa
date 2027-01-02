package com.xeno.mupa.ui.collection

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaActionSheet
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaSheetRow
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.model.Track

/** Pilihan koleksi, dari bawah layar seperti pilihan lagu. */
@Composable
internal fun CollectionMenuSheet(shown: CollectionContent, items: List<CollectionMenuItem>, onDismiss: () -> Unit) {
    MupaActionSheet(
        title = shown.title,
        onDismiss = onDismiss,
        leading = {
            val shape = RoundedCornerShape(12.dp)
            if (shown.pictures.size > 1) MupaCollageCover(shown.pictures, 52.dp, shape = shape) else MupaArtworkBox(shown.pictures.firstOrNull(), null, 52.dp, shape)
        },
    ) { close ->
        val danger = MaterialTheme.colorScheme.error
        items.forEach { item ->
            if (item.isDanger) {
                MupaSheetRow(item.icon, item.label, { close(item.onClick) }, color = danger, iconColor = danger)
            } else {
                MupaSheetRow(item.icon, item.label, { close(item.onClick) })
            }
        }
    }
}

/** Contoh: "10 lagu, 38 menit" atau "10 lagu · Playlist Pintar". */
internal fun collectionSummary(tracks: List<Track>, kind: String = ""): String {
    val count = mupaText("${tracks.size} lagu", if (tracks.size == 1) "1 song" else "${tracks.size} songs", "${tracks.size} 首歌曲")
    return when {
        kind.isNotEmpty() -> "$count · $kind"
        // Sebagian lagu impor tidak punya durasi; jumlah yang salah lebih buruk daripada tidak ada.
        tracks.any { it.durationMs <= 0L } -> count
        else -> "$count, ${playTime(tracks.sumOf { it.durationMs })}"
    }
}

private fun playTime(ms: Long): String {
    val minutes = ((ms + 30_000L) / 60_000L).coerceAtLeast(1L)
    val hours = minutes / 60
    val left = minutes % 60
    return when {
        hours == 0L -> mupaText("$minutes menit", "$minutes min", "$minutes 分钟")
        left == 0L -> mupaText("$hours jam", "$hours hr", "$hours 小时")
        else -> mupaText("$hours jam $left menit", "$hours hr $left min", "$hours 小时 $left 分钟")
    }
}
