package com.xeno.mupa.data.stats

import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.distinctSongs
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.MupaTasteClassifier
import java.time.LocalDate
import java.time.Month

/** Ringkasan singkat satu tahun untuk kartu Kilas Balik. */
data class YearHeadline(val plays: Int, val minutes: Int, val topArtist: String?)

private fun ListeningStatsSnapshot.playsIn(year: Int): Int = monthTotals.entries.sumOf { (month, total) -> if (month.isIn(year)) total.plays else 0 }

private fun String.isIn(year: Int): Boolean = startsWith("$year-")

private fun ListeningStatsSnapshot.daysIn(year: Int): List<ListeningDay> {
    val first = LocalDate.of(year, 1, 1).toEpochDay()
    val last = LocalDate.of(year, 12, 31).toEpochDay()
    return days.filter { it.epochDay in first..last }
}

/**
 * Tahun yang diceritakan Kilas Balik. Selama Januari tetap tahun lalu, karena tahun baru belum punya cerita.
 * Tanpa riwayat di tahun itu, dipakai tahun terakhir yang ada isinya.
 */
fun ListeningStatsSnapshot.replayYear(today: LocalDate = LocalDate.now()): Int {
    val wanted = if (today.month == Month.JANUARY) today.year - 1 else today.year
    if (playsIn(wanted) > 0) return wanted
    return yearsWithPlays().filter { it < wanted }.maxOrNull() ?: today.year
}

/** Semua tahun yang bisa dibuka, terbaru di depan. Tahun berjalan baru ikut setelah Januari. */
fun ListeningStatsSnapshot.replayYears(today: LocalDate = LocalDate.now()): List<Int> {
    val current = replayYear(today)
    return (yearsWithPlays().filter { it <= current } + current).distinct().sortedDescending()
}

private fun ListeningStatsSnapshot.yearsWithPlays(): List<Int> =
    monthTotals.filterValues { it.plays > 0 }.keys.mapNotNull { it.substringBefore('-').toIntOrNull() }.distinct()

fun ListeningStatsSnapshot.headlineOf(year: Int): YearHeadline = YearHeadline(
    plays = playsIn(year),
    minutes = minutesIn(year),
    topArtist = artistsOf(tracksOf(daysIn(year))).firstOrNull()?.artistName,
)

private fun ListeningStatsSnapshot.minutesIn(year: Int): Int =
    (monthTotals.entries.sumOf { (month, total) -> if (month.isIn(year)) total.seconds else 0L } / 60).toInt()

/** Lagu dalam rentang hari itu dengan jumlah putarnya, terbanyak di depan. Yang sama banyak: yang terakhir didengar dulu. */
private fun tracksOf(days: List<ListeningDay>): List<TrackListeningStat> {
    val counts = LinkedHashMap<String, Pair<Track, Int>>()
    days.forEach { day ->
        day.tracks.forEach { stat ->
            val before = counts.remove(stat.track.id)
            val track = if (stat.track.artworkUrl.isNullOrBlank() && before != null) before.first else stat.track
            counts[track.id] = track to (before?.second ?: 0) + stat.playCount
        }
    }
    return counts.values.reversed().map { (track, plays) -> TrackListeningStat(track.copy(playCount = plays), plays) }.sortedByDescending { it.playCount }
}

private fun artistsOf(tracks: List<TrackListeningStat>): List<ArtistListeningStat> = tracks
    .filter { it.track.artistName.isNotBlank() && !it.track.artistName.equals("Artis tidak dikenal", true) }
    .groupBy { it.track.artistName.trim().lowercase() }
    .values
    .map { songs ->
        ArtistListeningStat(
            artistName = songs.first().track.artistName.trim(),
            playCount = songs.sumOf { it.playCount },
            artworkUrl = songs.firstOrNull { !it.track.artworkUrl.isNullOrBlank() }?.track?.artworkUrl,
        )
    }
    .sortedByDescending { it.playCount }

/**
 * Statistik yang hanya berisi [year]. Menit dan jumlah putar tepat, dari total bulanan. Lagu dan artis dari catatan harian:
 * hari lama hanya menyimpan lagu teratasnya, jadi hitungannya sedikit di bawah yang sebenarnya.
 */
fun ListeningStatsSnapshot.forYear(year: Int): ListeningStatsSnapshot {
    val yearDays = daysIn(year)
    val tracks = tracksOf(yearDays)
    val artists = artistsOf(tracks)
    val dayPlays = yearDays.sumOf { it.plays }

    val weekdaySeconds = LongArray(7)
    yearDays.forEach { weekdaySeconds[LocalDate.ofEpochDay(it.epochDay.toLong()).dayOfWeek.value - 1] += it.seconds }
    // Pemutaran yang diringkas versi lama tidak membawa jamnya; kebiasaan umum lebih dekat daripada kosong.
    val hours = hourSecondsByYear[year]?.takeIf { all -> all.any { it > 0L } }
    val peakHour = hours?.let { all -> all.indices.maxBy { all[it] } } ?: this.peakHour

    val exploration = explorationScoreOf(tracks.size, dayPlays)
    val loyalty = loyaltyScoreOf(artists.firstOrNull()?.playCount, dayPlays, exploration)
    val persona = personaOf(isEmpty = dayPlays == 0, peakHour = peakHour, loyaltyScore = loyalty, explorationScore = exploration)

    var longestStreak = 0
    var run = 0
    var previous = Int.MIN_VALUE
    yearDays.filter { it.plays > 0 }.forEach { day ->
        run = if (day.epochDay == previous + 1) run + 1 else 1
        longestStreak = maxOf(longestStreak, run)
        previous = day.epochDay
    }
    val obsession = yearDays.mapNotNull { day -> day.tracks.maxByOrNull { it.playCount } }.maxByOrNull { it.playCount }

    return copy(
        totalPlays = playsIn(year),
        historyPlays = dayPlays,
        totalMinutes = minutesIn(year),
        topArtists = artists.take(5),
        topTracks = tracks.take(5),
        recentlyPlayed = yearDays.asReversed().asSequence().flatMap { it.tracks }.map { it.track }.distinctSongs().take(20).toList(),
        uniqueTrackCount = tracks.size,
        uniqueArtistCount = artists.size,
        weekdayMinutes = weekdaySeconds.map(::roundedMinutes),
        hourlyMinutes = hours?.map(::roundedMinutes) ?: hourlyMinutes,
        peakHour = peakHour,
        longestStreakDays = longestStreak,
        obsessionTrack = obsession,
        obsessionSingleDayPlays = obsession?.playCount ?: 0,
        explorationScore = exploration,
        loyaltyScore = loyalty,
        personaTitle = persona.title,
        personaTagline = persona.tagline,
        personaAuraArgb = persona.auraArgb,
        tasteProfile = tasteOf(yearDays),
        days = yearDays,
        monthTotals = monthTotals.filterKeys { it.isIn(year) },
    )
}

internal fun roundedMinutes(seconds: Long): Int = if (seconds > 0L) ((seconds + 30L) / 60L).toInt().coerceAtLeast(1) else 0

private fun ListeningStatsSnapshot.tasteOf(yearDays: List<ListeningDay>): TasteProfileSnapshot {
    val scores = HashMap<MusicScene, Float>()
    val sceneOf = HashMap<String, MusicScene>()
    var unknown = 0f
    yearDays.forEach { day ->
        val weight = genreWeight((day.seconds / day.plays.coerceAtLeast(1)).toInt())
        day.tracks.forEach { (track, plays) ->
            val scene = sceneOf.getOrPut(track.id) { MupaTasteClassifier.classifyScene(track.title, track.artistName, track.albumTitle) }
            if (scene == MusicScene.UNKNOWN) unknown += weight * plays else scores[scene] = (scores[scene] ?: 0f) + weight * plays
        }
    }
    val mix = GenreMix.of(scores)
    val known = scores.values.sum()
    return tasteProfile.copy(
        topGenres = mix.topGenres,
        energyScore = mix.energy,
        moodValence = mix.valence,
        knownGenreShare = if (known <= 0f) 0f else known / (known + unknown),
    )
}
