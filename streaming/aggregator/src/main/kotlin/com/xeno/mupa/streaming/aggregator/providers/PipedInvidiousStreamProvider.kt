package com.xeno.mupa.streaming.aggregator.providers

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.streaming.api.AudioQualityPreference
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.monotonicMillis
import com.xeno.mupa.streaming.api.remainingBudgetMs
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Jaring pengaman audio stream global v3.5 berbasis multi-instance publik Piped & Invidious.
 * Aktif otomatis bila InnerTube + NewPipe terkena rate-limit/geo-block/HTTP 403,
 * dengan prioritas audio/mp4 (AAC-LC aman Android 16) dan rotasi instance sehat.
 */
class PipedInvidiousStreamProvider(
    baseClient: OkHttpClient,
) : StreamingAudioProvider {

    override val providerId: String = "piped_invidious"
    override val priority: Int = 15
    override val supportsDirectTrackId: Boolean = true

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(3_000, TimeUnit.MILLISECONDS)
        .readTimeout(3_800, TimeUnit.MILLISECONDS)
        .callTimeout(4_500, TimeUnit.MILLISECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val hostCooldownUntilMs = ConcurrentHashMap<String, Long>()

    private fun isHostHealthy(host: String): Boolean {
        val until = hostCooldownUntilMs[host] ?: return true
        return System.currentTimeMillis() >= until
    }

    private fun markHostFailed(host: String) {
        hostCooldownUntilMs[host] = System.currentTimeMillis() + HOST_COOLDOWN_MS
    }

    private fun markHostHealthy(host: String) {
        hostCooldownUntilMs.remove(host)
    }

    override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> =
        resolveAudio(request, monotonicMillis() + DEFAULT_FALLBACK_BUDGET_MS)

    override suspend fun resolveAudio(
        request: StreamLookupRequest,
        deadlineMs: Long,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        val totalRemaining = remainingBudgetMs(deadlineMs)
        if (totalRemaining <= 250L) {
            return@withContext Result.failure(StreamingError.Network("Sisa budget tidak cukup untuk Piped/Invidious"))
        }

        val directId = extractYouTubeVideoId(request.trackId)
            ?: VerifiedStreamIdStore.getOrLoad(request.trackId)
        val videoId = directId ?: run {
            val searchBudget = minOf(2_200L, remainingBudgetMs(deadlineMs))
            if (searchBudget <= 250L) null else withTimeoutOrNull(searchBudget) { searchVideoIdViaPiped(request) }
        } ?: return@withContext Result.failure(
            StreamingError.Unavailable("Video ID cocok tidak ditemukan di Piped/Invidious"),
        )

        val raceBudget = minOf(3_800L, remainingBudgetMs(deadlineMs))
        if (raceBudget <= 250L) {
            return@withContext Result.failure(StreamingError.Network("Sisa budget tidak cukup untuk race Piped/Invidious"))
        }

        // v4.0.0 -> v8.2: Health-Ranked Parallel Race terikat sisa deadline tunggal
        val healthyPiped = PIPED_INSTANCES.filter(::isHostHealthy).ifEmpty { PIPED_INSTANCES.take(2) }
        val healthyInvidious = INVIDIOUS_INSTANCES.filter(::isHostHealthy).ifEmpty { INVIDIOUS_INSTANCES.take(1) }

        val tasks: List<Pair<String, suspend () -> ResolvedStream?>> =
            healthyPiped.take(2).map { host -> host to suspend { fetchFromPiped(host, videoId, request.quality) } } +
                healthyInvidious.take(2).map { host -> host to suspend { fetchFromInvidious(host, videoId, request.quality) } }

        val winner = withTimeoutOrNull(raceBudget) {
            coroutineScope {
                val channel = Channel<ResolvedStream?>(capacity = tasks.size)
                tasks.forEach { (host, fetcher) ->
                    launch(Dispatchers.IO) {
                        val res = fetcher()
                        if (res != null) {
                            markHostHealthy(host)
                        } else {
                            markHostFailed(host)
                        }
                        channel.trySend(res)
                    }
                }
                var found: ResolvedStream? = null
                repeat(tasks.size) {
                    val candidate = channel.receive()
                    if (candidate != null && found == null) {
                        found = candidate
                        coroutineContext.cancelChildren()
                        return@coroutineScope found
                    }
                }
                found
            }
        }

        if (winner != null) {
            Result.success(winner)
        } else {
            Result.failure(StreamingError.Network("Seluruh instance fallback Piped/Invidious tidak merespons"))
        }
    }

    private fun extractYouTubeVideoId(rawId: String): String? {
        if (rawId.startsWith("dz_") || rawId.startsWith("it_") || rawId.startsWith("au_")) return null
        val cleaned = rawId.removePrefix("yt_").trim()
        return if (YT_ID_REGEX.matches(cleaned)) cleaned else null
    }

    private suspend fun searchVideoIdViaPiped(request: StreamLookupRequest): String? {
        val q = listOf(request.artistName.trim(), request.title.trim()).filter { it.isNotBlank() }.joinToString(" ")
        if (q.isBlank()) return null
        val normTitle = normalizeTokens(request.title)
        val normArtist = normalizeTokens(request.artistName)
        val targetIsAlt = isAlternateTitle(request.title)
        val encoded = URLEncoder.encode(q, "UTF-8")
        val healthySearchHosts = PIPED_INSTANCES.filter(::isHostHealthy).ifEmpty { PIPED_INSTANCES.take(2) }
        for (host in healthySearchHosts) {
            val hit = runSuspendCatching {
                val req = Request.Builder()
                    .url("$host/search?q=$encoded&filter=music_songs")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                client.newCall(req).awaitResponse().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    val root = json.parseToJsonElement(body).jsonObject
                    val items = root["items"]?.jsonArray ?: return@use null
                    var bestId: String? = null
                    var bestScore = -1f
                    for (el in items) {
                        val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
                        val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val idx = url.indexOf("v=")
                        val candId = if (idx >= 0) {
                            url.substring(idx + 2).take(11).takeIf { YT_ID_REGEX.matches(it) }
                        } else {
                            null
                        } ?: continue
                        val candTitleRaw = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val candUploader = obj["uploaderName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val candDurSec = obj["duration"]?.jsonPrimitive?.intOrNull ?: 0
                        if (!targetIsAlt && (isAlternateTitle(candTitleRaw) || isAlternateTitle(candUploader))) continue
                        if (request.durationMs > 0L && candDurSec > 0) {
                            val diffSec = kotlin.math.abs((request.durationMs / 1000L) - candDurSec)
                            if (diffSec > 18L) continue
                        }
                        val titleSim = tokenOverlap(normTitle, normalizeTokens(candTitleRaw))
                        if (normTitle.isNotEmpty() && titleSim < 0.60f) continue
                        // v4.1.0: Cocokkan artis pada uploaderName saja (mencegah "(Coldplay Cover)" di judul lolos!)
                        val uploaderTokens = normalizeTokens(candUploader)
                        val artistSim = if (normArtist.isNotEmpty()) {
                            tokenOverlap(normArtist, uploaderTokens)
                        } else {
                            0.6f
                        }
                        if (normArtist.isNotEmpty() && artistSim < 0.50f) continue
                        val score = titleSim * 0.65f + artistSim * 0.35f
                        if (score > bestScore) {
                            bestScore = score
                            bestId = candId
                        }
                    }
                    bestId
                }
            }.getOrNull()
            if (hit != null) return hit
        }
        return null
    }

    private fun normalizeTokens(raw: String): Set<String> = raw
        .lowercase()
        .replace(Regex("""\([^)]*\)|\[[^]]*]"""), " ")
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .split(Regex("""\s+"""))
        .filter { tok -> tok.length >= 2 || tok.any { it.code >= 0x3040 } }
        .toSet()

    private fun tokenOverlap(expected: Set<String>, actual: Set<String>): Float {
        if (expected.isEmpty() || actual.isEmpty()) return 0f
        val hits = expected.count { it in actual }
        return hits.toFloat() / expected.size.toFloat()
    }

    private fun isAlternateTitle(title: String): Boolean = ALT_VERSION_REGEX.containsMatchIn(title)

    private suspend fun fetchFromPiped(
        host: String,
        videoId: String,
        quality: AudioQualityPreference,
    ): ResolvedStream? = runSuspendCatching {
        val req = Request.Builder()
            .url("$host/streams/$videoId")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(req).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val audioStreams = root["audioStreams"]?.jsonArray ?: return@use null
            pickBestAudioCandidate(
                candidates = audioStreams.mapNotNull { parsePipedAudioItem(it.jsonObject) },
                quality = quality,
            )
        }
    }.getOrNull()

    private suspend fun fetchFromInvidious(
        host: String,
        videoId: String,
        quality: AudioQualityPreference,
    ): ResolvedStream? = runSuspendCatching {
        val req = Request.Builder()
            .url("$host/api/v1/videos/$videoId?fields=adaptiveFormats")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(req).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val formats = root["adaptiveFormats"]?.jsonArray ?: return@use null
            pickBestAudioCandidate(
                candidates = formats.mapNotNull { parseInvidiousAudioItem(it.jsonObject) },
                quality = quality,
            )
        }
    }.getOrNull()

    private data class AudioCandidate(
        val url: String,
        val mimeType: String,
        val bitrateBps: Int,
    )

    private fun parsePipedAudioItem(obj: JsonObject): AudioCandidate? {
        val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: return null
        val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (!mime.startsWith("audio/", ignoreCase = true)) return null
        val bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000
        return AudioCandidate(url = url, mimeType = mime.substringBefore(';').trim(), bitrateBps = bitrate)
    }

    private fun parseInvidiousAudioItem(obj: JsonObject): AudioCandidate? {
        val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: return null
        val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (!type.startsWith("audio/", ignoreCase = true)) return null
        val bitrate = obj["bitrate"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: obj["bitrate"]?.jsonPrimitive?.intOrNull
            ?: 128_000
        return AudioCandidate(url = url, mimeType = type.substringBefore(';').trim(), bitrateBps = bitrate)
    }

    private fun pickBestAudioCandidate(
        candidates: List<AudioCandidate>,
        quality: AudioQualityPreference,
    ): ResolvedStream? {
        if (candidates.isEmpty()) return null
        val chosen = when (quality) {
            AudioQualityPreference.LOW -> {
                // Hemat data: utamakan AAC ~48-80kbps
                candidates.minByOrNull { c ->
                    val aacPenalty = if (c.mimeType.contains("mp4", true)) 0 else 40_000
                    kotlin.math.abs(c.bitrateBps - 56_000) + aacPenalty
                }
            }
            else -> {
                // Stabilitas Android 16: beri bonus kuat ke audio/mp4 (AAC-LC) >= 90kbps dibanding WebM Opus
                candidates.maxByOrNull { c ->
                    val aacBonus = if (c.mimeType.contains("mp4", true) && c.bitrateBps >= 90_000) 60_000 else 0
                    c.bitrateBps + aacBonus
                }
            }
        } ?: return null

        return ResolvedStream(
            url = chosen.url,
            mimeType = chosen.mimeType,
            bitrateKbps = (chosen.bitrateBps / 1000).coerceAtLeast(32),
            expiresAtEpochMs = System.currentTimeMillis() + 3_600_000L,
            headers = mapOf("User-Agent" to USER_AGENT),
        )
    }

    private companion object {
        const val DEFAULT_FALLBACK_BUDGET_MS = 5_000L
        const val HOST_COOLDOWN_MS = 10 * 60_000L
        val YT_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        val ALT_VERSION_REGEX = Regex(
            pattern = """(?i)\b(cover|tribute|karaoke|instrumental|inst\.?|off[\s-]?vocal|remix|deep\s+house|arabic|originally\s+performed|made\s+popular\s+by|vocal\s+version|bootleg|rework|flip|edm|hardstyle|live|acoustic|piano|violin|orchestra|slowed|sped[\s-]?up|reverb|nightcore|8d|lofi|lo-fi|mashup|parody|ringtone)\b""",
        )
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        val PIPED_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.private.coffee",
        )
        val INVIDIOUS_INSTANCES = listOf(
            "https://inv.nadeko.net",
            "https://yewtu.be",
        )
    }
}
