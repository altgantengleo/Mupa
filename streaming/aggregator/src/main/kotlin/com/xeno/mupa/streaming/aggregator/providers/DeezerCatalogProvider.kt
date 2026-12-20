package com.xeno.mupa.streaming.aggregator.providers

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.CatalogProvider
import com.xeno.mupa.streaming.api.ExtendedCollectionCatalogProvider
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * CatalogProvider metadata-only berbasis Deezer Public API (`api.deezer.com`).
 * - Tanpa login, tanpa API key, tanpa DRM; lisensi implementasi clean-room Apache-2.0.
 * - Sangat cepat dan unggul untuk foto artis HD (`picture_big`/`picture_xl`) pada Onboarding & Pencarian.
 * - TIDAK melakukan streaming audio penuh (hanya katalog & metadata).
 */
class DeezerCatalogProvider(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = "https://api.deezer.com",
) : CatalogProvider, ExtendedCollectionCatalogProvider {

    override val providerId: String = PROVIDER_ID
    override val catalogPriority: Int = 10

    override suspend fun searchTracks(query: String, limit: Int): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val cleaned = cleanSearchQuery(query)
            if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val url = "$baseUrl/search/track?q=$encoded&limit=${limit.coerceIn(1, 50)}"
            fetchJson(url).fold(
                onSuccess = { parseTracksResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    /** Pencarian terpaginasi hingga 100 lagu paralel (index=0 & index=50) khusus Mode Max Search. */
    suspend fun searchTracksPaginated(query: String, limit: Int = 100): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val cleaned = cleanSearchQuery(query)
            if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            coroutineScope {
                val p1 = async {
                    fetchJson("$baseUrl/search/track?q=$encoded&index=0&limit=50")
                        .fold(onSuccess = { parseTracksResponse(it, 50) }, onFailure = { Result.failure(it) })
                }
                val p2 = async {
                    fetchJson("$baseUrl/search/track?q=$encoded&index=50&limit=50")
                        .fold(onSuccess = { parseTracksResponse(it, 50) }, onFailure = { Result.failure(it) })
                }
                val r1 = p1.await()
                val r2 = p2.await()
                val combined = (r1.getOrDefault(emptyList()) + r2.getOrDefault(emptyList()))
                    .distinctBy { it.id }
                    .take(limit)
                if (combined.isNotEmpty()) Result.success(combined) else r1
            }
        }

    private fun cleanSearchQuery(raw: String): String =
        raw.replace(Regex("""\s*[-–—|/]+\s*"""), " ")
            // Normalisasi titik singkatan (mis. "e.t toy box" -> "e t toy box") agar API Deezer tidak mengembalikan hasil acak
            .replace(Regex("""(?<=\p{L})\.(?=\p{L}|\s|$)"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    override suspend fun searchArtists(query: String, limit: Int): Result<List<Artist>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext getTrendingArtists(limit)
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = "$baseUrl/search/artist?q=$encoded&limit=${limit.coerceIn(1, 25)}"
            fetchJson(url).fold(
                onSuccess = { parseArtistsResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    override suspend fun getArtistTopTracks(artistId: String, artistName: String): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val numericId = resolveVerifiedArtistId(artistId, artistName)
            if (numericId != null) {
                val url = "$baseUrl/artist/$numericId/top?limit=50"
                val byId = fetchJson(url).fold(
                    onSuccess = { parseTracksResponse(it, 50) },
                    onFailure = { Result.failure(it) },
                )
                if (byId.getOrNull()?.isNotEmpty() == true) return@withContext byId
            }
            Result.success(emptyList())
        }

    suspend fun getRelatedArtists(artistId: String, artistName: String, limit: Int = 10): Result<List<Artist>> =
        withContext(Dispatchers.IO) {
            val numericId = resolveVerifiedArtistId(artistId, artistName)
                ?: return@withContext Result.success(emptyList())
            val url = "$baseUrl/artist/$numericId/related?limit=${limit.coerceIn(1, 20)}"
            fetchJson(url).fold(
                onSuccess = { parseArtistsResponse(it, limit, sortByFans = true) },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun getChartTracks(limit: Int = 25): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val url = "$baseUrl/chart/0/tracks?limit=${limit.coerceIn(1, 50)}"
            fetchJson(url).fold(
                onSuccess = { parseTracksResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun searchAlbums(query: String, limit: Int = 15): Result<List<com.xeno.mupa.streaming.aggregator.CatalogRelease>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = "$baseUrl/search/album?q=$encoded&limit=${limit.coerceIn(1, 25)}"
            fetchJson(url).fold(
                onSuccess = { parseAlbumsResponse(it, defaultArtistName = null, limit = limit) },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun getArtistAlbums(artistId: String, artistName: String, limit: Int = 24): Result<List<com.xeno.mupa.streaming.aggregator.CatalogRelease>> =
        withContext(Dispatchers.IO) {
            val numericId = resolveVerifiedArtistId(artistId, artistName)
                ?: return@withContext Result.success(emptyList())
            val url = "$baseUrl/artist/$numericId/albums?limit=${limit.coerceIn(1, 30)}"
            fetchJson(url).fold(
                onSuccess = { parseAlbumsResponse(it, defaultArtistName = artistName, limit = limit) },
                onFailure = { Result.failure(it) },
            )
        }

    /**
     * Memastikan ID artis Deezer benar-benar milik artis asli (cocok nama + nb_fan tertinggi),
     * bukan klon/uploader kecil dengan nama mirip.
     */
    private fun resolveVerifiedArtistId(artistId: String, artistName: String): String? {
        val direct = artistId.removePrefix("dz_artist_").takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
        if (direct != null) return direct
        val trimmed = artistName.trim()
        if (trimmed.isEmpty()) return null
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val raw = fetchJson("$baseUrl/search/artist?q=$encoded&limit=10").getOrNull() ?: return null
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val data = root["data"]?.asArr().orEmpty()
        val normTarget = trimmed.lowercase().replace(Regex("""[^\p{L}\p{N}\s]"""), "").trim()
        if (normTarget.isEmpty()) return null
        var bestId: String? = null
        var bestScore = Long.MIN_VALUE
        for (item in data) {
            val obj = item.asObj() ?: continue
            val id = obj["id"]?.asStr()?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() } ?: continue
            val name = obj["name"]?.asStr()?.trim().orEmpty()
            val normName = name.lowercase().replace(Regex("""[^\p{L}\p{N}\s]"""), "").trim()
            if (normName.isEmpty()) continue
            val fans = obj["nb_fan"]?.asInt()?.toLong() ?: 0L
            val nameMatchTier = when {
                normName == normTarget -> 3_000_000_000L
                normName.startsWith(normTarget) || normTarget.startsWith(normName) -> 1_000_000_000L
                normName.contains(normTarget) -> 200_000_000L
                else -> -1L
            }
            if (nameMatchTier < 0L) continue
            val score = nameMatchTier + fans
            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }
        return bestId
    }

    suspend fun getAlbumTracks(albumId: String, albumTitle: String, albumArtworkUrl: String?): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val numericId = albumId.removePrefix("dz_album_").takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
                ?: return@withContext Result.failure(StreamingError.Unavailable("ID album Deezer tidak valid"))
            val url = "$baseUrl/album/$numericId/tracks?limit=50"
            fetchJson(url).fold(
                onSuccess = { raw ->
                    parseTracksResponse(raw, 50).map { list ->
                        list.map { track ->
                            track.copy(
                                albumTitle = track.albumTitle ?: albumTitle,
                                artworkUrl = track.artworkUrl ?: albumArtworkUrl,
                            )
                        }
                    }
                },
                onFailure = { Result.failure(it) },
            )
        }

    override suspend fun getTrendingArtists(limit: Int): Result<List<Artist>> =
        withContext(Dispatchers.IO) {
            val url = "$baseUrl/chart/0/artists?limit=${limit.coerceIn(1, 30)}"
            fetchJson(url).fold(
                onSuccess = { parseArtistsResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    override suspend fun searchPublicPlaylists(query: String, limit: Int): Result<List<RemotePublicPlaylistItem>> =
        withContext(Dispatchers.IO) {
            val cleaned = query.trim()
            if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val url = "$baseUrl/search/playlist?q=$encoded&limit=${limit.coerceIn(1, 20)}"
            fetchJson(url).fold(
                onSuccess = { parsePublicPlaylistsResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    override suspend fun getPublicPlaylistTracks(playlistId: String): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val numericId = playlistId.removePrefix("dz_pl_").takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
                ?: return@withContext Result.failure(StreamingError.Unavailable("ID playlist Deezer tidak valid"))
            val url = "$baseUrl/playlist/$numericId/tracks?limit=50"
            fetchJson(url).fold(
                onSuccess = { parseTracksResponse(it, 50) },
                onFailure = { Result.failure(it) },
            )
        }

    private fun fetchJson(url: String): Result<String> {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
        return try {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> Result.success(body)
                    429 -> Result.failure(StreamingError.RateLimited(resp.header("Retry-After")?.toLongOrNull()))
                    else -> Result.failure(StreamingError.Network("Deezer HTTP ${resp.code}"))
                }
            }
        } catch (io: IOException) {
            Result.failure(StreamingError.Network("Koneksi Deezer gagal: ${io.message}", io))
        }
    }

    companion object {
        const val PROVIDER_ID = "deezer"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        // Cache popularitas global Deezer (`rank` 0..1_000_000) untuk lagu & jumlah penggemar (`nb_fan`) untuk artis
        // agar Smart Search & Profil Artis selalu menampilkan lagu/artis paling populer di urutan teratas ala Spotify.
        private val trackRankById = ConcurrentHashMap<String, Int>()
        private val trackRankByNormKey = ConcurrentHashMap<String, Int>()
        private val artistFansById = ConcurrentHashMap<String, Int>()
        private val artistFansByNormName = ConcurrentHashMap<String, Int>()

        fun getTrackPopularityRank(track: Track): Int {
            val byId = trackRankById[track.id] ?: 0
            val normKey = SmartQueueFilter.normalizedTrackKey(track)
            val byKey = trackRankByNormKey[normKey] ?: 0
            return maxOf(byId, byKey)
        }

        internal fun recordTrackPopularityRankForTest(trackId: String, rank: Int) {
            trackRankById[trackId] = rank
        }

        fun getArtistFans(artist: Artist): Int {
            val byId = artistFansById[artist.id] ?: 0
            val normName = SmartQueueFilter.normalizeArtist(artist.name)
            val byName = if (normName.isNotEmpty()) artistFansByNormName[normName] ?: 0 else 0
            return maxOf(byId, byName)
        }

        private fun recordTrackPopularity(track: Track, rank: Int) {
            if (rank <= 0) return
            if (trackRankById.size > 4_000) trackRankById.clear()
            if (trackRankByNormKey.size > 4_000) trackRankByNormKey.clear()
            trackRankById.merge(track.id, rank, ::maxOf)
            val normKey = SmartQueueFilter.normalizedTrackKey(track)
            if (normKey.isNotBlank()) {
                trackRankByNormKey.merge(normKey, rank, ::maxOf)
            }
        }

        private fun recordArtistFans(artist: Artist, fans: Int) {
            if (fans <= 0) return
            if (artistFansById.size > 2_000) artistFansById.clear()
            if (artistFansByNormName.size > 2_000) artistFansByNormName.clear()
            artistFansById.merge(artist.id, fans, ::maxOf)
            val normName = SmartQueueFilter.normalizeArtist(artist.name)
            if (normName.isNotEmpty()) {
                artistFansByNormName.merge(normName, fans, ::maxOf)
            }
        }

        fun parseTracksResponse(rawJson: String, limit: Int = 20): Result<List<Track>> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
                .getOrElse { return Result.failure(StreamingError.ParseError("JSON Deezer tidak valid", it)) }
            if (root["error"] != null) {
                val msg = root["error"]?.asObj()?.get("message")?.asStr() ?: "Deezer API error"
                return Result.failure(StreamingError.Unavailable(msg))
            }
            val data = root["data"]?.asArr().orEmpty()
            val tracks = data.mapNotNull { item ->
                val obj = item.asObj() ?: return@mapNotNull null
                val id = obj["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj["title"]?.asStr()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artistObj = obj["artist"]?.asObj()
                val artistName = artistObj?.get("name")?.asStr()?.trim()?.takeIf { it.isNotBlank() }
                    ?: "Artis Tidak Diketahui"
                val albumObj = obj["album"]?.asObj()
                val albumTitle = albumObj?.get("title")?.asStr()?.trim()?.takeIf { it.isNotBlank() }
                val durationSec = obj["duration"]?.asInt() ?: 0
                val rank = obj["rank"]?.asInt() ?: 0
                val artwork = albumObj?.get("cover_xl")?.asStr()
                    ?: albumObj?.get("cover_big")?.asStr()
                    ?: albumObj?.get("cover_medium")?.asStr()
                Track(
                    id = "dz_$id",
                    title = title,
                    artistName = artistName,
                    albumTitle = albumTitle,
                    durationMs = durationSec * 1_000L,
                    artworkUrl = artwork?.takeIf { it.startsWith("http") },
                    sourceType = AudioSourceType.STREAMING,
                ).also { recordTrackPopularity(it, rank) }
            }.distinctBy { it.id }.take(limit)
            return Result.success(tracks)
        }

        fun parseArtistsResponse(
            rawJson: String,
            limit: Int = 24,
            sortByFans: Boolean = false,
        ): Result<List<Artist>> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
                .getOrElse { return Result.failure(StreamingError.ParseError("JSON artis Deezer tidak valid", it)) }
            val data = root["data"]?.asArr().orEmpty()
            // Simpan skor popularitas (nb_fan) agar artis resmi selalu menang atas akun klon dengan nama sama
            val ranked = data.mapNotNull { item ->
                val obj = item.asObj() ?: return@mapNotNull null
                val id = obj["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = obj["name"]?.asStr()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val fans = obj["nb_fan"]?.asInt() ?: 0
                val pic = obj["picture_xl"]?.asStr()
                    ?: obj["picture_big"]?.asStr()
                    ?: obj["picture_medium"]?.asStr()
                Artist(
                    id = "dz_artist_$id",
                    name = name,
                    artworkUrl = pic?.takeIf { it.startsWith("http") },
                    sourceType = AudioSourceType.STREAMING,
                ).also { recordArtistFans(it, fans) } to fans
            }
            val deduped = linkedMapOf<String, Pair<Artist, Int>>()
            for (pair in ranked) {
                val key = pair.first.name.lowercase()
                val existing = deduped[key]
                if (existing == null || pair.second > existing.second) {
                    deduped[key] = pair
                }
            }
            val ordered = if (sortByFans) {
                deduped.values.sortedByDescending { it.second }.map { it.first }
            } else {
                deduped.values.map { it.first }
            }
            return Result.success(ordered.take(limit))
        }

        fun parseAlbumsResponse(
            rawJson: String,
            defaultArtistName: String?,
            limit: Int = 16,
        ): Result<List<com.xeno.mupa.streaming.aggregator.CatalogRelease>> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
                .getOrElse { return Result.failure(StreamingError.ParseError("JSON album Deezer tidak valid", it)) }
            val data = root["data"]?.asArr().orEmpty()
            val releases = data.mapNotNull { item ->
                val obj = item.asObj() ?: return@mapNotNull null
                val id = obj["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj["title"]?.asStr()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artistName = obj["artist"]?.asObj()?.get("name")?.asStr()?.trim()?.takeIf { it.isNotBlank() }
                    ?: defaultArtistName
                    ?: "Artis"
                val cover = obj["cover_xl"]?.asStr()
                    ?: obj["cover_big"]?.asStr()
                    ?: obj["cover_medium"]?.asStr()
                val rawType = obj["record_type"]?.asStr()?.lowercase().orEmpty()
                val releaseType = when (rawType) {
                    "ep" -> "EP"
                    "single" -> "Single"
                    "compile", "compilation" -> "Kompilasi"
                    else -> "Album"
                }
                val year = obj["release_date"]?.asStr()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
                val nbTracks = obj["nb_tracks"]?.asInt() ?: 0
                com.xeno.mupa.streaming.aggregator.CatalogRelease(
                    id = "dz_album_$id",
                    title = title,
                    artistName = artistName,
                    artworkUrl = cover?.takeIf { it.startsWith("http") },
                    releaseType = releaseType,
                    releaseYear = year,
                    trackCount = nbTracks,
                )
            }.distinctBy { "${it.title.lowercase()}|${it.artistName.lowercase()}" }.take(limit)
            return Result.success(releases)
        }

        fun parsePublicPlaylistsResponse(rawJson: String, limit: Int = 14): Result<List<RemotePublicPlaylistItem>> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
                .getOrElse { return Result.failure(StreamingError.ParseError("JSON playlist Deezer tidak valid", it)) }
            val data = root["data"]?.asArr().orEmpty()
            val items = data.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val id = obj["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj["title"]?.asStr()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val creator = obj["user"]?.asObj()?.get("name")?.asStr()?.trim().orEmpty().ifBlank { "Deezer" }
                val art = obj["picture_xl"]?.asStr()
                    ?: obj["picture_big"]?.asStr()
                    ?: obj["picture_medium"]?.asStr()
                val nbTracks = obj["nb_tracks"]?.asInt() ?: 0
                if (nbTracks in 1..2) return@mapNotNull null
                RemotePublicPlaylistItem(
                    id = "dz_pl_$id",
                    title = title,
                    creatorName = creator,
                    artworkUrl = art?.takeIf { it.startsWith("http") },
                    trackCount = nbTracks,
                    providerId = PROVIDER_ID,
                )
            }.distinctBy { it.id }.take(limit)
            return Result.success(items)
        }

        private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
        private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
        private fun JsonElement.asStr(): String? = runCatching { jsonPrimitive.contentOrNull }.getOrNull()
        private fun JsonElement.asInt(): Int? = runCatching { jsonPrimitive.intOrNull }.getOrNull()
    }
}
