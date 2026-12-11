# KESTREL AUDIT — 0.3.0-alpha151
Model: Muse Spark (Mica) | Date: 2026-12-11 (evening) | Latest release audited: **Kestrel G 0.3.0-alpha151, versionCode 252**, tag `kestrel-g-v0.3.0-alpha151` @ `9f99a55e`, branch `claude/admiring-bardeen-ykeskw` @ `13ed18f0` (record/checkpoint commits past tag, no code past tag; re-verified by `git ls-remote --tags` before delivery — no alpha152). Also shipped: **Courier 0.1.0-alpha4** (phone, code 4) @ `3795f105`. GeckoView `162.0.20261204170453` (`geckoapp/build.gradle.kts:19,95-96`). Baseline alpha150 code251 @ `1224e40`. Access: read-only clone read as text; nothing executed, built, run, changed, pushed.

Device/goal frame: Alps 711 MT8168B 4×A53, Android 10 Go API29, armv7, 2GB low-RAM, 600×973@170dpi, no Play, ~5Mbit/s hotspot; Galaxy A15 Android17 phone/Courier. Speed/function/compatibility first, then battery/RAM/CPU; no efficiency change may cost speed/function. Honoured: no news/AI/rewards/wallet/VPN/sync/Tor/telemetry; no Google deps; `:app` kotlin-stdlib only; `:geckoapp` GeckoView only; no own native/largeHeap; private tab nothing saved/sent; background network only conditional list/release/scrubbed diagnostics; vendored keyboard engine untouched; Lighter Google ON; GPU cohort + page-a11y off settled; background download owner-decided.

## 0. Headline
Alpha151 is the AUD8 claim-by-claim pass over two alpha150 audits (18/23 agreed in full/part, `research/AUD8_VERIFICATION_2026-12-11.md`). **Sound as shipped; no regression that should block it.** The biggest item is a real function restoration, not efficiency: F1 — videoprobe.js and player.js shared `window.KestrelVP`, so Kestrel's full-screen player controls IIFE never ran on real pages (since videoprobe landed 2026-11-21, AUD8's date; release note's "since alpha150" understates it). Verified fixed in code: F1 name (`videoprobe.js:75`), F2 process-wide ShieldsBridge lanes (`ShieldsBridge.kt:114-126`), F3 decoclips urgent/hidden (`decoclips.js:99-140`), F5 Courier wake lock, F6 closed-tab look, F7 Courier streams tick, F8 frameThread quit, F10 procedural hidden-gate + full-selector, A1 stage1, A3 maybe guard, A4 epoch, A5 destroyed burst, A7/A8/A11-part/A13. Conceded: AUD8's rejections of A2 timer arm-once, A4(a) cfgFlags clear, A4(b) timeout, A7 phase==INSTALLING return are right; A5's quitSafely-lanes fix would have been unsafe (F2's process lanes are correct).

**.dm proof gate rolls forward:** alpha149's .dm fix proves only from an in-app update after it. If Tj installed alpha150 in-app from alpha149, first alpha150 diagnostics should show `dm=attached`+`compiled=yes`; if he skipped to alpha151 in-app from alpha149/150, same pair on alpha151 is the proof. Hand install proves nothing. No tablet evidence for alpha150/151 in repo — release note says NOT RUN ON TABLET. That, not another code round, is the binding constraint.

## 1. Prior-finding status at alpha151
| ID | Status | Evidence |
|---|---|---|
| A1/N1 private identity | **Stage1 FIXED, stage2 OPEN** | No page log/report incognito `background.js:727,737`; private redirects unremembered, redirFrom per-tab `:1162`. Still host-only `pageIsPrivate`/`tabForPage` `BrowserActivity.kt:1475-1487`; `countBlocked` ungated `ShieldsBridge.kt:324-336`, pending counts keyed by full page URL `background.js:137-145` flushed 500ms — late private count can land on same-host normal tab (numbers only, no URL stored found). |
| A2/N2 PERF19 | **OPEN deferred** | No histogram/cache; decide `background.js:688-711` reports checks/total/max/slow only. |
| A3 VideoFlow maybe | **FIXED, residual C1** | Guard entry+attempt `VideoFlow.kt:219,234`, private host masked. |
| A4 guard/proc | **PARTLY FIXED** | Epoch anti-repopulation + rejection handler done; stale-flags-on-failure accepted by AUD8, conceded. |
| A5 destroyed burst/threads | **FIXED** | Burst guard `BrowserActivity.kt:587`; lanes process-wide. Residual C4. |
| A6/N3/N4 first-frame/eager UI | **OPEN deferred** | buildUi sync `:569`, frame `:584` vs restore `:620-636`. StartTimeline numbers are gate. |
| A7/A8 update strand | **FIXED, residuals C3/C7** | Flag release on start-fail, post-READY log-only, tick re-arm. |
| A9 probe lane | **OPEN deferred** | Unbounded FIFO `DownloadController.kt:293-299`, captures activity/headers, no cancel/coalesce. |
| A10 .dm | **OPEN deferred** | `readBytes()` before cap `UpdateManager.kt:594`; setSize incl. failed dm `:732` (AUD8 hint rebuttal stands); dropOwnCopy before commit `:745`. |
| A11 filter/leases | **PARTLY FIXED** | Lease gap fixed `UpdateManager.kt:222`, `ProcessLife.kt:45`. Cancel not in fetch loop, backoff after fetch, mixed-age advances lastUpdateMs, ReleaseCheckJob any-network `:57` unchanged. |
| A12 RAM/JS | **OPEN deferred** | Caps unchanged (`gecko-prefs.txt:14,22-23,25,33`, LiveBudget 8 live). JS grew slightly, see C2. |
| A13 small | **FIXED** | JSON keep, 4715 notice, BRIEF. KeepReady X9 deferred. |
| X7/X9/X10/Y2/Y3 | OPEN/accepted | sha optional `UpdateManager.kt:491`; KeepReady uptime-vs-elapsed; chip owner-set; starvation counters only; migration note only. |

## 2. Ranked findings (new + remaining)
VERIFIED=read in code; INFERRED=mechanism/magnitude unproven.

| ID | Sev | Evidence | Problem | Smallest fix | Risk | Conf |
|---|---|---|---|---|---|---|
| C1 (new, A3) | M | `VideoFlow.kt:219-222,234` | Transient backgrounding permanently consumes a maybe-probe: per-attempt guard returns without removing maybeAsked key added at entry; tab/frame/URL never re-probed that document even back in foreground. Silent function loss (disguised playlist not found). | Remove key on background-stop (not closed-tab), or mark asked only on terminal answer. | Low | VERIFIED |
| C2 (new, A12) | M | wc measured: document_start **290,312 B/frame** (top 308,862; MAIN 149,314), document_idle 118,175 B; full-line `//` comments ≈**67,971 B (23%)** of document_start + ≈27,269 B idle (content.js 25,912; gate-main 11,873) | ~95KB/frame of comments parsed in every frame of every page on A53. Source comments valuable, shipped bytes not. | Packaging-time strip full-line `//` only, no minifier/code change; guard test (no template literal line starts `//`); web-tests vs stripped output. Zero function risk → ship before measure, attribute via pagetime after. | Low | VERIFIED bytes; saving INFERRED |
| A2 | M-H | `background.js:688-711,697,181` | PERF19 largest own-code per-request cost, still no p50/p95/hit-rate → cache decision unmakeable, round after round. | µs histogram + verdict/type split in existing stats (no A/B); cache after, skip incognito. | Low profile | VERIFIED |
| C3 (new, A7) | M-L | `UpdateManager.kt:484-485,511,706-707,757`; `ProcessLife.kt:45` | Thread *constructor* throw is outside try (only start() inside): verifying/installRunning stick true forever; busy() forever → ProcessLife re-polls 10s forever, process never self-exits. | Move construction inside try / clear flag in catch-all around both. | Low | VERIFIED path, INFERRED likelihood |
| C4 (new, F2/F9) | M-L | `ShieldsBridge.kt:114-126`; `LiveDiag.kt:205-215`, `BrowserActivity.kt:2869,2962,3008` | (a) Shared lanes: dead screen's cosmetic backlog (~2s first build) head-of-line blocks new screen; lazy lane creation on Gecko UI thread, looper blocks. (b) F9 incomplete: UI phase engineFacts() still listFiles+readText disk on UI; "never costs a frame" overstated. PrivateGuard checked at entry not builder run (built-not-sent; upload rechecks `LiveDiag.kt:287,303`). | Pre-create lanes at bridge install off message path / drop stale cosmetic queue on new install; move LastLook/ScriptletSummary into worker builder; recheck PrivateGuard in builder. | Low | VERIFIED |
| C5 (new) | M-L | `background.js:154-158,238,245,694-696,743,746,940,999`; `engine.js:300-319` | Hot-path diagnostics overhead: 5 lstTimed listeners + decide = ~4 performance.now()/request + Date.now() TTL; makeCtx lowercases full URL copy per request. ~5,000 clock reads on 1,250-module page in parent process. | Sample timing 1-in-16 scale (counts exact), ride A2 histogram on sample; makeCtx A-Z scan fast-path skip lowercase alloc. Canary tests. | Low-Med | VERIFIED code, magnitude INFERRED |
| A1-stage2 | M | §1 | Host-only identity residual narrow now: late private counts/attribution. | Cheap slice: key pendingCounts by tabId, send tabId+incognito in cnt, drop closed/mismatched app-side. Full protocol deferred. | Low | VERIFIED |
| C6 (F4 residual) | L-M | `FilterUpdater.kt:265-267`, `Engine.kt:55`, `FilterSetCodec.kt:82` | Streamed write but read-back/cold-start still whole-file readBytes (~6.8MB) beside built set; ~20MB peak claim inflated (~14-15MB if GC prompt, less if lags; built.fs=null only GC-eligible). Direction correct, format byte-identical verified. | read(File) mmap/stream parser; else length-check. Correct the 20MB figure in docs. | Low | VERIFIED/INFERRED arithmetic |
| A9/A11-rest | M-L | §1 | Probe FIFO head-of-line; filter backoff-after-fetch wastes hotspot bytes up to 6h retries, mixed-age partial, cancel gaps. | Cap32 drop-oldest firing onDone(null); fingerprint before fetch; Partial not advancing lastUpdateMs; cancel in read loop. | Med | VERIFIED structure |
| A6 | M | §1 | First-frame race/eager GONE views. | Alpha151 StartTimeline first; gate runtime/lazy one view per change; skip if <50ms. | Low-Med | INFERRED |
| C7 (small) | L | `ProcessLife.kt:45-46`; `UpdateWaitActivity.kt:91`; `VideoFlow.kt:136,191`; `UpdateManager.kt:499-505,594` | Exit re-poll only verify/filter not CHECKING/INSTALLING; AUD8 "verify thread asks exit itself" not in code. Wait-screen re-arm one-shot. Sleep=closed for look (no revive re-trigger). Post-READY exception skips ensureDm/auto-install (nil on API29). .dm length-check trivial. | Re-poll all busy states; re-arm on any failed proceed; revive look; isolate ready-notice try; `if length>MAX delete` before readBytes. | Low | VERIFIED |

Sleep audit: improved again (decoclips hidden no-timer, procedural hidden-gate, Courier wake/streams, VideoFlow guards). Still away: probe retries in-flight, KeepReady hold, auto-download by owner design, filter/release cancel gaps, Gecko content tree UNVERIFIED. Timers scan clean: no background setInterval, diagnostics foreground-gated.

## 3. Device gates (ordered)
1. Record installed version; install alpha151 **in-app** from alpha149/150 → first diagnostics `dm=attached`, `compiled=yes`, engine-ready time. Hand install = no .dm proof.
2. F1 spot-check: full-screen video page, Kestrel controls driver works (was dead); decoclips scroll-hold instant; hidden tab no tick; Shields switch+reload guard freshness.
3. Courier alpha4 on phone: download-for-tablet ends → wake lock released promptly; HLS outage retry.
4. StartTimeline frame-vs-runtime, PERF19 histogram (C5/A2 ship before), one-knob RAM A/B judged by kill/trim counters.
5. Private canary: private tab same-host as normal, close private, check counts/reports attribution (A1 stage2 evidence).

## 4. Could not check
No device run, no diagnostics attached; CI-green from records not re-run. GeckoView private partitioning, pref honoured in GV162, PackageInstaller size acceptance UNVERIFIED. WebView flavour not audited. Magnitudes prior-repo/arithmetic, not remeasured.

## 5. Paste-back action list
C1 - maybeAsked remove on background-stop - VideoFlow.kt
C2 - Packaging strip full-line // comments + guard test + stripped web-tests - packaging, kestrel-shields
A2/C5 - PERF19 histogram + sampled timing + makeCtx lowercase fast-path - background.js, engine.js
C3 - Thread construction inside flag-clearing try - UpdateManager.kt
C4 - Lane pre-create/stale-queue drop; LiveDiag disk facts to worker + PrivateGuard recheck - ShieldsBridge.kt, LiveDiag.kt, BrowserActivity.kt
A1 - pendingCounts by tabId + cnt tabId/incognito - background.js, ShieldsBridge.kt
C6 - Streaming/mmap codec read; correct peak figure - FilterSetCodec.kt, FilterUpdater.kt, Engine.kt
A9/A11 - Probe cap; filter fingerprint-first/Partial/cancel - DownloadController.kt, FilterUpdater.kt
A6 - StartTimeline then first-frame gate/lazy views - BrowserActivity.kt
C7 - ProcessLife re-poll all busy; wait re-arm; revive look; .dm length-check - ProcessLife.kt, UpdateWaitActivity.kt, VideoFlow.kt, UpdateManager.kt

I did not run the app; findings are from reading the repository at alpha151.
