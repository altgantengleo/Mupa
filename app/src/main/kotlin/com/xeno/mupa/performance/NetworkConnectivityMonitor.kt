package com.xeno.mupa.performance

import com.xeno.mupa.playback.MupaNetworkStateCoordinator
import com.xeno.mupa.playback.NetworkSnapshot
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thin compatibility wrapper delegating all connectivity state to the single
 * [MupaNetworkStateCoordinator] (zero duplicate ConnectivityManager callbacks).
 */
@Singleton
class NetworkConnectivityMonitor @Inject constructor(
    private val coordinator: MupaNetworkStateCoordinator,
) {
    val snapshot: StateFlow<NetworkSnapshot> = coordinator.snapshot
    val isOnline: StateFlow<Boolean> = coordinator.isOnline
    val isMetered: StateFlow<Boolean> = coordinator.isMetered

    val isWifi: Boolean
        get() = coordinator.isWifi

    val isCellular: Boolean
        get() = coordinator.isCellular

    val networkEpoch: Long
        get() = coordinator.currentEpoch

    fun checkCurrentlyOnline(): Boolean = coordinator.isCurrentlyOnline()
}
