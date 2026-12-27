package com.xeno.mupa.data.local.db

import com.xeno.mupa.streaming.api.VerifiedStreamIdPersistence

class RoomVerifiedStreamIdPersistence(
    private val dao: VerifiedStreamIdDao,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : VerifiedStreamIdPersistence {

    override suspend fun get(trackId: String): String? {
        val entry = dao.getByTrackId(trackId) ?: return null
        dao.touchLastUsed(trackId, clockMs())
        return entry.youtubeVideoId
    }

    override suspend fun put(trackId: String, videoId: String, matchScore: Float) {
        val now = clockMs()
        dao.upsert(
            VerifiedStreamIdEntity(
                catalogTrackId = trackId,
                youtubeVideoId = videoId,
                matchScore = matchScore,
                verifiedAtEpochMs = now,
                lastUsedEpochMs = now,
            ),
        )
    }

    override suspend fun remove(trackId: String) {
        dao.deleteByTrackId(trackId)
    }

    override suspend fun prune(maxEntries: Int, maxAgeMs: Long) {
        if (maxAgeMs > 0L) {
            dao.deleteOlderThan(clockMs() - maxAgeMs)
        }
        if (maxEntries > 0) {
            val total = dao.count()
            if (total > maxEntries) {
                dao.deleteOldest(total - maxEntries)
            }
        }
    }
}
