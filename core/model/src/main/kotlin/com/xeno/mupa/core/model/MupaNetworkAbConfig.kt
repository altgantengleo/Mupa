package com.xeno.mupa.core.model

/**
 * Runtime A/B experiment flags for Mupa V8.2 network layer validation.
 * Allows isolating individual layers (Cronet QUIC, custom RAM DNS cache,
 * Dual-Network failover, 1 MB chunked range reader, and start-buffer size)
 * one at a time during benchmarking.
 */
object MupaNetworkAbConfig {
    @Volatile var cronetEnabled: Boolean = false
    @Volatile var customDnsCacheEnabled: Boolean = false
    @Volatile var dualNetworkFailoverEnabled: Boolean = false
    @Volatile var chunkedRangeEnabled: Boolean = true
    @Volatile var overrideStartBufferMs: Int? = null // null = auto (1000 Wi-Fi / 1500 Cellular); 450/1000/1500 for A/B

    fun resetDefaults() {
        cronetEnabled = false
        customDnsCacheEnabled = false
        dualNetworkFailoverEnabled = false
        chunkedRangeEnabled = true
        overrideStartBufferMs = null
    }
}
