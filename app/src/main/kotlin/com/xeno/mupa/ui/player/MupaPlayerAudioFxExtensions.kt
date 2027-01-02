package com.xeno.mupa.ui.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPaletteCache
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.SmartShuffleEngine
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import java.io.File
import com.xeno.mupa.data.audio.MupaAudioFxStore
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.lyrics.LyricsRepository
import com.xeno.mupa.data.lyrics.LyricsRequest
import com.xeno.mupa.data.lyrics.syncQuality
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.streaming.SmartTempoQueueOrderer
import com.xeno.mupa.data.streaming.TrackBpmResolver
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import com.xeno.mupa.playback.MupaCrossfadeConfig
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.MupaPlaybackService
import com.xeno.mupa.playback.QueuePersistenceStore
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.ProviderRegistry
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.StreamingRadioProvider
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import com.xeno.mupa.widget.MupaWidgetUpdater
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject


internal fun MupaPlayerViewModel.detectActiveAudioDeviceImpl(): MupaAudioDeviceProfileHelper.ResolvedAudioDevice =
    MupaAudioDeviceProfileHelper.detectActiveDevice(appContext)

internal fun MupaPlayerViewModel.scheduleAudioDeviceRouteCheckImpl() {
    deviceRouteCheckJob?.cancel()
    deviceRouteCheckJob = viewModelScope.launch {
        val firstCheck = detectActiveAudioDeviceImpl()
        if (firstCheck.isGenericTransientName) {
            // Tunggu handshake Bluetooth stabil ~350 ms agar nama generik sementara tidak salah menulis/menimpa profil
            delay(350L)
            val stableCheck = detectActiveAudioDeviceImpl()
            if (stableCheck.isGenericTransientName && activeDeviceProfileKind == "bluetooth" && activeDeviceProfileKey != "bt_generic") {
                return@launch
            }
            if (stableCheck.profileKey != activeDeviceProfileKey || stableCheck.displayLabel != _uiState.value.activeAudioProfileLabel) {
                loadAndApplyDeviceAudioProfileImpl(stableCheck)
            }
        } else {
            if (firstCheck.profileKey != activeDeviceProfileKey || firstCheck.displayLabel != _uiState.value.activeAudioProfileLabel) {
                loadAndApplyDeviceAudioProfileImpl(firstCheck)
            }
        }
    }
}

private fun savedAudioProfileOptions(context: Context): List<SavedAudioProfileOption> =
    MupaAudioDeviceProfileHelper.listSavedProfiles(context).map { saved ->
        SavedAudioProfileOption(
            key = saved.key,
            label = saved.label,
            kind = saved.kind,
            eq = MupaAudioDeviceProfileHelper.loadProfile(context, saved.key).preset,
            effects = MupaAudioFxStore.load(context, saved.key).activeEffectCount,
        )
    }

internal fun MupaPlayerViewModel.refreshSavedAudioProfilesListImpl(activeKey: String = activeDeviceProfileKey) {
    val saved = savedAudioProfileOptions(appContext)
    val activeSaved = MupaAudioDeviceProfileHelper.hasSavedProfile(appContext, activeKey)
    _uiState.update {
        it.copy(
            isActiveAudioProfileSaved = activeSaved,
            savedAudioProfiles = saved,
        )
    }
}

/** Dipakai layar aplikasi dan pemutar yang berjalan tanpa layar, supaya suaranya sama. */
internal fun applyDeviceSound(
    context: Context,
    profileKey: String,
    equalizer: FiveBandEqualizerProcessor,
    effects: MupaAudioFxChainProcessor,
): Pair<MupaAudioDeviceProfileHelper.LoadedDeviceAudioProfile, MupaAudioFxConfig> {
    val sound = MupaAudioDeviceProfileHelper.loadProfile(context, profileKey)
    val fx = MupaAudioFxStore.load(context, profileKey)
    equalizer.setBandGains(sound.gainsDb)
    equalizer.setSubBassPunchDb(sound.subBassDb)
    equalizer.setVolumeBoostPercent(sound.volumeBoostPercent)
    effects.updateConfig(fx)
    MupaCrossfadeConfig.setUserPlaybackParameters(sound.playbackSpeed, sound.playbackPitch)
    return sound to fx
}

internal fun MupaPlayerViewModel.loadAndApplyDeviceAudioProfileImpl(device: MupaAudioDeviceProfileHelper.ResolvedAudioDevice) {
    if (!device.isGenericTransientName) {
        MupaAudioDeviceProfileHelper.migrateLegacyBluetoothIfNeeded(appContext, device)
    }
    activeDeviceProfileKey = device.profileKey
    activeDeviceProfileKind = device.kind
    quietly {
        val (loaded, loadedFx) = applyDeviceSound(appContext, device.profileKey, equalizerProcessor, audioFxChainProcessor)
        val savedList = savedAudioProfileOptions(appContext)
        com.xeno.mupa.playback.MupaAudioEnergyBridge.markPlaybackSegmentBoundary()
        _uiState.update {
            it.copy(
                eqPreset = loaded.preset,
                eqGainsDb = loaded.gainsDb,
                eqSubBassDb = loaded.subBassDb,
                volumeBoostPercent = loaded.volumeBoostPercent,
                playbackSpeed = loaded.playbackSpeed,
                playbackPitch = loaded.playbackPitch,
                activeAutoEqName = loaded.activeAutoEqName,
                activeAudioProfileKey = device.profileKey,
                activeAudioProfileLabel = device.displayLabel,
                activeAudioProfileKind = device.kind,
                isActiveAudioProfileSaved = loaded.hasSavedData,
                savedAudioProfiles = savedList,
                audioFxConfig = loadedFx,
            )
        }
        if (!MupaMediaSessionBridge.dispatchPlaybackParameters(loaded.playbackSpeed, loaded.playbackPitch)) {
            withController { ctrl ->
                ctrl.playbackParameters = androidx.media3.common.PlaybackParameters(loaded.playbackSpeed, loaded.playbackPitch)
            }
        }
        refreshOutputAudioInfoImpl()
    }
}

internal fun MupaPlayerViewModel.copyAudioProfileFromImpl(sourceKey: String) {
    val st = _uiState.value
    val ok = MupaAudioDeviceProfileHelper.copyProfile(
        context = appContext,
        fromKey = sourceKey,
        toKey = activeDeviceProfileKey,
        toLabel = st.activeAudioProfileLabel,
        toKind = activeDeviceProfileKind,
    )
    if (ok) {
        loadAndApplyDeviceAudioProfileImpl(
            MupaAudioDeviceProfileHelper.ResolvedAudioDevice(
                profileKey = activeDeviceProfileKey,
                displayLabel = st.activeAudioProfileLabel,
                kind = activeDeviceProfileKind,
            ),
        )
    }
}

internal fun MupaPlayerViewModel.resetAndDeleteActiveAudioProfileImpl() {
    val st = _uiState.value
    MupaAudioDeviceProfileHelper.deleteProfile(appContext, activeDeviceProfileKey)
    loadAndApplyDeviceAudioProfileImpl(
        MupaAudioDeviceProfileHelper.ResolvedAudioDevice(
            profileKey = activeDeviceProfileKey,
            displayLabel = st.activeAudioProfileLabel,
            kind = activeDeviceProfileKind,
        ),
    )
}

internal fun MupaPlayerViewModel.updateAudioFxConfigImpl(newConfig: MupaAudioFxConfig) {
    audioFxChainProcessor.updateConfig(newConfig)
    _uiState.update { it.copy(audioFxConfig = newConfig) }
    com.xeno.mupa.data.audio.MupaAudioFxStore.save(appContext, activeDeviceProfileKey, newConfig)
    MupaAudioDeviceProfileHelper.markFxSavedMetadata(
        context = appContext,
        profileKey = activeDeviceProfileKey,
        displayLabel = _uiState.value.activeAudioProfileLabel,
        kind = activeDeviceProfileKind,
    )
    refreshSavedAudioProfilesListImpl(activeDeviceProfileKey)
}

internal fun MupaPlayerViewModel.applyFxScenePresetImpl(scene: MupaFxScenePreset) {
    val next = scene.applyTo(_uiState.value.audioFxConfig)
    updateAudioFxConfigImpl(next)
    scene.suggestedSpeed?.let { spd ->
        setPlaybackSpeed(spd)
    }
}

internal fun MupaPlayerViewModel.resetAudioFxImpl() {
    val wasSlowedScene = _uiState.value.audioFxConfig.activeSceneId == MupaFxScenePreset.SLOWED_REVERB.id
    updateAudioFxConfigImpl(MupaAudioFxConfig())
    if (wasSlowedScene) {
        setPlaybackSpeed(1.0f)
    }
}

internal fun MupaPlayerViewModel.persistCurrentDeviceAudioProfileImpl() {
    val st = _uiState.value
    val trackId = st.currentTrack?.id
    if (st.isPerSongTuningEnabled && !trackId.isNullOrBlank()) {
        songTuningStore.save(
            trackId,
            com.xeno.mupa.data.audio.PerSongAudioTuning(
                speed = st.playbackSpeed,
                pitch = st.playbackPitch,
                bandGainsDb = st.eqGainsDb,
                subBassDb = st.eqSubBassDb,
            ),
        )
        return
    }
    MupaAudioDeviceProfileHelper.saveProfile(
        context = appContext,
        profileKey = activeDeviceProfileKey,
        displayLabel = st.activeAudioProfileLabel,
        kind = activeDeviceProfileKind,
        preset = st.eqPreset,
        gainsDb = st.eqGainsDb,
        subBassDb = st.eqSubBassDb,
        volumeBoostPercent = st.volumeBoostPercent,
        playbackSpeed = st.playbackSpeed,
        playbackPitch = st.playbackPitch,
        activeAutoEqName = st.activeAutoEqName,
    )
    refreshSavedAudioProfilesListImpl(activeDeviceProfileKey)
}

internal fun MupaPlayerViewModel.applyPerSongOrDeviceTuningImpl(trackId: String?) {
    val saved = songTuningStore.get(trackId)
    if (saved != null) {
        val bands = saved.bandGainsDb?.takeIf { it.size == 5 } ?: _uiState.value.eqGainsDb
        val sub = saved.subBassDb ?: _uiState.value.eqSubBassDb
        equalizerProcessor.setBandGains(bands)
        equalizerProcessor.setSubBassPunchDb(sub)
        MupaCrossfadeConfig.setUserPlaybackParameters(saved.speed, saved.pitch)
        _uiState.update {
            it.copy(
                isPerSongTuningEnabled = true,
                playbackSpeed = saved.speed,
                playbackPitch = saved.pitch,
                eqPreset = EqPreset.CUSTOM,
                eqGainsDb = bands,
                eqSubBassDb = sub,
            )
        }
        withController { it.playbackParameters = androidx.media3.common.PlaybackParameters(saved.speed, saved.pitch) }
    } else if (_uiState.value.isPerSongTuningEnabled) {
        _uiState.update { it.copy(isPerSongTuningEnabled = false) }
        loadAndApplyDeviceAudioProfileImpl(
            MupaAudioDeviceProfileHelper.ResolvedAudioDevice(
                profileKey = activeDeviceProfileKey,
                displayLabel = _uiState.value.activeAudioProfileLabel,
                kind = activeDeviceProfileKind,
            ),
        )
    }
}

internal fun MupaPlayerViewModel.togglePerSongTuningImpl() {
    val st = _uiState.value
    val trackId = st.currentTrack?.id ?: return
    if (st.isPerSongTuningEnabled) {
        songTuningStore.clear(trackId)
        _uiState.update { it.copy(isPerSongTuningEnabled = false) }
        loadAndApplyDeviceAudioProfileImpl(
            MupaAudioDeviceProfileHelper.ResolvedAudioDevice(
                profileKey = activeDeviceProfileKey,
                displayLabel = st.activeAudioProfileLabel,
                kind = activeDeviceProfileKind,
            ),
        )
    } else {
        _uiState.update { it.copy(isPerSongTuningEnabled = true) }
        songTuningStore.save(
            trackId,
            com.xeno.mupa.data.audio.PerSongAudioTuning(
                speed = st.playbackSpeed,
                pitch = st.playbackPitch,
                bandGainsDb = st.eqGainsDb,
                subBassDb = st.eqSubBassDb,
            ),
        )
    }
}

internal fun MupaPlayerViewModel.onAutoEqQueryChangeImpl(query: String) {
    _uiState.update { it.copy(autoEqQuery = query) }
    autoEqSearchJob?.cancel()
    val trimmed = query.trim()
    if (trimmed.length < 2) {
        _uiState.update { it.copy(autoEqResults = emptyList(), isSearchingAutoEq = false) }
        return
    }
    _uiState.update { it.copy(isSearchingAutoEq = true) }
    autoEqSearchJob = viewModelScope.launch {
        delay(250L)
        val res = autoEqRepository.search(trimmed, limit = 15)
        _uiState.update {
            it.copy(
                autoEqResults = res.getOrDefault(emptyList()),
                isSearchingAutoEq = false,
            )
        }
    }
}

internal fun MupaPlayerViewModel.applyAutoEqEntryImpl(entry: com.xeno.mupa.data.audio.AutoEqHeadphoneEntry) {
    _uiState.update { it.copy(isSearchingAutoEq = true) }
    viewModelScope.launch {
        autoEqRepository.fetchAndMapCurve(entry).onSuccess { curve ->
            equalizerProcessor.setBandGains(curve.bandGainsDb)
            equalizerProcessor.setSubBassPunchDb(curve.subBassDb)
            _uiState.update {
                it.copy(
                    eqPreset = EqPreset.CUSTOM,
                    eqGainsDb = curve.bandGainsDb,
                    eqSubBassDb = curve.subBassDb,
                    activeAutoEqName = curve.headphoneName,
                    autoEqQuery = "",
                    autoEqResults = emptyList(),
                    isSearchingAutoEq = false,
                )
            }
            persistCurrentDeviceAudioProfileImpl()
        }.onFailure {
            _uiState.update { it.copy(isSearchingAutoEq = false) }
        }
    }
}

internal fun MupaPlayerViewModel.refreshOutputAudioInfoImpl() {
    viewModelScope.launch(Dispatchers.IO) {
        val info = com.xeno.mupa.data.audio.BluetoothCodecInspector.inspectActiveOutput(appContext)
        _uiState.update {
            it.copy(
                activeOutputRouteName = info.routeName,
                activeOutputCodecLabel = listOfNotNull(
                    info.codecLabel.takeIf { s -> s.isNotBlank() },
                    info.sampleRateLabel.takeIf { s -> s.isNotBlank() },
                ).joinToString(" · "),
            )
        }
    }
}

internal fun MupaPlayerViewModel.selectEqPresetImpl(preset: EqPreset) {
    equalizerProcessor.setBandGains(preset.gainsDb)
    _uiState.update { it.copy(eqPreset = preset, eqGainsDb = preset.gainsDb) }
    persistCurrentDeviceAudioProfileImpl()
}

internal fun MupaPlayerViewModel.updateEqBandImpl(bandIndex: Int, gainDb: Float) {
    val current = _uiState.value.eqGainsDb.toMutableList()
    if (bandIndex !in current.indices) return
    current[bandIndex] = gainDb.coerceIn(
        FiveBandEqualizerProcessor.MIN_GAIN_DB,
        FiveBandEqualizerProcessor.MAX_GAIN_DB,
    )
    equalizerProcessor.setBandGains(current)
    _uiState.update { it.copy(eqPreset = EqPreset.CUSTOM, eqGainsDb = current) }
    persistCurrentDeviceAudioProfileImpl()
}

internal fun MupaPlayerViewModel.setSubBassPunchDbImpl(gainDb: Float) {
    val clamped = gainDb.coerceIn(0f, FiveBandEqualizerProcessor.MAX_GAIN_DB)
    equalizerProcessor.setSubBassPunchDb(clamped)
    _uiState.update { it.copy(eqSubBassDb = clamped) }
    persistCurrentDeviceAudioProfileImpl()
}

internal fun MupaPlayerViewModel.setVolumeBoostPercentImpl(percent: Int) {
    val clamped = percent.coerceIn(
        FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT,
        FiveBandEqualizerProcessor.MAX_VOLUME_BOOST_PERCENT,
    )
    equalizerProcessor.setVolumeBoostPercent(clamped)
    _uiState.update { it.copy(volumeBoostPercent = clamped) }
    persistCurrentDeviceAudioProfileImpl()
}

internal fun MupaPlayerViewModel.resetEqImpl() {
    _uiState.update { it.copy(activeAutoEqName = null) }
    selectEqPresetImpl(EqPreset.FLAT)
    setSubBassPunchDbImpl(0f)
    setVolumeBoostPercentImpl(FiveBandEqualizerProcessor.MIN_VOLUME_BOOST_PERCENT)
    setPlaybackSpeed(1.0f)
}
