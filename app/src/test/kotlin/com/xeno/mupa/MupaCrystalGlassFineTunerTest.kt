package com.xeno.mupa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.xeno.mupa.core.designsystem.component.MupaBlurEffectCache
import com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.ui.screens.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MupaCrystalGlassFineTunerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun defaultValuesMatchCrystalGlassV21ExactCalibration() {
        assertEquals(18f, MupaCrystalGlassTuningMath.blurRadiusDp(0.50f), 1e-4f)
        assertEquals(8f, MupaCrystalGlassTuningMath.blurRadiusDp(0.0f), 1e-4f)
        assertEquals(28f, MupaCrystalGlassTuningMath.blurRadiusDp(1.0f), 1e-4f)

        // Exact v2.1 parity: baseVeil = 0.34 + 0.22 * lumFactor
        val lum = 0.475f // lumFactor = 0.5
        assertEquals(0.45f, MupaCrystalGlassTuningMath.baseVeilAlpha(0.50f, lum), 1e-4f)
        assertEquals(1.0f, MupaCrystalGlassTuningMath.sheenMultiplier(0.50f), 1e-4f)
    }

    @Test
    fun sanitizesNanInfinityAndOutOfRangeInputsSafely() {
        assertEquals(0.50f, MupaCrystalGlassTuningMath.sanitize(Float.NaN), 1e-6f)
        assertEquals(0.50f, MupaCrystalGlassTuningMath.sanitize(Float.POSITIVE_INFINITY), 1e-6f)
        assertEquals(0.0f, MupaCrystalGlassTuningMath.sanitize(-10f), 1e-6f)
        assertEquals(1.0f, MupaCrystalGlassTuningMath.sanitize(42f), 1e-6f)

        // Max frost blur (28dp @ 3x & 4x density) after 0.5x downsample must stay <= 54px cap on API 34
        val maxDownsampledPx3x = MupaBlurEffectCache.compensatedDownsampledRadiusPx(
            rawRadiusPx = MupaCrystalGlassTuningMath.blurRadiusDp(1.0f) * 3f,
            downscale = 0.5f,
            sdkInt = 34,
        )
        val maxDownsampledPx4x = MupaBlurEffectCache.compensatedDownsampledRadiusPx(
            rawRadiusPx = MupaCrystalGlassTuningMath.blurRadiusDp(1.0f) * 4f,
            downscale = 0.5f,
            sdkInt = 34,
        )
        assertTrue("Expected downsampled max frost blur @3x <= 54px, got $maxDownsampledPx3x", maxDownsampledPx3x <= 54f)
        assertTrue("Expected downsampled max frost blur @4x <= 54px, got $maxDownsampledPx4x", maxDownsampledPx4x <= 54f)
    }

    @Test
    fun glareProtectionMonotonicallyReducesWhiteBackdropLuminanceAndPreservesWcagContrast() {
        val baseVeil = MupaCrystalGlassTuningMath.baseVeilAlpha(0.50f, adaptiveLuminance = 0.80f)
        val lumaLowProt = MupaCrystalGlassTuningMath.simulateGlareProtectedLuma(
            backdropLuma = 1.0f,
            tintLuma = 0.01f,
            baseVeil = baseVeil,
            glareProtection = 0.0f,
        )
        val lumaMidProt = MupaCrystalGlassTuningMath.simulateGlareProtectedLuma(
            backdropLuma = 1.0f,
            tintLuma = 0.01f,
            baseVeil = baseVeil,
            glareProtection = 0.50f,
        )
        val lumaMaxProt = MupaCrystalGlassTuningMath.simulateGlareProtectedLuma(
            backdropLuma = 1.0f,
            tintLuma = 0.01f,
            baseVeil = baseVeil,
            glareProtection = 1.0f,
        )

        assertTrue("Glare protection 50% must darken pure white glare vs 0%", lumaMidProt < lumaLowProt)
        assertTrue("Glare protection 100% must darken pure white glare vs 50%", lumaMaxProt < lumaMidProt)

        // WCAG contrast of pure white text (L=1.0) on mid & max glare-protected surface >= 4.5:1
        val contrastMid = (1.0f + 0.05f) / (lumaMidProt + 0.05f)
        val contrastMax = (1.0f + 0.05f) / (lumaMaxProt + 0.05f)
        assertTrue("Default 50% glare protection WCAG contrast must be >= 4.5:1, got $contrastMid", contrastMid >= 4.5f)
        assertTrue("Max 100% glare protection WCAG contrast must be >= 7.0:1, got $contrastMax", contrastMax >= 7.0f)
    }

    @Test
    fun backupCodecRoundTripsCrystalGlassTuningAndSanitizesBadValues() {
        val prefs = UserPreferences(
            glassStyle = GlassStyle.CRYSTAL,
            crystalFrostIntensity = 0.82f,
            crystalTintIntensity = 0.25f,
            crystalGlareProtection = 0.90f,
        )
        val exported = MupaBackupCodec.exportJson(
            preferences = prefs,
            eqPreset = EqPreset.FLAT,
            eqGainsDb = EqPreset.FLAT.gainsDb,
        )
        val restored = MupaBackupCodec.importJson(exported).getOrThrow()
        assertEquals(0.82f, restored.preferences.crystalFrostIntensity, 1e-4f)
        assertEquals(0.25f, restored.preferences.crystalTintIntensity, 1e-4f)
        assertEquals(0.90f, restored.preferences.crystalGlareProtection, 1e-4f)

        // Legacy backup without crystal tuning keys defaults cleanly to 0.50f
        val legacyJson = """{"app":"mupa","schemaVersion":2,"glassStyle":"CRYSTAL"}"""
        val legacyRestored = MupaBackupCodec.importJson(legacyJson).getOrThrow()
        assertEquals(0.50f, legacyRestored.preferences.crystalFrostIntensity, 1e-4f)
        assertEquals(0.50f, legacyRestored.preferences.crystalTintIntensity, 1e-4f)
        assertEquals(0.50f, legacyRestored.preferences.crystalGlareProtection, 1e-4f)
    }

    @Test
    fun settingsAppearanceShowsFineTunerWhenCrystalSelectedAndResetRestoresDefaults() {
        var latestFrost = 0.80f
        var latestTint = 0.20f
        var latestGlare = 0.90f
        var persistedCount = 0

        composeRule.setContent {
            val prefs = UserPreferences(
                glassStyle = GlassStyle.CRYSTAL,
                crystalFrostIntensity = latestFrost,
                crystalTintIntensity = latestTint,
                crystalGlareProtection = latestGlare,
            )
            MupaTheme(
                appearance = MupaAppearance(
                    glassStyle = prefs.glassStyle,
                    crystalFrostIntensity = prefs.crystalFrostIntensity,
                    crystalTintIntensity = prefs.crystalTintIntensity,
                    crystalGlareProtection = prefs.crystalGlareProtection,
                ),
            ) {
                SettingsScreen(
                    preferences = prefs,
                    connectedFoldersCount = 0,
                    audioCacheBytes = 0L,
                    statusMessage = null,
                    onBack = {},
                    onGlassStyleChange = {},
                    onCrystalGlassTuningChange = { f, t, g, persist ->
                        latestFrost = f
                        latestTint = t
                        latestGlare = g
                        if (persist) persistedCount++
                    },
                    onOledModeChange = {},
                    onUltraDynamicChange = {},
                    onPerformanceModeChange = {},
                    onStripArtistNameChange = {},
                    onOpenEqualizer = {},
                    onClearAudioCache = {},
                    onImportLocalFolder = {},
                    onRescanLocalFolders = {},
                    onExportBackup = {},
                    onImportBackup = {},
                    onClearImageAndLyricsCache = {},
                    onOpenAttribution = {},
                )
            }
        }

        // Open "Tampilan & Tema" category in Settings Hub
        composeRule.onNodeWithText("Tampilan & Tema").performClick()
        composeRule.waitForIdle()

        // Scroll LazyColumn to Appearance group where Fine-Tuner panel lives
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("crystal_glass_fine_tuner_panel"))
        composeRule.waitForIdle()

        // Fine-Tuner panel & all 3 sliders are rendered
        composeRule.onNodeWithTag("crystal_glass_fine_tuner_panel").assertExists()
        composeRule.onNodeWithTag("crystal_frost_slider").assertExists()
        composeRule.onNodeWithTag("crystal_tint_slider").assertExists()
        composeRule.onNodeWithTag("crystal_glare_slider").assertExists()

        // Tap Reset -> restores exact 0.50f / 0.50f / 0.50f with persist=true
        composeRule.onNodeWithTag("crystal_glass_reset_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0.50f, latestFrost, 1e-4f)
        assertEquals(0.50f, latestTint, 1e-4f)
        assertEquals(0.50f, latestGlare, 1e-4f)
        assertEquals(1, persistedCount)
    }

    @Test
    fun settingsAppearanceHidesFineTunerWhenSolidSelected() {
        composeRule.setContent {
            val prefs = UserPreferences(glassStyle = GlassStyle.SOLID)
            MupaTheme(appearance = MupaAppearance(glassStyle = GlassStyle.SOLID)) {
                SettingsScreen(
                    preferences = prefs,
                    connectedFoldersCount = 0,
                    audioCacheBytes = 0L,
                    statusMessage = null,
                    onBack = {},
                    onGlassStyleChange = {},
                    onOledModeChange = {},
                    onUltraDynamicChange = {},
                    onPerformanceModeChange = {},
                    onStripArtistNameChange = {},
                    onOpenEqualizer = {},
                    onClearAudioCache = {},
                    onImportLocalFolder = {},
                    onRescanLocalFolders = {},
                    onExportBackup = {},
                    onImportBackup = {},
                    onClearImageAndLyricsCache = {},
                    onOpenAttribution = {},
                )
            }
        }

        composeRule.onNodeWithText("Tampilan & Tema").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasText("Permukaan Melayang"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("crystal_glass_fine_tuner_panel").assertDoesNotExist()
    }

    @Test
    fun sliderDragEmitsLiveUpdatesThenPersistsOnRelease() {
        val events = mutableListOf<Pair<Float, Boolean>>()
        var prefs by mutableStateOf(
            UserPreferences(
                glassStyle = GlassStyle.CRYSTAL,
                crystalFrostIntensity = 0.50f,
                crystalTintIntensity = 0.50f,
                crystalGlareProtection = 0.50f,
            ),
        )

        composeRule.setContent {
            MupaTheme(
                appearance = MupaAppearance(
                    glassStyle = prefs.glassStyle,
                    crystalFrostIntensity = prefs.crystalFrostIntensity,
                    crystalTintIntensity = prefs.crystalTintIntensity,
                    crystalGlareProtection = prefs.crystalGlareProtection,
                ),
            ) {
                SettingsScreen(
                    preferences = prefs,
                    connectedFoldersCount = 0,
                    audioCacheBytes = 0L,
                    statusMessage = null,
                    onBack = {},
                    onGlassStyleChange = {},
                    onCrystalGlassTuningChange = { f, t, g, persist ->
                        events += (f to persist)
                        prefs = prefs.copy(
                            crystalFrostIntensity = f,
                            crystalTintIntensity = t,
                            crystalGlareProtection = g,
                        )
                    },
                    onOledModeChange = {},
                    onUltraDynamicChange = {},
                    onPerformanceModeChange = {},
                    onStripArtistNameChange = {},
                    onOpenEqualizer = {},
                    onClearAudioCache = {},
                    onImportLocalFolder = {},
                    onRescanLocalFolders = {},
                    onExportBackup = {},
                    onImportBackup = {},
                    onClearImageAndLyricsCache = {},
                    onOpenAttribution = {},
                )
            }
        }

        composeRule.onNodeWithText("Tampilan & Tema").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("crystal_frost_slider"))
        composeRule.waitForIdle()
        // Bring crystal_frost_slider into the visible viewport inside the tall group_appearance card without overshooting
        var attempts = 0
        while (attempts < 8) {
            val visible = runCatching {
                composeRule.onNodeWithTag("crystal_frost_slider").assertIsDisplayed()
                true
            }.getOrDefault(false)
            if (visible) break
            composeRule.onNodeWithTag("settings_lazy_list").performTouchInput {
                swipeUp(startY = bottom * 0.70f, endY = bottom * 0.45f)
            }
            composeRule.waitForIdle()
            attempts++
        }
        composeRule.onNodeWithTag("crystal_frost_slider").assertIsDisplayed()

        // Deterministic horizontal press-and-drag (no fling variance across Windows/Linux Robolectric viewports)
        composeRule.onNodeWithTag("crystal_frost_slider").performTouchInput {
            val start = androidx.compose.ui.geometry.Offset(width * 0.50f, height * 0.50f)
            val mid = androidx.compose.ui.geometry.Offset(width * 0.72f, height * 0.50f)
            val end = androidx.compose.ui.geometry.Offset(width * 0.86f, height * 0.50f)
            down(start)
            advanceEventTime(64L)
            moveTo(mid)
            advanceEventTime(64L)
            moveTo(end)
            advanceEventTime(64L)
            up()
        }
        composeRule.waitForIdle()

        assertTrue("Dragging Frost slider must emit live preview updates (persist=false), events=$events", events.any { !it.second })
        assertTrue("Releasing Frost slider must commit persistence (persist=true), events=$events", events.lastOrNull()?.second == true)
        assertTrue("Swiping Frost slider right must increase frost above 0.50f, got ${events.lastOrNull()?.first}", (events.lastOrNull()?.first ?: 0f) > 0.55f)
    }
}
