package com.xeno.mupa.data.genre

import com.xeno.mupa.core.model.ArtistGenre
import com.xeno.mupa.core.model.CatalogGenreResolver
import com.xeno.mupa.core.model.GenreIndex
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import com.xeno.mupa.streaming.aggregator.providers.ItunesCatalogProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Mencari genre artis yang pernah didengar, sedikit demi sedikit, mulai dari yang paling sering diputar. */
@Singleton
class GenreUpdater @Inject constructor(
    private val stats: ListeningStatsRepository,
    private val catalog: ItunesCatalogProvider,
    private val network: NetworkConnectivityMonitor,
) {
    private var asked = 0
    private var pausedUntilMs = 0L

    suspend fun run() {
        stats.stats.map { it.totalPlays }.distinctUntilChanged().collectLatest { plays ->
            // Jangan berebut jaringan dengan lagu yang baru mulai.
            delay(START_DELAY_MS)
            if (plays > 0) lookUpPending()
        }
    }

    private suspend fun lookUpPending() {
        val batch = LinkedHashMap<String, ArtistGenre>()
        try {
            for (artist in pendingArtists(stats.exportPlayEventsForBackup(), System.currentTimeMillis())) {
                val now = System.currentTimeMillis()
                if (now < pausedUntilMs || asked >= allowance()) break
                asked++
                val found = catalog.fetchArtistSongGenres(artist.name).getOrElse {
                    pausedUntilMs = now + RETRY_AFTER_MS
                    null
                } ?: break
                batch[artist.key] = CatalogGenreResolver.resolve(artist.name, found, artist.titles, now)
                if (batch.size >= SAVE_EVERY) {
                    GenreStore.putAll(batch.toMap())
                    batch.clear()
                }
                delay(REQUEST_GAP_MS)
            }
        } finally {
            if (batch.isNotEmpty()) GenreStore.putAll(batch)
        }
    }

    private fun allowance(): Int = when {
        !network.checkCurrentlyOnline() || MupaHyperEngineConfig.effectiveDataSaverEnabled -> 0
        network.isMetered.value -> MAX_METERED
        else -> MAX_UNMETERED
    }

    internal class PendingArtist(val key: String, val name: String, val titles: Set<String>)

    internal companion object {
        const val START_DELAY_MS = 12_000L

        /** iTunes membatasi sekitar 20 permintaan per menit; pencarian lagu juga memakai jatah yang sama. */
        const val REQUEST_GAP_MS = 4_500L
        const val RETRY_AFTER_MS = 10 * 60_000L
        const val SAVE_EVERY = 6
        const val MAX_METERED = 8
        const val MAX_UNMETERED = 60
        const val DAY_MS = 86_400_000L

        fun pendingArtists(events: List<BackupPlayEventRecord>, nowMs: Long): List<PendingArtist> =
            events.groupBy { SmartQueueFilter.extractPrimaryArtist(it.artistName) }
                .filterKeys { key -> key.isNotEmpty() && !key.startsWith("artis tidak") && needsLookup(GenreIndex.entry(key), nowMs) }
                .entries
                .sortedByDescending { it.value.size }
                .map { (key, plays) -> PendingArtist(key, plays.last().artistName, plays.mapTo(HashSet()) { it.title }) }

        private fun needsLookup(entry: ArtistGenre?, nowMs: Long): Boolean = when {
            entry == null -> true
            entry.pinned -> false
            else -> nowMs - entry.checkedAtMs > (if (entry.scene == null) 30 else 180) * DAY_MS
        }
    }
}
