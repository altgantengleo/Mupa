package com.xeno.mupa.core.model

/**
 * Mupa v6.3.0 Living Audio-Reactive Core — Zero-Allocation Lock-Free 3-Band PCM Telemetry.
 *
 * Ditulis oleh `MupaMixDspProcessor` (audio thread, 50 Hz hop, 0 B GC alloc) dan dibaca di
 * draw-phase oleh `UltraDynamicBackground`, `MupaLiquidGlassEngine`, `MupaPlayerControls`
 * (Organic Wave Seekbar), `MupaPlayerArtworkDecks` (Vinyl stylus beat-glow), dan
 * `MupaLyricsOverlay` (Karaoke vocal-bloom) tanpa izin RECORD_AUDIO & 0 rekomposisi/detik.
 */
object MupaLiveAudioTelemetry {

    private const val STALE_HOLD_NANOS = 240_000_000L // 240 ms hold sebelum fade out
    private const val STALE_ZERO_NANOS = 520_000_000L // 520 ms benar-benar 0f saat jeda/stop

    @Volatile
    private var subBass: Float = 0f

    @Volatile
    private var midVocal: Float = 0f

    @Volatile
    private var trebleAir: Float = 0f

    @Volatile
    private var beatTransient: Float = 0f

    @Volatile
    private var lastUpdateNanos: Long = 0L

    /**
     * Publikasikan energi 3 pita audio + transien beat (0f..1f) secara lock-free.
     */
    fun publish(
        subBassEnergy: Float,
        midVocalEnergy: Float,
        trebleAirEnergy: Float,
        beatEnergy: Float,
        nowNanos: Long = System.nanoTime(),
    ) {
        subBass = subBassEnergy.coerceIn(0f, 1f)
        midVocal = midVocalEnergy.coerceIn(0f, 1f)
        trebleAir = trebleAirEnergy.coerceIn(0f, 1f)
        beatTransient = beatEnergy.coerceIn(0f, 1f)
        lastUpdateNanos = nowNanos
    }

    /**
     * Nolkan seluruh pita saat playback jeda, flush, atau stop.
     */
    fun reset() {
        subBass = 0f
        midVocal = 0f
        trebleAir = 0f
        beatTransient = 0f
        lastUpdateNanos = 0L
    }

    private fun stalenessFactor(nowNanos: Long): Float {
        val last = lastUpdateNanos
        if (last <= 0L) return 0f
        val age = (nowNanos - last).coerceAtLeast(0L)
        if (age <= STALE_HOLD_NANOS) return 1f
        if (age >= STALE_ZERO_NANOS) return 0f
        return 1f - ((age - STALE_HOLD_NANOS).toFloat() / (STALE_ZERO_NANOS - STALE_HOLD_NANOS).toFloat())
    }

    fun currentSubBass(nowNanos: Long = System.nanoTime()): Float = subBass * stalenessFactor(nowNanos)

    fun currentMidVocal(nowNanos: Long = System.nanoTime()): Float = midVocal * stalenessFactor(nowNanos)

    fun currentTrebleAir(nowNanos: Long = System.nanoTime()): Float = trebleAir * stalenessFactor(nowNanos)

    fun currentBeatTransient(nowNanos: Long = System.nanoTime()): Float = beatTransient * stalenessFactor(nowNanos)
}
