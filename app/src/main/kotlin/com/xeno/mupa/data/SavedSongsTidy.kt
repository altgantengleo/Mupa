package com.xeno.mupa.data

import android.content.Context
import android.util.Log
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.groupSongs
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository.Companion.isLocalFilePathMissing
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Merapikan lagu internet yang sudah tersimpan di Favorit, playlist, dan daftar unduhan.
 *
 * Sebelum V9 satu lagu bisa tersimpan beberapa kali bila datang dari katalog yang berbeda, dan sebelum V8.8 lama
 * mendengarkan bisa tercatat sebagai panjang lagu ("Play Date", 0:05).
 */
@Singleton
class SavedSongsTidy internal constructor(
    private val filesDir: File,
    private val favorites: FavoritesRepository,
    private val playlists: UserPlaylistStore,
    private val downloads: OfflineDownloadRepository?,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        favorites: FavoritesRepository,
        playlists: UserPlaylistStore,
        downloads: OfflineDownloadRepository,
    ) : this(context.filesDir, favorites, playlists, downloads)

    private val backupDir = File(filesDir, "sebelum_v9")

    /** Sekali saja setelah pembaruan. Selama berkas aslinya belum tersalin, tidak ada yang diubah. */
    suspend fun runOnce() {
        val done = File(backupDir, "selesai")
        if (done.exists() || !backUp()) return
        // Gagal di sini akan terulang setiap Mupa dibuka, jadi tidak boleh sampai menutup aplikasi.
        runSuspendCatching {
            tidy()
            done.createNewFile()
        }.onFailure { Log.w("MupaData", "Merapikan lagu tersimpan gagal", it) }
    }

    /** Salinan yang sudah ada tidak ditimpa: kalau tadi terputus di tengah, berkas aslinya mungkin sudah berubah. */
    private fun backUp(): Boolean = runCatching {
        backupDir.mkdirs()
        for (name in listOf("mupa_favorites.json", "mupa_user_playlists.json", "mupa_offline_tracks.json")) {
            val original = File(filesDir, name)
            val copy = File(backupDir, name)
            if (original.exists() && !copy.exists()) writeWhole(copy, original.readText())
        }
    }.onFailure { Log.w("MupaData", "Cadangan sebelum merapikan gagal", it) }.isSuccess

    suspend fun tidy() {
        val saved = downloads?.offlineTracks?.value.orEmpty()
        val longest = (saved + favorites.favorites.value + playlists.playlists.value.flatMap { it.tracks })
            .groupingBy { it.id }
            .fold(0L) { longest, song -> maxOf(longest, song.durationMs) }
        fun Track.withPlausibleLength(): Track = when {
            sourceType != AudioSourceType.STREAMING || durationMs !in 1..<SHORTEST_SONG_MS -> this
            else -> copy(durationMs = longest[id]?.takeIf { it >= SHORTEST_SONG_MS } ?: 0L)
        }

        downloads?.setLengths(saved.associate { it.id to it.withPlausibleLength().durationMs })
        val downloadedIds = saved.mapTo(HashSet()) { it.id }
        favorites.rewrite { songs -> mergeCopies(songs.map { it.withPlausibleLength() }, downloadedIds, newestFirst = true) }
        playlists.rewriteTracks { songs -> mergeCopies(songs.map { it.withPlausibleLength() }, downloadedIds, newestFirst = false) }
    }

    /** Lagu yang panjangnya belum tercatat mendapatkannya begitu diputar. */
    suspend fun rememberLength(trackId: String, realMs: Long) {
        fun Track.withLength() = if (id == trackId && durationMs <= 0L) copy(durationMs = realMs) else this
        favorites.rewrite { songs -> songs.map { it.withLength() } }
        playlists.rewriteTracks { songs -> songs.map { it.withLength() } }
        downloads?.setLengths(
            downloads.offlineTracks.value.filter { it.id == trackId }.associate { it.id to it.withLength().durationMs },
        )
    }

    private companion object {
        /** Lagu sungguhan hampir tidak pernah lebih pendek; panjang yang meragukan dikosongkan dan terisi saat diputar. */
        const val SHORTEST_SONG_MS = 30_000L
    }
}

/**
 * Satu entri per rekaman. Yang bertahan adalah yang sudah diunduh, kalau tidak ada maka yang paling lama ada di daftar.
 * Tempat dan tanggalnya milik yang paling lama, jadi urutan lagu lain tidak berubah. File di HP tidak ikut digabung.
 */
internal fun mergeCopies(saved: List<Track>, downloadedIds: Set<String>, newestFirst: Boolean): List<Track> {
    val songs = saved.distinctBy { it.id }
    val merged = HashMap<String, Track?>()
    for (copies in songs.filter { it.sourceType == AudioSourceType.STREAMING }.groupSongs(strict = true)) {
        if (copies.size < 2) continue
        val oldest = if (newestFirst) copies.last() else copies.first()
        val kept = copies.firstOrNull { it.id in downloadedIds } ?: oldest
        copies.forEach { merged[it.id] = null }
        merged[oldest.id] = kept.copy(
            durationMs = kept.durationMs.takeIf { it > 0L } ?: copies.maxOf { it.durationMs },
            artworkUrl = (listOf(kept) + copies).map { it.artworkUrl }.firstOrNull { !isLocalFilePathMissing(it) },
            dateAddedEpochMs = copies.map { it.dateAddedEpochMs }.filter { it > 0L }.minOrNull() ?: 0L,
        )
    }
    return if (merged.isEmpty()) songs else songs.mapNotNull { if (it.id in merged) merged[it.id] else it }
}
