package com.xeno.mupa.core.model

/**
 * Konfigurasi runtime lintas modul untuk **MupaEngine** (Mode Flagship Agresif),
 * **Overdrive Rahasia (`FLAGSHIPMUPA`)**, dan **Mode Hemat Kuota (Data Saver)**.
 * Lock-free & terbaca instan (0 ms) oleh `:app`, `:playback`, `:streaming:innertube`, `:core:designsystem`, dan `:streaming:aggregator`.
 */
object MupaHyperEngineConfig {
    const val SECRET_UNLOCK_CODE = "FLAGSHIPMUPA"
    const val UNLI_UNLOCK_CODE = "UNLI"

    @Volatile
    var isEnabled: Boolean = false

    @Volatile
    var isDataSaverEnabled: Boolean = false

    /** Otomatis aktifkan Hemat Kuota saat di data seluler (4G/5G) & matikan saat di Wi-Fi. */
    @Volatile
    var autoDataSaverOnCellular: Boolean = false

    @Volatile
    var isCurrentlyOnMeteredCellular: Boolean = false

    /** Dual-Network Boost (Wi-Fi + Data Seluler 4G/5G secara bersamaan — default OFF agar hemat kuota). */
    @Volatile
    var dualNetworkBoostEnabled: Boolean = false

    /** Utamakan file unduhan / folder lokal saat memutar lagu di mode Streaming (v5.8.0 — default ON, 0 kuota & 0ms). */
    @Volatile
    var preferOfflineWhenStreaming: Boolean = true

    // --- Audio Lossless / FLAC Opt-In (v4.7.0 — default OFF, 0ms overhead saat mati) ---
    @Volatile
    var losslessFlacEnabled: Boolean = false

    @Volatile
    var losslessWifiOnly: Boolean = true

    @Volatile
    var losslessServerUrl: String = ""

    @Volatile
    var losslessBearerToken: String = ""

    val effectiveLosslessFlacEnabled: Boolean
        get() = losslessFlacEnabled &&
            !effectiveDataSaverEnabled &&
            (!losslessWifiOnly || !isCurrentlyOnMeteredCellular)

    /** Status efektif Data Saver (manual ON atau otomatis di jaringan seluler 4G/5G). */
    val effectiveDataSaverEnabled: Boolean
        get() = isDataSaverEnabled || (autoDataSaverOnCellular && isCurrentlyOnMeteredCellular)

    // --- Mode Rahasia UNLI (kode: UNLI) — Cache hingga 5 GB + Jaringan Ultra-Agresif ---
    @Volatile
    var unliModeUnlocked: Boolean = false

    @Volatile
    var unliModeActive: Boolean = false

    @Volatile
    var unliAudioCacheGb: Int = 5

    val isUnliActive: Boolean
        get() = !effectiveDataSaverEnabled && isEnabled && unliModeUnlocked && unliModeActive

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
        get() = !effectiveDataSaverEnabled && isEnabled && (isUnliActive || (secretFlagshipUnlocked && secretFlagshipActive && overdriveAudioPrefetch))

    val isOverdriveRenderOn: Boolean
        get() = isEnabled && (isUnliActive || (secretFlagshipUnlocked && secretFlagshipActive && overdriveZeroCrossfade))

    val isOverdriveSearchOn: Boolean
        get() = isEnabled && (isUnliActive || (secretFlagshipUnlocked && secretFlagshipActive && overdriveSearchBoost))

    val isOverdriveNetworkLockOn: Boolean
        get() = !effectiveDataSaverEnabled && isEnabled && (isUnliActive || (secretFlagshipUnlocked && secretFlagshipActive && overdriveNetworkLock))

    /** Jumlah lagu berikutnya yang di-preresolusi stream URL-nya secara berurutan (0 saat Hemat Kuota!). */
    val queuePrefetchCount: Int
        get() = when {
            effectiveDataSaverEnabled -> 0
            isUnliActive -> 5
            isOverdriveAudioOn -> 3
            isEnabled -> 2
            else -> 1
        }

    /** Jumlah lagu berikutnya yang liriknya dipra-muat ke Room DB (0 saat Hemat Kuota!). */
    val lyricsPrefetchCount: Int
        get() = when {
            effectiveDataSaverEnabled -> 0
            isUnliActive -> 3
            isOverdriveAudioOn -> 2
            isEnabled -> 1
            else -> 0
        }

    /** Jumlah lagu berikutnya yang awal audio-nya dihangatkan langsung ke SimpleCache disk (0 saat Hemat Kuota!). */
    val audioHeadWarmCount: Int
        get() = when {
            effectiveDataSaverEnabled -> 0
            isUnliActive -> 3
            isOverdriveAudioOn -> 2
            isEnabled -> 1
            else -> 0
        }

    /** Ukuran pra-panas disk per lagu berikutnya: 640 KB (UNLI ≈ 40 dtk) / 384 KB (Overdrive ≈ 24 dtk) / 256 KB (Flagship). */
    val audioHeadWarmBytes: Long
        get() = when {
            isUnliActive -> 655_360L
            isOverdriveAudioOn -> 393_216L
            else -> 262_144L
        }

    /** Jumlah sampul + palet Ultra Dynamic yang dipra-dekode ke RAM (0 saat Hemat Kuota!). */
    val coverPrewarmCount: Int
        get() = when {
            effectiveDataSaverEnabled -> 0
            isUnliActive -> 5
            isOverdriveRenderOn -> 4
            isEnabled -> 3
            else -> 2
        }

    /** Batas resolusi decode artwork (256px saat Hemat Kuota untuk menghemat kuota gambar ~75%). */
    val artworkMaxDecodePx: Int
        get() = if (effectiveDataSaverEnabled) 256 else 768

    /** Batas cache audio di disk: hingga 5 GB (UNLI) / 2 GB (Overdrive) / 1.5 GB (MupaEngine) / 500 MB (Standar). */
    val audioDiskCacheBytes: Long
        get() = when {
            unliModeUnlocked && unliModeActive && isEnabled ->
                unliAudioCacheGb.coerceIn(1, 5).toLong() * 1024L * 1024L * 1024L
            isOverdriveAudioOn -> 2048L * 1024L * 1024L
            isEnabled -> 1536L * 1024L * 1024L
            else -> 500L * 1024L * 1024L
        }

    /** Batas cache artwork Coil di disk: 1 GB (UNLI) / 512 MB (Overdrive) / 384 MB (MupaEngine) / 64 MB (Standar). */
    val artworkDiskCacheBytes: Long
        get() = when {
            isUnliActive -> 1024L * 1024L * 1024L
            isOverdriveRenderOn -> 512L * 1024L * 1024L
            isEnabled -> 384L * 1024L * 1024L
            else -> 64L * 1024L * 1024L
        }

    /** Persentase RAM heap untuk Coil artwork memory cache (v2.8 VRAM Diet: hemat 35-50 MB GL mtrack!). */
    fun artworkMemoryPercent(isLowRamDevice: Boolean): Double = when {
        isLowRamDevice -> 0.12
        isUnliActive -> 0.28
        isOverdriveRenderOn -> 0.26
        isEnabled -> 0.22
        else -> 0.16
    }

    /** Batas absolut aman (bytes) Coil RAM cache berjenjang per profil agar HP 12-16 GB RAM tidak menimbun ratusan MB AHardwareBuffer. */
    fun artworkMemoryMaxBytes(isLowRamDevice: Boolean): Long = when {
        isLowRamDevice || effectiveDataSaverEnabled -> 32L * 1024L * 1024L
        isUnliActive -> 128L * 1024L * 1024L
        isOverdriveRenderOn -> 96L * 1024L * 1024L
        isEnabled -> 64L * 1024L * 1024L
        else -> 48L * 1024L * 1024L
    }

    /** Durasi crossfade Coil: 0 ms instan (Overdrive/UNLI) / 60 ms (MupaEngine) / 180 ms (Standar). */
    val imageCrossfadeMs: Int
        get() = when {
            isOverdriveRenderOn -> 0
            isEnabled -> 60
            else -> 180
        }

    /** Batas konkurensi agregator pencarian paralel. */
    val searchConcurrency: Int
        get() = when {
            effectiveDataSaverEnabled -> 4
            isUnliActive -> 20
            isOverdriveSearchOn -> 16
            isEnabled -> 12
            else -> 8
        }

    /** Jeda hedging fallback provider streaming (v4.1.0: cegah fallback prematur menyalip InnerTube primer). */
    val providerHedgeDelayMs: Long
        get() = when {
            effectiveDataSaverEnabled -> 4_200L
            isUnliActive -> 3_400L
            isOverdriveSearchOn -> 3_600L
            isEnabled -> 3_800L
            else -> 4_000L
        }

    /** Batas koneksi OkHttp Dispatcher. */
    val okHttpMaxRequests: Int
        get() = when {
            effectiveDataSaverEnabled -> 36
            isUnliActive -> 160
            isOverdriveAudioOn || isOverdriveSearchOn -> 128
            isEnabled -> 96
            else -> 64
        }

    val okHttpMaxPerHost: Int
        get() = when {
            effectiveDataSaverEnabled -> 6
            isUnliActive -> 32
            isOverdriveAudioOn || isOverdriveSearchOn -> 24
            isEnabled -> 20
            else -> 12
        }

    /** TTL cache DNS RAM (3 menit: selaras TTL GGC googlevideo.com agar tidak memakai IP edge ISP lama!). */
    val dnsCacheTtlMs: Long
        get() = when {
            isUnliActive -> 4 * 60_000L
            isOverdriveAudioOn || isOverdriveSearchOn -> 3 * 60_000L
            isEnabled -> 3 * 60_000L
            else -> 2 * 60_000L
        }

    /** Parameter ExoPlayer DefaultLoadControl: Hemat Kuota membatasi buffer 8–18 dtk (3 MB) agar skip hampir 0 buang kuota! */
    val exoMinBufferMs: Int
        get() = when {
            effectiveDataSaverEnabled -> 8_000
            isUnliActive -> 90_000
            isOverdriveAudioOn -> 60_000
            isEnabled -> 40_000
            else -> 20_000
        }
    val exoMaxBufferMs: Int
        get() = when {
            effectiveDataSaverEnabled -> 18_000
            isUnliActive -> 300_000
            isOverdriveAudioOn -> 240_000
            isEnabled -> 180_000
            else -> 60_000
        }
    // v6.3.2 Zero-Delay Next Engine: Start-Fast buffer (350-450ms) untuk Next instan,
    // sementara exoRebufferMs tetap tebal (2400-3000ms) agar kebal jitter di jaringan tak stabil!
    val exoPlaybackBufferMs: Int
        get() = when {
            effectiveDataSaverEnabled -> 450
            isUnliActive -> 350
            isOverdriveAudioOn -> 380
            isEnabled -> 400
            else -> 450
        }
    val exoRebufferMs: Int
        get() = when {
            effectiveDataSaverEnabled -> 2_400
            isUnliActive -> 2_500
            isOverdriveAudioOn -> 2_700
            isEnabled -> 2_900
            else -> 3_000
        }
    val exoTargetBufferBytes: Int
        get() = when {
            effectiveDataSaverEnabled -> 3 * 1024 * 1024
            isUnliActive -> 96 * 1024 * 1024
            isOverdriveAudioOn -> 64 * 1024 * 1024
            isEnabled -> 48 * 1024 * 1024
            else -> 16 * 1024 * 1024
        }
}
