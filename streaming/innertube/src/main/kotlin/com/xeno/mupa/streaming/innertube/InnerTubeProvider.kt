package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.AudioQualityPreference
import com.xeno.mupa.streaming.api.ExtendedCollectionCatalogProvider
import com.xeno.mupa.streaming.api.RadioPage
import com.xeno.mupa.streaming.api.RemoteAlbumItem
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingCatalogProvider
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.StreamingRadioProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Klien InnerTube Mupa (guest mode, tanpa login/cookie).
 * - Mendukung visitorData otomatis untuk VISIONOS / ANDROID_VR / IOS.
 * - Mengisolasi seluruh detail YouTube + fallback NewPipeExtractor di dalam modul :streaming:innertube.
 */
class InnerTubeProvider(
    private val httpClient: OkHttpClient = defaultHttpClient(),
) : StreamingAudioProvider, StreamingCatalogProvider, StreamingRadioProvider, ExtendedCollectionCatalogProvider {

    override val providerId: String = "innertube"
    override val priority: Int = 10
    override val catalogPriority: Int = 30
    override val supportsDirectTrackId: Boolean = true

    private data class CachedVisitor(val visitorData: String, val expiresAtMs: Long)

    private val visitorCache = ConcurrentHashMap<String, CachedVisitor>()
    private val crossMatchVideoIdCache = ConcurrentHashMap<String, String>()

    // Ingat profil klien tercepat yang terakhir berhasil agar lagu berikutnya tidak buang waktu coba klien gagal
    @Volatile
    private var preferredStreamProfileId: String? = null

    // Cooldown sementara untuk profil yang baru saja stall/403 agar retry langsung berpindah ke klien/edge CDN lain
    private val demotedProfilesUntilMs = ConcurrentHashMap<String, Long>()

    private val playerFastClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(3_500L, TimeUnit.MILLISECONDS)
            .readTimeout(4_500L, TimeUnit.MILLISECONDS)
            .writeTimeout(4_000L, TimeUnit.MILLISECONDS)
            .callTimeout(5_500L, TimeUnit.MILLISECONDS)
            .build()
    }

    private val probeFastClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .protocols(listOf(okhttp3.Protocol.HTTP_1_1))
            .connectTimeout(2_500L, TimeUnit.MILLISECONDS)
            .readTimeout(3_000L, TimeUnit.MILLISECONDS)
            .callTimeout(3_500L, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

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
            else -> com.xeno.mupa.streaming.api.VerifiedStreamIdStore.get(seedTrack.id)
                ?: crossMatchVideoIdCache[seedTrack.id]
                ?: run {
                    val q = "${seedTrack.artistName} ${seedTrack.title}".trim()
                    val fast = searchSongsFast(q, limit = 6)
                    val matched = pickRankedStrictMatches(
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
                        crossMatchVideoIdCache[seedTrack.id] = matched.id
                        com.xeno.mupa.streaming.api.VerifiedStreamIdStore.put(seedTrack.id, matched.id)
                    }
                    matched?.id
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

    fun invalidateVideoMatch(trackId: String) {
        crossMatchVideoIdCache.remove(trackId)
        com.xeno.mupa.streaming.api.VerifiedStreamIdStore.remove(trackId)
    }

    /** Dipanggil bila ExoPlayer menemui HTTP 403/410 agar resolusi berikutnya memverifikasi ulang profil klien. */
    fun clearPreferredProfile() {
        val prev = preferredStreamProfileId
        preferredStreamProfileId = null
        if (!prev.isNullOrBlank()) {
            demotedProfilesUntilMs[prev] = System.currentTimeMillis() + PROFILE_DEMOTE_COOLDOWN_MS
        }
        visitorCache.clear()
    }

    /**
     * Dipanggil oleh Stall Watchdog v2 (v4.8.0) saat stream macet di tengah lagu:
     * menurunkan sementara profil aktif saat ini (mis. VISIONOS -> IPADOS -> IOS) agar
     * retry segera mendapat edge CDN & sesi baru tanpa berputar di profil macet yang sama.
     */
    fun rotateStreamProfile() {
        val current = preferredStreamProfileId ?: InnerTubeProfiles.STREAM_WALK_ORDER.firstOrNull()?.id
        preferredStreamProfileId = null
        if (!current.isNullOrBlank()) {
            demotedProfilesUntilMs[current] = System.currentTimeMillis() + PROFILE_DEMOTE_COOLDOWN_MS
            val prefix = "$current:"
            visitorCache.keys.filter { it == current || it.startsWith(prefix) }.forEach { visitorCache.remove(it) }
        }
    }

    internal fun buildProfileWalkOrder(nowMs: Long = System.currentTimeMillis()): List<InnerTubeClientProfile> {
        val preferredId = preferredStreamProfileId
        val usePremiumWebRemixFirst = InnerTubeAuthConfig.hasValidAuth() && InnerTubeAuthConfig.preferPremium256k
        return InnerTubeProfiles.STREAM_WALK_ORDER.sortedWith(
            compareBy<InnerTubeClientProfile> { profile ->
                val demotedUntil = demotedProfilesUntilMs[profile.id] ?: 0L
                when {
                    demotedUntil > nowMs -> 3 // Profil bermasalah dipindah ke belakang sementara
                    usePremiumWebRemixFirst && profile.id == InnerTubeProfiles.WEB_REMIX.id -> 0
                    preferredId != null && profile.id == preferredId -> 1
                    else -> 2
                }
            },
        )
    }

    /** Pra-hangatkan visitorData VISIONOS di latar belakang saat aplikasi dibuka agar lagu pertama 0ms delay & bebas 403 mid-song. */
    suspend fun warmVisitorData() {
        runSuspendCatching { getOrFetchVisitorData(InnerTubeProfiles.VISIONOS) }
    }

    /** Pencarian cepat 1-request khusus shelf Lagu resmi untuk pemetaan cepat audio (hemat 50% traffic InnerTube). */
    private suspend fun searchSongsFast(query: String, limit: Int): List<Track> {
        val cleanedQuery = query.replace(Regex("""\s*[-–—|/]+\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { query.trim() }
        val withFilter = buildJsonObject {
            put("context", InnerTubeProfiles.WEB_REMIX.buildContextJson())
            put("query", cleanedQuery)
            put("params", SONGS_FILTER_PARAMS)
        }
        return postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", withFilter.toString())
            .fold(
                onSuccess = { InnerTubeParser.parseSearchTracks(it, limit).getOrDefault(emptyList()) },
                onFailure = { emptyList() },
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

    override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> =
        withContext(Dispatchers.IO) {
            var lastError: Throwable = StreamingError.Unavailable("Semua klien InnerTube gagal")
            val triedVideoIds = HashSet<String>()

            suspend fun tryResolveCandidateIds(ids: Collection<String>, verifyVideoMeta: Boolean): ResolvedStream? {
                for (videoId in ids) {
                    if (!triedVideoIds.add(videoId)) continue
                    val streamResult = resolveSingleVideoId(videoId, request, verifyVideoMeta = verifyVideoMeta)
                    val resolved = streamResult.getOrNull()
                    if (resolved != null) {
                        if (!isLikelyYouTubeVideoId(request.trackId)) {
                            crossMatchVideoIdCache[request.trackId] = videoId
                            com.xeno.mupa.streaming.api.VerifiedStreamIdStore.put(request.trackId, videoId)
                        }
                        return resolved
                    }
                    val err = streamResult.exceptionOrNull()
                    if (err != null) lastError = err
                    // Hapus dari cache jika videoId lama ternyata sudah tidak tersedia/terblokir/mismatch
                    if (crossMatchVideoIdCache[request.trackId] == videoId) {
                        crossMatchVideoIdCache.remove(request.trackId)
                    }
                    if (com.xeno.mupa.streaming.api.VerifiedStreamIdStore.get(request.trackId) == videoId) {
                        com.xeno.mupa.streaming.api.VerifiedStreamIdStore.remove(request.trackId)
                    }
                }
                return null
            }

            // 0. Jalur super-cepat: bila trackId sudah videoId YouTube atau sudah ada di VerifiedStreamIdStore/cache,
            //    langsung resolve TANPA memanggil searchTracks (hemat 400–1200ms per lagu!).
            if (isLikelyYouTubeVideoId(request.trackId)) {
                tryResolveCandidateIds(listOf(request.trackId), verifyVideoMeta = false)
                    ?.let { return@withContext Result.success(it) }
            } else {
                val cachedId = com.xeno.mupa.streaming.api.VerifiedStreamIdStore.get(request.trackId)
                    ?: crossMatchVideoIdCache[request.trackId]
                cachedId?.let { vid ->
                    tryResolveCandidateIds(listOf(vid), verifyVideoMeta = true)
                        ?.let { return@withContext Result.success(it) }
                }
            }

            // 1. Kumpulkan kandidat videoId: pakai searchSongsFast (1 request!) dulu.
            //    Jika strict match kosong karena lintas aksara (mis. Deezer "George Lam - Gan Ai Gan Zuo" vs
            //    YouTube Music "林子祥 - 敢愛敢做", atau J-Pop/K-Pop romanisasi vs Kanji/Hangul), langsung pakai
            //    peringkat teratas YouTube Music yang durasinya cocok (hemat 3-5 detik pencarian ulang sia-sia!).
            val candidateVideoIds = LinkedHashSet<String>()
            val primaryQuery = "${request.artistName} ${request.title}".trim()
            val fastCandidates = searchSongsFast(primaryQuery, limit = 8)
            pickRankedStrictMatches(request, fastCandidates, maxCandidates = 4).forEach {
                candidateVideoIds.add(it.id)
            }
            if (candidateVideoIds.isEmpty() && fastCandidates.isNotEmpty()) {
                pickCrossScriptFallbackMatches(request, fastCandidates, maxCandidates = 3).forEach {
                    candidateVideoIds.add(it.id)
                }
            }
            if (candidateVideoIds.isEmpty()) {
                val broadCandidates = searchTracks(primaryQuery, limit = 10).getOrDefault(emptyList())
                pickRankedStrictMatches(request, broadCandidates, maxCandidates = 4).forEach {
                    candidateVideoIds.add(it.id)
                }
                if (candidateVideoIds.isEmpty() && broadCandidates.isNotEmpty()) {
                    pickCrossScriptFallbackMatches(request, broadCandidates, maxCandidates = 3).forEach {
                        candidateVideoIds.add(it.id)
                    }
                }
            }

            if (candidateVideoIds.isEmpty()) {
                val fallbackAudioCandidates = searchSongsFast("${request.artistName} ${request.title} official audio", limit = 6)
                pickRankedStrictMatches(request, fallbackAudioCandidates, maxCandidates = 3).forEach {
                    candidateVideoIds.add(it.id)
                }
                if (candidateVideoIds.isEmpty() && fallbackAudioCandidates.isNotEmpty()) {
                    pickCrossScriptFallbackMatches(request, fallbackAudioCandidates, maxCandidates = 2).forEach {
                        candidateVideoIds.add(it.id)
                    }
                }
            }

            if (candidateVideoIds.isEmpty()) {
                return@withContext Result.failure(
                    StreamingError.Unavailable(
                        "Tidak ditemukan audio cocok untuk \"${request.title}\" - ${request.artistName}",
                    ),
                )
            }

            tryResolveCandidateIds(candidateVideoIds, verifyVideoMeta = true)?.let { return@withContext Result.success(it) }

            // 2. Fallback pencarian kedua ("audio") jika semua video kandidat awal tidak tersedia di wilayah pengguna
            if (request.title.isNotBlank()) {
                val secondaryQuery = "${request.artistName} ${request.title} audio".trim()
                val extraCandidates = searchSongsFast(secondaryQuery, limit = 8)
                val extraIds = pickRankedStrictMatches(request, extraCandidates, maxCandidates = 3)
                    .ifEmpty { pickCrossScriptFallbackMatches(request, extraCandidates, maxCandidates = 2) }
                    .map { it.id }
                    .filterNot { it in triedVideoIds }
                tryResolveCandidateIds(extraIds, verifyVideoMeta = true)?.let { return@withContext Result.success(it) }
            }

            Result.failure(lastError)
        }

    private suspend fun resolveSingleVideoId(
        videoId: String,
        request: StreamLookupRequest,
        verifyVideoMeta: Boolean = false,
    ): Result<ResolvedStream> {
        var lastError: Throwable = StreamingError.Unavailable("Video tidak tersedia")
        val preferredId = preferredStreamProfileId
        val walkOrder = buildProfileWalkOrder()

        val effectiveQuality = if (MupaHyperEngineConfig.effectiveDataSaverEnabled) {
            com.xeno.mupa.streaming.api.AudioQualityPreference.LOW
        } else {
            request.quality
        }

        var unplayableCount = 0
        for (profile in walkOrder) {
            // Selalu kirim visitorData untuk klien native (termasuk VISIONOS) agar stream tidak diputus HTTP 403 di tengah lagu!
            // Sudah dipra-hangatkan di MupaApplication.onCreate() sehingga 0ms saat putar lagu.
            val visitorData = if (!profile.isNativeApp && !InnerTubeAuthConfig.visitorData.isNullOrBlank()) {
                InnerTubeAuthConfig.visitorData
            } else if (profile.ownVisitorId) {
                getOrFetchVisitorData(profile)
            } else {
                null
            }
            val poToken = if (!profile.isNativeApp) InnerTubeAuthConfig.activePoToken() else null
            val payload = buildJsonObject {
                // v5.4.0 Multi-Regional: pakai hl="en" khusus di /player (sambil tetap mempertahankan gl=activeRegion.gl!)
                // agar playabilityStatus.reason & videoDetails selalu seragam lintas semua region (JP/KR/CN/IN/ID/US).
                put("context", profile.buildContextJson(hl = "en", visitorData = visitorData))
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                if (!poToken.isNullOrBlank()) {
                    put(
                        "serviceIntegrityDimensions",
                        buildJsonObject { put("poToken", poToken) },
                    )
                }
            }
            val streamHeaders = profile.buildStreamHeaders()
            val raw = postInnerTube(profile, "player", payload.toString(), visitorData = visitorData)
            val parsed = raw.fold(
                onSuccess = {
                    InnerTubeParser.parsePlayerResponse(
                        rawJson = it,
                        quality = effectiveQuality,
                        requestHeaders = streamHeaders,
                    )
                },
                onFailure = { Result.failure(it) },
            )
            val parsedOk = parsed.getOrNull()
            val resolved = parsedOk?.stream
            if (resolved != null) {
                // v4.1.0 Post-Resolve Gate (0ms): validasi videoDetails /player sebelum audio menyentuh ExoPlayer!
                if (verifyVideoMeta && !isPlayerVideoDetailsCompatible(request, parsedOk)) {
                    return Result.failure(
                        StreamingError.Unavailable(
                            "Mismatch videoDetails untuk \"$videoId\" (${parsedOk.videoTitle} - ${parsedOk.videoAuthor})",
                        ),
                    )
                }
                // Fast-path: bila profil sudah terbukti lancar di sesi ini (preferredStreamProfileId == profile.id),
                // langsung serahkan URL ke ExoPlayer tanpa blocking probe 1KB (hemat 150–1000ms setiap lagu!).
                // Bila ExoPlayer suatu saat kena 403, MupaPlaybackService otomatis panggil clearPreferredProfile() & retry terverifikasi.
                val isAlreadyProvenProfile = (preferredId != null && preferredId == profile.id)
                if (isAlreadyProvenProfile || verifyStreamPlayable(resolved)) {
                    preferredStreamProfileId = profile.id
                    return Result.success(resolved)
                } else {
                    if (profile.ownVisitorId) visitorCache.remove(visitorCacheKey(profile))
                    lastError = StreamingError.BotCheck("Stream HTTP 403 dari ${profile.id}")
                    continue
                }
            }
            if (parsedOk?.hasCipheredAudioOnly == true) {
                // v5.2.1: Jika WEB_REMIX/profil hanya mengembalikan signatureCipher, demote sementara 3 menit
                // agar lagu berikutnya langsung meloncat ke VISIONOS/IPADOS dalam 0ms!
                demotedProfilesUntilMs[profile.id] = System.currentTimeMillis() + PROFILE_DEMOTE_COOLDOWN_MS
            }
            val err = parsed.exceptionOrNull()
            if (err is StreamingError.BotCheck && profile.ownVisitorId) {
                visitorCache.remove(visitorCacheKey(profile))
            }
            if (err != null) lastError = err
            // Jika 2 klien teratas sama-sama menyatakan video tidak tersedia / geo-blocked,
            // segera berhenti agar cepat beralih ke kandidat videoId berikutnya (hemat 3-4 detik!).
            if (err is StreamingError.Unavailable || err is StreamingError.GeoBlocked) {
                unplayableCount++
                if (unplayableCount >= 2) {
                    return Result.failure(lastError)
                }
            }
        }

        // Fallback terisolasi ke NewPipeExtractor (untuk stream bersignature/n-param) + verifikasi anti-403
        return resolveWithNewPipe(videoId, effectiveQuality).fold(
            onSuccess = { npStream ->
                if (verifyStreamPlayable(npStream)) {
                    Result.success(npStream)
                } else {
                    Result.failure(StreamingError.BotCheck("Stream NewPipe ditolak HTTP 403"))
                }
            },
            onFailure = { npErr -> Result.failure(if (lastError is StreamingError) lastError else npErr) },
        )
    }

    private fun visitorCacheKey(profile: InnerTubeClientProfile): String =
        "${profile.id}:${com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.gl}"

    private fun getCachedVisitorDataOnly(profile: InnerTubeClientProfile): String? {
        val now = System.currentTimeMillis()
        val cached = visitorCache[visitorCacheKey(profile)]
        return if (cached != null && now < cached.expiresAtMs) cached.visitorData else null
    }

    /**
     * Validasi cepat (Range: bytes=0-1023) sebelum menyerahkan URL audio ke ExoPlayer.
     * Menangkap HTTP 403 / URL kadaluwarsa dalam ~80ms sehingga ExoPlayer tidak pernah gagal 403 di layar!
     */
    private suspend fun verifyStreamPlayable(stream: ResolvedStream): Boolean {
        return runSuspendCatching {
            val builder = Request.Builder()
                .url(stream.url)
                .header("Range", "bytes=0-1023")
                .get()
            stream.headers.forEach { (k, v) -> builder.header(k, v) }
            probeFastClient.newCall(builder.build()).awaitResponse().use { resp ->
                resp.code == 200 || resp.code == 206
            }
        }.getOrDefault(false)
    }

    private suspend fun getOrFetchVisitorData(profile: InnerTubeClientProfile): String? {
        val now = System.currentTimeMillis()
        val key = visitorCacheKey(profile)
        val cached = visitorCache[key]
        if (cached != null && now < cached.expiresAtMs) {
            return cached.visitorData
        }
        val body = buildJsonObject {
            put("context", profile.buildContextJson())
        }
        val raw = postInnerTube(profile, "visitor_id", body.toString()).getOrNull() ?: return null
        val vd = InnerTubeParser.extractVisitorData(raw)?.takeIf { it.isNotBlank() } ?: return null
        visitorCache[key] = CachedVisitor(vd, now + TimeUnit.MINUTES.toMillis(30))
        return vd
    }

    private fun resolveWithNewPipe(
        videoId: String,
        quality: AudioQualityPreference,
    ): Result<ResolvedStream> = runCatching {
        ensureNewPipeInitialized(httpClient)
        val url = "https://www.youtube.com/watch?v=$videoId"
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val audioStreams = info.audioStreams.orEmpty().filter { !it.content.isNullOrBlank() }
        val maxKbps = when (quality) {
            AudioQualityPreference.LOW -> 80
            AudioQualityPreference.MEDIUM -> 140
            AudioQualityPreference.HIGH -> Int.MAX_VALUE
        }
        val selected = audioStreams
            .filter { it.averageBitrate <= maxKbps }
            .maxByOrNull { it.averageBitrate }
            ?: audioStreams.maxByOrNull { it.averageBitrate }
            ?: throw StreamingError.Unavailable("NewPipe tidak menemukan stream audio")

        ResolvedStream(
            url = selected.content,
            mimeType = selected.format?.mimeType ?: "audio/mp4",
            bitrateKbps = selected.averageBitrate.takeIf { it > 0 },
            expiresAtEpochMs = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(4),
        )
    }.recoverCatching { err ->
        if (err is StreamingError) throw err
        throw StreamingError.Network("Fallback NewPipe gagal: ${err.message}", err)
    }

    private suspend fun postInnerTube(
        profile: InnerTubeClientProfile,
        endpoint: String,
        jsonBody: String,
        visitorData: String? = null,
    ): Result<String> {
        val url = "${profile.apiOrigin}/youtubei/v1/$endpoint?prettyPrint=false"
        val hl = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.hl
        val acceptLang = if (endpoint == "player" || hl.startsWith("en", ignoreCase = true)) {
            "en-US,en;q=0.9"
        } else {
            "$hl,en-US;q=0.8,en;q=0.7"
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", profile.userAgent)
            .header("Accept-Language", acceptLang)
            .header("X-YouTube-Client-Name", profile.clientNameHeaderId)
            .header("X-YouTube-Client-Version", profile.clientVersion)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))

        // Klien aplikasi native (VISIONOS/ANDROID_VR/IOS) TIDAK mengirim Origin/Referer browser agar tidak memicu HTTP 403!
        if (!profile.isNativeApp) {
            reqBuilder.header("Origin", profile.apiOrigin)
            reqBuilder.header("Referer", "${profile.apiOrigin}/")
            // v5.1.0: Lampirkan autentikasi YouTube Music (`SAPISIDHASH` + Cookie) pada klien WEB_REMIX bila login aktif
            if (InnerTubeAuthConfig.hasValidAuth()) {
                val cookie = InnerTubeAuthConfig.cookie
                val sapisid = InnerTubeAuthConfig.sapisid
                if (!cookie.isNullOrBlank() && !sapisid.isNullOrBlank()) {
                    reqBuilder.header("Cookie", cookie)
                    reqBuilder.header("Authorization", InnerTubeAuthConfig.computeSapisidHash(sapisid, profile.apiOrigin))
                    reqBuilder.header("X-Origin", profile.apiOrigin)
                    reqBuilder.header("X-Goog-AuthUser", "0")
                    InnerTubeAuthConfig.dataSyncId?.takeIf { it.isNotBlank() }?.let { syncId ->
                        reqBuilder.header("X-Goog-PageId", syncId.substringBefore("||"))
                    }
                }
            }
        }

        profile.apiFormatVersion?.let { reqBuilder.header("X-YouTube-Api-Format-Version", it) }
        if (!visitorData.isNullOrBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitorData)
        }

        return try {
            val activeClient = if (endpoint == "player" || endpoint == "visitor_id") playerFastClient else httpClient
            activeClient.newCall(reqBuilder.build()).awaitResponse().use { response ->
                val text = response.body?.string().orEmpty()
                when (response.code) {
                    in 200..299 -> Result.success(text)
                    429 -> Result.failure(
                        StreamingError.RateLimited(
                            retryAfterSeconds = response.header("Retry-After")?.toLongOrNull(),
                        ),
                    )
                    403 -> Result.failure(StreamingError.BotCheck("HTTP 403 dari InnerTube (${profile.id})"))
                    else -> Result.failure(StreamingError.Network("HTTP ${response.code} dari InnerTube (${profile.id})"))
                }
            }
        } catch (io: IOException) {
            Result.failure(StreamingError.Network("Koneksi InnerTube gagal: ${io.message}", io))
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val SONGS_FILTER_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
        private const val ARTISTS_FILTER_PARAMS = "EgWKAQIgAWoKEAkQBRAKEAMQBA=="
        private const val ALBUMS_FILTER_PARAMS = "EgWKAQIYAWoKEAkQBRAKEAMQBA=="
        private const val COMMUNITY_PLAYLISTS_FILTER_PARAMS = "EgeKAQQoAEABagoQAxAEEAkQBRAK"
        private const val PROFILE_DEMOTE_COOLDOWN_MS = 180_000L
        private val newPipeReady = AtomicBoolean(false)

        fun isLikelyYouTubeVideoId(id: String): Boolean =
            Regex("""^[A-Za-z0-9_-]{11}$""").matches(id)

        private val EXPLICIT_VIDEO_OR_ALT_QUERY_REGEX = Regex(
            """(?i)\b(?:mv|m/v|music\s+video|official\s+video|lyric\s+video|lyrics?|lirik|slowed|sped\s*up|nightcore|remix|live|acoustic|cover|karaoke|instrumental|extended|1\s*hour|1\s*jam)\b""",
        )
        private val NON_ALNUM_QUERY_REGEX = Regex("""[^\p{L}\p{N}]+""")

        /**
         * Menentukan apakah shelf Lagu resmi (`songsList`, ATV) lebih tepat ditempatkan di atas
         * pencarian bebas (`broadList`, rawan Music Video ber-intro panjang atau upload UGC).
         */
        internal fun shouldPreferSongsOverBroad(query: String, songsList: List<Track>): Boolean {
            if (songsList.isEmpty()) return false
            val q = query.trim().lowercase()
            if (q.isEmpty() || EXPLICIT_VIDEO_OR_ALT_QUERY_REGEX.containsMatchIn(q)) return false
            fun mergeAcronyms(tokens: List<String>): List<String> = buildList {
                var i = 0
                while (i < tokens.size) {
                    val tok = tokens[i]
                    if (tok.length == 1 && tok[0].isLetter()) {
                        val sb = StringBuilder(tok)
                        var j = i + 1
                        while (j < tokens.size && tokens[j].length == 1 && tokens[j][0].isLetter()) {
                            sb.append(tokens[j])
                            j++
                        }
                        if (sb.length >= 2) add(sb.toString())
                        i = j
                    } else {
                        if (tok.length >= 2) add(tok)
                        i++
                    }
                }
            }
            val qTokens = mergeAcronyms(
                NON_ALNUM_QUERY_REGEX.replace(q, " ")
                    .trim()
                    .split(' ')
                    .filter { it.isNotEmpty() },
            ).distinct()
            if (qTokens.isEmpty()) return true
            return songsList.take(3).any { cand ->
                val hay = NON_ALNUM_QUERY_REGEX.replace("${cand.title} ${cand.artistName}".lowercase(), " ")
                val rawHayTokens = hay.trim().split(' ').filter { it.isNotEmpty() }
                val hayTokens = (rawHayTokens + mergeAcronyms(rawHayTokens)).toSet()
                val titleNorm = NON_ALNUM_QUERY_REGEX.replace(cand.title.lowercase(), " ").trim()
                val qNorm = qTokens.joinToString(" ")
                val hits = qTokens.count { tok -> tok in hayTokens || hay.contains(tok) }
                titleNorm == qNorm || (hits.toFloat() / qTokens.size.toFloat()) >= 0.75f
            }
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        private val newPipeLock = Any()

        private fun ensureNewPipeInitialized(client: OkHttpClient) {
            if (newPipeReady.get()) return
            synchronized(newPipeLock) {
                if (!newPipeReady.get()) {
                    NewPipe.init(OkHttpNewPipeDownloader(client))
                    newPipeReady.set(true)
                }
            }
        }

        internal fun pickBestStrictMatch(
            request: StreamLookupRequest,
            candidates: List<Track>,
        ): Track? = pickRankedStrictMatches(request, candidates, maxCandidates = 1).firstOrNull()

        internal fun pickRankedStrictMatches(
            request: StreamLookupRequest,
            candidates: List<Track>,
            maxCandidates: Int = 4,
        ): List<Track> {
            val targetTitle = com.xeno.mupa.core.model.SmartQueueFilter.normalizeTitle(request.title)
            val targetArtist = cleanChannelSuffix(
                com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(request.artistName),
            )
            val fullTargetArtist = cleanChannelSuffix(
                com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(request.artistName),
            )
            val targetIsAlt = com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(request.title)
            val scored = ArrayList<Pair<Track, Float>>(candidates.size)
            val fallbacks = ArrayList<Pair<Track, Float>>(candidates.size)
            for (cand in candidates) {
                val candTitle = com.xeno.mupa.core.model.SmartQueueFilter.normalizeTitle(cand.title)
                val candPrimaryArtist = cleanChannelSuffix(
                    com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(cand.artistName),
                )
                val candFullArtist = cleanChannelSuffix(
                    com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(cand.artistName),
                )
                val candIsAlt = com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(cand.title) ||
                    com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(cand.artistName)
                // v4.1.0: Tolak keras cover/karaoke/tribute/deep house/arabic bila user tidak memintanya!
                if (!targetIsAlt && candIsAlt) continue

                val rawTitleSim = tokenSim(targetTitle, candTitle)
                if (targetTitle.isNotEmpty() && rawTitleSim < 0.55f) continue

                // v4.1.0 Strict Artist Guard: artis wajib cocok (mencegah lowren / Cj Borika / Release - Topic lolos sebagai Coldplay!)
                val rawArtistSim = if (targetArtist.isNotEmpty()) {
                    maxOf(
                        tokenSim(targetArtist, candPrimaryArtist),
                        tokenSim(targetArtist, candFullArtist),
                        if (fullTargetArtist.isNotEmpty()) tokenSim(fullTargetArtist, candFullArtist) else 0f,
                    )
                } else {
                    0.70f
                }
                if (targetArtist.isNotEmpty() && rawArtistSim < 0.45f) continue

                val titleSim = rawTitleSim * 0.50f
                val artistSim = rawArtistSim * 0.35f
                val durSim = when {
                    request.durationMs <= 0L || cand.durationMs <= 0L -> 0.08f
                    kotlin.math.abs(request.durationMs - cand.durationMs) <= 3_000L -> 0.15f
                    kotlin.math.abs(request.durationMs - cand.durationMs) <= 8_000L -> 0.09f
                    kotlin.math.abs(request.durationMs - cand.durationMs) <= 18_000L -> 0.0f
                    else -> -0.40f
                }
                if (request.durationMs > 0L && cand.durationMs > 0L && kotlin.math.abs(request.durationMs - cand.durationMs) > 25_000L) {
                    continue
                }
                val score = (titleSim + artistSim + durSim).coerceIn(0f, 1f)
                if (score >= 0.70f) {
                    scored.add(cand to score)
                } else if (rawTitleSim >= 0.60f && rawArtistSim >= 0.45f && score >= 0.55f) {
                    fallbacks.add(cand to score)
                }
            }
            val combined = (scored.sortedByDescending { it.second } + fallbacks.sortedByDescending { it.second })
                .map { it.first }
                .distinctBy { it.id }
            return combined.take(maxCandidates)
        }

        /**
         * v4.1.0 Post-Resolve Gate (0ms): validasi `videoDetails` dari respons `/player` YouTube
         * sebelum stream dilepas ke ExoPlayer. Menjamin 0% salah lagu walau lintas provider!
         */
        internal fun isPlayerVideoDetailsCompatible(
            request: StreamLookupRequest,
            parsed: InnerTubeParser.ParsedPlayerStream,
        ): Boolean {
            val vTitle = parsed.videoTitle?.takeIf { it.isNotBlank() } ?: return true
            val vAuthor = parsed.videoAuthor?.takeIf { it.isNotBlank() }.orEmpty()
            val targetTitle = com.xeno.mupa.core.model.SmartQueueFilter.normalizeTitle(request.title)
            val targetArtist = cleanChannelSuffix(
                com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(request.artistName),
            )
            if (targetTitle.isBlank()) return true

            // v5.4.0: Deteksi lintas keluarga aksara (Latin vs Hangul vs Kana/Hanzi vs Devanagari)
            // agar lagu JP Kanji vs KR Hangul tidak keliru ditolak sebagai Mismatch videoDetails!
            val crossScript = dominantScriptFamily(request.title) != dominantScriptFamily(vTitle) ||
                (request.artistName.isNotBlank() && dominantScriptFamily(request.artistName) != dominantScriptFamily(vAuthor))

            val targetIsAlt = com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(request.title)
            if (!targetIsAlt && (
                com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(vTitle) ||
                    com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(vAuthor)
                )
            ) {
                return false
            }

            if (request.durationMs > 0L && parsed.videoLengthSeconds > 0L) {
                val diffMs = kotlin.math.abs(request.durationMs - parsed.videoLengthSeconds * 1_000L)
                if (diffMs > 28_000L) return false
            }

            if (crossScript) return true

            val candTitle = com.xeno.mupa.core.model.SmartQueueFilter.normalizeTitle(vTitle)
            val candAuthorPrimary = cleanChannelSuffix(
                com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(vAuthor),
            )
            val candAuthorFull = cleanChannelSuffix(
                com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(vAuthor),
            )

            val titleOk = tokenSim(targetTitle, candTitle) >= 0.50f
            if (!titleOk) return false

            if (targetArtist.isNotEmpty() && candAuthorFull.isNotEmpty()) {
                val authorSim = maxOf(
                    tokenSim(targetArtist, candAuthorPrimary),
                    tokenSim(targetArtist, candAuthorFull),
                    // Untuk video resmi seperti "Coldplay - Hymn For The Weekend (Official Video)" di channel artis
                    if (candAuthorFull == "various artists" || candAuthorFull == "release") 0f else tokenSim(targetArtist, candTitle) * 0.85f,
                )
                if (authorSim < 0.42f) return false
            }
            return true
        }

        /**
         * Fallback lintas-aksara HANYA untuk lagu non-Latin (Kanton/Mandarin Pinyin vs Hanzi, J-Pop romaji vs Kanji,
         * K-Pop vs Hangul, Arab, Thai, Sirilik). v4.1.0: DILARANG berjalan untuk lagu Latin vs Latin agar
         * tidak pernah meloloskan lagu cover/salah artis!
         */
        internal fun pickCrossScriptFallbackMatches(
            request: StreamLookupRequest,
            candidates: List<Track>,
            maxCandidates: Int = 3,
        ): List<Track> {
            val reqHasNonLatin = containsNonLatinScript(request.title) || containsNonLatinScript(request.artistName)
            val eligible = candidates.filter { cand ->
                val candHasNonLatin = containsNonLatinScript(cand.title) || containsNonLatinScript(cand.artistName)
                reqHasNonLatin || candHasNonLatin
            }
            if (eligible.isEmpty()) return emptyList()

            val targetIsAlt = com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(request.title)
            val scored = eligible.mapIndexedNotNull { idx, cand ->
                if (!targetIsAlt && com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(cand.title)) {
                    return@mapIndexedNotNull null
                }
                if (request.durationMs > 0L && cand.durationMs > 0L && kotlin.math.abs(request.durationMs - cand.durationMs) > 25_000L) {
                    return@mapIndexedNotNull null
                }
                val rankScore = (1.0f - (idx * 0.12f)).coerceAtLeast(0.15f)
                val durBonus = when {
                    request.durationMs <= 0L || cand.durationMs <= 0L -> 0.15f
                    kotlin.math.abs(request.durationMs - cand.durationMs) <= 4_000L -> 0.55f
                    kotlin.math.abs(request.durationMs - cand.durationMs) <= 12_000L -> 0.35f
                    kotlin.math.abs(request.durationMs - cand.durationMs) <= 25_000L -> 0.10f
                    else -> -0.25f
                }
                cand to (rankScore + durBonus)
            }
            return scored
                .sortedByDescending { it.second }
                .map { it.first }
                .distinctBy { it.id }
                .take(maxCandidates)
        }

        private fun cleanChannelSuffix(artist: String): String =
            artist.replace(Regex("""\b(topic|vevo|official|music)\b"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()

        private fun containsNonLatinScript(s: String): Boolean = s.any { ch ->
            val code = ch.code
            code in 0x0400..0x04FF || // Cyrillic
                code in 0x0600..0x06FF || // Arabic
                code in 0x0900..0x097F || // Devanagari
                code in 0x0E00..0x0E7F || // Thai
                code in 0x3040..0x30FF || // Hiragana & Katakana
                code in 0x3400..0x4DBF || // CJK Extension A
                code in 0x4E00..0x9FFF || // CJK Unified Ideographs
                code in 0xAC00..0xD7AF // Hangul
        }

        internal fun dominantScriptFamily(s: String): String {
            var hasHangul = false
            var hasKana = false
            var hasCjk = false
            var hasDevanagari = false
            var hasArabic = false
            var hasCyrillic = false
            var hasThai = false
            for (ch in s) {
                val code = ch.code
                when (code) {
                    in 0xAC00..0xD7AF -> hasHangul = true
                    in 0x3040..0x30FF -> hasKana = true
                    in 0x3400..0x4DBF, in 0x4E00..0x9FFF -> hasCjk = true
                    in 0x0900..0x097F -> hasDevanagari = true
                    in 0x0600..0x06FF -> hasArabic = true
                    in 0x0400..0x04FF -> hasCyrillic = true
                    in 0x0E00..0x0E7F -> hasThai = true
                }
            }
            return when {
                hasHangul -> "hangul"
                hasKana -> "kana"
                hasCjk -> "cjk"
                hasDevanagari -> "devanagari"
                hasArabic -> "arabic"
                hasCyrillic -> "cyrillic"
                hasThai -> "thai"
                else -> "latin"
            }
        }

        private fun containsNonSpaceScript(s: String): Boolean = s.any { ch ->
            val code = ch.code
            code in 0x3040..0x30FF || // Hiragana & Katakana
                code in 0x4E00..0x9FFF || // CJK Unified Ideographs
                code in 0x3400..0x4DBF || // CJK Extension A
                code in 0xAC00..0xD7AF || // Hangul
                code in 0x0E00..0x0E7F // Thai
        }

        private fun tokenSim(a: String, b: String): Float {
            if (a.isEmpty() || b.isEmpty()) return 0f
            if (a == b) return 1f
            if (a.contains(b) || b.contains(a)) return 0.90f
            val ta = a.split(' ').filter { it.isNotBlank() }.toSet()
            val tb = b.split(' ').filter { it.isNotBlank() }.toSet()
            val union = ta.union(tb).size.toFloat()
            val wordSim = if (union > 0f) ta.intersect(tb).size.toFloat() / union else 0f
            if (wordSim > 0f || (!containsNonSpaceScript(a) && !containsNonSpaceScript(b))) {
                return wordSim
            }
            // Untuk aksara CJK/Jepang/Korea/Thai tanpa spasi (mis. Tradisional vs Sederhana): hitung irisan karakter
            val ca = a.filterNot(Char::isWhitespace).toSet()
            val cb = b.filterNot(Char::isWhitespace).toSet()
            val cUnion = ca.union(cb).size.toFloat()
            return if (cUnion > 0f) ca.intersect(cb).size.toFloat() / cUnion else 0f
        }
    }
}

private class OkHttpNewPipeDownloader(
    private val client: OkHttpClient,
) : Downloader() {
    override fun execute(request: NpRequest): NpResponse {
        val builder = Request.Builder().url(request.url())
        request.headers().forEach { (key, values) ->
            values.forEach { value -> builder.addHeader(key, value) }
        }
        val bodyBytes = request.dataToSend()
        when (request.httpMethod()) {
            "POST" -> builder.post((bodyBytes ?: ByteArray(0)).toRequestBody(null))
            "HEAD" -> builder.head()
            else -> builder.get()
        }
        client.newCall(builder.build()).execute().use { resp ->
            return NpResponse(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                resp.body?.string(),
                resp.request.url.toString(),
            )
        }
    }
}
