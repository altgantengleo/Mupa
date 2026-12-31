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

internal fun LazyListScope.settingsPlaybackAndHapticItems(
    currentCategory: SettingsCategory?,
    preferences: UserPreferences,
    audioCacheMbText: String,
    themePrimary: Color,
    themePrimaryTint: Color,
    onOpenEqualizer: () -> Unit,
    onCrossfadeSecondsChange: (Int) -> Unit,
    onSuperCrossfadeEnabledChange: (Boolean) -> Unit,
    onHapticEnabledChange: (Boolean) -> Unit,
    onHapticIntensityChange: (HapticIntensity) -> Unit,
    onPlayerSwipeSensitivityChange: (Int) -> Unit,
    onClearAudioCache: () -> Unit,
) {
    if (currentCategory == SettingsCategory.PLAYBACK_TRANSITION) {
        item(key = "group_playback") {
            val settingsHaptics = LocalMupaHaptics.current
            SettingsGroupCard(title = mupaTr("Pemutaran", "Playback", "播放")) {
                // Crossfade Equal-Power ala Spotify (0 = Mati, 1..12 detik)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Crossfade",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (preferences.crossfadeSeconds <= 0) {
                                mupaTr("Mati", "Off", "关闭")
                            } else {
                                mupaTr("${preferences.crossfadeSeconds} detik", "${preferences.crossfadeSeconds} s", "${preferences.crossfadeSeconds} 秒")
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (preferences.crossfadeSeconds > 0) {
                                themePrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Text(
                        text = if (preferences.superCrossfadeEnabled) {
                            mupaTr(
                                "Super Crossfade aktif — durasi otomatis menyesuaikan BPM (5–12 dtk) dengan slider ini sebagai acuan dasar.",
                                "Super Crossfade active — duration auto-adapts to BPM (5–12s) using this slider as the base.",
                                "超级淡入已开启 — 时长随 BPM 自动调整（5–12秒），以此滑块为基准。",
                            )
                        } else {
                            mupaTr(
                                "Perpaduan halus equal-power antar lagu tanpa jeda (0–12 dtk).",
                                "Smooth equal-power blend between tracks without gaps (0–12s).",
                                "歌曲间无缝等功率交叉淡入淡出（0–12秒）。",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (preferences.superCrossfadeEnabled) {
                            themePrimary.copy(alpha = 0.88f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                    )
                    Slider(
                        value = preferences.crossfadeSeconds.toFloat(),
                        onValueChange = { raw ->
                            val nextSec = raw.roundToInt().coerceIn(0, 12)
                            if (nextSec != preferences.crossfadeSeconds) {
                                settingsHaptics.tick()
                                onCrossfadeSecondsChange(nextSec)
                            }
                        },
                        valueRange = 0f..12f,
                        steps = 11,
                        colors = SliderDefaults.colors(
                            thumbColor = themePrimary,
                            activeTrackColor = themePrimary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            activeTickColor = MupaPalette.LogoCharcoal.copy(alpha = 0.45f),
                            inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                MupaHairlineDivider(startIndent = 16.dp)

                MupaSettingRow(
                    title = "Super Crossfade",
                    subtitle = mupaTr(
                        "Transisi DJ otomatis: Bass-Swap 185 Hz, Soft Limiter, Auto-Trim Outro hening, & Tempo-Glide halus",
                        "Auto DJ transition: 185 Hz Bass-Swap, Soft Limiter, Auto-Trim silent outro & smooth Tempo-Glide",
                        "自动 DJ 过渡：185 Hz 低音切换、柔限幅器、自动裁剪尾音静音与平滑变速",
                    ),
                    checked = preferences.superCrossfadeEnabled,
                    onCheckedChange = onSuperCrossfadeEnabledChange,
                )
                if (preferences.superCrossfadeEnabled) {
                    val audioCtx = LocalContext.current
                    val audioPrefs = remember(audioCtx) {
                        audioCtx.getSharedPreferences("mupa_audio_prefs", android.content.Context.MODE_PRIVATE)
                    }
                    var clubDjMode by remember {
                        mutableStateOf(
                            audioPrefs.getBoolean("super_crossfade_club_dj", false).also {
                                com.xeno.mupa.playback.MupaCrossfadeConfig.setClubDjMode(it)
                            },
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = mupaTr("Karakter Mix", "Mix Character", "混音风格"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (clubDjMode) {
                                mupaTr(
                                    "Club DJ: sapuan filter ekspresif (HPF 780 Hz / LPF 360 Hz) + bass-swap tegas.",
                                    "Club DJ: expressive filter sweep (HPF 780 Hz / LPF 360 Hz) + crisp bass-swap.",
                                    "夜店 DJ：张力滤波扫频（高通 780 Hz / 低通 360 Hz）与利落低音切换。",
                                )
                            } else {
                                mupaTr(
                                    "Smooth: vokal & mid tetap jernih + tukar bass halus, ideal untuk pop & akustik.",
                                    "Smooth: clear vocals & mids + gentle bass swap, ideal for pop & acoustic.",
                                    "柔顺：保持人声与中频清晰，柔和切换低音，适合流行与原声。",
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MupaSegmentedTabs(
                            items = listOf("Smooth", "Club DJ"),
                            selectedIndex = if (clubDjMode) 1 else 0,
                            onSelect = { idx ->
                                val nextClub = idx == 1
                                clubDjMode = nextClub
                                audioPrefs.edit().putBoolean("super_crossfade_club_dj", nextClub).apply()
                                com.xeno.mupa.playback.MupaCrossfadeConfig.setClubDjMode(nextClub)
                            },
                        )
                    }
                }
                MupaHairlineDivider(startIndent = 16.dp)

                run {
                    val awakeCtx = LocalContext.current
                    val isAwake by com.xeno.mupa.ui.player.LyricsScreenAwake.enabled.collectAsStateWithLifecycle()
                    MupaSettingRow(
                        title = mupaTr("Layar Menyala saat Lirik Terbuka", "Keep Screen On for Lyrics", "显示歌词时保持屏幕常亮"),
                        subtitle = mupaTr(
                            "Hanya selama lagunya berjalan",
                            "Only while the song is playing",
                            "仅在歌曲播放时",
                        ),
                        checked = isAwake,
                        onCheckedChange = { com.xeno.mupa.ui.player.LyricsScreenAwake.set(awakeCtx, it) },
                    )
                }
                MupaHairlineDivider(startIndent = 16.dp)

                // Android 16 Live Update / HyperOS 3.0 Super Island Lyrics (v4.7.1)
                run {
                    val islandCtx = LocalContext.current
                    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                    var liveIslandEnabled by remember {
                        mutableStateOf(
                            com.xeno.mupa.performance.MupaLiveIslandLyricsManager.isEnabled(islandCtx),
                        )
                    }
                    var notifPermGranted by remember {
                        mutableStateOf(
                            com.xeno.mupa.performance.MupaLiveIslandLyricsManager.hasNotificationPermission(islandCtx),
                        )
                    }
                    var canPromote by remember {
                        mutableStateOf(
                            com.xeno.mupa.performance.MupaLiveIslandLyricsManager.canPostPromoted(islandCtx),
                        )
                    }
                    var islandTestFeedback by remember { mutableStateOf<String?>(null) }

                    val notifPermissionLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission(),
                    ) { granted ->
                        notifPermGranted = granted &&
                            com.xeno.mupa.performance.MupaLiveIslandLyricsManager.hasNotificationPermission(islandCtx)
                        canPromote = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.canPostPromoted(islandCtx)
                        if (!notifPermGranted) {
                            islandTestFeedback = mupaText(
                                "Izin notifikasi ditolak — buka Pengaturan Notifikasi untuk mengaktifkan",
                                "Notification permission denied — open Notification Settings to enable",
                                "通知权限被拒绝，请在系统通知设置中开启",
                            )
                        } else {
                            islandTestFeedback = null
                        }
                    }

                    DisposableEffect(lifecycleOwner, islandCtx) {
                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                                notifPermGranted = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.hasNotificationPermission(islandCtx)
                                canPromote = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.canPostPromoted(islandCtx)
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }

                    MupaSettingRow(
                        title = mupaTr("Lirik Live Island", "Live Island Lyrics", "灵动岛歌词"),
                        subtitle = mupaTr(
                            "Tampilkan baris lirik aktif di kapsul status bar Android 16 / HyperOS Super Island saat di latar belakang",
                            "Show active lyric line in Android 16 / HyperOS Super Island capsule while in background",
                            "后台播放时在 Android 16 / 澎湃 OS 超级岛胶囊中显示当前歌词",
                        ),
                        checked = liveIslandEnabled,
                        onCheckedChange = { enabled ->
                            liveIslandEnabled = enabled
                            com.xeno.mupa.performance.MupaLiveIslandLyricsManager.setEnabled(islandCtx, enabled)
                            if (enabled && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !notifPermGranted) {
                                notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    )
                    if (liveIslandEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val statusText = when {
                                !notifPermGranted -> islandTestFeedback ?: mupaTr(
                                    "Izin notifikasi HP belum aktif (wajib untuk Live Island)",
                                    "Phone notification permission is off (required for Live Island)",
                                    "系统通知权限未开启（灵动岛歌词必需）",
                                )
                                android.os.Build.VERSION.SDK_INT >= 36 && !canPromote ->
                                    mupaTr(
                                        "Izin Live Update sistem belum aktif",
                                        "System Live Update permission is off",
                                        "系统实时更新权限未开启",
                                    )
                                else -> islandTestFeedback ?: mupaTr(
                                    "Siap — tampil otomatis saat pindah aplikasi",
                                    "Ready — appears automatically when switching apps",
                                    "已就绪 — 切换应用时自动显示",
                                )
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!notifPermGranted || (android.os.Build.VERSION.SDK_INT >= 36 && !canPromote)) {
                                    themePrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 2,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            when {
                                !notifPermGranted -> MupaTextButton(
                                    text = mupaTr("Izinkan", "Allow", "允许"),
                                    accent = true,
                                    onClick = {
                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                            val act = islandCtx as? android.app.Activity
                                            val permanentlyDenied = act != null &&
                                                !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                                                    act,
                                                    android.Manifest.permission.POST_NOTIFICATIONS,
                                                ) && islandTestFeedback != null
                                            if (permanentlyDenied) {
                                                runCatching {
                                                    islandCtx.startActivity(
                                                        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.buildNotificationSettingsIntent(islandCtx),
                                                    )
                                                }
                                            } else {
                                                notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        } else {
                                            runCatching {
                                                islandCtx.startActivity(
                                                    com.xeno.mupa.performance.MupaLiveIslandLyricsManager.buildNotificationSettingsIntent(islandCtx),
                                                )
                                            }
                                        }
                                    },
                                )
                                android.os.Build.VERSION.SDK_INT >= 36 && !canPromote -> MupaTextButton(
                                    text = mupaTr("Izinkan", "Allow", "允许"),
                                    accent = true,
                                    onClick = {
                                        runCatching {
                                            islandCtx.startActivity(
                                                com.xeno.mupa.performance.MupaLiveIslandLyricsManager.buildPromotionSettingsIntent(islandCtx),
                                            )
                                        }
                                    },
                                )
                                else -> MupaTextButton(
                                    text = mupaTr("Tes", "Test", "测试"),
                                    accent = true,
                                    onClick = {
                                        islandTestFeedback = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.postTestPreview(islandCtx)
                                    },
                                )
                            }
                        }
                    }
                }
                MupaHairlineDivider(startIndent = 16.dp)

                // v5.1.0: SponsorBlock auto-skip non-musik MV YouTube
                run {
                    val sbCtx = LocalContext.current
                    var sbEnabled by remember {
                        mutableStateOf(com.xeno.mupa.data.playback.SponsorBlockConfig.isEnabled)
                    }
                    MupaSettingRow(
                        title = mupaTr("SponsorBlock (Lewati Non-Musik MV)", "SponsorBlock (Skip Non-Music MV)", "SponsorBlock（跳过 MV 非音乐片段）"),
                        subtitle = mupaTr(
                            "Opsional: lewati segmen sponsor/non-musik di video musik YouTube (lagu mulai dari 0:00 secara default)",
                            "Optional: skip sponsor/non-music segments in YouTube music videos (starts at 0:00 by default)",
                            "可选：跳过 YouTube MV 中的赞助或非音乐片段（默认从 0:00 开始播放）",
                        ),
                        checked = sbEnabled,
                        onCheckedChange = { enabled ->
                            sbEnabled = enabled
                            com.xeno.mupa.data.playback.SponsorBlockConfig.setEnabled(sbCtx, enabled)
                        },
                    )
                }
                MupaHairlineDivider(startIndent = 16.dp)

                // Audio Lossless FLAC Opt-In (v4.7.0 — default OFF, fallback instan ke standar)
                run {
                    val losslessCtx = LocalContext.current
                    val losslessScope = rememberCoroutineScope()
                    val audioPrefs = remember(losslessCtx) {
                        losslessCtx.getSharedPreferences("mupa_audio_prefs", android.content.Context.MODE_PRIVATE)
                    }
                    var losslessEnabled by remember {
                        mutableStateOf(
                            audioPrefs.getBoolean("lossless_flac_enabled", com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessFlacEnabled),
                        )
                    }
                    var wifiOnly by remember {
                        mutableStateOf(
                            audioPrefs.getBoolean("lossless_wifi_only", com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessWifiOnly),
                        )
                    }
                    var serverUrl by remember {
                        mutableStateOf(
                            audioPrefs.getString("lossless_server_url", com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessServerUrl).orEmpty(),
                        )
                    }
                    var probeStatus by remember { mutableStateOf<String?>(null) }
                    var isProbing by remember { mutableStateOf(false) }

                    MupaSettingRow(
                        title = mupaTr("Audio Lossless FLAC (Opt-In)", "Lossless FLAC Audio (Opt-In)", "无损 FLAC 音频（可选）"),
                        subtitle = mupaTr(
                            "Prioritaskan stream FLAC lewat relay HiFi/Monochrome + output 24-bit Float untuk LDAC/DAC USB. Otomatis fallback ke standar bila server sibuk.",
                            "Prioritize FLAC streams via HiFi/Monochrome relay + 24-bit Float output for LDAC/USB DAC. Auto-falls back when busy.",
                            "优先通过 HiFi/Monochrome 线路获取 FLAC 及 24-bit Float 输出（LDAC/USB 解码器），繁忙时自动回退标准音质。",
                        ),
                        checked = losslessEnabled,
                        onCheckedChange = { enabled ->
                            losslessEnabled = enabled
                            com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessFlacEnabled = enabled
                            audioPrefs.edit().putBoolean("lossless_flac_enabled", enabled).apply()
                        },
                    )
                    if (losslessEnabled) {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MupaSettingRow(
                                title = mupaTr("Hanya di Wi-Fi", "Wi-Fi Only", "仅限 Wi-Fi"),
                                subtitle = mupaTr(
                                    "Matikan jalur FLAC saat di data seluler 4G/5G agar kuota tetap aman",
                                    "Disable FLAC over 4G/5G mobile data to save quota",
                                    "使用 4G/5G 移动数据时关闭 FLAC 以节省流量",
                                ),
                                checked = wifiOnly,
                                onCheckedChange = { onlyWifi ->
                                    wifiOnly = onlyWifi
                                    com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessWifiOnly = onlyWifi
                                    audioPrefs.edit().putBoolean("lossless_wifi_only", onlyWifi).apply()
                                },
                            )
                            OutlinedTextField(
                                value = serverUrl,
                                onValueChange = { next ->
                                    serverUrl = next
                                    com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessServerUrl = next.trim()
                                    audioPrefs.edit().putString("lossless_server_url", next.trim()).apply()
                                },
                                singleLine = true,
                                label = { Text(mupaTr("URL Server HiFi / Monochrome (Opsional)", "HiFi / Monochrome Server URL (Optional)", "HiFi / Monochrome 服务器地址（可选）")) },
                                placeholder = { Text("https://tracks.monochrome.st") },
                                textStyle = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = probeStatus ?: mupaTr(
                                        "Kosongkan untuk server bawaan; fallback otomatis aktif.",
                                        "Leave blank for default server; auto-fallback stays active.",
                                        "留空则使用默认服务器，自动回退保持开启。",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                )
                                MupaTextButton(
                                    text = if (isProbing) mupaTr("Menguji…", "Testing…", "测试中…") else mupaTr("Tes Server", "Test Server", "测试服务器"),
                                    accent = true,
                                    onClick = {
                                        if (isProbing) return@MupaTextButton
                                        val provider = com.xeno.mupa.streaming.aggregator.providers.MonochromeLosslessProvider.activeInstance
                                        if (provider == null) {
                                            probeStatus = mupaText("Provider belum siap", "Provider not ready", "服务尚未就绪")
                                            return@MupaTextButton
                                        }
                                        isProbing = true
                                        probeStatus = mupaText("Menghubungi server…", "Contacting server…", "正在连接服务器…")
                                        losslessScope.launch {
                                            val (_, msg) = provider.probeServer(
                                                serverUrl,
                                                com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessBearerToken,
                                            )
                                            probeStatus = msg
                                            isProbing = false
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                MupaHairlineDivider(startIndent = 16.dp)

                // Sensitivitas seret turun pemutar penuh ke Mini Player (0 = Rendah/Aman, 1 = Sedang, 2 = Cepat)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = mupaTr("Sensitivitas Geser ke Mini", "Swipe-to-Mini Sensitivity", "下滑收起灵敏度"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = when (preferences.playerSwipeSensitivity) {
                            0 -> mupaTr("Rendah (Aman): butuh tarikan turun mantap agar tidak sengaja tertutup.", "Low (Safe): requires a firm pull down to avoid accidental dismiss.", "低（防误触）：需较大幅度下滑才会收起。")
                            2 -> mupaTr("Cepat: responsif dengan sapuan ringan ke bawah.", "Fast: responsive to a light flick downward.", "高：轻滑即可快速收起。")
                            else -> mupaTr("Sedang: seimbang antara nyaman dan tetap aman.", "Medium: balanced between comfort and safety.", "中：手感与防误触均衡。")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                    MupaSegmentedTabs(
                        items = listOf(mupaTr("Rendah", "Low", "低"), mupaTr("Sedang", "Medium", "中"), mupaTr("Cepat", "Fast", "高")),
                        selectedIndex = preferences.playerSwipeSensitivity.coerceIn(0, 2),
                        onSelect = onPlayerSwipeSensitivityChange,
                    )
                }
                MupaHairlineDivider(startIndent = 16.dp)

                SettingsActionRow(
                    icon = Icons.Rounded.Equalizer,
                    title = mupaTr("Equalizer", "Equalizer", "均衡器"),
                    subtitle = mupaTr("Atur 5-band equalizer dan preset suara", "Tune 5-band equalizer and sound presets", "调整 5 段均衡器与音效预设"),
                    onClick = onOpenEqualizer,
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                MupaHairlineDivider(startIndent = 16.dp)

                run {
                    val diagScope = rememberCoroutineScope()
                    var diagResult by remember { mutableStateOf<String?>(null) }
                    var isDiagRunning by remember { mutableStateOf(false) }
                    SettingsActionRow(
                        icon = Icons.Rounded.Speed,
                        title = mupaTr("Uji & Segarkan Jaringan", "Test & Refresh Network", "测试并刷新网络"),
                        subtitle = diagResult ?: mupaTr(
                            "Bersihkan soket macet/DNS & ukur kecepatan stream CDN nyata",
                            "Flush stuck sockets/DNS & measure real CDN streaming speed",
                            "清理异常连接/DNS 并测速真实 CDN 流媒体",
                        ),
                        onClick = {
                            if (isDiagRunning) return@SettingsActionRow
                            isDiagRunning = true
                            diagResult = mupaText("Menyegarkan soket & menguji CDN…", "Refreshing sockets & testing CDN…", "正在刷新连接并测速 CDN…")
                            diagScope.launch {
                                diagResult = com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner.resetAndDiagnose()
                                isDiagRunning = false
                            }
                        },
                        trailing = {
                            MupaTextButton(
                                text = if (isDiagRunning) mupaTr("Uji…", "Test…", "测速…") else mupaTr("Uji", "Test", "测试"),
                                accent = true,
                                onClick = {
                                    if (isDiagRunning) return@MupaTextButton
                                    isDiagRunning = true
                                    diagResult = mupaText("Menyegarkan soket & menguji CDN…", "Refreshing sockets & testing CDN…", "正在刷新连接并测速 CDN…")
                                    diagScope.launch {
                                        diagResult = com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner.resetAndDiagnose()
                                        isDiagRunning = false
                                    }
                                },
                            )
                        },
                    )
                }
                MupaHairlineDivider(startIndent = 16.dp)

                SettingsActionRow(
                    icon = Icons.Rounded.DeleteSweep,
                    title = mupaTr("Cache audio", "Audio cache", "音频缓存"),
                    subtitle = audioCacheMbText,
                    onClick = onClearAudioCache,
                    trailing = {
                        MupaTextButton(
                            text = mupaTr("Hapus", "Clear", "清除"),
                            accent = true,
                            onClick = onClearAudioCache,
                        )
                    },
                )
            }
        }
    }

    // Sub-halaman: Getaran & Haptik (terpisah seperti dulu)
    if (currentCategory == SettingsCategory.HAPTIC) {
        item(key = "group_haptic") {
            val settingsHaptics = LocalMupaHaptics.current
            SettingsGroupCard(title = mupaTr("Getaran & Haptik", "Haptics", "触感反馈")) {
                MupaSettingRow(
                    title = mupaTr("Umpan Balik Haptik", "Haptic Feedback", "触感反馈"),
                    subtitle = mupaTr(
                        "Getaran halus presisi pada lensa navigasi, slider Crossfade/EQ, kontrol pemutar, lirik, dan tombol aksi",
                        "Crisp micro-vibrations on nav lens, Crossfade/EQ sliders, player controls, lyrics & buttons",
                        "在导航胶囊、交叉淡入/EQ 滑块、播放控制、歌词与按钮上提供细腻振感",
                    ),
                    checked = preferences.hapticEnabled,
                    onCheckedChange = { enabled ->
                        onHapticEnabledChange(enabled)
                        if (enabled) {
                            settingsHaptics.preview(preferences.hapticIntensity)
                        }
                    },
                )
                MupaHairlineDivider(startIndent = 16.dp)

                Column(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = mupaTr("Kekuatan Haptik", "Haptic Strength", "振感强度"),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (preferences.hapticEnabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Text(
                            text = if (preferences.hapticEnabled) {
                                preferences.hapticIntensity.label
                            } else {
                                mupaTr("Nonaktif", "Off", "关闭")
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (preferences.hapticEnabled) {
                                themePrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Text(
                        text = when (preferences.hapticIntensity) {
                            HapticIntensity.LOW -> mupaTr("Low: getaran tipis dan lembut untuk sentuhan ringan.", "Low: subtle, gentle tick for light taps.", "低：轻柔细腻的触控微振。")
                            HapticIntensity.MID -> mupaTr("Mid: seimbang dan tajam untuk pemakaian harian.", "Mid: balanced and crisp for daily use.", "中：均衡清脆，适合日常使用。")
                            HapticIntensity.HIGH -> mupaTr("High: aksen getaran tegas dan penuh di tiap kontrol.", "High: strong, firm feedback on every control.", "高：每个控件均有清晰有力的振感。")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                    Slider(
                        value = preferences.hapticIntensity.levelIndex.toFloat(),
                        onValueChange = { raw ->
                            val nextIntensity = HapticIntensity.fromIndex(raw.roundToInt())
                            if (nextIntensity != preferences.hapticIntensity) {
                                settingsHaptics.preview(nextIntensity)
                                onHapticIntensityChange(nextIntensity)
                            }
                        },
                        enabled = preferences.hapticEnabled,
                        valueRange = 0f..2f,
                        steps = 1,
                        colors = SliderDefaults.colors(
                            thumbColor = themePrimary,
                            activeTrackColor = themePrimary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            activeTickColor = MupaPalette.LogoCharcoal.copy(alpha = 0.55f),
                            inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        HapticIntensity.entries.forEach { level ->
                            val isCurrent = preferences.hapticEnabled && preferences.hapticIntensity == level
                            Text(
                                text = level.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (isCurrent) {
                                    themePrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .clip(MupaRadii.Pill)
                                    .clickable(enabled = preferences.hapticEnabled) {
                                        settingsHaptics.preview(level)
                                        onHapticIntensityChange(level)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                if (preferences.hapticEnabled) {
                    MupaHairlineDivider(startIndent = 16.dp)
                    Column(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = mupaTr("Uji Rasa Getaran", "Test Haptics", "测试振感"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                mupaTr("Detak", "Tick", "轻点") to { settingsHaptics.tick() },
                                mupaTr("Klik", "Click", "点击") to { settingsHaptics.click() },
                                mupaTr("Tegas", "Firm", "确认") to { settingsHaptics.confirm() },
                            ).forEach { (label, trigger) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(MupaRadii.Pill)
                                        .background(themePrimaryTint)
                                        .clickable { trigger() }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = themePrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Sub-halaman: Pustaka & Lokal (isi lengkap tetap sama + Hubungkan Spotify + Wilayah Pencarian)
}
