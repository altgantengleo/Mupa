# Mupa by KOVA — Handoff Dokumentasi (v4.0.0)

> **Usang:** dokumen ini ditulis untuk v4.0.0. Untuk keadaan sekarang lihat [CHANGELOG.md](../CHANGELOG.md) dan [CONTRIBUTING.md](../CONTRIBUTING.md).

Dokumen serah terima lengkap untuk melanjutkan pengembangan **Mupa by KOVA** di sesi baru tanpa kehilangan konteks, arsitektur, aturan kerja, pola arsip APK di HP, maupun gaya komunikasi dengan pemilik proyek.

---

## 1. Status Repositori & Versi Terkini

- **Lokasi Proyek:** `D:\MUPA`
- **Branch:** `main` (remote: `https://github.com/altgantengleo/Mupa.git`)
- **Versi Terkini:** **Mupa v4.0.0** (`versionCode = 35`) — commit fitur `4667e68` (semua commit bersifat **lokal**, BELUM di-push ke GitHub)
- **Riwayat Commit Sesi Ini (Lokal):**
  - `4667e68` — `v4.0.0`: upgrade arsitektur streaming/jaringan, search lirik anti-override, unified canonical dedup, parallel Piped race
  - `f928366` — `fix(streaming)`: auto-purge cache v1 tercemar (`mupa_stream_v2_`), isolasi cache fallback, filter ketat Piped & JioSaavn
  - `133f157` — `v3.9.0`: auto-rescue `Skipping atom`, Landscape Split-Pane Player + Lirik Live, Romaji akurat `dt=rm`, filter Instrumental/`inst`, persist urutan Pustaka
  - `6fc4179` — `v3.9.0`: fitur terpisah Haptic Engine (Low/Mid/High), sinkronisasi Crossfade vs Super Crossfade, haptik menyeluruh
  - `4b69d46` — `v3.9.0`: Real-Time 1:1 Zero-Jitter White Portal di Liquid Glass Lens nav bawah
- **Working Tree:** Bersih (0 uncommitted changes)
- **Perangkat Uji Utama:** **Xiaomi 15T** terhubung via USB ADB
- **Folder Referensi di Disk (di-ignore Git):** `D:\MUPA\Mochy-Music-main (1)\Mochy-Music-main` (Mochy Music `v10.0.0 build#1316`) — bahan riset Pure Kotlin saja, **JANGAN pernah di-commit**.

---

## 2. Aturan Wajib & Guardrails (JANGAN DILANGGAR)

1. **DILARANG KERAS `git push` ke GitHub** kecuali user meminta secara eksplisit. Semua commit bersifat **lokal saja** di branch `main`.
2. **JANGAN PERNAH commit:** `admin/`, `local.properties`, `*.apk`, `Mochy/`, `Mochy-Music-main*/`.
3. **100% Pure Kotlin Android:** 0% Rust, 0% NDK/C++ bloat, 0% LeakCanary, jaga ukuran APK ramping (~4,2 MB arm64).
4. **Plan Dulu untuk Fitur Besar / Multi-Pilar / Rilis Baru:**
   - WAJIB buat artifact `mupa_v<versi>_plan.md` (`RequestFeedback: true`, `UserFacing: true`) dan **JANGAN coding sebelum user approve**.
   - Setelah membuat artifact, jangan ulangi seluruh isinya di chat — arahkan ke link artifact & highlight keputusan pentingnya saja.
   - Untuk bugfix cepat / tweak UI kecil: langsung baca kode aslinya (jangan menebak nama field/method), perbaiki, test, build, deploy ke HP, dan commit lokal.
5. **Motion & Visual Anti-Slop:**
   - Dilarang memakai spring overshoot (`dampingRatio < 1f`); gunakan easing critically-damped (`MupaMotion`).
   - Dilarang memakai `scale` dengan moving `TransformOrigin` pada teks/ikon lensa nav bawah (bikin teks geter/geser dan pusing — wajib 1:1 pixel-locked `scale = 1.0f`).
   - Material 3 `IconButton` memaksa lebar minimum `48dp` meski diberi `Modifier.size(38.dp)` — untuk tombol lingkaran ringkas di header padat, pakai `Box(Modifier.size(38.dp).clip(CircleShape)...clickable)`.
6. **Screenshot Real-Device & Debug UI:**
   - Kalau user lapor bug visual / minta cek layar HP, ambil screenshot via ADB ke **folder scratch percakapan** (JANGAN taruh file sementara di `D:\MUPA\`), hapus file sementara di `/sdcard/`, lalu buka pakai `read_file`.

---

## 3. Environment, Build, Test & Alur Arsip `/sdcard/MUPA/` (WAJIB PERSIS)

Shell di mesin ini adalah **Windows PowerShell 5.1** (pakai `;`, JANGAN `&&` atau syntax bash).

### JDK 21 Wajib
Default `java` sistem adalah 32-bit JRE 1.8 & Studio JBR adalah JDK 25 (ditolak Gradle 8.13). **SELALU** awali Gradle dengan:
```powershell
$env:JAVA_HOME = 'C:\Users\USER\.jdks\openjdk-21.0.2'; Set-Location D:\MUPA
```

### Perintah Verifikasi & Build Release
```powershell
# Full unit test (streaming + playback + app)
$env:JAVA_HOME = 'C:\Users\USER\.jdks\openjdk-21.0.2'; Set-Location D:\MUPA; .\gradlew.bat :streaming:jiosaavn:test :streaming:aggregator:test :playback:testDebugUnitTest :app:testDebugUnitTest; git -C D:\MUPA checkout -- docs/screens/

# Build Release APK (R8 minified & signed)
$env:JAVA_HOME = 'C:\Users\USER\.jdks\openjdk-21.0.2'; Set-Location D:\MUPA; .\gradlew.bat :app:assembleRelease
```
- **Catatan Kotlin Incremental Cache:** Bila `:app:compileReleaseKotlin` gagal dengan unresolved reference palsu setelah mengedit `:core:model` atau `:core:designsystem` padahal debug test lulus, jalankan `.\gradlew.bat :app:compileReleaseKotlin --rerun-tasks` lalu `.\gradlew.bat :app:assembleRelease`.
- **Catatan Test Snapshot:** Menjalankan `:app:testDebugUnitTest` mengubah timestamp `docs/screens/*.png` — selalu jalankan `git -C D:\MUPA checkout -- docs/screens/` sebelum commit.

### Struktur Resmi `/sdcard/MUPA/` & Alur Deploy Xiaomi 15T
`adb` berada di `$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe`.
**WAJIB ikuti struktur folder resmi ini** (JANGAN push file mentah ke root `/sdcard/MUPA/`):
- APK terbaru HP: `/sdcard/MUPA/Terbaru-HP-ARM64/Mupa-arm64-v<X.Y.Z>.apk`
- APK terbaru Universal: `/sdcard/MUPA/Terbaru-Laptop-Universal/Mupa-universal-v<X.Y.Z>.apk`
- Arsip versi sebelumnya: `/sdcard/MUPA/Arsip-Versi-Lama/Mupa-arm64-v<LAMA>.apk` & `Mupa-universal-v<LAMA>.apk`

```powershell
$ver = "4.0.0"      # ganti dengan versi baru
$prev = "3.9.0"     # versi sebelumnya untuk dipindah ke Arsip-Versi-Lama
$outDir = "D:\MUPA\app\build\outputs\apk\release"
Copy-Item "$outDir\app-arm64-v8a-release.apk" "D:\MUPA\Mupa-arm64-v$ver.apk" -Force
Copy-Item "$outDir\app-universal-release.apk" "D:\MUPA\Mupa-universal-v$ver.apk" -Force

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb install -r "D:\MUPA\Mupa-arm64-v$ver.apk"
& $adb shell "mkdir -p /sdcard/MUPA/Terbaru-HP-ARM64 /sdcard/MUPA/Terbaru-Laptop-Universal /sdcard/MUPA/Arsip-Versi-Lama; mv /sdcard/MUPA/Terbaru-HP-ARM64/Mupa-arm64-v$prev.apk /sdcard/MUPA/Arsip-Versi-Lama/ 2>/dev/null || true; mv /sdcard/MUPA/Terbaru-Laptop-Universal/Mupa-universal-v$prev.apk /sdcard/MUPA/Arsip-Versi-Lama/ 2>/dev/null || true"
& $adb push "D:\MUPA\Mupa-arm64-v$ver.apk" "/sdcard/MUPA/Terbaru-HP-ARM64/Mupa-arm64-v$ver.apk"
& $adb push "D:\MUPA\Mupa-universal-v$ver.apk" "/sdcard/MUPA/Terbaru-Laptop-Universal/Mupa-universal-v$ver.apk"
& $adb shell "content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1 || true"
```
- **Catatan HyperOS:** Jika `adb devices` kosong padahal HP terbaca sebagai `WPD Xiaomi 15T` (`PID_FF40`), minta user toggle OFF → ON **Debugging USB** agar berubah ke `PID_FF48` (MTP + ADB). Ingatkan juga soal Pembersih/Cleaner Xiaomi (*Paket Instalasi*) yang bisa menghapus file `.apk` di storage internal jika tidak dikecualikan.

---

## 4. Arsitektur & Fitur Utama yang Sudah Hidup (hingga v4.0.0)

### A. Streaming Engine, Provider & Arsitektur Jaringan (v4.0.0)
- **Multi-Provider Streaming:** YouTube Music (`InnerTubeProvider`) + `PipedInvidiousStreamProvider` (Health-Ranked Parallel Race + cooldown 10 menit untuk instance mati, batas 3,8 dtk) + `JioSaavnProvider`.
- **Anti-Wrong-Song & Anti-Poisoned-Cache:**
  - Filter ketat judul (`>= 60–65%`), artis (`>= 45–55%`), durasi (`±18 dtk`), dan penolakan otomatis *cover / tribute / karaoke / instrumental / remix / live / acoustic / slowed* pada Piped & JioSaavn.
  - Kunci disk `SimpleCache` memakai prefix `mupa_stream_v2_` ([MupaAudioCache.kt](file:///D:/MUPA/playback/src/main/kotlin/com/xeno/mupa/playback/MupaAudioCache.kt)); hanya stream `innertube` yang disimpan permanen ke disk, hasil fallback memakai kunci sementara `mupa_tmp_*`.
  - **Stream Content-Type Integrity Interceptor** di [MupaPlaybackService.kt](file:///D:/MUPA/playback/src/main/kotlin/com/xeno/mupa/playback/MupaPlaybackService.kt): menolak body non-audio (`text/*`, `application/json`) sebelum sempat masuk `SimpleCache` (mencegah error `Skipping atom with length > 2147483647`), plus auto-rescue evict cache & re-resolve URL segar.
- **Jaringan & DNS Tangguh:**
  - Dedicated streaming `Dispatcher` (`16/8`, `readTimeout = 15s`, `keepAlive = 35s`) terisolasi dari Coil/Search.
  - **CDN DNS Bypass** di [FlagshipHyperEngine.kt](file:///D:/MUPA/app/src/main/kotlin/com/xeno/mupa/performance/FlagshipHyperEngine.kt): domain media dinamis (`*.googlevideo.com`, `*.saavncdn.com`, `*.dzcdn.net`, `*.scdn.co`) tidak di-cache DNS-nya + auto-clear DNS/socket/URL cache saat `onLinkPropertiesChanged` / pindah Wi-Fi ↔ 4G.
  - Adaptive hedge delay `2,0–2,8 dtk` di [MupaHyperEngineConfig.kt](file:///D:/MUPA/core/model/MupaHyperEngineConfig.kt) + smart circuit breaker di [ProviderRegistry.kt](file:///D:/MUPA/streaming/aggregator/src/main/kotlin/com/xeno/mupa/streaming/aggregator/ProviderRegistry.kt) (error `Unavailable` 1 lagu tidak memutus sirkuit).

### B. Search Engine, Dedup Kanonis & Lyric Search (v4.0.0)
- **Unified Canonical Deduplication ([QueueModels.kt](file:///D:/MUPA/core/model/QueueModels.kt)):**
  - `SmartQueueFilter.canonicalTrackKey(track, preserveOfficialVariants)` menyatukan lagu kembar lintas 4 katalog (Deezer, iTunes, YouTube Music, Audius) — normalisasi diakritik NFD, ekstrak artis utama (`"Lady Gaga"` vs `"Lady Gaga & Bruno Mars"` vs `"Coldplay - Topic"`), sambil tetap memisahkan varian musik resmi (`Slowed`, `Sped Up`, `Remix`, `Acoustic`, `Live`, `Inst.`).
- **Spotify-Grade Lyric Search Anti-Override ([MultiProviderCatalogAggregator.kt](file:///D:/MUPA/streaming/aggregator/src/main/kotlin/com/xeno/mupa/streaming/aggregator/MultiProviderCatalogAggregator.kt)):**
  - `preferLyricPinned` memakai skor relevansi teks murni (`textRelevanceScore`), tidak lagi ter-override oleh bonus popularitas Deezer (`+240`); hasil lirik dikunci di `#1` dan tidak pernah dibuang meski katalog lain selesai belakangan.
- **Built-in Song Recognition (`MupaSongRecognizer.kt` + `SearchScreen.kt`):** Tab Dengarkan Musik (Shazam v5 RFFT 0 API key), Tab Nyanyi/Lirik, & pintasan Google Hum-to-Search.

### C. UI, Navigasi, Haptic Engine, Landscape & Lirik (v3.9–v4.0)
- **Bottom Nav Real-Time 1:1 Zero-Jitter White Lens ([MupaFloatingBottomBar.kt](file:///D:/MUPA/app/src/main/kotlin/com/xeno/mupa/navigation/MupaFloatingBottomBar.kt)):**
  - Dual-Layer Clip-Portal di draw phase (`Path`/`Paint` reuse, 0 recomposition, 0% overhead saat idle), `scale = 1.0f` pixel-locked tanpa geter/geser, sub-pixel `translationX`, berlaku di semua gaya (`LIQUID_PLUS`, `CRYSTAL`, `SOLID`, `OLED`).
- **Haptic Engine Terpisah — Low / Mid / High ([MupaHapticEngine.kt](file:///D:/MUPA/core/designsystem/src/main/kotlin/com/xeno/mupa/core/designsystem/haptic/MupaHapticEngine.kt)):**
  - Menu terpisah **Pengaturan → Getaran & Haptik** (toggle ON/OFF + slider `Low / Mid / High` dengan live preview & tombol *Uji Rasa Getaran*), memakai `VibrationEffect.Composition` (API 30+ X-axis linear motor) + fallback `createOneShot`, tersimpan di DataStore & Backup JSON.
  - Tersambung merata ke Bottom Nav, Crossfade slider (tick per detik), Player Transport, Like/Save, EQ (`0 dB` & `1.0×` detent), Sleep Timer, ketuk baris Lirik, Antrean, Switch/Segmented Tabs, Home, Wrapped, & Onboarding.
- **Mode Landscape Split-Pane Now Playing ([MupaPlayerContainer.kt](file:///D:/MUPA/app/src/main/kotlin/com/xeno/mupa/ui/player/MupaPlayerContainer.kt)):**
  - Layout 2 kolom anti-overflow: kiri untuk Cover adaptif + Judul/Artis/Like + Seekbar + Transport + chip Antrean/EQ/Cinema; kanan langsung menampilkan **Lirik Sinkron Live** + kontrol Terjemahan ID, Romaji, & Sumber Lirik.
- **Lirik, Romaji Akurat & Filter Instrumental:**
  - **Romaji Opsi A (0 MB bloat APK):** [MupaLyricsRomanizer.kt](file:///D:/MUPA/app/src/main/kotlin/com/xeno/mupa/data/lyrics/MupaLyricsRomanizer.kt) instan offline lalu otomatis upgrade via Google Transliterate (`dt=rm`, 0 API key) untuk semua Kanji Jepang, liaison Hangul Korea, & Pinyin Mandarin + cache memori.
  - **Instrumental Guard:** [LyricsRepository.kt](file:///D:/MUPA/app/src/main/kotlin/com/xeno/mupa/data/lyrics/LyricsRepository.kt) otomatis mendeteksi `inst`, `inst.`, `(inst)`, `instrumental`, `off vocal`, `minus one`, `karaoke`, dll. (aman dari kata *"Instagram"* / *"Instant"*) dan tidak menarik lirik vokal.
  - Terjemahan ID gratis (`MupaLyricsTranslator.kt`), titik 3 interlude presisi, 120Hz voter.

### D. Audio DSP, Crossfade, Pustaka & Widget
- **Crossfade & Super Crossfade Sinkron:** Slider `0–12 dtk` (dengan haptic per detik) sinkron penuh dengan switch Super Crossfade (0 dtk otomatis mematikan Super Crossfade; menyalakan saat 0 dtk naik ke 5 dtk; aturan BPM `5–6 / 8–11 / 10–12 dtk` tetap aktif penuh).
- **Equalizer & Audio Pro (`MupaEqualizerOverlay.kt`):** 5-Band EQ + Sub-Bass 45 Hz + Volume Boost 200% + Pitch-Locked Speed `0.50×–2.00×` + Per-Device Audio Profile + AutoEQ 9.000+ headphone/TWS + Stats for Nerds + Bluetooth Codec Inspector + Sleep Timer Pro.
- **Pustaka (`LibraryScreen.kt`):** Pilihan **Urutkan (`LibrarySort`)** & filter favorit kini tersimpan permanen di `SharedPreferences` (`mupa_library_prefs`), Save Album/EP/Public Playlist, Pin hingga 4 item, Live Search tambah lagu ke playlist, Impor Playlist dari Link Publik (Spotify/YTM/Apple/Deezer/SoundCloud), 4-tier HD local album art.
- **Widget Layar Utama (`MupaMusicWidgets.kt`) & Mupa Wrapped:** Frosted blurred backdrop, live synced lyrics, taste profile engine, backup/restore JSON lengkap.

---

## 5. Kandidat Backlog untuk v4.1+

1. **Android 16 HyperOS Island Lyrics:** Live Update lirik aktif langsung di kapsul status bar / HyperOS Super Island (Xiaomi 15T).
2. **Player Style Studio (Hold-to-Shrink):** Tambah gaya Now Playing (Bedside OLED StandBy, Poster, Turntable, iPod Classic).
3. **Automatic Audio-Based Lyrics Offset Sync (`LyricsAutoSync`):** Analisis PCM otomatis menghitung `offsetMs` lirik yang meleset.
4. **Floating Lyrics Pill Overlay:** Lirik melayang saat membuka aplikasi lain.
5. **ListenBrainz / Libre.fm Scrobbling** atau **Monochrome Lossless FLAC** (opsional dengan warning server komunitas).
6. **Clean-up Opsional:** Tanyakan apakah `D:\MUPA\Mochy-Music-main (1)` masih ingin disimpan atau dihapus untuk hemat ruang disk.

---

## 6. Gaya Komunikasi & Preferensi User

- **Bahasa:** Bahasa Indonesia santai, akrab, ringkas, to-the-point (tidak kaku/bertele-tele).
- **Format:** Selalu sertakan link file yang bisa diklik (`[namafile.kt](file:///D:/MUPA/...)`).
- **Deploy & Verifikasi:** Setiap selesai build release, otomatis copy APK ke `D:\MUPA\`, install ke **Xiaomi 15T**, arsipkan versi lama ke `/sdcard/MUPA/Arsip-Versi-Lama/`, push versi baru ke `/sdcard/MUPA/Terbaru-HP-ARM64/` & `/sdcard/MUPA/Terbaru-Laptop-Universal/`, refresh MediaStore, lalu commit lokal (tanpa push).
