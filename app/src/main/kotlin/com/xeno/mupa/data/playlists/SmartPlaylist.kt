package com.xeno.mupa.data.playlists

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import kotlinx.serialization.Serializable

const val SMART_PLAYLIST_PREFIX = "smart_"
const val SMART_MOST_PLAYED_ID = "smart_most_played"
const val SMART_FORGOTTEN_ID = "smart_forgotten"
const val SMART_NEW_FAVORITES_ID = "smart_new_favorites"
const val SMART_NOT_DOWNLOADED_ID = "smart_not_downloaded"

fun isSmartPlaylistId(id: String): Boolean = id.startsWith(SMART_PLAYLIST_PREFIX)

@Serializable
enum class SmartField { GENRE, ARTIST, PLAYS, LAST_PLAYED, DOWNLOADED }

/**
 * Satu syarat. [text] berisi nama [MusicScene] atau nama artis, [number] jumlah putar minimal atau jumlah hari,
 * dan [not] membaliknya: "lebih dari N hari lalu" atau "belum diunduh".
 */
@Serializable
data class SmartRule(
    val field: SmartField,
    val text: String = "",
    val number: Int = 0,
    val not: Boolean = false,
) {
    val isComplete: Boolean
        get() = when (this.field) {
            SmartField.GENRE -> MusicScene.entries.any { it.name == text && it != MusicScene.UNKNOWN }
            SmartField.ARTIST -> text.isNotBlank()
            SmartField.PLAYS, SmartField.LAST_PLAYED -> number > 0
            SmartField.DOWNLOADED -> true
        }
}

/** Playlist buatan pengguna. Isinya tidak disimpan, hanya syaratnya; lagu harus memenuhi semuanya. */
@Serializable
data class SmartPlaylist(val id: String, val name: String, val rules: List<SmartRule>) {
    val isValid: Boolean
        get() = isSmartPlaylistId(id) && name.isNotBlank() && rules.size in 1..MAX_RULES && rules.all { it.isComplete }

    companion object {
        const val MAX_RULES = 3
    }
}

/** Satu lagu yang dikenal Mupa beserta riwayatnya. Lagu yang sama dari penyedia berbeda digabung. */
internal class SmartSong(
    val track: Track,
    val plays: Int,
    val recentPlays: Int,
    val lastPlayedMs: Long,
    val isDownloaded: Boolean,
    /** 0 bila bukan favorit. */
    val favoritedAtMs: Long,
) {
    val isFavorite: Boolean get() = favoritedAtMs > 0L
    val scene: MusicScene by lazy(LazyThreadSafetyMode.PUBLICATION) {
        MupaTasteClassifier.classifyScene(track.title, track.artistName, track.albumTitle)
    }
}

internal object SmartPlaylistEngine {
    const val DAY_MS = 86_400_000L
    private const val READY_LIMIT = 50
    private const val CUSTOM_LIMIT = 200

    fun library(
        plays: List<BackupPlayEventRecord>,
        favorites: List<Track>,
        downloads: List<Track>,
        nowMs: Long,
    ): List<SmartSong> {
        class Entry(var track: Track) {
            var plays = 0
            var recent = 0
            var last = 0L
            var downloaded = false
            var favoritedAt = 0L
        }

        val byKey = LinkedHashMap<String, Entry>()
        // Menormalkan judul itu mahal, dan satu lagu bisa muncul ratusan kali di riwayat.
        val keyById = HashMap<String, String>()
        fun entry(track: Track): Entry =
            byKey.getOrPut(keyById.getOrPut(track.id) { SmartQueueFilter.canonicalTrackKey(track) }) { Entry(track) }

        // Berkas di HP didahulukan sebagai wakil lagu, lalu favorit, lalu riwayat.
        for (t in downloads) entry(t).downloaded = true
        favorites.forEachIndexed { i, t ->
            val e = entry(t)
            if (t.sourceType == AudioSourceType.LOCAL) e.downloaded = true
            // Favorit lama tidak punya tanggal: urutannya tetap dijaga, dan dianggap sudah lama.
            e.favoritedAt = maxOf(e.favoritedAt, t.dateAddedEpochMs.takeIf { it > 0L } ?: (favorites.size - i).toLong())
        }
        for (p in plays) {
            val source = runCatching { AudioSourceType.valueOf(p.sourceType) }.getOrDefault(AudioSourceType.STREAMING)
            val e = entry(Track(p.trackId, p.title, p.artistName, p.albumTitle, p.trackMs, p.artworkUrl, sourceType = source))
            if (source == AudioSourceType.LOCAL) e.downloaded = true
            e.plays++
            if (nowMs - p.startedAtMs <= 30 * DAY_MS) e.recent++
            e.last = maxOf(e.last, p.startedAtMs)
        }
        return byKey.values.map { e ->
            SmartSong(e.track.copy(isFavorite = e.favoritedAt > 0L), e.plays, e.recent, e.last, e.downloaded, e.favoritedAt)
        }
    }

    fun mostPlayed(songs: List<SmartSong>): List<Track> =
        songs.filter { it.recentPlays >= 2 }
            .sortedWith(compareByDescending<SmartSong> { it.recentPlays }.thenByDescending { it.lastPlayedMs })
            .firstTracks()

    /** Dulu disukai, sudah sebulan tidak terdengar. */
    fun forgotten(songs: List<SmartSong>, nowMs: Long): List<Track> {
        val monthAgo = nowMs - 30 * DAY_MS
        return songs.filter { (it.plays >= 3 || it.isFavorite) && it.lastPlayedMs < monthAgo && it.favoritedAtMs < monthAgo }
            .sortedWith(compareByDescending<SmartSong> { it.plays }.thenBy { it.lastPlayedMs })
            .firstTracks()
    }

    fun newFavorites(songs: List<SmartSong>): List<Track> =
        songs.filter { it.isFavorite }.sortedByDescending { it.favoritedAtMs }.firstTracks()

    fun notDownloaded(songs: List<SmartSong>): List<Track> =
        songs.filter { !it.isDownloaded && (it.isFavorite || it.plays >= 3) }
            .sortedWith(compareByDescending<SmartSong> { it.plays }.thenByDescending { it.favoritedAtMs })
            .firstTracks()

    fun matching(songs: List<SmartSong>, rules: List<SmartRule>, nowMs: Long): List<Track> {
        // Genre paling mahal dihitung, jadi diperiksa terakhir.
        val ordered = rules.sortedBy { it.field == SmartField.GENRE }
        return songs.filter { song -> ordered.all { matches(song, it, nowMs) } }
            .sortedWith(compareByDescending<SmartSong> { it.plays }.thenByDescending { it.lastPlayedMs })
            .firstTracks(CUSTOM_LIMIT)
    }

    private fun matches(song: SmartSong, rule: SmartRule, nowMs: Long): Boolean = when (rule.field) {
        SmartField.GENRE -> song.scene.name == rule.text
        SmartField.ARTIST -> song.track.artistName.contains(rule.text.trim(), ignoreCase = true)
        SmartField.PLAYS -> song.plays >= rule.number
        SmartField.LAST_PLAYED -> (song.lastPlayedMs >= nowMs - rule.number * DAY_MS) != rule.not
        SmartField.DOWNLOADED -> song.isDownloaded != rule.not
    }

    private fun List<SmartSong>.firstTracks(limit: Int = READY_LIMIT): List<Track> = take(limit).map { it.track }
}
