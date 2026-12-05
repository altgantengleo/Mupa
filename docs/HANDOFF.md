# Mupa by KOVA — Handoff Dokumentasi (v3.8.0)

Dokumen serah terima lengkap untuk melanjutkan pengembangan **Mupa by KOVA** di sesi baru tanpa kehilangan konteks, arsitektur, aturan kerja, maupun gaya komunikasi dengan pemilik proyek.

---

## 1. Status Repositori & Versi Terkini

- **Lokasi Proyek:** `D:\MUPA`
- **Branch:** `main` (remote: `https://github.com/altgantengleo/Mupa.git`)
- **Commit Terakhir (Lokal):** `e2a6e9e` (**Mupa v3.8.0**, `versionCode = 33`)
- **Working Tree:** Bersih (0 uncommitted changes)
- **Perangkat Uji Utama:** **Xiaomi 15T** (`B6YP7XLZR44HAIV8`) terhubung via USB ADB
- **Folder Referensi di Disk (di-ignore Git):** `D:\MUPA\Mochy-Music-main (1)\Mochy-Music-main` (Mochy Music `v10.0.0 build#1316`) — dipakai sebagai bahan riset/audit fitur Pure Kotlin saja, **JANGAN pernah di-commit**.

---

## 2. Aturan Wajib & Guardrails (JANGAN DILANGGAR)

1. **DILARANG `git push` ke GitHub** kecuali user meminta secara eksplisit. Semua commit bersifat **lokal saja**.
2. **JANGAN PERNAH commit:** `admin/`, `local.properties`, `*.apk`, `Mochy/`, `Mochy-Music-main*/`.
3. **100% Pure Kotlin Android:** 0% Rust, 0% NDK/C++ bloat, 0% LeakCanary.
4. **Motion & Visual Anti-Slop:**
   - Dilarang memakai spring overshoot (`dampingRatio < 1f`); gunakan easing critically-damped (`CubicBezierEasing(0.16f, 1f, 0.3f, 1f)` / `MupaMotion`).
   - Jaga hierarki tipografi & ruang bernapas; hindari tombol/pill mengambang di atas teks lirik atau header sempit yang mudah bertabrakan.
   - Ingat: Material 3 `IconButton` memaksa lebar minimum `48dp` meski diberi `Modifier.size(38.dp)` — untuk tombol lingkaran ringkas di header padat, pakai `Box(Modifier.size(38.dp).clip(CircleShape)...clickable)`.
5. **Plan Dulu untuk Fitur Besar / Multi-Pilar:** Buat rencana ringkas (artifact dengan `RequestFeedback: true`) sebelum mengubah banyak file jika user meminta fitur baru/rilis mayor. Untuk bugfix cepat, langsung eksekusi & verifikasi.

---

## 3. Environment, Build, Test & ADB (Windows PowerShell 5.1)

Shell di mesin ini adalah **Windows PowerShell 5.1** (gunakan `;`, BUKAN `&&`).

### JDK 21 Wajib
Default `java` di sistem adalah 32-bit JRE 1.8 dan JBR Android Studio adalah JDK 25 (ditolak Gradle 8.13). **SELALU** set `JAVA_HOME` sebelum menjalankan Gradle:
```powershell
$env:JAVA_HOME = 'C:\Users\USER\.jdks\openjdk-21.0.2'
Set-Location D:\MUPA
```

### Perintah Verifikasi & Build Release
```powershell
# Unit test (app 93 tests + aggregator + playback)
$env:JAVA_HOME = 'C:\Users\USER\.jdks\openjdk-21.0.2'; Set-Location D:\MUPA; .\gradlew.bat :streaming:aggregator:test :playback:testDebugUnitTest :app:testDebugUnitTest

# Build Release APK (R8 minified & signed)
$env:JAVA_HOME = 'C:\Users\USER\.jdks\openjdk-21.0.2'; Set-Location D:\MUPA; .\gradlew.bat :app:assembleRelease
```

### Alur Deploy ke Xiaomi 15T & Sync `/sdcard/MUPA/`
`adb` tidak ada di PATH global — gunakan path SDK langsung:
```powershell
$outDir = "D:\MUPA\app\build\outputs\apk\release"
Copy-Item "$outDir\app-arm64-v8a-release.apk" "D:\MUPA\Mupa-arm64-v3.8.0.apk" -Force
Copy-Item "$outDir\app-universal-release.apk" "D:\MUPA\Mupa-universal-v3.8.0.apk" -Force

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb install -r "D:\MUPA\Mupa-arm64-v3.9.0.apk"
& $adb shell mkdir -p /sdcard/MUPA/Terbaru-HP-ARM64 /sdcard/MUPA/Terbaru-Laptop-Universal /sdcard/MUPA/Arsip-Versi-Lama
# Pindahkan versi lama di Terbaru-* ke Arsip-Versi-Lama/ sebelum push versi baru
& $adb push "D:\MUPA\Mupa-arm64-v3.9.0.apk" /sdcard/MUPA/Terbaru-HP-ARM64/Mupa-arm64-v3.9.0.apk
& $adb push "D:\MUPA\Mupa-universal-v3.9.0.apk" /sdcard/MUPA/Terbaru-Laptop-Universal/Mupa-universal-v3.9.0.apk
```
- **Screenshot Real-Device untuk Debug UI:**
```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb shell screencap -p /sdcard/mupa_screen_now.png; & $adb pull /sdcard/mupa_screen_now.png <path_lokal.png>; & $adb shell rm /sdcard/mupa_screen_now.png
```
- **Catatan Test Snapshot:** Menjalankan `:app:testDebugUnitTest` memperbarui timestamp `docs/screens/*.png`. Jalankan `git -C D:\MUPA checkout -- docs/screens/` sebelum commit agar diff tetap bersih.

---

## 4. Arsitektur & Fitur Utama yang Sudah Hidup (hingga v3.8.0)

### A. Streaming, Search Engine & Discovery
- **Multi-Provider Streaming:** YouTube Music (`InnerTubeProvider`) + Piped/Invidious fallback + Audius + Deezer + iTunes + SoundCloud/Jamendo.
- **Spotify-Grade Lyric Search (`MultiProviderCatalogAggregator.kt`):**
  - Aktif mulai 3 kata (ketik atau nyanyi) lewat paralel **Genius Multi-Search (`type = "lyric"`)** + **LRCLIB terverifikasi isi lirik** + fallback **YouTube Music lyric-intent**.
  - Lagu hasil kecocokan lirik **dikunci di #1 Top Result** dan dilindungi dari penolakan keyword `applySmartFilter`.
  - Phonk/Montagem/Funk/Anime variant immunity + 4-source Albums/EPs + Public Playlists + Taste Profile tie-breaker.
- **Built-in Song Recognition (`MupaSongRecognizer.kt` + `SearchScreen.kt`):**
  - Tab **Dengarkan Musik:** Audio RAW (`UNPROCESSED` → `VOICE_RECOGNITION`), buang transien 0,35 dtk awal + hapus DC-offset + auto-gain peak normalization + sliding 3-window RFFT 2048-pt Shazam v5 (0 API key, auto-jeda audio Mupa saat merekam).
  - Tab **Nyanyi / Lirik:** Google `SpeechRecognizer` bawaan Android langsung mengalirkan lirik ke pencarian Mupa.
  - Pintasan 1-ketuk **Google Hum-to-Search** (`com.google.android.googlequicksearchbox.MUSIC_SEARCH`) untuk senandung melodi tanpa lirik.

### B. Now Playing, Lirik & Animasi 120Hz
- **Lirik (`MupaLyricsOverlay.kt` + `MupaLyricsRomanizer.kt` + `MupaLyricsTranslator.kt`):**
  - Anti-clipping kanan (tanpa `.clip()` sebelum `graphicsLayer`, headroom `30dp`), word-synced glow, cascade baris halus.
  - **Terjemahan Bahasa Indonesia (gratis 0 API key)** via tombol ikon `Translate` di header atas layar lirik + switch lembut di sheet *Sumber Lirik (`⋮`)* bersama **Romaji (Jepang / Korea)** offline.
  - **Titik 3 Interlude** presisi (hanya muncul pada intro `≥ 6 dtk`, word-synced gap `≥ 5,5 dtk`, marker instrumental `≥ 4 dtk`, atau solo line-synced `≥ 13 dtk`; diam saat pause).
  - **True 120Hz Refresh-Rate Voter** (`MupaHighRefreshVote.kt`) untuk Android 15/16.
- **Micro-Animations (`MupaKineticMicroAnimations.kt`):**
  - `MupaKineticFavoriteButton` & `MupaKineticSavePillButton` (aman dari spam fast-click, 0 partikel macet).
  - `mupaPress3D` (tilt 3D halus pada banner Wrapped & tile statistik) + `MupaOdometerText` (angka bergulir ramah TalkBack/test lewat `clearAndSetSemantics`).

### C. Audio DSP & Playback Pro Pack
- **Transport Play/Pause Volume Fades** (~150ms halus) di `MupaPlayerViewModel.kt`.
- **Equalizer & Audio Pro (`MupaEqualizerOverlay.kt`):**
  - 5-Band EQ + **Sub-Bass Punch 45 Hz** + **Volume Boost 200%** (soft-limiter) + **Pitch-Locked Speed `0.50×–2.00×`**.
  - **Per-Device Audio Profile** (auto-switch Speaker HP / TWS Bluetooth / Kabel) + toggle **"Khusus Lagu Ini"** (`MupaSongTuningStore.kt`).
  - **AutoEQ 9.000+ Headphone/TWS** (`AutoEqRepository.kt`, cache 7 hari, evaluasi biquad otomatis ke 5-Band + Sub-Bass).
  - **Stats for Nerds + Active Bluetooth Codec** (`BluetoothCodecInspector.kt` + `AnalyticsListener` di `MupaPlaybackService.kt`).
- **Sleep Timer Pro (`MupaSleepTimerProSheet.kt`):** Preset menit, `-1m/+1m` live, Jeda/Lanjut, mode *Akhir Lagu Ini*, dan fade-out 8 detik.

### D. Pustaka, Playlist, Lokal & Widget
- **Pustaka (`LibraryScreen.kt`):**
  - Header bersih (`Box(38.dp)` sejajar switch Awan/Ponsel), Save Album/EP/Public Playlist, Pin hingga 4 item, Playlist Pro Editor (rename, custom cover galeri, geser urutan lagu).
  - **Live Search** di sheet *Tambah Lagu ke Playlist* (global 4 provider Streaming + filter instan Lokal).
  - **Impor Playlist dari Link Publik** (`PublicPlaylistLinkImporter.kt`, diakses lewat tombol `+` → *Impor dari Link Publik*): mendukung Spotify (+ short link), YouTube/YTM langsung via `InnerTubeProvider.getPublicPlaylistTracks`, Apple Music (`serialized-server-data`), Deezer, dan SoundCloud.
  - **Mode Lokal:** 4-tier HD local album art (`1200px`/raw passthrough FLAC/ID3v2/M4A/MediaStore), hapus folder + auto-reset.
- **Widget Layar Utama (`MupaMusicWidgets.kt`, `widget_mupa_2x2/4x1/4x2.xml`):**
  - Full `match_parent` + `@android:id/background` + `clipToOutline="true"`, **frosted blurred artwork backdrop** (`120×120` 2-pass blur), **live synced lyrics** (`ViewFlipper` anti-flicker), progress bar `3dp` di `4×2`, 5 tombol di pill `4×1`, responsive height collapse di `2×2`, pause otomatis saat layar mati.
- **Mupa Wrapped & Taste Profile:** On-Device Taste Profile Engine, beat "DNA SELERA" di Wrapped, backup/restore JSON termasuk statistik dengar.

---

## 5. Ide Backlog untuk v3.9+ (Hasil Audit Mochy v10.0.0)

Jika user ingin lanjut ke **v3.9.0**, beberapa kandidat Pure-Kotlin paling bernilai dari `Mochy-Music-main (1)`:
1. **Player Style Studio (Hold-to-Shrink):** Tambah gaya Now Playing (mis. Bedside OLED StandBy, Poster, Turntable, iPod Classic).
2. **Android 16 HyperOS Island Lyrics:** Live Update lirik aktif langsung di kapsul status bar / HyperOS Island.
3. **Automatic Audio-Based Lyrics Offset Sync (`LyricsAutoSync`):** Analisis PCM otomatis menghitung `offsetMs` lirik yang meleset.
4. **Floating Lyrics Pill Overlay:** Lirik melayang saat buka aplikasi lain.
5. **ListenBrainz / Libre.fm Scrobbling** (gratis tanpa API key) atau **Monochrome Lossless FLAC** (opsional dengan warning server komunitas).
6. **Clean-up Opsional:** Tanyakan apakah folder `D:\MUPA\Mochy-Music-main (1)` masih ingin disimpan atau dihapus untuk hemat ruang disk.

---

## 6. Gaya Komunikasi & Preferensi User

- **Bahasa:** Bahasa Indonesia santai, akrab, to-the-point, dan ringkas (tidak kaku/bertele-tele).
- **Format:** Selalu sertakan link file yang bisa diklik (`[namafile.kt](file:///D:/MUPA/...)`).
- **Verifikasi:** User sangat suka perubahan langsung dipasang ke **Xiaomi 15T** via ADB dan APK-nya disalin ke `/sdcard/MUPA/Terbaru-*`. Bila ada bug visual, langsung ambil screenshot via ADB untuk melihat langsung kondisi di layar HP.
