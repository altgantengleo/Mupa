package com.xeno.mupa.data.streaming

import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mupa v4.1.0 — Klien Dual-Mode ListenBrainz (100% Pure Kotlin, 0 dependency berat):
 * 1. Mode Publik (0 Login): Mengambil rilis segar global (`fresh-releases`) sebagai pengaya Beranda anti-bubble.
 * 2. Mode Akun Opsional (User Token): Validasi token otomatis (`/1/validate-token`), scrobble `playing_now` & `single`,
 *    serta menarik playlist personal *Weekly Exploration* / *Daily Jams* langsung ke Beranda Mupa.
 */
@Singleton
class ListenBrainzClient @Inject constructor(
    baseClient: OkHttpClient,
) {
    data class TrackSeedQuery(
        val title: String,
        val artist: String,
        val releaseDate: String? = null,
    )

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var cachedFreshReleases: List<TrackSeedQuery> = emptyList()

    @Volatile
    private var freshReleasesFetchedAtMs: Long = 0L

    /**
     * Validasi User Token ListenBrainz dan mengembalikan `user_name` resmi.
     */
    suspend fun validateToken(rawToken: String): Result<String> = withContext(Dispatchers.IO) {
        val token = rawToken.trim()
        if (token.length < 12) {
            return@withContext Result.failure(IllegalArgumentException("Token ListenBrainz terlalu pendek"))
        }
        runSuspendCatching {
            val req = Request.Builder()
                .url("$BASE_URL/1/validate-token")
                .header("Authorization", "Token $token")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).awaitResponse().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                val valid = obj["valid"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() == true
                val user = obj["user_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (!valid || user.isBlank()) error("Token tidak valid di ListenBrainz")
                user
            }
        }
    }

    /**
     * Mengirim status `playing_now` (non-blocking, best-effort).
     */
    suspend fun submitPlayingNow(token: String, track: Track): Result<Unit> = withContext(Dispatchers.IO) {
        if (token.isBlank() || track.title.isBlank()) return@withContext Result.success(Unit)
        val payload = buildJsonObject {
            put("listen_type", "playing_now")
            put(
                "payload",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            putJsonObject("track_metadata") {
                                put("artist_name", track.artistName.ifBlank { "Unknown Artist" })
                                put("track_name", track.title)
                                track.albumTitle?.takeIf { it.isNotBlank() }?.let { put("release_name", it) }
                                putJsonObject("additional_info") {
                                    put("media_player", "Mupa by KOVA")
                                    put("submission_client", "Mupa Android")
                                    if (track.durationMs > 0L) put("duration_ms", track.durationMs)
                                }
                            }
                        },
                    )
                },
            )
        }
        postListenPayload(token.trim(), payload.toString())
    }

    /**
     * Mengirim scrobble permanen (`single`) setelah lagu terputar >= 50% atau >= 4 menit.
     */
    suspend fun submitSingleListen(
        token: String,
        track: Track,
        listenedAtEpochSec: Long = System.currentTimeMillis() / 1000L,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (token.isBlank() || track.title.isBlank()) return@withContext Result.success(Unit)
        val payload = buildJsonObject {
            put("listen_type", "single")
            put(
                "payload",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("listened_at", listenedAtEpochSec)
                            putJsonObject("track_metadata") {
                                put("artist_name", track.artistName.ifBlank { "Unknown Artist" })
                                put("track_name", track.title)
                                track.albumTitle?.takeIf { it.isNotBlank() }?.let { put("release_name", it) }
                                putJsonObject("additional_info") {
                                    put("media_player", "Mupa by KOVA")
                                    put("submission_client", "Mupa Android")
                                    if (track.durationMs > 0L) put("duration_ms", track.durationMs)
                                }
                            }
                        },
                    )
                },
            )
        }
        postListenPayload(token.trim(), payload.toString())
    }

    /**
     * Mode Publik (0 Login): Rilisan segar dunia 14 hari terakhir dari ListenBrainz Open Graph (cache 6 jam).
     */
    suspend fun fetchFreshReleases(days: Int = 14, limit: Int = 18): List<TrackSeedQuery> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedFreshReleases.isNotEmpty() && (now - freshReleasesFetchedAtMs) < FRESH_CACHE_TTL_MS) {
            return@withContext cachedFreshReleases.take(limit)
        }
        val fetched = runSuspendCatching {
            val req = Request.Builder()
                .url("$BASE_URL/1/explore/fresh-releases/?days=$days&sort=release_date&past=true&future=false")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                val releases = json.parseToJsonElement(body).jsonObject["payload"]
                    ?.jsonObject?.get("releases")
                    ?.jsonArray.orEmpty()
                val out = ArrayList<TrackSeedQuery>(48)
                val seenArtists = HashSet<String>()
                for (el in releases) {
                    if (out.size >= 48) break
                    val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
                    val title = obj["release_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val artist = obj["artist_credit_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val relType = obj["release_group_primary_type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val date = obj["release_date"]?.jsonPrimitive?.contentOrNull
                    if (title.isBlank() || artist.isBlank()) continue
                    if (artist.equals("Various Artists", ignoreCase = true)) continue
                    if (relType.isNotBlank() && !relType.equals("Single", true) && !relType.equals("Album", true) && !relType.equals("EP", true)) {
                        continue
                    }
                    if (!seenArtists.add(artist.lowercase())) continue
                    out.add(TrackSeedQuery(title = title, artist = artist, releaseDate = date))
                }
                out
            }
        }.getOrDefault(emptyList())

        if (fetched.isNotEmpty()) {
            cachedFreshReleases = fetched
            freshReleasesFetchedAtMs = now
        }
        fetched.take(limit)
    }

    /**
     * Mode Akun Opsional: Menarik daftar lagu *Weekly Exploration* atau *Daily Jams* milik user ListenBrainz.
     */
    suspend fun fetchWeeklyExplorationSeeds(
        username: String,
        token: String,
        limit: Int = 14,
    ): Pair<String, List<TrackSeedQuery>>? = withContext(Dispatchers.IO) {
        val cleanUser = username.trim()
        if (cleanUser.isBlank()) return@withContext null
        runSuspendCatching {
            val encodedUser = URLEncoder.encode(cleanUser, "UTF-8")
            val listReq = Request.Builder()
                .url("$BASE_URL/1/user/$encodedUser/playlists/createdfor?count=10")
                .header("User-Agent", USER_AGENT)
                .apply {
                    if (token.isNotBlank()) header("Authorization", "Token ${token.trim()}")
                }
                .get()
                .build()
            val pickedPlaylist = client.newCall(listReq).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val playlists = json.parseToJsonElement(body).jsonObject["playlists"]?.jsonArray.orEmpty()
                val candidates = playlists.mapNotNull { el ->
                    val pl = runCatching { el.jsonObject["playlist"]?.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val title = pl["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val identifier = pl["identifier"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val mbid = identifier.substringAfterLast('/').trim()
                    if (mbid.length < 10) null else title to mbid
                }
                candidates.firstOrNull { it.first.contains("Weekly Exploration", ignoreCase = true) }
                    ?: candidates.firstOrNull { it.first.contains("Daily Jams", ignoreCase = true) }
                    ?: candidates.firstOrNull()
            } ?: return@runSuspendCatching null

            val (plTitle, mbid) = pickedPlaylist
            val detailReq = Request.Builder()
                .url("$BASE_URL/1/playlist/$mbid")
                .header("User-Agent", USER_AGENT)
                .apply {
                    if (token.isNotBlank()) header("Authorization", "Token ${token.trim()}")
                }
                .get()
                .build()
            val seeds = client.newCall(detailReq).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                val tracks = json.parseToJsonElement(body).jsonObject["playlist"]
                    ?.jsonObject?.get("track")
                    ?.jsonArray.orEmpty()
                tracks.mapNotNull { el ->
                    val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val t = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val a = obj["creator"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (t.isBlank() || a.isBlank()) null else TrackSeedQuery(title = t, artist = a)
                }.take(limit)
            }
            if (seeds.isEmpty()) null else (plTitle.ifBlank { "Weekly Exploration" } to seeds)
        }.getOrNull()
    }

    private suspend fun postListenPayload(token: String, bodyJson: String): Result<Unit> = runSuspendCatching {
        val req = Request.Builder()
            .url("$BASE_URL/1/submit-listens")
            .header("Authorization", "Token $token")
            .header("User-Agent", USER_AGENT)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).awaitResponse().use { resp ->
            if (!resp.isSuccessful) error("ListenBrainz submit HTTP ${resp.code}")
        }
    }

    companion object {
        private const val BASE_URL = "https://api.listenbrainz.org"
        private const val USER_AGENT = "MupaAndroid/4.1.0 (https://github.com/altgantengleo/Mupa)"
        private const val FRESH_CACHE_TTL_MS = 6L * 60L * 60L * 1_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
