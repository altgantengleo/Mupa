package com.xeno.mupa.data.playlist

import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.text.Normalizer
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.exp

data class ImportedPlaylistResult(
    val sourcePlatform: String,
    val playlistTitle: String,
    val totalFound: Int,
    val matchedTracks: List<Track>,
)

data class PublicPlaylistSeed(
    val title: String,
    val artist: String,
    val durationMs: Long = 0L,
)

/**
 * Mupa v3.8.0 — Import Playlist dari Link Publik (tanpa login, 0 API key):
 * Mendukung link publik Spotify, Deezer, Apple Music, YouTube/YTM, dan SoundCloud.
 * Mencocokkan lagu lintas provider menggunakan skor multi-sinyal (token + artis + durasi + filter versi).
 */
@Singleton
class PublicPlaylistLinkImporter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val catalogAggregator: MultiProviderCatalogAggregator,
) {
    private val webClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun importFromText(
        rawText: String,
        maxTracks: Int = 60,
        onProgress: (done: Int, total: Int, status: String) -> Unit = { _, _, _ -> },
    ): Result<ImportedPlaylistResult> = withContext(Dispatchers.IO) {
        runCatching {
            val extractedUrl = extractFirstUrl(rawText)
                ?: error("Link tidak ditemukan. Tempel link Spotify, Deezer, Apple Music, YouTube Music, atau SoundCloud.")
            onProgress(0, 0, "Membaca halaman playlist publik...")
            val finalUrl = resolveRedirects(extractedUrl)
            val (platform, playlistName, seeds) = parseSeedsFromUrl(finalUrl)
            if (seeds.isEmpty()) {
                error("Tidak menemukan daftar lagu di link $platform tersebut. Pastikan playlist bersifat Publik.")
            }
            val limited = seeds.take(maxTracks)
            val total = limited.size
            val doneCounter = AtomicInteger(0)
            onProgress(0, total, "Mencocokkan $total lagu dari $platform...")

            val sem = Semaphore(4)
            val matched = coroutineScope {
                limited.mapIndexed { idx, seed ->
                    async {
                        sem.withPermit {
                            val track = matchSeed(seed)
                            val done = doneCounter.incrementAndGet()
                            onProgress(done, total, "Mencocokkan $done / $total lagu...")
                            idx to track
                        }
                    }
                }.awaitAll()
            }
                .sortedBy { it.first }
                .mapNotNull { it.second }
                .distinctBy { it.id }

            if (matched.isEmpty()) {
                error("Playlist terbaca ($total lagu), namun belum ada lagu yang cocok di katalog streaming.")
            }
            ImportedPlaylistResult(
                sourcePlatform = platform,
                playlistTitle = playlistName.ifBlank { "Impor $platform" },
                totalFound = total,
                matchedTracks = matched,
            )
        }
    }

    private fun extractFirstUrl(raw: String): String? {
        val m = Regex("""https?://[^\s<>"']+""").find(raw.trim())
        return m?.value?.trimEnd('.', ',', ')', ']', '!')
    }

    private fun resolveRedirects(url: String): String {
        val lower = url.lowercase()
        val needsResolve = listOf("spotify.link", "spoti.fi", "on.soundcloud.com", "deezer.page.link", "youtu.be")
            .any { lower.contains(it) }
        if (!needsResolve) return url
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_UA)
                .get()
                .build()
            webClient.newCall(req).execute().use { resp -> resp.request.url.toString() }
        }.getOrDefault(url)
    }

    private fun fetchString(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept-Language", "en-US,en;q=0.9,id;q=0.8")
            .get()
            .build()
        webClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} saat membaca link")
            return resp.body?.string().orEmpty()
        }
    }

    private fun parseSeedsFromUrl(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val lower = url.lowercase()
        return when {
            lower.contains("spotify.com/") -> parseSpotify(url)
            lower.contains("deezer.com/") -> parseDeezer(url)
            lower.contains("music.apple.com/") -> parseAppleMusic(url)
            lower.contains("youtube.com/") || lower.contains("youtu.be/") -> parseYouTubePlaylist(url)
            lower.contains("soundcloud.com/") -> parseSoundCloud(url)
            else -> error("Platform belum didukung. Gunakan link Spotify, Deezer, Apple Music, YouTube Music, atau SoundCloud.")
        }
    }

    private fun parseSpotify(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val m = Regex("""spotify\.com/(?:intl-[a-z-]+/)?(playlist|album)/([A-Za-z0-9]+)""").find(url)
            ?: error("Format link Spotify tidak dikenali (gunakan link Playlist atau Album).")
        val kind = m.groupValues[1]
        val id = m.groupValues[2]
        val html = fetchString("https://open.spotify.com/embed/$kind/$id")
        val nextDataMatch = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)
            ?: error("Data publik Spotify tidak ditemukan.")
        val root = JSONObject(nextDataMatch.groupValues[1])
        val entity = root.optJSONObject("props")
            ?.optJSONObject("pageProps")
            ?.optJSONObject("state")
            ?.optJSONObject("data")
            ?.optJSONObject("entity")
            ?: error("Playlist Spotify tidak dapat diakses (mungkin privat).")
        val title = entity.optString("name").ifBlank { entity.optString("title") }
        val trackList = entity.optJSONArray("trackList") ?: JSONArray()
        val seeds = ArrayList<PublicPlaylistSeed>(trackList.length())
        for (i in 0 until trackList.length()) {
            val item = trackList.optJSONObject(i) ?: continue
            val t = item.optString("title").trim()
            val a = item.optString("subtitle").replace('\u00A0', ' ').trim()
            val dur = item.optLong("duration", 0L)
            if (t.isNotBlank()) seeds += PublicPlaylistSeed(t, a, dur)
        }
        return Triple("Spotify", title, seeds)
    }

    private fun parseDeezer(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val m = Regex("""deezer\.com/(?:[a-z]{2}/)?(playlist|album)/(\d+)""").find(url)
            ?: error("Format link Deezer tidak dikenali.")
        val kind = m.groupValues[1]
        val id = m.groupValues[2]
        val json = JSONObject(fetchString("https://api.deezer.com/$kind/$id"))
        val title = json.optString("title")
        val data = json.optJSONObject("tracks")?.optJSONArray("data") ?: JSONArray()
        val seeds = ArrayList<PublicPlaylistSeed>(data.length())
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val t = item.optString("title").trim()
            val a = item.optJSONObject("artist")?.optString("name").orEmpty().trim()
            val dur = item.optLong("duration", 0L) * 1000L
            if (t.isNotBlank()) seeds += PublicPlaylistSeed(t, a, dur)
        }
        return Triple("Deezer", title, seeds)
    }

    private fun parseAppleMusic(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val html = fetchString(url)
        val title = Regex("""<meta property="og:title" content="([^"]+)"""")
            .find(html)?.groupValues?.get(1)?.substringBefore(" on Apple Music")?.substringBefore(" - ")
            .orEmpty().unescapeHtml()
        val seeds = ArrayList<PublicPlaylistSeed>()
        // Coba JSON-LD schema:music-playlist / music-album
        val ldRegex = Regex("""<script[^>]*type="application/ld\+json"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
        for (match in ldRegex.findAll(html)) {
            val raw = match.groupValues[1].trim()
            runCatching {
                val obj = JSONObject(raw)
                val tracks = obj.optJSONArray("track") ?: return@runCatching
                for (i in 0 until tracks.length()) {
                    val tr = tracks.optJSONObject(i) ?: continue
                    val name = tr.optString("name").trim()
                    val artist = when (val ba = tr.opt("byArtist")) {
                        is JSONObject -> ba.optString("name")
                        is JSONArray -> ba.optJSONObject(0)?.optString("name").orEmpty()
                        is String -> ba
                        else -> ""
                    }.trim()
                    if (name.isNotBlank()) seeds += PublicPlaylistSeed(name, artist)
                }
            }
        }
        // Fallback: meta music:song tags atau serialized-server-data
        if (seeds.isEmpty()) {
            val trackTitleRx = Regex(""""title":"([^"]{2,100})","subtitleLinks":\[\{"title":"([^"]{1,80})"""")
            for (m in trackTitleRx.findAll(html)) {
                val t = m.groupValues[1].unescapeJson()
                val a = m.groupValues[2].unescapeJson()
                if (t.isNotBlank()) seeds += PublicPlaylistSeed(t, a)
            }
        }
        return Triple("Apple Music", title, seeds.distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" })
    }

    private fun parseYouTubePlaylist(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val listId = Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(url)?.groupValues?.get(1)
            ?: error("Parameter ?list= tidak ditemukan di link YouTube/YTM.")
        val html = fetchString("https://www.youtube.com/playlist?list=$listId")
        val title = Regex("""<meta property="og:title" content="([^"]+)"""")
            .find(html)?.groupValues?.get(1).orEmpty().unescapeHtml()
        val seeds = ArrayList<PublicPlaylistSeed>()
        val itemRx = Regex(
            """"playlistVideoRenderer":\{"videoId":"[^"]+","thumbnail":\{.*?"title":\{"runs":\[\{"text":"([^"]+)"\}\].*?"shortBylineText":\{"runs":\[\{"text":"([^"]+)"""",
            RegexOption.DOT_MATCHES_ALL,
        )
        for (m in itemRx.findAll(html)) {
            val rawTitle = m.groupValues[1].unescapeJson()
            val rawChannel = m.groupValues[2].unescapeJson()
                .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (rawTitle.isNotBlank()) {
                seeds += PublicPlaylistSeed(rawTitle, rawChannel)
            }
        }
        return Triple("YouTube Music", title, seeds.distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" })
    }

    private fun parseSoundCloud(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val html = fetchString(url)
        val title = Regex("""<meta property="og:title" content="([^"]+)"""")
            .find(html)?.groupValues?.get(1).orEmpty().unescapeHtml()
        val seeds = ArrayList<PublicPlaylistSeed>()
        val hydMatch = Regex("""window\.__sc_hydration\s*=\s*(\[.*?\]);</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)
        if (hydMatch != null) {
            runCatching {
                val arr = JSONArray(hydMatch.groupValues[1])
                for (i in 0 until arr.length()) {
                    val entry = arr.optJSONObject(i) ?: continue
                    if (entry.optString("hydratable") == "playlist") {
                        val tracks = entry.optJSONObject("data")?.optJSONArray("tracks") ?: continue
                        for (j in 0 until tracks.length()) {
                            val tr = tracks.optJSONObject(j) ?: continue
                            val t = tr.optString("title").trim()
                            val a = tr.optJSONObject("user")?.optString("username").orEmpty().trim()
                            val dur = tr.optLong("duration", 0L)
                            if (t.isNotBlank()) seeds += PublicPlaylistSeed(t, a, dur)
                        }
                    }
                }
            }
        }
        return Triple("SoundCloud", title, seeds)
    }

    private suspend fun matchSeed(seed: PublicPlaylistSeed): Track? {
        val query = buildString {
            append(cleanQueryText(seed.title))
            if (seed.artist.isNotBlank()) {
                append(' ')
                append(cleanQueryText(seed.artist.substringBefore(",")))
            }
        }.trim()
        if (query.isBlank()) return null
        val candidates = catalogAggregator.searchTracksMerged(query, limit = 10).getOrNull().orEmpty()
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { scoreCandidate(seed, it) }
            ?.takeIf { scoreCandidate(seed, it) >= 0.34 }
    }

    internal fun scoreCandidate(seed: PublicPlaylistSeed, cand: Track): Double {
        val sTitle = normalizeTokens(stripNoise(seed.title))
        val cTitle = normalizeTokens(stripNoise(cand.title))
        val titleF1 = tokenF1(sTitle, cTitle)

        val sArtist = normalizeTokens(seed.artist.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), ""))
        val cArtist = normalizeTokens(cand.artistName)
        val artistF1 = if (sArtist.isEmpty()) 0.5 else tokenF1(sArtist, cArtist)

        val durScore = if (seed.durationMs > 0L && cand.durationMs > 0L) {
            val diffSec = abs(seed.durationMs - cand.durationMs) / 1000.0
            when {
                diffSec <= 2.5 -> 1.0
                diffSec >= 28.0 -> 0.0
                else -> exp(-((diffSec - 2.5) * (diffSec - 2.5)) / 140.0)
            }
        } else {
            0.75
        }

        val versionWords = listOf("remix", "live", "slowed", "sped up", "acoustic", "karaoke", "instrumental", "nightcore")
        val seedLower = seed.title.lowercase()
        val candLower = cand.title.lowercase()
        var versionPenalty = 0.0
        for (w in versionWords) {
            if ((w in candLower) != (w in seedLower)) {
                versionPenalty += 0.22
                break
            }
        }
        return (titleF1 * 0.54 + artistF1 * 0.32 + durScore * 0.14) - versionPenalty
    }

    private fun stripNoise(s: String): String = s
        .replace(Regex("""[\(\[](official\s*(music\s*)?video|official\s*audio|lyric\s*video|lyrics|remastered.*|hd|4k)[\)\]]""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""\b(feat\.?|ft\.?)\b.*""", RegexOption.IGNORE_CASE), " ")
        .trim()

    private fun normalizeTokens(s: String): Set<String> {
        val folded = Normalizer.normalize(s, Normalizer.Form.NFKD)
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .lowercase()
            .replace(Regex("""[^a-z0-9\u3040-\u30ff\u4e00-\u9faf\uac00-\ud7af]+"""), " ")
            .trim()
        return if (folded.isBlank()) emptySet() else folded.split(' ').filter { it.isNotBlank() }.toSet()
    }

    private fun tokenF1(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }.toDouble()
        if (inter <= 0.0) return 0.0
        val p = inter / b.size
        val r = inter / a.size
        return (2.0 * p * r) / (p + r)
    }

    private fun cleanQueryText(s: String): String = stripNoise(s).take(70)

    private fun String.unescapeHtml(): String = this
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    private fun String.unescapeJson(): String = runCatching {
        URLDecoder.decode(this.replace("\\u0026", "&").replace("\\\"", "\""), "UTF-8")
    }.getOrDefault(this.replace("\\u0026", "&").replace("\\\"", "\""))

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
