package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Model rilisan (Album / EP / Single) gabungan lintas provider untuk tampilan segmen pencarian & profil artis.
 */
data class CatalogRelease(
    val id: String,
    val title: String,
    val artistName: String,
    val artworkUrl: String? = null,
    val releaseType: String = "Album",
    val releaseYear: String? = null,
    val trackCount: Int = 0,
    val cachedTracks: List<Track> = emptyList(),
)

/**
 * Mode filter cerdas ala Spotify untuk pencarian:
 * - OFFICIAL_CLEAN: menyaring karaoke, tribute, slowed/sped-up/reverb/cover/re-upload tak resmi (kecuali diminta di query) + membuang lagu tak relevan.
 * - ALL_VERSIONS: menampilkan semua versi termasuk remix, cover, live, akustik, dan unggahan komunitas.
 * - REMIX_LIVE: menyorot versi remix, live, akustik, slowed/sped-up.
 */
enum class SearchSmartFilter(val label: String) {
    OFFICIAL_CLEAN("Cerdas · Resmi"),
    ALL_VERSIONS("Semua Versi"),
    REMIX_LIVE("Remix & Live"),
}

/**
 * Hasil pencarian kaya lintas provider ala Spotify:
 * - Hasil Terbaik (topArtist atau topTrack), daftar Artis, Rilisan/Album, koreksi ejaan (correctedQuery),
 *   saran pintar (smartSuggestions), serta hingga 60 lagu (standar) atau hingga 120 lagu pada Mode Max Search!
 */
data class RichSearchBundle(
    val query: String,
    val tracks: List<Track>,
    val artists: List<Artist>,
    val topArtist: Artist?,
    val releases: List<CatalogRelease>,
    val topTrack: Track? = null,
    val smartSuggestions: List<String> = emptyList(),
    val correctedQuery: String? = null,
    val isMaxMode: Boolean = false,
    val publicPlaylists: List<RemotePublicPlaylistItem> = emptyList(),
)

/**
 * Profil detail artis resmi: Lagu Populer ORI + Rilisan (Album/EP/Single) + Artis Serupa.
 */
data class ArtistProfileBundle(
    val artist: Artist,
    val topTracks: List<Track>,
    val releases: List<CatalogRelease>,
    val relatedArtists: List<Artist> = emptyList(),
    val monthlyListenerCount: String? = null,
    val subscriberCountText: String? = null,
    val deezerFanCount: Int = 0,
    val biography: String? = null,
    val bannerArtworkUrl: String? = null,
)

/**
 * Cache Stale-While-Revalidate (SWR) thread-safe di memori lokal dengan TTL per jenis data.
 * Data lama langsung dikembalikan seketika, sementara pembaruan berjalan di latar belakang.
 */
class SwrCache<K : Any, V : Any>(
    private val ttlMs: Long,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    data class Entry<V>(
        val value: V,
        val storedAtMs: Long,
        val isStale: Boolean,
    )

    private data class Stored<V>(val value: V, val storedAtMs: Long)

    private val map = ConcurrentHashMap<K, Stored<V>>()

    fun get(key: K): Entry<V>? {
        val stored = map[key] ?: return null
        val stale = (clockMs() - stored.storedAtMs) > ttlMs
        return Entry(value = stored.value, storedAtMs = stored.storedAtMs, isStale = stale)
    }

    fun put(key: K, value: V) {
        map[key] = Stored(value, clockMs())
    }

    fun clear() {
        map.clear()
    }
}

/**
 * Pra-panas koneksi DNS + TLS + HTTP/2 connection pool saat app dibuka (ringan, tidak memblokir UI).
 */
object ProviderPrewarmer {
    // v2.8 + v5.4.0: hangatkan host inti termasuk iTunes (dipakai di seluruh chart & pencarian multi-regional)
    private val warmUrls = listOf(
        "https://www.youtube.com/generate_204",
        "https://music.youtube.com/generate_204",
        "https://api.deezer.com/infos",
        "https://itunes.apple.com/search?term=a&limit=1",
    )

    val hostCount: Int
        get() = warmUrls.size

    private const val MIN_PREWARM_INTERVAL_MS: Long = 10_000L
    private val lastPrewarmMonoMs = java.util.concurrent.atomic.AtomicLong(Long.MIN_VALUE)
    private val inProgress = java.util.concurrent.atomic.AtomicBoolean(false)

    internal fun resetGuardForTest() {
        lastPrewarmMonoMs.set(Long.MIN_VALUE)
        inProgress.set(false)
    }

    suspend fun prewarm(client: OkHttpClient) {
        prewarmIfEligible(client)
    }

    internal suspend fun prewarmIfEligible(
        client: OkHttpClient,
        nowMonoMs: Long = com.xeno.mupa.streaming.api.monotonicMillis(),
    ): Boolean {
        val prev = lastPrewarmMonoMs.get()
        if (prev != Long.MIN_VALUE && (nowMonoMs - prev) < MIN_PREWARM_INTERVAL_MS) {
            return false
        }
        if (!inProgress.compareAndSet(false, true)) {
            return false
        }
        val prevAfter = lastPrewarmMonoMs.get()
        if (prevAfter != Long.MIN_VALUE && (nowMonoMs - prevAfter) < MIN_PREWARM_INTERVAL_MS) {
            inProgress.set(false)
            return false
        }
        lastPrewarmMonoMs.set(nowMonoMs)
        return try {
            withContext(Dispatchers.IO) {
                coroutineScope {
                    warmUrls.map { url ->
                        launch {
                            withTimeoutOrNull(3_000L) {
                                runSuspendCatching {
                                    val req = Request.Builder().url(url).head().build()
                                    client.newCall(req).awaitResponse().close()
                                }
                            }
                        }
                    }
                }
            }
            true
        } finally {
            inProgress.set(false)
        }
    }
}
