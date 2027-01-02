package com.xeno.mupa.core.model

/** Tingkat MupaEngine. Dua terakhir baru ada setelah kodenya dimasukkan. */
enum class MupaEngineLevel { BASIC, FAST, OVERDRIVE, UNLI }

/** Setelan MupaEngine dan yang benar-benar dipakai pemutar saat ini. */
data class MupaEngineStatus(
    val level: MupaEngineLevel,
    val levels: List<MupaEngineLevel>,
    val songsAhead: Int,
    val bufferSeconds: Int,
    val coverFadeMs: Int,
    val searchLanes: Int,
    val songSpaceBytes: Long,
    val unliSpaceGb: Int,
    val overdriveSongs: Boolean,
    val overdriveCovers: Boolean,
    val overdriveSearch: Boolean,
    val isHidden: Boolean,
    /** Sedang berlaku, entah dari saklarnya, dari Android, atau karena data seluler. */
    val isDataSaverOn: Boolean,
    val isDataSaverChosen: Boolean,
    val savesDataOnCellular: Boolean,
    val isMetered: Boolean,
    val prefersSavedSongs: Boolean,
    val keepsPlayingOffline: Boolean,
)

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

    /** Updated by MupaNetworkStateCoordinator when active network meteredness changes. */
    @Volatile
    var isActiveNetworkMetered: Boolean = false

    /** Updated by MupaNetworkStateCoordinator when Android OS Data Saver is active. */
    @Volatile
    var isOsDataSaverActive: Boolean = false

    /** True when the active network is metered (either via V8.2 coordinator or legacy metered cellular flag). */
    val isEffectivelyMetered: Boolean
        get() = isActiveNetworkMetered || isCurrentlyOnMeteredCellular

    /** Utamakan file unduhan / folder lokal saat memutar lagu di mode Streaming (v5.8.0 — default ON, 0 kuota & 0ms). */
    @Volatile
    var preferOfflineWhenStreaming: Boolean = true

    /** Saat internet hilang, lanjutkan dengan lagu yang sudah ada di HP. */
    @Volatile
    var keepsPlayingWithoutInternet: Boolean = true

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
            (!losslessWifiOnly || !isEffectivelyMetered)

    /** Status efektif Data Saver (manual ON, OS Data Saver ON, atau otomatis di jaringan seluler bermeter). */
    val effectiveDataSaverEnabled: Boolean
        get() = isDataSaverEnabled || isOsDataSaverActive || (autoDataSaverOnCellular && isEffectivelyMetered)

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

    /** Overdrive 3: Pencarian paralel 16 jalur & 128 koneksi OkHttp. */
    @Volatile
    var overdriveSearchBoost: Boolean = true

    /** Tingkat yang dipilih, walaupun Hemat Kuota sedang menahan sebagian. */
    val level: MupaEngineLevel
        get() = when {
            !isEnabled -> MupaEngineLevel.BASIC
            unliModeUnlocked && unliModeActive -> MupaEngineLevel.UNLI
            secretFlagshipUnlocked && secretFlagshipActive -> MupaEngineLevel.OVERDRIVE
            else -> MupaEngineLevel.FAST
        }

    val availableLevels: List<MupaEngineLevel>
        get() = MupaEngineLevel.entries.filter {
            when (it) {
                MupaEngineLevel.OVERDRIVE -> secretFlagshipUnlocked
                MupaEngineLevel.UNLI -> unliModeUnlocked
                else -> true
            }
        }

    fun status() = MupaEngineStatus(
        level = level,
        levels = availableLevels,
        songsAhead = queuePrefetchCount,
        bufferSeconds = exoMaxBufferMs / 1000,
        coverFadeMs = imageCrossfadeMs,
        searchLanes = searchConcurrency,
        songSpaceBytes = audioDiskCacheBytes,
        unliSpaceGb = unliAudioCacheGb,
        overdriveSongs = overdriveAudioPrefetch,
        overdriveCovers = overdriveZeroCrossfade,
        overdriveSearch = overdriveSearchBoost,
        isHidden = isHiddenInSettings,
        isDataSaverOn = effectiveDataSaverEnabled,
        isDataSaverChosen = isDataSaverEnabled,
        savesDataOnCellular = autoDataSaverOnCellular,
        isMetered = isEffectivelyMetered,
        prefersSavedSongs = preferOfflineWhenStreaming,
        keepsPlayingOffline = keepsPlayingWithoutInternet,
    )

    val isOverdriveAudioOn: Boolean
        get() = !effectiveDataSaverEnabled && isEnabled && (isUnliActive || (secretFlagshipUnlocked && secretFlagshipActive && overdriveAudioPrefetch))

    val isOverdriveRenderOn: Boolean
        get() = isEnabled && (isUnliActive || (secretFlagshipUnlocked && secretFlagshipActive && overdriveZeroCrossfade))

    val isOverdriveSearchOn: Boolean
        get() = isEnabled && (isUnliActive || (secretFlagshipUnlocked && secretFlagshipActive && overdriveSearchBoost))

    /** Jumlah lagu berikutnya yang di-preresolusi stream URL-nya (0 saat Hemat Kuota, maks 1 saat seluler, maks 3 saat Wi-Fi). */
    val queuePrefetchCount: Int
        get() = when {
            effectiveDataSaverEnabled -> 0
            isEffectivelyMetered -> 1
            isUnliActive || isOverdriveAudioOn -> 3
            isEnabled -> 2
            else -> 1
        }

    /** Jumlah lagu berikutnya yang liriknya dipra-muat ke Room DB (0 saat Hemat Kuota!). */
    val lyricsPrefetchCount: Int
        get() = when {
            effectiveDataSaverEnabled -> 0
            isEffectivelyMetered -> 1
            isUnliActive -> 3
            isOverdriveAudioOn -> 2
            isEnabled -> 1
            else -> 0
        }

    /** Jumlah lagu berikutnya yang awal audio-nya dihangatkan langsung ke SimpleCache disk (0 Hemat Kuota, 1 Seluler, 1-3 Wi-Fi). */
    val audioHeadWarmCount: Int
        get() = when {
            effectiveDataSaverEnabled -> 0
            isEffectivelyMetered -> 1
            isUnliActive || isOverdriveAudioOn -> 3
            isEnabled -> 2
            else -> 1
        }

    /** Ukuran pra-panas disk per lagu berikutnya: 160 KB (Seluler) / 256 KB (Wi-Fi Standar & MupaEngine) / 384 KB (Overdrive & UNLI). */
    val audioHeadWarmBytes: Long
        get() = when {
            effectiveDataSaverEnabled -> 0L
            isEffectivelyMetered -> 163_840L
            isUnliActive || isOverdriveAudioOn -> 393_216L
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

    /** Tidak ikut Hemat Kuota: ruang yang mengecil membuang lagu tersimpan, lalu harus diunduh lagi. */
    val audioDiskCacheBytes: Long
        get() = when (level) {
            MupaEngineLevel.UNLI -> unliAudioCacheGb.coerceIn(1, 5) * 1024L
            MupaEngineLevel.OVERDRIVE if overdriveAudioPrefetch -> 2048L
            MupaEngineLevel.BASIC -> 500L
            else -> 1536L
        } * 1024L * 1024L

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
        isLowRamDevice || effectiveDataSaverEnabled -> 24L * 1024L * 1024L
        isUnliActive -> 80L * 1024L * 1024L
        isOverdriveRenderOn -> 64L * 1024L * 1024L
        isEnabled -> 48L * 1024L * 1024L
        else -> 32L * 1024L * 1024L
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

    /**
     * Batas koneksi OkHttp Dispatcher. Mode hemat memakai batas biasa: batas lebih kecil tidak menghemat kuota,
     * hanya membuat permintaan mengantre saat sinyal jelek.
     */
    val okHttpMaxRequests: Int
        get() = when {
            effectiveDataSaverEnabled -> 64
            isUnliActive -> 160
            isOverdriveAudioOn || isOverdriveSearchOn -> 128
            isEnabled -> 96
            else -> 64
        }

    val okHttpMaxPerHost: Int
        get() = when {
            effectiveDataSaverEnabled -> 12
            isUnliActive -> 32
            isOverdriveAudioOn || isOverdriveSearchOn -> 24
            isEnabled -> 20
            else -> 12
        }

    /**
     * V8.2 ExoPlayer LoadControl profiles (NET_COMPARE §4.5):
     * - Data Saver (Mupa or OS): min=10s, max=20s, start=1.2s, rebuffer=2.5s, target=3MB
     * - Cellular (Metered):      min=15s, max=45s, start=1.5s, rebuffer=3.0s, target=6MB
     * - Wi-Fi Default:           min=15s, max=60s, start=1.0s, rebuffer=2.5s, target=8MB
     * - MupaEngine / Overdrive:  min=25s, max=90s, start=1.0s, rebuffer=2.5s, target=16MB
     * - UNLI (Wi-Fi):            min=30s, max=120s, start=1.0s, rebuffer=2.5s, target=24MB
     */
    val exoMinBufferMs: Int
        get() = when {
            effectiveDataSaverEnabled -> 10_000
            isEffectivelyMetered -> 15_000
            isUnliActive -> 30_000
            isOverdriveAudioOn || isEnabled -> 25_000
            else -> 15_000
        }

    val exoMaxBufferMs: Int
        get() = when {
            effectiveDataSaverEnabled -> 20_000
            isEffectivelyMetered -> 45_000
            isUnliActive -> 120_000
            isOverdriveAudioOn || isEnabled -> 90_000
            else -> 60_000
        }

    val exoPlaybackBufferMs: Int
        get() {
            MupaNetworkAbConfig.overrideStartBufferMs?.let { override ->
                return override.coerceIn(100, 10_000)
            }
            return when {
                effectiveDataSaverEnabled -> 1_200
                isEffectivelyMetered -> 1_500
                else -> 1_000
            }
        }

    val exoRebufferMs: Int
        get() = when {
            effectiveDataSaverEnabled -> 2_500
            isEffectivelyMetered -> 3_000
            else -> 2_500
        }

    val exoTargetBufferBytes: Int
        get() = when {
            effectiveDataSaverEnabled -> 3 * 1024 * 1024
            isEffectivelyMetered -> 6 * 1024 * 1024
            isUnliActive -> 24 * 1024 * 1024
            isOverdriveAudioOn || isEnabled -> 16 * 1024 * 1024
            else -> 8 * 1024 * 1024
        }
}
