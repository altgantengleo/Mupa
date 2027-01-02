package com.xeno.mupa.core.model

import kotlin.math.abs

/**
 * Satu-satunya aturan di Mupa untuk pertanyaan "apakah ini lagu yang sama?", dipakai Cari, Favorit, Pustaka, playlist,
 * unduhan, dan impor. ID tidak cukup: lagu yang sama punya ID berbeda di Deezer, iTunes, YouTube, dan file di HP.
 *
 * Yang dibandingkan: judul inti, artis (urutan tidak penting), penanda versi (Slowed, Sped Up, Live, Remix, Part 2, ...),
 * keterangan lain di judul, artis tamu, dan durasi. Semua batas durasi diukur dari 1.436 pasangan rekaman dengan kode
 * ISRC yang sama di Deezer, ditambah 7.000 lebih pasangan yang judulnya mirip tetapi rekamannya lain.
 */
object SameSong {
    /** Judul, artis, dan versinya sama persis. Di daftar tidak bisa dibedakan, misalnya video musik dengan intro. */
    private const val SAME_TITLE_MS = 75_000L

    /** Dua salinan satu rekaman: 99,8% pasangan ber-ISRC sama berbeda paling banyak 4 detik. */
    private const val SAME_RECORDING_MS = 6_000L

    /** Tulisannya sedikit berbeda, jadi panjangnya yang harus membuktikan. Pasangan ber-ISRC sama: paling banyak 2 detik. */
    internal const val SAME_LENGTH_MS = 2_500L

    /** Dua file tanpa nama artis, misalnya "Track 01" dari dua album: hanya file yang sama persis yang boleh cocok. */
    private const val SAME_FILE_MS = 500L

    private const val DIFFERENT = -1L

    /** Satu artis bisa punya beberapa "Intro" atau "Allegro" yang benar-benar berbeda. */
    private val COMMON_TITLES = setOf(
        "intro", "outro", "interlude", "skit", "prelude", "untitled", "overture", "finale", "opening", "ending", "prologue", "epilogue",
        "freestyle", "theme", "maintheme", "maintitle", "endcredits", "allegro", "allegretto", "adagio", "andante", "largo", "lento",
        "moderato", "presto", "vivace", "menuetto", "minuet", "scherzo", "rondo", "aria", "waltz", "nocturne", "etude",
    )

    /** Lagu yang sama di mata pendengar: tidak perlu tampil dua kali di satu daftar. */
    fun matches(a: Track, b: Track): Boolean = isSame(a, b, strict = false)

    /** Yakin rekamannya sama. Untuk menggabungkan data tersimpan dan memilih file yang diputar. */
    fun isSameRecording(a: Track, b: Track): Boolean = isSame(a, b, strict = true)

    internal fun isSame(a: Track, b: Track, strict: Boolean): Boolean =
        a.id == b.id || score(a, SongIdentity.of(a), b, SongIdentity.of(b), strict) != null

    /** Seberapa yakin keduanya lagu yang sama (makin besar makin yakin), atau null bila berbeda. */
    internal fun score(a: Track, readingsA: List<SongIdentity>, b: Track, readingsB: List<SongIdentity>, strict: Boolean): Long? {
        val gap = if (a.durationMs > 0L && b.durationMs > 0L) abs(a.durationMs - b.durationMs) else null
        var best: Long? = null
        for (x in readingsA) for (y in readingsB) {
            var limit = allowedGap(x, y, sameCatalog = catalogOf(a) == catalogOf(b))
            if (strict) limit = minOf(limit, SAME_RECORDING_MS)
            val margin = if (gap == null) limit - SAME_RECORDING_MS else limit - gap
            if (limit != DIFFERENT && margin >= 0L && margin > (best ?: -1L)) best = margin
        }
        return best
    }

    private fun allowedGap(x: SongIdentity, y: SongIdentity, sameCatalog: Boolean): Long {
        if (x.versions != y.versions) return DIFFERENT
        if (x.artists.isEmpty() && y.artists.isEmpty()) return if (x.allWords == y.allWords) SAME_FILE_MS else DIFFERENT
        if (x.artists.isEmpty() || y.artists.isEmpty()) return if (sameWithoutArtist(x, y)) SAME_RECORDING_MS else DIFFERENT
        if (x.artistLine != y.artistLine && x.artists.none { it in y.artists }) return DIFFERENT

        val sharesTitle = x.titles.any { it in y.titles }
        val sameTranslation = x.translations == y.translations || x.translations.any { it in y.translations }
        val sameWords = x.allWords == y.allWords ||
            (sharesTitle && x.notes == y.notes && (sameTranslation || x.translations.isEmpty() || y.translations.isEmpty()))
        if (!sameWords) {
            if (!sharesTitle || !(x.notes.containsAll(y.notes) || y.notes.containsAll(x.notes))) return DIFFERENT
            // "Live" dan "Live in Paris" biasanya rekaman yang sama; "Remix" dan "Carta Remix" belum tentu walau sama panjang.
            if (x.versions.any { it != "live" }) return DIFFERENT
        }

        val guestsOfXKnown = x.guests.all { it in y.guests || it in y.artists }
        val guestsOfYKnown = y.guests.all { it in x.guests || it in x.artists }
        val sameGuests = guestsOfXKnown && guestsOfYKnown
        if (!guestsOfXKnown && !guestsOfYKnown) return DIFFERENT
        // "blue" dan "blue (with MINNIE)" sama panjang. Kalau satu katalog memuat keduanya, itu dua rekaman.
        if (!sameGuests && sameCatalog) return DIFFERENT

        return when {
            !sameWords || !sameGuests || x.isEdit != y.isEdit -> SAME_LENGTH_MS
            x.versions.isNotEmpty() || x.isEdit || x.isGuess || y.isGuess || !sameTranslation -> SAME_RECORDING_MS
            x.mainArtist != y.mainArtist && x.artistLine != y.artistLine && x.artists != y.artists -> SAME_RECORDING_MS
            x.titles.any { it in COMMON_TITLES } -> SAME_RECORDING_MS
            else -> SAME_TITLE_MS
        }
    }

    /** File di HP tanpa tag artis, judulnya berisi "artis judul" tanpa tanda hubung. */
    private fun sameWithoutArtist(x: SongIdentity, y: SongIdentity): Boolean {
        val (bare, known) = if (x.artists.isEmpty()) x to y else y to x
        return known.titles.any { bare.allWords == known.mainArtist + it || bare.allWords == it + known.mainArtist }
    }

    /** "dz_123" -> "dz". ID YouTube tidak berawalan. */
    private fun catalogOf(track: Track): String = if (track.id.indexOf('_') == 2) track.id.substring(0, 2) else track.sourceType.name
}

/**
 * Cari lagu yang sama di daftar besar tanpa membandingkan satu per satu. Setelah dibagikan, jangan ditambah lagi.
 *
 * Judulnya baru diuraikan saat pertama kali diperlukan; menanyakan ID yang persis sama tidak pernah memerlukannya.
 * Untuk daftar panjang, panggil [prepare] di thread latar supaya pertanyaan pertama dari layar tidak menunggu.
 */
class SongIndex(tracks: Collection<Track> = emptyList()) {
    private class Song(val track: Track, val readings: List<SongIdentity>)

    private val byId = LinkedHashMap<String, Track>(tracks.size * 2)
    private val byKey = lazy {
        HashMap<String, MutableList<Song>>(byId.size * 4).also { songs -> byId.values.forEach { songs.file(it) } }
    }
    val size: Int get() = byId.size

    init {
        tracks.forEach { byId.putIfAbsent(it.id, it) }
    }

    fun prepare(): SongIndex = apply { byKey.value }

    fun add(track: Track) {
        if (byId.putIfAbsent(track.id, track) == null && byKey.isInitialized()) byKey.value.file(track)
    }

    /** False bila lagunya sudah ada, juga dengan ID lain. */
    fun addIfNew(track: Track): Boolean = (track !in this).also { if (it) add(track) }

    /** Entri dengan ID yang sama, atau lagu yang paling cocok. Arti [strict] lihat [SameSong.isSameRecording]. */
    fun find(track: Track, strict: Boolean = false): Track? {
        byId[track.id]?.let { return it }
        var best: Track? = null
        var bestScore = -1L
        forEachMatch(track, strict) { song, score ->
            if (score > bestScore) {
                best = song
                bestScore = score
            }
        }
        return best
    }

    /** Semua lagu yang sama, yang paling cocok di depan. */
    fun findAll(track: Track, strict: Boolean = false): List<Track> =
        scores(track, strict).entries.sortedByDescending { it.value }.map { byId.getValue(it.key) }

    /** ID setiap lagu yang sama beserta seberapa cocoknya. */
    internal fun scores(track: Track, strict: Boolean): Map<String, Long> {
        val scores = HashMap<String, Long>(4)
        forEachMatch(track, strict) { song, score -> scores.merge(song.id, score, ::maxOf) }
        if (track.id in byId) scores[track.id] = Long.MAX_VALUE
        return scores
    }

    operator fun contains(track: Track): Boolean = find(track) != null

    private fun HashMap<String, MutableList<Song>>.file(track: Track) {
        val song = Song(track, SongIdentity.of(track))
        song.readings.flatMapTo(HashSet()) { it.keys() }.forEach { getOrPut(it) { ArrayList(1) }.add(song) }
    }

    private inline fun forEachMatch(track: Track, strict: Boolean, action: (Track, Long) -> Unit) {
        if (byId.isEmpty()) return
        val songs = byKey.value
        val readings = SongIdentity.of(track)
        for (reading in readings) for (key in reading.keys()) for (song in songs[key].orEmpty()) {
            SameSong.score(song.track, song.readings, track, readings, strict)?.let { action(song.track, it) }
        }
    }

    companion object {
        val EMPTY = SongIndex()
    }
}

/**
 * Kelompokkan lagu yang sama. Hasilnya tidak bergantung pada katalog mana yang datang lebih dulu: pasangan yang paling
 * cocok disatukan lebih dulu, dan semua isi satu kelompok harus saling cocok. Kalau satu katalog memuat "Those Eyes" dan
 * "Those Eyes (feat. Zeph)", katalog lain yang tidak menulis tamunya tidak menyatukan keduanya.
 */
fun List<Track>.groupSongs(strict: Boolean = false): List<List<Track>> {
    class Pair(val a: Int, val b: Int, val score: Long)

    val songs = distinctBy { it.id }
    val positions = songs.withIndex().associate { it.value.id to it.index }
    val index = SongIndex(songs)
    val pairs = songs.flatMapIndexed { i, song ->
        index.scores(song, strict).mapNotNull { (id, score) -> positions.getValue(id).takeIf { it > i }?.let { Pair(i, it, score) } }
    }
    val groupOf = Array(songs.size) { sortedSetOf(it) }
    for (pair in pairs.sortedWith(compareByDescending<Pair> { it.score }.thenBy { it.a }.thenBy { it.b })) {
        val a = groupOf[pair.a]
        val b = groupOf[pair.b]
        if (a === b || a.any { x -> b.any { y -> !SameSong.isSame(songs[x], songs[y], strict) } }) continue
        a += b
        b.forEach { groupOf[it] = a }
    }
    return groupOf.withIndex().filter { (i, group) -> group.first() == i }.map { (_, group) -> group.map { songs[it] } }
}

/** Buang lagu yang sama; yang pertama di daftar dipertahankan. */
fun Sequence<Track>.distinctSongs(): Sequence<Track> = sequence {
    val seen = SongIndex()
    for (track in this@distinctSongs) if (seen.addIfNew(track)) yield(track)
}

fun List<Track>.distinctSongs(): List<Track> = if (size < 2) this else asSequence().distinctSongs().toList()
