package com.xeno.mupa.data.kita

import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.genreSignal
import kotlin.math.pow
import kotlin.math.roundToInt

enum class SongOwner { MINE, THEIRS, BOTH }

@Immutable
data class KitaSong(val track: Track, val owner: SongOwner)

/** Mix hasil dua orang, disimpan di HP. */
@Immutable
data class MixKita(
    val friend: String,
    val percent: Int,
    val sharedArtists: List<String>,
    val songs: List<KitaSong>,
    val createdAtMs: Long = 0L,
) {
    val id: String get() = "mix_kita_${friend.lowercase()}"
    val sharedSongs: Int get() = songs.count { it.owner == SongOwner.BOTH }
    val tracks: List<Track> get() = songs.map { it.track }
}

/** Seberapa cocok dua kartu, dan urutan lagunya. Tanpa jaringan dan tanpa jam, jadi kedua HP mendapat hasil yang sama. */
object MixKitaMaker {
    const val SIZE = 28
    private const val HALF_LIFE_DAYS = 60.0
    private const val DAY_MS = 86_400_000.0
    private const val MAX_PER_ARTIST = 2

    class Slot(val song: CardSong, val owner: SongOwner)

    class Mine(val card: TasteCard, val tracks: Map<String, Track>)

    /** Kartu sendiri dari riwayat; null bila riwayatnya belum cukup. */
    fun myCard(name: String, plays: List<BackupPlayEventRecord>, skippedTrackIds: Set<String>, nowMs: Long): Mine? {
        class Heard(var track: Track, var lastMs: Long) {
            var score = 0.0
        }
        val heard = LinkedHashMap<String, Heard>()
        plays.forEach { play ->
            if (play.sourceType != AudioSourceType.STREAMING.name || play.trackId in skippedTrackIds) return@forEach
            val track = Track(play.trackId, play.title, play.artistName, play.albumTitle, artworkUrl = play.artworkUrl)
            val key = SmartQueueFilter.canonicalTrackKey(track)
            if (key.startsWith("|") || key.endsWith("|")) return@forEach
            val entry = heard.getOrPut(key) { Heard(track, play.startedAtMs) }
            if (play.startedAtMs >= entry.lastMs) {
                entry.track = track
                entry.lastMs = play.startedAtMs
            }
            val age = ((nowMs - play.startedAtMs) / DAY_MS).coerceAtLeast(0.0)
            entry.score += genreSignal(play.durationSec) * 0.5.pow(age / HALF_LIFE_DAYS)
        }
        val best = heard.entries.filter { it.value.score > 0 }.sortedByDescending { it.value.score }
        val perArtist = HashMap<String, Int>()
        val songs = best.filter { (_, h) ->
            val artist = SmartQueueFilter.extractPrimaryArtist(h.track.artistName)
            perArtist.merge(artist, 1, Int::plus)!! <= MAX_PER_ARTIST
        }.take(TasteCard.MAX_SONGS)
        if (songs.size < TasteCard.MIN_SONGS) return null

        val scenes = HashMap<MusicScene, Double>()
        best.forEach { (_, h) ->
            val scene = MupaTasteClassifier.classifyScene(h.track.title, h.track.artistName, h.track.albumTitle)
            if (scene != MusicScene.UNKNOWN) scenes.merge(scene, h.score, Double::plus)
        }
        val total = scenes.values.sum()
        val genres = scenes.entries.sortedByDescending { it.value }.take(6)
            .associate { it.key to (it.value / total * 100).roundToInt() }.filterValues { it > 0 }
        val inSongs = songs.mapTo(HashSet()) { SmartQueueFilter.extractPrimaryArtist(it.value.track.artistName) }
        val others = best.map { it.value.track.artistName }.distinctBy { SmartQueueFilter.extractPrimaryArtist(it) }
            .filterNot { SmartQueueFilter.extractPrimaryArtist(it) in inSongs }.take(8)
        val full = TasteCard(name, genres, songs.map { CardSong(it.value.track.title, it.value.track.artistName) }, others)
        // Yang dipakai adalah kartu setelah dikemas, persis seperti yang diterima teman.
        val card = TasteCard.decode(full.encode()) ?: return null
        return Mine(card, card.songs.zip(songs).associate { (short, full) -> short.key to full.value.track })
    }

    fun sharedArtistKeys(a: TasteCard, b: TasteCard): Set<String> = a.artistKeys intersect b.artistKeys

    /** 0..100, sama dari kedua arah. Genre paling menentukan, lalu artis, lalu lagu yang persis sama. */
    fun percent(a: TasteCard, b: TasteCard): Int {
        fun shares(card: TasteCard): Map<MusicScene, Double> {
            val sum = card.genres.values.sum().toDouble()
            return if (sum <= 0) emptyMap() else card.genres.mapValues { it.value / sum }
        }
        val ga = shares(a)
        val gb = shares(b)
        val artists = sharedArtistKeys(a, b).size / (0.4 * minOf(a.artistKeys.size, b.artistKeys.size)).coerceAtLeast(1.0)
        val keys = b.songs.mapTo(HashSet()) { it.key }
        val songs = a.songs.count { it.key in keys } / (0.3 * minOf(a.songs.size, b.songs.size)).coerceAtLeast(1.0)
        val taste = 0.6 * artists.coerceAtMost(1.0) + 0.4 * songs.coerceAtMost(1.0)
        // Tanpa data genre, kecocokan hanya dari artis dan lagu.
        if (ga.isEmpty() || gb.isEmpty()) return (taste * 100).roundToInt()
        val genre = MusicScene.entries.sumOf { minOf(ga[it] ?: 0.0, gb[it] ?: 0.0) }
        return ((0.55 * genre + 0.45 * taste) * 100).roundToInt().coerceIn(0, 100)
    }

    /** Lagu yang sama-sama disukai di depan, lalu bergantian. Urutannya tidak bergantung siapa yang melihat. */
    fun order(mine: TasteCard, theirs: TasteCard): List<Slot> {
        val theirKeys = theirs.songs.mapTo(HashSet()) { it.key }
        val myKeys = mine.songs.mapTo(HashSet()) { it.key }
        val isMineFirst = mine.encode() <= theirs.encode()
        val first = if (isMineFirst) mine else theirs
        val out = ArrayList<Slot>()
        first.songs.filter { it.key in myKeys && it.key in theirKeys }.mapTo(out) { Slot(it, SongOwner.BOTH) }
        val m = mine.songs.filterNot { it.key in theirKeys }.map { Slot(it, SongOwner.MINE) }
        val t = theirs.songs.filterNot { it.key in myKeys }.map { Slot(it, SongOwner.THEIRS) }
        val (a, b) = if (isMineFirst) m to t else t to m
        for (i in 0 until maxOf(a.size, b.size)) {
            a.getOrNull(i)?.let { out += it }
            b.getOrNull(i)?.let { out += it }
        }
        return out.take(SIZE)
    }

    /** Hasil pencarian yang benar-benar lagu itu: artisnya sama dan judulnya sama, bukan versi lain. */
    fun pick(song: CardSong, found: List<Track>): Track? {
        val artist = song.artistKey
        val byArtist = found.filter { SmartQueueFilter.extractPrimaryArtist(it.artistName) == artist }
        // Judul yang persis sama dulu: "Ultra Slowed" dan "Hardstyle - Ultra Slowed" punya kunci yang sama.
        fun plain(title: String) = title.lowercase().filter { it.isLetterOrDigit() }
        return byArtist.firstOrNull { plain(it.title) == plain(song.title) }
            ?: byArtist.firstOrNull { SmartQueueFilter.canonicalTrackKey(it, true) == SmartQueueFilter.canonicalTrackKey(Track("", song.title, song.artist), true) }
            ?: byArtist.firstOrNull { SmartQueueFilter.canonicalTrackKey(it) == song.key }
    }
}
