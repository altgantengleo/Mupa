package com.xeno.mupa.ui.player

import androidx.media3.session.MediaController
import com.xeno.mupa.playback.MupaCrossfadeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Koordinator modular Timer Tidur Pro (v4.6.0):
 * Mengelola countdown, blokir Super Crossfade 15 dtk terakhir, fade-out halus 8 dtk
 * sinkron pada kedua dek, pemulihan volume saat +5 mnt, dan mode Akhir Lagu Ini.
 */
internal class MupaSleepTimerCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<MupaPlayerUiState>,
    private val withController: ((MediaController) -> Unit) -> Unit,
) {
    private var sleepTimerJob: Job? = null

    fun cycleSleepTimer() {
        val next = when (uiState.value.sleepTimerMinutes) {
            null -> 15
            15 -> 30
            30 -> 60
            else -> null
        }
        setSleepTimerMinutes(next)
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (minutes == null || minutes <= 0) {
            MupaCrossfadeConfig.resetSleepTimerState()
            withController { it.volume = 1f }
            uiState.update {
                it.copy(
                    sleepTimerMinutes = null,
                    sleepTimerRemainingSeconds = null,
                    sleepTimerPaused = false,
                    sleepTimerEndOfTrack = false,
                )
            }
            return
        }
        val totalSeconds = minutes * 60
        MupaCrossfadeConfig.setSleepTimerEndOfTrack(false)
        MupaCrossfadeConfig.setSleepTimerMasterGain(1f)
        MupaCrossfadeConfig.setSleepTimerSuppressCrossfade(totalSeconds <= 15)
        withController { it.volume = 1f }
        uiState.update {
            it.copy(
                sleepTimerMinutes = minutes,
                sleepTimerRemainingSeconds = totalSeconds,
                sleepTimerPaused = false,
                sleepTimerEndOfTrack = false,
            )
        }
        startCountdown()
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        MupaCrossfadeConfig.setSleepTimerMasterGain(1f)
        MupaCrossfadeConfig.setSleepTimerSuppressCrossfade(false)
        MupaCrossfadeConfig.setSleepTimerEndOfTrack(true)
        withController { it.volume = 1f }
        uiState.update {
            it.copy(
                sleepTimerMinutes = null,
                sleepTimerRemainingSeconds = null,
                sleepTimerPaused = false,
                sleepTimerEndOfTrack = true,
            )
        }
    }

    fun adjustSleepTimer(deltaSeconds: Int) {
        val cur = uiState.value.sleepTimerRemainingSeconds ?: return
        val updated = (cur + deltaSeconds).coerceIn(15, 3 * 3600)
        if (updated > 15) {
            MupaCrossfadeConfig.setSleepTimerSuppressCrossfade(false)
            MupaCrossfadeConfig.setSleepTimerMasterGain(1f)
            withController { it.volume = 1f }
        }
        uiState.update {
            it.copy(
                sleepTimerRemainingSeconds = updated,
                sleepTimerMinutes = ((updated + 59) / 60).coerceAtLeast(1),
            )
        }
    }

    fun toggleSleepTimerPaused() {
        if (uiState.value.sleepTimerRemainingSeconds == null) return
        uiState.update { it.copy(sleepTimerPaused = !it.sleepTimerPaused) }
    }

    fun cancel() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
    }

    private fun startCountdown() {
        sleepTimerJob?.cancel()
        sleepTimerJob = scope.launch {
            val fadeSeconds = 8
            val crossfadeSuppressLeadSeconds = 15
            while (true) {
                while (true) {
                    val st = uiState.value
                    val rem = st.sleepTimerRemainingSeconds ?: run {
                        MupaCrossfadeConfig.resetSleepTimerState()
                        return@launch
                    }
                    if (st.sleepTimerPaused) {
                        delay(400L)
                        continue
                    }
                    MupaCrossfadeConfig.setSleepTimerSuppressCrossfade(rem <= crossfadeSuppressLeadSeconds)
                    if (rem <= fadeSeconds) break
                    delay(1_000L)
                    if (!uiState.value.sleepTimerPaused) {
                        val nextRem = ((uiState.value.sleepTimerRemainingSeconds ?: rem) - 1).coerceAtLeast(0)
                        uiState.update { it.copy(sleepTimerRemainingSeconds = nextRem) }
                    }
                }

                MupaCrossfadeConfig.setSleepTimerSuppressCrossfade(true)
                val steps = fadeSeconds * 2
                var extendedBackToCountdown = false
                for (step in 1..steps) {
                    while (uiState.value.sleepTimerPaused) {
                        delay(350L)
                    }
                    val currentRem = uiState.value.sleepTimerRemainingSeconds ?: run {
                        MupaCrossfadeConfig.resetSleepTimerState()
                        withController { it.volume = 1f }
                        return@launch
                    }
                    if (currentRem > fadeSeconds) {
                        MupaCrossfadeConfig.setSleepTimerMasterGain(1f)
                        MupaCrossfadeConfig.setSleepTimerSuppressCrossfade(currentRem <= crossfadeSuppressLeadSeconds)
                        withController { it.volume = 1f }
                        extendedBackToCountdown = true
                        break
                    }
                    val vol = ((steps - step).toFloat() / steps.toFloat()).coerceIn(0f, 1f)
                    MupaCrossfadeConfig.setSleepTimerMasterGain(vol)
                    withController { ctrl ->
                        if (ctrl.isPlaying) ctrl.volume = vol
                    }
                    if (step % 2 == 0) {
                        val nextRem = ((uiState.value.sleepTimerRemainingSeconds ?: 1) - 1).coerceAtLeast(0)
                        uiState.update { it.copy(sleepTimerRemainingSeconds = nextRem) }
                    }
                    delay(500L)
                }
                if (!extendedBackToCountdown) break
            }

            withController { ctrl ->
                if (ctrl.isPlaying) ctrl.pause()
                MupaCrossfadeConfig.resetSleepTimerState()
                ctrl.volume = 1f
            }
            uiState.update {
                it.copy(
                    sleepTimerMinutes = null,
                    sleepTimerRemainingSeconds = null,
                    sleepTimerPaused = false,
                    sleepTimerEndOfTrack = false,
                )
            }
        }
    }
}
