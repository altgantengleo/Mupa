@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.xeno.mupa.playback
import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.ContentMetadata
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.playback.MupaPlaybackService.Companion.STREAM_SCHEME
import com.xeno.mupa.streaming.api.StreamLookupRequest
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/* Menentukan dari mana suara satu lagu diambil: unduhan, cache, atau internet. */

internal fun MupaPlaybackService.resolveDataSpec(dataSpec: DataSpec): DataSpec {
    val uri = dataSpec.uri
    if (uri.scheme != STREAM_SCHEME) {
        return dataSpec
    }

    val trackId = uri.host.orEmpty().ifBlank { uri.lastPathSegment.orEmpty() }
    val title = uri.getQueryParameter("title").orEmpty()
    val artist = uri.getQueryParameter("artist").orEmpty()
    val durationMs = uri.getQueryParameter("dur")?.toLongOrNull() ?: 0L
    if (trackId.isBlank()) {
        throw IOException("TrackId streaming kosong")
    }

    // v5.8.0 Smart Offline-First: prioritaskan berkas unduhan offline atau folder lokal (0 kuota, 0ms, bebas buffering!)
    val isOutagePick = trackId == outageFallback.onDeviceId
    if (MupaHyperEngineConfig.preferOfflineWhenStreaming || isOutagePick) {
        val wanted = Track(id = trackId, title = title, artistName = artist, durationMs = durationMs)
        val offlineTarget = MupaMediaSessionBridge.findOnDevice?.invoke(wanted, isOutagePick)
        if (!offlineTarget.isNullOrBlank()) {
            when {
                offlineTarget.startsWith("content://") -> {
                    return dataSpec.buildUpon()
                        .setUri(Uri.parse(offlineTarget))
                        .build()
                }
                offlineTarget.startsWith("file://") -> {
                    val parsed = Uri.parse(offlineTarget)
                    val f = parsed.path?.let { java.io.File(it) }
                    if (f != null && f.exists() && f.length() > 1024L) {
                        return dataSpec.buildUpon()
                            .setUri(parsed)
                            .build()
                    }
                }
                else -> {
                    val offlineFile = java.io.File(offlineTarget)
                    if (offlineFile.exists() && offlineFile.length() > 1024L) {
                        return dataSpec.buildUpon()
                            .setUri(Uri.fromFile(offlineFile))
                            .build()
                    }
                }
            }
        }
    }

    val shouldForceRefresh = forceRefreshTrackIds.remove(trackId)
    val shouldEvictDiskCache = evictCacheBeforeResumeTrackIds.remove(trackId)
    val activeQualityTag = currentStreamQualityTag()
    if (shouldEvictDiskCache) {
        quietly { audioCache.evictTrack(trackId) }
    } else if (!shouldForceRefresh) {
        // v5.4.0 Cache-First 0ms (setara Mochy): bila seluruh lagu sudah tersimpan utuh di SimpleCache disk,
        // langsung putar dari disk dalam 0ms TANPA memanggil InnerTube / jaringan sama sekali!
        val cachedKey = audioCache.findWholeCachedKey(trackId, dataSpec.position, activeQualityTag)
        if (cachedKey != null) {
            return dataSpec.buildUpon()
                .setKey(cachedKey)
                .build()
        }
    }

    val resumeByteOffset = if (shouldForceRefresh) {
        refusedByteOffsets[trackId] ?: 0L
    } else {
        refusedByteOffsets.remove(trackId)
        0L
    }
    val lookupRequest = StreamLookupRequest(
        trackId = trackId,
        resumeByteOffset = resumeByteOffset,
        title = title,
        artistName = artist,
        durationMs = durationMs,
        quality = if (MupaHyperEngineConfig.effectiveDataSaverEnabled) {
            com.xeno.mupa.streaming.api.AudioQualityPreference.LOW
        } else {
            com.xeno.mupa.streaming.api.AudioQualityPreference.HIGH
        },
    )
    val outcome = runBlocking(Dispatchers.IO) {
        withTimeout(12_500L) {
            providerRegistry.resolve(
                lookupRequest,
                forceRefresh = shouldForceRefresh,
                totalBudgetMs = 12_000L,
                isPreload = false,
            )
        }
    }.getOrElse { err ->
        throw IOException("Gagal menyelesaikan stream untuk $trackId: ${err.message}", err)
    }

    // Hanya simpan permanen ke cache disk bila berasal dari InnerTube terverifikasi;
    // hasil fallback sementara maupun FLAC besar memakai kunci sementara agar cache reguler tidak tergusur!
    val isFlacStream = outcome.providerId == "monochrome" ||
        outcome.stream.mimeType?.contains("flac", ignoreCase = true) == true
    val resolvedQualityTag = if (lookupRequest.quality == com.xeno.mupa.streaming.api.AudioQualityPreference.LOW) {
        "low"
    } else {
        "high"
    }
    val cacheKey = when {
        isFlacStream -> "mupa_tmp_flac_${trackId}_${System.currentTimeMillis() / 300_000L}"
        outcome.providerId == "innertube" || outcome.providerId == "cache" ->
            audioCache.buildCacheKey(trackId, outcome.stream.mimeType, resolvedQualityTag)
        else ->
            "mupa_tmp_${outcome.providerId}_${trackId}_${System.currentTimeMillis() / 60_000L}"
    }

    val resolvedUri = Uri.parse(outcome.stream.url)
    val resolvedLength = resolvedUri.getQueryParameter("clen")?.toLongOrNull()
        ?: outcome.stream.headers.entries
            .firstOrNull { it.key.equals("Content-Length", ignoreCase = true) }
            ?.value?.toLongOrNull()
    val specBuilder = dataSpec.buildUpon()
        .setUri(resolvedUri)
        .setKey(cacheKey)
        .setHttpRequestHeaders(outcome.stream.headers)
    if (resolvedLength != null && resolvedLength > 0L) {
        val cachedLength = runCatching {
            ContentMetadata.getContentLength(audioCache.simpleCache.getContentMetadata(cacheKey))
        }.getOrDefault(C.LENGTH_UNSET.toLong())
        if (cachedLength > 0L && cachedLength != resolvedLength) {
            Log.w("MupaNet", "play $trackId other file at ${dataSpec.position}: saved=$cachedLength now=$resolvedLength via ${outcome.providerId}")
            quietly { audioCache.simpleCache.removeResource(cacheKey) }
        }
        specBuilder.setCustomData(ResolvedContentLength(resolvedLength))
    }
    return specBuilder.build()
}
