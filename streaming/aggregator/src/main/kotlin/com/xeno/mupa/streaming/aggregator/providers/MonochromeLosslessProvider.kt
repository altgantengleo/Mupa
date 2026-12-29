package com.xeno.mupa.streaming.aggregator.providers

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.CrossProviderTrackMatcher
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.monotonicMillis
import com.xeno.mupa.streaming.api.remainingBudgetMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Penyedia Audio Lossless FLAC Opt-In (v4.7.0 — default OFF, 0 ms overhead saat mati).
 *
 * Mendukung dua protokol relay Hi-Fi/Monochrome tanpa dependensi baru:
 * 1. Protokol HiFi-API / Tidal Proxy: `GET /search/?s=` -> `GET /track/?id=&quality=LOSSLESS`
 *    (mendukung URL langsung, `OriginalTrackUrl`, maupun manifest Base64 BTS JSON).
 * 2. Protokol Monochrome REST: `GET /search/tracks?q=` -> `GET /track/{id}`
 *    (memvalidasi header `audio/flac` / magic `fLaC` via byte-range 0..31 + dukungan Bearer token opsional).
 *
 * Seluruh kandidat wajib lulus verifikasi `CrossProviderTrackMatcher.scoreCandidate >= 0.72f` (Zero-Wrong-Song)
 * dengan timeout cepat (2,8 dtk) agar fallback ke InnerTube selalu instan bila server komunitas sibuk/offline.
 */
class MonochromeLosslessProvider(
    httpClient: OkHttpClient,
    private val defaultBases: List<String> = DEFAULT_ENDPOINTS,
) : StreamingAudioProvider {

    override val providerId: String = PROVIDER_ID
    override val priority: Int = 1
    override val supportsDirectTrackId: Boolean = false

    private val json = Json { ignoreUnknownKeys = true }

    private val fastClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(2_500L, TimeUnit.MILLISECONDS)
        .readTimeout(2_800L, TimeUnit.MILLISECONDS)
        .writeTimeout(2_500L, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> =
        resolveAudio(request, monotonicMillis() + MAX_LOSSLESS_BUDGET_MS)

    override suspend fun resolveAudio(
        request: StreamLookupRequest,
        deadlineMs: Long,
    ): Result<ResolvedStream> {
        if (!MupaHyperEngineConfig.effectiveLosslessFlacEnabled) {
            return Result.failure(StreamingError.Unavailable("Lossless FLAC tidak aktif"))
        }
        val query = "${request.title} ${request.artistName}".trim()
        if (query.isBlank()) {
            return Result.failure(StreamingError.Unavailable("Query pencarian FLAC kosong"))
        }
        val budgetMs = minOf(MAX_LOSSLESS_BUDGET_MS, remainingBudgetMs(deadlineMs))
        if (budgetMs <= 200L) {
            return Result.failure(StreamingError.Network("Sisa budget tidak cukup untuk Lossless FLAC"))
        }

        val endpoints = buildCandidateEndpoints()
        val configuredToken = MupaHyperEngineConfig.losslessBearerToken.trim()
        val configuredBase = normalizeBaseUrl(MupaHyperEngineConfig.losslessServerUrl)
            .ifBlank { defaultBases.firstOrNull()?.let { normalizeBaseUrl(it) }.orEmpty() }

        return withTimeoutOrNull(budgetMs) {
            var lastErr: Throwable = StreamingError.Unavailable("Tidak ada server Lossless FLAC yang merespons")
            for (base in endpoints) {
                if (remainingBudgetMs(deadlineMs) <= 200L) break
                // Token milik server yang dipilih pengguna; jangan ikut dikirim ke server cadangan.
                val token = if (isSameOrigin(base, configuredBase)) configuredToken else ""
                // 1. Coba protokol HiFi-API (/search/?s= -> /track/?id=&quality=LOSSLESS)
                val hifiResult = resolveViaHiFiApi(base, query, request, token)
                if (hifiResult.isSuccess) return@withTimeoutOrNull hifiResult
                val hifiErr = hifiResult.exceptionOrNull()
                if (hifiErr is StreamingError.RateLimited) return@withTimeoutOrNull Result.failure(hifiErr)

                if (remainingBudgetMs(deadlineMs) <= 200L) {
                    lastErr = hifiErr ?: lastErr
                    break
                }
                // 2. Coba protokol Monochrome REST (/search/tracks?q= -> /track/{id})
                val monoResult = resolveViaMonochromeRest(base, query, request, token)
                if (monoResult.isSuccess) return@withTimeoutOrNull monoResult
                val monoErr = monoResult.exceptionOrNull()
                if (monoErr is StreamingError.RateLimited) return@withTimeoutOrNull Result.failure(monoErr)

                lastErr = monoErr ?: hifiErr ?: lastErr
            }
            Result.failure(lastErr)
        } ?: Result.failure(StreamingError.Network("Timeout Lossless FLAC (${budgetMs}ms)"))
    }

    /** Uji cepat server HiFi / Monochrome dari layar Pengaturan. */
    suspend fun probeServer(customUrl: String, bearerToken: String = ""): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(customUrl).ifBlank { defaultBases.firstOrNull().orEmpty() }
            if (base.isBlank()) return@withContext false to "URL server belum diisi"
            val q = URLEncoder.encode("Tulus", StandardCharsets.UTF_8.name())

            val hifiBody = executeGet("$base/search/?s=$q", bearerToken).getOrNull()
            if (hifiBody != null && parseHiFiSearchTracks(hifiBody).isNotEmpty()) {
                return@withContext true to "Terhubung (HiFi-API aktif)"
            }

            val monoBody = executeGet("$base/search/tracks?q=$q", bearerToken).getOrNull()
            if (monoBody != null) {
                val tracks = parseMonochromeSearchTracks(monoBody)
                if (tracks.isNotEmpty()) {
                    val sampleId = tracks.first().id
                    val probeCode = probeStreamRange("$base/track/$sampleId", bearerToken)
                    return@withContext when (probeCode) {
                        200, 206 -> true to "Terhubung (FLAC siap diputar)"
                        401, 403 -> false to "Katalog aktif, namun stream butuh sesi/token (HTTP $probeCode)"
                        else -> false to "Katalog aktif, namun stream tidak tersedia (HTTP $probeCode)"
                    }
                }
            }
            false to "Server tidak merespons atau tidak kompatibel — akan fallback otomatis ke standar"
        }

    private fun buildCandidateEndpoints(): List<String> {
        val list = ArrayList<String>(defaultBases.size + 1)
        val custom = normalizeBaseUrl(MupaHyperEngineConfig.losslessServerUrl)
        if (custom.isNotBlank()) list.add(custom)
        defaultBases.forEach { d ->
            val norm = normalizeBaseUrl(d)
            if (norm.isNotBlank() && norm !in list) list.add(norm)
        }
        return list
    }

    private suspend fun resolveViaHiFiApi(
        base: String,
        query: String,
        request: StreamLookupRequest,
        token: String,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val searchBody = executeGet("$base/search/?s=$encoded", token)
            .getOrElse { return@withContext Result.failure(it) }
        val candidates = parseHiFiSearchTracks(searchBody)
        val best = matchBestTrack(request, candidates)
            ?: return@withContext Result.failure(StreamingError.Unavailable("Lagu FLAC tidak cocok di HiFi-API"))

        val trackBody = executeGet("$base/track/?id=${best.id}&quality=LOSSLESS", token)
            .getOrElse { return@withContext Result.failure(it) }
        val streamUrl = extractHiFiStreamUrl(trackBody)
            ?: return@withContext Result.failure(StreamingError.ParseError("Manifest FLAC HiFi-API kosong"))

        // URL audio ditentukan respons server dan biasanya menunjuk CDN lain: token hanya untuk origin server.
        val headers = if (token.isNotBlank() && isSameOrigin(streamUrl, base)) mapOf("Authorization" to "Bearer $token") else emptyMap()
        Result.success(
            ResolvedStream(
                url = streamUrl,
                mimeType = "audio/flac",
                bitrateKbps = 1411,
                expiresAtEpochMs = System.currentTimeMillis() + 15 * 60_000L,
                headers = headers,
            ),
        )
    }

    private suspend fun resolveViaMonochromeRest(
        base: String,
        query: String,
        request: StreamLookupRequest,
        token: String,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val searchBody = executeGet("$base/search/tracks?q=$encoded", token)
            .getOrElse { return@withContext Result.failure(it) }
        val candidates = parseMonochromeSearchTracks(searchBody)
        val best = matchBestTrack(request, candidates)
            ?: return@withContext Result.failure(StreamingError.Unavailable("Lagu FLAC tidak cocok di Monochrome"))

        val streamUrl = "$base/track/${best.id}"
        val statusCode = probeStreamRange(streamUrl, token)
        if (statusCode != 200 && statusCode != 206) {
            return@withContext Result.failure(
                StreamingError.Unavailable("Stream Monochrome mengembalikan HTTP $statusCode"),
            )
        }

        val headers = if (token.isNotBlank()) mapOf("Authorization" to "Bearer $token") else emptyMap()
        Result.success(
            ResolvedStream(
                url = streamUrl,
                mimeType = "audio/flac",
                bitrateKbps = 1411,
                expiresAtEpochMs = System.currentTimeMillis() + 15 * 60_000L,
                headers = headers,
            ),
        )
    }

    private fun matchBestTrack(request: StreamLookupRequest, candidates: List<Track>): Track? {
        if (candidates.isEmpty()) return null
        val matched = CrossProviderTrackMatcher.findBestMatch(
            targetTrackId = request.trackId,
            targetTitle = request.title,
            targetArtist = request.artistName,
            targetDurationMs = request.durationMs,
            candidates = candidates,
        )
        return matched?.candidate
    }

    internal fun parseHiFiSearchTracks(rawJson: String): List<Track> = runCatching {
        val root = json.parseToJsonElement(rawJson)
        val obj = root as? JsonObject ?: return emptyList()
        val items: JsonArray = obj["items"]?.jsonArray
            ?: obj["data"]?.jsonObject?.get("items")?.jsonArray
            ?: obj["tracks"]?.jsonObject?.get("items")?.jsonArray
            ?: return emptyList()
        items.mapNotNull { elem ->
            val item = elem as? JsonObject ?: return@mapNotNull null
            val id = item["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val title = item["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val artist = item["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                ?: item["artists"]?.jsonArray?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                ?: ""
            val durationSec = item["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val durationMs = if (durationSec > 10_000.0) durationSec.toLong() else (durationSec * 1000.0).toLong()
            if (id.isBlank() || title.isBlank()) return@mapNotNull null
            Track(
                id = id,
                title = title,
                artistName = artist.trim(),
                durationMs = durationMs.coerceAtLeast(0L),
            )
        }
    }.getOrDefault(emptyList())

    internal fun parseMonochromeSearchTracks(rawJson: String): List<Track> = runCatching {
        val root = json.parseToJsonElement(rawJson) as? JsonObject ?: return emptyList()
        val tracks = root["tracks"]?.jsonArray ?: return emptyList()
        tracks.mapNotNull { elem ->
            val item = elem as? JsonObject ?: return@mapNotNull null
            val id = (item["trackId"] ?: item["id"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val title = item["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val artist = item["artistNames"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                ?.filter { it.isNotEmpty() }
                ?.joinToString(", ")
                .orEmpty()
            val durRaw = item["duration"]?.jsonPrimitive?.longOrNull ?: 0L
            val durationMs = if (durRaw > 10_000L) durRaw else durRaw * 1_000L
            if (id.isBlank() || title.isBlank()) return@mapNotNull null
            Track(
                id = id,
                title = title,
                artistName = artist,
                durationMs = durationMs.coerceAtLeast(0L),
            )
        }
    }.getOrDefault(emptyList())

    internal fun extractHiFiStreamUrl(rawJson: String): String? = runCatching {
        val root = json.parseToJsonElement(rawJson)
        val obj = when (root) {
            is JsonObject -> root["data"] as? JsonObject ?: root
            is JsonArray -> root.mapNotNull { it as? JsonObject }.firstOrNull {
                it.containsKey("OriginalTrackUrl") || it.containsKey("manifest") || it.containsKey("url")
            }
            else -> null
        } ?: return null

        val direct = obj["OriginalTrackUrl"]?.jsonPrimitive?.contentOrNull
            ?: obj["url"]?.jsonPrimitive?.contentOrNull
        if (!direct.isNullOrBlank() && direct.startsWith("http", ignoreCase = true) && !direct.contains("listen.tidal.com")) {
            return direct
        }

        val manifestB64 = obj["manifest"]?.jsonPrimitive?.contentOrNull ?: return null
        val decoded = String(Base64.getDecoder().decode(manifestB64), StandardCharsets.UTF_8)
        val manifestObj = json.parseToJsonElement(decoded) as? JsonObject ?: return null
        manifestObj["urls"]?.jsonArray
            ?.firstOrNull()
            ?.jsonPrimitive
            ?.contentOrNull
            ?.takeIf { it.startsWith("http", ignoreCase = true) }
    }.getOrNull()

    private suspend fun executeGet(url: String, token: String): Result<String> {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Mupa/4.7 (Android)")
        if (token.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        return try {
            fastClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
                if (resp.code == 429) {
                    return Result.failure(
                        StreamingError.RateLimited(
                            retryAfterSeconds = resp.header("Retry-After")?.toLongOrNull(),
                        ),
                    )
                }
                if (resp.code in 400..404) {
                    return Result.failure(StreamingError.Unavailable("HTTP ${resp.code}"))
                }
                if (!resp.isSuccessful) {
                    return Result.failure(StreamingError.Network("HTTP ${resp.code}"))
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) Result.failure(StreamingError.ParseError("Body kosong"))
                else Result.success(body)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(StreamingError.Network("Gagal menghubungi server Lossless: ${t.message}", t))
        }
    }

    private suspend fun probeStreamRange(url: String, token: String): Int {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-31")
            .header("User-Agent", "Mupa/4.7 (Android)")
        if (token.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        return try {
            fastClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return resp.code
                val ct = resp.header("Content-Type")?.lowercase().orEmpty()
                if (ct.startsWith("text/") || ct.contains("json")) return 415
                val bytes = resp.body?.bytes() ?: return 502
                val isFlacMagic = bytes.size >= 4 &&
                    bytes[0] == 'f'.code.toByte() &&
                    bytes[1] == 'L'.code.toByte() &&
                    bytes[2] == 'a'.code.toByte() &&
                    bytes[3] == 'C'.code.toByte()
                if (isFlacMagic || ct.contains("audio/") || ct.contains("octet-stream")) resp.code else 415
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            0
        }
    }

    companion object {
        const val PROVIDER_ID = "monochrome"
        private const val MAX_LOSSLESS_BUDGET_MS: Long = 2_800L
        @Volatile
        var activeInstance: MonochromeLosslessProvider? = null
        val DEFAULT_ENDPOINTS = listOf(
            "https://tracks.monochrome.st",
        )

        internal fun isSameOrigin(a: String, b: String): Boolean {
            val left = a.toHttpUrlOrNull() ?: return false
            val right = b.toHttpUrlOrNull() ?: return false
            return left.scheme == right.scheme && left.host == right.host && left.port == right.port
        }

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
    }
}
