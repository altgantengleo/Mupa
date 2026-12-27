package com.xeno.mupa.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class MupaAdaptiveLoadControlTest {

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
    fun `time-over-size priority keeps loading below minBufferMs even when targetBytes exceeded`() {
        val lc = MupaAdaptiveLoadControl()
        // Wi-Fi Default: minBufferMs = 15_000, maxBufferMs = 60_000, targetBytes = 8 MB
        val overTargetBytes = 12 * 1024 * 1024

        // Below minBufferMs (e.g., high-bitrate FLAC at 10s using 12 MB) -> MUST continue loading!
        assertTrue(
            lc.evaluateContinueLoading(
                bufferedDurationUs = 10_000_000L,
                allocatedBytes = overTargetBytes,
            ),
        )

        // Once bufferedDurationUs >= minBufferMs AND allocatedBytes >= targetBytes -> stop loading!
        assertFalse(
            lc.evaluateContinueLoading(
                bufferedDurationUs = 15_000_000L,
                allocatedBytes = overTargetBytes,
            ),
        )

        // Between min and max with low memory -> stay stopped (hysteresis) until dropping below minBufferMs
        assertFalse(
            lc.evaluateContinueLoading(
                bufferedDurationUs = 20_000_000L,
                allocatedBytes = 2 * 1024 * 1024,
            ),
        )

        // Drops below minBufferMs again -> resume loading
        assertTrue(
            lc.evaluateContinueLoading(
                bufferedDurationUs = 14_500_000L,
                allocatedBytes = 2 * 1024 * 1024,
            ),
        )

        // Reaches maxBufferMs with low bytes -> stop loading
        assertFalse(
            lc.evaluateContinueLoading(
                bufferedDurationUs = 60_000_000L,
                allocatedBytes = 2 * 1024 * 1024,
            ),
        )
    }

    @Test
    fun `start buffer adapts cleanly to Wi-Fi 1000ms vs Cellular 1500ms vs OS Data Saver 1200ms`() {
        val lc = MupaAdaptiveLoadControl()

        // Wi-Fi Default: 1000 ms
        MupaHyperEngineConfig.isActiveNetworkMetered = false
        assertFalse(lc.evaluateStartPlayback(bufferedDurationUs = 999_000L, playbackSpeed = 1f, rebuffering = false))
        assertTrue(lc.evaluateStartPlayback(bufferedDurationUs = 1_000_000L, playbackSpeed = 1f, rebuffering = false))

        // Cellular (metered): 1500 ms
        MupaHyperEngineConfig.isActiveNetworkMetered = true
        assertFalse(lc.evaluateStartPlayback(bufferedDurationUs = 1_499_000L, playbackSpeed = 1f, rebuffering = false))
        assertTrue(lc.evaluateStartPlayback(bufferedDurationUs = 1_500_000L, playbackSpeed = 1f, rebuffering = false))

        // OS Data Saver: 1200 ms
        MupaHyperEngineConfig.isOsDataSaverActive = true
        assertFalse(lc.evaluateStartPlayback(bufferedDurationUs = 1_199_000L, playbackSpeed = 1f, rebuffering = false))
        assertTrue(lc.evaluateStartPlayback(bufferedDurationUs = 1_200_000L, playbackSpeed = 1f, rebuffering = false))
    }

    @Test
    fun `A-B overrideStartBufferMs overrides auto buffer and restores when null`() {
        val lc = MupaAdaptiveLoadControl()
        MupaHyperEngineConfig.isActiveNetworkMetered = true // auto = 1500ms

        MupaNetworkAbConfig.overrideStartBufferMs = 450
        assertFalse(lc.evaluateStartPlayback(bufferedDurationUs = 449_000L, playbackSpeed = 1f, rebuffering = false))
        assertTrue(lc.evaluateStartPlayback(bufferedDurationUs = 450_000L, playbackSpeed = 1f, rebuffering = false))

        MupaNetworkAbConfig.overrideStartBufferMs = null
        assertFalse(lc.evaluateStartPlayback(bufferedDurationUs = 1_000_000L, playbackSpeed = 1f, rebuffering = false))
        assertTrue(lc.evaluateStartPlayback(bufferedDurationUs = 1_500_000L, playbackSpeed = 1f, rebuffering = false))
    }

    @Test
    fun `background rebuffer floor enforces 2600ms minimum on Wi-Fi while preserving 3000ms on Cellular`() {
        val lc = MupaAdaptiveLoadControl()
        MupaMediaSessionBridge.isAppForeground = false

        // Wi-Fi configured rebuffer is 2500ms -> raised to 2600ms floor in background
        MupaHyperEngineConfig.isActiveNetworkMetered = false
        assertFalse(lc.evaluateStartPlayback(bufferedDurationUs = 2_550_000L, playbackSpeed = 1f, rebuffering = true))
        assertTrue(lc.evaluateStartPlayback(bufferedDurationUs = 2_600_000L, playbackSpeed = 1f, rebuffering = true))

        // Cellular configured rebuffer is 3000ms -> stays 3000ms
        MupaHyperEngineConfig.isActiveNetworkMetered = true
        assertFalse(lc.evaluateStartPlayback(bufferedDurationUs = 2_900_000L, playbackSpeed = 1f, rebuffering = true))
        assertTrue(lc.evaluateStartPlayback(bufferedDurationUs = 3_000_000L, playbackSpeed = 1f, rebuffering = true))
    }

    @Test
    fun `Cronet engine holder stays disabled by default A-B flag and delegates to OkHttp fallback`() {
        assertFalse(MupaNetworkAbConfig.cronetEnabled)
        assertFalse(MupaCronetEngineHolder.isAvailable())
        assertFalse(MupaCronetEngineHolder.isQuicReady)

        val fakeOkHttpDataSource = object : DataSource {
            override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) = Unit
            override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long = 0L
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = -1
            override fun getUri(): android.net.Uri? = null
            override fun close() = Unit
        }
        val factory = MupaCronetEngineHolder.HybridFactory(
            okHttpFallbackFactory = DataSource.Factory { fakeOkHttpDataSource },
        )
        assertSame(fakeOkHttpDataSource, factory.createDataSource())
    }
}
