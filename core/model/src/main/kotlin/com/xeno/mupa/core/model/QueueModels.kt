package com.xeno.mupa.core.model

/**
 * Sumber antrean putar Mupa (Fase 2T — Antrean Cerdas).
 * Membedakan asal antrean agar perilaku lanjutan (radio/continuation), shuffle, dan label UI akurat.
 */
sealed interface QueueSource {
    val displayLabel: String
    val isInfinite: Boolean

    data class Radio(
        val seedTrackId: String,
        val seedTitle: String,
        val seedArtist: String,
    ) : QueueSource {
        override val displayLabel: String = "Radio dari '$seedTitle'"
        override val isInfinite: Boolean = true
    }

    data class Artist(
        val artistId: String,
        val artistName: String,
    ) : QueueSource {
        override val displayLabel: String = "Radio $artistName"
        override val isInfinite: Boolean = true
    }

    data class PlaylistOrAlbum(
        val collectionId: String,
        val title: String,
        val isAlbum: Boolean = false,
    ) : QueueSource {
        override val displayLabel: String = title
        override val isInfinite: Boolean = false
    }

    data class Local(
        val label: String = "Pustaka Lokal",
    ) : QueueSource {
        override val displayLabel: String = label
        override val isInfinite: Boolean = false
    }

    data class MixMupa(
        val label: String = "Mix Mupa",
    ) : QueueSource {
        override val displayLabel: String = label
        override val isInfinite: Boolean = true
    }
}

/**
 * Filter versi & penyusun antrean radio cerdas (Fase 2T — A):
 * - Normalisasi judul (huruf kecil, buang tanda baca & sufiks kurung/strip).
 * - Menolak versi lain (live, acoustic, cover, remix, lyric(s), instrumental, karaoke, slowed,
 *   sped up, reverb, 8d, nightcore, version/ver., official video/audio/mv, full album, mix, nonstop, 1 hour/jam)
 *   KECUALI lagu yang secara eksplisit diketuk pengguna.
 * - Durasi 60 dtk – 8 mnt (bila durasi diketahui > 0).
 * - Setiap (judul ternormalisasi + artis) hanya muncul sekali dalam antrean.
 * - Maksimal 2 lagu berurutan dari artis yang sama (lunak: geser, bukan dibuang).
 * - Hindari mengulang 20 lagu terakhir bila kandidat lain mencukupi.
 */
object SmartQueueFilter {
    const val MIN_DURATION_MS: Long = 60_000L
    const val MAX_DURATION_MS: Long = 480_000L
    const val MAX_CONSECUTIVE_SAME_ARTIST: Int = 2
    const val RECENT_HISTORY_LIMIT: Int = 20

    private val bracketSuffixRegex = Regex("""[\(\[\{][^)\]}]*[\)\]\}]""")
    private val dashSuffixRegex = Regex("""\s+[-–—|]\s+.*$""")
    private val inlineFeatRegex = Regex("""(?i)\s+(?:feat\.?|ft\.?|featuring)\s+.*$""")
    private val nonAlphaNumRegex = Regex("""[^\p{L}\p{N}]+""")
    private val combiningMarksRegex = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val artistChannelSuffixRegex = Regex("""(?i)(?:\s*-\s*topic|\btopic\b|\bvevo\b|\bofficial\b|\bmusic\b)""")
    private val primaryArtistSplitRegex = Regex("""(?i)\s*(?:,|&|;|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b|\band\b|×|\bx\b|\+)\s*""")
    private val officialVariantTagRegex = Regex(
        """(?i)\b(ultra\s+slowed|super\s+slowed|slowed|sped\s*up|speed\s*up|nightcore|remix|acoustic|live|instrumental|inst\.?|off[\s-]?vocal|karaoke)\b""",
    )

    private val alternateVersionRegex = Regex(
        """(?i)(?:\blive\b|\bacoustic\b|\bcover\b|\btribute\b|\bparody\b|\bremix\b|\bdeep\s+house\b|\barabic\b|\boriginally\s+performed\b|\bmade\s+popular\s+by\b|\bvocal\s+version\b|\bbootleg\b|\brework\b|\bflip\b|\bedm\b|\bhardstyle\b|\blyrics?\b|\blirik\b|\binstrumental\b|\bkaraoke\b|\bslowed\b|sped\s*up|\breverb\b|\b8d\b|\bnightcore\b|\bver(?:sion)?\.?\b|official\s+(?:video|audio|mv|lyric)|full\s+album|\bmix\b|\bmegamix\b|non\s*-?\s*stop|\b\d+\s*(?:hour|hours|hr|jam)\b)""",
    )

    // Mupa v3.6.0: Di scene Phonk/Montagem/Funk/Hardtekk/Anime, varian Slowed/Ultra Slowed/Sped Up/Movie Ver. adalah rilisan EP resmi!
    private val hardSpamRegex = Regex(
        """(?i)(?:\bkaraoke\b|\bringtone\b|\b8d\b|official\s+(?:video|lyric)|full\s+album|\bmegamix\b|non\s*-?\s*stop|\b\d+\s*(?:hour|hours|hr|jam)\b|\btribute\b|\bparody\b)""",
    )

    private fun stripDiacritics(raw: String): String =
        combiningMarksRegex.replace(java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFD), "")

    fun normalizeTitle(rawTitle: String): String {
        val ascii = stripDiacritics(rawTitle)
        var out = bracketSuffixRegex.replace(ascii, " ")
        out = dashSuffixRegex.replace(out, " ")
        out = inlineFeatRegex.replace(out, " ")
        out = nonAlphaNumRegex.replace(out.lowercase(), " ").trim()
        return out.ifEmpty {
            nonAlphaNumRegex.replace(ascii.lowercase(), " ").trim()
        }
    }

    fun normalizeArtist(rawArtist: String): String =
        nonAlphaNumRegex.replace(stripDiacritics(rawArtist).lowercase(), " ").trim()

    /** Ekstrak artis utama lintas-provider ("Lady Gaga & Bruno Mars" / "Lady Gaga, Bruno Mars" / "Coldplay - Topic" -> seragam). */
    fun extractPrimaryArtist(rawArtist: String): String {
        val cleaned = artistChannelSuffixRegex.replace(stripDiacritics(rawArtist), " ").trim()
        val primary = primaryArtistSplitRegex.split(cleaned).firstOrNull { it.isNotBlank() } ?: cleaned
        return nonAlphaNumRegex.replace(primary.lowercase(), " ").trim()
    }

    fun normalizedTrackKey(track: Track): String =
        "${normalizeTitle(track.title)}|${extractPrimaryArtist(track.artistName)}"

    /**
     * Kunci deduplikasi kanonis lintas 4 katalog (Deezer, iTunes, YouTube Music, Audius):
     * - Menyatukan lagu identik dengan perbedaan format artis kolaborasi, Topic/VEVO, diakritik, atau sufiks Remastered/Explicit.
     * - Saat `preserveOfficialVariants = true` (Search), varian musik berbeda (Slowed/Sped Up/Remix/Acoustic/Live/Instrumental)
     *   tetap terpisah rapi.
     */
    fun canonicalTrackKey(track: Track, preserveOfficialVariants: Boolean = false): String {
        val baseTitle = normalizeTitle(track.title)
        val primaryArtist = extractPrimaryArtist(track.artistName)
        if (!preserveOfficialVariants) {
            return "$baseTitle|$primaryArtist"
        }
        val variantTag = officialVariantTagRegex.find(track.title)
            ?.groupValues
            ?.getOrNull(1)
            ?.lowercase()
            ?.replace(Regex("""\s+"""), " ")
            ?.replace("inst.", "instrumental")
            ?.replace("inst", "instrumental")
            ?.replace("speed up", "sped up")
            .orEmpty()
        return if (variantTag.isEmpty()) "$baseTitle|$primaryArtist" else "$baseTitle|$primaryArtist|$variantTag"
    }

    fun isAlternateVersionTitle(title: String): Boolean {
        if (MupaTasteClassifier.isPhonkOrOfficialVariantTitle(title)) {
            return hardSpamRegex.containsMatchIn(title)
        }
        return alternateVersionRegex.containsMatchIn(title)
    }

    fun isValidDuration(durationMs: Long): Boolean =
        durationMs <= 0L || durationMs in MIN_DURATION_MS..MAX_DURATION_MS

    fun filterAndOrderRadioCandidates(
        seed: Track?,
        candidates: List<Track>,
        existingQueue: List<Track> = emptyList(),
        recentTrackIds: Set<String> = emptySet(),
        skippedTrackIds: Set<String> = emptySet(),
        trackBpms: Map<String, Float> = emptyMap(),
    ): List<Track> {
        val seenIds = HashSet<String>()
        val seenKeys = HashSet<String>()

        seed?.let {
            seenIds.add(it.id)
            seenKeys.add(normalizedTrackKey(it))
        }
        existingQueue.forEach {
            seenIds.add(it.id)
            seenKeys.add(normalizedTrackKey(it))
        }

        val freshCandidates = mutableListOf<Track>()
        val recentCandidates = mutableListOf<Track>()
        val skippedCandidates = mutableListOf<Track>()

        for (candidate in candidates) {
            if (candidate.title.isBlank()) continue
            if (!isValidDuration(candidate.durationMs)) continue
            if (isAlternateVersionTitle(candidate.title)) continue

            val key = normalizedTrackKey(candidate)
            if (!seenIds.add(candidate.id) || !seenKeys.add(key)) continue

            when {
                candidate.id in skippedTrackIds -> skippedCandidates.add(candidate)
                candidate.id in recentTrackIds -> recentCandidates.add(candidate)
                else -> freshCandidates.add(candidate)
            }
        }

        // Hindari mengulang 20 lagu terakhir bila kandidat segar sudah cukup (>= 3)
        val combined = when {
            freshCandidates.size >= 3 -> freshCandidates
            freshCandidates.size + recentCandidates.size >= 2 -> freshCandidates + recentCandidates
            else -> freshCandidates + recentCandidates + skippedCandidates
        }

        // Mupa v3.5.0: MupaVibeEngine guardrail — cegah lompatan suasana ekstrem (Sad <-> Happy/Phonk)
        val vibeOrdered = if (seed != null && combined.size > 1) {
            val seedBpm = trackBpms[seed.id]
            val scored = combined.mapIndexed { idx, cand ->
                val score = MupaVibeEngine.compatibilityScore(
                    seed = seed,
                    candidate = cand,
                    seedBpm = seedBpm,
                    candidateBpm = trackBpms[cand.id],
                )
                Triple(cand, score, idx)
            }
            val nonWhiplash = scored.filter { it.second > MupaVibeEngine.SEVERE_WHIPLASH_THRESHOLD }
            val pool = if (nonWhiplash.size >= 4) nonWhiplash else scored
            // Urutkan berdasarkan keselarasan vibe (bucket 15 poin agar urutan asli penyedia tetap dihargai saat sama-sama selaras)
            pool.sortedWith(
                compareByDescending<Triple<Track, Int, Int>> { it.second / 15 }
                    .thenBy { it.third },
            ).map { it.first }
        } else {
            combined
        }

        val trailingArtists = existingQueue.takeLast(MAX_CONSECUTIVE_SAME_ARTIST)
            .map { normalizeArtist(it.artistName) }
        return softenArtistStreaks(vibeOrdered, trailingArtists, MAX_CONSECUTIVE_SAME_ARTIST)
    }

    /**
     * Menggeser (tanpa membuang) item agar tidak ada lebih dari [maxConsecutive] lagu berurutan
     * dari artis yang sama apabila masih ada kandidat artis lain.
     */
    fun softenArtistStreaks(
        tracks: List<Track>,
        initialTrailingArtists: List<String> = emptyList(),
        maxConsecutive: Int = MAX_CONSECUTIVE_SAME_ARTIST,
    ): List<Track> {
        if (tracks.size <= 1) return tracks
        val remaining = ArrayDeque(tracks)
        val out = ArrayList<Track>(tracks.size)
        val recentArtists = ArrayDeque<String>()
        initialTrailingArtists.takeLast(maxConsecutive).forEach { recentArtists.addLast(it) }

        while (remaining.isNotEmpty()) {
            val blockedArtist = if (
                recentArtists.size >= maxConsecutive &&
                recentArtists.all { it == recentArtists.first() && it.isNotEmpty() }
            ) {
                recentArtists.first()
            } else {
                null
            }

            val pickIndex = if (blockedArtist == null) {
                0
            } else {
                remaining.indexOfFirst { normalizeArtist(it.artistName) != blockedArtist }
                    .takeIf { it >= 0 } ?: 0
            }

            val picked = if (pickIndex == 0) {
                remaining.removeFirst()
            } else {
                val item = remaining.elementAt(pickIndex)
                remaining.removeAt(pickIndex)
                item
            }
            out.add(picked)
            recentArtists.addLast(normalizeArtist(picked.artistName))
            while (recentArtists.size > maxConsecutive) {
                recentArtists.removeFirst()
            }
        }
        // Perbaikan ekor: jika 2 item terakhir masih artis sama (terjebak di akhir), pindahkan ke slot aman lebih awal
        if (maxConsecutive == 1 && out.size >= 3) {
            val lastIdx = out.lastIndex
            val lastArtist = normalizeArtist(out[lastIdx].artistName)
            if (lastArtist.isNotEmpty() && lastArtist == normalizeArtist(out[lastIdx - 1].artistName)) {
                val tailItem = out.removeAt(lastIdx)
                val insertAt = (1 until out.size).firstOrNull { idx ->
                    normalizeArtist(out[idx - 1].artistName) != lastArtist &&
                        normalizeArtist(out[idx].artistName) != lastArtist
                } ?: if (initialTrailingArtists.lastOrNull() != lastArtist && normalizeArtist(out[0].artistName) != lastArtist) {
                    0
                } else {
                    out.size
                }
                out.add(insertAt, tailItem)
            }
        }
        return out
    }
}

/**
 * Mesin Shuffle deterministik berbasis seed (Fase 2T — B):
 * - Hanya mengacak ITEM BERIKUTNYA; lagu aktif (currentIndex) dan riwayat sebelumnya tetap utuh
 *   sehingga tombol "Sebelumnya" selalu kembali ke lagu yang benar.
 * - Mematikan shuffle mengembalikan urutan asli untuk sisa antrean dari posisi sekarang.
 * - Item lanjutan radio saat shuffle aktif disisipkan secara acak sambil menghindari 2 lagu berurutan
 *   dari artis yang sama bila memungkinkan.
 */
object SmartShuffleEngine {

    fun shuffleUpcoming(
        queue: List<Track>,
        currentIndex: Int,
        seed: Long,
    ): List<Track> {
        if (queue.size <= 1 || currentIndex !in queue.indices) return queue
        val prefix = queue.subList(0, currentIndex + 1)
        val upcoming = queue.subList(currentIndex + 1, queue.size).toMutableList()
        if (upcoming.size <= 1) return queue
        upcoming.shuffle(kotlin.random.Random(seed))
        val trailing = listOf(SmartQueueFilter.normalizeArtist(queue[currentIndex].artistName))
        val spaced = SmartQueueFilter.softenArtistStreaks(
            tracks = upcoming,
            initialTrailingArtists = trailing,
            maxConsecutive = 1,
        )
        return prefix + spaced
    }

    fun unshuffleRemaining(
        currentQueue: List<Track>,
        originalOrder: List<Track>,
        currentIndex: Int,
    ): List<Track> {
        if (currentQueue.isEmpty() || currentIndex !in currentQueue.indices) return currentQueue
        val prefix = currentQueue.subList(0, currentIndex + 1)
        val prefixIds = prefix.map { it.id }.toSet()
        val remainingOriginal = originalOrder.filter { it.id !in prefixIds }
        val remainingOriginalIds = remainingOriginal.map { it.id }.toSet()
        // Pertahankan item lanjutan baru (radio) yang mungkin belum ada di originalOrder
        val extras = currentQueue.drop(currentIndex + 1).filter { it.id !in prefixIds && it.id !in remainingOriginalIds }
        return prefix + remainingOriginal + extras
    }

    fun insertShuffledContinuation(
        currentQueue: List<Track>,
        currentIndex: Int,
        incoming: List<Track>,
        seed: Long,
    ): List<Track> {
        if (incoming.isEmpty()) return currentQueue
        if (currentQueue.isEmpty() || currentIndex !in currentQueue.indices) return incoming
        val prefix = currentQueue.subList(0, currentIndex + 1)
        val upcoming = (currentQueue.subList(currentIndex + 1, currentQueue.size) + incoming).toMutableList()
        upcoming.shuffle(kotlin.random.Random(seed xor incoming.size.toLong()))
        val trailing = listOf(SmartQueueFilter.normalizeArtist(currentQueue[currentIndex].artistName))
        val spaced = SmartQueueFilter.softenArtistStreaks(
            tracks = upcoming,
            initialTrailingArtists = trailing,
            maxConsecutive = 1,
        )
        return prefix + spaced
    }

    fun buildShuffledStart(
        tracks: List<Track>,
        seed: Long,
    ): List<Track> {
        if (tracks.size <= 1) return tracks
        val copy = tracks.toMutableList()
        copy.shuffle(kotlin.random.Random(seed))
        return SmartQueueFilter.softenArtistStreaks(
            tracks = copy,
            initialTrailingArtists = emptyList(),
            maxConsecutive = 1,
        )
    }
}

/**
 * Klasifikasi suasana (Vibe) lagu untuk menjaga koherensi Radio & Pilihan Pintar Mupa v3.5.0.
 */
enum class TrackVibe {
    MELANCHOLIC,
    CHILL_ACOUSTIC,
    WARM_POP,
    UPBEAT_HAPPY,
    HIGH_ENERGY,
    JP_ANIME,
    KPOP,
    NEUTRAL,
}

/**
 * MupaVibeEngine (v3.5.0) — Mesin keselarasan suasana murni Kotlin (0 dependensi Android):
 * - Menganalisis sinyal leksikal judul/artis/album, aksara Jepang/Korea, dan BPM lokal (bila tersedia).
 * - Mencegah whiplash ekstrem (mis. lagu galau/ballad tiba-tiba lompat ke phonk/party/high-energy).
 */
object MupaVibeEngine {
    const val SEVERE_WHIPLASH_THRESHOLD: Int = -45

    private val jpScriptRegex = Regex("""[\u3040-\u309F\u30A0-\u30FF]""")
    private val krScriptRegex = Regex("""[\uAC00-\uD7AF\u1100-\u11FF]""")

    private val jpArtistOrTagRegex = Regex(
        """(?i)(?:\byoasobi\b|\bado\b|kenshi\s+yonezu|\baimer\b|\blisa\b|\bradwimps\b|\bvaundy\b|official\s+hige|king\s+gnu|fujii\s+kaze|creepy\s+nuts|mrs\.?\s*green\s+apple|\byuuri\b|back\s+number|\bimase\b|\banime\b|\bost\b|\bj-?pop\b|\bj-?rock\b)""",
    )
    private val kpopArtistOrTagRegex = Regex(
        """(?i)(?:\bbts\b|\bblackpink\b|\bnewjeans\b|\baespa\b|\bive\b|le\s+sserafim|\btwice\b|stray\s+kids|\bseventeen\b|\benhypen\b|\btxt\b|\bitzy\b|\billit\b|\bbabymonster\b|\bjungkook\b|\btaeyeon\b|\bexo\b|\bnct\b|red\s+velvet|\bbigbang\b|\bday6\b|\bk-?pop\b)""",
    )
    private val melancholicRegex = Regex(
        """(?i)(?:\bsad\b|\bgalau\b|\bballad\b|\bheartbreak\b|\bcry(?:ing)?\b|\btears?\b|\bhujan\b|\brindu\b|\bsepi\b|\bluka\b|\bsedih\b|\bpergi\b|\bhilang\b|\bpatah\b|\bkenangan\b|\bbroken\b|\blonely\b|\bsorry\b|\bgoodbye\b|\bfarewell\b|\bgloom\b|\bsorrow\b|\bmelanchol\w*\b|\bkecewa\b|\bmenangis\b|\bberakhir\b|\bterluka\b)""",
    )
    private val chillRegex = Regex(
        """(?i)(?:\bchill\b|\blo-?fi\b|\bambient\b|\bsleep\b|\bstudy\b|\bcoffee\b|\bsenja\b|\btenang\b|\bsantai\b|\bsoft\b|\bjazz\b|\bpiano\b|\bmidnight\b|\brain\b|\bbreeze\b|\bcalm\b|\bserene\b|\bsoul\b|\br&b\b)""",
    )
    private val warmPopRegex = Regex(
        """(?i)(?:\blove\b|\bcinta\b|\bkasih\b|\bmanis\b|\bindah\b|\bromant\w*\b|\bforever\b|\bheart\b|\bhati\b|\bsweet\b|\bdream\b|\bmimpi\b|\bmoonlight\b|\bsayang\b)""",
    )
    private val upbeatHappyRegex = Regex(
        """(?i)(?:\bhappy\b|\bparty\b|\bdance\b|\bsummer\b|\bgroove\b|\bfunk\b|\bdisco\b|\bsunshine\b|\bweekend\b|\bcelebrat\w*\b|\beuphoria\b|feel\s+good|\bbounce\b|\bjoget\b|\bgoyang\b|\bceria\b|\bupbeat\b)""",
    )
    private val highEnergyRegex = Regex(
        """(?i)(?:\bphonk\b|\bhardstyle\b|\bmetal\b|\brock\b|\brave\b|\btrap\b|\bdrill\b|\bhype\b|\brage\b|\bbeast\b|\bmonster\b|\bbass\b|\bturbo\b|\bdrift\b|\bdubstep\b|\bedm\b|\btechno\b|\bcypher\b|\bpump\b|\bworkout\b|\bgym\b)""",
    )

    fun classify(track: Track, bpm: Float? = null): TrackVibe {
        val blob = "${track.title} ${track.artistName} ${track.albumTitle.orEmpty()}"
        // 1. Cek energi/emosi eksplisit dulu agar ballad Jepang/Korea tetap dikenali lembut vs hype
        val isMelancholic = melancholicRegex.containsMatchIn(blob)
        val isHighEnergy = highEnergyRegex.containsMatchIn(blob)
        val isUpbeat = upbeatHappyRegex.containsMatchIn(blob)
        val isChill = chillRegex.containsMatchIn(blob)

        if (isMelancholic && !isHighEnergy && !isUpbeat) return TrackVibe.MELANCHOLIC
        if (isHighEnergy && !isMelancholic && !isChill) return TrackVibe.HIGH_ENERGY
        if (isUpbeat && !isMelancholic && !isChill) return TrackVibe.UPBEAT_HAPPY
        if (isChill && !isHighEnergy && !isUpbeat) return TrackVibe.CHILL_ACOUSTIC

        // 2. Cek regional/kultur spesifik (JP/Anime & K-Pop)
        if (jpScriptRegex.containsMatchIn(blob) || jpArtistOrTagRegex.containsMatchIn(blob)) {
            return TrackVibe.JP_ANIME
        }
        if (krScriptRegex.containsMatchIn(blob) || kpopArtistOrTagRegex.containsMatchIn(blob)) {
            return TrackVibe.KPOP
        }

        if (warmPopRegex.containsMatchIn(blob)) return TrackVibe.WARM_POP

        // 3. Fallback berbasis BPM nyata jika tersedia
        if (bpm != null && bpm > 0f) {
            return when {
                bpm < 84f -> TrackVibe.MELANCHOLIC
                bpm < 102f -> TrackVibe.CHILL_ACOUSTIC
                bpm >= 134f -> TrackVibe.HIGH_ENERGY
                bpm >= 116f -> TrackVibe.UPBEAT_HAPPY
                else -> TrackVibe.WARM_POP
            }
        }
        return TrackVibe.NEUTRAL
    }

    fun compatibilityScore(
        seed: Track,
        candidate: Track,
        seedBpm: Float? = null,
        candidateBpm: Float? = null,
    ): Int {
        val seedVibe = classify(seed, seedBpm)
        val candVibe = classify(candidate, candidateBpm)

        var score = when {
            seedVibe == TrackVibe.NEUTRAL || candVibe == TrackVibe.NEUTRAL -> 0
            seedVibe == candVibe -> 40
            // Pasangan sangat selaras
            (seedVibe == TrackVibe.MELANCHOLIC && candVibe == TrackVibe.CHILL_ACOUSTIC) ||
                (seedVibe == TrackVibe.CHILL_ACOUSTIC && candVibe == TrackVibe.MELANCHOLIC) -> 28
            (seedVibe == TrackVibe.UPBEAT_HAPPY && candVibe == TrackVibe.HIGH_ENERGY) ||
                (seedVibe == TrackVibe.HIGH_ENERGY && candVibe == TrackVibe.UPBEAT_HAPPY) -> 24
            (seedVibe == TrackVibe.WARM_POP && (candVibe == TrackVibe.CHILL_ACOUSTIC || candVibe == TrackVibe.MELANCHOLIC)) ||
                (candVibe == TrackVibe.WARM_POP && (seedVibe == TrackVibe.CHILL_ACOUSTIC || seedVibe == TrackVibe.MELANCHOLIC)) -> 14
            (seedVibe == TrackVibe.WARM_POP && candVibe == TrackVibe.UPBEAT_HAPPY) ||
                (candVibe == TrackVibe.WARM_POP && seedVibe == TrackVibe.UPBEAT_HAPPY) -> 12
            // Guardrail Whiplash Ekstrem: Sad/Chill <-> High Energy / Happy Party
            (seedVibe == TrackVibe.MELANCHOLIC && candVibe == TrackVibe.HIGH_ENERGY) ||
                (seedVibe == TrackVibe.HIGH_ENERGY && candVibe == TrackVibe.MELANCHOLIC) -> -70
            (seedVibe == TrackVibe.MELANCHOLIC && candVibe == TrackVibe.UPBEAT_HAPPY) ||
                (seedVibe == TrackVibe.UPBEAT_HAPPY && candVibe == TrackVibe.MELANCHOLIC) -> -55
            (seedVibe == TrackVibe.CHILL_ACOUSTIC && candVibe == TrackVibe.HIGH_ENERGY) ||
                (seedVibe == TrackVibe.HIGH_ENERGY && candVibe == TrackVibe.CHILL_ACOUSTIC) -> -60
            (seedVibe == TrackVibe.CHILL_ACOUSTIC && candVibe == TrackVibe.UPBEAT_HAPPY) ||
                (seedVibe == TrackVibe.UPBEAT_HAPPY && candVibe == TrackVibe.CHILL_ACOUSTIC) -> -35
            else -> 0
        }

        // Bonus koherensi BPM nyata jika kedua lagu sudah punya BPM terukur
        if (seedBpm != null && seedBpm > 0f && candidateBpm != null && candidateBpm > 0f) {
            val delta = kotlin.math.abs(seedBpm - candidateBpm)
            score += when {
                delta <= 12f -> 22
                delta <= 24f -> 8
                delta >= 45f -> -35
                else -> 0
            }
        }

        // Bonus koherensi aksara/bahasa (JP tetap JP, KR tetap KR)
        val seedBlob = "${seed.title} ${seed.artistName}"
        val candBlob = "${candidate.title} ${candidate.artistName}"
        if (jpScriptRegex.containsMatchIn(seedBlob) && jpScriptRegex.containsMatchIn(candBlob)) {
            score += 20
        }
        if (krScriptRegex.containsMatchIn(seedBlob) && krScriptRegex.containsMatchIn(candBlob)) {
            score += 20
        }

        // Bonus ringan artis yang sama (tetap dibatasi softenArtistStreaks maks 2 berurutan)
        if (SmartQueueFilter.normalizeArtist(seed.artistName) == SmartQueueFilter.normalizeArtist(candidate.artistName) &&
            seed.artistName.isNotBlank()
        ) {
            score += 10
        }

        return score
    }
}

/**
 * Taksonomi Scene/Genre Mupa untuk Taste Profile Engine, Mupa Wrapped DNA,
 * kartu eksplorasi personal (#phonk, #montagem, #anime, dll.), dan Search Intent Router.
 */
enum class MusicScene(
    val label: String,
    val tag: String,
    val searchQuery: String,
    val energyWeight: Int,
    val valenceWeight: Int,
) {
    PHONK_DRIFT("Phonk & Drift", "#phonk", "phonk", 94, 52),
    BRAZILIAN_FUNK_MONTAGEM("Funk & Montagem", "#montagem", "montagem phonk", 96, 62),
    HARDTEKK_HARDSTYLE("Hardtekk & Hardstyle", "#hardtekk", "hardtekk hardstyle", 98, 55),
    JP_ANIME("J-Pop & Anime", "#anime", "anime ost jpop", 72, 68),
    KPOP("K-Pop", "#kpop", "kpop hits", 80, 78),
    INDO_GALAU_INDIE("Pop & Indie Indonesia", "#indogalau", "lagu pop indie indonesia", 32, 26),
    CHILL_LOFI("Chill & Lo-Fi", "#chill", "chill lofi beats", 24, 58),
    HIPHOP_TRAP("Hip-Hop & Trap", "#hiphop", "hip hop trap", 76, 56),
    EDM_ELECTRONIC("EDM & Electronic", "#edm", "edm electronic", 88, 76),
    ROCK_METAL("Rock & Metal", "#rock", "rock metal", 86, 46),
    GLOBAL_POP("Pop Global", "#pop", "pop hits", 66, 72),
    INDIE_ALTERNATIVE("Indie & Alternatif", "#indie", "indie alternative", 58, 50),
    RNB_SOUL("R&B & Soul", "#rnb", "r&b soul", 50, 60),
    JAZZ_CLASSICAL("Jazz & Klasik", "#jazz", "jazz classics", 34, 60),
    LATIN("Latin", "#latin", "latin hits", 80, 76),
    COUNTRY("Country", "#country", "country hits", 58, 62),

    /** Genre tidak diketahui. Tidak ikut dihitung sebagai selera dan tidak pernah ditampilkan sebagai genre. */
    UNKNOWN("Belum dikenal", "", "", 60, 55),
}

/**
 * Klasifikasi scene musik murni Kotlin (0 dependensi Android) + imunitas varian Phonk/Montagem/Anime.
 */
object MupaTasteClassifier {
    private val jpScriptRegex = Regex("""[\u3040-\u309F\u30A0-\u30FF]""")
    private val krScriptRegex = Regex("""[\uAC00-\uD7AF\u1100-\u11FF]""")

    private val montagemFunkRegex = Regex(
        """(?i)(?:\bmontagem\b|\bkrushfunk\b|\bautomotivo\b|\bfunk\s+(?:abnormal|do|de|da|rave|mandela|brazil|br)\b|\bmt?g\b|\bbatid[aã]o\b|\bvoce\s+na\s+mira\b|\btiki\s+tiki\b|\bslxughter\b|\bzxkai\b|\bdj\s+(?:fku|v12|tuff|vgk|joh4n|k3yve|mh|samir)\b|\bntlxsq\b|\bnisvanis\b|\bavenxir\b)""",
    )
    private val phonkArtistRegex = Regex(
        """(?i)(?:\bkordhell\b|\bdvrst\b|\bdxrk\b|\blxst\s*cxntury\b|\bplayaphonk\b|\bmoondeity\b|\bkslv\b|\bhensonn\b|\bsxmpra\b|\binterworld\b|\bmxtilator\b|\bmutilator\b|\beclipser\b|\bpharmacist\b|\bghostface\s+playa\b|\bskavinski\b)""",
    )
    private val phonkTitleRegex = Regex("""(?i)(?:\bphonk\b|\bmurder\s+in\s+my\s+mind\b)""")
    private val hardtekkRegex = Regex("""(?i)(?:\bhardtekk\b|\bhardstyle\b|\bgabber\b|\btekk\b|\bfrenchcore\b|\brawstyle\b)""")

    // Cadangan saat katalog belum ditanya. Nama artis hanya dicocokkan ke artis dan kata genre hanya ke judul/album,
    // jadi "Daft Punk" tidak lagi menjadi rock dan "Future Nostalgia" tidak lagi menjadi hip-hop.
    private class Fallback(val scene: MusicScene, artists: String, words: String) {
        private val artistRegex = Regex("""(?i)(?:^|[^\p{L}\p{N}])(?:$artists)(?:$|[^\p{L}\p{N}])""")
        private val wordRegex = Regex("""(?i)(?:^|[^\p{L}\p{N}])(?:$words)(?:$|[^\p{L}\p{N}])""")
        fun matches(text: String, artist: String) = artistRegex.containsMatchIn(artist) || wordRegex.containsMatchIn(text)
    }

    private val fallbacks = listOf(
        Fallback(
            MusicScene.JP_ANIME,
            """yoasobi|ado|kenshi\s+yonezu|aimer|radwimps|vaundy|official\s+hige.*|king\s+gnu|fujii\s+kaze|creepy\s+nuts|mrs\.?\s*green\s+apple|yuuri|back\s+number|imase""",
            """anime|j-?pop|j-?rock|suzume|yoru\s+ni|movie\s+ver""",
        ),
        Fallback(
            MusicScene.KPOP,
            """bts|blackpink|newjeans|aespa|ive|le\s+sserafim|twice|stray\s+kids|seventeen|enhypen|txt|itzy|illit|babymonster|jungkook|jung\s+kook|taeyeon|exo|nct.*|red\s+velvet|bigbang|day6|girls'?\s+generation""",
            """k-?pop""",
        ),
        Fallback(
            MusicScene.INDO_GALAU_INDIE,
            """juicy\s+luicy|tulus|hindia|\.?feast|noah|fourtwnty|nadin\s+amizah|pamungkas|fiersa\s+besari|mahalini|tiara\s+andini|lyodra|bernadya|sal\s+priadi|feb[iy]\s+putri|yura\s+yunita|rizky\s+febian|sheila\s+on\s+7|dewa\s*19|for\s+revenge|payung\s+teduh""",
            """galau""",
        ),
        Fallback(
            MusicScene.CHILL_LOFI,
            """yung\s+kai|lofi\s+girl""",
            """lo-?fi|chillhop""",
        ),
        Fallback(
            MusicScene.RNB_SOUL,
            """keshi|joji|frank\s+ocean|sza|the\s+weeknd|daniel\s+caesar""",
            """r&b""",
        ),
        Fallback(
            MusicScene.HIPHOP_TRAP,
            """travis\s+scott|playboi\s+carti|kendrick\s+lamar|kanye\s+west|drake|metro\s+boomin|21\s+savage|young\s+thug|eminem|juice\s+wrld|xxxtentacion|a\${'$'}ap\s+rocky""",
            """hip-?hop""",
        ),
        Fallback(
            MusicScene.ROCK_METAL,
            """linkin\s+park|bring\s+me\s+the\s+horizon|metallica|nirvana|radiohead|arctic\s+monkeys|green\s+day|my\s+chemical\s+romance|slipknot|queen|sleep\s+token""",
            """metalcore|post-?rock""",
        ),
        Fallback(
            MusicScene.EDM_ELECTRONIC,
            """alan\s+walker|marshmello|avicii|martin\s+garrix|skrillex|calvin\s+harris|daft\s+punk|deadmau5|zedd""",
            """edm|techno|dubstep|dnb|drum\s+(?:and|&)\s+bass""",
        ),
    )
    private val phonkOfficialVariantRegex = Regex(
        """(?i)(?:\bmontagem\b|\bphonk\b|\bfunk\b|\bkrushfunk\b|\bhardtekk\b|\bhardstyle\b|\bautomotivo\b|\bmovie\s+ver\b|\b(?:ultra|super)\s+slowed\b)""",
    )

    fun isPhonkOrOfficialVariantTitle(title: String): Boolean =
        phonkOfficialVariantRegex.containsMatchIn(title)

    fun isPhonkSceneQuery(query: String): Boolean =
        montagemFunkRegex.containsMatchIn(query) ||
            phonkTitleRegex.containsMatchIn(query) ||
            phonkArtistRegex.containsMatchIn(query) ||
            hardtekkRegex.containsMatchIn(query) ||
            phonkOfficialVariantRegex.containsMatchIn(query)

    fun isPhonkArtist(artist: String): Boolean = phonkArtistRegex.containsMatchIn(artist)

    /** Urutan: pilihan pengguna, kata yang pasti di judul, katalog ([GenreIndex]), aksara, lalu daftar cadangan. */
    fun classifyScene(title: String, artist: String, album: String? = null): MusicScene {
        val catalog = GenreIndex.sceneOf(title, artist)
        if (catalog != null && GenreIndex.isPinned(artist)) return catalog
        val text = "$title ${album.orEmpty()}"
        val all = "$text $artist"
        return when {
            montagemFunkRegex.containsMatchIn(all) -> MusicScene.BRAZILIAN_FUNK_MONTAGEM
            phonkTitleRegex.containsMatchIn(text) || phonkArtistRegex.containsMatchIn(artist) -> MusicScene.PHONK_DRIFT
            hardtekkRegex.containsMatchIn(all) -> MusicScene.HARDTEKK_HARDSTYLE
            catalog != null -> catalog
            krScriptRegex.containsMatchIn(all) -> MusicScene.KPOP
            jpScriptRegex.containsMatchIn(all) -> MusicScene.JP_ANIME
            else -> fallbacks.firstOrNull { it.matches(text, artist) }?.scene
                ?: if (IndonesianTitles.wordCount(title) >= 2) MusicScene.INDO_GALAU_INDIE else MusicScene.UNKNOWN
        }
    }
}

/**
 * Snapshot ringan profil selera pengguna lintas modul (diisi oleh ListeningStatsRepository, dibaca Search/Radio).
 */
object MupaTasteSignalHolder {
    @Volatile
    var topSceneNames: Set<String> = emptySet()

    @Volatile
    var topArtistNamesLower: Set<String> = emptySet()

    @Volatile
    var prefersSlowedOrSpedUp: Boolean = false
}
