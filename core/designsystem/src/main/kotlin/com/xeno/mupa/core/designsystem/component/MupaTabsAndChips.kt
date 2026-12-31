package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.model.GlassStyle
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.model.AudioSourceType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii

@Composable
fun MupaSegmentedTabs(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minimal: Boolean = false,
) {
    val density = LocalDensity.current
    val haptics = LocalMupaHaptics.current
    val safeSelected = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val tabBounds = remember(items.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val indicatorLeftPx = remember { Animatable(0f) }
    val indicatorWidthPx = remember { Animatable(0f) }
    var hasInitializedIndicator by remember(items.size) { mutableStateOf(false) }

    val targetBounds = tabBounds[safeSelected]
    LaunchedEffect(safeSelected, targetBounds) {
        val bounds = targetBounds ?: return@LaunchedEffect
        if (!hasInitializedIndicator) {
            indicatorLeftPx.snapTo(bounds.first)
            indicatorWidthPx.snapTo(bounds.second)
            hasInitializedIndicator = true
        } else {
            coroutineScope {
                launch {
                    indicatorLeftPx.animateTo(
                        targetValue = bounds.first,
                        animationSpec = MupaMotion.emphasizedTween(280),
                    )
                }
                launch {
                    indicatorWidthPx.animateTo(
                        targetValue = bounds.second,
                        animationSpec = MupaMotion.emphasizedTween(280),
                    )
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val appearance = com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance.current
    val isLiquidFeel = !appearance.isOledMode &&
        (appearance.glassStyle == com.xeno.mupa.core.model.GlassStyle.LIQUID_PLUS ||
            appearance.themePreset == com.xeno.mupa.core.model.MupaThemePreset.LIQUID)

    val containerModifier = if (minimal) {
        // Gaya strip filter tenang tanpa kotak/bingkai berat (ideal untuk Beranda, Pustaka & Pencarian)
        modifier.padding(vertical = 2.dp)
    } else {
        modifier
            .mupaThemeCardSurface(shape = MupaRadii.Pill)
            .padding(4.dp)
    }

    Box(modifier = containerModifier) {
        // Kapsul indikator geser fluid (mengukur posisi & lebar tiap tab, meluncur halus tanpa overshoot)
        if (hasInitializedIndicator && indicatorWidthPx.value > 0f) {
            val pillWidthDp = with(density) { indicatorWidthPx.value.toDp() }
            val pillHeight = if (minimal) 36.dp else 38.dp
            Box(
                modifier = Modifier
                    .offset { IntOffset(x = indicatorLeftPx.value.roundToInt(), y = 0) }
                    .width(pillWidthDp)
                    .height(pillHeight)
                    .clip(MupaRadii.Pill)
                    .then(
                        when {
                            minimal && isLiquidFeel -> Modifier
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.White.copy(alpha = 0.14f),
                                            0.45f to primaryColor.copy(alpha = 0.14f),
                                            1.0f to Color.White.copy(alpha = 0.08f),
                                        ),
                                    ),
                                )
                                .border(
                                    width = 0.9.dp,
                                    brush = Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.60f),
                                            Color.White.copy(alpha = 0.10f),
                                            Color.White.copy(alpha = 0.36f),
                                        ),
                                    ),
                                    shape = MupaRadii.Pill,
                                )
                            minimal -> Modifier
                                .background(primaryColor.copy(alpha = 0.16f))
                                .border(1.dp, primaryColor.copy(alpha = 0.36f), MupaRadii.Pill)
                            isLiquidFeel -> Modifier
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to primaryColor.copy(alpha = 0.96f),
                                            0.55f to primaryColor.copy(alpha = 0.88f),
                                            1.0f to primaryColor.copy(alpha = 0.95f),
                                        ),
                                    ),
                                )
                                .border(
                                    width = 0.8.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.65f),
                                            Color.White.copy(alpha = 0.12f),
                                        ),
                                    ),
                                    shape = MupaRadii.Pill,
                                )
                            else -> Modifier.background(primaryColor)
                        },
                    ),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(if (minimal) 6.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, label ->
                val isSelected = index == safeSelected
                val targetFg = when {
                    minimal && isSelected -> if (isLiquidFeel) Color.White else primaryColor
                    minimal -> MaterialTheme.colorScheme.onSurfaceVariant
                    isSelected -> MupaPalette.LogoCharcoal
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val fg by animateColorAsState(
                    targetValue = targetFg,
                    animationSpec = MupaMotion.standardTween(190),
                    label = "segFg_$index",
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = if (minimal) 36.dp else 38.dp)
                        .onGloballyPositioned { coords ->
                            val x = coords.positionInParent().x
                            val w = coords.size.width.toFloat()
                            val prev = tabBounds[index]
                            if (prev == null || prev.first != x || prev.second != w) {
                                tabBounds[index] = x to w
                            }
                        }
                        .clip(MupaRadii.Pill)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.Tab) {
                            if (index != safeSelected) {
                                haptics.tick()
                            }
                            onSelect(index)
                        }
                        .padding(horizontal = if (minimal) 14.dp else 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Kontrol sumber tunggal (Streaming | Lokal) untuk Beranda, Cari, dan Pustaka (perbaikan N5).
 * Dilengkapi kapsul geser fluid halus kiri <-> kanan.
 */
@Composable
fun MupaSourceSwitch(
    activeSource: AudioSourceType,
    onSwitch: (AudioSourceType) -> Unit,
    modifier: Modifier = Modifier,
    onDarkOverlay: Boolean = false,
    useBackdropGlass: Boolean = false,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val haptics = LocalMupaHaptics.current
    val density = LocalDensity.current

    val containerTop = if (onDarkOverlay) {
        Color.White.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    }
    val containerBottom = if (onDarkOverlay) {
        Color.White.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)
    }
    val containerBorderTop = if (onDarkOverlay) {
        Color.White.copy(alpha = 0.44f)
    } else {
        Color.White.copy(alpha = 0.20f)
    }
    val containerBorderBottom = Color.White.copy(alpha = if (onDarkOverlay) 0.10f else 0.04f)
    val selectedIndex = if (activeSource == AudioSourceType.STREAMING) 0 else 1
    val dragPhysics = rememberMupaLiquidDragPhysics(
        initialValue = selectedIndex.toFloat(),
        valueRange = 0f..1f,
        pressedScale = 1.06f,
    )
    LaunchedEffect(selectedIndex) {
        if (kotlin.math.abs(dragPhysics.targetValue - selectedIndex.toFloat()) > 0.01f) {
            dragPhysics.animateTo(selectedIndex.toFloat(), withPulse = false)
        }
    }

    val latestActiveSource by androidx.compose.runtime.rememberUpdatedState(activeSource)
    val latestOnSwitch by androidx.compose.runtime.rememberUpdatedState(onSwitch)
    val travelPx = with(density) { 46.dp.toPx() }
    val dragSlopPx = with(density) { 5.dp.toPx() }
    val useLiquidThumb = appearance.glassStyle == GlassStyle.LIQUID_PLUS && !isThermalSaver
    val primaryColor = MaterialTheme.colorScheme.primary

    val switchInner: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .pointerInput(travelPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startFraction = dragPhysics.value
                        var didDrag = false
                        var latestFraction = startFraction
                        dragPhysics.onPressStart()

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    val targetSource = if (didDrag) {
                                        if (latestFraction >= 0.5f) AudioSourceType.LOCAL else AudioSourceType.STREAMING
                                    } else {
                                        val halfW = size.width / 2f
                                        if (change.position.x >= halfW) AudioSourceType.LOCAL else AudioSourceType.STREAMING
                                    }
                                    val targetIdx = if (targetSource == AudioSourceType.STREAMING) 0f else 1f
                                    dragPhysics.onRelease(targetIdx)
                                    if (targetSource != latestActiveSource) {
                                        haptics.tick()
                                        latestOnSwitch(targetSource)
                                    }
                                    break
                                }
                                val dx = change.position.x - startX
                                if (!didDrag && abs(dx) >= dragSlopPx) {
                                    didDrag = true
                                }
                                if (didDrag) {
                                    change.consume()
                                    latestFraction = (startFraction + dx / travelPx).coerceIn(0f, 1f)
                                    dragPhysics.onDragTo(latestFraction, change.uptimeMillis)
                                }
                            }
                        } catch (_: Throwable) {
                            dragPhysics.onRelease(if (latestActiveSource == AudioSourceType.STREAMING) 0f else 1f)
                        }
                    }
                }
                .padding(3.dp),
        ) {
            // Draw-phase only (0 rekomposisi/frame di 120 Hz!) — pil kaca cair + gel-squish
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = dragPhysics.value * travelPx
                        scaleX = dragPhysics.squishedScaleX(maxStretch = 0.12f)
                        scaleY = dragPhysics.squishedScaleY(maxSquish = 0.10f)
                    }
                    .size(width = 44.dp, height = 36.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        val pressP = dragPhysics.pressProgress
                        if (useLiquidThumb && pressP > 0.02f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.White.copy(alpha = (0.34f + 0.50f * (1f - pressP)).coerceIn(0f, 1f)),
                                        0.45f to primaryColor.copy(alpha = (1f - pressP * 0.60f).coerceIn(0.36f, 1f)),
                                        1.0f to Color(0xFFC6EEFF).copy(alpha = (0.28f + 0.40f * (1f - pressP)).coerceIn(0f, 1f)),
                                    ),
                                ),
                            )
                            val strokePx = 1.dp.toPx()
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.85f * pressP),
                                        primaryColor.copy(alpha = 0.35f * pressP),
                                        Color(0xFFC6EEFF).copy(alpha = 0.45f * pressP),
                                    ),
                                ),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                                style = Stroke(width = strokePx),
                            )
                        } else {
                            drawRect(color = primaryColor)
                        }
                    },
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val streamingDesc = com.xeno.mupa.core.designsystem.theme.mupaTr("Mode Streaming (Awan)", "Streaming Mode (Cloud)", "在线模式（云端）")
                val localDesc = com.xeno.mupa.core.designsystem.theme.mupaTr("Mode Lokal (Ponsel)", "Local Mode (Device)", "本地模式（设备）")
                val options = remember(streamingDesc, localDesc) {
                    listOf(
                        AudioSourceType.STREAMING to Pair(Icons.Rounded.Cloud, streamingDesc),
                        AudioSourceType.LOCAL to Pair(Icons.Rounded.Smartphone, localDesc),
                    )
                }
                options.forEach { (source, pair) ->
                    val isSelected = activeSource == source
                    val tint by animateColorAsState(
                        targetValue = when {
                            isSelected -> MupaPalette.LogoCharcoal
                            onDarkOverlay -> MupaPalette.TextPrimary.copy(alpha = 0.86f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = MupaMotion.standardTween(160),
                        label = "mupaSourceTint_${source.name}",
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 36.dp)
                            .clip(CircleShape)
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                                contentDescription = pair.second
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = pair.first,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }

    if (useBackdropGlass) {
        MupaGlassSurface(
            modifier = modifier.testTag("mupa_source_switch"),
            shape = CircleShape,
            cornerRadiusDp = 21.dp,
            interactive = true,
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0C1018).copy(alpha = 0.36f),
                                    Color(0xFF07090F).copy(alpha = 0.44f),
                                ),
                            ),
                        )
                    },
            )
            switchInner()
        }
    } else {
        Box(
            modifier = modifier
                .testTag("mupa_source_switch")
                .clip(CircleShape)
                .drawBehind {
                    val r = size.height / 2f
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(containerTop, containerBottom)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(containerBorderTop, containerBorderBottom)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                        style = Stroke(width = 0.65.dp.toPx()),
                    )
                },
        ) {
            switchInner()
        }
    }
}

/** Satu baris chip yang dapat di-scroll horizontal (perbaikan B9: tidak pernah membungkus ke baris kedua). */
@Composable
fun MupaChipRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun MupaFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    val unselectedBg = mupaAppleTonalFill()
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else unselectedBg,
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "chipBg_$label",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "chipFg_$label",
    )
    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(MupaRadii.Pill)
            .background(bg)
            .semantics { this.selected = selected }
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaFilterSheet(
    visible: Boolean,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    extraToggleLabel: String? = null,
    extraToggleChecked: Boolean = false,
    onExtraToggleChange: ((Boolean) -> Unit)? = null,
) {
    if (!visible) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            if (extraToggleLabel != null && onExtraToggleChange != null) {
                MupaSettingRow(
                    title = extraToggleLabel,
                    subtitle = null,
                    checked = extraToggleChecked,
                    onCheckedChange = onExtraToggleChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            options.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MupaRadii.ArtworkSmall)
                        .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable {
                            onSelect(idx)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr("Dipilih", "Selected", "已选中"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
