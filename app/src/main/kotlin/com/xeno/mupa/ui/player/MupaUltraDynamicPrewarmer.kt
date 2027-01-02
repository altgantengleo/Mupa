package com.xeno.mupa.ui.player

import android.content.Context
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPaletteCache
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Koordinator modular ekstraksi & pra-panas palet Ultra Dynamic (OKLab) + sampul 768px antrean berikutnya.
 */
internal class MupaUltraDynamicPrewarmer(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<MupaPlayerUiState>,
    private val awaitActiveTrackReady: suspend (String?, Long, Long) -> Boolean,
) {
    private var udExtractJob: Job? = null
    private var udPrewarmJob: Job? = null

    fun extractForTrack(track: Track) {
        val art = track.artworkUrl
        if (art.isNullOrBlank()) {
            uiState.update { it.copy(ultraDynamicPalette = UltraDynamicPalette.BrandNoCover) }
            prewarmUpcoming()
            return
        }
        val cacheKey = "${track.id}|$art"
        UltraDynamicPaletteCache.get(cacheKey)?.let { cached ->
            uiState.update { it.copy(ultraDynamicPalette = cached) }
            prewarmUpcoming()
            return
        }
        udExtractJob?.cancel()
        udExtractJob = scope.launch(Dispatchers.IO) {
            val model: Any = if (art.startsWith("/")) File(art) else art
            val loader = SingletonImageLoader.get(appContext)
            quietly {
                loader.enqueue(
                    ImageRequest.Builder(appContext)
                        .data(model)
                        .size(768)
                        .memoryCacheKey("mupa_cover_${track.id}")
                        .build(),
                )
            }
            var bmp = loadSoftBitmapForUd(loader, model, sizePx = 128)
            if (bmp == null) {
                delay(350L)
                bmp = loadSoftBitmapForUd(loader, model, sizePx = 128)
            }
            val palette = if (bmp != null) {
                UltraDynamicPaletteCache.extractOrGet(cacheKey, bmp)
            } else {
                UltraDynamicPalette.BrandNoCover
            }
            if (uiState.value.currentTrack?.id == track.id) {
                uiState.update { it.copy(ultraDynamicPalette = palette) }
            }
            prewarmUpcoming()
        }
    }

    fun prewarmUpcoming() {
        val prewarmCount = MupaHyperEngineConfig.coverPrewarmCount
        if (MupaHyperEngineConfig.isDataSaverEnabled || prewarmCount <= 0) {
            udPrewarmJob?.cancel()
            return
        }
        val state = uiState.value
        val prevTrack = state.queue.getOrNull(state.currentIndex - 1)
        val nextTracks = state.queue.drop(state.currentIndex + 1).take(prewarmCount)
        val neighbors = (listOfNotNull(prevTrack) + nextTracks).distinctBy { it.id }
        val toWarm = neighbors.filter { !it.artworkUrl.isNullOrBlank() }
        if (toWarm.isEmpty()) return

        val activeTrackId = state.currentTrack?.id
        udPrewarmJob?.cancel()
        udPrewarmJob = scope.launch(Dispatchers.IO) {
            if (!awaitActiveTrackReady(activeTrackId, 2_000L, 4_500L)) {
                return@launch
            }
            val loader = SingletonImageLoader.get(appContext)
            for (next in toWarm) {
                val art = next.artworkUrl ?: continue
                val cacheKey = "${next.id}|$art"
                val model: Any = if (art.startsWith("/")) File(art) else art
                runSuspendCatching {
                    loader.enqueue(
                        ImageRequest.Builder(appContext)
                            .data(model)
                            .size(768)
                            .memoryCacheKey("mupa_cover_${next.id}")
                            .build(),
                    )
                    if (UltraDynamicPaletteCache.get(cacheKey) == null) {
                        val bmp = loadSoftBitmapForUd(loader, model, sizePx = 96)
                        if (bmp != null) {
                            UltraDynamicPaletteCache.extractOrGet(cacheKey, bmp)
                        }
                    }
                }
            }
        }
    }

    fun cancel() {
        udExtractJob?.cancel()
        udPrewarmJob?.cancel()
        udExtractJob = null
        udPrewarmJob = null
    }

    private suspend fun loadSoftBitmapForUd(
        loader: ImageLoader,
        model: Any,
        sizePx: Int,
    ): Bitmap? = runSuspendCatching {
        val req = ImageRequest.Builder(appContext)
            .data(model)
            .size(sizePx)
            .allowHardware(false)
            .build()
        loader.execute(req).image?.toBitmap()
    }.getOrNull()
}
