package com.xeno.mupa.data.artwork

import android.content.Context
import androidx.compose.runtime.Immutable
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class ArtworkRepairProgress(
    val isRunning: Boolean = false,
    val checkedCount: Int = 0,
    val healedCount: Int = 0,
    val totalBrokenCount: Int = 0,
    val statusText: String? = null,
)

@Immutable
data class ArtworkRepairResult(
    val brokenTracksFound: Int,
    val uniqueTracksHealed: Int,
    val totalSlotsUpdated: Int,
    val pinnedOfflineCovers: Int,
)

/**
 * Mupa v7.0.0 — Self-Healing Artwork Engine:
 * Memulihkan otomatis sampul lagu yang hilang atau menunjuk ke path file lokal mati
 * (mis. `/data/user/0/.../mupa_offline_covers/<sha1>.jpg` dari playlist offline bawaan cadangan)
 * melalui 4 tingkat pemulihan:
 * 1) Pencocokan lintas-repository 0ms (Offline/Lokal/Favorit/Playlist/Riwayat)
 * 2) URL deterministik YouTube Video ID 11-karakter 0ms
 * 3) Lookup ringan langsung Deezer API untuk ID `dz_*`
 * 4) Fallback pencarian katalog terbatas (judul + artis)
 * Lalu mem-pin sampul playlist offline ke Coil Disk Cache agar tetap tampil 100% saat offline.
 */
@Singleton
class MupaArtworkSelfHealer @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val userPlaylistStore: UserPlaylistStore,
    private val favoritesRepository: FavoritesRepository,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val offlineDownloadRepository: OfflineDownloadRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val okHttpClient: OkHttpClient,
    private val catalogAggregator: MultiProviderCatalogAggregator,
) {
    private val repairMutex = Mutex()
    private val networkSemaphore = Semaphore(permits = 4)
    private val _progress = MutableStateFlow<ArtworkRepairProgress?>(null)
    val progress: StateFlow<ArtworkRepairProgress?> = _progress.asStateFlow()

    /** Pindai cepat di memori (< 1ms) untuk mengecek apakah ada sampul mati/kosong di playlist/favorit/riwayat. */
    fun hasBrokenArtworkQuickCheck(): Boolean {
        for (pl in userPlaylistStore.playlists.value) {
            if (!pl.customCoverPath.isNullOrBlank() && !File(pl.customCoverPath).exists()) return true
            if (pl.tracks.any { isArtworkMissingOrDead(it.artworkUrl) }) return true
        }
        for (col in userPlaylistStore.savedCollections.value) {
            if (isArtworkMissingOrDead(col.artworkUrl)) return true
            if (col.tracks.any { isArtworkMissingOrDead(it.artworkUrl) }) return true
        }
        if (favoritesRepository.favorites.value.any { isArtworkMissingOrDead(it.artworkUrl) }) return true
        if (listeningStatsRepository.exportPlayEventsForBackup().any { isArtworkMissingOrDead(it.artworkUrl) }) return true
        return false
    }

    suspend fun healAllMissingArtwork(
        allowNetworkLookup: Boolean = true,
        pinOfflinePlaylistCovers: Boolean = true,
    ): ArtworkRepairResult = repairMutex.withLock {
        withContext(Dispatchers.IO) {
            val playlists = userPlaylistStore.playlists.value
            val collections = userPlaylistStore.savedCollections.value
            val favorites = favoritesRepository.favorites.value
            val playEvents = listeningStatsRepository.exportPlayEventsForBackup()
            val localTracks = runSuspendCatching { localLibraryRepository.localTracksFlow.firstOrNull() }.getOrNull().orEmpty()
            val offlineTracks = offlineDownloadRepository.offlineTracks.value

            // 1. Kumpulkan seluruh lagu dengan sampul kosong/mati (dedup by trackId)
            val brokenById = LinkedHashMap<String, Track>()
            fun inspectTrack(tr: Track) {
                if (tr.id.isNotBlank() && isArtworkMissingOrDead(tr.artworkUrl)) {
                    brokenById.putIfAbsent(tr.id, tr)
                }
            }
            playlists.forEach { pl -> pl.tracks.forEach(::inspectTrack) }
            collections.forEach { col -> col.tracks.forEach(::inspectTrack) }
            favorites.forEach(::inspectTrack)
            playEvents.forEach { ev ->
                if (ev.trackId.isNotBlank() && isArtworkMissingOrDead(ev.artworkUrl)) {
                    brokenById.putIfAbsent(
                        ev.trackId,
                        Track(
                            id = ev.trackId,
                            title = ev.title,
                            artistName = ev.artistName,
                            albumTitle = ev.albumTitle,
                            artworkUrl = ev.artworkUrl,
                            sourceType = runCatching { AudioSourceType.valueOf(ev.sourceType) }
                                .getOrDefault(AudioSourceType.STREAMING),
                        ),
                    )
                }
            }

            if (brokenById.isEmpty()) {
                val pinned = if (pinOfflinePlaylistCovers && allowNetworkLookup) {
                    prewarmOfflinePlaylistCovers(playlists)
                } else {
                    0
                }
                _progress.value = null
                return@withContext ArtworkRepairResult(
                    brokenTracksFound = 0,
                    uniqueTracksHealed = 0,
                    totalSlotsUpdated = 0,
                    pinnedOfflineCovers = pinned,
                )
            }

            val totalBroken = brokenById.size
            _progress.value = ArtworkRepairProgress(
                isRunning = true,
                checkedCount = 0,
                healedCount = 0,
                totalBrokenCount = totalBroken,
                statusText = "Memindai $totalBroken sampul bermasalah...",
            )

            // 2. Bangun indeks sampul hidup lintas-repository (0ms, utamakan URL HTTPS portabel)
            val liveById = HashMap<String, String>(256)
            val liveByDupKey = HashMap<String, String>(512)
            fun indexLiveTrack(tr: Track) {
                val portable = offlineDownloadRepository.resolvePortableArtworkUrl(
                    trackId = tr.id,
                    currentUrl = tr.artworkUrl,
                    title = tr.title,
                    artistName = tr.artistName,
                )
                val live = portable ?: tr.artworkUrl?.takeUnless { isArtworkMissingOrDead(it) } ?: return
                val isHttp = live.startsWith("http://", true) || live.startsWith("https://", true)
                val existingId = liveById[tr.id]
                if (existingId == null || (isHttp && !existingId.startsWith("http", true))) {
                    liveById[tr.id] = live
                }
                for (key in OfflineDownloadRepository.buildDuplicateKeys(tr)) {
                    val existingKey = liveByDupKey[key]
                    if (existingKey == null || (isHttp && !existingKey.startsWith("http", true))) {
                        liveByDupKey[key] = live
                    }
                }
            }

            offlineTracks.forEach(::indexLiveTrack)
            favorites.forEach(::indexLiveTrack)
            playlists.forEach { pl -> pl.tracks.forEach(::indexLiveTrack) }
            collections.forEach { col -> col.tracks.forEach(::indexLiveTrack) }
            localTracks.forEach(::indexLiveTrack)
            playEvents.forEach { ev ->
                if (!isArtworkMissingOrDead(ev.artworkUrl)) {
                    indexLiveTrack(
                        Track(
                            id = ev.trackId,
                            title = ev.title,
                            artistName = ev.artistName,
                            artworkUrl = ev.artworkUrl,
                        ),
                    )
                }
            }

            val resolvedById = ConcurrentHashMap<String, String>()
            val needsNetwork = mutableListOf<Track>()
            val checkedCounter = AtomicInteger(0)

            // Tier 1 & Tier 2: 0ms offline/local/cross-repo + deterministic YouTube ID
            for (tr in brokenById.values) {
                val tier1 = offlineDownloadRepository.resolvePortableArtworkUrl(
                    trackId = tr.id,
                    currentUrl = tr.artworkUrl,
                    title = tr.title,
                    artistName = tr.artistName,
                ) ?: liveById[tr.id]
                    ?: OfflineDownloadRepository.buildDuplicateKeys(tr).firstNotNullOfOrNull { liveByDupKey[it] }
                    ?: offlineDownloadRepository.resolveBestLiveArtworkUrl(tr)

                if (!tier1.isNullOrBlank() && !isArtworkMissingOrDead(tier1)) {
                    resolvedById[tr.id] = tier1
                    checkedCounter.incrementAndGet()
                    continue
                }

                val tier2Yt = buildDeterministicYouTubeArtworkUrl(tr.id)
                if (tier2Yt != null) {
                    resolvedById[tr.id] = tier2Yt
                    checkedCounter.incrementAndGet()
                    continue
                }

                if (allowNetworkLookup) {
                    needsNetwork += tr
                } else {
                    checkedCounter.incrementAndGet()
                }
            }

            // Tier 3 (Deezer direct track API) & Tier 4 (bounded Catalog Aggregator fallback)
            if (allowNetworkLookup && needsNetwork.isNotEmpty()) {
                val aggregatorFallbackCount = AtomicInteger(0)
                coroutineScope {
                    needsNetwork.map { tr ->
                        async(Dispatchers.IO) {
                            networkSemaphore.withPermit {
                                val resolved = resolveViaNetwork(tr, aggregatorFallbackCount)
                                if (!resolved.isNullOrBlank()) {
                                    resolvedById[tr.id] = resolved
                                }
                                val done = checkedCounter.incrementAndGet()
                                _progress.value = ArtworkRepairProgress(
                                    isRunning = true,
                                    checkedCount = done,
                                    healedCount = resolvedById.size,
                                    totalBrokenCount = totalBroken,
                                    statusText = "Memulihkan sampul ($done/$totalBroken)...",
                                )
                            }
                        }
                    }.awaitAll()
                }
            }

            // Terapkan hasil pemulihan secara atomik ke seluruh repository
            val resolvedSnapshot = resolvedById.toMap()
            var totalSlotsUpdated = 0
            if (resolvedSnapshot.isNotEmpty()) {
                totalSlotsUpdated += userPlaylistStore.updateTrackArtworks(resolvedSnapshot)
                totalSlotsUpdated += favoritesRepository.updateTrackArtworks(resolvedSnapshot)
                totalSlotsUpdated += listeningStatsRepository.updateTrackArtworks(resolvedSnapshot)
            }

            // Pin sampul playlist offline ke Coil Disk Cache agar siap 100% tanpa internet
            val pinnedCount = if (pinOfflinePlaylistCovers && allowNetworkLookup) {
                prewarmOfflinePlaylistCovers(userPlaylistStore.playlists.value)
            } else {
                0
            }

            _progress.value = null
            ArtworkRepairResult(
                brokenTracksFound = totalBroken,
                uniqueTracksHealed = resolvedSnapshot.size,
                totalSlotsUpdated = totalSlotsUpdated,
                pinnedOfflineCovers = pinnedCount,
            )
        }
    }

    private suspend fun resolveViaNetwork(
        track: Track,
        aggregatorFallbackCount: AtomicInteger,
    ): String? {
        // Tier 3: Direct Deezer public track lookup (super cepat ~80-200ms, 1000x1000 HD)
        val deezerNumericId = extractDeezerTrackId(track.id)
        if (deezerNumericId != null) {
            fetchDeezerTrackCoverUrl(deezerNumericId)?.let { return it }
        }

        // Tier 4: Fallback pencarian katalog (dibatasi agar tetap ringan & hemat kuota)
        if (track.title.isBlank() || aggregatorFallbackCount.incrementAndGet() > MAX_AGGREGATOR_FALLBACKS) {
            return null
        }
        val query = listOf(track.title.trim(), track.artistName.trim())
            .filter { it.isNotBlank() && !it.equals("Artis Tidak Diketahui", true) }
            .joinToString(" ")
        if (query.isBlank()) return null

        val targetKeys = OfflineDownloadRepository.buildDuplicateKeys(track)
        val results = withTimeoutOrNull(5_000L) {
            catalogAggregator.searchTracksMerged(query, limit = 8).getOrNull()
        }.orEmpty()

        val exactKeyMatch = results.firstOrNull { cand ->
            !isArtworkMissingOrDead(cand.artworkUrl) &&
                OfflineDownloadRepository.buildDuplicateKeys(cand).any { it in targetKeys }
        }
        if (exactKeyMatch?.artworkUrl != null) return exactKeyMatch.artworkUrl

        val normTitle = track.title.trim().lowercase()
        return results.firstOrNull { cand ->
            !isArtworkMissingOrDead(cand.artworkUrl) &&
                cand.title.trim().lowercase().let { it == normTitle || it.contains(normTitle) || normTitle.contains(it) }
        }?.artworkUrl
    }

    private suspend fun fetchDeezerTrackCoverUrl(deezerNumericId: String): String? =
        withTimeoutOrNull(5_000L) {
            runSuspendCatching {
                val req = Request.Builder()
                    .url("https://api.deezer.com/track/$deezerNumericId")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                okHttpClient.newCall(req).awaitResponse().use { resp ->
                    if (!resp.isSuccessful) return@runSuspendCatching null
                    val body = resp.body?.string().orEmpty()
                    parseDeezerCoverUrl(body)
                }
            }.getOrNull()
        }

    private suspend fun prewarmOfflinePlaylistCovers(
        playlists: List<com.xeno.mupa.data.playlists.MupaUserPlaylist>,
    ): Int {
        val urls = playlists
            .filter { it.sourceType == AudioSourceType.LOCAL }
            .flatMap { it.tracks }
            .mapNotNull { it.artworkUrl?.trim() }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
            .take(MAX_OFFLINE_COVERS_TO_PIN)
        if (urls.isEmpty()) return 0

        val loader = runCatching { SingletonImageLoader.get(appContext) }.getOrNull() ?: return 0
        val pinned = AtomicInteger(0)
        coroutineScope {
            urls.map { url ->
                async(Dispatchers.IO) {
                    networkSemaphore.withPermit {
                        withTimeoutOrNull(4_500L) {
                            runSuspendCatching {
                                val req = ImageRequest.Builder(appContext)
                                    .data(url)
                                    .memoryCachePolicy(CachePolicy.DISABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .build()
                                val res = loader.execute(req)
                                if (res is coil3.request.SuccessResult) {
                                    pinned.incrementAndGet()
                                }
                            }
                        }
                    }
                }
            }.awaitAll()
        }
        return pinned.get()
    }

    companion object {
        private const val MAX_AGGREGATOR_FALLBACKS = 12
        private const val MAX_OFFLINE_COVERS_TO_PIN = 40
        private val deezerIdRegex = Regex("""^dz_(\d{4,16})$""")
        private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

        fun isArtworkMissingOrDead(url: String?): Boolean =
            OfflineDownloadRepository.isLocalFilePathMissing(url)

        fun extractDeezerTrackId(trackId: String): String? =
            deezerIdRegex.matchEntire(trackId.trim())?.groupValues?.getOrNull(1)

        fun buildDeterministicYouTubeArtworkUrl(trackId: String): String? {
            val cleaned = trackId.trim()
            return if (VerifiedStreamIdStore.isYouTubeVideoId(cleaned)) {
                "https://i.ytimg.com/vi/$cleaned/hqdefault.jpg"
            } else {
                null
            }
        }

        fun parseDeezerCoverUrl(rawJson: String): String? {
            if (rawJson.isBlank()) return null
            return runCatching {
                val root = lenientJson.parseToJsonElement(rawJson) as? JsonObject ?: return null
                val album = root["album"]?.jsonObject
                val artist = root["artist"]?.jsonObject
                val candidate = listOfNotNull(
                    album?.get("cover_xl")?.jsonPrimitive?.contentOrNull,
                    album?.get("cover_big")?.jsonPrimitive?.contentOrNull,
                    album?.get("cover_medium")?.jsonPrimitive?.contentOrNull,
                    album?.get("cover")?.jsonPrimitive?.contentOrNull,
                    artist?.get("picture_xl")?.jsonPrimitive?.contentOrNull,
                    artist?.get("picture_big")?.jsonPrimitive?.contentOrNull,
                ).firstOrNull { it.isNotBlank() && !it.contains("images/cover//") }
                    ?: return null
                if (candidate.startsWith("http://", ignoreCase = true)) {
                    "https://" + candidate.removePrefix("http://")
                } else {
                    candidate
                }
            }.getOrNull()
        }
    }
}
