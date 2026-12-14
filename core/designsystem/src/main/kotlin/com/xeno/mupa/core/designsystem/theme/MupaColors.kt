package com.xeno.mupa.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.xeno.mupa.core.model.MupaThemePreset

/**
 * Palet Mupa Calm — Opsi A: Ember Editorial (berbasis warna logo terverifikasi).
 * Prinsip: permukaan SOLID bertingkat, garis hairline 8–10%, koral dipakai hemat hanya untuk
 * tombol primer/Play, status aktif, dan progres. Teks di atas koral wajib #16161A (WCAG AA 5.83:1+).
 */
object MupaPalette {
    val LogoCoral = Color(0xFFFF5A3C)
    val LogoCharcoal = Color(0xFF16161A)
    val LogoCream = Color(0xFFF6F4EF)

    // Mupa Calm Solid Surfaces
    val Background = LogoCharcoal           // #16161A
    val Surface = LogoCharcoal              // #16161A
    val Surface1 = Color(0xFF1D1D22)        // Card / Floating Chrome Solid
    val Surface2 = Color(0xFF25252B)        // Elevated Control / Input / Tile
    val Surface3 = Color(0xFF2E2E36)        // Pressed / Hover / Higher elevation
    val Hairline = Color(0x17FFFFFF)        // Putih ~9%

    // Legacy aliases mapped cleanly to Mupa Calm scale
    val SurfaceContainerLowest = Color(0xFF111115)
    val SurfaceContainerLow = Color(0xFF19191E)
    val SurfaceContainer = Surface1
    val SurfaceContainerHigh = Surface2
    val SurfaceContainerHighest = Surface3

    // Accents (hemat)
    val CoralPrimary = LogoCoral            // #FF5A3C
    val CoralPressed = Color(0xFFE0482C)    // Pressed lebih gelap
    val CoralBright = Color(0xFFFF7357)
    val CoralSoft = Color(0xFFFF9A84)
    val CoralTint14 = Color(0x24FF5A3C)     // Pill indikator nav aktif alpha 14%
    val CoralContainer = Color(0xFF331D1A)
    val OnCoralContainer = Color(0xFFFFDAD2)

    val WarmAmber = Color(0xFFFFB067)       // Hanya aksen kecil
    val WarmAmberContainer = Color(0xFF2A241E)
    val OnWarmAmberContainer = Color(0xFFFFE1C4)

    // Text hierarchy (Krem #F6F4EF pada 100% / 62% / 42%)
    val TextPrimary = LogoCream
    val TextSecondary = Color(0x9EF6F4EF)   // ~62%
    val TextTertiary = Color(0x6BF6F4EF)    // ~42%
    val OnSurface = TextPrimary
    val OnSurfaceVariant = TextSecondary
    val OnSurfaceMuted = TextTertiary
    val Outline = Color(0x24FFFFFF)
    val OutlineVariant = Hairline

    // Semantic Status
    val Error = Color(0xFFFF6B6B)
    val OnError = LogoCharcoal
    val ErrorContainer = Color(0xFF3B1B1E)
    val OnErrorContainer = Color(0xFFFFD6D6)

    // OLED Pure Black Surfaces
    val OledBackground = Color(0xFF000000)
    val OledSurface = Color(0xFF000000)
    val OledCard = Color(0xFF0A0A0E)
    val OledCardHigh = Color(0xFF14141A)
    val OledBorder = Color(0x14FFFFFF)      // ~8%
    val OledOnSurface = Color(0xFFF0EEE9)
}

@Immutable
data class DynamicCoverAccent(
    val primary: Color = MupaPalette.LogoCoral,
    val secondary: Color = MupaPalette.WarmAmber,
) {
    companion object {
        val Default = DynamicCoverAccent(
            primary = MupaPalette.LogoCoral,
            secondary = MupaPalette.WarmAmber,
        )
    }
}

val MupaEmberColorScheme = darkColorScheme(
    primary = MupaPalette.CoralPrimary,
    onPrimary = MupaPalette.LogoCharcoal,
    primaryContainer = MupaPalette.CoralContainer,
    onPrimaryContainer = MupaPalette.OnCoralContainer,
    secondary = MupaPalette.Surface2,
    onSecondary = MupaPalette.TextPrimary,
    secondaryContainer = MupaPalette.Surface2,
    onSecondaryContainer = MupaPalette.TextPrimary,
    tertiary = MupaPalette.WarmAmber,
    onTertiary = MupaPalette.LogoCharcoal,
    background = MupaPalette.Background,
    onBackground = MupaPalette.TextPrimary,
    surface = MupaPalette.Surface,
    onSurface = MupaPalette.TextPrimary,
    surfaceVariant = MupaPalette.Surface2,
    onSurfaceVariant = MupaPalette.TextSecondary,
    surfaceContainerLowest = MupaPalette.SurfaceContainerLowest,
    surfaceContainerLow = MupaPalette.SurfaceContainerLow,
    surfaceContainer = MupaPalette.Surface1,
    surfaceContainerHigh = MupaPalette.Surface2,
    surfaceContainerHighest = MupaPalette.Surface3,
    outline = MupaPalette.Outline,
    outlineVariant = MupaPalette.Hairline,
    error = MupaPalette.Error,
    onError = MupaPalette.OnError,
    errorContainer = MupaPalette.ErrorContainer,
    onErrorContainer = MupaPalette.OnErrorContainer,
)

val MupaOledColorScheme = MupaEmberColorScheme.copy(
    background = MupaPalette.OledBackground,
    onBackground = MupaPalette.OledOnSurface,
    surface = MupaPalette.OledSurface,
    onSurface = MupaPalette.OledOnSurface,
    surfaceVariant = MupaPalette.OledCardHigh,
    surfaceContainerLowest = MupaPalette.OledBackground,
    surfaceContainerLow = MupaPalette.OledBackground,
    surfaceContainer = MupaPalette.OledCard,
    surfaceContainerHigh = MupaPalette.OledCardHigh,
    surfaceContainerHighest = Color(0xFF1C1C24),
    outlineVariant = MupaPalette.OledBorder,
)

@Immutable
data class MupaThemePaletteSpec(
    val preset: MupaThemePreset,
    val primary: Color,
    val secondary: Color,
    val background: Color,
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val solidGlassTop: Color,
    val solidGlassBase: Color,
    val crystalGlassTint: Color,
    val liquidGlassTint: Color,
    val liquidRimAccent: Color,
    val previewBgStart: Color,
    val previewBgMid: Color,
    val previewBgEnd: Color,
)

fun MupaThemePreset.paletteSpec(): MupaThemePaletteSpec = when (this) {
    MupaThemePreset.FROSTED -> MupaThemePaletteSpec(
        preset = this,
        primary = Color(0xFF8CD3FF),
        secondary = Color(0xFFD8F0FF),
        background = Color(0xFF10151D),
        surface1 = Color(0xFF171E29),
        surface2 = Color(0xFF1F2836),
        surface3 = Color(0xFF283344),
        solidGlassTop = Color(0xFF222C3B),
        solidGlassBase = Color(0xFF171E29),
        crystalGlassTint = Color(0xFF212D3E),
        liquidGlassTint = Color(0xFF18202B),
        liquidRimAccent = Color(0xFFC8EAFF),
        previewBgStart = Color(0xFF18263A),
        previewBgMid = Color(0xFF283E5C),
        previewBgEnd = Color(0xFF131B29),
    )
    MupaThemePreset.LIQUID -> MupaThemePaletteSpec(
        preset = this,
        primary = Color(0xFFEDF3FA),
        secondary = Color(0xFF8ED8FF),
        background = Color(0xFF0B0D12),
        surface1 = Color(0xFF13161D),
        surface2 = Color(0xFF1A1E27),
        surface3 = Color(0xFF232834),
        solidGlassTop = Color(0xFF222630),
        solidGlassBase = Color(0xFF14171F),
        crystalGlassTint = Color(0xFF1E222B),
        liquidGlassTint = Color(0xFF161922),
        liquidRimAccent = Color(0xFFFFFFFF),
        previewBgStart = Color(0xFF212838),
        previewBgMid = Color(0xFF141822),
        previewBgEnd = Color(0xFF1E2D3D),
    )
    MupaThemePreset.AMBER -> MupaThemePaletteSpec(
        preset = this,
        primary = MupaPalette.CoralPrimary,
        secondary = MupaPalette.WarmAmber,
        background = MupaPalette.Background,
        surface1 = MupaPalette.Surface1,
        surface2 = MupaPalette.Surface2,
        surface3 = MupaPalette.Surface3,
        solidGlassTop = Color(0xFF24242B),
        solidGlassBase = MupaPalette.Surface1,
        crystalGlassTint = Color(0xFF222229),
        liquidGlassTint = Color(0xFF1A1B20),
        liquidRimAccent = MupaPalette.WarmAmber,
        previewBgStart = Color(0xFF3E1C16),
        previewBgMid = Color(0xFF6B2A1E),
        previewBgEnd = Color(0xFF1D1D22),
    )
    MupaThemePreset.TERMINAL_CRT -> MupaThemePaletteSpec(
        preset = this,
        primary = Color(0xFF39FF88),
        secondary = Color(0xFF9BFFBF),
        background = Color(0xFF030604),
        surface1 = Color(0xFF060C08),
        surface2 = Color(0xFF0B150E),
        surface3 = Color(0xFF112116),
        solidGlassTop = Color(0xFF0A140D),
        solidGlassBase = Color(0xFF040805),
        crystalGlassTint = Color(0xFF08110B),
        liquidGlassTint = Color(0xFF050A07),
        liquidRimAccent = Color(0xFF39FF88),
        previewBgStart = Color(0xFF072112),
        previewBgMid = Color(0xFF0D3D22),
        previewBgEnd = Color(0xFF030805),
    )
    MupaThemePreset.MANGA_INK -> MupaThemePaletteSpec(
        preset = this,
        primary = Color(0xFFF6F4EF),
        secondary = Color(0xFFFF5A3C),
        background = Color(0xFF050507),
        surface1 = Color(0xFF0B0B0F),
        surface2 = Color(0xFF14141B),
        surface3 = Color(0xFF1E1E27),
        solidGlassTop = Color(0xFF13131A),
        solidGlassBase = Color(0xFF08080B),
        crystalGlassTint = Color(0xFF101016),
        liquidGlassTint = Color(0xFF07070A),
        liquidRimAccent = Color(0xFFFFFFFF),
        previewBgStart = Color(0xFF1C1C22),
        previewBgMid = Color(0xFF341816),
        previewBgEnd = Color(0xFF060608),
    )
    MupaThemePreset.ANALOG_WALKMAN -> MupaThemePaletteSpec(
        preset = this,
        primary = Color(0xFFFFB020),
        secondary = Color(0xFFFF5A3C),
        background = Color(0xFF11100E),
        surface1 = Color(0xFF191714),
        surface2 = Color(0xFF23201C),
        surface3 = Color(0xFF2F2B25),
        solidGlassTop = Color(0xFF27231E),
        solidGlassBase = Color(0xFF171512),
        crystalGlassTint = Color(0xFF24201B),
        liquidGlassTint = Color(0xFF1A1814),
        liquidRimAccent = Color(0xFFFFCE73),
        previewBgStart = Color(0xFF382814),
        previewBgMid = Color(0xFF63431B),
        previewBgEnd = Color(0xFF151310),
    )
    MupaThemePreset.MIYU_EDITION -> MupaThemePaletteSpec(
        preset = this,
        primary = Color(0xFFFF6B4A),
        secondary = Color(0xFFE2E6F0),
        background = Color(0xFF101116),
        surface1 = Color(0xFF171922),
        surface2 = Color(0xFF202330),
        surface3 = Color(0xFF2B2F40),
        solidGlassTop = Color(0xFF242836),
        solidGlassBase = Color(0xFF161820),
        crystalGlassTint = Color(0xFF202432),
        liquidGlassTint = Color(0xFF171923),
        liquidRimAccent = Color(0xFFE6EAF5),
        previewBgStart = Color(0xFF2E1E26),
        previewBgMid = Color(0xFF5A2C2A),
        previewBgEnd = Color(0xFF141722),
    )
}

fun MupaThemePreset.toColorScheme(isOled: Boolean): ColorScheme {
    val spec = paletteSpec()
    val onPrimaryColor = when (this) {
        MupaThemePreset.TERMINAL_CRT, MupaThemePreset.MANGA_INK -> Color.Black
        else -> MupaPalette.LogoCharcoal
    }
    val outlineAlpha = when (this) {
        MupaThemePreset.TERMINAL_CRT -> 0.72f
        MupaThemePreset.MANGA_INK -> 0.68f
        MupaThemePreset.ANALOG_WALKMAN -> 0.42f
        else -> 0.28f
    }
    val outlineVariantAlpha = when (this) {
        MupaThemePreset.TERMINAL_CRT -> 0.42f
        MupaThemePreset.MANGA_INK -> 0.44f
        MupaThemePreset.ANALOG_WALKMAN -> 0.24f
        else -> 0.14f
    }
    if (isOled) {
        return MupaOledColorScheme.copy(
            primary = spec.primary,
            onPrimary = onPrimaryColor,
            tertiary = spec.secondary,
            outline = spec.primary.copy(alpha = outlineAlpha),
            outlineVariant = spec.primary.copy(alpha = outlineVariantAlpha),
        )
    }
    if (this == MupaThemePreset.AMBER) {
        return MupaEmberColorScheme
    }
    return MupaEmberColorScheme.copy(
        primary = spec.primary,
        onPrimary = onPrimaryColor,
        primaryContainer = spec.surface2,
        onPrimaryContainer = MupaPalette.LogoCream,
        secondary = spec.surface2,
        secondaryContainer = spec.surface2,
        tertiary = spec.secondary,
        background = spec.background,
        surface = spec.background,
        surfaceVariant = spec.surface2,
        surfaceContainerLowest = spec.background,
        surfaceContainerLow = spec.background,
        surfaceContainer = spec.surface1,
        surfaceContainerHigh = spec.surface2,
        surfaceContainerHighest = spec.surface3,
        outline = spec.primary.copy(alpha = outlineAlpha),
        outlineVariant = spec.primary.copy(alpha = outlineVariantAlpha),
    )
}
