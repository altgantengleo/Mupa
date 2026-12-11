package com.xeno.mupa.performance

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory

/**
 * **Dual-Network Boost (Wi-Fi + Data Seluler 4G/5G secara bersamaan — toggle ON/OFF)**:
 * - Saat AKTIF: meminta Android menjaga interface Cellular (`TRANSPORT_CELLULAR`) tetap hangat berdampingan
 *   dengan Wi-Fi menggunakan `ConnectivityManager.requestNetwork(...)` (hanya butuh izin normal `CHANGE_NETWORK_STATE`).
 * - Jalur utama tetap Wi-Fi saat sehat (tidak memboroskan kuota), namun begitu Wi-Fi kedip/timeout/pindah router,
 *   `DualNetworkSocketFactory` langsung memindahkan soket ke jalur 4G/5G yang sudah siap dalam 0ms (tanpa tunggu OS handover)!
 * - Saat NONAKTIF: segera memanggil `unregisterNetworkCallback` sehingga radio seluler kembali istirahat (0 baterai, 0 kuota).
 */
object MupaDualNetworkEngine {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cellularNetwork: Network? = null

    @Volatile
    private var cellularValidated: Boolean = false

    @Volatile
    private var cellCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var preferCellularUntilElapsedMs: Long = 0L

    private val failoverCounter = AtomicLong(0L)

    val isCellularWarm: Boolean
        get() = cellularNetwork != null && cellularValidated && MupaHyperEngineConfig.dualNetworkBoostEnabled

    val isCellularFailoverActive: Boolean
        get() = isCellularWarm && SystemClock.elapsedRealtime() < preferCellularUntilElapsedMs

    val failoverCount: Long
        get() = failoverCounter.get()

    fun initialize(context: Context) {
        appContext = context.applicationContext ?: context
        if (MupaHyperEngineConfig.dualNetworkBoostEnabled) {
            startCellularHold()
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        appContext = context.applicationContext ?: context
        FlagshipHyperEngine.setDualNetworkBoostEnabled(context, enabled)
        if (enabled) {
            startCellularHold()
        } else {
            stopCellularHold()
        }
    }

    @Synchronized
    private fun startCellularHold() {
        if (cellCallback != null) return
        val ctx = appContext ?: return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                cellularNetwork = network
                val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                cellularValidated = caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (cellularNetwork == null || cellularNetwork == network) {
                    cellularNetwork = network
                    cellularValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                }
            }

            override fun onLost(network: Network) {
                if (cellularNetwork == network) {
                    cellularNetwork = null
                    cellularValidated = false
                }
            }

            override fun onUnavailable() {
                cellularNetwork = null
                cellularValidated = false
            }
        }
        runCatching {
            cm.requestNetwork(req, cb)
            cellCallback = cb
        }
    }

    @Synchronized
    private fun stopCellularHold() {
        val cb = cellCallback ?: return
        cellCallback = null
        cellularNetwork = null
        cellularValidated = false
        preferCellularUntilElapsedMs = 0L
        val ctx = appContext ?: return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    /** Dipanggil saat Wi-Fi terputus/goyah agar jalur 4G/5G yang sudah hangat langsung mengambil alih. */
    fun triggerTemporaryCellularFailover(durationMs: Long = 6_000L) {
        if (isCellularWarm) {
            val wasActive = isCellularFailoverActive
            preferCellularUntilElapsedMs = SystemClock.elapsedRealtime() + durationMs
            // v5.4.0: Bersihkan URL stream terikat IP Wi-Fi/VPN agar jalur seluler tidak kena HTTP 403!
            if (!wasActive) {
                runCatching { com.xeno.mupa.playback.MupaMediaSessionBridge.onInvalidateStreamUrlCache?.invoke() }
            }
        }
    }

    /**
     * OkHttp Interceptor Conscrypt-safe: saat Wi-Fi blackhole / timeout (IOException) sementara jalur
     * seluler 4G/5G sudah warm & tervalidasi, langsung pindahkan ke jalur seluler dan retry 1x.
     */
    fun createFailoverInterceptor(): Interceptor = Interceptor { chain ->
        val req = chain.request()
        val wasFailover = isCellularFailoverActive
        try {
            chain.proceed(req)
        } catch (io: IOException) {
            val body = req.body
            val canRetry = !wasFailover &&
                isCellularWarm &&
                (body == null || !body.isOneShot())
            if (canRetry) {
                failoverCounter.incrementAndGet()
                triggerTemporaryCellularFailover(8_000L)
                chain.proceed(req)
            } else {
                throw io
            }
        }
    }

    fun createSocketFactory(): SocketFactory = DualNetworkSocketFactory()

    private class DualNetworkSocketFactory : SocketFactory() {
        private val defaultFactory = getDefault()

        private fun pickFactory(): SocketFactory {
            if (!MupaHyperEngineConfig.dualNetworkBoostEnabled || !cellularValidated) return defaultFactory
            val cell = cellularNetwork ?: return defaultFactory
            val now = SystemClock.elapsedRealtime()
            if (now < preferCellularUntilElapsedMs) {
                return runCatching { cell.socketFactory }.getOrDefault(defaultFactory)
            }
            // Jika jaringan default sedang tidak tervalidasi / Wi-Fi lemot/putus, langsung pakai jalur 4G/5G!
            val ctx = appContext
            if (ctx != null) {
                val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val active = cm?.activeNetwork
                val caps = active?.let { cm.getNetworkCapabilities(it) }
                val defaultValid = caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (!defaultValid) {
                    failoverCounter.incrementAndGet()
                    preferCellularUntilElapsedMs = now + 5_000L
                    return runCatching { cell.socketFactory }.getOrDefault(defaultFactory)
                }
            }
            return defaultFactory
        }

        private fun connectWithFailover(connectBlock: (SocketFactory) -> Socket): Socket {
            val primary = pickFactory()
            return try {
                connectBlock(primary)
            } catch (io: IOException) {
                val cell = cellularNetwork
                if (MupaHyperEngineConfig.dualNetworkBoostEnabled && cell != null && primary === defaultFactory) {
                    failoverCounter.incrementAndGet()
                    preferCellularUntilElapsedMs = SystemClock.elapsedRealtime() + 6_000L
                    connectBlock(cell.socketFactory)
                } else {
                    throw io
                }
            }
        }

        override fun createSocket(): Socket {
            val primary = pickFactory()
            return primary.createSocket()
        }

        override fun createSocket(host: String, port: Int): Socket =
            connectWithFailover { f ->
                f.createSocket().apply { connect(InetSocketAddress(host, port), 4_000) }
            }

        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            connectWithFailover { f -> f.createSocket(host, port, localHost, localPort) }

        override fun createSocket(host: InetAddress, port: Int): Socket =
            connectWithFailover { f ->
                f.createSocket().apply { connect(InetSocketAddress(host, port), 4_000) }
            }

        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            connectWithFailover { f -> f.createSocket(address, port, localAddress, localPort) }
    }
}
