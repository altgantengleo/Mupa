package com.xeno.mupa.data.stats

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

@Serializable
data class ListeningMonthTotal(val plays: Int = 0, val seconds: Long = 0L)

@Serializable
data class ArchivedDayTrack(
    val id: String,
    val title: String,
    val artistName: String,
    val artworkUrl: String? = null,
    val sourceType: String,
    val plays: Int = 1,
)

/** Satu hari di Jurnal Musik. [plays] menghitung semua pemutaran, [tracks] hanya lagu teratas hari itu. */
@Serializable
data class ArchivedDay(
    val plays: Int = 0,
    val seconds: Long = 0L,
    val tracks: List<ArchivedDayTrack> = emptyList(),
)

/**
 * Ringkasan pemutaran yang sudah keluar dari riwayat rinci (`MAX_EVENTS` terakhir), supaya total,
 * menit, dan runtunan hari tidak ikut hilang. [lastArchivedKey] mencegah hitungan ganda bila aplikasi
 * mati setelah ringkasan ditulis tetapi sebelum riwayat rinci ditulis.
 */
@Serializable
data class ListeningArchive(
    val months: Map<String, ListeningMonthTotal> = emptyMap(),
    val activeDays: List<Int> = emptyList(),
    val firstEventMs: Long = 0L,
    val lastEventMs: Long = 0L,
    val lastArchivedKey: String? = null,
    val days: Map<Int, ArchivedDay> = emptyMap(),
    /** Detik mendengarkan per jam (0..23) untuk tiap tahun. */
    val hours: Map<Int, List<Long>> = emptyMap(),
) {
    val plays: Int get() = months.values.sumOf { it.plays }
    val seconds: Long get() = months.values.sumOf { it.seconds }

    fun covers(epochMs: Long): Boolean = months.isNotEmpty() && epochMs in firstEventMs..lastEventMs

    fun plus(trackId: String, startedAtMs: Long, durationSec: Int, track: ArchivedDayTrack? = null): ListeningArchive {
        val time = Instant.ofEpochMilli(startedAtMs).atZone(ZoneId.systemDefault())
        val date = time.toLocalDate()
        val yearHours = hours[date.year] ?: List(24) { 0L }
        val month = YearMonth.from(date).toString()
        val day = date.toEpochDay().toInt()
        val current = months[month] ?: ListeningMonthTotal()
        return ListeningArchive(
            months = months + (month to ListeningMonthTotal(current.plays + 1, current.seconds + durationSec)),
            activeDays = if (day in activeDays) activeDays else (activeDays + day).sorted(),
            firstEventMs = if (months.isEmpty()) startedAtMs else minOf(firstEventMs, startedAtMs),
            lastEventMs = if (months.isEmpty()) startedAtMs else maxOf(lastEventMs, startedAtMs),
            lastArchivedKey = eventKey(trackId, startedAtMs),
            days = if (track == null) days else days.plusPlay(day, track, durationSec),
            // Pemutaran tanpa durasi dihitung 30 dtk, sama seperti di riwayat rinci.
            hours = hours + (date.year to yearHours.mapIndexed { hour, seconds -> if (hour == time.hour) seconds + (durationSec.takeIf { it > 0 } ?: 30) else seconds }),
        )
    }

    /** Hari yang sudah lewat dipangkas ke lagu teratas; hari yang sedang diarsipkan disimpan utuh dulu. */
    private fun Map<Int, ArchivedDay>.plusPlay(day: Int, track: ArchivedDayTrack, durationSec: Int): Map<Int, ArchivedDay> {
        val result = LinkedHashMap(this)
        val current = this[day]
        if (current == null) {
            entries.forEach { (d, value) ->
                if (value.tracks.size > MAX_DAY_TRACKS) {
                    result[d] = value.copy(tracks = value.tracks.sortedByDescending { it.plays }.take(MAX_DAY_TRACKS))
                }
            }
        }
        val before = current ?: ArchivedDay()
        val known = before.tracks.indexOfFirst { it.id == track.id }
        result[day] = ArchivedDay(
            plays = before.plays + 1,
            seconds = before.seconds + durationSec,
            tracks = if (known < 0) {
                before.tracks + track
            } else {
                before.tracks.mapIndexed { i, t -> if (i == known) t.copy(plays = t.plays + 1) else t }
            },
        )
        return result
    }

    companion object {
        const val MAX_DAY_TRACKS = 5

        fun eventKey(trackId: String, startedAtMs: Long): String = "$startedAtMs|$trackId"

        fun localEpochDay(epochMs: Long): Int =
            Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay().toInt()
    }
}
