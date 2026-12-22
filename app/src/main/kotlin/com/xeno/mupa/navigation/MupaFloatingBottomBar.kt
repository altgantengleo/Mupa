package com.xeno.mupa.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import android.os.Build
import com.xeno.mupa.R
import com.xeno.mupa.core.designsystem.component.MupaGlassLuminance
import com.xeno.mupa.core.designsystem.component.MupaGlassSurface
import com.xeno.mupa.core.designsystem.component.mupaOpticalLiquidGlass
import com.xeno.mupa.core.designsystem.component.rememberMupaLiquidDragPhysics
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaBackdropState
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.GlassStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating Bottom Navigation 4 Tab (Beranda, Cari, Pustaka, Akun) bergaya Mupa v1.8:
 * - Ketuk tab berbeda -> pindah tab; ketuk tab aktif -> smooth scroll kembali ke atas.
 * - Tahan ~180ms atau tahan + geser -> muncul Liquid Glass Lens (loupe) kecil yang bisa
 *   digeser bebas melintasi tab dengan pembesaran optik & getaran haptik halus.
 * - Tanpa spring overshoot (memakai Emphasized Decelerate) & 0% beban GPU saat diam.
 */
@Composable
fun MupaFloatingBottomBar(
    currentDestination: MupaTopLevelDestination,
    onSelectDestination: (MupaTopLevelDestination) -> Unit,
    onReselectDestination: (MupaTopLevelDestination) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val destinations = remember { MupaTopLevelDestination.entries }
    val selectedIndex = destinations.indexOf(currentDestination).coerceAtLeast(0)
    val appearance = LocalMupaAppearance.current
    val haptics = LocalMupaHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val latestCurrent by rememberUpdatedState(currentDestination)
    val latestOnSelect by rememberUpdatedState(onSelectDestination)
    val latestOnReselect by rememberUpdatedState(onReselectDestination)

    val primaryAccent = MaterialTheme.colorScheme.primary
    val indicatorColor = primaryAccent.copy(alpha = 0.18f)
    val activeContentColor = primaryAccent
    val inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant

    val mupaStrings = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
    val navContentDescription = mupaStrings.navContentDesc

    // State Liquid Lens saat pengguna menahan & menggeser di atas nav bar
    var isLensActive by remember { mutableStateOf(false) }
    var lensCenterXPx by remember { mutableFloatStateOf(0f) }
    val dragPhysics = rememberMupaLiquidDragPhysics(
        initialValue = selectedIndex.toFloat(),
        valueRange = 0f..(destinations.size - 1).toFloat(),
        pressedScale = 1.05f,
    )

    val lensScale by animateFloatAsState(
        targetValue = if (isLensActive) 1.04f else 1f,
        animationSpec = MupaMotion.emphasizedTween(160),
        label = "bottomNavLensScale",
    )
    val lensAlpha by animateFloatAsState(
        targetValue = if (isLensActive) 1f else 0f,
        animationSpec = MupaMotion.standardTween(150),
        label = "bottomNavLensAlpha",
    )

    // Reusable Path & Paint untuk draw-phase clipping (0 alokasi per frame di 120Hz)
    val baseLensPath = remember { Path() }
    val portalLensPath = remember { Path() }
    val crossfadePaint = remember { Paint() }

    val backdropState = LocalMupaBackdropState.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val useOpticalLoupe = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        appearance.glassStyle == GlassStyle.LIQUID_PLUS &&
        appearance.shouldUseBlurEffect &&
        !isThermalSaver &&
        backdropState != null &&
        backdropState.isCaptureActive

    MupaGlassSurface(
        shape = MupaRadii.FloatingNavBar,
        cornerRadiusDp = 32.dp,
        interactive = true,
        pressedScale = 1.0f,
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .height(64.dp)
            .semantics { contentDescription = navContentDescription },
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            val slotWidth = maxWidth / destinations.size
            val slotWidthPx = with(density) { slotWidth.toPx() }.coerceAtLeast(1f)
            val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val dragActivateSlopPx = with(density) { 10.dp.toPx() }
            val lensExtraWidthDp = 6.dp
            val lensWidthDp = slotWidth + lensExtraWidthDp
            val lensWidthPx = with(density) { lensWidthDp.toPx() }
            val halfLensPx = lensWidthPx / 2f

            val indicatorOffsetX by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationShortMs),
                label = "bottomNavIndicatorOffset",
            )

            // 1. Indikator pil normal (memudar halus ketika Liquid Lens aktif — tetap aktif di Mode OLED 3.0)
            val isLiquidPill = appearance.glassStyle == GlassStyle.LIQUID_PLUS
            Box(
                modifier = Modifier
                    .offset { IntOffset(x = indicatorOffsetX.roundToPx(), y = 0) }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer { alpha = 1f - lensAlpha * 0.85f }
                    .clip(MupaRadii.Pill)
                    .then(
                        if (isLiquidPill) {
                            Modifier
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.White.copy(alpha = 0.14f),
                                            0.22f to Color.White.copy(alpha = 0.04f),
                                            0.78f to primaryAccent.copy(alpha = 0.10f),
                                            1.0f to Color.White.copy(alpha = 0.12f),
                                        ),
                                    ),
                                )
                                .border(
                                    width = 0.9.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.70f),
                                            Color.White.copy(alpha = 0.08f),
                                            Color(0xFFC8EEFF).copy(alpha = 0.26f),
                                            Color.White.copy(alpha = 0.45f),
                                        ),
                                    ),
                                    shape = MupaRadii.Pill,
                                )
                        } else {
                            Modifier.background(indicatorColor)
                        },
                    ),
            )

            // 2. Liquid Glass Lens (loupe) dengan sub-pixel translationX + real AGSL optical refraction (v4.9.0)
            if (lensAlpha > 0.01f) {
                val loupeCornerPx = with(density) { 26.dp.toPx() }
                val loupeBlurPx = with(density) { 5.dp.toPx() }
                val loupeBezelPx = with(density) { 18.dp.toPx() }
                val loupeRefractPx = with(density) { 13.dp.toPx() }
                val loupeDispersionPx = with(density) { 3.6.dp.toPx() }
                val loupeLum = MupaGlassLuminance.estimateAdaptiveLuminance(
                    baseColor = MaterialTheme.colorScheme.background,
                    udPalette = appearance.effectiveUltraDynamicPalette,
                    useUltraDynamic = appearance.shouldRenderUltraDynamic,
                    isOled = appearance.isOledMode,
                )
                Box(
                    modifier = Modifier
                        .width(lensWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val clampedCenter = lensCenterXPx.coerceIn(
                                halfLensPx,
                                (totalWidthPx - halfLensPx).coerceAtLeast(halfLensPx),
                            )
                            translationX = clampedCenter - halfLensPx
                            alpha = lensAlpha
                            scaleX = lensScale * dragPhysics.squishedScaleX(maxStretch = 0.08f)
                            scaleY = lensScale * dragPhysics.squishedScaleY(maxSquish = 0.05f)
                            shape = MupaRadii.Pill
                        }
                        .clip(MupaRadii.Pill)
                        .then(
                            if (useOpticalLoupe) {
                                Modifier.mupaOpticalLiquidGlass(
                                    backdropState = backdropState!!,
                                    cornerRadiusPxProvider = { loupeCornerPx },
                                    blurRadiusPx = loupeBlurPx,
                                    bezelWidthPx = loupeBezelPx,
                                    refractStrengthPx = loupeRefractPx,
                                    dispersionPx = loupeDispersionPx,
                                    luminanceProvider = { loupeLum },
                                    accentColorProvider = { primaryAccent },
                                    isOled = appearance.isOledMode,
                                    interaction = null,
                                    pressedScale = 1f,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.White.copy(alpha = if (useOpticalLoupe) 0.10f else if (appearance.isOledMode) 0.16f else 0.18f),
                                    0.45f to primaryAccent.copy(alpha = if (useOpticalLoupe) 0.10f else if (appearance.isOledMode) 0.12f else 0.20f),
                                    1.0f to Color.White.copy(alpha = 0.04f),
                                ),
                            ),
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.56f),
                                    primaryAccent.copy(alpha = 0.32f),
                                    Color.White.copy(alpha = 0.14f),
                                ),
                            ),
                            shape = MupaRadii.Pill,
                        ),
                )
            }

            // 3. Base Tab Layer (1:1 locked position, warna normal + semantics + gesture)
            MupaBottomBarTabsRow(
                destinations = destinations,
                currentDestination = currentDestination,
                activeContentColor = activeContentColor,
                inactiveContentColor = inactiveContentColor,
                forceWhitePortal = false,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val alpha = lensAlpha
                        if (alpha <= 0.01f) {
                            drawContent()
                        } else {
                            val clampedCenter = lensCenterXPx.coerceIn(
                                halfLensPx,
                                (totalWidthPx - halfLensPx).coerceAtLeast(halfLensPx),
                            )
                            updateLensPillPath(
                                path = baseLensPath,
                                centerX = clampedCenter,
                                lensWidthPx = lensWidthPx,
                                heightPx = size.height,
                                scale = lensScale,
                            )
                            // Gambar area di luar lensa pada opasitas penuh
                            clipPath(baseLensPath, clipOp = ClipOp.Difference) {
                                this@drawWithContent.drawContent()
                            }
                            // Crossfade mulus di dalam lensa hanya saat transisi masuk/keluar
                            if (alpha < 0.98f) {
                                clipPath(baseLensPath, clipOp = ClipOp.Intersect) {
                                    crossfadePaint.alpha = 1f - alpha
                                    drawIntoCanvas { canvas ->
                                        canvas.saveLayer(
                                            Rect(0f, 0f, size.width, size.height),
                                            crossfadePaint,
                                        )
                                        this@drawWithContent.drawContent()
                                        canvas.restore()
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(destinations.size, totalWidthPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val startIndex = (startX / slotWidthPx)
                                .toInt()
                                .coerceIn(0, destinations.lastIndex)

                            var lensTriggered = false
                            var releasedCleanly = false
                            var currentHover = startIndex
                            var activePointerId = down.id

                            val holdJob: Job = scope.launch {
                                delay(180L)
                                if (!lensTriggered) {
                                    lensTriggered = true
                                    lensCenterXPx = startX.coerceIn(0f, totalWidthPx)
                                    isLensActive = true
                                    dragPhysics.onPressStart()
                                    haptics.confirm()
                                }
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == activePointerId }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    activePointerId = change.id

                                    if (!change.pressed) {
                                        holdJob.cancel()
                                        val finalIndex = if (lensTriggered) {
                                            currentHover
                                        } else {
                                            (change.position.x / slotWidthPx)
                                                .toInt()
                                                .coerceIn(0, destinations.lastIndex)
                                        }
                                        releasedCleanly = true
                                        isLensActive = false
                                        dragPhysics.onRelease(finalIndex.toFloat())
                                        val targetDest = destinations[finalIndex]
                                        if (targetDest == latestCurrent) {
                                            latestOnReselect(targetDest)
                                        } else {
                                            if (!lensTriggered) haptics.tick()
                                            latestOnSelect(targetDest)
                                        }
                                        break
                                    }

                                    val curX = change.position.x.coerceIn(0f, totalWidthPx)
                                    if (!lensTriggered && abs(curX - startX) >= dragActivateSlopPx) {
                                        holdJob.cancel()
                                        lensTriggered = true
                                        lensCenterXPx = curX
                                        isLensActive = true
                                        dragPhysics.onPressStart()
                                        haptics.confirm()
                                    }

                                    if (lensTriggered) {
                                        change.consume()
                                        lensCenterXPx = curX
                                        dragPhysics.onDragTo(
                                            (curX / slotWidthPx).coerceIn(0f, (destinations.size - 1).toFloat()),
                                            change.uptimeMillis,
                                        )
                                        val newHover = (curX / slotWidthPx)
                                            .toInt()
                                            .coerceIn(0, destinations.lastIndex)
                                        if (newHover != currentHover) {
                                            currentHover = newHover
                                            haptics.tick()
                                        }
                                    }
                                }
                            } finally {
                                holdJob.cancel()
                                if (!releasedCleanly) {
                                    isLensActive = false
                                    dragPhysics.onRelease(selectedIndex.toFloat())
                                }
                            }
                        }
                    },
            )

            // 4. Real-Time White Portal Layer (1:1 Pixel-Locked: scale 1.0f, 0px shift, 0 jitter)
            if (lensAlpha > 0.01f) {
                MupaBottomBarTabsRow(
                    destinations = destinations,
                    currentDestination = currentDestination,
                    activeContentColor = Color.White,
                    inactiveContentColor = Color.White,
                    forceWhitePortal = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .clearAndSetSemantics {}
                        .drawWithContent {
                            val clampedCenter = lensCenterXPx.coerceIn(
                                halfLensPx,
                                (totalWidthPx - halfLensPx).coerceAtLeast(halfLensPx),
                            )
                            updateLensPillPath(
                                path = portalLensPath,
                                centerX = clampedCenter,
                                lensWidthPx = lensWidthPx,
                                heightPx = size.height,
                                scale = lensScale,
                            )
                            clipPath(portalLensPath, clipOp = ClipOp.Intersect) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .graphicsLayer {
                            alpha = lensAlpha
                        },
                )
            }
        }
    }
}

private fun updateLensPillPath(
    path: Path,
    centerX: Float,
    lensWidthPx: Float,
    heightPx: Float,
    scale: Float,
) {
    val scaledHalfW = (lensWidthPx * scale) / 2f
    val scaledHalfH = (heightPx * scale) / 2f
    val centerY = heightPx / 2f
    val cornerRadius = CornerRadius(scaledHalfH, scaledHalfH)
    path.reset()
    path.addRoundRect(
        RoundRect(
            left = centerX - scaledHalfW,
            top = centerY - scaledHalfH,
            right = centerX + scaledHalfW,
            bottom = centerY + scaledHalfH,
            cornerRadius = cornerRadius,
        ),
    )
}

@Composable
private fun MupaBottomBarTabsRow(
    destinations: List<MupaTopLevelDestination>,
    currentDestination: MupaTopLevelDestination,
    activeContentColor: Color,
    inactiveContentColor: Color,
    forceWhitePortal: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val mupaStrings = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
        destinations.forEach { destination ->
            val isSelected = destination == currentDestination
            val label = when (destination) {
                MupaTopLevelDestination.HOME -> mupaStrings.navHome
                MupaTopLevelDestination.SEARCH -> mupaStrings.navSearch
                MupaTopLevelDestination.LIBRARY -> mupaStrings.navLibrary
                MupaTopLevelDestination.ACCOUNT -> mupaStrings.navAccount
            }
            val selectedDescription = "$label, ${mupaStrings.navSelectedSuffix}"
            val itemColor = if (forceWhitePortal) {
                Color.White
            } else {
                val animatedColor by animateColorAsState(
                    targetValue = if (isSelected) activeContentColor else inactiveContentColor,
                    animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
                    label = "bottomNavColor_${destination.route}",
                )
                animatedColor
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MupaRadii.Pill)
                    .then(
                        if (forceWhitePortal) {
                            Modifier
                        } else {
                            Modifier.semantics {
                                role = Role.Tab
                                selected = isSelected
                                contentDescription = if (isSelected) selectedDescription else label
                            }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = if (isSelected) {
                            destination.selectedIcon
                        } else {
                            destination.unselectedIcon
                        },
                        contentDescription = null,
                        tint = itemColor,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = itemColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Preview(name = "Bottom Bar — Solid Default", showBackground = true, backgroundColor = 0xFF16161A)
@Composable
private fun MupaFloatingBottomBarSolidPreview() {
    MupaTheme(appearance = MupaAppearance(glassStyle = GlassStyle.SOLID)) {
        Box(modifier = Modifier.padding(16.dp)) {
            MupaFloatingBottomBar(
                currentDestination = MupaTopLevelDestination.HOME,
                onSelectDestination = {},
            )
        }
    }
}

@Preview(name = "Bottom Bar — OLED", showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun MupaFloatingBottomBarOledPreview() {
    MupaTheme(appearance = MupaAppearance(isOledMode = true)) {
        Box(modifier = Modifier.padding(16.dp)) {
            MupaFloatingBottomBar(
                currentDestination = MupaTopLevelDestination.ACCOUNT,
                onSelectDestination = {},
            )
        }
    }
}
