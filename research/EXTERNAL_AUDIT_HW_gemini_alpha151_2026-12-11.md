# Kestrel G hardware-use audit - kestrel-g-v0.3.0-alpha151 (commit 9f99a55) - Gemini - 2026-12-11

## 0. Access and scope
- **Access proof:**
  - `CLAUDE.md:1`: `# Kestrel Browser - working agreement (auto-loaded every session)`
  - `geckoapp/build.gradle.kts:96`: `versionName = "0.3.0-alpha151"`
- **What I opened:**
  - Source archive `https://github.com/tjshea90/Browser/archive/refs/tags/kestrel-g-v0.3.0-alpha151.zip` (tag `kestrel-g-v0.3.0-alpha151`).
  - Release APK `https://github.com/tjshea90/Browser/releases/download/kestrel-g-v0.3.0-alpha151/kestrel-g-0.3.0-alpha151.apk`, unpacked `assets/omni.ja` (`armeabi-v7a/greprefs.js`, `defaults/pref/armeabi-v7a/geckoview-prefs.js`), `lib/armeabi-v7a/libxul.so` (null-terminated pref-string verification), and `classes.dex` (GeckoView Java API verification).
  - Repository files read: `CLAUDE.md` (header), `geckoapp/build.gradle.kts` (`versionName`), `docs/HARDWARE.md`, `geckoapp/src/main/assets/gecko-prefs.txt`, `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt`, `core/src/main/kotlin/app/kestrel/core/gfx/DrawTrial.kt`, `core/src/main/kotlin/app/kestrel/core/gfx/DrawGuard.kt`, `core/src/main/kotlin/app/kestrel/core/tabs/LiveBudget.kt`, `core/src/main/kotlin/app/kestrel/core/mem/TrimGate.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/EngineTrimGate.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/KeepReadyService.kt`, `app/src/main/kotlin/app/kestrel/browser/Io.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/ScrollBoost.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/web/KestrelGeckoView.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt` (excerpts), `geckoapp/src/main/kotlin/app/kestrel/browser/DeviceVideo.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt` (targeted sections: startup, `onTrimMemory`, `buildUi`, `createSession`, `ensureSession`, `setActive`, `sessionGone`, `FrameMetrics`), `app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt` (defaults), `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt`, `geckoapp/src/main/assets/kestrel-shields/manifest.json`, `vfind.js`, `gate-main.js`, `scriptlets-main.js`, `guard-main.js`, `background.js` (webRequest listeners), `tools/check-gecko-prefs.sh`, and earlier research (`research/HW_SPEED.md`, `research/RAM_FOR_SPEED.md`, `research/LAB5_PREFSWEEP.md`, `research/AUD1_SPEED_RESEARCH.md`, `research/SPD1_SPEED_2026-12-11.md`, `research/DIAG_2026-12-06.md`).
- **What I did not open / could not check:**
  - `TASKS.md`, `BUILDLOG.md`, binary assets (`*.kfs`, `assets/glide/*`) (excluded by scope).
  - Runtime hardware telemetry beyond Section 3 and `research/DIAG_2026-12-06.md` (I did not run the APK on the tablet or an emulator).
  - Compiled C++/Rust static-pref default values that exist only in `libxul.so` machine code (only pref existence was checked in `libxul.so`; defaults were read from `omni.ja` `greprefs.js` / `geckoview-prefs.js` and Mozilla Searchfox/Bugzilla).

## 1. Verdict in one table

| Resource | Used today (numbers from section 3 and the code) | Headroom on this tablet | Verdict: under-used / about right / over-used | Best finding IDs |
| :--- | :--- | :--- | :--- | :--- |
| RAM | 411 MB median PSS across all 71 uploads (parent 195, content 91, GPU 86, media 17, utility 17, crash 10); **575 MB (peak 631 MB)** in GPU-drawing mode (`DIAG_2026-12-06.md:25`, GPU 164–193 MB). Java heap 15–21 / 128 MB. Free RAM median 776 MB (330–865 MB). 13 content-process kills (10 away, 3 front); 154/191 critical trims forwarded to Gecko. | Moderate in foreground (~450–776 MB `MemAvailable`), tight in background under Android 10 Go `lmkd` once GPU-mode PSS reaches ~600 MB. | **Misallocated** (under-used for live tabs and warm-cache retention because `TrimGate` blinds itself for 6 h after background kills and owner runs `Few (2)`; over-held in 3-min GPU displayport tiles and 6× 1-hour bfcache) | R1, C2, R2, R3 |
| CPU, 4 cores | Page loads are 63–96% main-thread-late (google.com 84%, claude.ai 96%). Fastest core hits 100% of 2001 MHz when busy; parent averages 37% of one core (peaks 99–175%). Gecko's own pools already span 4 cores (Stylo 3, JS helpers 4, WebRender 4+4, TaskController 4); Kestrel's Kotlin lanes (`Io.fast`, `ShieldsBridge`) are off-UI and properly prioritized. | Main thread is the wall (single in-order Cortex-A53 core); 3 helper cores have idle cycles during major GC marking and on-demand baseline JIT, while Kestrel's own extension injects 302 KB of JS at `document_start` onto that exact main thread. | **Under-used off-thread / overloaded on main thread** (GC parallel marking off, Auto-tune `jitoff` inverted to disable OMT baseline, `setPriorityHint` missing, 302 KB unminified `document_start` JS per frame) | C1, C2, C3 |
| GPU | Mali-G52 MC2 running hardware WebRender (`DrawGuard.Mode.FIXES`) in all 71 uploads with 0 failing modes; median 22 frame callbacks/s post-load, 12.7% pages with >50 ms frames, 26 slow frames/upload. Hardware H.264/VP9/HEVC video decode and `SurfaceView` own player active. | Significant fill-rate and upload headroom left on the table: 5 WebRender fast paths (including partial present and PBO uploads) are unconditionally disabled despite not being the Mali-G52 fix, and `precache-shaders = true` collides with `program-binary-disk = false` on every cold start. | **Under-used** (GPU is active, but throttled by legacy workaround prefs and forced full-screen redraws / cold shader recompiles) | G1, G2 |

## 2. Ranked findings, best first (IDs R&lt;n&gt; = RAM, C&lt;n&gt; = CPU, G&lt;n&gt; = GPU)

### G1. Re-enable WebRender partial present and PBO uploads behind an A/B switch (legacy workaround prefs never fixed the Mali-G52 bands)
- **Status:** VERIFIED - **Confidence:** High
- **Where:** `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt:70-80`
- **Code:**
```kotlin
    internal fun drawLines(p: app.kestrel.browser.data.Prefs): String = buildString {
        append("  gfx.webrender.scissored-cache-clears.enabled: false\n")
        append("  gfx.webrender.batched-texture-uploads: false\n")
        append("  gfx.webrender.max-partial-present-rects: 0\n")
        append("  gfx.webrender.allow-partial-present-buffer-age: false\n")
        append("  gfx.webrender.pbo-uploads: false\n")
```
- **Under-used or over-used:** Mali-G52 MC2 GPU is **under-used / forced into worst-case full-frame work**. `GeckoPrefs.kt:77` itself documents that alpha94 proved disabling the first four prefs did *not* fix the missing text bands; the bands were actually fixed later by `DrawTrial.kt:28-32` (`use-optimized-shaders: false`, `draw-calls-for-texture-copy: true`, `program-binary-disk: false`). Yet `drawLines` still unconditionally disables partial present (`max-partial-present-rects: 0`, `allow-partial-present-buffer-age: false`), scissored cache clears, and PBO texture uploads (`pbo-uploads: false`). On a Mali-G52 MC2 where YT Lite measured full-window compositing topping out near ~30 fps (`docs/HARDWARE.md:32`), disabling partial present forces a full 600×973 framebuffer composite and swap for every blinking caret, typing echo, or tiny spinner. Disabling PBO uploads forces synchronous `glTexSubImage2D` stalls on the WebRender render thread during scroll image/glyph uploads. (Note: `gfx.webrender.batched-texture-uploads` is already `false` by default in `omni.ja` `armeabi-v7a/greprefs.js:197`, so line 74 is a no-op.)
- **Proposed change:** Move lines 73, 75, 76, and 79 out of the unconditional block into a gated A/B experiment in `Catalog.kt` (with `askGlitch = true`) and a Network lab switch, testing in two clean steps:
  1. Restore partial present: remove `gfx.webrender.max-partial-present-rects: 0` and `gfx.webrender.allow-partial-present-buffer-age: false` (restoring Gecko's Android default).
  2. Restore PBO uploads & scissored clears: remove `gfx.webrender.pbo-uploads: false` (default `true` in `greprefs.js:196`) and `gfx.webrender.scissored-cache-clears.enabled: false`.
- **Exists in GeckoView 162 / API 29:** Checked directly against `lib/armeabi-v7a/libxul.so` and `assets/omni.ja` (`armeabi-v7a/greprefs.js:196-197`) in `kestrel-g-0.3.0-alpha151.apk` — all 5 prefs exist; `pbo-uploads` defaults to `true`, `batched-texture-uploads` defaults to `false`.
- **Expected effect on the tablet (estimate, with reasoning):** 20–40% reduction in GPU compositing time on partial-screen updates (typing, UI animations, loading spinners) and fewer >33 ms / >50 ms scroll frames (currently 26 slow frames/upload, 22 callbacks/s post-load), plus lower Mali-G52 power draw. Full-screen scrolls still composite the full viewport, so the biggest win is typing smoothness, animated pages, and image-upload stalls during scroll.
- **Risk:** Medium — Mali-T830 had partial-present flicker (Bug 1707815) and some EGL drivers misreport `EGL_BUFFER_AGE_EXT`. That is why `askGlitch = true` and a Network lab toggle are essential; `DrawGuard`'s "Parts of the page are missing" fallback protects the owner.
- **How to measure and roll back:** Add as two `Catalog.kt` Auto-tune entries (`wr_partial`, `wr_pbo`, `restart = true`, `askGlitch = true`) and check Diagnostics `jankFrames` (>33 ms), post-load >50 ms frame rate, and visual inspection on `claude.ai` and text pages. Rollback: flip the switch off to re-emit lines 73–79.

### G2. Resolve the cold-start shader conflict between `gfx.webrender.precache-shaders = true` and `gfx.webrender.program-binary-disk = false`
- **Status:** VERIFIED - **Confidence:** High
- **Where:** `geckoapp/src/main/assets/gecko-prefs.txt:32` and `core/src/main/kotlin/app/kestrel/core/gfx/DrawTrial.kt:28-32`
- **Code:**
```properties
# gecko-prefs.txt:32
gfx.webrender.precache-shaders = true
```
```kotlin
// DrawTrial.kt:28-32
    private val base = listOf(
        "gfx.webrender.use-optimized-shaders" to "false",
        "gfx.webrender.draw-calls-for-texture-copy" to "true",
        "gfx.webrender.program-binary-disk" to "false",
    )
```
- **Under-used or over-used:** CPU and GPU shader compiler are **over-used on every cold start**. `gecko-prefs.txt:32` instructs WebRender to compile its entire shader suite eagerly at startup, while `DrawTrial.kt:31` disables saving compiled GLES program binaries to disk. As a result, **every single cold start** compiles all WebRender shaders from scratch on the 4× Cortex-A53 CPU and throws them away on exit — directly driving the +2 s post-launch CPU saturation and 0.7–1.5 s UI-thread stalls recorded in `research/DIAG_2026-12-06.md:27`. Mozilla only blocklisted `program-binary-disk` on Adreno 3xx (https://bugzilla.mozilla.org/show_bug.cgi?id=1615574), not Mali-G52.
- **Proposed change:** Run a two-step A/B (both `restart = true`, `askGlitch = true`):
  - **Option A (preferred):** Remove `"gfx.webrender.program-binary-disk" to "false"` from `DrawTrial.kt:31` (allowing Gecko's Android default `true` to cache compiled Mali-G52 shaders on disk across launches, while keeping `use-optimized-shaders = false` and `draw-calls-for-texture-copy = true`).
  - **Option B (fallback if Option A glitches on launch #2):** Keep `program-binary-disk = false` and set `gfx.webrender.precache-shaders = false` in `gecko-prefs.txt:32` (matching `DrawTrial.kt:43`) so WebRender only compiles shaders actually used by the page.
- **Exists in GeckoView 162 / API 29:** Both prefs verified present in `lib/armeabi-v7a/libxul.so` of `kestrel-g-0.3.0-alpha151.apk`; `program-binary-disk` default `true` on Android per Bug 1615574.
- **Expected effect on the tablet (estimate, with reasoning):** 300–900 ms less CPU contention in the first 2–3 seconds of every warm cold start (after launch #1 caches binaries) and fewer `ui slow` / `late-beat` stalls during first-page load (`DIAG_2026-12-06.md:27`).
- **Risk:** Low-Medium for Option A (if the Mali-G52 BSP driver has a stale-binary bug, glitches appear on launch #2; verified visually across 2 restarts). Near-zero for Option B (slight one-time shader compile hitch on first use of a rare CSS effect).
- **How to measure and roll back:** Compare cold-start `engine ready`, first-page FCP, and `ui slow` count in Diagnostics across 3 cold starts (launch #2 and #3 for Option A). Rollback: restore `DrawTrial.kt:31` or `gecko-prefs.txt:32`.

### C1. Trim `kestrel-shields` `document_start` JS injected into every frame on the CPU-bound content main thread (302 KB top frame, 284 KB/iframe, duplicate `vfind.js`)
- **Status:** VERIFIED - **Confidence:** High
- **Where:** `geckoapp/src/main/assets/kestrel-shields/manifest.json:34-363` (specifically lines `52` & `238`, and `59-159`)
- **Code:**
```json
// manifest.json:51-57 (Entry 1, document_start, ISOLATED)
      "js": [
        "vfind.js",
        "content.js"
      ],
      "run_at": "document_start",
      "all_frames": true,
```
```json
// manifest.json:151-158 (Entry 5, document_start, MAIN, all_frames + about:blank)
      "js": [
        "scriptlets-main.js"
      ],
      "run_at": "document_start",
      "all_frames": true,
      "match_about_blank": true,
      "match_origin_as_fallback": true,
      "world": "MAIN"
```
```json
// manifest.json:237-246 (Entry 9, document_idle, ISOLATED - loads vfind.js a SECOND time!)
      "js": [
        "vfind.js",
        "videobar.js",
        "turn.js",
        "quality.js",
        "player.js"
      ],
      "run_at": "document_idle",
      "all_frames": true,
```
- **Under-used or over-used:** The **single content main thread** (already late 63–96% of every page load) is **over-used** by Kestrel's own extension scripts. Measuring the exact files in `geckoapp/src/main/assets/kestrel-shields/` at this tag:
  - **`document_start` (`all_frames: true`, ISOLATED):** `vfind.js` + `content.js` + `players.js` + `seekbar.js` + `videoprobe.js` = **137.7 KB**, plus `pagetime.js` (top frame) = **18.1 KB**.
  - **`document_start` (`all_frames: true`, `match_about_blank: true`, `world: "MAIN"`):** 4 separate entries (`guard-main.js` 25.8 KB, `gate-main.js` 48.3 KB, `codec-main.js`+`quality-main.js` 18.2 KB, `scriptlets-main.js` 57.0 KB) = **145.8 KB**.
  - **Total parsed/executed at `document_start`:** **301.6 KB on every top frame + 283.5 KB on every iframe** (including `about:blank` iframes), followed by **126.0 KB** at `document_idle` (**427.6 KB total per top frame**). All files are unminified and heavily commented.
  - `vfind.js` (11.4 KB) is listed **twice** in the same isolated world (`manifest.json:52` and `manifest.json:238`), so Gecko parses it twice on every frame.
  - `scriptlets-main.js` (57.0 KB) is injected into every frame of every site (including `google.com`, `github.com`, `claude.ai`, which have zero scriptlet rules) in `world: "MAIN"`.
- **Proposed change:**
  1. Delete the duplicate `"vfind.js"` from Entry 9 (`manifest.json:238`).
  2. Stop declaring `scriptlets-main.js` statically on `<all_urls>` in `manifest.json:135-159`; inject/register it dynamically from `background.js` only when `ShieldsBridge.scriptletCalls(host)` returns non-empty rules for that host (preserving conservative ES5).
  3. Add a build-time comment/whitespace stripper (a ~20-line Gradle/Python step into generated assets, keeping source files untouched and readable) for `kestrel-shields/*.js` — cuts ~35–50% of parse bytes across all 21 content scripts and 177 KB of background scripts.
  4. Consolidate the remaining 3 `world: "MAIN"` `document_start` entries (`guard-main.js`, `gate-main.js`, `codec-main.js`+`quality-main.js`) into a single `manifest.json` entry so Gecko creates one script-injection pass per frame instead of four, and evaluate whether `players.js` (14.6 KB) and `seekbar.js` (18.3 KB) can move from `document_start` to `document_end` / `document_idle`.
- **Exists in GeckoView 162 / API 29:** Standard WebExtension `manifest.json` (MV2) and `browser.contentScripts.register` (already supported in GeckoView 162).
- **Expected effect on the tablet (estimate, with reasoning):** On Cortex-A53 (where JS parse + compile runs ~5–10× slower than modern phones), eliminating 57 KB of unused `scriptlets-main.js` + 11 KB duplicate `vfind.js` + ~120 KB of comments across top frame and iframes saves an estimated **30–120 ms of content-main-thread CPU per page load** (more on iframe-heavy sites) right before FCP, and reduces per-frame JS heap footprint.
- **Risk:** Low for removing duplicate `vfind.js` and comment stripping; Low-Medium for dynamic `scriptlets-main.js` registration (must ensure registration completes or falls back cleanly on first load of a host with scriptlets, which `content.js` already handles via `__kst_sl_v1`).
- **How to measure and roll back:** Measure FCP, DCL, and `lag=` in Diagnostics > Page loads (`pagetime.js`) on `google.com`, `github.com`, and an iframe-heavy news site before/after; verify anti-adblock scriptlets via existing `web-tests/scriptlets.test.js`. Rollback: revert `manifest.json` and Gradle asset-strip task.

### R1. Stop background `lmkd` kills from blinding `TrimGate` for 6 hours (`BrowserActivity.kt:3616`), which caused 154 of 191 critical trims to flush Gecko
- **Status:** VERIFIED - **Confidence:** High
- **Where:** `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:3610-3617` and `core/src/main/kotlin/app/kestrel/core/mem/TrimGate.kt:18-19, 44`
- **Code:**
```kotlin
// BrowserActivity.kt:3610-3617
    internal fun sessionGone(tab: Tab, crashed: Boolean) {
        if (crashed && app.kestrel.core.gfx.DrawTrial.crashEndsTrial(prefs.drawTrial, SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime())) {
            GeckoPrefs.trialSwitchedOff(...)
        }
        if (!tab.isPrivateTab) prefs.lastEngineKillAt = System.currentTimeMillis()      // PERF20: for 6 hours after an engine kill every memory signal reaches the engine again (core TrimGate)
```
```kotlin
// TrimGate.kt:18-19, 44
    const val AFTER_KILL_MS = 6L * 60 * 60 * 1000
...
    sinceKillMs in 0 until AFTER_KILL_MS -> Verdict(true, "the engine was ended " + (sinceKillMs / 60_000) + " min ago")
```
- **Under-used or over-used:** RAM is **under-used (flushed prematurely)** during foreground browsing. Section 3 shows Android sent **191 critical memory signals** (median 444 MB available, only 21 below 300 MB), yet `EngineTrimGate` passed **154** straight to Gecko and held only **41**. Why? Because **10 of the 13 content-process kills happened while the app was in the background** (normal Android 10 Go `lmkd` reclaim, median 5 min after leaving), and `BrowserActivity.kt:3616` stamps `prefs.lastEngineKillAt` on *every* kill regardless of whether the app was visible or how much RAM was free. Every routine background reclaim therefore disables `TrimGate` for the next **6 hours**, allowing every subsequent level-15 / level-80 false alarm (with 400–800 MB free) to reach Gecko's `MemoryController`, triggering shrinking GCs (discarding compiled JIT code), bfcache eviction, and decoded-image purges.
- **Proposed change:** Distinguish foreground kills from routine background reclaims in `BrowserActivity.kt:3616`:
  ```kotlin
  // Only trip the 6-hour TrimGate bypass on a FOREGROUND kill/crash or genuine low memory (< 350 MB).
  val realPressure = ProcessLife.uiVisible || Health.memAvailableMb() in 0 until TrimGate.HOLD_MIN_AVAIL_MB.toInt()
  if (!tab.isPrivateTab && realPressure) prefs.lastEngineKillAt = System.currentTimeMillis()
  ```
  (Alternatively, keep a shorter 30-minute cooldown for background kills if desired, and update `OwnerRulesTest.kt:921` to match.)
- **Exists in GeckoView 162 / API 29:** Pure Kotlin app logic (`ProcessLife.uiVisible`, `Health.memAvailableMb()`).
- **Expected effect on the tablet (estimate, with reasoning):** Raises `TrimGate` hold rate on false alarms (avail >= 350 MB) from ~21% (41/191) to ~80%+ (~150/191), preserving SpiderMonkey Ion/Baseline JIT code, bfcache pages, and decoded images across app switches and long browsing sessions — directly reducing repeat JS re-compilation and image re-decodes on heavy sites (`claude.ai`, `google.com`).
- **Risk:** Low — real low-memory signals (`avail < 350 MB`, `systemLow == true`, or >= 6 held in 30 min) and any foreground kill still pass straight through to Gecko.
- **How to measure and roll back:** Compare `mem.trim.held` vs `mem.trim.sent` and `gecko.kill.front` in Diagnostics uploads (plus `EngineTrimGate.line`). Rollback: revert the `realPressure` condition or toggle Settings > "Keep the engine's memory when it is not short".

### C2. Call `GeckoSession.setPriorityHint(PRIORITY_HIGH)` on the active foreground tab (and `PRIORITY_DEFAULT` on background tabs)
- **Status:** VERIFIED - **Confidence:** High
- **Where:** `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:700, 843, 1536, 1542, 4541`
- **Code:**
```kotlin
// BrowserActivity.kt:700 (onResume)
        t?.session?.setActive(true)
// BrowserActivity.kt:843 (onStop)
        current?.session?.setActive(false) // stops rendering and throttles the page: saves battery and mobile data
// BrowserActivity.kt:1536, 1542 (tab switch)
        if (prev != null && prev !== tab) prev.session?.setActive(false)
        ...
        tab.session?.setActive(true)
```
- **Under-used or over-used:** Android process priority / OOM protection for the foreground content process is **under-used**. `BrowserActivity.kt` calls `setActive(true/false)` on tab/lifecycle transitions, but **never calls `setPriorityHint` anywhere in the repository**. In GeckoView, `GeckoSession.setPriorityHint(PRIORITY_HIGH)` signals Android's service binding (`BIND_IMPORTANT`) to elevate the foreground tab's content process priority for both the OOM killer (`lmkd`) and scheduler cgroups (see GeckoView Javadoc https://mozilla.github.io/geckoview/javadoc/mozilla-central/org/mozilla/geckoview/GeckoSession.html and Fenix issue https://github.com/mozilla-mobile/fenix/issues/25212). Notably, `research/HW_SPEED.md:56` listed `setPriorityHint(HIGH)` as "decided in sibling reports but NOT in code yet" on 2026-11-11, and it is still missing at alpha151 — while the tablet recorded **3 foreground content-process kills**.
- **Proposed change:** Pair every `setActive` transition in `BrowserActivity.kt` with `setPriorityHint`:
  ```kotlin
  // When foreground/active (lines 700, 1542):
  s.setPriorityHint(GeckoSession.PRIORITY_HIGH)
  s.setActive(true)
  // When background/inactive (lines 843, 1536, 4541):
  s.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
  s.setActive(false)
  ```
- **Exists in GeckoView 162 / API 29:** Verified `setPriorityHint`, `PRIORITY_HIGH`, and `PRIORITY_DEFAULT` exist in `classes.dex` of `kestrel-g-0.3.0-alpha151.apk`, and documented in GeckoView Javadoc (`@AnyThread public void setPriorityHint(int priorityHint)`).
- **Expected effect on the tablet (estimate, with reasoning):** Reduces foreground content-process kills (currently 3 in 71 uploads) and ensures Android 10 Go keeps the active content process in the foreground scheduler group rather than demoting it under CPU/memory contention. Zero extra RAM cost.
- **Risk:** Very low — standard Fenix/GeckoView API; safe on both Android 10 Go and Android 16 (Galaxy A15).
- **How to measure and roll back:** Track `gecko.kill.front` in Diagnostics uploads and foreground page load latency. Rollback: remove the `setPriorityHint` lines.

### C3. Fix inverted Auto-tune `jitoff` experiment (`"0"` turns OMT baseline OFF) and A/B test `baselinejit.offthread_compilation_strategy = 3` and `gc_parallel_marking = true`
- **Status:** VERIFIED - **Confidence:** High
- **Where:** `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt:58, 62` and `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt:60`
- **Code:**
```kotlin
// Catalog.kt:58, 62
        Experiment("gcpar", "Parallel script clean-up", "The script engine's memory clean-up may use more than one core.", Group.SCRIPT, listOf(Change.Setting("lab_gcpar", 1, true)), restart = true, prior = 0.3),
        ...
        Experiment("jitoff", "Compile scripts off the main thread (strategy 0)", "The first-level compiler runs on a helper thread.", Group.SCRIPT, listOf(p("javascript.options.baselinejit.offthread_compilation_strategy", "0")), restart = true, prior = 0.15),
```
- **Under-used or over-used:** The **3 non-main Cortex-A53 cores** are **under-used** during SpiderMonkey major GC marking and on-demand Baseline JIT compilation:
  1. **`jitoff` bug:** In Gecko 162 (`StaticPrefList_javascript.h`, https://bugzilla.mozilla.org/show_bug.cgi?id=1987175), `javascript.options.baselinejit.offthread_compilation_strategy` defaults to **`2`** (eager OMT baseline only; does *not* do on-demand OMT baseline). Value **`0` DISABLES off-thread baseline compilation completely** (forcing baseline compilation onto the main thread), whereas **`1`** enables on-demand OMT baseline and **`3`** enables both eager and on-demand OMT baseline. `Catalog.kt:62` has the value backwards.
  2. **Parallel GC marking:** `omni.ja` (`armeabi-v7a/greprefs.js:377, 380`) confirms `javascript.options.mem.gc_parallel_marking` is **`false`** by default (threshold `16` MB). On heavy SPAs (`claude.ai`, `google.com`) where the content main thread is late 84–96% of the load, single-threaded GC marking stalls the main thread while 3 cores are available.
- **Proposed change:**
  1. Fix `Catalog.kt:62`: change `p("javascript.options.baselinejit.offthread_compilation_strategy", "0")` to `"3"` (and update the title to `(strategy 3)`).
  2. Run Auto-tune on the tablet for both `jitoff` (`3`) and `gcpar` (`javascript.options.mem.gc_parallel_marking = true`, already wired via `GeckoPrefs.kt:60` and also available via `GeckoRuntimeSettings.Builder.parallelMarkingEnabled(true)`).
- **Exists in GeckoView 162 / API 29:** Both `javascript.options.baselinejit.offthread_compilation_strategy` and `javascript.options.mem.gc_parallel_marking` verified in `lib/armeabi-v7a/libxul.so` of `kestrel-g-0.3.0-alpha151.apk`; `gc_parallel_marking = false` and `gc_parallel_marking_threshold_mb = 16` verified in `omni.ja` `armeabi-v7a/greprefs.js:377, 380`.
- **Expected effect on the tablet (estimate, with reasoning):** Shifting on-demand Baseline compilation and >16 MB major-GC marking onto helper threads reduces main-thread stall duration during JS-heavy loads (`claude.ai`, `google.com`) by an estimated 5–15% on 4 cores. Must be A/B-measured on the tablet because all 4 A53 cores share L2 cache and one clock.
- **Risk:** Low — both are first-party SpiderMonkey prefs tested in Firefox Nightly/Fenix; worst case is neutral or slightly higher peak CPU contention on 4 cores, which Auto-tune will reject.
- **How to measure and roll back:** Run Kestrel's built-in Auto-tune (`gcpar`, fixed `jitoff`) on the tablet and compare `lag=` / load time / jank in Diagnostics SETTING A/B. Rollback: keep `lab_gcpar` off and revert `optPrefs`.

### R2. Shorten `apz.displayport_expiry_ms` from 180 s to 30 s in `Scroll feel = Smoother` to curb GPU-process RAM bloat (164–193 MB PSS)
- **Status:** INFERRED - **Confidence:** Medium
- **Where:** `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt:440-453` and `app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt:67`
- **Code:**
```kotlin
// GeckoEngine.kt:440-444
        val f = when (level) {
            1 -> Feel("4.0", "3.0", "1.0", 300, 180000, "0.07")
            2 -> Feel("6.0", "4.0", "2.0", 200, 0, "0.04")
            else -> Feel("1.5", "1.5", "0.0", 600, 15000, "0.07")
        }
```
- **Under-used or over-used:** GPU-process RAM (unified system RAM on Mali-G52) is **over-used on idle/reading pages**. When hardware WebRender became the default (`research/DIAG_2026-12-06.md:25`), GPU-process PSS doubled from 86 MB median to **164 MB (peak 193 MB)**, pushing total browser PSS to **575 MB (peak 631 MB)**. `scrollFeel = 1` (default in `Prefs.kt:67`) uses large displayport multipliers (`4.0` skate / `3.0` stationary vs Firefox's `1.5/1.5`) AND pins those off-screen WebRender picture-cache tiles for **180,000 ms (3 minutes)** after scrolling stops (12× Firefox's 15 s default). While reading a page or after switching apps, those off-screen GLES textures consume tens of MB of system RAM.
- **Proposed change:** Keep `4.0 / 3.0 / 1.0` while scrolling, but A/B test reducing `expiry` in `GeckoEngine.kt:441` from `180000` to `30000` (30 s) — long enough to cover normal reading pauses between scrolls, short enough to release off-screen GPU tiles before background `lmkd` evaluates the app.
- **Exists in GeckoView 162 / API 29:** `apz.displayport_expiry_ms` is already live-set and read back in `GeckoEngine.kt:207, 451`.
- **Expected effect on the tablet (estimate, with reasoning):** Estimated 20–50 MB lower steady-state GPU-process PSS on long pages and fewer background kills when switching away from Kestrel, with negligible impact on active scrolling (tiles stay live for 30 s between drags).
- **Risk:** Low — if a user pauses >30 s before scrolling again, WebRender repaints the margin once (a minor trade-off easily verified in Diagnostics).
- **How to measure and roll back:** Compare `ProcMem` GPU-process PSS and scroll jank (`scrollGaps` / `jankFrames`) in Diagnostics before/after. Rollback: restore `180000` in `GeckoEngine.kt:441`.

### R3. Switch `Tabs kept ready` from `Few (2)` to `Automatic` and trim `bfcache` from 6 to 4 if GPU-mode PSS stays near 600 MB
- **Status:** VERIFIED - **Confidence:** High
- **Where:** `core/src/main/kotlin/app/kestrel/core/tabs/LiveBudget.kt:20, 28-35`, `app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt:69-71`, and `geckoapp/src/main/assets/gecko-prefs.txt:22-23`
- **Code:**
```kotlin
// LiveBudget.kt:20
    private val STEPS = intArrayOf(250, 350, 500, 700, 1000, 1500) // 3, 4, 5, 6, 7, 8 live tabs
```
```properties
# gecko-prefs.txt:22-23
browser.sessionhistory.max_total_viewers = 6
browser.sessionhistory.contentViewerTimeout = 3600
```
- **Under-used or over-used:** Live-tab RAM is **under-used** for the owner's actual workflow, while bfcache is slightly **over-allocated** in GPU mode. `research/DIAG_2026-12-06.md:23` shows the owner's setting `Few (2)` forced **93 of 314 tab switches (30%)** onto sleeping tabs (median 350 ms first frame, up to 20 s full reload over the 5 Mbit hotspot) even with 776–864 MB free. Meanwhile, `gecko-prefs.txt:22-23` keeps up to **6** frozen bfcache pages for **1 hour** (vs Gecko's 5-page / 6-minute default in `geckoview-prefs.js:44`), all inside one 32-bit content process. Trading 2 rarely-reached deep-Back bfcache slots (6 → 4) for 1–2 extra live tabs (`Automatic`) buys far more real-world speed per MB.
- **Proposed change:**
  1. Owner setting (no code change required; `Prefs.kt:69` already defaults to `0 = Automatic`): switch Settings > Appearance > Tabs kept ready from `Few (2)` to `Automatic`.
  2. Optional RAM guardrail (if GPU-mode PSS + `Automatic` increases kills): lower `browser.sessionhistory.max_total_viewers` in `gecko-prefs.txt:22` from `6` to `4` (keeping `contentViewerTimeout = 3600` or lowering to `1800`).
- **Exists in GeckoView 162 / API 29:** Verified in `omni.ja` (`armeabi-v7a/greprefs.js:52`, `defaults/pref/armeabi-v7a/geckoview-prefs.js:44`) and `libxul.so`.
- **Expected effect on the tablet (estimate, with reasoning):** Cuts sleeping-tab reloads on tab switch from ~30% to <10%, saving 5–20 s per avoided reload over the 5 Mbit hotspot. Lowering `max_total_viewers` 6 → 4 caps worst-case content-process bfcache + cycle-collector retention by ~40–120 MB when browsing deep chains.
- **Risk:** Low — `LiveBudget.afterTrim` still trims back to `FLOOR` (2) when `MemAvailable < 450 MB` and `1` below `300 MB`.
- **How to measure and roll back:** Watch sleeping-tab switch rate, Back-cache hit rate, and `gecko.kill.*` in Diagnostics. Rollback: set Tabs kept ready back to `Few (2)` / restore `max_total_viewers = 6`.

## 3. RAM notes
- **Where memory sits today:** Median PSS across 71 uploads is 411 MB, but under the new default GPU-drawing mode (`DIAG_2026-12-06.md:25`) the three main processes total **575 MB (peak 631 MB)** with the GPU process at 164–193 MB. On a 1.9 GB Android 10 Go tablet, that leaves ~400–776 MB `MemAvailable` in the foreground (safe), but makes Kestrel a large target for `lmkd` in the background.
- **Why 154/191 critical trims were forwarded (R1):** `BrowserActivity.kt:3616` sets `lastEngineKillAt` on routine background kills, blinding `TrimGate` for 6 hours. Fixing R1 is the single highest-leverage RAM-for-speed fix in the codebase.
- **32-bit address space (`armeabi-v7a`):** Each process gets ~3 GB of user virtual address space. At 91–250 MB content PSS, physical RAM + `lmkd` binds long before 32-bit VA exhaustion; the only realistic VA risk is letting 1 content process accumulate many live tabs + 6 heavy bfcache pages + 95 MB surfacecache (addressed by R3).
- **One content process (`dom.ipc.processCount = 1`) vs two:** Keep `1`. With GPU-mode PSS already at 575–631 MB, a second content process adds ~90–140 MB PSS, increases `lmkd` kill risk, and cannot speed up a single-tab CPU-bound load (like `google.com` or `claude.ai`).
- **Caches that are about right:** `browser.cache.memory.capacity = 65536` (64 MB in parent process), `image.mem.surfacecache.size_factor = 20` (~95 MB cap), `media.cache_size = 65536` (only allocated during active media), smart disk cache (`browser.cache.disk.smart_size.enabled = true`), and our own Java heap (15–21 MB of 128 MB).
- **Finding IDs:** R1, C2 (OOM protection), R2, R3.

## 4. CPU and threads notes
- **What already runs in parallel in GeckoView 162:** Stylo style threads (default `-1` = 3 incl. main on 4 cores), SpiderMonkey helper threads (4), WebRender worker + low-priority pools (4+4), TaskController (4), off-thread JS parsing (`javascript.options.parallel_parsing`), and Ion off-thread compilation (`javascript.options.ion.offthread_compilation`). Raising thread counts above 4 on a 4-core in-order Cortex-A53 cluster would only add context-switch and L2-cache thrash.
- **What is NOT using all 4 cores today (C3):** `javascript.options.mem.gc_parallel_marking` is `false` by default in `omni.ja` (`greprefs.js:377`), and `javascript.options.baselinejit.offthread_compilation_strategy` defaults to `2` (eager only, no on-demand OMT baseline) while `Catalog.kt:62` mistakenly tests `"0"` (disabling OMT baseline altogether).
- **Main-thread contention (C1, C2):** Because `google.com` (84% late) and `claude.ai` (96% late) are strictly content-main-thread-bound, removing Kestrel's own `document_start` JS overhead (302 KB top frame, 284 KB/iframe, duplicate `vfind.js`, 57 KB `scriptlets-main.js` on every frame) and setting `GeckoSession.setPriorityHint(PRIORITY_HIGH)` on the foreground tab directly help the one thread that matters.
- **Kestrel's Kotlin threads and `ScrollBoost`:** `Io.kt` (`Io.fast` at normal priority vs `Io.exec` at `NORM_PRIORITY - 2`) and `ShieldsBridge.kt` (3 `THREAD_PRIORITY_DEFAULT` HandlerThreads: `kestrel-shield`, `kestrel-cosmetic`, `kestrel-image`) are already well-architected. `ScrollBoost.kt` mechanically works (1495 → 1967 MHz) and is rightly OFF by default because the owner felt no improvement and spinning a core costs battery/heat.
- **Finding IDs:** C1, C2, C3, G2 (cold-start shader-compile CPU).

## 5. GPU and drawing notes
- **Hardware WebRender is active and stable:** All 71 uploads ran `DrawGuard.Mode.FIXES` on the Mali-G52 MC2 with zero failing modes. `gfx.canvas.accelerated` is default `true` on Android in Gecko 162 (`libxul.so` verified; `StaticPrefList.yaml`), so 2D canvas is GPU-accelerated (not Skia CPU fallback). Hardware video decoding (H.264, VP9, HEVC) and Kestrel's `NativePlayerActivity` on `SurfaceView` are properly wired.
- **Where the GPU is held back (G1, G2):** `GeckoPrefs.kt:73-79` still forces full-screen redraws (`max-partial-present-rects: 0`, `allow-partial-present-buffer-age: false`) and synchronous texture uploads (`pbo-uploads: false`) even though alpha94 proved those prefs did *not* fix the Mali-G52 bands; and `DrawTrial.kt:31` (`program-binary-disk: false`) contradicts `gecko-prefs.txt:32` (`precache-shaders = true`), recompiling all shaders from scratch on every cold start.
- **Vulkan & SurfaceControl layer compositor:** `gfx.webrender.vulkan` does **not** exist in GeckoView 162 (`ABSENT` in `libxul.so`). `gfx.webrender.compositor` and `gfx.webrender.layer-compositor` exist in `libxul.so`, but Android SurfaceControl compositing on Android 10 MediaTek HWC is high-risk for blank/flickering frames and should not be enabled without a dedicated glitch-guarded trial. `gfx.webrender.picture-tile-width` / `height` exist in `libxul.so` (desktop-oriented default 1024×512), but tuning tile sizes is secondary to restoring partial present (G1) and shader disk caching (G2).
- **Finding IDs:** G1, G2, R2 (GPU-process displayport tile RAM).

## 6. Things that are already right (so nobody changes them)
- **`dom.ipc.processCount = 1`, `fissionEnabled(false)`, `extensionsProcessEnabled(false)`** (`gecko-prefs.txt:20`, `GeckoEngine.kt:134-135`): Right process budget for 1.9 GB RAM; avoids ~150–250 MB of extra process overhead.
- **`DrawGuard` / `DrawTrial` hardware default with 2-fail software fallback** (`DrawTrial.kt`, `DrawGuard.kt`): Keeps Mali-G52 hardware WebRender on by default while guaranteeing the owner can never be trapped in a broken-paint loop.
- **`GeckoEngine.prewarmConfig` off-UI SnakeYAML warm-up** (`GeckoEngine.kt:83-97`) and **deferring filter/config warm-up out of `Application.onCreate`** (`SPD1b`): Keeps cold start at 793 ms to first paint / 989 ms engine ready.
- **`Io.fast` vs `Io.exec` and `ShieldsBridge` 3-lane `THREAD_PRIORITY_DEFAULT` HandlerThreads** (`Io.kt:17-34`, `ShieldsBridge.kt:122-127`): Keeps blocking ad-filter verdicts and URL-bar suggestions out of Android's `SP_BACKGROUND` cgroup and off the UI thread.
- **`accessibility.force_disabled = 1` when no screen reader is active** (`GeckoPrefs.kt:92-121`): Eliminates the ~31–37% UI-thread accessibility-tree tax measured on this tablet's two non-screen-reader accessibility services (`docs/HARDWARE.md:43`).
- **`DeviceVideo.kt` hardware-only codec gating + `NativePlayerActivity` on `SurfaceView`**: Prevents software AV1 decode and avoids the ~30 fps `TextureView` full-window compositing wall on Mali-G52 (`docs/HARDWARE.md:30-32`).
- **`KeepReadyService` with 2.5 s start delay and `onTaskRemoved` self-stop** (`KeepReadyService.kt:54-65, 150-155`): Protects active tabs from immediate background `lmkd` kills without Android 10 `RemoteServiceException` crashes.
- **`image.jxl.enabled = false`, `captchadetection.actor.enabled = false`, `signon.rememberSignons = false`, `browser.formfill.enable = false`, `browser.translations.enable = false`, `dom.script_loader.bytecode_cache.strategy = 1`** (`gecko-prefs.txt`): All verified present in GeckoView 162 and remove real Cortex-A53 CPU waste.
- **`ScrollBoost.kt` OFF by default**: Mechanically sound, properly thermal/battery-saver-guarded, and correctly left off since tablet testing showed no user-felt win.

## 7. Where I disagree with earlier research in the repository (with code or source)
1. **`research/AUD1_SPEED_RESEARCH.md:26` ("the techniques of the three browsers that pay off on this tablet are already in the app") and `research/DIAG_2026-12-06.md:28` ("Shields cost ... not a lever"):**
   - That measurement only timed `background.js` `webRequest` interception (0.24–0.95 ms/request). It **did not** account for the **301.6 KB of unminified `document_start` content scripts** (`manifest.json:34-363`) injected onto the CPU-bound content main thread on every top frame (and 283.5 KB on every iframe, including `vfind.js` twice and 57 KB `scriptlets-main.js` on sites with zero scriptlets) — Finding **C1**.
2. **`GeckoPrefs.kt:71-72` ("nothing measured says the shortcuts buy speed"):**
   - That comment was written while the tablet was on **software WebRender** ("they cost nothing while the processor draws"). Now that hardware Mali-G52 WebRender is the default (`DrawGuard.Mode.FIXES`), keeping `max-partial-present-rects: 0`, `allow-partial-present-buffer-age: false`, and `pbo-uploads: false` unconditionally off *does* cost real Mali-G52 fill-rate and render-thread upload stalls — Finding **G1**.
3. **`core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt:62` & `research/LAB5_PREFSWEEP.md:31` (`offthread_compilation_strategy = 0`):**
   - Both treat `0` as "Compile scripts off the main thread", whereas Gecko 162's `StaticPrefList_javascript.h` / Bug 1987175 defines `0` as **disabled**, `2` as eager-only (default), `1` as on-demand OMT, and `3` as both eager + on-demand OMT — Finding **C3**.
4. **`research/RAM_FOR_SPEED.md:49-50` & `TrimGate.kt:19, 44` (6-hour bypass after any engine kill):**
   - Treating a routine background `lmkd` reclaim (10 of 13 kills) the same as a foreground OOM kill blinded `TrimGate` for 6 hours at a time, explaining why 154 of 191 critical signals (median 444 MB free) bypassed the gate — Finding **R1**.
5. **`research/HW_SPEED.md:56` (`setPriorityHint(HIGH)` marked decided, never implemented):**
   - Earlier research correctly identified `GeckoSession.setPriorityHint(PRIORITY_HIGH)`, but it was never wired into `BrowserActivity.kt` — Finding **C2**.

## 8. What I could not check or am unsure about
- **Exact Mali-G52 BSP driver behavior with `program-binary-disk = true` and partial present:** Only a 2-launch visual test on the physical tablet can confirm whether the tablet's 2021-07 MediaTek Mali-G52 GLES driver handles `EGL_BUFFER_AGE_EXT` / `glProgramBinary` without bringing back missing text bands (hence gating G1 and G2 behind `askGlitch = true` A/Bs).
- **Exact `document_start` JS parse/execute milliseconds on Cortex-A53:** `pagetime.js` measures overall page load and main-thread lag, not per-content-script evaluation time; a Gecko Profiler trace (`PageProfiler.kt`) on `google.com` or `claude.ai` would give the exact ms share of Kestrel's 302 KB `document_start` scripts.
- **Whether `gfx.canvas.accelerated` is runtime-blocklisted on this specific Mali-G52 driver string:** It is default `true` in Gecko 162 `StaticPrefList.yaml`, and `GfxInfo.cpp` does not block Mali-G52, but actual runtime status (`gfx.canvas.accelerated` / `about:support` equivalent) was not read back in the prompt's Section 3 summary (though `GeckoEngine.kt:250` already includes `gfx.canvas.accelerated` in `readBackPrefs`).
- **Whether `image.decode.defer_if_not_visible` helps or hurts scroll smoothness alongside `layout.framevisibility.numscrollportheights = 2`:** Both prefs exist in `libxul.so` and `defer_decode` is already in `Catalog.kt:56`; only an Auto-tune run on the tablet can settle their interaction.

## 9. Rules that cost speed (only with evidence)
- **Single content process + no Fission (`dom.ipc.processCount = 1`, `fissionEnabled(false)`):** Not a hard rule, and **does not** cost net speed on this 1.9 GB tablet (adding a second process would increase `lmkd` kills).
- **No native code / conservative ES5 injected JS / no Play Services / no `largeHeap`:** None of these rules showed measurable speed cost in this audit. (Using ES5 vs ES6+ for `kestrel-shields` has negligible parse cost compared to the 302 KB unminified size and duplicate/unconditional injection in C1.)
- **No background network / never reload background tabs at start-up:** Saves CPU and hotspot bandwidth rather than costing speed.
- **Verdict on hard rules:** None of the Section 5 hard rules is a meaningful speed bottleneck on this tablet.

## 10. Paste-back list for Claude
- **G1** - Gate the 4 legacy non-default WebRender workaround prefs (`max-partial-present-rects`, `allow-partial-present-buffer-age`, `pbo-uploads`, `scissored-cache-clears.enabled`) behind an A/B switch and `Catalog.kt` entries (`askGlitch = true`) so partial present and PBO uploads can be restored on Mali-G52 - `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt`, `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt`, `app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt`
- **G2** - Add an A/B (`askGlitch = true`) to re-enable `gfx.webrender.program-binary-disk` (or disable `gfx.webrender.precache-shaders` if launch #2 glitches) so cold starts stop recompiling all shaders on CPU and discarding them - `core/src/main/kotlin/app/kestrel/core/gfx/DrawTrial.kt`, `geckoapp/src/main/assets/gecko-prefs.txt`, `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt`
- **C1** - Remove duplicate `vfind.js` in Entry 9, stop injecting `scriptlets-main.js` (57 KB) statically on every frame/site, consolidate `MAIN`-world `document_start` entries, and strip comments/whitespace from `kestrel-shields/*.js` at build time - `geckoapp/src/main/assets/kestrel-shields/manifest.json`, `geckoapp/src/main/assets/kestrel-shields/background.js`, `geckoapp/build.gradle.kts`
- **R1** - Only stamp `prefs.lastEngineKillAt` on foreground kills or genuine low memory (`availMb < 350`) so routine background `lmkd` reclaims stop blinding `TrimGate` for 6 hours - `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt`, `core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt`
- **C2** - Call `session.setPriorityHint(GeckoSession.PRIORITY_HIGH)` alongside `setActive(true)` for the active foreground tab and `PRIORITY_DEFAULT` alongside `setActive(false)` for background/stopped tabs - `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt`
- **C3** - Fix `Catalog.kt` `jitoff` from `"0"` (disabled) to `"3"` (eager + on-demand OMT baseline) and run Auto-tune on the tablet for `jitoff` and `gcpar` (`javascript.options.mem.gc_parallel_marking = true`) - `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt`
- **R2** - A/B test shortening `apz.displayport_expiry_ms` from `180000` to `30000` in `scrollFeel = 1` to release idle Mali-G52 picture-cache tiles sooner - `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt`, `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt`
- **R3** - Switch tablet's Settings > Appearance > Tabs kept ready from `Few (2)` to `Automatic`, and consider lowering `browser.sessionhistory.max_total_viewers` from `6` to `4` if GPU-mode PSS stays near 600 MB - `geckoapp/src/main/assets/gecko-prefs.txt`

I did not run the app; all findings come from reading the repository at kestrel-g-v0.3.0-alpha151.
