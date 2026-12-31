package com.xeno.mupa.data.kita

import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/** Judul dan artis saja; sampul dan alamat lagunya dicari di HP masing-masing. */
data class CardSong(val title: String, val artist: String) {
    val key: String get() = SmartQueueFilter.canonicalTrackKey(Track(id = "", title = title, artistName = artist))
    val artistKey: String get() = SmartQueueFilter.extractPrimaryArtist(artist)
}

/**
 * Ringkasan selera yang dibagikan lewat kode QR: nama, porsi genre, lagu teratas, dan beberapa artis lain.
 * Riwayat, waktu mendengarkan, dan akun tidak pernah ikut.
 */
data class TasteCard(
    val name: String,
    val genres: Map<MusicScene, Int>,
    val songs: List<CardSong>,
    val otherArtists: List<String> = emptyList(),
) {
    val artistKeys: Set<String>
        get() = (songs.map { it.artistKey } + otherArtists.map { SmartQueueFilter.extractPrimaryArtist(it) }).filterTo(LinkedHashSet()) { it.isNotEmpty() }

    /** Lagu paling belakang dilepas sampai kodenya cukup kecil untuk dipindai dengan mudah. */
    fun encode(): String {
        var card = this
        while (true) {
            val code = PREFIX + Base45.encode(deflate(card.toText().toByteArray()))
            if (code.length <= MAX_CODE || card.songs.size <= MIN_SONGS) return code
            card = if (card.otherArtists.isNotEmpty() && card.songs.size <= 12) {
                card.copy(otherArtists = card.otherArtists.dropLast(1))
            } else {
                card.copy(songs = card.songs.dropLast(1))
            }
        }
    }

    private fun toText() = buildString {
        append(name.clean(MAX_NAME)).append('\n')
        append(genres.entries.filter { it.key != MusicScene.UNKNOWN && it.value > 0 }.joinToString(",") { "${it.key.name}=${it.value}" }).append('\n')
        append(otherArtists.joinToString("\t") { it.clean(MAX_TEXT) }).append('\n')
        songs.forEach { append(it.title.clean(MAX_TEXT)).append('\t').append(it.artist.clean(MAX_TEXT)).append('\n') }
    }

    companion object {
        const val PREFIX = "MUPA1:"
        const val MIN_SONGS = 5
        const val MAX_SONGS = 16

        /** Muat di kode 77 x 77 kotak. */
        const val MAX_CODE = 758
        private const val MAX_NAME = 28
        private const val MAX_TEXT = 60
        private const val MAX_BYTES = 8 * 1024

        /** Null bila bukan kode Mix Kita atau isinya rusak. Isinya datang dari orang lain, jadi semuanya dibatasi. */
        fun decode(code: String): TasteCard? {
            if (!code.startsWith(PREFIX) || code.length > 4_000) return null
            return runCatching {
                val lines = String(inflate(Base45.decode(code.substring(PREFIX.length)))).split('\n')
                val genres = lines[1].split(',').mapNotNull { part ->
                    val (name, share) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                    val scene = MusicScene.entries.firstOrNull { it.name == name && it != MusicScene.UNKNOWN } ?: return@mapNotNull null
                    scene to (share.toIntOrNull()?.coerceIn(0, 100) ?: return@mapNotNull null)
                }.toMap()
                val songs = lines.drop(3).take(MAX_SONGS).mapNotNull { line ->
                    val cells = line.split('\t')
                    if (cells.size != 2) return@mapNotNull null
                    CardSong(cells[0].clean(MAX_TEXT), cells[1].clean(MAX_TEXT)).takeIf { it.title.isNotEmpty() && it.artistKey.isNotEmpty() }
                }.distinctBy { it.key }
                val artists = lines[2].split('\t').map { it.clean(MAX_TEXT) }.filter { it.isNotEmpty() }.take(20)
                TasteCard(lines[0].clean(MAX_NAME), genres, songs, artists).takeIf { songs.isNotEmpty() }
            }.getOrNull()
        }

        private fun String.clean(max: Int) = filterNot { it.isISOControl() }.trim().let { text ->
            // Jangan memotong emoji di tengah.
            if (text.length <= max) text else text.take(max).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }.trim()
        }

        private fun deflate(bytes: ByteArray): ByteArray {
            val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
            try {
                deflater.setInput(bytes)
                deflater.finish()
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(1024)
                while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
                return out.toByteArray()
            } finally {
                deflater.end()
            }
        }

        private fun inflate(bytes: ByteArray): ByteArray {
            val inflater = Inflater(true)
            try {
                inflater.setInput(bytes)
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(1024)
                while (!inflater.finished()) {
                    val n = inflater.inflate(buffer)
                    if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                    out.write(buffer, 0, n)
                    require(out.size() <= MAX_BYTES)
                }
                return out.toByteArray()
            } finally {
                inflater.end()
            }
        }
    }
}

/** RFC 9285. Kode QR menyimpan huruf besar dan angka jauh lebih rapat daripada teks biasa. */
internal object Base45 {
    private const val CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"

    fun encode(bytes: ByteArray): String = buildString {
        var i = 0
        while (i < bytes.size) {
            val hasTwo = i + 1 < bytes.size
            var n = bytes[i].toInt() and 0xFF
            if (hasTwo) n = n * 256 + (bytes[i + 1].toInt() and 0xFF)
            repeat(if (hasTwo) 3 else 2) {
                append(CHARS[n % 45])
                n /= 45
            }
            i += 2
        }
    }

    fun decode(text: String): ByteArray {
        val out = ByteArrayOutputStream(text.length)
        var i = 0
        while (i < text.length) {
            val size = minOf(3, text.length - i)
            require(size >= 2)
            var n = 0
            for (k in size - 1 downTo 0) {
                val digit = CHARS.indexOf(text[i + k])
                require(digit >= 0)
                n = n * 45 + digit
            }
            require(n < if (size == 3) 65_536 else 256)
            if (size == 3) out.write(n shr 8)
            out.write(n and 0xFF)
            i += size
        }
        return out.toByteArray()
    }
}
