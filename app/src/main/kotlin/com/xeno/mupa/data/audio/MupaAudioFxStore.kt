package com.xeno.mupa.data.audio

import android.content.Context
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
        runCatching {
            val encoded = encode(config).toString()
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("fx_${profileKey}_json", encoded)
                .apply()
        }
    }

    fun delete(context: Context, profileKey: String) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove("fx_${profileKey}_json")
                .apply()
        }
    }

    internal fun encode(config: MupaAudioFxConfig): JSONObject = JSONObject().apply {
        put("sceneId", config.activeSceneId)
        put(
            "reverb",
            JSONObject().apply {
                val r = config.reverb
                put("enabled", r.enabled)
                put("presetId", r.presetId)
                put("mix", r.mix.toDouble())
                put("roomSize", r.roomSize.toDouble())
                put("damping", r.damping.toDouble())
                put("wet", r.wet.toDouble())
                put("dry", r.dry.toDouble())
                put("width", r.width.toDouble())
                put("preDelayMs", r.preDelayMs.toDouble())
                put("lowCutHz", r.lowCutHz.toDouble())
            },
        )
        put(
            "spatial",
            JSONObject().apply {
                val s = config.spatial
                put("enabled", s.enabled)
                put("mode", s.mode.name)
                put("amount", s.amount.toDouble())
                put("cutoffHz", s.cutoffHz.toDouble())
                put("feedDb", s.feedDb.toDouble())
                put("speakerAngleDeg", s.speakerAngleDeg.toDouble())
                put("hrtfElevationDeg", s.hrtfElevationDeg.toDouble())
            },
        )
        put(
            "eightD",
            JSONObject().apply {
                val d = config.eightD
                put("enabled", d.enabled)
                put("speedHz", d.rotationSpeedHz.toDouble())
                put("depth", d.depth.toDouble())
            },
        )
        put(
            "seatPan",
            JSONObject().apply {
                val p = config.seatPan
                put("enabled", p.enabled)
                put("pan", p.pan.toDouble())
                put("depth", p.depth.toDouble())
            },
        )
        put(
            "loudness",
            JSONObject().apply {
                val l = config.loudness
                put("enabled", l.enabled)
                put("boostDb", l.boostDb.toDouble())
                put("compression", l.compression.toDouble())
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
                mix = rObj.optDouble("mix", def.mix.toDouble()).toFloat().coerceIn(0f, 1f),
                roomSize = rObj.optDouble("roomSize", def.roomSize.toDouble()).toFloat().coerceIn(0f, 1f),
                damping = rObj.optDouble("damping", def.damping.toDouble()).toFloat().coerceIn(0f, 1f),
                wet = rObj.optDouble("wet", def.wet.toDouble()).toFloat().coerceIn(0f, 1f),
                dry = rObj.optDouble("dry", 1.0).toFloat().coerceIn(0f, 1f),
                width = rObj.optDouble("width", def.width.toDouble()).toFloat().coerceIn(0f, 1f),
                preDelayMs = rObj.optDouble("preDelayMs", def.preDelayMs.toDouble()).toFloat().coerceIn(0f, 80f),
                lowCutHz = rObj.optDouble("lowCutHz", def.lowCutHz.toDouble()).toFloat().coerceIn(10f, 600f),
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
                amount = sObj.optDouble("amount", 0.85).toFloat().coerceIn(0f, 1f),
                cutoffHz = sObj.optDouble("cutoffHz", 700.0).toFloat().coerceIn(300f, 1_500f),
                feedDb = sObj.optDouble("feedDb", 4.5).toFloat().coerceIn(1.5f, 12f),
                speakerAngleDeg = sObj.optDouble("speakerAngleDeg", 30.0).toFloat().coerceIn(10f, 75f),
                hrtfElevationDeg = sObj.optDouble("hrtfElevationDeg", 0.0).toFloat().coerceIn(-30f, 45f),
            )
        } else {
            MupaSpatialConfig()
        }

        val dObj = root.optJSONObject("eightD")
        val eightD = if (dObj != null) {
            MupaEightDConfig(
                enabled = dObj.optBoolean("enabled", false),
                rotationSpeedHz = dObj.optDouble("speedHz", 0.14).toFloat().coerceIn(0.05f, 0.50f),
                depth = dObj.optDouble("depth", 0.82).toFloat().coerceIn(0f, 1f),
            )
        } else {
            MupaEightDConfig()
        }

        val pObj = root.optJSONObject("seatPan")
        val seatPan = if (pObj != null) {
            MupaSeatPanConfig(
                enabled = pObj.optBoolean("enabled", false),
                pan = pObj.optDouble("pan", 0.0).toFloat().coerceIn(-1f, 1f),
                depth = pObj.optDouble("depth", 0.0).toFloat().coerceIn(-1f, 1f),
            )
        } else {
            MupaSeatPanConfig()
        }

        val lObj = root.optJSONObject("loudness")
        val loudness = if (lObj != null) {
            MupaLoudnessConfig(
                enabled = lObj.optBoolean("enabled", false),
                boostDb = lObj.optDouble("boostDb", 3.5).toFloat().coerceIn(0f, 12f),
                compression = lObj.optDouble("compression", 0.35).toFloat().coerceIn(0f, 1f),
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
