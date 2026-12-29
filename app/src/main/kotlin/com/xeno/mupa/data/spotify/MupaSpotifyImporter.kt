package com.xeno.mupa.data.spotify

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class SpotifyRemoteTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val sourceId: String? = null,
)

data class SpotifyRemotePlaylist(
    val id: String,
    val name: String,
    val trackCount: Int? = null,
    val subtitle: String? = null,
    val coverUrl: String? = null,
    val isLiked: Boolean = false,
)

data class SpotifyWebQuery(
    val name: String,
    val hash: String,
    val url: String,
    val post: Boolean,
    val variables: JsonObject = buildJsonObject {},
    val guessed: Boolean = false,
    val seenAtMs: Long = System.currentTimeMillis(),
)

enum class SpotifyLikedImportTarget {
    MUPA_FAVORITES,
    SEPARATE_PLAYLIST,
}

data class SpotifyImportSummary(
    val importedPlaylists: List<MupaUserPlaylist>,
    val addedToFavoritesCount: Int = 0,
    val totalMatchedTracks: Int,
    val totalSourceTracks: Int,
    val warnings: List<String> = emptyList(),
)

/** `true` hanya untuk halaman web player asli (`https://open.spotify.com`), bukan host yang sekadar mirip. */
internal fun isSpotifyPlayerUrl(url: String?): Boolean =
    url?.toHttpUrlOrNull()?.let { it.isHttps && it.host == "open.spotify.com" && it.port == 443 } == true

/** `true` untuk `spotify.com` dan subdomainnya lewat HTTPS. */
internal fun isSpotifyUrl(url: String?): Boolean =
    url?.toHttpUrlOrNull()?.let { it.isHttps && (it.host == "spotify.com" || it.host.endsWith(".spotify.com")) } == true

/**
 * Penampung kredensial & hash GraphQL Pathfinder yang ditangkap dari sesi login WebView Spotify.
 * Seluruh data hanya hidup di memori sementara selama sesi impor (tidak pernah dikirim ke server pihak ketiga).
 */
class SpotifyCapturedSession {
    private val bearers = CopyOnWriteArrayList<Pair<String, Long>>()
    private val anonymousTokens = ConcurrentHashMap.newKeySet<String>()
    private val triedKeys = ConcurrentHashMap.newKeySet<String>()
    private val sessionHeaders = ConcurrentHashMap<String, String>()
    private val queries = ConcurrentHashMap<String, SpotifyWebQuery>()
    @Volatile private var capturedSpDc: String? = null
    @Volatile private var capturedClientId: String? = null

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun recordClientId(id: String?) {
        val clean = id?.trim().orEmpty()
        if (clean.isNotBlank()) capturedClientId = clean
    }

    fun recordHeader(name: String, value: String) {
        val lower = name.lowercase().trim()
        val cleanVal = value.trim()
        if (cleanVal.isEmpty()) return
        when (lower) {
            "authorization" -> {
                if (cleanVal.startsWith("Bearer ", ignoreCase = true)) {
                    val token = cleanVal.substringAfter(' ').trim()
                    if (token.length > 20 && token !in anonymousTokens && bearers.none { it.first == token }) {
                        bearers.add(0, token to System.currentTimeMillis())
                    }
                }
            }
            "client-token", "app-platform", "spotify-app-version" -> {
                sessionHeaders[lower] = cleanVal
            }
            MUPA_SP_DC_HEADER -> {
                if (cleanVal.length >= 16) capturedSpDc = cleanVal
            }
            MUPA_TOKEN_META_HEADER -> {
                runCatching {
                    val obj = json.parseToJsonElement(cleanVal).jsonObject
                    obj["clientId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                        capturedClientId = it
                    }
                    obj["clientVersion"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                        sessionHeaders["spotify-app-version"] = it
                    }
                    val tok = obj["token"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.length > 20 }
                    val anon = obj["anonymous"]?.jsonPrimitive?.booleanOrNull
                    if (tok != null) {
                        if (anon == true) {
                            anonymousTokens += tok
                            bearers.removeIf { it.first == tok }
                        } else {
                            anonymousTokens.remove(tok)
                            if (bearers.none { it.first == tok }) {
                                bearers.add(0, tok to System.currentTimeMillis())
                            }
                        }
                    }
                }
            }
            MUPA_QUERY_HEADER -> {
                runCatching {
                    val obj = json.parseToJsonElement(cleanVal).jsonObject
                    val qName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return
                    val qHash = obj["hash"]?.jsonPrimitive?.contentOrNull ?: return
                    val qUrl = obj["url"]?.jsonPrimitive?.contentOrNull
                        ?: "https://api-partner.spotify.com/pathfinder/v2/query"
                    val parsedQUrl = qUrl.toHttpUrlOrNull() ?: return
                    if (parsedQUrl.scheme != "https" || parsedQUrl.host != "api-partner.spotify.com") return
                    val qPost = obj["post"]?.jsonPrimitive?.booleanOrNull ?: true
                    val qGuessed = obj["guessed"]?.jsonPrimitive?.booleanOrNull ?: false
                    val qVars = (obj["variables"] as? JsonObject) ?: buildJsonObject {}
                    val existing = queries[qName]
                    // Pertahankan query asli yang tertangkap live (non-guessed) jika sudah ada
                    if (existing == null || (existing.guessed && !qGuessed)) {
                        queries[qName] = SpotifyWebQuery(
                            name = qName,
                            hash = qHash,
                            url = qUrl,
                            post = qPost,
                            variables = qVars,
                            guessed = qGuessed,
                        )
                    }
                }
            }
        }
    }

    fun bearerTokens(): List<String> = bearers.map { it.first }

    fun spDcCookie(): String? = capturedSpDc

    fun clientId(): String? = capturedClientId

    fun newestBearerAgeMs(): Long {
        val newest = bearers.firstOrNull() ?: return 0L
        return (System.currentTimeMillis() - newest.second).coerceAtLeast(0L)
    }

    fun snapshotHeaders(): Map<String, String> = HashMap(sessionHeaders)

    fun snapshotQueries(): List<SpotifyWebQuery> = queries.values.toList()

    fun markTried(key: String) {
        triedKeys.add(key)
    }

    fun isTried(key: String): Boolean = key in triedKeys

    fun clear() {
        bearers.clear()
        anonymousTokens.clear()
        triedKeys.clear()
        sessionHeaders.clear()
        queries.clear()
        capturedSpDc = null
        capturedClientId = null
    }

    companion object {
        const val MUPA_QUERY_HEADER = "x-mupa-spotify-query"
        const val MUPA_SP_DC_HEADER = "x-mupa-sp-dc"
        const val MUPA_TOKEN_META_HEADER = "x-mupa-spotify-token"
    }
}

sealed interface SpotifyAccountLibrary {
    val accountName: String?
    suspend fun fetchPlaylists(): List<SpotifyRemotePlaylist>
    suspend fun fetchTracks(playlist: SpotifyRemotePlaylist): List<SpotifyRemoteTrack>
}

/**
 * Mesin resmi Hubungkan & Impor Spotify Mupa v2.3:
 * 1) Jalur Akun (WebView Session Capture -> Pathfinder GraphQL + fallback Web API v1) untuk playlist publik, privat, & Liked Songs.
 * 2) Jalur Link Publik (Embed __NEXT_DATA__) tanpa login untuk playlist/album publik Spotify.
 * 3) Smart TrackMatcher paralel (Semaphore 4) ke mesin streaming Mupa (MultiProviderCatalogAggregator) -> simpan ke UserPlaylistStore.
 */
@Singleton
class MupaSpotifyImporter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val aggregator: MultiProviderCatalogAggregator,
    private val userPlaylistStore: UserPlaylistStore,
    private val favoritesRepository: FavoritesRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Coba hubungkan sesi WebView Spotify (mengutamakan Pathfinder GraphQL seperti web player resmi,
     * lalu jatuh ke Web API jika query Pathfinder belum muncul setelah 16 detik).
     */
    suspend fun tryConnectAccount(
        session: SpotifyCapturedSession,
        allowImmediateWebApi: Boolean = false,
    ): SpotifyAccountLibrary? = withContext(Dispatchers.IO) {
        // 1. Jalur utama: Pathfinder GraphQL (tunggu/ambil client-token dulu & jangan racuni token valid!)
        val queries = session.snapshotQueries()
        val libraryQ = queries.filter { LIBRARY_QUERY_REGEX.matches(it.name) }
            .maxWithOrNull(
                compareBy<SpotifyWebQuery> { !it.guessed }
                    .thenBy { LIBRARY_QUERY_REGEX.find(it.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            )

        if (libraryQ != null && session.bearerTokens().isNotEmpty()) {
            var hasClientToken = !session.snapshotHeaders()["client-token"].isNullOrBlank()
            if (!hasClientToken) {
                val minted = MupaSpotifyAuthStore.ensureClientToken(
                    okHttpClient = okHttpClient,
                    clientIdOverride = session.clientId(),
                    versionOverride = session.snapshotHeaders()["spotify-app-version"],
                )
                if (!minted.isNullOrBlank()) {
                    session.recordHeader("client-token", minted)
                    hasClientToken = true
                }
            }
            // Beri waktu singkat ~5 dtk bagi WebView mengirim client-token sebelum mencoba tanpa client-token
            if (!hasClientToken && !allowImmediateWebApi && session.newestBearerAgeMs() < WAIT_FOR_CLIENT_TOKEN_MS) {
                return@withContext null
            }

            for (token in session.bearerTokens()) {
                val headers = session.snapshotHeaders()
                val ctTag = if (!headers["client-token"].isNullOrBlank()) "ct" else "noct"
                val guessTag = if (libraryQ.guessed) "g" else "r"
                val triedKey = "pf|$token|$ctTag|${libraryQ.hash}|$guessTag"
                if (session.isTried(triedKey)) continue
                val firstPage = runSuspendCatching {
                    runPathfinderQuery(token, headers, libraryQ, buildLibraryVariables(libraryQ, offset = 0))
                }.getOrNull()
                if (firstPage == null) {
                    session.markTried(triedKey)
                    continue
                }
                if (firstPage.path("data", "me") !is JsonObject) {
                    session.markTried(triedKey)
                    continue
                }
                val webApiFallback = SpotifyWebApiLibrary(token, null)
                return@withContext SpotifyPathfinderLibrary(
                    token = token,
                    session = session,
                    webApiFallback = webApiFallback,
                )
            }
        }

        // 2. Jalur cadangan: Spotify Web API v1 (hormati 429 tanpa meracuni token permanen)
        val tokens = session.bearerTokens()
        if (tokens.isNotEmpty() && (allowImmediateWebApi || session.newestBearerAgeMs() >= WEB_API_FALLBACK_DELAY_MS)) {
            val captured = session.snapshotHeaders()
            for (token in tokens) {
                val triedKey = "api|$token"
                if (session.isTried(triedKey)) continue
                val reqHeaders = buildMap {
                    put("Authorization", "Bearer $token")
                    put("Origin", SPOTIFY_PLAYER_ORIGIN)
                    put("Referer", "$SPOTIFY_PLAYER_ORIGIN/")
                    captured["client-token"]?.let { put("client-token", it) }
                    captured["app-platform"]?.let { put("app-platform", it) }
                }
                val (status, me) = getSpotifyResponse("$SPOTIFY_API/me", reqHeaders)
                if (status == 429 || status == 0) {
                    continue
                }
                val userId = me?.str("id")
                if (userId != null) {
                    return@withContext SpotifyWebApiLibrary(
                        token = token,
                        accountName = me.str("display_name") ?: userId,
                    )
                }
                session.markTried(triedKey)
            }
        }

        null
    }

    /**
     * Impor playlist, album, atau lagu Spotify publik langsung dari tautan
     * (`open.spotify.com/playlist/...`, `album/...`, `track/...`, `spotify.link/...`, `spoti.fi/...`, atau URI `spotify:...`).
     */
    suspend fun parsePublicSpotifyLink(rawUrl: String): Pair<SpotifyRemotePlaylist, List<SpotifyRemoteTrack>> =
        withContext(Dispatchers.IO) {
            var resolvedUrl = rawUrl.trim()
            val extractedHttp = HTTP_URL_REGEX.find(resolvedUrl)?.value
            if (extractedHttp != null) {
                resolvedUrl = extractedHttp
            }
            val extractedHttpObj = extractedHttp?.toHttpUrlOrNull()
            if (extractedHttpObj != null &&
                extractedHttpObj.scheme == "https" &&
                extractedHttpObj.host.lowercase() in setOf("spotify.link", "spoti.fi", "spotify.app.link")
            ) {
                resolvedUrl = resolveShortLink(extractedHttp) ?: resolvedUrl
            }
            val match = SPOTIFY_LINK_REGEX.find(resolvedUrl)
                ?: SPOTIFY_URI_REGEX.find(resolvedUrl)
                ?: throw IllegalArgumentException(
                    "Tautan Spotify tidak valid. Tempel link playlist, album, atau lagu dari Spotify (open.spotify.com/... atau spotify.link/...).",
                )
            val type = match.groupValues[1].lowercase()
            val id = match.groupValues[2]
            val embedUrl = "https://open.spotify.com/embed/$type/$id"
            val req = Request.Builder()
                .url(embedUrl)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9,id;q=0.8")
                .header("Referer", "https://open.spotify.com/")
                .build()
            val html = okHttpClient.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gagal membaca tautan Spotify (HTTP ${resp.code}). Pastikan playlist bersifat publik.")
                }
                resp.body?.string().orEmpty()
            }
            val nextData = NEXT_DATA_REGEX.find(html)?.groupValues?.get(1)
                ?: throw IllegalStateException("Struktur halaman embed Spotify tidak ditemukan. Coba login lewat tab Akun Spotify.")
            val entity = json.parseToJsonElement(nextData)
                .path("props", "pageProps", "state", "data", "entity") as? JsonObject
                ?: throw IllegalStateException("Playlist/album Spotify bersifat privat atau tidak ditemukan.")

            val name = entity.str("name") ?: entity.str("title") ?: "Playlist Spotify"
            val albumName = if (type == "album") name else null
            val owner = entity.str("subtitle")?.replace('\u00A0', ' ')
            val cover = (entity.path("coverArt", "sources") as? JsonArray).orEmpty()
                .mapNotNull { it as? JsonObject }
                .maxByOrNull { it.lng("width") ?: 0L }
                ?.str("url")
                ?: (entity.path("visualIdentity", "image") as? JsonArray).orEmpty()
                    .mapNotNull { it as? JsonObject }
                    .maxByOrNull { it.lng("maxWidth") ?: 0L }
                    ?.str("url")

            val parsedTracks = (entity["trackList"] as? JsonArray).orEmpty().mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val title = obj.str("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val artist = obj.str("subtitle").orEmpty().replace('\u00A0', ' ').trim()
                SpotifyRemoteTrack(
                    title = title,
                    artist = artist,
                    album = albumName,
                    durationMs = obj.lng("duration"),
                    sourceId = obj.str("uri")?.takeIf { it.startsWith("spotify:track:") },
                )
            }

            // Dukungan tautan lagu tunggal (`open.spotify.com/track/...`) yang tidak memiliki array `trackList`
            val tracks = if (parsedTracks.isNotEmpty()) {
                parsedTracks
            } else if (type == "track") {
                val artists = (entity["artists"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonObject)?.str("name") }
                    .joinToString(", ")
                    .ifBlank { owner.orEmpty() }
                listOf(
                    SpotifyRemoteTrack(
                        title = name,
                        artist = artists,
                        album = null,
                        durationMs = entity.lng("duration"),
                        sourceId = "spotify:track:$id",
                    ),
                )
            } else {
                emptyList()
            }

            if (tracks.isEmpty()) {
                throw IllegalStateException("Tidak ada lagu yang bisa dibaca dari tautan Spotify ini.")
            }
            val playlist = SpotifyRemotePlaylist(
                id = id,
                name = if (type == "track") "Spotify · $name" else name,
                trackCount = tracks.size,
                subtitle = owner,
                coverUrl = cover,
                isLiked = false,
            )
            playlist to tracks
        }

    /**
     * Cocokkan daftar lagu Spotify ke mesin streaming Mupa secara paralel kecepatan tinggi
     * & simpan ke Favorit Mupa atau Playlist terpisah sesuai pilihan pengguna.
     */
    suspend fun matchAndSavePlaylists(
        playlistsWithTracks: List<Pair<SpotifyRemotePlaylist, List<SpotifyRemoteTrack>>>,
        likedTarget: SpotifyLikedImportTarget = SpotifyLikedImportTarget.MUPA_FAVORITES,
        onProgress: (done: Int, total: Int, currentLabel: String) -> Unit,
    ): SpotifyImportSummary = withContext(Dispatchers.IO) {
        val totalSource = playlistsWithTracks.sumOf { it.second.size }
        val doneCounter = AtomicInteger(0)
        // v2.7 Fix: batasi concurrency ke 5 agar tidak membanjiri provider (56 request paralel memicu 429 & timeout!)
        val concurrency = 5
        val semaphore = Semaphore(concurrency)
        val matchCache = ConcurrentHashMap<String, Track>()
        val missedKeys = ConcurrentHashMap.newKeySet<String>()
        val savedPlaylists = mutableListOf<MupaUserPlaylist>()
        var addedToFavorites = 0
        var totalMatched = 0
        val warnings = mutableListOf<String>()

        for ((remotePl, remoteTracks) in playlistsWithTracks) {
            val matchedOrdered = coroutineScope {
                remoteTracks.map { rt ->
                    async {
                        semaphore.withPermit {
                            val key = "${normalizeKey(rt.title)}|${normalizeKey(rt.artist)}"
                            val found = when {
                                missedKeys.contains(key) -> null
                                matchCache.containsKey(key) -> matchCache[key]
                                else -> findBestStreamingMatch(rt).also { res ->
                                    if (res != null) matchCache[key] = res else missedKeys.add(key)
                                }
                            }
                            val done = doneCounter.incrementAndGet()
                            onProgress(done, totalSource.coerceAtLeast(1), "${rt.title} — ${rt.artist}")
                            found
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            if (matchedOrdered.isNotEmpty()) {
                if (remotePl.isLiked && likedTarget == SpotifyLikedImportTarget.MUPA_FAVORITES) {
                    addedToFavorites += favoritesRepository.addFavoritesBatch(matchedOrdered)
                } else {
                    val targetName = if (remotePl.isLiked) "Spotify · Lagu Disukai" else remotePl.name
                    val saved = userPlaylistStore.upsertImportedPlaylist(
                        name = targetName,
                        tracks = matchedOrdered,
                        source = AudioSourceType.STREAMING,
                    )
                    savedPlaylists += saved
                }
                totalMatched += matchedOrdered.size
                val missed = remoteTracks.size - matchedOrdered.size
                if (missed > 0) {
                    warnings += "${remotePl.name}: $missed dari ${remoteTracks.size} lagu tidak ditemukan padanan streamingnya."
                }
            } else {
                warnings += "${remotePl.name}: belum ada lagu yang cocok ditemukan."
            }
        }

        SpotifyImportSummary(
            importedPlaylists = savedPlaylists,
            addedToFavoritesCount = addedToFavorites,
            totalMatchedTracks = totalMatched,
            totalSourceTracks = totalSource,
            warnings = warnings,
        )
    }

    private suspend fun findBestStreamingMatch(remote: SpotifyRemoteTrack): Track? {
        val primaryArtist = remote.artist.split(Regex("""[,&]|\bfeat\.?\b|\bft\.?\b""", RegexOption.IGNORE_CASE))
            .firstOrNull()?.trim().orEmpty()
        val cleanTitle = cleanTitleForQuery(remote.title)
        val query = "$cleanTitle $primaryArtist".trim()
        if (query.isEmpty()) return null

        val targetTitleNorm = normalizeKey(remote.title)
        val targetArtistNorm = normalizeKey(primaryArtist)
        val wantsRemixOrLive = containsVariantKeyword(remote.title)
        val sourceDurMs = remote.durationMs?.takeIf { it > 15_000L }

        // v2.7 Fix: batas waktu lebih lega (6 detik) + fallback judul saja jika query gabungan gagal cocok
        var bestTrack: Track? = null
        var bestScore = Double.NEGATIVE_INFINITY
        withTimeoutOrNull(6_000L) {
            aggregator.searchTracksProgressive(query = query, limit = 6)
                .firstOrNull { batch ->
                    if (batch.isEmpty()) return@firstOrNull false
                    for (cand in batch) {
                        val s = scoreCandidate(cand, targetTitleNorm, targetArtistNorm, wantsRemixOrLive, sourceDurMs)
                        if (s > bestScore) {
                            bestScore = s
                            bestTrack = cand
                        }
                    }
                    bestScore >= 7.0
                }
        }
        if (bestTrack == null && cleanTitle.isNotBlank() && cleanTitle != query) {
            withTimeoutOrNull(4_500L) {
                aggregator.searchTracksProgressive(query = cleanTitle, limit = 5)
                    .firstOrNull { batch ->
                        if (batch.isEmpty()) return@firstOrNull false
                        for (cand in batch) {
                            val s = scoreCandidate(cand, targetTitleNorm, targetArtistNorm, wantsRemixOrLive, sourceDurMs)
                            if (s > bestScore) {
                                bestScore = s
                                bestTrack = cand
                            }
                        }
                        bestScore >= 5.5
                    }
            }
        }
        return bestTrack
    }

    private fun scoreCandidate(
        cand: Track,
        targetTitleNorm: String,
        targetArtistNorm: String,
        wantsRemixOrLive: Boolean,
        sourceDurMs: Long?,
    ): Double {
        var score = 0.0
        val candTitle = normalizeKey(cand.title)
        val candArtist = normalizeKey(cand.artistName)

        score += when {
            candTitle == targetTitleNorm -> 5.0
            candTitle.contains(targetTitleNorm) || targetTitleNorm.contains(candTitle) -> 3.6
            else -> tokenOverlap(targetTitleNorm, candTitle) * 3.2
        }

        if (targetArtistNorm.isNotEmpty()) {
            score += when {
                candArtist == targetArtistNorm -> 4.0
                candArtist.contains(targetArtistNorm) || targetArtistNorm.contains(candArtist) -> 3.0
                else -> tokenOverlap(targetArtistNorm, candArtist) * 2.5
            }
        }

        if (sourceDurMs != null && cand.durationMs > 15_000L) {
            val diffSec = abs(cand.durationMs - sourceDurMs) / 1000.0
            score += when {
                diffSec <= 4.0 -> 2.4
                diffSec <= 10.0 -> 1.4
                diffSec <= 22.0 -> 0.4
                else -> -1.5
            }
        }

        if (!wantsRemixOrLive && containsVariantKeyword(cand.title)) {
            score -= 2.6
        }
        return score
    }

    private inner class SpotifyWebApiLibrary(
        private val token: String,
        override val accountName: String?,
    ) : SpotifyAccountLibrary {
        private val headers = mapOf("Authorization" to "Bearer $token", "Accept" to "application/json")

        override suspend fun fetchPlaylists(): List<SpotifyRemotePlaylist> = withContext(Dispatchers.IO) {
            val out = mutableListOf<SpotifyRemotePlaylist>()
            val likedTotal = getSpotifyJson("$SPOTIFY_API/me/tracks?limit=1", headers)?.lng("total")?.toInt()
            out += SpotifyRemotePlaylist(
                id = LIKED_PLAYLIST_ID,
                name = "Lagu Disukai",
                trackCount = likedTotal,
                subtitle = "Koleksi Liked Songs Spotify",
                isLiked = true,
            )

            var next: String? = "$SPOTIFY_API/me/playlists?limit=50"
            var pages = 0
            while (next != null && pages++ < 60) {
                val page = getSpotifyJson(next, headers) ?: break
                (page["items"] as? JsonArray).orEmpty().forEach { el ->
                    val pl = el as? JsonObject ?: return@forEach
                    val id = pl.str("id") ?: return@forEach
                    val count = ((pl["tracks"] as? JsonObject) ?: (pl["items"] as? JsonObject))?.lng("total")?.toInt()
                    out += SpotifyRemotePlaylist(
                        id = id,
                        name = pl.str("name") ?: "Playlist Tanpa Judul",
                        trackCount = count,
                        subtitle = (pl["owner"] as? JsonObject)?.str("display_name")?.let { "oleh $it" },
                        coverUrl = largestImage(pl["images"] as? JsonArray),
                    )
                }
                next = page.str("next")?.takeIf { it.startsWith(SPOTIFY_API) }
            }
            out
        }

        override suspend fun fetchTracks(playlist: SpotifyRemotePlaylist): List<SpotifyRemoteTrack> =
            withContext(Dispatchers.IO) {
                val tracks = mutableListOf<SpotifyRemoteTrack>()
                var next: String? = if (playlist.isLiked) {
                    "$SPOTIFY_API/me/tracks?limit=50"
                } else {
                    "$SPOTIFY_API/playlists/${playlist.id}/tracks?limit=100"
                }
                var triedItemsFallback = playlist.isLiked
                var pages = 0
                while (next != null && pages++ < 80) {
                    val page = getSpotifyJson(next, headers)
                    if (page == null) {
                        if (!triedItemsFallback) {
                            triedItemsFallback = true
                            next = "$SPOTIFY_API/playlists/${playlist.id}/items?limit=100"
                            continue
                        }
                        break
                    }
                    triedItemsFallback = true
                    (page["items"] as? JsonArray).orEmpty().forEach { el ->
                        val entry = el as? JsonObject ?: return@forEach
                        val tr = (entry["track"] as? JsonObject) ?: (entry["item"] as? JsonObject) ?: return@forEach
                        if (tr.str("type") == "episode") return@forEach
                        val title = tr.str("name") ?: return@forEach
                        val artists = (tr["artists"] as? JsonArray).orEmpty()
                            .mapNotNull { (it as? JsonObject)?.str("name") }
                            .joinToString(", ")
                        tracks += SpotifyRemoteTrack(
                            title = title,
                            artist = artists,
                            album = (tr["album"] as? JsonObject)?.str("name"),
                            durationMs = tr.lng("duration_ms"),
                            sourceId = tr.str("id")?.let { "spotify:track:$it" },
                        )
                    }
                    next = page.str("next")?.takeIf { it.startsWith(SPOTIFY_API) }
                }
                tracks
            }
    }

    private inner class SpotifyPathfinderLibrary(
        private val token: String,
        private val session: SpotifyCapturedSession,
        private val webApiFallback: SpotifyWebApiLibrary,
    ) : SpotifyAccountLibrary {
        override val accountName: String? = "Akun Spotify"

        override suspend fun fetchPlaylists(): List<SpotifyRemotePlaylist> = withContext(Dispatchers.IO) {
            val queries = session.snapshotQueries()
            val libraryQ = queries.filter { LIBRARY_QUERY_REGEX.matches(it.name) }
                .maxByOrNull { LIBRARY_QUERY_REGEX.find(it.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
                ?: return@withContext webApiFallback.fetchPlaylists()

            val headers = session.snapshotHeaders()
            val collected = LinkedHashMap<String, SpotifyRemotePlaylist>()
            var likedCount: Int? = null
            var offset = 0
            val pageSize = 50
            for (page in 0 until 20) {
                val res = runSuspendCatching {
                    runPathfinderQuery(token, headers, libraryQ, buildLibraryVariables(libraryQ, offset))
                }.getOrNull() ?: break
                val beforeSize = collected.size
                collectPathfinderPlaylists(res, null, collected) { cnt -> likedCount = cnt }
                if (collected.size == beforeSize && page > 0) break
                offset += pageSize
            }
            val result = mutableListOf<SpotifyRemotePlaylist>()
            result += SpotifyRemotePlaylist(
                id = LIKED_PLAYLIST_ID,
                name = "Lagu Disukai",
                trackCount = likedCount,
                subtitle = "Koleksi Liked Songs Spotify",
                isLiked = true,
            )
            result += collected.values
            result
        }

        override suspend fun fetchTracks(playlist: SpotifyRemotePlaylist): List<SpotifyRemoteTrack> =
            withContext(Dispatchers.IO) {
                val queries = session.snapshotQueries()
                val query = if (playlist.isLiked) {
                    queries.firstOrNull { it.name == "fetchLibraryTracks" }
                        ?: queries.firstOrNull { "LibraryTracks" in it.name || "LikedSongs" in it.name }
                } else {
                    queries.firstOrNull { it.name == "fetchPlaylistContents" }
                        ?: queries.firstOrNull { it.name == "fetchPlaylist" }
                        ?: queries.firstOrNull { it.name.startsWith("fetchPlaylist") && "Metadata" !in it.name }
                } ?: return@withContext webApiFallback.fetchTracks(playlist)

                val headers = session.snapshotHeaders()
                val tracks = mutableListOf<SpotifyRemoteTrack>()
                val pageSize = if (playlist.isLiked) 50 else 100
                var offset = 0
                val uri = if (playlist.isLiked) null else "spotify:playlist:${playlist.id}"
                for (page in 0 until 40) {
                    val vars = buildTrackVariables(query, uri, offset, pageSize)
                    val res = runSuspendCatching {
                        runPathfinderQuery(token, headers, query, vars)
                    }.getOrNull() ?: break
                    val pageTracks = mutableListOf<SpotifyRemoteTrack>()
                    collectPathfinderTracks(res, null, pageTracks)
                    if (pageTracks.isEmpty()) break
                    tracks += pageTracks
                    if (pageTracks.size < pageSize) break
                    offset += pageSize
                }
                if (tracks.isEmpty()) webApiFallback.fetchTracks(playlist) else tracks
            }
    }

    private suspend fun runPathfinderQuery(
        token: String,
        sessionHeaders: Map<String, String>,
        query: SpotifyWebQuery,
        variables: JsonObject,
    ): JsonObject? {
        val extensions = buildJsonObject {
            putJsonObject("persistedQuery") {
                put("version", 1)
                put("sha256Hash", query.hash)
            }
        }
        val reqBuilder = Request.Builder()
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .header("Origin", "https://open.spotify.com")
            .header("Referer", "https://open.spotify.com/")
            .header("User-Agent", DESKTOP_UA)
        sessionHeaders["client-token"]?.let { reqBuilder.header("client-token", it) }
        sessionHeaders["app-platform"]?.let { reqBuilder.header("app-platform", it) }
        sessionHeaders["spotify-app-version"]?.let { reqBuilder.header("spotify-app-version", it) }

        val safeUrl = query.url.toHttpUrlOrNull() ?: return null
        if (safeUrl.scheme != "https" || safeUrl.host != "api-partner.spotify.com") return null
        if (query.post) {
            val payload = buildJsonObject {
                put("operationName", query.name)
                put("variables", variables)
                put("extensions", extensions)
            }.toString()
            reqBuilder
                .url(query.url)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        } else {
            val encodedOp = URLEncoder.encode(query.name, "UTF-8")
            val encodedVars = URLEncoder.encode(variables.toString(), "UTF-8")
            val encodedExt = URLEncoder.encode(extensions.toString(), "UTF-8")
            reqBuilder
                .url("${query.url}?operationName=$encodedOp&variables=$encodedVars&extensions=$encodedExt")
                .get()
        }

        return okHttpClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        }
    }

    private suspend fun getSpotifyResponse(url: String, headers: Map<String, String>): Pair<Int, JsonObject?> {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        return runSuspendCatching {
            okHttpClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use resp.code to null
                val parsed = runCatching { json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject }.getOrNull()
                resp.code to parsed
            }
        }.getOrDefault(0 to null)
    }

    private suspend fun getSpotifyJson(url: String, headers: Map<String, String>): JsonObject? =
        getSpotifyResponse(url, headers).second

    private suspend fun resolveShortLink(url: String): String? = runSuspendCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        okHttpClient.newCall(req).awaitResponse().use { resp ->
            val finalUrl = resp.request.url.toString()
            if (SPOTIFY_LINK_REGEX.containsMatchIn(finalUrl)) return finalUrl
            val body = resp.body?.string().orEmpty()
            SPOTIFY_LINK_REGEX.find(body)?.let { "https://open.spotify.com/${it.groupValues[1].lowercase()}/${it.groupValues[2]}" }
                ?: SPOTIFY_URI_REGEX.find(body)?.let { "https://open.spotify.com/${it.groupValues[1].lowercase()}/${it.groupValues[2]}" }
        }
    }.getOrNull()

    private fun buildLibraryVariables(query: SpotifyWebQuery, offset: Int): JsonObject = buildJsonObject {
        if (!query.guessed && query.variables.isNotEmpty()) {
            query.variables.forEach { (k, v) -> put(k, v) }
        } else {
            put("order", JsonNull)
            put("textFilter", "")
            put(
                "features",
                JsonArray(listOf("LIKED_SONGS", "YOUR_EPISODES_V2", "PRERELEASES", "PRERELEASES_V2", "CLIPS", "EVENTS").map(::JsonPrimitive)),
            )
            put("flatten", true)
            put("expandedFolders", JsonArray(emptyList()))
            put("folderUri", JsonNull)
            put("includeFoldersWhenFlattening", true)
        }
        put("offset", offset)
        put("limit", 50)
    }

    private fun buildTrackVariables(query: SpotifyWebQuery, uri: String?, offset: Int, limit: Int): JsonObject =
        buildJsonObject {
            if (!query.guessed && query.variables.isNotEmpty()) {
                query.variables.forEach { (k, v) -> put(k, v) }
            } else if (query.name == "fetchPlaylist") {
                put("enableWatchFeedEntrypoint", false)
            }
            put("offset", offset)
            put("limit", limit)
            if (uri != null) put("uri", uri)
        }

    private fun collectPathfinderPlaylists(
        element: JsonElement?,
        parentUri: String?,
        out: MutableMap<String, SpotifyRemotePlaylist>,
        onLikedCount: (Int) -> Unit,
    ) {
        when (element) {
            is JsonArray -> element.forEach { collectPathfinderPlaylists(it, null, out, onLikedCount) }
            is JsonObject -> {
                val uri = element.str("uri") ?: parentUri
                val name = element.str("name")
                if (uri == "spotify:collection:tracks") {
                    element.lng("count")?.toInt()?.let(onLikedCount)
                }
                if (uri != null && uri.startsWith("spotify:playlist:") && name != null) {
                    val id = uri.removePrefix("spotify:playlist:")
                    out.getOrPut(id) {
                        val count = ((element["content"] as? JsonObject) ?: (element["tracks"] as? JsonObject))
                            ?.lng("totalCount")?.toInt()
                        val owner = element.path("ownerV2", "data")?.let { (it as? JsonObject)?.str("name") }
                        val coverSources = (element.path("images", "items") as? JsonArray)
                            ?.firstOrNull()?.path("sources") as? JsonArray
                        SpotifyRemotePlaylist(
                            id = id,
                            name = name,
                            trackCount = count,
                            subtitle = owner?.let { "oleh $it" },
                            coverUrl = largestImage(coverSources),
                        )
                    }
                    return
                }
                element.forEach { (k, v) ->
                    val childUri = if (k == "data") element.str("_uri") else null
                    collectPathfinderPlaylists(v, childUri, out, onLikedCount)
                }
            }
            else -> Unit
        }
    }

    private fun collectPathfinderTracks(
        element: JsonElement?,
        parentUri: String?,
        out: MutableList<SpotifyRemoteTrack>,
    ) {
        when (element) {
            is JsonArray -> element.forEach { collectPathfinderTracks(it, null, out) }
            is JsonObject -> {
                val uri = element.str("uri") ?: parentUri
                val name = element.str("name")
                val isTrack = element.str("__typename") == "Track" || uri?.startsWith("spotify:track:") == true
                if (isTrack && name != null) {
                    val artists = (element.path("artists", "items") as? JsonArray).orEmpty()
                        .mapNotNull { item ->
                            (item.path("profile") as? JsonObject)?.str("name")
                                ?: (item as? JsonObject)?.str("name")
                        }
                        .joinToString(", ")
                    val album = (element["albumOfTrack"] as? JsonObject)?.str("name")
                    val dur = ((element["trackDuration"] ?: element["duration"]) as? JsonObject)
                        ?.lng("totalMilliseconds")
                    out += SpotifyRemoteTrack(
                        title = name,
                        artist = artists,
                        album = album,
                        durationMs = dur,
                        sourceId = uri?.takeIf { it.startsWith("spotify:track:") },
                    )
                    return
                }
                element.forEach { (k, v) ->
                    val childUri = if (k == "data") element.str("_uri") else null
                    collectPathfinderTracks(v, childUri, out)
                }
            }
            else -> Unit
        }
    }

    private fun largestImage(array: JsonArray?): String? =
        array.orEmpty()
            .mapNotNull { it as? JsonObject }
            .maxByOrNull { it.lng("width") ?: 0L }
            ?.str("url")

    private fun JsonElement.path(vararg keys: String): JsonElement? {
        var cur: JsonElement? = this
        for (k in keys) {
            cur = (cur as? JsonObject)?.get(k) ?: return null
        }
        return cur
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.lng(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun cleanTitleForQuery(title: String): String =
        title.replace(Regex("""\s*\((?:feat\.?|ft\.?|with)\s+[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*Remastered\b.*$""", RegexOption.IGNORE_CASE), "")
            .trim()

    private fun normalizeKey(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun tokenOverlap(a: String, b: String): Double {
        val ta = a.split(' ').filter { it.length >= 2 }.toSet()
        val tb = b.split(' ').filter { it.length >= 2 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        val common = ta.intersect(tb).size
        return common.toDouble() / maxOf(ta.size, tb.size).toDouble()
    }

    private fun containsVariantKeyword(title: String): Boolean =
        VARIANT_KEYWORD_REGEX.containsMatchIn(title)

    companion object {
        const val SPOTIFY_LOGIN_URL = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
        const val SPOTIFY_PLAYER_ORIGIN = "https://open.spotify.com"
        const val SPOTIFY_LIBRARY_URL = "https://open.spotify.com/collection/tracks"
        const val DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

        private const val SPOTIFY_API = "https://api.spotify.com/v1"
        private const val LIKED_PLAYLIST_ID = "spotify:liked"
        private const val WAIT_FOR_CLIENT_TOKEN_MS = 5_000L
        private const val WEB_API_FALLBACK_DELAY_MS = 12_000L
        private val LIBRARY_QUERY_REGEX = Regex("""^libraryV(\d+)$""")
        private val HTTP_URL_REGEX = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
        private val SPOTIFY_LINK_REGEX = Regex(
            """open\.spotify\.com/(?:intl-[a-z-]+/)?(?:embed/)?(?:user/[^/]+/)?(playlist|album|track)/([A-Za-z0-9]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val SPOTIFY_URI_REGEX = Regex(
            """spotify:(playlist|album|track):([A-Za-z0-9]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val NEXT_DATA_REGEX = Regex(
            """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val VARIANT_KEYWORD_REGEX = Regex("""\b(slowed|sped\s*up|nightcore|karaoke|instrumental|8d|live\s+at|cover)\b""", RegexOption.IGNORE_CASE)
    }
}
