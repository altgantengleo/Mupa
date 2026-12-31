package com.xeno.mupa.ui.spotify

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.spotify.MupaSpotifyAuthStore
import com.xeno.mupa.data.spotify.MupaSpotifyImporter
import com.xeno.mupa.data.spotify.MupaSpotifyPersonalRepository
import com.xeno.mupa.data.spotify.SpotifyAccountLibrary
import com.xeno.mupa.data.spotify.SpotifyAuthUiState
import com.xeno.mupa.data.spotify.SpotifyCapturedSession
import com.xeno.mupa.data.spotify.SpotifyImportSummary
import com.xeno.mupa.data.spotify.SpotifyLikedImportTarget
import com.xeno.mupa.data.spotify.SpotifyRemotePlaylist
import com.xeno.mupa.streaming.aggregator.providers.SpotifyCatalogProvider
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * Preferensi ringan tampilan pintasan Spotify di header Pustaka (bisa disembunyikan tanpa menghapus fitur Spotify di Pengaturan).
 */
object MupaSpotifyUiPrefs {
    private const val PREF_NAME = "mupa_spotify_ui_prefs"
    private const val KEY_SHOW_HEADER_BUTTON = "show_library_header_button"

    private val _showHeaderButton = MutableStateFlow(true)
    val showHeaderButton: StateFlow<Boolean> = _showHeaderButton.asStateFlow()
    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        _showHeaderButton.value = sp.getBoolean(KEY_SHOW_HEADER_BUTTON, true)
    }

    fun setShowHeaderButton(context: Context, show: Boolean) {
        loaded = true
        _showHeaderButton.value = show
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_HEADER_BUTTON, show)
            .apply()
    }
}

sealed interface SpotifyConnectUiState {
    data object Idle : SpotifyConnectUiState
    data object SigningInWebView : SpotifyConnectUiState
    data class Loading(val label: String) : SpotifyConnectUiState
    data class ChoosingPlaylists(
        val accountName: String?,
        val playlists: List<SpotifyRemotePlaylist>,
        val selectedIds: Set<String>,
        val likedTarget: SpotifyLikedImportTarget = SpotifyLikedImportTarget.MUPA_FAVORITES,
    ) : SpotifyConnectUiState
    data class Importing(
        val stageLabel: String,
        val done: Int,
        val total: Int,
        val currentTrackLabel: String = "",
    ) : SpotifyConnectUiState
    data class Done(val summary: SpotifyImportSummary) : SpotifyConnectUiState
    data class Error(val message: String) : SpotifyConnectUiState
}

@HiltViewModel
class MupaSpotifyConnectViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val importer: MupaSpotifyImporter,
    private val personalRepository: MupaSpotifyPersonalRepository,
    private val userPlaylistStore: UserPlaylistStore,
    private val preferencesRepository: PreferencesRepository,
    private val spotifyCatalogProvider: SpotifyCatalogProvider,
    private val okHttpClient: OkHttpClient,
) : ViewModel() {

    private val _state = MutableStateFlow<SpotifyConnectUiState>(SpotifyConnectUiState.Idle)
    val state: StateFlow<SpotifyConnectUiState> = _state.asStateFlow()

    val authState: StateFlow<SpotifyAuthUiState> = MupaSpotifyAuthStore.state

    private val _quickSyncMessage = MutableStateFlow<String?>(null)
    val quickSyncMessage: StateFlow<String?> = _quickSyncMessage.asStateFlow()

    private val _isQuickSyncing = MutableStateFlow(false)
    val isQuickSyncing: StateFlow<Boolean> = _isQuickSyncing.asStateFlow()

    private val session = SpotifyCapturedSession()
    private var activeLibrary: SpotifyAccountLibrary? = null
    private var connectPollerJob: Job? = null
    private var importJob: Job? = null

    fun startAccountSignIn() {
        importJob?.cancel()
        connectPollerJob?.cancel()
        activeLibrary = null
        session.clear()
        _quickSyncMessage.value = null
        _state.value = SpotifyConnectUiState.SigningInWebView

        connectPollerJob = viewModelScope.launch {
            while (activeLibrary == null) {
                delay(500L)
                val connected = runSuspendCatching { importer.tryConnectAccount(session) }.getOrNull()
                if (connected != null) {
                    activeLibrary = connected
                    // v7.3.5: Simpan sesi + sp_dc terenkripsi AES-256-GCM agar token ~1 jam otomatis diperbarui!
                    MupaSpotifyAuthStore.saveFromCapturedSession(appContext, session, connected.accountName)
                    personalRepository.resetBlockCooldown()
                    viewModelScope.launch { runSuspendCatching { personalRepository.refreshIfStale(force = true) } }
                    loadAccountPlaylists(connected)
                    break
                }
            }
        }
    }

    /** v5.9.0: Masuk langsung ke pemilihan Playlist / Liked Songs pakai sesi tersimpan (0 login ulang!). */
    fun connectFromSavedSession() {
        importJob?.cancel()
        connectPollerJob?.cancel()
        activeLibrary = null
        session.clear()
        _quickSyncMessage.value = null
        if (!MupaSpotifyAuthStore.populateCapturedSession(session)) {
            startAccountSignIn()
            return
        }
        _state.value = SpotifyConnectUiState.Loading("Menyambungkan sesi Spotify tersimpan…")
        connectPollerJob = viewModelScope.launch {
            var connected = runSuspendCatching {
                importer.tryConnectAccount(session, allowImmediateWebApi = true)
            }.getOrNull()
            // v7.3.5: Jika token ~1 jam kadaluwarsa, perbarui diam-diam lewat cookie sp_dc tanpa login ulang!
            if (connected == null) {
                _state.value = SpotifyConnectUiState.Loading("Menyegarkan sesi Spotify secara otomatis…")
                val refreshed = MupaSpotifyAuthStore.refreshFromCookie(
                    context = appContext,
                    okHttpClient = okHttpClient,
                    spDcOverride = session.spDcCookie(),
                )
                if (refreshed) {
                    personalRepository.resetBlockCooldown()
                    session.clear()
                    MupaSpotifyAuthStore.populateCapturedSession(session)
                    connected = runSuspendCatching {
                        importer.tryConnectAccount(session, allowImmediateWebApi = true)
                    }.getOrNull()
                }
            }
            if (connected != null) {
                personalRepository.resetBlockCooldown()
                activeLibrary = connected
                loadAccountPlaylists(connected)
            } else {
                _state.value = SpotifyConnectUiState.Error(
                    "Sesi Spotify sudah kadaluwarsa. Ketuk Perbarui Sesi untuk menyambungkan ulang.",
                )
            }
        }
    }

    /** v5.9.0: Sync 1-Ketuk Album Tersimpan, Artis Diikuti, & Beranda Personal Spotify tanpa buka WebView. */
    fun syncSavedAlbumsAndFollowedArtists() {
        if (_isQuickSyncing.value) return
        _isQuickSyncing.value = true
        _quickSyncMessage.value = null
        viewModelScope.launch {
            try {
                personalRepository.refreshIfStale(force = true)
                val albums = personalRepository.fetchSavedAlbums(limit = 25)
                val artists = personalRepository.fetchFollowedArtists(limit = 40)

                val savedCollections = albums.mapNotNull { alb ->
                    val tracks = spotifyCatalogProvider.getRemoteAlbumTracks(
                        albumId = alb.id,
                        fallbackTitle = alb.title,
                        fallbackArtworkUrl = alb.artworkUrl,
                    ).getOrDefault(emptyList())
                    if (tracks.isEmpty()) return@mapNotNull null
                    MupaSavedCollection(
                        id = alb.id,
                        title = alb.title,
                        subtitle = alb.artistName,
                        artworkUrl = alb.artworkUrl,
                        collectionType = alb.releaseType,
                        releaseYear = alb.releaseYear,
                        savedAtEpochMs = System.currentTimeMillis(),
                        isPinned = false,
                        tracks = tracks,
                    )
                }
                if (savedCollections.isNotEmpty()) {
                    userPlaylistStore.restoreSavedCollectionsFromBackup(savedCollections)
                }
                if (artists.isNotEmpty()) {
                    val curIds = preferencesRepository.userPreferences.firstOrNull()?.followedArtistIds.orEmpty()
                    val mergedIds = curIds + artists.map { it.id }
                    preferencesRepository.updateFollowedArtists(mergedIds)
                }

                _quickSyncMessage.value = when {
                    savedCollections.isEmpty() && artists.isEmpty() ->
                        "Sesi perlu disegarkan atau belum ada Album/Artis baru di akun Spotify-mu."
                    else ->
                        "Tersinkron: ${savedCollections.size} album & ${artists.size} artis diikuti + Beranda Spotify diperbarui!"
                }
            } catch (e: Throwable) {
                _quickSyncMessage.value = "Gagal sinkron: ${e.message ?: "cek koneksi / perbarui sesi"}"
            } finally {
                _isQuickSyncing.value = false
            }
        }
    }

    fun disconnectSpotifyAccount() {
        connectPollerJob?.cancel()
        importJob?.cancel()
        activeLibrary = null
        session.clear()
        MupaSpotifyAuthStore.clearSession(appContext)
        personalRepository.clearCache()
        _quickSyncMessage.value = "Akun Spotify berhasil diputuskan."
        _state.value = SpotifyConnectUiState.Idle
    }

    fun onWebViewHeaderCaptured(name: String, value: String) {
        session.recordHeader(name, value)
    }

    fun cancelSignIn() {
        connectPollerJob?.cancel()
        if (_state.value is SpotifyConnectUiState.SigningInWebView) {
            _state.value = SpotifyConnectUiState.Idle
        }
    }

    fun resetToIdle() {
        connectPollerJob?.cancel()
        importJob?.cancel()
        _state.value = SpotifyConnectUiState.Idle
    }

    private suspend fun loadAccountPlaylists(library: SpotifyAccountLibrary) {
        _state.value = SpotifyConnectUiState.Loading("Membaca daftar playlist & lagu disukai Spotify…")
        runSuspendCatching { library.fetchPlaylists() }
            .onSuccess { list ->
                if (list.isEmpty()) {
                    _state.value = SpotifyConnectUiState.Error("Tidak ada playlist yang ditemukan di akun Spotify ini.")
                } else {
                    _state.value = SpotifyConnectUiState.ChoosingPlaylists(
                        accountName = library.accountName,
                        playlists = list,
                        selectedIds = setOf(list.first().id),
                    )
                }
            }
            .onFailure { err ->
                _state.value = SpotifyConnectUiState.Error(
                    err.message ?: "Gagal membaca pustaka Spotify. Coba masuk ulang.",
                )
            }
    }

    fun togglePlaylistSelection(playlistId: String) {
        _state.update { cur ->
            if (cur !is SpotifyConnectUiState.ChoosingPlaylists) return@update cur
            val next = if (playlistId in cur.selectedIds) cur.selectedIds - playlistId else cur.selectedIds + playlistId
            cur.copy(selectedIds = next)
        }
    }

    fun selectAllPlaylists() {
        _state.update { cur ->
            if (cur !is SpotifyConnectUiState.ChoosingPlaylists) return@update cur
            val all = cur.playlists.mapTo(LinkedHashSet()) { it.id }
            cur.copy(selectedIds = if (cur.selectedIds.size == all.size) emptySet() else all)
        }
    }

    fun setLikedImportTarget(target: SpotifyLikedImportTarget) {
        _state.update { cur ->
            if (cur !is SpotifyConnectUiState.ChoosingPlaylists) return@update cur
            cur.copy(likedTarget = target)
        }
    }

    fun importSelectedAccountPlaylists() {
        val current = _state.value as? SpotifyConnectUiState.ChoosingPlaylists ?: return
        val library = activeLibrary ?: return
        val picked = current.playlists.filter { it.id in current.selectedIds }
        if (picked.isEmpty()) return

        importJob?.cancel()
        importJob = viewModelScope.launch {
            runSuspendCatching {
                val bundles = mutableListOf<Pair<SpotifyRemotePlaylist, List<com.xeno.mupa.data.spotify.SpotifyRemoteTrack>>>()
                picked.forEachIndexed { idx, pl ->
                    _state.value = SpotifyConnectUiState.Importing(
                        stageLabel = "Membaca daftar lagu (${idx + 1}/${picked.size}): ${pl.name}",
                        done = idx,
                        total = picked.size,
                    )
                    val tracks = library.fetchTracks(pl)
                    if (tracks.isNotEmpty()) {
                        bundles += pl to tracks
                    }
                }
                if (bundles.isEmpty()) {
                    throw IllegalStateException("Playlist terpilih kosong atau tidak dapat dibaca.")
                }
                val summary = importer.matchAndSavePlaylists(
                    playlistsWithTracks = bundles,
                    likedTarget = current.likedTarget,
                ) { done, total, label ->
                    _state.value = SpotifyConnectUiState.Importing(
                        stageLabel = "Mencocokkan ke katalog Mupa ($done / $total)",
                        done = done,
                        total = total,
                        currentTrackLabel = label,
                    )
                }
                _state.value = SpotifyConnectUiState.Done(summary)
            }.onFailure { err ->
                _state.value = SpotifyConnectUiState.Error(
                    err.message ?: "Gagal mengimpor playlist dari Spotify.",
                )
            }
        }
    }

    fun importFromPublicLink(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        importJob?.cancel()
        importJob = viewModelScope.launch {
            _state.value = SpotifyConnectUiState.Loading("Membaca tautan playlist/album Spotify…")
            runSuspendCatching {
                val pair = importer.parsePublicSpotifyLink(trimmed)
                val summary = importer.matchAndSavePlaylists(listOf(pair)) { done, total, label ->
                    _state.value = SpotifyConnectUiState.Importing(
                        stageLabel = "Mencocokkan ke katalog Mupa ($done / $total)",
                        done = done,
                        total = total,
                        currentTrackLabel = label,
                    )
                }
                _state.value = SpotifyConnectUiState.Done(summary)
            }.onFailure { err ->
                _state.value = SpotifyConnectUiState.Error(
                    err.message ?: "Gagal membaca tautan Spotify. Pastikan tautan bersifat publik.",
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        connectPollerJob?.cancel()
        importJob?.cancel()
        session.clear()
    }
}
