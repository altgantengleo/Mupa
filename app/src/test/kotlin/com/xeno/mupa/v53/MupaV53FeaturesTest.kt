package com.xeno.mupa.v53

import com.xeno.mupa.data.auth.MupaYouTubeSyncRepository
import com.xeno.mupa.data.auth.YouTubeSyncSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV53FeaturesTest {

    @Test
    fun `YouTubeSyncSummary formats human-readable Indonesian status cleanly`() {
        val summary = YouTubeSyncSummary(likedAdded = 18, playlistsSynced = 3, playlistTracksAdded = 64)
        assertEquals("18 favorit baru · 3 playlist (64 lagu)", summary.formatLabel())

        val likesOnly = YouTubeSyncSummary(likedAdded = 5, playlistsSynced = 0, playlistTracksAdded = 0)
        assertEquals("5 favorit baru", likesOnly.formatLabel())
    }

    @Test
    fun `filterSyncablePlaylistTitles excludes system Liked Music and Episodes buckets`() {
        val filtered = MupaYouTubeSyncRepository.filterSyncablePlaylistTitles(
            listOf("Liked Music", "Lagu yang disukai", "Episodes for Later", "  Chill K-Pop  ", "Night Drive"),
        )
        assertEquals(listOf("Chill K-Pop", "Night Drive"), filtered)
        assertTrue(filtered.none { it.equals("Liked Music", ignoreCase = true) })
    }
}
