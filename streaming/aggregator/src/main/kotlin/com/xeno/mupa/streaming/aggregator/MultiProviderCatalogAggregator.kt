package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MupaTasteSignalHolder
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.providers.DeezerCatalogProvider
import com.xeno.mupa.streaming.aggregator.providers.ItunesCatalogProvider
import com.xeno.mupa.streaming.api.CatalogProvider
import com.xeno.mupa.streaming.api.ExtendedCollectionCatalogProvider
import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Model rilisan (Album / EP / Single) gabungan lintas provider untuk tampilan segmen pencarian & profil artis.
 */
data class CatalogRelease(
    val id: String,
    val title: String,
    val artistName: String,
    val artworkUrl: String? = null,
    val releaseType: String = "Album",
    val releaseYear: String? = null,
    val trackCount: Int = 0,
    val cachedTracks: List<Track> = emptyList(),
)

/**
 * Mode filter cerdas ala Spotify untuk pencarian:
 * - OFFICIAL_CLEAN: menyaring karaoke, tribute, slowed/sped-up/reverb/cover/re-upload tak resmi (kecuali diminta di query) + membuang lagu tak relevan.
 * - ALL_VERSIONS: menampilkan semua versi termasuk remix, cover, live, akustik, dan unggahan komunitas.
 * - REMIX_LIVE: menyorot versi remix, live, akustik, slowed/sped-up.
 */
enum class SearchSmartFilter(val label: String) {
    OFFICIAL_CLEAN("Cerdas · Resmi"),
    ALL_VERSIONS("Semua Versi"),
    REMIX_LIVE("Remix & Live"),
}

/**
 * Hasil pencarian kaya lintas provider ala Spotify:
 * - Hasil Terbaik (topArtist atau topTrack), daftar Artis, Rilisan/Album, koreksi ejaan (correctedQuery),
 *   saran pintar (smartSuggestions), serta hingga 60 lagu (standar) atau hingga 120 lagu pada Mode Max Search!
 */
data class RichSearchBundle(
    val query: String,
    val tracks: List<Track>,
    val artists: List<Artist>,
    val topArtist: Artist?,
    val releases: List<CatalogRelease>,
    val topTrack: Track? = null,
    val smartSuggestions: List<String> = emptyList(),
    val correctedQuery: String? = null,
    val isMaxMode: Boolean = false,
    val publicPlaylists: List<RemotePublicPlaylistItem> = emptyList(),
)

/**
 * Profil detail artis resmi: Lagu Populer ORI + Rilisan (Album/EP/Single) + Artis Serupa.
 */
data class ArtistProfileBundle(
    val artist: Artist,
    val topTracks: List<Track>,
    val releases: List<CatalogRelease>,
    val relatedArtists: List<Artist> = emptyList(),
    val monthlyListenerCount: String? = null,
    val subscriberCountText: String? = null,
    val deezerFanCount: Int = 0,
    val biography: String? = null,
    val bannerArtworkUrl: String? = null,
)

/**
 * Cache Stale-While-Revalidate (SWR) thread-safe di memori lokal dengan TTL per jenis data.
 * Data lama langsung dikembalikan seketika, sementara pembaruan berjalan di latar belakang.
 */
class SwrCache<K : Any, V : Any>(
    private val ttlMs: Long,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    data class Entry<V>(
        val value: V,
        val storedAtMs: Long,
        val isStale: Boolean,
    )

    private data class Stored<V>(val value: V, val storedAtMs: Long)

    private val map = ConcurrentHashMap<K, Stored<V>>()

    fun get(key: K): Entry<V>? {
        val stored = map[key] ?: return null
        val stale = (clockMs() - stored.storedAtMs) > ttlMs
        return Entry(value = stored.value, storedAtMs = stored.storedAtMs, isStale = stale)
    }

    fun put(key: K, value: V) {
        map[key] = Stored(value, clockMs())
    }

    fun clear() {
        map.clear()
    }
}

/**
 * Pra-panas koneksi DNS + TLS + HTTP/2 connection pool saat app dibuka (ringan, tidak memblokir UI).
 */
object ProviderPrewarmer {
    // v2.8 + v5.4.0: hangatkan host inti termasuk iTunes (dipakai di seluruh chart & pencarian multi-regional)
    private val warmUrls = listOf(
        "https://www.youtube.com/generate_204",
        "https://music.youtube.com/generate_204",
        "https://api.deezer.com/infos",
        "https://itunes.apple.com/search?term=a&limit=1",
    )

    val hostCount: Int
        get() = warmUrls.size

    private const val MIN_PREWARM_INTERVAL_MS: Long = 10_000L
    private val lastPrewarmMonoMs = java.util.concurrent.atomic.AtomicLong(Long.MIN_VALUE)
    private val inProgress = java.util.concurrent.atomic.AtomicBoolean(false)

    internal fun resetGuardForTest() {
        lastPrewarmMonoMs.set(Long.MIN_VALUE)
        inProgress.set(false)
    }

    suspend fun prewarm(client: OkHttpClient) {
        prewarmIfEligible(client)
    }

    internal suspend fun prewarmIfEligible(
        client: OkHttpClient,
        nowMonoMs: Long = com.xeno.mupa.streaming.api.monotonicMillis(),
    ): Boolean {
        val prev = lastPrewarmMonoMs.get()
        if (prev != Long.MIN_VALUE && (nowMonoMs - prev) < MIN_PREWARM_INTERVAL_MS) {
            return false
        }
        if (!inProgress.compareAndSet(false, true)) {
            return false
        }
        val prevAfter = lastPrewarmMonoMs.get()
        if (prevAfter != Long.MIN_VALUE && (nowMonoMs - prevAfter) < MIN_PREWARM_INTERVAL_MS) {
            inProgress.set(false)
            return false
        }
        lastPrewarmMonoMs.set(nowMonoMs)
        return try {
            withContext(Dispatchers.IO) {
                coroutineScope {
                    warmUrls.map { url ->
                        launch {
                            withTimeoutOrNull(3_000L) {
                                runSuspendCatching {
                                    val req = Request.Builder().url(url).head().build()
                                    client.newCall(req).awaitResponse().close()
                                }
                            }
                        }
                    }
                }
            }
            true
        } finally {
            inProgress.set(false)
        }
    }
}

/**
 * Agregator katalog paralel/progresif lintas provider (Deezer + iTunes + InnerTube + Audius):
 * - Memanggil seluruh provider secara paralel dengan batas konkurensi + circuit breaker + timeout ketat.
 * - Hasil pertama langsung dipancarkan (Flow progresif ~250ms), hasil berikutnya digabung + dedupe,
 *   memprioritaskan kelengkapan gambar/foto HD dan relevansi.
 * - SWR cache membuat hasil ulang, profil artis, & rilisan tampil seketika (0 ms).
 */
class MultiProviderCatalogAggregator(
    providers: List<CatalogProvider>,
    private val circuitBreaker: ProviderCircuitBreaker = ProviderCircuitBreaker(),
    private val perProviderTimeoutMs: Long = 5_500L,
    private val maxConcurrentRequests: Int = 8,
    private val suggestHttpClient: OkHttpClient? = null,
) {
    private val orderedProviders = providers.sortedBy { it.catalogPriority }
    private val concurrencyGate = Semaphore(maxConcurrentRequests)
    private val trackSearchCache = SwrCache<String, List<Track>>(ttlMs = 5 * 60_000L)
    private val artistSearchCache = SwrCache<String, List<Artist>>(ttlMs = 10 * 60_000L)
    private val richSearchCache = SwrCache<String, RichSearchBundle>(ttlMs = 5 * 60_000L)
    private val artistProfileCache = SwrCache<String, ArtistProfileBundle>(ttlMs = 10 * 60_000L)
    private val releaseTracksCache = SwrCache<String, List<Track>>(ttlMs = 15 * 60_000L)
    private val playlistTracksCache = SwrCache<String, List<Track>>(ttlMs = 15 * 60_000L)

    /** Sinyal konsensus & posisi teratas lintas provider resmi per kunci lagu agar lagu populer selalu di puncak. */
    private data class TrackConsensusSignal(
        val officialProviders: MutableSet<String> = LinkedHashSet(),
        var bestOfficialPos: Int = Int.MAX_VALUE,
    )

    private val consensusByQueryTrack = ConcurrentHashMap<String, Pair<Int, Int>>() // "normQuery|trackKey" -> (providerCount, bestPos)

    private fun recordConsensus(normQuery: String, trackKey: String, signal: TrackConsensusSignal) {
        if (consensusByQueryTrack.size > 6_000) consensusByQueryTrack.clear()
        val regionCode = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.code
        consensusByQueryTrack["$regionCode|$normQuery|$trackKey"] = signal.officialProviders.size to signal.bestOfficialPos
    }

    private fun getConsensus(normQuery: String, trackKey: String): Pair<Int, Int>? {
        val regionCode = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.code
        return consensusByQueryTrack["$regionCode|$normQuery|$trackKey"]
    }

    fun searchTracksProgressive(
        query: String,
        limit: Int = 20,
        maxMode: Boolean = false,
    ): Flow<List<Track>> = channelFlow {
        val region = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion
        val normQuery = query.trim().lowercase()
        val cacheKey = if (maxMode) "${region.code}|max|$limit|$normQuery" else "${region.code}|$limit|$normQuery"
        val startMs = System.currentTimeMillis()
        var recordedFirst = false

        val cached = trackSearchCache.get(cacheKey)
        if (cached != null && cached.value.isNotEmpty()) {
            MupaStreamingDiagnostics.recordFirstResult("search:$normQuery", "swr_cache", 0L, fromCache = true)
            recordedFirst = true
            send(cached.value)
            if (!cached.isStale) return@channelFlow
        }

        val merged = LinkedHashMap<String, Track>()
        val signals = HashMap<String, TrackConsensusSignal>()
        val lock = Any()
        val timeoutMs = if (maxMode) 9_000L else perProviderTimeoutMs

        coroutineScope {
            orderedProviders.forEach { provider ->
                if (circuitBreaker.isOpen(provider.providerId)) return@forEach
                launch(Dispatchers.IO) {
                    val result = concurrencyGate.withPermit {
                        withTimeoutOrNull(timeoutMs) {
                            when {
                                maxMode && provider is DeezerCatalogProvider ->
                                    provider.searchTracksPaginated(query, limit = minOf(100, limit))
                                maxMode && provider is ItunesCatalogProvider ->
                                    provider.searchTracksDeep(query, limit = minOf(80, limit))
                                else ->
                                    provider.searchTracks(query, limit)
                            }
                        }
                    }
                    val list = result?.getOrNull()
                    if (list != null) {
                        circuitBreaker.recordSuccess(provider.providerId)
                        if (list.isNotEmpty()) {
                            val snapshot = synchronized(lock) {
                                mergeTracks(merged, list, normQuery, limit, provider.providerId, signals)
                            }
                            if (!recordedFirst) {
                                recordedFirst = true
                                MupaStreamingDiagnostics.recordFirstResult(
                                    label = "search:$normQuery",
                                    providerId = provider.providerId,
                                    durationMs = System.currentTimeMillis() - startMs,
                                )
                            }
                            send(snapshot)
                        }
                    } else {
                        // v8.3.0: jangan trip circuit breaker untuk StreamingError non-breaker (mis. 0 hasil pencarian / Unavailable)
                        val err = result?.exceptionOrNull()
                        if (result == null || err !is com.xeno.mupa.streaming.api.StreamingError || err.tripsCircuitBreaker) {
                            circuitBreaker.recordFailure(provider.providerId)
                        }
                    }
                }
            }

            // Koreksi kueri otomatis berbasis YouTube Suggest (mis. "blue yungkai" -> "blue yung kai",
            // "justin biber" -> "justin bieber") agar Deezer ikut mengembalikan skor popularitas asli!
            val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
            if (deezer != null && suggestHttpClient != null && normQuery.length >= 4) {
                launch(Dispatchers.IO) {
                    val canonical = withTimeoutOrNull(1_600L) { resolveCanonicalQueryFromSuggest(query) }
                    if (canonical != null && !canonical.equals(normQuery, ignoreCase = true)) {
                        val rescued = withTimeoutOrNull(3_800L) {
                            deezer.searchTracks(canonical, limit = minOf(30, limit)).getOrDefault(emptyList())
                        }.orEmpty()
                        if (rescued.isNotEmpty()) {
                            val snap = synchronized(lock) {
                                mergeTracks(merged, rescued, normQuery, limit, DeezerCatalogProvider.PROVIDER_ID, signals)
                            }
                            send(snap)
                        }
                    }
                }
            }
        }

        // Mode Max Search: jika gabungan masih < limit/2 dan query multi-kata/pendek, tambahkan pencarian varian cerdas
        val currentSize = synchronized(lock) { merged.size }
        if (maxMode && currentSize < (limit * 2 / 3)) {
            val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
            val extraVariants = buildList {
                if (!normQuery.contains("remix") && !normQuery.contains("live")) {
                    add("$query acoustic")
                    add("$query live")
                }
                val firstToken = normQuery.split(' ').firstOrNull { it.length >= 3 }
                if (firstToken != null && firstToken != normQuery) {
                    add(firstToken)
                }
            }
            if (deezer != null && extraVariants.isNotEmpty()) {
                coroutineScope {
                    extraVariants.take(2).forEach { variant ->
                        launch(Dispatchers.IO) {
                            val extra = withTimeoutOrNull(4_500L) {
                                deezer.searchTracks(variant, limit = 40).getOrDefault(emptyList())
                            }.orEmpty()
                            if (extra.isNotEmpty()) {
                                val snap = synchronized(lock) {
                                    mergeTracks(merged, extra, normQuery, limit, providerId = null, signals = signals)
                                }
                                send(snap)
                            }
                        }
                    }
                }
            }
        }

        // WAJIB urutkan finalSnapshot berdasarkan relevansi + popularitas sebelum disimpan ke cache SWR!
        val finalSnapshot = synchronized(lock) { sortTracksByRelevance(merged.values, normQuery, limit, signals) }
        if (finalSnapshot.isNotEmpty()) {
            trackSearchCache.put(cacheKey, finalSnapshot)
            send(finalSnapshot)
        }
    }

    suspend fun searchTracksMerged(query: String, limit: Int = 20): Result<List<Track>> {
        var latest: List<Track> = emptyList()
        searchTracksProgressive(query, limit).collect { latest = it }
        return if (latest.isNotEmpty()) {
            Result.success(latest)
        } else {
            Result.failure(com.xeno.mupa.streaming.api.StreamingError.Unavailable("Hasil tidak ditemukan untuk \"$query\""))
        }
    }

    fun observeArtistsProgressive(query: String, limit: Int = 24): Flow<List<Artist>> = channelFlow {
        val regionCode = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.code
        val normKey = "$regionCode|${query.trim().lowercase().ifEmpty { "__trending__" }}"
        val startMs = System.currentTimeMillis()
        var recordedFirst = false

        val cached = artistSearchCache.get(normKey)
        if (cached != null && cached.value.isNotEmpty()) {
            MupaStreamingDiagnostics.recordFirstResult("artists:$normKey", "swr_cache", 0L, fromCache = true)
            recordedFirst = true
            send(cached.value)
            if (!cached.isStale) return@channelFlow
        }

        val merged = LinkedHashMap<String, Artist>()
        val lock = Any()

        coroutineScope {
            orderedProviders.forEach { provider ->
                if (circuitBreaker.isOpen(provider.providerId)) return@forEach
                launch(Dispatchers.IO) {
                    val result = concurrencyGate.withPermit {
                        withTimeoutOrNull(perProviderTimeoutMs) {
                            if (query.trim().length < 2) {
                                provider.getTrendingArtists(limit)
                            } else {
                                provider.searchArtists(query.trim(), limit)
                            }
                        }
                    }
                    val list = result?.getOrNull()
                    if (list != null) {
                        circuitBreaker.recordSuccess(provider.providerId)
                        if (list.isNotEmpty()) {
                            val snapshot = synchronized(lock) {
                                mergeArtists(merged, list, limit)
                            }
                            if (!recordedFirst) {
                                recordedFirst = true
                                MupaStreamingDiagnostics.recordFirstResult(
                                    label = "artists:$normKey",
                                    providerId = provider.providerId,
                                    durationMs = System.currentTimeMillis() - startMs,
                                )
                            }
                            send(snapshot)
                        }
                    } else {
                        val err = result?.exceptionOrNull()
                        if (err != null && (err !is com.xeno.mupa.streaming.api.StreamingError || err.tripsCircuitBreaker)) {
                            circuitBreaker.recordFailure(provider.providerId)
                        }
                    }
                }
            }
        }

        val finalSnapshot = synchronized(lock) { rankArtists(merged.values, limit) }
        if (finalSnapshot.isNotEmpty()) {
            artistSearchCache.put(normKey, finalSnapshot)
        }
    }

    suspend fun getArtistsMerged(query: String, limit: Int = 24): List<Artist> {
        var latest: List<Artist> = emptyList()
        observeArtistsProgressive(query, limit).collect { latest = it }
        return latest
    }

    suspend fun searchTracksParallelBatch(queries: List<String>, perQueryLimit: Int = 10): List<Track> =
        coroutineScope {
            queries.map { q ->
                async(Dispatchers.IO) {
                    searchTracksMerged(q, perQueryLimit).getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }

    fun clearCaches() {
        trackSearchCache.clear()
        artistSearchCache.clear()
        richSearchCache.clear()
        artistProfileCache.clear()
        releaseTracksCache.clear()
        playlistTracksCache.clear()
    }

    fun resetCircuitBreakers() {
        orderedProviders.forEach { circuitBreaker.recordSuccess(it.providerId) }
    }

    suspend fun getLiveChartTracks(limit: Int = 25): List<Track> = withContext(Dispatchers.IO) {
        val region = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion
        if (region != com.xeno.mupa.core.model.SearchRegion.GLOBAL) {
            val itunes = orderedProviders.filterIsInstance<ItunesCatalogProvider>().firstOrNull()
            if (itunes != null) {
                val regional = withTimeoutOrNull(perProviderTimeoutMs) {
                    itunes.searchTracks(region.chartQueryHint, limit = limit).getOrDefault(emptyList())
                }.orEmpty()
                if (regional.size >= 4) {
                    return@withContext regional.take(limit)
                }
            }
        }
        val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
            ?: return@withContext emptyList()
        withTimeoutOrNull(perProviderTimeoutMs) {
            deezer.getChartTracks(limit).getOrDefault(emptyList())
        }.orEmpty()
    }

    suspend fun getOfficialTopTracksForArtist(artistId: String, artistName: String, limit: Int = 15): List<Track> =
        coroutineScope {
            val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
            val itunes = orderedProviders.filterIsInstance<ItunesCatalogProvider>().firstOrNull()
            val dzJob = async(Dispatchers.IO) {
                withTimeoutOrNull(perProviderTimeoutMs) {
                    deezer?.getArtistTopTracks(artistId, artistName)?.getOrDefault(emptyList())
                }.orEmpty()
            }
            val itJob = async(Dispatchers.IO) {
                withTimeoutOrNull(perProviderTimeoutMs) {
                    itunes?.getOfficialArtistSongs(artistId, artistName, limit = limit)?.getOrDefault(emptyList())
                }.orEmpty()
            }
            val merged = LinkedHashMap<String, Track>()
            val combined = (dzJob.await() + itJob.await()).filter { isAuthenticArtistTrack(it, artistName) }
            mergeTracks(merged, combined, SmartQueueFilter.normalizeArtist(artistName), limit)
        }

    suspend fun getRelatedArtistsForSeeds(seeds: List<Artist>, limit: Int = 12): List<Artist> = coroutineScope {
        val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
            ?: return@coroutineScope emptyList()
        val seedNamesLower = seeds.map { it.name.lowercase() }.toSet()
        val jobs = seeds.take(3).map { artist ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(3_500L) {
                    deezer.getRelatedArtists(artist.id, artist.name, limit = 8).getOrDefault(emptyList())
                }.orEmpty()
            }
        }
        jobs.awaitAll()
            .flatten()
            .filter { it.name.lowercase() !in seedNamesLower && !it.artworkUrl.isNullOrBlank() }
            .distinctBy { it.name.lowercase() }
            .take(limit)
    }

    /**
     * Aliran pencarian kaya progresif lintas 4 provider:
     * - Cache SWR langsung tampil dalam 0 ms.
     * - Hasil pertama (biasanya Deezer/iTunes ~250ms) langsung merender UI, lalu diperkaya
     *   secara halus begitu YouTube Music, Audius, dan album resmi artis selesai.
     */
    /**
     * Saran ketik instan musik-murni (bukan paling banyak, tapi paling benar & paling sering dicari):
     * 1. Prioritas utama: endpoint resmi YouTube Music `music/get_search_suggestions` (ranking musik asli + transliterasi Romaji/CJK).
     * 2. Fallback ringan: Google Suggest `ds=yt` hanya jika YTM native kosong/offline.
     */
    suspend fun fetchLiveAutocomplete(query: String, limit: Int = 5): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val lowerQ = trimmed.lowercase()
        val wantsNoise = lowerQ.contains("lirik") || lowerQ.contains("lyric") ||
            lowerQ.contains("karaoke") || lowerQ.contains("chord") || lowerQ.contains("reaction")

        fun cleanAndRank(rawList: List<String>): List<String> {
            val seenCompact = HashSet<String>()
            val compactQ = lowerQ.replace(Regex("""\s+"""), "")
            return rawList
                .map { it.trim() }
                .filter { s ->
                    if (s.length < 2 || s.equals(trimmed, ignoreCase = true)) return@filter false
                    val ls = s.lowercase()
                    if (!wantsNoise && (
                        ls.contains("lirik") || ls.contains("karaoke") || ls.contains("chord") ||
                            ls.contains("reaction") || ls.contains("tutorial") || ls.contains("1 jam") ||
                            ls.contains("1 hour") || ls.contains("gameplay")
                        )
                    ) {
                        return@filter false
                    }
                    val compact = ls.replace(Regex("""\s+"""), "")
                    compact != compactQ && seenCompact.add(compact)
                }
                .take(limit)
        }

        // 1. YouTube Music Native Search Suggestions (paling akurat & paling sering dicari di YTM)
        val extProvider = orderedProviders.filterIsInstance<ExtendedCollectionCatalogProvider>().firstOrNull()
        if (extProvider != null) {
            val ytmNative = runSuspendCatching {
                withTimeoutOrNull(1_400L) { extProvider.fetchSearchSuggestions(trimmed, limit = limit + 3) }.orEmpty()
            }.getOrDefault(emptyList())
            val cleanedYtm = cleanAndRank(ytmNative)
            if (cleanedYtm.isNotEmpty()) return@withContext cleanedYtm
        }

        // 2. Fallback Google Suggest jika YTM native tidak tersedia
        val client = suggestHttpClient ?: return@withContext emptyList()
        runSuspendCatching {
            val region = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=${region.hl}&gl=${region.gl}&q=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@runSuspendCatching emptyList()
                val raw = resp.body?.string().orEmpty()
                val parsed = parseGoogleSuggestArray(raw)
                cleanAndRank(parsed)
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Mengekstrak kueri kanonik bebas salah-ketik / salah-spasi dari YouTube Suggest
     * (mis. "blue yungkai" -> "blue yung kai", "justin biber" -> "justin bieber").
     */
    private suspend fun resolveCanonicalQueryFromSuggest(query: String): String? = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val client = suggestHttpClient ?: return@withContext null
        if (trimmed.length < 4) return@withContext null
        val cleanOrig = trimmed.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val compactOrig = cleanOrig.replace(" ", "")
        if (compactOrig.length < 4) return@withContext null

        runSuspendCatching {
            val region = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=${region.hl}&gl=${region.gl}&q=$encoded"
            val req = Request.Builder().url(url).header("Accept", "application/json").get().build()
            client.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@runSuspendCatching null
                val raw = resp.body?.string().orEmpty()
                val suggestions = parseGoogleSuggestArray(raw)
                val noiseSuffix = Regex(
                    """\s+(?:lyrics?|lirik|karaoke|piano|guitar|gitar|cover|slowed|slow|sped\s*up|chord|1\s*jam|1\s*hour|official(?:\s+video|\s+audio)?|mv|music\s+video|instrumental|remix|live|acoustic|audio)\b.*$""",
                    RegexOption.IGNORE_CASE,
                )
                for (s in suggestions.take(8)) {
                    val stripped = s.replace(noiseSuffix, "")
                        .lowercase()
                        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                    if (stripped.length < 4 || stripped == cleanOrig) continue
                    val compactCand = stripped.replace(" ", "")
                    // Cocokkan perbaikan spasi ("blue yungkai" -> "blue yung kai") atau typo ringan (<= 2 huruf)
                    if (compactCand == compactOrig ||
                        (compactOrig.length >= 6 && editDistanceBounded(compactCand, compactOrig, 2) <= 2)
                    ) {
                        return@runSuspendCatching stripped
                    }
                }
                null
            }
        }.getOrNull()
    }

    /**
     * Filter cerdas Spotify-style untuk hasil pencarian:
     * - Menghapus karaoke, tribute, parodi, 8D, slowed/sped-up/cover tak diminta, re-upload berkualitas rendah, & hasil tidak relevan.
     */
    fun applySmartFilter(
        tracks: List<Track>,
        query: String,
        filter: SearchSmartFilter,
        limit: Int = 120,
    ): List<Track> {
        if (tracks.isEmpty()) return emptyList()
        val normQuery = query.trim().lowercase()
        val isPhonkQuery = MupaTasteClassifier.isPhonkSceneQuery(normQuery)
        val queryWantsAlt = isPhonkQuery || ALT_QUERY_HINTS.any { normQuery.contains(it) }

        val filtered = when (filter) {
            SearchSmartFilter.ALL_VERSIONS -> tracks
            SearchSmartFilter.REMIX_LIVE -> {
                val altOnly = tracks.filter { t ->
                    val lt = t.title.lowercase()
                    SmartQueueFilter.isAlternateVersionTitle(t.title) ||
                        lt.contains("remix") || lt.contains("live") || lt.contains("acoustic") ||
                        lt.contains("slowed") || lt.contains("sped") || lt.contains("dj") || lt.contains("version")
                }
                altOnly.ifEmpty { tracks }
            }
            SearchSmartFilter.OFFICIAL_CLEAN -> {
                val clean = tracks.filter { t ->
                    val lt = t.title.lowercase()
                    val la = t.artistName.lowercase()
                    val isPhonkTrack = isPhonkQuery || MupaTasteClassifier.isPhonkOrOfficialVariantTitle(t.title)
                    val isYtmDirect = com.xeno.mupa.streaming.api.VerifiedStreamIdStore.isYouTubeVideoId(t.id)
                    val isCrossScript = isCrossScriptQueryTrack(normQuery, t)
                    val isBootleg = UNOFFICIAL_BOOTLEG_KEYWORDS.any { kw ->
                        if (isPhonkTrack && (kw == "sped up" || kw == "slowed down")) false
                        else lt.contains(kw) || la.contains(kw)
                    }
                    if (isBootleg && !queryWantsAlt) return@filter false
                    // v6.3.8: Jangan buang lagu OST/anime/indie dari Top Result YouTube Music hanya karena judul uploadnya
                    // mencantumkan tag "Lyrics"/"Lirik"/"MV" (mis. "Amu to Imu no Uta Lyrics [Rom]"), selama bebas hard-spam!
                    val isYtmLyricUploadAllowed = isYtmDirect &&
                        (lt.contains("lyric") || lt.contains("lirik") || lt.contains("rom]") || lt.contains("ost")) &&
                        !lt.contains("karaoke") && !lt.contains("1 hour") && !lt.contains("1 jam") && !lt.contains("cover")
                    if (!queryWantsAlt && !isPhonkTrack && !isYtmLyricUploadAllowed && SmartQueueFilter.isAlternateVersionTitle(t.title)) return@filter false
                    if (!queryWantsAlt && !isPhonkTrack && t.id.startsWith("au_") && lt.contains(" - ")) return@filter false
                    // Saring unggahan cover/parodi berformat "Judul - ArtisAsli (versi ...)" oleh uploader lain (kecuali varian Phonk/Montagem/Movie Ver. atau hasil lintas-aksara YTM)
                    val normArtist = SmartQueueFilter.normalizeArtist(t.artistName)
                    val isDashParodyUpload = !queryWantsAlt &&
                        !isPhonkTrack &&
                        !isCrossScript &&
                        lt.contains(" - ") &&
                        !normQuery.contains("-") &&
                        (lt.contains("version") || lt.contains("cover") || lt.contains("cat") ||
                            lt.contains("edit") || (normArtist.isNotEmpty() && !lt.contains(normArtist)))
                    if (isDashParodyUpload) return@filter false
                    val textRel = textRelevanceScore(t, normQuery)
                    if (textRel >= if (isPhonkQuery) 12 else 22) return@filter true
                    // v6.3.6 Cross-Script Transliteration Rescue: lagu beraksara Jepang/Korea/Mandarin/Arab/Cyrillic
                    // yang dicari pakai Romaji/Latin (mis. "amu to imu no uta") sudah ditransliterasi oleh YouTube Music!
                    if (isYtmDirect && isCrossScript) return@filter true
                    // Saat pengguna mengetik/menyanyikan kalimat lirik (>= 4 kata), pertahankan 3 hit resmi teratas YTM
                    // agar lagu seperti "blue - yung kai" tidak langsung dibuang sebelum indeks lirik Genius/LRCLIB selesai!
                    val isLyricSentence = normQuery.split(Regex("""\s+""")).count { it.length >= 2 } >= 4
                    isLyricSentence && isYtmDirect && tracks.indexOf(t) in 0..3
                }
                val baseList = if (clean.size >= 4) {
                    clean
                } else {
                    tracks.filter { t ->
                        val lt = t.title.lowercase()
                        val la = t.artistName.lowercase()
                        val isPhonkTrack = isPhonkQuery || MupaTasteClassifier.isPhonkOrOfficialVariantTitle(t.title)
                        queryWantsAlt || isPhonkTrack || UNOFFICIAL_BOOTLEG_KEYWORDS.none { lt.contains(it) || la.contains(it) }
                    }.ifEmpty { tracks }
                }
                // Deduplikasi pintar: gabungkan duplikat identik, NAMUN pertahankan varian EP resmi Phonk/Slowed/Ultra Slowed/Sped Up!
                val deduped = LinkedHashMap<String, Track>(baseList.size)
                for (t in baseList) {
                    val lt = t.title.lowercase()
                    val variantTag = when {
                        lt.contains("ultra slowed") -> "#ultraslowed"
                        lt.contains("super slowed") -> "#superslowed"
                        lt.contains("slowed") -> "#slowed"
                        lt.contains("sped up") -> "#spedup"
                        lt.contains("hardtekk") -> "#hardtekk"
                        lt.contains("movie ver") -> "#moviever"
                        else -> ""
                    }
                    val coreTitle = lt
                        .replace(Regex("""\s*[\(\[][^\)\]]*[\)\]]"""), "")
                        .replace(Regex("""\s*-\s*(?:remastered|single version|album version|radio edit|official|ultra\s+slowed|super\s+slowed|slowed|sped\s+up).*$"""), "")
                        .replace(Regex("""[^\p{L}\p{N}]+"""), "")
                    val coreArtist = SmartQueueFilter.normalizeArtist(t.artistName).replace(" ", "")
                    val dedupeKey = if (coreTitle.isNotEmpty() && coreArtist.isNotEmpty()) "$coreTitle$variantTag|$coreArtist" else t.id
                    val prev = deduped[dedupeKey]
                    if (prev == null) {
                        deduped[dedupeKey] = t
                    } else {
                        val prevIsYt = com.xeno.mupa.streaming.api.VerifiedStreamIdStore.isYouTubeVideoId(prev.id)
                        val curIsStudio = t.id.startsWith("dz_") || t.id.startsWith("it_") || t.id.startsWith("sp_")
                        val prevIsLongerMv = prevIsYt && curIsStudio &&
                            t.durationMs >= 60_000L && prev.durationMs > t.durationMs + 7_000L
                        if (prevIsLongerMv || (prev.artworkUrl.isNullOrBlank() && !t.artworkUrl.isNullOrBlank())) {
                            deduped[dedupeKey] = t
                        }
                    }
                }
                deduped.values.toList()
            }
        }
        return filtered.take(limit)
    }

    fun observeSearchRichProgressive(
        query: String,
        trackLimit: Int = 60,
        maxMode: Boolean = false,
        smartFilter: SearchSmartFilter = SearchSmartFilter.OFFICIAL_CLEAN,
    ): Flow<RichSearchBundle> = channelFlow {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            send(RichSearchBundle("", emptyList(), emptyList(), null, emptyList()))
            return@channelFlow
        }
        val region = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion
        val normKey = "${region.code}|${smartFilter.name}|${if (maxMode) "max" else "std"}|$trackLimit|${trimmed.lowercase()}"
        val cached = richSearchCache.get(normKey)
        if (cached != null) {
            send(cached.value)
            if (!cached.isStale) return@channelFlow
        }

        val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
        val itunes = orderedProviders.filterIsInstance<ItunesCatalogProvider>().firstOrNull()
        val extendedProviders = orderedProviders.filterIsInstance<ExtendedCollectionCatalogProvider>()
        val normQ = SmartQueueFilter.normalizeArtist(trimmed)

        val lock = Any()
        var latestRawTracks: List<Track> = emptyList()
        var lyricMatchedTracks: List<Track> = emptyList()
        var latestArtists: List<Artist> = emptyList()
        var liveAutocomplete: List<String> = emptyList()
        val rawReleases = mutableListOf<CatalogRelease>()
        val rawPublicPlaylists = mutableListOf<RemotePublicPlaylistItem>()
        var fetchedTopArtistId: String? = null

        fun buildSnapshot(): RichSearchBundle {
            val baseFiltered = applySmartFilter(latestRawTracks, trimmed, smartFilter, limit = trackLimit)
            val baseBest = baseFiltered.firstOrNull()
            // v4.0.0 Fix: Bandingkan terhadap skor relevansi teks murni (BUKAN relevanceScore yg ditambah +240 popularitas Deezer!)
            // agar hasil Search Lirik TIDAK PERNAH ter-override/terhapus ketika Deezer/iTunes selesai belakangan!
            val baseBestTextScore = baseBest?.let { textRelevanceScore(it, trimmed.lowercase()) } ?: 0
            val baseBestExact = baseBest != null &&
                SmartQueueFilter.normalizeTitle(baseBest.title) == SmartQueueFilter.normalizeTitle(trimmed)
            val preferLyricPinned = lyricMatchedTracks.isNotEmpty() && !baseBestExact && baseBestTextScore < 185
            val filteredTracks = if (lyricMatchedTracks.isNotEmpty()) {
                val orderedSource = if (preferLyricPinned) {
                    lyricMatchedTracks + baseFiltered
                } else {
                    // Judul persis tetap di #1, tetapi hasil cocok lirik tetap dipertahankan tepat di bawahnya (tidak pernah dibuang!)
                    baseFiltered.take(1) + lyricMatchedTracks + baseFiltered.drop(1)
                }
                val seen = HashSet<String>()
                val merged = ArrayList<Track>(trackLimit)
                for (t in orderedSource) {
                    val key = SmartQueueFilter.canonicalTrackKey(t, preserveOfficialVariants = true)
                    if (seen.add(key) && merged.size < trackLimit) merged += t
                }
                merged
            } else {
                val seen = HashSet<String>()
                val deduped = ArrayList<Track>(baseFiltered.size)
                for (t in baseFiltered) {
                    val key = SmartQueueFilter.canonicalTrackKey(t, preserveOfficialVariants = true)
                    if (seen.add(key)) deduped += t
                }
                deduped
            }
            val rankedArtists = latestArtists.sortedWith(
                compareByDescending<Artist> { artistMatchScore(it.name, normQ) + artistPopularityBonus(it) }
                    .thenByDescending { DeezerCatalogProvider.getArtistFans(it) }
                    .thenByDescending { !it.artworkUrl.isNullOrBlank() },
            )
            val bestArtist = rankedArtists.firstOrNull()
            val bestArtistScore = bestArtist?.let { artistMatchScore(it.name, normQ) } ?: 0
            val bestArtistFans = bestArtist?.let { DeezerCatalogProvider.getArtistFans(it) } ?: 0
            val bestTrack = filteredTracks.firstOrNull()
            val bestTrackScore = bestTrack?.let { relevanceScore(it, trimmed.lowercase()) } ?: 0
            val bestTrackRank = bestTrack?.let { DeezerCatalogProvider.getTrackPopularityRank(it) } ?: 0
            val bestTrackExactTitle = bestTrack != null &&
                bestTrack.title.lowercase().replace(Regex("""[^a-z0-9\s]"""), " ").replace(Regex("""\s+"""), " ").trim() ==
                trimmed.lowercase().replace(Regex("""[^a-z0-9\s]"""), " ").replace(Regex("""\s+"""), " ").trim()

            // Smart Top Result ala Spotify:
            // - Jika potongan lirik cocok kuat (mis. nyanyi/tulis lirik) -> kunci lagu hasil lirik sebagai Top Result!
            // - Jika pengguna mengetik nama artis persis/sangat kuat -> tampilkan Kartu Artis Teratas.
            // - Kecuali jika lagu yang persis sama judulnya jauh lebih viral secara global.
            val viralSongBeatsSmallArtist = bestTrack != null &&
                bestTrackExactTitle &&
                bestTrackRank >= 550_000 &&
                bestArtistFans < 2_000_000
            val showArtistAsTop = !preferLyricPinned &&
                bestArtist != null &&
                bestArtistScore >= 88 &&
                !viralSongBeatsSmallArtist &&
                !(bestTrack != null && bestTrackScore >= 240 && bestArtistScore < 120)
            val topArtist = if (showArtistAsTop) bestArtist else null
            val topTrack = when {
                preferLyricPinned && bestTrack != null -> bestTrack
                !showArtistAsTop && bestTrack != null && bestTrackScore >= 110 -> bestTrack
                else -> null
            }

            // Deteksi koreksi ejaan otomatis ala Spotify (mis. "blue yungkai" -> "blue yung kai", "justin biber" -> "Justin Bieber")
            val corrected: String? = run {
                val cleanTrim = trimmed.lowercase().replace(Regex("""[^a-z0-9\s]"""), " ").replace(Regex("""\s+"""), " ").trim()
                val compactTrim = cleanTrim.replace(" ", "")
                when {
                    topArtist != null -> {
                        val normA = SmartQueueFilter.normalizeArtist(topArtist.name)
                        if (normA != cleanTrim && (normA.replace(" ", "") == compactTrim || editDistanceBounded(normA.replace(" ", ""), compactTrim, 2) <= 2)) {
                            topArtist.name
                        } else null
                    }
                    topTrack != null -> {
                        val cleanT = topTrack.title.substringBefore(" (").substringBefore(" [").trim()
                        val normT = cleanT.lowercase().replace(Regex("""[^a-z0-9\s]"""), " ").replace(Regex("""\s+"""), " ").trim()
                        val normTA = "$normT ${SmartQueueFilter.normalizeArtist(topTrack.artistName)}".trim()
                        when {
                            normT != cleanTrim && normT.isNotBlank() &&
                                (normT.replace(" ", "") == compactTrim || editDistanceBounded(normT.replace(" ", ""), compactTrim, 2) <= 2) -> cleanT
                            normTA != cleanTrim && normTA.isNotBlank() &&
                                (normTA.replace(" ", "") == compactTrim || editDistanceBounded(normTA.replace(" ", ""), compactTrim, 2) <= 2) ->
                                "$cleanT ${topTrack.artistName}".trim()
                            else -> null
                        }
                    }
                    else -> null
                }
            }

            val mergedReleases = mergeReleases(
                rawReleases + deriveReleasesFromTracks(filteredTracks),
                normQ,
                topArtist?.name,
                limit = if (maxMode) 65 else 45,
            )
            val mergedPlaylists = rawPublicPlaylists
                .distinctBy { "${it.title.trim().lowercase()}|${it.creatorName.trim().lowercase()}" }
                .sortedWith(
                    compareByDescending<RemotePublicPlaylistItem> { it.title.lowercase().contains(normQ) }
                        .thenByDescending { !it.artworkUrl.isNullOrBlank() }
                        .thenByDescending { it.trackCount },
                )
                .take(if (maxMode) 28 else 18)

            // Saran presisi tinggi (maks 5): utamakan saran paling benar & paling sering dicari dari YouTube Music native,
            // hanya tambahkan top artist/track bila native suggestions masih sedikit (< 4) agar bersih dan tidak membanjiri layar.
            val suggestions = LinkedHashSet<String>()
            liveAutocomplete.take(5).forEach { suggestions.add(it) }
            if (suggestions.size < 4) {
                rankedArtists.take(1).forEach { a ->
                    if (!a.name.equals(trimmed, ignoreCase = true) && suggestions.none { it.equals(a.name, true) }) {
                        suggestions.add(a.name)
                    }
                }
            }
            if (suggestions.size < 4) {
                filteredTracks.take(2).forEach { t ->
                    val cleanTitle = t.title.substringBefore(" (").substringBefore(" [").trim()
                    val candidate = "$cleanTitle ${t.artistName}".trim()
                    if (cleanTitle.length >= 2 &&
                        !cleanTitle.equals(trimmed, ignoreCase = true) &&
                        suggestions.none { it.equals(candidate, true) }
                    ) {
                        suggestions.add(candidate)
                    }
                }
            }

            return RichSearchBundle(
                query = trimmed,
                tracks = filteredTracks,
                artists = rankedArtists,
                topArtist = topArtist,
                releases = mergedReleases,
                topTrack = topTrack,
                smartSuggestions = suggestions.take(5),
                correctedQuery = corrected,
                isMaxMode = maxMode,
                publicPlaylists = mergedPlaylists,
            )
        }

        coroutineScope {
            // 0. Live autocomplete paralel (~70ms)
            launch(Dispatchers.IO) {
                val sug = withTimeoutOrNull(1_800L) { fetchLiveAutocomplete(trimmed, limit = 5) }.orEmpty()
                if (sug.isNotEmpty()) {
                    val snap = synchronized(lock) {
                        liveAutocomplete = sug
                        buildSnapshot()
                    }
                    if (snap.tracks.isNotEmpty() || snap.artists.isNotEmpty() || snap.smartSuggestions.isNotEmpty()) {
                        send(snap)
                    }
                }
            }

            // 1. Aliran lagu progresif (ambil kandidat lebih banyak agar setelah filter cerdas tetap kaya!)
            val rawFetchLimit = if (maxMode) trackLimit else (trackLimit + 20)
            launch(Dispatchers.IO) {
                searchTracksProgressive(trimmed, limit = rawFetchLimit, maxMode = maxMode).collect { tracks ->
                    val snap = synchronized(lock) {
                        latestRawTracks = tracks
                        buildSnapshot()
                    }
                    if (snap.tracks.isNotEmpty() || snap.artists.isNotEmpty() || snap.releases.isNotEmpty()) {
                        send(snap)
                    }
                }
            }

            // 2. Aliran artis progresif + otomatis muat album resmi bila topArtist cocok kuat
            launch(Dispatchers.IO) {
                observeArtistsProgressive(trimmed, limit = 16).collect { artists ->
                    var topToLoadAlbums: Artist? = null
                    val snap = synchronized(lock) {
                        latestArtists = artists
                        val s = buildSnapshot()
                        val top = s.topArtist
                        if (top != null && top.id != fetchedTopArtistId && deezer != null) {
                            fetchedTopArtistId = top.id
                            topToLoadAlbums = top
                        }
                        s
                    }
                    if (snap.tracks.isNotEmpty() || snap.artists.isNotEmpty() || snap.releases.isNotEmpty()) {
                        send(snap)
                    }
                    val targetArtist = topToLoadAlbums
                    if (targetArtist != null && deezer != null) {
                        launch(Dispatchers.IO) {
                            val albums = withTimeoutOrNull(3_000L) {
                                deezer.getArtistAlbums(targetArtist.id, targetArtist.name, limit = 14)
                                    .getOrDefault(emptyList())
                            }.orEmpty()
                            if (albums.isNotEmpty()) {
                                val updated = synchronized(lock) {
                                    rawReleases.addAll(0, albums)
                                    buildSnapshot()
                                }
                                send(updated)
                            }
                        }
                    }
                }
            }

            // 3. Album Deezer paralel
            if (deezer != null) {
                launch(Dispatchers.IO) {
                    val albums = withTimeoutOrNull(perProviderTimeoutMs) {
                        deezer.searchAlbums(trimmed, limit = 14).getOrDefault(emptyList())
                    }.orEmpty()
                    if (albums.isNotEmpty()) {
                        val snap = synchronized(lock) {
                            rawReleases.addAll(albums)
                            buildSnapshot()
                        }
                        send(snap)
                    }
                }
            }

            // 4. Album iTunes paralel
            if (itunes != null) {
                launch(Dispatchers.IO) {
                    val albums = withTimeoutOrNull(perProviderTimeoutMs) {
                        itunes.searchAlbums(trimmed, limit = 16).getOrDefault(emptyList())
                    }.orEmpty()
                    if (albums.isNotEmpty()) {
                        val snap = synchronized(lock) {
                            rawReleases.addAll(albums)
                            buildSnapshot()
                        }
                        send(snap)
                    }
                }
            }

            // 5. Mupa v3.6.0: Album & EP dari YouTube Music (InnerTube) + Audius secara paralel (kunci katalog Phonk/Montagem/Anime!)
            extendedProviders.forEach { ext ->
                launch(Dispatchers.IO) {
                    val remoteAlbums = withTimeoutOrNull(perProviderTimeoutMs) {
                        ext.searchRemoteAlbums(trimmed, limit = 18).getOrDefault(emptyList())
                    }.orEmpty()
                    if (remoteAlbums.isNotEmpty()) {
                        val mapped = remoteAlbums.map { a ->
                            CatalogRelease(
                                id = a.id,
                                title = a.title,
                                artistName = a.artistName,
                                artworkUrl = a.artworkUrl,
                                releaseType = a.releaseType,
                                releaseYear = a.releaseYear,
                                trackCount = a.trackCount,
                            )
                        }
                        val snap = synchronized(lock) {
                            rawReleases.addAll(mapped)
                            buildSnapshot()
                        }
                        send(snap)
                    }
                }
                // 6. Mupa v3.6.0: Playlist Publik Komunitas (Deezer + YouTube Music + Audius) ala Spotify!
                launch(Dispatchers.IO) {
                    val pls = withTimeoutOrNull(perProviderTimeoutMs) {
                        ext.searchPublicPlaylists(trimmed, limit = 14).getOrDefault(emptyList())
                    }.orEmpty()
                    if (pls.isNotEmpty()) {
                        val snap = synchronized(lock) {
                            rawPublicPlaylists.addAll(pls)
                            buildSnapshot()
                        }
                        send(snap)
                    }
                }
            }

            // 7. Search Intent Router — Ekspansi otomatis Phonk/Montagem/Hardtekk EP & Cari lewat Potongan Lirik (LRCLIB)
            if (MupaTasteClassifier.isPhonkSceneQuery(trimmed)) {
                val subQuery = when {
                    trimmed.contains("montagem", true) -> "montagem slowed ep"
                    trimmed.contains("hardtekk", true) -> "hardtekk phonk"
                    else -> "brazilian phonk montagem"
                }
                extendedProviders.take(2).forEach { ext ->
                    launch(Dispatchers.IO) {
                        val extraAlbums = withTimeoutOrNull(4_000L) {
                            ext.searchRemoteAlbums(subQuery, limit = 12).getOrDefault(emptyList())
                        }.orEmpty()
                        if (extraAlbums.isNotEmpty()) {
                            val mapped = extraAlbums.map { a ->
                                CatalogRelease(
                                    id = a.id,
                                    title = a.title,
                                    artistName = a.artistName,
                                    artworkUrl = a.artworkUrl,
                                    releaseType = a.releaseType,
                                    releaseYear = a.releaseYear,
                                    trackCount = a.trackCount,
                                )
                            }
                            val snap = synchronized(lock) {
                                rawReleases.addAll(mapped)
                                buildSnapshot()
                            }
                            send(snap)
                        }
                    }
                }
            }

            val wordCount = trimmed.split(Regex("""\s+""")).count { it.length >= 2 }
            val looksLikeLyricQuery = wordCount >= 3 || (wordCount >= 2 && trimmed.length >= 12)
            if (looksLikeLyricQuery && suggestHttpClient != null) {
                launch(Dispatchers.IO) {
                    val lyricSeeds = withTimeoutOrNull(3_200L) {
                        resolveTracksFromLyricsSnippet(trimmed)
                    }.orEmpty()
                    val resolvedList = ArrayList<Track>()
                    if (lyricSeeds.isNotEmpty()) {
                        coroutineScope {
                            lyricSeeds.take(3).mapIndexed { idx, seedQuery ->
                                async {
                                    val found = withTimeoutOrNull(3_200L) {
                                        searchTracksMerged(seedQuery, limit = 6).getOrDefault(emptyList())
                                    }.orEmpty()
                                    val clean = applySmartFilter(found, seedQuery, SearchSmartFilter.OFFICIAL_CLEAN, limit = 3)
                                    idx to (clean.ifEmpty { found.take(2) })
                                }
                            }.awaitAll().sortedBy { it.first }.forEach { (_, list) ->
                                resolvedList.addAll(list)
                            }
                        }
                    } else if (wordCount >= 4 && !trimmed.contains("lyrics", ignoreCase = true) && !trimmed.contains("lirik", ignoreCase = true)) {
                        // Fallback YouTube Music lyric index jika Genius & LRCLIB belum punya lagu lokal/baru
                        val ytmProvider = orderedProviders.firstOrNull { it.providerId == "ytm" }
                        val ytmLyricHits = withTimeoutOrNull(3_000L) {
                            ytmProvider?.searchTracks("$trimmed lyrics", limit = 6)?.getOrDefault(emptyList()).orEmpty()
                        }.orEmpty()
                        val cleanYtm = ytmLyricHits.filter { t ->
                            val lt = t.title.lowercase()
                            UNOFFICIAL_BOOTLEG_KEYWORDS.none { lt.contains(it) } &&
                                !SmartQueueFilter.isAlternateVersionTitle(t.title)
                        }.take(3)
                        resolvedList.addAll(cleanYtm)
                    }

                    if (resolvedList.isNotEmpty()) {
                        val dedupedLyricTracks = resolvedList
                            .distinctBy { SmartQueueFilter.canonicalTrackKey(it, preserveOfficialVariants = true) }
                            .take(6)
                        val snap = synchronized(lock) {
                            lyricMatchedTracks = dedupedLyricTracks
                            buildSnapshot()
                        }
                        send(snap)
                    }
                }
            }
        }

        val finalBundle = synchronized(lock) { buildSnapshot() }
        if (finalBundle.tracks.isNotEmpty() || finalBundle.artists.isNotEmpty() || finalBundle.releases.isNotEmpty() || finalBundle.publicPlaylists.isNotEmpty()) {
            richSearchCache.put(normKey, finalBundle)
            send(finalBundle)
        }
    }

    /**
     * Pencarian kaya paralel lintas 4 provider (Deezer + iTunes + YouTube Music + Audius):
     * mengembalikan hingga [trackLimit] lagu (default 60), daftar artis berfoto HD,
     * sorotan Artis Teratas (bila query cocok kuat dengan artis, mis. "jvke"), dan daftar Rilisan/Album.
     */
    suspend fun searchRich(query: String, trackLimit: Int = 60): Result<RichSearchBundle> {
        var latest: RichSearchBundle? = null
        observeSearchRichProgressive(query, trackLimit).collect { latest = it }
        val bundle = latest
        return if (bundle != null && (bundle.tracks.isNotEmpty() || bundle.artists.isNotEmpty() || bundle.releases.isNotEmpty() || query.isBlank())) {
            Result.success(bundle)
        } else {
            Result.failure(com.xeno.mupa.streaming.api.StreamingError.Unavailable("Hasil tidak ditemukan untuk \"${query.trim()}\""))
        }
    }

    /**
     * Memuat profil RESMI & ORI seorang artis (Deezer Official Top + iTunes Official Artist Lookup +
     * Official Albums/EPs/Singles + Artis Serupa) — menyaring cover, karaoke, & re-upload tak resmi!
     */
    suspend fun getArtistProfile(artist: Artist): ArtistProfileBundle = coroutineScope {
        val regionCode = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.code
        val cacheKey = "v2|$regionCode|${artist.id}|${artist.name.lowercase()}"
        val cached = artistProfileCache.get(cacheKey)
        if (cached != null && !cached.isStale) {
            return@coroutineScope cached.value
        }

        val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
        val itunes = orderedProviders.filterIsInstance<ItunesCatalogProvider>().firstOrNull()
        val initialDeezerFans = DeezerCatalogProvider.getArtistFans(artist)

        val dzArtistLookupJob = if (initialDeezerFans <= 0 && deezer != null && artist.name.isNotBlank()) {
            async(Dispatchers.IO) {
                withTimeoutOrNull(3_500L) {
                    deezer.searchArtists(artist.name, limit = 8).getOrDefault(emptyList())
                }.orEmpty()
            }
        } else {
            null
        }
        val dzTopJob = async(Dispatchers.IO) {
            withTimeoutOrNull(perProviderTimeoutMs) {
                deezer?.getArtistTopTracks(artist.id, artist.name)?.getOrDefault(emptyList())
            }.orEmpty()
        }
        val itOfficialSongsJob = async(Dispatchers.IO) {
            withTimeoutOrNull(perProviderTimeoutMs) {
                itunes?.getOfficialArtistSongs(artist.id, artist.name, limit = 40)?.getOrDefault(emptyList())
            }.orEmpty()
        }
        val dzAlbumsJob = async(Dispatchers.IO) {
            withTimeoutOrNull(perProviderTimeoutMs) {
                deezer?.getArtistAlbums(artist.id, artist.name, limit = 24)?.getOrDefault(emptyList())
            }.orEmpty()
        }
        val itOfficialAlbumsJob = async(Dispatchers.IO) {
            withTimeoutOrNull(perProviderTimeoutMs) {
                itunes?.getOfficialArtistAlbums(artist.id, artist.name, limit = 20)?.getOrDefault(emptyList())
            }.orEmpty()
        }
        val relatedJob = async(Dispatchers.IO) {
            withTimeoutOrNull(3_500L) {
                deezer?.getRelatedArtists(artist.id, artist.name, limit = 10)?.getOrDefault(emptyList())
            }.orEmpty()
        }
        val overviewJob = async(Dispatchers.IO) {
            withTimeoutOrNull(3_500L) {
                orderedProviders.firstNotNullOfOrNull { provider ->
                    runCatching { provider.getArtistOverview(artist.id, artist.name) }.getOrNull()
                }
            }
        }

        val normArtist = SmartQueueFilter.normalizeArtist(artist.name)
        val officialSongs = (dzTopJob.await() + itOfficialSongsJob.await())
            .filter { isAuthenticArtistTrack(it, artist.name) }

        // Hanya jatuh ke pencarian umum bila kedua API resmi (Deezer & iTunes) mengembalikan < 5 lagu
        val finalCandidateSongs = if (officialSongs.size >= 5) {
            officialSongs
        } else {
            val extra = searchTracksMerged(artist.name, limit = 25).getOrDefault(emptyList())
                .filter { isAuthenticArtistTrack(it, artist.name) }
            officialSongs + extra
        }

        val mergedMap = LinkedHashMap<String, Track>()
        for (track in finalCandidateSongs) {
            val key = SmartQueueFilter.normalizedTrackKey(track)
            val existing = mergedMap[key]
            mergedMap[key] = if (existing == null) track else pickRicherTrack(existing, track)
        }
        val topTracks = mergedMap.values
            .sortedWith(
                compareByDescending<Track> {
                    val a = SmartQueueFilter.normalizeArtist(it.artistName)
                    when {
                        a == normArtist -> 2 // Lagu utama/solo sang artis di puncak
                        a.startsWith(normArtist) -> 1
                        else -> 0 // Kolaborasi / featuring
                    }
                }
                    .thenByDescending { !SmartQueueFilter.isAlternateVersionTitle(it.title) }
                    .thenByDescending { DeezerCatalogProvider.getTrackPopularityRank(it) }
                    .thenByDescending { !it.artworkUrl.isNullOrBlank() },
            )
            .take(40)

        val officialReleases = (dzAlbumsJob.await() + itOfficialAlbumsJob.await())
            .filter { rel -> isAuthenticArtistRelease(rel, artist.name) }
        val derived = deriveReleasesFromTracks(topTracks)
            .filter { rel -> isAuthenticArtistRelease(rel, artist.name) }
        val releases = mergeReleases(
            officialReleases + derived,
            normQuery = normArtist,
            focusArtistName = artist.name,
            limit = 28,
        )

        val overview = overviewJob.await()
        val deezerFans = if (initialDeezerFans > 0) {
            initialDeezerFans
        } else {
            val dzCandidates = dzArtistLookupJob?.await().orEmpty()
            val matchedDzArtist = dzCandidates
                .filter { candidate ->
                    val normCand = SmartQueueFilter.normalizeArtist(candidate.name)
                    normCand == normArtist ||
                        normCand.startsWith(normArtist) ||
                        normArtist.startsWith(normCand)
                }
                .maxWithOrNull(
                    compareBy<Artist> { SmartQueueFilter.normalizeArtist(it.name) == normArtist }
                        .thenBy { DeezerCatalogProvider.getArtistFans(it) },
                )
            maxOf(
                DeezerCatalogProvider.getArtistFans(artist),
                matchedDzArtist?.let { DeezerCatalogProvider.getArtistFans(it) } ?: 0,
            )
        }
        val bundle = ArtistProfileBundle(
            artist = artist,
            topTracks = topTracks,
            releases = releases,
            relatedArtists = relatedJob.await().filter { !it.name.equals(artist.name, ignoreCase = true) },
            monthlyListenerCount = overview?.monthlyListenersText,
            subscriberCountText = overview?.subscriberCountText,
            deezerFanCount = deezerFans,
            biography = overview?.biography,
            bannerArtworkUrl = overview?.bannerUrl,
        )
        if (topTracks.isNotEmpty() || releases.isNotEmpty()) {
            artistProfileCache.put(cacheKey, bundle)
        }
        bundle
    }

    /**
     * Radio berbasis artis & artis serupa (Deezer Official Top + Related Artists) agar saat memutar
     * lagu tertentu dari Pencarian (mis. K-Pop "Super Shy - NewJeans"), antrean tetap konsisten
     * di genre/skena lagu tersebut dan tidak melenceng ke artis onboarding/pop lokal acak.
     */
    suspend fun getSeedRelatedRadioTracks(
        seedTrack: Track,
        limit: Int = 18,
    ): List<Track> = coroutineScope {
        val primaryArtist = seedTrack.artistName
            .split(Regex("""(?i)\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|×|x)\s*"""))
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("Artis Tidak Diketahui", ignoreCase = true) }
            ?: return@coroutineScope emptyList()

        val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
            ?: return@coroutineScope emptyList()

        val seedArtistTracksJob = async(Dispatchers.IO) {
            withTimeoutOrNull(3_500L) {
                deezer.getArtistTopTracks(artistId = "", artistName = primaryArtist).getOrDefault(emptyList())
            }.orEmpty()
        }
        val relatedArtistsJob = async(Dispatchers.IO) {
            withTimeoutOrNull(3_500L) {
                deezer.getRelatedArtists(artistId = "", artistName = primaryArtist, limit = 6).getOrDefault(emptyList())
            }.orEmpty()
        }

        val seedTop = seedArtistTracksJob.await()
            .filter { !SmartQueueFilter.isAlternateVersionTitle(it.title) }
            .take(8)
        val relatedArtists = relatedArtistsJob.await()
            .filter { !it.name.equals(primaryArtist, ignoreCase = true) }
            .take(5)

        val relatedBuckets: List<List<Track>> = relatedArtists.map { rel ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(3_200L) {
                    deezer.getArtistTopTracks(artistId = rel.id, artistName = rel.name)
                        .getOrDefault(emptyList())
                        .filter { !SmartQueueFilter.isAlternateVersionTitle(it.title) }
                        .take(4)
                }.orEmpty()
            }
        }.awaitAll().filter { it.isNotEmpty() }

        // Interleave round-robin: campurkan lagu artis terkait (mis. LE SSERAFIM, ILLIT, IVE, aespa) + lagu artis seed (NewJeans)
        val buckets = mutableListOf<ArrayDeque<Track>>()
        if (relatedBuckets.isNotEmpty()) {
            relatedBuckets.forEachIndexed { idx, list ->
                buckets.add(ArrayDeque(list))
                if (idx == 0 && seedTop.isNotEmpty()) {
                    buckets.add(ArrayDeque(seedTop))
                }
            }
        } else if (seedTop.isNotEmpty()) {
            buckets.add(ArrayDeque(seedTop))
        }

        val out = ArrayList<Track>(limit)
        val seenKeys = HashSet<String>()
        seenKeys.add(SmartQueueFilter.normalizedTrackKey(seedTrack))

        var progressed = true
        while (out.size < limit && progressed) {
            progressed = false
            for (q in buckets) {
                while (q.isNotEmpty()) {
                    val cand = q.removeFirst()
                    val key = SmartQueueFilter.normalizedTrackKey(cand)
                    if (seenKeys.add(key)) {
                        out.add(cand)
                        progressed = true
                        break
                    }
                }
                if (out.size >= limit) break
            }
        }
        out
    }

    /**
     * Filter ketat keaslian lagu artis:
     * - Nama artis pada track HARUS benar-benar mencantumkan sang artis (bukan uploader acak).
     * - Menolak karaoke, tribute, type beat, cover tak resmi, ringtone, 8D audio.
     */
    private fun isAuthenticArtistTrack(track: Track, targetArtistName: String): Boolean {
        val normTarget = SmartQueueFilter.normalizeArtist(targetArtistName)
        if (normTarget.isEmpty()) return true
        val normTrackArtist = SmartQueueFilter.normalizeArtist(track.artistName)
        if (normTrackArtist.isEmpty()) return false

        // Pecah kolaborasi ("JVKE & Forrest Frank", "Jimin, JVKE", "Artist feat. JVKE")
        val artistParts = track.artistName
            .lowercase()
            .split(Regex("""\s*(?:,|&|feat\.?|ft\.?|x|with|and|\+)\s*"""))
            .map { SmartQueueFilter.normalizeArtist(it) }
            .filter { it.isNotEmpty() }

        val artistMatches = normTrackArtist == normTarget ||
            artistParts.any { it == normTarget || (normTarget.length >= 4 && it.contains(normTarget)) }
        if (!artistMatches) return false

        val lowerTitle = track.title.lowercase()
        val lowerArtist = track.artistName.lowercase()
        if (UNOFFICIAL_BOOTLEG_KEYWORDS.any { lowerTitle.contains(it) || lowerArtist.contains(it) }) {
            return false
        }
        return true
    }

    private fun isAuthenticArtistRelease(release: CatalogRelease, targetArtistName: String): Boolean {
        val normTarget = SmartQueueFilter.normalizeArtist(targetArtistName)
        if (normTarget.isEmpty()) return true
        val normRelArtist = SmartQueueFilter.normalizeArtist(release.artistName)
        val matches = normRelArtist == normTarget ||
            normRelArtist.contains(normTarget) ||
            (normRelArtist.length >= 4 && normTarget.contains(normRelArtist))
        if (!matches) return false
        val lowerTitle = release.title.lowercase()
        return UNOFFICIAL_BOOTLEG_KEYWORDS.none { lowerTitle.contains(it) }
    }

    /**
     * Memuat daftar lagu lengkap untuk sebuah Rilisan/Album/EP/Single dengan cache memori.
     */
    suspend fun getReleaseTracks(release: CatalogRelease): List<Track> = coroutineScope {
        val cached = releaseTracksCache.get(release.id)
        if (cached != null && !cached.isStale) {
            return@coroutineScope cached.value
        }

        val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
        val itunes = orderedProviders.filterIsInstance<ItunesCatalogProvider>().firstOrNull()
        val extended = orderedProviders.filterIsInstance<ExtendedCollectionCatalogProvider>()

        val direct = when {
            release.id.startsWith("dz_album_") && deezer != null -> {
                withTimeoutOrNull(perProviderTimeoutMs) {
                    deezer.getAlbumTracks(release.id, release.title, release.artworkUrl).getOrNull()
                }.orEmpty()
            }
            release.id.startsWith("it_album_") && itunes != null -> {
                withTimeoutOrNull(perProviderTimeoutMs) {
                    itunes.getAlbumTracks(release.id).getOrNull()
                }.orEmpty()
            }
            release.id.startsWith("yt_album_") || release.id.startsWith("au_album_") -> {
                val targetPrefix = if (release.id.startsWith("yt_album_")) "innertube" else "audius"
                val provider = orderedProviders.firstOrNull { it.providerId == targetPrefix } as? ExtendedCollectionCatalogProvider
                    ?: extended.firstOrNull()
                withTimeoutOrNull(perProviderTimeoutMs) {
                    provider?.getRemoteAlbumTracks(release.id, release.title, release.artworkUrl)?.getOrNull()
                }.orEmpty()
            }
            release.id.startsWith("dz_pl_") || release.id.startsWith("yt_pl_") || release.id.startsWith("au_pl_") -> {
                getPublicPlaylistTracks(
                    RemotePublicPlaylistItem(
                        id = release.id,
                        title = release.title,
                        creatorName = release.artistName,
                        artworkUrl = release.artworkUrl,
                        trackCount = release.trackCount,
                    ),
                )
            }
            else -> emptyList()
        }
        val resolved = when {
            direct.isNotEmpty() -> direct
            release.cachedTracks.isNotEmpty() -> release.cachedTracks
            else -> searchTracksMerged("${release.artistName} ${release.title}", limit = 25).getOrDefault(emptyList())
        }
        if (resolved.isNotEmpty()) {
            releaseTracksCache.put(release.id, resolved)
        }
        resolved
    }

    /**
     * Mupa v3.6.0: Memuat daftar lagu lengkap untuk Playlist Publik Komunitas (Deezer / YouTube Music / Audius).
     */
    suspend fun getPublicPlaylistTracks(playlist: RemotePublicPlaylistItem): List<Track> = coroutineScope {
        val cached = playlistTracksCache.get(playlist.id)
        if (cached != null && !cached.isStale) {
            return@coroutineScope cached.value
        }
        val targetProviderId = when {
            playlist.id.startsWith("dz_pl_") -> DeezerCatalogProvider.PROVIDER_ID
            playlist.id.startsWith("yt_pl_") -> "innertube"
            playlist.id.startsWith("au_pl_") -> "audius"
            else -> playlist.providerId
        }
        val provider = orderedProviders.firstOrNull { it.providerId == targetProviderId } as? ExtendedCollectionCatalogProvider
        val tracks = withTimeoutOrNull(perProviderTimeoutMs + 1_500L) {
            provider?.getPublicPlaylistTracks(playlist.id)?.getOrNull()
        }.orEmpty()
        val resolved = tracks.ifEmpty {
            searchTracksMerged(playlist.title, limit = 25).getOrDefault(emptyList())
        }
        if (resolved.isNotEmpty()) {
            playlistTracksCache.put(playlist.id, resolved)
        }
        resolved
    }

    private fun parseGoogleSuggestArray(raw: String): List<String> = runCatching {
        val arr = lyricJson.parseToJsonElement(raw).jsonArray
        val suggestionsEl = arr.getOrNull(1)?.jsonArray ?: return@runCatching emptyList()
        suggestionsEl.mapNotNull { it.jsonPrimitive.content.trim().takeIf { s -> s.isNotEmpty() } }
    }.getOrDefault(emptyList())

    private val lyricJson = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Search Engine 2.5 (Spotify-grade Lyric Search):
     * Mencocokkan potongan lirik apapun (ketik atau nyanyi) lewat 2 indeks lirik gratis tanpa API key secara paralel:
     * 1. Genius Multi-Search (`/api/search/multi`, seksi `lyric` & `song` — indeks lirik terbesar di dunia)
     * 2. LRCLIB Public Search (`/api/search`, diverifikasi kecocokan teks terhadap `plainLyrics`/`syncedLyrics`)
     */
    private suspend fun resolveTracksFromLyricsSnippet(snippet: String): List<String> = withContext(Dispatchers.IO) {
        val client = suggestHttpClient ?: return@withContext emptyList()
        val cleanSnippet = snippet
            .replace(Regex("""[^\p{L}\p{N}\s']"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleanSnippet.length < 6) return@withContext emptyList()
        val encoded = java.net.URLEncoder.encode(cleanSnippet, "UTF-8")

        coroutineScope {
            val geniusDeferred = async {
                runSuspendCatching {
                    val req = Request.Builder()
                        .url("https://genius.com/api/search/multi?per_page=5&q=$encoded")
                        .header("Accept", "application/json")
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                        .get()
                        .build()
                    client.newCall(req).awaitResponse().use { resp ->
                        if (!resp.isSuccessful) return@runSuspendCatching emptyList()
                        val body = resp.body?.string().orEmpty()
                        val root = lyricJson.parseToJsonElement(body).jsonObject
                        val sections = root["response"]?.jsonObject?.get("sections")?.jsonArray
                            ?: return@runSuspendCatching emptyList()
                        val lyricHits = ArrayList<String>()
                        val songHits = ArrayList<String>()
                        for (secEl in sections) {
                            val sec = secEl.jsonObject
                            val type = sec["type"]?.jsonPrimitive?.content.orEmpty()
                            if (type != "lyric" && type != "song") continue
                            val hits = sec["hits"]?.jsonArray ?: continue
                            for (hitEl in hits) {
                                val res = hitEl.jsonObject["result"]?.jsonObject ?: continue
                                val title = res["title"]?.jsonPrimitive?.content?.trim().orEmpty()
                                val artist = res["artist_names"]?.jsonPrimitive?.content?.trim()
                                    ?: res["primary_artist"]?.jsonObject?.get("name")?.jsonPrimitive?.content?.trim().orEmpty()
                                if (title.isNotBlank() && artist.isNotBlank()) {
                                    val pair = "$title $artist"
                                    if (type == "lyric") lyricHits += pair else songHits += pair
                                }
                            }
                        }
                        // Prioritaskan kecocokan langsung di badan lirik (`type == "lyric"`) terlebih dahulu!
                        (lyricHits + songHits).distinct().take(4)
                    }
                }.getOrDefault(emptyList())
            }

            val lrclibDeferred = async {
                runSuspendCatching {
                    val req = Request.Builder()
                        .url("https://lrclib.net/api/search?q=$encoded")
                        .header("Accept", "application/json")
                        .header("User-Agent", "Mupa/3.8 (Android)")
                        .get()
                        .build()
                    client.newCall(req).awaitResponse().use { resp ->
                        if (!resp.isSuccessful) return@runSuspendCatching emptyList()
                        val body = resp.body?.string().orEmpty()
                        val arr = lyricJson.parseToJsonElement(body).jsonArray
                        val snippetWords = cleanSnippet.lowercase().split(' ').filter { it.length >= 3 }.toSet()
                        val scored = ArrayList<Pair<Int, String>>()
                        for (i in 0 until minOf(arr.size, 8)) {
                            val item = arr[i].jsonObject
                            val title = item["trackName"]?.jsonPrimitive?.content?.trim().orEmpty()
                            val artist = item["artistName"]?.jsonPrimitive?.content?.trim().orEmpty()
                            if (title.isBlank() || artist.isBlank()) continue
                            val lyricsBody = (
                                item["plainLyrics"]?.jsonPrimitive?.content.orEmpty() + " " +
                                    item["syncedLyrics"]?.jsonPrimitive?.content.orEmpty()
                                ).lowercase()
                            val exactPhrase = lyricsBody.contains(cleanSnippet.lowercase())
                            val wordHits = if (snippetWords.isEmpty()) 0 else snippetWords.count { it in lyricsBody }
                            val score = (if (exactPhrase) 100 else 0) + wordHits * 15
                            if (score >= 30 || i == 0) {
                                scored += score to "$title $artist"
                            }
                        }
                        scored.sortedByDescending { it.first }.map { it.second }.distinct().take(3)
                    }
                }.getOrDefault(emptyList())
            }

            val genius = geniusDeferred.await()
            val lrclib = lrclibDeferred.await()
            (genius + lrclib).distinctBy { it.lowercase() }.take(4)
        }
    }

    private fun artistMatchScore(artistName: String, normQuery: String): Int {
        if (normQuery.isBlank()) return 0
        val normArtist = SmartQueueFilter.normalizeArtist(artistName)
        val compactArtist = normArtist.replace(" ", "")
        val compactQuery = normQuery.replace(" ", "")
        return when {
            normArtist == normQuery || (compactQuery.length >= 3 && compactArtist == compactQuery) -> 120
            normArtist.startsWith(normQuery) && normQuery.length >= 2 -> 95
            compactArtist.startsWith(compactQuery) && compactQuery.length >= 3 -> 92
            normQuery.startsWith(normArtist) && normArtist.length >= 3 -> 85
            normArtist.contains(normQuery) && normQuery.length >= 3 -> 70
            compactQuery.length >= 4 && editDistanceBounded(compactArtist, compactQuery, maxDist = 2) <= 2 -> 88
            else -> 0
        }
    }

    /** Jarak Levenshtein terbatas (cepat O(n*k)) untuk toleransi salah ketik ala Smart Search Spotify. */
    private fun editDistanceBounded(a: String, b: String, maxDist: Int = 2): Int {
        if (kotlin.math.abs(a.length - b.length) > maxDist) return maxDist + 1
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                val v = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                curr[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > maxDist) return maxDist + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun deriveReleasesFromTracks(tracks: List<Track>): List<CatalogRelease> =
        tracks
            .filter { !it.albumTitle.isNullOrBlank() }
            .groupBy { "${it.albumTitle!!.trim().lowercase()}|${SmartQueueFilter.normalizeArtist(it.artistName)}" }
            .values
            .mapNotNull { group ->
                val first = group.firstOrNull() ?: return@mapNotNull null
                val title = first.albumTitle?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                CatalogRelease(
                    id = "trk_album_${title.lowercase().hashCode()}_${first.artistName.lowercase().hashCode()}",
                    title = title,
                    artistName = first.artistName,
                    artworkUrl = group.firstNotNullOfOrNull { it.artworkUrl },
                    releaseType = if (group.size <= 1) "Single" else "Album",
                    trackCount = group.size,
                    cachedTracks = group,
                )
            }

    private fun mergeReleases(
        incoming: List<CatalogRelease>,
        normQuery: String,
        focusArtistName: String?,
        limit: Int,
    ): List<CatalogRelease> {
        val map = LinkedHashMap<String, CatalogRelease>()
        for (rel in incoming) {
            val key = "${rel.title.trim().lowercase()}|${SmartQueueFilter.normalizeArtist(rel.artistName)}"
            val existing = map[key]
            if (existing == null) {
                map[key] = rel
            } else {
                // Utamakan rilisan ber-ID resmi Deezer/iTunes/YouTube Music/Audius yang punya tracklist lengkap & tahun rilis
                val existingOfficial = existing.id.startsWith("dz_album_") || existing.id.startsWith("it_album_") || existing.id.startsWith("yt_album_") || existing.id.startsWith("au_album_")
                val incomingOfficial = rel.id.startsWith("dz_album_") || rel.id.startsWith("it_album_") || rel.id.startsWith("yt_album_") || rel.id.startsWith("au_album_")
                val base = if (incomingOfficial && !existingOfficial) rel else existing
                val other = if (base === existing) rel else existing
                map[key] = base.copy(
                    artworkUrl = base.artworkUrl?.takeIf { it.isNotBlank() } ?: other.artworkUrl,
                    releaseYear = base.releaseYear ?: other.releaseYear,
                    trackCount = maxOf(base.trackCount, other.trackCount),
                    cachedTracks = if (base.cachedTracks.isNotEmpty()) base.cachedTracks else other.cachedTracks,
                )
            }
        }
        val focusNorm = focusArtistName?.let { SmartQueueFilter.normalizeArtist(it) }.orEmpty()
        return map.values
            .sortedWith(
                compareByDescending<CatalogRelease> { rel ->
                    var score = 0
                    val relArtist = SmartQueueFilter.normalizeArtist(rel.artistName)
                    val relTitle = rel.title.lowercase()
                    if (focusNorm.isNotEmpty() && (relArtist == focusNorm || relArtist.contains(focusNorm))) score += 100
                    if (relTitle == normQuery) score += 90
                    else if (relTitle.contains(normQuery)) score += 50
                    if (relArtist.contains(normQuery)) score += 45
                    if (rel.releaseType == "Album") score += 15
                    else if (rel.releaseType == "EP") score += 10
                    score
                }
                    .thenByDescending { it.releaseYear ?: "0000" }
                    .thenByDescending { !it.artworkUrl.isNullOrBlank() },
            )
            .take(limit)
    }

    private fun mergeTracks(
        target: LinkedHashMap<String, Track>,
        incoming: List<Track>,
        normQuery: String,
        limit: Int,
        providerId: String? = null,
        signals: MutableMap<String, TrackConsensusSignal>? = null,
    ): List<Track> {
        val isOfficialProvider = providerId != null && providerId != "audius"
        incoming.forEachIndexed { idx, track ->
            val key = SmartQueueFilter.canonicalTrackKey(track, preserveOfficialVariants = true)
            if (signals != null && isOfficialProvider) {
                val sig = signals.getOrPut(key) { TrackConsensusSignal() }
                sig.officialProviders.add(providerId!!)
                if (idx < sig.bestOfficialPos) sig.bestOfficialPos = idx
                recordConsensus(normQuery, key, sig)
            }
            val existing = target[key]
            if (existing == null) {
                target[key] = track
            } else {
                // v4.1.0 ID-Preservation: bila salah satu entri adalah videoId YouTube 11-char dan pasangannya
                // berasal dari Deezer/iTunes/Audius, simpan mapping terverifikasi ke VerifiedStreamIdStore
                // agar tap Play berlangsung 0ms re-search & 0% salah lagu!
                val exIsYt = com.xeno.mupa.streaming.api.VerifiedStreamIdStore.isYouTubeVideoId(existing.id)
                val trIsYt = com.xeno.mupa.streaming.api.VerifiedStreamIdStore.isYouTubeVideoId(track.id)
                if (exIsYt && !trIsYt) {
                    CrossProviderTrackMatcher.cacheVerifiedMapping(track.id, existing.id)
                } else if (trIsYt && !exIsYt) {
                    CrossProviderTrackMatcher.cacheVerifiedMapping(existing.id, track.id)
                }
                // Utamakan entri resmi ber-artwork HD, durasi valid, dan ID stream langsung
                target[key] = pickRicherTrack(existing, track)
            }
        }
        return sortTracksByRelevance(target.values, normQuery, limit, signals)
    }

    private fun sortTracksByRelevance(
        values: Collection<Track>,
        normQuery: String,
        limit: Int,
        signals: Map<String, TrackConsensusSignal>? = null,
    ): List<Track> = values
        .sortedWith(
            compareByDescending<Track> { relevanceScore(it, normQuery, signals) }
                .thenByDescending { DeezerCatalogProvider.getTrackPopularityRank(it) }
                .thenByDescending { !it.artworkUrl.isNullOrBlank() }
                .thenByDescending { it.durationMs > 0L },
        )
        .take(limit)

    private fun pickRicherTrack(a: Track, b: Track): Track {
        val aIsOfficial = !a.id.startsWith("au_")
        val bIsOfficial = !b.id.startsWith("au_")
        val aIsDirect = aIsOfficial && !a.id.startsWith("dz_") && !a.id.startsWith("it_")
        val bIsDirect = bIsOfficial && !b.id.startsWith("dz_") && !b.id.startsWith("it_")
        val base = when {
            bIsOfficial && !aIsOfficial -> b
            aIsOfficial && !bIsOfficial -> a
            bIsDirect && !aIsDirect -> b
            else -> a
        }
        val other = if (base === a) b else a
        return base.copy(
            artworkUrl = base.artworkUrl?.takeIf { it.isNotBlank() } ?: other.artworkUrl,
            albumTitle = base.albumTitle?.takeIf { it.isNotBlank() } ?: other.albumTitle,
            durationMs = if (base.durationMs > 0L) base.durationMs else other.durationMs,
        )
    }

    private data class TextMatchMetrics(
        val textScore: Int,
        val tokenCoverage: Float,
        val isExactMatch: Boolean,
    )

    /**
     * v4.1.0 Niche-First & Unicode-Safe Text Relevance:
     * - Mendukung penuh aksara Latin + CJK/Hangul/Arab/Thai (`\p{L}\p{N}`).
     * - Memberi tier tinggi untuk kecocokan persis & 100% cakupan token agar lagu random/indie
     *   yang benar-benar dicari SELALU tampil di posisi teratas, tidak pernah kalah oleh lagu viral partial-match!
     */
    internal fun textRelevanceScore(track: Track, normQuery: String): Int =
        computeTextMatchMetrics(track, normQuery).textScore

    private fun computeTextMatchMetrics(track: Track, normQuery: String): TextMatchMetrics {
        if (normQuery.isBlank()) return TextMatchMetrics(0, 0f, false)
        // Normalisasi singkatan angka pengulangan bahasa Indonesia (mis. "hati2" -> "hati hati")
        val expandedQuery = normQuery.replace(Regex("""([a-z]{2,})2\b""")) { m ->
            val w = m.groupValues[1]
            "$w $w"
        }
        val cleanQuery = expandedQuery
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleanQuery.isEmpty()) return TextMatchMetrics(0, 0f, false)

        val rawTitle = track.title.lowercase()
        val cleanTitle = rawTitle
            .replace(Regex("""\s*[\(\[](feat\.?|ft\.?)[^\)\]]*[\)\]]"""), "")
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val cleanArtist = track.artistName.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val titleArtist = "$cleanTitle $cleanArtist".trim()
        val artistTitle = "$cleanArtist $cleanTitle".trim()
        val compactQuery = cleanQuery.replace(" ", "")
        val compactTitle = cleanTitle.replace(" ", "")
        val compactArtist = cleanArtist.replace(" ", "")
        val compactTitleArtist = compactTitle + compactArtist
        val compactArtistTitle = compactArtist + compactTitle

        var score = 0
        var isExactMatch = false

        // 1. Cocok persis gabungan Judul + Artis maupun variasi tanpa spasi ("blue yungkai" <-> "blue" + "yung kai", "supershy" <-> "super shy")
        when {
            titleArtist == cleanQuery || artistTitle == cleanQuery ||
                (compactQuery.length >= 4 && (compactTitleArtist == compactQuery || compactArtistTitle == compactQuery)) -> {
                score += 420
                isExactMatch = true
            }
            cleanTitle == cleanQuery || (compactQuery.length >= 2 && compactTitle == compactQuery) -> {
                score += 340
                isExactMatch = true
            }
            cleanArtist == cleanQuery || (compactQuery.length >= 2 && compactArtist == compactQuery) -> {
                score += 180
                isExactMatch = true
            }
            cleanTitle.startsWith(cleanQuery) || (compactQuery.length >= 3 && compactTitle.startsWith(compactQuery)) ->
                score += 130
            cleanTitle.contains(cleanQuery) || (compactQuery.length >= 3 && compactTitle.contains(compactQuery)) ->
                score += 80
            cleanArtist.contains(cleanQuery) || (compactQuery.length >= 3 && compactArtist.contains(compactQuery)) ->
                score += 60
        }

        // 2. Pencocokan token cerdas lintas-spasi + gabungkan inisial bertitik ("e t" -> "et") di KEDUA sisi (query & track)
        fun mergeAcronyms(tokens: List<String>): List<String> = buildList {
            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok.length == 1 && tok[0].isLetter() && tok[0].code <= 0x2E7F) {
                    val sb = StringBuilder(tok)
                    var j = i + 1
                    while (j < tokens.size && tokens[j].length == 1 && tokens[j][0].isLetter() && tokens[j][0].code <= 0x2E7F) {
                        sb.append(tokens[j])
                        j++
                    }
                    if (sb.length >= 2) add(sb.toString())
                    i = j
                } else {
                    if (tok.length >= 2 || tok.any { c -> c.code > 0x2E7F }) add(tok)
                    i++
                }
            }
        }
        val queryTokens = mergeAcronyms(cleanQuery.split(' ').filter { it.isNotEmpty() }).distinct()
        var tokenCoverage = if (isExactMatch) 1.0f else 0f
        if (queryTokens.isNotEmpty()) {
            val rawTitleTokens = cleanTitle.split(' ').filter { it.isNotEmpty() }
            val rawArtistTokens = cleanArtist.split(' ').filter { it.isNotEmpty() }
            val titleTokens = (rawTitleTokens + mergeAcronyms(rawTitleTokens)).toSet()
            val artistTokens = (rawArtistTokens + mergeAcronyms(rawArtistTokens)).toSet()
            val combinedTokens = titleTokens + artistTokens

            fun matchesTokenSet(qTok: String, tokens: Set<String>, full: String, compactFull: String): Boolean {
                if (qTok in tokens || full.contains(qTok)) return true
                if (qTok.length >= 2 && tokens.any { it.startsWith(qTok) }) return true
                if (qTok.length >= 4 && compactFull.contains(qTok)) return true
                if (qTok.length >= 4) {
                    val maxD = if (qTok.length >= 6) 2 else 1
                    if (tokens.any { tok -> tok.length >= 3 && editDistanceBounded(qTok, tok, maxD) <= maxD }) {
                        return true
                    }
                    if (kotlin.math.abs(compactFull.length - qTok.length) <= maxD &&
                        editDistanceBounded(qTok, compactFull, maxD) <= maxD
                    ) {
                        return true
                    }
                }
                return false
            }

            // Bonus inisial/singkatan judul multi-kata (mis. "hhdj" -> "Hati-Hati di Jalan", "wmu" -> "Wake Me Up")
            if (compactQuery.length in 3..6 && !cleanQuery.contains(' ')) {
                val titleInitials = cleanTitle.split(' ').filter { it.isNotEmpty() }.map { it[0] }.joinToString("")
                if (titleInitials == compactQuery || titleInitials.startsWith(compactQuery)) {
                    score += 140
                }
            }

            val exactTitleHits = queryTokens.count { matchesTokenSet(it, titleTokens, cleanTitle, compactTitle) }
            val exactArtistHits = queryTokens.count { matchesTokenSet(it, artistTokens, cleanArtist, compactArtist) }
            val coveredTokens = queryTokens.count {
                matchesTokenSet(it, combinedTokens, titleArtist, compactTitleArtist)
            }
            tokenCoverage = (coveredTokens.toFloat() / queryTokens.size.toFloat()).coerceIn(0f, 1f)

            score += (coveredTokens * 100) / queryTokens.size
            // Tier penuh (100% semua token query cocok): mengunci lagu niche/random di atas lagu viral partial-match!
            if (coveredTokens == queryTokens.size) {
                score += 150
            }
            if (exactTitleHits > 0 && exactArtistHits > 0) {
                score += 95
                if (coveredTokens == queryTokens.size) score += 75
            } else if (exactTitleHits == queryTokens.size) {
                score += 75
            } else if (exactArtistHits == queryTokens.size) {
                score += 45
            }
        }

        // Bonus judul orisinal bersih (tanpa tanda kurung tambahan seperti "(with ...)" / "(demo)") bila cocok persis
        if ((cleanTitle == cleanQuery || compactTitleArtist == compactQuery || compactArtistTitle == compactQuery) &&
            !rawTitle.contains('(') && !rawTitle.contains('[')
        ) {
            score += 24
        }

        // 3. Prioritas katalog resmi (Deezer / iTunes / YouTube Music); kurangi penalti Audius saat 100% cocok (lagu indie unik!)
        if (track.id.startsWith("au_")) {
            score -= if (tokenCoverage >= 0.99f) 15 else 45
            if (rawTitle.contains(" - ")) score -= 50
        } else {
            score += 25
        }

        // 4. Penalti versi alternatif/parodi/cover/re-upload bila pengguna TIDAK mengetik kata tersebut
        val isPhonkOrVariant = MupaTasteClassifier.isPhonkSceneQuery(cleanQuery) ||
            MupaTasteClassifier.isPhonkOrOfficialVariantTitle(track.title)
        val queryWantsAlt = isPhonkOrVariant || ALT_QUERY_HINTS.any { cleanQuery.contains(it) }
        if (!queryWantsAlt) {
            if (rawTitle.contains(" - ") && !cleanQuery.contains("-")) {
                score -= if (rawTitle.contains('(') || rawTitle.contains('[') || rawTitle.contains("version")) 95 else 60
            }
            if (SmartQueueFilter.isAlternateVersionTitle(track.title)) {
                val isYtmLyricOnly = com.xeno.mupa.streaming.api.VerifiedStreamIdStore.isYouTubeVideoId(track.id) &&
                    (rawTitle.contains("lyric") || rawTitle.contains("lirik")) &&
                    !rawTitle.contains("karaoke") && !rawTitle.contains("cover") && !rawTitle.contains("remix")
                score -= if (isYtmLyricOnly) 18 else 90
            }
            if (UNOFFICIAL_BOOTLEG_KEYWORDS.any { rawTitle.contains(it) || cleanArtist.contains(it) }) {
                score -= 150
            }
        }
        return TextMatchMetrics(textScore = score, tokenCoverage = tokenCoverage, isExactMatch = isExactMatch)
    }

    /**
     * v4.1.0 Niche-First Relevance Score:
     * - Relevansi teks & cakupan token selalu mendominasi posisi atas.
     * - Bonus popularitas Deezer kini berskala LOGARITMIK (0..+100, bukan linear +240) dan dikalikan `coverage²`,
     *   sehingga lagu viral yang hanya cocok 1 kata TIDAK PERNAH menyalip lagu random/indie yang cocok 100%!
     */
    internal fun relevanceScoreForTest(track: Track, normQuery: String): Int =
        relevanceScore(track, normQuery, null)

    private fun hasNonLatinScript(text: String): Boolean =
        text.any { ch ->
            val code = ch.code
            // Hiragana, Katakana, CJK Ideographs, Hangul, Cyrillic, Arabic, Thai
            code in 0x3040..0x30FF ||
                code in 0x4E00..0x9FFF ||
                code in 0x3400..0x4DBF ||
                code in 0xAC00..0xD7AF ||
                code in 0x0400..0x04FF ||
                code in 0x0600..0x06FF ||
                code in 0x0E00..0x0E7F
        }

    private fun isCrossScriptQueryTrack(normQuery: String, track: Track): Boolean {
        if (normQuery.isBlank()) return false
        val queryHasLatin = normQuery.any { it in 'a'..'z' }
        val queryHasNonLatin = hasNonLatinScript(normQuery)
        if (!queryHasLatin || queryHasNonLatin) return false
        return hasNonLatinScript(track.title) || hasNonLatinScript(track.artistName)
    }

    private fun relevanceScore(
        track: Track,
        normQuery: String,
        signals: Map<String, TrackConsensusSignal>? = null,
    ): Int {
        val metrics = computeTextMatchMetrics(track, normQuery)
        val textScore = metrics.textScore
        val key = SmartQueueFilter.canonicalTrackKey(track, preserveOfficialVariants = true)
        val signalPair = signals?.get(key)?.let { it.officialProviders.size to it.bestOfficialPos }
            ?: getConsensus(normQuery, key)
        val providerCount = signalPair?.first ?: 0
        val bestPos = signalPair?.second ?: Int.MAX_VALUE

        // v6.3.6 Cross-Script YTM Trust Bonus:
        // Jika pengguna mencari lagu Jepang/Korea/Mandarin memakai Romaji/Latin (mis. "amu to imu no uta"),
        // YouTube Music sudah melakukan transliterasi semantik dan menaruh lagu aslinya di ranking #1-#5!
        val isYtmDirect = com.xeno.mupa.streaming.api.VerifiedStreamIdStore.isYouTubeVideoId(track.id)
        if (isYtmDirect && isCrossScriptQueryTrack(normQuery, track) && bestPos in 0..7) {
            val crossScriptTrust = when (bestPos) {
                0 -> 285
                1 -> 245
                2 -> 210
                3 -> 175
                4 -> 145
                else -> 115
            }
            return textScore.coerceAtLeast(25) + crossScriptTrust
        }

        if (textScore < 40) return textScore

        val dzRank = DeezerCatalogProvider.getTrackPopularityRank(track)
        val coverageWeight = if (metrics.isExactMatch) 1.0f else (metrics.tokenCoverage * metrics.tokenCoverage)
        val rawDzPop = if (dzRank > 0) {
            (kotlin.math.ln(dzRank.toDouble() + 1.0) * 7.2).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val dzPopBonus = (rawDzPop * coverageWeight).toInt()

        val rawConsensus = when {
            providerCount >= 3 -> 75
            providerCount == 2 -> 42
            else -> 0
        }
        val consensusBonus = (rawConsensus * coverageWeight).toInt()

        val rawPosBonus = when {
            bestPos == 0 -> 34
            bestPos == 1 -> 28
            bestPos == 2 -> 22
            bestPos in 3..9 -> (10 - bestPos) * 3
            else -> 0
        }
        val positionBonus = (rawPosBonus * metrics.tokenCoverage.coerceAtLeast(0.25f)).toInt()

        // Taste-Boosted Re-Ranking tie-breaker halus untuk artis/scene favorit pengguna
        var tasteBonus = 0
        val favArtists = MupaTasteSignalHolder.topArtistNamesLower
        if (favArtists.isNotEmpty() && favArtists.any { track.artistName.contains(it, ignoreCase = true) }) {
            tasteBonus += (20 * coverageWeight).toInt()
        }
        val favScenes = MupaTasteSignalHolder.topSceneNames
        if (favScenes.isNotEmpty()) {
            val trackScene = MupaTasteClassifier.classifyScene(track.title, track.artistName, track.albumTitle)
            if (trackScene.name in favScenes) {
                tasteBonus += (12 * coverageWeight).toInt()
            }
        }

        return textScore + dzPopBonus + consensusBonus + positionBonus + tasteBonus
    }

    private fun artistPopularityBonus(artist: Artist): Int {
        val fans = DeezerCatalogProvider.getArtistFans(artist)
        if (fans <= 0) return 0
        // Skala logaritmik: 5jt fans -> +70, 500rb -> +59, 50rb -> +48, 500 -> +28, 5 -> +8
        return (kotlin.math.ln(fans.toDouble() + 1.0) * 4.5).toInt().coerceIn(0, 75)
    }

    /**
     * Mengambil Top 10 Artis Terkenal dari tangga lagu live Deezer (`/chart/0/artists`).
     */
    suspend fun getLiveChartArtists(limit: Int = 10): List<Artist> {
        val deezer = orderedProviders.filterIsInstance<DeezerCatalogProvider>().firstOrNull()
            ?: return emptyList()
        return withTimeoutOrNull(perProviderTimeoutMs) {
            deezer.getTrendingArtists(limit).getOrDefault(emptyList())
        }.orEmpty()
    }

    companion object {
        private val ALT_QUERY_HINTS = listOf(
            "phonk", "montagem", "krushfunk", "hardtekk", "hardstyle", "automotivo",
            "funk", "slowed", "sped", "speed", "remix", "dj",
            "reverb", "nightcore", "bass", "live", "cover", "acoustic",
            "karaoke", "instrumental", "edit", "mashup", "koplo",
            "parody", "lofi", "lo-fi", "piano", "guitar", "version", "movie ver",
        )
        private val UNOFFICIAL_BOOTLEG_KEYWORDS = listOf(
            "karaoke", "tribute", "type beat", "ringtone", "8d audio",
            "originally performed by", "made famous by", "in the style of",
            "lullaby", "lullaby rendition", "piano tribute", "cover version",
            "spinning cat", "parody", "music box", "8-bit", "8bit",
            "kalimba", "piano version", "guitar version", "lofi version",
            "chipmunk", "tiktok version", "sped up", "slowed down",
        )
    }

    private fun mergeArtists(
        target: LinkedHashMap<String, Artist>,
        incoming: List<Artist>,
        limit: Int,
    ): List<Artist> {
        for (artist in incoming) {
            val key = SmartQueueFilter.normalizeArtist(artist.name)
            if (key.isEmpty()) continue
            val existing = target[key]
            val incomingBetter = existing == null ||
                DeezerCatalogProvider.getArtistFans(artist) > DeezerCatalogProvider.getArtistFans(existing) ||
                (existing.artworkUrl.isNullOrBlank() && !artist.artworkUrl.isNullOrBlank())
            if (incomingBetter) {
                target[key] = artist
            }
        }
        return rankArtists(target.values, limit)
    }

    private fun rankArtists(values: Collection<Artist>, limit: Int): List<Artist> =
        values
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<Artist> { DeezerCatalogProvider.getArtistFans(it) }
                    .thenByDescending { !it.artworkUrl.isNullOrBlank() },
            )
            .take(limit)
}
