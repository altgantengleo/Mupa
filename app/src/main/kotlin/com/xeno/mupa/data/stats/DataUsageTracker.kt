package com.xeno.mupa.data.stats

import android.content.Context
import android.net.TrafficStats
import android.os.Process
import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.quietly
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class DataUsageRange(val label: String) {
    TODAY("Hari Ini"),
    YESTERDAY("Kemarin"),
    WEEK("1 Minggu"),
    MONTH("1 Bulan"),
}

@Immutable
data class DataUsageBar(
    val label: String,
    val detailLabel: String,
    val normalBytes: Long,
    val saverBytes: Long,
    val isCurrent: Boolean = false,
) {
    val totalBytes: Long get() = normalBytes + saverBytes
    val estimatedSavedBytes: Long get() = MupaDataUsageTracker.estimateSavedBytes(saverBytes)
}

@Immutable
data class DataUsageViewSnapshot(
    val range: DataUsageRange,
    val totalNormalBytes: Long,
    val totalSaverBytes: Long,
    val estimatedSavedBytes: Long,
    val peakBytes: Long,
    val bars: List<DataUsageBar>,
) {
    val totalBytes: Long get() = totalNormalBytes + totalSaverBytes
}

@Serializable
private data class PersistedDataUsage(
    val lastRawUidBytes: Long = -1L,
    /** Total byte mode normal per hari (`yyyy-MM-dd`) — tetap membaca data lama `dailyBytes` dengan mulus. */
    val dailyBytes: Map<String, Long> = emptyMap(),
    /** Total byte saat Mode Hemat Kuota (Data Saver) aktif per hari (`yyyy-MM-dd`). */
    val dailySaverBytes: Map<String, Long> = emptyMap(),
    /** 6 slot 4-jam (00, 04, 08, 12, 16, 20) mode normal khusus 3 hari terakhir. */
    val slotBytesByDay: Map<String, List<Long>> = emptyMap(),
    /** 6 slot 4-jam (00, 04, 08, 12, 16, 20) mode Hemat Kuota khusus 3 hari terakhir. */
    val slotSaverBytesByDay: Map<String, List<Long>> = emptyMap(),
)

/**
 * Pelacak pemakaian data jaringan nyata Mupa berbasis Android TrafficStats (RX + TX UID aplikasi):
 * - Auto-sampling akurat tiap 3 detik (tanpa notifikasi / izin tambahan).
 * - Memisahkan pemakaian Normal vs Mode Hemat Kuota (Data Saver) di tiap jam & hari agar bisa tercampur akurat.
 * - Menghitung estimasi kuota yang dihemat saat Data Saver aktif (~58% lebih irit dibanding mode standar).
 */
object MupaDataUsageTracker {
    private const val FILE_NAME = "mupa_data_usage.json"
    private const val MAX_DAYS_RETAINED = 31

    /**
     * Mode Hemat Kuota Mupa memotong bitrate audio (Opus 64–80 kbps vs ~140–160 kbps), sampul 256px, & 0 prefetch
     * (~58% lebih hemat -> pemakaian nyata ~42% dari normal, jadi penghematan ≈ saverBytes × (0.58 / 0.42) ≈ 1.38×).
     */
    private const val SAVED_RATIO_MULTIPLIER = 1.38

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val lock = Any()
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    @Volatile
    private var state: PersistedDataUsage? = null

    fun estimateSavedBytes(saverBytes: Long): Long =
        if (saverBytes <= 0L) 0L else (saverBytes.toDouble() * SAVED_RATIO_MULTIPLIER).toLong()

    fun sampleNow(
        context: Context,
        isDataSaverActive: Boolean = MupaHyperEngineConfig.isDataSaverEnabled,
    ) {
        val uid = Process.myUid()
        val rx = TrafficStats.getUidRxBytes(uid)
        val tx = TrafficStats.getUidTxBytes(uid)
        if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) {
            ensureLoaded(context)
            return
        }
        val rawTotal = (rx.coerceAtLeast(0L) + tx.coerceAtLeast(0L))
        val cal = Calendar.getInstance()
        val dayKey = formatDayKey(cal)
        val slotIdx = (cal.get(Calendar.HOUR_OF_DAY) / 4).coerceIn(0, 5)

        synchronized(lock) {
            val current = loadLocked(context)
            val prevRaw = current.lastRawUidBytes
            val delta = when {
                prevRaw < 0L -> 0L
                rawTotal >= prevRaw -> (rawTotal - prevRaw).coerceAtMost(2L * 1024L * 1024L * 1024L)
                else -> rawTotal.coerceAtMost(512L * 1024L * 1024L)
            }

            if (delta == 0L && prevRaw >= 0L) {
                return
            }

            val updatedDailyNormal = current.dailyBytes.toMutableMap()
            val updatedDailySaver = current.dailySaverBytes.toMutableMap()
            val updatedSlotsNormal = current.slotBytesByDay.toMutableMap()
            val updatedSlotsSaver = current.slotSaverBytesByDay.toMutableMap()

            if (isDataSaverActive) {
                updatedDailySaver[dayKey] = (updatedDailySaver[dayKey] ?: 0L) + delta
                val slots = (updatedSlotsSaver[dayKey] ?: List(6) { 0L }).toMutableList()
                while (slots.size < 6) slots.add(0L)
                slots[slotIdx] = slots[slotIdx] + delta
                updatedSlotsSaver[dayKey] = slots
            } else {
                updatedDailyNormal[dayKey] = (updatedDailyNormal[dayKey] ?: 0L) + delta
                val slots = (updatedSlotsNormal[dayKey] ?: List(6) { 0L }).toMutableList()
                while (slots.size < 6) slots.add(0L)
                slots[slotIdx] = slots[slotIdx] + delta
                updatedSlotsNormal[dayKey] = slots
            }

            val validDays31 = recentDayKeys(MAX_DAYS_RETAINED).toSet()
            val validDays3 = recentDayKeys(3).toSet()

            val next = PersistedDataUsage(
                lastRawUidBytes = rawTotal,
                dailyBytes = updatedDailyNormal.filterKeys { it in validDays31 },
                dailySaverBytes = updatedDailySaver.filterKeys { it in validDays31 },
                slotBytesByDay = updatedSlotsNormal.filterKeys { it in validDays3 },
                slotSaverBytesByDay = updatedSlotsSaver.filterKeys { it in validDays3 },
            )
            state = next
            persistLocked(context, next)
            _version.value = _version.value + 1L
        }
    }

    fun getSnapshot(context: Context, range: DataUsageRange): DataUsageViewSnapshot {
        val current = synchronized(lock) { loadLocked(context) }
        val now = Calendar.getInstance()
        val todayKey = formatDayKey(now)
        val currentSlot = (now.get(Calendar.HOUR_OF_DAY) / 4).coerceIn(0, 5)

        val bars: List<DataUsageBar> = when (range) {
            DataUsageRange.TODAY -> {
                val nSlots = current.slotBytesByDay[todayKey] ?: List(6) { 0L }
                val sSlots = current.slotSaverBytesByDay[todayKey] ?: List(6) { 0L }
                List(6) { i ->
                    val startH = i * 4
                    val endH = startH + 4
                    DataUsageBar(
                        label = String.format(Locale.US, "%02d", startH),
                        detailLabel = String.format(Locale.US, "%02d:00–%02d:00", startH, endH),
                        normalBytes = nSlots.getOrElse(i) { 0L },
                        saverBytes = sSlots.getOrElse(i) { 0L },
                        isCurrent = i == currentSlot,
                    )
                }
            }
            DataUsageRange.YESTERDAY -> {
                val yCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                val yKey = formatDayKey(yCal)
                val nSlots = current.slotBytesByDay[yKey] ?: List(6) { 0L }
                val sSlots = current.slotSaverBytesByDay[yKey] ?: List(6) { 0L }
                List(6) { i ->
                    val startH = i * 4
                    val endH = startH + 4
                    DataUsageBar(
                        label = String.format(Locale.US, "%02d", startH),
                        detailLabel = String.format(Locale.US, "Kemarin %02d:00–%02d:00", startH, endH),
                        normalBytes = nSlots.getOrElse(i) { 0L },
                        saverBytes = sSlots.getOrElse(i) { 0L },
                        isCurrent = false,
                    )
                }
            }
            DataUsageRange.WEEK -> {
                val dayShortFmt = SimpleDateFormat("EEE", Locale.forLanguageTag("id-ID"))
                val detailFmt = SimpleDateFormat("EEE, d MMM", Locale.forLanguageTag("id-ID"))
                (6 downTo 0).map { back ->
                    val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
                    val key = formatDayKey(c)
                    val shortLabel = dayShortFmt.format(c.time).replace(".", "").take(3)
                    DataUsageBar(
                        label = shortLabel,
                        detailLabel = if (back == 0) "Hari ini" else detailFmt.format(c.time),
                        normalBytes = current.dailyBytes[key] ?: 0L,
                        saverBytes = current.dailySaverBytes[key] ?: 0L,
                        isCurrent = back == 0,
                    )
                }
            }
            DataUsageRange.MONTH -> {
                val dayNumFmt = SimpleDateFormat("d", Locale.US)
                val detailFmt = SimpleDateFormat("d MMM", Locale.forLanguageTag("id-ID"))
                (29 downTo 0).map { back ->
                    val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
                    val key = formatDayKey(c)
                    val axisLabel = when {
                        back == 0 -> "Hari ini"
                        back == 14 -> detailFmt.format(c.time)
                        back == 29 -> detailFmt.format(c.time)
                        else -> dayNumFmt.format(c.time)
                    }
                    DataUsageBar(
                        label = axisLabel,
                        detailLabel = if (back == 0) "Hari ini" else detailFmt.format(c.time),
                        normalBytes = current.dailyBytes[key] ?: 0L,
                        saverBytes = current.dailySaverBytes[key] ?: 0L,
                        isCurrent = back == 0,
                    )
                }
            }
        }

        val totalNormal = when (range) {
            DataUsageRange.TODAY -> maxOf(current.dailyBytes[todayKey] ?: 0L, bars.sumOf { it.normalBytes })
            DataUsageRange.YESTERDAY -> {
                val yCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                maxOf(current.dailyBytes[formatDayKey(yCal)] ?: 0L, bars.sumOf { it.normalBytes })
            }
            else -> bars.sumOf { it.normalBytes }
        }
        val totalSaver = when (range) {
            DataUsageRange.TODAY -> maxOf(current.dailySaverBytes[todayKey] ?: 0L, bars.sumOf { it.saverBytes })
            DataUsageRange.YESTERDAY -> {
                val yCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                maxOf(current.dailySaverBytes[formatDayKey(yCal)] ?: 0L, bars.sumOf { it.saverBytes })
            }
            else -> bars.sumOf { it.saverBytes }
        }
        val peak = bars.maxOfOrNull { it.totalBytes } ?: 0L
        return DataUsageViewSnapshot(
            range = range,
            totalNormalBytes = totalNormal,
            totalSaverBytes = totalSaver,
            estimatedSavedBytes = estimateSavedBytes(totalSaver),
            peakBytes = peak,
            bars = bars,
        )
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        return when {
            safe >= 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024.0 -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
            else -> "${bytes.coerceAtLeast(0L)} B"
        }
    }

    private fun ensureLoaded(context: Context) {
        synchronized(lock) { loadLocked(context) }
    }

    private fun loadLocked(context: Context): PersistedDataUsage {
        state?.let { return it }
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        val loaded = if (file.exists()) {
            runCatching { json.decodeFromString<PersistedDataUsage>(file.readText()) }.getOrNull()
        } else {
            null
        } ?: PersistedDataUsage()
        state = loaded
        return loaded
    }

    private fun persistLocked(context: Context, data: PersistedDataUsage) {
        quietly {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            val tmp = File(context.applicationContext.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(data))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(data))
                tmp.delete()
            }
        }
    }

    private fun formatDayKey(cal: Calendar): String =
        String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )

    private fun recentDayKeys(days: Int): List<String> {
        val now = Calendar.getInstance()
        return (0 until days).map { back ->
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
            formatDayKey(c)
        }
    }
}
