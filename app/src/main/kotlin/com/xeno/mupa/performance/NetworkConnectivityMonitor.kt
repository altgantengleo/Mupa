package com.xeno.mupa.performance

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pemantau koneksi internet real-time lintas aplikasi (v2.8 Instant Offline Detection):
 * - Langsung mendeteksi internet mati (<50ms) saat network aktif hilang/tak tervalidasi
 *   tanpa tertipu stale `activeNetwork` di HyperOS, sambil re-verifikasi singkat 350ms untuk handover Wi-Fi <-> 4G.
 */
@Singleton
class NetworkConnectivityMonitor @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val recheckRunnable = Runnable {
        _isOnline.value = checkCurrentlyOnline()
    }

    init {
        registerCallback()
    }

    fun checkCurrentlyOnline(): Boolean {
        val cm = connectivityManager ?: return true
        val net = cm.activeNetwork
        if (net != null) {
            val caps = cm.getNetworkCapabilities(net)
            if (caps != null &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            ) {
                return true
            }
        }
        return MupaDualNetworkEngine.isCellularWarm
    }

    private fun registerCallback() {
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val caps = cm.getNetworkCapabilities(network)
                        val valid = caps != null &&
                            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        if (valid) {
                            mainHandler.removeCallbacks(recheckRunnable)
                            _isOnline.value = true
                        }
                    }

                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        val valid = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        if (valid) {
                            mainHandler.removeCallbacks(recheckRunnable)
                            _isOnline.value = true
                        } else if (cm.activeNetwork == null || cm.activeNetwork == network) {
                            _isOnline.value = MupaDualNetworkEngine.isCellularWarm
                            mainHandler.removeCallbacks(recheckRunnable)
                            mainHandler.postDelayed(recheckRunnable, 350L)
                        }
                    }

                    override fun onLost(network: Network) {
                        // Di HyperOS/Android, cm.activeNetwork kadang masih menunjuk `network` yang baru saja hilang -> langsung offline!
                        val activeNow = cm.activeNetwork
                        if (activeNow == null || activeNow == network) {
                            _isOnline.value = MupaDualNetworkEngine.isCellularWarm
                        } else {
                            _isOnline.value = checkCurrentlyOnline()
                        }
                        mainHandler.removeCallbacks(recheckRunnable)
                        mainHandler.postDelayed(recheckRunnable, 350L)
                    }

                    override fun onUnavailable() {
                        mainHandler.removeCallbacks(recheckRunnable)
                        _isOnline.value = false
                    }
                },
            )
        }
    }
}
