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
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaHazeState
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaThemePreset
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Permukaan lapisan melayang Mupa (Mini Player, Floating Bottom Bar, Sheet) terpisah dari Tema:
 * - SOLID: Permukaan solid satin bertingkat mengikuti palet tema aktif tanpa lag.
 * - CRYSTAL (Frosted): Kaca buram matte dengan Haze blur 26dp, grain halus, dan rim frost.
 * - LIQUID_PLUS (Liquid): iOS Liquid Glass — kaca optik bening jernih (Haze 13dp, 0 grain),
 *   meniskus kilau atas cembung, pantulan cahaya bawah, dan tepian spekular prismatik 1.35dp.
 */
@Composable
fun MupaGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MupaRadii.FloatingNavBar,
    styleOverride: GlassStyle? = null,
    themeOverride: MupaThemePreset? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val appearance = LocalMupaAppearance.current
    val style = styleOverride ?: appearance.glassStyle
    val themePreset = themeOverride ?: appearance.themePreset
    val themeSpec = themePreset.paletteSpec()
    val isAccentTintedTheme = themePreset != MupaThemePreset.AMBER
    val isOled = appearance.isOledMode
    val udPalette = appearance.effectiveUltraDynamicPalette
    val hazeState = LocalMupaHazeState.current
    val canUseBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        style != GlassStyle.SOLID &&
        appearance.shouldUseBlurEffect &&
        hazeState != null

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
                Color.White.copy(alpha = 0.42f),
                if (isAccentTintedTheme) themeSpec.liquidRimAccent.copy(alpha = 0.24f) else accentRim.copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.08f),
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

    val effectiveBackdropBase = if (isOled) MupaPalette.OledBackground else themeSpec.background
    val baseSurfaceModifier = when {
        canUseBackdropBlur && style == GlassStyle.CRYSTAL -> {
            Modifier.hazeEffect(
                state = hazeState!!,
                style = HazeStyle(
                    backgroundColor = effectiveBackdropBase,
                    tint = HazeTint((if (isOled) Color(0xFF0A0C12) else themeSpec.crystalGlassTint).copy(alpha = 0.46f)),
                    blurRadius = 26.dp,
                    noiseFactor = 0.08f,
                ),
            )
        }
        canUseBackdropBlur && style == GlassStyle.LIQUID_PLUS -> {
            // iOS 26 Crystal Liquid Glass: tetap aktif penuh di OLED Mode di atas latar hitam pekat #000000
            Modifier.hazeEffect(
                state = hazeState!!,
                style = HazeStyle(
                    backgroundColor = effectiveBackdropBase,
                    tint = HazeTint(Color.White.copy(alpha = 0.04f)),
                    blurRadius = 12.dp,
                    noiseFactor = 0f,
                ),
            )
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
            Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        (if (isOled) Color(0xFF0E1118) else themeSpec.crystalGlassTint).copy(alpha = 0.86f),
                        (if (isOled) MupaPalette.OledCard else themeSpec.surface1).copy(alpha = 0.90f),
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

    val opticalHighlightModifier = if (isOled && style == GlassStyle.SOLID) {
        Modifier
    } else {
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
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.16f),
                            0.32f to (if (isAccentTintedTheme) themeSpec.liquidRimAccent.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.04f)),
                            0.72f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.10f),
                        ),
                    )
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

    Box(
        modifier = modifier
            .clip(shape)
            .then(baseSurfaceModifier)
            .then(opticalHighlightModifier)
            .border(width = borderWidth, brush = borderBrush, shape = shape),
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
    }
}

