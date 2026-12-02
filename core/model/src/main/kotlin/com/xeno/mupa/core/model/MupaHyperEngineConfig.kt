package com.xeno.mupa.core.model

/**
 * Konfigurasi runtime lintas modul untuk **MupaEngine** (Mode Flagship Agresif),
 * **Overdrive Rahasia (`FLAGSHIPMUPA`)**, dan **Mode Hemat Kuota (Data Saver)**.
 * Lock-free & terbaca instan (0 ms) oleh `:app`, `:playback`, `:streaming:innertube`, `:core:designsystem`, dan `:streaming:aggregator`.
 */
object MupaHyperEngineConfig {
    const val SECRET_UNLOCK_CODE = "FLAGSHIPMUPA"

    @Volatile
    var isEnabled: Boolean = false

    @Volatile
    var isDataSaverEnabled: Boolean = false

    @Volatile
    var isHiddenInSettings: Boolean = false

    @Volatile
    var isHardwareFlagship: Boolean = false

    @Volatile
    var totalRamGb: Int = 4

    @Volatile
    var cpuCores: Int = 4

    @Volatile
    var peakRefreshRateHz: Int = 60

    @Volatile
    var socLabel: String = ""

    @Volatile
    var dnsCacheHits: Long = 0L

    @Volatile
    var audioHeadPrefetchHits: Long = 0L

    @Volatile
    var lastWarmupMs: Long = 0L

    @Volatile
    var stallRescueCount: Long = 0L

    fun recordStallRescue() {
        stallRescueCount += 1L
    }

    // --- Pengaturan Flagship Tambahan (terbuka dengan ketuk Logo Petir 3x -> kode FLAGSHIPMUPA) ---
    @Volatile
    var secretFlagshipUnlocked: Boolean = false

    @Volatile
    var secretFlagshipActive: Boolean = false

    /** Overdrive 1: Pre-buffer 256 KB awal audio lagu berikutnya + 6x stream prefetch + 2 GB disk audio cache. */
    @Volatile
    var overdriveAudioPrefetch: Boolean = true

    /** Overdrive 2: Zero-Crossfade 0ms + 45% RAM Coil Artwork + 512 MB Disk Art + 8x pre-decode sampul. */
    @Volatile
    var overdriveZeroCrossfade: Boolean = true

    /** Overdrive 3: Pencarian paralel 20 thread + hedging 450ms super sigap. */
    @Volatile
    var overdriveSearchBoost: Boolean = true

    /** Overdrive 4: Kunci Wi-Fi/5G High-Performance WakeLock saat streaming agar layar mati tidak throttle. */
    @Volatile
    var overdriveNetworkLock: Boolean = true

    val isOverdriveAudioOn: Boolean
        get() = !isDataSaverEnabled && isEnabled && secretFlagshipUnlocked && secretFlagshipActive && overdriveAudioPrefetch

    val isOverdriveRenderOn: Boolean
        get() = isEnabled && secretFlagshipUnlocked && secretFlagshipActive && overdriveZeroCrossfade

    val isOverdriveSearchOn: Boolean
        get() = isEnabled && secretFlagshipUnlocked && secretFlagshipActive && overdriveSearchBoost

    val isOverdriveNetworkLockOn: Boolean
        get() = !isDataSaverEnabled && isEnabled && secretFlagshipUnlocked && secretFlagshipActive && overdriveNetworkLock

    /** Jumlah lagu berikutnya yang di-preresolusi stream URL-nya secara berurutan (0 saat Hemat Kuota!). */
    val queuePrefetchCount: Int
        get() = when {
            isDataSaverEnabled -> 0
            isOverdriveAudioOn -> 3
            isEnabled -> 2
            else -> 1
        }

    /** Jumlah lagu berikutnya yang liriknya dipra-muat ke Room DB (0 saat Hemat Kuota!). */
    val lyricsPrefetchCount: Int
        get() = when {
            isDataSaverEnabled -> 0
            isOverdriveAudioOn -> 2
            isEnabled -> 1
            else -> 0
        }

    /** Jumlah lagu berikutnya yang 192 KB awal audio-nya dihangatkan langsung ke SimpleCache disk (0 saat Hemat Kuota!). */
    val audioHeadWarmCount: Int
        get() = when {
            isDataSaverEnabled -> 0
            isOverdriveAudioOn -> 1
            isEnabled -> 1
            else -> 0
        }

    /** Jumlah sampul + palet Ultra Dynamic yang dipra-dekode ke RAM (0 saat Hemat Kuota!). */
    val coverPrewarmCount: Int
        get() = when {
            isDataSaverEnabled -> 0
            isOverdriveRenderOn -> 4
            isEnabled -> 3
            else -> 2
        }

    /** Batas resolusi decode artwork (256px saat Hemat Kuota untuk menghemat kuota gambar ~75%). */
    val artworkMaxDecodePx: Int
        get() = if (isDataSaverEnabled) 256 else 768

    /** Batas cache audio di disk: 2 GB (Overdrive) / 1.5 GB (MupaEngine) / 500 MB (Standar). */
    val audioDiskCacheBytes: Long
        get() = when {
            isOverdriveAudioOn -> 2048L * 1024L * 1024L
            isEnabled -> 1536L * 1024L * 1024L
            else -> 500L * 1024L * 1024L
        }

    /** Batas cache artwork Coil di disk: 512 MB (Overdrive) / 384 MB (MupaEngine) / 64 MB (Standar). */
    val artworkDiskCacheBytes: Long
        get() = when {
            isOverdriveRenderOn -> 512L * 1024L * 1024L
            isEnabled -> 384L * 1024L * 1024L
            else -> 64L * 1024L * 1024L
        }

    /** Persentase RAM heap untuk Coil artwork memory cache. */
    fun artworkMemoryPercent(isLowRamDevice: Boolean): Double = when {
        isLowRamDevice -> 0.12
        isOverdriveRenderOn -> 0.45
        isEnabled -> 0.38
        else -> 0.20
    }

    /** Durasi crossfade Coil: 0 ms instan (Overdrive) / 60 ms (MupaEngine) / 180 ms (Standar). */
    val imageCrossfadeMs: Int
        get() = when {
            isOverdriveRenderOn -> 0
            isEnabled -> 60
            else -> 180
        }

    /** Batas konkurensi agregator pencarian paralel. */
    val searchConcurrency: Int
        get() = when {
            isDataSaverEnabled -> 6
            isOverdriveSearchOn -> 20
            isEnabled -> 16
            else -> 8
        }

    /** Jeda hedging fallback provider streaming (cukup agar tidak memicu JioSaavn ganda di jaringan 4G normal). */
    val providerHedgeDelayMs: Long
        get() = when {
            isDataSaverEnabled -> 1_800L
            isOverdriveSearchOn -> 1_100L
            isEnabled -> 1_250L
            else -> 1_500L
        }

    /** Batas koneksi OkHttp Dispatcher. */
    val okHttpMaxRequests: Int
        get() = when {
            isDataSaverEnabled -> 48
            isOverdriveAudioOn || isOverdriveSearchOn -> 128
            isEnabled -> 96
            else -> 64
        }

    val okHttpMaxPerHost: Int
        get() = when {
            isDataSaverEnabled -> 8
            isOverdriveAudioOn || isOverdriveSearchOn -> 24
            isEnabled -> 20
            else -> 12
        }

    /** TTL cache DNS RAM (3 menit: selaras TTL GGC googlevideo.com agar tidak memakai IP edge ISP lama!). */
    val dnsCacheTtlMs: Long
        get() = when {
            isOverdriveAudioOn || isOverdriveSearchOn -> 3 * 60_000L
            isEnabled -> 3 * 60_000L
            else -> 2 * 60_000L
        }

    /** Parameter ExoPlayer DefaultLoadControl: Hemat Kuota membatasi buffer 10–22 dtk (4 MB) agar skip tidak buang data. */
    val exoMinBufferMs: Int
        get() = when {
            isDataSaverEnabled -> 10_000
            isOverdriveAudioOn -> 45_000
            isEnabled -> 35_000
            else -> 20_000
        }
    val exoMaxBufferMs: Int
        get() = when {
            isDataSaverEnabled -> 22_000
            isOverdriveAudioOn -> 180_000
            isEnabled -> 150_000
            else -> 60_000
        }
    val exoPlaybackBufferMs: Int
        get() = when {
            isDataSaverEnabled -> 750
            isOverdriveAudioOn -> 350
            isEnabled -> 500
            else -> 700
        }
    val exoRebufferMs: Int
        get() = when {
            isDataSaverEnabled -> 1_800
            isOverdriveAudioOn -> 1_000
            isEnabled -> 1_200
            else -> 1_600
        }
    val exoTargetBufferBytes: Int
        get() = when {
            isDataSaverEnabled -> 4 * 1024 * 1024
            isOverdriveAudioOn -> 64 * 1024 * 1024
            isEnabled -> 48 * 1024 * 1024
            else -> 16 * 1024 * 1024
        }
}
