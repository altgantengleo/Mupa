package com.xeno.mupa.data.brain

import kotlinx.serialization.Serializable
import java.util.Calendar
import kotlin.math.ln
import kotlin.math.pow

enum class MupaBrainSurface {
    HOME_PICKS,
    AUTO_QUEUE,
    DISCOVER,
}

enum class MupaTimeSlot {
    MORNING,
    AFTERNOON,
    EVENING,
    LATE_NIGHT,
    ;

    companion object {
        fun fromTimestamp(epochMs: Long): MupaTimeSlot {
            val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
            return when (cal.get(Calendar.HOUR_OF_DAY)) {
                in 5..11 -> MORNING
                in 12..16 -> AFTERNOON
                in 17..21 -> EVENING
                else -> LATE_NIGHT
            }
        }
    }
}

@Serializable
data class MupaArtistAffinity(
    var score: Double = 0.0,
    var plays: Int = 0,
    var lastPlayedMs: Long = 0L,
    var liked: Boolean = false,
    var displayName: String = "",
)

@Serializable
data class MupaTrackStampMeta(
    val trackId: String,
    val title: String,
    val artistKey: String,
    val artistDisplay: String,
    val artworkUrl: String? = null,
    val genreTag: String? = null,
)

@Serializable
data class MupaBrainState(
    var backfilled: Boolean = false,
    var totalPlays: Int = 0,
    var discoveryAppetite: Double = 0.50,
    var lastRotationDecayMs: Long = 0L,
    val artistAffinity: MutableMap<String, MupaArtistAffinity> = LinkedHashMap(),
    val recentRotation: MutableMap<String, Double> = LinkedHashMap(),
    val trackPlayStamps: MutableMap<String, MutableList<Long>> = LinkedHashMap(),
    val trackMeta: MutableMap<String, MupaTrackStampMeta> = LinkedHashMap(),
    val artistCooc: MutableMap<String, Double> = LinkedHashMap(),
    val genreAffinity: MutableMap<String, Double> = LinkedHashMap(),
    val timeBuckets: MutableMap<String, MutableMap<String, Double>> = LinkedHashMap(),
    val seenArtists: MutableSet<String> = LinkedHashSet(),
    val dislikedArtists: MutableMap<String, Long> = LinkedHashMap(),
    val blockedArtists: MutableSet<String> = LinkedHashSet(),
)

data class MupaBrainSignal(
    val trackId: String,
    val title: String,
    val artistDisplay: String,
    val artworkUrl: String? = null,
    val genreTag: String? = null,
    val playedFraction: Double = 0.0,
    val isExplicitFavorite: Boolean = false,
) {
    val artistKey: String get() = MupaBrainLearner.normalizeArtistKey(artistDisplay)
}

data class MupaRankCandidate(
    val trackId: String,
    val artistDisplay: String,
    val genreTag: String? = null,
) {
    val artistKey: String get() = MupaBrainLearner.normalizeArtistKey(artistDisplay)
}

data class MupaDailyMixCluster(
    val id: String,
    val title: String,
    val subtitle: String,
    val artistNames: List<String>,
    val seedTrackIds: List<String>,
    val coverArtworkUrls: List<String>,
)

internal object MupaBrainParams {
    val MILESTONES = listOf(0.15, 0.50, 0.90)
    const val COUNT_MILESTONE = 0.50
    const val ALPHA_LONG = 0.14
    const val ALPHA_MED = 0.28
    const val LIKE_SCORE_FLOOR = 0.80
    const val ROTATION_DECAY_PER_DAY = 0.88
    const val ROTATION_PRUNE_FLOOR = 0.02
    const val SESSION_GAP_MS = 45L * 60_000L
    const val DISLIKE_COOLDOWN_MS = 7L * 86_400_000L
    const val DISLIKE_SCORE_FACTOR = 0.35
    const val DISLIKE_COOLDOWN_MULTIPLIER = 0.18
    const val DISCOVERY_NEUTRAL = 0.50
    const val APPETITE_REGRESS = 0.03
    const val APPETITE_NOVEL_BONUS = 0.08
    const val APPETITE_DISLIKE_NUDGE = 0.06
    const val APPETITE_MIN = 0.15
    const val APPETITE_MAX = 0.90
    const val ACT_DECAY = 0.50
    const val ACT_DT_FLOOR_HOURS = 0.25
    const val MAX_STAMPS_PER_TRACK = 16
    const val MAX_TRACK_META = 320
    const val MAX_COOC_EDGES = 480
    const val CONTEXT_CONFIDENCE_K = 6.0
    const val ADJACENT_GENRE_THRESHOLD = 0.22
    const val COOC_ANCHOR_ARTISTS = 8
    const val MAX_CONSECUTIVE_ARTIST_HOME = 2
    const val MAX_CONSECUTIVE_ARTIST_QUEUE = 1
}

/**
 * Pure Kotlin learner untuk Mupa Brain (0 Android/IO dependency):
 * - Seek-immune milestone learning (15% seen, 50% counted, 90% full).
 * - Lazy daily rotation decay (0 background worker).
 * - Co-listening edge graph untuk auto Daily Mix.
 * - Reversible dislike cooldown -> block escalation pada klik ke-2.
 */
object MupaBrainLearner {

    fun normalizeArtistKey(raw: String): String {
        val primary = raw
            .lowercase()
            .replace(Regex("\\s*(feat\\.?|ft\\.?|featuring|&|,|x)\\s+.*$"), "")
            .replace(Regex("[^a-z0-9\\p{L}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return primary.ifBlank { raw.trim().lowercase() }
    }

    fun pairKey(a: String, b: String): String = if (a <= b) "$a|$b" else "$b|$a"

    fun ema(current: Double, target: Double, alpha: Double): Double =
        (current + (target - current) * alpha).coerceIn(0.0, 1.0)

    fun newlyCrossed(prevFraction: Double, nextFraction: Double): List<Double> =
        MupaBrainParams.MILESTONES.filter { prevFraction < it && it <= nextFraction }

    private fun milestoneWeight(milestone: Double): Double = when {
        milestone >= 0.90 -> 1.00
        milestone >= 0.50 -> 0.70
        else -> 0.35
    }

    fun applySignal(
        state: MupaBrainState,
        signal: MupaBrainSignal,
        nowMs: Long,
        coArtistKey: String?,
    ): Boolean {
        decayRotationIfDue(state, nowMs)
        val artist = signal.artistKey
        if (artist.isBlank()) return false

        val crossed = if (signal.isExplicitFavorite) {
            emptyList()
        } else {
            newlyCrossed(0.0, signal.playedFraction.coerceIn(0.0, 1.0))
        }
        val wasNovel = artist !in state.seenArtists

        for (m in crossed) {
            if (m >= 0.15) state.seenArtists.add(artist)
            val entry = state.artistAffinity.getOrPut(artist) { MupaArtistAffinity() }
            entry.score = ema(entry.score, milestoneWeight(m), MupaBrainParams.ALPHA_LONG)
            entry.lastPlayedMs = nowMs
            if (signal.artistDisplay.isNotBlank()) entry.displayName = signal.artistDisplay
        }

        val counted = crossed.any { it >= MupaBrainParams.COUNT_MILESTONE } || signal.isExplicitFavorite
        if (counted) {
            pushPlayStamp(state, signal.trackId, nowMs)
            if (signal.trackId.isNotBlank()) {
                state.trackMeta[signal.trackId] = MupaTrackStampMeta(
                    trackId = signal.trackId,
                    title = signal.title,
                    artistKey = artist,
                    artistDisplay = signal.artistDisplay,
                    artworkUrl = signal.artworkUrl,
                    genreTag = signal.genreTag?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
                )
            }

            val entry = state.artistAffinity.getOrPut(artist) { MupaArtistAffinity() }
            entry.plays += 1
            entry.lastPlayedMs = nowMs
            if (signal.artistDisplay.isNotBlank()) entry.displayName = signal.artistDisplay
            if (signal.isExplicitFavorite) {
                entry.liked = true
                entry.score = maxOf(entry.score, MupaBrainParams.LIKE_SCORE_FLOOR)
            }

            state.recentRotation[artist] = ema(state.recentRotation[artist] ?: 0.0, 1.0, MupaBrainParams.ALPHA_MED)
            state.seenArtists.add(artist)
            state.totalPlays += 1
            updateDiscoveryAppetite(state, wasNovel)

            val normGenre = signal.genreTag?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (normGenre != null) {
                state.genreAffinity[normGenre] = ema(state.genreAffinity[normGenre] ?: 0.0, 1.0, MupaBrainParams.ALPHA_LONG)
                val slotName = MupaTimeSlot.fromTimestamp(nowMs).name
                val bucket = state.timeBuckets.getOrPut(slotName) { LinkedHashMap() }
                bucket[normGenre] = (bucket[normGenre] ?: 0.0) + 1.0
            }

            if (!coArtistKey.isNullOrBlank() && coArtistKey != artist) {
                val pk = pairKey(artist, coArtistKey)
                state.artistCooc[pk] = (state.artistCooc[pk] ?: 0.0) + 1.0
            }

            // Mendengarkan secara sadar memaafkan dislike sementara (tetapi tidak membuka blokir permanen)
            state.dislikedArtists.remove(artist)
        }

        prune(state)
        return counted
    }

    fun decayRotationIfDue(state: MupaBrainState, nowMs: Long) {
        if (state.lastRotationDecayMs <= 0L) {
            state.lastRotationDecayMs = nowMs
            return
        }
        val elapsedDays = (nowMs - state.lastRotationDecayMs) / 86_400_000L
        if (elapsedDays <= 0L) return
        val factor = MupaBrainParams.ROTATION_DECAY_PER_DAY.pow(elapsedDays.toDouble())
        val iter = state.recentRotation.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val decayed = e.value * factor
            if (decayed < MupaBrainParams.ROTATION_PRUNE_FLOOR) iter.remove() else e.setValue(decayed)
        }
        state.lastRotationDecayMs = nowMs
    }

    fun applyDislike(state: MupaBrainState, artistDisplay: String, nowMs: Long): Boolean {
        val key = normalizeArtistKey(artistDisplay)
        if (key.isBlank()) return false
        if (key in state.blockedArtists) return true
        val prevDislike = state.dislikedArtists[key]
        if (prevDislike != null && nowMs - prevDislike < MupaBrainParams.DISLIKE_COOLDOWN_MS) {
            blockArtist(state, key)
            return true // escalated to permanent block
        }
        state.dislikedArtists[key] = nowMs
        state.artistAffinity[key]?.let {
            it.score = (it.score * MupaBrainParams.DISLIKE_SCORE_FACTOR).coerceIn(0.0, 1.0)
            it.liked = false
        }
        state.recentRotation.remove(key)
        state.discoveryAppetite = (state.discoveryAppetite - MupaBrainParams.APPETITE_DISLIKE_NUDGE)
            .coerceIn(MupaBrainParams.APPETITE_MIN, MupaBrainParams.APPETITE_MAX)
        return false
    }

    fun blockArtist(state: MupaBrainState, artistKeyOrName: String) {
        val key = normalizeArtistKey(artistKeyOrName)
        if (key.isBlank()) return
        state.blockedArtists.add(key)
        state.dislikedArtists.remove(key)
        state.recentRotation.remove(key)
        state.artistAffinity[key]?.let {
            it.liked = false
            it.score = 0.0
        }
    }

    fun unblockArtist(state: MupaBrainState, artistKeyOrName: String) {
        val key = normalizeArtistKey(artistKeyOrName)
        if (key.isBlank()) return
        state.blockedArtists.remove(key)
        state.dislikedArtists.remove(key)
    }

    fun hiddenArtistKeys(state: MupaBrainState, nowMs: Long): Set<String> {
        val out = LinkedHashSet<String>(state.blockedArtists)
        state.dislikedArtists.forEach { (k, ts) ->
            if (nowMs - ts < MupaBrainParams.DISLIKE_COOLDOWN_MS) out.add(k)
        }
        return out
    }

    private fun pushPlayStamp(state: MupaBrainState, trackId: String, nowMs: Long) {
        if (trackId.isBlank()) return
        val list = state.trackPlayStamps.getOrPut(trackId) { ArrayList() }
        list.add(nowMs)
        if (list.size > MupaBrainParams.MAX_STAMPS_PER_TRACK) {
            val dropCount = list.size - MupaBrainParams.MAX_STAMPS_PER_TRACK
            repeat(dropCount) { list.removeAt(0) }
        }
    }

    private fun updateDiscoveryAppetite(state: MupaBrainState, wasNovel: Boolean) {
        var appetite = state.discoveryAppetite
        appetite += (MupaBrainParams.DISCOVERY_NEUTRAL - appetite) * MupaBrainParams.APPETITE_REGRESS
        if (wasNovel) appetite += MupaBrainParams.APPETITE_NOVEL_BONUS
        state.discoveryAppetite = appetite.coerceIn(MupaBrainParams.APPETITE_MIN, MupaBrainParams.APPETITE_MAX)
    }

    private fun prune(state: MupaBrainState) {
        if (state.trackMeta.size > MupaBrainParams.MAX_TRACK_META) {
            val keep = state.trackPlayStamps.entries
                .sortedByDescending { it.value.lastOrNull() ?: 0L }
                .take(MupaBrainParams.MAX_TRACK_META)
                .map { it.key }
                .toHashSet()
            state.trackMeta.keys.retainAll(keep)
            state.trackPlayStamps.keys.retainAll(keep)
        }
        if (state.artistCooc.size > MupaBrainParams.MAX_COOC_EDGES) {
            val keep = state.artistCooc.entries
                .sortedByDescending { it.value }
                .take(MupaBrainParams.MAX_COOC_EDGES)
                .map { it.key }
                .toHashSet()
            state.artistCooc.keys.retainAll(keep)
        }
    }
}

/**
 * Pure read-side ACT-R & 7-factor reranker + anti-monopoli artis (`spreadArtists`).
 */
object MupaBrainRanker {

    private data class SurfaceWeights(
        val fam: Double,
        val act: Double,
        val rot: Double,
        val prox: Double,
        val cooc: Double,
        val ctx: Double,
        val discovery: Double,
    )

    private fun weightsFor(surface: MupaBrainSurface): SurfaceWeights = when (surface) {
        MupaBrainSurface.HOME_PICKS -> SurfaceWeights(0.50, 0.35, 0.25, 0.10, 0.15, 0.15, 0.05)
        MupaBrainSurface.AUTO_QUEUE -> SurfaceWeights(0.35, 0.20, 0.20, 0.15, 0.25, 0.20, 0.25)
        MupaBrainSurface.DISCOVER -> SurfaceWeights(0.15, 0.05, 0.10, 0.20, 0.20, 0.08, 0.60)
    }

    private fun squash(x: Double): Double = x / (1.0 + x)

    /** ACT-R base-level activation: ln(Σ dt_hours^-0.5), clamped >= 0. */
    fun baseLevelActivation(state: MupaBrainState, trackId: String, nowMs: Long): Double {
        val stamps = state.trackPlayStamps[trackId] ?: return 0.0
        var sum = 0.0
        for (ts in stamps) {
            val dtHours = ((nowMs - ts) / 3_600_000.0).coerceAtLeast(MupaBrainParams.ACT_DT_FLOOR_HOURS)
            sum += dtHours.pow(-MupaBrainParams.ACT_DECAY)
        }
        if (sum <= 0.0) return 0.0
        return maxOf(ln(sum), 0.0)
    }

    fun isInDislikeCooldown(state: MupaBrainState, artistKey: String, nowMs: Long): Boolean {
        val ts = state.dislikedArtists[artistKey] ?: return false
        return nowMs - ts < MupaBrainParams.DISLIKE_COOLDOWN_MS
    }

    private fun topAnchorArtists(state: MupaBrainState, limit: Int): List<String> =
        state.artistAffinity.entries
            .filter { it.key !in state.blockedArtists && it.value.score > 0.0 }
            .sortedByDescending { it.value.score * 0.7 + (state.recentRotation[it.key] ?: 0.0) * 0.3 }
            .take(limit)
            .map { it.key }

    private fun coocScore(state: MupaBrainState, artistKey: String, anchors: List<String>): Double {
        if (artistKey.isBlank() || state.artistCooc.isEmpty()) return 0.0
        var best = 0.0
        for (anchor in anchors) {
            if (anchor == artistKey) continue
            val w = state.artistCooc[MupaBrainLearner.pairKey(artistKey, anchor)] ?: continue
            best = maxOf(best, squash(w))
        }
        return best
    }

    private fun contextScore(state: MupaBrainState, slot: MupaTimeSlot, genreTag: String?): Double {
        val g = genreTag?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return 0.0
        val hist = state.timeBuckets[slot.name] ?: return 0.0
        val total = hist.values.sum()
        if (total <= 0.0) return 0.0
        val share = (hist[g] ?: 0.0) / total
        val confidence = total / (total + MupaBrainParams.CONTEXT_CONFIDENCE_K)
        return share * confidence
    }

    /** Mengembalikan urutan indeks baru (hard-drop blocked, sink dislike cooldown, spread artis). */
    fun rankIndices(
        state: MupaBrainState,
        candidates: List<MupaRankCandidate>,
        surface: MupaBrainSurface,
        nowMs: Long,
    ): List<Int> {
        if (candidates.size <= 1) {
            return candidates.indices.filterNot { candidates[it].artistKey in state.blockedArtists }
        }
        // Cold brain pass-through (tetap hormati blockedArtists)
        if (state.totalPlays == 0 && state.artistAffinity.isEmpty()) {
            return candidates.indices.filterNot { candidates[it].artistKey in state.blockedArtists }
        }

        val w = weightsFor(surface)
        val slot = MupaTimeSlot.fromTimestamp(nowMs)
        val anchors = topAnchorArtists(state, MupaBrainParams.COOC_ANCHOR_ARTISTS)

        val scores = candidates.map { c ->
            val artist = c.artistKey
            val fam = state.artistAffinity[artist]?.score ?: 0.0
            val act = squash(baseLevelActivation(state, c.trackId, nowMs))
            val rot = (state.recentRotation[artist] ?: 0.0).coerceIn(0.0, 1.0)
            val normGenre = c.genreTag?.trim()?.lowercase()
            val prox = (normGenre?.let { state.genreAffinity[it] } ?: 0.0).coerceIn(0.0, 1.0)
            val cooc = coocScore(state, artist, anchors)
            val ctx = contextScore(state, slot, normGenre)
            val novel = if (artist.isBlank() || artist in state.seenArtists) 0.0 else 1.0
            val adjacentBoost = if (novel > 0.0 && (cooc > 0.0 || prox > MupaBrainParams.ADJACENT_GENRE_THRESHOLD)) 1.25 else 1.0
            val discovery = w.discovery * novel * state.discoveryAppetite * adjacentBoost
            val base = w.fam * fam + w.act * act + w.rot * rot + w.prox * prox + w.cooc * cooc + w.ctx * ctx + discovery
            val mult = if (isInDislikeCooldown(state, artist, nowMs)) MupaBrainParams.DISLIKE_COOLDOWN_MULTIPLIER else 1.0
            base * mult
        }

        val sorted = candidates.indices
            .filterNot { candidates[it].artistKey in state.blockedArtists }
            .sortedWith(compareByDescending<Int> { scores[it] }.thenBy { it })

        val (suppressed, primary) = sorted.partition { isInDislikeCooldown(state, candidates[it].artistKey, nowMs) }
        val maxConsecutive = if (surface == MupaBrainSurface.AUTO_QUEUE) {
            MupaBrainParams.MAX_CONSECUTIVE_ARTIST_QUEUE
        } else {
            MupaBrainParams.MAX_CONSECUTIVE_ARTIST_HOME
        }
        return spreadArtists(primary + suppressed, candidates, maxConsecutive)
    }

    internal fun spreadArtists(
        order: List<Int>,
        candidates: List<MupaRankCandidate>,
        maxConsecutive: Int,
    ): List<Int> {
        if (order.size <= maxConsecutive) return order
        val remaining = ArrayList(order)
        val result = ArrayList<Int>(order.size)
        var lastArtist = ""
        var runLength = 0

        while (remaining.isNotEmpty()) {
            val pickPos = remaining.indexOfFirst { idx ->
                val a = candidates[idx].artistKey
                a.isBlank() || a != lastArtist || runLength < maxConsecutive
            }.takeIf { it >= 0 } ?: 0

            val chosen = remaining.removeAt(pickPos)
            result.add(chosen)
            val a = candidates[chosen].artistKey
            if (a.isNotBlank() && a == lastArtist) {
                runLength++
            } else {
                lastArtist = a
                runLength = 1
            }
        }
        return result
    }
}

/**
 * Generator "Daily Mix" 100% on-device dari graf co-listening user (tanpa API genre).
 */
object MupaDailyMixGenerator {
    private const val MAX_CANDIDATE_ARTISTS = 24
    private const val CLUSTER_MAX_ARTISTS = 5
    private const val MIN_COOC_WEIGHT = 1.0
    private const val SEEDS_PER_MIX = 4

    fun generate(
        state: MupaBrainState,
        nowMs: Long,
        maxMixes: Int = 4,
    ): List<MupaDailyMixCluster> {
        if (state.trackMeta.isEmpty()) return emptyList()
        val cap = maxMixes.coerceIn(1, 6)

        val artistsWithTracks = state.trackMeta.values
            .mapNotNullTo(HashSet()) { it.artistKey.takeIf { k -> k.isNotBlank() } }

        val candidates = state.artistAffinity.entries
            .filter { it.key in artistsWithTracks && it.key !in state.blockedArtists }
            .sortedByDescending { it.value.score * 0.65 + (state.recentRotation[it.key] ?: 0.0) * 0.35 }
            .take(MAX_CANDIDATE_ARTISTS)
            .map { it.key }

        val assigned = HashSet<String>()
        val usedSeedIds = HashSet<String>()
        val mixes = ArrayList<MupaDailyMixCluster>()

        // 1. Klaster dari graf co-listening
        if (state.artistCooc.isNotEmpty()) {
            for (anchor in candidates) {
                if (mixes.size >= cap) break
                if (anchor in assigned) continue
                assigned.add(anchor)

                val neighbors = candidates
                    .filter { it != anchor && it !in assigned }
                    .mapNotNull { other ->
                        state.artistCooc[MupaBrainLearner.pairKey(anchor, other)]
                            ?.takeIf { it >= MIN_COOC_WEIGHT }
                            ?.let { other to it }
                    }
                    .sortedByDescending { it.second }
                    .take(CLUSTER_MAX_ARTISTS - 1)
                    .map { it.first }

                neighbors.forEach { assigned.add(it) }
                val cluster = listOf(anchor) + neighbors
                if (cluster.size < 2) continue

                val seedIds = ArrayList<String>(SEEDS_PER_MIX)
                val artistDisplays = ArrayList<String>(CLUSTER_MAX_ARTISTS)
                val artworks = ArrayList<String>(4)

                for (artistKey in cluster) {
                    val topMeta = state.trackMeta.values
                        .filter { it.artistKey == artistKey }
                        .maxByOrNull { MupaBrainRanker.baseLevelActivation(state, it.trackId, nowMs) }
                        ?: continue
                    if (topMeta.artistDisplay.isNotBlank() && topMeta.artistDisplay !in artistDisplays) {
                        artistDisplays.add(topMeta.artistDisplay)
                    }
                    if (seedIds.size < SEEDS_PER_MIX) {
                        seedIds.add(topMeta.trackId)
                        usedSeedIds.add(topMeta.trackId)
                    }
                    topMeta.artworkUrl?.takeIf { it.isNotBlank() && it !in artworks && artworks.size < 4 }?.let { artworks.add(it) }
                }

                if (seedIds.isEmpty()) continue
                val mixNum = mixes.size + 1
                val subtitle = artistDisplays.take(3).joinToString(" · ").ifBlank { "Campuran Personal" }
                mixes.add(
                    MupaDailyMixCluster(
                        id = "mupa_daily_mix_$mixNum",
                        title = "Daily Mix $mixNum",
                        subtitle = subtitle,
                        artistNames = artistDisplays,
                        seedTrackIds = seedIds,
                        coverArtworkUrls = artworks,
                    ),
                )
            }
        }

        // 2. Lengkapi hingga 3 mix berbeda saat graf masih menghangat agar Beranda tidak hanya menampilkan 1 kartu
        val nonBlockedTracks = state.trackMeta.values
            .filter { it.artistKey !in state.blockedArtists }
        if (mixes.size < minOf(3, cap) && nonBlockedTracks.size >= 3) {
            fun addSupplementalMix(title: String, pool: List<MupaTrackStampMeta>) {
                if (mixes.size >= cap) return
                val picked = ArrayList<MupaTrackStampMeta>(SEEDS_PER_MIX)
                val seenArt = HashSet<String>()
                for (m in pool) {
                    if (picked.size >= SEEDS_PER_MIX) break
                    if (m.trackId in usedSeedIds && pool.size > SEEDS_PER_MIX) continue
                    if (m.artistKey in seenArt && pool.size > SEEDS_PER_MIX) continue
                    picked.add(m)
                    seenArt.add(m.artistKey)
                }
                if (picked.size < 2) {
                    for (m in pool) {
                        if (picked.size >= SEEDS_PER_MIX) break
                        if (picked.none { it.trackId == m.trackId }) picked.add(m)
                    }
                }
                if (picked.size < 2) return
                picked.forEach { usedSeedIds.add(it.trackId) }
                val artists = picked.map { it.artistDisplay }.filter { it.isNotBlank() }.distinct()
                val arts = picked.mapNotNull { it.artworkUrl?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                val idx = mixes.size + 1
                mixes.add(
                    MupaDailyMixCluster(
                        id = "mupa_daily_mix_$idx",
                        title = title,
                        subtitle = artists.take(3).joinToString(" · ").ifBlank { "Pilihan Mupa Brain" },
                        artistNames = artists,
                        seedTrackIds = picked.map { it.trackId },
                        coverArtworkUrls = arts,
                    ),
                )
            }

            val byActR = nonBlockedTracks.sortedByDescending { MupaBrainRanker.baseLevelActivation(state, it.trackId, nowMs) }
            val byLiked = nonBlockedTracks.sortedByDescending {
                val aff = state.artistAffinity[it.artistKey]
                (if (aff?.liked == true) 2.0 else 0.0) + (aff?.score ?: 0.0)
            }
            val byGenreMix = nonBlockedTracks.sortedByDescending {
                (it.genreTag?.let { g -> state.genreAffinity[g] } ?: 0.0) +
                    (state.recentRotation[it.artistKey] ?: 0.0) * 0.5
            }

            if (mixes.size < minOf(3, cap)) addSupplementalMix("Putaran Terkini", byActR)
            if (mixes.size < minOf(3, cap)) addSupplementalMix("Favorit & Vibe", byLiked)
            if (mixes.size < minOf(3, cap)) addSupplementalMix("Eksplorasi Santai", byGenreMix)
        }

        return mixes
    }
}
