package com.xeno.mupa.data.genre

import android.content.Context
import com.xeno.mupa.core.model.ArtistGenre
import com.xeno.mupa.core.model.GenreIndex
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.quietly
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Menyimpan genre tiap artis di HP (`mupa_genres.json`) dan mengisinya ke [GenreIndex]. */
object GenreStore {
    @Serializable
    private data class Saved(
        // Disimpan sebagai nama supaya genre yang kelak dihapus dari enum tidak merusak seluruh berkas.
        val scene: String? = null,
        val songs: Map<String, String> = emptyMap(),
        val pinned: Boolean = false,
        val checkedAtMs: Long = 0L,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var file: File? = null
    private var entries: Map<String, ArtistGenre> = emptyMap()

    private val _revision = MutableStateFlow(0)

    /** Naik setiap kali ada genre yang berubah. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    /** Baca dari disk; panggil di luar main thread. */
    fun load(context: Context) = synchronized(lock) {
        val target = File(context.filesDir, "mupa_genres.json")
        file = target
        entries = runCatching {
            json.decodeFromString<Map<String, Saved>>(target.readText()).mapValues { (_, saved) ->
                ArtistGenre(
                    scene = saved.scene?.let(::sceneOrNull),
                    songs = saved.songs.mapNotNull { (title, name) -> sceneOrNull(name)?.let { title to it } }.toMap(),
                    pinned = saved.pinned,
                    checkedAtMs = saved.checkedAtMs,
                )
            }
        }.getOrDefault(emptyMap())
        GenreIndex.replaceAll(entries)
    }

    fun putAll(found: Map<String, ArtistGenre>) = update { current ->
        current + found.filterKeys { current[it]?.pinned != true }
    }

    /** Pilihan pengguna untuk seluruh lagu artis ini; null mengembalikannya ke genre katalog. */
    fun pin(artistName: String, scene: MusicScene?) {
        val key = SmartQueueFilter.extractPrimaryArtist(artistName)
        if (key.isEmpty()) return
        update { if (scene == null) it - key else it + (key to ArtistGenre(scene, pinned = true)) }
    }

    private fun update(change: (Map<String, ArtistGenre>) -> Map<String, ArtistGenre>) = synchronized(lock) {
        val next = change(entries)
        if (next == entries) return@synchronized
        entries = next
        GenreIndex.replaceAll(next)
        save(next)
        _revision.value++
    }

    private fun save(all: Map<String, ArtistGenre>) {
        val target = file ?: return
        quietly {
            val saved = all.mapValues { (_, g) -> Saved(g.scene?.name, g.songs.mapValues { it.value.name }, g.pinned, g.checkedAtMs) }
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(json.encodeToString(saved))
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun sceneOrNull(name: String): MusicScene? = MusicScene.entries.firstOrNull { it.name == name }
}
