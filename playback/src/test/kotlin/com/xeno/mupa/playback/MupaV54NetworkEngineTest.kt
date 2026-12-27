package com.xeno.mupa.playback

import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        MupaHyperEngineConfig.isOsDataSaverActive = false
        MupaHyperEngineConfig.isActiveNetworkMetered = false
        MupaHyperEngineConfig.isCurrentlyOnMeteredCellular = false
        MupaMediaSessionBridge.isAppForeground = true
        MupaNetworkAbConfig.resetDefaults()
    }

    @Test
    fun `V8_2 buffer profiles enforce anti-stutter start and rebuffer targets across all modes`() {
        // Wi-Fi Default
        assertEquals(15_000, MupaHyperEngineConfig.exoMinBufferMs)
        assertEquals(60_000, MupaHyperEngineConfig.exoMaxBufferMs)
        assertEquals(1_000, MupaHyperEngineConfig.exoPlaybackBufferMs)
        assertEquals(2_500, MupaHyperEngineConfig.exoRebufferMs)
        assertEquals(8 * 1024 * 1024, MupaHyperEngineConfig.exoTargetBufferBytes)

        // MupaEngine (Wi-Fi)
        MupaHyperEngineConfig.isEnabled = true
        assertEquals(25_000, MupaHyperEngineConfig.exoMinBufferMs)
        assertEquals(90_000, MupaHyperEngineConfig.exoMaxBufferMs)
        assertEquals(1_000, MupaHyperEngineConfig.exoPlaybackBufferMs)
        assertEquals(2_500, MupaHyperEngineConfig.exoRebufferMs)
        assertEquals(16 * 1024 * 1024, MupaHyperEngineConfig.exoTargetBufferBytes)

        // Overdrive (Wi-Fi)
        MupaHyperEngineConfig.secretFlagshipUnlocked = true
        MupaHyperEngineConfig.secretFlagshipActive = true
        assertEquals(25_000, MupaHyperEngineConfig.exoMinBufferMs)
        assertEquals(90_000, MupaHyperEngineConfig.exoMaxBufferMs)
        assertEquals(1_000, MupaHyperEngineConfig.exoPlaybackBufferMs)
        assertEquals(16 * 1024 * 1024, MupaHyperEngineConfig.exoTargetBufferBytes)

        // UNLI (Wi-Fi)
        MupaHyperEngineConfig.unliModeUnlocked = true
        MupaHyperEngineConfig.unliModeActive = true
        assertEquals(30_000, MupaHyperEngineConfig.exoMinBufferMs)
        assertEquals(120_000, MupaHyperEngineConfig.exoMaxBufferMs)
        assertEquals(1_000, MupaHyperEngineConfig.exoPlaybackBufferMs)
        assertEquals(24 * 1024 * 1024, MupaHyperEngineConfig.exoTargetBufferBytes)

        // Cellular (metered overrides Wi-Fi aggressive targets)
        MupaHyperEngineConfig.isActiveNetworkMetered = true
        assertEquals(15_000, MupaHyperEngineConfig.exoMinBufferMs)
        assertEquals(45_000, MupaHyperEngineConfig.exoMaxBufferMs)
        assertEquals(1_500, MupaHyperEngineConfig.exoPlaybackBufferMs)
        assertEquals(3_000, MupaHyperEngineConfig.exoRebufferMs)
        assertEquals(6 * 1024 * 1024, MupaHyperEngineConfig.exoTargetBufferBytes)

        // Data Saver / OS Data Saver
        MupaHyperEngineConfig.isOsDataSaverActive = true
        assertEquals(10_000, MupaHyperEngineConfig.exoMinBufferMs)
        assertEquals(20_000, MupaHyperEngineConfig.exoMaxBufferMs)
        assertEquals(1_200, MupaHyperEngineConfig.exoPlaybackBufferMs)
        assertEquals(2_500, MupaHyperEngineConfig.exoRebufferMs)
        assertEquals(3 * 1024 * 1024, MupaHyperEngineConfig.exoTargetBufferBytes)
    }

    @Test
    fun `google video host detection accepts subdomains and rejects unrelated hosts`() {
        assertTrue(MupaChunkedRangeDataSource.isGoogleVideoHost("rr1---sn-4g5e6nzz.googlevideo.com"))
        assertTrue(MupaChunkedRangeDataSource.isGoogleVideoHost("googlevideo.com"))
        assertFalse(MupaChunkedRangeDataSource.isGoogleVideoHost("api.deezer.com"))
    }
}
