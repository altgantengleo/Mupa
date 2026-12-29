package com.xeno.mupa.core.designsystem.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaBackdropState
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaThemePreset

@Immutable
data class MupaAppearance(
    val glassStyle: GlassStyle = GlassStyle.SOLID,
    val crystalFrostIntensity: Float = 0.50f,
    val crystalTintIntensity: Float = 0.50f,
    val crystalGlareProtection: Float = 0.50f,
    val themePreset: MupaThemePreset = MupaThemePreset.LIQUID,
    val isOledMode: Boolean = false,
    val isUltraDynamicEnabled: Boolean = true,
    val isPerformanceMode: Boolean = false,
    val dynamicCoverAccent: DynamicCoverAccent = DynamicCoverAccent.Default,
    val ultraDynamicPalette: UltraDynamicPalette = UltraDynamicPalette.BrandNoCover,
) {
    /** Alias kompatibilitas untuk pengujian lama; dipetakan ke isUltraDynamicEnabled. */
    val isAuroraEnabled: Boolean get() = isUltraDynamicEnabled

    // v3.2 OLED Mode 3.0: OLED hanya mengubah latar dasar menjadi hitam pekat #000000
    // tanpa mematikan Liquid Glass, Haze blur, maupun warna dinamis Ultra Dynamic.
    val shouldRenderUltraDynamic: Boolean
        get() = isUltraDynamicEnabled && !themePreset.lookSpec().disableCoverTint

    val shouldRenderAurora: Boolean
        get() = shouldRenderUltraDynamic && !isPerformanceMode

    val shouldUseBlurEffect: Boolean
        get() = glassStyle != GlassStyle.SOLID && !isPerformanceMode

    val effectiveUltraDynamicPalette: UltraDynamicPalette
        get() = when {
            !isUltraDynamicEnabled -> if (isOledMode) UltraDynamicPalette.OledBlack else UltraDynamicPalette.BrandNoCover
            isOledMode -> ultraDynamicPalette.copy(bgDeep = MupaPalette.OledBackground)
            else -> ultraDynamicPalette
        }

    val effectiveCoverAccent: DynamicCoverAccent
        get() = if (isPerformanceMode || !isUltraDynamicEnabled) {
            DynamicCoverAccent.Default
        } else {
            ultraDynamicPalette.toDynamicCoverAccent()
        }
}

/**
 * Satu sumber kebenaran insets untuk seluruh layar scroll agar tidak pernah tertimpa
 * Bottom Nav maupun Mini Player (perbaikan B1).
 */
@Immutable
data class PlayerChromeInsets(
    val topInset: Dp = 0.dp,
    val bottomChromeHeight: Dp = 0.dp,
    val bottomContentPadding: Dp = 20.dp,
    val hasMiniPlayer: Boolean = false,
) {
    fun screenPaddingValues(
        horizontal: Dp = MupaSpacing.ScreenHorizontal,
        extraTop: Dp = 12.dp,
    ): PaddingValues = PaddingValues(
        start = horizontal,
        end = horizontal,
        top = topInset + extraTop,
        bottom = bottomContentPadding,
    )
}

val LocalMupaAppearance = staticCompositionLocalOf { MupaAppearance() }
val LocalPlayerChromeInsets = compositionLocalOf { PlayerChromeInsets() }
val LocalMupaBackdropState = compositionLocalOf<MupaBackdropState?> { null }
val LocalMupaThermalSaver = compositionLocalOf { false }
val LocalMupaHomeTopBlurAlpha = compositionLocalOf<MutableFloatState?> { null }
val LocalMupaMascotEnabled = compositionLocalOf { true }
val LocalMupaHapticEnabled = compositionLocalOf { true }

@Composable
fun MupaTheme(
    appearance: MupaAppearance = MupaAppearance(),
    content: @Composable () -> Unit,
) {
    val colorScheme = appearance.themePreset.toColorScheme(isOled = appearance.isOledMode)
    val lookSpec = appearance.themePreset.lookSpec()

    CompositionLocalProvider(
        LocalMupaAppearance provides appearance,
        LocalMupaLookSpec provides lookSpec,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = lookSpec.toTypography(),
            shapes = lookSpec.toShapes(),
            content = content,
        )
    }
}
