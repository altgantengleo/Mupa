package com.xeno.mupa.data.lyrics

import android.content.Context
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

private const val SIMP_MUSIC_UA = "SimpMusicLyrics/1.0"
private const val MUPA_EXT_LYRICS_UA = "MupaAndroid/7.3.7 (GPL-3.0; https://github.com/altgantengleo/Mupa)"
private val YT_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
private val NON_ALNUM_SPACE_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")

private fun extractYouTubeVideoIdOrNull(trackId: String): String? {
    val trimmed = trackId.trim()
    val candidate = when {
        trimmed.startsWith("ytm_") -> trimmed.removePrefix("ytm_")
        trimmed.startsWith("yt_") -> trimmed.removePrefix("yt_")
        else -> trimmed
    }
    return candidate.takeIf { YT_VIDEO_ID_REGEX.matches(it) }
}

private fun normalizeLyricsTokens(raw: String): Set<String> =
    NON_ALNUM_SPACE_REGEX.replace(raw.lowercase(Locale.ROOT), " ")
        .split(' ')
        .filter { it.length >= 2 }
        .toSet()

private fun tokenOverlapScore(query: String, candidate: String): Float {
    val qTokens = normalizeLyricsTokens(query)
    val cTokens = normalizeLyricsTokens(candidate)
    if (qTokens.isEmpty() || cTokens.isEmpty()) return 0f
    val hits = qTokens.count { it in cTokens }
    return hits.toFloat() / qTokens.size.toFloat()
}

/**
 * Penyedia Word-Sync / Line-Sync tambahan: SimpMusic Lyrics API (`api-lyrics.simpmusic.org`).
 * - Prioritas 1: lookup presisi via YouTube `videoId` (`/v1/{videoId}`).
 * - Prioritas 2: pencarian judul + artis (`/v1/search?q=...`) dengan guard durasi ketat (`<= 12 dtk`).
 * - Mendukung `richSyncLyrics` (Enhanced LRC per-kata!), `syncedLyrics`, dan `plainLyric`.
 */
@Singleton
class SimpMusicLyricsProvider @Inject constructor(
    httpClient: OkHttpClient,
) : LyricsProvider {

    override val providerId: String = PROVIDER_ID
    override val providerLabel: String = "SimpMusic"
    override val priority: Int = 26

    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> =
        fetchFromBase(
            request = request,
            baseUrl = DEFAULT_BASE_URL,
            resolvedProviderId = PROVIDER_ID,
            resolvedProviderLabel = providerLabel,
        )

    internal suspend fun fetchFromBase(
        request: LyricsRequest,
        baseUrl: String,
        resolvedProviderId: String,
        resolvedProviderLabel: String,
    ): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val cleanTitle = TrackDisplayRules.cleanTitleForLyrics(request.title).ifBlank { request.title.trim() }
        val cleanArtist = LrcLibLyricsProvider.cleanArtistForLyrics(request.artistName)
        if (cleanTitle.isBlank()) {
            return@withContext Result.failure(StreamingError.Unavailable("Judul lagu kosong"))
        }

        val normalizedBase = baseUrl.trimEnd('/')
        val directVideoId = extractYouTubeVideoIdOrNull(request.trackId)

        // 1. Direct lookup by YouTube videoId (0-ambiguity)
        if (directVideoId != null) {
            val directRes = fetchByVideoId(normalizedBase, directVideoId, request.durationMs, resolvedProviderId, resolvedProviderLabel)
            if (directRes.isSuccess) return@withContext directRes
        }

        // 2. Fallback search by cleaned title + artist
        val query = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        val searchUrl = runCatching {
            "$normalizedBase/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .build()
        }.getOrElse {
            return@withContext Result.failure(StreamingError.Unavailable("URL SimpMusic tidak valid"))
        }

        val searchBody = executeGet(searchUrl.toString()).getOrElse { return@withContext Result.failure(it) }
        val candidates = parseDataArray(searchBody)
        if (candidates.isEmpty()) {
            return@withContext Result.failure(StreamingError.Unavailable("Lirik tidak ditemukan di $resolvedProviderLabel"))
        }

        val bestCandidate = selectBestCandidate(candidates, cleanTitle, cleanArtist, request.durationMs)
            ?: return@withContext Result.failure(StreamingError.Unavailable("Kandidat $resolvedProviderLabel tidak cocok"))

        // Jika hasil search sudah mengandung teks lirik, langsung parse; jika tidak, ambil detail by videoId
        buildDocumentFromEntry(bestCandidate, request.durationMs, resolvedProviderId, resolvedProviderLabel)?.let {
            return@withContext Result.success(it)
        }
        val candVid = bestCandidate["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(StreamingError.Unavailable("Lirik $resolvedProviderLabel kosong"))
        fetchByVideoId(normalizedBase, candVid, request.durationMs, resolvedProviderId, resolvedProviderLabel)
    }

    private suspend fun fetchByVideoId(
        normalizedBase: String,
        videoId: String,
        expectedDurationMs: Long,
        resolvedProviderId: String,
        resolvedProviderLabel: String,
    ): Result<LyricsDocument> {
        val body = executeGet("$normalizedBase/v1/$videoId").getOrElse { return Result.failure(it) }
        val entries = parseDataArray(body)
        if (entries.isEmpty()) {
            return Result.failure(StreamingError.Unavailable("Lirik tidak tersedia di $resolvedProviderLabel"))
        }
        val expectedSec = if (expectedDurationMs > 0L) expectedDurationMs / 1_000L else 0L
        // Pilih entri dengan kualitas terbaik (richSyncLyrics > syncedLyrics > plainLyric, lalu vote tertinggi)
        // dan tolak entri yang durasinya menyimpang jauh dari trek aktif (cegah mapping videoId salah).
        val bestDoc = entries
            .filter { entry ->
                val durSec = entry["durationSeconds"]?.jsonPrimitive?.intOrNull ?: 0
                expectedSec < 60L || durSec <= 0 || abs(durSec - expectedSec) <= 12L
            }
            .sortedByDescending { entry ->
                val rich = if (!entry["richSyncLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) 3_000 else 0
                val synced = if (!entry["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) 2_000 else 0
                val plain = if (!entry["plainLyric"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) 1_000 else 0
                val vote = entry["vote"]?.jsonPrimitive?.intOrNull ?: 0
                maxOf(rich, synced, plain) + vote.coerceIn(-200, 500)
            }
            .firstNotNullOfOrNull { buildDocumentFromEntry(it, expectedDurationMs, resolvedProviderId, resolvedProviderLabel) }

        return if (bestDoc != null) {
            Result.success(bestDoc)
        } else {
            Result.failure(StreamingError.Unavailable("Lirik $resolvedProviderLabel tidak cocok durasi"))
        }
    }

    private fun parseDataArray(rawJson: String): List<JsonObject> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val dataEl = root["data"] ?: return emptyList()
        return when (dataEl) {
            is JsonArray -> dataEl.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            is JsonObject -> listOf(dataEl)
            else -> emptyList()
        }
    }

    internal fun selectBestCandidate(
        candidates: List<JsonObject>,
        cleanTitle: String,
        cleanArtist: String,
        expectedDurationMs: Long,
    ): JsonObject? {
        val expectedSec = if (expectedDurationMs > 0L) expectedDurationMs / 1_000L else 0L
        return candidates
            .mapNotNull { entry ->
                val title = entry["songTitle"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artist = entry["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val durSec = entry["durationSeconds"]?.jsonPrimitive?.intOrNull ?: 0
                val titleScore = tokenOverlapScore(cleanTitle, title)
                val artistScore = if (cleanArtist.isBlank()) 0.5f else tokenOverlapScore(cleanArtist, artist)
                val titleOk = LrcLibLyricsProvider.isTitleMatchStrict(cleanTitle, title)
                if (!titleOk) return@mapNotNull null
                if (expectedSec >= 60L && durSec > 0 && abs(durSec - expectedSec) > 10L) return@mapNotNull null
                if (cleanArtist.isNotBlank()) {
                    val artistOk = artistScore >= 0.40f || LrcLibLyricsProvider.isArtistMatchStrict(cleanArtist, artist)
                    val exactSameTitle = LrcLibLyricsProvider.normalizeForMatch(cleanTitle) == LrcLibLyricsProvider.normalizeForMatch(title)
                    val tightDur = expectedSec > 0L && durSec > 0 && abs(durSec - expectedSec) <= 4L
                    if (!artistOk && !(exactSameTitle && tightDur)) return@mapNotNull null
                }
                val durBonus = if (expectedSec > 0L && durSec > 0) (10L - abs(durSec - expectedSec).coerceAtMost(10L)) * 0.04f else 0f
                entry to (titleScore * 2.0f + artistScore + durBonus)
            }
            .maxByOrNull { it.second }
            ?.first
    }

    internal fun buildDocumentFromEntry(
        entry: JsonObject,
        expectedDurationMs: Long,
        resolvedProviderId: String,
        resolvedProviderLabel: String,
    ): LyricsDocument? {
        val rich = entry["richSyncLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val synced = entry["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val plain = entry["plainLyric"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

        val candidates = listOfNotNull(rich, synced, plain)
        for (raw in candidates) {
            val parsed = LrcParser.parseDetailed(raw)
            if (parsed.lines.isEmpty()) continue
            val lastEndMs = parsed.lines.maxOfOrNull { line ->
                line.wordTimings.maxOfOrNull { it.endMs } ?: line.endTimestampMs ?: line.timestampMs
            } ?: 0L
            if (parsed.isSynced && expectedDurationMs >= 60_000L && lastEndMs > expectedDurationMs + 8_000L) {
                continue
            }
            val canonical = if (parsed.isSynced) EnhancedLrcCodec.encode(parsed.lines, true) else raw.trim()
            return LyricsDocument(
                lines = parsed.lines,
                rawText = canonical,
                isSynced = parsed.isSynced,
                providerId = resolvedProviderId,
                providerLabel = resolvedProviderLabel,
            )
        }
        return null
    }

    private suspend fun executeGet(url: String): Result<String> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", SIMP_MUSIC_UA)
            .header("Accept", "application/json")
            .build()
        return try {
            client.newCall(req).awaitResponse().use { resp ->
                when {
                    resp.code in 400..404 -> Result.failure(StreamingError.Unavailable("SimpMusic HTTP ${resp.code}"))
                    resp.code !in 200..299 -> Result.failure(StreamingError.Network("SimpMusic HTTP ${resp.code}"))
                    else -> Result.success(resp.body?.string().orEmpty())
                }
            }
        } catch (io: IOException) {
            Result.failure(StreamingError.Network("SimpMusic koneksi gagal: ${io.message}", io))
        }
    }

    companion object {
        const val PROVIDER_ID = "simpmusic"
        const val DEFAULT_BASE_URL = "https://api-lyrics.simpmusic.org"
    }
}

/**
 * Penyedia Plain Fallback tambahan: Lyrics.ovh (`api.lyrics.ovh/v1/{artist}/{title}`).
 * Sangat berguna untuk lagu Barat / klasik / indie langka saat sumber synced tidak memiliki entri.
 */
@Singleton
class LyricsOvhProvider @Inject constructor(
    httpClient: OkHttpClient,
) : LyricsProvider {

    override val providerId: String = PROVIDER_ID
    override val providerLabel: String = "Lyrics.ovh"
    override val priority: Int = 48

    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val cleanTitle = TrackDisplayRules.cleanTitleForLyrics(request.title).ifBlank { request.title.trim() }
        val cleanArtist = LrcLibLyricsProvider.cleanArtistForLyrics(request.artistName)
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) {
            return@withContext Result.failure(StreamingError.Unavailable("Metadata kurang lengkap untuk Lyrics.ovh"))
        }

        val encArtist = URLEncoder.encode(cleanArtist, "UTF-8").replace("+", "%20")
        val encTitle = URLEncoder.encode(cleanTitle, "UTF-8").replace("+", "%20")
        val req = Request.Builder()
            .url("https://api.lyrics.ovh/v1/$encArtist/$encTitle")
            .header("User-Agent", MUPA_EXT_LYRICS_UA)
            .header("Accept", "application/json")
            .build()

        val body = try {
            client.newCall(req).awaitResponse().use { resp ->
                when {
                    resp.code in 400..404 -> return@withContext Result.failure(StreamingError.Unavailable("Lirik tidak ditemukan di Lyrics.ovh"))
                    resp.code !in 200..299 -> return@withContext Result.failure(StreamingError.Network("Lyrics.ovh HTTP ${resp.code}"))
                    else -> resp.body?.string().orEmpty()
                }
            }
        } catch (io: IOException) {
            return@withContext Result.failure(StreamingError.Network("Lyrics.ovh gagal: ${io.message}", io))
        }

        val rawLyrics = runCatching {
            json.parseToJsonElement(body).jsonObject["lyrics"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()?.trim().orEmpty()

        // Bersihkan header Prancis "Paroles de la chanson ... par ..." yang kadang disisipkan Lyrics.ovh
        val cleaned = rawLyrics
            .replace("\r\n", "\n")
            .lines()
            .dropWhile { it.startsWith("Paroles de la chanson ", ignoreCase = true) }
            .joinToString("\n")
            .trim()

        val parsed = LrcParser.parseDetailed(cleaned)
        if (parsed.lines.isEmpty()) {
            return@withContext Result.failure(StreamingError.Unavailable("Lirik Lyrics.ovh kosong"))
        }
        Result.success(
            LyricsDocument(
                lines = parsed.lines,
                rawText = cleaned,
                isSynced = false,
                providerId = PROVIDER_ID,
                providerLabel = providerLabel,
            ),
        )
    }

    companion object {
        const val PROVIDER_ID = "lyrics_ovh"
    }
}

/** Jenis protokol standar yang didukung Resource Lirik Tambahan Mupa (100% JSON deklaratif, 0 eksekusi kode). */
enum class LyricsResourceProtocol(val id: String, val label: String) {
    SIMPMUSIC_API("simpmusic", "SimpMusic API"),
    YOULYPLUS_MIRROR("youlyplus", "YouLyPlus Mirror"),
    BETTERLYRICS_TTML("betterlyrics", "BetterLyrics TTML"),
    LRCLIB_MIRROR("lrclib", "LRCLIB Mirror"),
    ;

    companion object {
        fun fromId(raw: String?): LyricsResourceProtocol =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: YOULYPLUS_MIRROR
    }
}

data class MupaLyricsResourceEntry(
    val id: String,
    val name: String,
    val protocol: LyricsResourceProtocol,
    val baseUrl: String,
    val enabled: Boolean = true,
    val verifiedAtMs: Long = 0L,
)

/**
 * Penyimpanan permanen Resource Lirik Tambahan (`filesDir/mupa_lyrics_resources.json`).
 * Setelah diunduh/ditambahkan (butuh internet 1× saat verifikasi), resource bertahan permanen
 * dan otomatis ikut tampil di lembar `Sumber Lirik` pemutar.
 */
@Singleton
class MupaLyricsResourceStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val simpMusicProvider: SimpMusicLyricsProvider,
) {
    private val storeFile: File = File(context.filesDir, FILE_NAME)
    private val stateLock = Any()
    private val _resources = MutableStateFlow<List<MupaLyricsResourceEntry>>(emptyList())
    val resources: StateFlow<List<MupaLyricsResourceEntry>> = _resources.asStateFlow()

    init {
        activeInstance = this
        _resources.value = readFromDisk()
    }

    fun activeDynamicProviders(): List<LyricsProvider> =
        _resources.value
            .filter { it.enabled && it.baseUrl.startsWith("https://") }
            .mapIndexed { idx, entry ->
                val basePriority = when (entry.protocol) {
                    LyricsResourceProtocol.BETTERLYRICS_TTML -> 16
                    LyricsResourceProtocol.YOULYPLUS_MIRROR -> 17
                    LyricsResourceProtocol.SIMPMUSIC_API -> 27
                    LyricsResourceProtocol.LRCLIB_MIRROR -> 31
                }
                CustomResourceLyricsProvider(
                    entry = entry,
                    priority = basePriority + idx,
                    httpClient = httpClient,
                    simpMusicProvider = simpMusicProvider,
                )
            }

    fun labelForProviderId(providerId: String): String? =
        _resources.value.firstOrNull { it.id == providerId }?.name

    /**
     * Mengunduh & memverifikasi paket resource kurasi (SimpMusic + YouLyPlus + BetterLyrics mirror cadangan)
     * menggunakan koneksi internet lalu menyimpannya permanen ke disk.
     */
    suspend fun downloadCuratedPack(): Result<Int> = withContext(Dispatchers.IO) {
        val probeClient = httpClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()

        val now = System.currentTimeMillis()
        val curated = listOf(
            MupaLyricsResourceEntry(
                id = "res_betterlyrics_ttml",
                name = "Apple Music · BetterLyrics",
                protocol = LyricsResourceProtocol.BETTERLYRICS_TTML,
                baseUrl = "https://lyrics-api.boidu.dev",
                enabled = true,
                verifiedAtMs = now,
            ),
            MupaLyricsResourceEntry(
                id = "res_youlyplus_binimum",
                name = "YouLyPlus Binimum",
                protocol = LyricsResourceProtocol.YOULYPLUS_MIRROR,
                baseUrl = "https://lyricsplus.binimum.org",
                enabled = true,
                verifiedAtMs = now,
            ),
            MupaLyricsResourceEntry(
                id = "res_simpmusic_alt",
                name = "SimpMusic Resource",
                protocol = LyricsResourceProtocol.SIMPMUSIC_API,
                baseUrl = "https://api-lyrics.simpmusic.org",
                enabled = true,
                verifiedAtMs = now,
            ),
        )

        val verified = curated.filter { entry ->
            probeEntryAlive(probeClient, entry)
        }
        if (verified.isEmpty()) {
            return@withContext Result.failure(IOException("Server resource tidak merespons"))
        }

        synchronized(stateLock) {
            val currentById = _resources.value.associateBy { it.id }.toMutableMap()
            verified.forEach { entry ->
                val existing = currentById[entry.id]
                currentById[entry.id] = if (existing != null) entry.copy(enabled = existing.enabled) else entry
            }
            val merged = currentById.values.toList()
            persistToDisk(merged)
            _resources.value = merged
        }
        Result.success(verified.size)
    }

    suspend fun addCustomResource(
        name: String,
        protocol: LyricsResourceProtocol,
        rawBaseUrl: String,
    ): Result<MupaLyricsResourceEntry> = withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(36)
        val cleanUrl = rawBaseUrl.trim().trimEnd('/')
        if (cleanName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Nama resource kosong"))
        }
        val parsedUrl = cleanUrl.toHttpUrlOrNull()
        if (parsedUrl == null || !cleanUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("URL wajib HTTPS valid"))
        }
        val slug = cleanName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "custom" }
        val urlHash = Integer.toHexString(cleanUrl.hashCode()).takeLast(6)
        val entry = MupaLyricsResourceEntry(
            id = "res_${slug}_$urlHash",
            name = cleanName,
            protocol = protocol,
            baseUrl = cleanUrl,
            enabled = true,
            verifiedAtMs = System.currentTimeMillis(),
        )
        synchronized(stateLock) {
            val updated = _resources.value.filterNot { it.id == entry.id } + entry
            persistToDisk(updated)
            _resources.value = updated
        }
        Result.success(entry)
    }

    fun setEnabled(id: String, enabled: Boolean) {
        synchronized(stateLock) {
            val updated = _resources.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
            persistToDisk(updated)
            _resources.value = updated
        }
    }

    fun removeResource(id: String) {
        synchronized(stateLock) {
            val updated = _resources.value.filterNot { it.id == id }
            persistToDisk(updated)
            _resources.value = updated
        }
    }

    private suspend fun probeEntryAlive(client: OkHttpClient, entry: MupaLyricsResourceEntry): Boolean {
        val probeUrl = when (entry.protocol) {
            LyricsResourceProtocol.SIMPMUSIC_API -> "${entry.baseUrl}/v1/MURua52_YPg"
            LyricsResourceProtocol.BETTERLYRICS_TTML -> "${entry.baseUrl}/getLyrics?s=My+Ordinary+Life&a=The+Living+Tombstone&d=231"
            LyricsResourceProtocol.YOULYPLUS_MIRROR -> "${entry.baseUrl}/v2/lyrics/get?title=My+Ordinary+Life&artist=The+Living+Tombstone&duration=231"
            LyricsResourceProtocol.LRCLIB_MIRROR -> "${entry.baseUrl}/api/search?q=My+Ordinary+Life"
        }
        val req = Request.Builder()
            .url(probeUrl)
            .header("User-Agent", if (entry.protocol == LyricsResourceProtocol.SIMPMUSIC_API) SIMP_MUSIC_UA else MUPA_EXT_LYRICS_UA)
            .header("Accept", "application/json")
            .build()
        return runSuspendCatching {
            client.newCall(req).awaitResponse().use { it.code in 200..299 }
        }.getOrDefault(false)
    }

    private fun readFromDisk(): List<MupaLyricsResourceEntry> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(storeFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val baseUrl = o.optString("baseUrl").takeIf { it.startsWith("https://") } ?: continue
                    add(
                        MupaLyricsResourceEntry(
                            id = id,
                            name = name,
                            protocol = LyricsResourceProtocol.fromId(o.optString("protocol")),
                            baseUrl = baseUrl,
                            enabled = o.optBoolean("enabled", true),
                            verifiedAtMs = o.optLong("verifiedAtMs", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistToDisk(items: List<MupaLyricsResourceEntry>) {
        quietly {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("name", item.name)
                        put("protocol", item.protocol.id)
                        put("baseUrl", item.baseUrl)
                        put("enabled", item.enabled)
                        put("verifiedAtMs", item.verifiedAtMs)
                    },
                )
            }
            val tmp = File(storeFile.parentFile, "$FILE_NAME.${System.nanoTime()}.tmp")
            try {
                java.io.FileOutputStream(tmp).use { fos ->
                    fos.write(arr.toString().toByteArray(Charsets.UTF_8))
                    fos.fd.sync()
                }
                if (!tmp.renameTo(storeFile)) {
                    storeFile.writeText(arr.toString(), Charsets.UTF_8)
                }
            } finally {
                if (tmp.exists()) quietly { tmp.delete() }
            }
        }
    }

    companion object {
        private const val FILE_NAME = "mupa_lyrics_resources.json"

        @Volatile
        var activeInstance: MupaLyricsResourceStore? = null
            private set
    }
}

/**
 * Adapter penyedia lirik dinamis untuk entri [MupaLyricsResourceEntry] (100% Pure Kotlin, zero eval).
 */
internal class CustomResourceLyricsProvider(
    private val entry: MupaLyricsResourceEntry,
    override val priority: Int,
    httpClient: OkHttpClient,
    private val simpMusicProvider: SimpMusicLyricsProvider,
) : LyricsProvider {

    override val providerId: String = entry.id
    override val providerLabel: String = entry.name

    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val cleanTitle = TrackDisplayRules.cleanTitleForLyrics(request.title).ifBlank { request.title.trim() }
        val cleanArtist = LrcLibLyricsProvider.cleanArtistForLyrics(request.artistName)
        val durationSec = if (request.durationMs > 0L) (request.durationMs / 1_000L).toInt() else 0

        when (entry.protocol) {
            LyricsResourceProtocol.SIMPMUSIC_API ->
                simpMusicProvider.fetchFromBase(request, entry.baseUrl, providerId, providerLabel)

            LyricsResourceProtocol.YOULYPLUS_MIRROR -> {
                val baseHttp = entry.baseUrl.toHttpUrlOrNull()
                    ?: return@withContext Result.failure(StreamingError.Unavailable("URL mirror tidak valid"))
                val url = baseHttp.newBuilder()
                    .addPathSegments("v2/lyrics/get")
                    .addQueryParameter("title", cleanTitle)
                    .addQueryParameter("artist", cleanArtist)
                    .apply { if (durationSec > 0) addQueryParameter("duration", durationSec.toString()) }
                    .build()
                val req = Request.Builder().url(url).header("User-Agent", MUPA_EXT_LYRICS_UA).build()
                val body = runSuspendCatching {
                    client.newCall(req).awaitResponse().use { r ->
                        if (r.code !in 200..299) throw IOException("HTTP ${r.code}")
                        r.body?.string().orEmpty()
                    }
                }.getOrElse { return@withContext Result.failure(StreamingError.Unavailable(it.message ?: "Gagal")) }

                val parsed = LyricsPlusParser.parse(body)
                if (parsed == null || parsed.parsed.lines.isEmpty()) {
                    return@withContext Result.failure(StreamingError.Unavailable("Kosong"))
                }
                val metaTitle = parsed.metadataTitle?.trim().orEmpty()
                val metaArtist = parsed.metadataArtist?.trim().orEmpty()
                if (metaTitle.isNotEmpty() && !LrcLibLyricsProvider.isTitleMatchStrict(cleanTitle, metaTitle)) {
                    return@withContext Result.failure(StreamingError.Unavailable("Judul tidak cocok"))
                }
                if (cleanArtist.isNotBlank() && metaArtist.isNotEmpty() &&
                    !LrcLibLyricsProvider.isArtistMatchStrict(cleanArtist, metaArtist)
                ) {
                    return@withContext Result.failure(StreamingError.Unavailable("Artis tidak cocok"))
                }
                val lastEndMs = parsed.parsed.lines.maxOfOrNull { line ->
                    line.wordTimings.maxOfOrNull { it.endMs } ?: line.endTimestampMs ?: line.timestampMs
                } ?: 0L
                if (parsed.parsed.isSynced && request.durationMs >= 60_000L && lastEndMs > request.durationMs + 8_000L) {
                    return@withContext Result.failure(StreamingError.Unavailable("Durasi tidak cocok"))
                }
                Result.success(
                    LyricsDocument(
                        lines = parsed.parsed.lines,
                        rawText = EnhancedLrcCodec.encode(parsed.parsed.lines, parsed.parsed.isSynced),
                        isSynced = parsed.parsed.isSynced,
                        providerId = providerId,
                        providerLabel = providerLabel,
                    ),
                )
            }

            LyricsResourceProtocol.BETTERLYRICS_TTML -> {
                val baseHttp = entry.baseUrl.toHttpUrlOrNull()
                    ?: return@withContext Result.failure(StreamingError.Unavailable("URL TTML tidak valid"))
                val url = baseHttp.newBuilder()
                    .addPathSegment("getLyrics")
                    .addQueryParameter("s", cleanTitle)
                    .addQueryParameter("a", cleanArtist)
                    .apply { if (durationSec > 0) addQueryParameter("d", durationSec.toString()) }
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", MUPA_EXT_LYRICS_UA)
                    .header("Origin", "https://music.youtube.com")
                    .header("Referer", "https://music.youtube.com/")
                    .build()
                val body = runSuspendCatching {
                    client.newCall(req).awaitResponse().use { r ->
                        if (r.code !in 200..299) throw IOException("HTTP ${r.code}")
                        r.body?.string().orEmpty()
                    }
                }.getOrElse { return@withContext Result.failure(StreamingError.Unavailable(it.message ?: "Gagal")) }

                val ttml = runCatching {
                    json.parseToJsonElement(body).jsonObject["ttml"]?.jsonPrimitive?.contentOrNull
                }.getOrNull().orEmpty()
                val parsed = TtmlLyricsParser.parse(ttml)
                if (parsed.lines.isEmpty()) {
                    return@withContext Result.failure(StreamingError.Unavailable("Kosong"))
                }
                val lastEndMs = parsed.lines.maxOfOrNull { line ->
                    line.wordTimings.maxOfOrNull { it.endMs } ?: line.endTimestampMs ?: line.timestampMs
                } ?: 0L
                if (parsed.isSynced && request.durationMs >= 60_000L && lastEndMs > request.durationMs + 8_000L) {
                    return@withContext Result.failure(StreamingError.Unavailable("Durasi tidak cocok"))
                }
                Result.success(
                    LyricsDocument(
                        lines = parsed.lines,
                        rawText = EnhancedLrcCodec.encode(parsed.lines, parsed.isSynced),
                        isSynced = parsed.isSynced,
                        providerId = providerId,
                        providerLabel = providerLabel,
                    ),
                )
            }

            LyricsResourceProtocol.LRCLIB_MIRROR -> {
                val baseHttp = entry.baseUrl.toHttpUrlOrNull()
                    ?: return@withContext Result.failure(StreamingError.Unavailable("URL LRCLIB mirror tidak valid"))
                val url = baseHttp.newBuilder()
                    .addPathSegments("api/search")
                    .addQueryParameter("track_name", cleanTitle)
                    .apply { if (cleanArtist.isNotBlank()) addQueryParameter("artist_name", cleanArtist) }
                    .build()
                val req = Request.Builder().url(url).header("User-Agent", MUPA_EXT_LYRICS_UA).build()
                val body = runSuspendCatching {
                    client.newCall(req).awaitResponse().use { r ->
                        if (r.code !in 200..299) throw IOException("HTTP ${r.code}")
                        r.body?.string().orEmpty()
                    }
                }.getOrElse { return@withContext Result.failure(StreamingError.Unavailable(it.message ?: "Gagal")) }

                val arrObjs = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull().orEmpty()
                    .mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                val matched = LrcLibLyricsProvider.selectBestCandidate(
                    candidates = arrObjs,
                    targetDurationMs = request.durationMs,
                    expectedTitle = cleanTitle,
                    expectedArtist = cleanArtist,
                ) ?: return@withContext Result.failure(StreamingError.Unavailable("Tidak cocok"))
                Result.success(
                    matched.copy(
                        providerId = providerId,
                        providerLabel = providerLabel,
                    ),
                )
            }
        }
    }
}
