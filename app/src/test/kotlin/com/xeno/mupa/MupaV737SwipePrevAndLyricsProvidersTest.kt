package com.xeno.mupa

import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.data.lyrics.LyricsResourceProtocol
import com.xeno.mupa.data.lyrics.LyricsSyncQuality
import com.xeno.mupa.data.lyrics.MupaLyricsResourceStore
import com.xeno.mupa.data.lyrics.SimpMusicLyricsProvider
import com.xeno.mupa.data.lyrics.syncQuality
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MupaV737SwipePrevAndLyricsProvidersTest {

    @Test
    fun simpMusic_parsesRichSyncWordTimedLyricsAndRejectsDurationMismatch() {
        val provider = SimpMusicLyricsProvider(OkHttpClient())
        val entry = Json.parseToJsonElement(
            """
            {
              "videoId": "MURua52_YPg",
              "songTitle": "My Ordinary Life",
              "artistName": "The Living Tombstone",
              "durationSeconds": 230,
              "richSyncLyrics": "[00:30.16] <00:30.16>They <00:30.50>tell <00:30.80>me\n[00:32.00] <00:32.00>Keep <00:32.40>it <00:32.70>simple",
              "syncedLyrics": "[00:30.00] They tell me\n[00:32.00] Keep it simple",
              "plainLyric": "They tell me\nKeep it simple"
            }
            """.trimIndent(),
        ).jsonObject

        val doc = provider.buildDocumentFromEntry(
            entry = entry,
            expectedDurationMs = 231_000L,
            resolvedProviderId = SimpMusicLyricsProvider.PROVIDER_ID,
            resolvedProviderLabel = "SimpMusic",
        )
        assertNotNull(doc)
        assertEquals(LyricsSyncQuality.WORD_SYNCED, doc!!.syncQuality())
        assertEquals(2, doc.lines.size)
        assertTrue(doc.lines.first().wordTimings.size >= 3)

        // Duration mismatch guard (> 12s difference rejected in candidate selection)
        val longMvEntry = Json.parseToJsonElement(
            """
            {
              "videoId": "9Zj0JOHJR-s",
              "songTitle": "My Ordinary Life",
              "artistName": "The Living Tombstone",
              "durationSeconds": 260
            }
            """.trimIndent(),
        ).jsonObject
        val picked = provider.selectBestCandidate(
            candidates = listOf(longMvEntry),
            cleanTitle = "My Ordinary Life",
            cleanArtist = "The Living Tombstone",
            expectedDurationMs = 231_000L,
        )
        assertNull(picked)
    }

    @Test
    fun lyricsResourceStore_persistsTogglesAndRejectsNonHttps() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val client = OkHttpClient()
        val simp = SimpMusicLyricsProvider(client)
        val store = MupaLyricsResourceStore(ctx, client, simp)

        val bad = store.addCustomResource("HTTP Bad", LyricsResourceProtocol.YOULYPLUS_MIRROR, "http://insecure.example")
        assertTrue(bad.isFailure)

        val ok = store.addCustomResource("Mirror Test", LyricsResourceProtocol.YOULYPLUS_MIRROR, "https://lyricsplus.binimum.org")
        assertTrue(ok.isSuccess)
        val entry = ok.getOrThrow()
        assertTrue(store.activeDynamicProviders().any { it.providerId == entry.id })

        store.setEnabled(entry.id, false)
        assertTrue(store.activeDynamicProviders().none { it.providerId == entry.id })

        // Re-instantiate store to confirm disk persistence
        val reloaded = MupaLyricsResourceStore(ctx, client, simp)
        assertTrue(reloaded.resources.value.any { it.id == entry.id && !it.enabled })

        reloaded.removeResource(entry.id)
        assertTrue(reloaded.resources.value.none { it.id == entry.id })
    }
}
