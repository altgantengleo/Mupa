package com.xeno.mupa.data.lyrics

import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToLong

private const val MUPA_LYRICS_UA = "MupaAndroid/4.0.0 (GPL-3.0; https://github.com/altgantengleo/Mupa)"
private const val MIRROR_COOLDOWN_MS = 5 * 60_000L

/**
 * Penyedia #1 Word-Sync: YouLyPlus / LyricsPlus backend (`/v2/lyrics/get`).
 * Mengembalikan sinkronisasi per-kata / per-suku-kata dari sumber Apple Music, Musixmatch, QQ, dan Spotify.
 */
@Singleton
class LyricsPlusLyricsProvider @Inject constructor(
    httpClient: OkHttpClient,
) : LyricsProvider {

    override val providerId: String = PROVIDER_ID
    override val providerLabel: String = "YouLyPlus"
    override val priority: Int = 14

    private val client = httpClient.newBuilder()
        .callTimeout(5, TimeUnit.SECONDS)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val mirrors = listOf(
        "https://lyricsplus.binimum.org",
    )

    private val mirrorCooldownUntilMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val cleanTitle = TrackDisplayRules.cleanTitleForLyrics(request.title)
        val cleanArtist = LrcLibLyricsProvider.cleanArtistForLyrics(request.artistName)
        if (cleanTitle.isBlank()) {
            return@withContext Result.failure(StreamingError.Unavailable("Judul lagu kosong"))
        }

        val now = System.currentTimeMillis()
        val healthyMirrors = mirrors.filter { (mirrorCooldownUntilMs[it] ?: 0L) <= now }
            .ifEmpty { mirrors }

        var lastNetworkErr: Throwable? = null
        var gotDefinitiveNotFound = false
        for (base in healthyMirrors) {
            val url = "$base/v2/lyrics/get".toHttpUrl().newBuilder()
                .addQueryParameter("title", cleanTitle)
                .apply {
                    if (cleanArtist.isNotBlank()) addQueryParameter("artist", cleanArtist)
                    if (!request.albumTitle.isNullOrBlank()) addQueryParameter("album", request.albumTitle.trim())
                    if (request.durationMs > 0L) {
                        addQueryParameter("duration", (request.durationMs / 1000.0).roundToLong().toString())
                    }
                    addQueryParameter("source", "apple,lyricsplus,musixmatch,spotify,qq")
                }
                .build()

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", MUPA_LYRICS_UA)
                .get()
                .build()

            val attempt = try {
                client.newCall(req).awaitResponse().use { resp ->
                    when {
                        resp.code in listOf(400, 401, 402, 403, 404) -> {
                            gotDefinitiveNotFound = true
                            Result.failure(StreamingError.Unavailable("YouLyPlus HTTP ${resp.code}"))
                        }
                        resp.code !in 200..299 -> {
                            mirrorCooldownUntilMs[base] = System.currentTimeMillis() + MIRROR_COOLDOWN_MS
                            Result.failure(StreamingError.Network("YouLyPlus HTTP ${resp.code}"))
                        }
                        else -> {
                            mirrorCooldownUntilMs.remove(base)
                            Result.success(resp.body?.string().orEmpty())
                        }
                    }
                }
            } catch (io: IOException) {
                mirrorCooldownUntilMs[base] = System.currentTimeMillis() + MIRROR_COOLDOWN_MS
                Result.failure(StreamingError.Network("YouLyPlus koneksi gagal: ${io.message}", io))
            }

            if (attempt.isSuccess) {
                val parsed = LyricsPlusParser.parse(attempt.getOrThrow())
                if (parsed != null && parsed.parsed.lines.isNotEmpty()) {
                    // Validasi metadata jika API menyertakannya agar lagu salah tidak lolos
                    val metaTitle = parsed.metadataTitle?.trim().orEmpty()
                    val metaArtist = parsed.metadataArtist?.trim().orEmpty()
                    if (metaTitle.isNotEmpty() && !LrcLibLyricsProvider.isTitleMatchStrict(cleanTitle, metaTitle)) {
                        gotDefinitiveNotFound = true
                        break
                    }
                    if (cleanArtist.isNotBlank() && metaArtist.isNotEmpty() &&
                        !LrcLibLyricsProvider.isArtistMatchStrict(cleanArtist, metaArtist)
                    ) {
                        gotDefinitiveNotFound = true
                        break
                    }
                    // Cegah lirik versi normal dipasangkan paksa pada upload sped-up/dipotong (>8 dtk melewati akhir trek)
                    // maupun potongan pendek (< 30%) pada lagu penuh >= 2 menit
                    val lastEndMs = parsed.parsed.lines.maxOfOrNull { line ->
                        line.wordTimings.maxOfOrNull { it.endMs } ?: line.endTimestampMs ?: line.timestampMs
                    } ?: 0L
                    if (parsed.parsed.isSynced && request.durationMs >= 60_000L && lastEndMs > request.durationMs + 8_000L) {
                        gotDefinitiveNotFound = true
                        break
                    }
                    val canonical = EnhancedLrcCodec.encode(parsed.parsed.lines, parsed.parsed.isSynced)
                    val label = parsed.metadataSource
                        ?.takeIf { it.isNotBlank() }
                        ?.let { src ->
                            if (src.contains("apple", ignoreCase = true)) "Apple Music · YouLyPlus"
                            else "YouLyPlus ($src)"
                        }
                        ?: providerLabel
                    return@withContext Result.success(
                        LyricsDocument(
                            lines = parsed.parsed.lines,
                            rawText = canonical,
                            isSynced = parsed.parsed.isSynced,
                            providerId = PROVIDER_ID,
                            providerLabel = label,
                        ),
                    )
                }
                gotDefinitiveNotFound = true
            } else {
                val err = attempt.exceptionOrNull()
                if (err is StreamingError.Network) lastNetworkErr = err
            }
            // Jika mirror utama sudah pasti menjawab tidak ditemukan, hindari menembak mirror cadangan yang lambat/mati
            if (gotDefinitiveNotFound) break
        }

        if (gotDefinitiveNotFound) {
            Result.failure(StreamingError.Unavailable("Lirik tidak ditemukan di YouLyPlus"))
        } else {
            Result.failure(lastNetworkErr ?: StreamingError.Unavailable("Lirik tidak ditemukan di YouLyPlus"))
        }
    }

    companion object {
        const val PROVIDER_ID = "youlyplus"
    }
}

/**
 * Penyedia #2 Word-Sync: Better Lyrics / katalog `lrc.red` (`lyrics-api.boidu.dev/getLyrics`).
 * Mengembalikan XML TTML Apple Music (`itunes:timing="Word"`) per-kata dan per-suku-kata.
 */
@Singleton
class LrcRedBetterLyricsProvider @Inject constructor(
    httpClient: OkHttpClient,
) : LyricsProvider {

    override val providerId: String = PROVIDER_ID
    override val providerLabel: String = "Apple Music · TTML"
    override val priority: Int = 12

    private val client = httpClient.newBuilder()
        .callTimeout(5, TimeUnit.SECONDS)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val cleanTitle = TrackDisplayRules.cleanTitleForLyrics(request.title)
        val cleanArtist = LrcLibLyricsProvider.cleanArtistForLyrics(request.artistName)
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) {
            return@withContext Result.failure(StreamingError.Unavailable("Judul/artis tidak lengkap untuk lrc.red"))
        }

        val url = "https://lyrics-api.boidu.dev/getLyrics".toHttpUrl().newBuilder()
            .addQueryParameter("s", cleanTitle)
            .addQueryParameter("a", cleanArtist)
            .apply {
                if (!request.albumTitle.isNullOrBlank()) addQueryParameter("al", request.albumTitle.trim())
                if (request.durationMs > 0L) {
                    addQueryParameter("d", (request.durationMs / 1000.0).roundToLong().toString())
                }
            }
            .build()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", MUPA_LYRICS_UA)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .get()
            .build()

        val body = try {
            client.newCall(req).awaitResponse().use { resp ->
                when {
                    // boidu.dev sering membalas 401/403/404 ketika upstream katalog miss — bukan putus jaringan!
                    resp.code in listOf(400, 401, 403, 404) ->
                        return@withContext Result.failure(StreamingError.Unavailable("lrc.red HTTP ${resp.code}"))
                    resp.code !in 200..299 ->
                        return@withContext Result.failure(StreamingError.Network("lrc.red HTTP ${resp.code}"))
                    else -> resp.body?.string().orEmpty()
                }
            }
        } catch (io: IOException) {
            return@withContext Result.failure(StreamingError.Network("lrc.red gagal: ${io.message}", io))
        }

        val ttml = runCatching { json.parseToJsonElement(body).jsonObject["ttml"]?.jsonPrimitive?.contentOrNull }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(StreamingError.Unavailable("TTML tidak ditemukan di lrc.red"))

        val parsed = TtmlLyricsParser.parse(ttml)
        if (parsed.lines.isEmpty()) {
            return@withContext Result.failure(StreamingError.Unavailable("TTML lrc.red kosong"))
        }
        // Cegah lirik versi normal dipasangkan paksa pada upload sped-up/dipotong (>8 dtk melewati akhir trek)
        // maupun potongan pendek (< 30%) pada lagu penuh >= 2 menit
        val lastEndMs = parsed.lines.maxOfOrNull { line ->
            line.wordTimings.maxOfOrNull { it.endMs } ?: line.endTimestampMs ?: line.timestampMs
        } ?: 0L
        if (parsed.isSynced && request.durationMs >= 60_000L && lastEndMs > request.durationMs + 8_000L) {
            return@withContext Result.failure(StreamingError.Unavailable("Durasi lirik Apple TTML tidak cocok"))
        }
        val canonical = EnhancedLrcCodec.encode(parsed.lines, parsed.isSynced)
        Result.success(
            LyricsDocument(
                lines = parsed.lines,
                rawText = canonical,
                isSynced = parsed.isSynced,
                providerId = PROVIDER_ID,
                providerLabel = providerLabel,
            ),
        )
    }

    companion object {
        const val PROVIDER_ID = "lrc_red"
    }
}

/**
 * Penyedia #3 Word-Sync + Line-Sync: NetEase Cloud Music (`music.163.com`).
 * Memprioritaskan format YRC word-by-word, lalu jatuh ke LRC standar.
 */
@Singleton
class NetEaseLyricsProvider @Inject constructor(
    httpClient: OkHttpClient,
) : LyricsProvider {

    override val providerId: String = PROVIDER_ID
    override val providerLabel: String = "NetEase"
    override val priority: Int = 20

    private val client = httpClient.newBuilder()
        .callTimeout(5, TimeUnit.SECONDS)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val cleanTitle = TrackDisplayRules.cleanTitleForLyrics(request.title)
        val cleanArtist = LrcLibLyricsProvider.cleanArtistForLyrics(request.artistName)
        if (cleanTitle.isBlank()) {
            return@withContext Result.failure(StreamingError.Unavailable("Judul lagu kosong"))
        }

        val query = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        val searchUrl = "https://music.163.com/api/search/get".toHttpUrl().newBuilder()
            .addQueryParameter("s", query)
            .addQueryParameter("type", "1")
            .addQueryParameter("limit", "6")
            .build()

        val searchBody = executeGet(searchUrl.toString()).getOrElse { return@withContext Result.failure(it) }
        val songs = runCatching {
            json.parseToJsonElement(searchBody).jsonObject["result"]
                ?.jsonObject?.get("songs")
                ?.jsonArray
        }.getOrNull().orEmpty()

        val normTitle = cleanTitle.lowercase().replace(Regex("""[^a-z0-9\p{L}]"""), "")
        val normArtist = cleanArtist.lowercase().replace(Regex("""[^a-z0-9\p{L}]"""), "")

        val pickedId = songs.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                .lowercase().replace(Regex("""[^a-z0-9\p{L}]"""), "")
            val songAliases = obj["alias"]?.let { runCatching { it.jsonArray }.getOrNull() }
                ?.joinToString(" ") { it.jsonPrimitive.contentOrNull.orEmpty() }
                .orEmpty().lowercase().replace(Regex("""[^a-z0-9\p{L}]"""), "")
            val artistStr = obj["artists"]?.let { runCatching { it.jsonArray }.getOrNull() }
                ?.joinToString(" ") { a ->
                    val aObj = runCatching { a.jsonObject }.getOrNull()
                    val aName = aObj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val aAlias = aObj?.get("alias")?.let { runCatching { it.jsonArray }.getOrNull() }
                        ?.joinToString(" ") { it.jsonPrimitive.contentOrNull.orEmpty() }
                        .orEmpty()
                    "$aName $aAlias"
                }.orEmpty().lowercase().replace(Regex("""[^a-z0-9\p{L}]"""), "")
            val durMs = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L

            fun tightMatch(a: String, b: String): Boolean {
                if (a.isEmpty() || b.isEmpty()) return false
                if (a == b) return true
                val shorter = minOf(a.length, b.length)
                val longer = maxOf(a.length, b.length)
                if (shorter < 2) return false
                return (a.contains(b) || b.contains(a)) && (shorter.toFloat() / longer.toFloat() >= 0.55f)
            }
            val exactTitleMatch = normTitle.isNotEmpty() &&
                ((name.isNotEmpty() && name == normTitle) || (songAliases.isNotEmpty() && songAliases == normTitle))
            val titleMatches = normTitle.isEmpty() ||
                tightMatch(name, normTitle) ||
                tightMatch(songAliases, normTitle)
            if (!titleMatches) {
                return@mapNotNull null
            }
            var score = 0
            if (exactTitleMatch) score += 50 else if (normTitle.isNotEmpty()) score += 26
            val artistMatches = normArtist.isNotEmpty() && artistStr.isNotEmpty() &&
                (artistStr.contains(normArtist) || normArtist.contains(artistStr))
            val tightDurationMatch = request.durationMs > 0L && durMs > 0L && abs(durMs - request.durationMs) <= 4_000L
            if (artistMatches) {
                score += 40
            } else if (normArtist.isNotEmpty() && !(exactTitleMatch && tightDurationMatch)) {
                // Izinkan perbedaan skrip artis (mis. "IU" vs "아이유" / "李知恩") HANYA jika judul SAMA PERSIS + durasi cocok ketat!
                return@mapNotNull null
            }
            if (request.durationMs > 0L && durMs > 0L) {
                val diff = abs(durMs - request.durationMs)
                if (diff > 18_000L) return@mapNotNull null
                score += when {
                    diff <= 3_000L -> 30
                    diff <= 8_000L -> 15
                    diff <= 15_000L -> 0
                    else -> -25
                }
            }
            if (score < 45) return@mapNotNull null
            id to score
        }.maxByOrNull { it.second }?.first
            ?: return@withContext Result.failure(StreamingError.Unavailable("Lagu tidak cocok di NetEase"))

        val lyricUrl = "https://music.163.com/api/song/lyric".toHttpUrl().newBuilder()
            .addQueryParameter("os", "pc")
            .addQueryParameter("id", pickedId.toString())
            .addQueryParameter("lv", "-1")
            .addQueryParameter("kv", "-1")
            .addQueryParameter("tv", "-1")
            .addQueryParameter("yv", "-1")
            .build()

        val lyricBody = executeGet(lyricUrl.toString()).getOrElse { return@withContext Result.failure(it) }
        val lyricObj = runCatching { json.parseToJsonElement(lyricBody).jsonObject }.getOrNull()
            ?: return@withContext Result.failure(StreamingError.Unavailable("Respon NetEase tidak valid"))

        val rawYrc = lyricObj["yrc"]?.let { runCatching { it.jsonObject["lyric"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
        if (!rawYrc.isNullOrBlank()) {
            val parsedYrc = NetEaseYrcParser.parse(rawYrc)
            val yrcEndMs = parsedYrc.lines.maxOfOrNull { line ->
                line.wordTimings.maxOfOrNull { it.endMs } ?: line.endTimestampMs ?: line.timestampMs
            } ?: 0L
            val yrcDurationOk = !parsedYrc.isSynced || request.durationMs < 60_000L || yrcEndMs <= request.durationMs + 8_000L
            if (parsedYrc.lines.isNotEmpty() && yrcDurationOk) {
                val canonical = EnhancedLrcCodec.encode(parsedYrc.lines, parsedYrc.isSynced)
                return@withContext Result.success(
                    LyricsDocument(
                        lines = parsedYrc.lines,
                        rawText = canonical,
                        isSynced = parsedYrc.isSynced,
                        providerId = PROVIDER_ID,
                        providerLabel = providerLabel,
                    ),
                )
            }
        }

        val rawLrc = lyricObj["lrc"]?.let { runCatching { it.jsonObject["lyric"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
        if (!rawLrc.isNullOrBlank()) {
            val parsedLrc = LrcParser.parseDetailed(rawLrc)
            val lrcEndMs = parsedLrc.lines.maxOfOrNull { line ->
                line.wordTimings.maxOfOrNull { it.endMs } ?: line.endTimestampMs ?: line.timestampMs
            } ?: 0L
            val lrcDurationOk = !parsedLrc.isSynced || request.durationMs < 60_000L || lrcEndMs <= request.durationMs + 8_000L
            if (parsedLrc.lines.isNotEmpty() && lrcDurationOk) {
                return@withContext Result.success(
                    LyricsDocument(
                        lines = parsedLrc.lines,
                        rawText = rawLrc,
                        isSynced = parsedLrc.isSynced,
                        providerId = PROVIDER_ID,
                        providerLabel = providerLabel,
                    ),
                )
            }
        }

        Result.failure(StreamingError.Unavailable("Lirik tidak ditemukan di NetEase"))
    }

    private suspend fun executeGet(url: String): Result<String> {
        val req = Request.Builder()
            .url(url)
            .header("Referer", "https://music.163.com/")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .get()
            .build()
        return try {
            client.newCall(req).awaitResponse().use { resp ->
                when {
                    resp.code in listOf(400, 401, 403, 404) ->
                        Result.failure(StreamingError.Unavailable("NetEase HTTP ${resp.code}"))
                    resp.code !in 200..299 ->
                        Result.failure(StreamingError.Network("NetEase HTTP ${resp.code}"))
                    else -> Result.success(resp.body?.string().orEmpty())
                }
            }
        } catch (io: IOException) {
            Result.failure(StreamingError.Network("NetEase gagal: ${io.message}", io))
        }
    }

    companion object {
        const val PROVIDER_ID = "netease"
    }
}

/**
 * Penyedia #5 Plain Fallback: Tab lirik resmi YouTube Music via InnerTube.
 */
@Singleton
class YouTubeMusicLyricsProvider @Inject constructor(
    private val innerTubeProvider: InnerTubeProvider,
) : LyricsProvider {

    override val providerId: String = PROVIDER_ID
    override val providerLabel: String = "YouTube Music"
    override val priority: Int = 40

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> {
        val cleanTitle = TrackDisplayRules.cleanTitleForLyrics(request.title)
        val cleanArtist = LrcLibLyricsProvider.cleanArtistForLyrics(request.artistName)
        val rawText = innerTubeProvider.fetchPlainLyrics(
            title = cleanTitle.ifBlank { request.title },
            artistName = cleanArtist,
            trackId = request.trackId,
        ).getOrElse { return Result.failure(it) }

        val parsed = LrcParser.parseDetailed(rawText)
        if (parsed.lines.isEmpty()) {
            return Result.failure(StreamingError.Unavailable("Lirik YouTube Music kosong"))
        }
        return Result.success(
            LyricsDocument(
                lines = parsed.lines,
                rawText = rawText,
                isSynced = false,
                providerId = PROVIDER_ID,
                providerLabel = providerLabel,
            ),
        )
    }

    companion object {
        const val PROVIDER_ID = "ytmusic"
    }
}
