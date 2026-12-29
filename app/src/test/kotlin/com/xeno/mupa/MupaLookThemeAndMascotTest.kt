package com.xeno.mupa

import androidx.compose.ui.text.font.FontFamily
import com.xeno.mupa.core.designsystem.theme.LookFontMode
import com.xeno.mupa.core.designsystem.theme.LookScreenOverlay
import com.xeno.mupa.core.designsystem.theme.lookSpec
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.designsystem.theme.toColorScheme
import com.xeno.mupa.core.model.MupaAppIconStyle
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.playback.eq.EqPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaLookThemeAndMascotTest {

    @Test
    fun allThemePresetsHaveValidPaletteAndLookSpecs() {
        assertEquals(7, MupaThemePreset.entries.size)
        MupaThemePreset.entries.forEach { preset ->
            val palette = preset.paletteSpec()
            val look = preset.lookSpec()
            val scheme = preset.toColorScheme(isOled = false)
            val oledScheme = preset.toColorScheme(isOled = true)
            assertEquals(preset, palette.preset)
            assertEquals(preset, look.preset)
            assertEquals(palette.primary, scheme.primary)
            assertEquals(palette.primary, oledScheme.primary)
        }
    }

    @Test
    fun legacyThemeNamesMigrateSafelyWithoutCrash() {
        assertEquals(MupaThemePreset.MANGA_INK, MupaThemePreset.fromPersistedName("PURE_INK"))
        assertEquals(MupaThemePreset.TERMINAL_CRT, MupaThemePreset.fromPersistedName("NEON_MATCHA"))
        assertEquals(MupaThemePreset.MIYU_EDITION, MupaThemePreset.fromPersistedName("SAKURA_DUSK"))
        assertEquals(MupaThemePreset.MIYU_EDITION, MupaThemePreset.fromPersistedName("MIDNIGHT_INDIGO"))
        assertEquals(MupaThemePreset.MIYU_EDITION, MupaThemePreset.fromPersistedName("CRIMSON_VINYL"))
        assertEquals(MupaThemePreset.LIQUID, MupaThemePreset.fromPersistedName(null))
        assertEquals(MupaThemePreset.LIQUID, MupaThemePreset.fromPersistedName("UNKNOWN_LEGACY"))
    }

    @Test
    fun terminalCrtLookSpecEnablesMonospaceScanlinesAndTerminalLyrics() {
        val look = MupaThemePreset.TERMINAL_CRT.lookSpec()
        assertEquals(LookFontMode.MONOSPACE_ALL, look.fontMode)
        assertEquals(LookScreenOverlay.CRT_SCANLINES, look.screenOverlay)
        assertTrue(look.terminalLyrics)
        assertTrue(look.disableBlur)
        assertTrue(look.disableCoverTint)
        assertTrue(look.usesSharpGeometry)
        val typo = look.toTypography()
        assertEquals(FontFamily.Monospace, typo.titleLarge.fontFamily)
        assertEquals(FontFamily.Monospace, typo.bodyMedium.fontFamily)
    }

    @Test
    fun backupCodecRoundTripsMascotAndAppIconPreferences() {
        val prefs = UserPreferences(
            themePreset = MupaThemePreset.MIYU_EDITION,
            mascotEnabled = false,
            appIconStyle = MupaAppIconStyle.MIYU_CORAL,
        )
        val json = MupaBackupCodec.exportJson(
            preferences = prefs,
            eqPreset = EqPreset.FLAT,
            eqGainsDb = EqPreset.FLAT.gainsDb,
        )
        val restored = MupaBackupCodec.importJson(json).getOrThrow()
        assertEquals(MupaThemePreset.MIYU_EDITION, restored.preferences.themePreset)
        assertFalse(restored.preferences.mascotEnabled)
        assertEquals(MupaAppIconStyle.MIYU_CORAL, restored.preferences.appIconStyle)
    }

    @Test
    fun miniPlayerBlurRemainsEnabledAcrossAllThemesWhenGlassStyleActive() {
        MupaThemePreset.entries.forEach { preset ->
            val liquid = com.xeno.mupa.core.designsystem.theme.MupaAppearance(
                glassStyle = com.xeno.mupa.core.model.GlassStyle.LIQUID_PLUS,
                themePreset = preset,
                isPerformanceMode = false,
            )
            val frosted = liquid.copy(glassStyle = com.xeno.mupa.core.model.GlassStyle.CRYSTAL)
            assertTrue("Expected LIQUID_PLUS blur active on $preset", liquid.shouldUseBlurEffect)
            assertTrue("Expected CRYSTAL blur active on $preset", frosted.shouldUseBlurEffect)
        }
    }

    @Test
    fun oledModePreservesHighContrastOnPrimaryForCrtAndManga() {
        val crtOled = MupaThemePreset.TERMINAL_CRT.toColorScheme(isOled = true)
        val mangaOled = MupaThemePreset.MANGA_INK.toColorScheme(isOled = true)
        assertEquals(androidx.compose.ui.graphics.Color.Black, crtOled.onPrimary)
        assertEquals(androidx.compose.ui.graphics.Color.Black, mangaOled.onPrimary)
    }
}
