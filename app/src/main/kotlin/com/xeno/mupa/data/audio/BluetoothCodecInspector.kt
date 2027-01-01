package com.xeno.mupa.data.audio

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class ActiveOutputAudioInfo(
    val routeName: String,
    val codecLabel: String,
    val sampleRateLabel: String = "",
)

/**
 * Mupa v3.8.0 — Inspektor Output Audio & Codec Bluetooth aktif (LDAC / aptX / AAC / SBC / LE Audio / USB DAC).
 * Aman tanpa crash walau izin BLUETOOTH_CONNECT belum diberikan.
 */
object BluetoothCodecInspector {
    suspend fun inspectActiveOutput(context: Context): ActiveOutputAudioInfo {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActiveOutputAudioInfo("Speaker HP", "PCM Internal")
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val btA2dp = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        val bleAudio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER }
        } else {
            null
        }
        val usb = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        val wired = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        }

        if (bleAudio != null) {
            return ActiveOutputAudioInfo(
                routeName = bleAudio.productName?.toString()?.ifBlank { "Bluetooth LE Audio" } ?: "Bluetooth LE Audio",
                codecLabel = "LC3 (LE Audio)",
            )
        }
        if (btA2dp != null) {
            val deviceName = btA2dp.productName?.toString()?.ifBlank { "Bluetooth A2DP" } ?: "Bluetooth A2DP"
            val codecInfo = queryActiveA2dpCodec(context)
            return ActiveOutputAudioInfo(
                routeName = deviceName,
                codecLabel = codecInfo.first,
                sampleRateLabel = codecInfo.second,
            )
        }
        if (usb != null) {
            val rates = usb.sampleRates.maxOrNull()?.let { "${it / 1000} kHz" }.orEmpty()
            return ActiveOutputAudioInfo(
                routeName = usb.productName?.toString()?.ifBlank { "USB Audio / DAC" } ?: "USB Audio / DAC",
                codecLabel = "USB Direct PCM",
                sampleRateLabel = rates,
            )
        }
        if (wired != null) {
            return ActiveOutputAudioInfo(
                routeName = wired.productName?.toString()?.ifBlank { "Headset Kabel 3.5mm" } ?: "Headset Kabel 3.5mm",
                codecLabel = "Analog / Wired PCM",
            )
        }
        return ActiveOutputAudioInfo("Speaker HP", "Internal DAC PCM")
    }

    // Kelas codec sudah ada sejak Android 8 walau baru resmi di 13; bila tidak ada, runCatching memakai nama umum.
    @android.annotation.SuppressLint("NewApi")
    private suspend fun queryActiveA2dpCodec(context: Context): Pair<String, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return "Bluetooth A2DP" to ""
        }
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            ?: return "Bluetooth A2DP" to ""
        val adapter = bm.adapter ?: return "Bluetooth A2DP" to ""
        if (!adapter.isEnabled) return "Bluetooth A2DP" to ""

        val appCtx = context.applicationContext
        return withTimeoutOrNull(700L) {
            suspendCancellableCoroutine { cont ->
                val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
                cont.invokeOnCancellation { cancelled.set(true) }
                val listener = object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        if (cancelled.get() || !cont.isActive) {
                            runCatching { adapter.closeProfileProxy(BluetoothProfile.A2DP, proxy) }
                            return
                        }
                        val result = runCatching {
                            val a2dp = proxy as? BluetoothA2dp ?: return@runCatching "Bluetooth A2DP" to ""
                            val activeDev = a2dp.connectedDevices.firstOrNull { a2dp.isA2dpPlaying(it) }
                                ?: a2dp.connectedDevices.firstOrNull()
                                ?: return@runCatching "Bluetooth A2DP" to ""
                            val statusMethod = BluetoothA2dp::class.java.getMethod("getCodecStatus", android.bluetooth.BluetoothDevice::class.java)
                            val status = statusMethod.invoke(a2dp, activeDev) ?: return@runCatching "Bluetooth A2DP" to ""
                            val cfgMethod = status.javaClass.getMethod("getCodecConfig")
                            val cfg = cfgMethod.invoke(status) as? BluetoothCodecConfig
                                ?: return@runCatching "Bluetooth A2DP" to ""
                            val codecName = when (cfg.codecType) {
                                BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> "SBC"
                                BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC -> "AAC"
                                BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX -> "aptX"
                                BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX_HD -> "aptX HD"
                                BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC -> "LDAC Hi-Res"
                                5 -> "LHDC / Opus"
                                else -> "A2DP"
                            }
                            val sr = when (cfg.sampleRate) {
                                BluetoothCodecConfig.SAMPLE_RATE_44100 -> "44.1 kHz"
                                BluetoothCodecConfig.SAMPLE_RATE_48000 -> "48 kHz"
                                BluetoothCodecConfig.SAMPLE_RATE_88200 -> "88.2 kHz"
                                BluetoothCodecConfig.SAMPLE_RATE_96000 -> "96 kHz"
                                else -> ""
                            }
                            codecName to sr
                        }.getOrDefault("Bluetooth A2DP" to "")
                        runCatching { adapter.closeProfileProxy(BluetoothProfile.A2DP, proxy) }
                        if (cont.isActive) cont.resume(result)
                    }

                    override fun onServiceDisconnected(profile: Int) {}
                }
                val ok = runCatching {
                    adapter.getProfileProxy(appCtx, listener, BluetoothProfile.A2DP)
                }.getOrDefault(false)
                if (!ok && cont.isActive) cont.resume("Bluetooth A2DP" to "")
            }
        } ?: ("Bluetooth A2DP" to "")
    }
}
