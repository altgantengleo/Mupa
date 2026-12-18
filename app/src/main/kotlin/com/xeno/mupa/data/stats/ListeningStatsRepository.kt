package com.xeno.mupa.data.stats

import android.content.Context
import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MupaTasteSignalHolder
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupPlayEventRecord(
    val trackId: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val artworkUrl: String? = null,
    val sourceType: String = AudioSourceType.STREAMING.name,
    val startedAtMs: Long,
    val durationSec: Int = 180,
)

@Serializable
private data class PlayEventRecord(
    val trackId: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val artworkUrl: String? = null,
    val sourceType: String = AudioSourceType.STREAMING.name,
    val startedAtMs: Long,
    val durationSec: Int = 180,
)

@Immutable
data class DayListeningStat(
    val dayLabel: String,
    val minutes: Int,
    val isToday: Boolean = false,
)

@Immutable
data class ArtistListeningStat(
    val artistName: String,
    val playCount: Int,
    val artworkUrl: String? = null,
)

@Immutable
data class TrackListeningStat(
    val track: Track,
    val playCount: Int,
)

@Immutable
data class GenreAffinity(
    val scene: MusicScene,
    val percentage: Int,
    val score: Float = 0f,
)

@Immutable
data class TasteProfileSnapshot(
    val topGenres: List<GenreAffinity> = emptyList(),
    val energyScore: Int = 60,
    val moodValence: Int = 55,
    val prefersSlowedOrSpedUp: Boolean = false,
    val tasteSignature: String = "Penjelajah Lintas Genre",
    val sceneTags: List<String> = listOf("#phonk", "#montagem", "#anime", "#indogalau"),
    val skippedTrackIds: Set<String> = emptySet(),
    val avoidArtistNamesLower: Set<String> = emptySet(),
    val recencySeedTracks: List<Track> = emptyList(),
    val recencyTopArtistNames: List<String> = emptyList(),
    val heardTrackKeys: Set<String> = emptySet(),
)

@Serializable
private data class TasteNegativeSignals(
    val skippedTrackIds: List<String> = emptyList(),
    val skippedSceneCounts: Map<String, Int> = emptyMap(),
    val skippedArtistCounts: Map<String, Int> = emptyMap(),
)

@Immutable
data class ListeningStatsSnapshot(
    val dailyMinutesLast7Days: List<DayListeningStat> = emptyList(),
    val totalPlays: Int = 0,
    val totalMinutes: Int = 0,
    val weeklyMinutes: Int = 0,
    val streakDays: Int = 0,
    val topArtists: List<ArtistListeningStat> = emptyList(),
    val topTracks: List<TrackListeningStat> = emptyList(),
    val recentlyPlayed: List<Track> = emptyList(),
    val dominantTimeOfDay: String = "Malam",
    val firstEventEpochMs: Long = 0L,
    // v3.3 Mupa Wrapped deep local analytics (100% on-device)
    val uniqueTrackCount: Int = 0,
    val uniqueArtistCount: Int = 0,
    val weekdayMinutes: List<Int> = List(7) { 0 }, // 0=Sen .. 6=Min
    val hourlyMinutes: List<Int> = List(24) { 0 }, // 0..23
    val peakHour: Int = 21,
    val favoriteWeekdayLabel: String = "Sabtu",
    val longestStreakDays: Int = 0,
    val obsessionTrack: TrackListeningStat? = null,
    val obsessionSingleDayPlays: Int = 0,
    val explorationScore: Int = 50,
    val loyaltyScore: Int = 50,
    val personaTitle: String = "Penjelajah Nada",
    val personaTagline: String = "Setiap lagu punya cerita tersendiri di telingamu.",
    val personaAuraArgb: List<Long> = listOf(0xFFFF5A3C, 0xFFFFB067, 0xFF7C3AED),
    // v3.6 On-Device Taste Profile Engine (selera genre, energi, suasana, skip persisten)
    val tasteProfile: TasteProfileSnapshot = TasteProfileSnapshot(),
)

/**
 * Penyimpanan statistik mendengarkan lokal (100% di perangkat, tanpa login/server).
 * Menyimpan hingga 600 riwayat putar terakhir secara atomik di JSON (`mupa_listening_stats.json`)
 * dan menghitung grafik 7 hari, streak, top artis, top lagu, serta recap bulanan secara reaktif.
 */
@Singleton
class ListeningStatsRepository @Inject constructor(
    @ApplicationContext appContext: Context,
) {
    private val storeFile = File(appContext.filesDir, "mupa_listening_stats.json")
    private val signalsFile = File(appContext.filesDir, "mupa_taste_signals.json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val lock = Any()

    private val events = mutableListOf<PlayEventRecord>()
    private val skippedTrackIds = LinkedHashSet<String>()
    private val skippedSceneCounts = HashMap<String, Int>()
    private val skippedArtistCounts = HashMap<String, Int>()

    private var snapshotDebounceJob: Job? = null
    private var pendingPersistEvents = false
    private var pendingPersistSignals = false

    private val _stats = MutableStateFlow(computeSnapshot(emptyList()))
    val stats: StateFlow<ListeningStatsSnapshot> = _stats.asStateFlow()

    init {
        ioScope.launch {
            loadFromDisk()
        }
    }

    /**
     * v6.3.9 Zero-Delay Heavy-Data Engine:
     * Menggabungkan (coalesce) beberapa mutasi cepat (Next/Prev beruntun) dalam jendela 450 ms,
     * lalu menghitung snapshot (hingga 2.500 event) & menulis JSON HANYA 1x di Dispatchers.IO.
     * Hasil: 0 ms beban Main Thread saat ganti lagu meski riwayat penuh!
     */
    private fun scheduleSnapshotAndPersistOnIo(
        persistEvents: Boolean = false,
        persistSignals: Boolean = false,
    ) {
        if (persistEvents) pendingPersistEvents = true
        if (persistSignals) pendingPersistSignals = true
        snapshotDebounceJob?.cancel()
        snapshotDebounceJob = ioScope.launch {
            delay(SNAPSHOT_DEBOUNCE_MS)
            val eventsCopy: List<PlayEventRecord>
            val signalsCopy: TasteNegativeSignals?
            val shouldPersistEvents: Boolean
            synchronized(lock) {
                eventsCopy = events.toList()
                shouldPersistEvents = pendingPersistEvents
                pendingPersistEvents = false
                signalsCopy = if (pendingPersistSignals) {
                    pendingPersistSignals = false
                    TasteNegativeSignals(
                        skippedTrackIds = skippedTrackIds.toList(),
                        skippedSceneCounts = skippedSceneCounts.toMap(),
                        skippedArtistCounts = skippedArtistCounts.toMap(),
                    )
                } else {
                    null
                }
            }
            _stats.value = computeSnapshot(eventsCopy)
            if (shouldPersistEvents) {
                writeEventsToDisk(eventsCopy)
            }
            if (signalsCopy != null) {
                writeSignalsToDisk(signalsCopy)
            }
        }
    }

    fun recordTrackPlay(track: Track) {
        val now = System.currentTimeMillis()
        ioScope.launch {
            var mutated = false
            synchronized(lock) {
                // Hindari duplikasi cepat bila lagu yang sama berulang dalam < 20 detik
                val last = events.lastOrNull()
                if (last != null && last.trackId == track.id && (now - last.startedAtMs) < 20_000L) {
                    return@synchronized
                }
                // Mulai dari 0 detik: durasi benar-benar dihitung dari waktu putar aktual (addListenedSeconds),
                // bukan langsung menjumlahkan panjang penuh lagu saat baru mulai/di-skip!
                events.add(
                    PlayEventRecord(
                        trackId = track.id,
                        title = track.title,
                        artistName = track.artistName,
                        albumTitle = track.albumTitle,
                        artworkUrl = track.artworkUrl,
                        sourceType = track.sourceType.name,
                        startedAtMs = now,
                        durationSec = 0,
                    ),
                )
                if (events.size > MAX_EVENTS) {
                    events.subList(0, events.size - MAX_EVENTS).clear()
                }
                mutated = true
            }
            if (mutated) {
                scheduleSnapshotAndPersistOnIo(persistEvents = true)
            }
        }
    }

    /**
     * Menambahkan detik mendengarkan aktual (hanya saat audio benar-benar diputar, bukan saat jeda/skip).
     */
    fun addListenedSeconds(track: Track, deltaSeconds: Int) {
        if (deltaSeconds <= 0) return
        val clampedDelta = deltaSeconds.coerceAtMost(120)
        val now = System.currentTimeMillis()
        ioScope.launch {
            synchronized(lock) {
                val lastIdx = events.indexOfLast { it.trackId == track.id }
                if (lastIdx >= 0 && (now - events[lastIdx].startedAtMs) < 3_600_000L) {
                    val cur = events[lastIdx]
                    events[lastIdx] = cur.copy(durationSec = (cur.durationSec + clampedDelta).coerceAtMost(14_400))
                } else {
                    events.add(
                        PlayEventRecord(
                            trackId = track.id,
                            title = track.title,
                            artistName = track.artistName,
                            albumTitle = track.albumTitle,
                            artworkUrl = track.artworkUrl,
                            sourceType = track.sourceType.name,
                            startedAtMs = now,
                            durationSec = clampedDelta,
                        ),
                    )
                    if (events.size > MAX_EVENTS) {
                        events.subList(0, events.size - MAX_EVENTS).clear()
                    }
                }
            }
            scheduleSnapshotAndPersistOnIo(persistEvents = true)
        }
    }

    /**
     * Mupa v3.6.0: Mencatat skip cepat (< 15 dtk) secara persisten agar Taste Profile & Radio makin paham apa yang tidak disukai.
     */
    fun recordQuickSkip(track: Track) {
        ioScope.launch {
            val scene = MupaTasteClassifier.classifyScene(track.title, track.artistName, track.albumTitle)
            val primaryArtist = com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(track.artistName)
            synchronized(lock) {
                skippedTrackIds.add(track.id)
                while (skippedTrackIds.size > 60) {
                    val oldest = skippedTrackIds.firstOrNull() ?: break
                    skippedTrackIds.remove(oldest)
                }
                skippedSceneCounts[scene.name] = ((skippedSceneCounts[scene.name] ?: 0) + 1).coerceAtMost(50)
                if (primaryArtist.isNotEmpty()) {
                    skippedArtistCounts[primaryArtist] = ((skippedArtistCounts[primaryArtist] ?: 0) + 1).coerceAtMost(30)
                }
            }
            scheduleSnapshotAndPersistOnIo(persistSignals = true)
        }
    }

    fun exportPlayEventsForBackup(): List<BackupPlayEventRecord> = synchronized(lock) {
        events.map { e ->
            BackupPlayEventRecord(
                trackId = e.trackId,
                title = e.title,
                artistName = e.artistName,
                albumTitle = e.albumTitle,
                artworkUrl = e.artworkUrl,
                sourceType = e.sourceType,
                startedAtMs = e.startedAtMs,
                durationSec = e.durationSec,
            )
        }
    }

    fun restorePlayEventsFromBackup(
        incoming: List<BackupPlayEventRecord>,
        replaceExisting: Boolean = false,
    ) {
        if (incoming.isEmpty()) return
        val mapped = incoming.map { e ->
            PlayEventRecord(
                trackId = e.trackId,
                title = e.title,
                artistName = e.artistName,
                albumTitle = e.albumTitle,
                artworkUrl = e.artworkUrl,
                sourceType = e.sourceType,
                startedAtMs = e.startedAtMs,
                durationSec = e.durationSec.coerceIn(0, 14_400),
            )
        }
        synchronized(lock) {
            if (replaceExisting) {
                events.clear()
            }
            events.addAll(mapped)
            events.sortBy { it.startedAtMs }
            if (events.size > MAX_EVENTS) {
                events.subList(0, events.size - MAX_EVENTS).clear()
            }
            val copy = events.toList()
            _stats.value = computeSnapshot(copy)
            persistAsync(copy)
        }
    }

    /** v7.0.0 Artwork Self-Healing: perbaiki artworkUrl mati (/mupa_offline_covers/ dsb) di riwayat putar. */
    fun updateTrackArtworks(resolvedById: Map<String, String>): Int {
        if (resolvedById.isEmpty()) return 0
        var healedCount = 0
        synchronized(lock) {
            for (i in events.indices) {
                val e = events[i]
                val replacement = resolvedById[e.trackId]
                if (replacement != null &&
                    com.xeno.mupa.data.offline.OfflineDownloadRepository.isLocalFilePathMissing(e.artworkUrl)
                ) {
                    events[i] = e.copy(artworkUrl = replacement)
                    healedCount++
                }
            }
        }
        if (healedCount > 0) {
            ioScope.launch {
                scheduleSnapshotAndPersistOnIo(persistEvents = true)
            }
        }
        return healedCount
    }

    private fun loadFromDisk() {
        runCatching {
            if (signalsFile.exists()) {
                val parsedSig = json.decodeFromString<TasteNegativeSignals>(signalsFile.readText())
                synchronized(lock) {
                    skippedTrackIds.clear()
                    skippedTrackIds.addAll(parsedSig.skippedTrackIds.takeLast(60))
                    skippedSceneCounts.clear()
                    skippedSceneCounts.putAll(parsedSig.skippedSceneCounts)
                    skippedArtistCounts.clear()
                    skippedArtistCounts.putAll(parsedSig.skippedArtistCounts)
                }
            }
        }
        runCatching {
            if (!storeFile.exists()) return
            val parsed = json.decodeFromString<List<PlayEventRecord>>(storeFile.readText())
            synchronized(lock) {
                val coldStartEvents = events.toList()
                events.clear()
                events.addAll(parsed)
                if (coldStartEvents.isNotEmpty()) {
                    events.addAll(coldStartEvents)
                }
                while (events.size > MAX_EVENTS) events.removeAt(0)
                _stats.value = computeSnapshot(events.toList())
            }
        }
    }

    private fun writeSignalsToDisk(signals: TasteNegativeSignals) {
        runCatching {
            val encoded = json.encodeToString(signals)
            val tmp = File(signalsFile.parentFile, "${signalsFile.name}.tmp")
            tmp.writeText(encoded)
            if (!tmp.renameTo(signalsFile)) {
                signalsFile.writeText(encoded)
                tmp.delete()
            }
        }
    }

    private fun writeEventsToDisk(snapshot: List<PlayEventRecord>) {
        runCatching {
            val encoded = json.encodeToString(snapshot)
            val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
            tmp.writeText(encoded)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(encoded)
                tmp.delete()
            }
        }
    }

    private fun persistAsync(snapshot: List<PlayEventRecord>) {
        ioScope.launch {
            writeEventsToDisk(snapshot)
        }
    }

    private fun computeSnapshot(records: List<PlayEventRecord>): ListeningStatsSnapshot {
        val cal = Calendar.getInstance()
        val dayLabels = arrayOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")

        // Hitung 7 hari terakhir (dari 6 hari lalu -> hari ini)
        val dayKeys = mutableListOf<Triple<Int, String, Boolean>>() // (year*1000+dayOfYear, label, isToday)
        for (offset in 6 downTo 0) {
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
            val label = dayLabels[(c.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            dayKeys.add(Triple(key, label, offset == 0))
        }

        val secByDayKey = HashMap<Int, Int>()
        val activeDayKeys = HashSet<Int>()
        val timeBucketCounts = IntArray(4) // 0=Pagi, 1=Siang, 2=Sore, 3=Malam
        val secByWeekday = IntArray(7) // 0=Sen .. 6=Min
        val secByHour = IntArray(24) // 0..23
        val dayTrackCounts = HashMap<Pair<Int, String>, MutableList<PlayEventRecord>>()

        var totalSec = 0
        for (rec in records) {
            // Jika event baru tercatat tanpa delta detik (misal baru mulai putar), beri bobot minimal 30 dtk untuk distribusi jam/hari
            val weightSec = if (rec.durationSec > 0) rec.durationSec else 30
            totalSec += rec.durationSec
            cal.timeInMillis = rec.startedAtMs
            val key = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            secByDayKey[key] = (secByDayKey[key] ?: 0) + rec.durationSec
            activeDayKeys.add(key)

            val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2..Sat=7
            val mondayIdx = if (dow == Calendar.SUNDAY) 6 else (dow - Calendar.MONDAY).coerceIn(0, 6)
            secByWeekday[mondayIdx] += weightSec

            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            secByHour[hour] += weightSec
            val bucket = when (hour) {
                in 5..10 -> 0
                in 11..14 -> 1
                in 15..18 -> 2
                else -> 3
            }
            timeBucketCounts[bucket]++
            dayTrackCounts.getOrPut(key to rec.trackId) { mutableListOf() }.add(rec)
        }

        val dailyStats = dayKeys.map { (key, label, isToday) ->
            val sec = secByDayKey[key] ?: 0
            val mins = if (sec >= 30) (sec + 30) / 60 else 0
            DayListeningStat(dayLabel = label, minutes = mins, isToday = isToday)
        }
        val weeklyMinutes = dailyStats.sumOf { it.minutes }

        // Hitung streak harian berturut-turut mulai hari ini (atau kemarin jika hari ini belum putar)
        var streak = 0
        val checkCal = Calendar.getInstance()
        val todayKey = checkCal.get(Calendar.YEAR) * 1000 + checkCal.get(Calendar.DAY_OF_YEAR)
        if (todayKey !in activeDayKeys) {
            checkCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        while (true) {
            val k = checkCal.get(Calendar.YEAR) * 1000 + checkCal.get(Calendar.DAY_OF_YEAR)
            if (k in activeDayKeys) {
                streak++
                checkCal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }

        // Hitung rekor streak terpanjang sepanjang riwayat lokal
        val sortedActiveEpochDays = records
            .map { (it.startedAtMs / 86_400_000L).toInt() }
            .distinct()
            .sorted()
        var longestStreak = 0
        var runStreak = 0
        var prevEpochDay = Int.MIN_VALUE
        for (d in sortedActiveEpochDays) {
            runStreak = if (d == prevEpochDay + 1) runStreak + 1 else 1
            if (runStreak > longestStreak) longestStreak = runStreak
            prevEpochDay = d
        }
        longestStreak = maxOf(longestStreak, streak)

        // Top 5 Artis
        val groupedArtists = records
            .filter { it.artistName.isNotBlank() && !it.artistName.equals("Artis tidak dikenal", true) }
            .groupBy { it.artistName.trim().lowercase() }
        val topArtists = groupedArtists
            .values
            .map { grp ->
                val latest = grp.last()
                ArtistListeningStat(
                    artistName = latest.artistName.trim(),
                    playCount = grp.size,
                    artworkUrl = grp.lastOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                )
            }
            .sortedByDescending { it.playCount }
            .take(5)

        // Top 5 Lagu
        val groupedTracks = records.groupBy { it.trackId }
        val topTracks = groupedTracks
            .values
            .map { grp ->
                val latest = grp.last()
                TrackListeningStat(
                    track = latest.toTrack(playCount = grp.size),
                    playCount = grp.size,
                )
            }
            .sortedByDescending { it.playCount }
            .take(5)

        // Momen paling obsesi: 1 lagu yang paling sering diputar dalam 1 hari
        val obsessionEntry = dayTrackCounts.values.maxByOrNull { it.size }
        val obsessionTrackStat = obsessionEntry?.takeIf { it.isNotEmpty() }?.let { grp ->
            TrackListeningStat(
                track = grp.last().toTrack(playCount = grp.size),
                playCount = grp.size,
            )
        }
        val obsessionSingleDayPlays = obsessionEntry?.size ?: 0

        // Baru Diputar (unik, terbaru di depan)
        val recentTracks = LinkedHashMap<String, Track>()
        for (rec in records.asReversed()) {
            if (!recentTracks.containsKey(rec.trackId)) {
                recentTracks[rec.trackId] = rec.toTrack(playCount = 1)
                if (recentTracks.size >= 20) break
            }
        }

        val bucketNames = arrayOf("Pagi", "Siang", "Sore", "Malam")
        val dominantIdx = timeBucketCounts.indices.maxByOrNull { timeBucketCounts[it] } ?: 3
        val dominantTime = if (records.isEmpty()) "Malam" else bucketNames[dominantIdx]

        val weekdayMinutesList = secByWeekday.map { s -> if (s > 0) ((s + 30) / 60).coerceAtLeast(1) else 0 }
        val hourlyMinutesList = secByHour.map { s -> if (s > 0) ((s + 30) / 60).coerceAtLeast(1) else 0 }
        val peakHour = secByHour.indices.maxByOrNull { secByHour[it] } ?: 21
        val fullWeekdayNames = arrayOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
        val favWeekdayIdx = secByWeekday.indices.maxByOrNull { secByWeekday[it] } ?: 5
        val favoriteWeekdayLabel = if (records.isEmpty()) "Sabtu" else fullWeekdayNames[favWeekdayIdx]

        val uniqueTracks = groupedTracks.size
        val uniqueArtists = groupedArtists.size
        val totalPlays = records.size
        val explorationScore = if (totalPlays == 0) {
            50
        } else {
            ((uniqueTracks.toFloat() / totalPlays.toFloat()) * 100f).toInt().coerceIn(12, 99)
        }
        val topArtistShare = if (totalPlays > 0 && topArtists.isNotEmpty()) {
            (topArtists.first().playCount.toFloat() / totalPlays.toFloat())
        } else {
            0.35f
        }
        val loyaltyScore = ((topArtistShare * 140f) + (100 - explorationScore) * 0.45f).toInt().coerceIn(18, 99)

        // Mesin Persona Musik Mupa Wrapped 3.3 berbasis kebiasaan nyata pengguna
        val (personaTitle, personaTagline, personaAura) = when {
            records.isEmpty() -> Triple(
                "Penjelajah Baru",
                "Putar beberapa lagu favoritmu untuk membangunkan aura Mupa Wrapped.",
                listOf(0xFFFF5A3C, 0xFFFFB067, 0xFF7C3AED),
            )
            peakHour >= 22 || peakHour <= 4 -> Triple(
                "Penjaga Tengah Malam",
                "Saat dunia mulai sunyi, telingamu justru paling hidup bersama musik.",
                listOf(0xFF7C3AED, 0xFF38BDF8, 0xFFF43F5E),
            )
            loyaltyScore >= 72 -> Triple(
                "Loyalis Garis Keras",
                "Sekali jatuh cinta pada satu artis atau lagu, kamu sanggup mengulangnya tanpa bosan.",
                listOf(0xFFFF5A3C, 0xFFEC4899, 0xFFF59E0B),
            )
            explorationScore >= 72 -> Triple(
                "Kolektor Eksploratif",
                "Selalu haus warna baru—daftar putarmu penuh kejutan dari lintas artis.",
                listOf(0xFF10B981, 0xFF06B6D4, 0xFF6366F1),
            )
            peakHour in 5..10 -> Triple(
                "Penggerak Fajar",
                "Ritme pagimu selalu dimulai dengan energi positif dan alunan jernih.",
                listOf(0xFFF59E0B, 0xFFFF5A3C, 0xFF38BDF8),
            )
            else -> Triple(
                "Kurator Senja",
                "Penikmat suasana sore hingga malam dengan selera kurasi yang seimbang dan hangat.",
                listOf(0xFFFF6B4A, 0xFFA855F7, 0xFF3B82F6),
            )
        }

        // Mupa v3.6.0: On-Device Taste Profile Engine (belajar genre, energi, suasana, & preferensi versi)
        val sceneScores = HashMap<MusicScene, Float>()
        var variantCount = 0
        for (rec in records) {
            val scene = MupaTasteClassifier.classifyScene(rec.title, rec.artistName, rec.albumTitle)
            // Bobot: durasi dengar nyata + bonus tuntas (>= 90 dtk), penalti jika cepat di-skip (< 15 dtk)
            val baseWeight = when {
                rec.durationSec >= 90 -> 2.4f + (rec.durationSec / 90f).coerceAtMost(4.0f)
                rec.durationSec >= 25 -> 1.2f
                rec.durationSec in 1..14 -> 0.25f
                else -> 0.8f
            }
            sceneScores[scene] = (sceneScores[scene] ?: 0f) + baseWeight
            val lowerT = rec.title.lowercase()
            if (lowerT.contains("slowed") || lowerT.contains("sped up") || lowerT.contains("hardtekk")) {
                variantCount++
            }
        }
        // Terapkan penalti ringan dari skip cepat persisten
        for ((sceneName, skipCnt) in skippedSceneCounts) {
            val sc = runCatching { MusicScene.valueOf(sceneName) }.getOrNull() ?: continue
            val cur = sceneScores[sc] ?: continue
            sceneScores[sc] = (cur - skipCnt * 0.65f).coerceAtLeast(0.1f)
        }
        val totalSceneScore = sceneScores.values.sum().coerceAtLeast(0.01f)
        val topGenres = sceneScores.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (scene, sc) ->
                GenreAffinity(
                    scene = scene,
                    percentage = ((sc / totalSceneScore) * 100f).toInt().coerceIn(1, 100),
                    score = sc,
                )
            }
        val energyScore = if (topGenres.isEmpty()) {
            62
        } else {
            val weighted = topGenres.sumOf { (it.scene.energyWeight * it.score).toDouble() } /
                topGenres.sumOf { it.score.toDouble() }.coerceAtLeast(0.01)
            weighted.toInt().coerceIn(10, 99)
        }
        val moodValence = if (topGenres.isEmpty()) {
            54
        } else {
            val weighted = topGenres.sumOf { (it.scene.valenceWeight * it.score).toDouble() } /
                topGenres.sumOf { it.score.toDouble() }.coerceAtLeast(0.01)
            weighted.toInt().coerceIn(10, 99)
        }
        val prefersSlowed = records.isNotEmpty() && (variantCount.toFloat() / records.size.toFloat()) >= 0.16f
        val tasteSignature = when {
            topGenres.isEmpty() -> "Penjelajah Lintas Genre"
            topGenres.size >= 2 -> "${topGenres[0].scene.label.substringBefore(" &")} × ${topGenres[1].scene.label.substringBefore(" &")}"
            else -> "Pecinta ${topGenres[0].scene.label}"
        }
        val sceneTags = buildList {
            topGenres.take(4).forEach { add(it.scene.tag) }
            listOf("#phonk", "#montagem", "#anime", "#indogalau", "#chill").forEach { fallback ->
                if (fallback !in this && size < 5) add(fallback)
            }
        }
        // v4.1.0 Dynamic Taste Profile V2: Exponential Recency Decay + Artist Skip Avoidance
        val nowMs = System.currentTimeMillis()
        val avoidArtists = skippedArtistCounts.filterValues { it >= 3 }.keys.toSet()
        val recencyTrackScores = HashMap<String, Pair<Double, Track>>()
        val recencyArtistScores = HashMap<String, Pair<Double, String>>()
        val heardKeys = HashSet<String>()
        for (rec in records) {
            val ageDays = ((nowMs - rec.startedAtMs).coerceAtLeast(0L)).toDouble() / 86_400_000.0
            if (ageDays > 90.0) continue
            val tr = rec.toTrack(playCount = 1)
            heardKeys.add(com.xeno.mupa.core.model.SmartQueueFilter.canonicalTrackKey(tr, preserveOfficialVariants = false))
            val weight = com.xeno.mupa.data.streaming.MupaHomeTasteEngine.computeRecencyWeight(ageDays, rec.durationSec)
            if (weight <= 0.0) continue
            if (tr.sourceType == AudioSourceType.STREAMING && tr.id !in skippedTrackIds) {
                val pArtist = com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(tr.artistName)
                if (pArtist !in avoidArtists) {
                    val prev = recencyTrackScores[tr.id]
                    recencyTrackScores[tr.id] = ((prev?.first ?: 0.0) + weight) to tr
                }
            }
            val cleanArt = rec.artistName.trim()
            val primaryArtKey = com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(cleanArt)
            if (primaryArtKey.isNotEmpty() && primaryArtKey !in avoidArtists &&
                !cleanArt.equals("Artis tidak dikenal", true) && !cleanArt.equals("Artis Tidak Diketahui", true)
            ) {
                val prevA = recencyArtistScores[primaryArtKey]
                recencyArtistScores[primaryArtKey] = ((prevA?.first ?: 0.0) + weight) to (prevA?.second ?: cleanArt)
            }
        }
        val recencySeeds = recencyTrackScores.values
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(it.artistName).ifEmpty { it.id } }
            .take(6)
        val recencyTopArtists = recencyArtistScores.values
            .sortedByDescending { it.first }
            .map { it.second }
            .take(8)

        val tasteProfile = TasteProfileSnapshot(
            topGenres = topGenres,
            energyScore = energyScore,
            moodValence = moodValence,
            prefersSlowedOrSpedUp = prefersSlowed,
            tasteSignature = tasteSignature,
            sceneTags = sceneTags,
            skippedTrackIds = skippedTrackIds.toSet(),
            avoidArtistNamesLower = avoidArtists,
            recencySeedTracks = recencySeeds,
            recencyTopArtistNames = recencyTopArtists,
            heardTrackKeys = heardKeys,
        )

        // Sinkronkan sinyal ringan ke MupaTasteSignalHolder untuk Search Engine 2.0 tie-breaker
        MupaTasteSignalHolder.topSceneNames = topGenres.take(3).map { it.scene.name }.toSet()
        MupaTasteSignalHolder.topArtistNamesLower = topArtists.map { it.artistName.lowercase() }.toSet()
        MupaTasteSignalHolder.prefersSlowedOrSpedUp = prefersSlowed

        return ListeningStatsSnapshot(
            dailyMinutesLast7Days = dailyStats,
            totalPlays = totalPlays,
            totalMinutes = totalSec / 60,
            weeklyMinutes = weeklyMinutes,
            streakDays = streak,
            topArtists = topArtists,
            topTracks = topTracks,
            recentlyPlayed = recentTracks.values.toList(),
            dominantTimeOfDay = dominantTime,
            firstEventEpochMs = records.firstOrNull()?.startedAtMs ?: 0L,
            uniqueTrackCount = uniqueTracks,
            uniqueArtistCount = uniqueArtists,
            weekdayMinutes = weekdayMinutesList,
            hourlyMinutes = hourlyMinutesList,
            peakHour = peakHour,
            favoriteWeekdayLabel = favoriteWeekdayLabel,
            longestStreakDays = longestStreak,
            obsessionTrack = obsessionTrackStat,
            obsessionSingleDayPlays = obsessionSingleDayPlays,
            explorationScore = explorationScore,
            loyaltyScore = loyaltyScore,
            personaTitle = personaTitle,
            personaTagline = personaTagline,
            personaAuraArgb = personaAura,
            tasteProfile = tasteProfile,
        )
    }

    private fun PlayEventRecord.toTrack(playCount: Int): Track = Track(
        id = trackId,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationMs = durationSec * 1000L,
        artworkUrl = artworkUrl,
        sourceType = runCatching { AudioSourceType.valueOf(sourceType) }.getOrDefault(AudioSourceType.STREAMING),
        playCount = playCount,
        lastPlayedEpochMs = startedAtMs,
    )

    private companion object {
        const val MAX_EVENTS = 2500
        const val SNAPSHOT_DEBOUNCE_MS = 450L
    }
}
