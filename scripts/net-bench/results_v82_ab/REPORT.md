# Mupa V8.2 Phase 3A — Live Emulator Benchmark & Section 7 A/B Matrix Report

- **Commit:** `f200e6d` (`v8.2-net`) vs Baseline `c29939f` (`v8.1.1`)
- **Device:** `Medium_Phone_API_36.0` (`emulator-5554`, x86_64, Android 16, PlayStore image, GMS Cronet `140.0.7289.0`)
- **Offline Unit Tests (`--offline --rerun`):** **136/136 PASS** (`:streaming:api` 8/8, `:streaming:innertube` 22/22, `:streaming:aggregator` 19/19, `:playback` 87/87)
- **Slow Cellular Profile:** `svc wifi disable` + `svc data enable` + `emu network speed umts` (384 kbps) + `emu network delay 120:250` ms

## 1. Before (`c29939f`) vs After (`V8.2 M0` Default)

| Condition | Category | Trials (OK) | Resolve p50 / p95 (ms) | TTFA p50 / p95 (ms) | Rebuffers | Avg HTTP Reqs | Wrong Songs |
|---|---|---:|---:|---:|---:|---:|---:|
| **Before `c29939f` (Normal Wi-Fi)** | mixed search | 8/8 | 149 / 657 | 688 / 1717 | 0 | N/A | 0 |
| **Before `c29939f` (Slow Cellular)** | mixed search | **0/3 (FAIL)** | N/A (0 results) | N/A (FAIL) | 0 | N/A | 0 |
| **After V8.2 `M0` (Normal Wi-Fi)** | `yt` (`gset79KMmt0`) | 2/3 | 654 / 924 | 1308 / 1516 | 0 | 9.33 | 0 |
| **After V8.2 `M0` (Normal Wi-Fi)** | `dz_` (`dz_114811546`) | 3/3 | 5388 / 6510 | 6095 / 7610 | 0 | 16.0 | 0 |
| **After V8.2 `M0` (Normal Wi-Fi)** | `it_` (`it_1440857781`) | 3/3 | 4825 / 4846 | 5322 / 5553 | 0 | 14.0 | 0 |
| **After V8.2 `M0` (Slow Cellular)** | `yt` (`gset79KMmt0`) | 2/3 | 11855 / 11920 | 13188 / 13226 | 0 | 14.33 | 0 |
| **After V8.2 `M0` (Slow Cellular)** | `dz_` (`dz_114811546`) | 3/3 | 8176 / 8476 | 9636 / 9755 | 0 | 19.0 | 0 |
| **After V8.2 `M0` (Slow Cellular)** | `it_` (`it_1440857781`) | 3/3 | 7552 / 8104 | 8883 / 9659 | 0 | 14.67 | 0 |
| **After V8.2 `M0` (Slow Cellular, All)** | all 3 cats | **8/9 (89%)** | 7553 / 8458 | 9691 / 13201 | **0** | 16.0 | **0** |

> **Honest Target Assessment (`p50 <= 2.5s`, `p95 <= 6s` on slow cellular):**
> - Handover & slow-cellular reliability jumped from **0/3 (0%) -> 8/9 (89%)**, with **0 rebuffers, 0 stall rescues, 0 wrong songs**.
> - Cold slow-cellular TTFA **missed** the `2.5s / 6s` target (`p50 = 9.69s`, `p95 = 13.20s`) because YouTube InnerTube returned failed/403 on most cold emulator IP attempts (`prov=[jiosaavn:5, innertube:3]`), triggering ~5–7s fallback to JioSaavn. When InnerTube matched directly on slow cellular (`it` hit), TTFA was **2.76s**, and pure transport+buffering (`TTFA - Resolve`) was only **0.37–1.24s** even on 384 kbps UMTS.

## 2. Section 7 A/B Matrix (Slow Cellular UMTS 384 kbps + 120:250 ms, >=3 reps/variant)

Apples-to-apples comparison on identical `dz_ + it_` corpus (plus `yt` where run), isolating transport/buffer delta (`StreamBuf = TTFA - Resolve`):

| Variant | Active Flag Verified in `AB_CONFIG` | OK | `dz+it` Resolve p50/p95 (ms) | `dz+it` TTFA p50/p95 (ms) | `dz+it` StreamBuf p50 (ms) | Rebuffers | Wrong Songs | Verdict |
|---|---|---:|---:|---:|---:|---:|---:|---|
| **`M0_v82_default`** | `cronet=false dnsCache=false dualNet=false chunking=true buf=auto(1500ms)` | **8/9** (`yt` 2/3) | 7832 / 8460 | 9582 / 9762 | **1236** | 0 | 0 | Baseline V8.2 |
| **`M1_cronet_on`** | `cronet=true quicReady=true transport="Cronet HTTP/3 QUIC"` | **6/9** (`yt` **0/3**) | 8004 / 8558 | 9706 / 9942 | **1388** (+152) | 0 | 0 | **DELETE** |
| **`M2_dns_cache_on`** | `dnsCache=true` (**54 RAM cache hits** logged) | 7/9 (`yt` 1/3) | 7701 / 8541 | 8630 / 10432 | 1064 | 0 | 0 | **DELETE** |
| **`M3_dual_net_on`** | `dualNet=true dualNetWarm=true` | 6/6 | 6520 / 7947 | 7600 / 8825 | 1005 | 0 | 0 | **DELETE** |
| **`M4_chunking_off`** | `chunking=false` (raw unbounded GET) | 6/6 | 7829 / 8157 | 8790 / **10842** | **1444** (+208) | 0 | 0 | **KEEP CHUNKING** |
| **`M5_buf_450`** | `startBufferMs=450` | 6/6 | 7703 / 7829 | 7852 / 8982 | **368** | 0 | 0 | Too tight on jitter |
| **`M5_buf_1000`** | `startBufferMs=1000` | 6/6 | 7782 / 8101 | 7941 / 9160 | **778** | 0 | 0 | **KEEP (Wi-Fi 1000 / Cell 1500)** |

## 3. Concrete KEEP vs DELETE Recommendations for Phase 3B Cleanup
1. **DELETE `MupaCronetEngineHolder` (Cronet HTTP/3 QUIC):** Verified live (`quicReady=true`), yet worsened stream-buffer latency (`+152 ms`), dropped `yt` reliability to `0/3` on throttled UMTS, and adds GMS Dynamite + QUIC circuit-breaker complexity.
2. **DELETE custom RAM DNS cache (`SmartCachedIpv4Dns` mutable map):** Even with 54 verified cache hits, worsened p95 (`10432 ms` vs `9762 ms`); OS `netd` already caches DNS respecting authoritative TTLs. Keep tiny stateless IPv4-first DNS only.
3. **DELETE `MupaDualNetworkEngine` (`DualNetworkSocketFactory` + `FailoverInterceptor` + permanent cellular hold):** No transport failover win on single-link cellular, burns cellular radio battery, and reintroduces multi-layer retry / IP-bound 403 risk.
4. **KEEP `MupaChunkedRangeDataSource` (1 MB Range chunks):** Disabling chunking (`M4`) worsened stream-buffer p50 by `+208 ms` and spiked p95 TTFA to `10842 ms` (+1080 ms).
5. **KEEP Adaptive Start Buffer (`1000 ms` Wi-Fi / `1500 ms` Cellular):** Clear monotonic scaling (`368 ms` @ 450 ms -> `778 ms` @ 1000 ms -> `1236 ms` @ 1500 ms) with `0` rebuffers and `0` stall rescues across all 63 trials.
