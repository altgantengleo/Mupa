# Mupa V8.2 — Network Only Handoff (`v8.2-net`)

## 1. Sumber Kode & Versi Terverifikasi di Disk (FULL LOKAL)
- **`MUPA_DIR`**: `D:\MUPA`
  - `applicationId`: `com.xeno.mupa`
  - `versionName`: `8.1.1` (`versionCode = 127`)
  - Base Git HEAD: `c29939f` (`main`)
  - Working Branch (lokal saja): `v8.2-net`
  - Signing Key lokal: `D:\MUPA\keystore.properties` + `C:\Users\USER\.mupa-signing\mupa-release-private.jks` tersedia (TIDAK diubah pada misi ini; **JANGAN rilis**).
- **`MOCHY_DIR` (baca saja)**: `D:\MUPA\Refrensi\Mochy-Music`
  - `namespace`: `com.mochyy.mochymusic` (`applicationId`: `com.mochy.mochymusic`)
  - `versionName`: `10.4.0 build#1326` (`versionCode = 86`)
  - Git HEAD: `778bad36` (2026-12-19; seluruh 7 file referensi Section 3 tersedia lengkap: `MusicService.kt`, `Preloader.kt`, `ProviderRace.kt`, `SourceModules.kt`, `ChunkedStreamDataSource.kt`, `StreamRangeReader.kt`, `NetworkConnectivityObserver.kt`).
  - *Catatan kandidat ditolak:* `D:\mochy\Mochy-Music-main` adalah snapshot lama (`-8.5.0 build#1306`, 2026-11-25) yang belum memiliki `Preloader.kt`, `ProviderRace.kt`, `ChunkedStreamDataSource.kt`, maupun `StreamRangeReader.kt`.
  - *Catatan perbedaan versi:* Prompt menyebut temuan awal dari Mochy `e46047b`; salinan lokal terbaru di disk adalah `778bad36` dan seluruh perbandingan diverifikasi langsung terhadap `778bad36`.
- **Aturan GitHub:** 100% lokal. Dilarang `clone`, `fetch`, `pull`, `push`, PR, GitHub Actions, release, atau akses repo web.

## 2. Lingkungan Build & Uji Lokal
- **OS / Shell:** Windows PowerShell 5.1 (pakai `;`, bukan `&&`; flag bertitik dibungkus tanda kutip ganda `"-P..."`).
- **JDK:** `JAVA_HOME=C:\Users\USER\.jdks\openjdk-21.0.2`
- **Gradle Low-RAM Flags (Wajib di Windows Commit Limit):**
  `--no-daemon --no-parallel --max-workers=1 "-Pandroid.r8.maxWorkers=1" "-Dorg.gradle.jvmargs=-Xmx1792m -XX:+UseSerialGC -XX:CICompilerCount=2 -XX:MaxMetaspaceSize=512m -XX:ReservedCodeCacheSize=160m"` (tambahkan `--offline` jika cache lengkap).
- **Android SDK & Emulator:** `C:\Users\USER\AppData\Local\Android\Sdk`
  - `adb`: `C:\Users\USER\AppData\Local\Android\Sdk\platform-tools\adb.exe`
  - `emulator`: `C:\Users\USER\AppData\Local\Android\Sdk\emulator\emulator.exe`
  - AVD tersedia: `Medium_Phone_API_36.0`
  - Perangkat fisik terhubung: tidak ada saat inisialisasi.

## 3. Pembagian Kepemilikan File (Satu File Satu Pemilik)
| Agen | Status | Kepemilikan |
|---|---|---|
| `coordinator` (Orchestrator) | Aktif | `docs/HANDOFF_V8.2.md`, gate, review, commit integrasi, Obsidian sync |
| `archaeologist` | Phase 3A Verifier | Read-only audit `git diff c29939f..42e02d1` vs `NET_COMPARE.md` & aturan prompt |
| `metrics` | Phase 3A (Aktif) | Build debug APK, jalankan Matriks A/B Section 7 (Cronet/DNS/DualNet/Chunking/Buffer 450-1000-1500) + tabel p50/p95 `yt`/`dz_`/`it_` |
| `resolver` | Phase 2 Selesai (`1b1cdde`) | Siap perbaikan bila Verifier/Chaos menemukan temuan |
| `transport` | Phase 2 Selesai (`d3aedde`, `81a68b4`) | Siap hapus lapisan A/B yang tidak terbukti membantu + toggle/string-nya |
| `recovery` | Phase 2 Selesai (`f8a13a5`, `42e02d1`) | Siap perbaikan bila Verifier/Chaos menemukan temuan |
| `chaos` | Phase 3A (Aktif) | Test regresi (`**/src/test/**`) + Matriks Chaos Emulator Section 8 |

## 4. Log Progres
- **[2026-12-27 23:11] Orchestrator:** Verifikasi `MUPA_DIR` (`D:\MUPA`, `c29939f`, `8.1.1`) & `MOCHY_DIR` (`D:\MUPA\Refrensi\Mochy-Music`, `778bad36`, `10.4.0`), buat branch lokal `v8.2-net`, inisialisasi `docs/HANDOFF_V8.2.md`, meluncurkan Phase 1 (`archaeologist` + `metrics` + `monitor`).
- **[2026-12-27 23:17] Archaeologist (`#6`):** Selesai menulis `docs/NET_COMPARE.md` (338 baris). Semua 7 temuan awal terkonfirmasi + 6 temuan kritis baru (double reconnect race di ViewModel, `onCleared()` menghapus bridge 403/rotate, `onWindowHidden` membuang pool saat playback aktif, 429 `Retry-After` diabaikan 350ms, toggle mati `overdriveNetworkLock`, string stale `SettingsEngineSection`).
- **[2026-12-27 23:28] Metrics (`#8`):** Baseline `--offline` 100% lolos (60/60 unit test di 4 modul dalam 14,8 dtk; `:app:assembleDebug --offline` PASS). Emulator `Medium_Phone_API_36.0` siap headless (`-s emulator-5554`, Cronet 140 aktif). Baseline live `c29939f`: Wi-Fi normal resolve p50=149ms/p95=657ms, TTFA p50=688ms/p95=1717ms; **Slow Cellular UMTS + 120:250ms delay: 0/3 pencarian berhasil pasca handover Wi-Fi→Seluler**. Mochy `10.4.0` tidak bisa dibuild offline (cache Gradle lokal kurang 4 artefak) -> referensi baca saja.
- **[2026-12-27 23:30] Orchestrator:** Meluncurkan Phase 2 Stage 2A secara paralel dengan kepemilikan file 100% terpisah (`resolver`, `transport`, `recovery`, `metrics`).
- **[2026-12-27 23:43] Stage 2A Selesai & 4 Commit Atomik (`ac990cb`, `1b1cdde`, `d3aedde`, `f8a13a5`):**
  - `resolver` (`#17`, `1b1cdde`): 45/45 test PASS (`:streaming:api/innertube/aggregator`).
  - `transport` (`#18`, `d3aedde`) + `recovery` (`#16`, `f8a13a5`): 77/77 test PASS (`:playback:testDebugUnitTest`).
  - `metrics` (`#13`, `f8a13a5`): `MupaNetBenchReceiver` debug-only + `run_ab_matrix.ps1` + parser terverifikasi.
- **[2026-12-27 23:45] Orchestrator:** Meluncurkan Stage 2B — `recovery` (wiring `MupaPlaybackService`, `MupaApplication`, `AppModule`, `MupaPlayerViewModel`) & `transport` (bersih-bersih toggle mati `overdriveNetworkLock` + string stale `SettingsEngineSection` & `MupaAppViewModel`).
- **[2026-12-27 23:55] Stage 2B Selesai & 2 Commit Atomik (`81a68b4`, `42e02d1`):** `:playback:testDebugUnitTest` (77/77), `:app:compileDebugKotlin`, dan `:app:compileDebugUnitTestKotlin` PASS 0 error; tinggal 1 `registerDefaultNetworkCallback` di seluruh repo.
- **[2026-12-27 23:58] Archaeologist Diff Audit (`#29`) & Perbaikan Cepat (`#34`–`#37`):** Audit menemukan 2 bug HIGH (`HANDOVER` belum me-resume `awaitingNetworkRecovery`; A/B runtime `M1_cronet_on` & `M3_dual_net_on` tidak aktif di service berjalan) & 2 bug MEDIUM (`onPlayerError` saat paused/suppressed & potensi leak `PendingResult`). Seluruh perbaikan + test Chaos deterministik di-commit atomik (`52fa597`, `f200e6d`).
- **[2026-12-28 00:19] Metrics A/B Matrix (`#45`):** 136/136 unit test PASS. A/B seluler lambat membuktikan: **HAPUS** Cronet (`M1`, `yt` 0/3), **HAPUS** Custom RAM DNS Cache (`M2`, p95 lebih lambat), **HAPUS** Dual-Network Boost (`M3`, tanpa keunggulan handover + tahan radio/403). **SIMPAN** 1 MB Chunking (`M4`, tanpa chunking p95 memburuk +1080 ms) & Buffer Adaptif `1000 ms` Wi-Fi / `1500 ms` Seluler (`M5`).
- **[2026-12-28 00:22] Phase 3B Cleanup (`77354b6`):** Hapus `MupaCronetEngineHolder.kt` + dependensi Cronet, `MupaDualNetworkEngine.kt` + toggle/string, custom RAM DNS cache (`SmartCachedIpv4Dns` → `MupaIpv4PreferredDns` stateless) + chip `dnsCacheHits`.
- **[2026-12-28 00:32] Chaos Matrix (`#55`):** 0 crash, 0 ANR, 0 retry loop; slow cell `2.48s`, high latency `2.80s`, handover saat resolve `2.00s`, rapid 20× skip `1.40s`, cut 2s/10s saat PAUSED tidak auto-resume. Skenario tak bisa disimulasikan emulator (packet loss, captive portal, DNS blackhole, expired URL, 30m screen-off) ditandai jujur `BELUM DIUJI` & tertutup unit test.
- **[2026-12-28 00:42] Final Gate & Live ADB Xiaomi 15T:** `:streaming:*` + `:playback` unit test PASS, `:app:lintVitalRelease` + `:app:assembleRelease --offline` **BUILD SUCCESSFUL** (`app-arm64-v8a-release.apk` **`4.942.268 B` / `4,71 MB`, `-47,3 KB`**; `app-universal-release.apk` **`5.040.204 B` / `4,81 MB`**). Terpasang live via `adb -s B6YP7XLZR44HAIV8 install -r` (**`PID 13198`**, **`CRASH_LINES=0`**). Tidak dirilis ke GitHub; signing key tidak diubah.
