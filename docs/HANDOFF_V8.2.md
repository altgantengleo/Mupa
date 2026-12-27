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
| `archaeologist` | Phase 1 Selesai (`#6`) | `docs/NET_COMPARE.md` (338 baris, 0 edit `.kt`) |
| `metrics` | Phase 2A (Aktif) | `app/src/debug/.../MupaNetBenchReceiver.kt`, `app/.../performance/MupaNetworkDiagnosticsRunner.kt`, `scripts/net-bench/` |
| `resolver` | Phase 2A (Aktif) | `streaming/**`, `app/.../data/local/db/` (`MupaDatabase.kt` v1->v2, `VerifiedStreamIdEntity/Dao`, `RoomVerifiedStreamIdPersistence`) |
| `transport` | Phase 2A (Aktif) | `core/model/.../MupaNetworkAbConfig.kt`, `MupaHyperEngineConfig.kt`, `playback/.../MupaChunkedRangeDataSource.kt`, `MupaAdaptiveLoadControl.kt`, `MupaAudioCache.kt`, `MupaStreamPreloader.kt`, `MupaCronetEngineHolder.kt`, `app/.../performance/MupaDualNetworkEngine.kt`, `FlagshipHyperEngine.kt` |
| `recovery` | Phase 2A (Aktif) | `playback/.../MupaNetworkStateCoordinator.kt`, `MupaPlaybackRecoveryPolicy.kt`, `app/.../performance/NetworkConnectivityMonitor.kt` (Stage 2B: `MupaPlaybackService.kt`, `MupaApplication.kt`, `AppModule.kt`, `MupaPlayerViewModel.kt`, `SettingsEngineSection.kt`) |
| `chaos` | Phase 3 (Antre) | Test regresi & matriks chaos emulator (`**/src/test/**` saja) |

## 4. Log Progres
- **[2026-12-27 23:11] Orchestrator:** Verifikasi `MUPA_DIR` (`D:\MUPA`, `c29939f`, `8.1.1`) & `MOCHY_DIR` (`D:\MUPA\Refrensi\Mochy-Music`, `778bad36`, `10.4.0`), buat branch lokal `v8.2-net`, inisialisasi `docs/HANDOFF_V8.2.md`, meluncurkan Phase 1 (`archaeologist` + `metrics` + `monitor`).
- **[2026-12-27 23:17] Archaeologist (`#6`):** Selesai menulis `docs/NET_COMPARE.md` (338 baris). Semua 7 temuan awal terkonfirmasi + 6 temuan kritis baru (double reconnect race di ViewModel, `onCleared()` menghapus bridge 403/rotate, `onWindowHidden` membuang pool saat playback aktif, 429 `Retry-After` diabaikan 350ms, toggle mati `overdriveNetworkLock`, string stale `SettingsEngineSection`).
- **[2026-12-27 23:28] Metrics (`#8`):** Baseline `--offline` 100% lolos (60/60 unit test di 4 modul dalam 14,8 dtk; `:app:assembleDebug --offline` PASS). Emulator `Medium_Phone_API_36.0` siap headless (`-s emulator-5554`, Cronet 140 aktif). Baseline live `c29939f`: Wi-Fi normal resolve p50=149ms/p95=657ms, TTFA p50=688ms/p95=1717ms; **Slow Cellular UMTS + 120:250ms delay: 0/3 pencarian berhasil pasca handover Wi-Fi→Seluler**. Mochy `10.4.0` tidak bisa dibuild offline (cache Gradle lokal kurang 4 artefak) -> referensi baca saja.
- **[2026-12-27 23:30] Orchestrator:** Meluncurkan Phase 2 Stage 2A secara paralel dengan kepemilikan file 100% terpisah (`resolver`, `transport`, `recovery`, `metrics`).
