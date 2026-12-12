# Kestrel G Auto-Tune v2: Comprehensive Benchmark, Hardware-Tuning & AI-Diagnostic Log Specification

**Target codebase:** `kestrel-g-v0.3.0-alpha151` (commit `9f99a55e`)  
**Primary hardware target:** MediaTek MT8168B (4× Cortex-A53 @ 2001 MHz, Mali-G52 MC2, 600×973 @ 170 dpi, 2 GB RAM, Android 10 Go API 29, 32-bit `armeabi-v7a`, 5 Mbit/s phone hotspot)  
**Secondary compatibility target:** Samsung Galaxy A15 5G (Android 16)  
**Hard repo constraints respected:** No Play Services, no native C/C++ code, no `android:largeHeap`, app Java heap < 25 MB, `:core` pure Kotlin/JVM, `:geckoapp` dependencies unchanged, ES5-only injected/bench JS, zero private-tab data leakage, every Gecko pref verified in GeckoView 162 `libxul.so`.

---

## 1. Audit of Current Auto-Tune (`Catalog v2` / `OptReport v1`)

Auto-tune is already well-engineered at its statistical core (`core/src/main/kotlin/app/kestrel/core/optimizer/`): interleaved baselines, log-ratio weighted scoring, `everySampleBetter` + borderline 3rd-sample guards, atomic `OptimizerStore` state persistence, and crash-safe `OptimizerGuard` rollback. However, auditing the `alpha151` implementation reveals eight structural gaps that limit what it can discover and what Claude, Muse, and Gemini can diagnose from its logs:

| Gap | Exact Location (`alpha151`) | Impact on Speed, Quality, or AI Analysis |
| :--- | :--- | :--- |
| **HTTP cache, bytecode cache & bfcache cannot be tested** | `BenchServer.kt:103` sends `Cache-Control: no-store` on every response | Every load is a cold uncached load; repeat-visit speed, JS bytecode caching (`dom.script_loader.bytecode_cache.strategy`), and Back/Forward bfcache (`browser.sessionhistory.max_total_viewers`) are invisible to Auto-tune. |
| **No heavy SPA / `claude.ai`-class workload** | `OptimizerRunner.kt:300-303`, `assets/bench/` | `js.html` runs tight math/JSON loops, not a large React-style SPA with streaming markdown DOM diffs, long-task stalls, GC pressure, and multi-script cold parse/compile — the exact bottleneck where Brave currently beats Kestrel on `claude.ai`. |
| **Inverted OMT baseline-JIT experiment bug** | `Catalog.kt:62` (`jitoff`) sets `javascript.options.baselinejit.offthread_compilation_strategy = "0"` | Value `0` **disables** off-main-thread baseline compilation (Gecko 162 default is `2` eager-only; `1` is on-demand; `3` is eager + on-demand). The catalog currently tests turning OMT *off* instead of *on*. |
| **Missing Mali-G52 GPU & RAM fast-path experiments** | `Catalog.kt` (`VERSION = 2`) | High-leverage prefs verified in GeckoView 162 `libxul.so` are untested: WebRender partial present, PBO uploads, scissored cache clears, shader disk cache vs precache, `apz.displayport_expiry_ms`, `surfacecache.size_factor`, `defer_if_not_visible`, and `stylo-threads`. |
| **No video sharpness vs smoothness A/B** | `assets/bench/anim.html` (arm C only tests 8 muted tiny clips) | Does not benchmark Kestrel's actual video surface pipeline (`PictureSurface.kt` / `VideoPicture.kt`: `SurfaceView` vs `TextureView` vs `GlPicture` GPU-bilinear) for 30 fps and 60 fps playback, frame drops, compositing latency, and pixel sharpness. |
| **Manual-only paint/text glitch check** | `assets/bench/text.html` + `Action.Ask` | GPU experiments block waiting for the owner to answer *"is any text cut off?"*. `GeckoView.capturePixels()` (verified in `classes.dex`) can automate blank-band/missing-glyph detection first and only prompt the owner on borderline diffs. |
| **Single summed `mem_mb`, no per-process CPU/RAM/thermal trace** | `OptimizerRunner.kt:380-383`, `Report.kt` | `OptimizerActivity` does not wire `ProcMem`, `CpuMeter`, `Health.watchFrames(window)`, or `PageTimes`. Logs lack parent/content/GPU PSS split, CPU freq throttling, thermal progression, and `FrameMetrics` phase breakdowns. |
| **No one-tap AI-uploadable local export** | `OptimizerActivity.kt:128` (`Send the results to Claude` only) | Results only upload to the private repo via `LiveDiag.sendFile`. There is no local **Save / Share AI Diagnostic Bundle (`.md` + `.json`)** for direct upload to Claude, Muse, and Gemini, and no correlation with real-world `PageTimes`/`Health` telemetry. |

---

## 2. Realistic Daily-Browsing Benchmark Suite (`assets/bench/` v2)

Keep the existing 6 core pages (`js`, `layout`, `anim`, `scroll`, `input`, `compat`) and optional `gl` page intact so historical baselines remain comparable, and extend `BenchServer.kt` + `assets/bench/` with six realistic workloads that mirror daily tablet browsing. All benchmark JS must remain **conservative ES5** so `web-tests/bench.test.js` continues to pass in headless Chromium.

### 2.1 `BenchServer.kt` Upgrades

Add three lightweight route behaviors to `BenchServer.kt` (still strictly `127.0.0.1` + random 9-byte token, zero external network):

1. **Cacheable route (`/<token>/c/<asset>`):** Serves with `Cache-Control: public, max-age=3600`, deterministic `ETag: "kestrel-v2-<asset>"`, and `304 Not Modified` support when `If-None-Match` matches. Existing `/<token>/<asset>` keeps `Cache-Control: no-store`.
2. **Throttled hotspot simulation route (`/<token>/net/<asset>?kbps=5000&lat=45`):** Optional chunked pacing in `BenchServer.kt` (using a 16 KB buffer + `Thread.sleep` on the server's background socket thread — never the UI thread) to emulate the owner's 5 Mbit/s phone hotspot + 45 ms RTT when testing preload, speculative connect, and initial-paint delay.
3. **Large cacheable JS bundle (`/c/spa_bundle.js`):** A generated-in-memory or compact ~350 KB deterministic ES5 bundle (e.g., generated on startup by `BenchServer` from a small template so APK size stays tiny) to exercise Gecko's **JS parser, delazifier, baseline JIT, and bytecode cache** (`dom.script_loader.bytecode_cache.strategy`) across cold and warm loads.

### 2.2 New & Upgraded Benchmark Pages

| Page | Workload Mimicked | Metrics Emitted (`POST /<token>/r`) | Why It Matters on MT8168B |
| :--- | :--- | :--- | :--- |
| **`spa_heavy.html`** *(New)* | **`claude.ai` / heavy React SPA:** Loads `/c/spa_bundle.js`, renders a 25-turn chat thread with syntax-highlighted code blocks, markdown tables, sticky composer, then streams 600 tokens at 25 ms intervals while triggering incremental DOM reconciliation, `MutationObserver`, `ResizeObserver`, and periodic JSON state snapshots. | `spa_boot_ms` (navStart → interactive), `spa_stream_p95` (rAF gap during token stream), `spa_longtasks` (count > 50 ms), `spa_longtask_ms` (total blocking time), `spa_nav_ms` (simulated conversation switch / virtual DOM unmount+mount), `spa_gc_spike_ms` (worst frame during allocation wave). | Directly targets the gap where Brave currently loads and navigates `claude.ai` faster than Kestrel. Measures parser/JIT, Stylo recascades, GC slices, and streaming DOM updates together. |
| **`cache_bf.html` + `cache_bf2.html`** *(New)* | **Cold load → Warm reload → Back/Forward navigation:** Measures (1) cold load of `/c/cache_bf.html` + `/c/spa_bundle.js`, (2) navigation to `/c/cache_bf2.html`, (3) `history.back()` to measure bfcache restoration (`event.persisted` + time to first painted frame), and (4) warm reload with HTTP + JS bytecode cache active. | `load_cold_ms`, `load_warm_ms`, `warm_gain_pct`, `bf_hit` (0/1 `pageshow.persisted`), `bf_restore_ms`. | Quantifies `browser.sessionhistory.max_total_viewers`, `browser.cache.memory.capacity`, `browser.cache.disk.capacity`, `dom.script_loader.bytecode_cache.strategy`, and `dom.script_loader.delazification.strategy`. |
| **`img_scroll.html`** *(New)* | **News / social feed with images:** 60 cards mixing inline SVG, 240×160 & 640×360 raster images (`loading="lazy"` and eager), `border-radius`, and sticky headers, scrolled via GeckoView animated pan. | `img_scroll_p95`, `img_decode_ms` (`img.decode()` median), `img_blank_frames` (frames scrolled past undecoded images). | Tests `image.decode.defer_if_not_visible`, `image.mem.surfacecache.size_factor`, `apz.displayport_expiry_ms`, and Mali-G52 texture upload paths (`pbo-uploads`, `batched-texture-uploads`). |
| **`compat.html` → v2 (40 checks)** *(Upgrade)* | **Broad real-world web compatibility:** Keeps all 26 existing checks and adds 14 high-value modern checks: `shadow-dom`, `custom-elements`, `css-nesting`, `css-subgrid`, `css-dvh`, `web-animations`, `abort-controller`, `readable-stream` (needed by `claude.ai` SSE), `eventsource`, `clipboard-api`, `broadcast-channel`, `vp9-decode`, `av1-decode`, `canvas-offscreen-or-2d-filter`, `webgl2`, `storage-estimate`. | `compat_pass` (0–40), `compat_total` (40), `compat_failed` (comma-separated names in `note` + structured JSON array). | Ensures no aggressive speed/memory pref silently breaks streaming AI apps (`ReadableStream`), video sites (`VP9`/`MSE`), or modern CSS/DOM frameworks. |
| **Native Video Benchmark (`VideoBenchHarness.kt`)** *(New)* | **Real ExoPlayer / `PictureSurface` A/B:** Runs inside `OptimizerActivity` (in a dedicated `FrameLayout` overlay below the header, not via HTML `<video>`) playing a bundled 4-second 720p30 + 720p60 H.264 test clip (or synthetic high-contrast sharpness pattern with fine 1 px/2 px text & diagonal lines) across `VideoPicture.SMOOTH` (`SurfaceView`), `VideoPicture.SHARP` (`TextureView`), and `VideoPicture.OWN` (`GlPicture` GPU-bilinear on `SurfaceView`). | `vid30_fps`, `vid30_drop_pct`, `vid30_win_late_pct`, `vid60_fps`, `vid60_drop_pct`, `vid60_win_late_pct`, `vid_gl_draw_p95_ms` (from `GlPicture.stats`), `vid_sharpness_score` (optional Laplacian edge variance via `PixelCopy` on API 29+). | Directly measures the owner's TextureView-sharpness discovery and validates `GlPicture` (`VideoPicture.OWN`) against `TextureView` and `SurfaceView` on both MT8168B (API 29) and Galaxy A15 (API 36, where `OWN_MAX_SDK = 33` safely falls back to `AUTO`). |
| **Automated Paint Glitch Check (`text.html` + `capturePixels()`)** *(Upgrade)* | **Automated Mali-G52 blank-band & glyph-clipping detector:** Renders `text.html`, captures a bitmap via `GeckoView.capturePixels()`, and runs a fast pure-Kotlin scan on a background thread checking: (a) non-white pixel coverage in each expected text row band (catches missing horizontal bands/clipped headers), (b) absence of solid-black/magenta shader-error blocks, and (c) structural diff against the baseline's `text.html` capture. | `paint_ok` (0/1), `paint_diff_pct`, `paint_missing_bands`. | Eliminates unnecessary manual prompts during GPU experiments (`partial-present`, `pbo-uploads`, `scissored-clears`, `drawMode`), while still falling back to `Action.Ask` whenever `paint_diff_pct > 2.0%` or `paint_missing_bands > 0`. |

### 2.3 Updated `Metrics.kt` Scoring & Priority Profiles

Add the new metrics to `Metrics.kt` while keeping `totalWeight == 1.0` for every `Priority` profile and adding a new **`HEAVY_WEB` ("Heavy apps like Claude.ai")** priority profile alongside `BALANCED`, `LOADING`, `SMOOTH`, and `BATTERY`:

| Metric | Direction | `BALANCED` | `LOADING` | `SMOOTH` | `BATTERY` | `HEAVY_WEB` |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| `script_ms` | Lower | 0.10 | 0.12 | 0.05 | 0.08 | 0.12 |
| `spa_boot_ms` | Lower | 0.12 | 0.18 | 0.05 | 0.08 | 0.22 |
| `spa_stream_p95` | Lower | 0.08 | 0.05 | 0.10 | 0.05 | 0.18 |
| `spa_nav_ms` | Lower | 0.06 | 0.08 | 0.05 | 0.04 | 0.14 |
| `load_warm_ms` | Lower | 0.07 | 0.14 | 0.03 | 0.05 | 0.08 |
| `bf_restore_ms` | Lower | 0.05 | 0.10 | 0.04 | 0.04 | 0.06 |
| `layout_ms` | Lower | 0.06 | 0.06 | 0.05 | 0.05 | 0.06 |
| `fps_css` | Higher | 0.06 | 0.03 | 0.10 | 0.04 | 0.02 |
| `fps_blur` | Higher | 0.06 | 0.03 | 0.10 | 0.04 | 0.02 |
| `fps_clips` | Higher | 0.08 | 0.04 | 0.12 | 0.05 | 0.02 |
| `scroll_gap_p95` | Lower | 0.08 | 0.04 | 0.12 | 0.06 | 0.03 |
| `img_scroll_p95` | Lower | 0.05 | 0.04 | 0.08 | 0.04 | 0.02 |
| `input_p95` | Lower | 0.08 | 0.04 | 0.08 | 0.05 | 0.03 |
| `cpu_ms` | Lower | 0.05 | 0.05 | 0.03 | 0.31 | 0.00 |

**Hard Guards (non-negotiable rejections regardless of score):**
- `compat_pass` must be `>= baseline.compat_pass` (zero regressions across all 40 checks).
- `gl_ok == 1` (if baseline had `gl_ok == 1`).
- `paint_ok == 1` (automated pixel check passes, or owner explicitly confirms visual check).
- `mem_total_pss_mb <= baseline + 50 MB` **and** `mem_gpu_pss_mb <= baseline_gpu + 35 MB` (protects the 2 GB MT8168B from GPU-process bloat triggering Android's LMKD).
- `vid60_drop_pct <= 5.0%` for video-mode experiments (prevents adopting a video renderer that drops frames on 60 fps playback).

---

## 3. Expanded Experiment Catalog (`Catalog.kt` — `VERSION = 3`)

Every Gecko preference below has been **directly verified present** in GeckoView 162's `lib/armeabi-v7a/libxul.so` from `kestrel-g-0.3.0-alpha151.apk`. Preferences verified absent (`javascript.options.mem.gc_max_empty_chunk_count`, `javascript.options.mem.high_water_mark`, `content.notify.interval`, `gfx.webrender.vulkan`, `network.http.rcwn.enabled`, `image.multithreaded_decoding.limit`) are intentionally excluded.

### 3.1 Bug Fix in Existing Catalog (`Catalog.kt:62`)

- **Fix `jitoff`:** Change `javascript.options.baselinejit.offthread_compilation_strategy` from `"0"` (which **disables** OMT baseline compilation) to `"3"` (eager + on-demand off-thread baseline compilation) and add a second candidate `"1"` (on-demand only) so Auto-tune compares Gecko 162's default (`2`) against `1` and `3` on `spa_heavy.html` and `js.html`.

### 3.2 New Verified Experiments to Add (`Catalog.kt` v3)

| ID | Category | Pref / App Setting | Candidate Value(s) vs Default | Visual Check? | Target Bottleneck |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **`jitoff_all`** | Script / `claude.ai` | `javascript.options.baselinejit.offthread_compilation_strategy` | `"3"` (eager + on-demand OMT) vs `"2"` | No | Faster heavy SPA boot & first interaction on 4-core A53. |
| **`js_bc_eager`** | Script / Cache | `dom.script_loader.bytecode_cache.strategy` | `"-1"` (eager save on 1st load) vs `"0"` (default) | No | Eliminates re-parsing large `claude.ai` JS bundles on repeat visits (`load_warm_ms`, `spa_boot_ms`). |
| **`js_delaz_conc`** | Script / `claude.ai` | `dom.script_loader.delazification.strategy` | `"1"` (concurrent depth-first) vs `"0"` | No | Overlaps JS function parsing on idle A53 cores during large SPA load. |
| **`gc_slice_8`** | Script / GC | `javascript.options.mem.gc_incremental_slice_ms` | `"8"` and `"3"` vs `"5"` (default) | No | Tests whether shorter (3 ms) or longer (8 ms) GC slices reduce `spa_stream_p95` and `input_p95` jank. |
| **`stylo_2`** | Layout / CPU | `layout.css.stylo-threads` | `"2"` vs `"-1"` (auto) | No | Limits parallel CSS threads to 2 of 4 A53 cores so main thread & GPU compositor aren't starved. |
| **`wr_partial`** | GPU / Drawing | `gfx.webrender.max-partial-present-rects` + `gfx.webrender.allow-partial-present-buffer-age` | `"1"` + `"true"` vs `"0"` + `"false"` (hardcoded off in `GeckoPrefs.kt`) | **Yes (auto pixel check)** | Re-enables Mali-G52 partial-present dirty-rect rendering; big win for static pages, typing, and `claude.ai` token streaming. |
| **`wr_pbo_on`** | GPU / Drawing | `gfx.webrender.pbo-uploads` | `"true"` vs `"false"` (hardcoded off in `GeckoPrefs.kt`) | **Yes (auto)** | Async PBO texture uploads on Mali-G52; reduces `img_scroll_p95` and GPU thread stalls. |
| **`wr_scissored`** | GPU / Drawing | `gfx.webrender.scissored-cache-clears.enabled` | `"true"` vs `"false"` | **Yes (auto)** | Reduces Mali-G52 tile-buffer clear bandwidth during scrolling and animations. |
| **`wr_batch_tex`** | GPU / Drawing | `gfx.webrender.batched-texture-uploads` | `"true"` vs `"false"` | **Yes (auto)** | Batches small glyph/icon uploads; can cut GL driver overhead on 32-bit `armeabi-v7a`. |
| **`wr_shader_disk`** | GPU / Startup | `gfx.webrender.program-binary-disk` + `gfx.webrender.precache-shaders` | `"true"` + `"false"` (disk cache on, cold precache off) vs `"true"` + `"true"` | No | Resolves the current `DrawTrial.kt` vs `gecko-prefs.txt` contradiction; tests cold startup vs first-frame jank. |
| **`wr_tile_512`** | GPU / RAM | `gfx.webrender.picture-tile-width` + `gfx.webrender.picture-tile-height` | `"512"` + `"512"` vs `"1024"` + `"512"` | **Yes (auto)** | Smaller picture cache tiles better match the 600 px tablet width and reduce GPU PSS. |
| **`apz_dp_30s`** | RAM / GPU | `apz.displayport_expiry_ms` | `"30000"` (30 s) vs `"180000"` (3 min) | No | Reclaims GPU-process displayport tiles sooner (currently GPU PSS reaches 164–193 MB on 2 GB tablet). |
| **`bfcache_4`** | Cache / RAM | `browser.sessionhistory.max_total_viewers` | `"4"` and `"2"` vs `"-1"` (auto) | No | Balances instant `bf_restore_ms` against content-process PSS on 2 GB RAM. |
| **`img_defer`** | Images / Load | `image.decode.defer_if_not_visible` | `"true"` vs `"false"` | No | Defers off-screen image decode to speed up initial page load and cut peak RAM. |
| **`img_surf_2`** | Images / RAM | `image.mem.surfacecache.size_factor` | `"2"` vs `"4"` (default) | No | Halves decoded image surface cache cap to prevent LMKD kills during heavy image scrolling. |
| **`canvas_acc_cap`** | GPU / RAM | `gfx.canvas.accelerated.cache-size` | `"64"` (MB) vs `"128"` / default | No | Caps accelerated 2D canvas cache on Mali-G52 while preserving `compat_pass`. |
| **`net_buf_32k`** | Network / Load | `network.buffer.cache.size` + `network.buffer.cache.count` | `"32768"` + `"24"` vs `"16384"` + `"24"` | No | Tests GeckoView's 16 KB buffer cap vs Firefox's 32 KB buffer on throttled `/net/` loads. |
| **`net_spec_6`** | Network / Preload | `network.http.speculative-parallel-limit` | `"6"` vs `"20"` (or `"0"`) | No | Prevents 20 parallel speculative sockets from saturating a 5 Mbit/s phone hotspot while keeping preconnect gains. |
| **`paint_delay_0`** | Page Load | `nglayout.initialpaint.delay` | `"0"` vs `"250"` (or default) | No | Tests whether immediate first paint improves perceived `spa_boot_ms` / `load_cold_ms` without layout thrash. |
| **`vid_pic_mode`** | Video Quality | App setting `videoPicture` (`VideoPicture.kt`) | `VideoPicture.OWN` (`GlPicture` GPU-bilinear) vs `VideoPicture.SHARP` (`TextureView`) vs `VideoPicture.AUTO` vs `VideoPicture.SMOOTH` (`SurfaceView`) | **Yes (VideoBenchHarness)** | Directly benchmarks sharpness vs 30/60 fps smoothness on this tablet's display scaler + Mali-G52. |

**Note on `OptimizerApply.kt`:** Because `OptimizerApply.parseEngine` filters every pref through `Catalog.engineNames()` and `Catalog.settingKeys()`, adding these entries to `Catalog.kt` automatically enforces the allowlist and rollback safety without weakening the security boundary.

---

## 4. Runner, Telemetry & Statistical Engine Upgrades

### 4.1 Wire Existing Kestrel Telemetry into `OptimizerActivity` & `OptimizerRunner`

Kestrel already has production-tested hardware monitors in `app.kestrel.browser.diag` (`ProcMem`, `CpuMeter`, `Health.watchFrames(window)`, `PageTimes`). Wire them directly into Auto-tune so every benchmark sample captures full system telemetry:

1. **Per-process memory (`ProcMem`):** Replace the single summed `readMemMb()` in `OptimizerRunner.kt:380-383` with a structured per-process snapshot taken **before** and **after** each sample:
   - `parent_pss_mb`, `content_pss_mb`, `gpu_pss_mb`, `media_pss_mb`, `total_pss_mb`
   - `app_java_heap_used_mb`, `app_java_heap_max_mb` (from `Runtime.getRuntime()`)
   - `sys_mem_avail_mb`, `sys_mem_free_mb`, `sys_swap_used_mb` (from `/proc/meminfo`)
2. **Per-process CPU & clock/thermal trace:** Record at the start and end of each sample:
   - Per-process `utime + stime` ticks (parent, content, GPU) from `/proc/<pid>/stat` so we can separate JS main-thread CPU from WebRender GPU-process CPU.
   - CPU frequency from `/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq` (gracefully `null` on Android 16 if SELinux blocks sysfs read).
   - `PowerManager.currentThermalStatus` (API 29+), `BatteryManager.EXTRA_TEMPERATURE` (tenths of °C), and `BatteryManager.EXTRA_LEVEL`.
3. **Window `FrameMetrics` (`OptimizerActivity`):** Register `Window.OnFrameMetricsAvailableListener` on a dedicated `HandlerThread("opt-frames")` during `anim`, `scroll`, `img_scroll`, `spa_heavy`, and `VideoBenchHarness`, aggregating:
   - Frame count, `p50`, `p90`, `p95`, `p99`, `max` total duration (ms)
   - Jank buckets: `> 17 ms`, `> 33 ms`, `> 50 ms`, `> 100 ms`
   - Worst-frame phase breakdown: `layout_measure_ms`, `draw_ms`, `sync_ms`, `command_issue_ms`, `swap_buffers_ms`.
4. **Real-world daily browsing snapshot (`PageTimes` + `Health`):** At the end of a run (or via a standalone **"Export Diagnostics Now"** button), attach an **anonymized, domain-aggregated** (never private tabs, never query strings or full URLs — host + path-depth bucket only, or opt-in domain list) summary of recent real-world page loads from `PageTimes` (e.g., `claude.ai`, `google.com`, top 15 visited hosts: count, median FCP, median DCL, median full load, blocked-request count, OOM/process-kill count). This lets Claude, Muse, and Gemini directly compare synthetic `spa_heavy.html` numbers against real `claude.ai` load times on the same hardware.

### 4.2 Thermal & Clock-Stability Guard (`Machine.kt` / `OptimizerRunner.kt`)

On a fanless MT8168B tablet, a 60–75 minute run can warm the SoC and cause thermal throttling mid-run, skewing later experiments:

- **Pre-sample cooldown check:** Before starting a sample, if `currentThermalStatus >= THERMAL_STATUS_MODERATE` (API 29+) or `batteryTempC >= 40.0`, pause 30 seconds (up to 3 retries) and log `cooldown_sec` in the step metadata.
- **Warm-up isolation:** Run a 1-second unrecorded warm-up pass on `js.html` / `spa_heavy.html` after each process restart before starting sample 1 so shader/JIT cold-start noise doesn't contaminate only the first page.
- **Run Modes in `OptimizerActivity` preflight:**
  1. **Quick Real-World Profile (~12 min):** Runs baseline + top 6 highest-impact experiments (`spa_heavy`, `cache_bf`, `wr_partial`, `wr_pbo_on`, `jitoff_all`, `vid_pic_mode`) — ideal for rapid iteration after a Claude Code PR.
  2. **Full Auto-Tune (~65–80 min):** Runs the complete `Catalog v3` sweep with interleaved baselines and combined validation.
  3. **Baseline + Video + Real-World Diagnostic Snapshot (~3 min, zero restarts):** Runs the full v2 benchmark suite once on current settings + `VideoBenchHarness` + exports the complete AI diagnostic log immediately, so the owner can capture a before/after snapshot for any manual code change without running a full sweep.

---

## 5. Comprehensive AI-Ready Diagnostic Log Format (`kestrel-autotune` v2)

To make the output maximally useful when uploaded to **Claude, Muse, and Gemini**, Auto-tune should generate **two paired files** (plus an optional single-file combined Markdown report with embedded JSON appendix) and expose a **"Save / Share AI Report"** button on `OptimizerActivity` using Android's `ACTION_CREATE_DOCUMENT` (saves directly to `Downloads/kestrel-autotune-YYYYMMDD-HHMM.md` / `.json` with zero storage permissions needed on API 29–36) and `ACTION_SEND` (`FileProvider`).

### 5.1 Structured JSON Schema (`kind: "kestrel-autotune"`, `version: 2`)

```json
{
  "kind": "kestrel-autotune",
  "version": 2,
  "generated_at": "2026-12-11T22:15:00Z",
  "app": {
    "version_name": "0.3.0-alpha152",
    "version_code": 152,
    "git_sha": "9f99a55e",
    "geckoview_version": "162.0...",
    "abi": "armeabi-v7a",
    "run_mode": "full",
    "priority": "HEAVY_WEB",
    "duration_min": 68.4
  },
  "device": {
    "model": "MT8168B Tablet",
    "manufacturer": "...",
    "sdk": 29,
    "soc_hardware": "mt8168",
    "cores": 4,
    "cpu_max_khz": 2001000,
    "ram_total_mb": 1956,
    "low_ram_device": true,
    "screen_px": "600x973",
    "density_dpi": 170,
    "refresh_hz": 60.0,
    "gl_renderer": "Mali-G52 MC2",
    "gl_version": "OpenGL ES 3.2 ...",
    "gl_extensions_key": ["GL_EXT_buffer_storage", "GL_KHR_partial_update"],
    "hw_video_decoders": [
      {"mime": "video/avc", "name": "OMX.MTK.VIDEO.DECODER.AVC", "max_w": 1920, "max_h": 1080, "max_fps": 60},
      {"mime": "video/x-vnd.on2.vp9", "name": "OMX.MTK.VIDEO.DECODER.VP9", "max_w": 1920, "max_h": 1080, "max_fps": 30}
    ],
    "network_type": "wifi",
    "power_save": false,
    "plugged": true
  },
  "active_config_before": {
    "app_settings": {"drawMode": 1, "videoPicture": 0, "a11y": 0},
    "gecko_prefs_applied": {"gfx.webrender.max-partial-present-rects": "0"},
    "gecko_prefs_readback": {"gfx.webrender.max-partial-present-rects": "0"}
  },
  "active_config_after": {
    "app_settings": {},
    "gecko_prefs_applied": {},
    "gecko_prefs_readback": {}
  },
  "baseline_summary": {
    "samples": 5,
    "medians": {"spa_boot_ms": 1420.5, "script_ms": 812.0, "load_warm_ms": 210.4, "bf_restore_ms": 38.2},
    "mad": {"spa_boot_ms": 24.1, "script_ms": 14.3},
    "proc_mem_mb": {"parent": 58, "content": 112, "gpu": 168, "media": 12, "total": 350, "java_heap_used": 14.2, "sys_avail": 490},
    "frame_metrics": {"p50_ms": 9.4, "p95_ms": 21.8, "p99_ms": 44.2, "over_17ms_pct": 8.4, "over_33ms_pct": 1.9, "over_50ms_pct": 0.4},
    "compat": {"passed": 39, "total": 40, "failed": ["av1-decode"]},
    "paint_check": {"ok": 1, "missing_bands": 0, "diff_pct": 0.0}
  },
  "video_bench": {
    "smooth_surfaceview": {"fps30": 30.0, "drop30_pct": 0.0, "fps60": 59.4, "drop60_pct": 0.8, "win_late60_pct": 1.2, "sharpness": 142.3},
    "sharp_textureview":  {"fps30": 29.8, "drop30_pct": 0.2, "fps60": 31.2, "drop60_pct": 46.5, "win_late60_pct": 94.1, "sharpness": 218.7},
    "own_glpicture":      {"fps30": 30.0, "drop30_pct": 0.0, "fps60": 58.6, "drop60_pct": 1.4, "win_late60_pct": 2.1, "gl_draw_p95_ms": 4.8, "sharpness": 217.9}
  },
  "decisions": [
    {
      "id": "wr_partial",
      "verdict": "KEPT",
      "score_delta_pct": 6.42,
      "noise_floor_pct": 3.0,
      "reason": "improved spa_stream_p95 (-18.4%) and scroll_gap_p95 (-11.2%); paint_ok=1; gpu_pss -14 MB",
      "metric_deltas_pct": {"spa_stream_p95": -18.4, "scroll_gap_p95": -11.2, "cpu_ms": -7.1},
      "mem_delta_mb": {"total": -14, "gpu": -14, "content": 0},
      "compat_failed": []
    }
  ],
  "steps": [
    {
      "seq": 1,
      "kind": "exp",
      "id": "wr_partial",
      "sample": 1,
      "ok": true,
      "started_at": "2026-12-11T21:14:02Z",
      "duration_sec": 42.1,
      "cooldown_sec": 0,
      "thermal_start": 0,
      "thermal_end": 1,
      "battery_temp_c": 34.8,
      "battery_pct": 98,
      "cpu_freq_khz_start": 2001000,
      "cpu_freq_khz_end": 2001000,
      "proc_mem_mb": {"parent": 56, "content": 110, "gpu": 154, "total": 320, "sys_avail": 520},
      "proc_cpu_ms": {"parent": 310, "content": 1840, "gpu": 620},
      "frame_metrics": {"p50_ms": 8.9, "p95_ms": 16.4, "p99_ms": 28.1, "over_17ms_pct": 4.2, "worst_phase": "sync=9ms"},
      "metrics": {},
      "note": ""
    }
  ],
  "combined_validation": {
    "vs_baseline_score_pct": 14.8,
    "kept_ids": ["wr_partial", "jitoff_all", "js_bc_eager", "apz_dp_30s", "vid_pic_mode"],
    "metric_deltas_pct": {},
    "mem_delta_mb": {}
  },
  "real_world_telemetry": {
    "window_days": 7,
    "total_loads": 248,
    "oom_content_kills": 3,
    "top_hosts": [
      {"host": "claude.ai", "loads": 42, "fcp_med_ms": 1680, "load_med_ms": 3920, "blocked_med": 4},
      {"host": "google.com", "loads": 65, "fcp_med_ms": 490, "load_med_ms": 1140, "blocked_med": 2}
    ]
  }
}
```

### 5.2 Companion AI-Readable Markdown Digest (`OptMarkdownReport.kt`)

Alongside `last.json`, generate `last-report.md` in `:core` (`OptMarkdownReport.kt`, pure Kotlin, JVM-tested) so the owner can upload a **single `.md` file** (or both `.md` + `.json`) to Claude, Muse, or Gemini without any preprocessing:

1. **Header & Hardware Fingerprint:** Device, SoC, RAM, GPU (`GL_RENDERER`), GeckoView version, active `drawMode` & `videoPicture`, thermal/battery summary.
2. **Executive Scoreboard Table:** Baseline vs Final Combined Validation across every scored metric (`%` delta, absolute ms/fps delta, per-process PSS delta).
3. **Experiment Verdict Table:** Every tested experiment sorted by `score_delta_pct`, showing verdict (`KEPT` / `REJECTED` / `GUARD_FAIL`), top 3 moved metrics, RAM delta, and rejection reason.
4. **Video Renderer Comparison Table:** `SurfaceView` vs `TextureView` vs `GlPicture` (`VideoPicture.OWN`) side by side on 30 fps and 60 fps clips (FPS, dropped %, window late %, `GlPicture` draw p95, sharpness score).
5. **Compatibility & Paint-Integrity Audit:** Any failed checks out of 40, `gl_ok`, and automated `paint_check` results.
6. **Real-World Browsing Correlation:** Top hosts from `PageTimes` (e.g., `claude.ai`) + content-process kill counts + `TrimGate` events.
7. **Thermal & Drift Integrity Check:** Start baseline vs end baseline drift `%`, max battery temperature, and any throttled steps.
8. **Embedded Compact JSON Block (optional toggle):** Or exported alongside as `kestrel-autotune-YYYYMMDD-HHMM.json` for programmatic diffing across alpha releases.

---

## 6. Phased Implementation Roadmap & Acceptance Tests for Claude Code

Implement in four small, independently testable PRs so every stage compiles, passes `:core:test`, passes `web-tests/bench.test.js`, and passes `tools/check-gecko-prefs.sh`:

### Phase 1: Fix `jitoff` Bug + Telemetry + Export Infrastructure
- **Files:**
  - `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt` — Fix `jitoff` (`"0"` → `"3"`), bump `VERSION = 3` (keep old IDs backward-compatible in `history.txt`).
  - `geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt` — Replace `readMemMb()` with per-process `ProcMem` snapshot, per-process `/proc/<pid>/stat` CPU ticks, `scaling_cur_freq`, `PowerManager.currentThermalStatus`, and battery temp; add pre-sample thermal cooldown guard.
  - `geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerActivity.kt` — Wire `Window.OnFrameMetricsAvailableListener` during active samples; add **"Save AI Report (.md + .json)"** (`ACTION_CREATE_DOCUMENT`) and **"Share AI Report"** (`ACTION_SEND`) buttons on the report screen and preflight screen (for the last run), plus **"Quick Baseline Snapshot (3 min)"** mode.
  - `core/src/main/kotlin/app/kestrel/core/optimizer/Report.kt` + new `OptMarkdownReport.kt` — Upgrade JSON schema to `version: 2` and emit the structured Markdown digest.
- **Verification:** `./gradlew :core:test` (new `OptReportV2Test` validating JSON + Markdown generation) and `./gradlew :geckoapp:assembleDebug`.

### Phase 2: Realistic Daily-Browsing Benchmarks (`assets/bench/` v2)
- **Files:**
  - `geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/BenchServer.kt` — Add `/c/` cacheable route (`ETag` + `304`), `/net/` throttled hotspot route, and dynamically generated `/c/spa_bundle.js`.
  - `geckoapp/src/main/assets/bench/spa_heavy.html` — New `claude.ai`-style streaming SPA + DOM diff + GC benchmark (ES5).
  - `geckoapp/src/main/assets/bench/cache_bf.html` & `cache_bf2.html` — New cold/warm/bfcache benchmark (ES5).
  - `geckoapp/src/main/assets/bench/img_scroll.html` — New image-heavy lazy-load scroll benchmark (ES5).
  - `geckoapp/src/main/assets/bench/compat.html` — Expand from 26 to 40 real-world compatibility checks (ES5).
  - `core/src/main/kotlin/app/kestrel/core/optimizer/Metrics.kt` — Add new metrics, `HEAVY_WEB` priority profile, and per-process GPU PSS guard.
  - `web-tests/bench.test.js` — Add headless Chromium tests for all new bench pages with `?fast=1`.
- **Verification:** `node web-tests/bench.test.js` + `./gradlew :core:test` (`OptimizerSimTest` updated for new metrics and `HEAVY_WEB` weights).

### Phase 3: Expanded `Catalog v3` + Automated Paint-Glitch Detector
- **Files:**
  - `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt` — Add the verified GeckoView 162 experiments from Section 3.2 (GPU fast paths, bytecode/delazification, Stylo threads, displayport expiry, bfcache, image decode/cache, network buffer/speculative limit, initialpaint delay).
  - `geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/PaintCheck.kt` *(New)* — Calls `GeckoView.capturePixels()` on `text.html`, runs row-band ink coverage + solid-block + baseline diff checks on a background thread; only triggers `Action.Ask` if automated check flags a possible glitch.
  - `core/src/main/kotlin/app/kestrel/core/optimizer/Machine.kt` — Support `RunMode.QUICK` (~12 min), `RunMode.FULL` (~70 min), and `RunMode.SNAPSHOT` (~3 min).
- **Verification:** Run `tools/check-gecko-prefs.sh` against the GeckoView 162 AAR/APK to guarantee 100% of `Catalog v3` prefs exist; run `:core:test` (`OptimizerPartsTest`, `OptimizerSimTest`).

### Phase 4: Native Video Renderer Benchmark (`VideoBenchHarness`) + Real-World Telemetry Correlation
- **Files:**
  - `geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/VideoBenchHarness.kt` *(New)* — Instantiates `ExoPlayer` + `PictureSurface` inside `OptimizerActivity`'s overlay container; tests `VideoPicture.SMOOTH` (`SurfaceView`), `VideoPicture.SHARP` (`TextureView`), and `VideoPicture.OWN` (`GlPicture`, guarded by `Build.VERSION.SDK_INT <= VideoPicture.OWN_MAX_SDK`) on a bundled 4-second 720p30 + 720p60 high-detail test clip; logs decoded FPS, dropped frames, window `FrameMetrics` late %, `GlPicture.stats`, and optional `PixelCopy` edge-sharpness score.
  - `geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt` — Attach anonymized host-level `PageTimes` + `Health` summary (strictly excluding private tabs and URL paths/queries) to `OptReport` v2.
- **Verification:** Run Quick Snapshot mode on the MT8168B tablet (API 29) and Galaxy A15 5G (API 36), verify `kestrel-autotune-*.md` and `.json` export cleanly via Android's document picker, and upload the first v2 report to Claude, Muse, and Gemini for the next optimization cycle.
