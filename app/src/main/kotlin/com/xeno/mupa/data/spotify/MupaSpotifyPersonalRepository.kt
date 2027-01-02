package com.xeno.mupa.data.spotify

import android.content.Context
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.RemoteAlbumItem
import com.xeno.mupa.streaming.api.SpotifyAuthConfig
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifyPersonalSnapshot(
    val recentlyPlayed: List<Track> = emptyList(),
    val topTracks: List<Track> = emptyList(),
    val topArtists: List<Artist> = emptyList(),
    val updatedAtMs: Long = 0L,
)

@Serializable
private data class CachedSpotifyTrack(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
)

@Serializable
private data class CachedSpotifyArtist(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
    val genre: String? = null,
)

@Serializable
private data class CachedSpotifyPersonalPayload(
    val recentlyPlayed: List<CachedSpotifyTrack> = emptyList(),
    val topTracks: List<CachedSpotifyTrack> = emptyList(),
    val topArtists: List<CachedSpotifyArtist> = emptyList(),
    val updatedAtMs: Long = 0L,
)

/**
 * Repositori Personal Spotify Ber-Cache (Mupa v5.9.0):
 * - Menyediakan "Lanjut dari Spotify" (`recently-played`), "Favoritmu di Spotify" (`top/tracks`, `top/artists`),
 *   serta helper `fetchSavedAlbums()` & `fetchFollowedArtists()` untuk Sync 1-Ketuk.
 * - Cache disk + RAM TTL 30 menit -> buka Beranda 0 ms, otomatis nonaktif di Mode Offline / Hemat Kuota.
 */
@Singleton
class MupaSpotifyPersonalRepository internal constructor(
    private val cacheFile: File,
    baseHttpClient: OkHttpClient,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val appContext: Context? = null,
) {
    @Inject
    constructor(
        @ApplicationContext appContext: Context,
        okHttpClient: OkHttpClient,
    ) : this(
        cacheFile = File(appContext.filesDir, "mupa_spotify_personal_cache.json"),
        baseHttpClient = okHttpClient,
        appContext = appContext.applicationContext ?: appContext,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    internal val httpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(1_500, TimeUnit.MILLISECONDS)
        .readTimeout(2_000, TimeUnit.MILLISECONDS)
        .callTimeout(2_500, TimeUnit.MILLISECONDS)
        .build()

    // Dedicated refresh client with realistic timeouts for multi-hop sp_dc + client-token refresh
    internal val refreshHttpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(8_000, TimeUnit.MILLISECONDS)
        .readTimeout(10_000, TimeUnit.MILLISECONDS)
        .callTimeout(12_000, TimeUnit.MILLISECONDS)
        .build()

    @Volatile
    private var apiBlockedUntilMs: Long = 0L

    private val _snapshot = MutableStateFlow(SpotifyPersonalSnapshot())
    val snapshot: StateFlow<SpotifyPersonalSnapshot> = _snapshot.asStateFlow()

    init {
        loadCacheFromDisk()
    }

    fun resetBlockCooldown() {
        apiBlockedUntilMs = 0L
    }

    suspend fun refreshIfStale(force: Boolean = false): SpotifyPersonalSnapshot = withContext(Dispatchers.IO) {
        if (!SpotifyAuthConfig.hasActiveToken()) {
            val ctx = appContext
            if (ctx != null && SpotifyAuthConfig.hasRefreshableCookie()) {
                val refreshed = MupaSpotifyAuthStore.refreshFromCookie(ctx, refreshHttpClient)
                if (refreshed) resetBlockCooldown()
            }
            if (!SpotifyAuthConfig.hasActiveToken()) {
                return@withContext _snapshot.value
            }
        }
        if (!force && clockMs() < apiBlockedUntilMs) {
            return@withContext _snapshot.value
        }
        if (!force && MupaHyperEngineConfig.effectiveDataSaverEnabled) {
            return@withContext _snapshot.value
        }
        val cur = _snapshot.value
        val age = clockMs() - cur.updatedAtMs
        if (!force && cur.updatedAtMs > 0L && age in 0L until CACHE_TTL_MS &&
            (cur.recentlyPlayed.isNotEmpty() || cur.topTracks.isNotEmpty())
        ) {
            return@withContext cur
        }

        val fresh = coroutineScope {
            val recentDef = async {
                executeGetJson("https://api.spotify.com/v1/me/player/recently-played?limit=15")
                    ?.let { parseRecentlyPlayed(it) }
            }
            val topTracksDef = async {
                executeGetJson("https://api.spotify.com/v1/me/top/tracks?time_range=short_term&limit=15")
                    ?.let { parseTopTracks(it) }
            }
            val topArtistsDef = async {
                executeGetJson("https://api.spotify.com/v1/me/top/artists?time_range=medium_term&limit=10")
                    ?.let { parseTopArtists(it) }
            }
            val recent = recentDef.await() ?: cur.recentlyPlayed
            val topTr = topTracksDef.await() ?: cur.topTracks
            val topArt = topArtistsDef.await() ?: cur.topArtists
            SpotifyPersonalSnapshot(
                recentlyPlayed = recent,
                topTracks = topTr,
                topArtists = topArt,
                updatedAtMs = clockMs(),
            )
        }
        if (fresh.recentlyPlayed.isNotEmpty() || fresh.topTracks.isNotEmpty() || fresh.topArtists.isNotEmpty()) {
            _snapshot.value = fresh
            saveCacheToDisk(fresh)
        }
        _snapshot.value
    }

    suspend fun fetchSavedAlbums(limit: Int = 30): List<RemoteAlbumItem> = withContext(Dispatchers.IO) {
        if (!SpotifyAuthConfig.hasActiveToken()) return@withContext emptyList()
        val safeLimit = limit.coerceIn(1, 50)
        val root = executeGetJson("https://api.spotify.com/v1/me/albums?limit=$safeLimit")
            ?: return@withContext emptyList()
        val items = root["items"]?.jsonArray ?: return@withContext emptyList()
        items.mapNotNull { el ->
            val album = (el as? JsonObject)?.get("album") as? JsonObject ?: return@mapNotNull null
            val id = album["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = album["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val artist = extractArtists(album["artists"] as? JsonArray)
            val cover = extractBestImage(album["images"] as? JsonArray)
            val year = album["release_date"]?.jsonPrimitive?.contentOrNull?.take(4)
            val count = album["total_tracks"]?.jsonPrimitive?.intOrNull ?: 0
            RemoteAlbumItem(
                id = "sp_alb_$id",
                title = title,
                artistName = artist,
                artworkUrl = cover,
                releaseType = "Album",
                releaseYear = year,
                trackCount = count,
            )
        }
    }

    suspend fun fetchFollowedArtists(limit: Int = 40): List<Artist> = withContext(Dispatchers.IO) {
        if (!SpotifyAuthConfig.hasActiveToken()) return@withContext emptyList()
        val safeLimit = limit.coerceIn(1, 50)
        val root = executeGetJson("https://api.spotify.com/v1/me/following?type=artist&limit=$safeLimit")
            ?: return@withContext emptyList()
        val items = root["artists"]?.jsonObject?.get("items")?.jsonArray ?: return@withContext emptyList()
        parseArtistsArray(items)
    }

    fun clearCache() {
        apiBlockedUntilMs = 0L
        _snapshot.value = SpotifyPersonalSnapshot()
        quietly { cacheFile.delete() }
    }

    internal fun parseRecentlyPlayed(root: JsonObject): List<Track> {
        val items = root["items"]?.jsonArray ?: return emptyList()
        val seen = HashSet<String>()
        return items.mapNotNull { el ->
            val trackObj = (el as? JsonObject)?.get("track") as? JsonObject ?: return@mapNotNull null
            val track = parseTrackObj(trackObj) ?: return@mapNotNull null
            if (seen.add(track.id)) track else null
        }
    }

    internal fun parseTopTracks(root: JsonObject): List<Track> {
        val items = root["items"]?.jsonArray ?: return emptyList()
        return items.mapNotNull { el -> (el as? JsonObject)?.let { parseTrackObj(it) } }
    }

    internal fun parseTopArtists(root: JsonObject): List<Artist> {
        val items = root["items"]?.jsonArray ?: return emptyList()
        return parseArtistsArray(items)
    }

    private fun parseTrackObj(obj: JsonObject): Track? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (title.isBlank()) return null
        val artist = extractArtists(obj["artists"] as? JsonArray)
        val albumObj = obj["album"] as? JsonObject
        val albumTitle = albumObj?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
        val cover = extractBestImage(albumObj?.get("images") as? JsonArray)
        val durationMs = obj["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L
        return Track(
            id = "sp_$id",
            title = title,
            artistName = artist,
            albumTitle = albumTitle,
            durationMs = durationMs,
            artworkUrl = cover,
            sourceType = AudioSourceType.STREAMING,
        )
    }

    private fun parseArtistsArray(items: JsonArray): List<Artist> = items.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (name.isBlank()) return@mapNotNull null
        val cover = extractBestImage(obj["images"] as? JsonArray)
        val genre = (obj["genres"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull
        Artist(
            id = "sp_art_$id",
            name = name,
            artworkUrl = cover,
            genre = genre,
        )
    }

    private suspend fun executeGetJson(url: String, allowRetryRefresh: Boolean = true): JsonObject? {
        val bearer = SpotifyAuthConfig.activeBearerToken() ?: return null
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $bearer")
            .header("Accept", "application/json")
            .header("app-platform", SpotifyAuthConfig.activeAppPlatform())
            .get()
        SpotifyAuthConfig.activeClientToken()?.let { reqBuilder.header("client-token", it) }
        SpotifyAuthConfig.activeAppVersion()?.let { reqBuilder.header("spotify-app-version", it) }
        val result = runSuspendCatching {
            httpClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
                if (resp.code == 401) {
                    return@use 401 to null
                }
                if (resp.code == 403 || resp.code == 429) {
                    val retrySec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(30L, 900L)
                    apiBlockedUntilMs = clockMs() + (retrySec?.times(1_000L) ?: (15 * 60 * 1_000L))
                    return@use resp.code to null
                }
                if (!resp.isSuccessful) return@use resp.code to null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use resp.code to null
                resp.code to json.parseToJsonElement(body).jsonObject
            }
        }.getOrNull() ?: return null

        if (result.first == 401) {
            val ctx = appContext
            if (allowRetryRefresh && ctx != null && SpotifyAuthConfig.hasRefreshableCookie()) {
                val refreshed = MupaSpotifyAuthStore.refreshFromCookie(ctx, refreshHttpClient)
                if (refreshed) {
                    resetBlockCooldown()
                    return executeGetJson(url, allowRetryRefresh = false)
                }
            }
            SpotifyAuthConfig.markTokenExpired()
            apiBlockedUntilMs = clockMs() + 15 * 60 * 1_000L
            return null
        }
        return result.second
    }

    private fun extractArtists(arr: JsonArray?): String {
        if (arr == null || arr.isEmpty()) return "Spotify"
        val names = arr.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim() }
            .filter { it.isNotBlank() }
        return if (names.isEmpty()) "Spotify" else names.joinToString(", ")
    }

    private fun extractBestImage(images: JsonArray?): String? {
        if (images == null || images.isEmpty()) return null
        val candidates = images.mapNotNull { it as? JsonObject }
        val preferred = candidates.firstOrNull { (it["width"]?.jsonPrimitive?.intOrNull ?: 0) in 300..700 }
            ?: candidates.firstOrNull()
        return preferred?.get("url")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
    }

    private fun loadCacheFromDisk() {
        quietly {
            if (!cacheFile.exists()) return
            val payload = json.decodeFromString<CachedSpotifyPersonalPayload>(cacheFile.readText(Charsets.UTF_8))
            _snapshot.value = SpotifyPersonalSnapshot(
                recentlyPlayed = payload.recentlyPlayed.map {
                    Track(
                        id = it.id,
                        title = it.title,
                        artistName = it.artistName,
                        albumTitle = it.albumTitle,
                        durationMs = it.durationMs,
                        artworkUrl = it.artworkUrl,
                        sourceType = AudioSourceType.STREAMING,
                    )
                },
                topTracks = payload.topTracks.map {
                    Track(
                        id = it.id,
                        title = it.title,
                        artistName = it.artistName,
                        albumTitle = it.albumTitle,
                        durationMs = it.durationMs,
                        artworkUrl = it.artworkUrl,
                        sourceType = AudioSourceType.STREAMING,
                    )
                },
                topArtists = payload.topArtists.map {
                    Artist(id = it.id, name = it.name, artworkUrl = it.artworkUrl, genre = it.genre)
                },
                updatedAtMs = payload.updatedAtMs,
            )
        }
    }

    private fun saveCacheToDisk(snap: SpotifyPersonalSnapshot) {
        quietly {
            val payload = CachedSpotifyPersonalPayload(
                recentlyPlayed = snap.recentlyPlayed.map {
                    CachedSpotifyTrack(it.id, it.title, it.artistName, it.albumTitle, it.durationMs, it.artworkUrl)
                },
                topTracks = snap.topTracks.map {
                    CachedSpotifyTrack(it.id, it.title, it.artistName, it.albumTitle, it.durationMs, it.artworkUrl)
                },
                topArtists = snap.topArtists.map {
                    CachedSpotifyArtist(it.id, it.name, it.artworkUrl, it.genre)
                },
                updatedAtMs = snap.updatedAtMs,
            )
            cacheFile.parentFile?.mkdirs()
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            tmp.writeText(json.encodeToString(payload), Charsets.UTF_8)
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(json.encodeToString(payload), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        internal const val CACHE_TTL_MS: Long = 30 * 60 * 1_000L
    }
}
