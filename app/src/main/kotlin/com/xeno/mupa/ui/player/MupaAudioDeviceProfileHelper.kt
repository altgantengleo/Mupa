package com.xeno.mupa.ui.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor

/**
 * Helper modular profil audio per perangkat output (speaker / kabel / Bluetooth) untuk MupaPlayerViewModel.
 */
internal object MupaAudioDeviceProfileHelper {
    private const val PREFS_NAME = "mupa_audio_prefs"

    data class LoadedDeviceAudioProfile(
        val preset: EqPreset,
        val gainsDb: List<Float>,
        val subBassDb: Float,
        val volumeBoostPercent: Int,
    )

    fun detectActiveProfile(context: Context): Pair<String, String> = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return@runCatching "speaker" to "Speaker HP"
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val bt = outputs.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                d.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        }
        if (bt != null) {
            val name = bt.productName?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: "TWS / Bluetooth"
            return@runCatching "bluetooth" to name
        }
        val wired = outputs.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (wired != null) {
            return@runCatching "wired" to "Audio Kabel / USB"
        }
        "speaker" to "Speaker HP"
    }.getOrDefault("speaker" to "Speaker HP")

    fun loadProfile(context: Context, profileKey: String): LoadedDeviceAudioProfile {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val presetName = prefs.getString("eq_${profileKey}_preset", null)
        val preset = EqPreset.entries.firstOrNull { it.name == presetName } ?: EqPreset.FLAT
        val gainsCsv = prefs.getString("eq_${profileKey}_gains", null)
        val gains = gainsCsv?.split(',')?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == FiveBandEqualizerProcessor.BAND_COUNT }
            ?: preset.gainsDb
        val subBass = prefs.getFloat("eq_${profileKey}_subbass", 0f)
            .coerceIn(0f, FiveBandEqualizerProcessor.MAX_GAIN_DB)
        val boost = prefs.getInt(
            "eq_${profileKey}_boost",
            prefs.getInt("volume_boost_percent", 100),
        ).coerceIn(
            FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT,
            FiveBandEqualizerProcessor.MAX_VOLUME_BOOST_PERCENT,
        )
        return LoadedDeviceAudioProfile(
            preset = preset,
            gainsDb = gains,
            subBassDb = subBass,
            volumeBoostPercent = boost,
        )
    }

    fun saveProfile(
        context: Context,
        profileKey: String,
        preset: EqPreset,
        gainsDb: List<Float>,
        subBassDb: Float,
        volumeBoostPercent: Int,
    ) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("eq_${profileKey}_preset", preset.name)
                .putString("eq_${profileKey}_gains", gainsDb.joinToString(","))
                .putFloat("eq_${profileKey}_subbass", subBassDb)
                .putInt("eq_${profileKey}_boost", volumeBoostPercent)
                .putInt("volume_boost_percent", volumeBoostPercent)
                .apply()
        }
    }
}
