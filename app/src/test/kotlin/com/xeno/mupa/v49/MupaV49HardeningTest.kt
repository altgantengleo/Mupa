package com.xeno.mupa.v49

import android.os.Build
import com.xeno.mupa.core.designsystem.component.MupaBlurEffectCache
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.playback.MupaAudioDecoderPolicy
import com.xeno.mupa.playback.MupaCrossfadeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV49HardeningTest {

    @Test
    fun removedMinimalStyleMigratesSafelyToMupaAura() {
        assertEquals(3, FullPlayerStyle.entries.size)
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName("MUPA_MINIMAL"))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName("CASSETTE_DECK"))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName(null))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName("UNKNOWN_LEGACY"))
        assertEquals(FullPlayerStyle.FULL_BLEED, FullPlayerStyle.fromPersistedName("FULL_BLEED"))
        assertEquals(FullPlayerStyle.VINYL_TURNTABLE, FullPlayerStyle.fromPersistedName("VINYL_TURNTABLE"))
        assertEquals(FullPlayerStyle.MUPA_AURA, FullPlayerStyle.fromPersistedName("MUPA_AURA"))
    }

    @Test
    fun unitySumCapNeverExceedsOneAcrossFullCrossfadeCurve() {
        for (step in 0..100) {
            val p = step / 100f
            val (outGain, inGain) = MupaCrossfadeConfig.computeUnityCappedGains(p)
            assertTrue("outGain out of range at p=$p: $outGain", outGain in 0f..1f)
            assertTrue("inGain out of range at p=$p: $inGain", inGain in 0f..1f)
            assertTrue("sum exceeded 1.0 at p=$p: ${outGain + inGain}", outGain + inGain <= 1.0001f)
        }
        val (outStart, inStart) = MupaCrossfadeConfig.computeUnityCappedGains(0f)
        assertEquals(1f, outStart, 0.0001f)
        assertEquals(0f, inStart, 0.0001f)

        val (outMid, inMid) = MupaCrossfadeConfig.computeUnityCappedGains(0.5f)
        assertEquals(0.5f, outMid, 0.01f)
        assertEquals(0.5f, inMid, 0.01f)

        val (outEnd, inEnd) = MupaCrossfadeConfig.computeUnityCappedGains(1f)
        assertEquals(0f, outEnd, 0.0001f)
        assertEquals(1f, inEnd, 0.0001f)
    }

    @Test
    fun audioDecoderPolicyRanksGoogleReferenceAboveOemDecoders() {
        assertEquals(0, MupaAudioDecoderPolicy.decoderRank("c2.android.flac.decoder"))
        assertEquals(0, MupaAudioDecoderPolicy.decoderRank("OMX.google.flac.decoder"))
        assertEquals(2, MupaAudioDecoderPolicy.decoderRank("c2.sec.flac.decoder"))
        assertEquals(2, MupaAudioDecoderPolicy.decoderRank("c2.mtk.flac.decoder"))
        assertEquals(2, MupaAudioDecoderPolicy.decoderRank("OMX.qcom.audio.decoder.flac"))
        assertEquals(1, MupaAudioDecoderPolicy.decoderRank("c2.custom.flac.decoder"))
    }

    @Test
    fun blurEffectCacheClampsApi31To34At54PxAndAllowsHigherOnApi35Plus() {
        assertEquals(0f, MupaBlurEffectCache.quantizeRadiusPx(0.3f, sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE), 0.001f)
        val clampedApi34 = MupaBlurEffectCache.quantizeRadiusPx(90f, sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        assertTrue("API 34 blur must stay <= 54f, got $clampedApi34", clampedApi34 <= 54f)
        val api35 = MupaBlurEffectCache.quantizeRadiusPx(80f, sdkInt = 35)
        assertEquals(80f, api35, 0.01f)
    }
}
