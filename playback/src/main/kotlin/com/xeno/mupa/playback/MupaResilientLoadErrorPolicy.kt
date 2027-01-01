@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.xeno.mupa.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * V8.2 Single-Owner LoadErrorPolicy:
 * Returns [C.TIME_UNSET] (0 retries) for all classified streaming errors so ExoPlayer hands
 * control straight to [MupaPlaybackRecoveryPolicy] (eliminates L6 double-retry).
 */
@OptIn(UnstableApi::class)
internal class MupaResilientLoadErrorPolicy(
    private val recoveryPolicy: MupaPlaybackRecoveryPolicy,
) : DefaultLoadErrorHandlingPolicy(0) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        if (!recoveryPolicy.shouldLoadErrorPolicyRetry(loadErrorInfo.exception)) {
            return C.TIME_UNSET
        }
        return C.TIME_UNSET
    }

    override fun getMinimumLoadableRetryCount(dataType: Int): Int = 0
}

/** Posisi byte penolakan HTTP 403 di tengah stream, atau null bila galat lain / ditolak sejak awal. */
internal fun refusedByteOffset(error: Throwable): Long? =
    generateSequence(error) { it.cause }
        .take(8)
        .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
        .firstOrNull()
        ?.takeIf { it.responseCode == 403 }
        ?.dataSpec
        ?.position
        ?.takeIf { it > 0L }
