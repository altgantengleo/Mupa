package com.xeno.mupa.shared

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.roundToLong

class SharedStreamingClient(
    private val http: HttpClient = createPlatformHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val updateUrls = listOf(
        "https://cdn.jsdelivr.net/gh/altgantengleo/Mupa@main/update.json",
        "https://raw.githubusercontent.com/altgantengleo/Mupa/main/update.json",
    )

    suspend fun searchTracks(query: String, region: SharedSearchRegion): List<SharedTrack> = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@coroutineScope emptyList()
        val itunesJob = async { runCatching { searchItunes(trimmed, region.code) }.getOrDefault(emptyList()) }
        val audiusJob = async { runCatching { searchAudius(trimmed) }.getOrDefault(emptyList()) }
        val combined = itunesJob.await() + audiusJob.await()
        val seen = HashSet<String>()
        combined.filter { t ->
            seen.add("${t.title.lowercase()}|${t.artistName.lowercase()}")
        }
    }

    suspend fun fetchHomeTracks(region: SharedSearchRegion): List<SharedTrack> {
        val fetched = searchTracks(region.defaultQuery, region)
        return if (fetched.isNotEmpty()) fetched else fallbackDemoTracks
    }

    suspend fun fetchSyncedLyrics(title: String, artist: String): List<SharedLyricsLine> {
        return runCatching {
            val response = http.get("https://lrclib.net/api/search") {
                parameter("track_name", title)
                parameter("artist_name", artist)
                header("User-Agent", "Mupa-KMP/2.5.0")
            }
            if (!response.status.isSuccess()) return@runCatching emptyList()
            val arr = json.parseToJsonElement(response.bodyAsText()).jsonArray
            for (el in arr) {
                val obj = el.jsonObject
                val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                if (!synced.isNullOrBlank()) {
                    val parsed = parseLrc(synced)
                    if (parsed.isNotEmpty()) return@runCatching parsed
                }
            }
            val plain = arr.firstOrNull()?.jsonObject?.get("plainLyrics")?.jsonPrimitive?.contentOrNull
            if (!plain.isNullOrBlank()) {
                plain.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { SharedLyricsLine(0L, it) }
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchUpdateManifest(): SharedUpdateManifest? {
        for (url in updateUrls) {
            val parsed = runCatching {
                val res = http.get(url) { header("User-Agent", "Mupa-KMP/2.5.0") }
                if (!res.status.isSuccess()) return@runCatching null
                val obj = json.parseToJsonElement(res.bodyAsText()).jsonObject
                val latest = obj["latestVersion"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (latest.isEmpty()) return@runCatching null
                val androidObj = obj["android"]?.jsonObject
                val iosObj = obj["ios"]?.jsonObject
                val changelog = obj["changelog"]?.jsonArray?.mapNotNull {
                    it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() }
                }.orEmpty()
                SharedUpdateManifest(
                    enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                    forceUpdate = obj["forceUpdate"]?.jsonPrimitive?.booleanOrNull ?: false,
                    latestVersion = latest,
                    tag = obj["tag"]?.jsonPrimitive?.contentOrNull?.ifBlank { "v$latest" } ?: "v$latest",
                    title = obj["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Mupa v$latest" } ?: "Mupa v$latest",
                    changelog = changelog,
                    iosIpaUrl = iosObj?.get("ipaUrl")?.jsonPrimitive?.contentOrNull,
                    altStoreSourceUrl = iosObj?.get("altStoreSourceUrl")?.jsonPrimitive?.contentOrNull,
                    androidArm64Url = androidObj?.get("arm64Url")?.jsonPrimitive?.contentOrNull,
                    releasePageUrl = obj["releasePageUrl"]?.jsonPrimitive?.contentOrNull
                        ?: "https://github.com/altgantengleo/Mupa/releases",
                )
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private suspend fun searchItunes(query: String, country: String): List<SharedTrack> {
        val response = http.get("https://itunes.apple.com/search") {
            parameter("term", query)
            parameter("country", country)
            parameter("entity", "song")
            parameter("limit", "18")
        }
        if (!response.status.isSuccess()) return emptyList()
        val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
        val items = root["results"]?.jsonArray ?: return emptyList()
        return items.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["trackId"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val title = obj["trackName"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val artist = obj["artistName"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val preview = obj["previewUrl"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val art = obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull?.replace("100x100bb", "600x600bb")
            val durMs = obj["trackTimeMillis"]?.jsonPrimitive?.longOrNull ?: 30_000L
            SharedTrack(
                id = "itunes_$id",
                title = title,
                artistName = artist,
                albumTitle = obj["collectionName"]?.jsonPrimitive?.contentOrNull,
                artworkUrl = art,
                streamUrl = preview,
                durationMs = durMs.coerceAtLeast(30_000L),
            )
        }
    }

    private suspend fun searchAudius(query: String): List<SharedTrack> {
        val response = http.get("https://discoveryprovider.audius.co/v1/tracks/search") {
            parameter("query", query)
            parameter("app_name", "Mupa")
        }
        if (!response.status.isSuccess()) return emptyList()
        val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
        val items = root["data"]?.jsonArray ?: return emptyList()
        return items.take(8).mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val artist = obj["user"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val artObj = obj["artwork"]?.jsonObject
            val art = artObj?.get("480x480")?.jsonPrimitive?.contentOrNull
                ?: artObj?.get("150x150")?.jsonPrimitive?.contentOrNull
            val durSec = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 180.0
            SharedTrack(
                id = "audius_$id",
                title = title,
                artistName = artist,
                albumTitle = null,
                artworkUrl = art,
                streamUrl = "https://discoveryprovider.audius.co/v1/tracks/$id/stream?app_name=Mupa",
                durationMs = (durSec * 1000.0).roundToLong().coerceAtLeast(30_000L),
            )
        }
    }

    private fun parseLrc(lrc: String): List<SharedLyricsLine> {
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
        return lrc.lines().mapNotNull { line ->
            val m = regex.find(line) ?: return@mapNotNull null
            val mins = m.groupValues[1].toLongOrNull() ?: 0L
            val secs = m.groupValues[2].toLongOrNull() ?: 0L
            val fracStr = m.groupValues[3]
            val fracMs = when (fracStr.length) {
                3 -> fracStr.toLongOrNull() ?: 0L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                else -> 0L
            }
            val text = m.groupValues[4].trim()
            if (text.isEmpty()) null else SharedLyricsLine(mins * 60_000L + secs * 1_000L + fracMs, text)
        }.sortedBy { it.timestampMs }
    }

    companion object {
        fun isNewerVersion(remote: String, local: String): Boolean {
            val r = parseSemver(remote)
            val l = parseSemver(local)
            if (r.isEmpty() || l.isEmpty()) return false
            val maxLen = maxOf(r.size, l.size)
            for (i in 0 until maxLen) {
                val rv = r.getOrElse(i) { 0 }
                val lv = l.getOrElse(i) { 0 }
                if (rv != lv) return rv > lv
            }
            return false
        }

        private fun parseSemver(raw: String): List<Int> =
            raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .split('.')
                .mapNotNull { it.toIntOrNull() }

        val fallbackDemoTracks: List<SharedTrack> = listOf(
            SharedTrack(
                id = "demo_blue",
                title = "blue",
                artistName = "yung kai",
                albumTitle = "blue — Single",
                durationMs = 214_000L,
            ),
            SharedTrack(
                id = "demo_snowman",
                title = "Snowman",
                artistName = "Sia",
                albumTitle = "Everyday Is Christmas",
                durationMs = 165_000L,
            ),
            SharedTrack(
                id = "demo_tulus",
                title = "Hati-Hati di Jalan",
                artistName = "Tulus",
                albumTitle = "Manusia",
                durationMs = 242_000L,
            ),
            SharedTrack(
                id = "demo_bernadya",
                title = "Satu Bulan",
                artistName = "Bernadya",
                albumTitle = "Terlintas",
                durationMs = 200_000L,
            ),
        )
    }
}
