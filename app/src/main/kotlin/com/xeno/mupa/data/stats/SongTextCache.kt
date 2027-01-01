package com.xeno.mupa.data.stats

import com.xeno.mupa.core.model.GenreIndex
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track

/**
 * Genre, artis utama, dan kunci lagu dari teks judul dan artis. Statistik menghitung ulang seluruh riwayat setiap ada
 * detik yang bertambah, padahal teksnya tidak berubah; menebaknya lagi setiap kali adalah beban terbesar Mupa di latar.
 */
internal class SongTextCache(
    private val classify: (title: String, artist: String, album: String?) -> MusicScene = MupaTasteClassifier::classifyScene,
) {
    private data class Song(val title: String, val artist: String, val album: String?)

    private val scenes = HashMap<Song, MusicScene>()
    private val artists = HashMap<String, String>()
    private val keys = HashMap<Song, String>()
    private var genreVersion = GenreIndex.version

    @Synchronized
    fun scene(title: String, artist: String, album: String?): MusicScene {
        val version = GenreIndex.version
        if (version != genreVersion) {
            scenes.clear()
            genreVersion = version
        }
        return scenes.remember(Song(title, artist, album)) { classify(title, artist, album) }
    }

    @Synchronized
    fun primaryArtist(artist: String): String =
        artists.remember(artist) { SmartQueueFilter.extractPrimaryArtist(artist) }

    @Synchronized
    fun trackKey(track: Track): String = keys.remember(Song(track.title, track.artistName, null)) {
        SmartQueueFilter.canonicalTrackKey(track, preserveOfficialVariants = false)
    }

    private inline fun <K, V> HashMap<K, V>.remember(key: K, compute: () -> V): V = this[key] ?: compute().also {
        if (size >= MAX_ENTRIES) clear()
        this[key] = it
    }

    private companion object {
        /** Dua kali riwayat rinci terpanjang: isi yang masih dipakai tidak pernah terbuang di tengah hitungan. */
        const val MAX_ENTRIES = 5_000
    }
}

/**
 * Jeda menyimpan detik mendengarkan. Di latar tidak ada layar yang menampilkannya, dan setiap simpan menulis ulang
 * riwayat penuh ke penyimpanan. Jeda dan ganti lagu tetap langsung tersimpan.
 */
internal fun listenedFlushMs(isForeground: Boolean): Long = if (isForeground) 5_000L else 30_000L
