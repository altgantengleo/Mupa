# Mupa `v6.3.0` Plan — Living Glass & Hyper-Zero Engine

**Status:** Planned (menunggu eksekusi pasca `/compact`)  
**Target Platform:** Android 16 / HyperOS 3.0 (Xiaomi 15T 120 Hz) — 100% Pure Kotlin + AGSL, 0 `.so` native, APK arm64 `~4,1–4,3 MB`.

---

## Pilar 1 — Visual: "Living Audio-Reactive Glass"

1. **Zero-Alloc 3-Band PCM Telemetry (`MupaLiveAudioTelemetry` di `:playback`):**
   - Menangkap energi **Sub-Bass (20–160 Hz)**, **Vokal/Mid (160–2.400 Hz)**, **Treble/Air (2.4–12 kHz)**, & **Beat Transient** langsung dari buffer PCM `MupaMixDspProcessor`.
   - 0 byte alokasi GC per buffer, lock-free (`@Volatile` / `AtomicLong`), tanpa izin `RECORD_AUDIO`, berjalan di Streaming, Offline, & Bluetooth TWS, otomatis `0f` saat jeda/layar mati.
2. **Audio-Reactive AGSL Mesh Aura v3 (`UltraDynamicBackground`):**
   - Shader kabut warna 4× downscale bernapas & bergeser organik mengikuti bass & vokal asli lagu (kalem & elegan), ditambah *blue-noise film grain* halus anti-banding 10-bit AMOLED.
3. **Living Optical Liquid Glass v3 (`MupaLiquidGlassEngine`, Mini Player & Bottom Bar):**
   - **Velocity-Reactive Specular Rim:** Sudut pantulan tepi kaca merespons arah & kecepatan geser jari secara real-time.
   - **Audio-Breathing Accent Rim:** Garis tepi spekular Mini Player berpendar halus mengikuti ritme lagu saat aktif.
4. **Living Seekbar 120 Hz + Vinyl & Lyrics Synergy:**
   - **Organic Wave Seekbar:** Saat digeser, garis progress Full Player berubah menjadi gelombang mikro 120 Hz yang bereaksi terhadap energi lagu, lalu kembali menjadi garis presisi saat dilepas.
   - **Vinyl & Karaoke Sync:** Pendar ujung jarum (*stylus contact glow*) & kilau alur Vinyl merespons transien beat; baris karaoke aktif di `MupaLyricsOverlay` mendapat *vocal bloom* halus sesuai `midEnergy` tanpa layout reflow.

---

## Pilar 2 — Optimalisasi: "Hyper-Zero 120 Hz Engine"

1. **Modularisasi Total `MupaPlayerContainer.kt` (`2.500+` baris → 4 file):**
   - Pecah menjadi `MupaPlayerOverlayHost`, `MupaMorphingCoverDeck`, `MupaFullCoverGestures`, & `MupaStyleSelectorHost`.
   - Menutup permanen risiko R8 `VerifyError`, mempercepat build inkremental, dan membuat skop Compose 100% *skippable*.
2. **0 Rekomposisi/Detik Saat Memutar Lagu (100% Draw-Phase):**
   - Pindahkan seluruh pembacaan progress seekbar, animasi beat, dan timer ke *draw-phase* (`drawBehind` / `graphicsLayer`) agar pohon Compose Full Player & Mini Player 0 rekomposisi/detik saat memutar lagu.
3. **Cold Start Sub-450 ms + ART Baseline Profile v6.3:**
   - **Post-Frame-1 Lazy Staging (`MupaApplication`):** Tunda inisialisasi non-kritis (Cronet prewarm, cek sesi Spotify, backfill Brain, sync Widget) ke pasca frame pertama.
   - **Update `app/src/main/baseline-prof.txt`:** Tambah *hot path* Vinyl 2.0, `MupaLiquidGlassEngine`, `MupaChunkedRangeDataSource`, & `MupaMixDspProcessor` agar langsung AOT-compiled.
4. **Smart GPU Frame-Pacing & VRAM Diet (`RGB_565` + `MupaThermalGovernor` v2):**
   - **Adaptive Shader FPS:** `45–60 fps` saat transien beat kuat, `24–30 fps` saat tenang, `15 fps` saat baterai `< 20%`, & `0 fps` (freeze cache) saat jeda/panas (`THERMAL_STATUS_MODERATE`) → hemat GPU & baterai `35–45%`.
   - **VRAM −30% (`RGB_565`):** Konversi bitmap opaque (`ambientBleedBitmap`, mozaik Daily Mix, latar widget) ke `RGB_565` (separuh memori `ARGB_8888`).

---

## Target Terukur `v6.3.0` (Uji Live ADB Xiaomi 15T)

| Metrik | Baseline `v6.2.0` (`vc=97`) | Target `v6.3.0` |
| :--- | :--- | :--- |
| **Cold Start** | `~769 ms` | **`<= 450 ms`** |
| **Rekomposisi Saat Play** | `~2–4×/dtk` | **`0×/dtk`** (100% draw-phase) |
| **Frame Time 120 Hz (`p99`)** | `~16–34 ms` | **`<= 10–12 ms` (`0%` jank)** |
| **VRAM `GL mtrack`** | `~95 MB` | **`<= 68 MB` (`-30%`)** |
| **Audio-Reactive Latency** | Belum ada | **`< 12 ms` (0 B/frame GC)** |

---

## Urutan Eksekusi (3 Milestone)

1. **Milestone 1 — Fondasi Optimalisasi:** Pecah `MupaPlayerContainer.kt` (4 file) + 0 rekomposisi/dtk draw-phase + Post-Frame-1 Cold Start Diet + `RGB_565` VRAM Diet + Baseline Profile v6.3.
2. **Milestone 2 — Audio-Reactive Core:** `MupaLiveAudioTelemetry` 3-band zero-alloc di `MupaMixDspProcessor` + AGSL Mesh Aura v3 audio-reactive + Adaptive Shader Frame-Pacing.
3. **Milestone 3 — Living Visuals Polish:** Living Liquid Glass v3 (*velocity-reactive specular*), Organic Wave Seekbar 120 Hz, Vinyl beat-glow, & Karaoke vocal-bloom.
