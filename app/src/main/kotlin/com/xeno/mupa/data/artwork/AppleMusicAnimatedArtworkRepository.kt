package com.xeno.mupa.data.artwork

import android.content.Context
import android.util.LruCache
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Konfigurasi Apple Music Animated Artwork (v5.1.0):
 * - Default ON (otomatis nonaktif saat Mode Hemat Data, Mode Performa, atau Thermal Saver aktif).
 */
object AnimatedArtworkConfig {
    private const val PREFS_NAME = "mupa_animated_artwork_prefs"
    private const val KEY_ENABLED = "enabled"

    @Volatile
    var isEnabled: Boolean = true
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isEnabled = prefs.getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        isEnabled = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}

data class AnimatedArtworkUrls(
    val squareHlsUrl: String? = null,
    val tallHlsUrl: String? = null,
) {
    fun bestFor(isFullBleedPortrait: Boolean): String? =
        if (isFullBleedPortrait) tallHlsUrl ?: squareHlsUrl else squareHlsUrl ?: tallHlsUrl

    val isEmpty: Boolean get() = squareHlsUrl.isNullOrBlank() && tallHlsUrl.isNullOrBlank()
}

/**
 * Resolver Apple Music Animated Artwork tanpa login (v5.1.0):
 * 1. Cari album resmi di iTunes Search API (gratis, cepat) -> ambil `collectionViewUrl` / `collectionId`.
 * 2. Ambil halaman web publik Apple Music album -> ekstrak URL HLS `mvod.itunes.apple.com`
 *    (`motionDetailSquare` & `motionDetailTall`) langsung dari data SSR halaman (0 API key, 0 login).
 * 3. Cache LRU 96 lagu (termasuk negative cache) agar lagu yang sama tidak pernah menembak jaringan ulang.
 */
@Singleton
class AppleMusicAnimatedArtworkRepository @Inject constructor(
    baseClient: OkHttpClient,
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(4_000, TimeUnit.MILLISECONDS)
        .readTimeout(6_000, TimeUnit.MILLISECONDS)
        .callTimeout(8_000, TimeUnit.MILLISECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cache = object : LruCache<String, AnimatedArtworkUrls>(96) {}

    suspend fun resolveAnimatedArtwork(
        title: String,
        artistName: String,
        albumTitle: String? = null,
    ): AnimatedArtworkUrls? = withContext(Dispatchers.IO) {
        if (!AnimatedArtworkConfig.isEnabled || MupaHyperEngineConfig.effectiveDataSaverEnabled) {
            return@withContext null
        }
        val cleanTitle = TrackDisplayRules.cleanTitleForLyrics(title)
        val cleanArtist = artistName
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*[•·|].*$"""), "")
            .trim()
        if (cleanTitle.isBlank()) return@withContext null

        val key = "${cleanTitle.lowercase()}|${cleanArtist.lowercase()}"
        cache.get(key)?.let { cached -> return@withContext cached.takeUnless { it.isEmpty } }

        val albumUrl = findAppleAlbumUrl(cleanTitle, cleanArtist, albumTitle)
            ?: run {
                cache.put(key, AnimatedArtworkUrls())
                return@withContext null
            }

        val resolved = fetchMotionUrlsFromAlbumPage(albumUrl) ?: AnimatedArtworkUrls()
        cache.put(key, resolved)
        resolved.takeUnless { it.isEmpty }
    }

    private suspend fun findAppleAlbumUrl(title: String, artist: String, albumTitle: String?): String? {
        val term = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        val encoded = URLEncoder.encode(term, "UTF-8")
        val req = Request.Builder()
            .url("https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=5")
            .header("User-Agent", WEB_UA)
            .get()
            .build()

        return runSuspendCatching {
            client.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return@use null
                val normTitle = title.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
                val normArtist = artist.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
                val normAlbum = albumTitle?.lowercase()?.replace(Regex("""[^\p{L}\p{N}]"""), "").orEmpty()

                val best = results.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                    .maxByOrNull { obj ->
                        val t = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            .lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
                        val a = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            .lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
                        val al = obj["collectionName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            .lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
                        var score = 0
                        if (t == normTitle) score += 50 else if (normTitle.isNotEmpty() && (t.contains(normTitle) || normTitle.contains(t))) score += 28
                        if (normArtist.isNotEmpty() && (a.contains(normArtist) || normArtist.contains(a))) score += 35
                        if (normAlbum.isNotEmpty() && (al.contains(normAlbum) || normAlbum.contains(al))) score += 15
                        score
                    } ?: return@use null

                val colId = best["collectionId"]?.jsonPrimitive?.longOrNull
                val colUrl = best["collectionViewUrl"]?.jsonPrimitive?.contentOrNull
                    ?.substringBefore('?')
                when {
                    !colUrl.isNullOrBlank() && colUrl.contains("music.apple.com") -> colUrl
                    colId != null -> "https://music.apple.com/us/album/_/$colId"
                    else -> null
                }
            }
        }.getOrNull()
    }

    private suspend fun fetchMotionUrlsFromAlbumPage(albumUrl: String): AnimatedArtworkUrls? {
        val req = Request.Builder()
            .url(albumUrl)
            .header("User-Agent", WEB_UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        return runSuspendCatching {
            client.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use null
                val html = resp.body?.string().orEmpty()
                extractMotionUrlsFromHtml(html)
            }
        }.getOrNull()
    }

    internal companion object {
        private const val WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val TALL_REGEX = Regex(
            """"(?:motionDetailTall|editorialVideoTall|motionTallVideo3x4)"\s*:\s*\{[^{}]*?"video"\s*:\s*"(https?:\\?/\\?/[^"]+?\.m3u8[^"]*?)"""",
        )
        private val SQUARE_REGEX = Regex(
            """"(?:motionDetailSquare|motionSquareVideo1x1|editorialVideoSquare)"\s*:\s*\{[^{}]*?"video"\s*:\s*"(https?:\\?/\\?/[^"]+?\.m3u8[^"]*?)"""",
        )
        private val GENERIC_MVOD_REGEX = Regex(
            """(https?:\\?/\\?/mvod\.itunes\.apple\.com\\?/[^"'\s<>]+?\.m3u8)""",
        )

        fun extractMotionUrlsFromHtml(html: String): AnimatedArtworkUrls? {
            if (html.isBlank()) return null
            val tall = TALL_REGEX.find(html)?.groupValues?.getOrNull(1)?.replace("\\/", "/")
            val square = SQUARE_REGEX.find(html)?.groupValues?.getOrNull(1)?.replace("\\/", "/")
            if (!tall.isNullOrBlank() || !square.isNullOrBlank()) {
                return AnimatedArtworkUrls(squareHlsUrl = square, tallHlsUrl = tall)
            }
            val generic = GENERIC_MVOD_REGEX.find(html)?.groupValues?.getOrNull(1)?.replace("\\/", "/")
            return if (!generic.isNullOrBlank()) {
                AnimatedArtworkUrls(squareHlsUrl = generic, tallHlsUrl = generic)
            } else {
                null
            }
        }
    }
}
