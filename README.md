# Mupa

**Mupa** adalah pemutar musik modern *open-source* untuk **Android (100% Pure Kotlin + Jetpack Compose + Media3)** dan **iOS (SwiftUI + AVPlayer)** dengan fokus pada pengalaman visual Ultra Dynamic 120Hz, hemat baterai nyata, serta sistem pembaruan otomatis tanpa server 24/7.

[![Release](https://img.shields.io/github/v/release/altgantengleo/Mupa?include_prereleases&style=flat-square&color=FF5A3C)](https://github.com/altgantengleo/Mupa/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/altgantengleo/Mupa/android-ci.yml?branch=main&style=flat-square&label=Multi-Platform%20CI)](https://github.com/altgantengleo/Mupa/actions)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)

> [!WARNING]
> **Peringatan & Catatan Penting Sebelum Menggunakan Mupa:**
> - **Android (`.apk` di luar Play Store):** Pemasangan pertama kali maupun pembaruan langsung lewat *In-App Updater* memerlukan izin **"Pasang aplikasi tidak dikenal"** (*Install unknown apps*) di pengaturan Android. Selalu unduh hanya dari [GitHub Releases resmi](https://github.com/altgantengleo/Mupa/releases).
> - **iOS (`.ipa` Unsigned / Sideload):** Build iOS dari GitHub Actions bersifat **unsigned** (tidak tersedia di Apple App Store) dan memerlukan **AltStore**, **SideStore**, **Sideloadly**, atau **TrollStore**. Pada sideload gratis tanpa akun Apple Developer, Push Notification iOS dibatasi oleh Apple sehingga pembaruan iOS dicek otomatis saat aplikasi dibuka.
> - **Fitur Eksperimental & Pihak Ketiga:** **LARP Mode** bersifat eksperimental (mengubah pitch/speed & menampilkan gelombang visual). Fitur **Spotify Connect / Impor** serta pencarian katalog streaming bergantung pada ketersediaan layanan pihak ketiga. Mupa adalah proyek independen berlisensi **GNU GPL-3.0** dan tidak berafiliasi dengan Spotify, YouTube, Google, maupun Apple.

---

## Fitur Utama (v2.5.0)

### Pemutaran & Audio
- **Media3 ExoPlayer (Android) & AVPlayer (iOS):** Pemutaran lokal/offline dan streaming dengan kontrol Lock Screen, HyperIsland / Control Center, dan pemulihan jaringan otomatis.
- **Super Crossfade:** Perpaduan equal-power mulus antar lagu dengan mode **Smooth** & **Club DJ** (bass-swap DSP, tempo-glide halus, dan auto-trim outro silence).
- **LARP Mode *(Eksperimental)*:** Preset real-time **Snowman Wave** (`0.92×` + gelombang hijau emerald), **Slowed + Warm**, **Nightcore**, dan **Warm Tape**.
- **Equalizer 5-Band & Lirik Sinkron:** Mendukung lirik word-synced / LRC (LrcLib, YouLyPlus, impor `.lrc`/`.ttml`/`.txt`) dengan penyesuaian offset.

### Antarmuka, Pustaka & Data
- **3 Tema Kurasi:** **Frosted**, **Liquid**, dan **Amber** + latar **Ultra Dynamic** & gaya Full Player **Mupa Aura / Full Bleed** (transisi cover tunggal tanpa kedip di 120Hz).
- **Widget Layar Utama Dinamis:** Widget Android `2×2`, `4×1`, dan `4×2` dengan latar gradien ambient dari sampul album + tombol pin 1-ketuk di Pengaturan.
- **Pencarian Multi-Wilayah (9 Negara) & Spotify Connect:** Impor playlist publik/akun (pilihan masuk Favorit atau Playlist terpisah) serta pemisahan **Artis Disukai** (maks 8) dan **Artis Diikuti** (tanpa batas).
- **Grafik Pemakaian Data & Hemat Kuota:** Pemantauan real-time (Hari Ini, Kemarin, 1 Minggu, 1 Bulan) dengan tumpukan Normal vs Hemat Kuota (biru) + estimasi kuota dihemat.
- **Cadangan & Pulihkan (Schema v2):** Ekspor/impor seluruh playlist, favorit, artis, tema, EQ, dan pengaturan dalam satu file JSON.

### Baterai & Auto-Update Zero-Server
- **Optimasi Baterai Nyata:** Adaptive `WakeMode` (`NETWORK` saat streaming, `LOCAL` saat offline, `NONE` saat jeda), auto-sleep standby crossfade deck, 0 wakeup ticker UI saat layar mati, dan penghapusan ping radio agresif.
- **Auto-Update Tanpa Server 24/7:** Menggunakan [`update.json`](update.json) via CDN gratis (`jsDelivr` + fallback `raw.githubusercontent.com` & GitHub Releases API), Bottom Sheet pembaruan otomatis saat buka app, kanal **Stabil / Beta**, serta pengingat notifikasi pintar maksimal 3× per rilis.

---

## Cara Unduh & Pasang

### Android (Android 8.0+ / API 26+)
1. Buka halaman [**GitHub Releases**](https://github.com/altgantengleo/Mupa/releases).
2. Unduh **`Mupa-arm64-v2.5.0.apk`** (disarankan untuk hampir semua HP Android modern 64-bit) atau **`Mupa-universal-v2.5.0.apk`**.
3. Pasang APK. Selanjutnya, Mupa dapat memperbarui dirinya sendiri langsung dari **Pengaturan → Tentang → Pembaruan GitHub** atau melalui popup saat rilis baru tersedia.

### iOS (iOS 16.0+ — Sideload)
1. **Lewat AltStore / SideStore (Disarankan):** Tambahkan sumber resmi berikut di tab *Sources*:
   ```text
   https://raw.githubusercontent.com/altgantengleo/Mupa/main/altstore-source.json
   ```
2. **Lewat Sideloadly / TrollStore:** Unduh **`Mupa-iOS-v2.5.0.ipa`** dari [GitHub Releases](https://github.com/altgantengleo/Mupa/releases) dan pasang ke iPhone.
3. **Preview UI iOS dari Windows/Linux:** Setiap build di tab [**Actions**](https://github.com/altgantengleo/Mupa/actions) menghasilkan artifact **`mupa-ios-screenshots-*`** berisi tangkapan layar asli dari iPhone Simulator.

---

## Build dari Source (100% Pure Kotlin, Tanpa Rust)

> [!NOTE]
> Mulai v2.4+, Mupa Android **tidak lagi membutuhkan toolchain Rust / `cargo-ndk`**. Cukup JDK 21 dan Android SDK.

### Android
```bash
# Jalankan seluruh unit test multi-modul
./gradlew :streaming:innertube:test :streaming:jiosaavn:test :streaming:aggregator:test :playback:testDebugUnitTest :engine:local:testDebugUnitTest :app:testDebugUnitTest

# Bangun APK Release (arm64-v8a & universal)
./gradlew :app:assembleRelease
```

### iOS (macOS / GitHub Actions `macos-latest`)
```bash
brew install xcodegen
cd iosApp
xcodegen generate
xcodebuild -project Mupa.xcodeproj -scheme Mupa -configuration Release -sdk iphoneos CODE_SIGNING_ALLOWED=NO build
```

---

## Struktur Modul
- `app/` — Aplikasi Android utama (Jetpack Compose, Hilt, Navigation, Updater, Widget, Spotify Connect)
- `core/model`, `core/domain`, `core/designsystem` — Model inti, kontrak domain, & sistem desain Ultra Dynamic
- `playback/` — `MupaPlaybackService`, `MupaCrossfadeEngine`, `MupaMixDspProcessor`, `MupaLarpConfig`, Equalizer 5-Band
- `streaming/` — Penyedia katalog & streaming (`api`, `innertube`, `jiosaavn`, `aggregator`)
- `engine/local/` — Pemindai & rekomendasi pustaka lokal murni Kotlin
- `iosApp/` — Proyek SwiftUI native iOS (`AVPlayer`, Lirik Sinkron, Auto-Update `update.json`, `XcodeGen`)

---

## Lisensi
Didistribusikan di bawah lisensi **GNU General Public License v3.0 (GPL-3.0)**. Lihat [LICENSE](LICENSE) dan [NOTICE](app/src/main/assets/NOTICE.txt) untuk rincian atribusi pustaka sumber terbuka.
