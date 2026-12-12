# Auto-tune v2: what the three reports got right, wrong or half right (ATV2a, 2026-12-12)

Owner, 2026-12-12: "I want to do a significant upgrade to the kestrel auto tune feature. I want it to produce a very comprehensive file for ai agents to review and improve the browser. Textureview looks better on this tablet, but it is probably better to use surfaceview but force opengl rendering ... Read each attached report. Do not assume accuracy or correctness. Implement all findings you agree with".

The reports (saved verbatim):
- **M** = `research/EXTERNAL_AUTOTUNE_muse_alpha153_2026-12-11.md` (Muse Spark, read alpha153)
- **G** = `research/EXTERNAL_AUTOTUNE_gemini_alpha151_2026-12-11.md` (Gemini, read alpha151)
- **P** = `research/EXTERNAL_AUTOTUNE_plan_2026-12-12.md` (a plan written for the owner; author not named)

Every claim below was checked in this repository at alpha154 (`geckoapp/build.gradle.kts` versionCode 255) or against the pinned engine itself: pref NAMES were looked up in `libxul.so` + `omni.ja`
of `geckoview-armeabi-v7a-162.0.20261204170453.aar` (the same test `tools/check-gecko-prefs.sh` does). Engine DEFAULTS are mostly compiled in (StaticPrefList) and could not be read offline; v2 reads them
back from the running engine instead (see B2).

## 1. Facts checked

| Claim | Who | Verdict | Evidence |
| :- | :- | :- | :- |
| `nocaptchaobs` and `noformfill` set exactly what is already pinned: pure noise draws that could be "accepted" | M | **TRUE** | `gecko-prefs.txt` lines 58-60 pin `captchadetection.actor.enabled = false`, `signon.rememberSignons = false`, `browser.formfill.enable = false`; `Machine.skipReason` only compares with the run's base config, never with what the engine runs |
| `Catalog.VERSION` stayed 2 while the catalog changed | M | **TRUE** | alpha153 (HWA1d) and alpha154 (BRV2) added 6 experiments and retired `jitoff`; VERSION is still 2, so `history.txt` still trusts results of a different catalog |
| `start_ms` is measured once per process and stamped into every sample of it (pseudo-replication) | M | **TRUE** | `OptimizerRunner.measure`: `if (startMs > 0) metrics[Metrics.START] = startMs` in every sample |
| n = 2 samples back to back in one process, pooled non-detrended baselines, fixed order over the hour | M, P | **TRUE** | `PlanBuilder.build` (2 samples, prior order, baselines only between thirds), `RunState.baselinePool` pools all baselines with equal weight |
| ~20 decisions at a "3 noise units" bar with no family-wise control; correlated frame metrics | M | **TRUE** | `Decider.K = 3.0`, no correction; fps_css/fps_blur/fps_clips/late/scroll are 49 % of BALANCED and move together |
| The smoothness arms sit at the screen's frame cap | P (G2) | **TRUE** | `anim.html` reports frames per second through rAF: the panel is 60 Hz and Calmer redrawing caps at 30; a gain above the cap cannot show |
| Every bench response is `Cache-Control: no-store`, so cache, bytecode and Back cannot be tested | G | **TRUE** | `BenchServer.respond` writes `no-store` for every answer |
| No real or heavy-SPA workload, nothing like claude.ai | M, G, P | **TRUE** | bench pages are js/layout/anim/scroll/input/compat/gl/text; `research/PROFILE_CLAUDE_AI.md` shows ~1,250 module requests and the parent queue as the cost |
| Only one summed memory number, at the end of a pass; no per-process split, no clock/thermal/battery per sample | M, G | **TRUE** | `pssMb()` sums all app processes once per sample; `deviceFacts()` only at the finish |
| Resume does not re-check private tabs | M | **TRUE** | `startRun` checks `PrivateGuard`, `cont()` and `engineReady()` do not |
| Budget accounting is not honest (estimate vs hard 75 min vs counted time) | M | **TRUE** | budget hard-coded `75` in `startRun`; `doneMin` counts suite seconds + a fixed 0.4 min per restart; warm-up, asks and the real restart time are never counted |
| The Settings subtitle is stale ("not yet run on a real tablet") | M | **TRUE** | `SettingsView.kt:258`; two real runs exist (`research/OPTIMIZER.md`, ND7) |
| `opt_prefs` is not in backup/restore | M | **TRUE (by design so far)** | the backup lists named settings; `opt_prefs` is not among them. Restoring an Auto-tune result onto another engine version is not safe anyway (see B9) |
| The glitch question is asked only when the gain is positive, unblinded, on one static page | M | **TRUE** | `Machine.next`: `prelim.gain > 0.0` gates `Action.Ask`; the status line names the experiment |
| `jitoff` tests the opposite of its title (strategy 0 = no off-thread baseline compile) | G | **TRUE at alpha151, already FIXED** | alpha153 (HWA1d) retired `jitoff` and added `jit3` |
| GPU fast paths untested (partial present, PBO, scissored clears, shader disk/precache) | G | **ALREADY BUILT** | alpha153 added `shaders_lazy`, `shaders_disk`, `wr_partial`, `wr_pbo`, `wr_scissor`; alpha154 `wr_optshaders` |
| `gfx.webrender.batched-texture-uploads` has no arm | M (B1), G | **TRUE** | written false by `GeckoPrefs.drawLines`, no catalog entry; name FOUND in 162 |
| bytecode strategy default "0", bfcache "-1 auto", size_factor "4" | G | **WRONG for Kestrel** | pinned: `dom.script_loader.bytecode_cache.strategy = 1`, `browser.sessionhistory.max_total_viewers = 6`, `image.mem.surfacecache.size_factor = 20` (gecko-prefs.txt) |
| `content.notify.interval` worth testing | P | **WRONG** | MISSING in GeckoView 162 (G was right that it is absent) |
| `network.http.rcwn.enabled` worth testing | P | **WRONG** | MISSING in GeckoView 162 (M and G were right) |
| `javascript.options.mem.gc_max_empty_chunk_count` is absent | G | **WRONG** (irrelevant) | FOUND in 162 |
| Names proposed for new arms exist in 162 | M, G, P | **TRUE for**: `apz.displayport_expiry_ms`, `layout.css.stylo-threads`, `gfx.webrender.picture-tile-width/height`, `gfx.canvas.accelerated`, `image.mem.surfacecache.discard_factor`, `browser.cache.memory.capacity`, `dom.ipc.processPrelaunch.enabled`, `media.utility-process.enabled`, `nglayout.initialpaint.delay`, `javascript.options.mem.gc_incremental_slice_ms`, `dom.script_loader.delazification.strategy`, `network.http.speculative-parallel-limit` | `libxul.so` / `omni.ja` string search |
| A compat guard should include `av1-decode` | G | **DISAGREE** | AV1 is switched off on purpose (gecko-prefs.txt, decoder policy); a probe that fails by design says nothing about an experiment. VP9 and AV1 decode support are reported as device facts instead |
| `capturePixels` can replace the owner's glitch question | G | **NOT PROVEN** | P is right that the compositor readback may not contain a fault that happens at present time on the panel. v2 does not drop the question |
| PixelCopy of a SurfaceView shows what the panel shows | (implied by G) | **WRONG** | a plain SurfaceView is scaled by the display hardware after any buffer the app can read; only the TextureView and the own GL renderer can be scored for sharpness from inside the app (P section 4.7 is right) |
| Paired bootstrap CI (2,000 resamples) of the median for 2-8 pairs | P | **DISAGREE** | a bootstrap of 4 to 8 values under-covers badly; M is right: a t interval, bootstrap only as a sensitivity check from 16 pairs |
| Confirmation over two separate runs before applying | P | **PARTLY** | right aim (winner's curse), too slow on this tablet; v2 confirms the winning set on FRESH pairs inside the same run and quotes the confirmation estimate (M's screening + confirmation) |
| A live claude.ai tier (signed in), a replay corpus of recorded real sites, field A/B over days, a Brave reference run | P | **DEFERRED** | each needs an owner decision (signed-in account automated, third-party content in the private repo, 120 MB download over the hotspot, which sites) or survives badly (Android Go kills Kestrel's loopback server while Brave is in front). Written down as open items, not built now |
| Network prefs judged on loopback | G (`net_spec_6`, `net_buf_32k`) | **DISAGREE** | loopback has no DNS, TLS, HTTP/2 or 3 and no hotspot: P is right that protocol prefs can only be judged live. Not added. (`network.buffer.cache.size` is already the Network lab switch) |
| `delazification.strategy = 1` means "concurrent depth-first" | G | **UNVERIFIED** | the value meanings could not be checked offline; not added (a wrong guess is a meaningless arm) |
| `layout.css.stylo-threads = 0` means "no thread pool" | M (C4) | **AMBIGUOUS** | 0 and 1 both end up without a pool in Stylo; v2 tests `1`, which is unambiguous |
| The owner's video idea: a SurfaceView with the GPU (OpenGL) drawing each picture keeps TextureView's sharpness and costs less | owner | **AGREE** | `GlPicture` already does exactly that (bilinear GPU draw onto our own SurfaceView): YT Lite on the same tablet measured it pixel-identical to the TextureView at 58 of 59 pictures a second for a 60 fps film, where the TextureView made the window late on 97 % of frames (`research/YTLITE_SAME_TABLET_2026-12-03.md`). A TextureView redraws the whole app window for every film picture; the own renderer only draws the film into its own layer |

## 2. What v2 builds (agreed findings)

- **B1 video (owner):** Automatic = the own GL renderer on a SurfaceView first (Android 13 or older), the old TextureView / SurfaceView rule only where it cannot run; a crash gives it up for good on this install (no loop through "reset to Automatic").
- **B2 no-op check (M):** at every engine start the runner reads back the RUNNING value of every engine pref the catalog names; an experiment whose every change equals what the engine already runs is skipped as "the engine already runs it this way" (catches the two pinned ones and any future one, including unknown defaults). `nocaptchaobs` and `noformfill` are retired.
- **B3 catalog version 3 (M):** VERSION 3 and a fingerprint test that fails when the catalog changes without a version bump.
- **B4 per-session start time (M):** `start_ms` only in the first sample after a process start; every sample carries its index in that start.
- **B5 context per sample (M, G, P):** thermal status, battery %, battery temperature, plugged, Battery Saver, the four core clocks, MemAvailable, PSS by process kind (parent / tab / gpu / other), app heap, the seconds since the run started and since the engine started.
- **B6 statistics v2 (M, P):** the unit is one engine start; experiments run in seeded, shuffled rounds bracketed by baseline starts; each test start is paired with the time-interpolated baseline around it; a t interval of the weighted log-ratio; a minimum worthwhile effect; Holm across the run; sequential stopping (strict early, futility); the minimum detectable effect is printed for every "no clear difference"; the winning set is confirmed on fresh pairs and the confirmation number is the one quoted.
- **B7 run modes (G, P):** Snapshot (no setting changed, about 5 minutes: the AI report of the settings as they are), Standard (about 2 hours, the 8 most promising unsettled tests), Overnight (6-8 hours, plugged in, every test).
- **B8 blind glitch question (M):** asked on the first start of every drawing test whatever its score, the test's name hidden on screen while drawing tests run, and once per round on a baseline start as a sham (false alarms are reported, not hidden).
- **B9 Settings (M):** Settings shows what Auto-tune applied; Undo stays; the stale subtitle goes. (Backup of `opt_prefs` is NOT added: a result belongs to one engine version, the next run re-checks it.)
- **B10 new pages (M, G, P):** a chat-app page built from a generated module graph (the claude.ai load shape: hundreds of small ES modules through the Shields listener, a long transcript, streaming text, typing), a cache + Back page (cold, warm and bfcache through a cacheable route with ETag / 304), an image feed scrolled by the engine, a capacity ramp (how many animated elements before frames slip: no 60 fps ceiling), wider compat probes (Event Timing with interactionId, LCP, streams, import maps, ...).
- **B11 new arms (M, G):** batched texture uploads, 512 px picture tiles, display-port expiry 15 s, decoded-image cache 12 and discard factor 2, memory cache 32 MB, bfcache 4, one style thread, no spare page process (prelaunch off). Each name FOUND in 162 and held by `tools/check-gecko-prefs.sh`.
- **B12 video lab (owner, G, P):** Kestrel's own player on SurfaceView / TextureView / own GL renderer with a 30 and a 60 fps clip: dropped frames, window frames over 17 / 33 ms, renderer timings, app CPU; sharpness only where it can be measured from inside the app.
- **B13 the AI report (all three):** `kestrel-autotune/2` JSONL (header, device, settings read back, plan, every sample with context, every event, every decision with CI and MDE, noise table, video lab) + `brief.md` (plain summary, tables, reading guide, questions for the reviewer, a ready prompt). Scrubbed before writing (no URL, path, title, page text or host of the owner's browsing). Saved to Downloads (no permission on Android 10), shared, and uploaded to the private repo. `tools/autotune_brief.py` re-reads the JSONL and checks the brief's numbers.
- **B14 quiet tablet (M):** no filter-list, update or diagnostics job starts while a run is active.

## 3. Not built now, and why

| Item | Who | Why not now |
| :- | :- | :- |
| Shields comment strip / deferring seekbar, players, videoprobe scripts | M A1-A2 | a Shields packaging change, not Auto-tune; needs its own web-tests on the stripped output. Open as a follow-up |
| onBeforeRequest narrowing, tracking-classifier off | M A4-A5 | privacy trade-offs: owner decision; Auto-tune never touches Shields (`Catalog.isAllowed`) |
| ScrollBoost finger-down trigger, load boost | M C1-C2 | app behaviour, not a setting the run can flip cleanly; needs field data |
| Replay corpus of real sites, live tier, signed-in claude.ai, field A/B, Brave reference | P | owner decisions and data budget (see table above) |
| Page video with GeckoView's TextureView backend (measure-only) | P | `BACKEND_TEXTURE_VIEW` is banned in the browser by `OwnerRulesTest`; the engine surface is shared by every page; low value next to the own-player lab |
| Automatic pixel band check | G, P | build after validating that the fault shows in `capturePixels` at all (P's validation step); the owner question stays the gate |
| On-device profiler summaries | P | the existing recording button + `tools/profile_digest.py` already give them |

## 4. The v2 run, as built (ATV2b/ATV2c design, written before the code so a cut-off session can finish it)

- **Unit = one engine start.** Every slot of the plan is a fresh process (Restart, warm-up text page, ONE measured pass of the suite). `start_ms` therefore belongs to exactly one sample; the runner still stamps it only into the first sample of a process and adds `ctx_start_idx`.
- **Rounds.** `RunState.slots` grows one round at a time (core `RoundPlanner`): the run opens with one BASE start; each round = the active arms in a seeded shuffle (`java.util.Random(seed * 31 + round)`), a BASE start after every second arm and at the end (`BASE E1 E2 BASE E3 E4 BASE`); the closing BASE of a round opens the next. Planning a round happens when the cursor reaches the end of `slots`, so the engine values read at the first BASE start (B2) are known before any arm is skipped as a no-op.
- **Pairs.** An arm start at time t is compared with the BASE starts right before and after it, interpolated in log space by time (`Pairs.reference`). d = weighted mean over the scored metrics of `Metric.gain(ref, cand)` (positive = better). Noise table: every inner BASE start against the interpolation of its neighbours (a null pair).
- **Estimate.** mean of d, t interval with s_eff = max(s, `D_FLOOR` 0.012, 0.75 x null-pair sd); one-sided p from Student t (`StatsV2.tCdf`, incomplete beta). MEW (minimum worthwhile effect) = 2 %. MDE at 80 % power printed for every "no clear difference".
- **Stopping, per round end.** An arm with >= 3 pairs stops early as a clear win (p < 0.005 and gain >= MEW) or a clear loss (99 % upper bound < 0); futility once half of `maxRounds` have run: 95 % upper bound < MEW. Guards (compat, WebGL, memory, one metric > 20 % worse in every pair, a start that died, a setting that did not reach the engine, the owner saw something wrong) end an arm at once.
- **Final screening verdicts.** Holm across every arm with >= 2 pairs at family alpha 0.05 (one-sided); ACCEPT needs Holm, gain >= MEW and >= 3 pairs; REJECT = 95 % upper bound < 0 or a guard; else INCONCLUSIVE with the MDE.
- **Confirmation.** The accepted set (conflicts removed as before) is measured again on FRESH pairs: `BASE SET BASE SET BASE SET BASE`. Kept when the confirmation mean > 0 with one-sided p < 0.10. Failed and the set had more than one arm: the best single arm gets the same confirmation; failed again: nothing changes. The number quoted is the confirmation estimate, never the screening one.
- **Glitch question (B8).** Asked after the FIRST start of every askGlitch arm whatever its score, and once per round after a seeded BASE start as a sham; the screen shows "a drawing test or the baseline" for both (names hidden). False alarms on the sham are reported.
- **Modes (B7).** SNAPSHOT: 3 BASE starts, no arms, nothing changed (about 5 min; then the video lab and the AI report). STANDARD: the 8 most promising unsettled arms (prior / cost), up to 4 rounds, budget 130 min. OVERNIGHT: every unsettled arm, up to 8 rounds, budget 480 min, only while plugged in.
- **Budget (B2/M).** `doneMin` counts REAL active minutes (`activeSince` mark: restarts, warm-up, asks included; time while paused or closed excluded). A new round starts only if its estimated cost (minutes per start so far, default 1.8) plus the confirmation (7 starts) fits.
- **State file v2.** `v|2`; a v1 file decodes to ABORTED (the guard then boots the owner's own settings).
