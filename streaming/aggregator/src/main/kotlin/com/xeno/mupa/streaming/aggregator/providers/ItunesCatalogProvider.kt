package com.xeno.mupa.streaming.aggregator.providers

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.CatalogSongGenre
import com.xeno.mupa.core.model.MupaSearchRegionConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.CatalogProvider
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.awaitResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder

/**
 * CatalogProvider metadata-only berbasis Apple iTunes Search API (`itunes.apple.com/search?country=ID`).
 * - Tanpa login, tanpa API key, tanpa DRM; implementasi clean-room Apache-2.0.
 * - Memberikan cover art HD 600x600, durasi milidetik presisi, dan cakupan katalog Indonesia + global yang kuat.
 * - TIDAK melakukan streaming audio penuh (hanya katalog & metadata).
 */
class ItunesCatalogProvider(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = "https://itunes.apple.com",
    private val defaultCountryCode: String = "ID",
) : CatalogProvider {

    private val countryCode: String
        get() = MupaSearchRegionConfig.activeRegion.itunesCountry.ifBlank { defaultCountryCode }

    override val providerId: String = PROVIDER_ID
    override val catalogPriority: Int = 20

    override suspend fun searchTracks(query: String, limit: Int): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val cleaned = query.replace(Regex("""\s*[-–—|/]+\s*"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val reqLimit = limit.coerceIn(1, 50)
            val idRes = fetchJson("$baseUrl/search?term=$encoded&country=$countryCode&media=music&entity=song&limit=$reqLimit")
                .fold(
                    onSuccess = { parseTracksResponse(it, reqLimit) },
                    onFailure = { Result.failure(it) },
                )
            val idList = idRes.getOrNull().orEmpty()
            // Bila hasil katalog regional sedikit (< 5) dan wilayah aktif bukan US, lengkapi dari katalog global US
            if (idList.size >= 5 || countryCode.equals("US", ignoreCase = true)) {
                return@withContext Result.success(idList)
            }
            val usRes = fetchJson("$baseUrl/search?term=$encoded&country=US&media=music&entity=song&limit=$reqLimit")
                .fold(
                    onSuccess = { parseTracksResponse(it, reqLimit) },
                    onFailure = { Result.failure(it) },
                )
            val merged = (idList + usRes.getOrNull().orEmpty()).distinctBy { it.id }.take(reqLimit)
            if (merged.isNotEmpty()) Result.success(merged) else idRes
        }

    /** Pencarian dalam paralel lintas katalog ID + US (hingga 80 lagu unik) khusus Mode Max Search. */
    suspend fun searchTracksDeep(query: String, limit: Int = 80): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val cleaned = query.replace(Regex("""\s*[-–—|/]+\s*"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            coroutineScope {
                val idJob = async {
                    fetchJson("$baseUrl/search?term=$encoded&country=$countryCode&media=music&entity=song&limit=50")
                        .fold(onSuccess = { parseTracksResponse(it, 50) }, onFailure = { Result.failure(it) })
                }
                val usJob = if (!countryCode.equals("US", ignoreCase = true)) {
                    async<Result<List<Track>>> {
                        fetchJson("$baseUrl/search?term=$encoded&country=US&media=music&entity=song&limit=50")
                            .fold(onSuccess = { parseTracksResponse(it, 50) }, onFailure = { Result.failure(it) })
                    }
                } else {
                    null
                }
                val idRes = idJob.await()
                val usRes = usJob?.await() ?: Result.success(emptyList())
                val merged = (idRes.getOrDefault(emptyList()) + usRes.getOrDefault(emptyList()))
                    .distinctBy { it.id }
                    .take(limit)
                if (merged.isNotEmpty()) Result.success(merged) else idRes
            }
        }

    suspend fun searchAlbums(query: String, limit: Int = 15): Result<List<com.xeno.mupa.streaming.aggregator.CatalogRelease>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = "$baseUrl/search?term=$encoded&country=$countryCode&media=music&entity=album&limit=${limit.coerceIn(1, 25)}"
            fetchJson(url).fold(
                onSuccess = { parseAlbumsResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun getAlbumTracks(collectionId: String): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val numericId = collectionId.removePrefix("it_album_").takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
                ?: return@withContext Result.failure(StreamingError.Unavailable("ID album iTunes tidak valid"))
            val url = "$baseUrl/lookup?id=$numericId&entity=song&country=$countryCode"
            fetchJson(url).fold(
                onSuccess = { parseTracksResponse(it, 50) },
                onFailure = { Result.failure(it) },
            )
        }

    /**
     * Mengambil diskografi RESMI artis dari Apple iTunes Lookup API (`/lookup?id={artistId}&entity=song|album`):
     * hanya mengembalikan lagu & rilisan resmi milik artistId tersebut (bebas cover/karaoke/uploader acak).
     */
    suspend fun getOfficialArtistSongs(artistId: String, artistName: String, limit: Int = 40): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val numericId = resolveOfficialArtistId(artistId, artistName)
                ?: return@withContext Result.success(emptyList())
            val url = "$baseUrl/lookup?id=$numericId&entity=song&country=$countryCode&limit=${limit.coerceIn(1, 50)}"
            fetchJson(url).fold(
                onSuccess = { parseTracksResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun getOfficialArtistAlbums(artistId: String, artistName: String, limit: Int = 20): Result<List<com.xeno.mupa.streaming.aggregator.CatalogRelease>> =
        withContext(Dispatchers.IO) {
            val numericId = resolveOfficialArtistId(artistId, artistName)
                ?: return@withContext Result.success(emptyList())
            val url = "$baseUrl/lookup?id=$numericId&entity=album&country=$countryCode&limit=${limit.coerceIn(1, 25)}"
            fetchJson(url).fold(
                onSuccess = { parseAlbumsResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    private suspend fun resolveOfficialArtistId(artistId: String, artistName: String): String? {
        val direct = artistId.removePrefix("it_artist_").takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
        if (direct != null) return direct
        val trimmed = artistName.trim()
        if (trimmed.isEmpty()) return null
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val raw = fetchJson("$baseUrl/search?term=$encoded&country=$countryCode&media=music&entity=musicArtist&limit=6")
            .getOrNull() ?: return null
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val results = root["results"]?.asArr().orEmpty()
        val normTarget = trimmed.lowercase().replace(Regex("""[^\p{L}\p{N}\s]"""), "").trim()
        if (normTarget.isEmpty()) return null
        var bestId: String? = null
        var bestScore = -1
        for (item in results) {
            val obj = item.asObj() ?: continue
            val id = obj["artistId"]?.asStr()?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() } ?: continue
            val name = obj["artistName"]?.asStr()?.trim().orEmpty()
            val normName = name.lowercase().replace(Regex("""[^\p{L}\p{N}\s]"""), "").trim()
            if (normName.isEmpty()) continue
            val score = when {
                normName == normTarget -> 100
                normName.startsWith(normTarget) || normTarget.startsWith(normName) -> 70
                normName.contains(normTarget) -> 40
                else -> -1
            }
            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }
        return bestId
    }

    override suspend fun searchArtists(query: String, limit: Int): Result<List<Artist>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext getTrendingArtists(limit)
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            // Mengambil entity=song memberi nama artis sekaligus artwork album HD untuk fallback foto artis
            val url = "$baseUrl/search?term=$encoded&country=$countryCode&media=music&entity=song&limit=${limit.coerceIn(1, 25)}"
            fetchJson(url).fold(
                onSuccess = { parseArtistsFromTracksResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    override suspend fun getArtistTopTracks(artistId: String, artistName: String): Result<List<Track>> =
        searchTracks(artistName, limit = 12)

    override suspend fun getTrendingArtists(limit: Int): Result<List<Artist>> =
        withContext(Dispatchers.IO) {
            val hint = URLEncoder.encode(com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.chartQueryHint, "UTF-8")
            val url = "$baseUrl/search?term=$hint&country=$countryCode&media=music&entity=song&limit=${limit.coerceIn(1, 25)}"
            fetchJson(url).fold(
                onSuccess = { parseArtistsFromTracksResponse(it, limit) },
                onFailure = { Result.failure(it) },
            )
        }

    /** Lagu dan genre satu artis. Satu permintaan per artis; hasilnya disimpan pemanggil. */
    suspend fun fetchArtistSongGenres(artistName: String): Result<List<CatalogSongGenre>> =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(artistName.trim(), "UTF-8")
            fetchJson("$baseUrl/search?term=$encoded&attribute=artistTerm&country=$countryCode&media=music&entity=song&limit=25")
                .mapCatching(::parseSongGenres)
        }

    private suspend fun fetchJson(url: String): Result<String> {
        val hl = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.hl
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Accept-Language", if (hl.startsWith("en", true)) "en-US,en;q=0.9" else "$hl,en-US;q=0.8,en;q=0.7")
            .get()
            .build()
        return try {
            httpClient.newCall(req).awaitResponse().use { resp ->
                val body = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> Result.success(body)
                    429 -> Result.failure(StreamingError.RateLimited(resp.header("Retry-After")?.toLongOrNull()))
                    else -> Result.failure(StreamingError.Network("iTunes HTTP ${resp.code}"))
                }
            }
        } catch (io: IOException) {
            Result.failure(StreamingError.Network("Koneksi iTunes gagal: ${io.message}", io))
        }
    }

    companion object {
        const val PROVIDER_ID = "itunes"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
        private val sizeRegex = Regex("""/\d+x\d+bb\.""")

        fun upscaleArtwork(rawUrl: String?): String? {
            val url = rawUrl?.trim()?.takeIf { it.startsWith("http") } ?: return null
            return if (sizeRegex.containsMatchIn(url)) {
                sizeRegex.replace(url, "/600x600bb.")
            } else {
                url
            }
        }

        fun parseTracksResponse(rawJson: String, limit: Int = 20): Result<List<Track>> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
                .getOrElse { return Result.failure(StreamingError.ParseError("JSON iTunes tidak valid", it)) }
            val results = root["results"]?.asArr().orEmpty()
            val tracks = results.mapNotNull { item ->
                val obj = item.asObj() ?: return@mapNotNull null
                val trackId = obj["trackId"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj["trackName"]?.asStr()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = obj["artistName"]?.asStr()?.trim()?.takeIf { it.isNotBlank() }
                    ?: "Artis Tidak Diketahui"
                val album = obj["collectionName"]?.asStr()?.trim()?.takeIf { it.isNotBlank() }
                val durationMs = obj["trackTimeMillis"]?.asLong() ?: 0L
                val artwork = upscaleArtwork(obj["artworkUrl100"]?.asStr() ?: obj["artworkUrl60"]?.asStr())
                Track(
                    id = "it_$trackId",
                    title = title,
                    artistName = artist,
                    albumTitle = album,
                    durationMs = durationMs,
                    artworkUrl = artwork,
                    sourceType = AudioSourceType.STREAMING,
                )
            }.distinctBy { it.id }.take(limit)
            return Result.success(tracks)
        }

        fun parseSongGenres(rawJson: String): List<CatalogSongGenre> =
            json.parseToJsonElement(rawJson).jsonObject["results"]?.asArr().orEmpty().mapNotNull { item ->
                val obj = item.asObj() ?: return@mapNotNull null
                CatalogSongGenre(
                    title = obj["trackName"]?.asStr() ?: return@mapNotNull null,
                    artistId = obj["artistId"]?.asStr() ?: return@mapNotNull null,
                    artistName = obj["artistName"]?.asStr() ?: return@mapNotNull null,
                    genreName = obj["primaryGenreName"]?.asStr(),
                )
            }

        fun parseArtistsFromTracksResponse(rawJson: String, limit: Int = 20): Result<List<Artist>> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
                .getOrElse { return Result.failure(StreamingError.ParseError("JSON artis iTunes tidak valid", it)) }
            val results = root["results"]?.asArr().orEmpty()
            val seenIds = HashSet<String>()
            val seenNames = HashSet<String>()
            val artists = mutableListOf<Artist>()
            for (item in results) {
                val obj = item.asObj() ?: continue
                val artistId = obj["artistId"]?.asStr()?.takeIf { it.isNotBlank() } ?: continue
                val name = obj["artistName"]?.asStr()?.trim()?.takeIf { it.isNotBlank() } ?: continue
                if (!seenIds.add(artistId) || !seenNames.add(name.lowercase())) continue
                val artwork = upscaleArtwork(obj["artworkUrl100"]?.asStr())
                val genre = obj["primaryGenreName"]?.asStr()
                artists.add(
                    Artist(
                        id = "it_artist_$artistId",
                        name = name,
                        artworkUrl = artwork,
                        genre = genre,
                        sourceType = AudioSourceType.STREAMING,
                    ),
                )
                if (artists.size >= limit) break
            }
            return Result.success(artists)
        }

        fun parseAlbumsResponse(
            rawJson: String,
            limit: Int = 15,
        ): Result<List<com.xeno.mupa.streaming.aggregator.CatalogRelease>> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
                .getOrElse { return Result.failure(StreamingError.ParseError("JSON album iTunes tidak valid", it)) }
            val results = root["results"]?.asArr().orEmpty()
            val releases = results.mapNotNull { item ->
                val obj = item.asObj() ?: return@mapNotNull null
                val collectionId = obj["collectionId"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val rawName = obj["collectionName"]?.asStr()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artistName = obj["artistName"]?.asStr()?.trim()?.takeIf { it.isNotBlank() } ?: "Artis"
                val artwork = upscaleArtwork(obj["artworkUrl100"]?.asStr() ?: obj["artworkUrl60"]?.asStr())
                val trackCount = obj["trackCount"]?.asStr()?.toIntOrNull() ?: 0
                val releaseYear = obj["releaseDate"]?.asStr()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
                val releaseType = when {
                    rawName.endsWith("- Single", ignoreCase = true) || trackCount == 1 -> "Single"
                    rawName.endsWith("- EP", ignoreCase = true) || trackCount in 2..6 -> "EP"
                    else -> "Album"
                }
                val cleanTitle = rawName
                    .replace(Regex("""\s*-\s*(Single|EP)$""", RegexOption.IGNORE_CASE), "")
                    .trim()
                com.xeno.mupa.streaming.aggregator.CatalogRelease(
                    id = "it_album_$collectionId",
                    title = cleanTitle.ifEmpty { rawName },
                    artistName = artistName,
                    artworkUrl = artwork,
                    releaseType = releaseType,
                    releaseYear = releaseYear,
                    trackCount = trackCount,
                )
            }.distinctBy { "${it.title.lowercase()}|${it.artistName.lowercase()}" }.take(limit)
            return Result.success(releases)
        }

        private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
        private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
        private fun JsonElement.asStr(): String? = runCatching { jsonPrimitive.contentOrNull }.getOrNull()
        private fun JsonElement.asLong(): Long? = runCatching { jsonPrimitive.longOrNull }.getOrNull()
    }
}
