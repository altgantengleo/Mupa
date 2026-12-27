package com.xeno.mupa.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "verified_stream_ids")
data class VerifiedStreamIdEntity(
    @PrimaryKey val catalogTrackId: String,
    val youtubeVideoId: String,
    val matchScore: Float,
    val verifiedAtEpochMs: Long,
    val lastUsedEpochMs: Long,
)
