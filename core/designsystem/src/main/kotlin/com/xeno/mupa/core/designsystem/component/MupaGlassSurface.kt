package com.xeno.mupa.core.designsystem.component

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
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
        isOled -> 1.dp
        style == GlassStyle.LIQUID_PLUS -> 1.25.dp
        else -> 1.dp
    }

    val accentRim = when {
        appearance.shouldRenderUltraDynamic && udPalette.glowIntensity > 0.08f -> udPalette.glow1
        themePreset == MupaThemePreset.LIQUID -> Color(0xFFE0F4FF)
        isAccentTintedTheme -> themeSpec.liquidRimAccent
        else -> Color(0xFFE2F2FF)
    }

    val borderBrush = when {
        isOled -> Brush.linearGradient(listOf(MupaPalette.OledBorder, MupaPalette.OledBorder))
        style == GlassStyle.SOLID -> Brush.verticalGradient(
            colors = listOf(
                if (isAccentTintedTheme) themeSpec.liquidRimAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.05f),
            ),
        )
        style == GlassStyle.CRYSTAL -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.38f),
                if (isAccentTintedTheme) themeSpec.liquidRimAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.08f),
            ),
        )
        else -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.84f),
                Color.White.copy(alpha = 0.16f),
                Color(0xFFE2F5FF).copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.62f),
            ),
        )
    }

    val baseSurfaceModifier = when {
        isOled -> Modifier.background(MupaPalette.OledCard)
        canUseBackdropBlur && hazeState != null && style == GlassStyle.CRYSTAL -> {
            Modifier.hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = themeSpec.surface1,
                    tint = HazeTint(themeSpec.crystalGlassTint.copy(alpha = 0.50f)),
                    blurRadius = 26.dp,
                    noiseFactor = 0.08f,
                ),
            )
        }
        canUseBackdropBlur && hazeState != null && style == GlassStyle.LIQUID_PLUS -> {
            // iOS 26 Liquid Glass: kaca optik bening jernih dengan blur 11dp & 0 grain agar latar mengalir tembus
            Modifier.hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = Color(0xFF0A0C12),
                    tint = HazeTint(Color(0xFF141822).copy(alpha = 0.13f)),
                    blurRadius = 11.dp,
                    noiseFactor = 0f,
                ),
            )
        }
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
                        themeSpec.crystalGlassTint.copy(alpha = 0.86f),
                        themeSpec.surface1.copy(alpha = 0.90f),
                    ),
                ),
            )
        }
        else -> {
            // Fallback jernih ala iOS Liquid Glass (untuk Android <12 atau preview tanpa Haze)
            Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.16f),
                        Color(0xFF161A24).copy(alpha = 0.38f),
                        Color(0xFF0E1118).copy(alpha = 0.46f),
                    ),
                ),
            )
        }
    }

    val opticalHighlightModifier = if (isOled) {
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
                    // 1. Kilau lensa kaca cembung atas + pantulan keluar lembut di sisi bawah (iOS Liquid Glass)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.32f),
                            0.07f to Color.White.copy(alpha = 0.15f),
                            0.24f to Color.White.copy(alpha = 0.04f),
                            0.50f to Color.Transparent,
                            0.86f to Color.Transparent,
                            1.0f to Color.White.copy(alpha = 0.16f),
                        ),
                    )
                    // 2. Pantulan spekular kiri-atas & aksen refraksi bening di kanan-bawah
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(size.width * 0.14f, 0f),
                            radius = size.width * 0.42f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(accentRim.copy(alpha = 0.10f), Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height),
                            radius = size.width * 0.46f,
                        ),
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
 * - LIQUID: Kartu kaca optik bening ala iOS Liquid Glass dengan tepian spekular putih.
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
    if (isOled) {
        return this
            .clip(shape)
            .background(MupaPalette.OledCard)
            .border(1.dp, MupaPalette.OledBorder, shape)
    }
    return when (preset) {
        MupaThemePreset.LIQUID -> this
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.11f),
                        0.16f to Color(0xFF171B26).copy(alpha = 0.62f),
                        0.85f to Color(0xFF10131C).copy(alpha = 0.68f),
                        1.0f to Color.White.copy(alpha = 0.06f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.44f),
                        Color.White.copy(alpha = 0.10f),
                        Color(0xFFDDF4FF).copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.30f),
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
                        spec.liquidRimAccent.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.07f),
                    ),
                ),
                shape = shape,
            )
        MupaThemePreset.AMBER -> this
            .clip(shape)
            .background(spec.surface1)
            .border(1.dp, MupaPalette.Hairline, shape)
    }
}

