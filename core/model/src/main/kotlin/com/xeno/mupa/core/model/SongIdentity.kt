package com.xeno.mupa.core.model

import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Judul dan artis sebuah lagu, sudah dipecah menjadi hal-hal yang bisa dibandingkan oleh [SameSong].
 *
 * Katanya dipecah sendiri, bukan dengan `\b` pada Regex: batas kata di Android (ICU) dan di JVM tempat tes berjalan
 * berbeda untuk aksara Jepang, Korea, dan Mandarin.
 */
internal class SongIdentity(
    /** Judul inti beserta terjemahannya: "Day 1 (하루)" dikenal sebagai "day1" dan "하루". */
    val titles: Set<String>,
    /** Semua kata judul selain penanda versi: "death bed (coffee for your head)" = "death bed coffee for your head". */
    val allWords: String,
    val artists: Set<String>,
    val mainArtist: String,
    /** Nama artis tanpa dipecah: "Tyler, The Creator" = "Tyler The Creator". */
    val artistLine: String,
    /** Artis tamu yang tertulis di judul. */
    val guests: Set<String>,
    /** Penanda versi yang sudah diseragamkan: "Speed Up" dan "Sped-Up" menjadi "sped". */
    val versions: Set<String>,
    /** Kata lain di dalam kurung atau setelah tanda hubung. */
    val notes: Set<String>,
    val translations: Set<String>,
    /** "Radio Edit" dan sejenisnya: kadang rekaman yang sama, kadang dipotong. */
    val isEdit: Boolean,
    /** Artisnya dibaca dari judul, misalnya unggahan kanal lirik "One Direction - Night Changes". */
    val isGuess: Boolean,
) {
    /** Dua lagu yang sama selalu berbagi minimal satu kunci, jadi daftar panjang cukup memeriksa beberapa calon. */
    fun keys(): List<String> {
        val names = if (allWords in titles) titles else titles + allWords
        if (artists.isEmpty()) return names.map { "|$it" }
        val out = ArrayList<String>(names.size * (artists.size + 3))
        for (title in names) {
            artists.mapTo(out) { "$title|$it" }
            if (artistLine !in artists) out += "$title|$artistLine"
            out += "|$mainArtist$title"
            out += "|$title$mainArtist"
        }
        return out
    }

    companion object {
        private const val MAX_CACHED = 8_000
        private val cache = ConcurrentHashMap<String, List<SongIdentity>>()

        /** Biasanya satu. Judul "X - Y" yang artisnya tidak dikenal dibaca juga sebagai lagu Y milik X dan sebaliknya. */
        fun of(track: Track): List<SongIdentity> {
            val key = track.title + '\u0001' + track.artistName
            cache[key]?.let { return it }
            if (cache.size >= MAX_CACHED) cache.clear()
            return readSong(track.title, track.artistName).also { cache[key] = it }
        }
    }
}

private fun readSong(rawTitle: String, rawArtist: String): List<SongIdentity> {
    val credit = readNames(fold(rawArtist), isCredit = true)
    val title = fold(withoutExtension(rawTitle))
    val parts = splitTitle(title)
    val last = parts.maxOfOrNull { it.section } ?: 0
    if (last == 0) return listOf(readTitle(parts, credit, title))

    val head = readNames(parts.outsideBrackets(0))
    val tail = readNames(parts.outsideBrackets(last))
    val afterHead = parts.filter { it.section > 0 }
    // Yang dibuang hanya nama artisnya: "blue - yung kai (slowed)" tetap Slowed.
    val beforeTail = parts.filter { it.section < last || it.inBrackets }
    return when {
        head.names.any { it in credit.names } -> listOf(readTitle(afterHead, credit + head, title))
        tail.names.any { it in credit.names } -> listOf(readTitle(beforeTail, credit + tail, title))
        else -> {
            val asWritten = readTitle(parts, credit, title)
            // "Dreams - Live, 1977": yang di belakang tanda hubung itu versi, bukan judul atau artis.
            val endsWithVersion = wordsOf(parts.outsideBrackets(last)).any { it in VERSIONS || it in VERSION_WORDS || it in NEUTRAL_WORDS }
            val guesses = if (last > 1 || endsWithVersion) emptyList() else listOf(
                readTitle(afterHead, head, title, isGuess = true),
                readTitle(beforeTail, tail, title, isGuess = true),
            ).filter { it.artists.isNotEmpty() }
            if (credit.names.isEmpty() && guesses.isNotEmpty()) guesses else listOf(asWritten) + guesses
        }
    }
}

// ---- Judul ----

private class TitlePart(val text: String, val section: Int, val inBrackets: Boolean, val isQuoted: Boolean)

private fun List<TitlePart>.outsideBrackets(section: Int): String =
    filter { it.section == section && !it.inBrackets }.joinToString(" ") { it.text }

/** Isi kurung dipisah, dan tanda hubung berspasi memulai bagian baru. Gaya Jepang "Judul -Japanese ver.-" juga kurung. */
private fun splitTitle(title: String): List<TitlePart> {
    val out = ArrayList<TitlePart>(4)
    val sb = StringBuilder()
    var depth = 0
    var section = 0
    var quoted = false
    var closingDash = -1
    fun flush(inBrackets: Boolean) {
        if (sb.isNotBlank()) out += TitlePart(sb.toString(), section, inBrackets, inBrackets && quoted)
        sb.setLength(0)
    }
    for ((i, c) in title.withIndex()) {
        val afterSpace = i > 0 && title[i - 1].isWhitespace()
        when {
            i == closingDash -> flush(true)
            c in OPENING -> if (depth++ == 0) {
                flush(false)
                quoted = c in QUOTES
            } else {
                sb.append(' ')
            }
            c in CLOSING && depth > 0 -> if (--depth == 0) flush(true) else sb.append(' ')
            depth == 0 && c in DASHES && afterSpace && title.getOrNull(i + 1)?.isWhitespace() != false -> {
                flush(false)
                if (out.isNotEmpty()) section++
            }
            depth == 0 && c in DASHES && afterSpace && closingDash < 0 && title.endsWith(c) -> {
                flush(false)
                closingDash = title.lastIndex
            }
            else -> sb.append(c)
        }
    }
    flush(depth > 0)
    return out
}

private fun readTitle(parts: List<TitlePart>, credit: Names, title: String, isGuess: Boolean = false): SongIdentity {
    val reader = TitleReader(credit.names)
    val first = parts.firstOrNull()?.section
    val outside = parts.filter { it.section == first && !it.inBrackets }
    // "YOASOBI「アイドル」Official Music Video": yang di luar tanda kutip hanya nama artis dan kata video.
    val quoted = parts.firstOrNull { it.isQuoted }?.takeIf { outside.all { part -> reader.saysNothing(part.text) } }
    val all = StringBuilder()
    val main = ArrayList<String>(8)
    for (part in parts) {
        val words = when {
            part === quoted || quoted == null && part in outside -> reader.readMain(part.text).also { main += it }
            part in outside -> continue
            else -> reader.readNote(part.text)
        }
        words.forEach(all::append)
    }
    val whole = all.toString().ifEmpty { wordsOf(title).joinToString("") }
    val mainTitle = main.joinToString("")
    val notes = HashSet<String>(4)
    val translations = HashSet<String>(2)
    for (note in reader.notes) {
        if (note.isPlain && mainTitle.isNotEmpty() && note.words.all { isLatin(it) != isLatin(mainTitle) }) {
            translations += note.words.joinToString("")
        } else {
            notes += note.words
        }
    }
    return SongIdentity(
        titles = if (mainTitle.isEmpty()) setOf(whole) else (listOf(mainTitle) + scriptHalves(main, minLatin = 3) + translations).toSet(),
        allWords = whole,
        artists = credit.names.toSet(),
        mainArtist = credit.names.firstOrNull().orEmpty(),
        artistLine = credit.line,
        guests = reader.guests.toSet(),
        versions = reader.versions.toSet(),
        notes = if (mainTitle.isEmpty()) emptySet() else notes.toSet(),
        translations = translations.toSet(),
        isEdit = reader.isEdit,
        isGuess = isGuess,
    )
}

/** Menafsirkan tiap potongan judul dan mengembalikan kata yang benar-benar bagian dari judul. */
private class TitleReader(private val artists: Set<String>) {
    class Note(val words: List<String>, val isPlain: Boolean)

    val versions = HashSet<String>(4)
    val notes = ArrayList<Note>(2)
    val guests = HashSet<String>(4)
    var isEdit = false

    fun saysNothing(text: String): Boolean = wordsOf(text).all { it in NEUTRAL_WORDS } || readNames(text).names.any { it in artists }

    /** Tanpa kurung, penanda hanya dipercaya di ujung judul: "MONTAGEM TOMADA SLOWED", "Boy's a liar Pt. 2". */
    fun readMain(text: String): List<String> {
        val guestAt = guestStart(text)
        if (guestAt > 0) guests += readNames(text.substring(guestAt).dropWord()).names
        val words = ArrayList(wordsOf(if (guestAt > 0) text.substring(0, guestAt) else text))
        val total = words.size
        fun drop(count: Int) = repeat(count) { words.removeAt(words.lastIndex) }
        fun dropGrade() = if (words.size > 1 && words.last() in GRADES) words.removeAt(words.lastIndex) else ""
        while (words.size > 1) {
            val last = words.last()
            val before = words[words.size - 2]
            when {
                words.size > 2 && before in PART_WORDS && numberOf(last) != null -> {
                    versions += "pt${numberOf(last)}"
                    drop(2)
                }
                words.size > 2 && last == "up" && before in SPED_WORDS -> {
                    drop(2)
                    versions += dropGrade() + "sped"
                }
                last in CLEAR_VERSIONS || last in VERSIONS && isLatin(last) && !isLatin(before) -> {
                    drop(1)
                    versions += dropGrade() + VERSIONS.getValue(last)
                }
                last in VIDEO_WORDS || last in SOFT_VIDEO_WORDS && (words.size < total || before == "official") -> drop(1)
                else -> return words
            }
        }
        return words
    }

    /** Isi kurung atau bagian setelah tanda hubung. */
    fun readNote(text: String): List<String> {
        val words = wordsOf(text)
        val first = words.firstOrNull()
        if (first == null || first in PRODUCER_WORDS) return emptyList()
        if (first in GUEST_WORDS || first == "with") {
            if (words.none { it in LYRIC_WORDS }) guests += readNames(text.dropWord()).names
            return emptyList()
        }
        val named = readNames(text).names
        if (named.isNotEmpty() && named.all { it in artists }) return emptyList()

        val found = HashSet<String>(4)
        val rest = ArrayList<String>(words.size)
        var isVersion = false
        var isMix = false
        var isCut = false
        var isShort = false
        var grade = ""
        var i = 0
        while (i < words.size) {
            val word = words[i]
            val next = words.getOrNull(i + 1)
            val pair = next?.let { PAIRS[word + it] }
            val part = if (word in PART_WORDS) next?.let(::numberOf) else null
            when {
                word in GRADES && (next in SPED_WORDS || next == "slowed") -> grade = word
                part != null -> found += "pt$part"
                pair != null -> found += grade + pair
                word in VERSIONS -> found += (if (word == "slowed") grade else "") + VERSIONS.getValue(word)
                word.length in 2..3 && word.endsWith('d') && word.dropLast(1).all(Char::isDigit) -> found += word
                word in VERSION_WORDS -> isVersion = true
                word == "mix" -> isMix = true
                word == "edit" -> isCut = true
                word in SHORT_WORDS -> isShort = true
                word in NEUTRAL_WORDS || word in FILLER_WORDS -> Unit
                isLatin(word) -> rest += word
                else -> {
                    val meaning = CJK_NEUTRAL_WORDS.fold(word) { left, neutral -> left.replace(neutral, "") }
                    val tags = CJK_VERSIONS.filterKeys { it in meaning }.values
                    found += tags
                    if (CJK_VERSION_WORDS.any { it in meaning }) {
                        if (tags.isEmpty()) found += meaning
                    } else if (tags.isEmpty() && meaning.isNotEmpty()) {
                        rest += meaning
                    }
                }
            }
            i += if (part != null || pair != null) 2 else 1
        }
        if (words.any { it in REMASTER_WORDS }) rest.removeAll { it == "new" || it.length == 4 && it.all(Char::isDigit) }
        if ("ost" in words) found.removeAll { it.startsWith("pt") }
        // "(Originally Performed by ...)": nama artis aslinya tetap dicatat, karena satu penyanyi karaoke membawakan banyak lagu.
        if (words.any { it in RETOLD_WORDS } && "by" in words || "style" in words && "of" in words || "原曲歌手" in text) {
            rest.removeAll { it in RETOLD_WORDS || it == "style" }
            found += "cover"
        }
        when {
            // "Mini Version" dan "Taylor's Version" punya nama sendiri; "Live version" cukup dengan penandanya.
            isVersion && !isShort && "live" !in found -> {
                found += rest
                rest.clear()
            }
            isMix && !isShort && found.isEmpty() && rest.isNotEmpty() -> found += "remix"
            isCut && rest.any { word -> word.any(Char::isLetter) } -> found += "remix"
            isShort || isCut -> isEdit = true
        }
        versions += found
        if (rest.isNotEmpty()) notes += Note(rest, isPlain = found.isEmpty())
        return rest
    }
}

// ---- Nama artis ----

private class Names(val names: Set<String>, val line: String) {
    operator fun plus(other: Names) = Names(names + other.names, line.ifEmpty { other.line })
}

/** "Red Velvet (레드벨벳)", "Silk Sonic, Bruno Mars & Anderson .Paak", "Coldplay - Topic" menjadi nama satu per satu. */
private fun readNames(folded: String, isCredit: Boolean = false): Names {
    val names = LinkedHashSet<String>(4)
    val line = StringBuilder()
    val name = ArrayList<String>(4)
    fun flush() {
        while (isCredit && name.size > 1 && name.last() in CHANNEL_WORDS) name.removeAt(name.lastIndex)
        if (name.size > 1 && name.first() == "the") name.removeAt(0)
        val whole = name.joinToString("").let { if (isCredit && it.length > 6) it.removeSuffix("vevo") else it }
        if (whole !in UNKNOWN_ARTISTS) {
            names += whole
            names += scriptHalves(name, minLatin = 2)
            line.append(if ("the" in name) name.filter { it != "the" }.joinToString("") else whole)
        }
        name.clear()
    }
    val tokens = nameTokens(folded)
    for ((i, token) in tokens.withIndex()) {
        val next = tokens.getOrNull(i + 1)
        when {
            token == SPLIT || token == "cv" -> flush()
            // "Lil Nas X, Jack Harlow": huruf X di ujung nama bukan penghubung.
            token in NAME_JOINERS && name.isNotEmpty() && next != null && next != SPLIT && next !in NAME_JOINERS -> flush()
            else -> name += token
        }
    }
    flush()
    return Names(names, line.toString())
}

/** Kata-kata nama; tanda pemisah antarartis menjadi [SPLIT]. Kurung yang menempel bagian dari nama: "(G)I-DLE", "f(x)". */
private fun nameTokens(text: String): List<String> {
    val out = ArrayList<String>(8)
    var start = 0
    for (i in 0..text.length) {
        val c = text.getOrNull(i)
        val opens = c != null && c in OPENING && i > 0 && text[i - 1].isWhitespace()
        val closes = c != null && c in CLOSING
        if (c != null && c !in NAME_SEPARATORS && !opens && !closes) continue
        out += wordsOf(text.substring(start, i))
        if (c != null && !(closes && text.getOrNull(i + 1)?.isLetterOrDigit() == true)) out += SPLIT
        start = i + 1
    }
    return out
}

// ---- Kata ----

/** Huruf kecil tanpa aksen; huruf lebar, tebal, dan bergaya menjadi huruf biasa. */
private fun fold(raw: String): String {
    if (raw.all { it.code < 0x80 }) return raw.lowercase(Locale.ROOT)
    val sb = StringBuilder(raw.length)
    for (c in Normalizer.normalize(raw, Normalizer.Form.NFKD)) {
        when (c) {
            in '\u0300'..'\u036f' -> Unit
            'ø', 'Ø' -> sb.append('o')
            'ł', 'Ł' -> sb.append('l')
            'đ', 'Đ' -> sb.append('d')
            'ı' -> sb.append('i')
            'ß' -> sb.append("ss")
            'æ', 'Æ' -> sb.append("ae")
            'œ', 'Œ' -> sb.append("oe")
            else -> sb.append(c)
        }
    }
    return Normalizer.normalize(sb, Normalizer.Form.NFC).lowercase(Locale.ROOT)
}

/** Deretan huruf atau angka. Pindah aksara memulai kata baru ("live版" = "live", "版"); apostrof diabaikan. */
private fun wordsOf(text: String): List<String> {
    val out = ArrayList<String>(8)
    val sb = StringBuilder()
    fun flush() {
        if (sb.isNotEmpty()) out += sb.toString()
        sb.setLength(0)
    }
    for ((i, c) in text.withIndex()) {
        val beforeLetter = text.getOrNull(i + 1)?.isLetter() == true
        when {
            c.isLetterOrDigit() -> {
                if (sb.isNotEmpty() && isLatin(c) != isLatin(sb.last())) flush()
                sb.append(c)
            }
            // Tanda vokal Hindi dan Thai adalah bagian kata.
            c.category == CharCategory.NON_SPACING_MARK || c.category == CharCategory.COMBINING_SPACING_MARK -> sb.append(c)
            c in APOSTROPHES -> Unit
            c == '$' && (sb.isNotEmpty() || beforeLetter) -> sb.append('s') // Ke$ha, Ty Dolla $ign
            c == '!' && sb.isNotEmpty() && beforeLetter -> sb.append('i') // P!nk
            else -> {
                flush()
                if (c == '&') out += "and"
                // Karaoke "+3Key" dan "-3Key" berbeda nada.
                if ((c == '+' || c == '-') && isKeyShift(text, i + 1)) sb.append(if (c == '+') "up" else "down")
            }
        }
    }
    flush()
    return out
}

private fun isKeyShift(text: String, from: Int): Boolean {
    var i = from
    while (i < text.length && text[i].isDigit()) i++
    return i > from && text.startsWith("key", i)
}

internal fun isLatin(c: Char): Boolean = c.code < 0x250
private fun isLatin(word: String): Boolean = word.isEmpty() || isLatin(word[0])

/** "golden hour 初光" ditulis dalam dua aksara: kembalikan kedua bagiannya. */
private fun scriptHalves(words: List<String>, minLatin: Int): List<String> {
    if ((1 until words.size).count { isLatin(words[it]) != isLatin(words[it - 1]) } != 1) return emptyList()
    val (latin, other) = words.partition(::isLatin)
    return listOf(latin.joinToString("") to minLatin, other.joinToString("") to 2)
        .filter { (half, min) -> half.length >= min && half.any(Char::isLetter) }
        .map { it.first }
}

private fun numberOf(word: String): Int? = word.toIntOrNull() ?: ROMAN.indexOf(word).takeIf { it >= 0 }?.plus(1)

/** Awal "feat. X" tanpa kurung, atau -1. */
private fun guestStart(text: String): Int {
    var i = text.indexOf(" f")
    while (i >= 0) {
        val word = text.substring(i + 1).takeWhile(Char::isLetter)
        if (word in GUEST_WORDS) return i + 1
        i = text.indexOf(" f", i + 1)
    }
    return -1
}

private fun String.dropWord(): String = trimStart().dropWhile(Char::isLetter).dropWhile { !it.isLetterOrDigit() && it !in OPENING }

private fun withoutExtension(title: String): String {
    val dot = title.trimEnd().lastIndexOf('.')
    return if (dot > 0 && title.substring(dot + 1).trimEnd().lowercase(Locale.ROOT) in AUDIO_EXTENSIONS) title.substring(0, dot) else title
}

private const val SPLIT = "\u0000"
private const val QUOTES = "「『"
private const val OPENING = "([{【〔〈《$QUOTES"
private const val CLOSING = ")]}】〕〉》」』"
private const val DASHES = "-–—|~〜•·"
private const val NAME_SEPARATORS = ",&;/+•·・×、|"
private const val APOSTROPHES = "'’‘`´ʼ"
private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "m4a", "wav", "ogg", "opus", "aac", "webm")
private val ROMAN = listOf("i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix", "x")

private val UNKNOWN_ARTISTS = setOf("", "unknown", "unknownartist", "artistidakdiketahui", "various", "variousartists", "lokal", "streaming")
private val CHANNEL_WORDS = setOf("topic", "vevo", "official", "channel")
private val NAME_JOINERS = setOf("feat", "ft", "featuring", "with", "and", "x", "vs", "dan")

private val GUEST_WORDS = setOf("feat", "ft", "featuring")
private val PRODUCER_WORDS = setOf("prod", "produced", "producer")
private val PART_WORDS = setOf("pt", "part", "vol", "volume", "chapter")
private val SPED_WORDS = setOf("sped", "speed", "speeded")
private val GRADES = setOf("ultra", "super", "extreme", "extremely", "mega", "hyper", "very", "extra", "more")
private val VERSION_WORDS = setOf("version", "ver", "vers", "versi", "versao", "versione", "versja")
private val SHORT_WORDS = setOf("single", "radio", "short", "promo")
private val LYRIC_WORDS = setOf("lyric", "lyrics", "lirik", "letra", "subtitles")
private val REMASTER_WORDS = setOf("remaster", "remastered", "remasterizado", "remasterise", "remasterisee")
private val RETOLD_WORDS = setOf("originally", "performed", "made", "famous", "popular", "popularized", "popularised")
private val FILLER_WORDS = setOf("the", "a", "an", "of", "in", "on", "at", "to", "and", "by", "for", "from", "as", "m", "v")

/** Keterangan yang tidak mengubah rekamannya. */
private val NEUTRAL_WORDS = REMASTER_WORDS + LYRIC_WORDS + setOf(
    "official", "oficial", "officiel", "resmi", "audio", "video", "videoclip", "clip", "klip", "mv", "music", "musik", "visualizer",
    "visualiser", "hd", "hq", "uhd", "4k", "8k", "1080p", "720p", "kbps", "320kbps", "128kbps", "flac", "mp3", "explicit", "clean",
    "uncensored", "bonus", "track", "original", "album", "full", "main", "studio", "stereo", "mono", "sound", "sub", "indo",
    "terjemahan", "color", "coded", "han", "rom", "eng", "romanized", "free", "download",
)
private val VIDEO_WORDS = setOf("lyrics", "lirik", "mv", "hd", "hq", "official", "video", "visualizer", "visualiser")
private val SOFT_VIDEO_WORDS = setOf("music", "audio", "lyric", "klip")

private val VERSIONS: Map<String, String> = buildMap {
    fun tag(tag: String, vararg words: String) = words.forEach { put(it, tag) }
    tag("slowed", "slowed")
    tag("sped", "spedup", "speedup", "sped")
    tag("remix", "remix", "rmx", "remixed", "remixes", "bootleg", "flip", "rework", "mashup")
    tag("live", "live", "unplugged", "concert", "konser")
    tag("acoustic", "acoustic", "akustik", "acoustique", "acustico", "acustica")
    tag("instrumental", "instrumental", "inst", "instr", "instrumentals")
    tag("cover", "cover", "covers", "covered", "tribute", "parody")
    tag("reverb", "reverb", "reverbed")
    tag("acapella", "acapella", "acappella")
    tag("orchestral", "orchestral", "orchestra", "symphonic", "symphony")
    tag("guitar", "guitar", "gitar")
    for (word in listOf(
        "nightcore", "daycore", "karaoke", "stripped", "demo", "extended", "reprise", "medley", "ringtone", "workout", "lofi", "piano",
        "violin", "cello", "ukulele", "saxophone", "flute", "harp", "kalimba", "strings", "jazz", "techno", "house", "phonk",
        "hardstyle", "dubstep", "reggae", "bachata", "koplo", "dangdut", "gospel", "chiptune", "lullaby",
    )) put(word, word)
    tag("lang-ja", "japanese", "jepang")
    tag("lang-en", "english", "inggris")
    tag("lang-ko", "korean", "korea")
    tag("lang-zh", "chinese", "mandarin")
    tag("lang-es", "spanish", "espanol")
    tag("lang-fr", "french", "francais", "francaise")
    tag("lang-de", "german", "deutsch")
    tag("lang-it", "italian", "italiano")
    tag("lang-id", "indonesian", "indonesia")
    tag("lang-pt", "portuguese", "portugues")
}

/** Penanda yang ditulis dalam dua kata. */
private val PAIRS = mapOf(
    "spedup" to "sped", "speedup" to "sped", "speededup" to "sped", "sloweddown" to "slowed", "offvocal" to "instrumental",
    "backingtrack" to "instrumental", "minusone" to "instrumental", "tvsize" to "tvsize", "tvversion" to "tvsize",
    "musicbox" to "musicbox", "lofi" to "lofi", "acapella" to "acapella", "acappella" to "acapella",
)

/** Cukup jelas walau tanpa kurung, karena hampir tidak pernah menjadi akhir judul asli. */
private val CLEAR_VERSIONS = setOf("slowed", "spedup", "speedup", "nightcore", "reverb", "karaoke", "instrumental", "remix")

private val CJK_VERSIONS = mapOf(
    "カラオケ" to "karaoke", "노래방" to "karaoke", "オフボーカル" to "instrumental", "インスト" to "instrumental", "伴奏" to "instrumental",
    "纯音乐" to "instrumental", "반주" to "instrumental", "ライブ" to "live", "现场" to "live", "現場" to "live", "라이브" to "live",
    "リミックス" to "remix", "混音" to "remix", "리믹스" to "remix", "アコースティック" to "acoustic", "어쿠스틱" to "acoustic",
    "ピアノ" to "piano", "钢琴" to "piano", "피아노" to "piano", "歌ってみた" to "cover", "カバー" to "cover", "翻唱" to "cover",
    "커버" to "cover", "加速" to "sped", "降速" to "slowed", "慢速" to "slowed", "日本語" to "lang-ja", "일본어" to "lang-ja",
    "英語" to "lang-en", "영어" to "lang-en", "韓国語" to "lang-ko",
)
private val CJK_VERSION_WORDS = listOf("バージョン", "버전", "版")
private val CJK_NEUTRAL_WORDS = listOf("가사", "뮤직비디오", "公式", "歌詞", "歌词", "字幕", "官方", "完整版")
