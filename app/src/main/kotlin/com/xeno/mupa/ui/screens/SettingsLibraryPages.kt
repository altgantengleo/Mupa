package com.xeno.mupa.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.BuildConfig
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.MupaEngineStatus
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.auth.MupaYouTubeAuthStore
import com.xeno.mupa.data.auth.MupaYouTubeSyncRepository
import com.xeno.mupa.data.pulse.MupaPulseReporter
import com.xeno.mupa.ui.lastfm.LastFmSettingsRows
import com.xeno.mupa.ui.screens.settings.LabCard
import com.xeno.mupa.ui.screens.settings.LabChevron
import com.xeno.mupa.ui.screens.settings.LabRow
import com.xeno.mupa.ui.screens.settings.LabSection
import com.xeno.mupa.ui.screens.settings.LabSwitchRow
import com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs
import kotlinx.coroutines.launch

/** Halaman Pustaka & Lokal. */
internal fun LazyListScope.libraryItems(
    preferences: UserPreferences,
    connectedFoldersCount: Int,
    onOpenSearchRegionSheet: () -> Unit,
    onOpenSpotifyConnect: () -> Unit,
    onOpenListenBrainzDialog: () -> Unit,
    onStripArtistNameChange: (Boolean) -> Unit,
    onListenBrainzScrobbleChange: (Boolean) -> Unit,
    onImportLocalFolder: () -> Unit,
    onRescanLocalFolders: () -> Unit,
) {
    item(key = "library_folders") {
        LabSection(mupaTr(id = "Lagu di HP", en = "Songs on this phone", zh = "手机中的歌曲")) {
            LabCard {
                LabRow(
                    mupaTr(id = "Folder musik", en = "Music folders", zh = "音乐文件夹"),
                    if (connectedFoldersCount > 0) {
                        mupaTr(
                            id = "$connectedFoldersCount folder tersambung, ketuk untuk menambah",
                            en = if (connectedFoldersCount == 1) "1 folder linked, tap to add more" else "$connectedFoldersCount folders linked, tap to add more",
                            zh = "已关联 $connectedFoldersCount 个文件夹，点按添加",
                        )
                    } else {
                        mupaTr(id = "Pilih folder berisi lagumu", en = "Pick a folder with your songs", zh = "选择存放歌曲的文件夹")
                    },
                    onImportLocalFolder,
                    trailing = {
                        if (connectedFoldersCount > 0) {
                            MupaTextButton(text = mupaTr("Pindai", "Scan", "扫描"), accent = true, onClick = onRescanLocalFolders)
                        } else {
                            LabChevron()
                        }
                    },
                )
            }
        }
    }
    item(key = "library_youtube") {
        LabSection("YouTube Music") { LabCard { YouTubeRows() } }
    }
    item(key = "library_accounts") {
        LabSection(mupaTr(id = "Akun lain", en = "Other accounts", zh = "其他账户")) {
            LabCard {
                LabRow(
                    "Spotify",
                    mupaTr(id = "Impor playlist dan Lagu Disukai", en = "Import playlists and Liked Songs", zh = "导入歌单与已点赞歌曲"),
                    onOpenSpotifyConnect,
                    trailing = { LabChevron() },
                )
                val context = LocalContext.current
                LaunchedEffect(context) { MupaSpotifyUiPrefs.ensureLoaded(context) }
                val showsImport by MupaSpotifyUiPrefs.showHeaderButton.collectAsStateWithLifecycle()
                LabSwitchRow(
                    mupaTr(id = "Impor Spotify di Pustaka", en = "Spotify import in Library", zh = "音乐库中的 Spotify 导入"),
                    mupaTr(id = "Tampilkan pilihannya di tombol + Pustaka", en = "Show it under Library's + button", zh = "在音乐库的 + 按钮中显示"),
                    showsImport,
                    onChange = { MupaSpotifyUiPrefs.setShowHeaderButton(context, it) },
                )
                val isConnected = preferences.listenBrainzToken.isNotBlank() && preferences.listenBrainzUsername.isNotBlank()
                LabRow(
                    "ListenBrainz",
                    if (isConnected) {
                        mupaTr("Terhubung sebagai @${preferences.listenBrainzUsername}", "Connected as @${preferences.listenBrainzUsername}", "已连接 @${preferences.listenBrainzUsername}")
                    } else {
                        mupaTr(
                            id = "Catat lagu yang kamu dengar dan dapatkan rekomendasi tiap minggu",
                            en = "Log what you listen to and get picks every week",
                            zh = "记录所听歌曲，每周获得推荐",
                        )
                    },
                    onOpenListenBrainzDialog,
                    trailing = { LabChevron() },
                )
                if (isConnected) {
                    LabSwitchRow(
                        mupaTr(id = "Kirim ke ListenBrainz", en = "Send to ListenBrainz", zh = "发送到 ListenBrainz"),
                        mupaTr(id = "Lagu yang didengar lebih dari separuhnya", en = "Songs you hear more than half of", zh = "收听超过一半的歌曲"),
                        preferences.listenBrainzScrobbleEnabled,
                        onListenBrainzScrobbleChange,
                    )
                }
                LastFmSettingsRows()
            }
        }
    }
    item(key = "library_search") {
        LabSection(mupaTr(id = "Pencarian dan judul", en = "Search and titles", zh = "搜索与标题")) {
            LabCard {
                LabRow(
                    mupaTr("Wilayah Pencarian", "Search Region", "搜索地区"),
                    mupaTr(id = "Untuk hasil, saran, dan tangga lagu", en = "For results, suggestions and charts", zh = "用于搜索结果、联想词和榜单"),
                    onOpenSearchRegionSheet,
                    trailing = {
                        Text(
                            localizedRegionLabel(preferences.searchRegion),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                )
                LabSwitchRow(
                    mupaTr(id = "Rapikan judul lagu", en = "Tidy song titles", zh = "整理歌曲标题"),
                    mupaTr(id = "\"Artis - Judul\" tampil sebagai judulnya saja", en = "\"Artist - Title\" shows as just the title", zh = "“歌手 - 歌名”只显示歌名"),
                    preferences.stripArtistName,
                    onStripArtistNameChange,
                )
            }
        }
    }
}

@Composable
private fun YouTubeRows() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by MupaYouTubeAuthStore.state.collectAsStateWithLifecycle()
    var isSigningIn by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncResult by remember { mutableStateOf<String?>(null) }

    if (isSigningIn) MupaYouTubeLoginDialog(onDismiss = { isSigningIn = false }, onSignedIn = { isSigningIn = false })

    fun sync() {
        val repository = MupaYouTubeSyncRepository.activeInstance
        if (isSyncing || repository == null) return
        isSyncing = true
        syncResult = mupaText("Mengambil dari YouTube Music…", "Getting them from YouTube Music…", "正在从 YouTube Music 获取…")
        scope.launch {
            try {
                syncResult = repository.syncLibraryFromYouTubeMusic().fold(
                    onSuccess = { it.formatLabel() },
                    onFailure = { mupaText("Belum berhasil. Periksa internet, lalu coba lagi.", "That did not work. Check the internet and try again.", "未成功，请检查网络后重试。") },
                )
            } finally {
                isSyncing = false
            }
        }
    }

    if (account.isSignedIn) {
        // Keluar hanya lewat tombolnya: dulu seluruh baris ini mengeluarkan akun sekali sentuh.
        LabRow(
            account.accountLabel.ifBlank { mupaTr(id = "Akun tersambung", en = "Account connected", zh = "账户已连接") },
            mupaTr(id = "Tersimpan terenkripsi di HP ini", en = "Kept encrypted on this phone", zh = "已加密保存在此手机"),
            onClick = null,
            trailing = { MupaTextButton(text = mupaTr("Keluar", "Sign out", "退出"), onClick = { MupaYouTubeAuthStore.signOut(context) }) },
        )
        LabRow(
            mupaTr(id = "Ambil Favorit dan playlist", en = "Get favorites and playlists", zh = "获取收藏与歌单"),
            syncResult ?: mupaTr(id = "Digabung ke Pustaka Mupa", en = "Merged into your Mupa Library", zh = "合并到 Mupa 音乐库"),
            onClick = ::sync,
            trailing = { MupaTextButton(text = if (isSyncing) "…" else mupaTr("Ambil", "Get", "获取"), accent = true, onClick = ::sync) },
        )
    } else {
        LabRow(
            mupaTr(id = "Masuk", en = "Sign in", zh = "登录"),
            mupaTr(id = "Akun Premium mendapat audio 256 kbps", en = "Premium accounts get 256 kbps audio", zh = "Premium 账户可享 256 kbps 音质"),
            onClick = { isSigningIn = true },
            trailing = { LabChevron() },
        )
    }
    LabSwitchRow(
        mupaTr(id = "Selalu pakai suara asli", en = "Always use the original voice", zh = "始终使用原声"),
        mupaTr(id = "Bukan sulih suara otomatis buatan YouTube", en = "Not YouTube's automatic dubbing", zh = "不使用 YouTube 自动配音"),
        account.antiAutoDubEnabled,
        onChange = { MupaYouTubeAuthStore.setAntiAutoDubEnabled(context, it) },
    )
}

/** Halaman Tentang & Lainnya. */
internal fun LazyListScope.aboutItems(
    engine: MupaEngineStatus,
    onShowEngine: () -> Unit,
    onOpenAttribution: () -> Unit,
) {
    item(key = "about_version") {
        LabCard {
            LabRow(
                "Mupa by KOVA",
                mupaTr("Versi ${BuildConfig.VERSION_NAME}", "Version ${BuildConfig.VERSION_NAME}", "版本 ${BuildConfig.VERSION_NAME}"),
                onClick = null,
            )
            LabRow(
                mupaTr(id = "Atribusi & Lisensi", en = "Attribution & Licenses", zh = "致谢与开源许可"),
                mupaTr(id = "Mupa berlisensi GPL-3.0 dan memakai pustaka sumber terbuka", en = "Mupa is GPL-3.0 and uses open-source libraries", zh = "Mupa 采用 GPL-3.0 许可并使用开源组件"),
                onOpenAttribution,
                Modifier.testTag("settings_attribution_row"),
                trailing = { LabChevron() },
            )
        }
    }
    item(key = "about_update") {
        LabSection(mupaTr(id = "Pembaruan", en = "Updates", zh = "更新")) {
            AppUpdateCard()
        }
    }
    if (MupaPulseReporter.isAvailable || engine.isHidden) {
        item(key = "about_more") {
            LabSection(mupaTr(id = "Lainnya", en = "More", zh = "更多")) {
                LabCard {
                    if (MupaPulseReporter.isAvailable) {
                        val context = LocalContext.current
                        val isSharing by MupaPulseReporter.sharingEnabled.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) { MupaPulseReporter.isSharingEnabled(context) }
                        LabSwitchRow(
                            mupaTr("Bagikan Aktivitas ke KOVA", "Share Activity with KOVA", "与 KOVA 分享活动"),
                            mupaTr(
                                "Selama aplikasi dibuka, kirim nama profil, foto profil kecil, lagu yang diputar, versi aplikasi & ID acak ke server pengembang, serta terima pesan darinya",
                                "While the app is open, send your profile name, small profile photo, current song, app version & a random ID to the developer's server, and receive its messages",
                                "应用打开期间，将个人资料名称、小头像、正在播放的歌曲、应用版本和随机 ID 发送至开发者服务器，并接收其消息",
                            ),
                            isSharing,
                            onChange = { MupaPulseReporter.setSharingEnabled(context, it) },
                        )
                    }
                    if (engine.isHidden) {
                        LabRow(
                            mupaTr("Tampilkan MupaEngine", "Show MupaEngine", "显示 MupaEngine"),
                            mupaTr(id = "Sedang disembunyikan dari Pengaturan, tetap berjalan", en = "Hidden from Settings, still running", zh = "已从设置中隐藏，仍在运行"),
                            onShowEngine,
                            trailing = { LabChevron() },
                        )
                    }
                }
            }
        }
    }
}
