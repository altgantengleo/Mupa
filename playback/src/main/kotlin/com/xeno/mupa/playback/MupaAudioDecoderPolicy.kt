package com.xeno.mupa.playback

import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil

/**
 * Kebijakan pemilihan codec audio Media3 (v4.9.0):
 * - Untuk aliran lossless (`audio/flac`, `audio/alac`, `audio/raw`), mendeprioritaskan decoder OEM
 *   yang sering menghasilkan distorsi / pemotongan bit-depth (`c2.sec.*`, `c2.mtk.*`, `c2.qti.*`, `omx.qcom.*`)
 *   di bawah decoder referensi Android/Google (`c2.android.*`, `omx.google.*`).
 * - Untuk format lossy umum (Opus, AAC, MP3), urutan default perangkat tetap dipertahankan penuh.
 */
@OptIn(UnstableApi::class)
object MupaAudioDecoderPolicy : MediaCodecSelector {

    private val losslessMimes = setOf(
        MimeTypes.AUDIO_FLAC,
        MimeTypes.AUDIO_ALAC,
        MimeTypes.AUDIO_RAW,
    )

    private val deprioritizedOemPrefixes = listOf(
        "c2.sec.",
        "c2.mtk.",
        "c2.qti.",
        "c2.exynos.",
        "omx.qcom.",
        "omx.mtk.",
        "omx.sec.",
    )

    private val preferredRefPrefixes = listOf(
        "c2.android.",
        "omx.google.",
    )

    @Throws(MediaCodecUtil.DecoderQueryException::class)
    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean,
    ): MutableList<MediaCodecInfo> {
        val defaults = MediaCodecSelector.DEFAULT.getDecoderInfos(
            mimeType,
            requiresSecureDecoder,
            requiresTunnelingDecoder,
        )
        if (defaults.size <= 1 || mimeType.lowercase() !in losslessMimes) {
            return defaults
        }
        return defaults
            .sortedBy { decoderRank(it.name) }
            .toMutableList()
    }

    fun decoderRank(codecName: String): Int {
        val lower = codecName.lowercase()
        return when {
            preferredRefPrefixes.any { lower.startsWith(it) } -> 0
            deprioritizedOemPrefixes.any { lower.startsWith(it) } -> 2
            else -> 1
        }
    }
}
