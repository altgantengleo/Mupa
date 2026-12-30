package com.xeno.mupa.data.offline

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.playback.MupaAudioCache
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Audio satu lagu untuk diolah di luar pemutar: dari perangkat, lalu cache pemutar, baru internet. */
@Singleton
class SongAudioSource @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val offline: OfflineDownloadRepository,
    private val audioCache: MupaAudioCache,
) {
    /** Menjalankan [use] dengan alamat audionya, atau null bila lagunya tidak bisa didapat. Salinan sementara dibuang sesudahnya. */
    suspend fun <T> withAudio(track: Track, use: suspend (Uri) -> T): T? = withContext(Dispatchers.IO) {
        val onDevice = track.id.takeIf { it.startsWith("content://") || it.startsWith("file://") }
            ?: offline.resolveOfflineMediaUri(track.id, track.title, track.artistName)
        if (onDevice != null) {
            return@withContext use(if ("://" in onDevice) Uri.parse(onDevice) else Uri.fromFile(File(onDevice)))
        }
        val copy = File.createTempFile("mupa_song_", ".audio", appContext.cacheDir)
        try {
            if (copyFromCache(track.id, copy) || download(track, copy)) use(Uri.fromFile(copy)) else null
        } finally {
            copy.delete()
        }
    }

    @OptIn(UnstableApi::class)
    private fun copyFromCache(trackId: String, target: File): Boolean {
        val key = audioCache.findWholeCachedKey(trackId) ?: return false
        val source = CacheDataSource(audioCache.simpleCache, null)
        return try {
            source.open(DataSpec.Builder().setUri("mupa-cache://song").setKey(key).build())
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = source.read(buffer, 0, buffer.size)
                    if (read == C.RESULT_END_OF_INPUT) break
                    out.write(buffer, 0, read)
                }
            }
            true
        } catch (e: Exception) {
            Log.w("MupaSongAudio", "Salinan cache gagal", e)
            false
        } finally {
            runCatching { source.close() }
        }
    }

    private suspend fun download(track: Track, target: File): Boolean = try {
        offline.fetchAudioTo(track, target)
        true
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.w("MupaSongAudio", "Audio tidak bisa diambil", e)
        false
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun songAudioSource(): SongAudioSource
    }

    companion object {
        fun from(context: Context): SongAudioSource =
            EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).songAudioSource()
    }
}
