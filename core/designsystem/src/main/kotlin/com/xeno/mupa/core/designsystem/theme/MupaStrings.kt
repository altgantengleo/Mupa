package com.xeno.mupa.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xeno.mupa.core.model.MupaAppLanguage

/**
 * Kamus lokalisasi instan 0-restart (Indonesia / English / 简体中文) dengan Plus Jakarta Sans tetap utama.
 * Untuk karakter Hanzi, Android otomatis memakai fallback glyph CJK sistem (0 MB font tambahan di APK).
 */
@Immutable
data class MupaStrings(
    val navHome: String,
    val navSearch: String,
    val navLibrary: String,
    val navAccount: String,
    val navContentDesc: String,
    val navSelectedSuffix: String,
    val searchTitle: String,
    val searchPlaceholderStreaming: String,
    val searchPlaceholderLocal: String,
    val recentSearches: String,
    val clearAction: String,
    val favoriteArtistsTitle: String,
    val favoriteArtistsSubtitle: String,
    val libraryTitle: String,
    val libraryInlineSearchPlaceholder: String,
    val accountTitle: String,
    val settingsTitle: String,
    val settingsAppearance: String,
    val settingsAudioLab: String,
    val settingsHaptic: String,
    val settingsLibrary: String,
    val settingsData: String,
    val settingsEngine: String,
    val settingsAbout: String,
    val settingsAudioFx: String,
    val settingsTransition: String,
    val languageTitle: String,
    val languageSubtitle: String,
    val deviceSavedProfile: String,
    val deviceDefaultProfile: String,
    val copyAction: String,
    val audioLabEqSubtitle: String,
    val audioLabFxTitle: String,
    val audioLabTransitionTitle: String,
    val audioLabSignalPathTitle: String,
) {
    companion object {
        val ID = MupaStrings(
            navHome = "Beranda",
            navSearch = "Cari",
            navLibrary = "Pustaka",
            navAccount = "Akun",
            navContentDesc = "Navigasi utama Mupa",
            navSelectedSuffix = "dipilih",
            searchTitle = "Cari",
            searchPlaceholderStreaming = "Judul lagu, artis, album, atau lirik...",
            searchPlaceholderLocal = "Cari di pustaka lokal...",
            recentSearches = "Pencarian terakhir",
            clearAction = "Hapus",
            favoriteArtistsTitle = "Artis Favoritmu",
            favoriteArtistsSubtitle = "Ketuk langsung untuk diskografi resmi",
            libraryTitle = "Pustaka",
            libraryInlineSearchPlaceholder = "Cari playlist, artis, album, lagu...",
            accountTitle = "Akun",
            settingsTitle = "Pengaturan",
            settingsAppearance = "Tampilan & Tema",
            settingsAudioLab = "Audio Lab",
            settingsHaptic = "Getaran & Haptik",
            settingsLibrary = "Pustaka & Lokal",
            settingsData = "Data & Cadangan",
            settingsEngine = "MupaEngine",
            settingsAbout = "Tentang & Lainnya",
            settingsAudioFx = "Efek & Reverb",
            settingsTransition = "Transisi & Pemutaran",
            languageTitle = "Bahasa Aplikasi",
            languageSubtitle = "Instan tanpa restart · Plus Jakarta Sans tetap utama",
            deviceSavedProfile = "Profil tersimpan khusus perangkat ini",
            deviceDefaultProfile = "Default · Belum diatur untuk perangkat ini",
            copyAction = "Salin",
            audioLabEqSubtitle = "5-Band RBJ · AutoEQ TWS",
            audioLabFxTitle = "Efek & Reverb",
            audioLabTransitionTitle = "Transisi & Pemutaran",
            audioLabSignalPathTitle = "Signal Path",
        )

        val EN = MupaStrings(
            navHome = "Home",
            navSearch = "Search",
            navLibrary = "Library",
            navAccount = "Account",
            navContentDesc = "Mupa main navigation",
            navSelectedSuffix = "selected",
            searchTitle = "Search",
            searchPlaceholderStreaming = "Songs, artists, albums, or lyrics...",
            searchPlaceholderLocal = "Search local library...",
            recentSearches = "Recent searches",
            clearAction = "Clear",
            favoriteArtistsTitle = "Favorite Artists",
            favoriteArtistsSubtitle = "Tap for official discography",
            libraryTitle = "Library",
            libraryInlineSearchPlaceholder = "Search playlists, artists, albums, songs...",
            accountTitle = "Account",
            settingsTitle = "Settings",
            settingsAppearance = "Appearance & Theme",
            settingsAudioLab = "Audio Lab",
            settingsHaptic = "Haptics",
            settingsLibrary = "Library & Local",
            settingsData = "Data & Backup",
            settingsEngine = "MupaEngine",
            settingsAbout = "About & More",
            settingsAudioFx = "Effects & Reverb",
            settingsTransition = "Transitions & Playback",
            languageTitle = "App Language",
            languageSubtitle = "Instant switch · Plus Jakarta Sans stays primary",
            deviceSavedProfile = "Saved profile for this device",
            deviceDefaultProfile = "Default · Not tuned for this device yet",
            copyAction = "Copy",
            audioLabEqSubtitle = "5-Band RBJ · AutoEQ TWS",
            audioLabFxTitle = "Effects & Reverb",
            audioLabTransitionTitle = "Transitions & Playback",
            audioLabSignalPathTitle = "Signal Path",
        )

        val ZH_CN = MupaStrings(
            navHome = "首页",
            navSearch = "搜索",
            navLibrary = "音乐库",
            navAccount = "我的",
            navContentDesc = "Mupa 主导航",
            navSelectedSuffix = "已选中",
            searchTitle = "搜索",
            searchPlaceholderStreaming = "搜索歌曲、歌手、专辑或歌词...",
            searchPlaceholderLocal = "搜索本地音乐库...",
            recentSearches = "最近搜索",
            clearAction = "清空",
            favoriteArtistsTitle = "收藏的歌手",
            favoriteArtistsSubtitle = "点击查看官方作品集",
            libraryTitle = "音乐库",
            libraryInlineSearchPlaceholder = "搜索歌单、歌手、专辑或歌曲...",
            accountTitle = "我的",
            settingsTitle = "设置",
            settingsAppearance = "外观与主题",
            settingsAudioLab = "音频实验室",
            settingsHaptic = "触感反馈",
            settingsLibrary = "音乐库与本地",
            settingsData = "数据与备份",
            settingsEngine = "MupaEngine",
            settingsAbout = "关于与更多",
            settingsAudioFx = "音效与混响",
            settingsTransition = "过渡与播放",
            languageTitle = "应用语言",
            languageSubtitle = "即时切换 · 拉丁字母保留 Plus Jakarta Sans",
            deviceSavedProfile = "已保存当前设备专属配置",
            deviceDefaultProfile = "默认 · 尚未为该设备单独调整",
            copyAction = "复制",
            audioLabEqSubtitle = "5段 RBJ · AutoEQ 耳机",
            audioLabFxTitle = "音效与混响",
            audioLabTransitionTitle = "过渡与播放",
            audioLabSignalPathTitle = "信号路径",
        )

        fun forLanguage(language: MupaAppLanguage): MupaStrings = when (language) {
            MupaAppLanguage.ID -> ID
            MupaAppLanguage.EN -> EN
            MupaAppLanguage.ZH_CN -> ZH_CN
        }
    }
}

val LocalMupaStrings = compositionLocalOf { MupaStrings.ID }

val LocalMupaLanguage = compositionLocalOf { MupaAppLanguage.ID }

/** State reaktif global untuk helper non-Composable (enum label / dialog / formatter). */
object MupaAppLanguageState {
    var current: MupaAppLanguage by mutableStateOf(MupaAppLanguage.ID)
}

/** Helper lokalisasi instan 0-restart di dalam `@Composable` (ID tetap persis default). */
@Composable
fun mupaTr(id: String, en: String, zh: String): String =
    when (LocalMupaLanguage.current) {
        MupaAppLanguage.ID -> id
        MupaAppLanguage.EN -> en
        MupaAppLanguage.ZH_CN -> zh
    }

/** Helper lokalisasi reaktif untuk lambda/helper di luar `@Composable`. */
fun mupaText(id: String, en: String, zh: String): String =
    when (MupaAppLanguageState.current) {
        MupaAppLanguage.ID -> id
        MupaAppLanguage.EN -> en
        MupaAppLanguage.ZH_CN -> zh
    }
