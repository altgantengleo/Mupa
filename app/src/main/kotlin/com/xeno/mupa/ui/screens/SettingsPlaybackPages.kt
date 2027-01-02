package com.xeno.mupa.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTextField
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.playback.SponsorBlockConfig
import com.xeno.mupa.performance.MupaLiveIslandLyricsManager
import com.xeno.mupa.playback.MupaCrossfadeConfig
import com.xeno.mupa.streaming.aggregator.providers.MonochromeLosslessProvider
import com.xeno.mupa.ui.player.LyricsScreenAwake
import com.xeno.mupa.ui.screens.settings.LabCard
import com.xeno.mupa.ui.screens.settings.LabChoice
import com.xeno.mupa.ui.screens.settings.LabRow
import com.xeno.mupa.ui.screens.settings.LabSection
import com.xeno.mupa.ui.screens.settings.LabSlider
import com.xeno.mupa.ui.screens.settings.LabSwitchRow
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Halaman Transisi & Pemutaran. */
internal fun LazyListScope.playbackItems(
    preferences: UserPreferences,
    onCrossfadeSecondsChange: (Int) -> Unit,
    onSuperCrossfadeEnabledChange: (Boolean) -> Unit,
    onPlayerSwipeSensitivityChange: (Int) -> Unit,
) {
    item(key = "playback_crossfade") {
        LabSection(mupaTr(id = "Pindah lagu", en = "Between songs", zh = "歌曲切换")) {
            CrossfadeCard(preferences, onCrossfadeSecondsChange, onSuperCrossfadeEnabledChange)
        }
    }
    item(key = "playback_lyrics") {
        LabSection(mupaTr(id = "Lirik", en = "Lyrics", zh = "歌词")) {
            LabCard {
                val context = LocalContext.current
                val isAwake by LyricsScreenAwake.enabled.collectAsStateWithLifecycle()
                LabSwitchRow(
                    mupaTr(id = "Layar tetap menyala", en = "Keep the screen on", zh = "保持屏幕常亮"),
                    mupaTr(id = "Selama lirik terbuka dan lagunya berjalan", en = "While lyrics are open and the song is playing", zh = "打开歌词且歌曲播放时"),
                    isAwake,
                    onChange = { LyricsScreenAwake.set(context, it) },
                )
                LiveIslandRows()
            }
        }
    }
    item(key = "playback_source") {
        LabSection(mupaTr(id = "Sumber suara", en = "Audio source", zh = "音源")) {
            LabCard {
                LosslessRows()
                val context = LocalContext.current
                var isSkipping by remember { mutableStateOf(SponsorBlockConfig.isEnabled) }
                LabSwitchRow(
                    mupaTr(id = "Lewati bagian bukan musik", en = "Skip parts that aren't music", zh = "跳过非音乐片段"),
                    mupaTr(id = "Di video musik YouTube, memakai data SponsorBlock", en = "In YouTube music videos, using SponsorBlock data", zh = "适用于 YouTube MV，使用 SponsorBlock 数据"),
                    isSkipping,
                    onChange = {
                        isSkipping = it
                        SponsorBlockConfig.setEnabled(context, it)
                    },
                )
            }
        }
    }
    item(key = "playback_swipe") {
        LabSection(mupaTr(id = "Pemutar penuh", en = "Full player", zh = "全屏播放器")) {
            LabCard {
                val level = preferences.playerSwipeSensitivity.coerceIn(0, 2)
                LabChoice(
                    mupaTr(id = "Geser turun untuk mengecilkan", en = "Swipe down to minimize", zh = "下滑收起"),
                    when (level) {
                        0 -> mupaTr(id = "Perlu tarikan panjang, jadi tidak mudah tertutup sendiri", en = "Takes a long pull, so it won't close by accident", zh = "需要较长下滑，不易误触")
                        2 -> mupaTr(id = "Cukup sapuan ringan", en = "A light flick is enough", zh = "轻轻一滑即可")
                        else -> mupaTr(id = "Di antara keduanya", en = "In between", zh = "介于两者之间")
                    },
                    listOf(mupaTr("Rendah", "Low", "低"), mupaTr("Sedang", "Medium", "中"), mupaTr("Cepat", "Fast", "高")),
                    level,
                    onPlayerSwipeSensitivityChange,
                )
            }
        }
    }
}

@Composable
private fun CrossfadeCard(preferences: UserPreferences, onSecondsChange: (Int) -> Unit, onSuperChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val haptics = LocalMupaHaptics.current
    val seconds = preferences.crossfadeSeconds
    LabCard {
        Column(Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp)) {
            LabSlider(
                label = "Crossfade",
                valueText = if (seconds <= 0) mupaTr("Mati", "Off", "关闭") else mupaTr("$seconds detik", "$seconds s", "$seconds 秒"),
                value = seconds.toFloat(),
                range = 0f..12f,
                onChange = { raw ->
                    val next = raw.roundToInt().coerceIn(0, 12)
                    if (next != seconds) {
                        haptics.tick()
                        onSecondsChange(next)
                    }
                },
            )
            Text(
                if (preferences.superCrossfadeEnabled) {
                    mupaTr(
                        id = "Panjangnya ikut tempo lagu, 5 sampai 12 detik. Angka ini jadi patokannya.",
                        en = "The length follows each song's tempo, 5 to 12 seconds, starting from this number.",
                        zh = "时长随歌曲速度变化（5 至 12 秒），以此数值为基准。",
                    )
                } else {
                    mupaTr(
                        id = "Akhir lagu melebur ke awal lagu berikutnya.",
                        en = "The end of a song blends into the start of the next.",
                        zh = "歌曲结尾与下一首开头自然融合。",
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LabSwitchRow(
            "Super Crossfade",
            mupaTr(
                id = "Menyambung dua lagu seperti DJ: bass bergantian, tempo disamakan, hening di akhir lagu dilewati",
                en = "Joins two songs like a DJ: swaps the bass, matches the tempo, skips silence at the end",
                zh = "像 DJ 一样衔接：交换低音、匹配速度、跳过结尾静音",
            ),
            preferences.superCrossfadeEnabled,
            onSuperChange,
        )
        if (preferences.superCrossfadeEnabled) {
            val prefs = remember(context) { audioPrefs(context) }
            var isClub by remember { mutableStateOf(prefs.getBoolean("super_crossfade_club_dj", false).also(MupaCrossfadeConfig::setClubDjMode)) }
            LabChoice(
                mupaTr(id = "Gaya sambungan", en = "Mix style", zh = "混音风格"),
                if (isClub) {
                    mupaTr(id = "Perpindahannya terdengar tegas, seperti di klub", en = "The change is easy to hear, like in a club", zh = "过渡更明显，像在夜店")
                } else {
                    mupaTr(id = "Vokal tetap jernih, cocok untuk pop dan akustik", en = "Vocals stay clear, good for pop and acoustic", zh = "人声清晰，适合流行与原声")
                },
                listOf(mupaTr("Halus", "Smooth", "柔顺"), "Club DJ"),
                if (isClub) 1 else 0,
                onSelect = {
                    isClub = it == 1
                    prefs.edit { putBoolean("super_crossfade_club_dj", isClub) }
                    MupaCrossfadeConfig.setClubDjMode(isClub)
                },
            )
        }
    }
}

/** Lirik di bilah status (Android 16 Live Update, HyperOS Super Island), lengkap dengan izin yang masih kurang. */
@Composable
private fun LiveIslandRows() {
    val context = LocalContext.current
    var isOn by remember { mutableStateOf(MupaLiveIslandLyricsManager.isEnabled(context)) }
    var canNotify by remember { mutableStateOf(MupaLiveIslandLyricsManager.hasNotificationPermission(context)) }
    var canPromote by remember { mutableStateOf(MupaLiveIslandLyricsManager.canPostPromoted(context)) }
    var wasRefused by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        canNotify = MupaLiveIslandLyricsManager.hasNotificationPermission(context)
        canPromote = MupaLiveIslandLyricsManager.canPostPromoted(context)
        if (canNotify) wasRefused = false
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh()
        wasRefused = !canNotify
    }
    // Izinnya bisa berubah di Pengaturan HP.
    LifecycleResumeEffect(context) {
        refresh()
        onPauseOrDispose { }
    }
    fun open(intent: Intent) = quietly { context.startActivity(intent) }

    LabSwitchRow(
        mupaTr(id = "Lirik di bilah status", en = "Lyrics in the status bar", zh = "状态栏歌词"),
        mupaTr(
            id = "Tampil saat kamu membuka aplikasi lain. Perlu Android 16 atau HyperOS.",
            en = "Shown while you use another app. Needs Android 16 or HyperOS.",
            zh = "使用其他应用时显示，需要 Android 16 或澎湃 OS。",
        ),
        isOn,
        onChange = {
            isOn = it
            MupaLiveIslandLyricsManager.setEnabled(context, it)
            if (it && !canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
    )
    if (!isOn) return
    when {
        !canNotify -> LabRow(
            mupaTr(id = "Izin notifikasi belum ada", en = "Notifications are not allowed yet", zh = "尚未允许通知"),
            if (wasRefused) {
                mupaTr(id = "Tadi ditolak. Nyalakan di pengaturan notifikasi HP.", en = "It was refused. Turn it on in the phone's notification settings.", zh = "已被拒绝，请在手机通知设置中开启。")
            } else {
                mupaTr(id = "Liriknya tampil lewat notifikasi", en = "The lyrics are shown through a notification", zh = "歌词通过通知显示")
            },
            onClick = null,
            trailing = {
                MupaTextButton(
                    text = mupaTr("Izinkan", "Allow", "允许"),
                    accent = true,
                    onClick = {
                        val activity = context as? Activity
                        val isBlocked = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                            wasRefused && activity != null &&
                            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
                        if (isBlocked) open(MupaLiveIslandLyricsManager.buildNotificationSettingsIntent(context)) else askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                )
            },
        )
        Build.VERSION.SDK_INT >= 36 && !canPromote -> LabRow(
            mupaTr(id = "Izin Live Update belum ada", en = "Live Updates are not allowed yet", zh = "尚未允许实时更新"),
            mupaTr(id = "Diatur di pengaturan HP", en = "Set in the phone's settings", zh = "在手机设置中开启"),
            onClick = null,
            trailing = {
                MupaTextButton(text = mupaTr("Izinkan", "Allow", "允许"), accent = true, onClick = { open(MupaLiveIslandLyricsManager.buildPromotionSettingsIntent(context)) })
            },
        )
        else -> LabRow(
            mupaTr(id = "Coba tampilannya", en = "See how it looks", zh = "预览效果"),
            testResult ?: mupaTr(id = "Mengirim satu baris contoh", en = "Sends one sample line", zh = "发送一行示例"),
            onClick = null,
            trailing = {
                MupaTextButton(text = mupaTr("Coba", "Try", "试试"), accent = true, onClick = { testResult = MupaLiveIslandLyricsManager.postTestPreview(context) })
            },
        )
    }
}

@Composable
private fun LosslessRows() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { audioPrefs(context) }
    var isOn by remember { mutableStateOf(prefs.getBoolean("lossless_flac_enabled", MupaHyperEngineConfig.losslessFlacEnabled)) }
    var isWifiOnly by remember { mutableStateOf(prefs.getBoolean("lossless_wifi_only", MupaHyperEngineConfig.losslessWifiOnly)) }
    var server by remember { mutableStateOf(prefs.getString("lossless_server_url", MupaHyperEngineConfig.losslessServerUrl).orEmpty()) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    LabSwitchRow(
        mupaTr(id = "Audio lossless (FLAC)", en = "Lossless audio (FLAC)", zh = "无损音频（FLAC）"),
        mupaTr(
            id = "Kualitas tertinggi dengan kuota jauh lebih besar. Kalau servernya sibuk, Mupa memakai audio biasa.",
            en = "The highest quality, using far more data. If the server is busy, Mupa plays normal audio.",
            zh = "最高音质，流量消耗大得多。服务器繁忙时使用普通音质。",
        ),
        isOn,
        onChange = {
            isOn = it
            MupaHyperEngineConfig.losslessFlacEnabled = it
            prefs.edit { putBoolean("lossless_flac_enabled", it) }
        },
    )
    if (!isOn) return
    LabSwitchRow(
        mupaTr(id = "Lossless hanya di Wi-Fi", en = "Lossless on Wi-Fi only", zh = "仅在 Wi-Fi 下使用无损"),
        mupaTr(id = "Di data seluler tetap audio biasa", en = "Normal audio on mobile data", zh = "移动数据下使用普通音质"),
        isWifiOnly,
        onChange = {
            isWifiOnly = it
            MupaHyperEngineConfig.losslessWifiOnly = it
            prefs.edit { putBoolean("lossless_wifi_only", it) }
        },
    )
    LabRow(
        mupaTr(id = "Alamat server", en = "Server address", zh = "服务器地址"),
        testResult ?: mupaTr(id = "Kosongkan untuk memakai server bawaan", en = "Leave it empty to use the built-in server", zh = "留空则使用内置服务器"),
        onClick = null,
        trailing = {
            MupaTextButton(
                text = mupaTr("Coba", "Try", "试试"),
                accent = true,
                onClick = {
                    val provider = MonochromeLosslessProvider.activeInstance
                    if (isTesting) return@MupaTextButton
                    if (provider == null) {
                        testResult = mupaText("Belum siap, coba sebentar lagi", "Not ready yet, try again in a moment", "尚未就绪，请稍后再试")
                        return@MupaTextButton
                    }
                    isTesting = true
                    testResult = mupaText("Menghubungi server…", "Contacting the server…", "正在连接服务器…")
                    scope.launch {
                        try {
                            testResult = provider.probeServer(server, MupaHyperEngineConfig.losslessBearerToken).second
                        } finally {
                            isTesting = false
                        }
                    }
                },
            )
        },
    )
    MupaTextField(
        value = server,
        onValueChange = {
            server = it
            MupaHyperEngineConfig.losslessServerUrl = it.trim()
            prefs.edit { putString("lossless_server_url", it.trim()) }
        },
        placeholder = "https://tracks.monochrome.st",
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    )
}

private fun audioPrefs(context: Context) = context.getSharedPreferences("mupa_audio_prefs", Context.MODE_PRIVATE)

/** Halaman Getaran & Haptik. */
internal fun LazyListScope.hapticItems(
    preferences: UserPreferences,
    onEnabledChange: (Boolean) -> Unit,
    onIntensityChange: (HapticIntensity) -> Unit,
) {
    item(key = "haptic") {
        val haptics = LocalMupaHaptics.current
        LabCard {
            LabSwitchRow(
                mupaTr(id = "Getaran saat disentuh", en = "Vibrate on touch", zh = "触摸振动"),
                mupaTr(id = "Di tombol, slider, bilah bawah, dan lirik", en = "On buttons, sliders, the bottom bar and lyrics", zh = "适用于按钮、滑块、底栏和歌词"),
                preferences.hapticEnabled,
                onChange = {
                    onEnabledChange(it)
                    if (it) haptics.preview(preferences.hapticIntensity)
                },
            )
            if (preferences.hapticEnabled) {
                LabChoice(
                    mupaTr(id = "Kekuatan", en = "Strength", zh = "强度"),
                    mupaTr(id = "Ketuk untuk merasakannya", en = "Tap to feel it", zh = "点按感受"),
                    HapticIntensity.entries.map { hapticName(it) },
                    preferences.hapticIntensity.ordinal,
                    onSelect = {
                        val next = HapticIntensity.entries[it]
                        haptics.preview(next)
                        if (next != preferences.hapticIntensity) onIntensityChange(next)
                    },
                )
            }
        }
    }
}

internal fun hapticName(level: HapticIntensity): String = when (level) {
    HapticIntensity.LOW -> mupaText("Halus", "Light", "轻")
    HapticIntensity.MID -> mupaText("Sedang", "Medium", "中")
    HapticIntensity.HIGH -> mupaText("Kuat", "Strong", "强")
}
