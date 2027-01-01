package com.xeno.mupa

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.StrictMode
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.crossfade
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.data.local.db.RoomVerifiedStreamIdPersistence
import com.xeno.mupa.performance.FlagshipHyperEngine
import com.xeno.mupa.playback.MupaAudioCache
import com.xeno.mupa.playback.MupaNetworkStateCoordinator
import com.xeno.mupa.playback.MupaPlaybackService
import com.xeno.mupa.playback.TransitionKind
import com.xeno.mupa.playback.TransportKind
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.ProviderPrewarmer
import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class MupaApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var okHttpClient: dagger.Lazy<OkHttpClient>

    @Inject
    lateinit var catalogAggregator: dagger.Lazy<MultiProviderCatalogAggregator>

    @Inject
    lateinit var providerRegistry: dagger.Lazy<com.xeno.mupa.streaming.aggregator.ProviderRegistry>

    @Inject
    lateinit var innerTubeProvider: dagger.Lazy<com.xeno.mupa.streaming.innertube.InnerTubeProvider>

    @Inject
    lateinit var youTubeSyncRepository: dagger.Lazy<com.xeno.mupa.data.auth.MupaYouTubeSyncRepository>

    @Inject
    lateinit var networkCoordinator: dagger.Lazy<MupaNetworkStateCoordinator>

    @Inject
    lateinit var verifiedStreamIdPersistence: dagger.Lazy<RoomVerifiedStreamIdPersistence>

    @Inject
    lateinit var audioCache: dagger.Lazy<MupaAudioCache>

    @Inject
    lateinit var genreUpdater: dagger.Lazy<com.xeno.mupa.data.genre.GenreUpdater>

    val isLowRamDevice: Boolean
        get() {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            return am?.isLowRamDevice == true
        }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Deteksi hardware flagship & muat status HyperEngine SEBELUM Hilt membentuk OkHttp/Cache/AudioEngine!
        runCatching { FlagshipHyperEngine.initialize(base) }
        runCatching {
            val audioPrefs = base.getSharedPreferences("mupa_audio_prefs", Context.MODE_PRIVATE)
            MupaHyperEngineConfig.losslessFlacEnabled = audioPrefs.getBoolean("lossless_flac_enabled", false)
            MupaHyperEngineConfig.losslessWifiOnly = audioPrefs.getBoolean("lossless_wifi_only", true)
            MupaHyperEngineConfig.losslessServerUrl = audioPrefs.getString("lossless_server_url", "").orEmpty()
            MupaHyperEngineConfig.losslessBearerToken = audioPrefs.getString("lossless_bearer_token", "").orEmpty()
        }
        runCatching { com.xeno.mupa.data.playback.SponsorBlockConfig.init(base) }
        runCatching { com.xeno.mupa.data.artwork.AnimatedArtworkConfig.init(base) }
        runCatching { com.xeno.mupa.data.auth.MupaYouTubeAuthStore.init(base) }
        runCatching { com.xeno.mupa.data.spotify.MupaSpotifyAuthStore.init(base) }
    }

    override fun onCreate() {
        super.onCreate()
        // v6.3.0 Hyper-Zero Cold Start Diet: FlagshipHyperEngine sudah di-init di attachBaseContext.
        // Hanya daftarkan bridge callback ringan di Main Thread; semua I/O, network callback, & prewarm dipindah ke IO post-start!
        if (::providerRegistry.isInitialized) {
            com.xeno.mupa.playback.MupaMediaSessionBridge.onInvalidateStreamUrlCache = {
                providerRegistry.get().clearCachedStreams()
            }
        }
        if (::innerTubeProvider.isInitialized) {
            com.xeno.mupa.playback.MupaMediaSessionBridge.onStreamForbidden = {
                innerTubeProvider.get().clearPreferredProfile()
            }
            com.xeno.mupa.playback.MupaMediaSessionBridge.onRotateStreamProfile = {
                innerTubeProvider.get().rotateStreamProfile()
            }
        }
        MupaStreamingDiagnostics.isDebugLoggingEnabled = BuildConfig.DEBUG
        MupaStreamingDiagnostics.onResolveFailure = { summary -> Log.w("MupaNet", summary) }
        if (BuildConfig.DEBUG) {
            MupaStreamingDiagnostics.logger = { msg -> Log.d("MupaPerf", msg) }
            enableDebugStrictMode()
        }
        // Post-Frame-1 Lazy Staging: seluruh registrasi OS, OkHttp/TLS init, attachHttpClient, & prewarm berjalan off-main-thread
        appScope.launch {
            runCatching { com.xeno.mupa.performance.MupaThermalGovernor.initialize(this@MupaApplication) }
            if (::verifiedStreamIdPersistence.isInitialized) {
                runCatching {
                    VerifiedStreamIdStore.attachPersistence(verifiedStreamIdPersistence.get())
                }
            }
            if (::audioCache.isInitialized) {
                com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner.attachAudioCacheEvictor { id ->
                    audioCache.get().evictTrack(id)
                }
            }
            val netCoordinator = if (::networkCoordinator.isInitialized) {
                networkCoordinator.get().also { it.start() }
            } else {
                null
            }
            if (::genreUpdater.isInitialized) launch { genreUpdater.get().run() }
            if (::okHttpClient.isInitialized) {
                val client = okHttpClient.get()
                sharedOkHttpClient = client
                com.xeno.mupa.performance.FlagshipHyperEngine.onConfigChanged = { applyConnectionLimits(client) }
                val registry = if (::providerRegistry.isInitialized) providerRegistry.get() else null
                val innerTube = if (::innerTubeProvider.isInitialized) innerTubeProvider.get() else null
                if (netCoordinator != null) {
                    registry?.networkEpochProvider = { netCoordinator.currentEpoch }
                    innerTube?.networkEpochProvider = { netCoordinator.currentEpoch }
                    registry?.qualityTierProvider = {
                        val qualityTag = if (MupaHyperEngineConfig.effectiveDataSaverEnabled) "low" else "high"
                        val meteredTag = if (MupaHyperEngineConfig.isEffectivelyMetered) "metered" else "unmetered"
                        "$qualityTag:$meteredTag"
                    }
                    observeNetworkCoordinator(netCoordinator, client, registry)
                }
                com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner.attach(
                    client = client,
                    registry = registry,
                    innerTube = innerTube,
                )
                com.xeno.mupa.data.pulse.MupaPulseReporter.attachHttpClient(client)
                com.xeno.mupa.data.lyrics.MupaLyricsRomanizer.attachHttpClient(client)
                com.xeno.mupa.data.lyrics.MupaLyricsTranslator.attachHttpClient(client)
                com.xeno.mupa.data.recognition.MupaSongRecognizer.attachHttpClient(client)
                com.xeno.mupa.widget.MupaWidgetUpdater.attachHttpClient(client)
                com.xeno.mupa.data.update.MupaGitHubUpdater.attachHttpClient(client)
                // Hangatkan visitorData VISIONOS segera di IO (1 POST ~150ms) agar lagu pertama langsung 0ms tunggu!
                val isOnlineNow = netCoordinator?.isOnline?.value ?: true
                if (isOnlineNow && !MupaHyperEngineConfig.effectiveDataSaverEnabled) {
                    innerTube?.warmVisitorData()
                    kotlinx.coroutines.delay(450L)
                    if ((netCoordinator?.isOnline?.value ?: true) && !MupaHyperEngineConfig.effectiveDataSaverEnabled) {
                        val t0 = android.os.SystemClock.elapsedRealtime()
                        ProviderPrewarmer.prewarm(client)
                        MupaHyperEngineConfig.lastWarmupMs = (android.os.SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                    }
                }
            }
        }
    }

    /**
     * Single Network State Coordinator observer (V8.2):
     * - Syncs metered / OS Data Saver flags into [MupaHyperEngineConfig].
     * - Reacts ONCE per real HANDOVER / RESTORED transition (zero RSSI tick storms).
     */
    private fun observeNetworkCoordinator(
        coordinator: MupaNetworkStateCoordinator,
        client: OkHttpClient,
        registry: com.xeno.mupa.streaming.aggregator.ProviderRegistry?,
    ) {
        appScope.launch {
            coordinator.snapshot.collect { snap ->
                MupaHyperEngineConfig.isActiveNetworkMetered = snap.isMetered
                MupaHyperEngineConfig.isOsDataSaverActive = snap.isOsDataSaverOn
                MupaHyperEngineConfig.isCurrentlyOnMeteredCellular =
                    snap.transport == TransportKind.CELLULAR && snap.isMetered
                applyConnectionLimits(client)
            }
        }
        appScope.launch {
            coordinator.transitions.collect { ev ->
                when (ev.kind) {
                    TransitionKind.HANDOVER -> {
                        runCatching { client.connectionPool.evictAll() }
                        registry?.clearCachedStreamsForOldEpoch(ev.epoch)
                        registry?.clearRateLimits()
                        if (::innerTubeProvider.isInitialized) {
                            runCatching { innerTubeProvider.get().onNetworkHandover() }
                        }
                        if (::catalogAggregator.isInitialized) {
                            catalogAggregator.get().resetCircuitBreakers()
                        }
                        registry?.resetCircuitBreakers()
                        if (!MupaHyperEngineConfig.effectiveDataSaverEnabled) {
                            ProviderPrewarmer.prewarm(client)
                        }
                    }
                    TransitionKind.RESTORED -> {
                        runCatching { client.connectionPool.evictAll() }
                        // Profil yang diturunkan saat sinyal mati belum tentu bermasalah.
                        if (::innerTubeProvider.isInitialized) {
                            runCatching { innerTubeProvider.get().onNetworkHandover() }
                        }
                        if (::catalogAggregator.isInitialized) {
                            catalogAggregator.get().resetCircuitBreakers()
                        }
                        registry?.resetCircuitBreakers()
                        if (!MupaHyperEngineConfig.effectiveDataSaverEnabled) {
                            ProviderPrewarmer.prewarm(client)
                        }
                    }
                    TransitionKind.LOST -> Unit
                }
            }
        }
    }

    private fun applyConnectionLimits(client: OkHttpClient) {
        client.dispatcher.maxRequests = MupaHyperEngineConfig.okHttpMaxRequests
        client.dispatcher.maxRequestsPerHost = MupaHyperEngineConfig.okHttpMaxPerHost
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val memPercent = MupaHyperEngineConfig.artworkMemoryPercent(isLowRamDevice)
        val tierCapBytes = MupaHyperEngineConfig.artworkMemoryMaxBytes(isLowRamDevice)
        val am = runCatching { getSystemService(ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
        val heapBytes = (am?.memoryClass?.toLong() ?: 256L) * 1024L * 1024L
        val maxMemBytes = minOf((heapBytes * memPercent).toLong(), tierCapBytes).coerceAtLeast(16L * 1024L * 1024L)
        val diskBytes = MupaHyperEngineConfig.artworkDiskCacheBytes
        val crossfadeMs = MupaHyperEngineConfig.imageCrossfadeMs
        return ImageLoader.Builder(context)
            .components {
                add(MupaOfflineSafeImageInterceptor())
                if (::okHttpClient.isInitialized) {
                    // Fast-Lane Coil Pool: terisolasi dari InnerTube/Lirik, dibatasi agar tidak meledakkan
                    // arena native ImageDecoder saat fling scroll, dan referensi pool disimpan agar bisa di-evict saat BG.
                    val imageDispatcher = okhttp3.Dispatcher().apply {
                        maxRequests = if (MupaHyperEngineConfig.isOverdriveRenderOn) 24 else 16
                        maxRequestsPerHost = if (MupaHyperEngineConfig.isOverdriveRenderOn) 10 else 8
                    }
                    val imgPool = okhttp3.ConnectionPool(10, 30, java.util.concurrent.TimeUnit.SECONDS)
                    coilConnectionPool = imgPool
                    val coilHttpClient = okHttpClient.get().newBuilder()
                        .dispatcher(imageDispatcher)
                        .connectionPool(imgPool)
                        .connectTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
                        .callTimeout(9, java.util.concurrent.TimeUnit.SECONDS)
                        .build()
                    add(OkHttpNetworkFetcherFactory(callFactory = { coilHttpClient }))
                }
            }
            .allowHardware(android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P)
            .allowRgb565(true)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(maxMemBytes)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_artwork_cache").toOkioPath())
                    .maxSizeBytes(diskBytes)
                    .build()
            }
            .crossfade(crossfadeMs)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            if (::okHttpClient.isInitialized) {
                appScope.launch {
                    runCatching { coilConnectionPool?.evictAll() }
                    if (!MupaPlaybackService.isPlaybackActive) {
                        runCatching { okHttpClient.get().connectionPool.evictAll() }
                    }
                }
            }
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            trimHiddenUiMemory(this, aggressive = true)
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            trimHiddenUiMemory(this, aggressive = !MupaHyperEngineConfig.isOverdriveRenderOn)
        }
    }

    companion object {
        private val trimScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var coilConnectionPool: okhttp3.ConnectionPool? = null

        @Volatile
        private var sharedOkHttpClient: OkHttpClient? = null

        @Volatile
        private var pendingHideTrimJob: kotlinx.coroutines.Job? = null

        /** Dipanggil dari MainActivity.onStart() agar timer trim dibatalkan saat user cepat kembali. */
        fun onWindowShown() {
            pendingHideTrimJob?.cancel()
            pendingHideTrimJob = null
        }

        /**
         * Dipanggil dari MainActivity.onStop() — meniru pola Mochy `AppMemory.onWindowHidden()`
         * karena Android 14-16 / HyperOS 3 sering menunda `TRIM_MEMORY_UI_HIDDEN` saat ForegroundService audio aktif.
         */
        fun onWindowHidden(context: Context) {
            val appCtx = context.applicationContext ?: context
            pendingHideTrimJob?.cancel()
            pendingHideTrimJob = trimScope.launch {
                kotlinx.coroutines.delay(600L)
                trimHiddenUiMemory(appCtx, aggressive = true)
            }
        }

        /** Lepas RAM & VRAM UI tersembunyi (Coil Bitmaps, BlurEffectCache, Glass Layers, TLS pools, SQLite, PoToken). */
        fun trimHiddenUiMemory(context: Context, aggressive: Boolean) {
            val appCtx = context.applicationContext ?: context
            runCatching {
                val cache = SingletonImageLoader.get(appCtx).memoryCache
                if (cache != null) {
                    if (aggressive) {
                        cache.clear()
                    } else {
                        cache.trimToSize(cache.size / 4)
                    }
                }
            }
            runCatching {
                com.xeno.mupa.core.designsystem.component.MupaBlurEffectCache.clear()
            }
            runCatching {
                com.xeno.mupa.core.designsystem.component.MupaGlassLayerRegistry.discardAll()
            }
            runCatching {
                com.xeno.mupa.data.auth.MupaPoTokenManager.onAppBackgrounded()
            }
            trimScope.launch {
                runCatching { coilConnectionPool?.evictAll() }
                // V8.2 Fix: DO NOT evict sharedOkHttpClient while MupaPlaybackService is actively playing!
                if (aggressive && !MupaPlaybackService.isPlaybackActive) {
                    runCatching { sharedOkHttpClient?.connectionPool?.evictAll() }
                }
                runCatching { android.database.sqlite.SQLiteDatabase.releaseMemory() }
            }
        }
    }

    /**
     * Interceptor Coil 3 anti-clobber (v4.9.0):
     * Jika fetch jaringan gagal (offline / HTTP 404 / timeout CDN), coba muat ulang dari disk cache lokal
     * tanpa menulis ulang cache agar sampul album offline tidak pernah hilang atau tertimpa error.
     */
    private class MupaOfflineSafeImageInterceptor : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            val result = chain.proceed()
            if (result is ErrorResult &&
                chain.request.networkCachePolicy.readEnabled &&
                chain.request.diskCachePolicy.readEnabled
            ) {
                val offlineRetry = chain.request.newBuilder()
                    .networkCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.READ_ONLY)
                    .build()
                val cached = chain.withRequest(offlineRetry).proceed()
                if (cached !is ErrorResult) return cached
            }
            return result
        }
    }

    private fun enableDebugStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build(),
        )
    }
}
