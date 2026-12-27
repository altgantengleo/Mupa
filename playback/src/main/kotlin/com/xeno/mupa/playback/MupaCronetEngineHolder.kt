package com.xeno.mupa.playback

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cronet.CronetDataSource
import com.google.android.gms.net.CronetProviderInstaller
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import org.chromium.net.CronetEngine
import org.chromium.net.CronetProvider
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pengelola HTTP/3 QUIC berbasis Google Play Services Cronet (V8.2 A/B-gated):
 * - Gated behind `MupaNetworkAbConfig.cronetEnabled` (default OFF in V8.2 baseline so streaming
 *   runs cleanly on OkHttp HTTP/2 + 1 MB Range chunks unless explicitly enabled for A/B testing).
 * - 0 file `.so` native di APK (menumpang Cronet bawaan Google Play Services di perangkat).
 * - Diaktifkan secara async agar 0 ms dampak ke cold-start.
 */
@OptIn(UnstableApi::class)
object MupaCronetEngineHolder {
    private const val TAG = "MupaCronet"

    @Volatile
    private var cronetEngine: CronetEngine? = null

    @Volatile
    private var cronetFactory: CronetDataSource.Factory? = null

    @Volatile
    private var cronetBypassedUntilMs: Long = 0L

    private const val CRONET_COOLDOWN_MS: Long = 5 * 60_000L

    private val initStarted = AtomicBoolean(false)

    private val networkExecutor: ExecutorService by lazy {
        Executors.newFixedThreadPool(4) { r ->
            Thread(r, "MupaCronetNet").apply { isDaemon = true }
        }
    }

    /** True only when the A/B flag enables Cronet AND GMS Cronet engine is ready and not cooled down. */
    fun isAvailable(): Boolean =
        MupaNetworkAbConfig.cronetEnabled && cronetFactory != null && !isCronetTemporarilyBypassed()

    val isQuicReady: Boolean
        get() = isAvailable()

    /** True bila QUIC/UDP 443 baru saja gagal/macet sehingga transport otomatis dialihkan ke OkHttp TCP. */
    fun isCronetTemporarilyBypassed(nowMs: Long = System.currentTimeMillis()): Boolean =
        cronetBypassedUntilMs > nowMs

    /** Dipanggil saat Cronet mengalami timeout/stall/IO error agar segera fallback ke OkHttp TCP selama 5 menit. */
    fun recordCronetFailure(reason: String = "io_error", nowMs: Long = System.currentTimeMillis()) {
        if (!MupaNetworkAbConfig.cronetEnabled || cronetFactory == null) return
        cronetBypassedUntilMs = nowMs + CRONET_COOLDOWN_MS
        MupaMediaSessionBridge.streamingTransportLabel = "OkHttp HTTP/2 (QUIC Guard)"
        runCatching { Log.w(TAG, "Cronet QUIC diturunkan sementara 5 menit ($reason) -> fallback OkHttp TCP") }
    }

    /** Dipanggil saat pindah jaringan (Wi-Fi <-> Seluler) agar QUIC bisa dievaluasi ulang di jaringan baru. */
    fun resetCronetCircuitBreaker() {
        cronetBypassedUntilMs = 0L
        MupaMediaSessionBridge.streamingTransportLabel = if (MupaNetworkAbConfig.cronetEnabled && cronetFactory != null) {
            "Cronet HTTP/3 QUIC"
        } else {
            "OkHttp HTTP/2"
        }
    }

    fun ensureInitializedAsync(context: Context) {
        if (!MupaNetworkAbConfig.cronetEnabled) {
            MupaMediaSessionBridge.streamingTransportLabel = "OkHttp HTTP/2"
            return
        }
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        if (!initStarted.compareAndSet(false, true)) return
        val appContext = context.applicationContext ?: context
        networkExecutor.execute {
            runCatching {
                val installTask = CronetProviderInstaller.installProvider(appContext)
                installTask.addOnCompleteListener(networkExecutor) {
                    buildAndAttachEngine(appContext)
                }
            }.onFailure {
                // Coba langsung jika provider sudah terpasang sebelumnya
                buildAndAttachEngine(appContext)
            }
        }
    }

    private fun buildAndAttachEngine(appContext: Context) {
        if (!MupaNetworkAbConfig.cronetEnabled || cronetFactory != null) return
        val engine = runCatching {
            val providers = CronetProvider.getAllProviders(appContext)
                .filter { it.isEnabled && !it.name.equals(CronetProvider.PROVIDER_NAME_FALLBACK, ignoreCase = true) }
                .sortedByDescending { it.name.contains("Google-Play-Services", ignoreCase = true) }
            val bestProvider = providers.firstOrNull() ?: return
            bestProvider.createBuilder()
                .enableQuic(true)
                .enableHttp2(true)
                .enableBrotli(true)
                .addQuicHint("googlevideo.com", 443, 443)
                .addQuicHint("music.youtube.com", 443, 443)
                .addQuicHint("www.youtube.com", 443, 443)
                .build()
        }.onFailure { err ->
            Log.d(TAG, "GMS Cronet tidak tersedia, fallback OkHttp HTTP/2: ${err.message}")
        }.getOrNull() ?: return

        cronetEngine = engine
        cronetFactory = CronetDataSource.Factory(engine, networkExecutor)
            .setConnectionTimeoutMs(4_000)
            .setReadTimeoutMs(8_000)
            .setResetTimeoutOnRedirects(true)
            .setHandleSetCookieRequests(false)
        if (MupaNetworkAbConfig.cronetEnabled) {
            MupaMediaSessionBridge.streamingTransportLabel = "Cronet HTTP/3 QUIC"
        }
        Log.i(TAG, "Cronet HTTP/3 QUIC aktif untuk streaming audio Mupa")
    }

    /**
     * DataSource.Factory hibrida: memakai Cronet HTTP/3 QUIC hanya bila `MupaNetworkAbConfig.cronetEnabled`
     * aktif & engine siap; default V8.2 langsung memakai OkHttp HTTP/2 tanpa overhead.
     */
    class HybridFactory(
        private val okHttpFallbackFactory: DataSource.Factory,
        private val shouldBypassCronet: () -> Boolean = { false },
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            val cf = cronetFactory
            return if (MupaNetworkAbConfig.cronetEnabled && cf != null && !isCronetTemporarilyBypassed() && !shouldBypassCronet()) {
                cf.createDataSource()
            } else {
                okHttpFallbackFactory.createDataSource()
            }
        }
    }
}
