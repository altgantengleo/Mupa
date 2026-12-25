package com.xeno.mupa.data.playlist

import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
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
 * - Mendukung link publik Spotify (termasuk short link spotify.link / spotify.app.link & intl-*),
 *   YouTube / YouTube Music (langsung via InnerTubeProvider -> 100% akurat tanpa tebak-tebakan!),
 *   Deezer API publik, Apple Music (serialized-server-data), dan SoundCloud.
 */
@Singleton
class PublicPlaylistLinkImporter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val catalogAggregator: MultiProviderCatalogAggregator,
    private val innerTubeProvider: InnerTubeProvider,
) {
    private val webClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun importFromText(
        rawText: String,
        maxTracks: Int = 80,
        onProgress: (done: Int, total: Int, status: String) -> Unit = { _, _, _ -> },
    ): Result<ImportedPlaylistResult> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val extractedUrl = extractFirstUrl(rawText)
                ?: error("Link tidak ditemukan. Tempel link Spotify, YouTube Music, Deezer, Apple Music, atau SoundCloud.")
            onProgress(0, 0, "Membuka link playlist publik...")
            val finalUrl = resolveShortLink(extractedUrl)
            val lower = finalUrl.lowercase()

            // Jalur langsung YouTube / YouTube Music via InnerTubeProvider (tanpa scraping HTML rapuh!)
            if (lower.contains("youtube.com/") || lower.contains("youtu.be/")) {
                val ytResult = importYouTubeDirect(finalUrl, maxTracks, onProgress)
                if (ytResult != null) return@runSuspendCatching ytResult
            }

            val (platform, playlistName, seeds) = parseSeedsFromUrl(finalUrl)
            if (seeds.isEmpty()) {
                error("Tidak menemukan daftar lagu di link $platform tersebut. Pastikan playlist bersifat Publik (bukan Privat).")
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

    private suspend fun importYouTubeDirect(
        url: String,
        maxTracks: Int,
        onProgress: (done: Int, total: Int, status: String) -> Unit,
    ): ImportedPlaylistResult? {
        val listId = YT_LIST_REGEX.find(url)?.groupValues?.get(1)
            ?: YT_BROWSE_REGEX.find(url)?.groupValues?.get(1)?.removePrefix("VL")
            ?: return null
        if (listId.startsWith("RD")) {
            error("Link ini adalah Mix dinamis YouTube. Simpan dulu sebagai Playlist publik agar bisa diimpor.")
        }
        onProgress(0, 0, "Mengambil lagu dari YouTube Music...")
        val directTracks: List<Track> = runSuspendCatching {
            innerTubeProvider.getPublicPlaylistTracks(listId).getOrDefault(emptyList()).take(maxTracks)
        }.getOrDefault(emptyList())
        if (directTracks.isNotEmpty()) {
            val pageTitle = runSuspendCatching {
                val html = fetchString("https://www.youtube.com/playlist?list=$listId")
                Regex("""<meta property="og:title" content="([^"]+)"""").find(html)?.groupValues?.get(1)
                    ?.unescapeHtml()?.trim()
            }.getOrNull().orEmpty()
            return ImportedPlaylistResult(
                sourcePlatform = "YouTube Music",
                playlistTitle = pageTitle.ifBlank { "Playlist YouTube" },
                totalFound = directTracks.size,
                matchedTracks = directTracks.distinctBy { it.id },
            )
        }
        return null
    }

    private fun extractFirstUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("spotify:")) return trimmed
        val m = Regex("""https?://[^\s<>"']+""").find(trimmed)
        return m?.value?.trimEnd('.', ',', ')', ']', '!', '"', '\'')
    }

    private suspend fun resolveShortLink(url: String): String {
        val lower = url.lowercase()
        val isShort = SHORT_LINK_HOSTS.any { lower.contains(it) }
        if (!isShort) return url
        return runSuspendCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", MOBILE_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()
            webClient.newCall(req).awaitResponse().use { resp ->
                val finalUrl = resp.request.url.toString()
                if (listOf(SPOTIFY_REGEX, DEEZER_REGEX, YT_LIST_REGEX).any { it.containsMatchIn(finalUrl) }) {
                    return@use finalUrl
                }
                val body = resp.body?.string().orEmpty()
                SPOTIFY_REGEX.find(body)?.let { return@use "https://open.spotify.com/${it.groupValues[1]}/${it.groupValues[2]}" }
                DEEZER_REGEX.find(body)?.let { return@use "https://www.deezer.com/${it.groupValues[1]}/${it.groupValues[2]}" }
                finalUrl
            }
        }.getOrDefault(url)
    }

    private suspend fun fetchString(url: String, mobileUa: Boolean = true): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", if (mobileUa) MOBILE_UA else DESKTOP_UA)
            .header("Accept-Language", "en-US,en;q=0.9,id;q=0.8")
            .get()
            .build()
        webClient.newCall(req).awaitResponse().use { resp ->
            when (resp.code) {
                in 200..299 -> return resp.body?.string().orEmpty()
                404 -> error("Playlist tidak ditemukan (404). Pastikan link benar & bersifat Publik.")
                429 -> error("Server sedang membatasi permintaan (429). Coba lagi 1 menit lagi.")
                else -> error("Gagal membuka link (HTTP ${resp.code}).")
            }
        }
    }

    private suspend fun parseSeedsFromUrl(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val lower = url.lowercase()
        return when {
            lower.contains("spotify") -> parseSpotify(url)
            lower.contains("deezer") -> parseDeezer(url)
            lower.contains("music.apple.com") -> parseAppleMusic(url)
            lower.contains("youtube.com") || lower.contains("youtu.be") -> parseYouTubeFallbackHtml(url)
            lower.contains("soundcloud.com") -> parseSoundCloud(url)
            else -> error("Platform belum didukung. Gunakan link Spotify, YouTube Music, Deezer, Apple Music, atau SoundCloud.")
        }
    }

    private suspend fun parseSpotify(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val m = SPOTIFY_REGEX.find(url)
            ?: error("Format link Spotify tidak dikenali. Gunakan link Playlist atau Album Spotify.")
        val kind = m.groupValues[1]
        val id = m.groupValues[2]
        val html = fetchString("https://open.spotify.com/embed/$kind/$id", mobileUa = true)
        val nextDataMatch = Regex("""<script[^>]*id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)
            ?: error("Halaman publik Spotify tidak terbaca. Pastikan playlist bersifat Publik.")
        val root = JSONObject(nextDataMatch.groupValues[1])
        val entity = root.optJSONObject("props")
            ?.optJSONObject("pageProps")
            ?.optJSONObject("state")
            ?.optJSONObject("data")
            ?.optJSONObject("entity")
            ?: error("Playlist Spotify bersifat Privat atau tidak ditemukan.")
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

    private suspend fun parseDeezer(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val m = DEEZER_REGEX.find(url)
            ?: error("Format link Deezer tidak dikenali.")
        val kind = m.groupValues[1]
        val id = m.groupValues[2]
        val info = JSONObject(fetchString("https://api.deezer.com/$kind/$id"))
        if (info.has("error")) {
            error("Playlist Deezer tidak ditemukan atau bersifat Privat.")
        }
        val title = info.optString("title")
        val tracksResp = JSONObject(fetchString("https://api.deezer.com/$kind/$id/tracks?limit=100"))
        val data = tracksResp.optJSONArray("data") ?: info.optJSONObject("tracks")?.optJSONArray("data") ?: JSONArray()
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

    private suspend fun parseAppleMusic(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val html = fetchString(url.substringBefore('#'), mobileUa = true)
        var title = Regex("""<meta property="og:title" content="([^"]+)"""")
            .find(html)?.groupValues?.get(1)?.substringBefore(" on Apple Music")?.substringBefore(" - ")
            .orEmpty().unescapeHtml()
        val seeds = ArrayList<PublicPlaylistSeed>()

        // 1. Jalur utama Mochy v10: <script id="serialized-server-data">
        val ssdMatch = Regex("""<script[^>]*id="serialized-server-data"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)
        if (ssdMatch != null) {
            runCatching {
                val raw = ssdMatch.groupValues[1].trim()
                val pageData = if (raw.startsWith("[")) {
                    JSONArray(raw).optJSONObject(0)?.optJSONObject("data")
                } else {
                    JSONObject(raw).optJSONArray("data")?.optJSONObject(0)?.optJSONObject("data")
                }
                val sections = pageData?.optJSONArray("sections") ?: JSONArray()
                for (i in 0 until sections.length()) {
                    val sec = sections.optJSONObject(i) ?: continue
                    val kind = sec.optString("itemKind")
                    val items = sec.optJSONArray("items") ?: continue
                    if (kind == "containerDetailHeaderLockup") {
                        val headerTitle = items.optJSONObject(0)?.optString("title").orEmpty().trim()
                        if (headerTitle.isNotBlank()) title = headerTitle
                    } else if (kind == "trackLockup") {
                        for (j in 0 until items.length()) {
                            val obj = items.optJSONObject(j) ?: continue
                            val t = obj.optString("title").trim()
                            var a = obj.optString("artistName").trim()
                            if (a.isBlank()) {
                                val sub = obj.optJSONArray("subtitleLinks")
                                if (sub != null) {
                                    a = (0 until sub.length()).mapNotNull { k ->
                                        sub.optJSONObject(k)?.optString("title")?.takeIf { it.isNotBlank() }
                                    }.joinToString(", ")
                                }
                            }
                            val dur = obj.optLong("duration", 0L)
                            if (t.isNotBlank()) seeds += PublicPlaylistSeed(t, a, dur)
                        }
                    }
                }
            }
        }

        // 2. Fallback JSON-LD
        if (seeds.isEmpty()) {
            val ldRegex = Regex("""<script[^>]*type="application/ld\+json"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            for (match in ldRegex.findAll(html)) {
                runCatching {
                    val obj = JSONObject(match.groupValues[1].trim())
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
        }
        return Triple("Apple Music", title, seeds.distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" })
    }

    private suspend fun parseYouTubeFallbackHtml(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val listId = YT_LIST_REGEX.find(url)?.groupValues?.get(1)
            ?: YT_BROWSE_REGEX.find(url)?.groupValues?.get(1)?.removePrefix("VL")
            ?: error("ID playlist YouTube tidak ditemukan pada link tersebut.")
        val html = fetchString("https://www.youtube.com/playlist?list=$listId", mobileUa = false)
        val title = Regex("""<meta property="og:title" content="([^"]+)"""")
            .find(html)?.groupValues?.get(1).orEmpty().unescapeHtml()
        val seeds = ArrayList<PublicPlaylistSeed>()
        val initMatch = Regex("""var ytInitialData\s*=\s*(\{.*?\});\s*</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)
        if (initMatch != null) {
            runCatching {
                collectYtPlaylistRenderers(JSONObject(initMatch.groupValues[1]), seeds)
            }
        }
        return Triple("YouTube Music", title, seeds.distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" })
    }

    private fun collectYtPlaylistRenderers(node: Any?, out: MutableList<PublicPlaylistSeed>) {
        when (node) {
            is JSONObject -> {
                val pvr = node.optJSONObject("playlistVideoRenderer")
                if (pvr != null) {
                    val t = pvr.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty().trim()
                    val a = pvr.optJSONObject("shortBylineText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                        .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                        .trim()
                    val durSec = pvr.optString("lengthSeconds").toLongOrNull() ?: 0L
                    if (t.isNotBlank()) out += PublicPlaylistSeed(t, a, durSec * 1000L)
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectYtPlaylistRenderers(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectYtPlaylistRenderers(node.opt(i), out)
                }
            }
        }
    }

    private suspend fun parseSoundCloud(url: String): Triple<String, String, List<PublicPlaylistSeed>> {
        val html = fetchString(url, mobileUa = false)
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
            ?.takeIf { scoreCandidate(seed, it) >= 0.30 }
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

    companion object {
        private val SPOTIFY_REGEX = Regex("""(?:open\.spotify\.com/(?:intl-[a-zA-Z-]+/)?(?:embed/)?|spotify:)(playlist|album)[/:]([A-Za-z0-9]{22})""")
        private val DEEZER_REGEX = Regex("""deezer\.com/(?:[a-z]{2}/)?(playlist|album)/(\d+)""")
        private val YT_LIST_REGEX = Regex("""[?&]list=([A-Za-z0-9_-]+)""")
        private val YT_BROWSE_REGEX = Regex("""music\.youtube\.com/(?:browse|playlist)/((?:VL|MPREb_)?[A-Za-z0-9_-]+)""")
        private val SHORT_LINK_HOSTS = listOf("spotify.link", "spotify.app.link", "spoti.fi", "deezer.page.link", "link.deezer.com", "on.soundcloud.com", "youtu.be")
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
