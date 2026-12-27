package com.xeno.mupa.performance

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import okhttp3.Interceptor
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory

/**
 * **Dual-Network Boost (V8.2 A/B-gated — default OFF):**
 * - Gated cleanly behind `MupaNetworkAbConfig.dualNetworkFailoverEnabled && MupaHyperEngineConfig.dualNetworkBoostEnabled`.
 * - When OFF (default): `DualNetworkSocketFactory` and `createFailoverInterceptor()` are pure pass-throughs
 *   with ZERO retries, ZERO cellular radio hold, and ZERO stream URL-cache invalidations.
 * - When explicitly enabled for A/B testing: holds cellular warm alongside Wi-Fi for failover comparison.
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

    /** True only when both the V8.2 A/B gate AND user toggle permit Dual-Network failover. */
    val isFailoverEnabled: Boolean
        get() = MupaNetworkAbConfig.dualNetworkFailoverEnabled && MupaHyperEngineConfig.dualNetworkBoostEnabled

    val isCellularWarm: Boolean
        get() = isFailoverEnabled && cellularNetwork != null && cellularValidated

    val isCellularFailoverActive: Boolean
        get() = isCellularWarm && SystemClock.elapsedRealtime() < preferCellularUntilElapsedMs

    val failoverCount: Long
        get() = failoverCounter.get()

    fun initialize(context: Context) {
        appContext = context.applicationContext ?: context
        if (isFailoverEnabled) {
            startCellularHold()
        } else {
            stopCellularHold()
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        appContext = context.applicationContext ?: context
        FlagshipHyperEngine.setDualNetworkBoostEnabled(context, enabled)
        if (enabled && MupaNetworkAbConfig.dualNetworkFailoverEnabled) {
            startCellularHold()
        } else {
            stopCellularHold()
        }
    }

    @Synchronized
    private fun startCellularHold() {
        if (!isFailoverEnabled || cellCallback != null) return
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

    /** Dipanggil saat Wi-Fi terputus/goyah; no-op sepenuhnya bila Dual-Network failover nonaktif. */
    fun triggerTemporaryCellularFailover(durationMs: Long = 6_000L) {
        if (!isFailoverEnabled) return
        if (isCellularWarm) {
            val wasActive = isCellularFailoverActive
            preferCellularUntilElapsedMs = SystemClock.elapsedRealtime() + durationMs
            // Bersihkan URL stream terikat IP Wi-Fi/VPN hanya saat failover benar-benar aktif.
            if (!wasActive) {
                runCatching { com.xeno.mupa.playback.MupaMediaSessionBridge.onInvalidateStreamUrlCache?.invoke() }
            }
        }
    }

    /**
     * OkHttp Interceptor: pure pass-through (0 retries, 0 cache invalidations) when failover is OFF.
     */
    fun createFailoverInterceptor(): Interceptor = Interceptor { chain ->
        val req = chain.request()
        if (!isFailoverEnabled) {
            return@Interceptor chain.proceed(req)
        }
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
            if (!isFailoverEnabled || !cellularValidated) return defaultFactory
            val cell = cellularNetwork ?: return defaultFactory
            val now = SystemClock.elapsedRealtime()
            if (now < preferCellularUntilElapsedMs) {
                return runCatching { cell.socketFactory }.getOrDefault(defaultFactory)
            }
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
            if (!isFailoverEnabled) {
                return connectBlock(defaultFactory)
            }
            val primary = pickFactory()
            return try {
                connectBlock(primary)
            } catch (io: IOException) {
                val cell = cellularNetwork
                if (isFailoverEnabled && cell != null && primary === defaultFactory) {
                    failoverCounter.incrementAndGet()
                    preferCellularUntilElapsedMs = SystemClock.elapsedRealtime() + 6_000L
                    connectBlock(cell.socketFactory)
                } else {
                    throw io
                }
            }
        }

        override fun createSocket(): Socket {
            if (!isFailoverEnabled) return defaultFactory.createSocket()
            return pickFactory().createSocket()
        }

        override fun createSocket(host: String, port: Int): Socket =
            if (!isFailoverEnabled) {
                defaultFactory.createSocket(host, port)
            } else {
                connectWithFailover { f ->
                    f.createSocket().apply { connect(InetSocketAddress(host, port), 4_000) }
                }
            }

        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            if (!isFailoverEnabled) {
                defaultFactory.createSocket(host, port, localHost, localPort)
            } else {
                connectWithFailover { f -> f.createSocket(host, port, localHost, localPort) }
            }

        override fun createSocket(host: InetAddress, port: Int): Socket =
            if (!isFailoverEnabled) {
                defaultFactory.createSocket(host, port)
            } else {
                connectWithFailover { f ->
                    f.createSocket().apply { connect(InetSocketAddress(host, port), 4_000) }
                }
            }

        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            if (!isFailoverEnabled) {
                defaultFactory.createSocket(address, port, localAddress, localPort)
            } else {
                connectWithFailover { f -> f.createSocket(address, port, localAddress, localPort) }
            }
    }
}
