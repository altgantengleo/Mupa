package com.xeno.mupa.data.lyrics

import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.LyricsWord
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale
import kotlin.math.roundToLong

enum class LyricsSyncQuality(val badgeLabel: String) {
    WORD_SYNCED("Word synced"),
    LINE_SYNCED("Line synced"),
    PLAIN("Plain"),
}

data class LyricsProviderAttempt(
    val providerId: String,
    val providerLabel: String,
    val isSearching: Boolean = false,
    val isFound: Boolean = false,
    val syncQuality: LyricsSyncQuality? = null,
    val detailNote: String? = null,
    val document: LyricsDocument? = null,
)

/**
 * Mengukur kualitas sinkronisasi dokumen lirik (Word > Line > Plain).
 */
fun LyricsDocument.syncQuality(): LyricsSyncQuality = when {
    !isSynced -> LyricsSyncQuality.PLAIN
    lines.any { it.wordTimings.isNotEmpty() } -> LyricsSyncQuality.WORD_SYNCED
    else -> LyricsSyncQuality.LINE_SYNCED
}

/**
 * Mengodekan baris lirik (termasuk wordTimings / suku kata) ke format Enhanced LRC kanonik
 * `[mm:ss.xxx]<mm:ss.xxx>kata` sehingga dapat disimpan di cache Room tanpa mengubah skema DB.
 */
object EnhancedLrcCodec {
    fun encode(lines: List<LyricsLine>, isSynced: Boolean): String {
        if (lines.isEmpty()) return ""
        if (!isSynced) return lines.joinToString("\n") { it.text }
        return buildString {
            lines.forEachIndexed { lineIdx, line ->
                if (lineIdx > 0) append('\n')
                append('[')
                append(formatTs(line.timestampMs))
                append(']')
                val words = line.wordTimings
                if (words.isEmpty()) {
                    append(line.text)
                } else {
                    words.forEachIndexed { idx, w ->
                        if (idx > 0 && !w.attachToPrevious) append(' ')
                        append('<')
                        append(formatTs(w.startMs))
                        append('>')
                        append(w.text)
                        // Pertahankan jeda napas/hening nyata antar kata (>= 25 ms) agar cache roundtrip tetap akurat
                        val nextWordStart = words.getOrNull(idx + 1)?.startMs
                        if (nextWordStart != null && w.endMs > w.startMs && nextWordStart - w.endMs >= 25L) {
                            append('<')
                            append(formatTs(w.endMs))
                            append('>')
                        }
                    }
                    // Tag penutup waktu akhir kata terakhir agar durasi kata terakhir tetap akurat 100%
                    words.lastOrNull()?.endMs?.takeIf { it > 0L }?.let { endMs ->
                        append('<')
                        append(formatTs(endMs))
                        append('>')
                    }
                }
            }
        }
    }

    private fun formatTs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val min = safe / 60_000L
        val sec = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d.%03d", min, sec, millis)
    }
}

/**
 * Parser XML TTML (Apple Music / Better Lyrics / lrc.red / impor file `.ttml`)
 * Mendukung timing kata & suku kata `<p begin="..." end="..."><span begin="..." end="...">...</span></p>`.
 */
object TtmlLyricsParser {
    private val pTagRegex = Regex("""<p\b([^>]*)>([\s\S]*?)</p>""", RegexOption.IGNORE_CASE)
    private val attrBeginRegex = Regex("""\bbegin\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val attrEndRegex = Regex("""\bend\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val stripAnyTagRegex = Regex("""<[^>]+>""")
    private val bgRoleRegex = Regex("""ttm:role\s*=\s*["']x-bg["']""", RegexOption.IGNORE_CASE)

    private data class TtmlSpanNode(
        val attrs: String,
        val body: String,
        val startIndex: Int,
        val endIndex: Int,
    )

    /**
     * Memindai elemen `<span>...</span>` secara seimbang agar nested span Apple Music
     * (`<span ttm:role="x-bg"><span begin="..." end="...">...</span></span>`) tidak terpotong di `</span>` pertama.
     */
    private fun extractTopLevelSpans(html: String): List<TtmlSpanNode> {
        val out = ArrayList<TtmlSpanNode>()
        var cursor = 0
        while (cursor < html.length) {
            val openIdx = html.indexOf("<span", cursor, ignoreCase = true)
            if (openIdx < 0) break
            val afterTagName = openIdx + 5
            if (afterTagName < html.length && html[afterTagName].isLetterOrDigit()) {
                cursor = afterTagName
                continue
            }
            val openGt = html.indexOf('>', afterTagName)
            if (openGt < 0) break
            val selfClosing = openGt > openIdx && html[openGt - 1] == '/'
            val attrs = html.substring(afterTagName, if (selfClosing) openGt - 1 else openGt)
            if (selfClosing) {
                cursor = openGt + 1
                continue
            }
            var depth = 1
            var scan = openGt + 1
            var closeStart = -1
            var closeEnd = -1
            while (scan < html.length && depth > 0) {
                val nextOpen = html.indexOf("<span", scan, ignoreCase = true)
                val nextClose = html.indexOf("</span>", scan, ignoreCase = true)
                if (nextClose < 0) break
                val validNextOpen = nextOpen >= 0 && nextOpen < nextClose &&
                    (nextOpen + 5 >= html.length || !html[nextOpen + 5].isLetterOrDigit())
                if (validNextOpen) {
                    val nestedGt = html.indexOf('>', nextOpen + 5)
                    if (nestedGt < 0) break
                    val isNestedSelfClose = nestedGt > nextOpen && html[nestedGt - 1] == '/'
                    if (!isNestedSelfClose) depth++
                    scan = nestedGt + 1
                } else {
                    depth--
                    if (depth == 0) {
                        closeStart = nextClose
                        closeEnd = nextClose + 7
                    }
                    scan = nextClose + 7
                }
            }
            if (closeStart < 0) break
            out.add(
                TtmlSpanNode(
                    attrs = attrs,
                    body = html.substring(openGt + 1, closeStart),
                    startIndex = openIdx,
                    endIndex = closeEnd,
                ),
            )
            cursor = closeEnd
        }
        return out
    }

    private fun collectSpanWords(
        container: String,
        inheritBg: Boolean,
        words: MutableList<LyricsWord>,
        bgWords: MutableList<LyricsWord>,
    ) {
        val nodes = extractTopLevelSpans(container)
        var lastEndIndex = 0
        for (node in nodes) {
            val isNodeBg = inheritBg || bgRoleRegex.containsMatchIn(node.attrs)
            val sBegin = parseTtmlTimeMs(attrBeginRegex.find(node.attrs)?.groupValues?.getOrNull(1))
            val sEnd = parseTtmlTimeMs(attrEndRegex.find(node.attrs)?.groupValues?.getOrNull(1))
            val hasNestedSpan = node.body.contains("<span", ignoreCase = true)
            if (hasNestedSpan) {
                collectSpanWords(node.body, inheritBg = isNodeBg, words = words, bgWords = bgWords)
            } else {
                val innerRaw = stripAnyTagRegex.replace(node.body, "")
                val unescaped = unescapeXml(innerRaw)
                if (sBegin != null && unescaped.isNotBlank()) {
                    val gapBefore = container.substring(lastEndIndex, node.startIndex)
                    val hadSpaceBefore = gapBefore.any { it.isWhitespace() } || unescaped.first().isWhitespace()
                    val tokenText = unescaped.trim()
                    if (tokenText.isNotEmpty()) {
                        val effectiveEnd = (sEnd ?: (sBegin + 360L)).coerceAtLeast(sBegin + 60L)
                        val targetList = if (isNodeBg) bgWords else words
                        targetList.add(
                            LyricsWord(
                                startMs = sBegin,
                                endMs = effectiveEnd,
                                text = tokenText,
                                attachToPrevious = targetList.isNotEmpty() && !hadSpaceBefore,
                            ),
                        )
                    }
                }
            }
            lastEndIndex = node.endIndex
        }
    }

    fun looksLikeTtml(raw: String): Boolean {
        val trimmed = raw.trimStart()
        return trimmed.startsWith("<tt", ignoreCase = true) ||
            (trimmed.contains("<p", ignoreCase = true) && trimmed.contains("begin=", ignoreCase = true))
    }

    fun parse(rawTtml: String): ParsedLyrics {
        if (rawTtml.isBlank()) return ParsedLyrics(emptyList(), isSynced = false)
        val lines = mutableListOf<LyricsLine>()

        pTagRegex.findAll(rawTtml).forEach { pMatch ->
            val pAttrs = pMatch.groupValues[1]
            val pBody = pMatch.groupValues[2]
            val pBegin = parseTtmlTimeMs(attrBeginRegex.find(pAttrs)?.groupValues?.getOrNull(1)) ?: return@forEach
            val pEnd = parseTtmlTimeMs(attrEndRegex.find(pAttrs)?.groupValues?.getOrNull(1))
            val pAgent = Regex("""ttm:agent\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(pAttrs)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val isSecondaryVoice = pAgent.equals("v2", ignoreCase = true) || pAgent.endsWith("2")
            val isParagraphBg = Regex("""ttm:role\s*=\s*["']x-bg["']""", RegexOption.IGNORE_CASE)
                .containsMatchIn(pAttrs)

            val words = mutableListOf<LyricsWord>()
            val bgWords = mutableListOf<LyricsWord>()
            collectSpanWords(pBody, inheritBg = isParagraphBg, words = if (isParagraphBg) bgWords else words, bgWords = bgWords)
            if (isParagraphBg && words.isEmpty() && bgWords.isNotEmpty()) {
                words.addAll(bgWords)
                bgWords.clear()
            }

            // Perbaiki endMs kata yang tidak punya atribut `end` eksplisit
            for (i in 0 until words.lastIndex) {
                if (words[i].endMs <= words[i].startMs) {
                    words[i] = words[i].copy(endMs = words[i + 1].startMs.coerceAtLeast(words[i].startMs + 60L))
                }
            }
            for (i in 0 until bgWords.lastIndex) {
                if (bgWords[i].endMs <= bgWords[i].startMs) {
                    bgWords[i] = bgWords[i].copy(endMs = bgWords[i + 1].startMs.coerceAtLeast(bgWords[i].startMs + 60L))
                }
            }

            val lineText = if (words.isNotEmpty()) {
                buildString {
                    words.forEachIndexed { idx, w ->
                        if (idx > 0 && !w.attachToPrevious) append(' ')
                        append(w.text)
                    }
                }
            } else {
                unescapeXml(stripAnyTagRegex.replace(pBody, "")).replace(Regex("""\s+"""), " ").trim()
            }

            if (lineText.isNotEmpty()) {
                lines.add(
                    LyricsLine(
                        timestampMs = pBegin,
                        endTimestampMs = pEnd?.takeIf { it > pBegin },
                        text = lineText,
                        wordTimings = words,
                        isSecondaryVoice = isSecondaryVoice,
                        isBackgroundVocal = isParagraphBg,
                    ),
                )
            }
            if (bgWords.isNotEmpty()) {
                val bgText = buildString {
                    bgWords.forEachIndexed { idx, w ->
                        if (idx > 0 && !w.attachToPrevious) append(' ')
                        append(w.text)
                    }
                }.trim()
                if (bgText.isNotEmpty()) {
                    val bgStart = bgWords.minOf { it.startMs }
                    val bgEnd = bgWords.maxOf { it.endMs }
                    lines.add(
                        LyricsLine(
                            timestampMs = bgStart,
                            endTimestampMs = bgEnd.takeIf { it > bgStart },
                            text = bgText,
                            wordTimings = bgWords,
                            isSecondaryVoice = isSecondaryVoice,
                            isBackgroundVocal = true,
                        ),
                    )
                }
            }
        }

        if (lines.isEmpty()) return ParsedLyrics(emptyList(), isSynced = false)
        val sorted = lines.sortedBy { it.timestampMs }
        val normalized = sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.timestampMs
            val effectiveEnd = line.endTimestampMs ?: nextStart
            line.copy(endTimestampMs = effectiveEnd)
        }
        return ParsedLyrics(lines = normalized, isSynced = true)
    }

    internal fun parseTtmlTimeMs(raw: String?): Long? {
        val s = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (s.endsWith("ms", ignoreCase = true)) {
            return s.dropLast(2).toDoubleOrNull()?.takeIf { it.isFinite() }?.roundToLong()?.coerceAtLeast(0L)
        }
        val clean = if (s.endsWith("s", ignoreCase = true)) s.dropLast(1) else s
        val parts = clean.split(':')
        return when (parts.size) {
            1 -> clean.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { (it * 1_000.0).roundToLong().coerceAtLeast(0L) }
            2 -> {
                val min = parts[0].toLongOrNull() ?: return null
                val sec = parts[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
                (min * 60_000L + (sec * 1_000.0).roundToLong()).coerceAtLeast(0L)
            }
            3 -> {
                val hr = parts[0].toLongOrNull() ?: return null
                val min = parts[1].toLongOrNull() ?: return null
                val sec = parts[2].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
                (hr * 3_600_000L + min * 60_000L + (sec * 1_000.0).roundToLong()).coerceAtLeast(0L)
            }
            else -> null
        }
    }

    private fun unescapeXml(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&nbsp;", " ")
}

/**
 * Parser JSON LyricsPlus / YouLyPlus (`/v2/lyrics/get`).
 */
object LyricsPlusParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class ResultData(
        val parsed: ParsedLyrics,
        val metadataSource: String?,
        val metadataTitle: String? = null,
        val metadataArtist: String? = null,
    )

    fun parse(body: String): ResultData? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val type = root["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val metaObj = root["metadata"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val metaSource = metaObj?.get("source")?.jsonPrimitive?.contentOrNull
        val metaTitle = metaObj?.get("title")?.jsonPrimitive?.contentOrNull
        val metaArtist = metaObj?.get("artist")?.jsonPrimitive?.contentOrNull
        val arr = root["lyrics"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null

        val lines = mutableListOf<LyricsLine>()
        val isPlainType = type.equals("plain", ignoreCase = true)

        for (el in arr) {
            val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
            val timeMs = obj["time"]?.jsonPrimitive?.longOrNull ?: 0L
            val durMs = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L
            val rawText = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()

            val words = mutableListOf<LyricsWord>()
            val sylArr = obj["syllabus"]?.let { runCatching { it.jsonArray }.getOrNull() }
            if (sylArr != null && !isPlainType) {
                var prevHadTrailingSpace = true
                for (sEl in sylArr) {
                    val sObj = runCatching { sEl.jsonObject }.getOrNull() ?: continue
                    val wRaw = sObj["text"]?.jsonPrimitive?.contentOrNull ?: continue
                    val wTime = sObj["time"]?.jsonPrimitive?.longOrNull ?: continue
                    val wDur = (sObj["duration"]?.jsonPrimitive?.longOrNull ?: 320L).coerceAtLeast(1L)
                    val trimmed = wRaw.trim()
                    if (trimmed.isNotEmpty()) {
                        val leadingSpace = wRaw.first().isWhitespace()
                        val attach = words.isNotEmpty() && !prevHadTrailingSpace && !leadingSpace
                        words.add(
                            LyricsWord(
                                startMs = wTime.coerceAtLeast(0L),
                                endMs = (wTime + wDur).coerceAtLeast(wTime + 1L),
                                text = trimmed,
                                attachToPrevious = attach,
                            ),
                        )
                    }
                    prevHadTrailingSpace = wRaw.lastOrNull()?.isWhitespace() ?: false
                }
            }

            val finalText = rawText.ifEmpty {
                buildString {
                    words.forEachIndexed { idx, w ->
                        if (idx > 0 && !w.attachToPrevious) append(' ')
                        append(w.text)
                    }
                }
            }
            if (finalText.isNotEmpty()) {
                lines.add(
                    LyricsLine(
                        timestampMs = if (isPlainType) 0L else timeMs.coerceAtLeast(0L),
                        endTimestampMs = if (!isPlainType && durMs > 0L) timeMs + durMs else null,
                        text = finalText,
                        wordTimings = words,
                    ),
                )
            }
        }

        if (lines.isEmpty()) return null
        val sorted = if (isPlainType) lines else lines.sortedBy { it.timestampMs }
        val normalized = if (isPlainType) {
            sorted
        } else {
            sorted.mapIndexed { idx, line ->
                val nextStart = sorted.getOrNull(idx + 1)?.timestampMs
                line.copy(endTimestampMs = line.endTimestampMs ?: nextStart)
            }
        }
        return ResultData(
            parsed = ParsedLyrics(lines = normalized, isSynced = !isPlainType),
            metadataSource = metaSource,
            metadataTitle = metaTitle,
            metadataArtist = metaArtist,
        )
    }
}

/**
 * Parser NetEase YRC (`[lineStart,lineDur](wordStart,wordDur,0)word`).
 */
object NetEaseYrcParser {
    private val lineHeaderRegex = Regex("""^\[(\d+),(\d+)(?:,\d+)?](.*)$""")
    private val wordChunkRegex = Regex("""\((\d+),(\d+),\d+\)([^(]*)""")

    fun parse(rawYrc: String): ParsedLyrics {
        if (rawYrc.isBlank()) return ParsedLyrics(emptyList(), isSynced = false)
        val entries = mutableListOf<LyricsLine>()

        rawYrc.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("{")) return@forEach
            val header = lineHeaderRegex.matchEntire(trimmed) ?: return@forEach
            val lineStart = header.groupValues[1].toLongOrNull() ?: return@forEach
            val lineDur = header.groupValues[2].toLongOrNull() ?: 0L
            val body = header.groupValues[3]

            val words = mutableListOf<LyricsWord>()
            var prevEndedWithSpace = true
            wordChunkRegex.findAll(body).forEach { wm ->
                val wStart = wm.groupValues[1].toLongOrNull() ?: return@forEach
                val wDur = (wm.groupValues[2].toLongOrNull() ?: 300L).coerceAtLeast(60L)
                val wRaw = wm.groupValues[3]
                val wTrim = wRaw.trim()
                if (wTrim.isNotEmpty()) {
                    val leadingSpace = wRaw.first().isWhitespace()
                    val attach = words.isNotEmpty() && !prevEndedWithSpace && !leadingSpace
                    words.add(
                        LyricsWord(
                            startMs = wStart,
                            endMs = wStart + wDur,
                            text = wTrim,
                            attachToPrevious = attach,
                        ),
                    )
                }
                prevEndedWithSpace = wRaw.lastOrNull()?.isWhitespace() ?: false
            }

            val cleanLine = buildString {
                words.forEachIndexed { idx, w ->
                    if (idx > 0 && !w.attachToPrevious) append(' ')
                    append(w.text)
                }
            }.trim()

            if (cleanLine.isNotEmpty()) {
                entries.add(
                    LyricsLine(
                        timestampMs = lineStart,
                        endTimestampMs = if (lineDur > 0L) lineStart + lineDur else null,
                        text = cleanLine,
                        wordTimings = words,
                    ),
                )
            }
        }

        if (entries.isEmpty()) return ParsedLyrics(emptyList(), isSynced = false)
        val sorted = entries.sortedBy { it.timestampMs }
        val normalized = sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.timestampMs
            line.copy(endTimestampMs = line.endTimestampMs ?: nextStart)
        }
        return ParsedLyrics(lines = normalized, isSynced = true)
    }
}
