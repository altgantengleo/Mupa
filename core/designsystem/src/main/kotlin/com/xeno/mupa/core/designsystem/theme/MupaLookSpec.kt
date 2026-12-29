package com.xeno.mupa.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.model.MupaThemePreset

enum class LookFontMode {
    DEFAULT_SANS,
    MONOSPACE_ALL,
    TECHNICAL_MIX,
}

enum class LookScreenOverlay {
    NONE,
    CRT_SCANLINES,
    MANGA_HALFTONE,
    ANALOG_GRAIN,
}

/**
 * Spesifikasi visual Whole-App Look Theme (terinspirasi SkinTheme Mochy):
 * mengubah sudut, outline, tipografi, blur/tint policy, efek layar 120 Hz, dan gaya lirik.
 */
@Immutable
data class MupaLookSpec(
    val preset: MupaThemePreset,
    val cardCornerDp: Dp = 20.dp,
    val chipCornerDp: Dp = 20.dp,
    val artworkCornerDp: Dp = 16.dp,
    val outlineWidth: Dp = 0.dp,
    val disableBlur: Boolean = false,
    val disableCoverTint: Boolean = false,
    val fontMode: LookFontMode = LookFontMode.DEFAULT_SANS,
    val screenOverlay: LookScreenOverlay = LookScreenOverlay.NONE,
    val terminalLyrics: Boolean = false,
    val showMiyuAccents: Boolean = false,
) {
    val usesSharpGeometry: Boolean get() = cardCornerDp <= 8.dp
    val isPureOutline: Boolean get() = outlineWidth > 0.dp && disableBlur

    fun toTypography(): Typography = when (fontMode) {
        LookFontMode.DEFAULT_SANS -> MupaTypography
        LookFontMode.MONOSPACE_ALL -> Typography(
            displayLarge = MupaTypography.displayLarge.copy(fontFamily = FontFamily.Monospace),
            displayMedium = MupaTypography.displayMedium.copy(fontFamily = FontFamily.Monospace),
            displaySmall = MupaTypography.displaySmall.copy(fontFamily = FontFamily.Monospace),
            headlineLarge = MupaTypography.headlineLarge.copy(fontFamily = FontFamily.Monospace),
            headlineMedium = MupaTypography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
            headlineSmall = MupaTypography.headlineSmall.copy(fontFamily = FontFamily.Monospace),
            titleLarge = MupaTypography.titleLarge.copy(fontFamily = FontFamily.Monospace),
            titleMedium = MupaTypography.titleMedium.copy(fontFamily = FontFamily.Monospace),
            titleSmall = MupaTypography.titleSmall.copy(fontFamily = FontFamily.Monospace),
            bodyLarge = MupaTypography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            bodyMedium = MupaTypography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            bodySmall = MupaTypography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            labelLarge = MupaTypography.labelLarge.copy(fontFamily = FontFamily.Monospace),
            labelMedium = MupaTypography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            labelSmall = MupaTypography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        )
        LookFontMode.TECHNICAL_MIX -> MupaTypography.copy(
            labelLarge = MupaTypography.labelLarge.copy(fontFamily = FontFamily.Monospace),
            labelMedium = MupaTypography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            labelSmall = MupaTypography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            bodySmall = MupaTypography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        )
    }

    fun toShapes(): Shapes = when {
        cardCornerDp <= 3.dp -> Shapes(
            extraSmall = RoundedCornerShape(1.dp),
            small = RoundedCornerShape(2.dp),
            medium = RoundedCornerShape(2.dp),
            large = RoundedCornerShape(3.dp),
            extraLarge = RoundedCornerShape(4.dp),
        )
        cardCornerDp <= 6.dp -> Shapes(
            extraSmall = RoundedCornerShape(2.dp),
            small = RoundedCornerShape(4.dp),
            medium = RoundedCornerShape(cardCornerDp),
            large = RoundedCornerShape(cardCornerDp + 2.dp),
            extraLarge = RoundedCornerShape(cardCornerDp + 4.dp),
        )
        else -> MupaShapes
    }

    companion object {
        val Default = MupaLookSpec(preset = MupaThemePreset.LIQUID)
    }
}

fun MupaThemePreset.lookSpec(): MupaLookSpec = when (this) {
    MupaThemePreset.AMBER -> MupaLookSpec(
        preset = this,
        cardCornerDp = 22.dp,
        chipCornerDp = 20.dp,
        artworkCornerDp = 16.dp,
    )
    MupaThemePreset.LIQUID -> MupaLookSpec(
        preset = this,
        cardCornerDp = 24.dp,
        chipCornerDp = 24.dp,
        artworkCornerDp = 18.dp,
    )
    MupaThemePreset.FROSTED -> MupaLookSpec(
        preset = this,
        cardCornerDp = 20.dp,
        chipCornerDp = 20.dp,
        artworkCornerDp = 16.dp,
    )
    MupaThemePreset.TERMINAL_CRT -> MupaLookSpec(
        preset = this,
        cardCornerDp = 2.dp,
        chipCornerDp = 2.dp,
        artworkCornerDp = 2.dp,
        outlineWidth = 1.dp,
        disableBlur = true,
        disableCoverTint = true,
        fontMode = LookFontMode.MONOSPACE_ALL,
        screenOverlay = LookScreenOverlay.CRT_SCANLINES,
        terminalLyrics = true,
    )
    MupaThemePreset.MANGA_INK -> MupaLookSpec(
        preset = this,
        cardCornerDp = 4.dp,
        chipCornerDp = 4.dp,
        artworkCornerDp = 4.dp,
        outlineWidth = 1.5.dp,
        disableBlur = true,
        disableCoverTint = true,
        fontMode = LookFontMode.DEFAULT_SANS,
        screenOverlay = LookScreenOverlay.MANGA_HALFTONE,
    )
    MupaThemePreset.ANALOG_WALKMAN -> MupaLookSpec(
        preset = this,
        cardCornerDp = 6.dp,
        chipCornerDp = 4.dp,
        artworkCornerDp = 6.dp,
        outlineWidth = 1.dp,
        disableBlur = false,
        disableCoverTint = false,
        fontMode = LookFontMode.TECHNICAL_MIX,
        screenOverlay = LookScreenOverlay.ANALOG_GRAIN,
    )
    MupaThemePreset.MIYU_EDITION -> MupaLookSpec(
        preset = this,
        cardCornerDp = 20.dp,
        chipCornerDp = 20.dp,
        artworkCornerDp = 16.dp,
        showMiyuAccents = true,
    )
}

val LocalMupaLookSpec = staticCompositionLocalOf { MupaLookSpec.Default }
