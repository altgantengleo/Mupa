package com.xeno.mupa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.xeno.mupa.core.model.MupaEngineStatus
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.BuildConfig
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaSettingRow
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.UserPreferences


/**
 * Layar Pengaturan terpisah (Fase 2S — D & N7):
 * 5 grup: Tampilan, Pemutaran, Pustaka, Data, Tentang.
 * Setiap baris: judul 16sp, deskripsi maks 2 baris, kontrol kanan. Hanya kontrol yang benar-benar bekerja.
 */
import androidx.compose.foundation.lazy.LazyListScope

internal fun LazyListScope.settingsLibraryDataAboutItems(
    currentCategory: SettingsCategory?,
    preferences: UserPreferences,
    engine: MupaEngineStatus,
    connectedFoldersCount: Int,
    themePrimary: Color,
    themePrimaryTint: Color,
    onOpenSearchRegionSheet: () -> Unit,
    onOpenSpotifyConnect: () -> Unit,
    onOpenListenBrainzDialog: () -> Unit,
    onStripArtistNameChange: (Boolean) -> Unit,
    onListenBrainzScrobbleChange: (Boolean) -> Unit,
    onShowEngine: () -> Unit,
    onImportLocalFolder: () -> Unit,
    onRescanLocalFolders: () -> Unit,
    onOpenAttribution: () -> Unit,
) {
    if (currentCategory == SettingsCategory.LIBRARY) {
        item(key = "group_library") {
            SettingsGroupCard(title = mupaTr("Pustaka & Pencarian", "Library & Search", "音乐库与搜索")) {
                // v5.1.0: Login YouTube Music (Premium 256 kbps itag 141/774) + Anti-AutoDub xtags
                run {
                    val ytCtx = LocalContext.current
                    val ytScope = rememberCoroutineScope()
                    val ytState by com.xeno.mupa.data.auth.MupaYouTubeAuthStore.state.collectAsStateWithLifecycle()
                    var showYtLogin by remember { mutableStateOf(false) }
                    var isSyncingYtm by remember { mutableStateOf(false) }
                    var ytmSyncNote by remember { mutableStateOf<String?>(null) }

                    if (showYtLogin) {
                        MupaYouTubeLoginDialog(
                            onDismiss = { showYtLogin = false },
                            onSignedIn = { showYtLogin = false },
                        )
                    }

                    SettingsActionRow(
                        icon = Icons.Rounded.CloudSync,
                        title = mupaTr("Akun YouTube Music (Premium 256k)", "YouTube Music Account (Premium 256k)", "YouTube Music 账户（Premium 256k）"),
                        subtitle = if (ytState.isSignedIn) {
                            mupaTr(
                                "${ytState.accountLabel} · Enkripsi Keystore AES-GCM aktif",
                                "${ytState.accountLabel} · Keystore AES-GCM encryption active",
                                "${ytState.accountLabel} · Keystore AES-GCM 加密已启用",
                            )
                        } else {
                            mupaTr(
                                "Masuk untuk membuka audio 256 kbps (itag 141/774) bagi akun YouTube Premium",
                                "Sign in to unlock 256 kbps audio (itag 141/774) for YouTube Premium accounts",
                                "登录即可为 YouTube Premium 解锁 256 kbps 音质（itag 141/774）",
                            )
                        },
                        onClick = {
                            if (ytState.isSignedIn) {
                                com.xeno.mupa.data.auth.MupaYouTubeAuthStore.signOut(ytCtx)
                            } else {
                                showYtLogin = true
                            }
                        },
                        trailing = {
                            MupaTextButton(
                                text = if (ytState.isSignedIn) mupaTr("Keluar", "Sign out", "退出") else mupaTr("Masuk", "Sign in", "登录"),
                                accent = !ytState.isSignedIn,
                                onClick = {
                                    if (ytState.isSignedIn) {
                                        com.xeno.mupa.data.auth.MupaYouTubeAuthStore.signOut(ytCtx)
                                    } else {
                                        showYtLogin = true
                                    }
                                },
                            )
                        },
                    )
                    MupaSettingRow(
                        title = mupaTr("Anti-AutoDub Audio Asli (xtags)", "Anti-AutoDub Original Audio (xtags)", "原声防自动配音（xtags）"),
                        subtitle = mupaTr(
                            "Paksa memilih trek audio asli (acont=original) & blokir dubbing AI otomatis YouTube",
                            "Force original audio track (acont=original) & block YouTube AI auto-dubbing",
                            "强制选择原声音轨（acont=original），屏蔽 YouTube AI 自动配音",
                        ),
                        checked = ytState.antiAutoDubEnabled,
                        onCheckedChange = { enabled ->
                            com.xeno.mupa.data.auth.MupaYouTubeAuthStore.setAntiAutoDubEnabled(ytCtx, enabled)
                        },
                    )
                    if (ytState.isSignedIn) {
                        SettingsActionRow(
                            icon = Icons.Rounded.CloudSync,
                            title = mupaTr("Sinkronkan Playlist & Favorit YTM", "Sync YTM Playlists & Favorites", "同步 YTM 歌单与收藏"),
                            subtitle = ytmSyncNote ?: mupaTr(
                                "Gabungkan Lagu Disukai & Playlist YouTube Music ke Pustaka Mupa",
                                "Merge YouTube Music Liked Songs & Playlists into Mupa Library",
                                "将 YouTube Music 喜欢与歌单合并到 Mupa 音乐库",
                            ),
                            onClick = {
                                if (isSyncingYtm) return@SettingsActionRow
                                val repo = com.xeno.mupa.data.auth.MupaYouTubeSyncRepository.activeInstance ?: return@SettingsActionRow
                                isSyncingYtm = true
                                ytmSyncNote = mupaText("Menyinkronkan dari YouTube Music…", "Syncing from YouTube Music…", "正在从 YouTube Music 同步…")
                                ytScope.launch {
                                    val res = repo.syncLibraryFromYouTubeMusic()
                                    ytmSyncNote = res.fold(
                                        onSuccess = { mupaText("Selesai · ${it.formatLabel()}", "Done · ${it.formatLabel()}", "完成 · ${it.formatLabel()}") },
                                        onFailure = { mupaText("Gagal: ${it.message ?: "Cek koneksi"}", "Failed: ${it.message ?: "Check connection"}", "失败：${it.message ?: "请检查网络"}") },
                                    )
                                    isSyncingYtm = false
                                }
                            },
                            trailing = {
                                MupaTextButton(
                                    text = if (isSyncingYtm) mupaTr("Sync…", "Sync…", "同步中…") else mupaTr("Sync", "Sync", "同步"),
                                    accent = true,
                                    onClick = {
                                        if (isSyncingYtm) return@MupaTextButton
                                        val repo = com.xeno.mupa.data.auth.MupaYouTubeSyncRepository.activeInstance ?: return@MupaTextButton
                                        isSyncingYtm = true
                                        ytmSyncNote = mupaText("Menyinkronkan dari YouTube Music…", "Syncing from YouTube Music…", "正在从 YouTube Music 同步…")
                                        ytScope.launch {
                                            val res = repo.syncLibraryFromYouTubeMusic()
                                            ytmSyncNote = res.fold(
                                                onSuccess = { mupaText("Selesai · ${it.formatLabel()}", "Done · ${it.formatLabel()}", "完成 · ${it.formatLabel()}") },
                                                onFailure = { mupaText("Gagal: ${it.message ?: "Cek koneksi"}", "Failed: ${it.message ?: "Check connection"}", "失败：${it.message ?: "请检查网络"}") },
                                            )
                                            isSyncingYtm = false
                                        }
                                    },
                                )
                            },
                        )
                    }
                    MupaHairlineDivider(startIndent = 16.dp)
                }
                SettingsActionRow(
                    icon = Icons.Rounded.CloudSync,
                    title = mupaTr("Hubungkan Spotify", "Connect Spotify", "连接 Spotify"),
                    subtitle = mupaTr(
                        "Impor playlist publik/privat, Lagu Disukai, atau lewat tautan publik",
                        "Import public/private playlists, Liked Songs, or paste a public link",
                        "导入公开/私密歌单、已点赞歌曲或通过链接导入",
                    ),
                    onClick = { onOpenSpotifyConnect() },
                    trailing = {
                        Text(
                            text = mupaTr("Impor", "Import", "导入"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF34D399),
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(Color(0xFF1DB954).copy(alpha = 0.16f))
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    },
                )
                MupaHairlineDivider(startIndent = 16.dp)

                val isLbConnected = preferences.listenBrainzToken.isNotBlank() && preferences.listenBrainzUsername.isNotBlank()
                SettingsActionRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = mupaTr("ListenBrainz (Scrobble & Beranda)", "ListenBrainz (Scrobble & Home)", "ListenBrainz（听歌记录与推荐）"),
                    subtitle = if (isLbConnected) {
                        mupaTr(
                            "Terhubung sebagai @${preferences.listenBrainzUsername} · Weekly Exploration & Scrobble aktif",
                            "Connected as @${preferences.listenBrainzUsername} · Weekly Exploration & Scrobble active",
                            "已连接 @${preferences.listenBrainzUsername} · 每周探索与记录已开启",
                        )
                    } else {
                        mupaTr(
                            "Mode Publik aktif · Opsional: tempel User Token untuk scrobble & Weekly Exploration",
                            "Public mode active · Optional: paste User Token for scrobbling & Weekly Exploration",
                            "公开模式已开启 · 可选：粘贴 User Token 以开启记录与每周探索",
                        )
                    },
                    onClick = {
                        onOpenListenBrainzDialog()
                    },
                    trailing = {
                        Text(
                            text = if (isLbConnected) mupaTr("Aktif", "Active", "已启用") else "Token",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isLbConnected) Color(0xFF34D399) else themePrimary,
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(if (isLbConnected) Color(0xFF34D399).copy(alpha = 0.14f) else themePrimaryTint)
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    },
                )
                if (isLbConnected) {
                    MupaHairlineDivider(startIndent = 16.dp)
                    MupaSettingRow(
                        title = mupaTr("Scrobble Otomatis ke ListenBrainz", "Auto-Scrobble to ListenBrainz", "自动同步到 ListenBrainz"),
                        subtitle = mupaTr(
                            "Kirim lagu yang diputar (>= 50% durasi) ke riwayat ListenBrainz kamu",
                            "Submit played tracks (>= 50% duration) to your ListenBrainz history",
                            "播放达 50% 时自动记录到你的 ListenBrainz 历史",
                        ),
                        checked = preferences.listenBrainzScrobbleEnabled,
                        onCheckedChange = onListenBrainzScrobbleChange,
                    )
                }
                com.xeno.mupa.ui.lastfm.LastFmSettingsRows(themePrimary = themePrimary, themePrimaryTint = themePrimaryTint)
                MupaHairlineDivider(startIndent = 16.dp)

                val spCtx = LocalContext.current
                androidx.compose.runtime.LaunchedEffect(spCtx) {
                    com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.ensureLoaded(spCtx)
                }
                val showSpotifyHeaderBtn by com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.showHeaderButton.collectAsStateWithLifecycle()
                MupaSettingRow(
                    title = mupaTr("Impor Spotify di Pustaka", "Spotify import in Library", "音乐库中的 Spotify 导入"),
                    subtitle = mupaTr(
                        "Tampilkan pilihannya di tombol + Pustaka",
                        "Show it under Library's + button",
                        "在音乐库的 + 按钮中显示",
                    ),
                    checked = showSpotifyHeaderBtn,
                    onCheckedChange = { visible ->
                        com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.setShowHeaderButton(spCtx, visible)
                    },
                )
                MupaHairlineDivider(startIndent = 16.dp)

                val regionDisplayName = localizedRegionLabel(preferences.searchRegion)
                SettingsActionRow(
                    icon = Icons.Rounded.Public,
                    title = mupaTr("Wilayah Pencarian", "Search Region", "搜索地区"),
                    subtitle = mupaTr(
                        "Saat ini: ${preferences.searchRegion.displayName} · Menyesuaikan hasil, saran ketik & chart negara",
                        "Current: $regionDisplayName · Adapts results, suggestions & country charts",
                        "当前：$regionDisplayName · 影响搜索结果、联想词与地区榜单",
                    ),
                    onClick = { onOpenSearchRegionSheet() },
                    trailing = {
                        Text(
                            text = preferences.searchRegion.shortBadge,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = themePrimary,
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(themePrimaryTint)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    },
                )
                MupaHairlineDivider(startIndent = 16.dp)

                MupaSettingRow(
                    title = mupaTr("Hapus Nama Artis dari Judul", "Strip Artist Name from Title", "从标题移除歌手名"),
                    subtitle = mupaTr(
                        "Rapikan format \"Artis - Judul\" tanpa menghilangkan nama artis",
                        "Clean up \"Artist - Title\" formatting without losing the artist field",
                        "精简“歌手 - 歌名”格式，同时保留歌手信息",
                    ),
                    checked = preferences.stripArtistName,
                    onCheckedChange = onStripArtistNameChange,
                )
                MupaHairlineDivider(startIndent = 16.dp)

                SettingsActionRow(
                    icon = Icons.Rounded.Folder,
                    title = mupaTr("Folder musik lokal", "Local music folders", "本地音乐文件夹"),
                    subtitle = if (connectedFoldersCount > 0) {
                        mupaTr(
                            "$connectedFoldersCount folder tersambung · Ketuk untuk tambah folder",
                            "$connectedFoldersCount folders linked · Tap to add more",
                            "已关联 $connectedFoldersCount 个文件夹 · 点击添加",
                        )
                    } else {
                        mupaTr(
                            "Belum ada folder SAF · Ketuk untuk memilih folder musik",
                            "No SAF folders yet · Tap to select a music folder",
                            "尚未关联 SAF 文件夹 · 点击选择音乐文件夹",
                        )
                    },
                    onClick = onImportLocalFolder,
                    trailing = {
                        if (connectedFoldersCount > 0) {
                            MupaTextButton(
                                text = mupaTr("Pindai", "Scan", "扫描"),
                                accent = true,
                                onClick = onRescanLocalFolders,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            }
        }
    }

    // Sub-halaman: Tentang & Pembaruan (terpisah seperti dulu)
    if (currentCategory == SettingsCategory.ABOUT) {
        item(key = "group_about") {
            SettingsGroupCard(title = mupaTr("Tentang", "About", "关于")) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Mupa by KOVA · v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = mupaTr(
                                "Dikembangkan oleh KOVA · Lisensi GNU GPL-3.0 · 100% Pure Kotlin",
                                "Developed by KOVA · GNU GPL-3.0 License · 100% Pure Kotlin",
                                "由 KOVA 开发 · GNU GPL-3.0 协议 · 100% 纯 Kotlin",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
                MupaHairlineDivider(startIndent = 16.dp)

                MupaGitHubUpdateBlock(
                    themePrimary = themePrimary,
                    themePrimaryTint = themePrimaryTint,
                )
                MupaHairlineDivider(startIndent = 16.dp)

                if (com.xeno.mupa.data.pulse.MupaPulseReporter.isAvailable) {
                    val pulseCtx = LocalContext.current
                    val pulseEnabled by com.xeno.mupa.data.pulse.MupaPulseReporter.sharingEnabled.collectAsStateWithLifecycle()
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        com.xeno.mupa.data.pulse.MupaPulseReporter.isSharingEnabled(pulseCtx)
                    }
                    MupaSettingRow(
                        title = mupaTr("Bagikan Aktivitas ke KOVA", "Share Activity with KOVA", "与 KOVA 分享活动"),
                        subtitle = mupaTr(
                            "Selama aplikasi dibuka, kirim nama profil, foto profil kecil, lagu yang diputar, versi aplikasi & ID acak ke server pengembang, serta terima pesan darinya",
                            "While the app is open, send your profile name, small profile photo, current song, app version & a random ID to the developer's server, and receive its messages",
                            "应用打开期间，将个人资料名称、小头像、正在播放的歌曲、应用版本和随机 ID 发送至开发者服务器，并接收其消息",
                        ),
                        checked = pulseEnabled,
                        onCheckedChange = { enabled ->
                            com.xeno.mupa.data.pulse.MupaPulseReporter.setSharingEnabled(pulseCtx, enabled)
                        },
                    )
                    MupaHairlineDivider(startIndent = 16.dp)
                }

                SettingsActionRow(
                    icon = Icons.Rounded.Gavel,
                    title = mupaTr("Atribusi & Lisensi", "Attribution & Licenses", "致谢与开源许可"),
                    subtitle = mupaTr(
                        "Lihat daftar pustaka sumber terbuka & teks NOTICE",
                        "View open-source libraries & NOTICE text",
                        "查看开源组件列表与 NOTICE 声明",
                    ),
                    onClick = onOpenAttribution,
                    modifier = Modifier.testTag("settings_attribution_row"),
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )

                if (engine.isHidden) {
                    MupaHairlineDivider(startIndent = 16.dp)
                    SettingsActionRow(
                        icon = Icons.Rounded.Bolt,
                        title = mupaTr("Tampilkan MupaEngine", "Show MupaEngine", "显示 MupaEngine"),
                        subtitle = mupaTr(
                            "Sedang disembunyikan dari Pengaturan, tetap berjalan",
                            "Hidden from Settings, still running",
                            "已从设置中隐藏，仍在运行",
                        ),
                        onClick = onShowEngine,
                        trailing = {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = mupaTr("Tampilkan MupaEngine", "Show MupaEngine", "显示 MupaEngine"),
                                tint = themePrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}
