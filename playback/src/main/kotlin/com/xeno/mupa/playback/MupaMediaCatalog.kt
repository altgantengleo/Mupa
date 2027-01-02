package com.xeno.mupa.playback

import android.net.Uri
import com.xeno.mupa.core.model.Track
import java.net.URLDecoder
import java.net.URLEncoder

/** Pustaka yang bisa dijelajahi dari luar aplikasi, misalnya Android Auto. Isinya disediakan modul `app`. */
interface MupaMediaCatalog {
    /** Bagian teratas. Android Auto menampilkan paling banyak empat. */
    suspend fun sections(): List<Folder>

    /** Menyiapkan alamat lagu unduhan sebelum antrean diputar tanpa layar aplikasi. */
    fun prepareOfflineSongs()

    /** Memuat EQ, efek, dan kecepatan perangkat audio yang sedang dipakai. */
    fun applySavedSound()

    /** Isi satu folder, atau null bila folder itu tidak ada. */
    suspend fun contents(folderId: String): Contents?

    suspend fun search(query: String): List<Track>

    /** Lagu untuk permintaan suara tanpa judul, misalnya "putar musik". */
    suspend fun somethingToPlay(): List<Track>

    /** Alamat sampul yang boleh dibuka aplikasi lain, atau null bila tidak ada. */
    fun shareableArtwork(url: String?): Uri?

    fun isFavorite(track: Track): Boolean

    /** Mengembalikan status favorit yang baru. */
    fun toggleFavorite(track: Track): Boolean

    data class Folder(
        val id: String,
        val title: String,
        val subtitle: String? = null,
        val artworkUrl: String? = null,
    )

    data class Contents(
        val folders: List<Folder> = emptyList(),
        val tracks: List<Track> = emptyList(),
    )
}

/**
 * Id yang dikirim ke penjelajah. Id lagu membawa foldernya, supaya memilih satu lagu memutar seluruh daftar dari lagu itu.
 */
internal sealed interface MupaBrowseId {
    data object Root : MupaBrowseId
    data class Folder(val folderId: String) : MupaBrowseId
    data class Song(val folderId: String, val trackId: String) : MupaBrowseId

    fun encode(): String = when (this) {
        Root -> ROOT
        is Folder -> FOLDER_PREFIX + escape(folderId)
        is Song -> SONG_PREFIX + escape(folderId) + ":" + escape(trackId)
    }

    companion object {
        private const val ROOT = "mupa:root"
        private const val FOLDER_PREFIX = "mupa:folder:"
        private const val SONG_PREFIX = "mupa:song:"
        const val SEARCH_FOLDER_PREFIX = "search/"

        fun parse(raw: String): MupaBrowseId? = when {
            raw == ROOT -> Root
            raw.startsWith(FOLDER_PREFIX) -> unescape(raw.removePrefix(FOLDER_PREFIX))?.let(::Folder)
            raw.startsWith(SONG_PREFIX) -> {
                val parts = raw.removePrefix(SONG_PREFIX).split(':')
                val folder = parts.getOrNull(0)?.let(::unescape)
                val track = parts.getOrNull(1)?.let(::unescape)
                if (parts.size == 2 && folder != null && track != null) Song(folder, track) else null
            }
            else -> null
        }

        private fun escape(text: String): String = URLEncoder.encode(text, "UTF-8")

        private fun unescape(text: String): String? =
            runCatching { URLDecoder.decode(text, "UTF-8") }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}

/** Satu halaman daftar. Penjelajah lama meminta semuanya sekaligus, jadi jumlahnya dibatasi. */
internal fun <T> List<T>.browsePage(page: Int, pageSize: Int, max: Int = 500): List<T> {
    if (page < 0 || pageSize <= 0) return emptyList()
    val size = pageSize.coerceAtMost(max)
    val from = page.toLong() * size
    if (from >= this.size) return emptyList()
    return subList(from.toInt(), (from + size).coerceAtMost(this.size.toLong()).toInt())
}
