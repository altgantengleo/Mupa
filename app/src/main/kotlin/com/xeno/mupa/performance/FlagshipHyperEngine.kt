package com.xeno.mupa.performance

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.core.content.edit
import com.xeno.mupa.core.model.MupaEngineLevel
import com.xeno.mupa.core.model.MupaEngineStatus
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.quietly
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * **MupaEngine** — Mesin akselerasi data, jaringan, audio, & render khusus HP Flagship:
 * - Auto-deteksi RAM fisik, inti CPU, refresh rate puncak layar (120/144Hz), dan model SoC.
 * - Mengunci mode refresh rate native tertinggi pada jendela Activity saat aktif.
 * - Menyediakan Smart In-RAM IPv4-first DNS Cache (TTL 10–15 menit) agar resolusi host 0 ms.
 * - Mendukung panel rahasia **FLAGSHIPMUPA** (ketuk logo petir 3x) dan **Mode Hemat Kuota (Data Saver)**.
 * - Menyimpan seluruh status secara sinkron di SharedPreferences agar aktif sejak frame pertama `Application`.
 */
object FlagshipHyperEngine {
    private const val PREFS_NAME = "mupa_hyper_engine_prefs"
    private const val KEY_ENABLED = "flagship_hyper_engine_enabled"
    private const val KEY_DATA_SAVER = "mupa_data_saver_enabled"
    private const val KEY_HIDDEN = "mupa_engine_hidden"
    private const val KEY_SECRET_UNLOCKED = "mupa_engine_secret_unlocked"
    private const val KEY_SECRET_ACTIVE = "mupa_engine_secret_active"
    private const val KEY_OVERDRIVE_AUDIO = "mupa_engine_od_audio"
    private const val KEY_OVERDRIVE_RENDER = "mupa_engine_od_render"
    private const val KEY_OVERDRIVE_SEARCH = "mupa_engine_od_search"
    private const val KEY_UNLI_UNLOCKED = "mupa_engine_unli_unlocked"
    private const val KEY_UNLI_ACTIVE = "mupa_engine_unli_active"
    private const val KEY_UNLI_CACHE_GB = "mupa_engine_unli_cache_gb"
    private const val KEY_AUTO_DATA_SAVER_CELLULAR = "mupa_auto_data_saver_cellular"
    private const val KEY_PREFER_OFFLINE_WHEN_STREAMING = "mupa_prefer_offline_when_streaming"
    private const val KEY_KEEPS_PLAYING_WITHOUT_INTERNET = "keeps_playing_without_internet"

    @Volatile
    private var initialized: Boolean = false

    /** Dipanggil setiap setelan mesin berubah, dari layar mana pun, agar batas koneksi langsung ikut. */
    @Volatile
    var onConfigChanged: () -> Unit = {}

    private val _status = MutableStateFlow(MupaHyperEngineConfig.status())

    /** Ikut berubah saat setelannya diganti atau HP pindah jaringan. */
    val status: StateFlow<MupaEngineStatus> = _status.asStateFlow()

    fun refreshStatus() {
        _status.value = MupaHyperEngineConfig.status()
    }

    fun initialize(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext ?: context
        val am = runCatching { appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
        val memInfo = ActivityManager.MemoryInfo()
        quietly { am?.getMemoryInfo(memInfo) }
        val rawGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val roundedRamGb = when {
            rawGb >= 14.5 -> 16
            rawGb >= 10.5 -> 12
            rawGb >= 7.0 -> 8
            rawGb >= 5.2 -> 6
            rawGb >= 3.2 -> 4
            else -> rawGb.roundToInt().coerceAtLeast(2)
        }
        val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val dm = runCatching { appCtx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager }.getOrNull()
        val primaryDisplay = runCatching { dm?.getDisplay(Display.DEFAULT_DISPLAY) }.getOrNull()
        val peakHz = runCatching {
            primaryDisplay?.supportedModes?.maxOfOrNull { it.refreshRate }?.roundToInt()
                ?: primaryDisplay?.refreshRate?.roundToInt()
                ?: 60
        }.getOrDefault(60).coerceAtLeast(60)

        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }.orEmpty()
        } else {
            ""
        }

        val isFlagship = !isLowRam && (roundedRamGb >= 8 || (roundedRamGb >= 6 && peakHz >= 115 && cores >= 8))

        val sp = runCatching { appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }.getOrNull()
        val enabled = if (sp != null && sp.contains(KEY_ENABLED)) {
            sp.getBoolean(KEY_ENABLED, isFlagship)
        } else {
            isFlagship
        }

        MupaHyperEngineConfig.totalRamGb = roundedRamGb
        MupaHyperEngineConfig.cpuCores = cores
        MupaHyperEngineConfig.peakRefreshRateHz = peakHz
        MupaHyperEngineConfig.socLabel = soc
        MupaHyperEngineConfig.isHardwareFlagship = isFlagship
        MupaHyperEngineConfig.isEnabled = enabled
        if (sp != null) {
            MupaHyperEngineConfig.isDataSaverEnabled = sp.getBoolean(KEY_DATA_SAVER, false)
            MupaHyperEngineConfig.isHiddenInSettings = sp.getBoolean(KEY_HIDDEN, false)
            MupaHyperEngineConfig.secretFlagshipUnlocked = sp.getBoolean(KEY_SECRET_UNLOCKED, false)
            MupaHyperEngineConfig.secretFlagshipActive = sp.getBoolean(KEY_SECRET_ACTIVE, false)
            MupaHyperEngineConfig.overdriveAudioPrefetch = sp.getBoolean(KEY_OVERDRIVE_AUDIO, true)
            MupaHyperEngineConfig.overdriveZeroCrossfade = sp.getBoolean(KEY_OVERDRIVE_RENDER, true)
            MupaHyperEngineConfig.overdriveSearchBoost = sp.getBoolean(KEY_OVERDRIVE_SEARCH, true)
            MupaHyperEngineConfig.unliModeUnlocked = sp.getBoolean(KEY_UNLI_UNLOCKED, false)
            MupaHyperEngineConfig.unliModeActive = sp.getBoolean(KEY_UNLI_ACTIVE, false)
            MupaHyperEngineConfig.unliAudioCacheGb = sp.getInt(KEY_UNLI_CACHE_GB, 5).coerceIn(1, 5)
            MupaHyperEngineConfig.autoDataSaverOnCellular = sp.getBoolean(KEY_AUTO_DATA_SAVER_CELLULAR, false)
            MupaHyperEngineConfig.keepsPlayingWithoutInternet = sp.getBoolean(KEY_KEEPS_PLAYING_WITHOUT_INTERNET, true)
            MupaHyperEngineConfig.preferOfflineWhenStreaming = sp.getBoolean(KEY_PREFER_OFFLINE_WHEN_STREAMING, true)
        }
        initialized = true
        refreshStatus()
    }

    /** Tingkat yang kodenya belum dibuka jatuh ke [MupaEngineLevel.FAST]. */
    fun setLevel(context: Context, level: MupaEngineLevel) = update(context) {
        val allowed = if (level in MupaHyperEngineConfig.availableLevels) level else MupaEngineLevel.FAST
        MupaHyperEngineConfig.isEnabled = allowed != MupaEngineLevel.BASIC
        MupaHyperEngineConfig.secretFlagshipActive = allowed == MupaEngineLevel.OVERDRIVE
        MupaHyperEngineConfig.unliModeActive = allowed == MupaEngineLevel.UNLI
        putBoolean(KEY_ENABLED, MupaHyperEngineConfig.isEnabled)
        putBoolean(KEY_SECRET_ACTIVE, MupaHyperEngineConfig.secretFlagshipActive)
        putBoolean(KEY_UNLI_ACTIVE, MupaHyperEngineConfig.unliModeActive)
    }

    /** Tingkat yang dibuka kode ini, atau null bila kodenya salah. */
    fun unlock(context: Context, code: String): MupaEngineLevel? {
        val level = when (code.trim().uppercase()) {
            MupaHyperEngineConfig.SECRET_UNLOCK_CODE -> MupaEngineLevel.OVERDRIVE
            MupaHyperEngineConfig.UNLI_UNLOCK_CODE -> MupaEngineLevel.UNLI
            else -> return null
        }
        update(context) {
            if (level == MupaEngineLevel.UNLI) MupaHyperEngineConfig.unliModeUnlocked = true else MupaHyperEngineConfig.secretFlagshipUnlocked = true
            putBoolean(if (level == MupaEngineLevel.UNLI) KEY_UNLI_UNLOCKED else KEY_SECRET_UNLOCKED, true)
        }
        setLevel(context, level)
        return level
    }

    /** Overdrive dan UNLI hilang dari pilihan. MupaEngine yang sedang menyala tetap menyala di tingkat Kencang. */
    fun removeCodes(context: Context) {
        update(context) {
            MupaHyperEngineConfig.secretFlagshipUnlocked = false
            MupaHyperEngineConfig.unliModeUnlocked = false
            putBoolean(KEY_SECRET_UNLOCKED, false)
            putBoolean(KEY_UNLI_UNLOCKED, false)
        }
        setLevel(context, MupaHyperEngineConfig.level)
    }

    fun setDataSaverEnabled(context: Context, enabled: Boolean) = update(context) {
        MupaHyperEngineConfig.isDataSaverEnabled = enabled
        putBoolean(KEY_DATA_SAVER, enabled)
    }

    fun setHiddenInSettings(context: Context, hidden: Boolean) = update(context) {
        MupaHyperEngineConfig.isHiddenInSettings = hidden
        putBoolean(KEY_HIDDEN, hidden)
    }

    fun setUnliAudioCacheGb(context: Context, cacheGb: Int) = update(context) {
        MupaHyperEngineConfig.unliAudioCacheGb = cacheGb.coerceIn(1, 5)
        putInt(KEY_UNLI_CACHE_GB, MupaHyperEngineConfig.unliAudioCacheGb)
    }

    fun setAutoDataSaverOnCellular(context: Context, enabled: Boolean) = update(context) {
        MupaHyperEngineConfig.autoDataSaverOnCellular = enabled
        putBoolean(KEY_AUTO_DATA_SAVER_CELLULAR, enabled)
    }

    fun setPreferOfflineWhenStreaming(context: Context, enabled: Boolean) = update(context) {
        MupaHyperEngineConfig.preferOfflineWhenStreaming = enabled
        putBoolean(KEY_PREFER_OFFLINE_WHEN_STREAMING, enabled)
    }

    fun setKeepsPlayingWithoutInternet(context: Context, enabled: Boolean) = update(context) {
        MupaHyperEngineConfig.keepsPlayingWithoutInternet = enabled
        putBoolean(KEY_KEEPS_PLAYING_WITHOUT_INTERNET, enabled)
    }

    fun setOverdriveFlags(context: Context, audioPrefetch: Boolean, zeroCrossfade: Boolean, searchBoost: Boolean) = update(context) {
        MupaHyperEngineConfig.overdriveAudioPrefetch = audioPrefetch
        MupaHyperEngineConfig.overdriveZeroCrossfade = zeroCrossfade
        MupaHyperEngineConfig.overdriveSearchBoost = searchBoost
        putBoolean(KEY_OVERDRIVE_AUDIO, audioPrefetch)
        putBoolean(KEY_OVERDRIVE_RENDER, zeroCrossfade)
        putBoolean(KEY_OVERDRIVE_SEARCH, searchBoost)
    }

    /** Ubah konfigurasi dan simpan sekaligus. */
    private fun update(context: Context, change: SharedPreferences.Editor.() -> Unit) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        quietly { appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit(action = change) }
        refreshStatus()
        onConfigChanged()
    }

    /**
     * v7.2.0 Smart LTPO Refresh Rate:
     * - Mode normal (enabled=true, forceLock120Hz=false): lepas paksaan `preferredDisplayModeId` agar
     *   LTPO/VRR bawaan OS otomatis boost ke 120 Hz saat disentuh/scroll/geser lagu dan turun mulus
     *   ke 60/30 Hz saat diam (0 kedip gamma OLED + hemat baterai layar & SurfaceFlinger!).
     * - Mode Overdrive (forceLock120Hz=true): kunci penuh ke refresh rate puncak layar.
     * - Mode Performa / Thermal Saver (enabled=false): batasi halus ke 60 Hz.
     */
    fun applyWindowRefreshRate(
        activity: Activity,
        enabled: Boolean,
        forceLock120Hz: Boolean = false,
    ) {
        quietly {
            val window = activity.window ?: return
            val attrs = window.attributes
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }
            val activeMode = display?.mode
            val bestMode = if (display != null && activeMode != null) {
                display.supportedModes
                    .filter {
                        it.physicalWidth == activeMode.physicalWidth &&
                            it.physicalHeight == activeMode.physicalHeight
                    }
                    .maxByOrNull { it.refreshRate }
                    ?: activeMode
            } else {
                activeMode
            }
            if (bestMode != null) {
                MupaHyperEngineConfig.peakRefreshRateHz = bestMode.refreshRate.roundToInt().coerceAtLeast(60)
            }

            when {
                !enabled -> {
                    attrs.preferredDisplayModeId = 0
                    attrs.preferredRefreshRate = 60f
                }
                forceLock120Hz && bestMode != null -> {
                    attrs.preferredDisplayModeId = bestMode.modeId
                    attrs.preferredRefreshRate = bestMode.refreshRate
                }
                else -> {
                    // Smart LTPO Native: biarkan SurfaceFlinger/LTPO 120 Hz on-touch & 60/30 Hz saat idle
                    attrs.preferredDisplayModeId = 0
                    attrs.preferredRefreshRate = 0f
                }
            }
            window.attributes = attrs
        }
    }
}
