package com.xeno.mupa

import android.os.Build
import androidx.compose.ui.graphics.Color
import com.xeno.mupa.core.designsystem.component.MupaBlurEffectCache
import com.xeno.mupa.core.designsystem.theme.UltraDynamicExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Mupa v7.1.0 — "Creamy Glass & True Contrast" Visual Verification Suite:
 * 1. Audit WCAG AA (>= 4.5:1 teks utama, >= 3.0:1 teks sekunder alpha 0.68) pada 12 fixture sampul ekstrem.
 * 2. Verifikasi OKLab Color Crossfade (bebas warna tengah keruh & akurasi round-trip converter).
 * 3. Verifikasi kompensasi radius blur 0.5x Creamy Glass & cap API 31-34.
 */
class MupaV71VisualContrastTest {

    private fun solidCover(argb: Int, w: Int = 64, h: Int = 64): IntArray = IntArray(w * h) { argb }

    private fun splitCover(topArgb: Int, bottomArgb: Int, w: Int = 64, h: Int = 64): IntArray =
        IntArray(w * h) { idx ->
            val y = idx / w
            if (y < h / 2) topArgb else bottomArgb
        }

    @Test
    fun udContrastGuard_all12ExtremeCoversPassWcagAtWorstCasePeak() {
        val primaryText = Color(0xFFF6F4EF)
        val secondaryText = primaryText.copy(alpha = 0.68f)

        val fixtures: List<Pair<String, IntArray>> = listOf(
            "Pastel White-Pink" to splitCover(0xFFFFF0F5.toInt(), 0xFFFFB6C1.toInt()),
            "Neon Yellow" to solidCover(0xFFFFFF33.toInt()),
            "Bright Cyan Sky" to solidCover(0xFF66EEFF.toInt()),
            "Ocean Blue + Sand" to splitCover(0xFF1E88E5.toInt(), 0xFFE6C79C.toInt()),
            "Saturated Red" to solidCover(0xFFFF2222.toInt()),
            "Emerald Mint" to solidCover(0xFF34D399.toInt()),
            "Vivid Magenta" to solidCover(0xFFFF2EE6.toInt()),
            "Warm Sunset Orange" to splitCover(0xFFFF7A18.toInt(), 0xFFFFD166.toInt()),
            "Deep Indigo Night" to solidCover(0xFF1E1B4B.toInt()),
            "Pitch Black" to solidCover(0xFF050507.toInt()),
            "Monochrome Silver" to splitCover(0xFFD8D8DC.toInt(), 0xFF55555C.toInt()),
            "Pure White" to solidCover(0xFFFFFFFF.toInt()),
        )

        var minPrimary = Float.MAX_VALUE
        var minSecondary = Float.MAX_VALUE

        for ((name, pixels) in fixtures) {
            val palette = UltraDynamicExtractor.extractFromArgbPixels(pixels, 64, 64)
            val bgContrast = UltraDynamicExtractor.wcagContrastRatio(primaryText, palette.bgDeep)
            val peak = UltraDynamicExtractor.simulateWorstCasePeakColor(palette)
            val peakPrimary = UltraDynamicExtractor.wcagContrastRatio(primaryText, peak)
            val peakSecondary = UltraDynamicExtractor.wcagContrastRatio(
                UltraDynamicExtractor.compositeOver(secondaryText, peak),
                peak,
            )

            minPrimary = minOf(minPrimary, peakPrimary)
            minSecondary = minOf(minSecondary, peakSecondary)

            println(
                "[BENCH_V71] $name -> bg=${"%.2f".format(bgContrast)}:1 | peakPrimary=${"%.2f".format(peakPrimary)}:1 | peakSecondary=${"%.2f".format(peakSecondary)}:1 | k=${"%.2f".format(palette.glowIntensity)}",
            )

            assertTrue("[$name] bgDeep contrast $bgContrast < 4.5", bgContrast >= 4.5f)
            assertTrue("[$name] worst-case peak primary contrast $peakPrimary < 4.5", peakPrimary >= 4.5f)
            assertTrue("[$name] worst-case peak secondary contrast $peakSecondary < 3.0", peakSecondary >= 3.0f)
        }
        println("[BENCH_V71] WORST_CASE_ACROSS_12_COVERS: primary=${"%.2f".format(minPrimary)}:1, secondary=${"%.2f".format(minSecondary)}:1")
    }

    @Test
    fun oklabCrossfade_roundTripAccurateAndMidpointPreservesLuminance() {
        val blue = Color(0xFF1E6BFF)
        val orange = Color(0xFFFF7A18)

        // Round-trip accuracy check
        for (sample in listOf(blue, orange, Color(0xFF141418), Color(0xFFF6F4EF), Color(0xFF34D399))) {
            val vec = UltraDynamicExtractor.OklabColorConverter.convertToVector(sample)
            val back = UltraDynamicExtractor.OklabColorConverter.convertFromVector(vec)
            assertTrue("Red drift too large for $sample", abs(sample.red - back.red) < 0.015f)
            assertTrue("Green drift too large for $sample", abs(sample.green - back.green) < 0.015f)
            assertTrue("Blue drift too large for $sample", abs(sample.blue - back.blue) < 0.015f)
        }

        // Midpoint blue -> orange in OKLab must stay perceptually luminous (no dark sRGB muddy dip)
        val midOklab = UltraDynamicExtractor.lerpOklab(blue, orange, 0.5f)
        val (lBlue, _, _) = UltraDynamicExtractor.colorToOklch(blue)
        val (lOrange, _, _) = UltraDynamicExtractor.colorToOklch(orange)
        val (lMid, _, _) = UltraDynamicExtractor.colorToOklch(midOklab)
        val expectedMidL = (lBlue + lOrange) * 0.5f
        println("[BENCH_V71] OKLab midpoint L=${"%.3f".format(lMid)} (expected avg=${"%.3f".format(expectedMidL)})")
        assertTrue(
            "OKLab midpoint lightness $lMid should track average $expectedMidL closely",
            abs(lMid - expectedMidL) < 0.06f,
        )
    }

    @Test
    fun creamyGlassBlurCache_downsampledRadiusCompensatedAndCapped() {
        assertEquals(0f, MupaBlurEffectCache.compensatedDownsampledRadiusPx(0f, 0.5f), 0.001f)
        assertEquals(0f, MupaBlurEffectCache.compensatedDownsampledRadiusPx(0.4f, 0.5f), 0.001f)
        assertEquals(12f, MupaBlurEffectCache.compensatedDownsampledRadiusPx(24f, 0.5f, Build.VERSION_CODES.UPSIDE_DOWN_CAKE), 0.001f)
        assertEquals(24f, MupaBlurEffectCache.compensatedDownsampledRadiusPx(48f, 0.5f, Build.VERSION_CODES.UPSIDE_DOWN_CAKE), 0.001f)
        assertEquals(40f, MupaBlurEffectCache.compensatedDownsampledRadiusPx(80f, 0.5f, Build.VERSION_CODES.VANILLA_ICE_CREAM), 0.001f)
        // API 31-34 cap respected even at huge raw radius
        assertTrue(
            MupaBlurEffectCache.compensatedDownsampledRadiusPx(200f, 0.5f, Build.VERSION_CODES.TIRAMISU) <= 54f,
        )
    }

    @Test
    fun oledModeUdBalance_staysVividAndStillExceedsWcagAa() {
        val primaryText = Color(0xFFF6F4EF)
        val secondaryText = primaryText.copy(alpha = 0.68f)
        val chromaticCovers = listOf(
            "Ocean Blue + Sand" to splitCover(0xFF1E88E5.toInt(), 0xFFE6C79C.toInt()),
            "Saturated Red" to solidCover(0xFFFF2222.toInt()),
            "Emerald Mint" to solidCover(0xFF34D399.toInt()),
            "Warm Sunset Orange" to splitCover(0xFFFF7A18.toInt(), 0xFFFFD166.toInt()),
            "Pastel White-Pink" to splitCover(0xFFFFF0F5.toInt(), 0xFFFFB6C1.toInt()),
        )
        for ((name, pixels) in chromaticCovers) {
            val base = UltraDynamicExtractor.extractFromArgbPixels(pixels, 64, 64)
            val oledPalette = base.copy(
                bgDeep = Color.Black,
                glowIntensity = (base.glowIntensity * 0.94f).coerceIn(0f, 1.25f),
            )
            val peak = UltraDynamicExtractor.simulateWorstCasePeakColor(oledPalette)
            val primaryContrast = UltraDynamicExtractor.wcagContrastRatio(primaryText, peak)
            val secondaryContrast = UltraDynamicExtractor.wcagContrastRatio(
                UltraDynamicExtractor.compositeOver(secondaryText, peak),
                peak,
            )
            val (peakL, peakChroma, _) = UltraDynamicExtractor.colorToOklch(peak)
            println(
                "[BENCH_V71_OLED] $name -> peakPrimary=${"%.2f".format(primaryContrast)}:1 | peakSecondary=${"%.2f".format(secondaryContrast)}:1 | L=${"%.3f".format(peakL)} | chroma=${"%.3f".format(peakChroma)}",
            )
            assertTrue("[$name OLED] primary contrast $primaryContrast < 5.5", primaryContrast >= 5.5f)
            assertTrue("[$name OLED] secondary contrast $secondaryContrast < 3.5", secondaryContrast >= 3.5f)
            assertTrue("[$name OLED] aura lightness $peakL too crushed/dark", peakL >= 0.28f)
            assertTrue("[$name OLED] aura chroma $peakChroma too desaturated", peakChroma >= 0.030f)
        }
    }
}
