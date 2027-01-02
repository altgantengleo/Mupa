package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val EditorialKineticEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * Mupa v3.7.0 — Tombol Favorit Kinetik Minimalis 120Hz (0 overshoot, 0 konfeti norak):
 * - Cincin orbital hairline 1px mengembang lalu memudar (260ms).
 * - 8 micro-tick geometris radial presisi mengikuti warna aksen.
 * - Transisi scale critically-damped + haptic tick tajam.
 */
@Composable
fun MupaKineticFavoriteButton(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = Color.White.copy(alpha = 0.80f),
    iconSize: Dp = 24.dp,
    touchSize: Dp = 44.dp,
) {
    val haptics = LocalMupaHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val burstProgress = remember { Animatable(1f) }
    val iconScaleAnim = remember { Animatable(1f) }
    var previousFav by remember { mutableStateOf(isFavorite) }

    LaunchedEffect(isFavorite) {
        val wasFav = previousFav
        previousFav = isFavorite
        if (isFavorite && !wasFav) {
            burstProgress.snapTo(0f)
            iconScaleAnim.snapTo(0.80f)
            launch {
                burstProgress.animateTo(1f, animationSpec = tween(300, easing = EditorialKineticEase))
            }
            launch {
                iconScaleAnim.animateTo(1f, animationSpec = tween(210, easing = EditorialKineticEase))
            }
        } else if (!isFavorite) {
            // Hentikan & bersihkan partikel burst seketika agar fast-click tidak pernah membeku
            burstProgress.snapTo(1f)
            if (wasFav) {
                iconScaleAnim.snapTo(0.88f)
            }
            iconScaleAnim.animateTo(1f, animationSpec = tween(150, easing = EditorialKineticEase))
        } else {
            // Memastikan state akhir selalu rapi setelah pembatalan korutin beruntun
            if (iconScaleAnim.value != 1f) {
                iconScaleAnim.animateTo(1f, animationSpec = tween(150, easing = EditorialKineticEase))
            }
            if (burstProgress.value < 0.99f) {
                burstProgress.animateTo(1f, animationSpec = tween(220, easing = EditorialKineticEase))
            }
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = MupaMotion.standardTween(110),
        label = "favPressScale",
    )
    val tint by animateColorAsState(
        targetValue = if (isFavorite) activeColor else inactiveColor,
        animationSpec = MupaMotion.standardTween(180),
        label = "favTint",
    )

    Box(
        modifier = modifier
            .size(touchSize)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    if (!isFavorite) haptics.confirm() else haptics.tick()
                    onToggle()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val p = burstProgress.value
        if (isFavorite && p < 0.99f) {
            Canvas(modifier = Modifier.size(touchSize)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension * 0.48f
                val ringAlpha = (1f - p).coerceIn(0f, 1f) * 0.78f
                // 1. Expanding orbital hairline ring (1.2dp -> 0.5dp)
                val ringRadius = maxR * (0.36f + 0.64f * p)
                drawCircle(
                    color = activeColor.copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = (1.4.dp.toPx() * (1f - p * 0.55f)).coerceAtLeast(0.6f)),
                )
                // 2. 8 radial geometric micro-ticks (minimalist, precision-aligned)
                val tickCount = 8
                val innerR = maxR * (0.48f + 0.40f * p)
                val outerR = maxR * (0.64f + 0.36f * p)
                val tickAlpha = (1f - p).coerceIn(0f, 1f) * 0.92f
                for (i in 0 until tickCount) {
                    val angle = (i * (2.0 * PI / tickCount)) - (PI / 2.0)
                    val dx = cos(angle).toFloat()
                    val dy = sin(angle).toFloat()
                    drawLine(
                        color = activeColor.copy(alpha = tickAlpha),
                        start = Offset(center.x + dx * innerR, center.y + dy * innerR),
                        end = Offset(center.x + dx * outerR, center.y + dy * outerR),
                        strokeWidth = if (i % 2 == 0) 1.5.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        Icon(
            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (isFavorite) {
                com.xeno.mupa.core.designsystem.theme.mupaTr("Hapus dari favorit", "Remove from favorites", "取消收藏")
            } else {
                com.xeno.mupa.core.designsystem.theme.mupaTr("Tambah ke favorit", "Add to favorites", "加入收藏")
            },
            tint = tint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val s = iconScaleAnim.value * pressScale
                    scaleX = s
                    scaleY = s
                },
        )
    }
}

/**
 * Mupa v3.7.0 — Tombol Simpan Album / Playlist (+ -> ✓) dengan rotasi morph halus & specular sheen sweep 1px.
 */
@Composable
fun MupaKineticSavePillButton(
    isSaved: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    savedLabel: String = com.xeno.mupa.core.designsystem.theme.mupaText("Tersimpan", "Saved", "已保存"),
    unsavedLabel: String = com.xeno.mupa.core.designsystem.theme.mupaText("Simpan", "Save", "保存"),
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val haptics = LocalMupaHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val sheenProgress = remember { Animatable(1f) }
    var prevSaved by remember { mutableStateOf(isSaved) }
    LaunchedEffect(isSaved) {
        val wasSaved = prevSaved
        prevSaved = isSaved
        if (isSaved && !wasSaved) {
            sheenProgress.snapTo(0f)
            sheenProgress.animateTo(1f, animationSpec = tween(340, easing = EditorialKineticEase))
        } else if (!isSaved) {
            sheenProgress.snapTo(1f)
        } else if (sheenProgress.value < 0.99f) {
            sheenProgress.animateTo(1f, animationSpec = tween(220, easing = EditorialKineticEase))
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = MupaMotion.standardTween(110),
        label = "savePillPress",
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (isSaved) 0f else -90f,
        animationSpec = tween(240, easing = EditorialKineticEase),
        label = "saveIconRot",
    )
    val containerColor by animateColorAsState(
        targetValue = if (isSaved) accentColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = MupaMotion.standardTween(200),
        label = "savePillBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSaved) accentColor.copy(alpha = 0.62f) else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = MupaMotion.standardTween(200),
        label = "savePillBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSaved) accentColor else MaterialTheme.colorScheme.onSurface,
        animationSpec = MupaMotion.standardTween(200),
        label = "savePillFg",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(MupaRadii.Pill)
            .background(containerColor)
            .border(1.dp, borderColor, MupaRadii.Pill)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    if (!isSaved) haptics.confirm() else haptics.tick()
                    onToggle()
                },
            ),
    ) {
        val sp = sheenProgress.value
        if (isSaved && sp < 0.99f) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val x = size.width * (sp * 1.4f - 0.2f)
                val bandW = size.width * 0.35f
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = (1f - sp) * 0.28f),
                            Color.Transparent,
                        ),
                        startX = x - bandW / 2f,
                        endX = x + bandW / 2f,
                    ),
                )
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (isSaved) Icons.Rounded.Check else Icons.Rounded.Add,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = iconRotation },
            )
            Text(
                text = if (isSaved) savedLabel else unsavedLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
            )
        }
    }
}

/**
 * Indikator 3-bar equalizer minimalis 120Hz (0 rekomposisi) untuk baris lagu aktif.
 */
@Composable
fun MupaActiveTrackMicroEq(
    tint: Color = MaterialTheme.colorScheme.primary,
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier.size(width = 14.dp, height = 12.dp),
) {
    var clockNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            withInfiniteAnimationFrameNanos { frameNanos ->
                clockNanos = frameNanos
            }
        }
    }
    Canvas(modifier = modifier) {
        val t = if (isPlaying) ((clockNanos % 1_000_000_000_000L) / 1_000_000_000.0).toFloat() else 0f
        val barW = size.width / 5f
        for (i in 0..2) {
            val wave = if (isPlaying) {
                0.32f + 0.68f * abs(sin(t * (4.4f + i * 1.15f) + i * 1.4f))
            } else {
                0.35f + (i % 2) * 0.22f
            }
            val h = size.height * wave
            drawLine(
                color = tint,
                start = Offset(x = barW * (i * 2 + 0.5f), y = size.height),
                end = Offset(x = barW * (i * 2 + 0.5f), y = size.height - h),
                strokeWidth = barW,
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Modifier tekan taktil Silky Liquid Spring (tanpa layout pass, 120Hz graphicsLayer):
 * Menekan cepat & memantul elastis halus saat dilepas; otomatis ringan di Mode Performa.
 */
fun Modifier.mupaTactilePress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.962f,
): Modifier = composed {
    val perfMode = com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance.current.isPerformanceMode
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = when {
            perfMode -> MupaMotion.standardTween(90)
            pressed -> spring(dampingRatio = 0.82f, stiffness = 780f)
            else -> spring(dampingRatio = 0.66f, stiffness = 500f)
        },
        label = "tactilePress",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Mupa v8.3 — 3D Spatial Press Tilt berbasis Silky Spatial Spring:
 * Memiringkan kartu/tombol halus (maks ±6°) ke arah titik sentuh jari.
 */
fun Modifier.mupaPress3D(
    maxTiltDeg: Float = 6f,
    pressedScale: Float = 0.972f,
): Modifier = composed {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var targetTiltX by remember { mutableFloatStateOf(0f) }
    var targetTiltY by remember { mutableFloatStateOf(0f) }
    var pressed by remember { mutableStateOf(false) }

    val tiltX by animateFloatAsState(
        targetValue = targetTiltX,
        animationSpec = MupaMotion.spatialFastSpring(),
        label = "tilt3dX",
    )
    val tiltY by animateFloatAsState(
        targetValue = targetTiltY,
        animationSpec = MupaMotion.spatialFastSpring(),
        label = "tilt3dY",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = MupaMotion.spatialFastSpring(),
        label = "tilt3dScale",
    )
    val density = LocalDensity.current.density

    this
        .onSizeChanged { size = it }
        .pointerInput(maxTiltDeg) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                pressed = true
                if (size.width > 0 && size.height > 0) {
                    val nx = ((down.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                    val ny = ((down.position.y / size.height) * 2f - 1f).coerceIn(-1f, 1f)
                    targetTiltX = -ny * maxTiltDeg
                    targetTiltY = nx * maxTiltDeg
                }
                waitForUpOrCancellation()
                pressed = false
                targetTiltX = 0f
                targetTiltY = 0f
            }
        }
        .graphicsLayer {
            rotationX = tiltX
            rotationY = tiltY
            scaleX = scale
            scaleY = scale
            cameraDistance = 12f * density
        }
}

/**
 * Mupa v3.8.0 — Teks angka bergulir ala odometer (stabil tanpa goyang layout) untuk statistik Wrapped & Pustaka.
 */
@Composable
fun MupaOdometerText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.clearAndSetSemantics {
            this.text = AnnotatedString(text)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        text.forEachIndexed { idx, ch ->
            val digit = ch.digitToIntOrNull()
            if (digit == null) {
                Text(text = ch.toString(), style = style, color = color, maxLines = 1, softWrap = false)
            } else {
                val animDigit by animateFloatAsState(
                    targetValue = digit.toFloat(),
                    animationSpec = tween(380, easing = EditorialKineticEase),
                    label = "odometer_$idx",
                )
                val linePx = with(LocalDensity.current) {
                    (if (style.lineHeight.isSp) style.lineHeight else style.fontSize * 1.25f).toPx()
                }.coerceAtLeast(16f)
                val floorDigit = animDigit.toInt().coerceIn(0, 9)
                val nextDigit = (floorDigit + 1).coerceAtMost(9)
                val frac = (animDigit - floorDigit).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier.clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = floorDigit.toString(),
                        style = style,
                        color = color.copy(alpha = (1f - frac).coerceIn(0f, 1f)),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.offset { IntOffset(0, (-frac * linePx * 0.72f).roundToInt()) },
                    )
                    if (frac > 0.01f) {
                        Text(
                            text = nextDigit.toString(),
                            style = style,
                            color = color.copy(alpha = frac.coerceIn(0f, 1f)),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.offset { IntOffset(0, ((1f - frac) * linePx * 0.72f).roundToInt()) },
                        )
                    }
                }
            }
        }
    }
}
