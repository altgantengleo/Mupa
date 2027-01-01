@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.xeno.mupa.playback
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/* Memulihkan lagu yang macet atau gagal. Keadaannya tetap disimpan di MupaPlaybackService. */

/** Jatah rescue cepat habis: hentikan buffering yang macet, lalu coba lagi pelan-pelan atau laporkan gagal. */
internal fun MupaPlaybackService.handleExhaustedStall(active: Player, trackId: String, positionMs: Long, action: RecoveryAction) {
    recoveryMediaIndex = active.currentMediaItemIndex.takeIf { it >= 0 } ?: 0
    recoveryMediaId = trackId
    resumePosition.onFailure(positionMs)
    mainHandler.removeCallbacks(pendingRecoveryRunnable)
    if (action is RecoveryAction.WaitForSignal) {
        android.util.Log.w("MupaNet", "play $trackId STALL -> wait-signal#${action.attempt} in ${action.retry.delayMs}ms")
        pendingRetryAction = action.retry
        MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.WAITING_FOR_NETWORK)
        mainHandler.postDelayed(pendingRecoveryRunnable, action.retry.delayMs)
        outageFallback.onWaiting(isOffline = networkCoordinator.snapshot.value.health == NetworkHealth.OFFLINE)
    } else {
        android.util.Log.w("MupaNet", "play $trackId STALL -> stop")
        pendingRetryAction = null
        resumeRecoveryAfterSuppression = false
        MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.FAILED_NETWORK)
    }
    active.stop()
}

/** Satu baris logcat (tag MupaNet) per kegagalan: penyebab asli tanpa judul lagu maupun URL. */
internal fun MupaPlaybackService.logRecovery(
    trackId: String,
    failureClass: FailureClass,
    error: PlaybackException,
    action: RecoveryAction,
    health: NetworkHealth,
) {
    val step = when (action) {
        is RecoveryAction.WaitForNetwork -> "wait-network"
        is RecoveryAction.WaitForSignal -> "wait-signal#${action.attempt} in ${action.retry.delayMs}ms"
        is RecoveryAction.RetryTrack -> "retry in ${action.delayMs}ms"
        is RecoveryAction.FailoverRateLimited -> "failover"
        is RecoveryAction.TerminalFailure -> "stop"
    }
    val http = generateSequence<Throwable>(error) { it.cause }
        .take(8)
        .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
        .firstOrNull()
    val httpInfo = http?.let {
        val client = runCatching { it.dataSpec.uri.getQueryParameter("c") }.getOrNull()
        " http=${it.responseCode} client=${client ?: "?"} pos=${it.dataSpec.position}"
    }.orEmpty()
    android.util.Log.w("MupaNet", "play $trackId ${failureClass.name}$httpInfo net=${health.name} -> $step")
}

internal fun MupaPlaybackService.retryPlaybackFromUser() {
    mainHandler.post {
        val p = mediaLibrarySession?.player ?: player ?: return@post
        val trackId = p.currentMediaItem?.mediaId ?: return@post
        pendingRetryAction = null
        mainHandler.removeCallbacks(pendingRecoveryRunnable)
        if (!p.playWhenReady) p.playWhenReady = true
        recoveryPolicy.onUserManualPlayOrSkip(trackId)
        MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.RETRYING)
        executeRecoveryAction(
            action = RecoveryAction.RetryTrack(
                delayMs = 0L,
                evictUrlCache = true,
                resetProviderBreakers = true,
            ),
            targetMediaId = trackId,
            fallbackIdx = p.currentMediaItemIndex,
            basePositionMs = if (trackId == recoveryMediaId) {
                resumePosition.networkResumeMs(p.currentPosition)
            } else {
                p.currentPosition
            },
            isStallRescue = false,
            stallStartPosMs = 0L,
        )
    }
}

internal fun MupaPlaybackService.performScheduledRetry(action: RecoveryAction.RetryTrack) {
    val active = mediaLibrarySession?.player ?: player ?: return
    if (!active.playWhenReady || active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
        return
    }
    val targetMediaId = recoveryMediaId ?: active.currentMediaItem?.mediaId ?: return
    val targetIdx = recoveryMediaIndex.takeIf { it in 0 until active.mediaItemCount }
        ?: active.currentMediaItemIndex.takeIf { it in 0 until active.mediaItemCount }
        ?: return
    val targetPos = resumePosition.recoveryMs
    executeRecoveryAction(
        action = action,
        targetMediaId = targetMediaId,
        fallbackIdx = targetIdx,
        basePositionMs = targetPos,
        isStallRescue = false,
        stallStartPosMs = 0L,
    )
}

internal fun MupaPlaybackService.executeRecoveryAction(
    action: RecoveryAction.RetryTrack,
    targetMediaId: String,
    fallbackIdx: Int,
    basePositionMs: Long,
    isStallRescue: Boolean,
    stallStartPosMs: Long,
) {
    recoveryExecutionsInFlight += 1
    serviceScope.launch {
        try {
            if (action.demoteProfileAndClearVisitor) {
                runCatching { MupaMediaSessionBridge.onStreamForbidden?.invoke() }
                runCatching { providerRegistry.resetCircuitBreakers() }
            } else if (action.rotateProfile) {
                runCatching { MupaMediaSessionBridge.onRotateStreamProfile?.invoke() }
            }
            if (action.resetProviderBreakers) {
                runCatching { providerRegistry.resetCircuitBreakers() }
            }
            if (action.evictVerifiedId && targetMediaId.isNotBlank()) {
                runCatching { VerifiedStreamIdStore.invalidate(targetMediaId) }
            }
            if (action.evictHttpPool) {
                runCatching { streamingHttpClient?.connectionPool?.evictAll() }
            }
            if (action.evictAudioDiskCache && targetMediaId.isNotBlank()) {
                evictCacheBeforeResumeTrackIds.add(targetMediaId)
                runCatching { audioCache.evictTrack(targetMediaId) }
            }
            if (action.evictUrlCache && targetMediaId.isNotBlank()) {
                forceRefreshTrackIds.add(targetMediaId)
                runCatching { providerRegistry.invalidateCachedStream(targetMediaId) }
            }
        } finally {
            mainHandler.post {
                if (isStallRescue) {
                    stallRescueInFlight = false
                }
                try {
                    restartPlayerForRecovery(action, targetMediaId, fallbackIdx, basePositionMs, isStallRescue, stallStartPosMs)
                } finally {
                    // Baru setelah prepare(): sebelum itu player masih IDLE dan foreground akan terlepas.
                    recoveryExecutionsInFlight = (recoveryExecutionsInFlight - 1).coerceAtLeast(0)
                    releaseForegroundIfRecoveryEnded()
                }
            }
        }
    }
}

internal fun MupaPlaybackService.restartPlayerForRecovery(
    action: RecoveryAction.RetryTrack,
    targetMediaId: String,
    fallbackIdx: Int,
    basePositionMs: Long,
    isStallRescue: Boolean,
    stallStartPosMs: Long,
) {
    val p = mediaLibrarySession?.player ?: player ?: return
    if (!p.playWhenReady || p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) return
    if (isStallRescue) {
        if (p.currentMediaItem?.mediaId != targetMediaId) return
        if (p.playbackState == Player.STATE_READY && p.isPlaying && p.currentPosition > stallStartPosMs + 200L) return
    } else if (p.playbackState == Player.STATE_READY && p.isPlaying) {
        return
    }
    val resolvedIdx = if (targetMediaId.isNotBlank()) {
        (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == targetMediaId } ?: -1
    } else {
        fallbackIdx
    }
    if (resolvedIdx !in 0 until p.mediaItemCount) return
    val seekPos = if (action.restartFromZero) 0L else basePositionMs.coerceAtLeast(0L)
    p.stop()
    p.seekTo(resolvedIdx, seekPos)
    p.prepare()
    if (p.playWhenReady) p.play()
    // Tanpa onUpdateNotification di sini: controller Media3 bisa masih melihat IDLE sesaat dan melepas foreground.
    // Media3 memanggilnya sendiri begitu status BUFFERING sampai ke controller.
}

internal fun MupaPlaybackService.observeNetworkCoordinatorTransitions() {
    networkCoordinator.start()
    serviceScope.launch {
        networkCoordinator.transitions.collect { ev ->
            when (ev.kind) {
                TransitionKind.HANDOVER -> {
                    runCatching { streamingHttpClient?.connectionPool?.evictAll() }
                    runCatching { providerRegistry.clearCachedStreamsForOldEpoch(ev.epoch) }
                    resumeAwaitingTrackOnNetworkOnline()
                    refreshArtworkIfNeededAfterNetwork()
                }
                TransitionKind.RESTORED -> {
                    runCatching { streamingHttpClient?.connectionPool?.evictAll() }
                    resumeAwaitingTrackOnNetworkOnline()
                    refreshArtworkIfNeededAfterNetwork()
                }
                TransitionKind.LOST -> {
                    streamPreloader?.cancel()
                }
            }
        }
    }
}

internal fun MupaPlaybackService.resumeAwaitingTrackOnNetworkOnline() {
    mainHandler.post {
        outageFallback.onNetworkRestored()
        hidePhoneNotice()
        val active = mediaLibrarySession?.player ?: player ?: return@post
        val isSuppressed =
            active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
        val shouldResume = recoveryPolicy.onNetworkRestored(
            playWhenReady = active.playWhenReady,
            isSuppressed = isSuppressed,
        )
        if (shouldResume) {
            pendingRetryAction = null
            mainHandler.removeCallbacks(pendingRecoveryRunnable)
            val targetId = recoveryMediaId ?: active.currentMediaItem?.mediaId.orEmpty()
            val idx = recoveryMediaIndex.takeIf { it in 0 until active.mediaItemCount }
                ?: active.currentMediaItemIndex.takeIf { it in 0 until active.mediaItemCount }
                ?: 0
            val pos = resumePosition.networkResumeMs(active.currentPosition)
            executeRecoveryAction(
                action = RecoveryAction.RetryTrack(
                    delayMs = 0L,
                    evictUrlCache = true,
                    evictAudioDiskCache = false,
                ),
                targetMediaId = targetId,
                fallbackIdx = idx,
                basePositionMs = pos,
                isStallRescue = false,
                stallStartPosMs = 0L,
            )
        }
        releaseForegroundIfRecoveryEnded()
    }
}

internal fun MupaPlaybackService.refreshArtworkIfNeededAfterNetwork() {
    if (resilientBitmapLoader?.hadRecentFailure == true) {
        resilientBitmapLoader?.clearFailureFlag()
        mainHandler.postDelayed({
            mediaLibrarySession?.let { session ->
                runCatching {
                    refreshSessionCustomLayout()
                    onUpdateNotification(session, /* startInForegroundRequired = */ false)
                }
            }
        }, 650L)
    }
}
