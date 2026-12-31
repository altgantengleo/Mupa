package com.xeno.mupa.playback.fx

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/**
 * Model konfigurasi & preset Pure Kotlin untuk Mupa Audio FX Chain (v7.3.0).
 * Seluruh pemrosesan berjalan dalam 32-bit Float internal dan otomatis zero-copy bypass saat nonaktif.
 *
 * Sebagian diadaptasi dari Mochy Music (GPL-3.0), (C) realidkroo dan kontributor Mochy Music:
 * https://github.com/realidkroo/mochy-music (lihat NOTICE).
 */
enum class MupaReverbPreset(
    val id: String,
    val label: String,
    val mix: Float,
    val roomSize: Float,
    val damping: Float,
    val wet: Float,
    val width: Float,
    val preDelayMs: Float,
    val lowCutHz: Float,
) {
    ROOM("room", "Room", 0.42f, 0.52f, 0.45f, 0.55f, 1.0f, 12f, 180f),
    STUDIO("studio", "Studio", 0.34f, 0.30f, 0.65f, 0.45f, 0.85f, 5f, 250f),
    BATHROOM("bathroom", "Bathroom", 0.48f, 0.42f, 0.08f, 0.68f, 0.65f, 2f, 130f),
    PLATE("plate", "Plate", 0.44f, 0.64f, 0.12f, 0.56f, 1.0f, 0f, 300f),
    HALL("hall", "Hall", 0.48f, 0.78f, 0.35f, 0.62f, 1.0f, 25f, 160f),
    CATHEDRAL("cathedral", "Cathedral", 0.54f, 0.94f, 0.22f, 0.72f, 1.0f, 40f, 130f),
    STADIUM("stadium", "Stadium", 0.58f, 0.89f, 0.50f, 0.65f, 1.0f, 58f, 200f),
    DREAMY("dreamy", "Dreamy", 0.62f, 0.92f, 0.58f, 0.82f, 1.0f, 30f, 220f),
}

enum class MupaSpatialMode(val label: String) {
    CROSSFEED("Crossfeed"),
    VIRTUAL_SPEAKERS("Virtual Speakers"),
    HRTF("HRTF 3D"),
    MONO("Mono"),
}

data class MupaReverbConfig(
    val enabled: Boolean = false,
    val presetId: String = MupaReverbPreset.ROOM.id,
    val mix: Float = MupaReverbPreset.ROOM.mix,
    val roomSize: Float = MupaReverbPreset.ROOM.roomSize,
    val damping: Float = MupaReverbPreset.ROOM.damping,
    val wet: Float = MupaReverbPreset.ROOM.wet,
    val dry: Float = 1.0f,
    val width: Float = MupaReverbPreset.ROOM.width,
    val preDelayMs: Float = MupaReverbPreset.ROOM.preDelayMs,
    val lowCutHz: Float = MupaReverbPreset.ROOM.lowCutHz,
) {
    fun withPreset(preset: MupaReverbPreset): MupaReverbConfig = copy(
        enabled = true,
        presetId = preset.id,
        mix = preset.mix,
        roomSize = preset.roomSize,
        damping = preset.damping,
        wet = preset.wet,
        dry = 1.0f,
        width = preset.width,
        preDelayMs = preset.preDelayMs,
        lowCutHz = preset.lowCutHz,
    )
}

data class MupaSpatialConfig(
    val enabled: Boolean = false,
    val mode: MupaSpatialMode = MupaSpatialMode.CROSSFEED,
    val amount: Float = 0.85f,
    val cutoffHz: Float = 700f,
    val feedDb: Float = 4.5f,
    val speakerAngleDeg: Float = 30f,
    val hrtfElevationDeg: Float = 0f,
)

data class MupaEightDConfig(
    val enabled: Boolean = false,
    val rotationSpeedHz: Float = 0.14f,
    val depth: Float = 0.82f,
)

data class MupaSeatPanConfig(
    val enabled: Boolean = false,
    /** -1f = kiri penuh, 0f = tengah, +1f = kanan penuh. */
    val pan: Float = 0f,
    /** -1f = jauh/hangat, 0f = normal, +1f = dekat panggung. */
    val depth: Float = 0f,
)

data class MupaLoudnessConfig(
    val enabled: Boolean = false,
    val boostDb: Float = 3.5f,
    val compression: Float = 0.35f,
    val limiterEnabled: Boolean = true,
)

data class MupaAudioFxConfig(
    val reverb: MupaReverbConfig = MupaReverbConfig(),
    val spatial: MupaSpatialConfig = MupaSpatialConfig(),
    val eightD: MupaEightDConfig = MupaEightDConfig(),
    val seatPan: MupaSeatPanConfig = MupaSeatPanConfig(),
    val loudness: MupaLoudnessConfig = MupaLoudnessConfig(),
    val activeSceneId: String = MupaFxScenePreset.OFF.id,
) {
    val hasAnyEffectEnabled: Boolean
        get() = reverb.enabled ||
            spatial.enabled ||
            eightD.enabled ||
            seatPan.enabled ||
            loudness.enabled

    val activeEffectCount: Int
        get() = listOf(
            reverb.enabled,
            spatial.enabled,
            eightD.enabled,
            seatPan.enabled,
            loudness.enabled,
        ).count { it }

    fun activeStageLabels(): List<String> = buildList {
        if (spatial.enabled) add(spatial.mode.label)
        if (reverb.enabled) {
            val presetLabel = MupaReverbPreset.entries.firstOrNull { it.id == reverb.presetId }?.label ?: "Custom"
            add("Reverb $presetLabel")
        }
        if (eightD.enabled) add("8D Orbit")
        if (seatPan.enabled) add("Seat Pan")
        if (loudness.enabled) add("Loudness & Limiter")
    }
}

/**
 * Scene Preset 1-tap — `SLOWED_REVERB` memadukan kecepatan playback 0.85x + Reverb Dreamy
 * agar lirik YouLyPlus tetap 100% sinkron pada semua lagu tanpa perlu mencari video Slowed.
 */
enum class MupaFxScenePreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val suggestedSpeed: Float?,
) {
    OFF("off", "Mati", "Pure bypass 0% CPU", 1.0f),
    SLOWED_REVERB("slowed_reverb", "Slowed + Reverb", "0.85× · Dreamy · sinkron lirik", 0.85f),
    STUDIO_WARM("studio_warm", "Studio Warm", "Reverb Studio halus + limiter", 1.0f),
    HEADPHONE_AIR("headphone_air", "Headphone Air", "Crossfeed BS2B + ruang lega", 1.0f),
    LATE_NIGHT("late_night", "Late Night", "Kompresor rata + volume nyaman", 1.0f),
    EIGHT_D_ORBIT("eight_d", "8D Orbit", "Putar 360° + Hall lembut", 1.0f),
    ;

    fun applyTo(base: MupaAudioFxConfig): MupaAudioFxConfig = when (this) {
        OFF -> MupaAudioFxConfig(activeSceneId = id)
        SLOWED_REVERB -> MupaAudioFxConfig(
            reverb = MupaReverbConfig().withPreset(MupaReverbPreset.DREAMY),
            spatial = MupaSpatialConfig(enabled = false),
            loudness = MupaLoudnessConfig(enabled = true, boostDb = 1.5f, compression = 0.22f, limiterEnabled = true),
            activeSceneId = id,
        )
        STUDIO_WARM -> MupaAudioFxConfig(
            reverb = MupaReverbConfig().withPreset(MupaReverbPreset.STUDIO).copy(mix = 0.28f),
            loudness = MupaLoudnessConfig(enabled = true, boostDb = 2.0f, compression = 0.20f, limiterEnabled = true),
            activeSceneId = id,
        )
        HEADPHONE_AIR -> MupaAudioFxConfig(
            spatial = MupaSpatialConfig(enabled = true, mode = MupaSpatialMode.CROSSFEED, amount = 0.90f, cutoffHz = 700f, feedDb = 4.5f),
            reverb = MupaReverbConfig().withPreset(MupaReverbPreset.ROOM).copy(mix = 0.16f, preDelayMs = 10f),
            loudness = MupaLoudnessConfig(enabled = false, limiterEnabled = true),
            activeSceneId = id,
        )
        LATE_NIGHT -> MupaAudioFxConfig(
            loudness = MupaLoudnessConfig(enabled = true, boostDb = 4.5f, compression = 0.62f, limiterEnabled = true),
            spatial = base.spatial.copy(enabled = base.spatial.enabled),
            activeSceneId = id,
        )
        EIGHT_D_ORBIT -> MupaAudioFxConfig(
            eightD = MupaEightDConfig(enabled = true, rotationSpeedHz = 0.12f, depth = 0.85f),
            reverb = MupaReverbConfig().withPreset(MupaReverbPreset.HALL).copy(mix = 0.30f),
            loudness = MupaLoudnessConfig(enabled = false, limiterEnabled = true),
            activeSceneId = id,
        )
    }
}

data class MupaSignalPathSnapshot(
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val isFloatInput: Boolean = false,
    val bypassActive: Boolean = true,
    val peakDbfs: Float = -96f,
    val gainReductionDb: Float = 0f,
    val clipCount: Int = 0,
    val activeStages: List<String> = emptyList(),
)

/**
 * Telemetri jalur sinyal zero-allocation (0-GC).
 * Diperbarui hanya saat FX chain memproses audio, dan dibaca UI hanya saat layar Audio Lab / Signal Path dibuka.
 */
object MupaSignalPathTelemetry {
    @Volatile var sampleRateHz: Int = 0
    @Volatile var channelCount: Int = 0
    @Volatile var isFloatInput: Boolean = false
    @Volatile var bypassActive: Boolean = true
    @Volatile private var peakBits: Int = java.lang.Float.floatToRawIntBits(0f)
    @Volatile private var grBits: Int = java.lang.Float.floatToRawIntBits(0f)
    @Volatile private var activeStageNames: List<String> = emptyList()
    private val clips = AtomicInteger(0)
    private val lastUpdatedMs = AtomicLong(0L)

    fun recordIdle(sampleRate: Int, channels: Int, floatInput: Boolean) {
        sampleRateHz = sampleRate
        channelCount = channels
        isFloatInput = floatInput
        bypassActive = true
        peakBits = java.lang.Float.floatToRawIntBits(0f)
        grBits = java.lang.Float.floatToRawIntBits(0f)
        activeStageNames = emptyList()
    }

    fun recordActiveBlock(
        sampleRate: Int,
        channels: Int,
        floatInput: Boolean,
        blockPeakLinear: Float,
        gainReductionLinear: Float,
        clippedSamples: Int,
        stages: List<String>,
        nowMs: Long,
    ) {
        sampleRateHz = sampleRate
        channelCount = channels
        isFloatInput = floatInput
        bypassActive = false
        val prevPeak = java.lang.Float.intBitsToFloat(peakBits)
        // Hold peak singkat dengan peluruhan halus agar meter terlihat hidup namun tenang
        val decayedPeak = max(abs(blockPeakLinear), prevPeak * 0.86f)
        peakBits = java.lang.Float.floatToRawIntBits(decayedPeak)
        val grDb = if (gainReductionLinear < 0.999f) {
            (-20.0 * log10(gainReductionLinear.coerceIn(0.05f, 1f).toDouble())).toFloat()
        } else {
            0f
        }
        val prevGr = java.lang.Float.intBitsToFloat(grBits)
        grBits = java.lang.Float.floatToRawIntBits(max(grDb, prevGr * 0.85f))
        if (clippedSamples > 0) clips.addAndGet(clippedSamples)
        activeStageNames = stages
        lastUpdatedMs.set(nowMs)
    }

    fun resetClipCounter() {
        clips.set(0)
    }

    fun snapshot(): MupaSignalPathSnapshot {
        val peak = java.lang.Float.intBitsToFloat(peakBits)
        val peakDb = if (peak > 1e-5f) {
            (20.0 * log10(peak.toDouble())).toFloat().coerceIn(-96f, 6f)
        } else {
            -96f
        }
        return MupaSignalPathSnapshot(
            sampleRateHz = sampleRateHz,
            channelCount = channelCount,
            isFloatInput = isFloatInput,
            bypassActive = bypassActive,
            peakDbfs = peakDb,
            gainReductionDb = java.lang.Float.intBitsToFloat(grBits),
            clipCount = clips.get(),
            activeStages = activeStageNames,
        )
    }
}
