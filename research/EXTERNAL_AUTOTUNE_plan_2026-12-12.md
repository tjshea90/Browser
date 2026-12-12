# Kestrel G Auto-tune v2: the plan (exact steps, features and log format)

Written 2026-12-12 for Tj, to upload to Claude (and Gemini) as the build brief for the next version of Auto-tune.
Repo: `github.com/tjshea90/browser` (public). Engine: GeckoView 162 (`geckoapp/build.gradle.kts`). Device: Alps 711, MediaTek MT8168B (4x Cortex-A53, one shared clock), Mali-G52 MC2, 2 GB RAM, Android 10 Go (API 29, 32-bit), 600x973 at 170 dpi, 60 Hz, no Google services, internet only through a 5 Mbit/s phone hotspot.

Tags used below:
- **[R]** a fact read in the repo (file named)
- **[S]** an outside source (listed in section 15)
- **[E]** an estimate or a design judgement
- **[N]** not proven yet; the build has to check it first

---

## 0. How to use this file (for the Claude or Gemini session that builds it)

1. Read these first, in this order: `CLAUDE.md`, `research/OPTIMIZER.md` (v1 design and both real runs), `research/ND7_DIAG_AUTOTUNE_2026-11-28.md`, `research/OPT4_ACTIONS.md`, `research/BRAVE_SMOOTH.md` section 7, `research/PROFILE_CLAUDE_AI.md`, `research/TV1_TEXTURE_VS_SURFACE.md`, `docs/HARDWARE.md`.
2. The project's rules all still hold:
   - no Google dependency, ever
   - low RAM first: one engine content process, small heap
   - no change that costs speed or a feature
   - nothing from a private tab is saved or sent
   - results go only to the PRIVATE repo
   - Shields, privacy and security settings are never changed by Auto-tune (`Catalog.isAllowed` deny list)
   - GitHub builds the APK; every engine pref name must pass `tools/check-gecko-prefs.sh` against the pinned GeckoView
3. Build in the phase order of section 12. Each phase ships on its own and leaves Auto-tune working. Write findings into `research/` as you go (the repo's save ladder).
4. The real tablet is the only true lab. The emulator could never finish a run: its graphics died on the second restart, and WebGL wedged it (`research/OPTIMIZER.md` section 9) [R]. So design every new part to explain itself in the log when it fails on the device.

---

## 1. Where Auto-tune stands today (review of the code and both real runs)

What exists [R] (`core/.../optimizer/*`, `geckoapp/.../optimizer/*`, `assets/bench/*`):
- Its own screen with one GeckoSession, and a loopback HTTP server on 127.0.0.1 with a random token.
- 7 synthetic bench pages: js, layout, anim (3 arms), scroll, input, compat (26 probes), gl.
- About 25 live experiments: engine prefs and app settings. Every one restarts the engine. Retired: hw2, fps30, fontations, jitoff.
- Robust baseline noise (median/MAD), 2 to 3 samples per candidate, accept / reject / inconclusive / failed, a combine step, crash marks, Undo, real-clock budget, and an upload of one JSON per run to the private repo, read by `tools/optimizer_digest.py`.

What the two real runs (2026-11-25 alpha107, 2026-11-28 alpha117) showed [R]: both ended with **"nothing was proven better"**. Noise was 1.8 to 2.1 %, so a change had to beat about 3.7 to 5 %. Every candidate except the clear losers stayed inside the noise.

The gaps that explain why, and that v2 must close:

| # | Gap | Evidence [R] | Effect |
| :- | :- | :- | :- |
| G1 | Only synthetic micro-pages. No real page, no heavy single-page app, no network, no cache. | Catalog and bench list; v1 design promised "real-page probes from history" but `OptimizerRunner` has none | It cannot see what makes claude.ai slow: about 1,250 module requests queued on the parent main thread, about 9 ms each (`PROFILE_CLAUDE_AI.md` section 2) |
| G2 | Smoothness arms sit at the screen's 60 fps cap | First run: anim arms at 66 fps, scroll 17 ms frames | A gain cannot be seen, only a loss |
| G3 | Effects of 1 to 3 % are real but below a 4 to 5 % bar, with only 2 to 3 samples | Both runs: proc2 +3.3 % against a 3.7 % bar, scroll0 +1.9 % | Real small wins are thrown away; real small losses too |
| G4 | No video tests: neither page video in the engine nor Kestrel's own player (SurfaceView, TextureView, GlPicture) | `TV1_TEXTURE_VS_SURFACE.md` "NOT proven" list | The TextureView sharpness finding was never measured in Kestrel |
| G5 | No cache or preload tests (bfcache Back, bytecode cache on repeat loads, speculative connect, prefetch, speculation rules) | `gecko-prefs.txt`, `GeckoPrefs.labLines` | The levers for "fastest loading" go untested |
| G6 | The missing-text question for graphics-chip drawing relies on the owner's eyes and was skipped when hw1 was already on | OPT3e open in `TASKS.md` | Graphics-chip drawing (the biggest smoothness lever) stays unproven |
| G7 | The log is one JSON of samples and verdicts: no per-page timings, no events, no run-to-run trend, no reading guide | `OptReport.json` | An outside AI gets numbers without context or the "why" |
| G8 | Nothing mimics a real day: tabs, Back, typing, switching apps, the keep-ready service, memory pressure after 20 pages | Runner page list | Daily slowdowns (engine kills, cold restores) are never part of the score |

---

## 2. Goals and design principles for v2

1. **Measure what Tj actually does.** Scripted "browsing day" scenarios over a fixed corpus of real page types, plus claude.ai and YouTube.
2. **Deterministic first, live second.**
   - Replayed local copies of real pages (recorded bytes, served on loopback with a shaped 5 Mbit/s link) remove hotspot noise. This tier measures parsing, scripts, style, layout, painting and decoding.
   - Live loads of real sites, interleaved and repeated, measure what only the network shows: DNS, TLS, HTTP/2 vs HTTP/3, preconnect, early hints.
3. **No ceilings.** Replace "fps" with capacity and headroom metrics (section 6.3), so a gain can show.
4. **More statistical power for less time.** Interleaved A/B blocks, paired comparisons, sequential stopping, a confirmation run before anything is applied (section 7).
5. **Every number explainable.** Each sample carries its context: CPU clock, thermal state, free memory, cache state, engine start age, page process alive or not. Deep runs attach profiler summaries.
6. **Safe on 2 GB.** Hard memory floors, one session, video at most 720p, and stop-and-explain instead of crashing (section 9).
7. **Shareable by design.** The export holds no browsing history, no page text, no URL paths, no account data (section 10). The corpus is a fixed public list Tj approves once.
8. **Never weaken privacy or security to win a benchmark.** Shields costs are measured in "measure-only" arms that are never applied (section 5.4).

---

## 3. Architecture of v2 (what to build)

```
Settings > Auto-tune
  ├─ Run modes: Quick (~30 min) | Standard (~2 h) | Overnight deep (6-8 h, charging) | Field A/B (days, passive)
  ├─ Scenario engine (core, pure Kotlin)       scripted steps: open, wait, scroll, type, back, tab, play, idle, background
  ├─ Corpus manager                            replay packs (private repo) + live list + generated heavy-SPA pages
  ├─ BenchServer v2 (loopback)                 multi-port "origins", link shaper, cache headers, page instrumentation injection
  ├─ Collectors                                page (perf.js), engine (GeckoView delegates, profiler), window (FrameMetrics),
  │                                            system (/proc, PSS, MemAvailable, clocks, thermal), video (page quality, ExoPlayer counters)
  ├─ Experiment catalog v3                     engine prefs, app settings, view backends, video paths, measure-only arms
  ├─ Statistics v2 (core)                      interleaved blocks, paired bootstrap, sequential stop, confirmation rule
  ├─ Guardrails                                memory/thermal/battery/data/time floors, crash marks, snapshot + Undo
  └─ Log v2 + AI export                        JSONL event log + brief.md + trend file; upload to private repo; "Save for AI review"
```

New code goes beside the v1 files:
- `core/.../optimizer/` gets `Scenario.kt`, `Corpus.kt`, `Stats2.kt`, `LogV2.kt`, `Brief.kt`
- `geckoapp/.../optimizer/` gets `ScenarioRunner.kt`, `Shaper.kt`, `Collectors.kt`, `VideoLab.kt`, `PixelCheck.kt`
- `assets/bench/` gets `perf.js` (injected page probe), `ramp-*.html`, `modgraph/`, `video/`
- `tools/` gets `corpus_build.py` (wraps `tools/sitelab/mirror.js`) and `autotune_brief.py`

v1's `Machine`, `RunState` and `Decider` stay as the "Quick" mode until v2's statistics replace them (phase 3).

---

## 4. What Auto-tune v2 tests (test suites, in priority order)

Every suite lists **steps**, **repeats**, **metrics** (defined in section 6) and **experiments it judges** (section 5).

### 4.1 Heavy script pages: claude.ai and pages like it (Brave is faster here today)
Why: `PROFILE_CLAUDE_AI.md` [R] shows the parent `GeckoMain` saturated 8 to 23 s into a load. About 1,254 requests were held in "Extension Suspend" for a median 3.9 s, with Firefox's webRequest plumbing at 34 to 38 % of the busy window. `BRAVE_SMOOTH.md` 7.2 [R] shows typing on claude.ai at 183 ms mean with Calmer redrawing plus the graphics chip, against 37 ms with 60 fps and processor drawing.

Three sub-tests:
1. **`modgraph` (generated, deterministic, no private data).** A local page that imitates claude.ai's load shape:
   - about 1,200 ES modules declared with `<link rel=modulepreload>`
   - sizes drawn from the recorded distribution (139 B to 300 KB; take the histogram from the private profile with `tools/profile_digest.py`, keep only sizes, never names)
   - a 3-level import graph, a framework-like render of about 3,000 nodes, then a text input
   - served over 6 loopback ports (6 "origins", like assets-proxy plus claude.ai) through the shaper

   Steps:
   - cold load with unique path tokens (an empty cache)
   - warm load (same paths: HTTP cache hit, bytecode cache)
   - hot load (a third time: bytecode cache in use)
   - type 40 characters into the input at 8 characters a second (synthetic `KeyEvent`s to the GeckoView)
   - scroll a 200-message transcript

   Repeats: 5 cold, 5 warm, 5 hot per configuration in Standard; 10 each in Overnight.
2. **claude.ai live, signed in, timing only.**
   - Open `https://claude.ai/new` (no conversation is opened, nothing is sent), wait for the input, type a fixed 40-character sentence, clear it.
   - Then reload once for a warm load.
   - Capture page timing, input-to-next-paint, Extension Suspend count and median (profiler markers, Overnight only), parent main-thread busy %.
   - Never capture pixels, page text, titles or URL paths on this site.
   - Repeats: 3 to 6 per arm, interleaved, at least 2 minutes apart.
3. **Shields cost accounting (measure-only).** The same `modgraph` load with:
   - the real Shields extension
   - Shields with the `onBeforeRequest` listener narrowed to `main_frame`/`sub_frame` (an engineering test of ND2c, the per-tab blocker design)
   - Shields absent in the Auto-tune session only

   These arms are never applied. They tell the developer how many milliseconds the extension dispatch costs, so the design can be fixed without weakening protection.

Experiments it judges: script and GC prefs, `dom.script_loader.bytecode_cache.strategy`, stylo threads, processCount, frame rate, drawing mode, `nglayout.initialpaint.delay`, `content.notify.interval`, and the ND2c listener variants.

### 4.2 Page load across many page types (replay corpus)
A **replay pack** is one real page recorded with `tools/sitelab/mirror.js` (already in the repo [R]: it saves every file and rewrites links to a local copy). `tools/corpus_build.py` should:
- record each page on a desktop sandbox with a phone user agent and a 600x973 viewport
- drop the hosts Shields blocks anyway (the same filter lists)
- remove cookies, `Set-Cookie`, query strings that carry ids, and any inline user data
- store the pack with a manifest (origin to port map, file list, SHA-256, total bytes, original origin count) in the PRIVATE repo under `corpus/` (third-party content does not go in the public repo)
- let the tablet download the packs once and keep them under `files/autotune/corpus/`, capped at 120 MB

The corpus: 24 page types. Tj approves the actual sites once; the list below names kinds only.

| Kind | Why it matters on this tablet |
| :- | :- |
| Search results page | daily first step |
| Long news article with ads | the heaviest common page: images, ad frames (blocked), fonts |
| Wikipedia-style article with tables | layout and text volume |
| Forum / Reddit-style thread | many comments, lazy images, a JS app shell |
| Product page of a big shop | big JS bundles, image carousel |
| Documentation site | fonts, code blocks, sidebars |
| Infinite-scroll feed | scrolling plus lazy loading |
| Image gallery / photo grid | decode and memory (surface cache) |
| Sports-odds page with a looping clip strip | the known clip-strip load (`DECORATIVE_VIDEO.md`) |
| Video watch page (YouTube-like, mirrored shell, local clip) | player startup |
| Chat web app shell (claude.ai logged-out shell) | module graph |
| Dashboard / charts (SVG + canvas) | painting cost |
| Map-like canvas page | canvas and touch |
| Web components / Shadow DOM app | compat |
| WASM page | compat and compile time |
| Form-heavy login page (no submission) | input latency, form actors |
| Cookie-banner page | layout shift, the consent script |
| Font-heavy magazine page | font loading, `gfx.downloadable_fonts` |
| AMP / very light page | the floor: shows fixed overhead |
| Page with many iframes (embeds) | process and frame cost |
| PDF in the engine's viewer (pdf.js) | heavy JS plus canvas |
| PWA with a service worker | SW startup, cache |
| Page with smooth scroll and CSS scroll-snap | the general.smoothScroll change of alpha154 |
| Page with many web fonts and emoji | text shaping |

Steps per page:
- load (cold token)
- wait for load + 3 s
- one fling down, one fling up (synthetic `MotionEvent`s into `GeckoView.onTouchEvent`, so the real APZ path is used)
- tap a link to a second page of the same pack
- Back
- record

Repeats: Quick 1 page per kind, 1 pass. Standard 3 passes. Overnight 5 passes plus warm repeats.

Replay limits (write them into the log so no reader over-trusts it) [E]:
- Plain HTTP/1.1 on loopback: no TLS, no HTTP/2 or HTTP/3, no DNS.
- Origins are imitated by ports.
- Server timing is the shaper's, not the real server's.

So replay judges CPU-side work and resource scheduling, not connection protocols.

The **link shaper** in BenchServer v2:
- a token bucket at the measured hotspot rate (default 5 Mbit/s down, 1 up)
- an added per-request latency drawn from the RTT distribution measured on the tablet during the live tier (store it in the log; default 80 ms, plus jitter of 20 ms)
- per-origin limits like a real server
- a "fast Wi-Fi" profile (30 Mbit/s, 20 ms) as a second network arm

### 4.3 Live network tier (only what replay cannot show)
- A fixed live list of 8 public sites (Tj approves them), plus claude.ai and youtube.com.
- Never history, never search terms typed by Tj.

Steps:
- load
- wait for load + 3 s
- record Navigation Timing phases, protocol of the main document and of the subresources (`nextHopProtocol`), connection reuse, early-hints use
- a second load 30 s later, warm

Interleave arms per load (A B B A ...). Wait at least 20 s between two loads of the same site, and keep at most 20 loads per site per hour, so no site sees a bot pattern.

Repeats: Standard 4 per arm per site. Overnight 10.

Experiments: `network.http.http3.enable`, `network.http.max-persistent-connections-per-server` (4/6/8), `network.http.speculative-parallel-limit`, DNS prefetch for anchors (the existing lab switch), `network.early-hints.enabled` and `network.early-hints.preconnect.enabled`, `network.buffer.cache.size` (the existing lab switch), and `network.http.rcwn.enabled` (race cache with network: on a slow eMMC with a big cache the network can win) [N: every name must pass check-gecko-prefs.sh on 162].

Note [S]: Firefox removed its old learning **network predictor** in Firefox 148 (bug 2006028). Do not test `network.predictor.*`: those names are gone from 162. Mozilla's stated direction is HTTP 103 Early Hints and Speculation Rules.

### 4.4 Cache, Back and preloading
1. **bfcache Back** (replay):
   - page A, then B, then Back; record whether `pageshow.persisted` is true and the time to the first frame after Back
   - arms: `browser.sessionhistory.max_total_viewers` 4/6/8 and `contentViewerTimeout` (the current values are 6 and 3600 s [R])
   - with a memory guard: PSS and MemAvailable after 15 pages
   - the existing "27 pages refused" cause list (`INSTANT_BACK.md`) gets a field per refusal reason
2. **Repeat-load caches** (replay):
   - cold, warm and hot loads of 6 script-heavy packs
   - arms: bytecode cache strategy 1 (current), 0 and -1; `browser.cache.memory.capacity` 32/64 MB
3. **Speculative connect while typing** (live; the app already calls `GeckoThread.speculativeConnect` [R]):
   - type a corpus host into the address bar at 6 characters a second, press Enter
   - measure connect plus TLS time in Navigation Timing, with the warm connect on and off
4. **Prefetch and speculation rules** (replay):
   - a pack page with `<link rel=prefetch>` and a `<script type=speculationrules>` block for its next page
   - arms: `network.prefetch-next` on/off; `dom.speculation_rules.enabled` with dry run / real (the existing lab switch `labSpec` [R])
   - metric: next-navigation time and wasted kilobytes
5. **Engine warm start**: the current warm-start of the last origin at app start [R], on/off, measured by the cold-start scenario (4.8).
6. **Never clear Tj's real cache or storage.** Cold loads come from unique path tokens in replay. In the live tier, "cold" is only the first load of the run and is labelled so.

### 4.5 Drawing: processor vs graphics chip, with an automatic missing-text detector
Today:
- Processor drawing was the owner's choice because of bands of missing text on the Mali-G52 (`PAINT_GLITCH.md`) [R].
- hw1 was +6.3 % faster but used +99 MB in run 2 [R].
- Seven graphics-chip sub-experiments wait for the owner's eye (HWA1d, BRV2) [R].

Build `PixelCheck` (automatic band detector), the open idea "OPT2" in `OPTIMIZER.md`:
1. Load `text.html` plus 4 text-heavy replay packs: the chat transcript, Wikipedia, docs, forum.
2. In processor drawing (the reference), call `GeckoView.capturePixels()` at 3 scroll positions. It is already used once in the app [R]; keep it off the UI thread's critical path.
3. In the candidate mode, capture the same positions after the same settle time.
4. Compare: per 8-pixel row band, the luminance variance and the count of "ink" pixels. A band where the reference has text ink and the candidate has near-flat background over at least 30 % of the width counts as a **missing band**. Also compare tile hashes for gross corruption (black or white tiles).
5. Result fields: `bands_missing`, `rows_affected`, `tiles_corrupt`, plus a 64x104 thumbnail of the difference mask kept in the private upload only (corpus pages only; never a signed-in page).

[N] First check that the fault shows up in `capturePixels` at all: the compositor's readback may not include what the panel shows. Validation step: when Tj sees bands in normal browsing, Settings > Live diagnostics gets a "Capture now" button that saves one capture of a corpus page. If the bands are in it, the detector is valid. If not, keep the owner question as the gate.

Drawing arms:
- processor drawing (baseline)
- hw1
- hw1 with each Mali fix reverted alone: `use-optimized-shaders`, `program-binary-disk`, `precache-shaders` lazy, partial present, PBO uploads, scissored clears
- `layout.frame_rate` 60 vs 30 (the latter retired in Quick; it stays a field arm only if Tj asks, since it lost twice [R])

Accept a graphics-chip arm only if `bands_missing == 0` on all captures in two runs, and memory stays within its limit.

### 4.6 Scrolling, typing and animation without the 60 fps ceiling
Replace the capped arms with **ramps (capacity tests)**:
- **`ramp-anim.html`**: raise the number of animated elements each second (10, 20, 40, 80, 160 ... for transform, gradient/blur and clip arms) until the p95 frame interval passes 20 ms for 2 s. Metric: `capacity_css`, `capacity_blur`, `capacity_clips` (elements sustained). Higher is better, and there is no ceiling.
- **`ramp-scroll.html`**: fling a page whose complexity grows (more images, shadows, sticky headers) until checkerboarding or frame intervals over 33 ms appear. Metric: `scroll_capacity`, `checkerboard_ms` (from APZ paint-skipping, when exposed; otherwise a blank-tile check in a capture).
- **`ramp-input.html`**: synthetic typing while a background script load grows. Metric: the load at which input-to-next-paint p95 passes 100 ms.
- Keep `input_p95` and frame-interval p95/p99 on real pages, from Event Timing. Firefox 144+ ships `PerformanceEventTiming.interactionId`, the basis of INP [S], so GeckoView 162 can report an INP-like value per page [N: confirm with a probe in compat.html].
- Add window-side frames: `Window.OnFrameMetricsAvailableListener` (already used in BrowserActivity [R]) gives the app window's frame durations, so a slow toolbar or overlay shows.

### 4.7 Video quality and efficiency
Two paths exist [R]:
- (a) **page video** composited by the engine inside the GeckoView surface
- (b) **Kestrel's own player** (Media3 ExoPlayer) on SurfaceView, TextureView, or GlPicture (GPU bilinear draw onto a SurfaceView, measured pixel-identical to TextureView in YT Lite)

Bundle 6 local test clips (about 25 MB total, downloaded with the corpus, not in the APK):
- 720p30 H.264
- 720p60 H.264
- 720p30 VP9
- 480p30 H.264
- 1080p30 H.264 (the downscale case)
- a resolution-chart clip: zone plate, 1-pixel lines, small text

Matrix (Standard runs the starred rows; Overnight runs all):

| Path | Arms | Metrics |
| :- | :- | :- |
| own player * | SurfaceView / TextureView / GlPicture (the `vid_picture` setting and the GlPicture path) | dropped and rendered frames (ExoPlayer `DecoderCounters`), window frames over 17 / 33 ms (FrameMetrics), app CPU ms per second, PSS, startup to first frame, the sharpness score (below) |
| page video * | default GeckoView `SurfaceView` backend vs `BACKEND_TEXTURE_VIEW` **inside the Auto-tune screen only** | `getVideoPlaybackQuality()` total, dropped and corrupted frames (already read by `content.js` [R]), frame intervals, CPU, PSS, and scrolling the page while it plays |
| codec | H.264 vs VP9 for the same film | dropped frames, CPU, and the VP9 colour tint (`docs/HARDWARE.md`: about +4 red, +4.5 green) |
| resolution | 1080p vs 720p vs 480p on the 600 px wide panel | sharpness score, kbit/s, dropped frames |
| frame rate | 60 vs 30 fps films per path | the YT Lite numbers say TextureView tops out near 30 to 46 window frames a second [R] |

The sharpness score:
- For GPU-sampled paths (TextureView, GlPicture, page video), `PixelCopy` (API 24) copies the view or surface [S].
- Compute the variance of the Laplacian and the MTF50 of the slanted edges on the chart clip, frame-matched by presentation time.

[N] Honest limit: a SurfaceView picture is scaled by the display hardware (HWC) after any app-visible buffer, so `PixelCopy` of a SurfaceView returns the decoder's frame, not what the panel shows. That softness cannot be measured from inside the app. For that one comparison, ask Tj **one blind question**: "Picture 1 or picture 2 looks sharper?", with the order randomised. That reuses the existing ask-the-owner pattern.

Rules:
- `BACKEND_TEXTURE_VIEW` stays banned in the main browser by `OwnerRulesTest`. Auto-tune only measures it and reports the trade (sharpness vs frames vs CPU).
- Lifting the ban is Tj's decision, made from the report. Auto-tune never applies it.

### 4.8 Start, tabs and memory over a day ("browsing day" scenario)
One scripted day, run once per arm in Standard and 3 times in Overnight. Only replay packs and the live list are used; only the Auto-tune session; at most 3 tabs.
1. Cold engine start (the restart trampoline), first page from replay: `start_to_first_paint_ms`.
2. Search results page, open result 2, read for 20 s with 3 flings, Back.
3. Open a news article in a new tab, scroll to the end, switch to tab 1.
4. Video page: play the 720p30 clip for 30 s, pause.
5. Chat shell (`modgraph`): load, type 40 characters, scroll the transcript.
6. Send the app to the background for 90 s with the keep-ready service on, then come back: `resume_ms`, `engine_killed` (yes/no), `tab_restore_ms`.
7. Repeat steps 2 to 5 with 10 more packs, to build up memory.
8. Record PSS of all app processes, MemAvailable, `onTrimMemory` levels received, engine kills, page process crashes, and bfcache hits.

Arms: keep-ready on/off, tabs kept ready Few/More (the existing setting), surface cache size factor 12/20/30, `layout.framevisibility.numscrollportheights` 1/2, `dom.lazy-loading.margin` 600/1500, and apz displayport sizes (skate 1.5/4.0, stationary 1.5/3.0, expiry 15 s/180 s: the BRV2 candidate [R]).

### 4.9 Compatibility (must never drop)
- Extend `compat.html` from 26 to about 60 probes: Event Timing with interactionId, LCP, `scheduler.postTask`, View Transitions, container queries, `:has()`, CSS nesting, Popover API, `structuredClone`, CompressionStream, WebCodecs, Web Locks, `navigator.storage`, ES2024 features, Import Maps, module workers, WebGL2 (in its own page, as today), MediaCapabilities `decodingInfo` per codec.
- Per replay page and live page, record the page's health:
  - uncaught errors and unhandled rejections (count only, via the injected `perf.js`)
  - failed subresources by kind
  - visible text length
  - document height
  - images decoded vs present
  - a blank-page check (capture luminance variance; corpus pages only)
- Compare against the golden record from the first run with default settings. A config that adds errors or blanks a page is REJECTED whatever its speed.
- **Brave reference run (optional, about 10 minutes):**
  - Auto-tune keeps BenchServer up and shows an address such as `http://127.0.0.1:PORT/TOKEN/ref/`
  - Tj opens it in Brave on the same tablet
  - a runner page loads every replay page in a same-origin iframe and posts Navigation and Paint timings plus error counts back to the server
  - the result is a direct Kestrel vs Brave number on identical bytes, the best answer to "why is Brave faster"
  - [E] needs the keep-ready foreground service so Android Go does not kill Kestrel while Brave is in front

### 4.10 Stability and memory guard metrics (in every suite)
Recorded per sample:
- `pss_total_mb` and PSS by process kind (`ProcMem` [R])
- `mem_available_mb` before and after
- trim events
- engine kills and their reason
- page process crash or kill (GeckoSession `onCrash` / `onKill` [R])
- watchdog stalls of the UI thread (`Health.startWatchdog` [R])

The Android 10 page process is invisible to `/proc` reads from the app [R], so page CPU comes from the page side (lateness timer, frame work) and from the profiler in Overnight mode.

---

## 5. Experiment catalog v3

Rules [R]:
- Every engine name must pass `tools/check-gecko-prefs.sh` against GeckoView 162.
- Every change must pass `Catalog.isAllowed`.
- Restart experiments run in a fresh engine process.
- Bump `Catalog.VERSION` to 3.

Effects are [E] priors, used only to order the plan.

### 5.1 New or reworked candidates

| id | Group | Change | Suites | Prior | Note |
| :- | :- | :- | :- | :- | :- |
| `initpaint0` | load | `nglayout.initialpaint.delay` 0 (vs engine default) | 4.1, 4.2 | 0.3 | earlier first paint on a slow page; more reflows [N verify name and default] |
| `notify_iv` | load | `content.notify.interval` 250000 / 60000 µs | 4.2 | 0.2 | how often the parser yields to paint |
| `h3off` / `h3on` | net | `network.http.http3.enable` false/true | 4.3 | 0.3 | QUIC on a carrier hotspot can lose to TCP; live only |
| `conns4` / `conns8` | net | `network.http.max-persistent-connections-per-server` 4 / 8 | 4.2, 4.3 | 0.2 | fewer can mean less contention at 5 Mbit/s |
| `specpar` | net | `network.http.speculative-parallel-limit` 0 / 10 | 4.3, 4.4 | 0.15 | speculative connects at typing |
| `ehint_off` | net | `network.early-hints.preconnect.enabled` false | 4.3 | 0.1 | check that the default helps here |
| `rcwn` | cache | `network.http.rcwn.enabled` true/false | 4.3 | 0.2 | race cache with network on a slow eMMC |
| `bfc4` / `bfc8` | cache | `browser.sessionhistory.max_total_viewers` 4 / 8 | 4.4, 4.8 | 0.3 | Back speed vs memory |
| `bc0` / `bcm1` | script | `dom.script_loader.bytecode_cache.strategy` 0 / -1 (current 1) | 4.1, 4.4 | 0.3 | `bytecode` exists; extend to 0 |
| `memcache32` | cache | `browser.cache.memory.capacity` 32768 | 4.4, 4.8 | 0.1 | frees RAM, measures the cost |
| `surf12` / `surf30` | memory | `image.mem.surfacecache.size_factor` 12 / 30 (current 20) | 4.2, 4.8 | 0.25 | decode cache vs kills |
| `fvis1` | draw | `layout.framevisibility.numscrollportheights` 1 (current 2) | 4.6, 4.8 | 0.2 | |
| `lazy600` | load | `dom.lazy-loading.margin.*` 600 (current 1500) | 4.2, 4.8 | 0.15 | less early image work |
| `dp_ff` | draw | apz skate/stationary 1.5/1.5, `apz.displayport_expiry_ms` 15000 (Firefox Android defaults) | 4.1, 4.6 | 0.3 | BRV2 candidate: less to repaint when a page streams [R] |
| `smooth_on` | ui | `general.smoothScroll` engine default vs off | 4.2 (scroll-snap pack) | 0.1 | follows Calm pages since alpha154 [R] |
| `a11y_off` | cpu | `accessibility.force_disabled` 1 vs engine decides | 4.1, 4.2 | 0.4 | two accessibility services are on this tablet [R]; field data so far |
| `fps60` (field) | draw | `layout.frame_rate` default vs 30 | 4.1, 4.6 | 0.5 | the tablet runs 30 since 2026-12-05; lost twice in v1 [R]: re-measure only with the capacity metrics |
| hw1 sub-arms | draw | hw1 plus each Mali fix reverted alone (6 existing HWA1d/BRV2 ids) | 4.5 | 0.3 | gated by PixelCheck |
| `tv_page` (measure-only) | video | GeckoView `BACKEND_TEXTURE_VIEW` in the Auto-tune screen | 4.7 | n/a | never applied: report for Tj |
| `pic_auto/sharp/smooth/gl` | video | `vid_picture` 0/1/2 and GlPicture | 4.7 | 0.5 | own player |
| `codec_h264` | video | prefer H.264 over VP9 (existing codec logic in `GeckoEngine.applyVideo` [R]) | 4.7 | 0.3 | colour plus CPU |
| `cap720` / `cap480` | video | the existing quality cap | 4.7 | 0.3 | sharpness per kbit |
| `keepready_off` | memory | keep-ready service off | 4.8 | 0.2 | field |

Keep the existing v1 ids, their verdict history and the RETIRED list (hw2, fps30, fontations, jitoff) [R].

### 5.2 Never in the catalog
Same deny list as today [R]: Shields, tracking protection, HTTPS upgrade, fingerprinting, cookies, certificates, security, sandbox, DoH/TRR, Safe Browsing, permissions, telemetry, proxy, WebRTC, TLS. Also anything that sends data to a new party.

### 5.3 Combination search
v1 tests singles and then "all accepted together" [R]. v2 does three things:
1. Groups accepted changes by area (net, cache, draw, script) and tests each group's combination.
2. Then tests the union.
3. If the union is worse than the best group, runs a greedy forward selection (add the best remaining change while the score improves), with at most 4 extra restarts.

Interactions found are written to the log (`interaction` records).

### 5.4 Measure-only arms
Some arms exist only to explain where time goes:
- Shields extension dispatch variants (4.1)
- the TextureView page backend (4.7)
- the Brave reference (4.9)

They carry `applyable: false` in the catalog. The decision engine can never keep them. The report says "for the developer".

---

## 6. Metrics: definitions and where each comes from

### 6.1 Page metrics (injected `perf.js`, extends `pagetime.js` [R]; top frame plus same-origin frames; ES5)
- Navigation Timing: `dns_ms`, `connect_ms`, `tls_ms`, `ttfb_ms`, `dcl_ms`, `load_ms`, `nextHopProtocol` of the document.
- Paint: `fcp_ms` (`paint` entries). `lcp_ms` comes from `largest-contentful-paint`; LCP and INP are now Baseline across engines [S].
- Interaction: `inp_ms` (the p98 of `event` entries grouped by `interactionId`), `input_p50` and `input_p95` (keydown and pointerdown to next paint).
- Resources (a PerformanceObserver, as today, since claude.ai exceeds the 250-entry buffer [R]): count, cache hits (`transferSize == 0 && decodedBodySize > 0`), KB over the wire, per kind, per protocol, count over 1 s and 3 s, and the three slowest as `[origin_index, kind, ms]` (an index into the run's corpus origin table, never a host for live sites outside the list).
- Main thread: the lateness timer (worst, sum over 50 ms, count), rAF frame intervals p50/p95/p99, and long gaps over 100 ms.
- Health: errors, rejections, failed resources, nodes, scripts, frames, visible text length, document height, and `pageshow.persisted` for Back.
- Firefox has no Long Animation Frames or Layout Instability API [N: confirm in compat.html]. The lateness timer and rAF gaps stand in, and CLS is not reported.

### 6.2 Engine and window metrics (Kotlin)
- GeckoView callbacks: `onPageStart`/`onPageStop`, `onFirstContentfulPaint`, progress, `onCrash`/`onKill` [R].
- `engine_ready_ms`, `start_to_first_paint_ms`, restart duration (the trampoline's "old process gone after N ms" [R]).
- Window FrameMetrics (`TOTAL_DURATION`, draw, sync, unknown delay): frames over 17 ms and over 33 ms per scenario step.
- Overnight only: a `ProfilerController` recording of 20 s around the heavy-page load, summarised on the tablet into counts. These are the same fields `tools/profile_digest.py` prints:
  - parent main-thread busy %
  - Extension Suspend count and median
  - webRequest share
  - classifier ms
  - requests opened and ended per 2 s

  Only the summary goes in the log; the raw `.json.gz` goes to the private repo as today [R].

### 6.3 Capacity metrics (no ceiling)
`capacity_css`, `capacity_blur`, `capacity_clips`, `scroll_capacity` and `input_capacity` are defined in 4.6. Report them as counts with a log-ratio gain like every other metric.

### 6.4 System context (every sample; used as covariates, not scored)
- `cpu_khz` at sample start, middle and end (the one shared clock [R])
- `thermal_status` (`PowerManager.getCurrentThermalStatus`, API 29) and battery temperature
- `mem_available_mb`, `pss_total_mb` and PSS by kind, `trim_level_max`
- `plugged`, `battery_pct`, `power_save`
- `app_cpu_ms` (main process, `/proc/self/stat`)
- `engine_start_age_s` (time since this engine process started), `sample_index_in_start` (1 = the first sample after a restart: v1 saw outliers there [R])
- `cache_state`: cold / warm / hot
- `net_profile`: replay-5mbit / replay-fast / live

### 6.5 Video metrics
`frames_rendered`, `frames_dropped`, `frames_corrupt`, `decoder_name`, `codec`, `width x height @ fps`, `startup_ms`, `rebuffer_count`, `window_frames_over_17`, `window_frames_over_33`, `app_cpu_ms_per_s`, `pss_mb`, `sharp_lapvar`, `sharp_mtf50`, `owner_pick` (from the blind question, if asked).

---

## 7. Statistics v2 (core, pure Kotlin, JVM-tested with seeded simulations as today)

1. **Unit of comparison = one engine start.** Each start runs the suite slice for one configuration.
2. **Interleaved blocks.** Configurations alternate A B B A A B ... per start, so slow drifts (heat, clock, background) hit both arms equally. The first sample after a restart is kept but flagged (`sample_index_in_start = 1`) and analysed separately as "first load after start".
3. **Paired differences.** For each A/B pair of neighbouring starts, take the log ratio per metric. The score is the weighted sum (Tj's priority sets the weights, as today [R]).
4. **Bootstrap confidence interval** (2,000 resamples, seeded) of the median paired score. Then:
   - ACCEPT when the 95 % interval lies entirely above the minimum effect worth keeping, the **MEW**: default 2 % for load metrics, 3 % for smoothness, 5 % for memory
   - REJECT when it lies entirely below minus MEW
   - INCONCLUSIVE otherwise
5. **Sequential stopping.** After each new pair, stop early when the interval already decides. Otherwise continue up to `max_pairs` (Quick 2, Standard 4, Overnight 8). This spends the time where it matters [E].
6. **Guards** (never scored, as today [R]): the compat count must not drop; errors and blank pages; `bands_missing` (drawing); memory delta under the experiment's `memLimitMb`; crashes or kills during the arm; `owner_pick`.
7. **Multiple comparisons.** About 40 experiments at 95 % would give about 2 false accepts per run. So:
   - (a) control the false discovery rate with Benjamini-Hochberg across one run's decisions
   - (b) the **confirmation rule**: a change is applied only after it is ACCEPTED in two separate runs on the same app and engine version (run 1 marks it `candidate`; the next run tests candidates first)
8. **Covariate check.** If an arm's median `cpu_khz` or thermal state differs from its partner's by more than a set amount, the pair is marked `confounded` and does not count.
9. **Minimum detectable effect.** Every INCONCLUSIVE says how big an effect the run could have seen (from the interval width), so a reader knows "no effect" from "too noisy to tell".
10. **Per-scenario noise table** in the log: median, MAD and coefficient of variation per metric, per scenario, per network profile.

Unit tests to add:
- false-accept rate under the null below 5 % per run with BH
- power: a true 3 % effect is accepted in 80 % or more of simulated Standard runs at the measured noise (1.8 to 2.1 % [R])
- sequential stop never decides on one pair
- confounded pairs are excluded
- the confirmation rule

---

## 8. Run modes and scheduling

| Mode | Length | What runs | When |
| :- | :- | :- | :- |
| **Quick** | about 30 min | v1 synthetic suite plus the ramp pages plus `modgraph` cold/warm; candidates from the last run first | any time, plugged in |
| **Standard** | about 2 h | everything in section 4 except the live network tier at full repeats; 3 replay passes; video starred rows | evening, plugged in |
| **Overnight deep** | 6 to 8 h | all suites, all repeats, live tier, video matrix, profiler summaries, combination search, golden-record refresh | while charging at night (start any time; the run pauses itself outside the quiet window if Tj picks one) |
| **Field A/B** | 7 to 14 days | daily real browsing; start-only arms switch every day by a seeded schedule (at most 2 arms at once, only arms already ACCEPTED or INCONCLUSIVE-close in a lab run); the live diagnostics' per-page timing is compared per site and per arm | opt-in; Settings shows today's arm and lets Tj stop it |

Planning:
- Order by expected gain per real minute (priors times cost, as today [R]): unsettled candidates first, then re-tests of changes since the last engine update, then the rest.
- Skip experiments settled on the same engine and catalog version [R], unless the run is "test everything again".
- Budget runs on the real clock [R]. On a pause (battery, heat, Battery Saver, leaving the app, a private tab opened), the run resumes at the same step.

---

## 9. Guardrails for the 2 GB tablet

Before a run starts, refuse with a plain reason unless:
- charging, and the battery is at 30 % or more (40 % for Overnight)
- `thermal_status` is below MODERATE
- Battery Saver is off
- no private tab is open [R]
- MemAvailable is at least 450 MB after closing the Auto-tune screen's own extras
- free storage is at least 300 MB
- the corpus and clips are present (or offer to download them: size shown first)

During the run:
1. **Memory floor:**
   - MemAvailable under 250 MB means the step ends, the sample is marked `failed_mem`, the session is released, and the run waits 60 s
   - three `failed_mem` in one arm make the arm FAILED with the reason "needs more memory than the tablet has"
2. Only one GeckoSession, plus at most 2 extra tabs in the browsing-day scenario. Video at 720p at most, except the 1080p downscale clip, which plays 20 s only.
3. Per-page watchdog: 45 s (Quick 40 s). A page that never answers makes the next step a whole-process restart [R]. The WebGL page runs at most once per run, and is skipped after one hang [R].
4. Crash marks per start. Two failed starts in a row stop the run, restore the snapshot and keep the log [R].
5. **Thermal:** SEVERE or above pauses for 5 minutes. The CPU clock is logged at every sample; samples taken while throttled are flagged.
6. **Live traffic:** at most 150 MB per Overnight run and 40 MB per Standard (the hotspot is unmetered but slow: 150 MB is about 4 minutes of full line). At most 20 loads per site per hour, at least 20 s between loads of the same site. A site that serves a bot check or a 429 is dropped for the rest of the run and logged.
7. **Never on a live site:**
   - log in
   - submit a form
   - press a button other than the scripted input
   - send a chat message
   - accept a cookie banner (replay packs have the banners frozen)
8. **Storage:** logs keep the last 10 runs (about 5 MB each) and the corpus is capped at 120 MB; Settings shows both and has a "Delete Auto-tune data" button.
9. Snapshot before the run; Undo restores it [R]. Field A/B always ends on Tj's own settings.
10. Measure-only arms (5.4) can never be applied.

---

## 10. Privacy rules for the log (it will be uploaded to Claude and Gemini)

- **Allowed:**
  - device facts (model, Android version, RAM, GPU renderer string, GL version, decoder names)
  - app and engine versions
  - settings snapshot keys and values
  - corpus pack ids and their **kind**
  - the live-list hosts Tj approved (they are public sites)
  - all numbers
- **Never:**
  - URL paths or queries
  - page titles or text
  - cookies or headers
  - account names
  - history
  - anything from a private tab
  - search terms
  - screenshots of a signed-in page
  - the private repo token
- An **export check** runs before the file is written: the same patterns as `tools/secretscan.sh` and the live-diagnostics scrubber (`DiagScrubTest` [R]), plus a URL-path detector and an email detector. A hit removes the field and adds a `scrubbed` count to the header.
- The difference-mask thumbnails of PixelCheck stay in the private upload and are not in the AI export.

---

## 11. The log file format (built for deep outside analysis)

### 11.1 Files a run produces
| File | Size target | For |
| :- | :- | :- |
| `kestrel-autotune-<run>-brief.md` | 30 to 60 KB | the first file to upload to Claude or Gemini: plain-words summary, tables, reading guide, questions for the reviewer |
| `kestrel-autotune-<run>.jsonl` | 1 to 4 MB, plain text (chat apps read plain text; gzip often is not accepted) | every record, one JSON object per line |
| `kestrel-autotune-trend.jsonl` | under 1 MB | one `run_summary` line per run, kept across runs: regressions show over time |
| private repo only: `profiles/...json.gz`, PixelCheck masks | as today | the developer's deep dives |

Where they go:
- **Settings > Auto-tune > "Save report for AI review"** writes the three text files to `Download/Kestrel/` through MediaStore (API 29), so Tj can attach them in any app.
- The run also uploads to the private repo `optimizer/v2/<date>/<time>-<run>/` when the diagnostics switch and token are on [R].

### 11.2 JSONL record types
Every line has `t` (record type), `run`, `seq` (monotonic), `ts_ms` (ms since run start) and `v` (schema version, start at 2).

| `t` | Fields |
| :- | :- |
| `run_header` | `mode`, `priority`, `app`, `engine`, `catalog`, `schema`, `started_utc`, `budget_min`, `mew` (per group), `max_pairs`, `seed`, `scrubbed`, `notes_for_reader` |
| `device` | `model`, `android`, `api`, `abi`, `ram_mb`, `low_ram`, `mem_class_mb`, `gpu_renderer`, `gl_version`, `cpu_cores`, `cpu_khz_min`/`max`, `screen` `{w,h,dpi,hz}`, `decoders[]` `{codec,name,hw,max}`, `accessibility_services_on` (count only), `storage_free_mb` |
| `settings_snapshot` | `app` `{key: value}` for every Kestrel setting Auto-tune can touch or that changes speed; `engine` `{pref: value}` read back from the engine after start; `config_version` (`kestrel.config.version`) |
| `corpus` | `packs[]` `{id, kind, bytes, files, origins, sha256}`; `live[]` `{host, kind}`; `clips[]` `{id, codec, w, h, fps, kbps}`; `rtt_model` `{median_ms, p90_ms, source}` |
| `plan` | `steps[]` `{i, kind (baseline/experiment/combined/confirm), id, arms[], suites[], est_min}` |
| `engine_start` | `config_id`, `canonical`, `reason` (experiment/wedge/recover), `restart_ms`, `engine_ready_ms`, `readback_ok`, `readback_diff[]` |
| `sample` | `step`, `config_id`, `pair`, `arm` (A/B), `suite`, `scenario`, `page` (pack id or host), `cache_state`, `net_profile`, `sample_index_in_start`, `ok`, `fail_reason`, `m` `{metric: number}`, `ctx` `{cpu_khz[3], thermal, mem_available_mb, pss_total_mb, pss_kind{}, battery_pct, plugged, power_save, engine_start_age_s}` |
| `page_health` | `page`, `errors`, `rejections`, `failed_res{kind:n}`, `text_len`, `doc_h`, `img_decoded`/`img_total`, `blank`, `bfcache` |
| `video_sample` | `path` (surface/texture/gl/page_sv/page_tv), `clip`, `decoder`, the 6.5 metrics |
| `pixel_check` | `config_id`, `page`, `positions`, `bands_missing`, `rows_affected`, `tiles_corrupt`, `reference_config` |
| `profile_summary` | `scenario`, `page`, `parent_busy_pct`, `ext_suspend_n`, `ext_suspend_median_ms`, `webrequest_share`, `classifier_ms`, `req_open_per2s[]`, `req_end_per2s[]`, `page_process_present` |
| `event` | `kind` (crash/kill/trim/thermal/pause/resume/watchdog/wedge/bot_check/failed_mem/scrub), `detail`, `step` |
| `decision` | `id`, `verdict`, `pairs`, `score_median`, `ci95` `[lo,hi]`, `mew`, `mde`, `bh_rank`, `guards_hit[]`, `confounded_pairs`, `per_metric` `{metric: {median_gain, ci95}}`, `why` (plain words), `status` (candidate/confirmed/applied/rejected) |
| `interaction` | `ids[]`, `expected`, `measured`, `note` |
| `noise_table` | `suite`, `scenario`, `net_profile`, `metric`, `n`, `median`, `mad`, `cv` |
| `final` | `applied[]`, `candidates[]`, `final_canonical`, `undo_available`, `headline` |
| `run_summary` | (also appended to the trend file) the baseline medians of the 25 key metrics, `final`, `noise`, `app`, `engine`, `date` |

### 11.3 Example lines (shortened; values invented to show the shape)
```json
{"t":"run_header","v":2,"run":"20261213-013000","seq":1,"ts_ms":0,"mode":"overnight","priority":"LOADING","app":"0.3.0-alpha160","engine":"162.0.20261204170453","catalog":3,"schema":2,"started_utc":"2026-12-13T06:30:00Z","budget_min":420,"mew":{"load":0.02,"smooth":0.03,"memory":0.05},"max_pairs":8,"seed":914233,"scrubbed":0,"notes_for_reader":"Replay pages are local copies served over plain HTTP on 127.0.0.1 through a 5 Mbit/s shaper: they judge CPU-side work, not TLS/HTTP3. Live samples are labelled net_profile=live."}
{"t":"engine_start","v":2,"run":"20261213-013000","seq":40,"ts_ms":512340,"config_id":"c07","canonical":"draw_trial=0;network.http.http3.enable=false","reason":"experiment","restart_ms":2210,"engine_ready_ms":1180,"readback_ok":true,"readback_diff":[]}
{"t":"sample","v":2,"run":"20261213-013000","seq":41,"ts_ms":530112,"step":6,"config_id":"c07","pair":2,"arm":"B","suite":"heavy","scenario":"modgraph","page":"gen:modgraph-1200","cache_state":"warm","net_profile":"replay-5mbit","sample_index_in_start":2,"ok":true,"m":{"fcp_ms":3120,"lcp_ms":4410,"load_ms":9870,"inp_ms":96,"input_p95":140,"req_n":1214,"req_cache":1180,"late_sum_ms":6120,"raf_p95_ms":48},"ctx":{"cpu_khz":[1500000,2001000,2001000],"thermal":0,"mem_available_mb":612,"pss_total_mb":431,"pss_kind":{"main":142,"page":228,"gpu":61},"battery_pct":82,"plugged":true,"power_save":false,"engine_start_age_s":64}}
{"t":"decision","v":2,"run":"20261213-013000","seq":988,"ts_ms":20110432,"id":"bfc8","verdict":"INCONCLUSIVE","pairs":8,"score_median":0.012,"ci95":[-0.004,0.029],"mew":0.02,"mde":0.017,"bh_rank":11,"guards_hit":[],"confounded_pairs":1,"per_metric":{"back_ms":{"median_gain":0.11,"ci95":[0.05,0.16]},"pss_total_mb":{"median_gain":-0.06,"ci95":[-0.09,-0.03]}},"why":"Back is 11 % faster but the whole run uses 6 % more memory; the weighted score stays inside 2 %.","status":"candidate"}
```

### 11.4 What `brief.md` contains (generated on the tablet by `Brief.kt`; the same text from `tools/autotune_brief.py` on the developer side)
1. **Run facts:** mode, length, versions, device line, network profiles, noise, MEW, what was skipped and why.
2. **Headline:** applied, candidates waiting for confirmation, rejected, and the measure-only findings.
3. **Settings snapshot:** the 30 speed-relevant settings and engine prefs, as Tj has them.
4. **Per-suite table:** baseline median and spread of the key metrics per suite and network profile; the last 5 runs from the trend file next to it (regressions marked).
5. **Per-experiment table:** id, plain title, verdict, score with CI, MDE, guards, the one-line why.
6. **Video matrix** and **drawing (PixelCheck)** tables.
7. **Kestrel vs Brave** table, if a reference run happened.
8. **Events:** crashes, kills, wedges, bot checks, memory floors.
9. **Reading guide:** every metric in one line (unit, better direction, source), the replay limits, the confirmation rule.
10. **Questions for the reviewer**, generated from the data. For example:
    - "Extension Suspend median is still 3.1 s on modgraph warm: what in background.js's per-request path could move off the parent main thread?"
    - "VP9 drops 0 frames but costs 18 % more app CPU than H.264 at 720p30: should Kestrel prefer H.264 on page video?"
11. **A ready prompt block:** "You are reviewing a performance log from Kestrel G (GeckoView 162) on a MediaTek MT8168B / Mali-G52 / 2 GB Android 10 Go tablet. Constraints: no Google services, low RAM, no privacy or security trade-offs. Propose code or setting changes ranked by expected gain per risk, citing record seq numbers ..."

---

## 12. Build order (each phase ships on its own; suggested TASKS id **AT2**)

| Phase | Build | Tests and proof |
| :- | :- | :- |
| **P0** fix v1's blind spots (small, ship first) | (a) the ramp pages replace the capped anim/scroll/input arms; (b) per-sample `ctx` (clock, thermal, MemAvailable, start age, sample index); (c) ask the missing-text question even when hw1 is already on (OPT3e); (d) the first sample after a restart flagged and kept out of decisions | web-tests for the ramps (headless Chromium, as `bench.test.js` [R]); core tests for the flag |
| **P1** Log v2 and brief | `LogV2.kt` (append-only JSONL with fsync per record, survives kills), `Brief.kt`, "Save report for AI review", trend file, export scrubber, upload path v2; `tools/optimizer_digest.py` reads v1 and v2 | JVM tests: schema round-trip, scrubber canary (a fake URL path and email must vanish), kill-mid-write recovery |
| **P2** Statistics v2 | `Stats2.kt`: interleaved plan, paired bootstrap, sequential stop, BH, confirmation rule, covariate confounding, MDE | seeded simulations (section 7 list) |
| **P3** Replay corpus and shaper | `tools/corpus_build.py` (wraps `mirror.js`, scrubs, manifests); BenchServer v2 (multi-port origins, token-bucket shaper, RTT model, cold/warm path tokens, `perf.js` injection); corpus download and storage cap | a local test that serves a pack and checks the shaper's throughput (±5 %) and latency; web-test of `perf.js` |
| **P4** Scenario engine | `Scenario.kt` (steps: load, wait, fling, type, tap, back, tab, play, background, idle) and `ScenarioRunner.kt` (synthetic `MotionEvent`/`KeyEvent` into the GeckoView); browsing-day and heavy-page scripts; `modgraph` generator | JVM tests of the scenario state machine with kill/resume at every step (as the v1 machine test [R]) |
| **P5** Heavy pages and profiler summary | the 4.1 sub-tests; on-device profile summariser (the same counts as `profile_digest.py`); ND2c measure-only listener arms | compare the summariser with `tools/profile_digest.py` on the existing private recording (developer side) |
| **P6** Drawing PixelCheck | `PixelCheck.kt`, the reference/candidate flow, "Capture now" validation button; hw1 sub-arms gated | first validate on the tablet (section 4.5 [N]) before trusting it as a guard |
| **P7** Video lab | `VideoLab.kt`: the clips, own-player paths, page video with backend arms in the Auto-tune screen only, PixelCopy sharpness, blind question | unit tests for the sharpness maths on fixture images; `OwnerRulesTest` still bans `BACKEND_TEXTURE_VIEW` outside `optimizer/` |
| **P8** Cache and preload, live tier | the 4.3 and 4.4 suites, rate limits, bot-check detection, data budget | core tests for the rate limiter and budget |
| **P9** Field A/B and Brave reference | a seeded day schedule, Settings line, digest per site per arm; the reference runner page | digest test with fixture uploads |

After each phase: `bash ship.sh gecko`, release, and say plainly what was not run on the tablet (the repo's standing rule [R]). A first real run on the tablet after P1+P2 already gives the outside AIs a far better log.

---

## 13. Risks and what not to do

- Do not clear Tj's HTTP cache, cookies or storage to get "cold" numbers; use path tokens in replay.
- Do not let a replay win stand in for a network change: protocol prefs are judged live only.
- Do not apply a single-run win: wait for the confirmation run.
- Do not raise memory use for speed without the guard: Android Go's killer is the biggest daily slowdown (14 engine kills in 3 days [R]).
- Do not trust `capturePixels` as the band detector until the validation step passes.
- Do not judge SurfaceView sharpness by `PixelCopy`: the display scaler is invisible to the app.
- Do not automate actions on live sites beyond loading, scrolling and typing into a field without submitting.
- Do not add a `push:` trigger to any workflow; GitHub minutes are scarce [R].

---

## 14. What this plan rests on, and what is not proven

- **Repo [R]:** the v1 design and both real runs, the claude.ai profile, the Brave comparison, the TV1 and YT Lite video measurements, `gecko-prefs.txt`, `GeckoPrefs.kt`, `Catalog.kt`, `Metrics.kt`, `Report.kt`, `OptimizerRunner.kt`, `pagetime.js`, `tools/sitelab/mirror.js`.
- **Outside [S]:**
  - Firefox 144 ships `interactionId` for INP
  - LCP and INP are Baseline
  - Firefox 148 removed the network predictor (bug 2006028) in favour of Early Hints and Speculation Rules
  - PixelCopy exists from API 24
  - record-and-replay is the standard way to make page-load tests reproducible (Mahimahi, WebPageReplay in sitespeed.io)
- **Not proven [N]:**
  - every new pref name until `check-gecko-prefs.sh` passes on 162
  - that `capturePixels` shows the Mali bands
  - that the Brave reference run survives Android Go's killer
  - the size of every effect in section 5
  - that 8 pairs fit an Overnight run on this tablet (one engine restart took about 2 s once healthy [R]; a full suite took 43.7 s in v1 [R]: about 8 h for 40 experiments at 4 to 8 pairs, so the plan's ordering and early stopping matter)

## 15. Sources (outside the repo)
- Mozilla Performance blog, "Firefox 144 ships interactionId for INP" (2025-10-15): https://blog.mozilla.org/performance/2025/10/15/firefox-144-ships-interactionid-for-inp/
- web.dev, "LCP and INP are now Baseline Newly available": https://web.dev/blog/lcp-and-inp-are-now-baseline-newly-available
- Mozilla bug 2006028, "Remove predictor code" (fixed in Firefox 148): https://bugzilla.mozilla.org/show_bug.cgi?id=2006028
- Mozilla dev-platform, "Intent to enable Early Hints Preconnect in Fx120": https://groups.google.com/a/mozilla.org/g/dev-platform/c/RBv4SMie9gA
- Android reference, PixelCopy (API 24): https://developer.android.com/reference/android/view/PixelCopy
- Netravali et al., "Mahimahi: Accurate Record-and-Replay for HTTP" (USENIX ATC 2015): https://usenix.org/conference/atc15/technical-session/presentation/netravali
- sitespeed.io, WebPageReplay documentation: https://www.sitespeed.io/documentation/sitespeed.io/webpagereplay/
