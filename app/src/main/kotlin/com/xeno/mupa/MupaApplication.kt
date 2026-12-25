package com.xeno.mupa

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import com.xeno.mupa.performance.FlagshipHyperEngine
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.ProviderPrewarmer
import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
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
        com.xeno.mupa.playback.MupaMediaSessionBridge.onClearDnsCache = {
            com.xeno.mupa.performance.SmartCachedIpv4Dns.clearAll()
        }
        com.xeno.mupa.playback.MupaMediaSessionBridge.onServiceNetworkLost = {
            com.xeno.mupa.performance.MupaDualNetworkEngine.triggerTemporaryCellularFailover(6_000L)
        }
        com.xeno.mupa.playback.MupaMediaSessionBridge.isCellularFailoverActiveProvider = {
            com.xeno.mupa.performance.MupaDualNetworkEngine.isCellularFailoverActive
        }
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
        if (BuildConfig.DEBUG) {
            MupaStreamingDiagnostics.logger = { msg -> Log.d("MupaPerf", msg) }
            enableDebugStrictMode()
        }
        // Post-Frame-1 Lazy Staging: seluruh registrasi OS, OkHttp/TLS init, attachHttpClient, & prewarm berjalan off-main-thread
        appScope.launch {
            runCatching { com.xeno.mupa.performance.MupaThermalGovernor.initialize(this@MupaApplication) }
            runCatching { com.xeno.mupa.performance.MupaDualNetworkEngine.initialize(this@MupaApplication) }
            if (::okHttpClient.isInitialized) {
                val client = okHttpClient.get()
                sharedOkHttpClient = client
                val registry = if (::providerRegistry.isInitialized) providerRegistry.get() else null
                val innerTube = if (::innerTubeProvider.isInitialized) innerTubeProvider.get() else null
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
                updateMeteredCellularState()
                registerNetworkRecoveryCallback()
                // Hangatkan visitorData VISIONOS segera di IO (1 POST ~150ms) agar lagu pertama langsung 0ms tunggu!
                innerTube?.warmVisitorData()
                kotlinx.coroutines.delay(450L)
                val t0 = android.os.SystemClock.elapsedRealtime()
                ProviderPrewarmer.prewarm(client)
                MupaHyperEngineConfig.lastWarmupMs = (android.os.SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
            }
        }
    }

    private fun updateMeteredCellularState() {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val isMeteredCell = caps != null &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            MupaHyperEngineConfig.isCurrentlyOnMeteredCellular = isMeteredCell
        }
    }

    /**
     * Pemulihan otomatis saat perpindahan Wi-Fi <-> 4G/5G atau sinyal kembali:
     * buang socket mati, reset circuit breaker, dan hangatkan ulang koneksi provider.
     */
    private fun registerNetworkRecoveryCallback() {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    private var lastNetHandle: Long = -1L
                    private var wasOffline: Boolean = cm.activeNetwork == null

                    override fun onAvailable(network: Network) {
                        val handle = network.networkHandle
                        val switched = lastNetHandle != -1L && lastNetHandle != handle
                        if (switched || wasOffline) {
                            wasOffline = false
                            com.xeno.mupa.performance.SmartCachedIpv4Dns.clearAll()
                            appScope.launch {
                                val client = okHttpClient.get()
                                runCatching { client.connectionPool.evictAll() }
                                if (::catalogAggregator.isInitialized) {
                                    catalogAggregator.get().resetCircuitBreakers()
                                }
                                if (::providerRegistry.isInitialized) {
                                    val reg = providerRegistry.get()
                                    reg.resetCircuitBreakers()
                                    if (switched) reg.clearCachedStreams()
                                }
                                ProviderPrewarmer.prewarm(client)
                            }
                        }
                        lastNetHandle = handle
                    }

                    override fun onLost(network: Network) {
                        wasOffline = true
                        com.xeno.mupa.performance.SmartCachedIpv4Dns.clearAll()
                        com.xeno.mupa.performance.MupaDualNetworkEngine.triggerTemporaryCellularFailover(6_000L)
                        appScope.launch {
                            runCatching { okHttpClient.get().connectionPool.evictAll() }
                        }
                    }

                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        val isMeteredCell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                        MupaHyperEngineConfig.isCurrentlyOnMeteredCellular = isMeteredCell
                        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                            if (::catalogAggregator.isInitialized) {
                                catalogAggregator.get().resetCircuitBreakers()
                            }
                            if (::providerRegistry.isInitialized) {
                                providerRegistry.get().resetCircuitBreakers()
                            }
                        }
                    }
                },
            )
        }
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
                    runCatching { okHttpClient.get().connectionPool.evictAll() }
                    runCatching { coilConnectionPool?.evictAll() }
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
                if (aggressive) {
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
