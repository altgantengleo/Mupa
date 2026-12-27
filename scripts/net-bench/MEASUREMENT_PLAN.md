# Mupa V8.2 Network-Only Measurement Plan & A/B Harness

## 1. Track Benchmark Corpus (3 Categories)
Each benchmark sweep tests tracks across all 3 ID categories to expose direct-ID vs cross-provider search/matching costs:

| Category | Example `trackId` | Title | Artist | Duration | Why included |
|---|---|---|---|---|---|
| **YouTube Direct (`yt`)** | `gset79KMmt0` | Snowman | Sia | 165s | Direct 11-char videoId (0 search calls, baseline `MupaNetworkDiagnosticsRunner` probe) |
| **YouTube Direct (`yt`)** | `kTJczUoc26U` | STAY | The Kid LAROI, Justin Bieber | 141s | Popular global track, fast CDN edge check |
| **Deezer (`dz_`)** | `dz_114811546` | Hymn for the Weekend | Coldplay | 258s | High cover/remix collision risk (tests wrong-song gate & search latency) |
| **Deezer (`dz_`)** | `dz_yoasobi` / `dz_1063560152` | Yoru ni Kakeru | YOASOBI | 261s | Cross-script romanized-to-Kanji matching |
| **iTunes (`it_`)** | `it_1440857781` | Blinding Lights | The Weeknd | 200s | Standard iTunes catalog ID -> YT resolution |
| **iTunes (`it_`)** | `it_159260351` | Fix You | Coldplay | 295s | Longer track (>4.5 min, exercises multi-chunk Range reads & mid-stream stability) |

## 2. Core Metrics & Definitions
1. **Tap -> First Audio (TTFA, p50 / p95 ms)**:
   - `t_tap`: `SystemClock.elapsedRealtime()` when `playQueue()` / `MediaController.prepare()` is issued.
   - `t_resolve_ms`: `ProviderRegistry.resolve()` wall time (cached vs cold).
   - `t_first_byte_ms`: first CDN audio byte received by `MupaChunkedRangeDataSource` / `CacheDataSource`.
   - `t_first_audio_ms`: first transition to `Player.STATE_READY` while `playWhenReady == true` (and `isPlaying == true` / audio position advances > 0ms).
2. **Rebuffer Count & Duration**:
   - Count of `STATE_READY -> STATE_BUFFERING -> STATE_READY` transitions during a fixed 30s playback observation window after initial `FIRST_AUDIO`, plus `stallRescuesForCurrentTrack` from `MupaPlaybackService`.
3. **HTTP Request Count per Play**:
   - Total OkHttp + Cronet requests attributed to a play session, broken down into:
     - `api_search_reqs` (InnerTube `/search`, fallback searches)
     - `api_player_reqs` (InnerTube `/player`, `visitorData`, Piped/JioSaavn/Monochrome)
     - `cdn_range_reqs` (`googlevideo.com` Range chunks / unbounded GETs)
4. **Wrong-Song Count**:
   - Mismatch between requested `(title, artist, durationMs)` and resolved `videoDetails (videoTitle, videoAuthor, videoLengthSeconds)` or fallback track metadata (verified automatically via `InnerTubeProvider` strict/cross-script rules + duration tolerance).

## 3. Two-Layer Benchmark Strategy

### Layer A — Deterministic Local JVM Benchmark & Network Simulator (Phase 2)
Runs offline via Gradle JVM unit tests (`:streaming:innertube:test`, `:streaming:aggregator:test`, `:playback:testDebugUnitTest`) using local `MockWebServer` / deterministic fake transports:
- **Zero internet variance**: fixed injected DNS delay, RTT, throughput cap, HTTP 403 expiry, truncated chunks, IPv6 blackhole, QUIC stall.
- Measures exact resolution latency, HTTP request count per play, single-flight dedup, cache-hit ratio, wrong-song rate on adversarial fixtures, and chunked vs unchunked throughput under simulated throttle.

### Layer B — Real Emulator Network-Throttled Runs (`Medium_Phone_API_36.0`)
Always targets ONLY the emulator serial (`emulator-5554`), NEVER any attached physical device.
- **Profiles (>= 3 repetitions each, cold cache cleared between cold runs + warm-cache pass)**:
  - `normal`: `adb -s emulator-5554 emu network speed full` + `delay none`
  - `slow_cell`: `adb -s emulator-5554 emu network speed umts` (or `500:500` kbps) + `delay 120:250`
  - `chaos_handover`: mid-stream `svc wifi disable` -> wait 3s -> `svc wifi enable` (and `svc data` toggles)
- Captures `logcat` with `MupaNetBench`, `MupaPerf`, `MupaCronet`, and `ExoPlayerImpl` tags and summarizes via `parse_bench_log.ps1`.

## 4. A/B Matrix (Single-Variable Isolation)
| Variant ID | Variable Under Test | Levels |
|---|---|---|
| `M0` | Baseline (`c29939f`) | Current defaults (Cronet ON, SmartCachedIpv4Dns ON, DualNet SocketFactory+Interceptor ON, Chunk 1MB, StartBuffer 400-450ms) |
| `M1` | Transport (Cronet HTTP/3) | `ON` vs `OFF` (OkHttp HTTP/2 only) |
| `M2` | Custom DNS Cache | `SmartCachedIpv4Dns` vs `Dns.SYSTEM` |
| `M3` | Dual-Network SocketFactory & Failover Interceptor | `ON` vs `OFF` (default SocketFactory, no failover interceptor) |
| `M4` | `MupaChunkedRangeDataSource` | `OFF` (unbounded) vs `256KB` vs `512KB` vs `1024KB` |
| `M5` | ExoPlayer Start Buffer (`exoPlaybackBufferMs`) | `450ms` vs `1000ms` vs `1500ms` |
| `M6` | Combined V8.2 Candidate | Winning combination from M1-M5 + Resolver/Recovery improvements |

## 5. Alignment with `NET_COMPARE.md` (Phase 2 Target Invariants to Verify)
In addition to the 4 primary metrics (TTFA p50/p95, Rebuffer count, HTTP requests/play, Wrong-song count), Phase 2 A/B & regression runs will verify:
- **Persistent Verified ID Hit Rate:** `dz_` / `it_` cold-process restart resolves with **0 search calls** once persisted in Room `verified_stream_ids` (MupaDatabase v2).
- **Single Retry Ownership:** Confirm max retries per track <= 3 (`MAX_RETRY_PER_SONG = 3`), stall watchdog >= 12s (never fires before 8s readTimeout), and 0 duplicate `seekTo/prepare/play` from `MupaPlayerViewModel`.
- **Edge-Triggered `onCapabilitiesChanged`:** Confirm 0 spurious circuit-breaker resets or URL cache wipes on RSSI/bandwidth ticks.
- **429 `Retry-After` Respect:** Confirm 0 immediate 350ms retries on HTTP 429 in deterministic JVM benchmark.
- **Background App Switch:** Confirm `onWindowHidden` does NOT evict active playback sockets while audio is playing.

## 6. Proposed Phase 2 Debug-Only Instrumentation Points (Pending Coordinator Approval)
All telemetry uses a single structured logcat tag `MupaNetBench` (enabled ONLY in `BuildConfig.DEBUG`, zero overhead in release):
1. `MupaPlayerViewModel.playQueue` (owner: coordinator/recovery):
   `MupaNetBench EVENT=TAP_PLAY trackId=<id> cat=<yt|dz|it> tMs=<elapsedRealtime>`
2. `ProviderRegistry.resolve` (owner: resolver):
   `MupaNetBench EVENT=RESOLVE_DONE trackId=<id> provider=<p> cache=<bool> resolveMs=<ms> reqs=<n>`
3. `InnerTubeProvider` (owner: resolver):
   `MupaNetBench EVENT=RESOLVE_MATCH trackId=<id> videoId=<vid> searchReqs=<n> playerReqs=<n> durDeltaMs=<d> matchType=<direct|cache|strict|cross>`
4. OkHttp debug `EventListener` in `AppModule` / `MupaPlaybackService` (owner: transport):
   `MupaNetBench EVENT=HTTP_CALL role=<api|stream> host=<h> code=<c> dnsMs=<d> connMs=<c> ttfbMs=<t> bytes=<b>`
5. `MupaChunkedRangeDataSource` (owner: transport):
   `MupaNetBench EVENT=CHUNK_OPEN pos=<p> len=<l> chunkIdx=<i> fallback=<bool> refresh=<bool>`
6. `MupaPlaybackService.serviceRecoveryListener` & `stallWatchdogRunnable` (owner: recovery):
   `MupaNetBench EVENT=PLAYER_STATE trackId=<id> state=<READY|BUFFERING|ENDED|IDLE> playing=<bool> posMs=<p> bufMs=<b> tMs=<elapsedRealtime>`
   `MupaNetBench EVENT=STALL_RESCUE trackId=<id> attempt=<n> zeroBuf=<bool> transport=<label>`
7. Debug-only Intent/ADB benchmark hook in `MupaNetworkDiagnosticsRunner` / `MainActivity` (owner: metrics):
   Allows `adb -s emulator-5554 shell am broadcast -a com.xeno.mupa.DEBUG_NET_BENCH --es track_id ...` in debug builds to trigger repeatable headless playback/diagnostics runs and A/B toggles without fragile UI tapping.
