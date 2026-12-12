# Kestrel G Auto-Tune Review & Optimization Plan (`0.3.0-alpha155`)

**Reviewed runs:**
- **STANDARD (`20261212-041754`):** 45.8 min active, 46 starts (17 BASE, 28 ok ARM, 1 FAILED ARM), 4 screening rounds, `BALANCED` priority, Video Lab included.
- **SNAPSHOT (`20261212-031446`):** 3.7 min active, 3 BASE starts, Video Lab included.

**Hardware:** MediaTek MT8168B (4× Cortex-A53 @ 2001 MHz), Mali-G52 MC2, 600×973 @ 170 dpi (~66.3 Hz panel), 1954 MB RAM (`lowram=true`), Android 10 Go (API 29), 32-bit `armeabi-v7a`, GeckoView 162.0.

---

## Executive Summary: Proven vs. Suspected

| Verdict | Finding | Exact Evidence | Action for Claude Code |
| :--- | :--- | :--- | :--- |
| **PROVEN WIN** | **`GlPicture` (`VideoPicture.OWN`) beats `TextureView` on every metric** | Across both runs (1,195 frames at 60 fps, 602 frames at 30 fps): **0 dropped frames, 0 errors, 0 window redraws**. At 60 fps: `TextureView` had **231/422–425 late window frames (54.4–54.7%)** at **72.5–74.3% CPU**, vs `own GL` at **0 late window frames** and **62.7–66.0% CPU** (draw p90 **7.2–7.3 ms**, 14.5–15.3 ms early). At 30 fps: **37.6–39.5% CPU** vs `TextureView` **50.5–53.0% CPU** (~25% CPU reduction). | Promote `VideoPicture.OWN` to the default for `VideoPicture.AUTO` on `SDK <= 33` (keep existing crash-marker fallback to `SurfaceView`). |
| **PROVEN BUG** | **`wr_optshaders` readback check is inverted / broken** | `engineValues` at start 0 reports `gfx.webrender.use-optimized-shaders = "false"`. Yet when `wr_optshaders` ran (which sets `true`), it failed with: `is true, wanted false`. | Fix the expected-value polarity or pref-application check for `wr_optshaders` in `OptimizerRunner.kt` / `Catalog.kt`. |
| **PROVEN BLIND SPOT** | **34% of `BALANCED` score weight is frozen at the 66 Hz display cap, and 15% is pure noise** | Across 17 BASE starts: `fps_blur` (weight 0.10) is ceilinged at **66.2–66.5 fps** (CV **0.2%**); `scroll_gap_p95` (0.10) is floored at **17.0 ms** on 17/17 starts (CV **0.0%**); `input_p95` (0.14) is floored at **32.0 ms** on 15/17 starts (CV **1.8%**). Meanwhile, `late_pct` (0.05) has **49.7% CV** (1–6 frames in log-space) and `fps_css` (0.10) has a **bimodal 65 vs 44.3 fps bug** (CV **10.6%**). Dropping just `late_pct` + `fps_css` cuts null-pair SD by **>60%** (4.57% → 1.75% unweighted log-SD). | Replace ceilinged/noisy metrics in `Judge.kt` / `Metrics.kt` with already-validated low-noise daily metrics (`app_load_ms` CV 4.0%, `app_render_ms` CV 4.0%, `ramp_fps_64` CV 5.5%) and run daily pages on ARM starts too. |
| **PROVEN RETIREMENT** | **`gcsmall` slows JS/CPU and saves virtually no RAM** | `gain = -2.5%` (`-7.2% .. +2.3%`, `p = 0.905`); `script_ms` +2.7%, `cpu_ms` +2.2%, `mem_mb` only **-0.3%** (-1.4 MB). Even with `fps_css`/`late_pct` removed, it remains **-1.49%**. | Retire `gcsmall` from `Catalog.kt`. |
| **SUSPECTED / UNTESTED** | **Highest-value RAM, startup, and `claude.ai` arms were skipped in STANDARD mode** | `shaders_disk`, `wr_pbo`, `wr_batched`, `wr_scissor`, `wr_tiles512`, `jit3`, `dp_expiry`, `memcache32`, `bfcache4`, `imgcache` were all skipped because STANDARD only tests 8 arms. Notably, `ctx_pss_gpu` is **200–205 MB** (44% of Kestrel's **461 MB** total PSS) while `apz.displayport_expiry_ms = 180000` (3 min) and `program-binary-disk = false` (recompiling all shaders every cold start, `start_ms = 3,459 ms`). | Run an **Overnight** sweep (or targeted batch) after fixing `Judge.kt` weights and enabling daily pages on ARM starts. |

---

## 1. Settings Decisions: What to Ship, What to Retire, What to Keep Testing

*(Answers Section 6, Question 1)*

### 1.1 Ship Now (Proven by Data)

1. **Default video renderer (`core/src/main/kotlin/app/kestrel/core/media/VideoPicture.kt`):**
   - **Change:** Make `VideoPicture.AUTO` select `GlPicture` (`OWN`) on `SDK <= 33` (both `<= 30 fps` and `<= 60 fps`) when the crash marker is clean, falling back to plain `SurfaceView` on any GL failure (the fallback is already implemented in `PictureSurface.kt`).
   - **Data proof (two independent runs, 100% reproducible):**
     - **30 fps:** `own GL` = `30.1 fps`, `0 dropped`, `0 window frames`, `37.6–39.5% CPU`, draw p90 `2.4–2.6 ms`, handed over `33.0–33.6 ms` early. Beats `TextureView` (`50.5–53.0% CPU`, `22–40` late window frames) on both CPU and smoothness while keeping GPU-bilinear sharpness.
     - **60 fps:** `own GL` = `60.1 fps`, `0 dropped`, `0 window frames`, `62.7–66.0% CPU`, draw p90 `7.2–7.3 ms`, handed over `14.5–15.3 ms` early, `0 errors` across 1,195 frames. Eliminates `TextureView`'s **54.4–54.7% late window frames** (`231/422` and `231/425`, plus 2 frames `>33 ms`) and saves ~10% CPU.
   - **Caution:** At 60 fps, `67–71%` of pictures were already waiting when the GL thread finished the previous frame (`paced release: held 600, sent as stock 5`), meaning `own GL` has ~15 ms of headroom but is working hard. Keep the `GlPicture.crashedBefore` guard and keep `VideoPicture.SMOOTH` (`SurfaceView`, `26.8–29.0% CPU`) available in Settings for battery-saver use.

2. **Do NOT change `gecko-prefs.txt` from the 7 scored arms in this run:**
   - **`stylo2` (`+1.1%`, 95% CI `-2.7% .. +5.1%`, `p = 0.211`, MDE `4.1%`):** **Do NOT ship.** Per-metric breakdown shows `layout_ms` was actually `+0.77%` *slower* (`3,362` vs `3,313 ms`), and its apparent `+1.1%` composite gain was an artifact of the `fps_css` 44-fps glitch hitting two adjacent baselines (`BASE i=21: 44.36 fps`, `BASE i=40: 44.20 fps`), inflating `stylo2`'s `fps_css` delta to `+26.6%` and `+34.2%`. Removing `fps_css` and `late_pct` drops `stylo2` to **`-0.17%`**.
   - **`wr_partial` (`+0.4%`, 95% CI `-2.9% .. +3.8%`, `p = 0.371`, MDE `3.6%`):** **Do NOT ship yet, but KEEP in catalog.** Crucially, the owner confirmed **no visual glitches (`wr_partial = true`)**, and `script_ms` improved `-3.7%` while `fps_clips` improved `+1.2%`. Its real payoff is on **partially updating pages** (typing, `claude.ai` token streaming in `app.html`), which were not run on ARM starts. Re-test once `app.html` runs on ARM starts.
   - **`defer_decode` (`+0.5%`, 95% CI `-2.9% .. +3.9%`, `p = 0.346`, MDE `3.6%`):** **Keep current default (`true`).** Note that `engineValues` shows `image.decode.defer_if_not_visible = "true"` already, so `defer_decode` tested toggling it to **`false`**! Turning it `false` showed `+0.5%` (noise; `feed.html` wasn't even run on ARM starts). Keep `true` in `gecko-prefs.txt` and only re-test once `feed.html` is measured on ARM starts.
   - **`shaders_lazy` (`-0.1%`, 95% CI `-3.4% .. +3.3%`, `p = 0.546`, MDE `3.6%`):** **Do NOT ship standalone.** Saved only ~1.7% on `start_ms` (~60 ms) when `program-binary-disk = false`. Pair it with `shaders_disk` (`program-binary-disk = true`) in a combined arm so compiled shaders persist across restarts.

### 1.2 Retire from `Catalog.kt`

| Arm ID | Why Retire |
| :--- | :--- |
| **`gcsmall`** | Proven negative trend (`-2.5%`, `p = 0.905`; `-1.49%` even after removing noise artifacts), raises `script_ms` (+2.7%) and `cpu_ms` (+2.2%), and saves only **1.4 MB** (`-0.3%`) of PSS. |
| **`scroll0` & `scroll2`** *(retire from automated scoring, or keep manual-only)* | Both centered near 0% (`-0.7%`, MDE `6.3%`; `-0.2%`, MDE `3.6%`) because `scroll_gap_p95` is pinned at `17.0 ms` on 100% of baselines (`CV = 0.0%`). Until `scroll.html` measures checkerboarding/blank-edge frames, Auto-tune cannot distinguish scroll-feel presets. |
| **`hw1`, `bytecode`, `dither`, `gcpar`** *(already active in base)* | Keep in `Catalog.kt` only if you want Auto-tune to work on fresh installs/other devices; otherwise skip them earlier before the 8-arm cap (they currently count in `skipped=6`, which is fine, just confirm they don't eat into the 8-arm STANDARD quota). |

---

## 2. Context, Thermal, Clock & Memory Drift Analysis

*(Answers Section 6, Question 2)*

1. **Zero thermal throttling occurred during the 46-minute run:**
   - `ctx_thermal = 0` on all 45 starts.
   - `ctx_battery_c` stayed in a tight **34.6–36.3°C** band (battery drained 75% → 67%, unplugged).
   - No late-run slowdown occurred: `layout_ms` was `3,383 ms` at `i=0` and `3,255 ms` at `i=45`; `app_load_ms` was `3,521 ms` at `i=0` and `3,295 ms` at `i=45`.

2. **The `ctx_cpu0..3_mhz = 850–1125 MHz` readings on ARM starts are a sampling-timing artifact, NOT throttling:**
   - **0/17 BASE starts** had any core `< 2001 MHz`, whereas **19/28 ARM starts** had cores at `850–1125 MHz`.
   - **Cause:** BASE starts run the 4 daily-browsing pages (`daily_s = 25.4–26.2 s`, ending on `ramp.html` which saturates all 4 cores at 2001 MHz right before `ctx_cpu*_mhz` is read at `ctx_engine_s ≈ 74 s`). ARM starts stop after `gl.html` (`ctx_engine_s ≈ 48 s`), which is light enough for the MT8168B DVFS governor to drop clocks to 850–1125 MHz right as `ctx_cpu*_mhz` is sampled.
   - **Fix in `OptimizerRunner.kt`:** Sample `ctx_cpu*_mhz` during the active benchmark (e.g., right after `layout.html` or `js.html`), or sample min/max across pages, so ARM and BASE clock telemetry are apples-to-apples.

3. **Steady +14–18 MB PSS creep across the 45-minute run, dominated by GPU process (200–205 MB):**
   - Across the 17 BASE starts: total `mem_mb` crept from **453.4 MB** (`i=0`) to **471.0 MB** (`i=43`) / **467.1 MB** (`i=45`):
     - `ctx_pss_gpu`: **200.4 → 204.8 MB** (44% of total browser RAM!)
     - `ctx_pss_parent`: **146.7 → 152.6 MB** (+5.9 MB)
     - `ctx_pss_other`: **21.8 → 25.3 MB** (+3.5 MB)
     - `ctx_pss_tab`: **84.6 → 88.8 MB** (flat/noisy)
   - `ctx_avail_mb` stayed healthy (**776.7–930.8 MB** free), so no LMKD pressure affected this run, but **461 MB total PSS** leaves thin headroom when real users open multiple heavy tabs (like `claude.ai`) on a 2 GB tablet. Testing `dp_expiry` (15 s vs 180 s), `memcache32` (32 MB vs 64 MB), `wr_tiles512`, and `bfcache4` is high-priority for RAM stability.

4. **The `fps_css` ~44.3 fps anomaly is NOT caused by heat, low memory, or CPU clocks:**
   - Occurred on 5 starts across both runs: `BASE i=21 (44.36)`, `BASE i=40 (44.20)`, `ARM gcsmall i=36 (44.24)`, `ARM shaders_lazy i=42 (44.64)`, `SNAP BASE i=0 (45.29)`.
   - Notice that `BASE i=21`, `BASE i=40`, and `SNAP BASE i=0` all had `ctx_cpu0..3_mhz = 2001 MHz`, `thermal = 0`, `temp = 34.9–36.0°C`, and **`late_a = 0.0%`** (`gap_a = 38–44 ms`, never >50 ms).
   - **Mechanism:** `44.3 fps` is **exactly 2/3 of the panel's 66.3 Hz refresh rate** (1 missed vsync every 3rd frame). Because `anim.html` Arm A runs right at the boundary of 1 vsync (15.1 ms), minor Gecko/SurfaceFlinger phase drift locks it into a 2-on/1-off cadence for the entire 3-second window, creating a **-32% cliff** in `fps_css` that wrecks statistical power.

---

## 3. Untestable, Failed & Skipped Settings — and How to Fix Them

*(Answers Section 6, Question 3)*

1. **`wr_optshaders` — `FAILED` (`gfx.webrender.use-optimized-shaders is true, wanted false`):**
   - **Why it failed:** `engineValues` proves the baseline value is `"false"`. When `wr_optshaders` ran to test `"true"`, the engine *did* apply `"true"`, yet the verification step asserted `wanted false`!
   - **Fix:** Inspect `Catalog.kt` and `OptimizerRunner.kt`'s pref-readback verifier for `wr_optshaders`. Likely either the arm definition in `Catalog.kt` is accidentally toggling/inverting the target value or comparing against the baseline snapshot instead of the arm's target value.

2. **13 high-value arms skipped by STANDARD's 8-arm cap:**
   - The most promising untested settings for this tablet were **all skipped**:
     - **Startup & GPU speed:** `shaders_disk` (`gfx.webrender.program-binary-disk=true`), `wr_pbo` (`gfx.webrender.pbo-uploads=true`), `wr_batched` (`gfx.webrender.batched-texture-uploads=true`), `wr_scissor` (`gfx.webrender.scissored-cache-clears.enabled=true`), `wr_tiles512`, `wrpaths`.
     - **Heavy SPA / `claude.ai` speed:** `jit3` (`javascript.options.baselinejit.offthread_compilation_strategy=3`).
     - **2 GB RAM / GPU PSS reduction:** `dp_expiry` (`apz.displayport_expiry_ms=15000`), `memcache32` (`browser.cache.memory.capacity=32768`), `bfcache4` (`browser.sessionhistory.max_total_viewers=4`), `imgcache`, `noprelaunch`.
   - **Fix:**
     1. Re-rank `Catalog.kt`'s priority order so the 8 STANDARD slots test the highest-impact unverified arms first: `shaders_disk`, `wr_pbo`, `wr_scissor`, `wr_batched`, `jit3`, `dp_expiry`, `wr_tiles512`, `wr_optshaders` (once fixed).
     2. Add a **multi-run rotation** (or "Continue untested arms" flag) using `history.txt` so running STANDARD twice covers 16 arms instead of re-picking the same 8 inconclusive ones.
     3. Notice `STANDARD` only used **45.8 min of its 130 min budget**! It stopped at 4 rounds with 84 minutes unused — you can safely either test **12–14 arms** in STANDARD or run **6 rounds** (cutting MDE by ~20%) within the existing 130-minute budget.

3. **Daily-browsing pages (`app`, `cache`, `feed`, `ramp`) were skipped on all ARM starts:**
   - Because `app_load_ms` (3,425 ms), `cache_warm_ms` (234 ms), `bf_back_ms` (241 ms), `feed_decode_ms` (75 ms), and `ramp_fps_64` (29.4 fps) only ran on BASE starts, arms like `wr_partial`, `defer_decode`, `jit3`, `bfcache4`, and `memcache32` have **no way to show their actual effect** in STANDARD mode.
   - **Fix:** Run `app.html`, `cache.html`, `feed.html`, and `ramp.html` on **every ARM start** in STANDARD mode too (+25.5 s per start; with 84 minutes of unused budget in the 130 min window, this easily fits!).

---

## 4. New GeckoView 162.0 Preferences Worth Adding to `Catalog.kt`

*(Answers Section 6, Question 4 — every pref below is verified present in GeckoView 162's `lib/armeabi-v7a/libxul.so` from `kestrel-g-0.3.0-alpha151.apk`)*

| Proposed Arm ID | Exact GeckoView 162.0 Pref & Value | Why It Matters on MT8168B | Benchmark Page & Metric That Shows It |
| :--- | :--- | :--- | :--- |
| **`delaz_conc`** | `dom.script_loader.delazification.strategy = 1` *(vs default `0`)* | Enables concurrent depth-first JS delazification on idle A53 cores while parsing large ES module graphs (directly targets `claude.ai` boot). | `app.html` → `app_load_ms` (240 ES modules, CV 4.0%). |
| **`gc_slice_3`** | `javascript.options.mem.gc_incremental_slice_ms = 3` *(vs default `5`)* | Shorter 3 ms incremental GC slices leave more of the 15.1 ms frame budget for DOM/style updates during live text streaming and typing. | `app.html` → `stream_late_pct`, `stream_gap_max` (currently 159 ms!), `app_type_p95`. |
| **`shaders_combo`** | `gfx.webrender.program-binary-disk = true` **AND** `gfx.webrender.precache-shaders = false` | Currently `program-binary-disk = false` + `precache-shaders = true` forces full shader recompilation on every cold start (`start_ms = 3,459 ms`). Testing both together measures warm-disk-cache startup vs lazy compilation. *(Requires 1 warm start before measuring `start_ms`.)* | `start_ms` (measured on 2nd start after disk cache populates) + `text.html` visual check. |
| **`canvas_cap64`** | `gfx.canvas.accelerated.cache-size = 64` *(MB, vs default)* | Caps GPU-accelerated 2D canvas cache inside the 203 MB GPU process on 2 GB RAM without disabling acceleration. | `ctx_pss_gpu`, `mem_mb`, `compat_pass` (canvas-2d-text). |
| **`paint_delay0`** | `nglayout.initialpaint.delay = 0` *(ms, vs default `250`)* | Removes Gecko's 250 ms first-paint holdback so content paints as soon as parsed; can noticeably speed up perceived page load on slow networks and heavy SPAs. | `app.html` → `app_load_ms` / `start_ms` (and new `app_fcp_ms`). |
| **`net_buf32k`** | `network.buffer.cache.size = 32768` *(vs GeckoView's `16384`)* | Restores Firefox desktop's 32 KB network buffer; fewer read/copy syscalls when fetching multi-chunk JS/HTML bundles. | `cache.html` → `cache_cold_ms` and `app.html` → `app_load_ms`. |

---

## 5. Misleading Metrics & Concrete Benchmark / Scoring Fixes

*(Answers Section 6, Question 5)*

### 5.1 What Is Currently Misleading on This Tablet

1. **`fps_blur` (weight 0.10) is 100% ceilinged at 66.3 Hz:** Range across 17 BASE starts is `66.20–66.53` (`CV = 0.2%`). On Mali-G52 with hardware WebRender, the current 6-blob blur arm is too light to ever drop below vsync.
2. **`scroll_gap_p95` (weight 0.10) is 100% floored at 17.0 ms:** Exactly `17.0 ms` on 17/17 BASE starts (`SD = 0.00`). It cannot detect scroll improvements or regressions.
3. **`input_p95` (weight 0.14) is 94% floored at 32.0 ms:** Synthetic `dispatchEvent` + double-`rAF` quantizes to exactly 2 vsync frames (`32.0 ms`, `CV = 1.8%`).
4. **`late_pct` (weight 0.05) explodes noise in log-space:** Median is `0.59%` (~3 frames out of ~500), range `0.19%–1.20%` (`CV = 49.7%`). A 1-frame difference (`0.19% → 0.38%`) creates a **-69% log swing**! Removing `late_pct` alone drops unweighted null-pair SD from **4.57% → 2.55%**.
5. **`fps_css` (weight 0.10) has a bimodal 65 vs 44.3 fps phase-lock cliff:** 5 of 48 starts locked onto 2/3 vsync (`44.2–45.3 fps`) with `0%` late frames, creating fake ±30% swings on random starts.
6. **`clips_playing` is only `1/8` on every single start:** `note: "clips: 1/8 playing"` on all 45 starts because `s:limit_clips=1` pauses 7 of the 8 clips. `fps_clips` is mostly measuring 1 clip + 7 paused elements, yet carries **0.14 weight**.

### 5.2 Concrete File-by-File Edits for Claude Code

1. **`core/src/main/kotlin/app/kestrel/core/optimizer/Metrics.kt` & `Judge.kt`:**
   - **Promote already-validated low-noise daily metrics into `BALANCED` scoring** (and run daily pages on ARM starts in `STANDARD` mode):
     - Replace ceilinged `fps_blur` (0.10) + bimodal `fps_css` (0.10) with **`ramp_fps_32` (0.08)** and **`ramp_fps_64` (0.10)** — both are **uncapped** (medians `46.2 fps` and `29.4 fps`, CV `5.3–5.5%`), directly measuring Mali-G52 throughput!
     - Add **`app_load_ms` (0.14)** (median `3,425 ms`, CV `4.0%`) and **`app_render_ms` (0.08)** (median `184 ms`, CV `4.0%`) to directly score `claude.ai`-class SPA performance.
     - Add **`cache_warm_ms` (0.06)** (CV `5.9%`) and **`bf_back_ms` (0.05)** (CV `5.5%`).
     - Drop **`late_pct`** from log-ratio scoring (keep as a **guard** only: fail if `late_pct > 5.0%`), or score `(100 - late_pct)` / `late_pct + 2.0` so a 1-frame difference cannot swing the log score by 69%.
     - Reduce `scroll_gap_p95` weight from `0.10` → `0.02` (or move to guard `<= 25 ms`) until `scroll.html` measures heavier content/checkerboarding; reduce `input_p95` from `0.14` → `0.06` (and split with `app_type_p95`, CV `3.0%`).
   - **Expected impact:** Cuts null-pair SD from **2.9% → ~1.5%** and MDE from **3.6–6.3% → ~1.8–2.5%**, allowing Auto-tune to prove real 2–3% wins in 4 rounds.

2. **`geckoapp/src/main/assets/bench/anim.html`:**
   - Increase Arm A (`fps_css`) or retire it in favor of `ramp.html`'s `ramp_fps_32` / `ramp_fps_64` so a single vsync-boundary phase-lock can't create a 65 → 44 fps cliff.

3. **`geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt`:**
   - Fix the `wr_optshaders` readback verification polarity bug.
   - Run the daily suite (`app`, `cache`, `feed`, `ramp`) on ARM starts in `STANDARD` mode (budget has 84 min to spare).
   - Sample `ctx_cpu0..3_mhz` during `layout.html` (active load) instead of after `gl.html` so BASE and ARM clock readings are comparable.
   - Add `history.txt`-aware arm rotation for `STANDARD` mode so consecutive runs sweep new untested arms instead of repeating the same 8.

4. **`core/src/main/kotlin/app/kestrel/core/media/VideoPicture.kt`:**
   - Update `VideoPicture.AUTO` to prefer `OWN` (`GlPicture`) on `SDK <= 33` when `ownPossible == true`, preserving the existing crash-marker fallback to `SurfaceView`.

---

## 6. Recommended Execution Order for Claude Code

1. **PR 1 (Immediate user-facing win + bug fix):** Promote `VideoPicture.OWN` (`GlPicture`) as default under `AUTO` on `SDK <= 33`; fix the `wr_optshaders` readback bug; retire `gcsmall` from `Catalog.kt`.
2. **PR 2 (Unlock Auto-tune sensitivity):** Promote `app_load_ms`, `app_render_ms`, `ramp_fps_32`, `ramp_fps_64`, `cache_warm_ms`, `bf_back_ms` into `Metrics.kt` scoring; remove `late_pct` log-explosion & ceilinged `fps_blur`/`fps_css` weights; run daily pages on ARM starts in `STANDARD`; fix `ctx_cpu*_mhz` sampling timing.
3. **PR 3 (Expand & prioritize `Catalog v4`):** Add `delaz_conc`, `gc_slice_3`, `shaders_combo`, `canvas_cap64`, `paint_delay0`, `net_buf32k` (verified via `tools/check-gecko-prefs.sh`); prioritize the untested GPU/RAM/SPA arms (`shaders_disk`, `wr_pbo`, `wr_scissor`, `wr_batched`, `jit3`, `dp_expiry`, `memcache32`, `wr_tiles512`) and run an **Overnight** sweep on the tablet.
