package com.xeno.mupa.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.MupaAppLanguage
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToLong

private fun formatCompactDecimal(value: Double, useComma: Boolean): String {
    val rounded = (value * 10.0).toInt() / 10.0
    val isWhole = rounded == rounded.toInt().toDouble()
    val raw = if (isWhole) {
        rounded.toInt().toString()
    } else {
        String.format(java.util.Locale.US, "%.1f", rounded)
    }
    return if (useComma) raw.replace('.', ',') else raw
}

@Composable
internal fun formatCompactAudience(fanCount: Int): String = when {
    fanCount >= 1_000_000 -> {
        val m = fanCount / 1_000_000.0
        val wan = fanCount / 10_000.0
        mupaTr(
            id = "${formatCompactDecimal(m, useComma = true)} jt penggemar",
            en = "${formatCompactDecimal(m, useComma = false)}M fans",
            zh = "${formatCompactDecimal(wan, useComma = false)}万 粉丝",
        )
    }
    fanCount >= 10_000 -> {
        val k = fanCount / 1_000.0
        val wan = fanCount / 10_000.0
        mupaTr(
            id = "${formatCompactDecimal(k, useComma = true)} rb penggemar",
            en = "${formatCompactDecimal(k, useComma = false)}K fans",
            zh = "${formatCompactDecimal(wan, useComma = false)}万 粉丝",
        )
    }
    fanCount >= 1_000 -> {
        val k = fanCount / 1_000.0
        mupaTr(
            id = "${formatCompactDecimal(k, useComma = true)} rb penggemar",
            en = "${formatCompactDecimal(k, useComma = false)}K fans",
            zh = "$fanCount 粉丝",
        )
    }
    else -> mupaTr(
        id = "$fanCount penggemar",
        en = "$fanCount fans",
        zh = "$fanCount 粉丝",
    )
}

private enum class ArtistMetricKind {
    MONTHLY_LISTENERS,
    SUBSCRIBERS,
    FANS,
}

private val ARTIST_METRIC_NUMBER_REGEX = Regex(
    """(\d{1,3}(?:,\d{3})+|\d+(?:[.,]\d+)?)\s*(miliar|jt|rb|B|M|K|亿|万)?(?=\s|$|[^\p{L}])""",
    RegexOption.IGNORE_CASE,
)

private fun formatTrimmedMetricDecimal(value: Double, maxDecimals: Int, useComma: Boolean): String {
    val factor = 10.0.pow(maxDecimals)
    val rounded = round(value * factor) / factor
    val raw = if (rounded == rounded.toLong().toDouble()) {
        rounded.toLong().toString()
    } else {
        String.format(java.util.Locale.US, "%.${maxDecimals}f", rounded)
            .trimEnd('0')
            .trimEnd('.')
    }
    return if (useComma) raw.replace('.', ',') else raw
}

private fun parseArtistMetricNumber(raw: String): Double? {
    val match = ARTIST_METRIC_NUMBER_REGEX.find(raw) ?: return null
    val numToken = match.groupValues[1]
    val suffix = match.groupValues[2].trim()
    val base = if (suffix.isEmpty() && Regex("""^\d{1,3}(?:,\d{3})+$""").matches(numToken)) {
        numToken.replace(",", "").toDoubleOrNull()
    } else {
        numToken.replace(',', '.').toDoubleOrNull()
    } ?: return null
    val multiplier = when (suffix.lowercase(java.util.Locale.US)) {
        "b", "miliar" -> 1_000_000_000.0
        "m", "jt" -> 1_000_000.0
        "k", "rb" -> 1_000.0
        "亿" -> 100_000_000.0
        "万" -> 10_000.0
        else -> 1.0
    }
    return base * multiplier
}

internal fun localizeArtistMetricText(raw: String, lang: MupaAppLanguage): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val lower = trimmed.lowercase(java.util.Locale.US)
    val kind = when {
        lower.contains("monthly") ||
            lower.contains("listener") ||
            lower.contains("pendengar") ||
            trimmed.contains("听众") -> ArtistMetricKind.MONTHLY_LISTENERS
        lower.contains("subscriber") ||
            lower.contains("pelanggan") ||
            trimmed.contains("订阅") -> ArtistMetricKind.SUBSCRIBERS
        lower.contains("fan") ||
            lower.contains("penggemar") ||
            trimmed.contains("粉丝") -> ArtistMetricKind.FANS
        else -> return trimmed
    }
    val numeric = parseArtistMetricNumber(trimmed) ?: return trimmed
    val formattedCount = when (lang) {
        MupaAppLanguage.ID -> when {
            numeric >= 1_000_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000_000_000.0, 1, useComma = true)} miliar"
            numeric >= 1_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000_000.0, 1, useComma = true)} jt"
            numeric >= 1_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000.0, 1, useComma = true)} rb"
            else -> numeric.roundToLong().toString()
        }
        MupaAppLanguage.EN -> when {
            numeric >= 1_000_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000_000_000.0, 1, useComma = false)}B"
            numeric >= 1_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000_000.0, 1, useComma = false)}M"
            numeric >= 1_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000.0, 1, useComma = false)}K"
            else -> numeric.roundToLong().toString()
        }
        MupaAppLanguage.ZH_CN -> when {
            numeric >= 100_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 100_000_000.0, 2, useComma = false)}亿"
            numeric >= 10_000.0 -> "${formatTrimmedMetricDecimal(numeric / 10_000.0, 2, useComma = false)}万"
            else -> numeric.roundToLong().toString()
        }
    }
    val unitLabel = when (kind) {
        ArtistMetricKind.MONTHLY_LISTENERS -> when (lang) {
            MupaAppLanguage.ID -> "pendengar bulanan"
            MupaAppLanguage.EN -> "monthly listeners"
            MupaAppLanguage.ZH_CN -> "月听众"
        }
        ArtistMetricKind.SUBSCRIBERS -> when (lang) {
            MupaAppLanguage.ID -> "subscriber"
            MupaAppLanguage.EN -> "subscribers"
            MupaAppLanguage.ZH_CN -> "订阅者"
        }
        ArtistMetricKind.FANS -> when (lang) {
            MupaAppLanguage.ID -> "penggemar"
            MupaAppLanguage.EN -> "fans"
            MupaAppLanguage.ZH_CN -> "粉丝"
        }
    }
    return "$formattedCount $unitLabel"
}

@Composable
internal fun buildArtistAudienceSummary(
    monthlyListeners: String?,
    subscribers: String?,
    deezerFanCount: Int,
): String? {
    val lang = LocalMupaLanguage.current
    val localizedMonthly = monthlyListeners?.trim()?.takeIf { it.isNotEmpty() }?.let {
        localizeArtistMetricText(it, lang)
    }
    val localizedSubscribers = subscribers?.trim()?.takeIf { it.isNotEmpty() }?.let {
        localizeArtistMetricText(it, lang)
    }
    val localizedFans = if (deezerFanCount > 0) formatCompactAudience(deezerFanCount) else null
    val parts = buildList {
        if (localizedMonthly != null) add(localizedMonthly)
        if (localizedSubscribers != null) add(localizedSubscribers)
        if (size < 2 && localizedFans != null) add(localizedFans)
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
