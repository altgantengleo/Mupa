package com.xeno.mupa.data.stats

import android.content.Context
import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val events = mutableListOf<PlayEventRecord>()

    private val _stats = MutableStateFlow(computeSnapshot(emptyList()))
    val stats: StateFlow<ListeningStatsSnapshot> = _stats.asStateFlow()

    init {
        ioScope.launch {
            loadFromDisk()
        }
    }

    fun recordTrackPlay(track: Track) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            // Hindari duplikasi cepat bila lagu yang sama berulang dalam < 20 detik
            val last = events.lastOrNull()
            if (last != null && last.trackId == track.id && (now - last.startedAtMs) < 20_000L) {
                return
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
            val copy = events.toList()
            _stats.value = computeSnapshot(copy)
            persistAsync(copy)
        }
    }

    /**
     * Menambahkan detik mendengarkan aktual (hanya saat audio benar-benar diputar, bukan saat jeda/skip).
     */
    fun addListenedSeconds(track: Track, deltaSeconds: Int) {
        if (deltaSeconds <= 0) return
        val clampedDelta = deltaSeconds.coerceAtMost(120)
        val now = System.currentTimeMillis()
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
            val copy = events.toList()
            _stats.value = computeSnapshot(copy)
            persistAsync(copy)
        }
    }

    private fun loadFromDisk() {
        runCatching {
            if (!storeFile.exists()) return
            val parsed = json.decodeFromString<List<PlayEventRecord>>(storeFile.readText())
            synchronized(lock) {
                events.clear()
                events.addAll(parsed.takeLast(MAX_EVENTS))
                _stats.value = computeSnapshot(events.toList())
            }
        }
    }

    private fun persistAsync(snapshot: List<PlayEventRecord>) {
        ioScope.launch {
            runCatching {
                val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
                tmp.writeText(json.encodeToString(snapshot))
                if (!tmp.renameTo(storeFile)) {
                    storeFile.writeText(json.encodeToString(snapshot))
                    tmp.delete()
                }
            }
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

        var totalSec = 0
        for (rec in records) {
            totalSec += rec.durationSec
            cal.timeInMillis = rec.startedAtMs
            val key = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            secByDayKey[key] = (secByDayKey[key] ?: 0) + rec.durationSec
            activeDayKeys.add(key)

            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val bucket = when (hour) {
                in 5..10 -> 0
                in 11..14 -> 1
                in 15..18 -> 2
                else -> 3
            }
            timeBucketCounts[bucket]++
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

        // Top 5 Artis
        val topArtists = records
            .filter { it.artistName.isNotBlank() && !it.artistName.equals("Artis tidak dikenal", true) }
            .groupBy { it.artistName.trim().lowercase() }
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
        val topTracks = records
            .groupBy { it.trackId }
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

        return ListeningStatsSnapshot(
            dailyMinutesLast7Days = dailyStats,
            totalPlays = records.size,
            totalMinutes = totalSec / 60,
            weeklyMinutes = weeklyMinutes,
            streakDays = streak,
            topArtists = topArtists,
            topTracks = topTracks,
            recentlyPlayed = recentTracks.values.toList(),
            dominantTimeOfDay = dominantTime,
            firstEventEpochMs = records.firstOrNull()?.startedAtMs ?: 0L,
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
        const val MAX_EVENTS = 600
    }
}
