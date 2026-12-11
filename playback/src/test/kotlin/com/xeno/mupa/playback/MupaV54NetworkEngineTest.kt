package com.xeno.mupa.playback

import com.xeno.mupa.core.model.MupaHyperEngineConfig
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV54NetworkEngineTest {

    @After
    fun tearDown() {
        MupaHyperEngineConfig.isEnabled = false
        MupaHyperEngineConfig.secretFlagshipUnlocked = false
        MupaHyperEngineConfig.secretFlagshipActive = false
        MupaHyperEngineConfig.unliModeUnlocked = false
        MupaHyperEngineConfig.unliModeActive = false
        MupaHyperEngineConfig.isDataSaverEnabled = false
        MupaMediaSessionBridge.isAppForeground = true
    }

    @Test
    fun `rebuffer floor stays anti-stutter across Standard Flagship Overdrive and UNLI`() {
        // Standard
        assertTrue(MupaHyperEngineConfig.exoRebufferMs >= 2_000)
        assertTrue(MupaHyperEngineConfig.exoPlaybackBufferMs in 350..650)

        // Flagship
        MupaHyperEngineConfig.isEnabled = true
        assertTrue(MupaHyperEngineConfig.exoRebufferMs >= 2_000)

        // Overdrive
        MupaHyperEngineConfig.secretFlagshipUnlocked = true
        MupaHyperEngineConfig.secretFlagshipActive = true
        assertTrue(MupaHyperEngineConfig.exoRebufferMs >= 2_000)
        assertTrue(MupaHyperEngineConfig.exoPlaybackBufferMs in 350..500)

        // UNLI
        MupaHyperEngineConfig.unliModeUnlocked = true
        MupaHyperEngineConfig.unliModeActive = true
        assertTrue(MupaHyperEngineConfig.exoRebufferMs >= 2_000)
        assertTrue(MupaHyperEngineConfig.exoPlaybackBufferMs in 350..500)
    }

    @Test
    fun `google video host detection accepts subdomains and rejects unrelated hosts`() {
        assertTrue(MupaChunkedRangeDataSource.isGoogleVideoHost("rr1---sn-4g5e6nzz.googlevideo.com"))
        assertTrue(MupaChunkedRangeDataSource.isGoogleVideoHost("googlevideo.com"))
        assertTrue(!MupaChunkedRangeDataSource.isGoogleVideoHost("api.deezer.com"))
    }
}
