package com.xeno.mupa.data.car

import android.content.Context
import android.net.Uri
import com.xeno.mupa.core.designsystem.theme.MupaAppLanguageState
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.distinctSongs
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.mix.DailyMix
import com.xeno.mupa.data.mix.DailyMixRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.playback.MupaMediaCatalog
import com.xeno.mupa.playback.MupaMediaCatalog.Contents
import com.xeno.mupa.playback.MupaMediaCatalog.Folder
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.ui.player.MupaAudioDeviceProfileHelper
import com.xeno.mupa.ui.player.applyDeviceSound
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** Isi Mupa yang tampil di layar mobil: mix, favorit, playlist, dan unduhan. */
@Singleton
class MupaCarCatalog @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mixes: Lazy<DailyMixRepository>,
    private val favorites: Lazy<FavoritesRepository>,
    private val playlists: Lazy<UserPlaylistStore>,
    private val downloads: Lazy<OfflineDownloadRepository>,
    private val localLibrary: Lazy<LocalLibraryRepository>,
    private val preferences: Lazy<PreferencesRepository>,
    private val online: Lazy<MultiProviderCatalogAggregator>,
    private val equalizer: Lazy<FiveBandEqualizerProcessor>,
    private val effects: Lazy<MupaAudioFxChainProcessor>,
) : MupaMediaCatalog {

    /** Hasil terakhir dipakai lagi saat lagu dari daftar itu dipilih, supaya urutannya sama. */
    @Volatile
    private var lastSearch: Pair<String, List<Track>>? = null

    override suspend fun sections(): List<Folder> {
        // Bahasa biasanya diatur saat layar aplikasi dibuka, yang belum tentu terjadi di mobil.
        withTimeoutOrNull(LOAD_TIMEOUT_MS) { preferences.get().userPreferences.first() }?.let { MupaAppLanguageState.current = it.appLanguage }
        return listOf(
            Folder(MIXES, mupaText("Untukmu", "For You", "为你推荐")),
            Folder(FAVORITES, mupaText("Favorit", "Favorites", "收藏")),
            Folder(PLAYLISTS, mupaText("Playlist", "Playlists", "歌单")),
            Folder(DOWNLOADS, mupaText("Unduhan", "Downloads", "下载")),
        )
    }

    override fun prepareOfflineSongs() {
        downloads.get()
    }

    override fun applySavedSound() {
        val device = MupaAudioDeviceProfileHelper.detectActiveDevice(context)
        applyDeviceSound(context, device.profileKey, equalizer.get(), effects.get())
    }

    override suspend fun contents(folderId: String): Contents? {
        // Repositori unduhan juga yang memberi pemutar alamat berkas offline, jadi harus sudah siap.
        val offline = downloads.get()
        return when {
            folderId == MIXES -> Contents(folders = dailyMixes().map { Folder(MIX_PREFIX + it.id, it.title, it.subtitle, it.tracks.firstOrNull()?.artworkUrl) })
            folderId == FAVORITES -> Contents(tracks = favorites.get().favorites.value)
            folderId == DOWNLOADS -> Contents(tracks = offline.offlineTracks.value)
            folderId == LOCAL -> Contents(tracks = localTracks())
            folderId == PLAYLISTS -> Contents(folders = playlistFolders())
            folderId.startsWith(MIX_PREFIX) ->
                dailyMixes().firstOrNull { it.id == folderId.removePrefix(MIX_PREFIX) }?.let { Contents(tracks = it.tracks) }
            folderId.startsWith(PLAYLIST_PREFIX) ->
                playlists.get().playlists.value.firstOrNull { it.id == folderId.removePrefix(PLAYLIST_PREFIX) }?.let { Contents(tracks = it.tracks) }
            folderId.startsWith(COLLECTION_PREFIX) ->
                playlists.get().savedCollections.value.firstOrNull { it.id == folderId.removePrefix(COLLECTION_PREFIX) }?.let { Contents(tracks = it.tracks) }
            else -> null
        }
    }

    override suspend fun search(query: String): List<Track> {
        val key = query.trim().lowercase()
        if (key.isEmpty()) return emptyList()
        lastSearch?.takeIf { it.first == key }?.let { return it.second }
        val onDevice = (downloads.get().offlineTracks.value + localTracks()).filter {
            it.title.contains(key, ignoreCase = true) || it.artistName.contains(key, ignoreCase = true)
        }
        val fromInternet = withTimeoutOrNull(SEARCH_TIMEOUT_MS) { online.get().searchTracksMerged(key, SEARCH_LIMIT).getOrNull() }.orEmpty()
        val found = orderSearch(key, onDevice, fromInternet)
        // Hasil tanpa internet jangan disimpan: sinyal di jalan bisa segera kembali.
        if (fromInternet.isNotEmpty()) lastSearch = key to found
        return found
    }

    override suspend fun somethingToPlay(): List<Track> =
        dailyMixes().firstOrNull()?.tracks
            ?: favorites.get().favorites.value.ifEmpty { downloads.get().offlineTracks.value }.ifEmpty { localTracks() }.shuffled()

    override fun shareableArtwork(url: String?): Uri? = MupaCarArtworkProvider.share(url)

    override fun isFavorite(track: Track): Boolean = favorites.get().isTrackFavorited(track)

    override fun toggleFavorite(track: Track): Boolean = favorites.get().toggleFavorite(track)

    private suspend fun dailyMixes(): List<DailyMix> =
        withTimeoutOrNull(LOAD_TIMEOUT_MS) { mixes.get().mixes.first { it.isNotEmpty() } }.orEmpty()

    private suspend fun localTracks(): List<Track> =
        withTimeoutOrNull(LOAD_TIMEOUT_MS) { localLibrary.get().localTracksFlow.first() }.orEmpty()

    private suspend fun playlistFolders(): List<Folder> {
        val store = playlists.get()
        val own = store.playlists.value.filter { it.tracks.isNotEmpty() }.sortedByDescending { it.isPinned }.map {
            Folder(PLAYLIST_PREFIX + it.id, it.name, songCount(it.tracks.size), it.customCoverPath ?: it.tracks.first().artworkUrl)
        }
        val saved = store.savedCollections.value.filter { it.tracks.isNotEmpty() }.sortedByDescending { it.isPinned }.map {
            Folder(COLLECTION_PREFIX + it.id, it.title, it.subtitle, it.artworkUrl ?: it.tracks.first().artworkUrl)
        }
        val local = localTracks()
        val phone = if (local.isEmpty()) emptyList() else listOf(Folder(LOCAL, mupaText("Lagu di HP", "Songs on phone", "手机歌曲"), songCount(local.size), local.first().artworkUrl))
        return phone + own + saved
    }

    private fun songCount(count: Int) = mupaText("$count lagu", if (count == 1) "1 song" else "$count songs", "$count 首歌曲")

    internal companion object {
        const val MIXES = "mixes"
        const val FAVORITES = "favorites"
        const val PLAYLISTS = "playlists"
        const val DOWNLOADS = "downloads"
        const val LOCAL = "local"
        const val MIX_PREFIX = "mix/"
        const val PLAYLIST_PREFIX = "playlist/"
        const val COLLECTION_PREFIX = "collection/"
        private const val SEARCH_LIMIT = 30
        private const val SEARCH_TIMEOUT_MS = 6_000L
        private const val LOAD_TIMEOUT_MS = 2_500L

        /** Judul yang persis sama di HP didahulukan; sisanya mengikuti urutan katalog. */
        fun orderSearch(query: String, onDevice: List<Track>, online: List<Track>): List<Track> {
            val (exact, partial) = onDevice.partition { it.title.equals(query, ignoreCase = true) }
            return (exact + online + partial).distinctSongs()
        }
    }
}
