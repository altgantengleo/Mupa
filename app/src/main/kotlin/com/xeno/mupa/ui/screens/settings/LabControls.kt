package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaLiquidSpan
import com.xeno.mupa.core.designsystem.component.mupaAllowsLiquidMotion
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Komponen bersama Audio Lab, Efek & Reverb, dan Equalizer. */

@Composable
internal fun LabPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(mupaAppleTonalFill())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
internal fun LabHeading(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (action != null) {
            Text(
                action,
                Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 12.dp, vertical = 10.dp),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/**
 * Slider yang isinya tumbuh dari [neutral], jadi naik dan turun dari titik normal langsung terlihat. Ketukan, preset, dan
 * reset membuatnya meluncur ke nilai baru; selama ditarik ia menempel di jari.
 */
@Composable
internal fun LabSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    neutral: Float = range.start,
    onFinished: (() -> Unit)? = null,
) {
    val current = value.coerceIn(range.start, range.endInclusive)
    val valueColor by animateColorAsState(
        if (current == neutral) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        label = "labValueColor",
    )
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                valueText,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = valueColor,
            )
        }
        LabSliderTrack(label, valueText, value, range, onChange, neutral = neutral, onFinished = onFinished)
    }
}

/** Rel dan gagang cair [LabSlider] tanpa judul, untuk tempat yang sudah punya judulnya sendiri. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabSliderTrack(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    neutral: Float = range.start,
    steps: Int = 0,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    onFinished: (() -> Unit)? = null,
) {
    val haptics = LocalMupaHaptics.current
    val liquid = mupaAllowsLiquidMotion()
    val interaction = remember { MutableInteractionSource() }
    val dragged by interaction.collectIsDraggedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val grip = animateFloatAsState(if (dragged || pressed) 1f else 0f, spring(0.6f, Spring.StiffnessMedium), label = "labGrip")
    val accent = if (enabled) color else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f)
    val span = range.endInclusive - range.start
    val current = value.coerceIn(range.start, range.endInclusive)
    val origin = (neutral - range.start) / span
    // Dua tepi cair: depan melaju, belakang menyusul, jadi gagang memanjang searah gerak lalu merapat.
    val front = animateFloatAsState(
        targetValue = current,
        animationSpec = if (dragged || !liquid) spring(stiffness = Spring.StiffnessHigh) else MupaMotion.liquidEdgeSpring(true, span / 2_000f),
        visibilityThreshold = span / 2_000f,
        label = "labFront",
    )
    val back = animateFloatAsState(
        targetValue = current,
        animationSpec = if (!liquid) spring(stiffness = Spring.StiffnessHigh) else MupaMotion.liquidEdgeSpring(dragged, span / 2_000f),
        visibilityThreshold = span / 2_000f,
        label = "labBack",
    )
    var trackWidth by remember { mutableFloatStateOf(0f) }
    val state = remember(steps, range) { SliderState(current, steps, range) }
    state.value = current
    Slider(
        state = state,
        onValueChange = { next ->
            // Titik normal sedikit "lengket" supaya mudah kembali ke sana.
            val snapped = if (origin > 0f && abs(next - neutral) < span * 0.015f) neutral else next
            if (snapped != current) {
                if (snapped == neutral) haptics.confirm()
                onChange(snapped)
            }
        },
        enabled = enabled,
        onValueChangeFinished = onFinished,
        interactionSource = interaction,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                contentDescription = label
                stateDescription = valueText
            },
        thumb = {
            Box(
                Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        // Slider menaruh gagang di nilai akhir; selisihnya digeser balik supaya gagang ikut meluncur.
                        translationX = (front.value - current) / span * trackWidth
                    }
                    .testTag("lab_thumb")
                    .drawBehind {
                        val held = grip.value.coerceAtLeast(0f)
                        val limit = 56.dp.toPx()
                        val tail = ((back.value - front.value) / span * trackWidth).coerceIn(-limit, limit)
                        // Volume tetap: makin panjang makin tipis. Saat dipegang, tetesnya melebar.
                        val halfHeight = (11f + 1.5f * held).dp.toPx() * (1f - 0.30f * abs(tail) / limit)
                        val halfWidth = (11f + 5f * held).dp.toPx()
                        val left = center.x - halfWidth + min(tail, 0f)
                        val width = halfWidth * 2 + abs(tail)
                        val halo = 7.dp.toPx() * held
                        if (halo > 0.5f) {
                            drawRoundRect(
                                accent.copy(alpha = 0.18f),
                                Offset(left - halo, center.y - halfHeight - halo),
                                Size(width + halo * 2, (halfHeight + halo) * 2),
                                CornerRadius(halfHeight + halo),
                            )
                        }
                        drawRoundRect(accent, Offset(left, center.y - halfHeight), Size(width, halfHeight * 2), CornerRadius(halfHeight))
                    },
            )
        },
        track = {
            Canvas(Modifier.fillMaxWidth().height(22.dp).onSizeChanged { trackWidth = it.width.toFloat() }) {
                val h = (6f + 4f * grip.value).dp.toPx()
                val top = (size.height - h) / 2
                val round = CornerRadius(h / 2, h / 2)
                val at = (front.value - range.start) / span * size.width
                val zero = origin * size.width
                drawRoundRect(rail, Offset(0f, top), Size(size.width, h), round)
                drawRoundRect(accent, Offset(min(at, zero), top), Size(max(at, zero) - min(at, zero), h), round)
                if (origin > 0f) drawCircle(accent, 2.dp.toPx(), Offset(zero, top - 5.dp.toPx()))
            }
        },
    )
}

/** Pilihan dengan kapsul cair, sama geraknya dengan chip di Beranda dan Pustaka. Indeks -1 berarti tidak ada yang terpilih. */
@Composable
internal fun LabSegments(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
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
