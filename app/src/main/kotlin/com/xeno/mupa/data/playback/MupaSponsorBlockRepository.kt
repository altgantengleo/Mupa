package com.xeno.mupa.data.playback

import android.content.Context
import android.util.LruCache
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Konfigurasi ringan SponsorBlock (v5.1.0):
 * - Menyimpan toggle aktif & kategori skip di SharedPreferences dengan pembacaan @Volatile O(1).
 * - Default nonaktif agar lagu dengan intro musik panjang (mis. Hymn for the Weekend) selalu mulai dari 0:00;
 *   pengguna dapat menyalakannya secara opsional di Pengaturan -> Pemutar.
 */
object SponsorBlockConfig {
    private const val PREFS_NAME = "mupa_sponsorblock_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_CATEGORIES = "categories"

    val DEFAULT_CATEGORIES: Set<String> = linkedSetOf(
        "music_offtopic",
        "sponsor",
    )

    @Volatile
    var isEnabled: Boolean = false
        private set

    @Volatile
    var enabledCategories: Set<String> = DEFAULT_CATEGORIES
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isEnabled = prefs.getBoolean(KEY_ENABLED, false)
        enabledCategories = prefs.getStringSet(KEY_CATEGORIES, null)
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_CATEGORIES
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        isEnabled = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun setCategories(context: Context, categories: Set<String>) {
        val safe = categories.ifEmpty { DEFAULT_CATEGORIES }
        enabledCategories = safe
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_CATEGORIES, safe)
            .apply()
    }
}

data class SponsorSegment(
    val uuid: String,
    val category: String,
    val startMs: Long,
    val endMs: Long,
) {
    val labelId: String
        get() = when (category) {
            "music_offtopic" -> "bagian non-musik"
            "sponsor" -> "sponsor"
            "intro" -> "intro"
            "outro" -> "outro"
            "selfpromo" -> "promosi"
            "interaction" -> "ajakan subscribe"
            else -> "segmen"
        }
}

/**
 * Mesin SponsorBlock in-memory super ringan (v5.1.0):
 * - Memakai lookup privasi prefix SHA-256 4 karakter (`/api/skipSegments/<hash4>`) via shared OkHttpClient.
 * - LRU cache 128 lagu di RAM (0 tabel Room tambahan, 0 bloat APK).
 */
@Singleton
class MupaSponsorBlockRepository @Inject constructor(
    baseClient: OkHttpClient,
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(3_000, TimeUnit.MILLISECONDS)
        .readTimeout(4_000, TimeUnit.MILLISECONDS)
        .callTimeout(5_000, TimeUnit.MILLISECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cache = object : LruCache<String, List<SponsorSegment>>(128) {}

    suspend fun fetchSegments(
        videoId: String,
        categories: Set<String> = SponsorBlockConfig.enabledCategories,
    ): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (!SponsorBlockConfig.isEnabled || videoId.length != 11 || categories.isEmpty()) {
            return@withContext emptyList()
        }
        val sortedCats = categories.sorted()
        val cacheKey = "$videoId|${sortedCats.joinToString(",")}"
        cache.get(cacheKey)?.let { return@withContext it }

        val prefix = sha256Prefix4(videoId)
        val catsJson = sortedCats.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
        val url = "https://sponsor.ajay.app/api/skipSegments/$prefix".toHttpUrl().newBuilder()
            .addQueryParameter("categories", catsJson)
            .addQueryParameter("actionTypes", "[\"skip\"]")
            .addQueryParameter("service", "YouTube")
            .build()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "MupaAndroid/5.1.0")
            .get()
            .build()

        val parsed = runSuspendCatching {
            client.newCall(req).awaitResponse().use { resp ->
                if (resp.code == 404) return@use emptyList()
                if (resp.code !in 200..299) return@use null
                parseSegmentsJson(resp.body?.string().orEmpty(), videoId)
            }
        }.getOrNull()

        if (parsed != null) {
            cache.put(cacheKey, parsed)
            parsed
        } else {
            emptyList()
        }
    }

    internal companion object {
        fun sha256Prefix4(videoId: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray(Charsets.UTF_8))
            return buildString(4) {
                append(String.format("%02x", bytes[0]))
                append(String.format("%02x", bytes[1]))
            }
        }

        fun parseSegmentsJson(body: String, targetVideoId: String): List<SponsorSegment> {
            val parser = Json { ignoreUnknownKeys = true; isLenient = true }
            val arr = runCatching { parser.parseToJsonElement(body).jsonArray }.getOrNull() ?: return emptyList()
            val matchedVideo = arr.firstOrNull { el ->
                runCatching { el.jsonObject["videoID"]?.jsonPrimitive?.contentOrNull == targetVideoId }.getOrDefault(false)
            }?.jsonObject ?: return emptyList()

            val segmentsArr = matchedVideo["segments"]?.jsonArray ?: return emptyList()
            return segmentsArr.mapNotNull { segEl ->
                val segObj = runCatching { segEl.jsonObject }.getOrNull() ?: return@mapNotNull null
                val bounds = segObj["segment"]?.jsonArray ?: return@mapNotNull null
                if (bounds.size < 2) return@mapNotNull null
                val startSec = bounds[0].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                val endSec = bounds[1].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                val startMs = (startSec * 1_000.0).toLong().coerceAtLeast(0L)
                val endMs = (endSec * 1_000.0).toLong()
                if (endMs - startMs < 1_000L) return@mapNotNull null
                SponsorSegment(
                    uuid = segObj["UUID"]?.jsonPrimitive?.contentOrNull ?: "${startMs}_${endMs}",
                    category = segObj["category"]?.jsonPrimitive?.contentOrNull ?: "music_offtopic",
                    startMs = startMs,
                    endMs = endMs,
                )
            }.sortedBy { it.startMs }
        }

        /**
         * Mencari segmen aktif yang harus dilewati pada posisi pemutaran [positionMs].
         * Hanya memicu jika posisi masih >= 500ms sebelum akhir segmen & belum pernah dilewati di lagu ini.
         */
        fun findActiveSkipSegment(
            segments: List<SponsorSegment>,
            positionMs: Long,
            alreadySkippedUuids: Set<String>,
        ): SponsorSegment? = segments.firstOrNull { seg ->
            seg.uuid !in alreadySkippedUuids &&
                positionMs >= seg.startMs &&
                positionMs < (seg.endMs - 500L)
        }
    }
}
