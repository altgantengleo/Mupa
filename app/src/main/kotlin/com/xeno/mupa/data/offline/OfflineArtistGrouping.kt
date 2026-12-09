package com.xeno.mupa.data.offline

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track

enum class OfflineArtistOriginFilter(val label: String) {
    ALL("Semua"),
    DOWNLOADS("Unduhan"),
    FOLDERS("Folder"),
}

data class OfflineArtistBucket(
    val artist: Artist,
    val tracks: List<Track>,
    val downloadedCount: Int,
    val localFolderCount: Int,
    val lyricsCount: Int,
    val totalBytes: Long,
) {
    val sourceBadge: String
        get() = when {
            downloadedCount > 0 && localFolderCount > 0 -> "Unduhan · Folder"
            downloadedCount > 0 -> "Unduhan"
            else -> "Folder"
        }
}

/**
 * Pengelompokan artis offline cerdas untuk Folder Lokal & Unduhan (Mupa v5.0.0):
 * - Memisahkan nama kolaborasi (`,`, `&`, `feat.`, `ft.`, `×`) tanpa menduplikasi track di artis yang sama.
 * - Menghitung statistik per artis: jumlah lagu unduhan, lagu folder lokal, lagu berlirik offline, dan total MB.
 */
object OfflineArtistGrouping {

    const val SINGLE_IMPORTS_FOLDER_KEY = "__single_imports__"

    private val artistSplitRegex = Regex("""(?i)\s*(?:,|\s&\s|\bfeat\.?\b|\bft\.?\b|×)\s*""")
    private val ignoredArtists = setOf(
        "",
        "unknown",
        "<unknown>",
        "unknown artist",
        "artis tidak diketahui",
        "various",
        "various artists",
        "mupa",
        "lokal",
    )

    fun extractArtistNames(rawArtist: String): List<String> {
        val trimmed = rawArtist.trim()
        if (trimmed.isEmpty() || trimmed.lowercase() in ignoredArtists) return emptyList()
        val parts = artistSplitRegex.split(trimmed)
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in ignoredArtists }
        return if (parts.isNotEmpty()) parts.distinctBy { it.lowercase() } else listOf(trimmed)
    }

    fun groupArtists(
        tracks: List<Track>,
        downloadedTrackIds: Set<String> = emptySet(),
        offlineLyricsTrackIds: Set<String> = emptySet(),
        trackSizes: Map<String, Long> = emptyMap(),
        sortAlphabetical: Boolean = false,
    ): List<OfflineArtistBucket> {
        if (tracks.isEmpty()) return emptyList()
        val buckets = LinkedHashMap<String, Pair<String, MutableList<Track>>>()

        tracks.distinctBy { it.id }.forEach { track ->
            val names = extractArtistNames(track.artistName)
            for (name in names) {
                val key = name.lowercase()
                val entry = buckets[key]
                if (entry == null) {
                    buckets[key] = name to mutableListOf(track)
                } else if (entry.second.none { it.id == track.id }) {
                    entry.second.add(track)
                }
            }
        }

        val comparator = if (sortAlphabetical) {
            compareBy<Pair<String, MutableList<Track>>> { it.first.lowercase() }
        } else {
            compareByDescending<Pair<String, MutableList<Track>>> { (_, list) -> list.size }
                .thenByDescending { (_, list) -> list.sumOf { it.playCount } }
                .thenBy { it.first.lowercase() }
        }

        return buckets.values
            .sortedWith(comparator)
            .map { (displayName, list) ->
                val dlCount = list.count { it.id in downloadedTrackIds || it.sourceType == AudioSourceType.STREAMING }
                val localCount = list.count { it.sourceType == AudioSourceType.LOCAL && it.id !in downloadedTrackIds }
                val lyrCount = list.count { it.id in offlineLyricsTrackIds }
                val bytes = list.sumOf { trackSizes[it.id] ?: 0L }
                OfflineArtistBucket(
                    artist = Artist(
                        id = "off_art_${displayName.lowercase().hashCode()}",
                        name = displayName,
                        artworkUrl = list.firstNotNullOfOrNull { it.artworkUrl },
                        sourceType = AudioSourceType.LOCAL,
                    ),
                    tracks = list.toList(),
                    downloadedCount = dlCount,
                    localFolderCount = localCount,
                    lyricsCount = lyrCount,
                    totalBytes = bytes,
                )
            }
    }
}
