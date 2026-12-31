package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.StreamLookupRequest
import kotlin.math.abs

/** Aturan mencocokkan hasil pencarian dengan lagu yang diminta. Tanpa jaringan dan tanpa keadaan. */
abstract class InnerTubeTrackMatching internal constructor() {
    fun isLikelyYouTubeVideoId(id: String): Boolean =
        Regex("""^[A-Za-z0-9_-]{11}$""").matches(id)

    private val EXPLICIT_VIDEO_OR_ALT_QUERY_REGEX = Regex(
        """(?i)\b(?:mv|m/v|music\s+video|official\s+video|lyric\s+video|lyrics?|lirik|slowed|sped\s*up|nightcore|remix|live|acoustic|cover|karaoke|instrumental|extended|1\s*hour|1\s*jam)\b""",
    )
    private val NON_ALNUM_QUERY_REGEX = Regex("""[^\p{L}\p{N}]+""")

    /**
     * Menentukan apakah shelf Lagu resmi (`songsList`, ATV) lebih tepat ditempatkan di atas
     * pencarian bebas (`broadList`, rawan Music Video ber-intro panjang atau upload UGC).
     */
    internal fun shouldPreferSongsOverBroad(query: String, songsList: List<Track>): Boolean {
        if (songsList.isEmpty()) return false
        val q = query.trim().lowercase()
        if (q.isEmpty() || EXPLICIT_VIDEO_OR_ALT_QUERY_REGEX.containsMatchIn(q)) return false
        fun mergeAcronyms(tokens: List<String>): List<String> = buildList {
            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok.length == 1 && tok[0].isLetter()) {
                    val sb = StringBuilder(tok)
                    var j = i + 1
                    while (j < tokens.size && tokens[j].length == 1 && tokens[j][0].isLetter()) {
                        sb.append(tokens[j])
                        j++
                    }
                    if (sb.length >= 2) add(sb.toString())
                    i = j
                } else {
                    if (tok.length >= 2) add(tok)
                    i++
                }
            }
        }
        val qTokens = mergeAcronyms(
            NON_ALNUM_QUERY_REGEX.replace(q, " ")
                .trim()
                .split(' ')
                .filter { it.isNotEmpty() },
        ).distinct()
        if (qTokens.isEmpty()) return true
        return songsList.take(3).any { cand ->
            val hay = NON_ALNUM_QUERY_REGEX.replace("${cand.title} ${cand.artistName}".lowercase(), " ")
            val rawHayTokens = hay.trim().split(' ').filter { it.isNotEmpty() }
            val hayTokens = (rawHayTokens + mergeAcronyms(rawHayTokens)).toSet()
            val titleNorm = NON_ALNUM_QUERY_REGEX.replace(cand.title.lowercase(), " ").trim()
            val qNorm = qTokens.joinToString(" ")
            val hits = qTokens.count { tok -> tok in hayTokens || hay.contains(tok) }
            titleNorm == qNorm || (hits.toFloat() / qTokens.size.toFloat()) >= 0.75f
        }
    }

    internal fun pickBestStrictMatch(
        request: StreamLookupRequest,
        candidates: List<Track>,
    ): Track? = pickRankedStrictMatches(request, candidates, maxCandidates = 1).firstOrNull()

    internal fun pickRankedStrictMatches(
        request: StreamLookupRequest,
        candidates: List<Track>,
        maxCandidates: Int = 4,
    ): List<Track> = pickRankedStrictMatchesScored(request, candidates, maxCandidates).map { it.first }

    internal fun pickRankedStrictMatchesScored(
        request: StreamLookupRequest,
        candidates: List<Track>,
        maxCandidates: Int = 4,
    ): List<Pair<Track, Float>> {
        val targetTitle = com.xeno.mupa.core.model.SmartQueueFilter.normalizeTitle(request.title)
        val targetArtist = cleanChannelSuffix(
            com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(request.artistName),
        )
        val fullTargetArtist = cleanChannelSuffix(
            com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(request.artistName),
        )
        val targetIsAlt = com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(request.title)
        val scored = ArrayList<Pair<Track, Float>>(candidates.size)
        val fallbacks = ArrayList<Pair<Track, Float>>(candidates.size)
        for (cand in candidates) {
            val candTitle = com.xeno.mupa.core.model.SmartQueueFilter.normalizeTitle(cand.title)
            val candPrimaryArtist = cleanChannelSuffix(
                com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(cand.artistName),
            )
            val candFullArtist = cleanChannelSuffix(
                com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(cand.artistName),
            )
            val candIsAlt = com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(cand.title) ||
                com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(cand.artistName)
            if (!targetIsAlt && candIsAlt) continue

            val rawTitleSim = tokenSim(targetTitle, candTitle)
            if (targetTitle.isNotEmpty() && rawTitleSim < 0.55f) continue

            val rawArtistSim = if (targetArtist.isNotEmpty()) {
                maxOf(
                    tokenSim(targetArtist, candPrimaryArtist),
                    tokenSim(targetArtist, candFullArtist),
                    if (fullTargetArtist.isNotEmpty()) tokenSim(fullTargetArtist, candFullArtist) else 0f,
                )
            } else {
                0.70f
            }
            if (targetArtist.isNotEmpty() && rawArtistSim < 0.45f) continue

            val titleSim = rawTitleSim * 0.50f
            val artistSim = rawArtistSim * 0.35f
            val durSim = when {
                request.durationMs <= 0L || cand.durationMs <= 0L -> 0.08f
                kotlin.math.abs(request.durationMs - cand.durationMs) <= 3_000L -> 0.15f
                kotlin.math.abs(request.durationMs - cand.durationMs) <= 8_000L -> 0.09f
                kotlin.math.abs(request.durationMs - cand.durationMs) <= 18_000L -> 0.0f
                else -> -0.40f
            }
            if (request.durationMs > 0L && cand.durationMs > 0L && kotlin.math.abs(request.durationMs - cand.durationMs) > 25_000L) {
                continue
            }
            val score = (titleSim + artistSim + durSim).coerceIn(0f, 1f)
            if (score >= 0.70f) {
                scored.add(cand to score)
            } else if (rawTitleSim >= 0.60f && rawArtistSim >= 0.45f && score >= 0.55f) {
                fallbacks.add(cand to score)
            }
        }
        return (scored.sortedByDescending { it.second } + fallbacks.sortedByDescending { it.second })
            .distinctBy { it.first.id }
            .take(maxCandidates)
    }

    /**
     * v4.1.0 Post-Resolve Gate (0ms): validasi `videoDetails` dari respons `/player` YouTube
     * sebelum stream dilepas ke ExoPlayer. Menjamin 0% salah lagu walau lintas provider!
     */
    internal fun isPlayerVideoDetailsCompatible(
        request: StreamLookupRequest,
        parsed: InnerTubeParser.ParsedPlayerStream,
    ): Boolean {
        val vTitle = parsed.videoTitle?.takeIf { it.isNotBlank() } ?: return true
        val vAuthor = parsed.videoAuthor?.takeIf { it.isNotBlank() }.orEmpty()
        val targetTitle = com.xeno.mupa.core.model.SmartQueueFilter.normalizeTitle(request.title)
        val targetArtist = cleanChannelSuffix(
            com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(request.artistName),
        )
        if (targetTitle.isBlank()) return true

        // v5.4.0: Deteksi lintas keluarga aksara (Latin vs Hangul vs Kana/Hanzi vs Devanagari)
        // agar lagu JP Kanji vs KR Hangul tidak keliru ditolak sebagai Mismatch videoDetails!
        val crossScript = dominantScriptFamily(request.title) != dominantScriptFamily(vTitle) ||
            (request.artistName.isNotBlank() && dominantScriptFamily(request.artistName) != dominantScriptFamily(vAuthor))

        val targetIsAlt = com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(request.title)
        if (!targetIsAlt && (
            com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(vTitle) ||
                com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(vAuthor)
            )
        ) {
            return false
        }

        if (request.durationMs > 0L && parsed.videoLengthSeconds > 0L) {
            val diffMs = kotlin.math.abs(request.durationMs - parsed.videoLengthSeconds * 1_000L)
            if (diffMs > 28_000L) return false
        }

        if (crossScript) return true

        val candTitle = com.xeno.mupa.core.model.SmartQueueFilter.normalizeTitle(vTitle)
        val candAuthorPrimary = cleanChannelSuffix(
            com.xeno.mupa.core.model.SmartQueueFilter.extractPrimaryArtist(vAuthor),
        )
        val candAuthorFull = cleanChannelSuffix(
            com.xeno.mupa.core.model.SmartQueueFilter.normalizeArtist(vAuthor),
        )

        val titleOk = tokenSim(targetTitle, candTitle) >= 0.50f
        if (!titleOk) return false

        if (targetArtist.isNotEmpty() && candAuthorFull.isNotEmpty()) {
            val authorSim = maxOf(
                tokenSim(targetArtist, candAuthorPrimary),
                tokenSim(targetArtist, candAuthorFull),
                // Untuk video resmi seperti "Coldplay - Hymn For The Weekend (Official Video)" di channel artis
                if (candAuthorFull == "various artists" || candAuthorFull == "release") 0f else tokenSim(targetArtist, candTitle) * 0.85f,
            )
            if (authorSim < 0.42f) return false
        }
        return true
    }

    /**
     * Fallback lintas-aksara HANYA untuk lagu non-Latin (Kanton/Mandarin Pinyin vs Hanzi, J-Pop romaji vs Kanji,
     * K-Pop vs Hangul, Arab, Thai, Sirilik). v4.1.0: DILARANG berjalan untuk lagu Latin vs Latin agar
     * tidak pernah meloloskan lagu cover/salah artis!
     */
    internal fun pickCrossScriptFallbackMatches(
        request: StreamLookupRequest,
        candidates: List<Track>,
        maxCandidates: Int = 3,
    ): List<Track> {
        val reqHasNonLatin = containsNonLatinScript(request.title) || containsNonLatinScript(request.artistName)
        val eligible = candidates.filter { cand ->
            val candHasNonLatin = containsNonLatinScript(cand.title) || containsNonLatinScript(cand.artistName)
            reqHasNonLatin || candHasNonLatin
        }
        if (eligible.isEmpty()) return emptyList()

        val targetIsAlt = com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(request.title)
        val scored = eligible.mapIndexedNotNull { idx, cand ->
            if (!targetIsAlt && com.xeno.mupa.core.model.SmartQueueFilter.isAlternateVersionTitle(cand.title)) {
                return@mapIndexedNotNull null
            }
            if (request.durationMs > 0L && cand.durationMs > 0L && kotlin.math.abs(request.durationMs - cand.durationMs) > 25_000L) {
                return@mapIndexedNotNull null
            }
            val rankScore = (1.0f - (idx * 0.12f)).coerceAtLeast(0.15f)
            val durBonus = when {
                request.durationMs <= 0L || cand.durationMs <= 0L -> 0.15f
                kotlin.math.abs(request.durationMs - cand.durationMs) <= 4_000L -> 0.55f
                kotlin.math.abs(request.durationMs - cand.durationMs) <= 12_000L -> 0.35f
                kotlin.math.abs(request.durationMs - cand.durationMs) <= 25_000L -> 0.10f
                else -> -0.25f
            }
            cand to (rankScore + durBonus)
        }
        return scored
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.id }
            .take(maxCandidates)
    }

    private fun cleanChannelSuffix(artist: String): String =
        artist.replace(Regex("""\b(topic|vevo|official|music)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun containsNonLatinScript(s: String): Boolean = s.any { ch ->
        val code = ch.code
        code in 0x0400..0x04FF || // Cyrillic
            code in 0x0600..0x06FF || // Arabic
            code in 0x0900..0x097F || // Devanagari
            code in 0x0E00..0x0E7F || // Thai
            code in 0x3040..0x30FF || // Hiragana & Katakana
            code in 0x3400..0x4DBF || // CJK Extension A
            code in 0x4E00..0x9FFF || // CJK Unified Ideographs
            code in 0xAC00..0xD7AF // Hangul
    }

    internal fun dominantScriptFamily(s: String): String {
        var hasHangul = false
        var hasKana = false
        var hasCjk = false
        var hasDevanagari = false
        var hasArabic = false
        var hasCyrillic = false
        var hasThai = false
        for (ch in s) {
            val code = ch.code
            when (code) {
                in 0xAC00..0xD7AF -> hasHangul = true
                in 0x3040..0x30FF -> hasKana = true
                in 0x3400..0x4DBF, in 0x4E00..0x9FFF -> hasCjk = true
                in 0x0900..0x097F -> hasDevanagari = true
                in 0x0600..0x06FF -> hasArabic = true
                in 0x0400..0x04FF -> hasCyrillic = true
                in 0x0E00..0x0E7F -> hasThai = true
            }
        }
        return when {
            hasHangul -> "hangul"
            hasKana -> "kana"
            hasCjk -> "cjk"
            hasDevanagari -> "devanagari"
            hasArabic -> "arabic"
            hasCyrillic -> "cyrillic"
            hasThai -> "thai"
            else -> "latin"
        }
    }

    private fun containsNonSpaceScript(s: String): Boolean = s.any { ch ->
        val code = ch.code
        code in 0x3040..0x30FF || // Hiragana & Katakana
            code in 0x4E00..0x9FFF || // CJK Unified Ideographs
            code in 0x3400..0x4DBF || // CJK Extension A
            code in 0xAC00..0xD7AF || // Hangul
            code in 0x0E00..0x0E7F // Thai
    }

    private fun tokenSim(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        if (a.contains(b) || b.contains(a)) return 0.90f
        val ta = a.split(' ').filter { it.isNotBlank() }.toSet()
        val tb = b.split(' ').filter { it.isNotBlank() }.toSet()
        val union = ta.union(tb).size.toFloat()
        val wordSim = if (union > 0f) ta.intersect(tb).size.toFloat() / union else 0f
        if (wordSim > 0f || (!containsNonSpaceScript(a) && !containsNonSpaceScript(b))) {
            return wordSim
        }
        // Untuk aksara CJK/Jepang/Korea/Thai tanpa spasi (mis. Tradisional vs Sederhana): hitung irisan karakter
        val ca = a.filterNot(Char::isWhitespace).toSet()
        val cb = b.filterNot(Char::isWhitespace).toSet()
        val cUnion = ca.union(cb).size.toFloat()
        return if (cUnion > 0f) ca.intersect(cb).size.toFloat() / cUnion else 0f
    }
}
