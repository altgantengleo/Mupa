package com.xeno.mupa.data.lyrics

import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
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
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Mupa v3.9.0 — Mesin Romanisasi Akurat (Opsi A — 0 MB Bloat APK):
 * - Online Transliterate (`dt=rm`, gratis 0 API key) membaca penuh seluruh Kanji Jepang,
 *   liaison/batchim Hangul Korea, & Pinyin Mandarin dengan cache memori per lagu.
 * - Fallback 100% Offline instan untuk Hangul & Kana (termasuk partikel kontekstual).
 */
object MupaLyricsRomanizer {

    private const val DELIMITER = "\n@@@\n"
    private const val MAX_BATCH_CHARS = 1_200
    private const val MAX_CACHE_ENTRIES = 64
    private val onlineCache = ConcurrentHashMap<String, List<String?>>()

    @Volatile
    private var sharedClient: OkHttpClient? = null

    fun attachHttpClient(baseClient: OkHttpClient) {
        sharedClient = baseClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    private val hangulInitials = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss",
        "", "j", "jj", "ch", "k", "t", "p", "h",
    )
    private val hangulMedials = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae",
        "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i",
    )
    private val hangulFinals = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "l", "l", "l", "l", "l", "l", "l",
        "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t",
    )
    // Liaison (연음) saat batchim diikuti huruf vokal (ㅇ): bunyi akhir mengalir ke suku kata berikutnya
    private val hangulLiaisonNextInitial = arrayOf(
        "", "g", "kk", "s", "n", "j", "h", "d", "r", "g", "m", "b", "s", "t", "p", "h",
        "m", "b", "s", "s", "ss", "", "j", "ch", "k", "t", "p", "h",
    )
    private val hangulLiaisonRemainFinal = arrayOf(
        "", "", "", "k", "", "n", "n", "", "", "l", "l", "l", "l", "l", "l", "l",
        "", "", "p", "", "", "ng", "", "", "", "", "", "",
    )

    private val kanaDigraphs = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo",
        "てぃ" to "ti", "でぃ" to "di", "ヴぁ" to "va", "ヴぃ" to "vi", "ヴぇ" to "ve", "ヴぉ" to "vo",
    )

    private val kanaSingle = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "wo", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo", 'ヴ' to "vu",
    )

    // Kamus ringkas Kanji lirik J-Pop/Anime paling sering muncul (RADWIMPS, YOASOBI, Ado, dll.)
    private val commonLyricKanji = mapOf(
        "世界" to "sekai", "未来" to "mirai", "運命" to "unmei", "時間" to "jikan",
        "名前" to "namae", "笑顔" to "egao", "約束" to "yakusoku", "季節" to "kisetsu",
        "奇跡" to "kiseki", "記憶" to "kioku", "孤独" to "kodoku", "永遠" to "eien",
        "瞬間" to "shunkan", "言葉" to "kotoba", "太陽" to "taiyou", "星空" to "hoshizora",
        "夜空" to "yozora", "本当" to "hontou", "大事" to "daiji", "一緒" to "issho",
        "愛" to "ai", "恋" to "koi", "君" to "kimi", "僕" to "boku", "私" to "watashi",
        "俺" to "ore", "心" to "kokoro", "夢" to "yume", "空" to "sora", "星" to "hoshi",
        "夜" to "yoru", "朝" to "asa", "光" to "hikari", "影" to "kage", "風" to "kaze",
        "雨" to "ame", "雪" to "yuki", "花" to "hana", "海" to "umi", "涙" to "namida",
        "声" to "koe", "手" to "te", "目" to "me", "瞳" to "hitomi", "時" to "toki",
        "今" to "ima", "明日" to "ashita", "昨日" to "kinou", "今日" to "kyou",
        "誰" to "dare", "何" to "nani", "一人" to "hitori", "二人" to "futari",
        "神" to "kami", "人" to "hito", "日" to "hi", "月" to "tsuki", "歌" to "uta",
        "音" to "oto", "色" to "iro", "道" to "michi", "街" to "machi", "夏" to "natsu",
        "冬" to "fuyu", "春" to "haru", "秋" to "aki", "胸" to "mune", "顔" to "kao",
        "中" to "naka", "上" to "ue", "下" to "shita", "前" to "mae", "後" to "ato",
        "見" to "mi", "聞" to "ki", "言" to "i", "思" to "omo", "知" to "shi",
        "忘" to "wasu", "泣" to "na", "笑" to "wara", "走" to "hashi", "飛" to "to",
        "消" to "ki", "残" to "noko", "探" to "saga", "届" to "todo", "守" to "mamo",
        "信" to "shin", "生" to "i", "死" to "shi", "終" to "owa", "始" to "haji",
    )

    fun hasRomanizableScript(lines: List<LyricsLine>): Boolean =
        lines.any { containsJapaneseOrKorean(it.text) }

    fun containsJapaneseOrKorean(text: String): Boolean = text.any { ch ->
        val c = ch.code
        c in 0x3040..0x30FF || c in 0xAC00..0xD7A3 || c in 0x4E00..0x9FFF
    }

    /**
     * Romanisasi akurat penuh via Google Transliterate (`dt=rm`, 0 API key, 0 MB bloat APK).
     * Mengembalikan pembacaan akurat untuk seluruh Kanji Jepang, Hangul Korea, & Pinyin Mandarin,
     * dengan fallback otomatis ke mesin offline bila jaringan bermasalah.
     */
    suspend fun romanizeLinesOnline(lines: List<LyricsLine>): Result<List<String?>> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext Result.success(emptyList())
        val cacheKey = "${lines.size}|${lines.joinToString("\u0001") { it.text }.hashCode()}"
        onlineCache[cacheKey]?.let { return@withContext Result.success(it) }
        // v5.8.0: Cek romaji offline permanen (0 ms, Kanji/Hangul/Pinyin tetap akurat di Mode Pesawat!)
        OfflineLyricsStore.activeInstance?.readRomajiByLines(lines)?.let { offlineHit ->
            onlineCache[cacheKey] = offlineHit
            return@withContext Result.success(offlineHit)
        }

        runSuspendCatching {
            val out = MutableList<String?>(lines.size) { null }
            val targetIndices = lines.indices.filter { containsJapaneseOrKorean(lines[it].text) }
            if (targetIndices.isEmpty()) {
                onlineCache[cacheKey] = out
                return@runSuspendCatching out
            }

            val batches = ArrayList<List<Int>>()
            var current = ArrayList<Int>()
            var currentLen = 0
            for (idx in targetIndices) {
                val len = lines[idx].text.length + DELIMITER.length
                if (current.isNotEmpty() && currentLen + len > MAX_BATCH_CHARS) {
                    batches += current
                    current = ArrayList()
                    currentLen = 0
                }
                current += idx
                currentLen += len
            }
            if (current.isNotEmpty()) batches += current

            val dominantLang = detectDominantScriptLang(lines)
            val sem = Semaphore(4)
            var usedOfflineFallback = false
            for (batch in batches) {
                val joined = batch.joinToString(DELIMITER) { lines[it].text.trim() }
                val raw = runSuspendCatching { fetchTransliterationRaw(joined, dominantLang) }.getOrNull()
                val split = raw
                    ?.split(Regex("""\s*@@@\s*"""))
                    ?.map { it.trim() }

                if (split != null && split.size == batch.size) {
                    batch.forEachIndexed { pos, origIdx ->
                        val rm = split[pos].takeIf { it.isNotBlank() && it != lines[origIdx].text.trim() }
                        if (rm == null && raw == null) usedOfflineFallback = true
                        out[origIdx] = rm ?: romanize(lines[origIdx].text)
                    }
                } else {
                    coroutineScope {
                        batch.map { origIdx ->
                            async {
                                sem.withPermit {
                                    val orig = lines[origIdx].text.trim()
                                    val lineLang = detectDominantScriptLang(listOf(lines[origIdx]))
                                    val rmRes = runSuspendCatching { fetchTransliterationRaw(orig, lineLang) }
                                    val rm = rmRes
                                        .getOrNull()
                                        ?.trim()
                                        ?.takeIf { it.isNotBlank() && it != orig }
                                    if (rmRes.isFailure || rm == null) usedOfflineFallback = true
                                    origIdx to (rm ?: romanize(orig))
                                }
                            }
                        }.awaitAll().forEach { (origIdx, rm) ->
                            out[origIdx] = rm
                        }
                    }
                }
            }
            // Jangan simpan fallback kasar offline ke onlineCache agar otomatis upgrade saat jaringan pulih
            if (!usedOfflineFallback) {
                if (onlineCache.size >= MAX_CACHE_ENTRIES) onlineCache.clear()
                onlineCache[cacheKey] = out
            }
            out
        }
    }

    internal fun detectDominantScriptLang(lines: List<LyricsLine>): String {
        var hangul = 0
        var kana = 0
        var hanzi = 0
        for (line in lines) {
            for (ch in line.text) {
                val c = ch.code
                when {
                    c in 0xAC00..0xD7A3 -> hangul++
                    c in 0x3040..0x30FF -> kana++
                    c in 0x4E00..0x9FFF -> hanzi++
                }
            }
        }
        return when {
            hangul > 0 && hangul >= kana -> "ko"
            kana > 0 -> "ja"
            hanzi > 0 -> "zh-CN"
            else -> "auto"
        }
    }

    private suspend fun fetchTransliterationRaw(text: String, sourceLang: String = "auto"): String {
        val encoded = URLEncoder.encode(text, "UTF-8")
        val endpoint = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sourceLang&tl=en&dt=rm&q=$encoded"
        val body = sharedClient?.let { client ->
            val req = Request.Builder()
                .url(endpoint)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .get()
                .build()
            client.newCall(req).awaitResponse().use { resp ->
                if (resp.code !in 200..299) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
        } ?: run {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code")
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        val root = JSONArray(body)
        val segments = root.optJSONArray(0) ?: return ""
        return buildString {
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                // Indeks 3 pada respons Google dt=rm adalah source transliteration (Romaji / Pinyin)
                val srcTranslit = seg.optString(3, "")
                if (srcTranslit.isNotBlank() && srcTranslit != "null") {
                    append(srcTranslit)
                }
            }
        }.trim()
    }

    fun romanize(input: String): String? {
        if (!containsJapaneseOrKorean(input)) return null
        // Normalisasi Katakana -> Hiragana untuk pemetaan seragam
        val normalized = buildString(input.length) {
            for (ch in input) {
                val c = ch.code
                if (c in 0x30A1..0x30F6) {
                    append((c - 0x60).toChar())
                } else {
                    append(ch)
                }
            }
        }

        val sb = StringBuilder(normalized.length * 2)
        var i = 0
        var doubleNext = false

        while (i < normalized.length) {
            val ch = normalized[i]
            val code = ch.code

            // 1. Hangul syllable (U+AC00..U+D7A3) — Revised Romanization + Liaison (연음) natural tanpa strip per suku kata
            if (code in 0xAC00..0xD7A3) {
                val sIndex = code - 0xAC00
                val ini = sIndex / 588
                val med = (sIndex % 588) / 28
                val fin = sIndex % 28
                val prevWasHangul = i > 0 && normalized[i - 1].code in 0xAC00..0xD7A3
                val prevFin = if (prevWasHangul) (normalized[i - 1].code - 0xAC00) % 28 else 0
                val prevWasVowel = prevWasHangul && prevFin == 0

                val iniRoman = if (ini == 11 && prevWasHangul && prevFin != 0 && prevFin != 21) {
                    // Liaison (연음): konsonan akhir sebelumnya mengalir sebagai awal suku kata vokal ini
                    hangulLiaisonNextInitial[prevFin]
                } else if (ini == 5 && prevWasHangul && (prevFin == 8 || prevFin in 9..15)) {
                    // ㄹ + ㄹ -> ll
                    "l"
                } else if (ini == 0 && prevWasVowel) {
                    "g"
                } else {
                    hangulInitials[ini]
                }

                // Hindari ambiguitas 'n' + 'g' (bedakan dari 'ng')
                if (sb.endsWith("n") && iniRoman.startsWith("g")) {
                    sb.append('-')
                }
                sb.append(iniRoman)
                sb.append(hangulMedials[med])

                val nextCode = if (i + 1 < normalized.length) normalized[i + 1].code else -1
                val nextIsHangul = nextCode in 0xAC00..0xD7A3
                val nextIni = if (nextIsHangul) (nextCode - 0xAC00) / 588 else -1
                if (fin != 0) {
                    if (nextIsHangul && nextIni == 11 && fin != 21) {
                        sb.append(hangulLiaisonRemainFinal[fin])
                    } else {
                        sb.append(hangulFinals[fin])
                    }
                }
                i++
                continue
            }

            // 2. Sokuon (っ) -> gandakan konsonan berikutnya
            if (ch == 'っ') {
                doubleNext = true
                i++
                continue
            }

            // 3. Chōonpu (ー) -> panjangkan vokal terakhir
            if (ch == 'ー') {
                val last = sb.lastOrNull()
                if (last != null && last in "aeiou") sb.append(last)
                i++
                continue
            }

            // 4. Kana digraf (2 karakter)
            if (i + 1 < normalized.length) {
                val pair = normalized.substring(i, i + 2)
                val dig = kanaDigraphs[pair]
                if (dig != null) {
                    if (doubleNext) {
                        sb.append(dig[0])
                        doubleNext = false
                    }
                    sb.append(dig)
                    i += 2
                    continue
                }
                // 5. Kanji 2 karakter
                val kanji2 = commonLyricKanji[pair]
                if (kanji2 != null) {
                    if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                    sb.append(kanji2)
                    sb.append(' ')
                    doubleNext = false
                    i += 2
                    continue
                }
            }

            // 6. Kana tunggal
            val single = kanaSingle[ch]
            if (single != null) {
                if (doubleNext) {
                    sb.append(single[0])
                    doubleNext = false
                }
                sb.append(single)
                i++
                continue
            }

            // 7. Kanji 1 karakter umum
            val kanji1 = commonLyricKanji[ch.toString()]
            if (kanji1 != null) {
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                sb.append(kanji1)
                doubleNext = false
                i++
                continue
            }

            doubleNext = false
            sb.append(ch)
            i++
        }

        val out = sb.toString()
            .replace(Regex("""\s+"""), " ")
            .replace(" -", "-")
            .replace("- ", " ")
            .trim()
        return out.takeIf { it.isNotBlank() && it != input }
    }
}
