package com.xeno.mupa.data.lyrics

import android.util.Base64
import android.util.LruCache
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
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
    override val providerLabel: String = "Kugou · KR/JP/Asia"
    override val priority: Int = 28

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(5_000, TimeUnit.MILLISECONDS)
        .readTimeout(6_500, TimeUnit.MILLISECONDS)
        .callTimeout(8_000, TimeUnit.MILLISECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val aliasCache = object : LruCache<String, Pair<String, String>>(96) {}

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val cleanTitle = cleanJapaneseTitle(request.title)
        val cleanArtist = cleanJapaneseArtist(request.artistName)
        if (cleanTitle.isBlank()) {
            return@withContext Result.failure(StreamingError.Unavailable("Judul kosong"))
        }

        // 1. Pisahkan judul/artis dwibahasa (mis. "밤양갱 (Bam Yang Gang)", "아이유 (IU)", "夜に駆ける (Into The Night)")
        val bilingualVariants = extractBilingualVariants(cleanTitle, cleanArtist)

        // 2. Cari alias asli Korea (country=kr) & Jepang (country=jp) lewat iTunes (cepat, gratis, cached)
        val hasHangul = containsHangul(cleanTitle) || containsHangul(cleanArtist)
        val hasKana = containsKana(cleanTitle) || containsKana(cleanArtist)
        val krAlias = if (!hasKana) resolveRegionalNativeAlias(cleanTitle, cleanArtist, request.durationMs, country = "kr") else null
        val jpAlias = if (!hasHangul && (krAlias == null || !containsHangul(krAlias.first))) {
            resolveRegionalNativeAlias(cleanTitle, cleanArtist, request.durationMs, country = "jp")
        } else {
            null
        }

        val candidateQueries = buildList {
            if (krAlias != null && containsHangul(krAlias.first)) add(krAlias)
            if (jpAlias != null && (containsKana(jpAlias.first) || containsHanzi(jpAlias.first))) add(jpAlias)
            addAll(bilingualVariants)
            if (krAlias != null) add(krAlias)
            if (jpAlias != null) add(jpAlias)
            add(cleanTitle to cleanArtist)
        }.distinctBy { "${it.first.lowercase()}|${it.second.lowercase()}" }.take(4)

        // 3. Coba Kugou Lyrics API (sangat akurat untuk K-Pop, J-Pop, Anime, Vocaloid, Mandopop)
        for ((qTitle, qArtist) in candidateQueries) {
            val kugouDoc = fetchFromKugou(qTitle, qArtist, request.durationMs)
            if (kugouDoc != null) {
                return@withContext Result.success(kugouDoc)
            }
        }

        // 4. Fallback LRCLIB menggunakan alias asli Korea/Jepang atau varian skrip bersih yang berbeda dari judul asli
        val altAliases = candidateQueries.filter { (t, a) ->
            !t.equals(cleanTitle, ignoreCase = true) || !a.equals(cleanArtist, ignoreCase = true)
        }.take(2)
        for ((altTitle, altArtist) in altAliases) {
            val aliasLabel = when {
                containsHangul(altTitle) || containsHangul(altArtist) -> "KR Alias · LRCLIB"
                containsKana(altTitle) || containsHanzi(altTitle) -> "JP/CJK Alias · LRCLIB"
                else -> "Asia Alias · LRCLIB"
            }
            val aliasLrcLib = fetchFromLrcLibWithAlias(altTitle, altArtist, request.durationMs, aliasLabel)
            if (aliasLrcLib != null) {
                return@withContext Result.success(aliasLrcLib)
            }
        }

        Result.failure(StreamingError.Unavailable("Lirik KR/JP/Kugou tidak ditemukan"))
    }

    private suspend fun resolveRegionalNativeAlias(
        title: String,
        artist: String,
        durationMs: Long,
        country: String,
    ): Pair<String, String>? {
        val cacheKey = "$country|${title.lowercase()}|${artist.lowercase()}|${durationMs / 2_000L}"
        aliasCache.get(cacheKey)?.let { return it }

        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null

        return runSuspendCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://itunes.apple.com/search?term=$encoded&country=$country&media=music&entity=song&limit=5")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return@use null
                // v8.1.1: Jangan ambil results.firstOrNull() secara buta (bisa lagu Barat/asing yang salah!)
                val best = results.mapNotNull { el ->
                    val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val trackName = cleanJapaneseTitle(obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    val trackArtist = cleanJapaneseArtist(obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    val trackDurMs = obj["trackTimeMillis"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                    if (trackName.isBlank()) return@mapNotNull null
                    val durDiff = if (durationMs > 0L && trackDurMs > 0L) kotlin.math.abs(trackDurMs - durationMs) else 0L
                    if (durationMs > 0L && trackDurMs > 0L && durDiff > 12_000L) return@mapNotNull null

                    val titleOk = LrcLibLyricsProvider.isTitleMatchStrict(title, trackName)
                    val artistOk = artist.isBlank() || LrcLibLyricsProvider.isArtistMatchStrict(artist, trackArtist)
                    val crossScriptOk = durationMs > 0L && trackDurMs > 0L && durDiff <= 3_500L && artistOk
                    if (!titleOk && !crossScriptOk) return@mapNotNull null
                    if (artist.isNotBlank() && !artistOk && !(titleOk && durationMs > 0L && durDiff <= 3_500L)) {
                        return@mapNotNull null
                    }
                    val score = (if (titleOk) 60 else 0) + (if (artistOk) 40 else 0) - (durDiff / 500L).toInt()
                    (trackName to trackArtist.ifBlank { artist }) to score
                }.maxByOrNull { it.second }?.first ?: return@use null
                aliasCache.put(cacheKey, best)
                best
            }
        }.getOrNull()
    }

    private suspend fun fetchFromKugou(
        title: String,
        artist: String,
        durationMs: Long,
    ): LyricsDocument? = runSuspendCatching {
        val keyword = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ")
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val durParam = if (durationMs > 0L) "&duration=$durationMs" else ""
        val searchUrl = "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=$encoded$durParam"
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val (candId, accessKey) = client.newCall(searchReq).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val candidates = json.parseToJsonElement(body).jsonObject["candidates"]?.jsonArray ?: return@use null
            // v8.1.1: Wajib verifikasi judul & penyanyi Kugou (sebelumnya hanya filter durasi ±15s!)
            val picked = candidates.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                .mapNotNull { cand ->
                    val candTitle = cand["song"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val candSinger = cand["singer"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val candDur = cand["duration"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                    val durDiff = if (durationMs > 0L && candDur > 0L) kotlin.math.abs(candDur - durationMs) else 0L
                    if (durationMs > 0L && candDur > 0L && durDiff > 12_000L) return@mapNotNull null

                    val titleOk = LrcLibLyricsProvider.isTitleMatchStrict(title, candTitle)
                    if (!titleOk) return@mapNotNull null
                    val artistOk = artist.isBlank() || LrcLibLyricsProvider.isArtistMatchStrict(artist, candSinger)
                    if (artist.isNotBlank() && !artistOk) {
                        val exactSameTitle = LrcLibLyricsProvider.normalizeForMatch(title) == LrcLibLyricsProvider.normalizeForMatch(candTitle)
                        val tightDur = durationMs > 0L && candDur > 0L && durDiff <= 3_500L
                        if (!(exactSameTitle && tightDur)) return@mapNotNull null
                    }
                    val score = (if (titleOk) 60 else 0) + (if (artistOk) 40 else 0) - (durDiff / 500L).toInt()
                    cand to score
                }
                .maxByOrNull { it.second }?.first ?: return@use null
            val id = picked["id"]?.jsonPrimitive?.contentOrNull ?: return@use null
            val key = picked["accesskey"]?.jsonPrimitive?.contentOrNull ?: return@use null
            id to key
        } ?: return@runSuspendCatching null

        val dlUrl = "https://krcs.kugou.com/download?ver=1&man=yes&client=mobi&id=$candId&accesskey=$accessKey&fmt=lrc&charset=utf8"
        val dlReq = Request.Builder()
            .url(dlUrl)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(dlReq).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val b64 = json.parseToJsonElement(body).jsonObject["content"]?.jsonPrimitive?.contentOrNull ?: return@use null
            val decoded = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
            val parsed = LrcParser.parseDetailed(decoded)
            if (parsed.lines.isEmpty()) return@use null
            val lastEndMs = parsed.lines.maxOfOrNull { line ->
                line.wordTimings.maxOfOrNull { it.endMs } ?: line.endTimestampMs ?: line.timestampMs
            } ?: 0L
            if (parsed.isSynced && durationMs >= 60_000L && lastEndMs > durationMs + 8_000L) {
                return@use null
            }
            LyricsDocument(
                lines = parsed.lines,
                rawText = decoded,
                isSynced = parsed.isSynced,
                providerId = providerId,
                providerLabel = providerLabel,
            )
        }
    }.getOrNull()

    private suspend fun fetchFromLrcLibWithAlias(
        aliasTitle: String,
        aliasArtist: String,
        durationMs: Long,
        label: String = "Asia Alias · LRCLIB",
    ): LyricsDocument? = runSuspendCatching {
        val q = URLEncoder.encode("$aliasTitle $aliasArtist".trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://lrclib.net/api/search?q=$q")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(req).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return@use null
            val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                .mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            val matched = LrcLibLyricsProvider.selectBestCandidate(
                candidates = arr,
                targetDurationMs = durationMs,
                expectedTitle = aliasTitle,
                expectedArtist = aliasArtist,
            ) ?: return@use null
            matched.copy(
                providerId = providerId,
                providerLabel = label,
            )
        }
    }.getOrNull()

    internal companion object {
        const val PROVIDER_ID = "kugou_jp"
        const val USER_AGENT = "Mupa/5.0.1 (Android; PureKotlin)"

        private val NOISE_PARENS_REGEX = Regex(
            """[\(\[【][^)\]】]*(official|music video|m/?v|lyric|audio|tv size|anime|first take|romanized|romaji|ver\.|version|feat\.|ft\.|prod\.|color\s*coded|han\s*/?\s*rom|가사|뮤직비디오|live\s*clip|special\s*clip|performance|ost\s*part\.?\s*\d+)[^)\]】]*[\)\]】]""",
            RegexOption.IGNORE_CASE,
        )
        private val TRAILING_NOISE_REGEX = Regex(
            """\s*[-–—|]\s*(from\s+the\s+first\s+take|official.*|m/?v|tv\s*size|full\s*ver\.?|color\s*coded.*|live\s*clip|special\s*clip)$""",
            RegexOption.IGNORE_CASE,
        )
        private val BILINGUAL_PARENS_REGEX = Regex("""^(.+?)\s*[\(\[【]([^)\]】]+)[\)\]】]\s*$""")

        fun containsHangul(s: String): Boolean = s.any { it.code in 0xAC00..0xD7A3 }
        fun containsKana(s: String): Boolean = s.any { it.code in 0x3040..0x30FF }
        fun containsHanzi(s: String): Boolean = s.any { it.code in 0x4E00..0x9FFF }
        private fun containsAsianScript(s: String): Boolean = containsHangul(s) || containsKana(s) || containsHanzi(s)

        /**
         * Memecah judul/artis dwibahasa (mis. "밤양갱 (Bam Yang Gang)" & "비비 (BIBI)") menjadi pasangan
         * kueri murni asli + murni Latin agar pencarian K-Pop/J-Pop/C-Pop jauh lebih akurat.
         */
        fun extractBilingualVariants(title: String, artist: String): List<Pair<String, String>> {
            val titleMatch = BILINGUAL_PARENS_REGEX.matchEntire(title.trim())
            val artistMatch = BILINGUAL_PARENS_REGEX.matchEntire(artist.trim())
            val tOuter = titleMatch?.groupValues?.get(1)?.trim()
            val tInner = titleMatch?.groupValues?.get(2)?.trim()
            val aOuter = artistMatch?.groupValues?.get(1)?.trim()
            val aInner = artistMatch?.groupValues?.get(2)?.trim()

            val titleParts = listOfNotNull(tOuter, tInner).filter { it.isNotBlank() }
            val artistParts = listOfNotNull(aOuter, aInner).filter { it.isNotBlank() }
            if (titleParts.isEmpty() && artistParts.isEmpty()) return emptyList()

            val nativeTitle = titleParts.firstOrNull { containsAsianScript(it) } ?: tOuter ?: title
            val latinTitle = titleParts.firstOrNull { !containsAsianScript(it) } ?: tInner ?: title
            val nativeArtist = artistParts.firstOrNull { containsAsianScript(it) } ?: aOuter ?: artist
            val latinArtist = artistParts.firstOrNull { !containsAsianScript(it) } ?: aInner ?: artist

            return buildList {
                add(nativeTitle to nativeArtist)
                add(nativeTitle to latinArtist)
                add(latinTitle to latinArtist)
            }.filter { it.first.isNotBlank() }
                .distinctBy { "${it.first.lowercase()}|${it.second.lowercase()}" }
        }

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
