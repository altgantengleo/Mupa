package com.xeno.mupa.streaming.api

import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class VerifiedStreamIdStoreTest {

    private class InMemoryPersistence : VerifiedStreamIdPersistence {
        data class Row(val videoId: String, val matchScore: Float)
        val rows = ConcurrentHashMap<String, Row>()
        var pruneCalls = 0

        override suspend fun get(trackId: String): String? = rows[trackId]?.videoId

        override suspend fun put(trackId: String, videoId: String, matchScore: Float) {
            rows[trackId] = Row(videoId, matchScore)
        }

        override suspend fun remove(trackId: String) {
            rows.remove(trackId)
        }

        override suspend fun prune(maxEntries: Int, maxAgeMs: Long) {
            pruneCalls++
        }
    }

    @Before
    fun setUp() {
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
        MupaStreamingDiagnostics.onNetBenchEvent = null
    }

    @After
    fun tearDown() {
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
        MupaStreamingDiagnostics.onNetBenchEvent = null
    }

    @Test
    fun lruEvictsOldest25PercentAndRetainsRecentlyAccessedEntries() {
        // Fill exact 2000 entries
        for (i in 0 until VerifiedStreamIdStore.MAX_MEMORY_ENTRIES) {
            val vid = String.format("vid%08d", i)
            VerifiedStreamIdStore.put("dz_$i", vid, 0.95f)
        }
        assertEquals(VerifiedStreamIdStore.MAX_MEMORY_ENTRIES, VerifiedStreamIdStore.size())

        // Touch oldest entry dz_0 so it moves to MRU tail
        assertEquals("vid00000000", VerifiedStreamIdStore.get("dz_0"))

        // Insert 2001st entry -> triggers 25% (500) eviction of LRU entries (dz_1..dz_500)
        VerifiedStreamIdStore.put("dz_2000", "vid00002000", 0.99f)

        assertEquals(VerifiedStreamIdStore.MAX_MEMORY_ENTRIES - VerifiedStreamIdStore.EVICT_BATCH_SIZE + 1, VerifiedStreamIdStore.size())
        // dz_0 was touched so it MUST survive
        assertEquals("vid00000000", VerifiedStreamIdStore.get("dz_0"))
        // dz_1..dz_500 were oldest untouched so they MUST be evicted
        assertNull(VerifiedStreamIdStore.get("dz_1"))
        assertNull(VerifiedStreamIdStore.get("dz_500"))
        // dz_501 and dz_2000 MUST remain
        assertEquals("vid00000501", VerifiedStreamIdStore.get("dz_501"))
        assertEquals("vid00002000", VerifiedStreamIdStore.get("dz_2000"))
    }

    @Test
    fun persistenceWriteThroughReadThroughAndInvalidationRoundTrip() = runTest {
        val db = InMemoryPersistence()
        VerifiedStreamIdStore.attachPersistence(db)

        VerifiedStreamIdStore.put("dz_coldplay_1", "H3Kzh6RrnMc", 0.96f)
        VerifiedStreamIdStore.flushPendingWrites()

        assertEquals("H3Kzh6RrnMc", db.rows["dz_coldplay_1"]?.videoId)
        assertEquals(0.96f, db.rows["dz_coldplay_1"]?.matchScore)

        // Simulate process death by clearing RAM only
        VerifiedStreamIdStore.clear()
        assertNull(VerifiedStreamIdStore.get("dz_coldplay_1"))

        // Read-through from persistence repopulates RAM
        val loaded = VerifiedStreamIdStore.getOrLoad("dz_coldplay_1")
        assertEquals("H3Kzh6RrnMc", loaded)
        assertEquals("H3Kzh6RrnMc", VerifiedStreamIdStore.get("dz_coldplay_1"))

        // Invalidate removes from both RAM and persistence
        VerifiedStreamIdStore.invalidate("dz_coldplay_1")
        assertNull(VerifiedStreamIdStore.get("dz_coldplay_1"))
        assertNull(VerifiedStreamIdStore.getOrLoad("dz_coldplay_1"))
        VerifiedStreamIdStore.flushPendingWrites()
        assertNull(db.rows["dz_coldplay_1"])
    }

    @Test
    fun rateLimitedErrorIsNeverImmediatelyRetryable() {
        val rateLimited = StreamingError.RateLimited(retryAfterSeconds = 45L)
        assertFalse(rateLimited.isRetryable)
        assertTrue(StreamingError.Network("timeout").isRetryable)
    }

    @Test
    fun netBenchHookIsZeroOverheadWhenNullAndReceivesEventsWhenAttached() {
        // Should not throw when null
        MupaStreamingDiagnostics.emitNetBench("RESOLVE_MATCH", "trackId=a")

        val events = ArrayList<Pair<String, String>>()
        MupaStreamingDiagnostics.onNetBenchEvent = { ev, kv -> events.add(ev to kv) }
        MupaStreamingDiagnostics.emitNetBench("RESOLVE_MATCH", "trackId=dz_1 videoId=H3Kzh6RrnMc")

        assertEquals(1, events.size)
        assertEquals("RESOLVE_MATCH", events[0].first)
        assertNotNull(events[0].second)
        assertTrue(events[0].second.contains("H3Kzh6RrnMc"))
    }
}
