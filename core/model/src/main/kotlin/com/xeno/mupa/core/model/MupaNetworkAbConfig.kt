package com.xeno.mupa.core.model

/**
 * Runtime network tuning flags for Mupa V8.2.
 * Retained after Phase 3B dead-layer cleanup (Cronet, custom RAM DNS cache, and Dual-Network
 * failover were deleted after A/B validation showed no win).
 */
object MupaNetworkAbConfig {
    @Volatile var chunkedRangeEnabled: Boolean = true
    @Volatile var overrideStartBufferMs: Int? = null // null = auto (1000 Wi-Fi / 1500 Cellular)

    fun resetDefaults() {
        chunkedRangeEnabled = true
        overrideStartBufferMs = null
    }
}
