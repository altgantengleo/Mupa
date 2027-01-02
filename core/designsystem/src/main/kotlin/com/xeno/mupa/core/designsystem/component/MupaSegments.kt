package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import kotlin.math.max
import kotlin.math.min

/** Pilihan dengan kapsul cair, sama geraknya dengan chip di Beranda dan Pustaka. Indeks -1 berarti tidak ada yang terpilih. */
@Composable
fun MupaSegments(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val selectedInk = MaterialTheme.colorScheme.onPrimary
    val liquid = mupaAllowsLiquidMotion()
    // Tepi kapsul dalam satuan pilihan: pilihan ke-2 terbentang dari 2 sampai 3.
    val pill = remember { MupaLiquidSpan(selectedIndex.toFloat(), selectedIndex + 1f) }
    val visible = animateFloatAsState(if (selectedIndex >= 0) 1f else 0f, MupaMotion.effectsDefaultSpring(), label = "labPill")
    LaunchedEffect(selectedIndex, liquid) {
        if (selectedIndex < 0) return@LaunchedEffect
        pill.moveTo(selectedIndex.toFloat(), selectedIndex + 1f, animate = liquid && visible.value >= 0.05f, visibilityThreshold = 0.002f)
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(MupaRadii.Pill)
            .background(mupaAppleTonalFill())
            .padding(4.dp)
            .testTag("lab_segments")
            .drawBehind {
                if (visible.value < 0.01f) return@drawBehind
                val gap = 4.dp.toPx()
                val step = (size.width + gap) / options.size
                val squash = size.height * 0.5f * ((pill.length - 1f) * 0.16f).coerceIn(0f, 0.12f)
                val tall = size.height - squash * 2
                drawRoundRect(
                    accent.copy(alpha = accent.alpha * visible.value.coerceIn(0f, 1f)),
                    Offset(pill.start * step, squash),
                    Size((pill.length * step - gap).coerceAtLeast(tall), tall),
                    CornerRadius(tall / 2),
                )
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val isSelected = i == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(MupaRadii.Pill)
                    .semantics { selected = isSelected }
                    .clickable(role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                    // Warna tulisan mengikuti kapsul yang benar-benar menutupinya.
                    color = {
                        val covered = (min(pill.end, i + 1f) - max(pill.start, i.toFloat())).coerceIn(0f, 1f)
                        lerp(ink, selectedInk, covered * visible.value.coerceIn(0f, 1f))
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
