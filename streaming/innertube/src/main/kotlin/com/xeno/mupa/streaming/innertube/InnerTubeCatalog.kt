package com.xeno.mupa.streaming.innertube
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.ExtendedCollectionCatalogProvider
import com.xeno.mupa.streaming.api.RadioPage
import com.xeno.mupa.streaming.api.RemoteAlbumItem
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingCatalogProvider
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.StreamingRadioProvider
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import com.xeno.mupa.streaming.innertube.InnerTubeProvider.Companion.isLikelyYouTubeVideoId
import com.xeno.mupa.streaming.innertube.InnerTubeProvider.Companion.pickBestStrictMatch
import com.xeno.mupa.streaming.innertube.InnerTubeProvider.Companion.pickRankedStrictMatchesScored
import com.xeno.mupa.streaming.innertube.InnerTubeProvider.Companion.shouldPreferSongsOverBroad
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val SONGS_FILTER_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
private const val ARTISTS_FILTER_PARAMS = "EgWKAQIgAWoKEAkQBRAKEAMQBA=="
private const val ALBUMS_FILTER_PARAMS = "EgWKAQIYAWoKEAkQBRAKEAMQBA=="
private const val COMMUNITY_PLAYLISTS_FILTER_PARAMS = "EgeKAQQoAEABagoQAxAEEAkQBRAK"

/** Pencarian, katalog, radio, dan lirik YouTube Music. Mencari alamat suara ada di [InnerTubeProvider]. */
abstract class InnerTubeCatalog internal constructor() :
    StreamingCatalogProvider,
    StreamingRadioProvider,
    ExtendedCollectionCatalogProvider {

    internal abstract suspend fun postInnerTube(
        profile: InnerTubeClientProfile,
        endpoint: String,
        jsonBody: String,
        visitorData: String? = null,
        reqCount: AtomicInteger? = null,
        forPlayback: Boolean = false,
    ): Result<String>

    override suspend fun getTrendingArtists(limit: Int): Result<List<Artist>> =
        withContext(Dispatchers.IO) {
            val bodyJson = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                put("browseId", "FEmusic_charts")
            }
            val fromCharts = postInnerTube(InnerTubeProfiles.WEB_REMIX, "browse", bodyJson.toString())
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchArtists(it, limit).getOrDefault(emptyList()) },
                    onFailure = { emptyList() },
                )
                .filter { !it.artworkUrl.isNullOrBlank() }

            if (fromCharts.size >= 8) {
                return@withContext Result.success(fromCharts.distinctBy { it.id }.take(limit))
            }

            // v5.4.0 Multi-Regional: gunakan chartQueryHint dari region aktif (bukan hardcoded Indonesia!)
            val activeRegion = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion
            val seedQueries = listOf(activeRegion.chartQueryHint, "Top Artists ${activeRegion.displayName}", "Global Top Artists").distinct()
            val combined = fromCharts.toMutableList()
            for (q in seedQueries) {
                if (combined.size >= limit) break
                val extra = searchArtists(q, limit = 10).getOrDefault(emptyList())
                combined.addAll(extra)
            }
            val unique = combined.distinctBy { it.name.lowercase() }.take(limit)
            if (unique.isNotEmpty()) {
                Result.success(unique)
            } else {
                Result.failure(StreamingError.Network("Gagal memuat artis populer dari YouTube Music"))
            }
        }

    override suspend fun searchTracks(query: String, limit: Int): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val cleanedQuery = query.replace(Regex("""\s*[-–—|/]+\s*"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .ifEmpty { query.trim() }
            coroutineScope {
                val withFilter = buildJsonObject {
                    put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                    put("query", cleanedQuery)
                    put("params", SONGS_FILTER_PARAMS)
                }
                val plainBody = buildJsonObject {
                    put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                    put("query", cleanedQuery)
                }
                // Cari paralel di shelf Lagu resmi + pencarian bebas YouTube Music (menjangkau Phonk, TikTok, Remix, Slowed, DJ, Video musik)
                val songsDeferred = async {
                    postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", withFilter.toString())
                        .fold(
                            onSuccess = { InnerTubeParser.parseSearchTracks(it, limit) },
                            onFailure = { Result.failure(it) },
                        )
                }
                val broadDeferred = async {
                    postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", plainBody.toString())
                        .fold(
                            onSuccess = { InnerTubeParser.parseSearchTracks(it, limit) },
                            onFailure = { Result.failure(it) },
                        )
                }

                val songsRes = songsDeferred.await()
                val broadRes = broadDeferred.await()
                val songsList = songsRes.getOrDefault(emptyList())
                val broadList = broadRes.getOrDefault(emptyList())
                // Prioritaskan shelf Lagu resmi (MUSIC_VIDEO_TYPE_ATV, durasi studio identik Apple/YouLyPlus)
                // agar MV ber-intro panjang (mis. My Ordinary Life 245s dgn intro 13.9s vs ATV 231s) atau UGC slowed/sped-up
                // tidak menggeser lirik 14-25+ detik. Tetap angkat topBroad ke #0 jika songsList tidak cocok (mis. "amu to imu no uta").
                val topBroad = broadList.take(3)
                val combined = if (shouldPreferSongsOverBroad(cleanedQuery, songsList)) {
                    songsList + topBroad + broadList.drop(3)
                } else {
                    topBroad + songsList + broadList.drop(3)
                }.distinctBy { it.id }.take(limit)

                if (combined.isNotEmpty()) {
                    Result.success(combined)
                } else {
                    Result.failure(
                        songsRes.exceptionOrNull()
                            ?: broadRes.exceptionOrNull()
                            ?: StreamingError.Unavailable("Hasil tidak ditemukan untuk \"$query\""),
                    )
                }
            }
        }

    override suspend fun searchRemoteAlbums(query: String, limit: Int): Result<List<RemoteAlbumItem>> =
        withContext(Dispatchers.IO) {
            val cleaned = query.trim()
            if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
            val body = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                put("query", cleaned)
                put("params", ALBUMS_FILTER_PARAMS)
            }
            postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", body.toString())
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchAlbums(it, limit) },
                    onFailure = { Result.failure(it) },
                )
        }

    override suspend fun getRemoteAlbumTracks(
        albumId: String,
        fallbackTitle: String,
        fallbackArtworkUrl: String?,
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val browseId = albumId.removePrefix("yt_album_").trim()
        if (browseId.isEmpty()) return@withContext Result.success(emptyList())
        val body = buildJsonObject {
            put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
            put("browseId", browseId)
        }
        postInnerTube(InnerTubeProfiles.WEB_REMIX, "browse", body.toString())
            .fold(
                onSuccess = { InnerTubeParser.parseBrowseAlbumTracks(it, fallbackTitle, fallbackArtworkUrl, limit = 50) },
                onFailure = { Result.failure(it) },
            )
    }

    override suspend fun searchPublicPlaylists(query: String, limit: Int): Result<List<RemotePublicPlaylistItem>> =
        withContext(Dispatchers.IO) {
            val cleaned = query.trim()
            if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
            val body = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                put("query", cleaned)
                put("params", COMMUNITY_PLAYLISTS_FILTER_PARAMS)
            }
            postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", body.toString())
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchPlaylists(it, limit) },
                    onFailure = { Result.failure(it) },
                )
        }

    override suspend fun getPublicPlaylistTracks(playlistId: String): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val browseId = playlistId.removePrefix("yt_pl_").trim()
            if (browseId.isEmpty()) return@withContext Result.success(emptyList())
            val body = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                put("browseId", browseId)
            }
            postInnerTube(InnerTubeProfiles.WEB_REMIX, "browse", body.toString())
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchTracks(it, limit = 50) },
                    onFailure = { Result.failure(it) },
                )
        }

    override suspend fun fetchSearchSuggestions(query: String, limit: Int): List<String> =
        withContext(Dispatchers.IO) {
            val cleaned = query.trim()
            if (cleaned.length < 2) return@withContext emptyList()
            val body = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                put("input", cleaned)
            }
            postInnerTube(InnerTubeProfiles.WEB_REMIX, "music/get_search_suggestions", body.toString())
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchSuggestions(it, limit) },
                    onFailure = { emptyList() },
                )
        }

    /**
     * v5.3.0: Mengambil Lagu Disukai (`FEmusic_liked_videos`) milik akun YouTube Music yang sedang login.
     */
    suspend fun fetchAuthenticatedLikedSongs(limit: Int = 80): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            if (!InnerTubeAuthConfig.hasValidAuth()) {
                return@withContext Result.failure(StreamingError.Unavailable("Belum masuk ke akun YouTube Music"))
            }
            val body = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson(visitorData = InnerTubeAuthConfig.visitorData))
                put("browseId", "FEmusic_liked_videos")
            }
            postInnerTube(InnerTubeProfiles.WEB_REMIX, "browse", body.toString(), visitorData = InnerTubeAuthConfig.visitorData)
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchTracks(it, limit = limit) },
                    onFailure = { Result.failure(it) },
                )
        }

    /**
     * v5.3.0: Mengambil daftar Playlist pribadi (`FEmusic_liked_playlists`) milik akun YouTube Music yang sedang login.
     */
    suspend fun fetchAuthenticatedPlaylists(limit: Int = 25): Result<List<RemotePublicPlaylistItem>> =
        withContext(Dispatchers.IO) {
            if (!InnerTubeAuthConfig.hasValidAuth()) {
                return@withContext Result.failure(StreamingError.Unavailable("Belum masuk ke akun YouTube Music"))
            }
            val body = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson(visitorData = InnerTubeAuthConfig.visitorData))
                put("browseId", "FEmusic_liked_playlists")
            }
            postInnerTube(InnerTubeProfiles.WEB_REMIX, "browse", body.toString(), visitorData = InnerTubeAuthConfig.visitorData)
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchPlaylists(it, limit = limit) },
                    onFailure = { Result.failure(it) },
                )
        }

    override suspend fun searchArtists(query: String, limit: Int): Result<List<Artist>> =
        withContext(Dispatchers.IO) {
            val withFilter = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                put("query", query)
                put("params", ARTISTS_FILTER_PARAMS)
            }
            val primary = postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", withFilter.toString())
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchArtists(it, limit) },
                    onFailure = { Result.failure(it) },
                )
            val artists = primary.getOrDefault(emptyList())
            if (artists.isNotEmpty()) {
                return@withContext Result.success(artists)
            }

            val plainBody = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                put("query", query)
            }
            postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", plainBody.toString())
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchArtists(it, limit) },
                    onFailure = { Result.failure(it) },
                )
        }

    override suspend fun getArtistTopTracks(artistId: String, artistName: String): Result<List<Track>> =
        searchTracks(artistName, limit = 10)

    override suspend fun getArtistOverview(
        artistId: String,
        artistName: String,
    ): com.xeno.mupa.streaming.api.ArtistOverviewStats? = withContext(Dispatchers.IO) {
        val rawId = artistId.removePrefix("yt_artist_").trim()
        val browseId = if (rawId.startsWith("UC") && rawId.length >= 16) {
            rawId
        } else {
            val cleanName = artistName.trim()
            if (cleanName.isBlank()) return@withContext null
            val candidates = searchArtists(cleanName, limit = 5).getOrDefault(emptyList())
            val normTarget = com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(cleanName)
            val best = candidates.firstOrNull { cand ->
                cand.id.startsWith("UC") &&
                    com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(cand.name) == normTarget
            } ?: candidates.firstOrNull { cand ->
                cand.id.startsWith("UC") && (
                    com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(cand.name).contains(normTarget) ||
                        normTarget.contains(com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(cand.name))
                    )
            } ?: candidates.firstOrNull { it.id.startsWith("UC") }
            best?.id ?: return@withContext null
        }

        val body = buildJsonObject {
            put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
            put("browseId", browseId)
        }
        postInnerTube(InnerTubeProfiles.WEB_REMIX, "browse", body.toString())
            .getOrNull()
            ?.let { InnerTubeParser.parseArtistBrowseOverview(it) }
    }

    /**
     * Endpoint `POST /youtubei/v1/next` (Radio / Up Next / Automix) clean-room.
     * - Untuk seed baru: memanggil `playlistId = "RDAMVM$videoId"`.
     * - Jika hasil <= 1 lagu, coba bare `videoId` (automix) dan ikuti `automixPlaylistId` bila ada.
     * - Jika masih kosong/sedikit (mis. session tamu terbatas), fallback ke pencarian lagu artis terkait.
     */
    override suspend fun getRadioNext(
        seedTrack: Track,
        continuationToken: String?,
        playlistId: String?,
    ): Result<RadioPage> = withContext(Dispatchers.IO) {
        val resolvedVideoId = if (isLikelyYouTubeVideoId(seedTrack.id)) {
            seedTrack.id
        } else {
            searchTracks("${seedTrack.artistName} ${seedTrack.title}", limit = 1)
                .getOrNull()?.firstOrNull()?.id
                ?: return@withContext fallbackArtistRadioSearch(seedTrack)
        }

        val effectivePlaylistId = playlistId ?: "RDAMVM$resolvedVideoId"
        val primaryPage = callNextEndpoint(
            videoId = if (continuationToken == null) resolvedVideoId else null,
            playlistId = if (continuationToken == null) effectivePlaylistId else null,
            continuation = continuationToken,
        ).getOrNull()

        var bestPage = primaryPage

        // Jika RDAMVM mengembalikan <= 1 lagu pada halaman awal, coba bare videoId untuk automix
        if (continuationToken == null && (bestPage == null || bestPage.tracks.size <= 1)) {
            val barePage = callNextEndpoint(
                videoId = resolvedVideoId,
                playlistId = null,
                continuation = null,
            ).getOrNull()
            if (barePage != null) {
                val automixId = barePage.automixPlaylistId
                if (!automixId.isNullOrBlank()) {
                    val expanded = callNextEndpoint(
                        videoId = null,
                        playlistId = automixId,
                        continuation = null,
                    ).getOrNull()
                    if (expanded != null && expanded.tracks.size > (bestPage?.tracks?.size ?: 0)) {
                        bestPage = expanded
                    }
                }
                if (barePage.tracks.size > (bestPage?.tracks?.size ?: 0)) {
                    bestPage = barePage
                }
            }
        }

        if (bestPage != null && bestPage.tracks.size > 1) {
            return@withContext Result.success(
                RadioPage(
                    tracks = bestPage.tracks,
                    continuationToken = bestPage.continuationToken,
                    playlistId = bestPage.automixPlaylistId ?: effectivePlaylistId,
                ),
            )
        }

        // Fallback aman: bila halaman awal /next tamu hanya berisi <= 1 item, ambil lagu serupa berbasis artis
        if (continuationToken == null) {
            return@withContext fallbackArtistRadioSearch(seedTrack, effectivePlaylistId)
        }

        Result.success(
            RadioPage(
                tracks = bestPage?.tracks.orEmpty(),
                continuationToken = bestPage?.continuationToken,
                playlistId = effectivePlaylistId,
            ),
        )
    }

    override suspend fun getArtistRadio(
        artistId: String,
        artistName: String,
        continuationToken: String?,
    ): Result<RadioPage> = withContext(Dispatchers.IO) {
        val topTracks = getArtistTopTracks(artistId, artistName).getOrDefault(emptyList())
        val first = topTracks.firstOrNull()
            ?: return@withContext Result.failure(StreamingError.Unavailable("Lagu artis $artistName tidak ditemukan"))
        val radio = getRadioNext(first, continuationToken = continuationToken).getOrNull()
        val combined = (topTracks + radio?.tracks.orEmpty()).distinctBy { it.id }
        Result.success(
            RadioPage(
                tracks = combined,
                continuationToken = radio?.continuationToken,
                playlistId = radio?.playlistId,
            ),
        )
    }

    private suspend fun callNextEndpoint(
        videoId: String?,
        playlistId: String?,
        continuation: String?,
    ): Result<InnerTubeParser.ParsedNextPage> {
        val body = buildJsonObject {
            put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
            if (!videoId.isNullOrBlank()) put("videoId", videoId)
            if (!playlistId.isNullOrBlank()) put("playlistId", playlistId)
            if (!continuation.isNullOrBlank()) put("continuation", continuation)
        }
        return postInnerTube(InnerTubeProfiles.WEB_REMIX, "next", body.toString()).fold(
            onSuccess = { InnerTubeParser.parseNextResponse(it) },
            onFailure = { Result.failure(it) },
        )
    }

    private suspend fun fallbackArtistRadioSearch(
        seedTrack: Track,
        playlistId: String? = null,
    ): Result<RadioPage> {
        val artistQuery = seedTrack.artistName.takeIf { it.isNotBlank() && !it.equals("Artis Tidak Diketahui", true) }
            ?: seedTrack.title
        val tracks = searchTracks("$artistQuery official audio", limit = 16).getOrDefault(emptyList())
        return if (tracks.isNotEmpty()) {
            Result.success(RadioPage(tracks = tracks, continuationToken = null, playlistId = playlistId))
        } else {
            Result.failure(StreamingError.Unavailable("Gagal memuat radio untuk ${seedTrack.title}"))
        }
    }

    /**
     * Mupa v4.1.0: Ambil lagu rekomendasi neural YouTube Music asli dari seed `videoId`
     * lewat `/next` (`RDAMVM<videoId>`) + tab `Related` (`/browse` pada `relatedBrowseId`).
     */
    suspend fun getRelatedTracksForSeed(seedTrack: Track, limit: Int = 14): List<Track> = withContext(Dispatchers.IO) {
        val videoId = when {
            isLikelyYouTubeVideoId(seedTrack.id) -> seedTrack.id
            else -> VerifiedStreamIdStore.getOrLoad(seedTrack.id)
                ?: run {
                    val q = "${seedTrack.artistName} ${seedTrack.title}".trim()
                    val fast = searchSongsFast(q, limit = 6).getOrDefault(emptyList())
                    val matched = pickRankedStrictMatchesScored(
                        StreamLookupRequest(
                            trackId = seedTrack.id,
                            title = seedTrack.title,
                            artistName = seedTrack.artistName,
                            durationMs = seedTrack.durationMs,
                        ),
                        fast,
                        maxCandidates = 1,
                    ).firstOrNull()
                    if (matched != null) {
                        VerifiedStreamIdStore.put(seedTrack.id, matched.first.id, matched.second)
                    }
                    matched?.first?.id
                }
        } ?: return@withContext emptyList()

        val nextPage = callNextEndpoint(videoId = videoId, playlistId = "RDAMVM$videoId", continuation = null).getOrNull()
        val out = ArrayList<Track>(limit * 2)
        // Prioritaskan halaman tab Related (`/browse` MPTRt_...) bila tersedia — sangat akurat untuk "Karena kamu suka X"
        val relBrowseId = nextPage?.relatedBrowseId
        if (!relBrowseId.isNullOrBlank()) {
            val browseBody = buildJsonObject {
                put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
                put("browseId", relBrowseId)
            }
            val relTracks = postInnerTube(InnerTubeProfiles.WEB_REMIX, "browse", browseBody.toString())
                .fold(
                    onSuccess = { InnerTubeParser.parseSearchTracks(it, limit = limit + 6).getOrDefault(emptyList()) },
                    onFailure = { emptyList() },
                )
            out.addAll(relTracks)
        }
        nextPage?.tracks?.let { out.addAll(it) }
        out.filter { it.id != videoId }
            .distinctBy { com.xeno.mupa.core.model.SmartQueueFilter.canonicalTrackKey(it) }
            .take(limit)
    }

    /** Pencarian cepat 1-request khusus shelf Lagu resmi untuk pemetaan cepat audio (hemat 50% traffic InnerTube). */
    internal suspend fun searchSongsFast(
        query: String,
        limit: Int,
        reqCount: AtomicInteger? = null,
    ): Result<List<Track>> {
        val cleanedQuery = query.replace(Regex("""\s*[-–—|/]+\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { query.trim() }
        val withFilter = buildJsonObject {
            put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
            put("query", cleanedQuery)
            put("params", SONGS_FILTER_PARAMS)
        }
        return postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", withFilter.toString(), reqCount = reqCount, forPlayback = reqCount != null)
            .fold(
                onSuccess = { Result.success(InnerTubeParser.parseSearchTracks(it, limit).getOrDefault(emptyList())) },
                onFailure = { Result.failure(it) },
            )
    }

    /** Pencarian fallback 1-request tanpa filter shelf (hanya dipanggil bila searchSongsFast 0 hasil & budget cukup). */
    internal suspend fun searchBroadFast(
        query: String,
        limit: Int,
        reqCount: AtomicInteger? = null,
    ): Result<List<Track>> {
        val cleanedQuery = query.replace(Regex("""\s*[-–—|/]+\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { query.trim() }
        val plainBody = buildJsonObject {
            put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
            put("query", cleanedQuery)
        }
        return postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", plainBody.toString(), reqCount = reqCount, forPlayback = reqCount != null)
            .fold(
                onSuccess = { Result.success(InnerTubeParser.parseSearchTracks(it, limit).getOrDefault(emptyList())) },
                onFailure = { Result.failure(it) },
            )
    }

    /**
     * Mengambil lirik teks biasa (Plain) dari tab lirik YouTube Music (browseId MPLY...)
     * sebagai fallback terakhir saat semua database synced lyrics belum tersedia.
     */
    suspend fun fetchPlainLyrics(
        title: String,
        artistName: String,
        trackId: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        val videoId = if (trackId != null && isLikelyYouTubeVideoId(trackId)) {
            trackId
        } else {
            val cleanQuery = listOf(title.trim(), artistName.trim())
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { return@withContext Result.failure(StreamingError.Unavailable("Kata kunci kosong")) }
            val candidates = searchTracks(cleanQuery, limit = 5).getOrDefault(emptyList())
            pickBestStrictMatch(
                StreamLookupRequest(
                    trackId = trackId ?: "yt_lyrics",
                    title = title,
                    artistName = artistName,
                ),
                candidates,
            )?.id ?: candidates.firstOrNull()?.id
                ?: return@withContext Result.failure(StreamingError.Unavailable("Video YouTube Music tidak ditemukan"))
        }

        val nextBody = buildJsonObject {
            put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
            put("videoId", videoId)
        }
        val nextRaw = postInnerTube(InnerTubeProfiles.WEB_REMIX, "next", nextBody.toString())
            .getOrElse { return@withContext Result.failure(it) }
        val browseId = InnerTubeParser.parseLyricsBrowseIdFromNext(nextRaw)
            ?: return@withContext Result.failure(StreamingError.Unavailable("Lirik tidak tersedia di YouTube Music"))

        val browseBody = buildJsonObject {
            put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
            put("browseId", browseId)
        }
        val browseRaw = postInnerTube(InnerTubeProfiles.WEB_REMIX, "browse", browseBody.toString())
            .getOrElse { return@withContext Result.failure(it) }
        val text = InnerTubeParser.parseLyricsFromBrowse(browseRaw)
            ?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(StreamingError.Unavailable("Lirik YouTube Music kosong"))
        Result.success(text)
    }
}
