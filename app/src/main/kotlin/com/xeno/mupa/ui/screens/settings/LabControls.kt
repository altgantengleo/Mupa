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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaRadii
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
@OptIn(ExperimentalMaterial3Api::class)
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
    val haptics = LocalMupaHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val dragged by interaction.collectIsDraggedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val grip = animateFloatAsState(if (dragged || pressed) 1f else 0f, spring(0.6f, Spring.StiffnessMedium), label = "labGrip")
    val accent = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f)
    val span = range.endInclusive - range.start
    val current = value.coerceIn(range.start, range.endInclusive)
    val origin = (neutral - range.start) / span
    val shown = animateFloatAsState(
        targetValue = current,
        animationSpec = if (dragged) spring(stiffness = Spring.StiffnessHigh) else spring(0.8f, Spring.StiffnessMediumLow),
        visibilityThreshold = span / 2_000f,
        label = "labValue",
    )
    var trackWidth by remember { mutableFloatStateOf(0f) }
    val valueColor by animateColorAsState(
        if (current == neutral) MaterialTheme.colorScheme.onSurfaceVariant else accent,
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
        Slider(
            value = current,
            onValueChange = { next ->
                // Titik normal sedikit "lengket" supaya mudah kembali ke sana.
                val snapped = if (origin > 0f && kotlin.math.abs(next - neutral) < span * 0.015f) neutral else next
                if (snapped != current) {
                    if (snapped == neutral) haptics.confirm()
                    onChange(snapped)
                }
            },
            onValueChangeFinished = onFinished,
            valueRange = range,
            interactionSource = interaction,
            modifier = Modifier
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
                            translationX = (shown.value.coerceIn(range) - current) / span * trackWidth
                            scaleX = 1f + 0.14f * grip.value
                            scaleY = scaleX
                        }
                        .testTag("lab_thumb")
                        .drawBehind {
                            val held = grip.value.coerceIn(0f, 1f)
                            drawCircle(accent.copy(alpha = 0.18f * held), size.minDimension / 2 + 8.dp.toPx() * held)
                        }
                        .background(accent, CircleShape),
                )
            },
            track = {
                Canvas(Modifier.fillMaxWidth().height(22.dp).onSizeChanged { trackWidth = it.width.toFloat() }) {
                    val h = (6f + 4f * grip.value).dp.toPx()
                    val top = (size.height - h) / 2
                    val round = CornerRadius(h / 2, h / 2)
                    val at = (shown.value.coerceIn(range) - range.start) / span * size.width
                    val zero = origin * size.width
                    drawRoundRect(rail, Offset(0f, top), Size(size.width, h), round)
                    drawRoundRect(accent, Offset(min(at, zero), top), Size(max(at, zero) - min(at, zero), h), round)
                    if (origin > 0f) drawCircle(accent, 2.dp.toPx(), Offset(zero, top - 5.dp.toPx()))
                }
            },
        )
    }
}

@Composable
internal fun LabSegments(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier.fillMaxWidth().clip(MupaRadii.Pill).background(mupaAppleTonalFill()).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val isSelected = i == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(MupaRadii.Pill)
                    .background(if (isSelected) accent else Color.Transparent)
                    .semantics { selected = isSelected }
                    .clickable(role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
