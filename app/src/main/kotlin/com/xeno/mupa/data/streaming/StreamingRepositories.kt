package com.xeno.mupa.data.streaming

import android.content.Context
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.RecommendationQualityFilter
import com.xeno.mupa.core.model.ShelfComposer
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.fake.FakeArtistRepository
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.engine.local.LocalTrackItem
import com.xeno.mupa.engine.local.MixMupaLocalRecommender
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.SwrCache
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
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
        runCatching {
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
        runCatching {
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
        val selectedArtists = artistRepository.getArtistsByIds(seedArtistIds).getOrDefault(emptyList())
        val fallbackArtists = listOf(
            Artist(id = "seed_tulus", name = "Tulus"),
            Artist(id = "seed_hindia", name = "Hindia"),
            Artist(id = "seed_bernadya", name = "Bernadya"),
        )
        val activeSeeds = selectedArtists.ifEmpty { fallbackArtists }
        // Rotasi artis agar rekomendasi selalu terasa segar tiap hari / tiap segarkan
        val rotatedSeeds = activeSeeds.shuffled(rng).take(4)

        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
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
            else -> {
                val timeQueries = when (hour) {
                    in 4..10 -> listOf("Morning Acoustic Pop", "Fresh Indie Pop", "Feel Good Pop Hits", "Pop Indonesia Pagi")
                    in 11..16 -> listOf("Top Pop Hits Global", "Indie Nusantara Populer", "Upbeat Chill Pop", "Pop R&B Terbaru")
                    in 17..20 -> listOf("Sunset Chill R&B", "Golden Hour Indie Pop", "Pop Indonesia Galau Hangat", "Alternative Pop Chill")
                    else -> listOf("Late Night Chill R&B", "Midnight Lo-Fi Pop", "Acoustic Night Indonesia", "Dreamy Slow Pop")
                }
                Triple("Temuan Segar", "Dipilih sesuai suasana waktu & seleramu", timeQueries)
            }
        }

        val pickedMoodQuery1 = moodQueries[kotlin.math.abs(rotationSeed) % moodQueries.size]
        val pickedMoodQuery2 = moodQueries[kotlin.math.abs(rotationSeed + 1) % moodQueries.size]

        // 1. Lagu RESMI & ORI dari artis favorit pengguna (via Deezer Official Top + iTunes Official Lookup)
        val officialArtistJobs = rotatedSeeds.map { artist ->
            async(Dispatchers.IO) {
                val official = catalogAggregator.getOfficialTopTracksForArtist(artist.id, artist.name, limit = 10)
                if (official.size >= 4) {
                    official
                } else {
                    innerTubeProvider.searchTracks("${artist.name} official audio", limit = 8)
                        .getOrDefault(emptyList())
                }
            }
        }

        // 2. Artis serupa dari Deezer /artist/{id}/related + lagu resmi mereka untuk penemuan baru
        val relatedArtistsJob = async(Dispatchers.IO) {
            catalogAggregator.getRelatedArtistsForSeeds(rotatedSeeds, limit = 10)
        }

        // 3. Chart global live Deezer (berubah tiap hari!)
        val liveChartJob = async(Dispatchers.IO) {
            catalogAggregator.getLiveChartTracks(limit = 20)
        }

        // 4. Penemuan berbasis suasana/mood yang berotasi
        val moodJob1 = async(Dispatchers.IO) {
            catalogAggregator.searchTracksMerged(pickedMoodQuery1, limit = 16).getOrDefault(emptyList())
        }
        val moodJob2 = async(Dispatchers.IO) {
            innerTubeProvider.searchTracks(pickedMoodQuery2, limit = 14).getOrDefault(emptyList())
        }

        val relatedArtists = relatedArtistsJob.await()
        // Ambil lagu top dari 2 artis serupa secara acak agar user terus menemukan lagu baru yang pas selera!
        val relatedTracksJob = async(Dispatchers.IO) {
            relatedArtists.shuffled(rng).take(2).flatMap { rel ->
                catalogAggregator.getOfficialTopTracksForArtist(rel.id, rel.name, limit = 6)
            }
        }

        val seedPool = RecommendationQualityFilter.filterTracks(
            officialArtistJobs.awaitAll().flatten().shuffled(rng),
        )
        val relatedPool = RecommendationQualityFilter.filterTracks(
            relatedTracksJob.await().shuffled(rng),
        )
        val chartPool = RecommendationQualityFilter.filterTracks(
            liveChartJob.await().shuffled(rng),
        )
        val moodPool = RecommendationQualityFilter.filterTracks(
            (moodJob1.await() + moodJob2.await()).shuffled(rng),
        )

        val combined = RecommendationQualityFilter.filterTracks(
            if (moodId == "for_you") {
                seedPool + relatedPool + moodPool + chartPool
            } else {
                moodPool + seedPool + chartPool + relatedPool
            },
        )

        if (combined.isEmpty()) {
            return@coroutineScope Result.failure(
                IllegalStateException("Tidak dapat memuat katalog streaming. Periksa koneksi internetmu."),
            )
        }
        combined.forEach { cachedStreamingCollection[it.id] = it }

        val heroTracks = combined.take(12)
        val hero = Playlist(
            id = "shelf_mix_mupa",
            title = "Mix Mupa",
            subtitle = if (selectedArtists.isNotEmpty()) {
                "Racikan segar dari ${rotatedSeeds.take(2).joinToString(" & ") { it.name }}"
            } else {
                "Racikan harian untukmu"
            },
            tracks = heroTracks,
            isSystemGenerated = true,
        )

        val rawShelves = if (moodId == "for_you") {
            listOf(
                Playlist(
                    id = "shelf_for_you",
                    title = "Untukmu Hari Ini",
                    subtitle = if (selectedArtists.isNotEmpty()) {
                        "Rilisan resmi ${rotatedSeeds.take(3).joinToString(", ") { it.name }}"
                    } else {
                        "Pilihan artis populer"
                    },
                    tracks = seedPool,
                    isSystemGenerated = true,
                ),
                Playlist(
                    id = "shelf_discover",
                    title = if (relatedPool.size >= 4) "Mirip Seleramu" else moodTitle,
                    subtitle = if (relatedPool.size >= 4) {
                        "Dari artis serupa seperti ${relatedArtists.take(2).joinToString(" & ") { it.name }}"
                    } else {
                        moodSub
                    },
                    tracks = if (relatedPool.size >= 4) relatedPool + moodPool else moodPool,
                    isSystemGenerated = true,
                ),
                Playlist(
                    id = "shelf_trending",
                    title = "Sedang Hangat",
                    subtitle = "Tangga lagu & temuan segar hari ini",
                    tracks = chartPool.ifEmpty { moodPool },
                    isSystemGenerated = true,
                ),
            )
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
            maxShelves = 3,
        )
        Result.success(
            DynamicHomeBundle(
                playlists = listOf(hero) + dedupedShelves,
                relatedArtists = relatedArtists,
            ),
        )
    }
}
