package com.xeno.mupa.data.offline

import android.util.Log
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class DownloadStatus { DOWNLOADING, WAITING, WAITING_WIFI, WAITING_NETWORK, PAUSED }

enum class DownloadNetwork { OFFLINE, METERED, UNMETERED }

/**
 * Antrean unduhan yang bertahan saat aplikasi ditutup. Lagu yang sedang diunduh ikut disimpan, jadi
 * mati mendadak hanya mengulang lagu itu. Antrean yang dipulihkan menunggu jaringan tanpa batas kuota,
 * sampai pengguna menekan Lanjut, supaya membuka aplikasi tidak diam-diam menghabiskan data seluler.
 */
internal class OfflineDownloadQueue(
    private val file: File,
    private val scope: CoroutineScope,
) {
    /** Dibandingkan per objek: lagu yang dibatalkan lalu ditambah lagi adalah item yang berbeda. */
    class Item(
        val track: Track,
        val deferCount: Int = 0,
        val needsUnmetered: Boolean = false,
    )

    @Serializable
    private data class SavedTrack(
        val id: String,
        val title: String,
        val artistName: String,
        val albumTitle: String? = null,
        val durationMs: Long = 0L,
        val artworkUrl: String? = null,
    )

    @Serializable
    private data class SavedQueue(
        val waiting: List<SavedTrack> = emptyList(),
        val failed: List<SavedTrack> = emptyList(),
        val paused: Boolean = false,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val waiting = ArrayDeque<Item>()
    private var current: Item? = null
    private val writeMutex = Mutex()
    private val writePending = AtomicBoolean(false)

    private val _failed = MutableStateFlow<List<Track>>(emptyList())
    val failed: StateFlow<List<Track>> = _failed.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    init {
        readOrKeepBroken(file) {
            val saved = json.decodeFromString<SavedQueue>(file.readText())
            saved.waiting.distinctBy { it.id }.forEach { waiting.add(Item(it.toTrack(), needsUnmetered = true)) }
            _failed.value = saved.failed.map { it.toTrack() }
            _paused.value = saved.paused
        }
    }

    /** Lagu yang sedang diunduh lebih dulu, lalu sesuai urutan antrean. */
    fun tracks(): List<Track> = synchronized(lock) { (listOfNotNull(current) + waiting).map { it.track } }

    fun isQueued(trackId: String): Boolean = synchronized(lock) {
        current?.track?.id == trackId || waiting.any { it.track.id == trackId }
    }

    fun isCurrent(item: Item): Boolean = synchronized(lock) { current === item }

    fun add(track: Track, needsUnmetered: Boolean = false) = change {
        _failed.value = _failed.value.filterNot { it.id == track.id }
        if (!isQueued(track.id)) waiting.addLast(Item(track, needsUnmetered = needsUnmetered))
    }

    fun peekNext(network: DownloadNetwork): Item? = synchronized(lock) {
        if (_paused.value || network == DownloadNetwork.OFFLINE) return null
        waiting.firstOrNull { network == DownloadNetwork.UNMETERED || !it.needsUnmetered }
    }

    fun takeNext(network: DownloadNetwork): Item? = synchronized(lock) {
        peekNext(network)?.also {
            waiting.remove(it)
            current = it
        }
    }

    fun finish(item: Item) = change { if (current === item) current = null }

    fun fail(item: Item) = change {
        if (current === item) current = null
        _failed.value = (_failed.value.filterNot { it.id == item.track.id } + item.track).takeLast(MAX_FAILED)
    }

    fun putBackFirst(item: Item) = change {
        if (current === item) {
            current = null
            waiting.addFirst(item)
        }
    }

    fun moveToEnd(item: Item) = change {
        if (current === item) {
            current = null
            waiting.addLast(Item(item.track, item.deferCount + 1, item.needsUnmetered))
        }
    }

    fun remove(trackId: String) = change {
        if (current?.track?.id == trackId) current = null
        waiting.removeAll { it.track.id == trackId }
    }

    fun clear() = change {
        current = null
        waiting.clear()
        _paused.value = false
    }

    fun takeFailed(): List<Track> = _failed.value.also { change { _failed.value = emptyList() } }

    fun dropFailed(predicate: (Track) -> Boolean) = change { _failed.value = _failed.value.filterNot(predicate) }

    fun pause() = change { _paused.value = true }

    /** Lagu yang sedang diunduh harus berhenti karena jaringan berpindah ke yang berkuota. */
    fun currentMustWait(network: DownloadNetwork): Boolean = synchronized(lock) {
        network == DownloadNetwork.METERED && current?.needsUnmetered == true
    }

    /** Lanjut atas permintaan pengguna: data seluler boleh dipakai. */
    fun resume() = change {
        _paused.value = false
        allowMeteredLocked()
    }

    fun allowMetered() = change { allowMeteredLocked() }

    private fun allowMeteredLocked() {
        val allowed = waiting.map { Item(it.track, it.deferCount) }
        waiting.clear()
        waiting.addAll(allowed)
    }

    fun statusOf(trackId: String, network: DownloadNetwork): DownloadStatus = synchronized(lock) {
        val item = waiting.firstOrNull { it.track.id == trackId }
        when {
            _paused.value -> DownloadStatus.PAUSED
            item == null -> DownloadStatus.DOWNLOADING
            network == DownloadNetwork.OFFLINE -> DownloadStatus.WAITING_NETWORK
            item.needsUnmetered && network == DownloadNetwork.METERED -> DownloadStatus.WAITING_WIFI
            else -> DownloadStatus.WAITING
        }
    }

    private inline fun change(block: () -> Unit) {
        synchronized(lock) { block() }
        if (writePending.compareAndSet(false, true)) scope.launch { save() }
    }

    private suspend fun save() = writeMutex.withLock {
        writePending.set(false)
        val saved = synchronized(lock) {
            SavedQueue(tracks().map { it.toSaved() }, _failed.value.map { it.toSaved() }, _paused.value)
        }
        runCatching {
            val text = json.encodeToString(saved)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.writeText(text)
                tmp.delete()
            }
        }.onFailure { Log.w("MupaDownloads", "Antrean unduhan gagal disimpan", it) }
        Unit
    }

    private fun Track.toSaved() = SavedTrack(id, title, artistName, albumTitle, durationMs, artworkUrl)

    private fun SavedTrack.toTrack() = Track(
        id = id,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
    )

    private companion object {
        const val MAX_FAILED = 100
    }
}

/** Berkas yang tidak terbaca disalin ke samping dulu; tanpa ini penyimpanan berikutnya menimpanya dan isinya hilang. */
internal fun readOrKeepBroken(file: File, read: () -> Unit) {
    if (!file.exists()) return
    runCatching(read).onFailure { err ->
        Log.w("MupaDownloads", "${file.name} tidak terbaca", err)
        runCatching { file.copyTo(File(file.parentFile, "${file.name}.rusak"), overwrite = true) }
    }
}
