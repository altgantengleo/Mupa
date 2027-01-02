package com.xeno.mupa.data.streaming

import android.content.Context
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.RecommendationQualityFilter
import com.xeno.mupa.core.model.ShelfComposer
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.fake.FakeArtistRepository
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.engine.local.LocalTrackItem
import com.xeno.mupa.engine.local.MixMupaLocalRecommender
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.SwrCache
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class CachedArtistRecord(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
    val genre: String? = null,
)

/**
 * Repository artis yang menggabungkan artis dari pustaka lokal TER-IMPORT (Room/SAF, tanpa auto-scan liar)
 * dengan artis YouTube Music (berfoto HD), serta menyimpan cache persisten ID->Artis.
 */
@Singleton
class StreamingArtistRepository @Inject constructor(
    @ApplicationContext appContext: Context,
    private val catalogAggregator: MultiProviderCatalogAggregator,
    private val localLibraryRepository: LocalLibraryRepository,
    private val fallbackCurated: FakeArtistRepository,
) : ArtistRepository {

    private val cacheFile = File(appContext.filesDir, "mupa_known_artists.json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val knownArtistsById = ConcurrentHashMap<String, Artist>()
    private val pinnedArtistIds = ConcurrentHashMap.newKeySet<String>()

    init {
        loadDiskArtistCache()
    }

    override suspend fun rememberArtist(artist: Artist) {
        if (artist.id.isBlank() || artist.name.isBlank()) return
        val existing = knownArtistsById[artist.id]
        val merged = if (existing != null) {
            existing.copy(
                name = artist.name.ifBlank { existing.name },
                artworkUrl = artist.artworkUrl?.takeIf { it.isNotBlank() } ?: existing.artworkUrl,
                genre = artist.genre?.takeIf { it.isNotBlank() } ?: existing.genre,
            )
        } else {
            artist
        }
        knownArtistsById[artist.id] = merged
        pinnedArtistIds.add(artist.id)
        saveDiskArtistCache()
    }

    /**
     * Aliran progresif multi-sumber (Deezer + iTunes + InnerTube paralel) untuk Onboarding Artis:
     * hasil tercepat langsung tampil, lalu digabung + dedupe (nama dinormalisasi) + utamakan berfoto.
     */
    fun observeSuggestedArtists(query: String): Flow<List<Artist>> = flow {
        val trimmed = query.trim()
        val localItems = localLibraryRepository.getAllLocalTracks().map { track ->
            LocalTrackItem(track = track, contentUri = track.id, importedAtMs = track.dateAddedEpochMs)
        }
        val localArtists = MixMupaLocalRecommender.aggregateLocalArtists(localItems)
            .filter { trimmed.isEmpty() || it.name.contains(trimmed, ignoreCase = true) }

        var emittedAny = false
        catalogAggregator.observeArtistsProgressive(trimmed, limit = 28).collect { onlineArtists ->
            val merged = (onlineArtists + localArtists)
                .distinctBy { it.id }
                .distinctBy { it.name.lowercase() }
                .sortedByDescending { !it.artworkUrl.isNullOrBlank() }
            if (merged.isNotEmpty()) {
                emittedAny = true
                merged.forEach { knownArtistsById[it.id] = it }
                saveDiskArtistCache()
                emit(merged)
            }
        }
        if (!emittedAny) {
            val fallback = (localArtists + fallbackCurated.getSuggestedArtists(trimmed).getOrDefault(emptyList()))
                .distinctBy { it.name.lowercase() }
            fallback.forEach { knownArtistsById[it.id] = it }
            emit(fallback)
        }
    }

    override suspend fun getSuggestedArtists(query: String): Result<List<Artist>> {
        var latest: List<Artist> = emptyList()
        observeSuggestedArtists(query).collect { latest = it }
        return Result.success(latest)
    }

    override suspend fun getArtistsByIds(ids: Set<String>): Result<List<Artist>> {
        if (ids.isEmpty()) return Result.success(emptyList())
        val cached = ids.mapNotNull { knownArtistsById[it] }
        val localItems = localLibraryRepository.getAllLocalTracks().map { track ->
            LocalTrackItem(track = track, contentUri = track.id, importedAtMs = track.dateAddedEpochMs)
        }
        val localArtists = MixMupaLocalRecommender.aggregateLocalArtists(localItems).filter { it.id in ids }
        val curated = fallbackCurated.getArtistsByIds(ids).getOrDefault(emptyList())
        return Result.success((cached + localArtists + curated).distinctBy { it.id })
    }

    private fun loadDiskArtistCache() {
        quietly {
            if (!cacheFile.exists()) return
            val records = json.decodeFromString<List<CachedArtistRecord>>(cacheFile.readText())
            records.forEach { rec ->
                knownArtistsById[rec.id] = Artist(
                    id = rec.id,
                    name = rec.name,
                    artworkUrl = rec.artworkUrl,
                    genre = rec.genre,
                    sourceType = AudioSourceType.STREAMING,
                )
            }
        }
    }

    private fun saveDiskArtistCache() {
        quietly {
            // Prioritaskan seluruh artis yang pernah diikuti (pinned) agar tidak pernah tergusur dari cache disk!
            val pinned = pinnedArtistIds.mapNotNull { knownArtistsById[it] }
            val others = knownArtistsById.values.filterNot { it.id in pinnedArtistIds }
            val ordered = (pinned + others).distinctBy { it.id }.take(400)
            val records = ordered.map { artist ->
                CachedArtistRecord(
                    id = artist.id,
                    name = artist.name,
                    artworkUrl = artist.artworkUrl,
                    genre = artist.genre,
                )
            }
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            tmp.writeText(json.encodeToString(records))
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(json.encodeToString(records))
                tmp.delete()
            }
        }
    }
}

/**
 * Pemisahan ketat Mode Streaming (Awan) vs Mode Lokal (Ponsel) — perbaikan B3 & B12:
 * - Mode Lokal membaca HANYA dari LocalLibraryRepository (Room/SAF hasil import manual).
 * - Mode Streaming membaca HANYA dari InnerTubeProvider + koleksi streaming (tanpa auto-scan MediaStore & tanpa dummy palsu).
 * - Seluruh rak Beranda melewati ShelfComposer agar tiap lagu hanya muncul 1x per layar (maks 10/shelf).
 */
@Singleton
class StreamingMusicSource @Inject constructor(
    private val innerTubeProvider: InnerTubeProvider,
    private val catalogAggregator: MultiProviderCatalogAggregator,
    private val artistRepository: StreamingArtistRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val listenBrainzClient: ListenBrainzClient,
    private val preferencesRepository: PreferencesRepository,
) : MusicSource {

    override val sourceId: String = "mupa_strict_source"

    private val cachedStreamingCollection = ConcurrentHashMap<String, Track>()
    private val homeSwrCache = SwrCache<String, DynamicHomeBundle>(ttlMs = 4 * 60_000L)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class DynamicHomeBundle(
        val playlists: List<Playlist>,
        val relatedArtists: List<Artist> = emptyList(),
    )

    override suspend fun getHomeRecommendations(
        seedArtistIds: Set<String>,
        source: AudioSourceType,
    ): Result<List<Playlist>> = getDynamicHomeRecommendations(
        seedArtistIds = seedArtistIds,
        source = source,
        moodId = "for_you",
        refreshNonce = 0,
    ).map { it.playlists }

    suspend fun getDynamicHomeRecommendations(
        seedArtistIds: Set<String>,
        source: AudioSourceType,
        moodId: String = "for_you",
        refreshNonce: Int = 0,
        forceRefresh: Boolean = false,
    ): Result<DynamicHomeBundle> = when (source) {
        AudioSourceType.LOCAL -> buildLocalHomeShelves().map { DynamicHomeBundle(it) }
        AudioSourceType.STREAMING -> getStreamingHomeWithSwr(seedArtistIds, moodId, refreshNonce, forceRefresh)
    }

    /**
     * Lagu untuk rak "Sesuai Seleramu": dari artis yang benar-benar didengar di genre itu dan artis terkaitnya,
     * bukan dari pencarian kata genre yang mengembalikan lagu umum.
     */
    suspend fun getTracksForTaste(scene: MusicScene, artistNames: List<String>, limit: Int = 14): List<Track> {
        val (own, related) = songsAround(artistNames, ownPerArtist = 8)
        val candidates = (related + own).filter {
            val found = MupaTasteClassifier.classifyScene(it.title, it.artistName, it.albumTitle)
            found == scene || found == MusicScene.UNKNOWN
        }
        return curated(candidates, limit, freshRatio = 0.70f)
    }

    /** Lagu yang belum pernah didengar, dari artis yang mirip dengan [artistNames] dan sedikit dari mereka sendiri. */
    suspend fun getFreshTracksAround(artistNames: List<String>): List<Track> {
        val (own, related) = songsAround(artistNames, ownPerArtist = 6)
        val heard = listeningStatsRepository.stats.value.tasteProfile.heardTrackKeys
        val unheard = (related + own).filter { SmartQueueFilter.canonicalTrackKey(it) !in heard }
        return curated(unheard, limit = 24, freshRatio = 1f)
    }

    /** Lagu teratas dari tiga artis pertama, dan dari artis yang mirip dengan mereka. */
    private suspend fun songsAround(artistNames: List<String>, ownPerArtist: Int): Pair<List<Track>, List<Track>> = coroutineScope {
        val seeds = artistNames.take(3).map { Artist(id = "rec_${it.lowercase().hashCode()}", name = it) }
        if (seeds.isEmpty()) return@coroutineScope emptyList<Track>() to emptyList()
        suspend fun songsOf(artist: Artist, count: Int) = withTimeoutOrNull(4_000L) {
            catalogAggregator.getOfficialTopTracksForArtist(artist.id, artist.name, limit = count)
        }.orEmpty()

        val own = seeds.map { async(Dispatchers.IO) { songsOf(it, ownPerArtist) } }
        val related = async(Dispatchers.IO) {
            withTimeoutOrNull(4_000L) { catalogAggregator.getRelatedArtistsForSeeds(seeds, limit = 6) }.orEmpty()
                .map { async(Dispatchers.IO) { songsOf(it, 4) } }
                .awaitAll()
                .flatten()
        }
        own.awaitAll().flatten() to related.await()
    }

    private fun curated(candidates: List<Track>, limit: Int, freshRatio: Float): List<Track> {
        val taste = listeningStatsRepository.stats.value.tasteProfile
        return MupaHomeTasteEngine.curateShelf(
            candidates = RecommendationQualityFilter.filterTracks(candidates),
            skippedTrackIds = taste.skippedTrackIds,
            avoidArtistNamesLower = taste.avoidArtistNamesLower,
            heardTrackKeys = taste.heardTrackKeys,
            maxPerArtist = 2,
            limit = limit,
            freshRatio = freshRatio,
        ).onEach { cachedStreamingCollection[it.id] = it }
    }

    private suspend fun getStreamingHomeWithSwr(
        seedArtistIds: Set<String>,
        moodId: String,
        refreshNonce: Int,
        forceRefresh: Boolean,
    ): Result<DynamicHomeBundle> {
        val daySeed = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        val cacheKey = "${seedArtistIds.sorted().joinToString(",")}|$moodId|$daySeed|$refreshNonce"
        if (!forceRefresh) {
            val cached = homeSwrCache.get(cacheKey)
            if (cached != null && cached.value.playlists.isNotEmpty()) {
                return Result.success(cached.value)
            }
        }
        return buildDynamicStreamingHomeShelves(seedArtistIds, moodId, daySeed + refreshNonce * 17)
            .onSuccess { fresh ->
                homeSwrCache.put(cacheKey, fresh)
            }
    }

    override suspend fun searchTracks(
        query: String,
        source: AudioSourceType,
    ): Result<List<Track>> {
        val trimmed = query.trim()
        return when (source) {
            AudioSourceType.LOCAL -> {
                Result.success(localLibraryRepository.searchLocalTracks(trimmed))
            }
            AudioSourceType.STREAMING -> {
                val effectiveQuery = if (trimmed.length < 2) "Lagu Pop Indonesia" else trimmed
                catalogAggregator.searchTracksMerged(effectiveQuery, limit = 60)
                    .onSuccess { list ->
                        list.forEach { cachedStreamingCollection[it.id] = it }
                    }
            }
        }
    }

    override suspend fun getLibraryTracks(source: AudioSourceType): Result<List<Track>> =
        when (source) {
            AudioSourceType.LOCAL -> Result.success(localLibraryRepository.getAllLocalTracks())
            AudioSourceType.STREAMING -> {
                val cached = cachedStreamingCollection.values.toList()
                if (cached.isNotEmpty()) {
                    Result.success(cached)
                } else {
                    innerTubeProvider.searchTracks("Lagu Pop Indonesia Terbaru", limit = 20)
                        .onSuccess { list -> list.forEach { cachedStreamingCollection[it.id] = it } }
                }
            }
        }

    private suspend fun buildLocalHomeShelves(): Result<List<Playlist>> {
        val tracks = localLibraryRepository.getAllLocalTracks()
        if (tracks.isEmpty()) {
            return Result.success(emptyList())
        }
        val items = tracks.map { t ->
            LocalTrackItem(track = t, contentUri = t.id, importedAtMs = t.dateAddedEpochMs)
        }
        val mixTracks = MixMupaLocalRecommender.buildMixMupa(items, limit = 12).map { it.track }
        val repeatTracks = MixMupaLocalRecommender.buildRepeatAgain(items, limit = 12)
            .ifEmpty { tracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(12) }
        val recentlyAdded = tracks.sortedByDescending { it.dateAddedEpochMs }.take(12)
        val favoriteTracks = tracks.filter { it.isFavorite }.take(12)

        val hero = Playlist(
            id = "shelf_mix_mupa",
            title = "Mix Mupa",
            subtitle = "Racikan dari pustaka lokalmu",
            tracks = mixTracks.ifEmpty { tracks.take(12) },
            isSystemGenerated = true,
        )

        val shelves = mutableListOf<Playlist>()
        if (favoriteTracks.isNotEmpty()) {
            shelves.add(
                Playlist(
                    id = "shelf_local_favorites",
                    title = "Favorit Lokalmu",
                    subtitle = "Lagu yang kamu sukai di perangkat",
                    tracks = favoriteTracks,
                    isSystemGenerated = true,
                ),
            )
        }
        if (repeatTracks.isNotEmpty()) {
            shelves.add(
                Playlist(
                    id = "shelf_repeat",
                    title = "Ulangi Lagi",
                    subtitle = "Sering kamu dengarkan offline",
                    tracks = repeatTracks,
                    isSystemGenerated = true,
                ),
            )
        }
        if (recentlyAdded.isNotEmpty()) {
            shelves.add(
                Playlist(
                    id = "shelf_local_recent_added",
                    title = "Baru Ditambahkan",
                    subtitle = "Baru di-import ke pustaka lokal",
                    tracks = recentlyAdded,
                    isSystemGenerated = true,
                ),
            )
        }

        // Tambah rak berdasarkan artis lokal teratas agar Beranda Lokal kaya & nyaman di-scroll
        val artistGroups = tracks
            .filter { it.artistName.isNotBlank() && !it.artistName.equals("Artis tidak dikenal", true) }
            .groupBy { it.artistName.trim().lowercase() }
            .values
            .filter { it.size >= 2 }
            .sortedByDescending { it.size }
            .take(2)
        artistGroups.forEachIndexed { idx, grp ->
            val artistName = grp.first().artistName.trim()
            shelves.add(
                Playlist(
                    id = "shelf_local_artist_$idx",
                    title = "Koleksi $artistName",
                    subtitle = "${grp.size} lagu di perangkatmu",
                    tracks = grp.take(12),
                    isSystemGenerated = true,
                ),
            )
        }

        // Rak eksplorasi semua koleksi lokal agar halaman Lokal selalu penuh & dapat di-scroll
        val discoveryPool = tracks.shuffled(kotlin.random.Random(java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR).toLong()))
            .take(14)
        shelves.add(
            Playlist(
                id = "shelf_for_you",
                title = "Jelajahi Koleksi Lokal",
                subtitle = "${tracks.size} lagu siap putar offline",
                tracks = discoveryPool,
                isSystemGenerated = true,
            ),
        )

        return Result.success(listOf(hero) + shelves)
    }

    private suspend fun buildDynamicStreamingHomeShelves(
        seedArtistIds: Set<String>,
        moodId: String,
        rotationSeed: Int,
    ): Result<DynamicHomeBundle> = coroutineScope {
        val rng = kotlin.random.Random(rotationSeed.toLong())
        val statsSnapshot = listeningStatsRepository.stats.value
        val taste = statsSnapshot.tasteProfile
        val prefs = runSuspendCatching { preferencesRepository.userPreferences.firstOrNull() }.getOrNull()
        val skippedIds = taste.skippedTrackIds
        val avoidArtists = taste.avoidArtistNamesLower
        val heardKeys = taste.heardTrackKeys

        val selectedArtists = artistRepository.getArtistsByIds(seedArtistIds).getOrDefault(emptyList())
        // Gabungkan artis teratas 30 hari terakhir (dinamis berbasis recency) + artis favorit onboarding!
        val dynamicRecencyArtists = taste.recencyTopArtistNames.map { name ->
            Artist(id = "rec_${name.lowercase().hashCode()}", name = name)
        }
        val fallbackArtists = listOf(
            Artist(id = "seed_tulus", name = "Tulus"),
            Artist(id = "seed_hindia", name = "Hindia"),
            Artist(id = "seed_bernadya", name = "Bernadya"),
        )
        val mergedSeedArtists = (dynamicRecencyArtists + selectedArtists)
            .filter { SmartQueueFilter.extractPrimaryArtist(it.name) !in avoidArtists }
            .distinctBy { SmartQueueFilter.extractPrimaryArtist(it.name).ifEmpty { it.name.lowercase() } }
            .ifEmpty { fallbackArtists }
        val rotatedSeeds = mergedSeedArtists.take(2) + mergedSeedArtists.drop(2).shuffled(rng).take(2)

        // Seed lagu terkuat minggu ini untuk rak "Karena Kamu Suka [Lagu]" (via grafik neural YTM /next + /browse related!)
        val recencySongSeeds = taste.recencySeedTracks
            .let { list ->
                if (list.size > 2) {
                    val shift = kotlin.math.abs(rotationSeed) % list.size
                    (list.drop(shift) + list.take(shift)).take(2)
                } else {
                    list.take(2)
                }
            }

        val (moodTitle, moodSub, moodQueries) = when (moodId) {
            "chill" -> Triple(
                "Santai & Tenang",
                "Alunan lembut untuk rileks",
                listOf("Chill Acoustic Pop", "Lo-Fi Indie Chill", "R&B Slow Chill", "Bedroom Pop Chill"),
            )
            "energetic" -> Triple(
                "Energi & Semangat",
                "Beat kencang pengangkat mood",
                listOf("Brazilian Phonk Hits", "Upbeat Pop Dance", "Workout Electronic Hits", "Rock Anthem Hits"),
            )
            "viral" -> Triple(
                "Sedang Viral",
                "Lagu populer & trending saat ini",
                listOf("Viral Indonesia 2026", "Global Viral TikTok Songs", "Top Hits Pop Viral", "Trending Phonk & Pop"),
            )
            "focus" -> Triple(
                "Fokus & Produktif",
                "Instrumental, lo-fi, dan melodi fokus",
                listOf("Lo-Fi Beats Study", "Ambient Piano Focus", "Soft Indie Instrumental", "Chillhop Beats"),
            )
            "indie" -> Triple(
                "Indie Pilihan",
                "Suara indie Nusantara & global",
                listOf("Indie Indonesia Terbaru", "Alternative Indie Global", "Dream Pop Indie", "Indie Folk Acoustic"),
            )
            else -> Triple("Temuan Segar", "Rilisan baru & eksplorasi anti-monoton", emptyList())
        }

        // 1. "Karena Kamu Suka [Lagu]" via grafik YouTube Music Related asli (bukan keyword hardcoded!)
        val becauseYouLikeJobs = if (moodId == "for_you") {
            recencySongSeeds.map { seedTrack ->
                async(Dispatchers.IO) {
                    val related = withTimeoutOrNull(4_500L) {
                        innerTubeProvider.getRelatedTracksForSeed(seedTrack, limit = 16)
                    }.orEmpty()
                    val curated = MupaHomeTasteEngine.curateShelf(
                        candidates = RecommendationQualityFilter.filterTracks(related),
                        skippedTrackIds = skippedIds,
                        avoidArtistNamesLower = avoidArtists,
                        heardTrackKeys = heardKeys,
                        maxPerArtist = 2,
                        limit = 10,
                        freshRatio = 0.72f,
                    )
                    seedTrack to curated
                }
            }
        } else {
            emptyList()
        }

        // 2. Lagu resmi dari artis favorit dinamis (recency + onboarding)
        val officialArtistJobs = rotatedSeeds.map { artist ->
            async(Dispatchers.IO) {
                val official = withTimeoutOrNull(4_000L) {
                    catalogAggregator.getOfficialTopTracksForArtist(artist.id, artist.name, limit = 10)
                }.orEmpty()
                if (official.size >= 4) {
                    official
                } else {
                    withTimeoutOrNull(3_500L) {
                        innerTubeProvider.searchTracks("${artist.name} official audio", limit = 8).getOrDefault(emptyList())
                    }.orEmpty()
                }
            }
        }

        // 3. Artis serupa dari Deezer /artist/{id}/related + lagu mereka (hanya artis LAIN, maks 1 lagu/artis!)
        val relatedArtistsJob = async(Dispatchers.IO) {
            withTimeoutOrNull(4_000L) {
                catalogAggregator.getRelatedArtistsForSeeds(rotatedSeeds, limit = 10)
            }.orEmpty().filter { SmartQueueFilter.extractPrimaryArtist(it.name) !in avoidArtists }
        }

        // 4. ListenBrainz Dual-Mode:
        //    - Jika user punya Token + Username: tarik Weekly Exploration / Daily Jams personal!
        //    - Jika tanpa login: tarik Fresh Releases publik sebagai pengaya anti-bubble!
        val lbToken = prefs?.listenBrainzToken.orEmpty()
        val lbUser = prefs?.listenBrainzUsername.orEmpty()
        val listenBrainzJob = if (moodId == "for_you") {
            async(Dispatchers.IO) {
                val resolvedTracks = ArrayList<Track>()
                var shelfTitle = "Temuan Segar · ListenBrainz"
                var shelfSub = "Rilisan baru pilihan global dari ListenBrainz Open Graph"
                val seeds = if (lbUser.isNotBlank()) {
                    val weekly = withTimeoutOrNull(4_500L) {
                        listenBrainzClient.fetchWeeklyExplorationSeeds(lbUser, lbToken, limit = 10)
                    }
                    if (weekly != null && weekly.second.isNotEmpty()) {
                        shelfTitle = "ListenBrainz · ${weekly.first}"
                        shelfSub = "Kurasi personal mingguan untuk @$lbUser"
                        weekly.second
                    } else {
                        withTimeoutOrNull(3_800L) { listenBrainzClient.fetchFreshReleases(days = 14, limit = 10) }.orEmpty()
                    }
                } else {
                    withTimeoutOrNull(3_800L) { listenBrainzClient.fetchFreshReleases(days = 14, limit = 10) }.orEmpty()
                }
                if (seeds.isNotEmpty()) {
                    val pickedSeeds = seeds.shuffled(rng).take(6)
                    val resolved = pickedSeeds.map { s ->
                        async(Dispatchers.IO) {
                            withTimeoutOrNull(2_800L) {
                                catalogAggregator.searchTracksMerged("${s.artist} ${s.title}", limit = 3)
                                    .getOrDefault(emptyList())
                                    .firstOrNull()
                            }
                        }
                    }.awaitAll().filterNotNull()
                    resolvedTracks.addAll(resolved)
                }
                Triple(shelfTitle, shelfSub, resolvedTracks.toList())
            }
        } else {
            null
        }

        // 5. Chart live Deezer (berubah tiap hari) + Mood queries bila user memilih chip Mood spesifik
        val liveChartJob = async(Dispatchers.IO) {
            withTimeoutOrNull(3_800L) { catalogAggregator.getLiveChartTracks(limit = 20) }.orEmpty()
        }
        val moodJob = if (moodQueries.isNotEmpty()) {
            val q1 = moodQueries[kotlin.math.abs(rotationSeed) % moodQueries.size]
            val q2 = moodQueries[kotlin.math.abs(rotationSeed + 1) % moodQueries.size]
            async(Dispatchers.IO) {
                val a = async { withTimeoutOrNull(4_000L) { catalogAggregator.searchTracksMerged(q1, limit = 16).getOrDefault(emptyList()) }.orEmpty() }
                val b = async { withTimeoutOrNull(4_000L) { innerTubeProvider.searchTracks(q2, limit = 14).getOrDefault(emptyList()) }.orEmpty() }
                a.await() + b.await()
            }
        } else {
            null
        }

        val relatedArtists = relatedArtistsJob.await()
        val seedArtistNamesLower = rotatedSeeds.map { SmartQueueFilter.extractPrimaryArtist(it.name) }.toSet()
        val relatedTracksJob = async(Dispatchers.IO) {
            relatedArtists.shuffled(rng).take(4).map { rel ->
                async(Dispatchers.IO) {
                    withTimeoutOrNull(3_200L) {
                        catalogAggregator.getOfficialTopTracksForArtist(rel.id, rel.name, limit = 5)
                    }.orEmpty()
                }
            }.awaitAll().flatten()
        }

        val becauseShelvesData = becauseYouLikeJobs.awaitAll()
        val rawSeedPool = RecommendationQualityFilter.filterTracks(officialArtistJobs.awaitAll().flatten().shuffled(rng))
        val seedPool = MupaHomeTasteEngine.curateShelf(
            candidates = rawSeedPool,
            skippedTrackIds = skippedIds,
            avoidArtistNamesLower = avoidArtists,
            heardTrackKeys = heardKeys,
            maxPerArtist = 2,
            limit = 12,
            freshRatio = 0.50f,
        )
        val relatedPool = MupaHomeTasteEngine.curateShelf(
            candidates = RecommendationQualityFilter.filterTracks(relatedTracksJob.await().shuffled(rng)),
            skippedTrackIds = skippedIds,
            avoidArtistNamesLower = avoidArtists,
            heardTrackKeys = heardKeys,
            excludedArtistsLower = seedArtistNamesLower,
            maxPerArtist = 1,
            limit = 12,
            freshRatio = 0.80f,
        )
        val chartPool = MupaHomeTasteEngine.curateShelf(
            candidates = RecommendationQualityFilter.filterTracks(liveChartJob.await().shuffled(rng)),
            skippedTrackIds = skippedIds,
            avoidArtistNamesLower = avoidArtists,
            heardTrackKeys = heardKeys,
            maxPerArtist = 1,
            limit = 12,
            freshRatio = 0.70f,
        )
        val moodPool = moodJob?.await()?.let { raw ->
            MupaHomeTasteEngine.curateShelf(
                candidates = RecommendationQualityFilter.filterTracks(raw.shuffled(rng)),
                skippedTrackIds = skippedIds,
                avoidArtistNamesLower = avoidArtists,
                heardTrackKeys = heardKeys,
                maxPerArtist = 2,
                limit = 14,
                freshRatio = 0.70f,
            )
        }.orEmpty()
        val lbResult = listenBrainzJob?.await()
        val lbTracks = lbResult?.third?.let { raw ->
            MupaHomeTasteEngine.curateShelf(
                candidates = RecommendationQualityFilter.filterTracks(raw),
                skippedTrackIds = skippedIds,
                avoidArtistNamesLower = avoidArtists,
                heardTrackKeys = heardKeys,
                maxPerArtist = 1,
                limit = 10,
                freshRatio = 0.85f,
            )
        }.orEmpty()

        val becauseAllTracks = becauseShelvesData.flatMap { it.second }
        val combinedHeroCandidates = if (moodId == "for_you") {
            // Tangga lagu global hanya mengisi mix pendengar yang riwayatnya masih kosong.
            becauseAllTracks.take(6) + seedPool.take(6) + relatedPool.take(6) + lbTracks.take(4) +
                if (heardKeys.size < MIN_HEARD_FOR_PERSONAL_MIX) chartPool else emptyList()
        } else {
            moodPool + seedPool + chartPool + relatedPool
        }
        val heroTracks = MupaHomeTasteEngine.curateShelf(
            candidates = combinedHeroCandidates,
            skippedTrackIds = skippedIds,
            avoidArtistNamesLower = avoidArtists,
            heardTrackKeys = heardKeys,
            maxPerArtist = 2,
            limit = 12,
            freshRatio = 0.65f,
        )

        if (heroTracks.isEmpty() && seedPool.isEmpty() && chartPool.isEmpty()) {
            return@coroutineScope Result.failure(
                IllegalStateException("Tidak dapat memuat katalog streaming. Periksa koneksi internetmu."),
            )
        }
        (heroTracks + becauseAllTracks + seedPool + relatedPool + lbTracks + moodPool + chartPool)
            .forEach { cachedStreamingCollection[it.id] = it }

        val hero = Playlist(
            id = "shelf_mix_mupa",
            title = "Mix Mupa",
            subtitle = when {
                recencySongSeeds.isNotEmpty() ->
                    "Racikan adaptif dari ${rotatedSeeds.take(2).joinToString(" & ") { it.name }} & riwayat terbaru"
                selectedArtists.isNotEmpty() ->
                    "Racikan segar dari ${rotatedSeeds.take(2).joinToString(" & ") { it.name }}"
                else -> "Racikan harian untukmu"
            },
            tracks = heroTracks.ifEmpty { seedPool.ifEmpty { chartPool }.take(12) },
            isSystemGenerated = true,
        )

        val rawShelves = if (moodId == "for_you") {
            buildList {
                // Rak "Karena Kamu Suka [Lagu]" dari grafik neural YouTube Music
                becauseShelvesData.forEachIndexed { idx, (seedTrack, tracks) ->
                    if (tracks.size >= 4) {
                        add(
                            Playlist(
                                id = "shelf_because_$idx",
                                title = "Karena Kamu Suka ${seedTrack.title}",
                                subtitle = "Lagu sefrekuensi dari ${seedTrack.artistName} · 70% temuan baru",
                                tracks = tracks,
                                isSystemGenerated = true,
                            ),
                        )
                    }
                }
                // Rak "Mirip [Artis]" (hanya artis lain yang sefrekuensi, 1 lagu/artis)
                if (relatedPool.size >= 4) {
                    val anchorArtist = rotatedSeeds.firstOrNull()?.name ?: "Seleramu"
                    add(
                        Playlist(
                            id = "shelf_more_like_artist",
                            title = "Mirip $anchorArtist",
                            subtitle = "Dari artis serupa seperti ${relatedArtists.take(2).joinToString(" & ") { it.name }}",
                            tracks = relatedPool,
                            isSystemGenerated = true,
                        ),
                    )
                }
                // Rak ListenBrainz (Weekly Exploration jika login, atau Fresh Releases global anti-bubble!)
                if (lbResult != null && lbTracks.size >= 3) {
                    add(
                        Playlist(
                            id = "shelf_listenbrainz",
                            title = lbResult.first,
                            subtitle = lbResult.second,
                            tracks = lbTracks,
                            isSystemGenerated = true,
                        ),
                    )
                }
                // Rak dari artis favoritmu
                if (seedPool.size >= 4) {
                    add(
                        Playlist(
                            id = "shelf_for_you",
                            title = "Dari Artis Pilihanmu",
                            subtitle = "Rilisan resmi ${rotatedSeeds.take(3).joinToString(", ") { it.name }}",
                            tracks = seedPool,
                            isSystemGenerated = true,
                        ),
                    )
                }
                // Rak tangga lagu live
                if (chartPool.isNotEmpty()) {
                    add(
                        Playlist(
                            id = "shelf_trending",
                            title = "Sedang Hangat",
                            subtitle = "Tangga lagu & temuan populer hari ini",
                            tracks = chartPool,
                            isSystemGenerated = true,
                        ),
                    )
                }
            }
        } else {
            listOf(
                Playlist(
                    id = "shelf_mood_primary",
                    title = moodTitle,
                    subtitle = moodSub,
                    tracks = moodPool,
                    isSystemGenerated = true,
                ),
                Playlist(
                    id = "shelf_mood_charts",
                    title = "Pilihan Populer",
                    subtitle = "Lagu unggulan yang pas dengan mood ini",
                    tracks = chartPool.ifEmpty { relatedPool },
                    isSystemGenerated = true,
                ),
                Playlist(
                    id = "shelf_mood_artists",
                    title = "Dari Artis Favoritmu",
                    subtitle = rotatedSeeds.take(3).joinToString(", ") { it.name },
                    tracks = seedPool,
                    isSystemGenerated = true,
                ),
            )
        }

        val dedupedShelves = ShelfComposer.compose(
            shelves = rawShelves,
            excludedTrackIds = emptySet(),
            maxPerShelf = ShelfComposer.DEFAULT_MAX_ITEMS_PER_SHELF,
            maxShelves = 5,
        )
        Result.success(
            DynamicHomeBundle(
                playlists = listOf(hero) + dedupedShelves,
                relatedArtists = relatedArtists,
            ),
        )
    }

    private companion object {
        const val MIN_HEARD_FOR_PERSONAL_MIX = 10
    }
}
