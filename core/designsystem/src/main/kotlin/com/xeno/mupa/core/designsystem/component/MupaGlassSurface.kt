package com.xeno.mupa.core.designsystem.component

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaBackdropState
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.TopSheetStyle

/**
 * Permukaan lapisan melayang Mupa (Mini Player, Floating Bottom Bar, Sheet) terpisah dari Tema:
 * - SOLID: Permukaan solid satin bertingkat mengikuti palet tema aktif tanpa lag.
 * - CRYSTAL (Crystal Glass v2, v8.1.0): Kaca buram creamy zero-dependency berbasis single
 *   [MupaBackdropState] (`0.5x` downsample + `16px` bleed + adaptive satin veil + dual-rim specular + FrostGrain).
 * - LIQUID_PLUS (Mupa Optical Liquid Glass v4.9.0): AGSL RuntimeShader API 33+ dengan pembiasan lensa
 *   SDF superellipse bebas garis medial, dispersi kromatik RGB, kilau Fresnel spekular, caustic sentuh
 *   interaktif di GPU, luminance adaptif bebas stall, & auto-degradasi aman saat Thermal Saver / API < 33.
 */
@Composable
fun MupaGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MupaRadii.FloatingNavBar,
    cornerRadiusDp: Dp = 28.dp,
    styleOverride: GlassStyle? = null,
    themeOverride: MupaThemePreset? = null,
    interactive: Boolean = true,
    pressedScale: Float = 1.0f,
    showBorder: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val appearance = LocalMupaAppearance.current
    val style = styleOverride ?: appearance.glassStyle
    val themePreset = themeOverride ?: appearance.themePreset
    val themeSpec = themePreset.paletteSpec()
    val isAccentTintedTheme = themePreset != MupaThemePreset.AMBER
    val isOled = appearance.isOledMode
    val udPalette = appearance.effectiveUltraDynamicPalette
    val backdropState = LocalMupaBackdropState.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val density = LocalDensity.current
    val isHardwareAccel = LocalView.current.isHardwareAccelerated

    val useOpticalAgslGlass = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        isHardwareAccel &&
        style == GlassStyle.LIQUID_PLUS &&
        appearance.shouldUseBlurEffect &&
        !isThermalSaver &&
        backdropState != null &&
        backdropState.isCaptureActive

    val canUseBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        isHardwareAccel &&
        style != GlassStyle.SOLID &&
        appearance.shouldUseBlurEffect &&
        !isThermalSaver &&
        !useOpticalAgslGlass &&
        backdropState != null &&
        backdropState.isCaptureActive

    val glassInteraction = if (interactive && (useOpticalAgslGlass || (canUseBackdropBlur && style == GlassStyle.CRYSTAL))) {
        rememberMupaGlassInteraction()
    } else {
        null
    }
    val adaptiveLuminance = MupaGlassLuminance.estimateAdaptiveLuminance(
        baseColor = if (isOled) MupaPalette.OledBackground else themeSpec.background,
        udPalette = udPalette,
        useUltraDynamic = appearance.shouldRenderUltraDynamic,
        isOled = isOled,
    )

    val borderWidth = when {
        style == GlassStyle.LIQUID_PLUS -> 1.15.dp
        else -> 1.dp
    }

    val targetAccentRim = when {
        appearance.shouldRenderUltraDynamic && udPalette.glowIntensity > 0.08f -> udPalette.glow1
        themePreset == MupaThemePreset.LIQUID -> Color(0xFFC6EEFF)
        isAccentTintedTheme -> themeSpec.liquidRimAccent
        else -> Color(0xFFD2F0FF)
    }
    val accentRim by animateColorAsState(
        targetValue = targetAccentRim,
        animationSpec = MupaMotion.standardTween(550),
        label = "glass3Rim",
    )

    val borderBrush = when {
        style == GlassStyle.SOLID && isOled -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.14f),
                MupaPalette.OledBorder,
            ),
        )
        style == GlassStyle.SOLID -> Brush.verticalGradient(
            colors = listOf(
                if (isAccentTintedTheme) themeSpec.liquidRimAccent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.05f),
            ),
        )
        style == GlassStyle.CRYSTAL -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.52f),
                if (isAccentTintedTheme) themeSpec.liquidRimAccent.copy(alpha = 0.28f) else accentRim.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.12f),
            ),
        )
        else -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.90f),
                Color.White.copy(alpha = 0.10f),
                accentRim.copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.09f),
                Color.White.copy(alpha = 0.66f),
            ),
        )
    }

    val crystalFrost = MupaCrystalGlassTuningMath.sanitize(appearance.crystalFrostIntensity)
    val crystalTint = MupaCrystalGlassTuningMath.sanitize(appearance.crystalTintIntensity)
    val crystalGlare = MupaCrystalGlassTuningMath.sanitize(appearance.crystalGlareProtection)
    val crystalBlurDp = MupaCrystalGlassTuningMath.blurRadiusDp(crystalFrost).dp
    val crystalVeilAlpha = MupaCrystalGlassTuningMath.baseVeilAlpha(crystalTint, adaptiveLuminance)
    val crystalFallbackVeil = MupaCrystalGlassTuningMath.fallbackVeilAlpha(crystalTint, crystalGlare, adaptiveLuminance)
    val crystalSheenScale = MupaCrystalGlassTuningMath.sheenMultiplier(crystalFrost)
    val crystalTintBase = if (isOled) Color(0xFF0A0C12) else themeSpec.crystalGlassTint
    val baseSurfaceModifier = when {
        useOpticalAgslGlass -> {
            val cornerPx = with(density) { cornerRadiusDp.toPx() }
            val blurPx = with(density) { 10.5.dp.toPx() }
            val bezelPx = with(density) { 20.dp.toPx() }
            val refractPx = with(density) { 9.5.dp.toPx() }
            val dispersionPx = with(density) { 2.4.dp.toPx() }
            Modifier.mupaOpticalLiquidGlass(
                backdropState = backdropState!!,
                cornerRadiusPxProvider = { cornerPx },
                blurRadiusPx = blurPx,
                bezelWidthPx = bezelPx,
                refractStrengthPx = refractPx,
                dispersionPx = dispersionPx,
                luminanceProvider = { adaptiveLuminance },
                accentColorProvider = { accentRim },
                isOled = isOled,
                interaction = glassInteraction,
                pressedScale = pressedScale,
            )
        }
        canUseBackdropBlur && style == GlassStyle.CRYSTAL -> {
            // Crystal Glass v2.1 + Fine-Tuner: blur adaptif (8–28dp, default 18dp) + tint + AGSL glare-knee real-time
            val blurPx = with(density) { crystalBlurDp.toPx() }
            val hasAgslFrost = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            Modifier
                .mupaCrystalFrostedGlass(
                    backdropState = backdropState!!,
                    blurRadiusPx = blurPx,
                    tintColor = crystalTintBase,
                    baseVeilAlpha = crystalVeilAlpha,
                    glareProtection = crystalGlare,
                    isOled = isOled,
                    interaction = glassInteraction,
                    pressedScale = pressedScale,
                )
                .then(
                    if (hasAgslFrost) Modifier else Modifier.background(crystalTintBase.copy(alpha = crystalFallbackVeil)),
                )
        }
        canUseBackdropBlur && style == GlassStyle.LIQUID_PLUS -> {
            // Fallback blur native Android 12 (API 31–32) tanpa Haze untuk mode LIQUID_PLUS
            val blurPx = with(density) { 12.dp.toPx() }
            Modifier
                .mupaCrystalFrostedGlass(
                    backdropState = backdropState!!,
                    blurRadiusPx = blurPx,
                    tintColor = Color(0xFF0A0C12),
                    baseVeilAlpha = 0.24f,
                    isOled = isOled,
                )
                .background(Color.White.copy(alpha = 0.05f))
        }
        style == GlassStyle.SOLID && isOled -> Modifier.background(MupaPalette.OledCard)
        style == GlassStyle.SOLID -> {
            Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        themeSpec.solidGlassTop,
                        themeSpec.solidGlassBase,
                    ),
                ),
            )
        }
        style == GlassStyle.CRYSTAL -> {
            val topAlpha = (0.72f + crystalTint * 0.22f + crystalGlare * 0.06f).coerceIn(0.68f, 0.96f)
            val bottomAlpha = (0.78f + crystalTint * 0.18f + crystalGlare * 0.04f).coerceIn(0.74f, 0.98f)
            Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        (if (isOled) Color(0xFF0E1118) else themeSpec.crystalGlassTint).copy(alpha = topAlpha),
                        (if (isOled) MupaPalette.OledCard else themeSpec.surface1).copy(alpha = bottomAlpha),
                    ),
                ),
            )
        }
        else -> {
            // Fallback kaca bening transparan untuk perangkat tanpa Haze backdrop blur
            Modifier.background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.10f),
                        0.15f to (if (isOled) Color(0xFF06070A) else Color(0xFF10131C)).copy(alpha = 0.24f),
                        0.85f to (if (isOled) Color(0xFF020305) else Color(0xFF0B0E16)).copy(alpha = 0.28f),
                        1.0f to Color.White.copy(alpha = 0.08f),
                    ),
                ),
            )
        }
    }

    val opticalHighlightModifier = when {
        isOled && style == GlassStyle.SOLID -> Modifier
        useOpticalAgslGlass -> {
            // Shader AGSL sudah menggambar refraksi, dispersi, Fresnel, & micro-dither;
            // cukup tambahkan garis kilau atas tipis 1px agar OLED pitch-black tetap tampak kristal.
            Modifier.drawBehind {
                drawLine(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        0.16f to Color.White.copy(alpha = 0.42f),
                        0.50f to Color.White.copy(alpha = 0.16f),
                        0.84f to accentRim.copy(alpha = 0.28f),
                        1.0f to Color.Transparent,
                    ),
                    start = Offset(0f, 0.75f),
                    end = Offset(size.width, 0.75f),
                    strokeWidth = 1.15f,
                )
            }
        }
        else -> {
        val frostGrainBrush = if (style == GlassStyle.CRYSTAL) MupaBlurEffectCache.getFrostGrainBrush() else null
        Modifier.drawBehind {
            when (style) {
                GlassStyle.SOLID -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to (if (isAccentTintedTheme) themeSpec.liquidRimAccent else Color.White).copy(alpha = 0.06f),
                            0.38f to Color.Transparent,
                        ),
                    )
                }
                GlassStyle.CRYSTAL -> {
                    // Crystal Glass v2 + Fine-Tuner: satin sheen atas + inner bevel + accent tint + FrostGrain
                    val sheenTop = (0.22f * crystalSheenScale).coerceIn(0.10f, 0.32f)
                    val hairlinePeak = (0.52f * crystalSheenScale).coerceIn(0.32f, 0.72f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = sheenTop),
                            0.18f to (if (isAccentTintedTheme) themeSpec.liquidRimAccent.copy(alpha = 0.08f) else accentRim.copy(alpha = 0.06f)),
                            0.62f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = (0.14f + crystalGlare * 0.08f).coerceAtMost(0.24f)),
                        ),
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.16f to Color.White.copy(alpha = hairlinePeak),
                            0.50f to Color.White.copy(alpha = (0.20f * crystalSheenScale).coerceAtMost(0.30f)),
                            0.84f to accentRim.copy(alpha = 0.26f),
                            1.0f to Color.Transparent,
                        ),
                        start = Offset(0f, 0.85f),
                        end = Offset(size.width, 0.85f),
                        strokeWidth = 1.15f,
                    )
                    if (frostGrainBrush != null) {
                        drawRect(brush = frostGrainBrush)
                    }
                }
                GlassStyle.LIQUID_PLUS -> {
                    // 1. Bibir kaca super tipis hanya di 5% tepi atas & 6% tepi bawah (tengah tetap 100% bening!)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.26f),
                            0.045f to Color.White.copy(alpha = 0.07f),
                            0.11f to Color.Transparent,
                            0.90f to Color.Transparent,
                            0.965f to Color.White.copy(alpha = 0.08f),
                            1.0f to Color.White.copy(alpha = 0.20f),
                        ),
                    )
                    // 2. Ketebalan optik (bayangan refraksi halus 2dp di dalam tepi atas agar terasa kaca cembung, bukan putih rata)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.05f to Color.Black.copy(alpha = 0.14f),
                            0.14f to Color.Transparent,
                            0.84f to Color.Transparent,
                            0.94f to Color.Black.copy(alpha = 0.12f),
                        ),
                    )
                    // 3. Titik pantul spekular rapat di sudut kiri-atas & dispersi prismatik tipis kanan-bawah
                    if (size.width <= 1f || size.height <= 1f) return@drawBehind
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.10f, 0f),
                            radius = size.width * 0.26f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(accentRim.copy(alpha = 0.12f), Color.Transparent),
                            center = Offset(size.width * 0.90f, size.height),
                            radius = size.width * 0.28f,
                        ),
                    )
                    // 4. Liquid Glass 3.0: garis kilau spekular 1px presisi di tepi atas
                    drawLine(
                        brush = Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.18f to Color.White.copy(alpha = 0.48f),
                            0.50f to Color.White.copy(alpha = 0.22f),
                            0.82f to accentRim.copy(alpha = 0.30f),
                            1.0f to Color.Transparent,
                        ),
                        start = Offset(0f, 0.75f),
                        end = Offset(size.width, 0.75f),
                        strokeWidth = 1.25f,
                    )
                }
            }
        }
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(baseSurfaceModifier)
            .then(opticalHighlightModifier)
            .then(
                if (showBorder) {
                    Modifier.border(width = borderWidth, brush = borderBrush, shape = shape)
                } else {
                    Modifier
                },
            ),
        content = content,
    )
}

/**
 * Permukaan kartu adaptif mengikuti Tema aktif (Amber / Frosted / Liquid):
 * - LIQUID: Kartu kaca bening optik ala iOS 26 Liquid Glass (tengah jernih, bibir spekular tajam).
 * - FROSTED: Kartu matte es sejuk dengan rim frost lembut.
 * - AMBER / OLED: Permukaan solid khas Mupa 2.1 yang tenang dan presisi.
 */
@Composable
fun Modifier.mupaThemeCardSurface(
    shape: Shape = MupaRadii.Card,
): Modifier {
    val appearance = LocalMupaAppearance.current
    val isOled = appearance.isOledMode
    val preset = appearance.themePreset
    val spec = preset.paletteSpec()
    val udPalette = appearance.effectiveUltraDynamicPalette
    val cardRimAccent = if (appearance.shouldRenderUltraDynamic && udPalette.glowIntensity > 0.08f) {
        udPalette.glow1
    } else {
        Color(0xFFC8EEFF)
    }
    if (isOled && preset == MupaThemePreset.AMBER) {
        return this
            .clip(shape)
            .background(MupaPalette.OledCard)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.13f),
                        MupaPalette.OledBorder,
                    ),
                ),
                shape = shape,
            )
    }
    return when (preset) {
        MupaThemePreset.LIQUID -> this
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.10f),
                        0.08f to Color(0xFF10141E).copy(alpha = 0.34f),
                        0.92f to Color(0xFF0C0F17).copy(alpha = 0.40f),
                        1.0f to Color.White.copy(alpha = 0.05f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.58f),
                        Color.White.copy(alpha = 0.08f),
                        cardRimAccent.copy(alpha = 0.26f),
                        Color.White.copy(alpha = 0.07f),
                        Color.White.copy(alpha = 0.40f),
                    ),
                ),
                shape = shape,
            )
        MupaThemePreset.FROSTED -> this
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        spec.crystalGlassTint.copy(alpha = 0.78f),
                        spec.surface1.copy(alpha = 0.88f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        spec.liquidRimAccent.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.07f),
                    ),
                ),
                shape = shape,
            )
        MupaThemePreset.AMBER -> this
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.035f),
                        0.18f to spec.surface1,
                        1.0f to spec.surface1,
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.13f),
                        MupaPalette.Hairline,
                    ),
                ),
                shape = shape,
            )
        MupaThemePreset.TERMINAL_CRT -> {
            val sharp = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
            this
                .clip(sharp)
                .background(if (isOled) MupaPalette.OledCard else spec.background)
                .border(
                    width = 1.dp,
                    color = spec.primary.copy(alpha = 0.62f),
                    shape = sharp,
                )
        }
        MupaThemePreset.MANGA_INK -> {
            val comic = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
            this
                .clip(comic)
                .background(if (isOled) MupaPalette.OledCard else spec.surface1)
                .border(
                    width = 1.5.dp,
                    color = Color.White.copy(alpha = 0.80f),
                    shape = comic,
                )
        }
        MupaThemePreset.ANALOG_WALKMAN -> {
            val bezel = androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
            this
                .clip(bezel)
                .background(
                    if (isOled) {
                        Brush.verticalGradient(listOf(MupaPalette.OledCard, MupaPalette.OledBackground))
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                spec.solidGlassTop.copy(alpha = 0.94f),
                                spec.surface1.copy(alpha = 0.98f),
                            ),
                        )
                    },
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            spec.primary.copy(alpha = 0.45f),
                            Color.White.copy(alpha = 0.12f),
                        ),
                    ),
                    shape = bezel,
                )
        }
        MupaThemePreset.MIYU_EDITION -> this
            .clip(shape)
            .background(
                if (isOled) {
                    Brush.verticalGradient(listOf(MupaPalette.OledCard, MupaPalette.OledBackground))
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            spec.crystalGlassTint.copy(alpha = 0.84f),
                            spec.surface1.copy(alpha = 0.94f),
                        ),
                    )
                },
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        spec.secondary.copy(alpha = 0.48f),
                        spec.primary.copy(alpha = 0.36f),
                        Color(0xFF8CD3FF).copy(alpha = 0.24f),
                    ),
                ),
                shape = shape,
            )
    }
}

/**
 * Bilah status blur progresif ala Mochy (v5.6.2, zero-Haze v8.1.0):
 * - Wajib dipasang sebagai SIBLING di luar `mupaBackdropSource` (0 render-feedback loop).
 * - API 33+ (`TopSheetStyle.BLUR`): AGSL downscale 1/2 + blur terkuantisasi + fade smoothstep (< 0.1 ms/frame).
 * - SOLID / Thermal Saver / API < 33: Gradasi scrim ringan (0 beban GPU blur).
 */
@Composable
fun MupaProgressiveTopStatusBar(
    bgColor: Color,
    topSheetStyle: TopSheetStyle = TopSheetStyle.FADE_BLACK,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalMupaAppearance.current
    val backdropState = LocalMupaBackdropState.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val density = LocalDensity.current

    val wantsBlur = topSheetStyle == TopSheetStyle.BLUR && !isThermalSaver && !appearance.isPerformanceMode
    val useOpticalProgressive = wantsBlur &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        LocalView.current.isHardwareAccelerated &&
        backdropState != null &&
        backdropState.isCaptureActive

    val topScrimBrush = androidx.compose.runtime.remember(bgColor, useOpticalProgressive) {
        if (useOpticalProgressive) {
            // Scrim tipis supaya blur kaca tetap tembus bening & jam tetap kontras
            Brush.verticalGradient(
                0.0f to bgColor.copy(alpha = 0.56f),
                0.45f to bgColor.copy(alpha = 0.22f),
                1.0f to Color.Transparent,
            )
        } else {
            // Mode Fade Hitam klasik: ringkas, bersih, 0 beban GPU blur
            Brush.verticalGradient(
                0.0f to bgColor.copy(alpha = 0.96f),
                0.55f to bgColor.copy(alpha = 0.76f),
                1.0f to Color.Transparent,
            )
        }
    }

    val blurModifier = if (useOpticalProgressive) {
        val blurPx = with(density) { 14.dp.toPx() }
        Modifier.mupaProgressiveTopBlur(
            backdropState = backdropState!!,
            blurRadiusPx = blurPx,
            tintColor = bgColor,
            tintAlpha = 0f,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(blurModifier)
            .background(topScrimBrush),
    )
}


