package com.xeno.mupa.data.mix

import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.brain.MupaDailyMixCluster
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.genreSignal
import java.time.Instant
import java.time.ZoneId
import kotlin.math.pow
import kotlin.random.Random

/** Satu mix yang isinya tetap sampai [day] berganti. Empat lagu pertama menjadi sampul kartunya. */
@Immutable
data class DailyMix(
    val id: String,
    val title: String,
    val tracks: List<Track>,
    /** Artis kelompok mix ini, dari yang paling kuat. */
    val artistNames: List<String> = emptyList(),
    /** Artis yang paling sering diputar di mix ini; kosong bila belum ada. */
    val reasonArtist: String = "",
    /** Hari mix, berganti jam 04.00. */
    val day: Long = 0L,
    /** Lagu baru sudah ditambahkan. False bila mix dibuat saat tanpa internet. */
    val hasFresh: Boolean = false,
    /** Berapa kali disegarkan hari ini. */
    val version: Int = 0,
) {
    val subtitle: String get() = tracks.map { it.artistName }.distinct().take(3).joinToString(" · ")
}

/** Menyusun isi mix dari riwayat asli. Tanpa jaringan dan tanpa berkas, jadi bisa diuji langsung. */
object DailyMixMaker {
    const val SIZE = 28
    const val FREQUENT = 12
    const val FORGOTTEN = 6
    private const val DAY_MS = 86_400_000L
    private const val FORGOTTEN_AFTER_DAYS = 21
    private const val HALF_LIFE_DAYS = 30.0
    private const val MAX_PER_ARTIST = 4
    private const val MAX_FRESH_PER_ARTIST = 2

    /** Hari mix berganti jam 04.00, supaya mix malam tidak berubah di tengah malam. */
    fun dayOf(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(nowMs).atZone(zone).minusHours(4).toLocalDate().toEpochDay()

    private class Heard(val track: Track, val key: String, val artist: String) {
        var score = 0.0
        var listens = 0
        var lastMs = 0L
    }

    /**
     * Bagian mix dari riwayat: lagu yang sering diputar lalu lagu yang lama tidak diputar.
     * [usedKeys] diisi supaya satu lagu hanya ada di satu mix.
     */
    fun fromHistory(
        cluster: MupaDailyMixCluster,
        plays: List<BackupPlayEventRecord>,
        nowMs: Long,
        usedKeys: MutableSet<String>,
        skippedTrackIds: Set<String> = emptySet(),
        avoidArtists: Set<String> = emptySet(),
        version: Int = 0,
    ): DailyMix {
        val day = dayOf(nowMs)
        val heard = LinkedHashMap<String, Heard>()
        plays.forEach { play ->
            if (play.sourceType != AudioSourceType.STREAMING.name || play.trackId in skippedTrackIds) return@forEach
            val artist = SmartQueueFilter.extractPrimaryArtist(play.artistName)
            if (artist.isEmpty() || artist in avoidArtists) return@forEach
            val track = play.toTrack()
            val key = SmartQueueFilter.canonicalTrackKey(track)
            val old = heard[key]
            // Rekaman terbaru yang dipakai: sampul dan id-nya paling mungkin masih berlaku.
            val entry = if (old == null || play.startedAtMs >= old.lastMs) {
                Heard(track, key, artist).also { new ->
                    if (old != null) {
                        new.score = old.score
                        new.listens = old.listens
                        new.lastMs = old.lastMs
                    }
                    heard[key] = new
                }
            } else {
                old
            }
            val ageDays = ((nowMs - play.startedAtMs) / DAY_MS.toDouble()).coerceAtLeast(0.0)
            entry.score += genreSignal(play.durationSec) * 0.5.pow(ageDays / HALF_LIFE_DAYS)
            if (play.durationSec >= 25) entry.listens++
            entry.lastMs = maxOf(entry.lastMs, play.startedAtMs)
        }
        val members = cluster.artistNames.mapTo(HashSet()) { SmartQueueFilter.extractPrimaryArtist(it) }
        val own = heard.values.filter { it.artist in members }
        // Kelompok kecil dilengkapi lagu segenre dari artis lain, bukan lagu acak.
        val scene = own.map { sceneOf(it.track) }.filter { it != MusicScene.UNKNOWN }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val sameGenre = if (scene == null) emptyList() else heard.values.filter { it.artist !in members && sceneOf(it.track) == scene }

        // Tiap Segarkan menggeser urutan sedikit, tanpa membuat lagu yang jarang diputar jadi teratas.
        val random = Random(day * 31 + cluster.id.hashCode() + version * 7919L)
        val weight = HashMap<Heard, Double>()
        fun weightOf(h: Heard) = weight.getOrPut(h) { h.score * (1 + random.nextDouble() * if (version == 0) 0.25 else 1.2) }
        val perArtist = HashMap<String, Int>()
        fun pick(pool: List<Heard>, count: Int, into: MutableList<Heard>) {
            for (h in pool) {
                if (into.size >= count) return
                if (h.key in usedKeys || (perArtist[h.artist] ?: 0) >= MAX_PER_ARTIST) continue
                usedKeys += h.key
                perArtist.merge(h.artist, 1, Int::plus)
                into += h
            }
        }
        val oldEnough = nowMs - FORGOTTEN_AFTER_DAYS * DAY_MS
        val forgotten = ArrayList<Heard>()
        listOf(own, sameGenre).forEach { pool ->
            pick(pool.filter { it.lastMs < oldEnough && it.listens >= 2 }.sortedByDescending { it.listens * (1 + random.nextDouble() * 0.5) }, FORGOTTEN, forgotten)
        }
        val frequent = ArrayList<Heard>()
        listOf(own, sameGenre).forEach { pool ->
            pick(pool.filter { it.score > 0 && it.listens > 0 }.sortedByDescending(::weightOf), FREQUENT, frequent)
        }
        val reason = own.groupBy { it.artist }.maxByOrNull { (_, songs) -> songs.sumOf { it.score } }
            ?.takeIf { (_, songs) -> songs.sumOf { it.listens } >= 3 }
            ?.value?.maxByOrNull { it.score }?.track?.artistName.orEmpty()
        return DailyMix(
            id = cluster.id,
            title = cluster.title,
            tracks = arrange(frequent.map { it.track }, forgotten.map { it.track }),
            artistNames = cluster.artistNames,
            reasonArtist = reason,
            day = day,
            version = version,
        )
    }

    /** Lagu dikenal di awal, lagu lama terselip di antaranya, dan artis yang sama tidak berurutan. */
    private fun arrange(frequent: List<Track>, forgotten: List<Track>): List<Track> {
        val (withCover, withoutCover) = frequent.partition { !it.artworkUrl.isNullOrBlank() }
        val opening = withCover.distinctBy { it.artworkUrl }.take(4)
        val rest = (withCover - opening.toSet()) + withoutCover
        return opening + spread(weave(rest, forgotten), opening.lastOrNull())
    }

    /** Menambahkan lagu baru. Lagu yang sudah ada tidak bergeser bila [keepOrder], karena mix mungkin sedang dilihat. */
    fun withFresh(mix: DailyMix, fresh: List<Track>, usedKeys: MutableSet<String>, keepOrder: Boolean): DailyMix {
        val perArtist = HashMap<String, Int>()
        val ids = mix.tracks.mapTo(HashSet()) { it.id }
        val added = fresh.filter { track ->
            val artist = SmartQueueFilter.extractPrimaryArtist(track.artistName)
            val fits = (perArtist[artist] ?: 0) < MAX_FRESH_PER_ARTIST && track.id !in ids &&
                usedKeys.add(SmartQueueFilter.canonicalTrackKey(track))
            if (fits) {
                perArtist.merge(artist, 1, Int::plus)
                ids += track.id
            }
            fits
        }.take((SIZE - mix.tracks.size).coerceAtLeast(0))
        if (added.isEmpty()) return mix
        val tracks = if (keepOrder) {
            mix.tracks + spread(added, mix.tracks.lastOrNull())
        } else {
            val opening = mix.tracks.take(4)
            opening + spread(weave(mix.tracks.drop(4), added), opening.lastOrNull())
        }
        return mix.copy(tracks = tracks, hasFresh = true)
    }

    /** Menyelipkan [guests] secara merata di antara [main]. */
    internal fun <T> weave(main: List<T>, guests: List<T>): List<T> {
        val out = ArrayList<T>(main.size + guests.size)
        var g = 0
        main.forEachIndexed { i, item ->
            out += item
            while (g < guests.size && (g + 1) * main.size <= (i + 1) * guests.size) out += guests[g++]
        }
        while (g < guests.size) out += guests[g++]
        return out
    }

    private fun spread(tracks: List<Track>, before: Track?): List<Track> {
        val left = tracks.toMutableList()
        val out = ArrayList<Track>(tracks.size)
        var last = before?.let { SmartQueueFilter.extractPrimaryArtist(it.artistName) }
        while (left.isNotEmpty()) {
            val at = left.indexOfFirst { SmartQueueFilter.extractPrimaryArtist(it.artistName) != last }.coerceAtLeast(0)
            val next = left.removeAt(at)
            last = SmartQueueFilter.extractPrimaryArtist(next.artistName)
            out += next
        }
        return out
    }

    private fun sceneOf(track: Track) = MupaTasteClassifier.classifyScene(track.title, track.artistName, track.albumTitle)

    private fun BackupPlayEventRecord.toTrack() = Track(
        id = trackId,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        artworkUrl = artworkUrl,
        sourceType = AudioSourceType.STREAMING,
    )
}
