package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.AudioQualityPreference
import com.xeno.mupa.streaming.api.ExtendedCollectionCatalogProvider
import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
import com.xeno.mupa.streaming.api.RadioPage
import com.xeno.mupa.streaming.api.RemoteAlbumItem
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingCatalogProvider
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.StreamingRadioProvider
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.monotonicMillis
import com.xeno.mupa.streaming.api.remainingBudgetMs
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Klien InnerTube Mupa (guest mode, tanpa login/cookie).
 * - Mendukung visitorData otomatis untuk VISIONOS / ANDROID_VR / IOS.
 * - Mengisolasi seluruh detail YouTube + fallback NewPipeExtractor di dalam modul :streaming:innertube.
 */
class InnerTubeProvider(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val monotonicClockMs: () -> Long = ::monotonicMillis,
) : StreamingAudioProvider, StreamingCatalogProvider, StreamingRadioProvider, ExtendedCollectionCatalogProvider {

    override val providerId: String = "innertube"
    override val priority: Int = 10
    override val catalogPriority: Int = 30
    override val supportsDirectTrackId: Boolean = true

    /** Provider epoch jaringan dari NetworkStateCoordinator untuk melewati probe 1 KB duplikat. */
    @Volatile
    var networkEpochProvider: () -> Long = { 0L }

    private data class CachedVisitor(val visitorData: String, val expiresAtMs: Long)

    private val visitorCache = ConcurrentHashMap<String, CachedVisitor>()

    // Ingat profil klien tercepat yang terakhir berhasil agar lagu berikutnya tidak buang waktu coba klien gagal
    @Volatile
    private var preferredStreamProfileId: String? = null

    // Profil yang sudah terverifikasi playable di networkEpoch saat ini (lewati probe 1 KB berulang)
    private val provenProfileEpochs = ConcurrentHashMap<String, Long>()

    // Profil yang terbukti melayani byte SETELAH batas 2 MiB di epoch ini. URL tanpa PO token bisa lolos probe awal
    // lalu ditolak HTTP 403 tepat setelah 2 MiB (~2:09 pada 128 kbps), jadi lagu panjang butuh bukti tersendiri.
    private val uncappedProfileEpochs = ConcurrentHashMap<String, Long>()

    // Cooldown sementara untuk profil yang baru saja stall/403 agar retry langsung berpindah ke klien/edge CDN lain
    private val demotedProfilesUntilMs = ConcurrentHashMap<String, Long>()

    private val playerFastClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(3_500L, TimeUnit.MILLISECONDS)
            .readTimeout(4_500L, TimeUnit.MILLISECONDS)
            .writeTimeout(4_000L, TimeUnit.MILLISECONDS)
            .callTimeout(5_500L, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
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

    fun invalidateVideoMatch(trackId: String) {
        VerifiedStreamIdStore.invalidate(trackId)
    }

    /** Dipanggil bila ExoPlayer menemui HTTP 403/410 agar resolusi berikutnya memverifikasi ulang profil klien. */
    fun clearPreferredProfile() {
        val prev = preferredStreamProfileId
        preferredStreamProfileId = null
        provenProfileEpochs.clear()
        uncappedProfileEpochs.clear()
        if (!prev.isNullOrBlank()) demoteProfile(prev)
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
            demoteProfile(current)
            val prefix = "$current:"
            visitorCache.keys.filter { it == current || it.startsWith(prefix) }.forEach { visitorCache.remove(it) }
        }
    }

    /** Turunkan profil sementara; jeda yang lebih panjang (mis. dibatasi 2 MiB) tidak dipendekkan galat lain. */
    private fun demoteProfile(profileId: String, cooldownMs: Long = PROFILE_DEMOTE_COOLDOWN_MS) {
        provenProfileEpochs.remove(profileId)
        uncappedProfileEpochs.remove(profileId)
        demotedProfilesUntilMs.merge(profileId, System.currentTimeMillis() + cooldownMs) { a, b -> maxOf(a, b) }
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
    private suspend fun searchSongsFast(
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
        return postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", withFilter.toString(), reqCount = reqCount)
            .fold(
                onSuccess = { Result.success(InnerTubeParser.parseSearchTracks(it, limit).getOrDefault(emptyList())) },
                onFailure = { Result.failure(it) },
            )
    }

    /** Pencarian fallback 1-request tanpa filter shelf (hanya dipanggil bila searchSongsFast 0 hasil & budget cukup). */
    private suspend fun searchBroadFast(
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
        return postInnerTube(InnerTubeProfiles.WEB_REMIX, "search", plainBody.toString(), reqCount = reqCount)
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

    private data class SingleVideoOutcome(
        val stream: ResolvedStream,
        val videoLengthSeconds: Long,
        val profileId: String,
    )

    private sealed interface ProfileAttemptResult {
        data class Success(
            val stream: ResolvedStream,
            val videoLengthSeconds: Long,
            val profileId: String,
        ) : ProfileAttemptResult

        data class Mismatch(val error: StreamingError.Unavailable) : ProfileAttemptResult

        data class Failed(
            val error: Throwable,
            val isUnplayable: Boolean,
        ) : ProfileAttemptResult
    }

    private fun remainingMs(deadlineMs: Long): Long = remainingBudgetMs(deadlineMs, monotonicClockMs())

    override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> =
        resolveAudio(request, monotonicClockMs() + DEFAULT_RESOLVE_BUDGET_MS)

    override suspend fun resolveAudio(
        request: StreamLookupRequest,
        deadlineMs: Long,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        val startMonoMs = monotonicClockMs()
        val reqCount = AtomicInteger(0)
        var lastError: Throwable = StreamingError.Unavailable("Semua klien InnerTube gagal")
        val triedVideoIds = HashSet<String>()

        fun emitBench(videoId: String?, resolvedLenSec: Long, matchResult: String) {
            val durDeltaMs = if (request.durationMs > 0L && resolvedLenSec > 0L) {
                abs(request.durationMs - resolvedLenSec * 1_000L)
            } else {
                -1L
            }
            val elapsedMs = (monotonicClockMs() - startMonoMs).coerceAtLeast(0L)
            MupaStreamingDiagnostics.emitNetBench(
                "RESOLVE_MATCH",
                "trackId=${request.trackId} videoId=${videoId ?: "none"} reqCount=${reqCount.get()} durDeltaMs=$durDeltaMs matchResult=$matchResult elapsedMs=$elapsedMs",
            )
        }

        // 0. Jalur super-cepat (0 search request): ID YouTube langsung atau mapping terverifikasi di LRU/Room
        if (isLikelyYouTubeVideoId(request.trackId)) {
            triedVideoIds.add(request.trackId)
            val directRes = resolveSingleVideoId(
                videoId = request.trackId,
                request = request,
                verifyVideoMeta = false,
                deadlineMs = deadlineMs,
                reqCount = reqCount,
            )
            val ok = directRes.getOrNull()
            if (ok != null) {
                emitBench(request.trackId, ok.videoLengthSeconds, "direct_hit")
                return@withContext Result.success(ok.stream)
            }
            val err = directRes.exceptionOrNull()
            if (err is StreamingError.RateLimited) {
                emitBench(request.trackId, 0L, "rate_limited")
                return@withContext Result.failure(err)
            }
            if (err != null) lastError = err
            if (request.title.isBlank()) {
                emitBench(request.trackId, 0L, "direct_failed")
                return@withContext Result.failure(lastError)
            }
        } else {
            val cachedId = VerifiedStreamIdStore.getOrLoad(request.trackId)
            if (cachedId != null) {
                triedVideoIds.add(cachedId)
                val cachedRes = resolveSingleVideoId(
                    videoId = cachedId,
                    request = request,
                    verifyVideoMeta = true,
                    deadlineMs = deadlineMs,
                    reqCount = reqCount,
                )
                val ok = cachedRes.getOrNull()
                if (ok != null) {
                    emitBench(cachedId, ok.videoLengthSeconds, "verified_cache_hit")
                    return@withContext Result.success(ok.stream)
                }
                val err = cachedRes.exceptionOrNull()
                if (err is StreamingError.RateLimited) {
                    emitBench(cachedId, 0L, "rate_limited")
                    return@withContext Result.failure(err)
                }
                if (err != null) lastError = err
                // Invalidasi mapping basi bila videoDetails mismatch atau tidak tersedia/geo-blocked
                if (err is StreamingError.Unavailable || err is StreamingError.GeoBlocked) {
                    VerifiedStreamIdStore.invalidate(request.trackId)
                }
            }
        }

        // 1. Pencarian kandidat terikat budget (maks 1 searchSongsFast + maks 1 fallback broad jika > 4s tersisa)
        val remSearch1 = remainingMs(deadlineMs)
        if (remSearch1 <= MIN_STEP_BUDGET_MS) {
            emitBench(null, 0L, "deadline_exceeded")
            return@withContext Result.failure(lastError)
        }

        val primaryQuery = "${request.artistName} ${request.title}".trim()
        if (primaryQuery.isBlank()) {
            emitBench(null, 0L, "empty_query")
            return@withContext Result.failure(lastError)
        }

        val rankedCandidates = ArrayList<Pair<Track, Float>>(MAX_SEARCH_CANDIDATES)
        val fastResult = withTimeoutOrNull(minOf(SEARCH_FAST_TIMEOUT_MS, remSearch1)) {
            searchSongsFast(primaryQuery, limit = 8, reqCount = reqCount)
        }
        val fastErr = fastResult?.exceptionOrNull()
        // Pencarian yang gagal koneksi bukan berarti lagunya tidak ada.
        var searchFailure: Throwable? = if (fastResult == null) StreamingError.Network("Pencarian YouTube Music timeout") else fastErr
        if (fastErr is StreamingError.RateLimited) {
            emitBench(null, 0L, "rate_limited")
            return@withContext Result.failure(fastErr)
        }
        val fastList = fastResult?.getOrDefault(emptyList()).orEmpty()
        pickRankedStrictMatchesScored(request, fastList, maxCandidates = MAX_SEARCH_CANDIDATES).forEach {
            rankedCandidates.add(it)
        }
        if (rankedCandidates.isEmpty() && fastList.isNotEmpty()) {
            pickCrossScriptFallbackMatches(request, fastList, maxCandidates = MAX_SEARCH_CANDIDATES).forEach {
                rankedCandidates.add(it to 0.72f)
            }
        }

        // Fallback maks 1 broad search HANYA bila 0 strict/cross-script match dan sisa budget > 4.000 ms
        val remSearch2 = remainingMs(deadlineMs)
        if (rankedCandidates.isEmpty() && remSearch2 > BROAD_FALLBACK_MIN_REMAINING_MS) {
            val broadResult = withTimeoutOrNull(minOf(SEARCH_FAST_TIMEOUT_MS, remSearch2)) {
                searchBroadFast(primaryQuery, limit = 8, reqCount = reqCount)
            }
            val broadErr = broadResult?.exceptionOrNull()
            searchFailure = if (broadResult == null) StreamingError.Network("Pencarian YouTube Music timeout") else broadErr
            if (broadErr is StreamingError.RateLimited) {
                emitBench(null, 0L, "rate_limited")
                return@withContext Result.failure(broadErr)
            }
            val broadList = broadResult?.getOrDefault(emptyList()).orEmpty()
            pickRankedStrictMatchesScored(request, broadList, maxCandidates = MAX_SEARCH_CANDIDATES).forEach {
                rankedCandidates.add(it)
            }
            if (rankedCandidates.isEmpty() && broadList.isNotEmpty()) {
                pickCrossScriptFallbackMatches(request, broadList, maxCandidates = MAX_SEARCH_CANDIDATES).forEach {
                    rankedCandidates.add(it to 0.72f)
                }
            }
        }

        val topCandidates = rankedCandidates.distinctBy { it.first.id }.take(MAX_SEARCH_CANDIDATES)
        if (topCandidates.isEmpty()) {
            searchFailure?.let {
                emitBench(null, 0L, "search_failed")
                return@withContext Result.failure(it)
            }
            emitBench(null, 0L, "no_match")
            return@withContext Result.failure(
                StreamingError.Unavailable(
                    "Tidak ditemukan audio cocok untuk \"${request.title}\" - ${request.artistName}",
                ),
            )
        }

        // 2. Resolve maks 2 kandidat teratas (wajib lulus post-resolve isPlayerVideoDetailsCompatible)
        for ((candTrack, matchScore) in topCandidates) {
            if (!triedVideoIds.add(candTrack.id)) continue
            if (remainingMs(deadlineMs) <= MIN_STEP_BUDGET_MS) break
            val streamResult = resolveSingleVideoId(
                videoId = candTrack.id,
                request = request,
                verifyVideoMeta = true,
                deadlineMs = deadlineMs,
                reqCount = reqCount,
            )
            val ok = streamResult.getOrNull()
            if (ok != null) {
                if (!isLikelyYouTubeVideoId(request.trackId)) {
                    VerifiedStreamIdStore.put(request.trackId, candTrack.id, matchScore)
                }
                emitBench(candTrack.id, ok.videoLengthSeconds, "matched")
                return@withContext Result.success(ok.stream)
            }
            val err = streamResult.exceptionOrNull()
            if (err is StreamingError.RateLimited) {
                emitBench(candTrack.id, 0L, "rate_limited")
                return@withContext Result.failure(err)
            }
            if (err != null) lastError = err
        }

        emitBench(null, 0L, "failed")
        Result.failure(lastError)
    }

    private suspend fun resolveSingleVideoId(
        videoId: String,
        request: StreamLookupRequest,
        verifyVideoMeta: Boolean = false,
        deadlineMs: Long = monotonicClockMs() + DEFAULT_RESOLVE_BUDGET_MS,
        reqCount: AtomicInteger = AtomicInteger(0),
    ): Result<SingleVideoOutcome> {
        var lastError: Throwable = StreamingError.Unavailable("Video tidak tersedia")
        // Stream yang hanya melayani ~2 MiB pertama: pilihan terakhir saat memulai lagu, tak berguna saat melanjutkan.
        val cappedOutcome = AtomicReference<SingleVideoOutcome?>(null)
        val isResuming = request.resumeByteOffset > 0L
        val nowWall = System.currentTimeMillis()
        val walkOrder = buildProfileWalkOrder(nowWall)
        val nonDemoted = walkOrder.filter { (demotedProfilesUntilMs[it.id] ?: 0L) <= nowWall }
            .ifEmpty { walkOrder }
        val demotedFallback = if (nonDemoted.size < walkOrder.size) {
            walkOrder.filter { (demotedProfilesUntilMs[it.id] ?: 0L) > nowWall }
        } else {
            emptyList()
        }

        val effectiveQuality = if (MupaHyperEngineConfig.effectiveDataSaverEnabled) {
            AudioQualityPreference.LOW
        } else {
            request.quality
        }

        val unplayableFamilies = HashSet<String>(3)
        fun clientFamily(profile: InnerTubeClientProfile): String = when {
            profile.id.startsWith("android_vr") -> "android_vr"
            profile.id == "web_remix" -> "web"
            else -> "apple"
        }

        val preferredId = preferredStreamProfileId
        val preferredProfile = preferredId?.let { id -> nonDemoted.firstOrNull { it.id == id } }

        // A. Jika preferredStreamProfileId aktif & tidak demoted, coba 1x lebih dulu (min(3000ms, remainingMs))
        if (preferredProfile != null) {
            val prefBudget = minOf(PREFERRED_PROFILE_TIMEOUT_MS, remainingMs(deadlineMs))
            if (prefBudget > MIN_STEP_BUDGET_MS) {
                when (
                    val res = attemptProfile(
                        profile = preferredProfile,
                        videoId = videoId,
                        request = request,
                        verifyVideoMeta = verifyVideoMeta,
                        effectiveQuality = effectiveQuality,
                        timeoutMs = prefBudget,
                        reqCount = reqCount,
                        cappedOutcome = cappedOutcome,
                    )
                ) {
                    is ProfileAttemptResult.Success -> {
                        return Result.success(SingleVideoOutcome(res.stream, res.videoLengthSeconds, res.profileId))
                    }
                    is ProfileAttemptResult.Mismatch -> {
                        return Result.failure(res.error)
                    }
                    is ProfileAttemptResult.Failed -> {
                        if (res.error is StreamingError.RateLimited) {
                            return Result.failure(res.error)
                        }
                        lastError = res.error
                        if (res.isUnplayable) unplayableFamilies.add(clientFamily(preferredProfile))
                    }
                }
            }
        }

        // B. Balapan paralel terbatas per pasangan (maks 2 profil aktif bersamaan, graceMs = 550ms,
        // loser langsung dibatalkan!). Lanjut ke pasangan profil berikutnya (IOS -> ANDROID_VR -> WEB_REMIX)
        // di dalam sisa budget tunggal jika pasangan sebelumnya gagal 403/BotCheck/cipher.
        val remainingPairs = nonDemoted.filterNot { it.id == preferredProfile?.id }.chunked(2)
        for (raceProfiles in remainingPairs) {
            if (unplayableFamilies.size >= 2) break
            val raceBudget = minOf(PROFILE_RACE_TIMEOUT_MS, remainingMs(deadlineMs))
            if (raceBudget <= MIN_STEP_BUDGET_MS) break

            if (raceProfiles.size == 1) {
                when (
                    val res = attemptProfile(
                        profile = raceProfiles[0],
                        videoId = videoId,
                        request = request,
                        verifyVideoMeta = verifyVideoMeta,
                        effectiveQuality = effectiveQuality,
                        timeoutMs = raceBudget,
                        reqCount = reqCount,
                        cappedOutcome = cappedOutcome,
                    )
                ) {
                    is ProfileAttemptResult.Success -> {
                        return Result.success(SingleVideoOutcome(res.stream, res.videoLengthSeconds, res.profileId))
                    }
                    is ProfileAttemptResult.Mismatch -> {
                        return Result.failure(res.error)
                    }
                    is ProfileAttemptResult.Failed -> {
                        if (res.error is StreamingError.RateLimited) {
                            return Result.failure(res.error)
                        }
                        lastError = res.error
                        if (res.isUnplayable) unplayableFamilies.add(clientFamily(raceProfiles[0]))
                    }
                }
            } else {
                val pairUnplayable = arrayOf(false, false)
                val raceResult = raceTwoWithGrace(
                    graceMs = PROFILE_RACE_GRACE_MS,
                    budgetMs = raceBudget,
                    isImmediateAbort = { it is StreamingError.RateLimited || it is VideoMetaMismatchSentinel },
                    primary = {
                        val attempt = attemptProfile(
                            profile = raceProfiles[0],
                            videoId = videoId,
                            request = request,
                            verifyVideoMeta = verifyVideoMeta,
                            effectiveQuality = effectiveQuality,
                            timeoutMs = raceBudget,
                            reqCount = reqCount,
                            cappedOutcome = cappedOutcome,
                        )
                        if (attempt is ProfileAttemptResult.Failed && attempt.isUnplayable) pairUnplayable[0] = true
                        profileResultToResult(attempt)
                    },
                    secondary = {
                        val attempt = attemptProfile(
                            profile = raceProfiles[1],
                            videoId = videoId,
                            request = request,
                            verifyVideoMeta = verifyVideoMeta,
                            effectiveQuality = effectiveQuality,
                            timeoutMs = raceBudget,
                            reqCount = reqCount,
                            cappedOutcome = cappedOutcome,
                        )
                        if (attempt is ProfileAttemptResult.Failed && attempt.isUnplayable) pairUnplayable[1] = true
                        profileResultToResult(attempt)
                    },
                )

                val winner = raceResult.winner
                if (winner != null) {
                    return Result.success(winner)
                }

                if (pairUnplayable[0]) unplayableFamilies.add(clientFamily(raceProfiles[0]))
                if (pairUnplayable[1]) unplayableFamilies.add(clientFamily(raceProfiles[1]))

                for (err in raceResult.errors) {
                    if (err is VideoMetaMismatchSentinel) {
                        return Result.failure(err.error)
                    }
                    if (err is StreamingError.RateLimited) {
                        return Result.failure(err)
                    }
                    lastError = err
                }
            }
        }

        // Lagu yang sudah sempat berbunyi, atau punya stream terbatas, jelas tersedia: tetap coba profil demoted.
        fun isKnownPlayable() = isResuming || cappedOutcome.get() != null
        if (unplayableFamilies.size >= 2 && !isKnownPlayable()) {
            return Result.failure(lastError)
        }

        // B2. v8.3.1: Jika seluruh profil nonDemoted gagal (mis. ANDROID_VR LOGIN_REQUIRED & WEB_REMIX ciphered)
        // dan sisa budget masih cukup, coba ulang profil demoted (mis. VISIONOS/IPADOS/IOS) dengan visitorId segar
        // daripada langsung gagal dan jatuh ke JioSaavn!
        if (demotedFallback.isNotEmpty()) {
            for (fallbackProfile in demotedFallback) {
                if (unplayableFamilies.size >= 2 && !isKnownPlayable()) break
                val fbBudget = minOf(PREFERRED_PROFILE_TIMEOUT_MS, remainingMs(deadlineMs))
                if (fbBudget <= MIN_STEP_BUDGET_MS) break
                if (fallbackProfile.ownVisitorId) visitorCache.remove(visitorCacheKey(fallbackProfile))
                when (
                    val res = attemptProfile(
                        profile = fallbackProfile,
                        videoId = videoId,
                        request = request,
                        verifyVideoMeta = verifyVideoMeta,
                        effectiveQuality = effectiveQuality,
                        timeoutMs = fbBudget,
                        reqCount = reqCount,
                        cappedOutcome = cappedOutcome,
                    )
                ) {
                    is ProfileAttemptResult.Success -> {
                        demotedProfilesUntilMs.remove(fallbackProfile.id)
                        return Result.success(SingleVideoOutcome(res.stream, res.videoLengthSeconds, res.profileId))
                    }
                    is ProfileAttemptResult.Mismatch -> return Result.failure(res.error)
                    is ProfileAttemptResult.Failed -> {
                        if (res.error is StreamingError.RateLimited) return Result.failure(res.error)
                        lastError = res.error
                        if (res.isUnplayable) unplayableFamilies.add(clientFamily(fallbackProfile))
                    }
                }
                // Saat memulai lagu cukup satu sesi segar; selebihnya jangan menunda bunyi pertama.
                if (!isResuming && cappedOutcome.get() != null) break
            }
        }

        // B3. Semua klien dibatasi: mulai dengan stream terbatas daripada gagal. Saat menyentuh batas, pemulihan
        // memanggil ulang dengan resumeByteOffset sehingga stream ini tidak dipakai lagi.
        val capped = cappedOutcome.get()
        if (!isResuming && capped != null && remainingMs(deadlineMs) > MIN_STEP_BUDGET_MS) {
            val head = withTimeoutOrNull(minOf(2_500L, remainingMs(deadlineMs))) { verifyStreamPlayable(capped.stream, 0L, reqCount) }
            if (head == StreamProbeResult.PLAYABLE) return Result.success(capped)
        }

        // C. Fallback NewPipe cancellable strictly dalam sisa budget (>= 2.000 ms)
        val remForNewPipe = remainingMs(deadlineMs)
        if (remForNewPipe < MIN_NEWPIPE_BUDGET_MS) {
            return Result.failure(lastError)
        }

        val npRes = resolveWithNewPipe(
            videoId = videoId,
            quality = effectiveQuality,
            budgetMs = remForNewPipe,
            reqCount = reqCount,
        )
        return npRes.fold(
            onSuccess = { npStream ->
                val remProbe = remainingMs(deadlineMs)
                if (remProbe <= MIN_STEP_BUDGET_MS) {
                    Result.success(SingleVideoOutcome(npStream, 0L, "newpipe"))
                } else {
                    val probeRes = withTimeoutOrNull(minOf(2_500L, remProbe)) {
                        verifyStreamPlayable(npStream, streamProbeOffset(npStream.url, request.resumeByteOffset), reqCount)
                    } ?: StreamProbeResult.TRANSIENT_ERROR
                    when (probeRes) {
                        StreamProbeResult.PLAYABLE -> Result.success(SingleVideoOutcome(npStream, 0L, "newpipe"))
                        StreamProbeResult.FORBIDDEN_OR_GONE -> Result.failure(StreamingError.BotCheck("Stream NewPipe ditolak HTTP 403/410"))
                        StreamProbeResult.TRANSIENT_ERROR -> Result.failure(StreamingError.Network("Probe NewPipe gagal karena gangguan jaringan"))
                    }
                }
            },
            onFailure = { npErr ->
                Result.failure(if (lastError is StreamingError) lastError else npErr)
            },
        )
    }

    private class VideoMetaMismatchSentinel(val error: StreamingError.Unavailable) : Exception(error.message)

    private fun profileResultToResult(attempt: ProfileAttemptResult): Result<SingleVideoOutcome> =
        when (attempt) {
            is ProfileAttemptResult.Success -> Result.success(
                SingleVideoOutcome(attempt.stream, attempt.videoLengthSeconds, attempt.profileId),
            )
            is ProfileAttemptResult.Mismatch -> Result.failure(VideoMetaMismatchSentinel(attempt.error))
            is ProfileAttemptResult.Failed -> Result.failure(attempt.error)
        }

    private suspend fun attemptProfile(
        profile: InnerTubeClientProfile,
        videoId: String,
        request: StreamLookupRequest,
        verifyVideoMeta: Boolean,
        effectiveQuality: AudioQualityPreference,
        timeoutMs: Long,
        reqCount: AtomicInteger,
        cappedOutcome: AtomicReference<SingleVideoOutcome?>,
    ): ProfileAttemptResult {
        val result = withTimeoutOrNull(timeoutMs) {
            val visitorData = if (!profile.isNativeApp && !InnerTubeAuthConfig.visitorData.isNullOrBlank()) {
                InnerTubeAuthConfig.visitorData
            } else if (profile.ownVisitorId) {
                getOrFetchVisitorData(profile, reqCount)
            } else {
                null
            }
            val poToken = if (!profile.isNativeApp) InnerTubeAuthConfig.activePoToken() else null
            val payload = buildJsonObject {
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
            val raw = postInnerTube(
                profile = profile,
                endpoint = "player",
                jsonBody = payload.toString(),
                visitorData = visitorData,
                reqCount = reqCount,
            )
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
                if (verifyVideoMeta && !isPlayerVideoDetailsCompatible(request, parsedOk)) {
                    return@withTimeoutOrNull ProfileAttemptResult.Mismatch(
                        StreamingError.Unavailable(
                            "Mismatch videoDetails untuk \"$videoId\" (${parsedOk.videoTitle} - ${parsedOk.videoAuthor})",
                        ),
                    )
                }
                val currentEpoch = networkEpochProvider()
                val probeOffset = streamProbeOffset(resolved.url, request.resumeByteOffset)
                val proven = if (probeOffset > 0L) uncappedProfileEpochs else provenProfileEpochs
                // Saat melanjutkan lagu yang ditolak, buktikan persis byte yang dibutuhkan.
                val isProvenInEpoch = request.resumeByteOffset <= 0L && proven[profile.id] == currentEpoch
                val probeResult = if (isProvenInEpoch) {
                    StreamProbeResult.PLAYABLE
                } else {
                    verifyStreamPlayable(resolved, probeOffset, reqCount)
                }
                when (probeResult) {
                    StreamProbeResult.PLAYABLE -> {
                        preferredStreamProfileId = profile.id
                        provenProfileEpochs[profile.id] = currentEpoch
                        if (probeOffset > 0L) uncappedProfileEpochs[profile.id] = currentEpoch
                        return@withTimeoutOrNull ProfileAttemptResult.Success(
                            stream = resolved,
                            videoLengthSeconds = parsedOk.videoLengthSeconds,
                            profileId = profile.id,
                        )
                    }
                    StreamProbeResult.FORBIDDEN_OR_GONE -> {
                        if (probeOffset > 0L) {
                            demoteProfile(profile.id, CAPPED_PROFILE_COOLDOWN_MS)
                            cappedOutcome.compareAndSet(
                                null,
                                SingleVideoOutcome(resolved, parsedOk.videoLengthSeconds, profile.id),
                            )
                        } else {
                            demoteProfile(profile.id)
                        }
                        if (profile.ownVisitorId) visitorCache.remove(visitorCacheKey(profile))
                        return@withTimeoutOrNull ProfileAttemptResult.Failed(
                            error = StreamingError.BotCheck("Stream HTTP 403/410 dari ${profile.id} di byte $probeOffset"),
                            isUnplayable = false,
                        )
                    }
                    StreamProbeResult.TRANSIENT_ERROR -> {
                        return@withTimeoutOrNull ProfileAttemptResult.Failed(
                            error = StreamingError.Network("Probe jaringan transien gagal dari ${profile.id}"),
                            isUnplayable = false,
                        )
                    }
                }
            }
            if (parsedOk?.hasCipheredAudioOnly == true) {
                demoteProfile(profile.id)
                return@withTimeoutOrNull ProfileAttemptResult.Failed(
                    error = StreamingError.BotCheck("Stream ciphered-only dari ${profile.id}"),
                    isUnplayable = false,
                )
            }
            val err = parsed.exceptionOrNull() ?: StreamingError.Unavailable("Video tidak tersedia")
            if (err is StreamingError.BotCheck) {
                demoteProfile(profile.id)
                if (profile.ownVisitorId) visitorCache.remove(visitorCacheKey(profile))
            }
            ProfileAttemptResult.Failed(
                error = err,
                isUnplayable = (err is StreamingError.Unavailable || err is StreamingError.GeoBlocked),
            )
        }
        return result ?: ProfileAttemptResult.Failed(
            error = StreamingError.Network("Timeout profil ${profile.id} (${timeoutMs}ms)"),
            isUnplayable = false,
        )
    }

    private fun visitorCacheKey(profile: InnerTubeClientProfile): String =
        "${profile.id}:${com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.gl}"

    private fun getCachedVisitorDataOnly(profile: InnerTubeClientProfile): String? {
        val now = System.currentTimeMillis()
        val cached = visitorCache[visitorCacheKey(profile)]
        return if (cached != null && now < cached.expiresAtMs) cached.visitorData else null
    }

    private enum class StreamProbeResult {
        PLAYABLE,
        FORBIDDEN_OR_GONE,
        TRANSIENT_ERROR,
    }

    /** Dipanggil saat handover jaringan (Wi-Fi <-> 5G / IP baru) agar demosi profil dari IP lama langsung bersih. */
    fun onNetworkHandover() {
        demotedProfilesUntilMs.clear()
        provenProfileEpochs.clear()
        uncappedProfileEpochs.clear()
    }

    /**
     * Validasi cepat (1 KB mulai [offset]) sebelum menyerahkan URL audio ke ExoPlayer.
     * Hanya dijalankan bila profil belum terbukti playable pada `networkEpoch` saat ini.
     */
    private suspend fun verifyStreamPlayable(
        stream: ResolvedStream,
        offset: Long,
        reqCount: AtomicInteger? = null,
    ): StreamProbeResult {
        return runSuspendCatching {
            reqCount?.incrementAndGet()
            val builder = Request.Builder()
                .url(stream.url)
                .header("Range", "bytes=$offset-${offset + 1_023L}")
                .get()
            stream.headers.forEach { (k, v) -> builder.header(k, v) }
            probeFastClient.newCall(builder.build()).awaitResponse().use { resp ->
                when (resp.code) {
                    200, 206 -> StreamProbeResult.PLAYABLE
                    401, 403, 410 -> StreamProbeResult.FORBIDDEN_OR_GONE
                    else -> StreamProbeResult.TRANSIENT_ERROR
                }
            }
        }.getOrDefault(StreamProbeResult.TRANSIENT_ERROR)
    }

    private suspend fun getOrFetchVisitorData(
        profile: InnerTubeClientProfile,
        reqCount: AtomicInteger? = null,
    ): String? {
        val now = System.currentTimeMillis()
        val key = visitorCacheKey(profile)
        val cached = visitorCache[key]
        if (cached != null && now < cached.expiresAtMs) {
            return cached.visitorData
        }
        val body = buildJsonObject {
            put("context", profile.buildContextJson())
        }
        val raw = postInnerTube(profile, "visitor_id", body.toString(), reqCount = reqCount).getOrNull() ?: return null
        val vd = InnerTubeParser.extractVisitorData(raw)?.takeIf { it.isNotBlank() } ?: return null
        visitorCache[key] = CachedVisitor(vd, now + TimeUnit.MINUTES.toMillis(30))
        // Batas 2 MiB bisa berbeda per sesi: visitor baru harus dibuktikan lagi.
        uncappedProfileEpochs.remove(profile.id)
        return vd
    }

    private suspend fun resolveWithNewPipe(
        videoId: String,
        quality: AudioQualityPreference,
        budgetMs: Long,
        reqCount: AtomicInteger? = null,
    ): Result<ResolvedStream> {
        if (budgetMs < MIN_NEWPIPE_BUDGET_MS) {
            return Result.failure(StreamingError.Network("Sisa waktu tidak cukup untuk NewPipe"))
        }
        ensureNewPipeInitialized(httpClient)
        val tracker = NewPipeCallTracker(reqCount)
        val timedResult = withTimeoutOrNull(budgetMs) {
            suspendCancellableCoroutine<Result<ResolvedStream>> { cont ->
                val future = newPipeExecutor.submit {
                    val previousTracker = activeNewPipeTracker.get()
                    activeNewPipeTracker.set(tracker)
                    try {
                        if (tracker.isCancelled) {
                            if (cont.isActive) {
                                cont.resume(Result.failure(StreamingError.Network("Fallback NewPipe dibatalkan")))
                            }
                            return@submit
                        }
                        val resolved = executeNewPipeBlocking(videoId, quality)
                        if (cont.isActive) cont.resume(resolved)
                    } catch (t: Throwable) {
                        if (cont.isActive) {
                            val mapped = if (t is StreamingError) t else StreamingError.Network("Fallback NewPipe gagal: ${t.message}", t)
                            cont.resume(Result.failure(mapped))
                        }
                    } finally {
                        activeNewPipeTracker.set(previousTracker)
                    }
                }
                cont.invokeOnCancellation {
                    tracker.cancelAll()
                    future.cancel(true)
                }
            }
        }
        if (timedResult == null) {
            tracker.cancelAll()
            return Result.failure(StreamingError.Network("Fallback NewPipe melewati sisa budget (${budgetMs}ms)"))
        }
        return timedResult
    }

    private fun executeNewPipeBlocking(
        videoId: String,
        quality: AudioQualityPreference,
    ): Result<ResolvedStream> = runCatching {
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
        reqCount: AtomicInteger? = null,
    ): Result<String> {
        reqCount?.incrementAndGet()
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
        private const val PROFILE_DEMOTE_COOLDOWN_MS = 45_000L
        private const val CAPPED_PROFILE_COOLDOWN_MS = 600_000L

        /** Batas byte yang dilayani googlevideo untuk URL tanpa PO token sebelum menjawab HTTP 403. */
        internal const val UNATTESTED_STREAM_CAP_BYTES = 2_097_152L
        private const val CAP_PROBE_MARGIN_BYTES = 65_536L

        /**
         * Byte awal probe: 0 untuk stream yang muat di bawah batas (atau tanpa `clen`), sedikit di atas batas untuk
         * stream lebih panjang, atau persis [resumeByteOffset] bila pemutaran ditolak lebih jauh dari itu.
         */
        internal fun streamProbeOffset(url: String, resumeByteOffset: Long = 0L): Long {
            val resume = resumeByteOffset.coerceAtLeast(0L)
            val total = url.toHttpUrlOrNull()?.queryParameter("clen")?.toLongOrNull() ?: return resume
            if (total <= 0L) return resume
            val pastCap = if (total > UNATTESTED_STREAM_CAP_BYTES) UNATTESTED_STREAM_CAP_BYTES + CAP_PROBE_MARGIN_BYTES else 0L
            return maxOf(resume, pastCap).coerceAtMost(total - 1L)
        }
        const val DEFAULT_RESOLVE_BUDGET_MS: Long = 12_000L
        const val PROFILE_RACE_GRACE_MS: Long = 550L
        private const val PREFERRED_PROFILE_TIMEOUT_MS: Long = 3_000L
        private const val PROFILE_RACE_TIMEOUT_MS: Long = 3_500L
        private const val SEARCH_FAST_TIMEOUT_MS: Long = 3_500L
        private const val BROAD_FALLBACK_MIN_REMAINING_MS: Long = 4_000L
        private const val MIN_NEWPIPE_BUDGET_MS: Long = 2_000L
        private const val MIN_STEP_BUDGET_MS: Long = 200L
        private const val MAX_SEARCH_CANDIDATES: Int = 2

        private val newPipeReady = AtomicBoolean(false)
        @Volatile
        private var sharedNewPipeDownloader: OkHttpNewPipeDownloader? = null
        internal val activeNewPipeTracker = ThreadLocal<NewPipeCallTracker?>()
        private val newPipeExecutor = Executors.newCachedThreadPool(
            object : ThreadFactory {
                private val idx = AtomicInteger(0)
                override fun newThread(r: Runnable): Thread = Thread(r, "mupa-newpipe-${idx.incrementAndGet()}").apply {
                    isDaemon = true
                }
            },
        )

        internal data class RaceOutcome<out T>(
            val winner: T?,
            val errors: List<Throwable>,
        )

        /**
         * Clean-room bounded max-2 parallel race dengan jendela grace [graceMs]:
         * - Jika [primary] (peringkat lebih tinggi) menang lebih dulu, [secondary] langsung dibatalkan (0ms).
         * - Jika [secondary] menang lebih dulu, [primary] diberi grace [graceMs] (550ms) untuk menyusul;
         *   bila melewati grace, [primary] langsung dibatalkan dan hasil [secondary] dipakai.
         * - Seluruh task pecundang dibatalkan di blok `finally` sehingga 0 request bocor.
         */
        internal suspend fun <T> raceTwoWithGrace(
            graceMs: Long = PROFILE_RACE_GRACE_MS,
            budgetMs: Long,
            isImmediateAbort: (Throwable) -> Boolean = { it is StreamingError.RateLimited },
            primary: suspend () -> Result<T>,
            secondary: suspend () -> Result<T>,
        ): RaceOutcome<T> {
            if (budgetMs <= 0L) {
                return RaceOutcome(null, listOf(StreamingError.Network("Budget habis sebelum race")))
            }
            val result = withTimeoutOrNull(budgetMs) {
                coroutineScope {
                    val primaryJob = async { primary() }
                    val secondaryJob = async { secondary() }
                    val collectedErrors = ArrayList<Throwable>(2)
                    try {
                        val first: Pair<Boolean, Result<T>> = select {
                            primaryJob.onAwait { true to it }
                            secondaryJob.onAwait { false to it }
                        }
                        if (first.first) {
                            // Primary selesai duluan
                            val pVal = first.second.getOrNull()
                            if (pVal != null) {
                                secondaryJob.cancel()
                                return@coroutineScope RaceOutcome(pVal, emptyList())
                            }
                            first.second.exceptionOrNull()?.let { err ->
                                collectedErrors.add(err)
                                if (isImmediateAbort(err)) {
                                    secondaryJob.cancel()
                                    return@coroutineScope RaceOutcome(null, collectedErrors)
                                }
                            }
                            val secRes = secondaryJob.await()
                            val sVal = secRes.getOrNull()
                            if (sVal != null) {
                                return@coroutineScope RaceOutcome(sVal, collectedErrors)
                            }
                            secRes.exceptionOrNull()?.let { collectedErrors.add(it) }
                            return@coroutineScope RaceOutcome(null, collectedErrors)
                        } else {
                            // Secondary selesai duluan
                            val sVal = first.second.getOrNull()
                            if (sVal != null) {
                                val primaryInGrace = if (graceMs > 0L) {
                                    withTimeoutOrNull(graceMs) { primaryJob.await() }
                                } else {
                                    null
                                }
                                val pVal = primaryInGrace?.getOrNull()
                                if (pVal != null) {
                                    return@coroutineScope RaceOutcome(pVal, emptyList())
                                }
                                primaryJob.cancel()
                                return@coroutineScope RaceOutcome(sVal, emptyList())
                            }
                            first.second.exceptionOrNull()?.let { err ->
                                collectedErrors.add(err)
                                if (isImmediateAbort(err)) {
                                    primaryJob.cancel()
                                    return@coroutineScope RaceOutcome(null, collectedErrors)
                                }
                            }
                            val primRes = primaryJob.await()
                            val pVal = primRes.getOrNull()
                            if (pVal != null) {
                                return@coroutineScope RaceOutcome(pVal, collectedErrors)
                            }
                            primRes.exceptionOrNull()?.let { collectedErrors.add(it) }
                            return@coroutineScope RaceOutcome(null, collectedErrors)
                        }
                    } finally {
                        if (primaryJob.isActive) primaryJob.cancel()
                        if (secondaryJob.isActive) secondaryJob.cancel()
                    }
                }
            }
            return result ?: RaceOutcome(null, listOf(StreamingError.Network("Timeout race profil (${budgetMs}ms)")))
        }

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
            sharedNewPipeDownloader?.updateClient(client)
            if (newPipeReady.get()) return
            synchronized(newPipeLock) {
                if (!newPipeReady.get()) {
                    val downloader = OkHttpNewPipeDownloader(client)
                    sharedNewPipeDownloader = downloader
                    NewPipe.init(downloader)
                    newPipeReady.set(true)
                } else {
                    sharedNewPipeDownloader?.updateClient(client)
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
        ): List<Track> = pickRankedStrictMatchesScored(request, candidates, maxCandidates).map { it.first }

        internal fun pickRankedStrictMatchesScored(
            request: StreamLookupRequest,
            candidates: List<Track>,
            maxCandidates: Int = 4,
        ): List<Pair<Track, Float>> {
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
                if (!targetIsAlt && candIsAlt) continue

                val rawTitleSim = tokenSim(targetTitle, candTitle)
                if (targetTitle.isNotEmpty() && rawTitleSim < 0.55f) continue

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
            return (scored.sortedByDescending { it.second } + fallbacks.sortedByDescending { it.second })
                .distinctBy { it.first.id }
                .take(maxCandidates)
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

internal class NewPipeCallTracker(
    val reqCount: AtomicInteger? = null,
) {
    @Volatile
    var isCancelled: Boolean = false
        private set

    private val activeCalls = CopyOnWriteArrayList<Call>()

    fun register(call: Call) {
        activeCalls.add(call)
        if (isCancelled) {
            runCatching { call.cancel() }
        }
    }

    fun unregister(call: Call) {
        activeCalls.remove(call)
    }

    fun cancelAll() {
        isCancelled = true
        for (call in activeCalls) {
            runCatching { call.cancel() }
        }
        activeCalls.clear()
    }
}

internal class OkHttpNewPipeDownloader(
    initialClient: OkHttpClient,
) : Downloader() {
    @Volatile
    private var client: OkHttpClient = initialClient

    fun updateClient(newClient: OkHttpClient) {
        client = newClient
    }

    override fun execute(request: NpRequest): NpResponse {
        val tracker = InnerTubeProvider.activeNewPipeTracker.get()
        if (Thread.currentThread().isInterrupted || tracker?.isCancelled == true) {
            throw IOException("NewPipe request dibatalkan")
        }
        tracker?.reqCount?.incrementAndGet()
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
        val call = client.newCall(builder.build())
        tracker?.register(call)
        return try {
            if (Thread.currentThread().isInterrupted || tracker?.isCancelled == true) {
                call.cancel()
                throw IOException("NewPipe request dibatalkan")
            }
            call.execute().use { resp ->
                NpResponse(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    resp.body?.string(),
                    resp.request.url.toString(),
                )
            }
        } finally {
            tracker?.unregister(call)
        }
    }
}
