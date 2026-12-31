package com.xeno.mupa.ui.kita

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xeno.mupa.data.kita.MixKita
import com.xeno.mupa.data.kita.MixKitaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class KitaStep { CODE, SCAN, MIX }

internal enum class KitaProblem { NOT_A_CODE, OWN_CODE, NO_HISTORY, NOT_FOUND, NO_CAMERA }

internal data class MixKitaUiState(
    val isOpen: Boolean = false,
    val step: KitaStep = KitaStep.CODE,
    /** Isi kode sendiri; null selama disiapkan atau bila riwayat belum cukup ([isCodeReady]). */
    val code: String? = null,
    val isCodeReady: Boolean = false,
    val isMixing: Boolean = false,
    val problem: KitaProblem? = null,
    val mix: MixKita? = null,
    /** Mix yang baru dibuat diawali gerakan menyatu; yang lama langsung tampil sebagai daftar. */
    val isNew: Boolean = false,
    val saved: List<MixKita> = emptyList(),
)

@HiltViewModel
internal class MixKitaViewModel @Inject constructor(private val repository: MixKitaRepository) : ViewModel() {
    private val _state = MutableStateFlow(MixKitaUiState())
    val state: StateFlow<MixKitaUiState> = _state
    private var mixing: Job? = null

    init {
        viewModelScope.launch {
            repository.load()
            repository.mixes.collect { all -> _state.update { it.copy(saved = all) } }
        }
    }

    fun open() {
        _state.update { it.copy(isOpen = true, step = KitaStep.CODE, problem = null, mix = null, isCodeReady = false) }
        viewModelScope.launch {
            val code = repository.myCode()
            _state.update { it.copy(code = code, isCodeReady = true) }
        }
    }

    fun close() {
        mixing?.cancel()
        _state.update { it.copy(isOpen = false, isMixing = false) }
    }

    fun back() {
        val now = _state.value
        when {
            now.isMixing -> {
                mixing?.cancel()
                _state.update { it.copy(isMixing = false) }
            }
            now.step == KitaStep.CODE -> close()
            else -> _state.update { it.copy(step = KitaStep.CODE, problem = null) }
        }
    }

    fun scan() = _state.update { it.copy(step = KitaStep.SCAN, problem = null) }

    fun noCamera() = _state.update { it.copy(step = KitaStep.CODE, problem = KitaProblem.NO_CAMERA) }

    fun show(mix: MixKita) = _state.update { it.copy(step = KitaStep.MIX, mix = mix, isNew = false, problem = null) }

    fun remove(mix: MixKita) {
        viewModelScope.launch { repository.remove(mix) }
        _state.update { it.copy(step = KitaStep.CODE, mix = null) }
    }

    /** [code] null = tidak ada kode di gambar yang dipilih. */
    fun use(code: String?) {
        // Kamera membaca kode yang sama berkali-kali.
        if (_state.value.isMixing) return
        _state.update { it.copy(isMixing = true, problem = null) }
        mixing = viewModelScope.launch {
            val result = if (code == null) MixKitaRepository.Result.NotACode else repository.mixWith(code)
            _state.update { now ->
                when (result) {
                    is MixKitaRepository.Result.Ready -> now.copy(isMixing = false, step = KitaStep.MIX, mix = result.mix, isNew = true)
                    else -> now.copy(
                        isMixing = false,
                        // Setelah kode lain terbaca, kamera berhenti dan alasannya ditulis di bawah kode sendiri.
                        step = KitaStep.CODE,
                        problem = when (result) {
                            MixKitaRepository.Result.OwnCode -> KitaProblem.OWN_CODE
                            MixKitaRepository.Result.NoHistory -> KitaProblem.NO_HISTORY
                            MixKitaRepository.Result.NotFound -> KitaProblem.NOT_FOUND
                            else -> KitaProblem.NOT_A_CODE
                        },
                    )
                }
            }
        }
    }
}
