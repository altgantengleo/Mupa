package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.providers.DeezerCatalogProvider

internal val ALT_QUERY_HINTS = listOf(
    "phonk", "montagem", "krushfunk", "hardtekk", "hardstyle", "automotivo",
    "funk", "slowed", "sped", "speed", "remix", "dj",
    "reverb", "nightcore", "bass", "live", "cover", "acoustic",
    "karaoke", "instrumental", "edit", "mashup", "koplo",
    "parody", "lofi", "lo-fi", "piano", "guitar", "version", "movie ver",
)
internal val UNOFFICIAL_BOOTLEG_KEYWORDS = listOf(
    "karaoke", "tribute", "type beat", "ringtone", "8d audio",
    "originally performed by", "made famous by", "in the style of",
    "lullaby", "lullaby rendition", "piano tribute", "cover version",
    "spinning cat", "parody", "music box", "8-bit", "8bit",
    "kalimba", "piano version", "guitar version", "lofi version",
    "chipmunk", "tiktok version", "sped up", "slowed down",
)

internal fun artistMatchScore(artistName: String, normQuery: String): Int {
    if (normQuery.isBlank()) return 0
    val normArtist = SmartQueueFilter.normalizeArtist(artistName)
    val compactArtist = normArtist.replace(" ", "")
    val compactQuery = normQuery.replace(" ", "")
    return when {
        normArtist == normQuery || (compactQuery.length >= 3 && compactArtist == compactQuery) -> 120
        normArtist.startsWith(normQuery) && normQuery.length >= 2 -> 95
        compactArtist.startsWith(compactQuery) && compactQuery.length >= 3 -> 92
        normQuery.startsWith(normArtist) && normArtist.length >= 3 -> 85
        normArtist.contains(normQuery) && normQuery.length >= 3 -> 70
        compactQuery.length >= 4 && editDistanceBounded(compactArtist, compactQuery, maxDist = 2) <= 2 -> 88
        else -> 0
    }
}

/** Jarak Levenshtein terbatas (cepat O(n*k)) untuk toleransi salah ketik ala Smart Search Spotify. */
internal fun editDistanceBounded(a: String, b: String, maxDist: Int = 2): Int {
    if (kotlin.math.abs(a.length - b.length) > maxDist) return maxDist + 1
    if (a == b) return 0
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        var rowMin = curr[0]
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            val v = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            curr[j] = v
            if (v < rowMin) rowMin = v
        }
        if (rowMin > maxDist) return maxDist + 1
        val tmp = prev
        prev = curr
        curr = tmp
    }
    return prev[b.length]
}

internal fun deriveReleasesFromTracks(tracks: List<Track>): List<CatalogRelease> =
    tracks
        .filter { !it.albumTitle.isNullOrBlank() }
        .groupBy { "${it.albumTitle!!.trim().lowercase()}|${SmartQueueFilter.normalizeArtist(it.artistName)}" }
        .values
        .mapNotNull { group ->
            val first = group.firstOrNull() ?: return@mapNotNull null
            val title = first.albumTitle?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CatalogRelease(
                id = "trk_album_${title.lowercase().hashCode()}_${first.artistName.lowercase().hashCode()}",
                title = title,
                artistName = first.artistName,
                artworkUrl = group.firstNotNullOfOrNull { it.artworkUrl },
                releaseType = if (group.size <= 1) "Single" else "Album",
                trackCount = group.size,
                cachedTracks = group,
            )
        }

internal fun mergeReleases(
    incoming: List<CatalogRelease>,
    normQuery: String,
    focusArtistName: String?,
    limit: Int,
): List<CatalogRelease> {
    val map = LinkedHashMap<String, CatalogRelease>()
    for (rel in incoming) {
        val key = "${rel.title.trim().lowercase()}|${SmartQueueFilter.normalizeArtist(rel.artistName)}"
        val existing = map[key]
        if (existing == null) {
            map[key] = rel
        } else {
            // Utamakan rilisan ber-ID resmi Deezer/iTunes/YouTube Music/Audius yang punya tracklist lengkap & tahun rilis
            val existingOfficial = existing.id.startsWith("dz_album_") || existing.id.startsWith("it_album_") || existing.id.startsWith("yt_album_") || existing.id.startsWith("au_album_")
            val incomingOfficial = rel.id.startsWith("dz_album_") || rel.id.startsWith("it_album_") || rel.id.startsWith("yt_album_") || rel.id.startsWith("au_album_")
            val base = if (incomingOfficial && !existingOfficial) rel else existing
            val other = if (base === existing) rel else existing
            map[key] = base.copy(
                artworkUrl = base.artworkUrl?.takeIf { it.isNotBlank() } ?: other.artworkUrl,
                releaseYear = base.releaseYear ?: other.releaseYear,
                trackCount = maxOf(base.trackCount, other.trackCount),
                cachedTracks = if (base.cachedTracks.isNotEmpty()) base.cachedTracks else other.cachedTracks,
            )
        }
    }
    val focusNorm = focusArtistName?.let { SmartQueueFilter.normalizeArtist(it) }.orEmpty()
    return map.values
        .sortedWith(
            compareByDescending<CatalogRelease> { rel ->
                var score = 0
                val relArtist = SmartQueueFilter.normalizeArtist(rel.artistName)
                val relTitle = rel.title.lowercase()
                if (focusNorm.isNotEmpty() && (relArtist == focusNorm || relArtist.contains(focusNorm))) score += 100
                if (relTitle == normQuery) score += 90
                else if (relTitle.contains(normQuery)) score += 50
                if (relArtist.contains(normQuery)) score += 45
                if (rel.releaseType == "Album") score += 15
                else if (rel.releaseType == "EP") score += 10
                score
            }
                .thenByDescending { it.releaseYear ?: "0000" }
                .thenByDescending { !it.artworkUrl.isNullOrBlank() },
        )
        .take(limit)
}

internal fun pickRicherTrack(a: Track, b: Track): Track {
    val aIsOfficial = !a.id.startsWith("au_")
    val bIsOfficial = !b.id.startsWith("au_")
    val aIsDirect = aIsOfficial && !a.id.startsWith("dz_") && !a.id.startsWith("it_")
    val bIsDirect = bIsOfficial && !b.id.startsWith("dz_") && !b.id.startsWith("it_")
    val base = when {
        bIsOfficial && !aIsOfficial -> b
        aIsOfficial && !bIsOfficial -> a
        bIsDirect && !aIsDirect -> b
        else -> a
    }
    val other = if (base === a) b else a
    return base.copy(
        artworkUrl = base.artworkUrl?.takeIf { it.isNotBlank() } ?: other.artworkUrl,
        albumTitle = base.albumTitle?.takeIf { it.isNotBlank() } ?: other.albumTitle,
        durationMs = if (base.durationMs > 0L) base.durationMs else other.durationMs,
    )
}

internal data class TextMatchMetrics(
    val textScore: Int,
    val tokenCoverage: Float,
    val isExactMatch: Boolean,
)

internal fun computeTextMatchMetrics(track: Track, normQuery: String): TextMatchMetrics {
    if (normQuery.isBlank()) return TextMatchMetrics(0, 0f, false)
    // Normalisasi singkatan angka pengulangan bahasa Indonesia (mis. "hati2" -> "hati hati")
    val expandedQuery = normQuery.replace(Regex("""([a-z]{2,})2\b""")) { m ->
        val w = m.groupValues[1]
        "$w $w"
    }
    val cleanQuery = expandedQuery
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    if (cleanQuery.isEmpty()) return TextMatchMetrics(0, 0f, false)

    val rawTitle = track.title.lowercase()
    val cleanTitle = rawTitle
        .replace(Regex("""\s*[\(\[](feat\.?|ft\.?)[^\)\]]*[\)\]]"""), "")
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    val cleanArtist = track.artistName.lowercase()
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    val titleArtist = "$cleanTitle $cleanArtist".trim()
    val artistTitle = "$cleanArtist $cleanTitle".trim()
    val compactQuery = cleanQuery.replace(" ", "")
    val compactTitle = cleanTitle.replace(" ", "")
    val compactArtist = cleanArtist.replace(" ", "")
    val compactTitleArtist = compactTitle + compactArtist
    val compactArtistTitle = compactArtist + compactTitle

    var score = 0
    var isExactMatch = false

    // 1. Cocok persis gabungan Judul + Artis maupun variasi tanpa spasi ("blue yungkai" <-> "blue" + "yung kai", "supershy" <-> "super shy")
    when {
        titleArtist == cleanQuery || artistTitle == cleanQuery ||
            (compactQuery.length >= 4 && (compactTitleArtist == compactQuery || compactArtistTitle == compactQuery)) -> {
            score += 420
            isExactMatch = true
        }
        cleanTitle == cleanQuery || (compactQuery.length >= 2 && compactTitle == compactQuery) -> {
            score += 340
            isExactMatch = true
        }
        cleanArtist == cleanQuery || (compactQuery.length >= 2 && compactArtist == compactQuery) -> {
            score += 180
            isExactMatch = true
        }
        cleanTitle.startsWith(cleanQuery) || (compactQuery.length >= 3 && compactTitle.startsWith(compactQuery)) ->
            score += 130
        cleanTitle.contains(cleanQuery) || (compactQuery.length >= 3 && compactTitle.contains(compactQuery)) ->
            score += 80
        cleanArtist.contains(cleanQuery) || (compactQuery.length >= 3 && compactArtist.contains(compactQuery)) ->
            score += 60
    }

    // 2. Pencocokan token cerdas lintas-spasi + gabungkan inisial bertitik ("e t" -> "et") di KEDUA sisi (query & track)
    fun mergeAcronyms(tokens: List<String>): List<String> = buildList {
        var i = 0
        while (i < tokens.size) {
            val tok = tokens[i]
            if (tok.length == 1 && tok[0].isLetter() && tok[0].code <= 0x2E7F) {
                val sb = StringBuilder(tok)
                var j = i + 1
                while (j < tokens.size && tokens[j].length == 1 && tokens[j][0].isLetter() && tokens[j][0].code <= 0x2E7F) {
                    sb.append(tokens[j])
                    j++
                }
                if (sb.length >= 2) add(sb.toString())
                i = j
            } else {
                if (tok.length >= 2 || tok.any { c -> c.code > 0x2E7F }) add(tok)
                i++
            }
        }
    }
    val queryTokens = mergeAcronyms(cleanQuery.split(' ').filter { it.isNotEmpty() }).distinct()
    var tokenCoverage = if (isExactMatch) 1.0f else 0f
    if (queryTokens.isNotEmpty()) {
        val rawTitleTokens = cleanTitle.split(' ').filter { it.isNotEmpty() }
        val rawArtistTokens = cleanArtist.split(' ').filter { it.isNotEmpty() }
        val titleTokens = (rawTitleTokens + mergeAcronyms(rawTitleTokens)).toSet()
        val artistTokens = (rawArtistTokens + mergeAcronyms(rawArtistTokens)).toSet()
        val combinedTokens = titleTokens + artistTokens

        fun matchesTokenSet(qTok: String, tokens: Set<String>, full: String, compactFull: String): Boolean {
            if (qTok in tokens || full.contains(qTok)) return true
            if (qTok.length >= 2 && tokens.any { it.startsWith(qTok) }) return true
            if (qTok.length >= 4 && compactFull.contains(qTok)) return true
            if (qTok.length >= 4) {
                val maxD = if (qTok.length >= 6) 2 else 1
                if (tokens.any { tok -> tok.length >= 3 && editDistanceBounded(qTok, tok, maxD) <= maxD }) {
                    return true
                }
                if (kotlin.math.abs(compactFull.length - qTok.length) <= maxD &&
                    editDistanceBounded(qTok, compactFull, maxD) <= maxD
                ) {
                    return true
                }
            }
            return false
        }

        // Bonus inisial/singkatan judul multi-kata (mis. "hhdj" -> "Hati-Hati di Jalan", "wmu" -> "Wake Me Up")
        if (compactQuery.length in 3..6 && !cleanQuery.contains(' ')) {
            val titleInitials = cleanTitle.split(' ').filter { it.isNotEmpty() }.map { it[0] }.joinToString("")
            if (titleInitials == compactQuery || titleInitials.startsWith(compactQuery)) {
                score += 140
            }
        }

        val exactTitleHits = queryTokens.count { matchesTokenSet(it, titleTokens, cleanTitle, compactTitle) }
        val exactArtistHits = queryTokens.count { matchesTokenSet(it, artistTokens, cleanArtist, compactArtist) }
        val coveredTokens = queryTokens.count {
            matchesTokenSet(it, combinedTokens, titleArtist, compactTitleArtist)
        }
        tokenCoverage = (coveredTokens.toFloat() / queryTokens.size.toFloat()).coerceIn(0f, 1f)

        score += (coveredTokens * 100) / queryTokens.size
        // Tier penuh (100% semua token query cocok): mengunci lagu niche/random di atas lagu viral partial-match!
        if (coveredTokens == queryTokens.size) {
            score += 150
        }
        if (exactTitleHits > 0 && exactArtistHits > 0) {
            score += 95
            if (coveredTokens == queryTokens.size) score += 75
        } else if (exactTitleHits == queryTokens.size) {
            score += 75
        } else if (exactArtistHits == queryTokens.size) {
            score += 45
        }
    }

    // Bonus judul orisinal bersih (tanpa tanda kurung tambahan seperti "(with ...)" / "(demo)") bila cocok persis
    if ((cleanTitle == cleanQuery || compactTitleArtist == compactQuery || compactArtistTitle == compactQuery) &&
        !rawTitle.contains('(') && !rawTitle.contains('[')
    ) {
        score += 24
    }

    // 3. Prioritas katalog resmi (Deezer / iTunes / YouTube Music); kurangi penalti Audius saat 100% cocok (lagu indie unik!)
    if (track.id.startsWith("au_")) {
        score -= if (tokenCoverage >= 0.99f) 15 else 45
        if (rawTitle.contains(" - ")) score -= 50
    } else {
        score += 25
    }

    // 4. Penalti versi alternatif/parodi/cover/re-upload bila pengguna TIDAK mengetik kata tersebut
    val isPhonkOrVariant = MupaTasteClassifier.isPhonkSceneQuery(cleanQuery) ||
        MupaTasteClassifier.isPhonkOrOfficialVariantTitle(track.title)
    val queryWantsAlt = isPhonkOrVariant || ALT_QUERY_HINTS.any { cleanQuery.contains(it) }
    if (!queryWantsAlt) {
        if (rawTitle.contains(" - ") && !cleanQuery.contains("-")) {
            score -= if (rawTitle.contains('(') || rawTitle.contains('[') || rawTitle.contains("version")) 95 else 60
        }
        if (SmartQueueFilter.isAlternateVersionTitle(track.title)) {
            val isYtmLyricOnly = com.xeno.mupa.streaming.api.VerifiedStreamIdStore.isYouTubeVideoId(track.id) &&
                (rawTitle.contains("lyric") || rawTitle.contains("lirik")) &&
                !rawTitle.contains("karaoke") && !rawTitle.contains("cover") && !rawTitle.contains("remix")
            score -= if (isYtmLyricOnly) 18 else 90
        }
        if (UNOFFICIAL_BOOTLEG_KEYWORDS.any { rawTitle.contains(it) || cleanArtist.contains(it) }) {
            score -= 150
        }
    }
    return TextMatchMetrics(textScore = score, tokenCoverage = tokenCoverage, isExactMatch = isExactMatch)
}

internal fun hasNonLatinScript(text: String): Boolean =
    text.any { ch ->
        val code = ch.code
        // Hiragana, Katakana, CJK Ideographs, Hangul, Cyrillic, Arabic, Thai
        code in 0x3040..0x30FF ||
            code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0xAC00..0xD7AF ||
            code in 0x0400..0x04FF ||
            code in 0x0600..0x06FF ||
            code in 0x0E00..0x0E7F
    }

internal fun isCrossScriptQueryTrack(normQuery: String, track: Track): Boolean {
    if (normQuery.isBlank()) return false
    val queryHasLatin = normQuery.any { it in 'a'..'z' }
    val queryHasNonLatin = hasNonLatinScript(normQuery)
    if (!queryHasLatin || queryHasNonLatin) return false
    return hasNonLatinScript(track.title) || hasNonLatinScript(track.artistName)
}

internal fun artistPopularityBonus(artist: Artist): Int {
    val fans = DeezerCatalogProvider.getArtistFans(artist)
    if (fans <= 0) return 0
    // Skala logaritmik: 5jt fans -> +70, 500rb -> +59, 50rb -> +48, 500 -> +28, 5 -> +8
    return (kotlin.math.ln(fans.toDouble() + 1.0) * 4.5).toInt().coerceIn(0, 75)
}

internal fun mergeArtists(
    target: LinkedHashMap<String, Artist>,
    incoming: List<Artist>,
    limit: Int,
): List<Artist> {
    for (artist in incoming) {
        val key = SmartQueueFilter.normalizeArtist(artist.name)
        if (key.isEmpty()) continue
        val existing = target[key]
        val incomingBetter = existing == null ||
            DeezerCatalogProvider.getArtistFans(artist) > DeezerCatalogProvider.getArtistFans(existing) ||
            (existing.artworkUrl.isNullOrBlank() && !artist.artworkUrl.isNullOrBlank())
        if (incomingBetter) {
            target[key] = artist
        }
    }
    return rankArtists(target.values, limit)
}

internal fun rankArtists(values: Collection<Artist>, limit: Int): List<Artist> =
    values
        .distinctBy { it.id }
        .sortedWith(
            compareByDescending<Artist> { DeezerCatalogProvider.getArtistFans(it) }
                .thenByDescending { !it.artworkUrl.isNullOrBlank() },
        )
        .take(limit)
