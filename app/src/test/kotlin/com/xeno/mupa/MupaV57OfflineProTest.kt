package com.xeno.mupa

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.ui.player.OfflineSmartQueueEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV57OfflineProTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        album: String? = null,
        source: AudioSourceType = AudioSourceType.LOCAL,
        isFav: Boolean = false,
        playCount: Int = 0,
    ) = Track(
        id = id,
        title = title,
        artistName = artist,
        albumTitle = album,
        durationMs = 210_000L,
        sourceType = source,
        isFavorite = isFav,
        playCount = playCount,
    )

    @Test
    fun offlinePlayabilityGuard_filtersOutUndownloadedCloudTracks() {
        val local = track("content://audio/1", "Lokal 1", "Artis A", source = AudioSourceType.LOCAL)
        val downloaded = track("yt_dl_1", "Unduhan 1", "Artis B", source = AudioSourceType.STREAMING)
        val cloudOnly = track("yt_cloud_1", "Awan 1", "Artis C", source = AudioSourceType.STREAMING)

        val downloadedIds = setOf("yt_dl_1")
        assertTrue(OfflineSmartQueueEngine.isPlayableOffline(local, downloadedIds))
        assertTrue(OfflineSmartQueueEngine.isPlayableOffline(downloaded, downloadedIds))
        assertFalse(OfflineSmartQueueEngine.isPlayableOffline(cloudOnly, downloadedIds))

        val filtered = OfflineSmartQueueEngine.filterPlayableOffline(
            tracks = listOf(local, downloaded, cloudOnly),
            downloadedIds = downloadedIds,
        )
        assertEquals(listOf("content://audio/1", "yt_dl_1"), filtered.map { it.id })
    }

    @Test
    fun offlineSmartQueue_ranksSameArtistAlbumBpmAndAvoidsSkippedAndDuplicates() {
        val seed = track("t0", "Sorai", "Nadin Amizah", album = "Selamat Ulang Tahun")
        val sameAlbumAndBpm = track("t1", "Bertaut", "Nadin Amizah", album = "Selamat Ulang Tahun", isFav = true)
        val skippedSameArtist = track("t2", "Skip Me", "Nadin Amizah", album = "Selamat Ulang Tahun")
        val differentArtistCloseBpm = track("t3", "Secukupnya", "Hindia", album = "Menari Dengan Bayangan", isFav = true)
        val duplicateTitle = track("t4", "Sorai", "Nadin Amizah", album = "Single")
        val farBpm = track("t5", "Hard EDM", "DJ X", album = "Club")

        val pool = listOf(sameAlbumAndBpm, skippedSameArtist, differentArtistCloseBpm, duplicateTitle, farBpm)
        val bpms = mapOf(
            "t0" to 92f,
            "t1" to 94f,
            "t2" to 90f,
            "t3" to 96f,
            "t5" to 155f,
        )

        val picked = OfflineSmartQueueEngine.pickSmartOfflineTracks(
            seed = seed,
            offlinePool = pool,
            existingQueue = listOf(seed),
            skippedTrackIds = setOf("t2"),
            favoriteTrackIds = setOf("t1", "t3"),
            trackBpms = bpms,
            limit = 4,
        )

        // Duplikat judul+artis ("t4") harus dibuang
        assertFalse(picked.any { it.id == "t4" })
        // Lagu pertama sebaiknya artis berbeda (diversity dari seed Nadin Amizah) -> Hindia ("t3")
        assertEquals("t3", picked.first().id)
        // Lagu yang di-skip ("t2") berada di posisi paling akhir
        assertEquals("t2", picked.last().id)
    }
}
