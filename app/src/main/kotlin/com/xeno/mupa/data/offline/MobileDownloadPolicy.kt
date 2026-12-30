package com.xeno.mupa.data.offline

import android.content.Context
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MobileDownloadChoice { ASK, WAIT_WIFI, USE_MOBILE }

/** Pertanyaan yang menunggu jawaban pengguna sebelum [tracks] masuk antrean. */
data class MobileDownloadRequest(val tracks: List<Track>) {
    val estimatedMb: Int
        get() {
            val seconds = tracks.sumOf { if (it.durationMs > 0L) it.durationMs / 1_000L else FALLBACK_SECONDS }
            return (seconds * AAC_128_BYTES_PER_SECOND / (1024L * 1024L)).toInt().coerceAtLeast(1)
        }

    private companion object {
        const val FALLBACK_SECONDS = 210L
        const val AAC_128_BYTES_PER_SECOND = 16_000L
    }
}

/** Pilihan pengguna untuk unduhan massal di jaringan berkuota. */
object MobileDownloadPolicy {
    private const val PREFS_NAME = "mupa_mobile_download"
    private const val KEY_CHOICE = "choice"

    private val _choice = MutableStateFlow(MobileDownloadChoice.ASK)
    val choice: StateFlow<MobileDownloadChoice> = _choice.asStateFlow()

    fun load(context: Context) {
        val saved = prefs(context).getString(KEY_CHOICE, null)
        _choice.value = MobileDownloadChoice.entries.firstOrNull { it.name == saved } ?: MobileDownloadChoice.ASK
    }

    fun set(context: Context, value: MobileDownloadChoice) {
        _choice.value = value
        prefs(context).edit().putString(KEY_CHOICE, value.name).apply()
    }

    /** Satu lagu tidak bertanya, kecuali pengguna sengaja menyalakan Hemat Kuota. */
    internal fun shouldAsk(
        choice: MobileDownloadChoice,
        network: DownloadNetwork,
        trackCount: Int,
        isDataSaverOn: Boolean,
    ): Boolean = choice == MobileDownloadChoice.ASK &&
        network == DownloadNetwork.METERED &&
        (trackCount > 1 || (trackCount == 1 && isDataSaverOn))

    /**
     * Unduhan massal yang dimulai di Wi-Fi tetap menunggu Wi-Fi bila jaringan berpindah ke seluler.
     * Satu lagu yang diketuk pengguna boleh selesai di jaringan apa pun.
     */
    internal fun needsUnmetered(choice: MobileDownloadChoice, trackCount: Int, isDataSaverOn: Boolean): Boolean =
        choice != MobileDownloadChoice.USE_MOBILE && (trackCount > 1 || isDataSaverOn)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
