# Mupa

**Mupa by KOVA** adalah pemutar musik modern *open-source* untuk **Android (100% Pure Kotlin + Jetpack Compose + Native AGSL + Media3)** dengan fokus pada pengalaman visual **KovaGlass & Soft Glass** 120 Hz, animasi **Silky Liquid Spring**, mesin jaringan streaming bersih (*Single Retry Table* + handover Wi-Fi/5G/VPN instan), DSP Audio Lab Pro 32-bit Float + HRTF 3D murni Kotlin, ukuran APK ultra-ringan (**~4,82 MB** arm64, **0 custom `.so`**), serta pembaruan otomatis tanpa server 24/7.

[![Release](https://img.shields.io/github/v/release/altgantengleo/Mupa?style=flat-square&color=FF5A3C)](https://github.com/altgantengleo/Mupa/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/altgantengleo/Mupa/android-ci.yml?branch=main&style=flat-square&label=Android%20CI)](https://github.com/altgantengleo/Mupa/actions)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)

> [!WARNING]
> **Catatan Penting Sebelum Menggunakan Mupa:**
> - **Android (`.apk` di luar Play Store):** Pemasangan pertama kali maupun pembaruan lewat *In-App Updater* memerlukan izin **"Pasang aplikasi tidak dikenal"** (*Install unknown apps*). Selalu unduh hanya dari [GitHub Releases resmi](https://github.com/altgantengleo/Mupa/releases).
> - **Pihak Ketiga:** Fitur **Spotify Connect / Impor** serta katalog streaming bergantung pada ketersediaan layanan pihak ketiga. Mupa adalah proyek independen berlisensi **GNU GPL-3.0** dan tidak berafiliasi dengan Spotify, YouTube, Google, maupun Apple.

---

## Fitur Utama (v9.0.0)

### Audio Lab Hidup & Lebih Rapi (V8.8 → V9.0)
- **Audio Lab Hidup:** tiap suasana punya gambar yang bergerak sendiri.
- **Playlist Pintar:** terisi sendiri menurut kebiasaan dengar atau syarat buatanmu.
- **Urungkan:** lagu, playlist, dan koleksi yang terhapus bisa dikembalikan.
- **Tanpa lagu dobel:** lagu yang sama dari Spotify dan YouTube menjadi satu di Favorit dan playlist.

### Mix, Kenangan & Offline (V8.5 → V8.7)
- **Mix Kita:** dua HP saling memindai kode QR dan mendapat mix yang sama, tanpa akun dan tanpa server.
- **Daily Mix & Siap Jalan:** 28 lagu yang tetap sepanjang hari dan bisa diunduh sekaligus; saat internet hilang, musik lanjut memakai lagu di HP.
- **Kilas Balik & Jurnal Musik:** cerita per tahun yang bisa dibagikan sebagai video.
- **Android Auto:** mix, favorit, playlist, dan unduhan dari layar mobil.

### Visual 3-Tier Glass, Tema Default Liquid & Silky 120 Hz (V8.3)
- **KovaGlass (Signature) + Soft Glass (Dominan) + Frosted/Tonal:** Kaca AGSL optik real-time pada Bottom Nav loupe, Mini-Player, Switch Awan/Lokal, & kontrol Full Player; kaca satin *borderless* pada header Pustaka/Cari/Akun, Hero Beranda & Artis, Pengaturan, Menu `⋮`, & Wrapped; tema default **Liquid (`Default · Glass`)**.
- **Silky Liquid Spring 120 Hz & Zero-Blink:** 2-domain motion engine, kapsul chip meluncur cair tanpa kedip/fade hitam, Frame-0 artwork RAM cache, Hero scroll-collapse, Aurora persisten antar tab, auto-pin rak *Baru Diputar*, serta gestur geser kanan **Putar Berikutnya** (progressive 3-swipe icon-only) & tekan-tahan buka menu `⋮`.
- **Halaman Artis Flagship, Pustaka Hybrid & Akun Interaktif:** Metrik follower/subscriber/pendengar bulanan merata (`ID/EN/ZH`), Playlist Otomatis Offline eksklusif di tab **Unduhan**, statistik **Diputar / Favorit / Artis Diikuti** bisa diketuk, & Smart Queue FIFO + 6 fix Shuffle/Repeat.

### Mesin Jaringan & Streaming Tangguh (V8.2 → V8.3 Hardening)
- **Single Retry Table & Handover Instan:** Satu koordinator jaringan (`MupaNetworkStateCoordinator`) dengan *monotonic networkEpoch*, bebas *double-retry*, pemulihan mulus saat Wi-Fi ↔ 4G/5G, serta buffer adaptif berbasis waktu (`1000 ms` Wi-Fi / `1500 ms` Seluler).
- **Resolver Cerdas & Anti-Throttle:** InnerTube *full profile-pair walk* dengan demosi otomatis `403/BotCheck`, *HTTP Range chunking* 4 MB anti-throttle, preloader kooperatif, serta persistensi `VerifiedStreamId` di Room DB.
- **Kunci Tanda Tangan Rilis Privat:** Dimulai dari `v8.2.0`, rilis resmi ditandatangani kunci RSA-4096 privat dengan jembatan rotasi v3 (pengguna Android 9–16 dari `<= v8.1.1` bisa update langsung tanpa hilang data; Android 8.x disarankan ekspor cadangan lalu pasang ulang sekali).

### Visual & Crystal Glass (Native AGSL, Zero-Haze)
- **Crystal Glass v2.1 + Fine-Tuner:** Mesin *optical refraction* & *frosted glass* AGSL murni dengan *per-pixel glare-protection knee*, IGN dithering, 3 slider manual (**Frost**, **Tint**, **Proteksi Silau**) + tombol Reset, serta pil *optical loupe* tahan-geser pada floating bottom navigation bar.
- **Ultra Dynamic & OLED Mode:** Palet warna adaptif OKLab dengan *WCAG contrast guard* dan gaya pemutar penuh **Mupa Aura**, **Full Bleed**, & **Vinyl Turntable** (smart LTPO 60/120 Hz).
- **Trilingual Instan (0-Restart):** Ganti bahasa seketika antara **Bahasa Indonesia**, **English**, dan **简体中文** tanpa restart aplikasi.

### Audio Lab Pro & Pure Kotlin HRTF 3D
- **32-bit Float FX Chain (`0` custom `.so`):** Equalizer 5-Band RBJ, AutoEQ unik per-perangkat TWS (disambiguasi MAC), Freeverb+ (8 preset), BS2B Crossfeed, 8D Orbit, RMS Compressor, O(1) Lookahead Peak Limiter, TPDF 16-bit dither, & Penguat Volume perseptual anti-retak.
- **HRTF 3D Binaural (Pure Kotlin FFT):** Konvolusi Overlap-Save Radix-2 FFT + `FaceBsp` berbasis `mupa_hrtf_128.mhrir` (`98,6 KB`, IRCAM Listen) dengan *lazy loading* (0 ms cold start & 0 KB RAM saat nonaktif).
- **Super Crossfade & Speed/Pitch Studio:** Perpaduan equal-power mulus, preset *Slowed + Reverb* tersinkron lirik, & Timer Tidur Pro dengan fade-out halus.

### Lirik, Pustaka & Offline Pro
- **Lirik Apple-First & Reflow-Free Karaoke:** Prioritas Apple Music (`TTML` & `YouLyPlus`) + 8 provider bawaan & sumber lirik tambahan, layout tunggal bebas loncatan baris saat aktif/pause, serta fade-out glow halus.
- **Pustaka & Offline Pro:** Unduhan paralel dengan *self-healing artwork*, playlist otomatis **Favorit Offline** & **Unduhan Terbaru** (bisa ON/OFF), cadangan/pulihkan JSON lintas perangkat, dan *Mupa Wrapped*.
- **Auto-Update Zero-Server:** Menggunakan [`update.json`](update.json) via CDN + fallback GitHub Releases API langsung dari **Pengaturan → Tentang → Pembaruan GitHub**.

---

## Privasi
- **Bagikan Aktivitas ke KOVA (mati secara bawaan):** bila diaktifkan di **Pengaturan → Tentang**, selama aplikasi dibuka Mupa mengirim nama profil, foto profil kecil, lagu yang diputar, versi aplikasi, penanda perangkat pemilik, dan ID acak ke server pengembang, serta menerima pesan darinya. Selama mati, tidak ada data yang dikirim ke server tersebut.
- **Akun YouTube Music & Spotify:** sesi yang disimpan Mupa dienkripsi dengan Android Keystore. Memutuskan akun Spotify juga menghapus cookie login di WebView aplikasi.

---

## Cara Unduh & Pasang

### Android (Android 8.0+ / API 26+)
1. Buka halaman [**GitHub Releases**](https://github.com/altgantengleo/Mupa/releases).
2. Unduh **`Mupa-arm64-v9.0.0.apk`** (disarankan untuk hampir semua HP Android modern 64-bit) atau **`Mupa-universal-v9.0.0.apk`**.
3. Pasang APK. Selanjutnya, Mupa dapat memperbarui dirinya langsung dari **Pengaturan → Tentang → Pembaruan GitHub**.

---

## Build dari Source (100% Pure Kotlin Android)

Cukup **JDK 21** dan **Android SDK** (tanpa Rust / NDK / KMP):

```bash
# Jalankan seluruh unit test multi-modul
./gradlew :streaming:api:test :streaming:innertube:test :streaming:jiosaavn:test :streaming:aggregator:test :playback:testDebugUnitTest :engine:local:testDebugUnitTest :app:testDebugUnitTest

# Bangun APK Debug (tanpa perlu keystore rilis)
./gradlew :app:assembleDebug
```

Untuk build Release (`./gradlew :app:assembleRelease`), sediakan keystore privat melalui file lokal `keystore.properties` (diabaikan `.gitignore`) atau environment variables `MUPA_KEYSTORE_PATH`, `MUPA_KEYSTORE_PASSWORD`, `MUPA_KEY_ALIAS`, dan `MUPA_KEY_PASSWORD`.

Menu Last.fm hanya tampil bila aplikasi dibangun dengan kunci dari [last.fm/api/account/create](https://www.last.fm/api/account/create): isi `mupa.lastfm.key` dan `mupa.lastfm.secret` di `local.properties`, atau environment variables `MUPA_LASTFM_API_KEY` dan `MUPA_LASTFM_API_SECRET`.

---

## Struktur Modul
- `app/` — Aplikasi Android utama (Jetpack Compose, Hilt, Navigation, Updater, Widget, Spotify Connect)
- `core/model`, `core/domain`, `core/designsystem` — Model inti, kontrak domain, & mesin Crystal Glass / Ultra Dynamic AGSL
- `playback/` — `MupaPlaybackService`, `MupaCrossfadeEngine`, `MupaAudioFxChainProcessor`, Pure Kotlin HRTF 3D, Equalizer 5-Band
- `streaming/` — Penyedia katalog & streaming (`api`, `innertube`, `jiosaavn`, `aggregator`)
- `engine/local/` — Pemindai & rekomendasi pustaka lokal murni Kotlin

---

## Lisensi
Didistribusikan di bawah lisensi **GNU General Public License v3.0 (GPL-3.0)**. Lihat [LICENSE](LICENSE) dan [NOTICE](NOTICE) / [NOTICE.txt](app/src/main/assets/NOTICE.txt) untuk rincian atribusi pustaka dan dataset sumber terbuka.
