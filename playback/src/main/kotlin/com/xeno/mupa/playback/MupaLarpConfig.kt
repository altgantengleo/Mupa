package com.xeno.mupa.playback

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LarpPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val speed: Float,
    val pitch: Float,
    val waveColorArgb: Long,
) {
    SNOWMAN_WAVE(
        id = "snowman",
        label = "Snowman Wave",
        subtitle = "0.92× · Gelombang hijau emerald",
        speed = 0.92f,
        pitch = 0.94f,
        waveColorArgb = 0xFF34D399L,
    ),
    SLOWED_WARM(
        id = "slowed",
        label = "Slowed + Warm",
        subtitle = "0.86× · Lambat & atmosferik",
        speed = 0.86f,
        pitch = 0.90f,
        waveColorArgb = 0xFF60A5FAL,
    ),
    NIGHTCORE(
        id = "nightcore",
        label = "Nightcore",
        subtitle = "1.18× · Cepat & energik",
        speed = 1.18f,
        pitch = 1.14f,
        waveColorArgb = 0xFFF472B6L,
    ),
    WARM_TAPE(
        id = "tape",
        label = "Warm Tape",
        subtitle = "0.97× · Nuansa kaset analog",
        speed = 0.97f,
        pitch = 0.98f,
        waveColorArgb = 0xFFFBBF24L,
    ),
}

/**
 * Konfigurasi live LARP Mode v2.5 (Eksperimental — Terbuka!).
 * Mengubah pitch + speed pemutaran secara real-time dan memicu visual gelombang reaktif di Full Player.
 */
object MupaLarpConfig {
    private const val PREFS_NAME = "mupa_larp_prefs"
    private const val KEY_ENABLED = "larp_enabled"
    private const val KEY_PRESET = "larp_preset"

    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _activePreset = MutableStateFlow(LarpPreset.SNOWMAN_WAVE)
    val activePreset: StateFlow<LarpPreset> = _activePreset.asStateFlow()

    @Volatile
    private var initialized = false

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isEnabled.value = prefs.getBoolean(KEY_ENABLED, false)
        val rawPreset = prefs.getString(KEY_PRESET, null)
        _activePreset.value = LarpPreset.entries.firstOrNull { it.id == rawPreset } ?: LarpPreset.SNOWMAN_WAVE
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        _isEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun setPreset(context: Context, preset: LarpPreset) {
        _activePreset.value = preset
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRESET, preset.id)
            .apply()
    }
}
