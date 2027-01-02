package com.xeno.mupa.data.audio

import android.content.Context
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaEightDConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.playback.fx.MupaLoudnessConfig
import com.xeno.mupa.playback.fx.MupaReverbConfig
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.playback.fx.MupaSeatPanConfig
import com.xeno.mupa.playback.fx.MupaSpatialConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import org.json.JSONObject

/**
 * Penyimpanan ringan konfigurasi MupaAudioFxChain per perangkat output (speaker / bluetooth / wired).
 * Tanpa dependensi ekstra (SharedPreferences + org.json).
 */
internal object MupaAudioFxStore {
    private const val PREFS_NAME = "mupa_audio_prefs"

    fun hasSaved(context: Context, profileKey: String): Boolean = runCatching {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .contains("fx_${profileKey}_json")
    }.getOrDefault(false)

    fun load(context: Context, profileKey: String): MupaAudioFxConfig = runCatching {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("fx_${profileKey}_json", null) ?: return@runCatching MupaAudioFxConfig()
        decode(JSONObject(raw))
    }.getOrDefault(MupaAudioFxConfig())

    fun save(context: Context, profileKey: String, config: MupaAudioFxConfig) {
        quietly {
            val encoded = encode(config).toString()
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("fx_${profileKey}_json", encoded)
                .apply()
        }
    }

    fun delete(context: Context, profileKey: String) {
        quietly {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove("fx_${profileKey}_json")
                .apply()
        }
    }

    private fun Float.safeDouble(default: Double, min: Double, max: Double): Double =
        (if (isFinite()) toDouble() else default).coerceIn(min, max)

    private fun JSONObject.safeFloat(key: String, default: Float, min: Float, max: Float): Float {
        val raw = optDouble(key, default.toDouble())
        return (if (raw.isFinite()) raw.toFloat() else default).coerceIn(min, max)
    }

    internal fun encode(config: MupaAudioFxConfig): JSONObject = JSONObject().apply {
        put("sceneId", config.activeSceneId)
        put(
            "reverb",
            JSONObject().apply {
                val r = config.reverb
                put("enabled", r.enabled)
                put("presetId", r.presetId)
                put("mix", r.mix.safeDouble(MupaReverbPreset.ROOM.mix.toDouble(), 0.0, 1.0))
                put("roomSize", r.roomSize.safeDouble(MupaReverbPreset.ROOM.roomSize.toDouble(), 0.0, 1.0))
                put("damping", r.damping.safeDouble(MupaReverbPreset.ROOM.damping.toDouble(), 0.0, 1.0))
                put("wet", r.wet.safeDouble(MupaReverbPreset.ROOM.wet.toDouble(), 0.0, 1.0))
                put("dry", r.dry.safeDouble(1.0, 0.0, 1.0))
                put("width", r.width.safeDouble(MupaReverbPreset.ROOM.width.toDouble(), 0.0, 1.0))
                put("preDelayMs", r.preDelayMs.safeDouble(MupaReverbPreset.ROOM.preDelayMs.toDouble(), 0.0, 80.0))
                put("lowCutHz", r.lowCutHz.safeDouble(MupaReverbPreset.ROOM.lowCutHz.toDouble(), 10.0, 600.0))
            },
        )
        put(
            "spatial",
            JSONObject().apply {
                val s = config.spatial
                put("enabled", s.enabled)
                put("mode", s.mode.name)
                put("amount", s.amount.safeDouble(0.85, 0.0, 1.0))
                put("cutoffHz", s.cutoffHz.safeDouble(700.0, 300.0, 1_500.0))
                put("feedDb", s.feedDb.safeDouble(4.5, 1.5, 12.0))
                put("speakerAngleDeg", s.speakerAngleDeg.safeDouble(30.0, 10.0, 75.0))
                put("hrtfElevationDeg", s.hrtfElevationDeg.safeDouble(0.0, -30.0, 45.0))
            },
        )
        put(
            "eightD",
            JSONObject().apply {
                val d = config.eightD
                put("enabled", d.enabled)
                put("speedHz", d.rotationSpeedHz.safeDouble(0.14, 0.05, 0.50))
                put("depth", d.depth.safeDouble(0.82, 0.0, 1.0))
            },
        )
        put(
            "seatPan",
            JSONObject().apply {
                val p = config.seatPan
                put("enabled", p.enabled)
                put("pan", p.pan.safeDouble(0.0, -1.0, 1.0))
                put("depth", p.depth.safeDouble(0.0, -1.0, 1.0))
            },
        )
        put(
            "loudness",
            JSONObject().apply {
                val l = config.loudness
                put("enabled", l.enabled)
                put("boostDb", l.boostDb.safeDouble(3.5, 0.0, 12.0))
                put("compression", l.compression.safeDouble(0.35, 0.0, 1.0))
                put("limiterEnabled", l.limiterEnabled)
            },
        )
    }

    internal fun decode(root: JSONObject): MupaAudioFxConfig {
        val sceneId = root.optString("sceneId", MupaFxScenePreset.OFF.id)
        val rObj = root.optJSONObject("reverb")
        val reverb = if (rObj != null) {
            val def = MupaReverbPreset.ROOM
            MupaReverbConfig(
                enabled = rObj.optBoolean("enabled", false),
                presetId = rObj.optString("presetId", def.id),
                mix = rObj.safeFloat("mix", def.mix, 0f, 1f),
                roomSize = rObj.safeFloat("roomSize", def.roomSize, 0f, 1f),
                damping = rObj.safeFloat("damping", def.damping, 0f, 1f),
                wet = rObj.safeFloat("wet", def.wet, 0f, 1f),
                dry = rObj.safeFloat("dry", 1f, 0f, 1f),
                width = rObj.safeFloat("width", def.width, 0f, 1f),
                preDelayMs = rObj.safeFloat("preDelayMs", def.preDelayMs, 0f, 80f),
                lowCutHz = rObj.safeFloat("lowCutHz", def.lowCutHz, 10f, 600f),
            )
        } else {
            MupaReverbConfig()
        }

        val sObj = root.optJSONObject("spatial")
        val spatial = if (sObj != null) {
            val modeName = sObj.optString("mode", MupaSpatialMode.CROSSFEED.name)
            val mode = MupaSpatialMode.entries.firstOrNull { it.name == modeName } ?: MupaSpatialMode.CROSSFEED
            MupaSpatialConfig(
                enabled = sObj.optBoolean("enabled", false),
                mode = mode,
                amount = sObj.safeFloat("amount", 0.85f, 0f, 1f),
                cutoffHz = sObj.safeFloat("cutoffHz", 700f, 300f, 1_500f),
                feedDb = sObj.safeFloat("feedDb", 4.5f, 1.5f, 12f),
                speakerAngleDeg = sObj.safeFloat("speakerAngleDeg", 30f, 10f, 75f),
                hrtfElevationDeg = sObj.safeFloat("hrtfElevationDeg", 0f, -30f, 45f),
            )
        } else {
            MupaSpatialConfig()
        }

        val dObj = root.optJSONObject("eightD")
        val eightD = if (dObj != null) {
            MupaEightDConfig(
                enabled = dObj.optBoolean("enabled", false),
                rotationSpeedHz = dObj.safeFloat("speedHz", 0.14f, 0.05f, 0.50f),
                depth = dObj.safeFloat("depth", 0.82f, 0f, 1f),
            )
        } else {
            MupaEightDConfig()
        }

        val pObj = root.optJSONObject("seatPan")
        val seatPan = if (pObj != null) {
            MupaSeatPanConfig(
                enabled = pObj.optBoolean("enabled", false),
                pan = pObj.safeFloat("pan", 0f, -1f, 1f),
                depth = pObj.safeFloat("depth", 0f, -1f, 1f),
            )
        } else {
            MupaSeatPanConfig()
        }

        val lObj = root.optJSONObject("loudness")
        val loudness = if (lObj != null) {
            MupaLoudnessConfig(
                enabled = lObj.optBoolean("enabled", false),
                boostDb = lObj.safeFloat("boostDb", 3.5f, 0f, 12f),
                compression = lObj.safeFloat("compression", 0.35f, 0f, 1f),
                limiterEnabled = lObj.optBoolean("limiterEnabled", true),
            )
        } else {
            MupaLoudnessConfig()
        }

        return MupaAudioFxConfig(
            reverb = reverb,
            spatial = spatial,
            eightD = eightD,
            seatPan = seatPan,
            loudness = loudness,
            activeSceneId = sceneId,
        )
    }
}
