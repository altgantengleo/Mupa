package com.xeno.mupa.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xeno.mupa.data.pulse.MupaAdminBridge
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.BuildConfig
import java.io.File
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaBrandMark
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaRankedTrackRow
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSettingRow
import com.xeno.mupa.core.designsystem.component.MupaStatTile
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaWeeklyBarChart
import com.xeno.mupa.core.designsystem.component.mupaPress3D
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.lookSpec
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.performance.FlagshipHardwareProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


/**
 * Layar Pengaturan terpisah (Fase 2S — D & N7):
 * 5 grup: Tampilan, Pemutaran, Pustaka, Data, Tentang.
 * Setiap baris: judul 16sp, deskripsi maks 2 baris, kontrol kanan. Hanya kontrol yang benar-benar bekerja.
 */
import androidx.compose.foundation.lazy.LazyListScope

internal fun LazyListScope.settingsLibraryDataAboutItems(
    currentCategory: SettingsCategory?,
    preferences: UserPreferences,
    hardwareProfile: FlagshipHardwareProfile,
    connectedFoldersCount: Int,
    themePrimary: Color,
    themePrimaryTint: Color,
    onOpenSearchRegionSheet: () -> Unit,
    onOpenSpotifyConnect: () -> Unit,
    onOpenListenBrainzDialog: () -> Unit,
    onStripArtistNameChange: (Boolean) -> Unit,
    onListenBrainzScrobbleChange: (Boolean) -> Unit,
    onDataSaverEnabledChange: (Boolean) -> Unit,
    onMupaEngineHiddenChange: (Boolean) -> Unit,
    onClearAudioCache: () -> Unit,
    onImportLocalFolder: () -> Unit,
    onRescanLocalFolders: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearImageAndLyricsCache: () -> Unit,
    artworkRepairProgress: com.xeno.mupa.data.artwork.ArtworkRepairProgress?,
    onRepairMissingArtworks: () -> Unit,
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
                    title = mupaTr("Tombol Spotify di Header Pustaka", "Spotify Button in Library Header", "音乐库顶栏 Spotify 按钮"),
                    subtitle = mupaTr(
                        "Matikan untuk menyembunyikan pintasan Spotify di atas Pustaka (tetap bisa diakses di sini)",
                        "Turn off to hide the Spotify shortcut in Library header (still accessible here)",
                        "关闭后隐藏音乐库顶栏的 Spotify 快捷入口（仍可在此访问）",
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

    // Sub-halaman: Data & Cadangan (terpisah seperti dulu)
    if (currentCategory == SettingsCategory.DATA) {
        item(key = "group_data_usage_chart") {
            MupaDataUsageChartCard(themePrimary = themePrimary)
        }

        item(key = "group_data") {
            val dsCtx = LocalContext.current
            var autoCellularSaver by remember(hardwareProfile.autoDataSaverOnCellular) {
                mutableStateOf(
                    hardwareProfile.autoDataSaverOnCellular ||
                        com.xeno.mupa.core.model.MupaHyperEngineConfig.autoDataSaverOnCellular,
                )
            }
            val isSaverEffective = preferences.dataSaverEnabled ||
                (autoCellularSaver && com.xeno.mupa.core.model.MupaHyperEngineConfig.isCurrentlyOnMeteredCellular)
            val saverBlue = Color(0xFF38BDF8)
            SettingsGroupCard(title = mupaTr("Data & Cadangan", "Data & Backup", "数据与备份")) {
                // Kartu Ringkasan Data Saver v2.8 (lebih informatif, minimalis & transparan)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSaverEffective) saverBlue.copy(alpha = 0.14f)
                            else mupaAppleTonalFill(strong = true),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isSaverEffective) {
                                mupaTr("Hemat Kuota · AKTIF (~65% hemat)", "Data Saver · ON (~65% saved)", "省流模式 · 已开启（约省 65%）")
                            } else {
                                mupaTr("Hemat Kuota · Siaga", "Data Saver · Standby", "省流模式 · 待机")
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isSaverEffective) saverBlue else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (isSaverEffective) {
                                mupaTr("~0.37 MB/mnt", "~0.37 MB/min", "~0.37 MB/分钟")
                            } else {
                                mupaTr("Kualitas Penuh", "Full Quality", "完整音质")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isSaverEffective) saverBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            "AAC ~50kbps",
                            mupaTr("Cover 256px", "Cover 256px", "封面 256px"),
                            mupaTr("Buffer 18dtk", "Buffer 18s", "缓冲 18秒"),
                            mupaTr("Prefetch Off", "Prefetch Off", "关闭预取"),
                        ).forEach { badge ->
                            Box(
                                modifier = Modifier
                                    .clip(MupaRadii.Pill)
                                    .background(
                                        if (isSaverEffective) saverBlue.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                                    )
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSaverEffective) saverBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                MupaSettingRow(
                    title = mupaTr("Mode Hemat Kuota (Data Saver)", "Data Saver Mode", "省流模式"),
                    subtitle = mupaTr(
                        "Kunci audio AAC hemat (~50 kbps / 0.37 MB/mnt), hentikan prefetch latar, buffer ketat 18 dtk (3 MB) & sampul 256px (120 Hz tetap mulus)",
                        "Lock low-data AAC (~50 kbps / 0.37 MB/min), pause background prefetch, 18s buffer (3 MB) & 256px art (120 Hz stays smooth)",
                        "锁定省流 AAC（~50 kbps / 0.37 MB/分钟）、停止后台预取、18秒缓冲（3 MB）与 256px 封面（保持 120 Hz 流畅）",
                    ),
                    checked = preferences.dataSaverEnabled,
                    onCheckedChange = onDataSaverEnabledChange,
                )

                MupaSettingRow(
                    title = mupaTr("Otomatis di Data Seluler (4G/5G)", "Auto on Mobile Data (4G/5G)", "移动数据（4G/5G）自动开启"),
                    subtitle = mupaTr(
                        "Aktif otomatis saat pakai paket data seluler, dan kembali kualitas penuh otomatis saat tersambung Wi-Fi",
                        "Turns on automatically on cellular data and restores full quality on Wi-Fi",
                        "使用移动数据时自动开启，连接 Wi-Fi 后自动恢复完整音质",
                    ),
                    checked = autoCellularSaver,
                    onCheckedChange = { enabled ->
                        com.xeno.mupa.performance.FlagshipHyperEngine.setAutoDataSaverOnCellular(dsCtx, enabled)
                        autoCellularSaver = enabled
                    },
                )

                var preferOfflineWhenStreaming by remember {
                    mutableStateOf(com.xeno.mupa.core.model.MupaHyperEngineConfig.preferOfflineWhenStreaming)
                }
                MupaSettingRow(
                    title = mupaTr("Utamakan File Offline saat Streaming", "Prefer Offline Files While Streaming", "在线时优先播放离线文件"),
                    subtitle = mupaTr(
                        "Bila lagu yang diputar atau di antrean sudah tersimpan di Unduhan / Folder Lokal, langsung putar versi offline (0 kuota & 0 ms)",
                        "When a queued or played track exists in Downloads / Local Folders, play it offline directly (0 data & 0 ms)",
                        "若当前或队列歌曲已存在于下载/本地文件夹，直接播放离线版本（零流量零延迟）",
                    ),
                    checked = preferOfflineWhenStreaming,
                    onCheckedChange = { enabled ->
                        com.xeno.mupa.performance.FlagshipHyperEngine.setPreferOfflineWhenStreaming(dsCtx, enabled)
                        preferOfflineWhenStreaming = enabled
                    },
                )

                var keepsPlaying by remember {
                    mutableStateOf(com.xeno.mupa.core.model.MupaHyperEngineConfig.keepsPlayingWithoutInternet)
                }
                MupaSettingRow(
                    title = mupaTr("Musik Tetap Jalan Tanpa Internet", "Keep Music Playing Offline", "断网时继续播放"),
                    subtitle = mupaTr(
                        "Saat internet hilang, lanjutkan dengan lagu yang sudah ada di HP. Antreanmu tidak berubah isinya",
                        "When the internet drops, continue with songs already on this phone. Your queue keeps all its songs",
                        "网络中断时，继续播放本机已有的歌曲，队列中的歌曲不会丢失",
                    ),
                    checked = keepsPlaying,
                    onCheckedChange = { enabled ->
                        com.xeno.mupa.performance.FlagshipHyperEngine.setKeepsPlayingWithoutInternet(dsCtx, enabled)
                        keepsPlaying = enabled
                    },
                )

                val mobileDownloadChoice by com.xeno.mupa.data.offline.MobileDownloadPolicy.choice.collectAsStateWithLifecycle()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = mupaTr("Unduh Banyak Lagu di Data Seluler", "Bulk Downloads on Mobile Data", "移动数据下批量下载"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    MupaSegmentedTabs(
                        items = listOf(
                            mupaTr("Tanya", "Ask", "询问"),
                            mupaTr("Tunggu Wi-Fi", "Wait for Wi-Fi", "等待 Wi-Fi"),
                            mupaTr("Pakai data", "Use data", "使用流量"),
                        ),
                        selectedIndex = mobileDownloadChoice.ordinal,
                        onSelect = { index ->
                            com.xeno.mupa.data.offline.MobileDownloadPolicy.set(
                                dsCtx,
                                com.xeno.mupa.data.offline.MobileDownloadChoice.entries[index],
                            )
                        },
                    )
                }

                LaunchedEffect(dsCtx) {
                    com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.ensureLoaded(dsCtx)
                }
                val autoOfflinePlaylistsOn by com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.enabledFlow.collectAsStateWithLifecycle()
                MupaSettingRow(
                    title = mupaTr("Playlist Otomatis Offline", "Auto Offline Playlists", "自动离线歌单"),
                    subtitle = mupaTr(
                        "Otomatis buat playlist Favorit Offline & Unduhan Terbaru dari lagu unduhanmu (muncul di Playlist Offline & Beranda)",
                        "Automatically show Offline Favorites & Recent Downloads from your downloaded songs in Offline Playlists & Home",
                        "自动将已下载的收藏与最近下载生成歌单，显示在离线歌单和首页",
                    ),
                    checked = autoOfflinePlaylistsOn,
                    onCheckedChange = { enabled ->
                        com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.setEnabled(dsCtx, enabled)
                    },
                )

                MupaHairlineDivider(startIndent = 16.dp)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = mupaTr("Cadangkan & Pulihkan", "Backup & Restore", "备份与恢复"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = mupaTr(
                            "Ekspor atau pulihkan playlist, lagu favorit, artis disukai & diikuti, tema, audio, dan preset EQ dalam format JSON.",
                            "Export or restore playlists, favorites, liked & followed artists, theme, audio & EQ presets as JSON.",
                            "以 JSON 格式导出或恢复歌单、收藏歌曲、关注歌手、主题、音效与 EQ 预设。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaSecondaryButton(
                            text = mupaTr("Cadangkan", "Backup", "备份"),
                            icon = Icons.Rounded.SaveAlt,
                            onClick = onExportBackup,
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = mupaTr("Pulihkan", "Restore", "恢复"),
                            icon = Icons.Rounded.Restore,
                            onClick = onImportBackup,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                MupaHairlineDivider(startIndent = 16.dp)

                // v7.0.0 Self-Healing Artwork & Metadata Repair (1-tap)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = mupaTr("Pemulihan Sampul & Metadata", "Artwork & Metadata Repair", "封面与元数据修复"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = artworkRepairProgress?.statusText
                            ?: mupaTr(
                                "Pindai & pulihkan otomatis sampul kosong pada playlist offline hasil cadangan, favorit, & riwayat lalu simpan ke cache disk offline.",
                                "Automatically scan & restore missing covers in restored offline playlists, favorites & history, saving them to offline cache.",
                                "自动扫描并补全恢复歌单、收藏与历史中缺失的封面，并保存至离线缓存。",
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (artworkRepairProgress?.isRunning == true) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val repairLabel = if (artworkRepairProgress?.isRunning == true) {
                        mupaTr(
                            "Memulihkan (${artworkRepairProgress.checkedCount}/${artworkRepairProgress.totalBrokenCount})...",
                            "Repairing (${artworkRepairProgress.checkedCount}/${artworkRepairProgress.totalBrokenCount})...",
                            "正在修复 (${artworkRepairProgress.checkedCount}/${artworkRepairProgress.totalBrokenCount})...",
                        )
                    } else {
                        mupaTr("Perbaiki Sampul Hilang", "Repair Missing Covers", "修复缺失封面")
                    }
                    MupaSecondaryButton(
                        text = repairLabel,
                        icon = Icons.Rounded.AutoFixHigh,
                        onClick = {
                            if (artworkRepairProgress?.isRunning != true) {
                                onRepairMissingArtworks()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                MupaHairlineDivider(startIndent = 16.dp)

                // v7.3.7 Sumber Lirik Tambahan (Resource) permanen -> muncul di Sumber Lirik pemutar
                MupaLyricsResourcesSection(themePrimary = themePrimary)

                MupaHairlineDivider(startIndent = 16.dp)

                // v2.9 Offline Cache Manager per Kategori (Audio vs Sampul & Lirik)
                var dataAudioCacheBytes by remember { mutableStateOf(0L) }
                var dataArtCacheBytes by remember { mutableStateOf(0L) }
                var cacheRefreshNonce by remember { mutableIntStateOf(0) }
                LaunchedEffect(currentCategory, cacheRefreshNonce) {
                    val (aBytes, imgBytes) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.xeno.mupa.playback.MupaAudioCache.computeDiskUsageBytes(dsCtx) to
                            com.xeno.mupa.playback.MupaAudioCache.computeArtworkCacheBytes(dsCtx)
                    }
                    dataAudioCacheBytes = aBytes
                    dataArtCacheBytes = imgBytes
                }
                val maxAudioBytes = com.xeno.mupa.core.model.MupaHyperEngineConfig.audioDiskCacheBytes.coerceAtLeast(1L)
                val audioUsedTxt = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(dataAudioCacheBytes)
                val audioLimitTxt = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(maxAudioBytes)
                val artUsedTxt = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(dataArtCacheBytes)

                SettingsActionRow(
                    icon = Icons.Rounded.LibraryMusic,
                    title = mupaTr(
                        "Cache audio disk ($audioUsedTxt / $audioLimitTxt)",
                        "Audio disk cache ($audioUsedTxt / $audioLimitTxt)",
                        "音频磁盘缓存 ($audioUsedTxt / $audioLimitTxt)",
                    ),
                    subtitle = mupaTr(
                        "Lagu yang di-cache otomatis agar putar ulang instan & hemat kuota",
                        "Automatically cached tracks for instant replay & lower data usage",
                        "自动缓存已播歌曲，再次播放秒开且更省流量",
                    ),
                    onClick = {
                        onClearAudioCache()
                        cacheRefreshNonce += 1
                    },
                    trailing = {
                        MupaTextButton(
                            text = mupaTr("Bersihkan", "Clear", "清理"),
                            accent = true,
                            onClick = {
                                onClearAudioCache()
                                cacheRefreshNonce += 1
                            },
                        )
                    },
                )

                SettingsActionRow(
                    icon = Icons.Rounded.CleaningServices,
                    title = mupaTr(
                        "Cache gambar & lirik ($artUsedTxt)",
                        "Artwork & lyrics cache ($artUsedTxt)",
                        "封面与歌词缓存 ($artUsedTxt)",
                    ),
                    subtitle = mupaTr(
                        "Bersihkan thumbnail sampul, palet UD, dan cache lirik tersimpan",
                        "Clear cover thumbnails, UD palettes & saved lyrics cache",
                        "清理封面缩略图、动态调色板与已缓存歌词",
                    ),
                    onClick = {
                        onClearImageAndLyricsCache()
                        cacheRefreshNonce += 1
                    },
                    trailing = {
                        MupaTextButton(
                            text = mupaTr("Bersihkan", "Clear", "清理"),
                            accent = true,
                            onClick = {
                                onClearImageAndLyricsCache()
                                cacheRefreshNonce += 1
                            },
                        )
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

                if (preferences.mupaEngineHiddenInSettings) {
                    MupaHairlineDivider(startIndent = 16.dp)
                    SettingsActionRow(
                        icon = Icons.Rounded.Bolt,
                        title = mupaTr("Tampilkan MupaEngine", "Show MupaEngine", "显示 MupaEngine"),
                        subtitle = if (preferences.flagshipHyperEngineEnabled) {
                            mupaTr(
                                "Aktif di latar belakang (${hardwareProfile.peakRefreshRateHz} Hz) · Ketuk untuk menampilkan kartu",
                                "Active in background (${hardwareProfile.peakRefreshRateHz} Hz) · Tap to show card",
                                "后台运行中 (${hardwareProfile.peakRefreshRateHz} Hz) · 点击显示卡片",
                            )
                        } else {
                            mupaTr(
                                "Sedang disembunyikan · Ketuk untuk menampilkan kembali",
                                "Currently hidden · Tap to show again",
                                "当前已隐藏 · 点击重新显示",
                            )
                        },
                        onClick = { onMupaEngineHiddenChange(false) },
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
