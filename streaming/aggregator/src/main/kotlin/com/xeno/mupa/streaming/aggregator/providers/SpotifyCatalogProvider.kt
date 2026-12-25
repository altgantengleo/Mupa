package com.xeno.mupa.streaming.aggregator.providers

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.ExtendedCollectionCatalogProvider
import com.xeno.mupa.streaming.api.RemoteAlbumItem
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.streaming.api.SpotifyAuthConfig
import com.xeno.mupa.streaming.api.StreamingCatalogProvider
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Penyedia Katalog Pencarian Spotify (Mupa v5.9.0):
 * - Aktif otomatis saat user sudah login Spotify (0 ms overhead bila belum login / token habis).
 * - Berjalan paralel bersama Deezer/iTunes/YTM dengan timeout ketat 2,5 detik.
 * - Menghasilkan metadata resmi bersih (judul tanpa "[Official MV]", cover HD 640px, album & durasi presisi);
 *   audio tetap diputar lewat Smart Offline-First -> InnerTube / YTM Premium 256k / Lossless FLAC.
 */
class SpotifyCatalogProvider(
    baseHttpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) : StreamingCatalogProvider, ExtendedCollectionCatalogProvider {

    override val providerId: String = PROVIDER_ID
    override val catalogPriority: Int = 5

    private val httpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(2_000, TimeUnit.MILLISECONDS)
        .readTimeout(2_500, TimeUnit.MILLISECONDS)
        .callTimeout(2_800, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun searchTracks(query: String, limit: Int): Result<List<Track>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty() || !SpotifyAuthConfig.hasActiveToken()) {
            return@withContext Result.success(emptyList())
        }
        val enc = URLEncoder.encode(clean, "UTF-8")
        val safeLimit = limit.coerceIn(1, 30)
        val root = executeGetJson("https://api.spotify.com/v1/search?q=$enc&type=track&limit=$safeLimit")
            ?: return@withContext Result.success(emptyList())
        val items = root["tracks"]?.jsonObject?.get("items")?.jsonArray ?: return@withContext Result.success(emptyList())
        Result.success(parseTracksArray(items))
    }

    override suspend fun searchArtists(query: String, limit: Int): Result<List<Artist>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty() || !SpotifyAuthConfig.hasActiveToken()) {
            return@withContext Result.success(emptyList())
        }
        val enc = URLEncoder.encode(clean, "UTF-8")
        val safeLimit = limit.coerceIn(1, 20)
        val root = executeGetJson("https://api.spotify.com/v1/search?q=$enc&type=artist&limit=$safeLimit")
            ?: return@withContext Result.success(emptyList())
        val items = root["artists"]?.jsonObject?.get("items")?.jsonArray ?: return@withContext Result.success(emptyList())
        Result.success(parseArtistsArray(items))
    }

    override suspend fun getArtistTopTracks(artistId: String, artistName: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        if (!SpotifyAuthConfig.hasActiveToken()) return@withContext Result.success(emptyList())
        val rawId = artistId.removePrefix("sp_art_").takeIf { artistId.startsWith("sp_art_") }
            ?: return@withContext Result.success(emptyList())
        val root = executeGetJson("https://api.spotify.com/v1/artists/$rawId/top-tracks?market=from_token")
            ?: return@withContext Result.success(emptyList())
        val items = root["tracks"]?.jsonArray ?: return@withContext Result.success(emptyList())
        Result.success(parseTracksArray(items))
    }

    override suspend fun searchRemoteAlbums(query: String, limit: Int): Result<List<RemoteAlbumItem>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty() || !SpotifyAuthConfig.hasActiveToken()) {
            return@withContext Result.success(emptyList())
        }
        val enc = URLEncoder.encode(clean, "UTF-8")
        val safeLimit = limit.coerceIn(1, 20)
        val root = executeGetJson("https://api.spotify.com/v1/search?q=$enc&type=album&limit=$safeLimit")
            ?: return@withContext Result.success(emptyList())
        val items = root["albums"]?.jsonObject?.get("items")?.jsonArray ?: return@withContext Result.success(emptyList())
        Result.success(parseAlbumsArray(items))
    }

    override suspend fun getRemoteAlbumTracks(
        albumId: String,
        fallbackTitle: String,
        fallbackArtworkUrl: String?,
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        if (!SpotifyAuthConfig.hasActiveToken() || !albumId.startsWith("sp_alb_")) {
            return@withContext Result.success(emptyList())
        }
        val rawId = albumId.removePrefix("sp_alb_")
        val root = executeGetJson("https://api.spotify.com/v1/albums/$rawId/tracks?limit=50")
            ?: return@withContext Result.success(emptyList())
        val items = root["items"]?.jsonArray ?: return@withContext Result.success(emptyList())
        val tracks = items.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val artistName = extractArtists(obj["artists"] as? JsonArray)
            val durationMs = obj["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L
            Track(
                id = "sp_$id",
                title = title,
                artistName = artistName,
                albumTitle = fallbackTitle.ifBlank { null },
                durationMs = durationMs,
                artworkUrl = fallbackArtworkUrl,
                sourceType = AudioSourceType.STREAMING,
            )
        }
        Result.success(tracks)
    }

    override suspend fun searchPublicPlaylists(query: String, limit: Int): Result<List<RemotePublicPlaylistItem>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty() || !SpotifyAuthConfig.hasActiveToken()) {
            return@withContext Result.success(emptyList())
        }
        val enc = URLEncoder.encode(clean, "UTF-8")
        val safeLimit = limit.coerceIn(1, 14)
        val root = executeGetJson("https://api.spotify.com/v1/search?q=$enc&type=playlist&limit=$safeLimit")
            ?: return@withContext Result.success(emptyList())
        val items = root["playlists"]?.jsonObject?.get("items")?.jsonArray ?: return@withContext Result.success(emptyList())
        val out = items.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val creator = obj["owner"]?.jsonObject?.get("display_name")?.jsonPrimitive?.contentOrNull.orEmpty()
            val count = obj["tracks"]?.jsonObject?.get("total")?.jsonPrimitive?.intOrNull ?: 0
            val cover = extractBestImage(obj["images"] as? JsonArray)
            RemotePublicPlaylistItem(
                id = "sp_pl_$id",
                title = name,
                creatorName = creator.ifBlank { "Spotify" },
                artworkUrl = cover,
                trackCount = count,
                providerId = PROVIDER_ID,
            )
        }
        Result.success(out)
    }

    override suspend fun getPublicPlaylistTracks(playlistId: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        if (!SpotifyAuthConfig.hasActiveToken() || !playlistId.startsWith("sp_pl_")) {
            return@withContext Result.success(emptyList())
        }
        val rawId = playlistId.removePrefix("sp_pl_")
        val root = executeGetJson("https://api.spotify.com/v1/playlists/$rawId/tracks?limit=50")
            ?: return@withContext Result.success(emptyList())
        val items = root["items"]?.jsonArray ?: return@withContext Result.success(emptyList())
        val trackObjs = items.mapNotNull { (it as? JsonObject)?.get("track") as? JsonObject }
        Result.success(parseTracksFromObjects(trackObjs))
    }

    private suspend fun executeGetJson(url: String): JsonObject? {
        val bearer = SpotifyAuthConfig.activeBearerToken() ?: return null
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $bearer")
            .header("Accept", "application/json")
            .header("app-platform", SpotifyAuthConfig.activeAppPlatform())
            .get()
        SpotifyAuthConfig.activeClientToken()?.let { reqBuilder.header("client-token", it) }
        SpotifyAuthConfig.activeAppVersion()?.let { reqBuilder.header("spotify-app-version", it) }
        return runSuspendCatching {
            httpClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
                if (resp.code == 401) {
                    SpotifyAuthConfig.markTokenExpired()
                    return null
                }
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                json.parseToJsonElement(body).jsonObject
            }
        }.getOrNull()
    }

    fun parseTracksArray(items: JsonArray): List<Track> =
        parseTracksFromObjects(items.mapNotNull { it as? JsonObject })

    private fun parseTracksFromObjects(objs: List<JsonObject>): List<Track> = objs.mapNotNull { obj ->
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (title.isBlank()) return@mapNotNull null
        val artistName = extractArtists(obj["artists"] as? JsonArray)
        val albumObj = obj["album"] as? JsonObject
        val albumTitle = albumObj?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
        val cover = extractBestImage(albumObj?.get("images") as? JsonArray)
        val durationMs = obj["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L
        Track(
            id = "sp_$id",
            title = title,
            artistName = artistName,
            albumTitle = albumTitle,
            durationMs = durationMs,
            artworkUrl = cover,
            sourceType = AudioSourceType.STREAMING,
        )
    }

    fun parseArtistsArray(items: JsonArray): List<Artist> = items.mapNotNull { el ->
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

    internal fun parseAlbumsArray(items: JsonArray): List<RemoteAlbumItem> = items.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (title.isBlank()) return@mapNotNull null
        val artistName = extractArtists(obj["artists"] as? JsonArray)
        val cover = extractBestImage(obj["images"] as? JsonArray)
        val rawType = obj["album_type"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val releaseType = when (rawType) {
            "single" -> "Single"
            "compilation" -> "Kompilasi"
            else -> "Album"
        }
        val year = obj["release_date"]?.jsonPrimitive?.contentOrNull?.take(4)
        val count = obj["total_tracks"]?.jsonPrimitive?.intOrNull ?: 0
        RemoteAlbumItem(
            id = "sp_alb_$id",
            title = title,
            artistName = artistName,
            artworkUrl = cover,
            releaseType = releaseType,
            releaseYear = year,
            trackCount = count,
        )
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

    companion object {
        const val PROVIDER_ID = "spotify"
    }
}
