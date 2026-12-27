# Mupa V8.2 Network Architecture Audit & Target Design Spec (`NET_COMPARE.md`)

> **Scope:** Strictly network, stream resolution, transport, buffering, preloading, connectivity state, and error recovery.
> **Codebases Audited (100% Local, Read-Only):**
> - **Mupa:** `D:\MUPA` (`com.xeno.mupa`, `v8.1.1`, `vc=127`, HEAD `c29939f`, branch `v8.2-net`)
> - **Mochy-Music (Reference):** `D:\MUPA\Refrensi\Mochy-Music` (`com.mochyy.mochymusic`, `10.4.0 build#1326`, HEAD `778bad36`) — **GPL-3.0** (`D:\MUPA\Refrensi\Mochy-Music\LICENSE`)

---

## 0. License & Clean-Room Boundary (GPL-3.0 Notice)

`Mochy-Music` is licensed under **GNU General Public License v3.0** (`LICENSE:1-40`).
- **Rule for Phase 2 Workers (`resolver`, `transport`, `recovery`):** Do **NOT** copy-paste Mochy Kotlin source files or functions verbatim into Mupa unless Mupa is intentionally relicensed/distributed under GPL-3.0 with full copyright headers and source disclosure.
- All **ADOPT / ADAPT** decisions below refer to **architectural patterns, invariants, and tuning parameters** to be implemented clean-room in Mupa's own idioms. If any non-trivial code block is ever directly adapted from Mochy, GPL-3.0 copyleft + attribution (`Mochy-Music`, GPL-3.0) MUST be honored.

---

## 1. Verified Audit of Initial Findings & Major Surprises

Every initial hypothesis was verified against exact files and line numbers on disk:

| # | Hypothesis | Status | Exact Code Evidence on Disk | Key Surprise / Delta |
|---|---|---|---|---|
| 1 | Catalog tracks without `videoId` trigger search -> candidate × profile sequential walk -> NewPipe | **CONFIRMED (Worse than expected)** | `MultiProviderCatalogAggregator.kt:690,1368-1421,1667-1675`; `InnerTubeProvider.kt:655-835` | Can run up to **3 initial searches** (`searchSongsFast` -> `searchTracks` -> `searchSongsFast("... official audio")`) + **4 candidates × 6 profiles** (`VISIONOS`, `IPADOS`, `IOS`, `ANDROID_VR_1_43`, `ANDROID_VR`, `WEB_REMIX`, each possibly doing `visitor_id` POST + `/player` POST + `1 KB` probe) + **NewPipe blocking scrape** + **a 2nd `"audio"` search** + **3 more candidates × 6 profiles + NewPipe**. Meanwhile `ProviderRegistry.resolveWithRetry` (`ProviderRegistry.kt:369-382`) can retry the ENTIRE call a 2nd time! |
| 2 | `VerifiedStreamIdStore` is in-memory only | **CONFIRMED (+ 3x duplication)** | `StreamingContracts.kt:125-145` (`ConcurrentHashMap`, wipes ALL at `>2000` entries); `MupaDatabase.kt:197-213` (v1, no stream-ID table) | There are actually **3 separate in-memory maps** storing catalog->videoId mappings: `VerifiedStreamIdStore.map` (`StreamingContracts.kt:126`), `CrossProviderTrackMatcher.verifiedIdCache` (`CrossProviderTrackMatcher.kt:20`), and `InnerTubeProvider.crossMatchVideoIdCache` (`InnerTubeProvider.kt:57`). All 3 vanish on process death. |
| 3 | `resolveDataSpec` timeout is `withTimeout(16_000L)` | **CONFIRMED (+ non-cancellable NewPipe)** | `MupaPlaybackService.kt:1447-1455` (`withTimeout(16_000L)`); `MupaPlaybackService.kt:1052-1062` (hot 403 refresh uses `withTimeout(10_000L)`) | `OkHttpNewPipeDownloader.execute()` (`InnerTubeProvider.kt:1311-1334`) uses synchronous blocking `client.newCall(...).execute()` inside `runCatching` (`InnerTubeProvider.kt:883-907`). When `withTimeout(16_000L)` fires or user skips, the NewPipe thread is **NOT cancelled** and leaks until socket timeout. |
| 4 | Dual default network callbacks evicting pools & URL cache | **CONFIRMED (Actually 4 callbacks!)** | `MupaApplication.kt:164-215` (Default #1); `MupaPlaybackService.kt:750-810` (Default #2); `NetworkConnectivityMonitor.kt:58-102` (Default #3); `MupaDualNetworkEngine.kt:79-111` (`requestNetwork` #4) | On a single network switch/blip, **3 default callbacks fire simultaneously**, double-evicting `okHttpClient.connectionPool`, double-clearing `SmartCachedIpv4Dns`, double-clearing `providerRegistry.clearCachedStreams()`, double-calling `ProviderPrewarmer.prewarm()`, AND triggering **TWO competing `seekTo/prepare/play` resumes** (`MupaPlaybackService.kt:832` at 450ms AND `MupaPlayerViewModel.kt:623-633` at 500ms)! |
| 5 | `onCapabilitiesChanged` resets `serviceRetryAttempts` and circuit breakers | **CONFIRMED (Critical Storm Bug)** | `MupaPlaybackService.kt:771-786,830`; `MupaApplication.kt:201-213` | `MupaPlaybackService` checks only `hasInternet` (NOT `NET_CAPABILITY_VALIDATED`!) on EVERY `onCapabilitiesChanged` (fires on Wi-Fi RSSI/link-speed/LTE signal updates!), resetting `providerRegistry.resetCircuitBreakers()` and calling `notifyNetworkRestored()` which resets `serviceRetryAttempts = 0` and reschedules `pendingRecoveryRunnable`! `MupaApplication` also resets both circuit breakers on every validated capability tick. |
| 6 | Over-layered transport stack with overlapping retries | **CONFIRMED (Up to 8 nested retry layers)** | `AppModule.kt:121-135`; `MupaPlaybackService.kt:77-99,450-520,608-659,1007-1065`; `MupaChunkedRangeDataSource.kt:112-302`; `MupaDualNetworkEngine.kt:142-230`; `MupaCronetEngineHolder.kt:23-133`; `MupaPlayerViewModel.kt:328-408,608-634` | `streamingOkHttp` (`MupaPlaybackService.kt:1007`) clones `okHttpClient.newBuilder()`, **inheriting** `DualNetworkSocketFactory` + `FailoverInterceptor` while **replacing** `SmartCachedIpv4Dns` with uncached `ipv4PreferredDns`. Meanwhile `MupaAudioCache.warmAudioHead` (`MupaAudioCache.kt:91-123`) uses app `okHttpClient` + `HybridFactory` **without** `shouldBypassCronet` or `fallbackUpstreamFactory`! |
| 7 | Default start buffer 450 ms vs Mochy 1500 ms | **CONFIRMED (+ size cap bug)** | `MupaHyperEngineConfig.kt:290-325` (`exoPlaybackBufferMs`: 350–450 ms; `exoRebufferMs`: 2400–3000 ms); `MupaAdaptiveLoadControl.kt:21-48` vs Mochy `MusicService.kt:1867-1871` (`15_000 / 60_000 / 1_500 / 3_000`, `6 MB`, `prioritizeTimeOverSizeThresholds = true`) | Mupa's 350–450 ms start buffer triggers immediate underrun/rebuffer on cellular jitter, causing `stallWatchdog` false triggers. Also `MupaAdaptiveLoadControl` checks `allocatedBytes >= targetBytes` without prioritizing min time on high-bitrate FLAC streams. |

### Biggest Additional Surprises Found on Disk
1. **100% Dead Toggle (`overdriveNetworkLock`):** Defined in `MupaHyperEngineConfig.kt:123,134-135`, persisted in `FlagshipHyperEngine.kt:145,275-289`, `DataStorePreferencesRepository.kt:93`, `MupaModels.kt:213`, and shown in `SettingsEngineSection.kt:515-527` — **never read anywhere in `:playback` or `:app`**.
2. **Background Bridge Wipe Bug (`MupaPlayerViewModel.kt:423-424,2436-2437`):** `MupaApplication.onCreate()` sets `MupaMediaSessionBridge.onStreamForbidden` and `onRotateStreamProfile` for the whole process (`MupaApplication.kt:101-107`), then `MupaPlayerViewModel.init` overwrites them, and `MupaPlayerViewModel.onCleared()` sets BOTH to `null`! When the Activity is destroyed while background playback continues, 403 profile recovery silently breaks.
3. **Every App Switch Evicts TLS Pool (`MupaApplication.kt:308-343`):** `onWindowHidden()` fires 600ms after `MainActivity.onStop()` and calls `sharedOkHttpClient?.connectionPool?.evictAll()`, tearing down active keep-alive HTTP/2 connections to InnerTube/Deezer/iTunes every time the user switches to another app while listening.
4. **HTTP 429 `Retry-After` Completely Ignored:** `InnerTubeProvider.kt:960-964` parses `Retry-After` into `StreamingError.RateLimited(retryAfterSeconds)`, and `StreamingContracts.kt:26` marks `RateLimited` as `isRetryable = true` — then `ProviderRegistry.kt:378` blindly retries after **350 ms** (`baseRetryDelayMs * (1L shl attempt)`), hammering YouTube during rate limiting!
5. **Double Recovery Race on Reconnect:** Despite the comment `// Single Recovery Owner: MupaPlaybackService` (`MupaPlayerViewModel.kt:365`), `MupaPlayerViewModel.kt:610-634` still observes `networkConnectivityMonitor.isOnline`, calls `providerRegistry.invalidateCachedStream()`, sleeps 500ms, and fires `ctrl.seekTo(); ctrl.prepare(); ctrl.play()` right on top of `MupaPlaybackService.notifyNetworkRestored()` (450ms)!
6. **Stale/Wrong UI Copy in `SettingsEngineSection.kt`:** Displays `"HTTP/2 Ping 15s"` chip (`SettingsEngineSection.kt:357`) even though HTTP/2 ping was removed in v2.7 (`AppModule.kt:130`), and displays wrong prefetch counts, RAM percentages, buffer sizes, start times, and hedge delays across MupaEngine, Overdrive, and UNLI cards (see Section 5).

---

## 2. Side-by-Side Comparison: Mochy vs Mupa (All 7 Topics + Mupa Layers)

| # | Topic | Mupa (`v8.1.1`) | Mochy-Music (`10.4.0`) | Decision | Rationale |
|---|---|---|---|---|---|
| 1 | **DataSource Chain, URL Cache & `streamHttpClient`** | `ResolvingDataSource` -> `DefaultDataSource` -> `CacheDataSource` -> `MupaChunkedRangeDataSource` -> `HybridFactory(Cronet, OkHttp(streamingOkHttp))`. `streamingOkHttp` clones `okHttpClient.newBuilder()` (inheriting `DualNetworkSocketFactory` + `FailoverInterceptor`), swaps DNS to uncached `ipv4PreferredDns`, adds non-audio Content-Type interceptor. URL cache (`ThreadSafeStreamUrlCache`, 20m TTL / `expiresAt - 60s`, keyed by `trackId` or `flac:$trackId`) does **not** key by quality tier or network epoch. `resolveDataSpec` checks offline -> whole `SimpleCache` -> `withTimeout(16_000L) { providerRegistry.resolve() }`. | `ResolvingDataSource` -> `LocalBypassDataSource(DefaultDataSource, downloadCache -> playerCache -> DefaultDataSource -> ModuleLanRouter -> ChunkedStreamDataSource -> OkHttpDataSource(streamHttpClient))` (`MusicService.kt:4443-4460,4658-4829`). One shared `streamHttpClient` (`MusicService.kt:4429-4441`) with configurable IPv4/IPv6/Auto DNS. `songUrlCache` (`ConcurrentHashMap`, `MusicService.kt:962`) keys expiry AND `tierKey` (quality + metered + DataSaver), skips caching emergency fallback itag 18 (`4807-4812`), and carries `contentLength` via `DataSpec.customData` (`ResolvedLength`). | **ADAPT** | Adopt Mochy's **clean single-purpose `streamHttpClient`** (no inherited failover interceptor/dual socket factory), **tier-aware URL cache key** (`trackId|quality|lossless|networkEpoch`), **local-file bypass before CacheDataSource**, and **passing `contentLength` in `DataSpec.customData`** for streams lacking `clen`. Retain Mupa's non-audio Content-Type guard (prevents HTML/JSON poisoning `SimpleCache`). |
| 2 | **Error Recovery, Retries & Offline Wait** | **Split across 4 owners**: `MupaResilientLoadErrorPolicy` (3 retries, 350–1500ms, skips 401/403/404/410/416), `MupaPlaybackService.onPlayerError` (6 retries, 300–8500ms, evicts cache/pool, rotates profile), `MupaPlaybackService.stallWatchdogRunnable` (5 rescues/track), AND `MupaPlayerViewModel` (`onPlayerError` + `isOnline.collect` racing resume at 500ms). Does NOT skip to next offline song when offline; does NOT handle AudioRenderer errors; `serviceRetryAttempts` gets reset to 0 on every `onCapabilitiesChanged`! | **Single owner (`MusicService.onPlayerError`, `MusicService.kt:4077-4396`)**: `MAX_RETRY_PER_SONG = 3` (`974`), `MAX_RETRY_COUNT = 10` (`7062`) with exponential backoff `min(3000 * 2^retry, 30000)` (`2223`) while `waitingForNetworkConnection = true` (`461,2207-2233`). Distinct branches: (a) offline mode / no internet -> jump to next offline track on phone; (b) AudioRenderer error -> release mixer & retry without wiping cache (`4106,4276-4300`); (c) 416 -> retry at current pos first, then pos 0 (`4307-4323`); (d) 403 -> evict URL only & refresh (`4351-4375`); (e) network error -> `waitOnNetworkError()` + `connectivityObserver` triggers `triggerRetry()` (`1350`). | **ADAPT** | **Eliminate all duplicate recovery owners** (`MupaPlayerViewModel` must become pure UI observer, NEVER calling `seekTo/prepare/play` on reconnect). Adopt Mochy's error-class taxonomy (especially: **do not wipe audio cache on AudioRenderer/network blip**, **416 keep pos on retry #1 then 0 on #2**, **offline jump or clean pause-and-wait**, **bounded `MAX_RETRY_PER_SONG = 3`**). Keep Mupa's `MupaResilientLoadErrorPolicy` fail-fast on 4xx/ParserException so ExoPlayer doesn't stall before `onPlayerError`. |
| 3 | **Buffer & LoadControl Config** | `MupaAdaptiveLoadControl.kt:16-55` + `MupaHyperEngineConfig.kt:290-325`: dynamic live config, `minBuffer = 8–90s`, `maxBuffer = 18–300s`, **`playbackBuffer = 350–450 ms`** (default 450 ms!), `rebuffer = 2400–3000 ms` (2600 ms bg floor), `targetBytes = 3–48 MB`. Stops loading when `allocatedBytes >= targetBytes` even if `bufferedUs < minBufferUs`! | `DefaultLoadControl` (`MusicService.kt:1867-1871`): `minBuffer = 15_000 ms`, `maxBuffer = 60_000 ms`, **`playbackBuffer = 1_500 ms`**, `rebuffer = 3_000 ms`, `targetBufferBytes = 6 MB`, **`setPrioritizeTimeOverSizeThresholds(true)`**. | **ADAPT** | **Raise default start buffer** from 450 ms to **1,000–1,200 ms** on Wi-Fi and **1,500 ms** on cellular (eliminates start-of-track micro-stutter & false stall watchdog trips while staying snappy; cached/prewarmed tracks still start in <100 ms because 1500 ms of audio is already on disk!). Enforce **time-over-size priority** up to `minBufferMs` (like Mochy) so FLAC doesn't starve, and cap `maxBufferMs` to sane bounds (15s–60s default, 12s–25s DataSaver) to stop wasting cellular quota on skipped tracks. |
| 4 | **Preloader** | `MupaPlayerViewModel.preResolveNextTrack()` (`1137-1255`) + `MupaAudioCache.warmAudioHead()` (`91-123`). Waits only 450ms debounce + `1.2–1.8s` active buffer (15s in bg), then blasts **10–16 Coil artwork requests**, resolves 1–5 upcoming URLs, and calls `warmAudioHead` (256–640 KB) using **app `okHttpClient`** (wrong pool!) + `HybridFactory` without Cronet fallback/bypass. Does **not** yield while ExoPlayer is `isLoading`, ignores OS Data Saver & battery saver/low battery, and does **not** halve preload on cellular unless manual `autoDataSaverOnCellular` is on. | `Preloader.kt:61-443`: `StartDelayMs = 4_000L`, `awaitPlaying()`, checks OS `DataSaver.isActive`, `PowerManager.isPowerSaveMode`, Xiaomi `"POWER_SAVE_MODE_OPEN"`, and `LowBatteryPercent = 15%` (unless charging). On metered cellular: forces `1 song` and `half seconds`. **`waitForPlayer()`** (`379-383`) polls every 500ms and **yields mid-download** whenever `playbackState != STATE_READY || isLoading`! Reads via the **exact same `DataSource` & cache key** as ExoPlayer (`354-376`), computing byte target from `totalBytes / lengthSec`. | **ADAPT (Strongly)** | Mochy's cooperative preloader is dramatically cleaner and prevents active-track starvation. Adapt clean-room in Mupa: (1) move/coordinate preloader with `MupaPlaybackService` so it uses the **exact same `streamingDataSourceFactory` & cache key**, (2) wait `4s` + `STATE_READY && !isLoading`, (3) yield every `500ms` during chunk reads if active player is loading/buffering, (4) cap to `1` track (~128–192 KB) on cellular, (5) disable completely on Mupa Data Saver, OS Data Saver, Power Save Mode, or battery <= 15% (unplugged). |
| 5 | **Provider Race & Routing** | `ProviderRegistry.kt:99-384`: single-flight `inFlightResolutions`, `MonochromeLossless` first (if opt-in), then `InnerTube` (prio 10) hedged with `PipedInvidious` (prio 15) after `3400–4200 ms` ONLY when `!hasVerifiedDirectId`, then `JioSaavn` (prio 20). `maxRetryPerProvider = 1` with 350ms backoff (ignores 429 `Retry-After`). Inside `InnerTubeProvider`, candidates & 6 client profiles run **strictly sequentially** without an overall deadline! | `ProviderRace.kt:9-31` (`firstPlayable`) + `SourceModules.kt:252-298` (`walk`): launches providers in parallel within one `deadlineMs` (`ProviderWait.ms`), uses `select` with **`graceMs = 550ms`**: once a lower-ranked provider succeeds, higher-ranked providers get only 550ms grace to beat it; all slower lower-ranked jobs are immediately discarded and cancelled in `finally`. Every provider call is isolated in `resolveScope.async` and cancelled on exit. | **ADAPT** | Keep Mupa's **direct-ID fast path** (never waste requests racing Piped/JioSaavn when a verified YouTube ID exists) and **single-flight dedup**, PLUS adopt the **single-deadline + bounded parallel race with `graceMs`** pattern (`firstPlayable` concept, clean-room) for: (a) top-2 InnerTube client profiles when preferred profile is unknown/demoted, and (b) top-2 matched videoId candidates when resolving non-YT catalog tracks. Remove `ProviderRegistry`'s blind 350ms retry loop on `InnerTubeProvider` (which already walks profiles). |
| 6 | **Chunked Range DataSource** | `MupaChunkedRangeDataSource.kt:26-370`: 1 MB chunks for `*.googlevideo.com`, reads `clen` + `Content-Range`, throws `EOFException` after 3 short chunks (good!), **BUT** embeds 4 separate retry/recovery mechanisms inside DataSource: (a) Cronet->OkHttp fallback switch, (b) `Thread.sleep(150L)` + retry in `openNextChunk`, (c) catch+reopen+reread in `read()`, (d) **synchronous `runBlocking(10s)` hot 403/410 URL refresh** (up to 2x) inside `openNextChunk()`! | `ChunkedStreamDataSource.kt:12-78` + `StreamRangeReader.kt:11-80`: pure, minimal 1 MB chunk reader. Reads `clen` or `DataSpec.customData` (`ResolvedLength`), resumes **only** mid-chunk read drops (`SocketTimeoutException`, `EOFException`, `ProtocolException`, `SocketException`, never `InterruptedIOException` or HTTP errors) up to `MaxReadAttempts = 3`, throws `EOFException` on truncated stream so cache never seals short files. Zero URL resolution or `Thread.sleep` inside DataSource. | **ADAPT** | Keep Mupa's `Content-Range` fallback parsing + `EOFException` cache integrity guard. **Strip `onRefreshExpiredUrl` (`runBlocking(10s)`), `Thread.sleep(150L)`, and `openNextChunk` silent retries out of `MupaChunkedRangeDataSource`** — let `403/410` bubble cleanly (in 0 ms via `MupaResilientLoadErrorPolicy`) to the single Recovery owner! Keep at most Mochy-style **mid-chunk socket-EOF resume (max 2 attempts, no sleep)** only for genuine mid-body truncation on `*.googlevideo.com`, never on HTTP errors or thread interruption. |
| 7 | **Network Connectivity Observer** | **3 separate `registerDefaultNetworkCallback`s** (`MupaApplication`, `MupaPlaybackService`, `NetworkConnectivityMonitor`) + `MupaDualNetworkEngine.requestNetwork`. Different definitions of "online" (`MupaPlaybackService.isDeviceNetworkAvailable` omits `NET_CAPABILITY_VALIDATED` at line 676; `NetworkConnectivityMonitor` returns `isCellularWarm` as fallback!). `onCapabilitiesChanged` fires storms of breaker/retry resets. | **1 single `NetworkConnectivityObserver`** (`NetworkConnectivityObserver.kt:11-62`): single `registerDefaultNetworkCallback`, `Channel.CONFLATED` boolean flow, `isCurrentlyConnected()` requires BOTH `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED`. Does NOT evict URL cache or reset retry counts on `onCapabilitiesChanged`; only triggers `triggerRetry()` when `isConnected && waitingForNetworkConnection.value` (`MusicService.kt:1350`). | **ADAPT** | Replace Mupa's 3 fragmented default callbacks with **one single `NetworkStateCoordinator`** (see Section 4.1) exposing a typed state machine (`Online / Degraded / Offline / Recovering`) + monotonic `networkEpoch` (incremented ONLY on actual default `networkHandle` switch or Offline->Online recovery). Zero actions on no-op `onCapabilitiesChanged` ticks. |

### Mupa-Specific Layers (Not in Mochy — Explicit Decisions)

| Layer | File:Line | Current Behavior & Problems | Decision | Rationale |
|---|---|---|---|---|
| **Cronet HTTP/3 QUIC** (`MupaCronetEngineHolder`) | `MupaCronetEngineHolder.kt:23-133` | Uses GMS Cronet QUIC for streaming with 5m cooldown circuit breaker. Causes split transport behavior (Cronet on playback, OkHttp on API, broken Cronet without fallback in `warmAudioHead`), adds extra fallback retry layer in `MupaChunkedRangeDataSource`, and UDP 443 is frequently throttled/blackholed on Indonesian ISP/mobile NATs. | **ADAPT -> A/B GATE (Default OFF in V8.2 baseline, test vs OkHttp HTTP/2)** | Benchmark OkHttp HTTP/2 + 1 MB range chunks vs GMS Cronet QUIC on real Wi-Fi & 4G/5G. If Cronet doesn't measurably beat OkHttp HTTP/2 p95 TTFB/stall rate, **REMOVE** in V8.2 cleanup to eliminate an entire transport + circuit-breaker layer. |
| **Dual-Network Boost** (`MupaDualNetworkEngine`) | `MupaDualNetworkEngine.kt:28-230`; `AppModule.kt:123-124` | Always wired into `okHttpClient` (and inherited by `streamingOkHttp`!) even when toggle is OFF. When ON, holds cellular radio permanently warm (`requestNetwork`) AND adds **TWO overlapping failover retries** (`DualNetworkSocketFactory.connectWithFailover` + `createFailoverInterceptor`) + wipes entire URL cache on failover. | **REJECT from default OkHttp stack / A/B GATE (Remove if unhelpful)** | Even when OFF, it wraps every socket & every OkHttp call with interceptor overhead. When ON, it violates single-retry ownership (retries inside SocketFactory AND inside Interceptor AND inside OkHttp AND inside ExoPlayer) and triggers mid-stream IP-change 403s on `googlevideo.com` URLs! Gate behind explicit opt-in or remove cleanly if A/B shows OS handover + single recovery is faster and cleaner. |
| **SmartCachedIpv4Dns** | `FlagshipHyperEngine.kt:384-443`; `AppModule.kt:122` | Caches DNS for non-CDN hosts up to 90s (ignores real DNS TTL!), puts IPv4 before IPv6. Bypassed by `streamingOkHttp` (`MupaPlaybackService.kt:1009`) which defines a duplicate `ipv4PreferredDns` without cache. Requires manual `SmartCachedIpv4Dns.clearAll()` from 4 places! | **ADAPT -> SIMPLIFY (Remove custom RAM cache; keep stateless IPv4-first or System DNS)** | Android's `netd` already caches DNS respecting authoritative TTLs and auto-flushes per network interface. A custom 90s RAM DNS cache saves <1 ms on cached `netd` hits while risking stale IPs after VPN/handover. Keep a single tiny stateless `Ipv4PreferredDns` (or configurable `AUTO/IPv4/IPv6` like Mochy) with zero mutable state to flush. |
| **Stall Watchdog** (`stallWatchdogRunnable`) | `MupaPlaybackService.kt:393-520` | Polls every 1.5s; rescues after 4.5s fg / 6.5s bg / 5.5s freeze up to 5x/track; evicts DNS, pools, audioCache, URL cache, rotates profile, disables Cronet, calls `p.stop()/seekTo/prepare/play`. Overlaps with ExoPlayer read timeout (8s) + `MupaResilientLoadErrorPolicy` (3x) -> fires **BEFORE** ExoPlayer's own 8s read timeout finishes, killing in-flight requests! | **ADAPT (Raise threshold > readTimeout, single owner)** | A watchdog firing at **4.5s** while `readTimeout = 8s` guarantees double-interruption on slow cellular! Move watchdog into the unified Recovery coordinator with threshold `>= readTimeout + 4s` (e.g., **12s** buffering stall / **10s** ready freeze), max **2** rescues per track, counting against the track's single retry budget (max 3 total). |
| **ProviderPrewarmer** | `MultiProviderCatalogAggregator.kt:125-148` | Sends 4 `HEAD` requests (`youtube.com`, `music.youtube.com`, `api.deezer.com`, `itunes.apple.com`). Currently called **4 places** (double on cold start, double on reconnect!). | **ADAPT (Dedupe & gate)** | Call at most **once** on cold start (after first frame) and **never** when offline or Data Saver is active; remove duplicate call in `MupaAppViewModel.kt:154,180`. |
| **`onWindowHidden` Pool Eviction** | `MupaApplication.kt:308-343` | 600ms after Activity `onStop()`, evicts ALL idle sockets from `sharedOkHttpClient`. | **REJECT for active playback** | Keep `coilConnectionPool?.evictAll()` (UI images aren't needed in background), but **DO NOT evict `sharedOkHttpClient` while `MupaPlaybackService` is playing** — it forces fresh DNS+TCP+TLS handshakes on the next track transition in background! |

---

## 3. Complete Mupa Retry / Evict / Invalidate / Reset Trigger Map

Every trigger found across `D:\MUPA` (`:app`, `:playback`, `:streaming`, `:core`):

### 3.1 Retry Triggers (Currently 8 Overlapping Layers!)

| Layer | File & Lines | Trigger | Max Retries & Delay | Conflict / Overlap Risk |
|---|---|---|---|---|
| **L1. SocketFactory** | `MupaDualNetworkEngine.kt:190-202` | `IOException` on `connect()` when Dual-Net ON | 1x immediate on cellular socket | Retries **below** OkHttp; if cellular connect also fails, L2 & L3 still retry! |
| **L2. OkHttp Retry** | `AppModule.kt:131`, `MupaPlaybackService.kt:1015` | `retryOnConnectionFailure(true)` | OkHttp route retry (1–N routes) | Runs on BOTH `okHttpClient` and `streamingOkHttp` (disabled only on `probeFastClient` & `MonochromeLossless`). |
| **L3. OkHttp Interceptor** | `MupaDualNetworkEngine.kt:142-161` | Any `IOException` when Dual-Net ON & `!isOneShot` | 1x immediate on cellular + wipes ALL cached stream URLs | Runs **above** L1 & L2; invalidates URL cache mid-request while streaming! |
| **L4. ProviderRegistry** | `ProviderRegistry.kt:369-382`, `228-237` | `StreamingError.isRetryable` (`Network` or `RateLimited`) + hedging after 3.4–4.2s | `maxRetryPerProvider = 1` (350ms backoff); ignores `429 Retry-After` | Retries entire `InnerTubeProvider.resolveAudio()` (which already looped 6 profiles × 4 candidates + NewPipe!). |
| **L5. ChunkedDataSource** | `MupaChunkedRangeDataSource.kt:112-116,161-170,175-195,253-286` | `IOException` on `open`, `read`, `openNextChunk`; short chunks; HTTP 403/410 | 1x fallback switch (`Cronet->OkHttp`) + 1x retry after `Thread.sleep(150ms)` + 3x short chunk + 2x hot 403/410 `runBlocking(10s)` refresh | **Severe:** Runs `providerRegistry.resolve` synchronously inside `DataSource.openNextChunk()`, duplicating L7/L8 and blocking ExoPlayer loader thread for up to 20s! |
| **L6. ExoPlayer LoadErrorPolicy** | `MupaPlaybackService.kt:77-99` | Non-401/403/404/410/416, non-Parser/FNFE IO errors | 3x (`350ms, 700ms, 1050ms`, cap `1500ms`) | Multiplies with L1+L2+L3+L5! One transient read timeout can trigger L5 + 3×L6 before reaching `onPlayerError`. |
| **L7. Service Recovery + Watchdog** | `MupaPlaybackService.kt:452-520` (watchdog), `608-745` (`onPlayerError`) | Buffering stall >=4.5s fg / 6.5s bg / freeze >=5.5s; recoverable `PlaybackException` | Watchdog: 5x/track; `onPlayerError`: 6x (`300/800, 1600, 3200, 5500, 8500, 8500ms`) | **Severe:** Watchdog (4.5s) fires **before** 8s read timeout & L6 finish! `onCapabilitiesChanged` resets `serviceRetryAttempts = 0` (`784,830`), making L7 effectively **infinite**! |
| **L8. ViewModel Recovery** | `MupaPlayerViewModel.kt:328-408,608-634` | `onPlayerError` + `networkConnectivityMonitor.isOnline` `false->true` | Tracks `autoRetryCountForTrack` (up to 5, calls `invalidateVideoMatch` at >=3); reconnect fires `seekTo/prepare/play` after 500ms | **Severe Race:** Fires `seekTo/prepare/play` 50ms after `MupaPlaybackService.notifyNetworkRestored()` (450ms), causing double `prepare()` / MediaCodec flush race! |

### 3.2 Evict / Invalidate / Reset / Rotate Triggers Map

| File & Line | Trigger | Actions Fired | Overlap / Conflict Risk |
|---|---|---|---|
| `MupaApplication.kt:169-189` | Default CB #1 `onAvailable` (`switched \|\| wasOffline`) | `SmartCachedIpv4Dns.clearAll()`, `okHttpClient.pool.evictAll()`, `catalogAggregator.resetCircuitBreakers()`, `providerRegistry.resetCircuitBreakers()`, `if(switched) providerRegistry.clearCachedStreams()`, `ProviderPrewarmer.prewarm()` | Overlaps 100% with `MupaPlaybackService.kt:754-764` and `MupaAppViewModel.kt:180`! |
| `MupaApplication.kt:192-199` | Default CB #1 `onLost` | `SmartCachedIpv4Dns.clearAll()`, `MupaDualNetworkEngine.triggerTemporaryCellularFailover(6s)`, `okHttpClient.pool.evictAll()` | Overlaps 100% with `MupaPlaybackService.kt:766-769`; `triggerTemporaryCellularFailover` ALSO invokes `providerRegistry.clearCachedStreams()` (`MupaDualNetworkEngine.kt:135`)! |
| `MupaApplication.kt:201-213` | Default CB #1 `onCapabilitiesChanged` (`VALIDATED`) | `catalogAggregator.resetCircuitBreakers()`, `providerRegistry.resetCircuitBreakers()` | Fires repeatedly on RSSI/bandwidth ticks -> breaks circuit breaker protection permanently! |
| `MupaApplication.kt:270-275,337-342` | `onTrimMemory(RUNNING_CRITICAL)` & `onWindowHidden` (600ms after `Activity.onStop`) | `coilConnectionPool.evictAll()`, `sharedOkHttpClient.connectionPool.evictAll()` | Evicts `sharedOkHttpClient` on EVERY background switch while audio is playing! |
| `MupaPlaybackService.kt:468-490` | `stallWatchdogRunnable` rescue #1 (zero-buf) / #2+ (hard) | `recordCronetFailure()`, `invalidateCachedStream(id)`, `onRotateStreamProfile()`, hard: `onClearDnsCache()`, `streamingHttpClient.pool.evictAll()`, `okHttpClient.pool.evictAll()`, `audioCache.evictTrack(id)` | Fires mid-buffer at 4.5s; wipes partial valid cache & kills active connections for other requests (lyrics, catalog)! |
| `MupaPlaybackService.kt:632-647` | `onPlayerError` | 403/410/416: `onStreamForbidden()` (wipes `visitorCache` + demotes profile 3m); else: `recordCronetFailure()`, attempt>=1: `onRotateStreamProfile()`; `evictCacheBeforeResumeTrackIds.add`, `forceRefreshTrackIds.add`, `invalidateCachedStream(id)` | On attempt>=1 of a plain network drop, evicts `audioCache.evictTrack(id)` (`631,712`), deleting already-cached valid audio! |
| `MupaPlaybackService.kt:709-715` | `performServiceNetworkResume` | `streamingHttpClient.pool.evictAll()`, optional `audioCache.evictTrack(id)`, `invalidateCachedStream(id)` | Runs concurrently with `MupaPlayerViewModel.kt:621`! |
| `MupaPlaybackService.kt:754-805` | Default CB #2 `onAvailable`, `onLost`, `onCapabilitiesChanged`, `onLinkPropertiesChanged` | `resetCronetCircuitBreaker()`, `onClearDnsCache()`, `clearCachedStreams()`, `resetCircuitBreakers()`, `streamingHttpClient.pool.evictAll()`, `okHttpClient.pool.evictAll()`, `onServiceNetworkLost()`, `notifyNetworkRestored()` (`serviceRetryAttempts = 0`) | `onCapabilitiesChanged` checks `hasInternet` (not even `VALIDATED`), resetting retries & breakers on every signal change! |
| `MupaPlaybackService.kt:1040-1052` | `MupaChunkedRangeDataSource` transient error / 403 | `recordCronetFailure()`, `onStreamForbidden()` + synchronous `providerRegistry.resolve(forceRefresh=true)` | Mutates global Cronet & InnerTube profile state from inside DataSource worker thread! |
| `MupaPlaybackService.kt:1425-1427` | `resolveDataSpec` (`forceRefreshTrackIds`) | `audioCache.evictTrack(trackId)` | Deletes valid disk cache before even knowing if refresh will succeed (if offline, user loses cached track!). |
| `MupaDualNetworkEngine.kt:129-137` | `triggerTemporaryCellularFailover` | `onInvalidateStreamUrlCache()` -> `providerRegistry.clearCachedStreams()` | Wipes cached URLs for ALL preloaded tracks on a brief Wi-Fi blip. |
| `MupaPlayerViewModel.kt:384-386` | `onPlayerError` (`autoRetryCountForTrack >= 3`) | `innerTubeProvider.invalidateVideoMatch(current.id)` | Uncoordinated with `MupaPlaybackService.serviceRetryAttempts`. |
| `MupaPlayerViewModel.kt:620-622` | `networkConnectivityMonitor.isOnline` -> `true` | `providerRegistry.invalidateCachedStream(cur.id)` + `seekTo/prepare/play` | Direct race with `MupaPlaybackService.performServiceNetworkResume()`. |
| `MupaPlayerViewModel.kt:2436-2437` | `onCleared()` | Sets `onStreamForbidden = null` & `onRotateStreamProfile = null` | **BUG:** Destroys process-wide callbacks registered by `MupaApplication.onCreate()`! |
| `MupaAppViewModel.kt:776-778` | User taps "Optimize & Warm Connection" | `okHttpClient.pool.evictAll()`, `catalogAggregator.resetCircuitBreakers()`, `ProviderPrewarmer.prewarm()` | Evicts warm pool right before re-warming it; doesn't touch `streamingHttpClient`. |
| `MupaNetworkDiagnosticsRunner.kt:47-51` | Diagnostics reset | `SmartCachedIpv4Dns.clearAll()`, `client.pool.evictAll()`, `clearCachedStreams()`, `resetCircuitBreakers()`, `clearPreferredProfile()` | Manual user action (OK, keep isolated). |
| `OfflineDownloadRepository.kt:468-469,521,612` | Download retry/failure | `invalidateCachedStream`, `invalidateVideoMatch`, `resetCircuitBreakers` | Acceptable if scoped per-track; avoid global `resetCircuitBreakers()` from download failure. |

---

## 4. Target Design Spec for Phase 2 Workers (`resolver`, `transport`, `recovery`)

### 4.1 Single Network State Machine (Owner: `recovery` worker)

Replace all 3 `registerDefaultNetworkCallback` instances (`MupaApplication`, `MupaPlaybackService`, `NetworkConnectivityMonitor`) with **one singleton `MupaNetworkStateCoordinator`** (injected via Hilt into App, Service, ViewModel, Preloader, and Resolver).

```text
                  ┌──────────────────────────────────────────┐
                  │         MupaNetworkStateCoordinator      │
                  │  (1x registerDefaultNetworkCallback)     │
                  └──────────────────────────────────────────┘

   [ONLINE] ──(validated lost OR consecutive net errors >= 2)──► [DEGRADED]
      ▲                                                               │
      │                                       (activeNetwork == null  │
      │                                        OR onLost + 1200ms     │
      │                                        debounce unrecovered)  │
      │                                                               ▼
   [RECOVERING] ◄────────(onAvailable + INTERNET + VALIDATED)──── [OFFLINE]
      │
      └──(400ms settle + validated still true)──► [ONLINE] (networkEpoch++)
```

**State Snapshot (`StateFlow<NetworkSnapshot>`):**
```kotlin
enum class NetworkHealth { ONLINE, DEGRADED, OFFLINE, RECOVERING }

data class NetworkSnapshot(
    val health: NetworkHealth,
    val activeNetworkHandle: Long,      // -1L when offline
    val networkEpoch: Long,             // Increments ONLY on handle switch or OFFLINE/DEGRADED -> ONLINE
    val isMetered: Boolean,             // cm.isActiveNetworkMetered
    val isOsDataSaverOn: Boolean,       // cm.restrictBackgroundStatus == RESTRICT_BACKGROUND_STATUS_ENABLED
    val transport: TransportKind,       // WIFI, CELLULAR, ETHERNET, VPN, NONE
)
```

**Strict Transition & Edge-Trigger Rules:**
1. **`onAvailable(network)`:** Record `handle = network.networkHandle`. Do **NOT** declare `ONLINE` until `NET_CAPABILITY_INTERNET && NET_CAPABILITY_VALIDATED` is confirmed (either immediately via `getNetworkCapabilities(network)` or via subsequent `onCapabilitiesChanged`).
2. **`onCapabilitiesChanged(network, caps)`:**
   - Compute `validated = caps.hasCapability(INTERNET) && caps.hasCapability(VALIDATED)`.
   - Compute `metered = !caps.hasCapability(NOT_METERED)` and `transport`.
   - **CRITICAL INVARIANT:** If `network.networkHandle == currentHandle && validated == wasValidated && metered == wasMetered && transport == wasTransport` -> **NO-OP! Return immediately.** Never touch circuit breakers, retry counters, sockets, or URL caches on RSSI/link-speed updates!
   - Only on **rising edge** (`!wasValidated && validated`) OR **handle change** (`handle != lastValidatedHandle`): enter `RECOVERING`, debounce `400ms`, then emit `ONLINE` with `networkEpoch + 1` and fire a single `NetworkTransitionEvent(kind = HANDOVER | RESTORED, epoch)`.
3. **`onLost(network)`:**
   - Ignore if `network.networkHandle != currentHandle` (old Wi-Fi lost after cellular already became default — prevents false offline drop during handover!).
   - Otherwise immediately transition to `DEGRADED` and start a `1,200 ms` grace timer; if no validated replacement arrives, transition to `OFFLINE`.
4. **Side-Effects on `NetworkTransitionEvent` (Single Orchestrator):**
   - On `HANDOVER` (Wi-Fi <-> Cellular / VPN IP change): increment `networkEpoch`, evict `streamingHttpClient` & `okHttpClient` idle pools **once**, invalidate URL cache entries from old `networkEpoch`, reset provider circuit breakers **once** (NOT on RSSI ticks!), notify `MupaPlaybackService` recovery handler.
   - On `RESTORED` (`OFFLINE -> ONLINE`): increment `networkEpoch`, evict stale sockets **once**, reset circuit breakers **once**, notify `MupaPlaybackService` to resume **only if** `awaitingNetworkRecovery == true && player.playWhenReady`.
   - **UI (`MupaPlayerViewModel`):** Observe `NetworkSnapshot` purely for UI offline banner / Local fallback notice. **NEVER** call `invalidateCachedStream` or `seekTo/prepare/play` from `MupaPlayerViewModel`.

---

### 4.2 Single-Deadline Resolve Pipeline (Owner: `resolver` worker)

**Goal:** Predictable, bounded resolution latency with persistent verified IDs, zero sequential 6-profile waterfalls, cooperative cancellation on rapid skip, and respectful 429 handling.

#### A. Persistent Verified Stream ID Cache (Room v1 -> v2)
Add a new Room entity to `MupaDatabase` (`version = 2`, proper `Migration(1, 2)` — **replace `.fallbackToDestructiveMigration(dropAllTables = true)`** in `AppModule.kt:88` with explicit `addMigrations(MIGRATION_1_2)` so user playlists/local metadata are never wiped!):
```kotlin
@Entity(tableName = "verified_stream_ids")
data class VerifiedStreamIdEntity(
    @PrimaryKey val catalogTrackId: String,   // e.g., dz_12345, it_98765, au_abc
    val youtubeVideoId: String,               // 11-char YT ID
    val matchScore: Float,
    val verifiedAtEpochMs: Long,
    val lastUsedEpochMs: Long,
)
```
- Back `VerifiedStreamIdStore` with an in-memory LRU (`max = 2000`, evict oldest 25% instead of `.clear()`) + async write-through / read-through to `VerifiedStreamIdDao` (prune entries older than 90 days or cap at 5,000 rows).
- **Eliminate** the two duplicate maps (`CrossProviderTrackMatcher.verifiedIdCache` and `InnerTubeProvider.crossMatchVideoIdCache`); route all reads/writes through `VerifiedStreamIdStore`.

#### B. Single-Deadline Budget & Pipeline Stages
Replace nested timeouts (`16s` in `resolveDataSpec` + `3.5–5.5s` per profile + `4.5s` in Piped + `12s` in JioSaavn + `10s` in hot refresh) with **one deadline budget** computed at entry:
- **Interactive play:** `totalBudgetMs = 12_000L` (hard cap; typical hit < 400 ms)
- **Preload:** `totalBudgetMs = 7_000L`
- Helper: `fun remainingMs(deadlineMs: Long): Long = (deadlineMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)`

**Pipeline Order:**
1. **Stage 0 — Offline / Disk Cache (0 ms):**
   - Local file / `OfflineDownloadRepository` (if `preferOfflineWhenStreaming`).
   - `MupaAudioCache.findWholeCachedKey(trackId, position)` -> immediate return if whole track is cached on disk (and acceptable for current quality tier unless offline).
2. **Stage 1 — URL Cache Hit (0 ms):**
   - Key: `"${trackId}|${quality}|${losslessOn}|ep${networkEpoch}"`.
   - Valid if `now < validUntilMs` (`expiresAt - 90_000L`). Do NOT cache degraded/emergency streams.
3. **Stage 2 — Single-Flight Coalescing + Rapid-Skip Cancellation:**
   - Coalesce concurrent callers for the same cache key (`inFlightResolutions`).
   - **Important:** Do not let an interactive caller inherit a dying preload job or vice versa: run the actual lookup in a supervised child job tracked by refcount, cancelling the upstream HTTP call only when **zero** active waiters remain. When the user rapid-skips Track A -> Track B, ExoPlayer cancels Track A's `DataSource` load -> refcount hits 0 -> Track A's in-flight HTTP calls immediately abort!
4. **Stage 3 — Direct / Persisted Verified `videoId` Fast-Path (0 search calls):**
   - If `isYouTubeVideoId(trackId)` OR `VerifiedStreamIdStore.getOrLoad(trackId)` hits:
     - Resolve that `videoId` directly via InnerTube (Stage 5).
     - If `verifyVideoMeta` fails or 2 profiles report `UNAVAILABLE`/`GEO_BLOCKED`, evict stale DB mapping and fall through to Stage 4 (within remaining budget).
5. **Stage 4 — Search + Candidate Selection (only when no verified `videoId`):**
   - Run `searchSongsFast("$artist $title", limit = 8)` (timeout `min(3_500L, remainingMs)`).
   - Score with strict matcher (`pickRankedStrictMatches`, falling back to `pickCrossScriptFallbackMatches` ONLY for non-Latin scripts).
   - If 0 matches and `remainingMs > 4_000L`, run ONE broad `searchTracks("$artist $title", limit = 8)` (drop the redundant 3rd `"official audio"` and 4th `"audio"` searches!).
   - Keep **max 2** top-ranked candidates (`candidates.take(2)`).
6. **Stage 5 — Bounded Parallel Race (Max 2 in-flight, `graceMs = 550ms`):**
   - **Profile Selection (InnerTube):**
     - If `preferredStreamProfileId` is set and NOT demoted: try **1** preferred profile first (`timeout = min(3_000L, remainingMs)`).
     - If preferred fails or is unset: race **at most 2** top non-demoted profiles in parallel (`VISIONOS` + `IPADOS`, or next pair in `STREAM_WALK_ORDER`) using clean-room bounded race (`graceMs = 550ms`, prefer higher-ranked profile if it completes within 550ms of the lower-ranked one, cancel loser immediately!).
     - Only probe `1 KB` (`verifyStreamPlayable`) when the profile is **not yet proven** in the current `networkEpoch`.
     - Post-resolve `isPlayerVideoDetailsCompatible()` gate remains mandatory (0 ms) for all cross-provider matches.
   - **Candidate Parallelism:** If Stage 4 yielded 2 candidates and Candidate #1 fails playability/geo-block, immediately try Candidate #2 within remaining budget (never loop 4×6 = 24 sequential requests!).
7. **Stage 6 — NewPipe Fallback (Strictly Within Remaining Budget & Cancellable):**
   - Trigger ONLY if InnerTube returned ciphered-only / `BotCheck` / `Unavailable` AND `remainingMs >= 2_000L`.
   - **Fix `OkHttpNewPipeDownloader`:** Replace blocking `.execute()` with `call.awaitResponse()` (or register `coroutineContext.job.invokeOnCompletion { call.cancel() }`) inside `withTimeout(remainingMs)` so cancellation/skip immediately aborts sockets!
8. **Stage 7 — Secondary Providers (`MonochromeLossless`, `PipedInvidious`, `JioSaavn`):**
   - `MonochromeLossless`: only when `effectiveLosslessFlacEnabled == true`, bounded `min(2_800L, remainingMs)`, 0 retries, fail fast to InnerTube.
   - `PipedInvidious` / `JioSaavn`: ONLY as fallback after InnerTube fails (or if InnerTube circuit breaker is OPEN) — **remove blind hedging** during normal InnerTube resolution (it wastes bandwidth and risks wrong-song overrides) OR restrict fallback race strictly to `remainingMs >= 2_500L` after InnerTube fails.
9. **Stage 8 — HTTP 429 Rate-Limit Backoff:**
   - When any provider returns HTTP `429`:
     - Parse `Retry-After` header (default `30s`, clamped `5s..120s`) + jitter (`0..2s`).
     - Place that provider in `rateLimitedUntilMs = now + retryAfterMs` (skip immediately on subsequent calls until cooldown expires).
     - **NEVER** retry a 429 in `ProviderRegistry` after 350 ms! Fail over immediately to next eligible provider (e.g., `PipedInvidious` -> `JioSaavn`) or surface rate-limit error cleanly.

---

### 4.3 Single Retry Table (ZERO Double-Retry Across Layers!)

**Core Architectural Rule:** Every failure class has **EXACTLY ONE** owner layer. All other layers MUST pass that error through immediately (0 retries, 0 `Thread.sleep`, 0 silent fallback loops).

- **Disable** `MupaDualNetworkEngine.createFailoverInterceptor()` and `DualNetworkSocketFactory.connectWithFailover()` from default `streamingOkHttp` & `okHttpClient`.
- **Set** `retryOnConnectionFailure(false)` on `streamingOkHttp` (and `playerFastClient`) so OkHttp does not silently hide connect failures beneath ExoPlayer/Recovery.
- **Remove** `ProviderRegistry.resolveWithRetry()` (let `InnerTubeProvider` walk profiles once within the single deadline; let Recovery own playback-level retries).
- **Remove** `openNextChunk` retry, `Thread.sleep(150L)`, and `onRefreshExpiredUrl` (`runBlocking`) from `MupaChunkedRangeDataSource`.
- **Remove** `MupaPlayerViewModel`'s `seekTo/prepare/play` reconnect recovery.

| Failure Class | Single Owner Layer | Lower / Other Layers Behavior | Max Retries | Backoff | Cache / URL Eviction Rule | Escalation / Terminal Action |
|---|---|---|---|---|---|---|
| **DNS (`UnknownHostException`)** | `MupaPlaybackService` Recovery Coordinator | OkHttp (`retryOnConnectionFailure=false`), DataSource (0), `LoadErrorPolicy` (`TIME_UNSET` on `UnknownHostException`) | 2 (online) / wait until `ONLINE` (offline) | `1s, 3s` (jitter ±20%) | None (OS `netd` handles DNS; do **not** evict audio disk cache!) | If offline/degraded -> `awaitingNetworkRecovery = true` (auto-resume on `ONLINE`); else fail/skip after budget. |
| **Connect (`ConnectException`, `SocketTimeoutException` on connect)** | `MupaPlaybackService` Recovery Coordinator | OkHttp (0), DataSource (0), `LoadErrorPolicy` (`TIME_UNSET` or 1 fast retry at `400ms` — pick **ONE**: recommend `LoadErrorPolicy = 0` for streaming so Recovery owns all retries uniformly!) | 2 (per track) | `600ms, 2_000ms` | Evict idle `streamingHttpClient` pool on retry #2; invalidate URL cache only on retry #2. **Never** evict disk `audioCache`. | Switch transport (if Cronet A/B active -> OkHttp); if offline -> wait; else fail track cleanly. |
| **Read Timeout / Mid-Body Socket Drop (`SocketTimeoutException` read, `EOFException`, `SocketException`, `ProtocolException`)** | `MupaChunkedRangeDataSource` (mid-chunk resume ONLY) **OR** `MupaPlaybackService` Recovery | **Strict split:** DataSource may resume **mid-chunk read drop** (after HTTP 200/206 already opened!) up to **2x immediate** (0 sleep, no URL refresh, only on `*.googlevideo.com`, never if interrupted). If still failing -> throw `EOFException`/`IOException` -> `LoadErrorPolicy` returns `TIME_UNSET` -> Recovery takes over (max 1 fresh-URL retry). | DataSource: 2 mid-chunk + Recovery: 1 fresh-URL (total cap <= 3/track) | DataSource: 0 ms; Recovery: `1_000ms` | DataSource: none (throws `EOFException` to protect `SimpleCache` integrity). Recovery: invalidate URL cache + rotate InnerTube profile; **keep** valid disk cache bytes. | If offline -> `awaitingNetworkRecovery`; else surface error / skip after cap. |
| **HTTP 403 (Forbidden / Expired / IP-bound URL)** | `MupaPlaybackService` Recovery Coordinator | OkHttp (0), DataSource (0 — **remove hot 403 refresh!**), `LoadErrorPolicy` (`TIME_UNSET` immediately!) | 2 (per track) | `250ms, 1_200ms` | Evict URL cache for `trackId`, call `innerTube.demoteCurrentProfileAndClearVisitor()`, keep position (`seekTo(idx, pos)`). **Do NOT evict valid disk `audioCache` unless 0 bytes played.** | After 2nd 403 -> fail track (do not loop forever). |
| **HTTP 404 (Not Found)** | `MupaPlaybackService` Recovery Coordinator | OkHttp (0), DataSource (0), `LoadErrorPolicy` (`TIME_UNSET`) | 1 (only to re-resolve if cached URL was stale) | `300ms` | Evict URL cache + if catalog track (`!isYouTubeVideoId`), evict `VerifiedStreamIdStore` entry for `trackId`. | After 1 re-resolve failure -> terminal `Unavailable` (skip/show error). |
| **HTTP 410 (Gone / Expired Signed URL)** | `MupaPlaybackService` Recovery Coordinator | OkHttp (0), DataSource (0 — **remove hot 410 refresh!**), `LoadErrorPolicy` (`TIME_UNSET`) | 2 (per track) | `250ms, 1_200ms` | Evict URL cache for `trackId`, force fresh resolve, resume at `currentPosition`. | Terminal error after 2 attempts. |
| **HTTP 416 (Range Not Satisfiable)** | `MupaPlaybackService` Recovery Coordinator | OkHttp (0), DataSource (0), `LoadErrorPolicy` (`TIME_UNSET`) | 2 (per track) | `300ms, 800ms` | Retry #1: evict URL cache + `audioCache.evictTrack(id)` + resume at `currentPosition`. Retry #2: restart from `pos = 0L` (Mochy pattern!). | Terminal error after 2 attempts. |
| **HTTP 429 (Too Many Requests)** | `ProviderRegistry` (rate-limit cooldown) + `MupaPlaybackService` Recovery | OkHttp (0), DataSource (0), `LoadErrorPolicy` (`TIME_UNSET`), `ProviderRegistry` (0 immediate retry — immediately marks provider cooled down for `Retry-After` or 30s and falls over to next provider!) | 0 immediate retries on same provider; 1 failover to secondary provider | Honor `Retry-After` (`5s..120s` + jitter) | Do NOT evict disk `audioCache`! Do NOT clear working URLs of other tracks. | If all providers 429 -> pause & show friendly "Rate limited, retry in Ns" (no spam loop). |
| **HTTP 5xx (500/502/503/504)** | `MupaPlaybackService` Recovery Coordinator | OkHttp (0), DataSource (0), `LoadErrorPolicy` (`TIME_UNSET`) | 2 (per track) | `1_000ms, 3_000ms` | Retry #1: same URL/fresh edge; Retry #2: invalidate URL cache + rotate profile. **Keep** valid disk cache. | Terminal error / next provider after 2 attempts. |
| **Container Parse (`PARSING_CONTAINER_MALFORMED` / `UNSUPPORTED`)** | `MupaPlaybackService` Recovery Coordinator | `LoadErrorPolicy` (`TIME_UNSET` on `ParserException`) | 1 (per track) | `300ms` | Evict `audioCache.evictTrack(id)` + invalidate URL cache + rotate profile (likely corrupt partial cache or HTML leak). | Terminal error after 1 clean re-fetch failure. |
| **Decoder / AudioTrack (`DECODING_FAILED`, `DECODER_INIT_FAILED`, `AUDIO_TRACK_*`)** | `MupaPlaybackService` Recovery Coordinator | DataSource (0), `LoadErrorPolicy` (`TIME_UNSET`) | 1 (AudioTrack/renderer reset only; **0** for unsupported codec) | `900ms` | **NEVER evict `audioCache` or URL cache** (audio bytes are fine; output sink glitched). Reset/re-prepare player once. | Terminal error (or fallback to alternate codec/provider if format unsupported). |

**Global Track Retry Cap & Watchdog Coordination:**
- Maintain a single per-track budget `trackRecoveryCount[mediaId]` capped at **`MAX_RETRY_PER_SONG = 3`** (sum of `onPlayerError` recoveries + stall watchdog rescues).
- **Reset `trackRecoveryCount[mediaId]` ONLY when:** (a) player enters `STATE_READY` AND plays smoothly for >= 5 seconds, OR (b) user manually taps Play / switches track. **NEVER** reset on `onCapabilitiesChanged`!
- **Stall Watchdog:** Single threshold `>= 12_000ms` buffering (must exceed `readTimeout = 8s` so it never aborts live reads!) and `>= 10_000ms` ready-freeze, max `2` rescues counting toward `MAX_RETRY_PER_SONG = 3`. Pause watchdog when `health == OFFLINE`, `!playWhenReady`, or `playbackSuppressionReason != NONE`.

---

### 4.4 Polite Preloader Spec (Owner: `transport` / `recovery` worker)

Move audio preloading logic out of `MupaPlayerViewModel` into a dedicated `MupaStreamPreloader` hosted by `MupaPlaybackService` (ViewModel only notifies queue/settings changes):

1. **Hard Gates (Skip Preload Immediately):**
   - `networkSnapshot.health != ONLINE`
   - `MupaHyperEngineConfig.effectiveDataSaverEnabled == true` **OR** `networkSnapshot.isOsDataSaverOn == true` (Android `ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED`)
   - Battery Saver active (`PowerManager.isPowerSaveMode` or Xiaomi `Settings.System.getInt(cr, "POWER_SAVE_MODE_OPEN", 0) == 1`)
   - Low battery (`<= 15%` and `!batteryManager.isCharging`)
   - Active track is paused or audio-focus suppressed (`!player.playWhenReady || player.playbackSuppressionReason != NONE`)
2. **Active-Track-First Stability & Yielding:**
   - On track transition: cancel previous preload job immediately; wait **`4_000 ms`** (`StartDelayMs`) to survive rapid skipping and let active track claim full radio/CPU.
   - Before resolving AND every **`500 ms`** during disk prewarm reads: check on Main thread `player.playbackState == Player.STATE_READY && !player.isLoading && bufferedAheadMs >= minActiveBufferMs` (`6_000 ms` fg / `15_000 ms` bg). If the player is loading or buffering, **yield (`delay(500ms)`)** until the player rests!
3. **Cellular vs Wi-Fi Quotas:**
   - **Metered Cellular:** Max **`1` track ahead**; prewarm **`128–192 KB`** (~8–12s of 128 kbps audio); **no** speculative 10–16 artwork burst (max 2 next covers at 192px, foreground only).
   - **Unmetered Wi-Fi:** Standard `1` track (`256 KB`), MupaEngine `2` tracks (`256 KB`), Overdrive/UNLI max `3` tracks (`384 KB` — never 5–6 tracks simultaneously).
4. **Unified DataSource & Cache Key:**
   - `MupaStreamPreloader` MUST read through the **exact same `CacheDataSource.Factory` + `streamingHttpClient` + `MupaChunkedRangeDataSource`** and write the **exact same cache key** (`mupa_stream_v3_${tag}_$trackId`) that ExoPlayer reads!
   - Delete `MupaAudioCache.warmAudioHead()`'s custom `HybridFactory(OkHttpDataSource.Factory(appOkHttpClient))` construction (`MupaAudioCache.kt:103-111`), which currently uses the wrong OkHttp pool and lacks Cronet bypass/fallback.
   - Skip prewarm if `simpleCache.getCachedBytes(key, 0, targetBytes) >= targetBytes`.

---

### 4.5 Buffer & LoadControl Spec (Owner: `transport` worker)

Update `MupaAdaptiveLoadControl.kt` and `MupaHyperEngineConfig.kt`:

| Profile | `minBufferMs` | `maxBufferMs` | `playbackBufferMs` (Start) | `rebufferMs` | `targetBufferBytes` | `prioritizeTimeOverSize` |
|---|---|---|---|---|---|---|
| **Data Saver (or OS Data Saver)** | `10_000` | `20_000` | `1_200` | `2_500` | `3 MB` | `true` |
| **Cellular (Metered, Normal)** | `15_000` | `45_000` | `1_500` | `3_000` | `6 MB` | `true` |
| **Wi-Fi Default** | `15_000` | `60_000` | `1_000` | `2_500` | `8 MB` | `true` |
| **MupaEngine / Overdrive (Wi-Fi)** | `25_000` | `90_000` | `1_000` | `2_500` | `16 MB` | `true` |
| **UNLI (Wi-Fi)** | `30_000` | `120_000` | `1_000` | `2_500` | `24 MB` | `true` |

- Fix `MupaAdaptiveLoadControl.shouldContinueLoading` (`MupaAdaptiveLoadControl.kt:21-34`): when `bufferedUs < minBufferUs`, return `true` **even if** `allocatedBytes >= targetBytes` (matches Mochy's `setPrioritizeTimeOverSizeThresholds(true)`, essential for 24-bit FLAC!). Only enforce `allocatedBytes >= targetBytes` once `bufferedUs >= minBufferUs`.
- Keep `BACKGROUND_REBUFFER_FLOOR_MS = 2_600` (`MupaAdaptiveLoadControl.kt:53`).
- Note on perceived start speed: Because prewarmed/cached tracks already have 128–384 KB (~8–24s) on disk, raising `playbackBufferMs` from 450 ms to 1,000–1,500 ms adds **0 ms** on cached/preloaded tracks and prevents start-of-track stutter on cold cellular streams!

---

## 5. Dead, Redundant & Misleading Toggles / Strings Cleanup List

### 5.1 Confirmed Dead / Broken Now (Clean Up Immediately in Phase 2)

| Item | Exact File & Lines | Problem | Action |
|---|---|---|---|
| **`overdriveNetworkLock` / `isOverdriveNetworkLockOn`** | `SettingsEngineSection.kt:471,489,507,515-527`; `MupaHyperEngineConfig.kt:123,134-135`; `FlagshipHyperEngine.kt:79,145,275,282,288`; `DataStorePreferencesRepository.kt:93`; `MupaModels.kt:213`; `MupaAppViewModel.kt:761` | **100% dead toggle.** Persisted and rendered in UI (`"Kunci Wi-Fi/5G High-Performance"`), NEVER read by `MupaPlaybackService` (`updateAdaptiveWakeMode` unconditionally uses `WAKE_MODE_NETWORK` for streaming). | Remove toggle & UI strings (or wire cleanly if wake-mode choice is desired; Mochy uses `WAKE_MODE_LOCAL` to avoid locking Wi-Fi out of power save!). |
| **`"HTTP/2 Ping 15s"` chip** | `SettingsEngineSection.kt:357` | **False claim.** HTTP/2 ping was removed in v2.7 (`AppModule.kt:130`: `0 ping baterai`). | Delete chip immediately. |
| **Stale MupaEngine subtitle & chips** | `SettingsEngineSection.kt:305-332` | Claims `"Kunci 120 Hz, DNS 0ms, RAM Art 38%, 5× Prefetch"`, `"0 Prefetch · Buffer 22s"`, `"6× Stream"`, `"RAM 45%"` — contradicts `MupaHyperEngineConfig.kt` (actually Smart LTPO, RAM 22–26%, 2–3× prefetch, 18s DataSaver buffer). | Generate labels dynamically from actual `MupaHyperEngineConfig` values (single source of truth). |
| **Stale Overdrive subtitles** | `SettingsEngineSection.kt:460-505` | Claims `"Start 180ms, buffer 180 dtk (64 MB)"`, `"200 koneksi OkHttp, 20 jalur pencarian & Hedge 450ms"` — actual values are `380ms`, `240s (32 MB)`, `128 conn`, `16 lanes`, `3600ms hedge`. | Replace hardcoded marketing strings with accurate live values after V8.2 tuning. |
| **Stale UNLI subtitle** | `SettingsEngineSection.kt:678-681` | Claims `"512 KB×2, buffer 4 mnt (96 MB), start 250ms & hedge 850ms"` — actual values are `640 KB×3`, `300s (48 MB)`, `350ms`, `3400ms`. | Sync copy with V8.2 `MupaHyperEngineConfig` constants. |
| **Wrong host count in toast** | `MupaAppViewModel.kt:785` | Says `"5 host hangat"` while `ProviderPrewarmer.warmUrls` (`MultiProviderCatalogAggregator.kt:127-132`) has **4** URLs. | Use `${ProviderPrewarmer.hostCount} host` dynamically. |
| **`MupaPlayerViewModel.onCleared()` wiping bridge** | `MupaPlayerViewModel.kt:423-424,2436-2437` | Overwrites & nulls `MupaMediaSessionBridge.onStreamForbidden` and `onRotateStreamProfile` registered by `MupaApplication.onCreate()`. | Remove those 4 lines from `MupaPlayerViewModel`; `MupaApplication` (or Service DI) exclusively owns them. |

### 5.2 A/B-Gated Candidates (Remove If V8.2 Benchmarks Show No Win)

| Layer / Toggle | Exact Files & Lines | A/B Test Criteria | If Unhelpful -> Clean Up |
|---|---|---|---|
| **Dual-Network Boost (`dualNetworkBoostEnabled`)** | `MupaDualNetworkEngine.kt` (entire file); `SettingsEngineSection.kt:535-566`; `FlagshipHyperEngine.kt:85,151,259-264,316`; `MupaHyperEngineConfig.kt:28`; `AppModule.kt:123-124`; `MupaApplication.kt:91-95,123,195`; `MupaPlaybackService.kt:768,1031` | Test Wi-Fi -> Cellular handover latency & mid-stream 403 rate with Dual-Net ON vs OFF (using clean single NetworkStateCoordinator). | Delete `MupaDualNetworkEngine.kt`, remove `socketFactory` + `FailoverInterceptor` from `AppModule.kt`, remove UI row in `SettingsEngineSection.kt:535-566`, remove `CHANGE_NETWORK_STATE` if unused elsewhere. |
| **Cronet HTTP/3 QUIC (`MupaCronetEngineHolder`)** | `MupaCronetEngineHolder.kt` (entire file); `MupaPlaybackService.kt:758,988,1029-1044`; `MupaAudioCache.kt:103-106`; `MupaMediaSessionBridge.streamingTransportLabel` | Compare p50/p95 TTFB, stall rate, and rebuffer count: OkHttp HTTP/2 + 1 MB chunks vs GMS Cronet QUIC + 1 MB chunks on Wi-Fi & 4G/5G. | Delete `MupaCronetEngineHolder.kt` and GMS Cronet dependency; simplify `MupaPlaybackService` directly to `OkHttpDataSource.Factory(streamingOkHttp)`. |
| **Custom RAM DNS Cache (`SmartCachedIpv4Dns`)** | `FlagshipHyperEngine.kt:384-443`; `MupaHyperEngineConfig.kt:84,274-281`; `SettingsEngineSection.kt:333-341`; `AppModule.kt:122`; `MupaApplication.kt:88,174,194`; `MupaNetworkDiagnosticsRunner.kt:47`; `MupaPlaybackService.kt:483,799,999-1005` | Compare DNS lookup latency vs Android `netd` + stateless `Ipv4PreferredDns` over 100 resolutions & across network switches. | Replace `SmartCachedIpv4Dns` + duplicate `ipv4PreferredDns` with a single stateless `MupaDns` (optionally IPv4-first/Auto), remove `dnsCacheHits` chip (`SettingsEngineSection.kt:333-341`) and all `onClearDnsCache` bridge hooks. |
| **"Optimize & Warm Connection" button** | `SettingsEngineSection.kt:394-400`; `MupaAppViewModel.kt:771-788` | Currently calls `okHttpClient.pool.evictAll()` (killing live connections!) right before `ProviderPrewarmer.prewarm()`, and never touches `streamingHttpClient`. | Either remove button or repurpose into a clean "Reset Network State & Re-probe" diagnostic action without claiming persistent speedups. |

---

## 6. Phase 2 Worker Handoff Summary

1. **`resolver` worker owns:**
   - Room `VerifiedStreamIdEntity` + `VerifiedStreamIdDao` + `MupaDatabase` v1->v2 migration (removing `fallbackToDestructiveMigration`!).
   - Unifying all 3 in-memory verified-ID caches into `VerifiedStreamIdStore`.
   - Single-deadline resolve pipeline (`InnerTubeProvider` + `ProviderRegistry`): max-2 parallel race with `550ms` grace, cancellable `OkHttpNewPipeDownloader`, removing `ProviderRegistry.resolveWithRetry` and blind hedging, honoring `429 Retry-After` cooldown, tier+epoch URL cache key.
2. **`transport` worker owns:**
   - Clean `streamingOkHttp` (isolated pool, `retryOnConnectionFailure(false)`, no `DualNetworkSocketFactory`/`FailoverInterceptor`), stateless shared `MupaDns`.
   - Stripping `openNextChunk` retry / `Thread.sleep(150ms)` / `onRefreshExpiredUrl` (`runBlocking`) from `MupaChunkedRangeDataSource` (keeping only clean mid-chunk socket-EOF resume max 2x + `EOFException` cache integrity guard).
   - `MupaAdaptiveLoadControl` buffer tuning (1000–1500 ms start buffer, time-over-size priority) + `MupaStreamPreloader` (4s delay, 500ms yield while `isLoading`, shared `DataSource`, cellular 1-track cap, OS Data Saver & battery saver/<=15% gates).
   - A/B flag harness for Cronet QUIC vs OkHttp HTTP/2 and Dual-Network Boost.
3. **`recovery` worker owns:**
   - Single `MupaNetworkStateCoordinator` (`Online -> Degraded -> Offline -> Recovering -> Online`, single `registerDefaultNetworkCallback`, strict edge-triggered `onCapabilitiesChanged`, monotonic `networkEpoch`).
   - Single Retry Table implementation in `MupaPlaybackService` (`MupaResilientLoadErrorPolicy` + `serviceRecoveryListener` + coordinated stall watchdog `>=12s`), strict `MAX_RETRY_PER_SONG = 3`, AudioTrack recovery without cache wipe, 416 pos-first then pos-0.
   - Removing duplicate callbacks in `MupaApplication` & `NetworkConnectivityMonitor`, removing duplicate reconnect/resume in `MupaPlayerViewModel`, fixing `MupaPlayerViewModel.onCleared()` bridge wipe, stopping `onWindowHidden` from evicting `sharedOkHttpClient` during active playback, and cleaning up dead/stale toggles & strings in `SettingsEngineSection.kt`.
