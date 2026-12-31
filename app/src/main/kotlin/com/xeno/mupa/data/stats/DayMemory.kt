package com.xeno.mupa.data.stats

import android.content.Context
import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

enum class MemoryAge { YEAR, MONTH, WEEK }

/** Lagu yang paling sering diputar pada [date], tepat setahun, sebulan, atau seminggu lalu. */
@Immutable
data class DayMemory(val age: MemoryAge, val date: LocalDate, val track: Track)

/** Kenangan tertua yang punya catatan; null bila ketiga tanggalnya kosong. */
internal fun findDayMemory(days: List<ListeningDay>, today: LocalDate): DayMemory? =
    sequenceOf(
        MemoryAge.YEAR to today.minusYears(1),
        MemoryAge.MONTH to today.minusMonths(1),
        MemoryAge.WEEK to today.minusWeeks(1),
    ).firstNotNullOfOrNull { (age, date) ->
        days.firstOrNull { it.epochDay.toLong() == date.toEpochDay() }
            ?.tracks?.firstOrNull()
            ?.let { DayMemory(age, date, it.track) }
    }

/** Kartu yang sudah dibuka atau ditutup tidak muncul lagi sampai besok. */
object DayMemoryCardPrefs {
    private const val PREFS_NAME = "mupa_day_memory"
    private const val KEY_HIDDEN_DAY = "hidden_day"

    private val _hiddenDay = MutableStateFlow(Long.MIN_VALUE)
    val hiddenDay: StateFlow<Long> = _hiddenDay.asStateFlow()

    fun load(context: Context) {
        _hiddenDay.value = prefs(context).getLong(KEY_HIDDEN_DAY, Long.MIN_VALUE)
    }

    fun hideToday(context: Context) {
        val today = LocalDate.now().toEpochDay()
        _hiddenDay.value = today
        prefs(context).edit().putLong(KEY_HIDDEN_DAY, today).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
