package com.xeno.mupa

import android.content.Context
import com.xeno.mupa.data.car.MupaCarCatalog
import com.xeno.mupa.playback.MupaCrossfadeConfig
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor
import com.xeno.mupa.ui.player.MupaAudioDeviceProfileHelper
import dagger.Lazy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Lagu yang dinyalakan dari headset harus terdengar sama seperti dari aplikasi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SoundWithoutScreenTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun catalog(): MupaCarCatalog {
        fun <T> unused() = Lazy<T> { error("tidak dipakai") }
        return MupaCarCatalog(
            context, unused(), unused(), unused(), unused(), unused(), unused(), unused(),
            { FiveBandEqualizerProcessor() }, { MupaAudioFxChainProcessor() },
        )
    }

    @After fun reset() = MupaCrossfadeConfig.setUserPlaybackParameters(1f, 1f)

    @Test
    fun usesTheSpeedOfTheCurrentDeviceNotTheOldSharedOne() {
        val device = MupaAudioDeviceProfileHelper.detectActiveDevice(context).profileKey
        val saved = context.getSharedPreferences("mupa_audio_prefs", Context.MODE_PRIVATE)
        saved.edit().putFloat("playback_speed", 0.85f).commit()
        catalog().applySavedSound()
        assertEquals(1f, MupaCrossfadeConfig.getUserPlaybackSpeed(), 0f)

        saved.edit().putFloat("eq_${device}_speed", 1.25f).commit()
        catalog().applySavedSound()
        assertEquals(1.25f, MupaCrossfadeConfig.getUserPlaybackSpeed(), 0f)
    }
}
