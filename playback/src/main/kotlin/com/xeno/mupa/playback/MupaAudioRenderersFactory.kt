package com.xeno.mupa.playback

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import java.util.ArrayList

/**
 * Slim Audio-Only RenderersFactory (v5.5.0 — diadopsi dari Gramophone & PixelPlayer):
 * Membuang alokasi renderer Video, Subtitle/Text, Image, dan CameraMotion yang tidak pernah dipakai
 * pemutar musik sehingga menghemat RAM, waktu inisialisasi dek, dan overhead thread ExoPlayer.
 */
@OptIn(UnstableApi::class)
class MupaAudioRenderersFactory(
    context: Context,
    private val forceFloatOutput: Boolean,
    private val audioProcessors: Array<AudioProcessor>,
) : DefaultRenderersFactory(context) {

    init {
        setEnableDecoderFallback(true)
        setMediaCodecSelector(MupaAudioDecoderPolicy)
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(enableFloatOutput || forceFloatOutput)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .setAudioTrackBufferSizeProvider(
            // v6.0.0 Low-Latency Studio Buffer: pangkas antrean PCM AudioTrack dari 250-750ms x4 -> 60-120ms
            // sehingga perubahan Speed/Pitch Studio, EQ 5-Band, Sub-Bass, & Boost langsung terdengar instan!
            DefaultAudioTrackBufferSizeProvider.Builder()
                .setMinPcmBufferDurationUs(60_000)
                .setMaxPcmBufferDurationUs(120_000)
                .setPcmBufferMultiplicationFactor(2)
                .build(),
        )
        .setAudioProcessors(audioProcessors)
        .build()

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        // Audio-only player: no video renderer allocated
    }

    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: android.os.Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        // Audio-only player: lyrics parsed natively via Lrc/TTML engine
    }

    override fun buildImageRenderers(out: ArrayList<Renderer>) {
        // Audio-only player: artwork handled by Coil Fast-Lane
    }

    override fun buildCameraMotionRenderers(
        context: Context,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        // Audio-only player: no 360 camera motion renderer
    }

    override fun buildMetadataRenderers(
        context: Context,
        output: MetadataOutput,
        outputLooper: android.os.Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        // Keep metadata renderer active for ID3/Vorbis/MP4 ReplayGain & stream tags
        super.buildMetadataRenderers(context, output, outputLooper, extensionRendererMode, out)
    }
}
