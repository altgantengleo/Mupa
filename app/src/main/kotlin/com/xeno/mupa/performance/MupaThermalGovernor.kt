package com.xeno.mupa.performance

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import com.xeno.mupa.core.model.quietly
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mupa v4.4.0 — Thermal & Battery Governor (100% Pure Kotlin, 0 izin tambahan):
 * Memantau `PowerManager.currentThermalStatus` (API 29+) dan mode Hemat Baterai sistem.
 * Saat suhu perangkat >= THERMAL_STATUS_MODERATE atau Power Save aktif, UI otomatis:
 * - Menghentikan ambient GPU drift (`UltraDynamicBackground`)
 * - Menonaktifkan per-line GPU `Modifier.blur()` pada lirik (menjaga hierarki alpha tetap tajam)
 * - Menurunkan laju ticker lirik & melonggarkan kunci 120Hz agar suhu & konsumsi daya langsung turun.
 */
object MupaThermalGovernor {
    private val _isThermalSaverActive = MutableStateFlow(false)
    val isThermalSaverActive: StateFlow<Boolean> = _isThermalSaverActive.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var powerManager: PowerManager? = null

    fun initialize(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext ?: context
        val pm = runCatching { appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()
            ?: return
        powerManager = pm
        initialized = true
        refreshState(pm)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            quietly {
                pm.addThermalStatusListener { status ->
                    val saver = pm.isPowerSaveMode || status >= PowerManager.THERMAL_STATUS_MODERATE
                    _isThermalSaverActive.value = saver
                }
            }
        }

        quietly {
            val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    refreshState(pm)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appCtx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appCtx.registerReceiver(receiver, filter)
            }
        }
    }

    private fun refreshState(pm: PowerManager) {
        val powerSave = runCatching { pm.isPowerSaveMode }.getOrDefault(false)
        val thermalHot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE }.getOrDefault(false)
        } else {
            false
        }
        _isThermalSaverActive.value = powerSave || thermalHot
    }
}
