package com.xeno.mupa.data.lyrics

import android.util.Base64
import android.util.LruCache
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Penyedia lirik khusus Jepang / Anime / Vocaloid / CJK (v3.5):
 * 1. Membersihkan tag pengganggu (TV Size, From THE FIRST TAKE, Official MV, feat., Romanized).
 * 2. Native JP Alias Bridge via iTunes Japan (`country=jp`): menerjemahkan judul/artis Romaji atau Inggris
 *    ke Kanji/Kana asli (mis. "Yoru ni Kakeru" -> "夜に駆ける", "Kenshi Yonezu" -> "米津玄師").
 * 3. Mencari lirik tersinkronisasi dari Kugou Music API (sangat kuat untuk J-Pop/Anime/Mandopop/K-Pop)
 *    serta fallback LRCLIB menggunakan judul Kanji/Kana asli.
 */
@Singleton
class KugouAndJapanLyricsProvider @Inject constructor(
    baseClient: OkHttpClient,
) : LyricsProvider {

    override val providerId: String = PROVIDER_ID
    override val providerLabel: String = "Kugou · JP/Asia"
    override val priority: Int = 28

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(5_000, TimeUnit.MILLISECONDS)
        .readTimeout(6_500, TimeUnit.MILLISECONDS)
        .callTimeout(8_000, TimeUnit.MILLISECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jpAliasCache = object : LruCache<String, Pair<String, String>>(64) {}

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val cleanTitle = cleanJapaneseTitle(request.title)
        val cleanArtist = cleanJapaneseArtist(request.artistName)
        if (cleanTitle.isBlank()) {
            return@withContext Result.failure(StreamingError.Unavailable("Judul kosong"))
        }

        // 1. Cari alias Kanji/Kana asli lewat iTunes Japan (cepat & gratis)
        val nativeAlias = resolveJapaneseNativeAlias(cleanTitle, cleanArtist)

        val candidateQueries = buildList {
            if (nativeAlias != null) {
                add(nativeAlias)
            }
            add(cleanTitle to cleanArtist)
        }.distinctBy { "${it.first.lowercase()}|${it.second.lowercase()}" }

        // 2. Coba Kugou Lyrics API (sangat akurat untuk J-Pop, Anime, Vocaloid, Mandopop, K-Pop)
        for ((qTitle, qArtist) in candidateQueries) {
            val kugouDoc = fetchFromKugou(qTitle, qArtist, request.durationMs)
            if (kugouDoc != null) {
                return@withContext Result.success(kugouDoc)
            }
        }

        // 3. Jika berhasil dapat alias Kanji/Kana yang berbeda dari judul asli, coba LRCLIB dengan judul Kanji/Kana!
        if (nativeAlias != null &&
            (!nativeAlias.first.equals(cleanTitle, ignoreCase = true) ||
                !nativeAlias.second.equals(cleanArtist, ignoreCase = true))
        ) {
            val jpLrcLib = fetchFromLrcLibWithAlias(nativeAlias.first, nativeAlias.second, request.durationMs)
            if (jpLrcLib != null) {
                return@withContext Result.success(jpLrcLib)
            }
        }

        Result.failure(StreamingError.Unavailable("Lirik JP/Kugou tidak ditemukan"))
    }

    private fun resolveJapaneseNativeAlias(title: String, artist: String): Pair<String, String>? {
        val cacheKey = "${title.lowercase()}|${artist.lowercase()}"
        jpAliasCache.get(cacheKey)?.let { return it }

        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null

        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://itunes.apple.com/search?term=$encoded&country=jp&media=music&entity=song&limit=3")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return@use null
                val best = results.firstOrNull()?.jsonObject ?: return@use null
                val jpTitle = cleanJapaneseTitle(best["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty())
                val jpArtist = cleanJapaneseArtist(best["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty())
                if (jpTitle.isNotBlank()) {
                    val pair = jpTitle to jpArtist.ifBlank { artist }
                    jpAliasCache.put(cacheKey, pair)
                    pair
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun fetchFromKugou(
        title: String,
        artist: String,
        durationMs: Long,
    ): LyricsDocument? = runCatching {
        val keyword = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ")
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val durParam = if (durationMs > 0L) "&duration=$durationMs" else ""
        val searchUrl = "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=$encoded$durParam"
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val (candId, accessKey) = client.newCall(searchReq).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val candidates = json.parseToJsonElement(body).jsonObject["candidates"]?.jsonArray ?: return@use null
            val picked = if (durationMs > 0L) {
                candidates.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                    .minByOrNull { cand ->
                        val candDur = cand["duration"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: durationMs
                        kotlin.math.abs(candDur - durationMs)
                    }
            } else {
                candidates.firstOrNull()?.jsonObject
            } ?: return@use null
            val id = picked["id"]?.jsonPrimitive?.contentOrNull ?: return@use null
            val key = picked["accesskey"]?.jsonPrimitive?.contentOrNull ?: return@use null
            id to key
        } ?: return@runCatching null

        val dlUrl = "https://krcs.kugou.com/download?ver=1&man=yes&client=mobi&id=$candId&accesskey=$accessKey&fmt=lrc&charset=utf8"
        val dlReq = Request.Builder()
            .url(dlUrl)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(dlReq).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val b64 = json.parseToJsonElement(body).jsonObject["content"]?.jsonPrimitive?.contentOrNull ?: return@use null
            val decoded = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
            val parsed = LrcParser.parseDetailed(decoded)
            if (parsed.lines.isEmpty()) return@use null
            LyricsDocument(
                lines = parsed.lines,
                rawText = decoded,
                isSynced = parsed.isSynced,
                providerId = providerId,
                providerLabel = providerLabel,
            )
        }
    }.getOrNull()

    private fun fetchFromLrcLibWithAlias(
        jpTitle: String,
        jpArtist: String,
        durationMs: Long,
    ): LyricsDocument? = runCatching {
        val q = URLEncoder.encode("$jpTitle $jpArtist".trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://lrclib.net/api/search?q=$q")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
            val targetSec = durationMs / 1000.0
            val best = arr.mapNotNull { el ->
                val obj = el.jsonObject
                val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val raw = synced ?: plain ?: return@mapNotNull null
                val dur = obj["duration"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0
                val durPenalty = if (targetSec > 10.0 && dur > 10.0) kotlin.math.abs(dur - targetSec) else 0.0
                val score = (if (synced != null) 100.0 else 20.0) - durPenalty
                Triple(raw, synced != null, score)
            }.maxByOrNull { it.third } ?: return@use null

            val parsed = LrcParser.parseDetailed(best.first)
            if (parsed.lines.isEmpty()) return@use null
            LyricsDocument(
                lines = parsed.lines,
                rawText = best.first,
                isSynced = parsed.isSynced,
                providerId = providerId,
                providerLabel = "JP Alias · LRCLIB",
            )
        }
    }.getOrNull()

    internal companion object {
        const val PROVIDER_ID = "kugou_jp"
        const val USER_AGENT = "Mupa/4.0.0 (Android; PureKotlin)"

        private val NOISE_PARENS_REGEX = Regex(
            """[\(\[【][^)\]】]*(official|music video|mv|lyric|audio|tv size|anime|first take|romanized|romaji|ver\.|version|feat\.|ft\.|prod\.)[^)\]】]*[\)\]】]""",
            RegexOption.IGNORE_CASE,
        )
        private val TRAILING_NOISE_REGEX = Regex(
            """\s*[-–—|]\s*(from\s+the\s+first\s+take|official.*|tv\s*size|full\s*ver\.?)$""",
            RegexOption.IGNORE_CASE,
        )

        fun cleanJapaneseTitle(raw: String): String = raw
            .replace(NOISE_PARENS_REGEX, " ")
            .replace(TRAILING_NOISE_REGEX, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        fun cleanJapaneseArtist(raw: String): String = raw
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*(feat\\.|ft\\.|featuring).*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
