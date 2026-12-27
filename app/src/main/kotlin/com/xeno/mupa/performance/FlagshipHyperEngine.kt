package com.xeno.mupa.performance

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

@Immutable
data class FlagshipHardwareProfile(
    val totalRamGb: Int = 4,
    val cpuCores: Int = 4,
    val peakRefreshRateHz: Int = 60,
    val socLabel: String = "",
    val isFlagshipDevice: Boolean = false,
    val dnsCacheHits: Long = 0L,
    val audioHeadPrefetchHits: Long = 0L,
    val lastWarmupMs: Long = 0L,
    val stallRescueCount: Long = 0L,
    val unliModeUnlocked: Boolean = false,
    val unliModeActive: Boolean = false,
    val unliAudioCacheGb: Int = 5,
    val autoDataSaverOnCellular: Boolean = false,
    val isCurrentlyOnMeteredCellular: Boolean = false,
    val dualNetworkBoostEnabled: Boolean = false,
) {
    val summaryLine: String
        get() = buildString {
            append("$totalRamGb GB RAM · $peakRefreshRateHz Hz · $cpuCores Core")
            if (socLabel.isNotBlank()) append(" · $socLabel")
        }

    /** Rekomendasi profil paling cocok otomatis berdasarkan spesifikasi nyata HP ini. */
    val recommendedProfileTitle: String
        get() = when {
            totalRamGb >= 12 && peakRefreshRateHz >= 115 -> "Cocok: MupaEngine + Overdrive (FLAGSHIPMUPA)"
            totalRamGb >= 8 || (totalRamGb >= 6 && peakRefreshRateHz >= 115) -> "Cocok: MupaEngine (Flagship Harian)"
            else -> "Cocok: Profil Standar / Hemat Kuota"
        }

    val recommendedProfileReason: String
        get() = when {
            totalRamGb >= 12 && peakRefreshRateHz >= 115 ->
                "RAM $totalRamGb GB & layar $peakRefreshRateHz Hz sanggup jalankan Overdrive penuh dengan mulus. Pakai Hemat Kuota saat data terbatas."
            totalRamGb >= 8 || (totalRamGb >= 6 && peakRefreshRateHz >= 115) ->
                "MupaEngine memberi 120 Hz, DNS 0ms & prefetch instan dengan suhu tetap adem. Overdrive opsional saat Wi-Fi."
            else ->
                "Hemat RAM & baterai lebih optimal di profil standar atau aktifkan Mode Hemat Kuota."
        }
}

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
    private const val KEY_OVERDRIVE_NETLOCK = "mupa_engine_od_netlock"
    private const val KEY_UNLI_UNLOCKED = "mupa_engine_unli_unlocked"
    private const val KEY_UNLI_ACTIVE = "mupa_engine_unli_active"
    private const val KEY_UNLI_CACHE_GB = "mupa_engine_unli_cache_gb"
    private const val KEY_AUTO_DATA_SAVER_CELLULAR = "mupa_auto_data_saver_cellular"
    private const val KEY_DUAL_NETWORK_BOOST = "mupa_dual_network_boost"
    private const val KEY_PREFER_OFFLINE_WHEN_STREAMING = "mupa_prefer_offline_when_streaming"

    @Volatile
    private var initialized: Boolean = false

    fun initialize(context: Context): FlagshipHardwareProfile {
        if (initialized) return currentProfile()
        val appCtx = context.applicationContext ?: context
        val am = runCatching { appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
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
            MupaHyperEngineConfig.overdriveNetworkLock = sp.getBoolean(KEY_OVERDRIVE_NETLOCK, true)
            MupaHyperEngineConfig.unliModeUnlocked = sp.getBoolean(KEY_UNLI_UNLOCKED, false)
            MupaHyperEngineConfig.unliModeActive = sp.getBoolean(KEY_UNLI_ACTIVE, false)
            MupaHyperEngineConfig.unliAudioCacheGb = sp.getInt(KEY_UNLI_CACHE_GB, 5).coerceIn(1, 5)
            MupaHyperEngineConfig.autoDataSaverOnCellular = sp.getBoolean(KEY_AUTO_DATA_SAVER_CELLULAR, false)
            MupaHyperEngineConfig.dualNetworkBoostEnabled = sp.getBoolean(KEY_DUAL_NETWORK_BOOST, false)
            MupaHyperEngineConfig.preferOfflineWhenStreaming = sp.getBoolean(KEY_PREFER_OFFLINE_WHEN_STREAMING, true)
        }
        initialized = true

        return currentProfile()
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.isEnabled = enabled
        persist(appCtx) { putBoolean(KEY_ENABLED, enabled) }
    }

    fun setDataSaverEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.isDataSaverEnabled = enabled
        persist(appCtx) { putBoolean(KEY_DATA_SAVER, enabled) }
    }

    fun setHiddenInSettings(context: Context, hidden: Boolean) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.isHiddenInSettings = hidden
        persistSync(appCtx) { putBoolean(KEY_HIDDEN, hidden) }
    }

    fun unlockSecretFlagship(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.isEnabled = true
        MupaHyperEngineConfig.secretFlagshipUnlocked = true
        MupaHyperEngineConfig.secretFlagshipActive = true
        persistSync(appCtx) {
            putBoolean(KEY_ENABLED, true)
            putBoolean(KEY_SECRET_UNLOCKED, true)
            putBoolean(KEY_SECRET_ACTIVE, true)
        }
    }

    fun removeSecretFlagship(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.secretFlagshipUnlocked = false
        MupaHyperEngineConfig.secretFlagshipActive = false
        persistSync(appCtx) {
            putBoolean(KEY_SECRET_UNLOCKED, false)
            putBoolean(KEY_SECRET_ACTIVE, false)
        }
    }

    fun setSecretFlagshipActive(context: Context, active: Boolean) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.secretFlagshipActive = active
        persist(appCtx) { putBoolean(KEY_SECRET_ACTIVE, active) }
    }

    fun unlockUnliMode(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.isEnabled = true
        MupaHyperEngineConfig.unliModeUnlocked = true
        MupaHyperEngineConfig.unliModeActive = true
        persistSync(appCtx) {
            putBoolean(KEY_ENABLED, true)
            putBoolean(KEY_UNLI_UNLOCKED, true)
            putBoolean(KEY_UNLI_ACTIVE, true)
        }
    }

    fun setUnliModeActive(context: Context, active: Boolean) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.unliModeActive = active
        persist(appCtx) { putBoolean(KEY_UNLI_ACTIVE, active) }
    }

    fun setUnliAudioCacheGb(context: Context, cacheGb: Int) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        val clamped = cacheGb.coerceIn(1, 5)
        MupaHyperEngineConfig.unliAudioCacheGb = clamped
        persistSync(appCtx) { putInt(KEY_UNLI_CACHE_GB, clamped) }
    }

    fun removeUnliMode(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.unliModeUnlocked = false
        MupaHyperEngineConfig.unliModeActive = false
        persistSync(appCtx) {
            putBoolean(KEY_UNLI_UNLOCKED, false)
            putBoolean(KEY_UNLI_ACTIVE, false)
        }
    }

    fun setAutoDataSaverOnCellular(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.autoDataSaverOnCellular = enabled
        persist(appCtx) { putBoolean(KEY_AUTO_DATA_SAVER_CELLULAR, enabled) }
    }

    fun setDualNetworkBoostEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.dualNetworkBoostEnabled = enabled
        persistSync(appCtx) { putBoolean(KEY_DUAL_NETWORK_BOOST, enabled) }
    }

    fun setPreferOfflineWhenStreaming(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.preferOfflineWhenStreaming = enabled
        persist(appCtx) { putBoolean(KEY_PREFER_OFFLINE_WHEN_STREAMING, enabled) }
    }

    fun setOverdriveFlags(
        context: Context,
        audioPrefetch: Boolean = MupaHyperEngineConfig.overdriveAudioPrefetch,
        zeroCrossfade: Boolean = MupaHyperEngineConfig.overdriveZeroCrossfade,
        searchBoost: Boolean = MupaHyperEngineConfig.overdriveSearchBoost,
        networkLock: Boolean = MupaHyperEngineConfig.overdriveNetworkLock,
    ) {
        val appCtx = context.applicationContext ?: context
        if (!initialized) initialize(appCtx)
        MupaHyperEngineConfig.overdriveAudioPrefetch = audioPrefetch
        MupaHyperEngineConfig.overdriveZeroCrossfade = zeroCrossfade
        MupaHyperEngineConfig.overdriveSearchBoost = searchBoost
        MupaHyperEngineConfig.overdriveNetworkLock = networkLock
        persist(appCtx) {
            putBoolean(KEY_OVERDRIVE_AUDIO, audioPrefetch)
            putBoolean(KEY_OVERDRIVE_RENDER, zeroCrossfade)
            putBoolean(KEY_OVERDRIVE_SEARCH, searchBoost)
            putBoolean(KEY_OVERDRIVE_NETLOCK, networkLock)
        }
    }

    private fun persist(appCtx: Context, block: android.content.SharedPreferences.Editor.() -> Unit) {
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply(block).apply()
        }
    }

    private fun persistSync(appCtx: Context, block: android.content.SharedPreferences.Editor.() -> Unit) {
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply(block).commit()
        }
    }

    fun currentProfile(): FlagshipHardwareProfile = FlagshipHardwareProfile(
        totalRamGb = MupaHyperEngineConfig.totalRamGb,
        cpuCores = MupaHyperEngineConfig.cpuCores,
        peakRefreshRateHz = MupaHyperEngineConfig.peakRefreshRateHz,
        socLabel = MupaHyperEngineConfig.socLabel,
        isFlagshipDevice = MupaHyperEngineConfig.isHardwareFlagship,
        dnsCacheHits = MupaHyperEngineConfig.dnsCacheHits,
        audioHeadPrefetchHits = MupaHyperEngineConfig.audioHeadPrefetchHits,
        lastWarmupMs = MupaHyperEngineConfig.lastWarmupMs,
        stallRescueCount = MupaHyperEngineConfig.stallRescueCount,
        unliModeUnlocked = MupaHyperEngineConfig.unliModeUnlocked,
        unliModeActive = MupaHyperEngineConfig.unliModeActive,
        unliAudioCacheGb = MupaHyperEngineConfig.unliAudioCacheGb,
        autoDataSaverOnCellular = MupaHyperEngineConfig.autoDataSaverOnCellular,
        isCurrentlyOnMeteredCellular = MupaHyperEngineConfig.isCurrentlyOnMeteredCellular,
        dualNetworkBoostEnabled = MupaHyperEngineConfig.dualNetworkBoostEnabled,
    )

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
        runCatching {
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

/**
 * IPv4-first DNS Resolver (V8.2 A/B-gated):
 * - When `MupaNetworkAbConfig.customDnsCacheEnabled == false` (V8.2 default): purely stateless
 *   IPv4-first wrapper over `Dns.SYSTEM.lookup()` (relies on Android `netd` authoritative TTL cache,
 *   ZERO mutable RAM cache to go stale across VPN/handovers).
 * - When `MupaNetworkAbConfig.customDnsCacheEnabled == true` (A/B experiment only): uses bounded
 *   in-RAM cache for non-CDN hosts up to 90s.
 */
class SmartCachedIpv4Dns : Dns {
    private data class Entry(val addresses: List<InetAddress>, val expiresAtMs: Long)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val hits = AtomicLong(0L)

    init {
        instances.add(this)
    }

    override fun lookup(hostname: String): List<InetAddress> {
        if (!MupaNetworkAbConfig.customDnsCacheEnabled) {
            return orderIpv4First(Dns.SYSTEM.lookup(hostname))
        }

        val lower = hostname.lowercase()
        // Jangan cache DNS untuk CDN media dinamis (googlevideo/saavncdn/dzcdn)
        val isDynamicMediaCdn = lower.endsWith(".googlevideo.com") ||
            lower.endsWith(".saavncdn.com") ||
            lower.endsWith(".dzcdn.net") ||
            lower.endsWith(".scdn.co")

        val now = System.currentTimeMillis()
        if (MupaHyperEngineConfig.isEnabled && !isDynamicMediaCdn) {
            val cached = cache[lower]
            if (cached != null && cached.expiresAtMs > now && cached.addresses.isNotEmpty()) {
                val totalHits = hits.incrementAndGet()
                MupaHyperEngineConfig.dnsCacheHits = totalHits
                return cached.addresses
            }
        }

        val ordered = orderIpv4First(Dns.SYSTEM.lookup(hostname))

        if (MupaHyperEngineConfig.isEnabled && !isDynamicMediaCdn && ordered.isNotEmpty()) {
            if (cache.size > 256) cache.clear()
            val cappedTtl = MupaHyperEngineConfig.dnsCacheTtlMs.coerceAtMost(90_000L)
            cache[lower] = Entry(ordered, now + cappedTtl)
        }
        return ordered
    }

    private fun orderIpv4First(all: List<InetAddress>): List<InetAddress> {
        val v4 = all.filterIsInstance<Inet4Address>()
        return if (v4.isEmpty()) all else v4 + all.filterNot { it is Inet4Address }
    }

    fun invalidateHost(hostname: String) {
        cache.remove(hostname.lowercase())
    }

    fun clear() {
        cache.clear()
    }

    companion object {
        private val instances = java.util.concurrent.CopyOnWriteArrayList<SmartCachedIpv4Dns>()

        fun invalidateHostAll(hostname: String) {
            instances.forEach { it.invalidateHost(hostname) }
        }

        fun clearAll() {
            instances.forEach { it.clear() }
        }
    }
}
