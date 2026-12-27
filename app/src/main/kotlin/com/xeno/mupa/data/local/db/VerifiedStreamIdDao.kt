package com.xeno.mupa.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface VerifiedStreamIdDao {
    @Query("SELECT * FROM verified_stream_ids WHERE catalogTrackId = :trackId LIMIT 1")
    suspend fun getByTrackId(trackId: String): VerifiedStreamIdEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VerifiedStreamIdEntity)

    @Query("UPDATE verified_stream_ids SET lastUsedEpochMs = :nowMs WHERE catalogTrackId = :trackId")
    suspend fun touchLastUsed(trackId: String, nowMs: Long)

    @Query("DELETE FROM verified_stream_ids WHERE catalogTrackId = :trackId")
    suspend fun deleteByTrackId(trackId: String)

    @Query("DELETE FROM verified_stream_ids WHERE lastUsedEpochMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)

    @Query("SELECT COUNT(*) FROM verified_stream_ids")
    suspend fun count(): Int

    @Query(
        """
        DELETE FROM verified_stream_ids
        WHERE catalogTrackId IN (
            SELECT catalogTrackId FROM verified_stream_ids ORDER BY lastUsedEpochMs ASC LIMIT :deleteCount
        )
        """,
    )
    suspend fun deleteOldest(deleteCount: Int)

    @Query("DELETE FROM verified_stream_ids")
    suspend fun deleteAll()
}
