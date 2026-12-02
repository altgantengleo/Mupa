@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.xeno.mupa.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.addPeriodicTimeObserverForInterval
import platform.AVFoundation.currentItem
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.rate
import platform.AVFoundation.removeTimeObserver
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSBundle
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.UIKit.UIApplication
import platform.darwin.dispatch_get_main_queue

actual class PlatformAudioEngine actual constructor() {
    private val player = AVPlayer()
    private val _state = MutableStateFlow(SharedPlaybackSnapshot())
    actual val state: StateFlow<SharedPlaybackSnapshot> = _state.asStateFlow()

    private var onEndedCallback: (() -> Unit)? = null
    private var endObserver: Any? = null
    private var timeObserver: Any? = null
    private var activeTrack: SharedTrack? = null
    private var activeRate: Float = 1f

    init {
        runCatching {
            val session = AVAudioSession.sharedInstance()
            session.setCategory(AVAudioSessionCategoryPlayback, error = null)
            session.setActive(true, error = null)
        }
        val interval = CMTimeMakeWithSeconds(0.4, preferredTimescale = 600)
        timeObserver = player.addPeriodicTimeObserverForInterval(
            interval = interval,
            queue = dispatch_get_main_queue(),
        ) { cmTime ->
            val playing = player.rate > 0f
            val posSec = CMTimeGetSeconds(cmTime)
            val durSec = player.currentItem?.let { CMTimeGetSeconds(it.duration) } ?: 0.0
            val posMs = if (posSec.isFinite() && posSec >= 0.0) (posSec * 1000.0).toLong() else _state.value.positionMs
            val durMs = if (durSec.isFinite() && durSec > 0.0) (durSec * 1000.0).toLong() else _state.value.durationMs
            _state.value = SharedPlaybackSnapshot(
                isPlaying = playing,
                positionMs = posMs,
                durationMs = durMs.coerceAtLeast(1_000L),
            )
        }
    }

    actual fun playTrack(track: SharedTrack, rate: Float) {
        activeTrack = track
        activeRate = rate
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = null

        val url = if (track.streamUrl.isNotBlank()) NSURL.URLWithString(track.streamUrl) else null
        if (url != null) {
            val item = AVPlayerItem.playerItemWithURL(url)
            endObserver = NSNotificationCenter.defaultCenter.addObserverForName(
                name = AVPlayerItemDidPlayToEndTimeNotification,
                `object` = item,
                queue = NSOperationQueue.mainQueue,
            ) { _ ->
                onEndedCallback?.invoke()
            }
            player.replaceCurrentItemWithPlayerItem(item)
            player.play()
            player.rate = rate
            _state.value = SharedPlaybackSnapshot(
                isPlaying = true,
                positionMs = 0L,
                durationMs = track.durationMs.coerceAtLeast(1_000L),
            )
        } else {
            _state.value = SharedPlaybackSnapshot(
                isPlaying = false,
                positionMs = 0L,
                durationMs = track.durationMs.coerceAtLeast(1_000L),
            )
        }
        updateNowPlayingInfo()
    }

    actual fun togglePlayPause() {
        if (_state.value.isPlaying) {
            player.pause()
            _state.value = _state.value.copy(isPlaying = false)
        } else {
            player.play()
            player.rate = activeRate
            _state.value = _state.value.copy(isPlaying = true)
        }
        updateNowPlayingInfo()
    }

    actual fun seekTo(positionMs: Long) {
        val targetSec = positionMs.coerceAtLeast(0L) / 1000.0
        player.seekToTime(CMTimeMakeWithSeconds(targetSec, preferredTimescale = 600))
        _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0L))
        updateNowPlayingInfo()
    }

    actual fun setPlaybackRate(rate: Float) {
        activeRate = rate
        if (_state.value.isPlaying) {
            player.rate = rate
        }
        updateNowPlayingInfo()
    }

    actual fun setOnTrackEnded(callback: () -> Unit) {
        onEndedCallback = callback
    }

    actual fun release() {
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        timeObserver?.let { player.removeTimeObserver(it) }
        player.pause()
    }

    private fun updateNowPlayingInfo() {
        val track = activeTrack ?: return
        val info = mapOf<Any?, Any?>(
            MPMediaItemPropertyTitle to track.title,
            MPMediaItemPropertyArtist to track.artistName,
            MPMediaItemPropertyPlaybackDuration to (_state.value.durationMs / 1000.0),
            MPNowPlayingInfoPropertyElapsedPlaybackTime to (_state.value.positionMs / 1000.0),
            MPNowPlayingInfoPropertyPlaybackRate to (if (_state.value.isPlaying) activeRate.toDouble() else 0.0),
        )
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = info
    }
}

actual fun createPlatformHttpClient(): HttpClient = HttpClient(Darwin)

actual fun openExternalUrl(url: String) {
    val nsUrl = NSURL.URLWithString(url) ?: return
    UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any?>(), completionHandler = null)
}

actual fun platformLaunchArgs(): List<String> =
    NSProcessInfo.processInfo.arguments.mapNotNull { it as? String }

actual fun platformAppVersion(): String =
    (NSBundle.mainBundle.infoDictionary?.get("CFBundleShortVersionString") as? String) ?: "2.5.1"

actual fun isIosPlatform(): Boolean = true
