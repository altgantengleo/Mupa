package com.xeno.mupa.ui.player

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.xeno.mupa.data.audio.MupaAudioFxStore
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

/**
 * Helper modular memori profil Audio Lab per perangkat output (v7.3.3).
 *
 * Setiap TWS Bluetooth, USB DAC, Headset kabel 3.5mm, dan Speaker HP memiliki kunci profil sendiri
 * sehingga TWS 1 dan TWS 2 tidak pernah saling menimpa setelan EQ, AutoEQ, Boost, Speed/Pitch, atau FX.
 */
internal object MupaAudioDeviceProfileHelper {
    private const val PREFS_NAME = "mupa_audio_prefs"
    private const val KEY_REGISTRY = "audio_profile_registry_json"
    private const val KEY_LEGACY_BT_MIGRATED = "bt_legacy_migrated_v733"

    private val GENERIC_BT_NAMES = setOf(
        "",
        "bluetooth",
        "tws / bluetooth",
        "bluetooth a2dp",
        "bluetooth le audio",
        "audio bluetooth",
    )

    private val MAC_REGEX = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$")

    data class ResolvedAudioDevice(
        val profileKey: String,
        val displayLabel: String,
        val kind: String,
        val isGenericTransientName: Boolean = false,
    )

    data class SavedAudioProfileInfo(
        val key: String,
        val label: String,
        val kind: String,
    )

    data class LoadedDeviceAudioProfile(
        val preset: EqPreset,
        val gainsDb: List<Float>,
        val subBassDb: Float,
        val volumeBoostPercent: Int,
        val playbackSpeed: Float = 1.0f,
        val playbackPitch: Float = 1.0f,
        val activeAutoEqName: String? = null,
        val hasSavedData: Boolean = false,
    )

    internal fun slugifyDeviceName(rawName: String, maxLen: Int = 36): String =
        rawName.trim()
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(maxLen)

    internal fun isGenericBluetoothName(rawName: String?): Boolean {
        val norm = rawName?.trim()?.lowercase(Locale.US).orEmpty()
        return norm in GENERIC_BT_NAMES
    }

    internal fun isValidBluetoothMac(rawAddress: String?): Boolean {
        val upper = rawAddress?.trim()?.uppercase(Locale.US).orEmpty()
        if (upper.isBlank() || upper == "02:00:00:00:00:00" || upper == "00:00:00:00:00:00") return false
        return MAC_REGEX.matches(upper)
    }

    internal fun shortHash6(value: String): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        digest.take(3).joinToString("") { "%02x".format(it) }
    }.getOrDefault(value.hashCode().toUInt().toString(16).take(6))

    private fun readRegistry(prefs: SharedPreferences): JSONObject = runCatching {
        val raw = prefs.getString(KEY_REGISTRY, null)
        if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
    }.getOrDefault(JSONObject())

    private fun writeRegistry(prefs: SharedPreferences, root: JSONObject) {
        prefs.edit().putString(KEY_REGISTRY, root.toString()).apply()
    }

    internal fun resolveBluetoothDeviceKey(
        context: Context,
        rawName: String?,
        rawAddress: String?,
    ): ResolvedAudioDevice {
        val cleanName = rawName?.trim().orEmpty()
        val isGeneric = isGenericBluetoothName(cleanName)
        val displayLabel = if (isGeneric) "TWS / Bluetooth" else cleanName
        val validMac = rawAddress?.takeIf { isValidBluetoothMac(it) }?.uppercase(Locale.US)
        val macHash = validMac?.let(::shortHash6)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val registry = readRegistry(prefs)
        val profilesObj = registry.optJSONObject("profiles") ?: JSONObject().also { registry.put("profiles", it) }
        val macMapObj = registry.optJSONObject("macMap") ?: JSONObject().also { registry.put("macMap", it) }

        if (isGeneric) {
            // Bila ada MAC valid saat nama masih kosong/generik, gunakan hash MAC sebagai kunci stabil
            val key = if (macHash != null) {
                macMapObj.optString(macHash).takeIf { it.isNotBlank() } ?: "bt_mac_$macHash"
            } else {
                "bt_generic"
            }
            return ResolvedAudioDevice(
                profileKey = key,
                displayLabel = displayLabel,
                kind = "bluetooth",
                isGenericTransientName = macHash == null,
            )
        }

        val baseSlug = slugifyDeviceName(cleanName).ifBlank { "device" }
        val baseKey = "bt_$baseSlug"
        val resolvedKey = if (macHash != null) {
            val existingMapped = macMapObj.optString(macHash)
            if (existingMapped.isNotBlank()) {
                existingMapped
            } else {
                val baseEntry = profilesObj.optJSONObject(baseKey)
                val baseOwnerMac = baseEntry?.optString("macHash").orEmpty()
                if (baseOwnerMac.isBlank() || baseOwnerMac == macHash) {
                    macMapObj.put(macHash, baseKey)
                    if (baseEntry != null) {
                        baseEntry.put("macHash", macHash)
                    } else {
                        profilesObj.put(
                            baseKey,
                            JSONObject().apply {
                                put("label", displayLabel)
                                put("kind", "bluetooth")
                                put("macHash", macHash)
                            },
                        )
                    }
                    writeRegistry(prefs, registry)
                    baseKey
                } else {
                    val disambiguated = "${baseKey}_$macHash"
                    macMapObj.put(macHash, disambiguated)
                    profilesObj.put(
                        disambiguated,
                        JSONObject().apply {
                            put("label", displayLabel)
                            put("kind", "bluetooth")
                            put("macHash", macHash)
                        },
                    )
                    writeRegistry(prefs, registry)
                    disambiguated
                }
            }
        } else {
            baseKey
        }

        return ResolvedAudioDevice(
            profileKey = resolvedKey,
            displayLabel = displayLabel,
            kind = "bluetooth",
            isGenericTransientName = false,
        )
    }

    private fun hasBtConnectPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun queryActiveBluetoothMeta(context: Context, fallbackName: String?): Pair<String?, String?> {
        if (!hasBtConnectPermission(context)) return fallbackName to null
        return runCatching {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                ?: return@runCatching fallbackName to null
            val connected = bm.getConnectedDevices(BluetoothProfile.A2DP)
            val match = if (!isGenericBluetoothName(fallbackName)) {
                connected.firstOrNull { it.name?.trim().equals(fallbackName?.trim(), ignoreCase = true) }
            } else {
                connected.firstOrNull()
            } ?: connected.firstOrNull()
            val resolvedName = fallbackName?.takeIf { !isGenericBluetoothName(it) } ?: match?.name?.trim()
            val resolvedAddress = match?.address?.takeIf { isValidBluetoothMac(it) }
            resolvedName to resolvedAddress
        }.getOrDefault(fallbackName to null)
    }

    fun detectActiveDevice(context: Context): ResolvedAudioDevice = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return@runCatching ResolvedAudioDevice("speaker", "Speaker HP", "speaker")
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val bt = outputs.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                d.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        }
        if (bt != null) {
            val devName = runCatching { bt.productName?.toString()?.trim() }.getOrNull()
            val devAddr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { bt.address?.trim() }.getOrNull()?.takeIf { isValidBluetoothMac(it) }
            } else {
                null
            }
            val (metaName, metaAddr) = if (isGenericBluetoothName(devName) || devAddr == null) {
                queryActiveBluetoothMeta(context, devName)
            } else {
                devName to devAddr
            }
            return@runCatching resolveBluetoothDeviceKey(
                context = context,
                rawName = metaName ?: devName,
                rawAddress = devAddr ?: metaAddr,
            )
        }
        val usb = outputs.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (usb != null) {
            val rawName = runCatching { usb.productName?.toString()?.trim() }.getOrNull().orEmpty()
            val slug = slugifyDeviceName(rawName).ifBlank { "default" }
            val label = rawName.ifBlank { "USB Audio / DAC" }
            return@runCatching ResolvedAudioDevice("usb_$slug", label, "usb")
        }
        val wired = outputs.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        if (wired != null) {
            val rawName = runCatching { wired.productName?.toString()?.trim() }.getOrNull().orEmpty()
            val label = if (rawName.isNotBlank() && !rawName.equals("headset", ignoreCase = true)) {
                rawName
            } else {
                "Audio Kabel 3.5mm"
            }
            return@runCatching ResolvedAudioDevice("wired_jack", label, "wired")
        }
        ResolvedAudioDevice("speaker", "Speaker HP", "speaker")
    }.getOrDefault(ResolvedAudioDevice("speaker", "Speaker HP", "speaker"))

    fun detectActiveProfile(context: Context): Pair<String, String> {
        val dev = detectActiveDevice(context)
        return dev.profileKey to dev.displayLabel
    }

    fun hasSavedProfile(context: Context, profileKey: String): Boolean = runCatching {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.contains("eq_${profileKey}_preset") ||
            prefs.contains("eq_${profileKey}_gains") ||
            prefs.contains("eq_${profileKey}_subbass") ||
            prefs.contains("eq_${profileKey}_boost") ||
            prefs.contains("eq_${profileKey}_speed") ||
            prefs.contains("eq_${profileKey}_pitch") ||
            prefs.contains("eq_${profileKey}_autoeq") ||
            MupaAudioFxStore.hasSaved(context, profileKey)
    }.getOrDefault(false)

    /**
     * Migrasi 1× data legacy `"bluetooth"` ke TWS pertama yang terhubung sesudah update v7.3.3,
     * sehingga TWS 1 tidak kehilangan setelan lama sementara TWS 2 dst. mulai 100% bersih/default.
     */
    fun migrateLegacyBluetoothIfNeeded(context: Context, device: ResolvedAudioDevice): Boolean = runCatching {
        if (device.kind != "bluetooth" || device.isGenericTransientName) return@runCatching false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_LEGACY_BT_MIGRATED, false)) return@runCatching false
        if (hasSavedProfile(context, device.profileKey)) {
            prefs.edit().putBoolean(KEY_LEGACY_BT_MIGRATED, true).apply()
            return@runCatching false
        }
        val hasLegacy = prefs.contains("eq_bluetooth_preset") ||
            prefs.contains("eq_bluetooth_gains") ||
            prefs.contains("eq_bluetooth_subbass") ||
            prefs.contains("eq_bluetooth_boost") ||
            prefs.contains("fx_bluetooth_json")
        val ed = prefs.edit().putBoolean(KEY_LEGACY_BT_MIGRATED, true)
        if (hasLegacy) {
            prefs.getString("eq_bluetooth_preset", null)?.let { ed.putString("eq_${device.profileKey}_preset", it) }
            prefs.getString("eq_bluetooth_gains", null)?.let { ed.putString("eq_${device.profileKey}_gains", it) }
            if (prefs.contains("eq_bluetooth_subbass")) {
                ed.putFloat("eq_${device.profileKey}_subbass", prefs.getFloat("eq_bluetooth_subbass", 0f))
            }
            if (prefs.contains("eq_bluetooth_boost")) {
                ed.putInt("eq_${device.profileKey}_boost", prefs.getInt("eq_bluetooth_boost", FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT))
            }
            prefs.getString("fx_bluetooth_json", null)?.let { ed.putString("fx_${device.profileKey}_json", it) }
            if (prefs.contains("playback_speed")) {
                ed.putFloat("eq_${device.profileKey}_speed", prefs.getFloat("playback_speed", 1.0f))
            }
            if (prefs.contains("playback_pitch")) {
                ed.putFloat("eq_${device.profileKey}_pitch", prefs.getFloat("playback_pitch", 1.0f))
            }
            ed.apply()
            registerProfile(prefs, device.profileKey, device.displayLabel, device.kind)
            return@runCatching true
        }
        ed.apply()
        false
    }.getOrDefault(false)

    private fun registerProfile(
        prefs: SharedPreferences,
        profileKey: String,
        displayLabel: String,
        kind: String,
    ) {
        runCatching {
            val registry = readRegistry(prefs)
            val profilesObj = registry.optJSONObject("profiles") ?: JSONObject().also { registry.put("profiles", it) }
            val existing = profilesObj.optJSONObject(profileKey) ?: JSONObject()
            existing.put("label", displayLabel)
            existing.put("kind", kind)
            profilesObj.put(profileKey, existing)
            writeRegistry(prefs, registry)
        }
    }

    fun loadProfile(context: Context, profileKey: String): LoadedDeviceAudioProfile {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasSaved = hasSavedProfile(context, profileKey)
        val presetName = prefs.getString("eq_${profileKey}_preset", null)
        val preset = EqPreset.entries.firstOrNull { it.name == presetName } ?: EqPreset.FLAT
        val gainsCsv = prefs.getString("eq_${profileKey}_gains", null)
        val gains = gainsCsv?.split(',')?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == FiveBandEqualizerProcessor.BAND_COUNT }
            ?: preset.gainsDb
        val subBass = prefs.getFloat("eq_${profileKey}_subbass", 0f)
            .coerceIn(0f, FiveBandEqualizerProcessor.MAX_GAIN_DB)
        // Tanpa fallback ke key global agar Boost TWS 1 tidak bocor ke TWS 2 baru!
        val boost = prefs.getInt(
            "eq_${profileKey}_boost",
            FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT,
        ).coerceIn(
            FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT,
            FiveBandEqualizerProcessor.MAX_VOLUME_BOOST_PERCENT,
        )
        val speed = prefs.getFloat("eq_${profileKey}_speed", 1.0f).coerceIn(0.50f, 2.0f)
        val pitch = prefs.getFloat("eq_${profileKey}_pitch", 1.0f).coerceIn(0.75f, 1.25f)
        val autoEqName = prefs.getString("eq_${profileKey}_autoeq", null)?.takeIf { it.isNotBlank() }
        return LoadedDeviceAudioProfile(
            preset = preset,
            gainsDb = gains,
            subBassDb = subBass,
            volumeBoostPercent = boost,
            playbackSpeed = speed,
            playbackPitch = pitch,
            activeAutoEqName = autoEqName,
            hasSavedData = hasSaved,
        )
    }

    fun saveProfile(
        context: Context,
        profileKey: String,
        displayLabel: String,
        kind: String,
        preset: EqPreset,
        gainsDb: List<Float>,
        subBassDb: Float,
        volumeBoostPercent: Int,
        playbackSpeed: Float,
        playbackPitch: Float,
        activeAutoEqName: String? = null,
    ) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val ed = prefs.edit()
                .putString("eq_${profileKey}_preset", preset.name)
                .putString("eq_${profileKey}_gains", gainsDb.joinToString(","))
                .putFloat("eq_${profileKey}_subbass", subBassDb)
                .putInt("eq_${profileKey}_boost", volumeBoostPercent)
                .putFloat("eq_${profileKey}_speed", playbackSpeed.coerceIn(0.50f, 2.0f))
                .putFloat("eq_${profileKey}_pitch", playbackPitch.coerceIn(0.75f, 1.25f))
            if (activeAutoEqName.isNullOrBlank()) {
                ed.remove("eq_${profileKey}_autoeq")
            } else {
                ed.putString("eq_${profileKey}_autoeq", activeAutoEqName)
            }
            ed.apply()
            registerProfile(prefs, profileKey, displayLabel, kind)
        }
    }

    fun markFxSavedMetadata(context: Context, profileKey: String, displayLabel: String, kind: String) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            registerProfile(prefs, profileKey, displayLabel, kind)
        }
    }

    fun listSavedProfiles(context: Context): List<SavedAudioProfileInfo> = runCatching {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val registry = readRegistry(prefs)
        val profilesObj = registry.optJSONObject("profiles") ?: return@runCatching emptyList()
        val keys = profilesObj.keys()
        val list = mutableListOf<SavedAudioProfileInfo>()
        while (keys.hasNext()) {
            val key = keys.next()
            if (!hasSavedProfile(context, key)) continue
            val entry = profilesObj.optJSONObject(key)
            val label = entry?.optString("label")?.takeIf { it.isNotBlank() } ?: key
            val kind = entry?.optString("kind")?.takeIf { it.isNotBlank() } ?: when {
                key.startsWith("bt_") -> "bluetooth"
                key.startsWith("usb_") -> "usb"
                key == "wired_jack" -> "wired"
                else -> "speaker"
            }
            list += SavedAudioProfileInfo(key = key, label = label, kind = kind)
        }
        list.sortedBy { it.label.lowercase(Locale.US) }
    }.getOrDefault(emptyList())

    fun copyProfile(
        context: Context,
        fromKey: String,
        toKey: String,
        toLabel: String,
        toKind: String,
    ): Boolean = runCatching {
        if (fromKey == toKey) return@runCatching false
        val src = loadProfile(context, fromKey)
        val srcFx = MupaAudioFxStore.load(context, fromKey)
        saveProfile(
            context = context,
            profileKey = toKey,
            displayLabel = toLabel,
            kind = toKind,
            preset = src.preset,
            gainsDb = src.gainsDb,
            subBassDb = src.subBassDb,
            volumeBoostPercent = src.volumeBoostPercent,
            playbackSpeed = src.playbackSpeed,
            playbackPitch = src.playbackPitch,
            activeAutoEqName = src.activeAutoEqName,
        )
        MupaAudioFxStore.save(context, toKey, srcFx)
        true
    }.getOrDefault(false)

    fun deleteProfile(context: Context, profileKey: String) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .remove("eq_${profileKey}_preset")
                .remove("eq_${profileKey}_gains")
                .remove("eq_${profileKey}_subbass")
                .remove("eq_${profileKey}_boost")
                .remove("eq_${profileKey}_speed")
                .remove("eq_${profileKey}_pitch")
                .remove("eq_${profileKey}_autoeq")
                .apply()
            MupaAudioFxStore.delete(context, profileKey)
            val registry = readRegistry(prefs)
            registry.optJSONObject("profiles")?.remove(profileKey)
            val macMap = registry.optJSONObject("macMap")
            if (macMap != null) {
                val toRemove = mutableListOf<String>()
                val iter = macMap.keys()
                while (iter.hasNext()) {
                    val mk = iter.next()
                    if (macMap.optString(mk) == profileKey) toRemove += mk
                }
                toRemove.forEach { macMap.remove(it) }
            }
            writeRegistry(prefs, registry)
        }
    }
}
