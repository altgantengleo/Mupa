package com.xeno.mupa.data.lyrics

import com.xeno.mupa.core.model.LyricsLine

/**
 * Mupa v3.7.0 — Mesin Romanisasi Instan 100% Offline (0ms, tanpa server/API):
 * - Hangul (Korea): Revised Romanization penuh untuk seluruh 11.172 suku kata Unicode (U+AC00..U+D7A3).
 * - Hiragana & Katakana (Jepang): Hepburn Romaji penuh (digraf, sokuon っ/ッ, chōonpu ー) + kamus Kanji J-Pop/Anime umum.
 */
object MupaLyricsRomanizer {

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
        c in 0x3040..0x30FF || c in 0xAC00..0xD7A3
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

            // 1. Hangul syllable (U+AC00..U+D7A3)
            if (code in 0xAC00..0xD7A3) {
                val sIndex = code - 0xAC00
                val ini = sIndex / 588
                val med = (sIndex % 588) / 28
                val fin = sIndex % 28
                sb.append(hangulInitials[ini])
                sb.append(hangulMedials[med])
                sb.append(hangulFinals[fin])
                if (i + 1 < normalized.length && normalized[i + 1].code in 0xAC00..0xD7A3) {
                    sb.append('-')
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
