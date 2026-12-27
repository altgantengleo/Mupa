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

internal fun LazyListScope.settingsEngineItems(
    preferences: UserPreferences,
    hardwareProfile: FlagshipHardwareProfile,
    themePrimary: Color,
    themePrimaryTint: Color,
    onBoltLogoTapped: () -> Unit,
    onNavigateToHub: () -> Unit,
    onFlagshipHyperEngineChange: (Boolean) -> Unit,
    onMupaEngineHiddenChange: (Boolean) -> Unit,
    onSecretFlagshipActiveChange: (Boolean) -> Unit,
    onRemoveSecretFlagship: () -> Unit,
    onOverdriveFlagsChange: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onOptimizeHyperEngineNow: () -> Unit,
) {
    item(key = "group_mupa_engine") {
            val isEngineOn = preferences.flagshipHyperEngineEnabled
            val isOverdriveOn = isEngineOn && preferences.secretFlagshipUnlocked && preferences.secretFlagshipActive
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isOverdriveOn) "MupaEngine · Flagship Overdrive" else "MupaEngine · Flagship",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = themePrimary,
                    )
                    Row(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .clickable {
                                onMupaEngineHiddenChange(true)
                                onNavigateToHub()
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = mupaTr("Sembunyikan MupaEngine", "Hide MupaEngine", "隐藏 MupaEngine"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = mupaTr("Sembunyikan", "Hide", "隐藏"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.Card)
                        .background(
                            if (isEngineOn) {
                                Brush.linearGradient(
                                    colors = listOf(
                                        themePrimary.copy(alpha = if (isOverdriveOn) 0.24f else 0.16f),
                                        MaterialTheme.colorScheme.surfaceContainer,
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = if (isOverdriveOn) 0.16f else 0.10f),
                                    ),
                                )
                            } else {
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surfaceContainer,
                                        MaterialTheme.colorScheme.surfaceContainer,
                                    ),
                                )
                            },
                        )
                        .border(
                            width = if (isEngineOn) 1.25.dp else 1.dp,
                            color = if (isEngineOn) {
                                themePrimary.copy(alpha = if (isOverdriveOn) 0.65f else 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = MupaRadii.Card,
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Ketuk Logo Petir 3x untuk membuka input kode FLAGSHIPMUPA
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(themePrimary, MaterialTheme.colorScheme.tertiary),
                                    ),
                                )
                                .clickable { onBoltLogoTapped() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = mupaTr("Logo MupaEngine", "MupaEngine Logo", "MupaEngine 图标"),
                                tint = MupaPalette.LogoCharcoal,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hardwareProfile.isFlagshipDevice) {
                                    mupaTr("MupaEngine · Flagship Terdeteksi", "MupaEngine · Flagship Detected", "MupaEngine · 已识别旗舰设备")
                                } else {
                                    mupaTr("MupaEngine · Perangkat Standar", "MupaEngine · Standard Device", "MupaEngine · 标准设备")
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (hardwareProfile.isFlagshipDevice) themePrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = hardwareProfile.summaryLine,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    MupaSettingRow(
                        title = "MupaEngine",
                        subtitle = mupaTr(
                            "Smart LTPO ${hardwareProfile.peakRefreshRateHz} Hz, RAM Art 22%, Cache Audio 1.5 GB, 2× Prefetch & 256 KB Pre-Buffer",
                            "Smart LTPO ${hardwareProfile.peakRefreshRateHz} Hz, 22% Art RAM, 1.5 GB Audio Cache, 2× Prefetch & 256 KB Pre-Buffer",
                            "Smart LTPO ${hardwareProfile.peakRefreshRateHz} Hz、22% 封面内存、1.5 GB 音频缓存、2× 预取与 256 KB 预缓冲",
                        ),
                        checked = isEngineOn,
                        onCheckedChange = onFlagshipHyperEngineChange,
                    )

                    if (isEngineOn) {
                        val engineCfg = com.xeno.mupa.core.model.MupaHyperEngineConfig
                        val artRamPct = (engineCfg.artworkMemoryPercent(isLowRamDevice = false) * 100).toInt()
                        val crossfadeMs = engineCfg.imageCrossfadeMs
                        val prefetchCount = engineCfg.queuePrefetchCount
                        val warmKb = (engineCfg.audioHeadWarmBytes / 1024L).toInt()
                        val maxBufSec = engineCfg.exoMaxBufferMs / 1000
                        val targetBufMb = engineCfg.exoTargetBufferBytes / (1024 * 1024)
                        val startBufMs = engineCfg.exoPlaybackBufferMs
                        val audioCacheLabel = when {
                            engineCfg.isUnliActive -> "${engineCfg.unliAudioCacheGb} GB"
                            isOverdriveOn && preferences.overdriveAudioPrefetch -> "2 GB"
                            else -> "1.5 GB"
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val chips = buildList {
                                add(
                                    if (isOverdriveOn && preferences.overdriveZeroCrossfade) {
                                        "${hardwareProfile.peakRefreshRateHz} Hz Lock"
                                    } else {
                                        "Smart LTPO ${hardwareProfile.peakRefreshRateHz} Hz"
                                    },
                                )
                                if (engineCfg.effectiveDataSaverEnabled) {
                                    add(mupaText("Hemat Kuota · 64-80kbps", "Data Saver · 64-80kbps", "省流 · 64-80kbps"))
                                    add(
                                        mupaText(
                                            "0 Prefetch · Buffer ${maxBufSec}s (${targetBufMb} MB)",
                                            "0 Prefetch · ${maxBufSec}s Buffer (${targetBufMb} MB)",
                                            "0 预取 · ${maxBufSec}秒缓冲 (${targetBufMb} MB)",
                                        ),
                                    )
                                } else {
                                    add(
                                        mupaText(
                                            "Cache $audioCacheLabel · ${prefetchCount}× Prefetch · ${warmKb} KB",
                                            "$audioCacheLabel Cache · ${prefetchCount}× Prefetch · ${warmKb} KB",
                                            "$audioCacheLabel 缓存 · ${prefetchCount}× 预取 · ${warmKb} KB",
                                        ),
                                    )
                                    add(
                                        mupaText(
                                            "Start ${startBufMs}ms · Buffer ${maxBufSec}s (${targetBufMb} MB)",
                                            "${startBufMs}ms Start · ${maxBufSec}s Buffer (${targetBufMb} MB)",
                                            "${startBufMs}ms 起播 · ${maxBufSec}秒缓冲 (${targetBufMb} MB)",
                                        ),
                                    )
                                }
                                add(
                                    if (crossfadeMs == 0) {
                                        "RAM ${artRamPct}% · 0ms Snap"
                                    } else {
                                        "RAM ${artRamPct}% · ${crossfadeMs}ms"
                                    },
                                )
                                add(
                                    if (com.xeno.mupa.core.model.MupaNetworkAbConfig.customDnsCacheEnabled) {
                                        if (hardwareProfile.dnsCacheHits > 0L) {
                                            "DNS ${hardwareProfile.dnsCacheHits} hit"
                                        } else {
                                            "DNS Cache"
                                        }
                                    } else {
                                        "IPv4-First DNS"
                                    },
                                )
                                if (!engineCfg.effectiveDataSaverEnabled && hardwareProfile.audioHeadPrefetchHits > 0L) {
                                    add("Pre-Buffer ${hardwareProfile.audioHeadPrefetchHits}×")
                                }
                                if (hardwareProfile.lastWarmupMs > 0L) {
                                    add("Warmup ${hardwareProfile.lastWarmupMs}ms")
                                }
                                add(
                                    if (hardwareProfile.stallRescueCount > 0L) {
                                        mupaText("Anti-Hang ${hardwareProfile.stallRescueCount}× Pulih", "Anti-Hang ${hardwareProfile.stallRescueCount}× Rescued", "防卡顿已恢复 ${hardwareProfile.stallRescueCount}×")
                                    } else {
                                        mupaText("Anti-Hang Watchdog", "Anti-Hang Watchdog", "防卡顿守护")
                                    },
                                )
                            }
                            chips.forEach { badge ->
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                    ),
                                    color = themePrimary,
                                    modifier = Modifier
                                        .clip(MupaRadii.Pill)
                                        .background(themePrimaryTint)
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }

                        // Info rekomendasi mode paling pas otomatis untuk HP ini
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = hardwareProfile.recommendedProfileTitle,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = hardwareProfile.recommendedProfileReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        MupaSecondaryButton(
                            text = mupaTr("Optimalkan & Hangatkan Koneksi", "Optimize & Warm Connection", "优化并预热连接"),
                            icon = Icons.Rounded.Speed,
                            onClick = onOptimizeHyperEngineNow,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Panel Pengaturan Flagship Tambahan (terbuka via kode FLAGSHIPMUPA, bisa ON/OFF atau Hapus)
                    if (preferences.secretFlagshipUnlocked) {
                        HorizontalDivider(color = themePrimary.copy(alpha = 0.35f))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                                .border(1.dp, themePrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LockOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = mupaTr("Flagship Overdrive · Ekstra", "Flagship Overdrive · Extra", "旗舰超频 · 增强"),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                                MupaTextButton(
                                    text = mupaTr("Hapus", "Remove", "移除"),
                                    accent = true,
                                    onClick = onRemoveSecretFlagship,
                                )
                            }

                            MupaSettingRow(
                                title = mupaTr("Aktifkan Mode Overdrive", "Enable Overdrive Mode", "开启超频模式"),
                                subtitle = mupaTr(
                                    "Sakelar utama seluruh percepatan ekstrem FLAGSHIPMUPA",
                                    "Master switch for all FLAGSHIPMUPA extreme boosts",
                                    "FLAGSHIPMUPA 极限加速总开关",
                                ),
                                checked = preferences.secretFlagshipActive,
                                onCheckedChange = onSecretFlagshipActiveChange,
                                enabled = isEngineOn,
                            )

                            if (preferences.secretFlagshipActive && isEngineOn) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MupaSettingRow(
                                    title = mupaTr("Pre-Buffer 384 KB & 3× Prefetch", "384 KB Pre-Buffer & 3× Prefetch", "384 KB 预缓冲与 3× 预取"),
                                    subtitle = mupaTr(
                                        "Start 1000ms, buffer 90 dtk (16 MB), 3× pre-warm audio Wi-Fi & Cache 2 GB",
                                        "1000ms start, 90s buffer (16 MB), 3× Wi-Fi audio pre-warm & 2 GB cache",
                                        "1000ms 起播、90秒缓冲（16 MB）、3× Wi-Fi 音频预热与 2 GB 缓存",
                                    ),
                                    checked = preferences.overdriveAudioPrefetch,
                                    onCheckedChange = { checked ->
                                        onOverdriveFlagsChange(
                                            checked,
                                            preferences.overdriveZeroCrossfade,
                                            preferences.overdriveSearchBoost,
                                            false,
                                        )
                                    },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MupaSettingRow(
                                    title = mupaTr("Zero-Crossfade 0ms & RAM 26%", "Zero-Crossfade 0ms & 26% RAM", "零淡入 0ms 与 26% 内存"),
                                    subtitle = mupaTr(
                                        "Gambar langsung tajam 0ms, 512 MB disk art & 4× pra-dekode sampul HD",
                                        "Instant 0ms crisp covers, 512 MB art disk cache & 4× HD pre-decode",
                                        "0ms 瞬间清晰封面、512 MB 磁盘封面缓存与 4× 高清预解码",
                                    ),
                                    checked = preferences.overdriveZeroCrossfade,
                                    onCheckedChange = { checked ->
                                        onOverdriveFlagsChange(
                                            preferences.overdriveAudioPrefetch,
                                            checked,
                                            preferences.overdriveSearchBoost,
                                            false,
                                        )
                                    },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MupaSettingRow(
                                    title = mupaTr("Ultra Search 16× & 128 Koneksi", "Ultra Search 16× & 128 Conns", "极速搜索 16× 与 128 连接"),
                                    subtitle = mupaTr(
                                        "128 koneksi OkHttp, 16 jalur pencarian paralel & resolusi deadline terpadu",
                                        "128 OkHttp connections, 16 parallel search lanes & single-deadline resolve",
                                        "128 条 OkHttp 连接、16 路并行搜索与统一截止解析",
                                    ),
                                    checked = preferences.overdriveSearchBoost,
                                    onCheckedChange = { checked ->
                                        onOverdriveFlagsChange(
                                            preferences.overdriveAudioPrefetch,
                                            preferences.overdriveZeroCrossfade,
                                            checked,
                                            false,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    // Panel Khusus Mode UNLI (terbuka via kode rahasia UNLI: Cache hingga 5 GB + Jaringan Ultra-Agresif)
                    val unliCtx = LocalContext.current
                    var dualNetEnabled by remember(hardwareProfile.dualNetworkBoostEnabled) {
                        mutableStateOf(
                            hardwareProfile.dualNetworkBoostEnabled ||
                                com.xeno.mupa.core.model.MupaHyperEngineConfig.dualNetworkBoostEnabled,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    MupaSettingRow(
                        title = mupaTr("Dual-Network Boost (Wi-Fi + 4G/5G)", "Dual-Network Boost (Wi-Fi + 4G/5G)", "双网加速 (Wi-Fi + 4G/5G)"),
                        subtitle = if (dualNetEnabled) {
                            val warm = com.xeno.mupa.performance.MupaDualNetworkEngine.isCellularWarm
                            val rescues = com.xeno.mupa.performance.MupaDualNetworkEngine.failoverCount
                            val statusTxt = if (warm) {
                                mupaTr("Wi-Fi + 4G/5G Siaga", "Wi-Fi + 4G/5G Standby", "Wi-Fi + 4G/5G 就绪")
                            } else {
                                mupaTr("Menyiapkan 4G/5G", "Preparing 4G/5G", "正在准备 4G/5G")
                            }
                            mupaTr(
                                "$statusTxt · Failover instan 0ms saat Wi-Fi kedip (tercatat ${rescues}× rescue)",
                                "$statusTxt · Instant 0ms failover on Wi-Fi drop (${rescues}× rescued)",
                                "$statusTxt · Wi-Fi 波动时 0ms 无缝切换（已救援 ${rescues}×）",
                            )
                        } else {
                            mupaTr(
                                "Aktifkan jalur data seluler bersamaan dengan Wi-Fi agar lagu tidak putus saat Wi-Fi goyah (hemat baterai saat OFF)",
                                "Keep mobile data warm alongside Wi-Fi to avoid drops on flaky Wi-Fi (saves battery when OFF)",
                                "同时保持移动数据待命，Wi-Fi 不稳不断流（关闭更省电）",
                            )
                        },
                        checked = dualNetEnabled,
                        onCheckedChange = { checked ->
                            com.xeno.mupa.performance.MupaDualNetworkEngine.setEnabled(unliCtx, checked)
                            dualNetEnabled = checked
                        },
                    )

                    var audioCacheUsedBytes by remember { mutableStateOf(0L) }
                    LaunchedEffect(Unit) {
                        audioCacheUsedBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.xeno.mupa.playback.MupaAudioCache.computeDiskUsageBytes(unliCtx)
                        }
                    }
                    val maxCacheBytes = com.xeno.mupa.core.model.MupaHyperEngineConfig.audioDiskCacheBytes.coerceAtLeast(1L)
                    val cacheRatio = (audioCacheUsedBytes.toFloat() / maxCacheBytes.toFloat()).coerceIn(0f, 1f)
                    val usedLabel = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(audioCacheUsedBytes)
                    val limitLabel = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(maxCacheBytes)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = mupaTr("Cache Audio Disk Terpakai", "Disk Audio Cache Used", "已用磁盘音频缓存"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "$usedLabel / $limitLabel",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = themePrimary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(MupaRadii.Pill)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(cacheRatio.coerceAtLeast(if (audioCacheUsedBytes > 0L) 0.02f else 0f))
                                    .height(5.dp)
                                    .clip(MupaRadii.Pill)
                                    .background(themePrimary),
                            )
                        }
                    }

                    var unliUnlocked by remember(hardwareProfile.unliModeUnlocked) {
                        mutableStateOf(hardwareProfile.unliModeUnlocked || com.xeno.mupa.core.model.MupaHyperEngineConfig.unliModeUnlocked)
                    }
                    var unliActive by remember(hardwareProfile.unliModeActive) {
                        mutableStateOf(hardwareProfile.unliModeActive || com.xeno.mupa.core.model.MupaHyperEngineConfig.unliModeActive)
                    }
                    var unliCacheGb by remember(hardwareProfile.unliAudioCacheGb) {
                        mutableIntStateOf(com.xeno.mupa.core.model.MupaHyperEngineConfig.unliAudioCacheGb.coerceIn(1, 5))
                    }
                    if (unliUnlocked) {
                        HorizontalDivider(color = Color(0xFF38BDF8).copy(alpha = 0.35f))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0EA5E9).copy(alpha = 0.10f))
                                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bolt,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "UNLI · Unlimited Engine",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF38BDF8),
                                    )
                                }
                                MupaTextButton(
                                    text = mupaTr("Hapus", "Remove", "移除"),
                                    accent = true,
                                    onClick = {
                                        com.xeno.mupa.performance.FlagshipHyperEngine.removeUnliMode(unliCtx)
                                        unliUnlocked = false
                                        unliActive = false
                                    },
                                )
                            }

                            MupaSettingRow(
                                title = mupaTr("Aktifkan Mode UNLI", "Enable UNLI Mode", "开启 UNLI 模式"),
                                subtitle = mupaTr(
                                    "Jaringan ultra-agresif Wi-Fi: 3× prefetch, 384 KB×3 disk pre-warm, buffer 120 dtk (24 MB) & start 1000ms",
                                    "Ultra-aggressive Wi-Fi networking: 3× prefetch, 384 KB×3 disk pre-warm, 120s buffer (24 MB) & 1000ms start",
                                    "超激进 Wi-Fi 网络策略：3× 预取、384 KB×3 磁盘预热、120秒缓冲（24 MB）与 1000ms 起播",
                                ),
                                checked = unliActive,
                                onCheckedChange = { checked ->
                                    com.xeno.mupa.performance.FlagshipHyperEngine.setUnliModeActive(unliCtx, checked)
                                    unliActive = checked
                                },
                                enabled = isEngineOn,
                            )

                            if (unliActive && isEngineOn) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = mupaTr(
                                            "Kapasitas Cache Audio Disk: $unliCacheGb GB",
                                            "Audio Disk Cache Capacity: $unliCacheGb GB",
                                            "音频磁盘缓存上限：$unliCacheGb GB",
                                        ),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = mupaTr(
                                            "Simpan ratusan lagu di cache disk super besar (+ 1 GB cache sampul). Berlaku penuh saat app dibuka ulang.",
                                            "Store hundreds of songs in massive disk cache (+ 1 GB art cache). Takes full effect on next launch.",
                                            "在超大容量磁盘缓存中保存数百首歌曲（+ 1 GB 封面缓存），重启应用后完全生效。",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        listOf(1, 2, 3, 4, 5).forEach { gb ->
                                            val selected = unliCacheGb == gb
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (selected) Color(0xFF38BDF8).copy(alpha = 0.24f)
                                                        else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (selected) Color(0xFF38BDF8)
                                                        else MaterialTheme.colorScheme.outlineVariant,
                                                        RoundedCornerShape(10.dp),
                                                    )
                                                    .clickable {
                                                        com.xeno.mupa.performance.FlagshipHyperEngine.setUnliAudioCacheGb(unliCtx, gb)
                                                        unliCacheGb = gb
                                                    }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = "${gb}GB",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    ),
                                                    color = if (selected) Color(0xFF38BDF8) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
