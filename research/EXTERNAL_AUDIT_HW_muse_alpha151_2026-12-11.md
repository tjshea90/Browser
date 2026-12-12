# Kestrel G hardware-use audit - kestrel-g-v0.3.0-alpha151 (commit 9f99a55) - Mica, Muse Spark - 2026-12-11

## 0. Access and scope
- Access proof: # Kestrel Browser - working agreement (auto-loaded every session) / versionName = "0.3.0-alpha151" (geckoapp/build.gradle.kts:96)
- What I opened: read-only depth-1 clones of tag kestrel-g-v0.3.0-alpha151 (HEAD 9f99a55e1f2a9edad3ae95ff41c4e9bf48e82d20; GeckoView 162.0.20261204170453, geckoapp/build.gradle.kts:19), never the default branch; no repo code executed. Read CLAUDE.md/BRIEF.md/docs/HARDWARE.md/docs/ARCHITECTURE.md (skim), gecko-prefs.txt whole, GeckoPrefs.kt, GeckoEngine.kt, DrawTrial/DrawGuard, LiveBudget, TrimGate/TrimGateContext/EngineTrimGate, KeepReadyService, ProcMem, Io.kt, ShieldsBridge + kestrel-shields manifest/scripts (sizes), BrowserActivity targeted sections, ScrollBoost, DeviceVideo/NativePlayer/PictureSurface, optimizer Catalog; headings/relevant sections of research/HW_SPEED, RAM_FOR_SPEED, GECKO_SPEED, GECKO_TUNING_2, SCROLL, SPD1, AUD1, DIAG_2026-12-06, LAB5_PREFSWEEP, PAINT_GLITCH. APK opened (not executed) for RAM pref existence: omni.ja (greprefs.js, geckoview-prefs.js), libxul.so and classes.dex string grep — same method as tools/check-gecko-prefs.sh, which I read but did not run. Not read: TASKS.md in full, BUILDLOG.md, binary assets. Cross-checked the alpha151 evening audit (C2 JS bytes independently recomputed, same numbers).
- Scope discrepancy flagged: prompt §2 says second target is Android 16 phone; owner records elsewhere say Galaxy A15 is now Android 17. Nothing below depends on 16 vs 17; phone impact is listed unchecked where relevant. Owner diagnostics (§3 of prompt, 71 uploads to alpha146) are used as given, not re-measured.

## 1. Verdict in one table
| Resource | Used today (numbers from section 3 and the code) | Headroom on this tablet | Verdict: under-used / about right / over-used | Best finding IDs |
| RAM | Median PSS parent 195 + content 91 + GPU 86 + media 17 + utility 17 + crash 10 ≈ 411 MB (peak sampled 425); free median 776 MB; Java heap 15–21/128 MB. Caps: 1 content process, 64 MB memory cache, decoded images ≈95 MB cap, bfcache 6/1 h, up to ~6–8 live tabs. 191 critical signals, 13 content kills, 35 tab sleeps. | Large in median, none in tail: caps cannot all be resident at once; heavy sessions are where 3 in-front kills happen. | About right in median, over-committed in tail; possibly under-used warm cache if TrimGate is bypassed in child processes | R1, R3, R2, R7 |
| CPU, 4 cores | Page main thread late 63–96% of busy loads; parent avg 37% of one core, peaks 99–175% (multi-core already); Stylo auto ~3, SM helpers 4, WR workers 4+4, TaskController 4 (repo research). Scroll clock 1,495→1,884 MHz/300 ms; boost 1,967/2,001. | Little useful parallelism headroom in foreground load; wins are less serial work, less contention, top clock sooner. | About right in thread count, over-subscribed in places, clock under-used at interaction start | C1, C2, C3, C4 |
| GPU | Hardware WebRender, own GPU process (86 MB median), "graphics chip with fixes" all 71 uploads, no failing mode; fill ~35 MP/s/layer vs ~3.2 GPixel/s peak (repo arithmetic). 8 engine shortcuts off for text-band fault, cost unmeasured. | Chip used; unknown amount left inside the fixes; frame counters do not measure Gecko surface (G2). | About right architecture, under-used by unmeasured amount inside fixes | G1, G3, G4, G2 |

## 2. Ranked findings, best first (IDs R<n> = RAM, C<n> = CPU, G<n> = GPU)

### C1. Strip shipped extension comments, then reduce per-frame document-start parse tax
- Status: VERIFIED bytes/injection; INFERRED saving - Confidence: High bytes, Medium magnitude
- Where: geckoapp/src/main/assets/kestrel-shields/manifest.json:22-27,51-56,75-82,100-107,125-133,151-158,191-195,214-218,310-314
- Code: `"background": { "scripts": ["engine.js","redirects.js","hlscap.js","background.js"] }` and all-frame document_start entries vfind+content, guard-main, gate-main, codec+quality-main, scriptlets-main, players, seekbar, videoprobe.
- Under-used or over-used: Over-used serial CPU. Recomputed at tag: 290,312 B/frame all-frame document_start (308,862 top frame with pagetime); full-line comments ≈67,971 B (23%). Early exits do not avoid lex/parse; this lands on already-late content main thread, per frame.
- Proposed change: (1) Packaging-time strip full-line `//` only, guard template-literal lines, web-tests on stripped output. (2) Separately audit deferring/arming seekbar.js (18,345 B), players.js (14,597 B), videoprobe.js (6,494 B) to document_idle/media signal; do not move guard/gate/scriptlets without hook-order proof.
- Exists in GeckoView 162 / API 29: no new pref/API; packaging + manifest timing already used.
- Expected effect on the tablet (estimate, with reasoning): repo desktop proxy ~5.3 ms compile +0.9 ms run similar set; 5–10× A53 scaling ⇒ ~30–60 ms/frame serial, comment strip saves ~5–15 ms/frame, more multi-frame. Estimate, not measured.
- Risk: low strip if narrow/tested; medium timing change (missed player hooks).
- How to measure and roll back: ship strip, compare pagetime lateness/load split by frame count; rollback transform. Timing via lab A/B + video regression; rollback run_at.

### R1. TrimGate probably does not gate content/GPU processes — the ones holding caches
- Status: INFERRED - Confidence: Medium-High
- Where: geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt:152; app/src/main/kotlin/app/kestrel/browser/mem/TrimGateContext.kt:34-39; core/src/main/kotlin/app/kestrel/core/mem/TrimGate.kt:38-47; geckoapp/.../GeckoApp.kt:5-52
- Code: `return GeckoRuntime.create(EngineTrimGate.install(ctx), settings)` — wrapper only handed to GeckoRuntime.create in parent; GeckoApp installs nothing in children.
- Under-used or over-used: Mozilla bug 1969254: MemoryController instanced in GeckoRuntime and GeckoThread, registers via Context.registerComponentCallbacks, receives trim in child processes too (https://bugzilla.mozilla.org/show_bug.cgi?id=1969254); Android delivers onTrimMemory per-process. So 41 "held" signals plausibly still reached content/GPU; gate protects parent only. Forwarded signals may flush content twice (parent broadcast, https://bugzilla.mozilla.org/1686100).
- Proposed change: verify first, no behaviour change: counting ComponentCallbacks2 in every process (process-kind+level+availMem only, no page data). If child receipts ≈ held+passed, A/B `.lowMemoryDetection(false)` (currently true, GeckoEngine.kt:136) + app forwards only gate-approved signals, mechanism proven on emulator first. Do not ship step 2 unproven.
- Exists in GeckoView 162 / API 29: lowMemoryDetection in GeckoRuntimeSettings.Builder javadoc https://mozilla.github.io/geckoview/javadoc/mozilla-central/org/mozilla/geckoview/GeckoRuntimeSettings.Builder.html ; already used at :136.
- Expected effect on the tablet (estimate, with reasoning): if bypass real, largest RAM-for-speed item: warm images/bfcache/JS survive false alarms (191 critical, median 444 MB free) vs re-decode/reload at 5 Mbit/s. Size unmeasured — counter decides.
- Risk: disabling detection removes real-shortage flush; wrong gate trades flushes for kills. Keep kill-6h/<350 MB pass rules.
- How to measure and roll back: Diagnostics held/sent vs child counter, content PSS leave/return, Back/tab time, kills. Rollback remove counter / restore true.

### C2. Start ScrollBoost on finger-down; A/B tablet default-on
- Status: VERIFIED code+owner clocks; INFERRED frame gain - Confidence: High mechanism, Medium gain
- Where: app/.../data/Prefs.kt:157; geckoapp/.../BrowserActivity.kt:976-981,1000-1002; geckoapp/.../ScrollBoost.kt:53-78; core/.../perf/ScrollBoost.kt:14-34
- Code: `var labBoost: Boolean get() = bool("lab_boost", false)`; starts only on ACTION_MOVE past touchSlop; spinner `Process.setThreadPriority(THREAD_PRIORITY_LOWEST)` loop 20,000.
- Under-used or over-used: Clock under-used when it matters; off by default, trigger misses earliest frames. Owner: 1,495/1,884 MHz without, 1,967/2,001 with.
- Proposed change: start on page-area ACTION_DOWN, stop short grace after tap-no-drag; keep 40 s cap, battery/thermal/onStop stops, private exclusion. A/B default true on 4-core tablet class only, not blindly phone. Separate experiment: same mechanism at navigation/tab-revive, capped to load end.
- Exists in GeckoView 162 / API 29: existing Android code; currentThermalStatus already used.
- Expected effect on the tablet (estimate, with reasoning): first-300-ms frequency +6–33% depending ramp point; fewer late scroll-start frames, not 33% faster page.
- Risk: battery/heat, tap false starts, spinner core at lowest priority.
- How to measure and roll back: scrollClk*/scrollBoostSec + late frames, comparable uploads; rollback lab_boost=false/old trigger.

### G1. Five Safe-drawing switches may no longer all be needed under Mali fixes — relax one at a time
- Status: INFERRED (history verified) - Confidence: Medium
- Where: geckoapp/.../GeckoPrefs.kt:70-83; core/.../gfx/DrawTrial.kt:28-39
- Code: `append("  gfx.webrender.batched-texture-uploads: false\n")` … `append("  gfx.webrender.pbo-uploads: false\n")` (GeckoPrefs.kt:74,79), always written; comment :71-72 "nothing measured says the shortcuts buy speed".
- Under-used or over-used: PAINT_GLITCH history: plain=bands; Safe+PBO off=bands remained; processor clean; Safe+PBO+3 Mali fixes clean 71 uploads. Safe five not sufficient alone; necessity under Mali three never tested. Costs: unbatched uploads, synchronous copies, whole cache clears, full present (0.58 MP, small). Partial present likely already blocklisted all Mali-Gxx (https://bugzilla.mozilla.org/show_bug.cgi?id=1676474) — =0 probably no-op, don't test first.
- Proposed change: Auto-tune askGlitch/hardwareOnly/restart, one each: batched-texture-uploads=true, then scissored-cache-clears.enabled=true, pbo-uploads=true last. Trap: Catalog Pref → labOverrides base YAML then drawLines appends duplicate key, winner unknown — must suppress drawLines line (drawRelax set) + verifyList assert (OptimizerRunner.kt:212-218).
- Exists in GeckoView 162 / API 29: names already written, CI check-gecko-prefs.sh vs pinned AAR (read, not run), Diagnostics read-back GeckoEngine.kt:213-216.
- Expected effect on the tablet (estimate, with reasoning): unmeasured; upload-heavy moments cheaper CPU; present ~1–2% fill peak so small. <5% Auto-tune gain = keep off.
- Risk: missing drawing/bands. askGlitch, PaintReports two-tap fallback, one at a time; one band report retires that pref.
- How to measure and roll back: Auto-tune verdict+glitch answer, week uploads paint=0 before default; rollback remove experiment.

### R7. Measurement gaps block RAM decisions
- Status: VERIFIED - Confidence: High
- Where: app/.../diag/ProcMem.kt:21,36-37,59,88-90
- Code: `EVERY_MS = 60_000`, foreground only, `totalPss` only.
- Under-used or over-used: sampled peak 425 MB misses transients/away (10/13 kills away); no native/graphics/dalvik split (parent 195 unexplained), no VA, no avail/tabs/bfcache at kill, TrimGate reasons uncounted, KeepReady held-kill split not in owner totals.
- Proposed change: Debug.MemoryInfo split same call; extra sample trim≥40/return/kill (avail+live tabs+held); TrimGate reason counts. No page data.
- Exists in GeckoView 162 / API 29: Android Debug.MemoryInfo API29, already calling getProcessMemoryInfo.
- Expected effect on the tablet (estimate, with reasoning): none direct; prerequisite R1–R5/R8 verdicts.
- Risk: none material at 1/min. Measure/rollback: n/a, remove logging.

### R3. 64 MB memory cache buys less than comment claims
- Status: VERIFIED - Confidence: High
- Where: geckoapp/src/main/assets/gecko-prefs.txt:24-25
- Code: `browser.cache.memory.capacity = 65536` under "64 MB of page resources kept in memory for repeat loads".
- Under-used or over-used: Mozilla bug 2082596: memory-only pool holds private/no-store/INHIBIT_PERSISTENT_CACHING only; default -1 auto capped 32 MB (https://bugzilla.mozilla.org/show_bug.cgi?id=2082596). Normal repeats hit disk cache (smart-size unpinned :34-36). Doubled ceiling mostly private/no-store, in biggest process (195 MB).
- Proposed change: A/B `browser.cache.memory.capacity=32768` or remove line (auto ≤32 MB).
- Exists in GeckoView 162 / API 29: verified in shipped libxul.so strings (APK opened); note browser.cache.memory_limit MISSING, do not use.
- Expected effect on the tablet (estimate, with reasoning): up to 32 MB lower parent ceiling; actual = pool fullness, unmeasured.
- Risk: private subresources re-fetch 5 Mbit/s. Measure parent PSS median/peak + private reload; rollback 65536.

### C3. Auto-tune JIT experiment mislabelled; test strategy 3
- Status: VERIFIED label; INFERRED effect - Confidence: High label, Low-Medium gain
- Where: core/.../optimizer/Catalog.kt:62; research/GECKO_TUNING_2.md:86
- Code: `Experiment("jitoff","Compile scripts off the main thread (strategy 0)",… p("javascript.options.baselinejit.offthread_compilation_strategy","0")…)`
- Under-used or over-used: values 0 none,1 on-demand,2 eager,3 eager+on-demand,4 aggressive (repo research; https://bugzilla.mozilla.org/show_bug.cgi?id=1987175). Current arm disables off-thread Baseline; inconclusive result tested opposite hypothesis.
- Proposed change: correct title/why/history; add jit3 `...offthread_compilation_strategy=3`; jit1 only if jit3 moves. No new default from jitoff.
- Exists in GeckoView 162 / API 29: name in Catalog, check-gecko-prefs.sh vs AAR (not run by me); bug above.
- Expected effect on the tablet (estimate, with reasoning): unknown small ±; script-heavy loads if compilation waits main thread, or helper contention/spikes (bug 1943901 noted in research).
- Risk: spikes, memory, misleading history. Measure Auto-tune + real lateness + CPU sec; rollback remove jit3/default 2.

### R2. Tail stack: bfcache 6/1 h + up to 8 live tabs, one 32-bit content process
- Status: VERIFIED values, INFERRED tail - Confidence: Medium
- Where: gecko-prefs.txt:21-23; core/.../tabs/LiveBudget.kt:20,28-35,97-105
- Code: `browser.sessionhistory.max_total_viewers = 6`, `contentViewerTimeout = 3600`; `STEPS = intArrayOf(250,350,500,700,1000,1500)` ⇒ 6 live at 776 MB free, 4 at 444, 3 at 330.
- Under-used or over-used: LAB5 20–60 MB/frozen viewer estimate (120–360 MB six) unmeasured; content median 91 proves rarely resident, 3 in-front kills are tail. Comment "engine would be 5" unverified: omni default -1 auto (APK read). Sleeping switch 350 vs live 193 ms median, tighter budget median cost small.
- Proposed change: A/B switch max_total_viewers=4 + contentViewerTimeout=1800 (5× engine 360 s); separate LiveBudget STEPS +150 MB.
- Exists in GeckoView 162 / API 29: verified libxul/omni defaults above.
- Expected effect on the tablet (estimate, with reasoning): frees ≤2 viewers heavy sessions only, no median change.
- Risk: Back long-absence reload hotspot. Measure Back hit/time, content PSS peak, in-front kills, sleeps; rollback 6/3600.

### G3. precache-shaders=true + program-binary-disk=false recompiles every cold start
- Status: VERIFIED prefs, INFERRED cost - Confidence: Medium
- Where: gecko-prefs.txt:32; core/.../gfx/DrawTrial.kt:31,42-43; app/.../data/Prefs.kt:112
- Code: `gfx.webrender.precache-shaders = true` with `"gfx.webrender.program-binary-disk" to "false"`; trial2 escape unreachable, drawTrial coerceIn(0,1).
- Under-used or over-used: precache without disk cache pays compile each cold start, never amortised; stale-binary theory never observed tablet. Cold first picture 793 ms, shader share unknown.
- Proposed change: Auto-tune precache-shaders=false via DrawTrial.overrides (clean replace), askGlitch. Later alone only if G1 clean: program-binary-disk=true.
- Exists in GeckoView 162 / API 29: DrawTrial.names CI-checked, read-back GeckoEngine.kt:215.
- Expected effect on the tablet (estimate, with reasoning): cold CPU saving vs first-scroll hitches; could be ~0 if lazy.
- Risk: hitches; binary variant theoretical band. Measure Auto-tune cold+first scroll; rollback drop experiment.

### C4. Add Stylo 0 arm; do not raise style threads
- Status: VERIFIED absence/arm, INFERRED effect - Confidence: Medium
- Where: gecko-prefs.txt:20-59 (no Stylo); core/.../optimizer/Catalog.kt:63
- Code: `Experiment("stylo2","Two style threads",…p("layout.css.stylo-threads","2")…)`
- Under-used or over-used: potentially over-parallel: auto ~3 incl main + SM/WR/TaskController/image pools. stylo2 −3.0% noise, inconclusive twice; no reason raise.
- Proposed change: add stylo0 `layout.css.stylo-threads=0`, compare auto/2/0, keep auto default. 1 still pool, 0 main-thread styling.
- Exists in GeckoView 162 / API 29: same pref Catalog/CI checker; definition https://hg-edge.mozilla.org/mozilla-central/rev/030c199ff2ab34a615fc1ddaa6bded77e6bd936b ; Android gains some devices https://bugzilla.mozilla.org/show_bug.cgi?id=1834977
- Expected effect on the tablet (estimate, with reasoning): negative to few %; frees cores vs serialises restyle.
- Risk: complex-page style slower. Measure Auto-tune layout + real lateness beyond noise; rollback delete arm.

### R4. Decoded-image cache discards all-or-nothing
- Status: VERIFIED pref, default UNVERIFIED 162 - Confidence: Medium
- Where: gecko-prefs.txt:26,33; GeckoEngine.kt:233 readback discard_factor unset
- Code: `image.mem.surfacecache.min_expiration_ms=180000`, `size_factor=20` (≈95 MB cap).
- Under-used or over-used: discard_factor fraction per pressure (1/N, https://bugzilla.mozilla.org/show_bug.cgi?id=1060869); at default 1 one trim discards all discardable, scroll-back re-decodes A53.
- Proposed change: A/B `image.mem.surfacecache.discard_factor=2`. Do not raise cap/expiry without cap-hit evidence (LAB5).
- Exists in GeckoView 162 / API 29: verified libxul strings; default value not verified in 162.
- Expected effect on the tablet (estimate, with reasoning): half images survive event, less re-decode jank; size depends image share.
- Risk: retain under real pressure ↑kill slightly. Measure image scroll PSS/jank leave-return, kills; rollback remove line.

### G4. Canvas2D acceleration active state unknown on Mali-G52
- Status: INFERRED - Confidence: Medium
- Where: geckoapp/.../GeckoEngine.kt:250 readback; no canvas pref set gecko-prefs/GeckoPrefs
- Code: readback list includes `gfx.canvas.accelerated`, `gfx.webrender.all`, `gfx.webrender.compositor`, `webgl.disabled`.
- Under-used or over-used: default-true Android current Gecko (StaticPrefList via https://bugzilla.mozilla.org/show_bug.cgi?id=2061495) subject blocklist; readback pref ≠ feature active. If blocklisted, canvas raster A53+upload; if active, same Mali path as bands.
- Proposed change: Auto-tune Flip gfx.canvas.accelerated=false, canvas lab page, askGlitch. Equal/faster off ⇒ inactive/harmful keep explicit off; much slower ⇒ active helping, record.
- Exists in GeckoView 162 / API 29: name read back (exists or omitted per GeckoEngine.kt:260); Flip mechanism Catalog.kt:53-57.
- Expected effect on the tablet (estimate, with reasoning): canvas pages only, possibly large there, zero elsewhere.
- Risk: status quo on-state; off changes canvas speed/compat only. Measure Auto-tune canvas; rollback drop.

### C5. Bulk work shares single interactive Io.fast lane
- Status: VERIFIED structure, INFERRED latency - Confidence: Medium
- Where: app/.../Io.kt:17-34; geckoapp/.../BrowserActivity.kt:620,2331,2579,2830,3294,4461
- Code: `private val fastPool = ThreadPoolExecutor(1,1,20,TimeUnit.SECONDS,LinkedBlockingQueue(),… "kestrel-io-fast")`; comment "Keep it short; long work belongs on [exec]".
- Under-used or over-used: same lane session restore, suggestions, history, session save, thumbnail load, APK inspect/sign check. Bulk delays interactive while core idle. Widening to 2 risky ordering (NetworkMonitor).
- Proposed change: keep ordered Io.fast short; add Io.bulk one-thread normal priority for thumbnails + APK inspection only.
- Exists in GeckoView 162 / API 29: pure Kotlin executor, no new API.
- Expected effect on the tablet (estimate, with reasoning): no average load gain; removes stalls = queued bulk duration, tens–hundreds ms possibly more APK check, unmeasured.
- Risk: extra thread, ordering if moved carelessly. Measure queue wait diagnostics/repro; rollback return callers.

### R5/C8. Keep processCount=1 default; fix proc2 experiment confound before judging
- Status: VERIFIED setting/experiment, INFERRED cost - Confidence: Medium-High keep default
- Where: gecko-prefs.txt:20; core/.../optimizer/Catalog.kt:70; GeckoEngine.kt:134-135
- Code: `dom.ipc.processCount = 1`; `Experiment("proc2","Second content process",…p("dom.ipc.processCount","2"),memLimitMb=140)`; `.extensionsProcessEnabled(false)`, `.fissionEnabled(false)`.
- Under-used or over-used: second process does not parallelise foreground page main thread; helps heavy background tab isolation/kill half tabs. Costs duplicate ceilings (SurfaceCache per-process), nursery ≤64 MB, PSS. Omni processPrelaunch.enabled=true + keepProcessesAlive.web=1 (APK read) spawn/keep second even one tab at count2 (https://bugzilla.mozilla.org/show_bug.cgi?id=1937836), confounds Auto-tune; at count1 harmless/helpful restart. Prior proc2 +3.3% vs 3.7% bar inconclusive, single-session bench cannot measure multi-tab benefit.
- Proposed change: keep 1. A/B three arms: 1; 2; 2+dom.ipc.processPrelaunch.enabled=false, dedicated multi-tab workload (foreground typing/scroll + heavy background), adopt only responsiveness win + PSS within 140 MB + no kill rise. No process-per-site/fission.
- Exists in GeckoView 162 / API 29: processCount/prelaunch/keepAlive verified libxul/omni.
- Expected effect on the tablet (estimate, with reasoning): single-page ~0; multi-tab possible; net RAM base+duplicated caches not full 91 MB (DOM moves).
- Risk: away kills/reloads. Measure PSS sum/kills/typing; rollback count=1 restart.

### G2. Frame numbers do not measure GPU path
- Status: VERIFIED - Confidence: High
- Where: app/.../diag/Health.kt:146-161; BrowserActivity.kt:693
- Code: `val l = Window.OnFrameMetricsAvailableListener { _, fm, _ -> val ms = fm.getMetric(FrameMetrics.TOTAL_DURATION) …` on activity window.
- Under-used or over-used: GeckoView own SurfaceView layer (https://bugzilla.mozilla.org/show_bug.cgi?id=1594860); FrameMetrics chrome only. Slow median 26, 22 callbacks/s, 12.7% late cannot judge GPU/G1/G3. SCROLL Q6 already noted.
- Proposed change: no pref; Diagnostics compositor-restart count via onFirstComposite no-navigation (TabDelegates.kt:250), GPU PSS trend, Auto-tune rAF/text + glitch answers; optional scripted-scroll rAF lab.
- Exists in GeckoView 162 / API 29: FrameMetrics/Choreographer API29 in use; delegate wired.
- Expected effect on the tablet (estimate, with reasoning): none direct; prevents wrong keep/drop.
- Risk: none. Measure/rollback n/a.

### C6. setPriorityHint unused, expect small with one content process
- Status: VERIFIED absence, INFERRED small - Confidence: High absence, Low gain
- Where: BrowserActivity.kt:1536-1542,689-700,843; gecko-prefs.txt:20
- Code: `if (prev != null && prev !== tab) prev.session?.setActive(false)` … `tab.session?.setActive(true)`; `dom.ipc.processCount = 1`.
- Under-used or over-used: setActive correct, no PRIORITY_HIGH/DEFAULT. Shared process ⇒ cannot prioritise visible tab thread vs other tab; may help process priority transitions.
- Proposed change: visible PRIORITY_HIGH, previous/background PRIORITY_DEFAULT, resume/stop matching semantics after compile test.
- Exists in GeckoView 162 / API 29: added v102, current javadoc https://mozilla.github.io/geckoview/javadoc/mozilla-central/org/mozilla/geckoview/GeckoSession.html ; 162 javadoc not directly verified, compile pinned is proof.
- Expected effect on the tablet (estimate, with reasoning): near zero normal foreground; possible tab-switch edge.
- Risk: stale high priority; always clear previous. Measure switch first-frame/kills; rollback remove calls.

### G5. Picture tile 1024×512 waste is RAM experiment only
- Status: INFERRED - Confidence: Low-Medium
- Where: no tile pref repo; GeckoEngine.kt:442-446 skate 4.0
- Code: `apz.y_skate_size_multiplier "4.0"` ≈+96% screen height painted (comment :439-441).
- Under-used or over-used: default picture-tile 1024×512 (StaticPrefList https://hg-edge.mozilla.org/mozilla-central/diff/c26c356d8d197c2c2c90cb74549538cc03983898/modules/libpref/init/StaticPrefList.yaml); 600 wide wastes column, 512 tiles same total, 256×256 saves ~25% tile allocation 6× tile count. KaiOS saved ~14/25 MB (https://bugzilla.mozilla.org/show_bug.cgi?id=1667939). GPU PSS median 86 vs DIAG newest 164 peak193 unexplained.
- Proposed change: optional Auto-tune picture-tile-width=256 + height=256 askGlitch restart, judge GPU PSS/scroll, expect neutral-slower. First split GPU PSS scroll-feel.
- Exists in GeckoView 162 / API 29: names Firefox source; not CI-covered until Catalog added (script greps Catalog, read not run).
- Expected effect on the tablet (estimate, with reasoning): 0–15 MB GPU PSS, speed ±few %.
- Risk: tile-boundary artefacts, draw calls. Measure PSS+glitch; rollback drop.

### C7. WebRender render-backend 2→1 Auto-tune only, pref unverified
- Status: INFERRED - Confidence: Low
- Where: GeckoPrefs.kt:70-84; research/HW_SPEED.md:37
- Code: Safe-drawing appends (G1) — no backend thread pref set.
- Under-used or over-used: research WR workers 4 + low pool 4 + backend 2 (threading https://bugzilla.mozilla.org/show_bug.cgi?id=1728116) compete 4 A53.
- Proposed change: Auto-tune wrbackend1 gfx.webrender.render-backend-thread-count=1 only after existence/readback; no worker-pool pref found.
- Exists in GeckoView 162 / API 29: NOT checked GV162; Firefox155 default diff only. Catalog addition triggers CI checker; add readback.
- Expected effect on the tablet (estimate, with reasoning): small ± contention vs serial frame build, 600×973 limits upside.
- Risk: scroll regression/silent no-op. Measure Auto-tune scroll/animation + readback; rollback remove.

### R6. Small processes/GC/nursery: decided, do not re-litigate
- Status: VERIFIED - Confidence: High
- Where: Catalog.kt:59-61; omni defaults APK read
- Code: gcsmall/nursery experiments exist; nursery.max_kb=65536, GC growth 300/150/150, mem.max=-1.
- Under-used or over-used: media+utility+crash 44 MB isolation price. media.utility-process.enabled=false saves <17 MB (code moves; https://bugzilla.mozilla.org/show_bug.cgi?id=1767930), audio risk, LAB5 PSS-only. GC sweep noise (same-config 45 MB PSS spread).
- Proposed change: none without Auto-tune verdict; reject utility-off unless R1/R3 still kill-prone.
- Exists in GeckoView 162 / API 29: utility pref verified libxul.
- Expected effect/Risk/Measure: <17 MB ceiling vs audio regression; Auto-tune, one-line rollback.

### R8. KeepReady reach unverified
- Status: INFERRED - Confidence: Medium
- Where: KeepReadyService.kt:21-27,94; core/.../mem/KeepReady.kt:17-20
- Code: default 1 h, choices 15/60/180 min; kill.away.held counter exists.
- Under-used or over-used: FGS lifts parent adj; content/GPU child adj unverified; 10 away kills median 5 min in build with KeepReady (off/short/expired/unprotected unknown). lmkd kills least-essential https://source.android.com/docs/core/perf/lmkd
- Proposed change: none until R7 held split + hold duration at kill; then A/B 15 vs 60 default.
- Exists: existing Settings choice. Effect/risk: holding 411 MB blocks reclaim vs reload; rollback Settings.

### G6. In-page video hardware overlay ceiling; do not chase SurfaceControl
- Status: VERIFIED code, INFERRED engine - Confidence: Medium-High
- Where: DeviceVideo.kt:~80-110; GeckoEngine.kt:343-356; PictureSurface.kt:17-26; VideoPicture.kt:24-27
- Code: codec prefs from device decoder list; own player SurfaceView >30 fps, TextureView ≤30.
- Under-used or over-used: decode HW block right; in-page composited SurfaceTexture, layer-compositor=false readback alpha94, Android RenderCompositorEGL, ASurfaceControl unfinished (bugs 1673842/1810658). ~30 fps composite ceiling in-page, no GV162 pref removes.
- Proposed change: none; do not set gfx.webrender.layer-compositor=true / widget.android.use-surfacecontrol expecting overlay.
- Exists: names research/readback, overlay path not verified usable Android GV162.
- Effect/risk/measure: avoiding wasted experiment/missing frames; n/a.

### G7. Vulkan/WebGPU stay off default
- Status: INFERRED - Confidence: Medium-High
- Where: no vulkan/webgpu pref repo grep
- Code: (absence) gecko-prefs.txt/GeckoPrefs.kt no such line.
- Under-used or over-used: WR Android GLES/EGL, no WR-Vulkan switch. WebGPU dom.webgpu.enabled release-respected since144, Android not default/blocklist (https://bugzilla.mozilla.org/show_bug.cgi?id=1987533); forcing + ignore-blocklist 2021 Mali driver band-family risk.
- Proposed change: none default; lab-only switch if site requires, fallback, not Auto-tune plan.
- Exists in GeckoView 162 / API 29: names bug above, NOT checked AAR.
- Effect/risk: compat only vs GPU crash/missing drawing. Rollback switch off.

### G8. Dither/defer experiment metadata conflicts
- Status: VERIFIED code, Low effect - Confidence: High code
- Where: GeckoPrefs.kt:58; Catalog.kt:52,58; gecko-prefs.txt:26-33
- Code: `gfx.webrender.dithering=false` lab; dither experiment "processor draws" askGlitch unset; image.decode.defer_if_not_visible flip vs decode 2 screens/lazy1500.
- Under-used or over-used: dither per-pixel fill-rich likely negligible, experiment mode label wrong; defer conflicts pre-decode, may white-strip scroll. layout.frame_rate=30 already rejected twice −29.8/−13.7% Catalog.kt:38-41, do not re-propose.
- Proposed change: Catalog metadata askGlitch/mode text, defer why-note; judge white strips.
- Exists: dither/defer names readback GeckoEngine.kt:216 etc.
- Effect/risk/measure: none direct; Auto-tune glitch answer; revert metadata.


## 3. RAM notes
About right median, over-committed tail (R2), warm-cache value possibly lost to child trim bypass (R1), one doubled ceiling mostly private/no-store (R3), all-or-nothing image discard (R4). ProcessCount stays 1 default; proc2 only fixed-confound multi-tab A/B (R5/C8). Measurement first (R7); KeepReady (R8) and small-process/GC (R6) wait evidence. Java heap 15–21/128 is not constraint; no largeHeap correct. 32-bit VA/fragmentation unchecked — sibling /proc hidden Android10.

## 4. CPU and threads notes
Thread count about right/over-subscribed: Stylo ~3, SM helpers 4, WR 4+4, TaskController 4 (repo research, no live dump). Serial extension parse C1, clock ramp C2, mislabelled JIT C3, Stylo0 C4, Io lane C5, priority hint C6, WR backend C7. Already parallel/default: JS parsing/Ion/eager Baseline2/JitHints/bytecode strategy1 (gecko-prefs.txt:37), Wasm tier2 ~2, image decode TaskController render-blocking (old multithreaded_decoding.limit gone GV160, do not reintroduce), network 128/6 per server enough 5 Mbit/s, fetch priority GeckoEngine.kt:154, download priority yields DownloadController.kt:149, parallel GC marking experiment inconclusive. Blind JIT thresholds still unjustified.

## 5. GPU and drawing notes
Hardware WR + GPU process default, plain unreachable, fallback processor never plain, PaintReports escape — keep. Fixes cost unmeasured G1/G3, canvas state G4, tile RAM G5, frame metrics invalid G2, video overlay ceiling G6, Vulkan G7, dither/defer G8. Scroll skate4.0/stationary3.0 GeckoEngine.kt:444 deliberate ~2× tiles, A/B scroll-feel exists. GPU PSS 86 median vs 164 DIAG newest unexplained. No-helper measured 3.5× processor + WebGL broken, retired; fps30 rejected twice.

## 6. Things that are already right (so nobody changes them)
- One content process, fission off, extensions process off, lowMemoryDetection on pending R1 proof (GeckoEngine.kt:134-136); LiveBudget sleep ordering heavy-last/private-never/popup-never, afterTrim avail-aware; TrimGate fail-open.
- Decoded image cap size_factor20 not default4 (~475 MB), 3-min expiry, decode 2 screens, lazy 1500 px, disk cache smart-size, bytecode cache.
- Extension listeners trimmed (background.js:222-254, onCompleted main/sub/style/xhr only), ShieldsBridge separate normal-priority lanes process-wide, Io.exec low/Io.fast normal priorities, startup overlap/prewarm/first-frame engine, bounded frame watch, speculative connect.
- Draw guard design, optimized-shaders off + draw-calls-for-texture-copy on, shader precache subject G3, diagnostics readbacks + CI pref checker (extend new names).
- Codec offering from real MediaCodec list, AV1 not software-offered, own player SurfaceView>30/TextureView≤30/GL optional, thumbnail capture settled/backed-off.
- No largeHeap, heap ~15–21 MB, private/background-network rules untouched by findings.

## 7. Where I disagree with earlier research in the repository (with code or source)
- RAM_FOR_SPEED §4/§6 held trim = engine keeps caches/~100–300 MB warm: unproven, child MemoryController mechanism R1 may bypass; LAB5 worst-case stack caps are ceilings not resident vs 411 MB median.
- gecko-prefs.txt:21 engine viewers "would be 5": omni -1 auto, 5 unverified. :24 memory-cache comment general repeat loads: bug2082596 private/no-store pool. TrimGate.kt:25 level60 comment wrong, code engineReacts right.
- Catalog/OPTIMIZER jitoff label opposite strategy0 (C3); proc2 score weaker than looks single-session (R5/C8); ScrollBoost mechanism proven, experiment-only framing + slop trigger undersells (C2); setPriorityHint neither missing optimisation nor useless, shared-process bound (C6); more parallelism wrong frame Stylo/WR (C4/C7).
- HW_SPEED canvas true-keep pref≠active (G4), use-surfacecontrol A/B no overlay path (G6), GPU-process keep now measured not just isolation; SCROLL tile no-touch agreed speed, RAM experiment now justified PSS spread (G5); DIAG/prompt frame counters drawing health invalid (G2); GeckoPrefs "shortcuts buy speed unmeasured" symmetric necessity unmeasured (G1).

## 8. What I could not check or am unsure about
- No app/Auto-tune/checker run; no tablet/phone measurement. Child trim receipt, discard_factor default162, SurfaceCache cap-hit, bfcache resident MB, memory-pool fullness, parent195 composition, VA/zram, KeepReady child adj/settings in uploads.
- Pref existence: RAM names verified APK omni/libxul; CPU/GPU catalog names via CI script design read-not-run + sources; render-backend-thread-count and WebGPU names not verified GV162; setPriorityHint 162 javadoc not direct.
- Thread counts repo research/Mozilla, no live dump; canvas feature state, defer/layer-compositor/gpu-process actual alpha151 values, Mali partial-present blocklist still in162, GL driver string absent Diagnostics.
- Effect sizes estimates; script deferral safety, load clock boost, phone Android16/17 impact all need device/site tests. GPU PSS 86 vs164, shader compile share, Io stall size unknown.

## 9. Rules that cost speed (only with evidence)
- No hard rule proven costing real speed. Candidates only: one content process/fission/extensions-off trades multi-tab isolation for RAM (R5, evidence inconclusive, keep); kotlin-stdlib/no native/no largeHeap no measured cost in data (heap15–21, engine native does work); ES5/private/background-network no quantified cost found. Do not relax rules on this audit.

## 10. Paste-back list for Claude
- C1 - Strip full-line // comments packaging + guard/stripped tests; audit defer seekbar/players/videoprobe - packaging, manifest.json, kestrel-shields
- R1 - Per-process trim counter; if bypass, A/B lowMemoryDetection(false)+gated forward - GeckoApp.kt, GeckoEngine.kt:136,152, EngineTrimGate.kt
- C2 - ScrollBoost finger-down + tap stop, A/B tablet default-on; separate load boost experiment - BrowserActivity.kt, ScrollBoost.kt, Prefs.kt
- G1 - Auto-tune relax batched-uploads/scissored-clears/pbo one-at-a-time askGlitch, suppress drawLines duplicate + verify - GeckoPrefs.kt, Catalog.kt, OptimizerRunner.kt
- R7 - ProcMem split/event samples/TrimGate reasons - ProcMem.kt, EngineTrimGate.kt
- R3 - A/B browser.cache.memory.capacity=32768 - gecko-prefs.txt:25
- C3 - Fix jitoff label, add jit3 strategy=3 - Catalog.kt, research/OPTIMIZER.md
- R2 - A/B max_total_viewers=4 contentViewerTimeout=1800 - gecko-prefs.txt:22-23 lab switch
- G3 - Auto-tune precache-shaders=false; program-binary later alone - DrawTrial.kt, Catalog.kt
- C4 - Auto-tune stylo0 compare auto/2/0 - Catalog.kt
- R4 - A/B image.mem.surfacecache.discard_factor=2 - gecko-prefs.txt
- G4 - Auto-tune Flip canvas.accelerated=false canvas page askGlitch - Catalog.kt
- C5 - Io.bulk lane thumbnails/APK inspect - Io.kt, BrowserActivity.kt
- R5/C8 - Keep processCount=1; proc2 third arm prelaunch=false multi-tab A/B - gecko-prefs.txt, Catalog.kt
- G2 - Stop FrameMetrics as GPU health; compositor-restart Diagnostics - Health.kt, TabDelegates.kt
- C6 - Visible PRIORITY_HIGH previous DEFAULT - BrowserActivity.kt
- G5 - Optional tile256 RAM experiment after GPU PSS split - Catalog.kt
- C7 - wrbackend1 only after GV162 pref/readback proof - Catalog.kt, GeckoEngine.kt
- R6/R8/G6/G7/G8 - No change pending evidence; Catalog dither/defer metadata - Catalog.kt

I did not run the app; all findings come from reading the repository at kestrel-g-v0.3.0-alpha151.
