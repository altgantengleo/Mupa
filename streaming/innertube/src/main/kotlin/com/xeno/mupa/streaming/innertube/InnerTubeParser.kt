package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.AudioQualityPreference
import com.xeno.mupa.streaming.api.RemoteAlbumItem
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Parser JSON InnerTube yang toleran dan defensif (nol !! assertion).
 * Memetakan respons /search, /browse, dan /player menjadi model domain Mupa murni
 * dengan upscaling thumbnail HD untuk cover art & potret artis.
 */
object InnerTubeParser {

    val tolerantJson: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val googleSizeRegex = Regex("""=w\d+-h\d+[^&"]*""")
    private val googleSquareRegex = Regex("""=s\d+[^&"]*""")

    data class ParsedPlayerStream(
        val stream: ResolvedStream?,
        val playabilityStatus: String,
        val reason: String?,
        val hasCipheredAudioOnly: Boolean,
        val videoTitle: String? = null,
        val videoAuthor: String? = null,
        val videoLengthSeconds: Long = 0L,
    )

    data class ParsedNextPage(
        val tracks: List<Track>,
        val continuationToken: String?,
        val automixPlaylistId: String?,
        val relatedBrowseId: String?,
    )

    fun extractVisitorData(rawJson: String): String? = runCatching {
        val root = tolerantJson.parseToJsonElement(rawJson).jsonObject
        root["responseContext"]?.asObjectOrNull()?.get("visitorData")?.asStringOrNull()
    }.getOrNull()

    fun parsePlayerResponse(
        rawJson: String,
        quality: AudioQualityPreference = AudioQualityPreference.HIGH,
        nowEpochMs: Long = System.currentTimeMillis(),
        requestHeaders: Map<String, String> = emptyMap(),
    ): Result<ParsedPlayerStream> {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }
            .getOrElse { return Result.failure(StreamingError.ParseError("JSON player tidak valid", it)) }

        val playability = root["playabilityStatus"]?.asObjectOrNull()
        val status = playability?.get("status")?.asStringOrNull().orEmpty().ifEmpty { "UNKNOWN" }
        val reason = playability?.get("reason")?.asStringOrNull()

        if (status != "OK") {
            val lowerReason = reason.orEmpty().lowercase()
            val error = when {
                status == "LOGIN_REQUIRED" && (
                    !InnerTubeAuthConfig.hasValidAuth() ||
                        lowerReason.contains("bot") ||
                        lowerReason.contains("confirm") ||
                        lowerReason.contains("konfirmasi") ||
                        lowerReason.contains("ボット") ||
                        lowerReason.contains("로봇") ||
                        lowerReason.contains("机器人") ||
                        lowerReason.contains("बॉट")
                    ) ->
                    StreamingError.BotCheck(reason ?: "Verifikasi bot YouTube")
                isGeoBlockedReason(lowerReason) ->
                    StreamingError.GeoBlocked(reason ?: "Konten dibatasi wilayah")
                status == "UNPLAYABLE" || status == "ERROR" ->
                    StreamingError.Unavailable(reason ?: "Stream tidak dapat diputar ($status)")
                else ->
                    StreamingError.Unavailable(reason ?: "Status playability: $status")
            }
            return Result.failure(error)
        }

        val videoDetails = root["videoDetails"]?.asObjectOrNull()
        val videoTitle = videoDetails?.get("title")?.asStringOrNull()
        val videoAuthor = videoDetails?.get("author")?.asStringOrNull()
        val videoLengthSec = videoDetails?.get("lengthSeconds")?.asStringOrNull()?.toLongOrNull()
            ?: videoDetails?.get("lengthSeconds")?.asLongOrNull()
            ?: 0L

        val streamingData = root["streamingData"]?.asObjectOrNull()
            ?: return Result.failure(StreamingError.Unavailable("streamingData tidak ditemukan"))
        val expiresSec = streamingData["expiresInSeconds"]?.asLongOrNull() ?: 18_000L
        val adaptiveFormats = streamingData["adaptiveFormats"]?.asArrayOrNull().orEmpty()

        val audioObjects = adaptiveFormats.mapNotNull { it.asObjectOrNull() }
            .filter { fmt -> fmt["mimeType"]?.asStringOrNull()?.startsWith("audio/") == true }

        data class AudioFormatCandidate(
            val url: String,
            val mime: String,
            val bitrate: Int,
            val itag: Int,
            val isOriginalAudioTrack: Boolean,
            val isDefaultAudioTrack: Boolean,
            val isAutoDubbed: Boolean,
        )

        val directCandidates = audioObjects.mapNotNull { fmt ->
            val url = fmt["url"]?.asStringOrNull()?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val mime = fmt["mimeType"]?.asStringOrNull()?.substringBefore(';').orEmpty().ifEmpty { "audio/mp4" }
            val bitrate = fmt["bitrate"]?.asIntOrNull() ?: 0
            val itag = fmt["itag"]?.asIntOrNull() ?: 0
            val xtags = fmt["xtags"]?.asStringOrNull().orEmpty()
            val audioTrackObj = fmt["audioTrack"]?.asObjectOrNull()
            val isDefaultTrack = audioTrackObj?.get("audioIsDefault")?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
            val displayName = audioTrackObj?.get("displayName")?.asStringOrNull().orEmpty()
            val isOriginal = xtags.contains("acont=original", ignoreCase = true) ||
                displayName.contains("original", ignoreCase = true)
            val isAutoDubbed = xtags.contains("acont=dubbed-auto", ignoreCase = true) ||
                displayName.contains("auto-dubbed", ignoreCase = true)
            AudioFormatCandidate(
                url = url,
                mime = mime,
                bitrate = bitrate,
                itag = itag,
                isOriginalAudioTrack = isOriginal,
                isDefaultAudioTrack = isDefaultTrack,
                isAutoDubbed = isAutoDubbed,
            )
        }

        if (directCandidates.isEmpty()) {
            val hasCipher = audioObjects.any { it["signatureCipher"] != null || it["cipher"] != null }
            return Result.success(
                ParsedPlayerStream(
                    stream = null,
                    playabilityStatus = status,
                    reason = reason,
                    hasCipheredAudioOnly = hasCipher,
                    videoTitle = videoTitle,
                    videoAuthor = videoAuthor,
                    videoLengthSeconds = videoLengthSec,
                ),
            )
        }

        val targetMaxBps = when (quality) {
            AudioQualityPreference.LOW -> 80_000
            AudioQualityPreference.MEDIUM -> 140_000
            AudioQualityPreference.HIGH -> Int.MAX_VALUE
        }

        val antiAutoDub = InnerTubeAuthConfig.antiAutoDubEnabled
        val picked = directCandidates
            .filter { it.bitrate <= targetMaxBps }
            .maxByOrNull { cand ->
                scoreFormat(
                    mime = cand.mime,
                    bitrate = cand.bitrate,
                    itag = cand.itag,
                    isOriginal = cand.isOriginalAudioTrack,
                    isDefaultTrack = cand.isDefaultAudioTrack,
                    isAutoDubbed = cand.isAutoDubbed,
                    antiAutoDub = antiAutoDub,
                )
            }
            ?: directCandidates.minByOrNull { it.bitrate }
            ?: return Result.failure(StreamingError.Unavailable("Tidak ada format audio"))

        return Result.success(
            ParsedPlayerStream(
                stream = ResolvedStream(
                    url = picked.url,
                    mimeType = picked.mime,
                    bitrateKbps = picked.bitrate / 1000,
                    expiresAtEpochMs = nowEpochMs + (expiresSec * 1_000L),
                    headers = requestHeaders,
                ),
                playabilityStatus = status,
                reason = reason,
                hasCipheredAudioOnly = false,
                videoTitle = videoTitle,
                videoAuthor = videoAuthor,
                videoLengthSeconds = videoLengthSec,
            ),
        )
    }

    fun parseSearchTracks(rawJson: String, limit: Int = 20): Result<List<Track>> {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }
            .getOrElse { return Result.failure(StreamingError.ParseError("JSON pencarian tidak valid", it)) }

        val collected = mutableListOf<Track>()
        collectTrackItems(root, collected, limit)
        return Result.success(collected.distinctBy { it.id }.take(limit))
    }

    fun parseSearchArtists(rawJson: String, limit: Int = 24): Result<List<Artist>> {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }
            .getOrElse { return Result.failure(StreamingError.ParseError("JSON artis tidak valid", it)) }

        val artists = mutableListOf<Artist>()
        collectArtistItems(root, artists, limit)
        return Result.success(artists.distinctBy { it.id }.take(limit))
    }

    /**
     * Parser respons endpoint resmi YouTube Music `POST /youtubei/v1/music/get_search_suggestions`.
     * Mengembalikan kueri musik paling benar & paling sering dicari langsung dari ranking YTM.
     */
    fun parseSearchSuggestions(rawJson: String, limit: Int = 6): List<String> {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return emptyList()
        val out = LinkedHashSet<String>()
        fun walk(node: JsonElement) {
            if (out.size >= limit * 2) return
            when (node) {
                is JsonObject -> {
                    node["searchSuggestionRenderer"]?.asObjectOrNull()?.let { renderer ->
                        val text = renderer["navigationEndpoint"]?.asObjectOrNull()
                            ?.get("searchEndpoint")?.asObjectOrNull()
                            ?.get("query")?.asStringOrNull()
                            ?: renderer["suggestion"]?.let { extractRunsText(it) }
                        text?.trim()?.takeIf { it.length >= 2 }?.let { out.add(it) }
                    }
                    for (v in node.values) {
                        if (out.size >= limit * 2) break
                        walk(v)
                    }
                }
                is JsonArray -> {
                    for (item in node) {
                        if (out.size >= limit * 2) break
                        walk(item)
                    }
                }
                else -> Unit
            }
        }
        walk(root)
        return out.take(limit).toList()
    }

    /**
     * Parser respons endpoint InnerTube `POST /youtubei/v1/next` (Radio / Up Next / Automix).
     * Clean-room dan toleran (nol !!): mendukung halaman awal `playlistPanelRenderer`
     * maupun lanjutan `continuationContents.playlistPanelContinuation`.
     */
    fun parseNextResponse(rawJson: String): Result<ParsedNextPage> {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }
            .getOrElse { return Result.failure(StreamingError.ParseError("JSON next/radio tidak valid", it)) }

        val tabs = root["contents"]?.asObjectOrNull()
            ?.get("singleColumnMusicWatchNextResultsRenderer")?.asObjectOrNull()
            ?.get("tabbedRenderer")?.asObjectOrNull()
            ?.get("watchNextTabbedResultsRenderer")?.asObjectOrNull()
            ?.get("tabs")?.asArrayOrNull()

        val panel = root["continuationContents"]?.asObjectOrNull()
            ?.get("playlistPanelContinuation")?.asObjectOrNull()
            ?: tabs?.getOrNull(0)?.asObjectOrNull()
                ?.get("tabRenderer")?.asObjectOrNull()
                ?.get("content")?.asObjectOrNull()
                ?.get("musicQueueRenderer")?.asObjectOrNull()
                ?.get("content")?.asObjectOrNull()
                ?.get("playlistPanelRenderer")?.asObjectOrNull()

        val relatedBrowseId = tabs?.getOrNull(2)?.asObjectOrNull()
            ?.get("tabRenderer")?.asObjectOrNull()
            ?.get("endpoint")?.asObjectOrNull()
            ?.get("browseEndpoint")?.asObjectOrNull()
            ?.get("browseId")?.asStringOrNull()

        val contents = panel?.get("contents")?.asArrayOrNull().orEmpty()
        val tracks = mutableListOf<Track>()
        var automixPlaylistId: String? = null

        for (entry in contents) {
            val obj = entry.asObjectOrNull() ?: continue
            obj["playlistPanelVideoRenderer"]?.asObjectOrNull()?.let { videoRenderer ->
                parsePlaylistPanelVideoRenderer(videoRenderer)?.let { tracks.add(it) }
            }
            if (automixPlaylistId == null) {
                automixPlaylistId = obj["automixPreviewVideoRenderer"]?.asObjectOrNull()
                    ?.get("content")?.asObjectOrNull()
                    ?.get("automixPlaylistVideoRenderer")?.asObjectOrNull()
                    ?.get("navigationEndpoint")?.asObjectOrNull()
                    ?.get("watchPlaylistEndpoint")?.asObjectOrNull()
                    ?.get("playlistId")?.asStringOrNull()
            }
        }

        val continuations = panel?.get("continuations")?.asArrayOrNull().orEmpty()
        val nextToken = continuations.firstNotNullOfOrNull { item ->
            val obj = item.asObjectOrNull() ?: return@firstNotNullOfOrNull null
            obj["nextRadioContinuationData"]?.asObjectOrNull()?.get("continuation")?.asStringOrNull()
                ?: obj["nextContinuationData"]?.asObjectOrNull()?.get("continuation")?.asStringOrNull()
                ?: obj["automixContinuationData"]?.asObjectOrNull()?.get("continuation")?.asStringOrNull()
        }

        return Result.success(
            ParsedNextPage(
                tracks = tracks.distinctBy { it.id },
                continuationToken = nextToken,
                automixPlaylistId = automixPlaylistId,
                relatedBrowseId = relatedBrowseId,
            ),
        )
    }

    private fun parsePlaylistPanelVideoRenderer(renderer: JsonObject): Track? {
        val videoId = renderer["videoId"]?.asStringOrNull()
            ?: renderer["navigationEndpoint"]?.asObjectOrNull()
                ?.get("watchEndpoint")?.asObjectOrNull()
                ?.get("videoId")?.asStringOrNull()
            ?: return null
        if (!InnerTubeProvider.isLikelyYouTubeVideoId(videoId)) return null

        val title = renderer["title"]?.let { extractRunsText(it) }?.takeIf { it.isNotBlank() }
            ?: return null

        val byline = (renderer["longBylineText"] ?: renderer["shortBylineText"])?.let { extractRunsList(it) }.orEmpty()
        val bylineRuns = byline.filter { it.trim() != "•" && it.isNotBlank() }
        if (isPodcastEpisode(bylineRuns)) return null

        val artist = bylineRuns.firstOrNull {
            !isDurationToken(it) && !isNonArtistLabelToken(it)
        } ?: "Artis Tidak Diketahui"

        // "Artis A & Artis B • Album • 2024": artisnya bisa beberapa potong, albumnya selalu sesudah titik pertama.
        val album = byline.dropWhile { it.trim() != "•" }.drop(1).takeWhile { it.trim() != "•" }.joinToString("").trim().takeIf {
            !isDurationToken(it) &&
                !it.matches(Regex("""^\d{4}$""")) &&
                !isNonArtistLabelToken(it)
        }

        val durationText = renderer["lengthText"]?.let { extractRunsText(it) }
        val durationMs = durationText?.takeIf { isDurationToken(it) }?.let { parseDurationTokenMs(it) } ?: 0L

        val thumbs = renderer["thumbnail"]?.asObjectOrNull()?.get("thumbnails")?.asArrayOrNull()
        val thumbUrl = upscaleArtworkUrl(thumbs?.lastOrNull()?.asObjectOrNull()?.get("url")?.asStringOrNull())
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return Track(
            id = videoId,
            title = title,
            artistName = artist,
            albumTitle = album,
            durationMs = durationMs,
            artworkUrl = thumbUrl,
            sourceType = AudioSourceType.STREAMING,
        )
    }

    private val EPISODE_LABELS = setOf("episode", "エピソード", "에피소드", "分集", "एपिसोड")

    /** "Episode • 5 hari lalu • Nama Siniar". Baris lagu oleh artis bernama "Episode" punya durasi, siniar tidak. */
    private fun isPodcastEpisode(runs: List<String>): Boolean =
        runs.firstOrNull()?.trim()?.lowercase() in EPISODE_LABELS && runs.none(::isDurationToken)

    internal fun isNonArtistLabelToken(token: String): Boolean {
        val t = token.trim()
        if (t.isEmpty()) return true
        if (t.equals("Song", true) || t.equals("Lagu", true) || t.equals("Video", true) ||
            t.equals("Music Video", true) || t.equals("Audio", true) || t.equals("Track", true) ||
            t == "曲" || t == "動画" || t == "ミュージック ビデオ" ||
            t == "노래" || t == "동영상" || t == "뮤직비디오" ||
            t == "歌曲" || t == "视频" || t == "影片" || t == "音乐视频" ||
            t == "गाना" || t == "वीडियो"
        ) {
            return true
        }
        val lower = t.lowercase()
        return lower.contains("views") ||
            lower.contains("ditonton") ||
            lower.contains("plays") ||
            lower.contains("kali diputar") ||
            t.contains("回視聴") ||
            t.contains("回再生") ||
            t.contains("조회수") ||
            (t.contains("회") && t.any { it.isDigit() }) ||
            t.contains("次观看") ||
            t.contains("次觀看") ||
            t.contains("次播放") ||
            t.contains("बार देखा गया")
    }

    internal fun isAlbumTypeToken(token: String): Boolean {
        val t = token.trim()
        return t.equals("Album", true) ||
            t.equals("EP", true) ||
            t.equals("Single", true) ||
            t == "アルバム" || t == "シングル" ||
            t == "앨범" || t == "싱글" ||
            t == "专辑" || t == "專輯" || t == "单曲" || t == "單曲" ||
            t == "एल्बम" || t == "सिंगल"
    }

    internal fun isPlaylistLabelToken(token: String): Boolean {
        val t = token.trim()
        return t.equals("Playlist", true) ||
            t == "プレイリスト" ||
            t == "재생목록" ||
            t == "播放列表" ||
            t == "播放清單" ||
            t == "प्लेलिस्ट"
    }

    internal fun isGeoBlockedReason(lowerReason: String): Boolean {
        if (lowerReason.isBlank()) return false
        return lowerReason.contains("country") ||
            lowerReason.contains("region") ||
            lowerReason.contains("geo") ||
            lowerReason.contains("negara") ||
            lowerReason.contains("wilayah") ||
            lowerReason.contains("お住まいの国") ||
            lowerReason.contains("국가") ||
            lowerReason.contains("国家") ||
            lowerReason.contains("地区") ||
            lowerReason.contains("地區") ||
            lowerReason.contains("देश")
    }

    internal fun upscaleArtworkUrl(rawUrl: String?): String? {
        val url = rawUrl?.trim()?.takeIf { it.startsWith("http") } ?: return null
        if (!url.contains("googleusercontent.com") && !url.contains("ggpht.com")) {
            return url
        }
        return when {
            googleSizeRegex.containsMatchIn(url) -> googleSizeRegex.replace(url, "=w544-h544-p-l90-rj")
            googleSquareRegex.containsMatchIn(url) -> googleSquareRegex.replace(url, "=s544-c-k-c0x00ffffff-no-rj")
            else -> url
        }
    }

    fun scoreFormat(
        mime: String,
        bitrate: Int,
        itag: Int = 0,
        isOriginal: Boolean = false,
        isDefaultTrack: Boolean = false,
        isAutoDubbed: Boolean = false,
        antiAutoDub: Boolean = true,
    ): Long {
        // v5.1.0:
        // 1) YouTube Premium 256 kbps twin priority: itag 141 (256k AAC-LC MP4) > itag 774 (256k Opus).
        // 2) Standar: prioritaskan audio/mp4 (AAC-LC / itag 140) di atas webm/opus (bebas bug c2.android.opus Android 16).
        // 3) Anti-AutoDub (`xtags`): penalti berat untuk `acont=dubbed-auto` & bonus untuk `acont=original`.
        val premiumBonus = when (itag) {
            141 -> 120_000L
            774 -> 105_000L
            else -> 0L
        }
        val codecBonus = when {
            mime.contains("mp4", ignoreCase = true) && bitrate >= 90_000 -> 55_000L
            mime.contains("mp4", ignoreCase = true) -> 25_000L
            mime.contains("webm", ignoreCase = true) || mime.contains("opus", ignoreCase = true) -> 5_000L
            else -> 0L
        }
        val dubScore = if (antiAutoDub) {
            when {
                isAutoDubbed -> -500_000L
                isOriginal -> 90_000L
                isDefaultTrack -> 30_000L
                else -> 0L
            }
        } else {
            0L
        }
        return bitrate.toLong() + premiumBonus + codecBonus + dubScore
    }

    private fun collectTrackItems(node: JsonElement, out: MutableList<Track>, limit: Int) {
        if (out.size >= limit) return
        when (node) {
            is JsonObject -> {
                node["musicCardShelfRenderer"]?.asObjectOrNull()?.let { renderer ->
                    parseCardShelfTrackRenderer(renderer)?.let { out.add(it) }
                }
                node["musicResponsiveListItemRenderer"]?.asObjectOrNull()?.let { renderer ->
                    parseTrackRenderer(renderer)?.let { out.add(it) }
                }
                node["musicTwoRowItemRenderer"]?.asObjectOrNull()?.let { renderer ->
                    parseTwoRowTrackRenderer(renderer)?.let { out.add(it) }
                }
                for (value in node.values) {
                    if (out.size >= limit) break
                    collectTrackItems(value, out, limit)
                }
            }
            is JsonArray -> {
                for (item in node) {
                    if (out.size >= limit) break
                    collectTrackItems(item, out, limit)
                }
            }
            else -> Unit
        }
    }

    private fun parseCardShelfTrackRenderer(renderer: JsonObject): Track? {
        val videoId = renderer["onTap"]?.asObjectOrNull()
            ?.get("watchEndpoint")?.asObjectOrNull()
            ?.get("videoId")?.asStringOrNull()
            ?: renderer["title"]?.asObjectOrNull()
                ?.get("runs")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()
                ?.get("navigationEndpoint")?.asObjectOrNull()
                ?.get("watchEndpoint")?.asObjectOrNull()
                ?.get("videoId")?.asStringOrNull()
            ?: return null
        if (!InnerTubeProvider.isLikelyYouTubeVideoId(videoId)) return null

        val title = renderer["title"]?.let { extractRunsText(it) }?.takeIf { it.isNotBlank() }
            ?: return null
        val subtitleRuns = renderer["subtitle"]?.let { extractRunsList(it) }.orEmpty()
            .filter { it != " • " && it != "•" && it.isNotBlank() }
        if (isPodcastEpisode(subtitleRuns)) return null
        val artist = subtitleRuns.firstOrNull {
            !isDurationToken(it) && !isNonArtistLabelToken(it)
        } ?: "Artis Tidak Diketahui"
        val durationToken = subtitleRuns.lastOrNull { isDurationToken(it) }
        val durationMs = durationToken?.let { parseDurationTokenMs(it) } ?: 0L
        val thumbnailUrl = upscaleArtworkUrl(extractBestThumbnail(renderer))
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return Track(
            id = videoId,
            title = title,
            artistName = artist,
            durationMs = durationMs,
            artworkUrl = thumbnailUrl,
            sourceType = AudioSourceType.STREAMING,
        )
    }

    private fun parseTrackRenderer(renderer: JsonObject): Track? {
        val videoId = renderer["playlistItemData"]?.asObjectOrNull()?.get("videoId")?.asStringOrNull()
            ?: findNestedString(renderer, "videoId")
            ?: return null
        if (!InnerTubeProvider.isLikelyYouTubeVideoId(videoId)) return null

        val flexColumns = renderer["flexColumns"]?.asArrayOrNull().orEmpty()
        val title = flexColumns.getOrNull(0)?.let { extractRunsText(it) }?.takeIf { it.isNotBlank() }
            ?: return null
        val subtitleRuns = flexColumns.getOrNull(1)?.let { extractRunsList(it) }.orEmpty()
            .filter { it != " • " && it != "•" && it.isNotBlank() }
        if (isPodcastEpisode(subtitleRuns)) return null

        val artist = subtitleRuns.firstOrNull {
            !isDurationToken(it) && !isNonArtistLabelToken(it)
        } ?: "Artis Tidak Diketahui"
        val durationToken = subtitleRuns.lastOrNull { isDurationToken(it) }
        val durationMs = durationToken?.let { parseDurationTokenMs(it) } ?: 0L
        val thumbnailUrl = upscaleArtworkUrl(extractBestThumbnail(renderer))
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return Track(
            id = videoId,
            title = title,
            artistName = artist,
            durationMs = durationMs,
            artworkUrl = thumbnailUrl,
            sourceType = AudioSourceType.STREAMING,
        )
    }

    private fun parseTwoRowTrackRenderer(renderer: JsonObject): Track? {
        val videoId = renderer["navigationEndpoint"]?.asObjectOrNull()
            ?.get("watchEndpoint")?.asObjectOrNull()
            ?.get("videoId")?.asStringOrNull()
            ?: return null
        if (!InnerTubeProvider.isLikelyYouTubeVideoId(videoId)) return null

        val title = renderer["title"]?.let { extractRunsText(it) }?.takeIf { it.isNotBlank() }
            ?: return null
        val subtitleRuns = renderer["subtitle"]?.let { extractRunsList(it) }.orEmpty()
            .filter { it != " • " && it != "•" && it.isNotBlank() }
        if (isPodcastEpisode(subtitleRuns)) return null
        val artist = subtitleRuns.firstOrNull {
            !isDurationToken(it) && !isNonArtistLabelToken(it)
        } ?: "Artis Tidak Diketahui"
        val thumbnailUrl = upscaleArtworkUrl(extractBestThumbnail(renderer))
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return Track(
            id = videoId,
            title = title,
            artistName = artist,
            artworkUrl = thumbnailUrl,
            sourceType = AudioSourceType.STREAMING,
        )
    }

    private fun collectArtistItems(node: JsonElement, out: MutableList<Artist>, limit: Int) {
        if (out.size >= limit) return
        when (node) {
            is JsonObject -> {
                node["musicResponsiveListItemRenderer"]?.asObjectOrNull()?.let { renderer ->
                    val browseId = renderer["navigationEndpoint"]?.asObjectOrNull()
                        ?.get("browseEndpoint")?.asObjectOrNull()
                        ?.get("browseId")?.asStringOrNull()
                    if (browseId != null && browseId.startsWith("UC")) {
                        val name = renderer["flexColumns"]?.asArrayOrNull()
                            ?.getOrNull(0)?.let { extractRunsText(it) }
                            ?.takeIf { it.isNotBlank() }
                        val thumb = upscaleArtworkUrl(extractBestThumbnail(renderer))
                        if (name != null) {
                            out.add(
                                Artist(
                                    id = browseId,
                                    name = name,
                                    artworkUrl = thumb,
                                    sourceType = AudioSourceType.STREAMING,
                                ),
                            )
                        }
                    }
                }
                node["musicTwoRowItemRenderer"]?.asObjectOrNull()?.let { renderer ->
                    val browseId = renderer["navigationEndpoint"]?.asObjectOrNull()
                        ?.get("browseEndpoint")?.asObjectOrNull()
                        ?.get("browseId")?.asStringOrNull()
                    if (browseId != null && browseId.startsWith("UC")) {
                        val name = renderer["title"]?.let { extractRunsText(it) }?.takeIf { it.isNotBlank() }
                        val thumb = upscaleArtworkUrl(extractBestThumbnail(renderer))
                        if (name != null) {
                            out.add(
                                Artist(
                                    id = browseId,
                                    name = name,
                                    artworkUrl = thumb,
                                    sourceType = AudioSourceType.STREAMING,
                                ),
                            )
                        }
                    }
                }
                for (value in node.values) {
                    if (out.size >= limit) break
                    collectArtistItems(value, out, limit)
                }
            }
            is JsonArray -> {
                for (item in node) {
                    if (out.size >= limit) break
                    collectArtistItems(item, out, limit)
                }
            }
            else -> Unit
        }
    }

    private fun extractRunsText(element: JsonElement): String =
        extractRunsList(element).joinToString("").trim()

    fun parseLyricsBrowseIdFromNext(rawJson: String): String? {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val tabs = root["contents"]?.asObjectOrNull()
            ?.get("singleColumnMusicWatchNextResultsRenderer")?.asObjectOrNull()
            ?.get("tabbedRenderer")?.asObjectOrNull()
            ?.get("watchNextTabbedResultsRenderer")?.asObjectOrNull()
            ?.get("tabs")?.asArrayOrNull()
            .orEmpty()
        return tabs.firstNotNullOfOrNull { item ->
            val tab = item.asObjectOrNull()?.get("tabRenderer")?.asObjectOrNull() ?: return@firstNotNullOfOrNull null
            val browseId = tab["endpoint"]?.asObjectOrNull()
                ?.get("browseEndpoint")?.asObjectOrNull()
                ?.get("browseId")?.asStringOrNull()
                ?.takeIf { it.startsWith("MPLY", ignoreCase = true) }
            browseId
        }
    }

    fun parseLyricsFromBrowse(rawJson: String): String? {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        fun walkDesc(node: JsonElement): String? = when (node) {
            is JsonObject -> {
                node["musicDescriptionShelfRenderer"]?.asObjectOrNull()?.let { shelf ->
                    val desc = shelf["description"]?.let { extractRunsText(it) }?.trim()
                    if (!desc.isNullOrBlank()) return desc
                }
                node.values.firstNotNullOfOrNull(::walkDesc)
            }
            is JsonArray -> node.firstNotNullOfOrNull(::walkDesc)
            else -> null
        }
        return walkDesc(root)
    }

    /**
     * Mupa v3.6.0: Parse hasil pencarian Album / EP / Single YouTube Music (browseId MPREb_...).
     */
    fun parseSearchAlbums(rawJson: String, limit: Int = 18): Result<List<RemoteAlbumItem>> {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }
            .getOrElse { return Result.failure(StreamingError.ParseError("JSON album InnerTube tidak valid", it)) }
        val out = mutableListOf<RemoteAlbumItem>()
        fun walk(node: JsonElement) {
            if (out.size >= limit) return
            when (node) {
                is JsonObject -> {
                    node["musicResponsiveListItemRenderer"]?.asObjectOrNull()?.let { r ->
                        parseAlbumListRenderer(r)?.let { out.add(it) }
                    }
                    node["musicTwoRowItemRenderer"]?.asObjectOrNull()?.let { r ->
                        parseAlbumTwoRowRenderer(r)?.let { out.add(it) }
                    }
                    for (v in node.values) {
                        if (out.size >= limit) break
                        walk(v)
                    }
                }
                is JsonArray -> {
                    for (v in node) {
                        if (out.size >= limit) break
                        walk(v)
                    }
                }
                else -> Unit
            }
        }
        walk(root)
        return Result.success(out.distinctBy { it.id }.take(limit))
    }

    private fun parseAlbumListRenderer(renderer: JsonObject): RemoteAlbumItem? {
        val browseId = renderer["navigationEndpoint"]?.asObjectOrNull()
            ?.get("browseEndpoint")?.asObjectOrNull()
            ?.get("browseId")?.asStringOrNull()
            ?: return null
        if (!browseId.startsWith("MPREb_") && !browseId.startsWith("OLAK5uy_")) return null

        val cols = renderer["flexColumns"]?.asArrayOrNull().orEmpty()
        val title = cols.getOrNull(0)?.asObjectOrNull()
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjectOrNull()
            ?.get("text")?.let { extractRunsText(it) }?.trim()
            ?.takeIf { it.isNotBlank() } ?: return null

        val subRuns = cols.getOrNull(1)?.asObjectOrNull()
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjectOrNull()
            ?.get("text")?.let { extractRunsList(it) }.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "•" && it != "·" }

        val typeToken = subRuns.firstOrNull { isAlbumTypeToken(it) } ?: "Album"
        val yearToken = subRuns.firstOrNull { Regex("""^\d{4}$""").matches(it) }
        val artist = subRuns.firstOrNull {
            !isAlbumTypeToken(it) && !isNonArtistLabelToken(it) && !Regex("""^\d{4}$""").matches(it)
        } ?: "Artis Tidak Diketahui"

        val art = upscaleArtworkUrl(extractBestThumbnail(renderer))
        return RemoteAlbumItem(
            id = "yt_album_$browseId",
            title = title,
            artistName = artist,
            artworkUrl = art,
            releaseType = typeToken,
            releaseYear = yearToken,
        )
    }

    private fun parseAlbumTwoRowRenderer(renderer: JsonObject): RemoteAlbumItem? {
        val browseId = renderer["navigationEndpoint"]?.asObjectOrNull()
            ?.get("browseEndpoint")?.asObjectOrNull()
            ?.get("browseId")?.asStringOrNull()
            ?: return null
        if (!browseId.startsWith("MPREb_") && !browseId.startsWith("OLAK5uy_")) return null

        val title = renderer["title"]?.let { extractRunsText(it) }?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val subRuns = renderer["subtitle"]?.let { extractRunsList(it) }.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "•" && it != "·" }
        val typeToken = subRuns.firstOrNull { isAlbumTypeToken(it) } ?: "Album"
        val yearToken = subRuns.firstOrNull { Regex("""^\d{4}$""").matches(it) }
        val artist = subRuns.firstOrNull {
            !isAlbumTypeToken(it) && !isNonArtistLabelToken(it) && !Regex("""^\d{4}$""").matches(it)
        } ?: "Artis Tidak Diketahui"
        val art = upscaleArtworkUrl(extractBestThumbnail(renderer))
        return RemoteAlbumItem(
            id = "yt_album_$browseId",
            title = title,
            artistName = artist,
            artworkUrl = art,
            releaseType = typeToken,
            releaseYear = yearToken,
        )
    }

    /**
     * Mupa v3.6.0: Parse hasil pencarian Playlist Publik Komunitas YouTube Music (browseId VL...).
     */
    fun parseSearchPlaylists(rawJson: String, limit: Int = 14): Result<List<RemotePublicPlaylistItem>> {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }
            .getOrElse { return Result.failure(StreamingError.ParseError("JSON playlist InnerTube tidak valid", it)) }
        val out = mutableListOf<RemotePublicPlaylistItem>()
        fun walk(node: JsonElement) {
            if (out.size >= limit) return
            when (node) {
                is JsonObject -> {
                    node["musicResponsiveListItemRenderer"]?.asObjectOrNull()?.let { r ->
                        val browseId = r["navigationEndpoint"]?.asObjectOrNull()
                            ?.get("browseEndpoint")?.asObjectOrNull()
                            ?.get("browseId")?.asStringOrNull()
                        if (browseId != null && (browseId.startsWith("VL") || browseId.startsWith("PL"))) {
                            val cols = r["flexColumns"]?.asArrayOrNull().orEmpty()
                            val title = cols.getOrNull(0)?.asObjectOrNull()
                                ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjectOrNull()
                                ?.get("text")?.let { extractRunsText(it) }?.trim()
                            val subRuns = cols.getOrNull(1)?.asObjectOrNull()
                                ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjectOrNull()
                                ?.get("text")?.let { extractRunsList(it) }.orEmpty()
                                .map { it.trim() }
                                .filter { it.isNotEmpty() && it != "•" && it != "·" && !isPlaylistLabelToken(it) }
                            val creator = subRuns.firstOrNull { !isNonArtistLabelToken(it) && !it.contains("lagu", true) && !it.contains("songs", true) }
                                ?: "Komunitas"
                            val countHint = subRuns.firstNotNullOfOrNull { s ->
                                Regex("""(\d+)\s*(?:songs|tracks|lagu)""", RegexOption.IGNORE_CASE).find(s)?.groupValues?.get(1)?.toIntOrNull()
                            } ?: 0
                            if (!title.isNullOrBlank()) {
                                val normalizedBrowse = if (browseId.startsWith("VL")) browseId else "VL$browseId"
                                out.add(
                                    RemotePublicPlaylistItem(
                                        id = "yt_pl_$normalizedBrowse",
                                        title = title,
                                        creatorName = creator,
                                        artworkUrl = upscaleArtworkUrl(extractBestThumbnail(r)),
                                        trackCount = countHint,
                                        providerId = "innertube",
                                    ),
                                )
                            }
                        }
                    }
                    for (v in node.values) {
                        if (out.size >= limit) break
                        walk(v)
                    }
                }
                is JsonArray -> {
                    for (v in node) {
                        if (out.size >= limit) break
                        walk(v)
                    }
                }
                else -> Unit
            }
        }
        walk(root)
        return Result.success(out.distinctBy { it.id }.take(limit))
    }

    /**
     * Ekstrak header artwork & artist fallback dari halaman /browse Album/EP YouTube Music.
     */
    fun parseBrowseAlbumTracks(
        rawJson: String,
        fallbackTitle: String,
        fallbackArtworkUrl: String?,
        limit: Int = 50,
    ): Result<List<Track>> {
        val base = parseSearchTracks(rawJson, limit).getOrElse { return Result.failure(it) }
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
        val headerArt = root?.let { r ->
            var found: String? = null
            fun findHeaderThumb(el: JsonElement) {
                if (found != null) return
                when (el) {
                    is JsonObject -> {
                        val header = el["musicResponsiveHeaderRenderer"]?.asObjectOrNull()
                            ?: el["musicDetailHeaderRenderer"]?.asObjectOrNull()
                        if (header != null) {
                            found = upscaleArtworkUrl(extractBestThumbnail(header))
                            return
                        }
                        el.values.forEach(::findHeaderThumb)
                    }
                    is JsonArray -> el.forEach(::findHeaderThumb)
                    else -> Unit
                }
            }
            findHeaderThumb(r)
            found
        } ?: fallbackArtworkUrl

        val enriched = base.map { t ->
            t.copy(
                albumTitle = t.albumTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle.takeIf { it.isNotBlank() },
                artworkUrl = t.artworkUrl?.takeIf { it.isNotBlank() && !it.contains("hqdefault") } ?: headerArt ?: t.artworkUrl,
            )
        }
        return Result.success(enriched)
    }

    private fun extractRunsList(element: JsonElement): List<String> {
        val runs = mutableListOf<String>()
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> {
                    val text = e["text"]?.asStringOrNull()
                    if (text != null) runs.add(text)
                    e.values.forEach(::walk)
                }
                is JsonArray -> e.forEach(::walk)
                else -> Unit
            }
        }
        walk(element)
        return runs
    }

    /**
     * Parser respons `/youtubei/v1/browse` untuk halaman artis YouTube Music
     * (`musicImmersiveHeaderRenderer` / `musicVisualHeaderRenderer`):
     * pendengar bulanan, jumlah subscriber, biografi resmi, & banner widescreen HD.
     */
    fun parseArtistBrowseOverview(rawJson: String): com.xeno.mupa.streaming.api.ArtistOverviewStats? {
        val root = runCatching { tolerantJson.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val header = root["header"]?.asObjectOrNull() ?: return null
        val renderer = header["musicImmersiveHeaderRenderer"]?.asObjectOrNull()
            ?: header["musicVisualHeaderRenderer"]?.asObjectOrNull()
            ?: return null

        var monthly = renderer["monthlyListenerCount"]?.let { extractRunsText(it) }?.trim()?.takeIf { it.isNotBlank() }
        val subRenderer = renderer["subscriptionButton"]?.asObjectOrNull()
            ?.get("subscribeButtonRenderer")?.asObjectOrNull()
        var subscribers = (
            subRenderer?.get("longSubscriberCountText")?.let { extractRunsText(it) }
                ?: subRenderer?.get("subscriberCountText")?.let { extractRunsText(it) }
                ?: subRenderer?.get("shortSubscriberCountText")?.let { extractRunsText(it) }
            )?.trim()?.takeIf { it.isNotBlank() }

        if (monthly == null || subscribers == null) {
            val fallbackSources = listOfNotNull(
                renderer["subtitle"]?.let { extractRunsText(it) },
                renderer["straplineTextOne"]?.let { extractRunsText(it) },
            )
            for (source in fallbackSources) {
                val segments = source.split(Regex("""\s*[•·|]\s*"""))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                for (segment in segments) {
                    if (!segment.any(Char::isDigit)) continue
                    val lower = segment.lowercase()
                    if (monthly == null && (
                            lower.contains("monthly") ||
                                lower.contains("listener") ||
                                lower.contains("pendengar") ||
                                segment.contains("听众")
                            )
                    ) {
                        monthly = segment
                    } else if (subscribers == null && (
                            lower.contains("subscriber") ||
                                lower.contains("pelanggan") ||
                                segment.contains("订阅")
                            )
                    ) {
                        subscribers = segment
                    }
                }
            }
        }
        val bio = renderer["description"]?.let { extractRunsText(it) }?.trim()?.takeIf { it.isNotBlank() }
        val banner = upscaleBannerUrl(extractBestThumbnail(renderer))

        if (monthly == null && subscribers == null && bio == null && banner == null) return null
        return com.xeno.mupa.streaming.api.ArtistOverviewStats(
            monthlyListenersText = monthly,
            subscriberCountText = subscribers,
            biography = bio,
            bannerUrl = banner,
        )
    }

    private fun upscaleBannerUrl(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return raw.replace(Regex("""=w\d+-h\d+[^&\s]*"""), "=w1200-h675-p-l90-rj")
    }

    private fun extractBestThumbnail(renderer: JsonObject): String? {
        val thumbHolder = renderer["thumbnail"]?.asObjectOrNull()
            ?: renderer["thumbnailRenderer"]?.asObjectOrNull()
            ?: return null
        val thumbs = thumbHolder["musicThumbnailRenderer"]?.asObjectOrNull()
            ?.get("thumbnail")?.asObjectOrNull()
            ?.get("thumbnails")?.asArrayOrNull()
            ?: return null
        return thumbs.lastOrNull()?.asObjectOrNull()?.get("url")?.asStringOrNull()
    }

    private fun findNestedString(node: JsonElement, key: String): String? = when (node) {
        is JsonObject -> node[key]?.asStringOrNull()
            ?: node.values.firstNotNullOfOrNull { findNestedString(it, key) }
        is JsonArray -> node.firstNotNullOfOrNull { findNestedString(it, key) }
        else -> null
    }

    // v4.1.0: Dukung format durasi titik dua ("4:19") DAN titik lokal Indonesia ("4.19" saat hl="id")!
    private fun isDurationToken(token: String): Boolean =
        Regex("""^\d{1,2}[:.]\d{2}([:.]\d{2})?$""").matches(token.trim())

    internal fun parseDurationTokenMs(token: String): Long {
        val parts = token.trim().split(':', '.').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1_000L
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1_000L
            else -> 0L
        }
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonElement.asStringOrNull(): String? = runCatching { this.jsonPrimitive.contentOrNull }.getOrNull()
    private fun JsonElement.asIntOrNull(): Int? = runCatching { this.jsonPrimitive.intOrNull }.getOrNull()
    private fun JsonElement.asLongOrNull(): Long? = runCatching { this.jsonPrimitive.longOrNull }.getOrNull()
}
