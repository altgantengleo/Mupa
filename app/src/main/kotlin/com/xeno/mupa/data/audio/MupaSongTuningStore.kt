package com.xeno.mupa.data.audio

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class PerSongAudioTuning(
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val bandGainsDb: List<Float>? = null,
    val subBassDb: Float? = null,
)

/**
 * Mupa v3.8.0 — Simpan setelan kecepatan & EQ khusus per lagu (terinspirasi Mochy v10 SongTuning):
 * Cocok untuk lagu Nightcore/Slowed atau track Phonk tertentu tanpa mengubah profil global.
 */
@Singleton
class MupaSongTuningStore @Inject constructor(
    @ApplicationContext appContext: Context,
) {
    private val prefs = appContext.getSharedPreferences("mupa_song_tuning_v1", Context.MODE_PRIVATE)

    fun get(trackId: String?): PerSongAudioTuning? {
        if (trackId.isNullOrBlank()) return null
        val raw = prefs.getString("t_$trackId", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val spd = obj.optDouble("speed", 1.0).toFloat().coerceIn(0.50f, 2.0f)
            val pitch = obj.optDouble("pitch", 1.0).toFloat().coerceIn(0.75f, 1.25f)
            val bands = obj.optJSONArray("bands")?.let { arr ->
                List(arr.length()) { i -> arr.optDouble(i, 0.0).toFloat() }
            }
            val sub = if (obj.has("sub")) obj.optDouble("sub", 0.0).toFloat() else null
            PerSongAudioTuning(speed = spd, pitch = pitch, bandGainsDb = bands, subBassDb = sub)
        }.getOrNull()
    }

    fun save(trackId: String, tuning: PerSongAudioTuning) {
        val obj = JSONObject().apply {
            put("speed", tuning.speed.toDouble())
            put("pitch", tuning.pitch.toDouble())
            tuning.bandGainsDb?.let { list ->
                put("bands", JSONArray().apply { list.forEach { put(it.toDouble()) } })
            }
            tuning.subBassDb?.let { put("sub", it.toDouble()) }
        }
        prefs.edit().putString("t_$trackId", obj.toString()).apply()
    }

    fun clear(trackId: String?) {
        if (trackId.isNullOrBlank()) return
        prefs.edit().remove("t_$trackId").apply()
    }
}
