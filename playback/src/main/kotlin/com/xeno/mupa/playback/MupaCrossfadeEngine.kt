package com.xeno.mupa.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.xeno.mupa.core.model.quietly
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class TrackAudioFeatures(
    val bpm: Float? = null,
    /** Loudness relatif (dB, mis. -8.8 dB dari ReplayGain Deezer atau estimasi RMS). */
    val loudnessDb: Float? = null,
    /** Energi 0..1 untuk mencegah lonjakan suasana ekstrem di antrean. */
    val energy: Float? = null,
    /** Durasi hening awal (ms) agar lagu masuk langsung tanpa jeda kosong. */
    val introSilenceMs: Long = 0L,
)

data class SuperCrossfadePlan(
    val durationMs: Long,
    /** Mulai overlap sedikit lebih awal (sebelum lagu habis total) agar ritme lagu lama masih hidup! */
    val earlyOutroLeadMs: Long = 0L,
    val useDjFilterSweep: Boolean = false,
    val waitForRealBeat: Boolean = false,
    /** Kecepatan konstan dek masuk (set SEKALI sebelum play -> 0 stutter!), lalu meluncur ke 1.0x pasca-swap. */
    val incomingLockedSpeed: Float = 1f,
    val incomingCueOffsetMs: Long = 0L,
    val incomingLoudnessTrim: Float = 1f,
    val label: String = "Standar",
)

data class SuperCrossfadeTelemetry(
    val activeTrackId: String? = null,
    val activeBpm: Float? = null,
    val nextBpm: Float? = null,
    val compatibilityLabel: String? = null,
    val isTransitioning: Boolean = false,
)

/**
 * Konfigurasi live Crossfade (0..12 detik) & Super Crossfade (DJ HPF/LPF Sweep + Tempo-Lock + Outro Cue).
 */
object MupaCrossfadeConfig {
    const val MIN_SECONDS = 0
    const val MAX_SECONDS = 12
    const val DEFAULT_SECONDS = 5

    private val durationSecondsAtomic = AtomicInteger(DEFAULT_SECONDS)
    private val superCrossfadeAtomic = AtomicBoolean(false)
    private val clubDjModeAtomic = AtomicBoolean(false)
    private val sleepTimerEndOfTrackAtomic = AtomicBoolean(false)
    private val sleepTimerSuppressCrossfadeAtomic = AtomicBoolean(false)
    @Volatile
    private var sleepTimerMasterGainVolatile: Float = 1f
    @Volatile
    private var userPlaybackSpeedVolatile: Float = 1f
    @Volatile
    private var userPlaybackPitchVolatile: Float = 1f
    private val currentPlayingTrackIdAtomic = AtomicReference<String?>(null)
    private val trackFeaturesStore = ConcurrentHashMap<String, TrackAudioFeatures>()

    private val _bpmVersion = MutableStateFlow(0)
    val bpmVersion: StateFlow<Int> = _bpmVersion.asStateFlow()

    private val _telemetry = MutableStateFlow(SuperCrossfadeTelemetry())
    val telemetry: StateFlow<SuperCrossfadeTelemetry> = _telemetry.asStateFlow()

    fun getDurationSeconds(): Int = durationSecondsAtomic.get()

    fun setDurationSeconds(seconds: Int) {
        durationSecondsAtomic.set(seconds.coerceIn(MIN_SECONDS, MAX_SECONDS))
    }

    fun isSuperCrossfadeEnabled(): Boolean = superCrossfadeAtomic.get()

    fun setSuperCrossfadeEnabled(enabled: Boolean) {
        superCrossfadeAtomic.set(enabled)
    }

    fun isClubDjMode(): Boolean = clubDjModeAtomic.get()

    fun setClubDjMode(enabled: Boolean) {
        clubDjModeAtomic.set(enabled)
    }

    fun isSleepTimerEndOfTrack(): Boolean = sleepTimerEndOfTrackAtomic.get()

    fun setSleepTimerEndOfTrack(enabled: Boolean) {
        sleepTimerEndOfTrackAtomic.set(enabled)
    }

    fun isSleepTimerSuppressingCrossfade(): Boolean = sleepTimerSuppressCrossfadeAtomic.get()

    fun setSleepTimerSuppressCrossfade(suppress: Boolean) {
        sleepTimerSuppressCrossfadeAtomic.set(suppress)
    }

    fun isSleepTimerBlockingNewCrossfade(): Boolean =
        sleepTimerEndOfTrackAtomic.get() || sleepTimerSuppressCrossfadeAtomic.get()

    fun getSleepTimerMasterGain(): Float = sleepTimerMasterGainVolatile

    fun setSleepTimerMasterGain(gain: Float) {
        sleepTimerMasterGainVolatile = gain.coerceIn(0f, 1f)
    }

    fun resetSleepTimerState() {
        sleepTimerEndOfTrackAtomic.set(false)
        sleepTimerSuppressCrossfadeAtomic.set(false)
        sleepTimerMasterGainVolatile = 1f
    }

    fun getUserPlaybackSpeed(): Float = userPlaybackSpeedVolatile

    fun getUserPlaybackPitch(): Float = userPlaybackPitchVolatile

    fun getUserPlaybackParameters(): PlaybackParameters =
        PlaybackParameters(userPlaybackSpeedVolatile, userPlaybackPitchVolatile)

    fun setUserPlaybackParameters(speed: Float, pitch: Float) {
        userPlaybackSpeedVolatile = speed.coerceIn(0.50f, 2.0f)
        userPlaybackPitchVolatile = pitch.coerceIn(0.75f, 1.25f)
    }

    fun getCurrentPlayingTrackId(): String? = currentPlayingTrackIdAtomic.get()

    fun setCurrentPlayingTrackId(trackId: String?) {
        currentPlayingTrackIdAtomic.set(trackId)
    }

    fun putTrackBpm(trackId: String, bpm: Float) {
        if (trackId.isBlank() || bpm < 45f || bpm > 220f || bpm.isNaN()) return
        val existing = trackFeaturesStore[trackId]
        val updated = (existing ?: TrackAudioFeatures()).copy(bpm = bpm)
        trackFeaturesStore[trackId] = updated
        if (existing?.bpm == null || abs(existing.bpm - bpm) >= 1f) {
            _bpmVersion.value = _bpmVersion.value + 1
        }
    }

    fun putTrackFeatures(trackId: String, features: TrackAudioFeatures) {
        if (trackId.isBlank()) return
        val existing = trackFeaturesStore[trackId]
        val merged = TrackAudioFeatures(
            bpm = features.bpm?.takeIf { it in 45f..220f } ?: existing?.bpm,
            loudnessDb = features.loudnessDb ?: existing?.loudnessDb,
            energy = features.energy ?: existing?.energy,
            introSilenceMs = if (features.introSilenceMs > 0L) features.introSilenceMs else (existing?.introSilenceMs ?: 0L),
        )
        trackFeaturesStore[trackId] = merged
        if (merged.bpm != existing?.bpm) {
            _bpmVersion.value = _bpmVersion.value + 1
        }
    }

    fun getTrackFeatures(trackId: String?): TrackAudioFeatures? = trackId?.let { trackFeaturesStore[it] }

    fun getTrackBpm(trackId: String?): Float? = trackId?.let { trackFeaturesStore[it]?.bpm }

    fun snapshotTrackBpms(): Map<String, Float> {
        val out = HashMap<String, Float>(trackFeaturesStore.size)
        trackFeaturesStore.forEach { (id, f) ->
            val b = f.bpm
            if (b != null) out[id] = b
        }
        return out
    }

    fun snapshotTrackFeatures(): Map<String, TrackAudioFeatures> = HashMap(trackFeaturesStore)

    internal fun updateTelemetry(telemetry: SuperCrossfadeTelemetry) {
        _telemetry.value = telemetry
    }

    /** Jarak tempo harmonik (termasuk half-time & double-time, mis. 72 <-> 144 BPM). */
    fun harmonicBpmDistance(bpmA: Float, bpmB: Float): Float {
        if (bpmA <= 0f || bpmB <= 0f) return Float.MAX_VALUE
        val direct = abs(bpmA - bpmB)
        val half = abs(bpmA - (bpmB * 0.5f))
        val dbl = abs(bpmA - (bpmB * 2.0f))
        return minOf(direct, half, dbl)
    }

    /**
     * Rasio Tempo-Lock konstan (±8% pitch-safe) untuk mengunci ketukan dek masuk ke BPM lagu keluar.
     */
    fun computeConstantTempoLockSpeed(outgoingBpm: Float, incomingBpm: Float): Float {
        if (outgoingBpm <= 0f || incomingBpm <= 0f) return 1f
        val candidates = listOf(incomingBpm, incomingBpm * 0.5f, incomingBpm * 2.0f)
        val closest = candidates.minByOrNull { abs(outgoingBpm - it) } ?: incomingBpm
        val ratio = outgoingBpm / closest
        return if (ratio in 0.92f..1.08f) ratio else 1f
    }

    fun computeSmartFadePlan(
        currentFeatures: TrackAudioFeatures?,
        nextFeatures: TrackAudioFeatures?,
        baseSeconds: Int,
        superEnabled: Boolean,
    ): SuperCrossfadePlan {
        val safeBase = baseSeconds.coerceIn(0, MAX_SECONDS)
        if (safeBase <= 0) {
            return SuperCrossfadePlan(durationMs = 0L, label = "Mati")
        }
        if (!superEnabled) {
            return SuperCrossfadePlan(durationMs = safeBase * 1_000L, useDjFilterSweep = false, label = "${safeBase}d")
        }

        val loudnessTrim = if (currentFeatures?.loudnessDb != null && nextFeatures?.loudnessDb != null) {
            val deltaDb = (currentFeatures.loudnessDb - nextFeatures.loudnessDb).coerceIn(-3.0f, 3.0f)
            10.0.pow(deltaDb / 20.0).toFloat().coerceIn(0.75f, 1.25f)
        } else {
            1f
        }
        val cueOffset = (nextFeatures?.introSilenceMs ?: 0L).coerceIn(0L, 3_500L)

        val currentBpm = currentFeatures?.bpm
        val nextBpm = nextFeatures?.bpm
        if (currentBpm == null || nextBpm == null) {
            val sec = maxOf(safeBase, 8).coerceIn(8, 11)
            return SuperCrossfadePlan(
                durationMs = sec * 1_000L,
                earlyOutroLeadMs = 3_500L,
                useDjFilterSweep = true,
                waitForRealBeat = true,
                incomingLockedSpeed = 1f,
                incomingCueOffsetMs = cueOffset,
                incomingLoudnessTrim = loudnessTrim,
                label = currentBpm?.let { "${it.roundToInt()} BPM" } ?: "DJ Mix",
            )
        }

        val dist = harmonicBpmDistance(currentBpm, nextBpm)
        val lockedSpeed = computeConstantTempoLockSpeed(currentBpm, nextBpm)
        return when {
            dist <= 10f -> {
                // Tempo dekat / harmonik -> DJ Mix panjang 10-12 dtk + Tempo-Lock nyata + masuk lebih awal saat beat masih hidup!
                val sec = maxOf(safeBase, 10).coerceIn(10, 12)
                SuperCrossfadePlan(
                    durationMs = sec * 1_000L,
                    earlyOutroLeadMs = 4_500L,
                    useDjFilterSweep = true,
                    waitForRealBeat = true,
                    incomingLockedSpeed = lockedSpeed,
                    incomingCueOffsetMs = cueOffset,
                    incomingLoudnessTrim = loudnessTrim,
                    label = "${currentBpm.roundToInt()} → ${nextBpm.roundToInt()} BPM",
                )
            }
            dist <= 22f -> {
                val sec = maxOf(safeBase, 8).coerceIn(7, 10)
                SuperCrossfadePlan(
                    durationMs = sec * 1_000L,
                    earlyOutroLeadMs = 3_000L,
                    useDjFilterSweep = true,
                    waitForRealBeat = true,
                    incomingLockedSpeed = lockedSpeed,
                    incomingCueOffsetMs = cueOffset,
                    incomingLoudnessTrim = loudnessTrim,
                    label = "${currentBpm.roundToInt()} → ${nextBpm.roundToInt()} BPM",
                )
            }
            else -> {
                // Tempo jauh -> DJ Filter Sweep bersih 5-6 dtk tanpa tempo-stretch berlebihan
                val sec = safeBase.coerceIn(5, 6)
                SuperCrossfadePlan(
                    durationMs = sec * 1_000L,
                    earlyOutroLeadMs = 2_000L,
                    useDjFilterSweep = true,
                    waitForRealBeat = false,
                    incomingLockedSpeed = 1f,
                    incomingCueOffsetMs = cueOffset,
                    incomingLoudnessTrim = loudnessTrim,
                    label = "${currentBpm.roundToInt()} → ${nextBpm.roundToInt()} BPM",
                )
            }
        }
    }

    fun computeEqualPowerGains(progress: Float): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f)
        val s = p * p * p * (p * (p * 6f - 15f) + 10f)
        val angle = s * (PI / 2.0)
        val outGain = cos(angle).coerceAtLeast(0.0).pow(1.12).toFloat().coerceIn(0f, 1f)
        val inGain = sin(angle).coerceAtLeast(0.0).pow(1.12).toFloat().coerceIn(0f, 1f)
        return outGain to inGain
    }

    /**
     * Unity Sum-Cap Crossfade (v4.9.0): menjamin `outGain + inGain <= 1.0f` secara simetris di seluruh titik kurva
     * sehingga penjumlahan dua dek tidak pernah clipping atau melonjak loudness pada master lagu modern.
     */
    fun computeUnityCappedGains(progress: Float): Pair<Float, Float> {
        val (rawOut, rawIn) = computeEqualPowerGains(progress)
        val sum = rawOut + rawIn
        val cappedOut: Float
        val cappedIn: Float
        if (sum > 1f) {
            val inv = 1f / sum
            cappedOut = (rawOut * inv).coerceIn(0f, 1f)
            cappedIn = (rawIn * inv).coerceIn(0f, 1f)
        } else {
            cappedOut = rawOut
            cappedIn = rawIn
        }
        // v5.2.0 Analytical Headroom: jaga energi RMS gabungan (a² + b² <= 1.0)
        val energySq = cappedOut * cappedOut + cappedIn * cappedIn
        return if (energySq > 1f) {
            val scale = 1f / kotlin.math.sqrt(energySq.toDouble()).toFloat()
            (cappedOut * scale).coerceIn(0f, 1f) to (cappedIn * scale).coerceIn(0f, 1f)
        } else {
            cappedOut to cappedIn
        }
    }

    /**
     * Gapless Album Guard (v5.2.0):
     * Jika 2 lagu berurutan berasal dari album yang sama dan tidak memiliki jeda hening di batas outro/intro,
     * pertahankan transisi gapless asli album (jangan dipotong crossfade).
     */
    fun isGaplessSameAlbumTransition(
        currentAlbum: String?,
        nextAlbum: String?,
        isOutroQuiet: Boolean,
        nextIntroSilenceMs: Long,
    ): Boolean {
        val a = currentAlbum?.trim()?.takeIf { it.length >= 2 } ?: return false
        val b = nextAlbum?.trim()?.takeIf { it.length >= 2 } ?: return false
        if (!a.equals(b, ignoreCase = true)) return false
        return !isOutroQuiet && nextIntroSilenceMs < 350L
    }
}

/**
 * Mesin Crossfade Dual-Deck Ping-Pong + Super Crossfade DJ Nyata:
 * - Butterworth HPF (masuk) & LPF (keluar) sweep yang terdengar jelas & hangat di speaker HP maupun earphone.
 * - Constant Tempo-Lock (±8%) diset SEKALI sebelum play() (0 stutter!), lalu meluncur halus ke 1.0x pasca-swap.
 * - Masuk lebih awal saat outro beat masih hidup + otomatis skip intro sunyi dek masuk!
 * - Menjaga dek standby tetap hangat saat user menggeser seekbar ke ujung lagu untuk mengetes transisi.
 */
@OptIn(UnstableApi::class)
class MupaCrossfadeEngine(
    private val context: Context,
    initialActivePlayer: ExoPlayer,
    initialActiveMixDsp: MupaMixDspProcessor?,
    private val dataSourceFactory: DataSource.Factory,
    private val extractorsFactory: androidx.media3.extractor.ExtractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory(),
    private val forceFloatOutputProvider: () -> Boolean = { false },
    private val loadErrorHandlingPolicy: LoadErrorHandlingPolicy = DefaultLoadErrorHandlingPolicy(),
    private val audioProcessorsFactory: () -> Pair<List<AudioProcessor>, MupaMixDspProcessor>,
    private val onReleaseProcessors: (List<AudioProcessor>) -> Unit = {},
    private val onActivePlayerSwapped: (ExoPlayer) -> Unit = {},
) {
    private val handler = Handler(Looper.getMainLooper())
    private val musicAudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private var activePlayer: ExoPlayer = initialActivePlayer
    private var activeMixDsp: MupaMixDspProcessor? = initialActiveMixDsp
    private var activeExtraProcessors: List<AudioProcessor>? = null
    private var standbyPlayer: ExoPlayer? = null
    private var standbyMixDsp: MupaMixDspProcessor? = null
    private var standbyExtraProcessors: List<AudioProcessor>? = null
    private val createdExtraProcessors = mutableListOf<List<AudioProcessor>>()

    private var stagedMediaId: String? = null
    private var stagedTargetIndex: Int = C.INDEX_UNSET
    private var isStandbyReady: Boolean = false

    private var isCrossfading: Boolean = false
    private var isCrossfadePaused: Boolean = false
    private var crossfadeHeardMs: Double = 0.0
    private var lastCrossfadeTrackPosMs: Long = -1L
    private var activeCrossfadeDurationMs: Long = 0L
    private var activeFadePlan: SuperCrossfadePlan = SuperCrossfadePlan(durationMs = 5_000L)
    private var handoffTargetIndex: Int = C.INDEX_UNSET
    private var isPerformingSwap: Boolean = false
    private var incomingSilenceNudged: Boolean = false

    // Pemulihan halus tempo pasca-swap kembali ke kecepatan & nada Studio pilihan pengguna (0 stutter!)
    private var currentPostSwapSpeed: Float = 1f
    private var isTempoRecoveryActive: Boolean = false
    private var activeTempoLockRatio: Float = 1f
    private val tempoRecoveryRunnable = object : Runnable {
        override fun run() {
            val targetParams = MupaCrossfadeConfig.getUserPlaybackParameters()
            val targetSpeed = targetParams.speed
            val targetPitch = targetParams.pitch
            if (isCrossfading || !isTempoRecoveryActive || abs(currentPostSwapSpeed - targetSpeed) < 0.004f) {
                isTempoRecoveryActive = false
                currentPostSwapSpeed = targetSpeed
                if (activePlayer.playbackParameters != targetParams) {
                    activePlayer.playbackParameters = targetParams
                }
                return
            }
            val diff = targetSpeed - currentPostSwapSpeed
            val step = diff.coerceIn(-0.005f, 0.005f)
            currentPostSwapSpeed += step
            if (abs(currentPostSwapSpeed - targetSpeed) < 0.004f) {
                isTempoRecoveryActive = false
                currentPostSwapSpeed = targetSpeed
                activePlayer.playbackParameters = targetParams
            } else {
                activePlayer.playbackParameters = PlaybackParameters(currentPostSwapSpeed.coerceIn(0.50f, 2.0f), targetPitch)
                handler.postDelayed(this, TEMPO_RECOVERY_STEP_MS)
            }
        }
    }

    private val activeListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // v5.2.0 Paired Pause/Resume: jeda di tengah crossfade menjeda KEDUA dek & melanjutkan mulus dari titik yang sama!
            if (isCrossfading && !isPerformingSwap) {
                if (!playWhenReady) {
                    isCrossfadePaused = true
                    standbyPlayer?.playWhenReady = false
                    handler.removeCallbacks(pollRunnable)
                } else if (isCrossfadePaused && activePlayer.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    isCrossfadePaused = false
                    lastCrossfadeTrackPosMs = activePlayer.currentPosition.coerceAtLeast(0L)
                    standbyPlayer?.playWhenReady = true
                    schedulePollIfNeeded()
                }
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            // v6.3.1 Hotfix Audio Focus: standbyPlayer memiliki handleAudioFocus=false -> wajib ikut dijeda saat
            // activePlayer kehilangan AudioFocus sementara (TikTok/Reels/Telepon) agar tidak bocor suara!
            if (isCrossfading && !isPerformingSwap) {
                if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    isCrossfadePaused = true
                    standbyPlayer?.playWhenReady = false
                    handler.removeCallbacks(pollRunnable)
                } else if (isCrossfadePaused && activePlayer.playWhenReady) {
                    isCrossfadePaused = false
                    lastCrossfadeTrackPosMs = activePlayer.currentPosition.coerceAtLeast(0L)
                    standbyPlayer?.playWhenReady = true
                    schedulePollIfNeeded()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                handler.removeCallbacks(idleStandbyCleanupRunnable)
            } else if (!isCrossfading) {
                scheduleIdleStandbyCleanup()
            }
            schedulePollIfNeeded()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            MupaCrossfadeConfig.setCurrentPlayingTrackId(mediaItem?.mediaId)
            activeMixDsp?.resetAudioDetection()
            if (!isPerformingSwap) {
                stopTempoRecovery()
                cancelCrossfade(resetActiveVolume = true)
                clearStandbyDeck()
            }
            schedulePollIfNeeded()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (!isPerformingSwap && reason == Player.DISCONTINUITY_REASON_SEEK) {
                cancelCrossfade(resetActiveVolume = true)
                // JANGAN bersihkan dek standby jika lagu berikutnya sama -> seek ke ujung langsung siap Super Crossfade!
                val nextIdx = activePlayer.nextMediaItemIndex
                val nextId = if (nextIdx != C.INDEX_UNSET) activePlayer.getMediaItemAt(nextIdx).mediaId else null
                if (nextId != stagedMediaId) {
                    clearStandbyDeck()
                }
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            if (isPerformingSwap || isTempoRecoveryActive) return
            // Sinkronkan perubahan Kecepatan & Nada Studio secara live ke dek standby (termasuk saat crossfade berjalan!)
            val userParams = MupaCrossfadeConfig.getUserPlaybackParameters()
            val standby = standbyPlayer ?: return
            val desiredStandby = if (isCrossfading && abs(activeTempoLockRatio - 1f) >= 0.008f) {
                PlaybackParameters((userParams.speed * activeTempoLockRatio).coerceIn(0.50f, 2.0f), userParams.pitch)
            } else {
                userParams
            }
            if (standby.playbackParameters != desiredStandby) {
                standby.playbackParameters = desiredStandby
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!isPerformingSwap && (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE)) {
                cancelCrossfade(resetActiveVolume = true)
            }
            schedulePollIfNeeded()
        }
    }

    private val standbyListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            isStandbyReady = playbackState == Player.STATE_READY
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            cancelCrossfade(resetActiveVolume = true)
            clearStandbyDeck()
        }
    }

    private val idleStandbyCleanupRunnable = Runnable {
        if (!activePlayer.isPlaying && !isCrossfading) {
            releaseIdleStandbyPlayer()
        }
    }

    private fun scheduleIdleStandbyCleanup() {
        handler.removeCallbacks(idleStandbyCleanupRunnable)
        if (standbyPlayer != null) {
            handler.postDelayed(idleStandbyCleanupRunnable, STANDBY_IDLE_RELEASE_MS)
        }
    }

    /**
     * v2.4 Battery & RAM: Lepas dek standby ExoPlayer jika dijeda > 30 dtk atau crossfade dimatikan,
     * menghemat ~10 MB RAM, decoder, dan WakeLock. Akan dibuat ulang otomatis saat mendekati outro.
     */
    private fun releaseIdleStandbyPlayer() {
        stagedMediaId = null
        stagedTargetIndex = C.INDEX_UNSET
        isStandbyReady = false
        standbyMixDsp?.setPassThrough()
        val stale = standbyPlayer ?: return
        val staleProcs = standbyExtraProcessors
        standbyPlayer = null
        standbyMixDsp = null
        standbyExtraProcessors = null
        quietly {
            stale.removeListener(standbyListener)
            stale.setWakeMode(C.WAKE_MODE_NONE)
            stale.release()
        }
        if (staleProcs != null) {
            createdExtraProcessors.remove(staleProcs)
            quietly { onReleaseProcessors(staleProcs) }
        }
    }

    private fun computeNextMonitorDelayMs(): Long {
        if (isCrossfading) return FADE_STEP_MS
        val configuredSec = MupaCrossfadeConfig.getDurationSeconds()
        val superEnabled = MupaCrossfadeConfig.isSuperCrossfadeEnabled()
        if (configuredSec <= 0 && !superEnabled) return IDLE_MONITOR_INTERVAL_MS
        val durationMs = activePlayer.duration
        if (durationMs <= 0L || durationMs == C.TIME_UNSET) return FAR_MONITOR_INTERVAL_MS
        val remainingMs = (durationMs - activePlayer.currentPosition).coerceAtLeast(0L)
        return when {
            remainingMs > 45_000L && stagedMediaId == null -> FAR_MONITOR_INTERVAL_MS
            remainingMs > 25_000L -> MID_MONITOR_INTERVAL_MS
            else -> MONITOR_INTERVAL_MS
        }
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            tick()
            val delayMs = computeNextMonitorDelayMs()
            if (activePlayer.isPlaying || isCrossfading) {
                handler.postDelayed(this, delayMs)
            }
        }
    }

    fun attach() {
        activePlayer.addListener(activeListener)
        MupaCrossfadeConfig.setCurrentPlayingTrackId(activePlayer.currentMediaItem?.mediaId)
        schedulePollIfNeeded()
    }

    fun currentActivePlayer(): ExoPlayer = activePlayer

    fun currentActiveMixDsp(): MupaMixDspProcessor? = activeMixDsp

    /** Terapkan Speed & Pitch Studio langsung ke dek aktif & standby dalam 0ms (tanpa menunggu MediaController IPC). */
    fun applyPlaybackParametersDirect(speed: Float, pitch: Float) {
        MupaCrossfadeConfig.setUserPlaybackParameters(speed, pitch)
        val userParams = MupaCrossfadeConfig.getUserPlaybackParameters()
        handler.removeCallbacks(tempoRecoveryRunnable)
        isTempoRecoveryActive = false
        currentPostSwapSpeed = userParams.speed
        if (activePlayer.playbackParameters != userParams) {
            activePlayer.playbackParameters = userParams
        }
        standbyPlayer?.let { standby ->
            val desiredStandby = if (isCrossfading && abs(activeTempoLockRatio - 1f) >= 0.008f) {
                PlaybackParameters((userParams.speed * activeTempoLockRatio).coerceIn(0.50f, 2.0f), userParams.pitch)
            } else {
                userParams
            }
            if (standby.playbackParameters != desiredStandby) {
                standby.playbackParameters = desiredStandby
            }
        }
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        quietly { activePlayer.removeListener(activeListener) }
        quietly {
            standbyPlayer?.removeListener(standbyListener)
            standbyPlayer?.release()
        }
        standbyPlayer = null
        standbyMixDsp = null
        quietly { activePlayer.release() }
        createdExtraProcessors.forEach { list ->
            quietly { onReleaseProcessors(list) }
        }
        createdExtraProcessors.clear()
    }

    private fun schedulePollIfNeeded() {
        handler.removeCallbacks(pollRunnable)
        if (activePlayer.isPlaying || isCrossfading) {
            handler.postDelayed(pollRunnable, computeNextMonitorDelayMs())
        }
    }

    private fun stopTempoRecovery() {
        handler.removeCallbacks(tempoRecoveryRunnable)
        isTempoRecoveryActive = false
        activeTempoLockRatio = 1f
        val userParams = MupaCrossfadeConfig.getUserPlaybackParameters()
        currentPostSwapSpeed = userParams.speed
        if (activePlayer.playbackParameters != userParams) {
            activePlayer.playbackParameters = userParams
        }
    }

    private fun ensureStandbyPlayer(): ExoPlayer {
        standbyPlayer?.let { return it }
        val (freshProcessors, freshMixDsp) = audioProcessorsFactory()
        createdExtraProcessors.add(freshProcessors)
        standbyExtraProcessors = freshProcessors
        standbyMixDsp = freshMixDsp

        // v5.4.0: Dek standby memakai MupaAdaptiveLoadControl dinamis yang SAMA dengan dek utama
        // sehingga buffer Overdrive/UNLI (60-90s/240-300s) TIDAK hilang setelah Super Crossfade!
        val loadControl = MupaAdaptiveLoadControl()
        val renderersFactory = MupaAudioRenderersFactory(
            context = context,
            forceFloatOutput = forceFloatOutputProvider(),
            audioProcessors = freshProcessors.toTypedArray(),
        )

        return ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
                    .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy),
            )
            .setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .experimentalSetDynamicSchedulingEnabled(true)
            .setWakeMode(C.WAKE_MODE_NONE)
            .build()
            .also { created ->
                created.volume = 1f
                created.playbackParameters = MupaCrossfadeConfig.getUserPlaybackParameters()
                // v5.2.0: cegah dek standby/fading meluncur sendiri ke lagu lain saat selesai
                created.pauseAtEndOfMediaItems = true
                created.addListener(standbyListener)
                standbyPlayer = created
            }
    }

    private fun tick() {
        val configuredSec = MupaCrossfadeConfig.getDurationSeconds()
        val superEnabled = MupaCrossfadeConfig.isSuperCrossfadeEnabled()
        val effectiveBaseSec = if (superEnabled && configuredSec <= 0) 8 else configuredSec

        if (effectiveBaseSec <= 0) {
            if (isCrossfading) cancelCrossfade(resetActiveVolume = true)
            if (standbyPlayer != null) releaseIdleStandbyPlayer()
            return
        }

        if (isCrossfading) {
            if (MupaCrossfadeConfig.isSleepTimerEndOfTrack()) {
                cancelCrossfade(resetActiveVolume = true)
                return
            }
            stepActiveCrossfade()
            return
        }

        if (MupaCrossfadeConfig.isSleepTimerBlockingNewCrossfade()) {
            if (stagedMediaId != null) clearStandbyDeck()
            return
        }

        if (!activePlayer.isPlaying) return
        if (activePlayer.repeatMode == Player.REPEAT_MODE_ONE) return

        val nextIndex = activePlayer.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET || nextIndex == activePlayer.currentMediaItemIndex) return

        val durationMs = activePlayer.duration
        if (durationMs <= 0L || durationMs == C.TIME_UNSET) return

        val positionMs = activePlayer.currentPosition.coerceAtLeast(0L)
        val remainingMs = durationMs - positionMs
        if (remainingMs <= 0L) return

        val currentMediaId = activePlayer.currentMediaItem?.mediaId
        val nextItem = activePlayer.getMediaItemAt(nextIndex)
        MupaCrossfadeConfig.setCurrentPlayingTrackId(currentMediaId)

        val currentFeat = MupaCrossfadeConfig.getTrackFeatures(currentMediaId)
        val nextFeat = MupaCrossfadeConfig.getTrackFeatures(nextItem.mediaId)

        // v5.2.0 Gapless Album Guard: pertahankan transisi asli album kontinu tanpa memotong lagu dengan crossfade
        val currentAlbum = activePlayer.currentMediaItem?.mediaMetadata?.albumTitle?.toString()
        val nextAlbum = nextItem.mediaMetadata.albumTitle?.toString()
        val isGaplessAlbum = MupaCrossfadeConfig.isGaplessSameAlbumTransition(
            currentAlbum = currentAlbum,
            nextAlbum = nextAlbum,
            isOutroQuiet = activeMixDsp?.isOutroQuiet == true,
            nextIntroSilenceMs = nextFeat?.introSilenceMs ?: 0L,
        )
        if (isGaplessAlbum && !activePlayer.shuffleModeEnabled) {
            if (stagedMediaId != null) clearStandbyDeck()
            if (superEnabled) {
                MupaCrossfadeConfig.updateTelemetry(
                    SuperCrossfadeTelemetry(
                        activeTrackId = currentMediaId,
                        activeBpm = currentFeat?.bpm,
                        nextBpm = nextFeat?.bpm,
                        compatibilityLabel = "Gapless Album",
                        isTransitioning = false,
                    ),
                )
            }
            return
        }
        val plan = MupaCrossfadeConfig.computeSmartFadePlan(
            currentFeatures = currentFeat,
            nextFeatures = nextFeat,
            baseSeconds = effectiveBaseSec,
            superEnabled = superEnabled,
        )

        if (superEnabled) {
            MupaCrossfadeConfig.updateTelemetry(
                SuperCrossfadeTelemetry(
                    activeTrackId = currentMediaId,
                    activeBpm = currentFeat?.bpm,
                    nextBpm = nextFeat?.bpm,
                    compatibilityLabel = plan.label,
                    isTransitioning = false,
                ),
            )
        }

        val maxAllowedFadeMs = (durationMs * 3L / 10L).coerceAtLeast(2_000L)
        val effectiveFadeMs = plan.durationMs.coerceAtMost(maxAllowedFadeMs)
        // Super Crossfade v2: Auto-Trim Outro Silence — bila ekor lagu mulai hening berkelanjutan (>1 dtk),
        // tarik masuk lagu berikutnya lebih awal (hingga +5.5 dtk) agar tidak pernah ada jeda sunyi!
        val earlyLeadMs = if (superEnabled && durationMs > 45_000L) {
            val quietMs = activeMixDsp?.outroQuietDurationMs ?: 0L
            val quietBonus = when {
                quietMs >= 1_000L && remainingMs <= durationMs * 28L / 100L -> 5_500L
                activeMixDsp?.isOutroQuiet == true -> 2_800L
                else -> 0L
            }
            plan.earlyOutroLeadMs + quietBonus
        } else {
            0L
        }
        val triggerWindowMs = (effectiveFadeMs + earlyLeadMs).coerceAtMost(durationMs * 35L / 100L)
        val preStageWindowMs = triggerWindowMs + PRE_STAGE_LEAD_MS

        // 1. Pra-muat dek standby 18 detik sebelum jendela mix (selalu siap bahkan saat user seek ke ujung!)
        if (remainingMs <= preStageWindowMs && stagedMediaId != nextItem.mediaId) {
            stageNextOnStandby(nextItem, nextIndex, plan)
        }

        // 2. Mulai DJ Mix saat masuk jendela dan ketukan kick nyata terdeteksi
        if (remainingMs <= triggerWindowMs && remainingMs >= MIN_TRIGGER_REMAINING_MS) {
            if (stagedMediaId == nextItem.mediaId && isStandbyReady) {
                val now = SystemClock.elapsedRealtime()
                val lastBeat = activeMixDsp?.lastBeatElapsedMs ?: 0L
                val justHitRealBeat = lastBeat > 0L && (now - lastBeat) <= REAL_BEAT_SNAP_MS
                val beatGraceExpired = remainingMs <= (triggerWindowMs - MAX_BEAT_WAIT_MS)
                val readyToDrop = !plan.waitForRealBeat || justHitRealBeat || beatGraceExpired
                if (readyToDrop) {
                    val actualFadeMs = remainingMs.coerceAtMost(effectiveFadeMs)
                    startCrossfade(nextIndex, actualFadeMs, plan)
                }
            }
        }
    }

    private fun stageNextOnStandby(item: MediaItem, index: Int, plan: SuperCrossfadePlan) {
        handler.removeCallbacks(idleStandbyCleanupRunnable)
        val standby = ensureStandbyPlayer()
        val scheme = item.localConfiguration?.uri?.scheme?.lowercase()
        val isStreaming = scheme == MupaPlaybackService.STREAM_SCHEME || scheme == "http" || scheme == "https"
        quietly { standby.setWakeMode(if (isStreaming) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL) }
        stagedMediaId = item.mediaId
        stagedTargetIndex = index
        isStandbyReady = false
        standby.stop()
        standby.clearMediaItems()
        standby.playbackParameters = MupaCrossfadeConfig.getUserPlaybackParameters()
        if (plan.useDjFilterSweep && standbyMixDsp != null) {
            standby.volume = 1f
            standbyMixDsp?.prepareIncomingDeck(loudnessTrim = plan.incomingLoudnessTrim)
        } else {
            standbyMixDsp?.setPassThrough()
            standby.volume = 0f
        }
        standby.setMediaItem(item)
        standby.playWhenReady = false
        standby.prepare()
    }

    private fun startCrossfade(targetIndex: Int, fadeDurationMs: Long, plan: SuperCrossfadePlan) {
        val standby = standbyPlayer ?: return
        stopTempoRecovery()
        MupaJointDeckLevel.reset()
        isCrossfading = true
        isCrossfadePaused = false
        incomingSilenceNudged = false
        handoffTargetIndex = targetIndex
        activeFadePlan = plan
        activeCrossfadeDurationMs = fadeDurationMs.coerceAtLeast(1_500L)
        crossfadeHeardMs = 0.0
        lastCrossfadeTrackPosMs = activePlayer.currentPosition.coerceAtLeast(0L)

        // Kunci tempo dek masuk SEKALI sebelum play() relatif terhadap Kecepatan & Nada Studio pengguna!
        val userParams = MupaCrossfadeConfig.getUserPlaybackParameters()
        // v8.1.1: cek playWhenReady & audio focus SEBELUM mengubah role DSP atau playbackParameters!
        if (!activePlayer.playWhenReady || activePlayer.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            isCrossfading = false
            return
        }

        val lockSpeed = plan.incomingLockedSpeed.coerceIn(0.92f, 1.08f)
        val effectiveLockRatio = if (plan.useDjFilterSweep && abs(lockSpeed - 1f) >= 0.008f) lockSpeed else 1f
        activeTempoLockRatio = effectiveLockRatio
        val incomingSpeed = (userParams.speed * effectiveLockRatio).coerceIn(0.50f, 2.0f)
        standby.playbackParameters = PlaybackParameters(incomingSpeed, userParams.pitch)

        val sleepGain = MupaCrossfadeConfig.getSleepTimerMasterGain()
        if (plan.useDjFilterSweep && activeMixDsp != null && standbyMixDsp != null) {
            activePlayer.volume = sleepGain
            standby.volume = sleepGain
            activeMixDsp?.updateMixProgress(MixDeckRole.OUTGOING, 0f, 1f, 1f)
            standbyMixDsp?.prepareIncomingDeck(loudnessTrim = plan.incomingLoudnessTrim)
        } else {
            activeMixDsp?.setPassThrough()
            standbyMixDsp?.setPassThrough()
            standby.volume = 0f
        }
        standby.seekTo(plan.incomingCueOffsetMs.coerceAtLeast(0L))
        standby.play()

        if (MupaCrossfadeConfig.isSuperCrossfadeEnabled()) {
            MupaCrossfadeConfig.updateTelemetry(
                MupaCrossfadeConfig.telemetry.value.copy(
                    compatibilityLabel = plan.label,
                    isTransitioning = true,
                ),
            )
        }
        handler.removeCallbacks(pollRunnable)
        handler.postDelayed(pollRunnable, FADE_STEP_MS)
    }

    private fun stepActiveCrossfade() {
        val standby = standbyPlayer
        if (standby == null) {
            cancelCrossfade(resetActiveVolume = true)
            return
        }
        // v5.2.0 / v8.1.1 Paired Pause & Buffering Guard: saat dijeda atau salah satu dek buffering, tahan progres fade!
        if (isCrossfadePaused || !activePlayer.playWhenReady) {
            return
        }
        val activeBuffering = activePlayer.playbackState == Player.STATE_BUFFERING
        val standbyBuffering = standby.playbackState == Player.STATE_BUFFERING
        if (activeBuffering || standbyBuffering) {
            return
        }

        val curPos = activePlayer.currentPosition.coerceAtLeast(0L)
        val speed = activePlayer.playbackParameters.speed.coerceIn(0.5f, 2f).toDouble()
        if (lastCrossfadeTrackPosMs >= 0L && curPos >= lastCrossfadeTrackPosMs) {
            val deltaPos = (curPos - lastCrossfadeTrackPosMs).coerceIn(0L, 400L)
            crossfadeHeardMs += deltaPos.toDouble() / speed
        }
        lastCrossfadeTrackPosMs = curPos
        val elapsed = crossfadeHeardMs.toLong()
        val durationMs = activePlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val activeRemaining = (durationMs - curPos).coerceAtLeast(0L)

        // Jika dek masuk masih hening total setelah 550ms (intro kosong lagu streaming), lompat cepat +1.8 detik!
        val plan = activeFadePlan
        if (plan.useDjFilterSweep &&
            !incomingSilenceNudged &&
            elapsed >= 550L &&
            standbyMixDsp?.hasDetectedAudioOnDeck == false
        ) {
            incomingSilenceNudged = true
            val standbyDur = standby.duration.takeIf { it > 15_000L && it != C.TIME_UNSET } ?: 0L
            if (standbyDur > 15_000L) {
                val jumpTo = (standby.currentPosition + 1_800L).coerceAtMost(standbyDur / 5L)
                standby.seekTo(jumpTo)
            }
        }

        val progress = (elapsed.toFloat() / activeCrossfadeDurationMs.toFloat()).coerceIn(0f, 1f)
        val (outGain, inGain) = MupaCrossfadeConfig.computeUnityCappedGains(progress)
        val sleepGain = MupaCrossfadeConfig.getSleepTimerMasterGain()

        if (plan.useDjFilterSweep && activeMixDsp != null && standbyMixDsp != null) {
            val trimEase = 1f - ((progress - 0.65f) / 0.35f).coerceIn(0f, 1f)
            val currentTrim = 1f + (plan.incomingLoudnessTrim - 1f) * trimEase
            activeMixDsp?.updateMixProgress(MixDeckRole.OUTGOING, progress, outGain, 1f)
            standbyMixDsp?.updateMixProgress(MixDeckRole.INCOMING, progress, inGain, currentTrim)
            activePlayer.volume = sleepGain
            standby.volume = sleepGain
        } else {
            activePlayer.volume = (outGain * sleepGain).coerceIn(0f, 1f)
            standby.volume = (inGain * sleepGain).coerceIn(0f, 1f)
        }

        if (progress >= 1f || activeRemaining <= SWAP_LEAD_MS) {
            performZeroSeekDeckSwap(standby)
        }
    }

    private fun performZeroSeekDeckSwap(incomingDeck: ExoPlayer) {
        val outgoingDeck = activePlayer
        val outgoingDsp = activeMixDsp
        val incomingDsp = standbyMixDsp
        val totalItems = outgoingDeck.mediaItemCount
        val stagedId = incomingDeck.currentMediaItem?.mediaId
        val targetIdx = when {
            !stagedId.isNullOrBlank() && handoffTargetIndex in 0 until totalItems &&
                outgoingDeck.getMediaItemAt(handoffTargetIndex).mediaId == stagedId -> handoffTargetIndex
            !stagedId.isNullOrBlank() -> (0 until totalItems).firstOrNull {
                outgoingDeck.getMediaItemAt(it).mediaId == stagedId
            } ?: C.INDEX_UNSET
            handoffTargetIndex in 0 until totalItems -> handoffTargetIndex
            else -> C.INDEX_UNSET
        }
        if (targetIdx == C.INDEX_UNSET || targetIdx !in 0 until totalItems) {
            cancelCrossfade(resetActiveVolume = true)
            return
        }

        isPerformingSwap = true
        isCrossfading = false
        isCrossfadePaused = false
        MupaJointDeckLevel.reset()

        val userParams = MupaCrossfadeConfig.getUserPlaybackParameters()
        val lockedSpeedAtSwap = incomingDeck.playbackParameters.speed

        outgoingDeck.volume = 0f
        outgoingDeck.pauseAtEndOfMediaItems = true
        outgoingDeck.playbackParameters = userParams
        outgoingDsp?.setPassThrough()
        incomingDeck.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
        incomingDeck.pauseAtEndOfMediaItems = false
        incomingDsp?.setPassThrough()

        val beforeItems = if (targetIdx > 0) {
            List(targetIdx) { idx -> outgoingDeck.getMediaItemAt(idx) }
        } else {
            emptyList()
        }
        val afterItems = if (targetIdx + 1 < totalItems) {
            List(totalItems - (targetIdx + 1)) { offset ->
                outgoingDeck.getMediaItemAt(targetIdx + 1 + offset)
            }
        } else {
            emptyList()
        }

        incomingDeck.repeatMode = outgoingDeck.repeatMode
        incomingDeck.shuffleModeEnabled = outgoingDeck.shuffleModeEnabled
        if (beforeItems.isNotEmpty()) {
            incomingDeck.addMediaItems(0, beforeItems)
        }
        if (afterItems.isNotEmpty()) {
            incomingDeck.addMediaItems(afterItems)
        }

        outgoingDeck.removeListener(activeListener)
        incomingDeck.removeListener(standbyListener)

        val outgoingProcs = activeExtraProcessors
        val incomingProcs = standbyExtraProcessors
        activePlayer = incomingDeck
        standbyPlayer = outgoingDeck
        activeMixDsp = incomingDsp
        standbyMixDsp = outgoingDsp
        activeExtraProcessors = incomingProcs
        standbyExtraProcessors = outgoingProcs
        activeMixDsp?.resetAudioDetection()

        activePlayer.addListener(activeListener)
        standbyPlayer?.addListener(standbyListener)

        MupaCrossfadeConfig.setCurrentPlayingTrackId(activePlayer.currentMediaItem?.mediaId)
        MupaCrossfadeConfig.updateTelemetry(
            MupaCrossfadeConfig.telemetry.value.copy(isTransitioning = false),
        )

        stagedMediaId = null
        stagedTargetIndex = C.INDEX_UNSET
        isStandbyReady = false
        handoffTargetIndex = C.INDEX_UNSET

        // Sesi pindah ke dek baru SEBELUM dek lama dihentikan. Bila dibalik, Media3 melihat musik berhenti sesaat dan
        // melepas foreground, lalu Android menolak memintanya lagi dari latar belakang.
        onActivePlayerSwapped(activePlayer)

        outgoingDeck.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ false)
        outgoingDeck.pause()
        outgoingDeck.stop()
        outgoingDeck.clearMediaItems()

        incomingDeck.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ true)

        // Setelah swap selesai, luncurkan kecepatan dek aktif kembali ke Kecepatan & Nada Studio pengguna (0 stutter!)
        activeTempoLockRatio = 1f
        if (abs(lockedSpeedAtSwap - userParams.speed) >= 0.008f) {
            currentPostSwapSpeed = lockedSpeedAtSwap
            isTempoRecoveryActive = true
            handler.removeCallbacks(tempoRecoveryRunnable)
            handler.postDelayed(tempoRecoveryRunnable, TEMPO_RECOVERY_STEP_MS)
        } else {
            isTempoRecoveryActive = false
            currentPostSwapSpeed = userParams.speed
            activePlayer.playbackParameters = userParams
        }

        isPerformingSwap = false
        schedulePollIfNeeded()
    }

    private fun cancelCrossfade(resetActiveVolume: Boolean) {
        isCrossfading = false
        isCrossfadePaused = false
        crossfadeHeardMs = 0.0
        lastCrossfadeTrackPosMs = -1L
        handoffTargetIndex = C.INDEX_UNSET
        MupaJointDeckLevel.reset()
        activeMixDsp?.setPassThrough()
        standbyMixDsp?.setPassThrough()
        if (resetActiveVolume) {
            activePlayer.volume = MupaCrossfadeConfig.getSleepTimerMasterGain()
        }
        activeTempoLockRatio = 1f
        standbyPlayer?.let { standby ->
            quietly {
                standby.volume = 0f
                standby.playbackParameters = MupaCrossfadeConfig.getUserPlaybackParameters()
                standby.pause()
            }
        }
        MupaCrossfadeConfig.updateTelemetry(
            MupaCrossfadeConfig.telemetry.value.copy(isTransitioning = false),
        )
    }

    private fun clearStandbyDeck() {
        stagedMediaId = null
        stagedTargetIndex = C.INDEX_UNSET
        isStandbyReady = false
        standbyMixDsp?.setPassThrough()
        standbyPlayer?.let { standby ->
            quietly {
                standby.setWakeMode(C.WAKE_MODE_NONE)
                standby.playbackParameters = MupaCrossfadeConfig.getUserPlaybackParameters()
                standby.stop()
                standby.clearMediaItems()
            }
        }
    }

    companion object {
        private const val MONITOR_INTERVAL_MS = 160L
        private const val MID_MONITOR_INTERVAL_MS = 500L
        private const val FAR_MONITOR_INTERVAL_MS = 1_500L
        private const val IDLE_MONITOR_INTERVAL_MS = 2_500L
        private const val STANDBY_IDLE_RELEASE_MS = 30_000L
        private const val FADE_STEP_MS = 16L
        private const val PRE_STAGE_LEAD_MS = 18_000L
        private const val MIN_TRIGGER_REMAINING_MS = 500L
        private const val SWAP_LEAD_MS = 60L
        private const val REAL_BEAT_SNAP_MS = 140L
        private const val MAX_BEAT_WAIT_MS = 900L
        private const val TEMPO_RECOVERY_STEP_MS = 260L
    }
}
