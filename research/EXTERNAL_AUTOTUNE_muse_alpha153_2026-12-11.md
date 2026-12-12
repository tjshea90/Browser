# Kestrel Auto-tune upgrade — comprehensive design for Claude Code

Reviewer: Mica (Muse Spark), 2026-12-11. Read-only review; no repo code executed, built or changed.
Baseline verified 2026-12-11 evening: **kestrel-g-v0.3.0-alpha153, versionCode 254, tag `cb6979b`** (`geckoapp/build.gradle.kts:95-96`) — newer than the alpha151 of the HWA1 audit. Alpha152/153 (AUD9/HWA1d) already landed: TrimGate child-process gate, `jit3`, five graphics Auto-tune arms, `drawLines` omitting Auto-tune-set names. Statistics, runner and bench pages are unchanged since alpha151.
Owner evidence incorporated: (1) TextureView video looks much better on this tablet — already shipped as TV1, see §7.6; (2) Brave loads/navigates claude.ai faster than Kestrel — hypotheses in §8.
Hardware: MT8168B, 4× Cortex-A53 one cluster/one clock, Mali-G52 MC2, 2 GB RAM, Android 10 Go API 29, 32-bit, 600×973 @170 dpi, ~5 Mbit/s flaky hotspot, no Play services. GeckoView 162.
Priorities: speed, functionality, page compatibility first; then battery/RAM/CPU. Nothing below may break browsing, slow the default path, touch private tabs, or add background network. Auto-tune network use is explicit, owner-initiated, data-budgeted.

## 0. Executive summary — what to build

Current Auto-tune is a **well-guarded safety screen**, not a measurement instrument. Its plumbing is strong (restart-per-config, read-back verification, boot-guard rollback, resumable state, privacy deny-list, loopback bench server, private-tab refusal). Its statistics cannot support the decisions it makes: n=2 back-to-back samples per candidate in one process, deterministic order over ~1 h, pooled non-detrended baselines, ~20 comparisons with winner selection, correlated metrics treated as independent, no clock/thermal recording, and **no real page-load metric at all** — every page is loopback synthetic, so cache, preload, script-loading and heavy-SPA effects are judged on proxies that may not contain them. Two catalog experiments are provable no-ops.

Build, in phases (§9): **(P0)** fix the no-ops, catalog versioning, budget honesty, per-sample device state; **(P1)** a daily-browsing corpus of 12 seeded local fixtures + task matrix + compat guardrails, reusing pagetime; **(P2)** paired interleaved ABAB design with A/A pilot, power sizing, CI decision rule, screening+confirmation; **(P3)** versioned log bundle (`summary.md` + `trials.jsonl` + manifest + plan, checksummed, raw trials) exportable in one file for Claude/Muse/Gemini; **(P4)** ranked experiment catalogue (§7) run through the new harness, starting with shields comment strip/defer, ScrollBoost finger-down, batched-uploads arm, memory-cache and discard-factor arms, own-GL video trial.

Do not throw away the existing machine: keep boot guard, restart-per-config, read-back, deny-list, combined-confirmation gate. Replace the *measurement core* (corpus + pairing + decision + log), keep the *safety shell*.

## 1. Current Auto-tune inventory (alpha153, verified)

Files: core pure-Kotlin `core/.../optimizer/{Catalog,Config,Metrics,Decide,Machine,RunState,Report}.kt`; Android `geckoapp/.../optimizer/{OptimizerActivity,OptimizerRunner,BenchServer,OptimizerApply,OptimizerGuard,OptimizerStore,ProcessRestart,RestartActivity}.kt`; bench pages `geckoapp/src/main/assets/bench/{common.js,js,layout,anim,scroll,input,compat,gl,text}.html` + `clip.mp4`; tests `OptimizerPartsTest/OptimizerSimTest`, `tools/optimizer_digest.py`, `tools/check-gecko-prefs.sh:48-53` (every catalog engine name must exist in pinned GeckoView). Design doc `research/OPTIMIZER.md`. Settings entry `SettingsView.kt:256-260` (subtitle "First version, not yet run on a real tablet" is stale — two real runs cited in `Catalog.kt:38-40`).

Catalog: 26 experiments, 4 retired (`hw2` 3.5× CPU/WebGL broken; `fps30` rejected twice −29.8%/−13.7%; `fontations` name unreadable in shipped engine; `jitoff` strategy 0 was the opposite of its title), 22 plannable, **20 actually measured** on the default hardware-drawing base (hw1 + wrpaths_swgl skip). Every experiment `restart=true`. Plan (`Machine.kt:19-41`): baseline×2, experiments in prior order in thirds with baseline×1 between, combined×2, closing baseline×2 = 48 suite passes + up to 20 borderline extras + ~24 process restarts. Plan estimate 106 min vs hard budget 75 min (`OptimizerRunner.kt:96`) vs ~45 min accounted — budget accounting omits warm-up, boot, ask and pause time.

Metrics (`Metrics.kt:20-33`, BALANCED): script_ms .18, layout_ms .09, fps_css .10, fps_blur .10, fps_clips .14, late_pct .05, scroll_gap_p95 .10, input_p95 .14, start_ms .05, cpu_ms .05. Guards: compat_pass (26 probes), gl_ok, mem_mb (single end-of-suite PSS sum). **Not collected:** pagetime/real load timing, any network metric, frame-present timing, clock/governor/thermal/battery per sample, energy, peak PSS, per-process PSS split. `deviceFacts` captured once at finish (`OptimizerRunner.kt:409-417`). `start_ms` measured once per process and stamped identically into both samples — pseudo-replication. The two samples per step run back-to-back in one process (sample 2 inherits warmed JIT/caches).

Decision (`Decide.kt`): weighted log-ratio gain vs pooled baseline medians; accept iff gain ≥ `max(2.5%, 3·noise·√(1/nCand+1/nBase))` and every sample better; borderline gets a 3rd sample; guards compat/GL/PSS (>60–140 MB)/worst-metric >20%/owner glitch answer (askGlitch only, unblinded, static text page, only when gain > 0). Combined must accept and beat best-single − thr/2.

Strong plumbing to keep: boot-guard rollback to base on any abnormal start (`OptimizerGuard.kt:16-28`), resumable state, read-back pref verification (`OptimizerRunner.kt:188-221`), privacy deny-regex + apply allow-list (`Catalog.kt:100-105`), loopback token bench server (`BenchServer.kt:14-39`), private-tab refusal at start, settled-history keyed by engine+catalog version, one-level Undo, combined confirmation.

## 2. Flaws, ranked (fix these; §9 phases)

1. **Sample size / pseudo-replication.** n=2 (3 borderline), same process, start_ms literally duplicated. Median-of-2 = mean; noise from 2–6 baselines unstable; K=3 is not a t-critical value at these df.
2. **Deterministic order + drift.** Fixed prior order over ~45–75 min on passively cooled MT8168B; early experiments systematically advantaged. Baselines pooled equal-weight, never detrended, never paired to neighbouring candidates. Re-deciding early experiments against later hotter baselines biases gains up.
3. **Multiple comparisons / winner's curse.** ~20 candidates at nominal ~3σ with independence-assuming noise; frame metrics are ~53% of weight and highly correlated. Accepted set ranked by observed gain; best-single is max of noisy estimates. No family-wise/FDR control, no shrinkage, no confirmation run.
4. **Cache contamination.** Bytecode cache, shader program-binary disk cache (survives rollback — rollback restores prefs, not caches), image/script caches persist across configs in step with order.
5. **No-op / unknown-direction experiments (verified).** `nocaptchaobs`/`noformfill` set exactly the values already pinned in `gecko-prefs.txt:57-59`; skip check never compares against that file or engine defaults (`Machine.kt:175`). Pure noise draws that can be "accepted" and pinned. Same risk unverified for stylo2/gcsmall/nursery/jit3; Flip direction unknown a priori (wrpaths may switch a default-on feature off).
6. **Construct validity.** Loopback synthetic only: bytecode, defer_decode, proc2, scroll pre-draw, cache/preload judged on proxies. proc2 in single-session bench may not spawn usefully while PSS cost fully counted. rAF fps capped at 60 Hz compresses frame-time differences. Input synthetic, not keyboard/touch path.
7. **Guardrail gaps.** Compat = 26 API-presence probes, no rendering correctness. Visual quality owner-checked only for hw1+5 graphics, one static page, unblinded, only when gain>0; dither/wrpaths/defer_decode/shaders_disk have no quality gate. Memory guard single end-of-suite PSS, generous 60–140 MB (combined 200 MB) on 2 GB.
8. **Governor/thermal/clock unobserved.** Pause only ≥SEVERE before a pass. cpu_ms conflates work with clock; BATTERY priority is not an energy measurement.
9. **Background interference uncontrolled.** Update checks, filter updates, LiveDiag uploads, keep-ready not paused; brightness/a11y/other apps unrecorded.
10. **Budget/time honesty** (106 vs 75 vs ~45 vs wall). **Catalog.VERSION stayed 2** across alpha153 catalog changes despite its comment (`Catalog.kt:33-34`). Resume doesn't re-check PrivateGuard; `opt_prefs` not in backup/restore; applied prefs never expire or show in Settings.

## 3. Metrics plumbing that already exists (reuse, don't rebuild)

- `pagetime.js` (document_start, top-frame, isolated world, ES5): Navigation Timing (dns/con/tls/ttfb/dcl/load/nt/rd), **FCP and LCP**, resource aggregates (count/cache/KB/slow/protocols/kinds/3 slowest host-only), 100 ms-timer main-thread lateness `lm`, post-load 2.5 s rAF cadence `fm`, nodes/scripts/frames, hid/pt validity. Relay range-checked in `background.js`; app adds shields/net/avail/cpu/tabs context (`BrowserActivity.kt:2907-2933`). Private tabs dropped.
- `PageTimes` tap→paint/done; opt-in scroll gaps `sg`; typing wait `typ`; page errors `jserr` (uncaught/rejections/resource failures, **not** console.*); video `getVideoPlaybackQuality` deltas; Diagnostics/LiveDiag fields; per-site aggregates.
- `ProcMem` PSS per process kind every 60 s (useless per-trial unless bracketed); `CpuMeter` 5 s/proc, cpufreq only at busy moments; thermal status + power-save present, **no °C, no battery/energy** except Auto-tune % gate; `TrafficStats` UID bytes not trial-bracketed; frame watch is app-window FrameMetrics, no page frame histogram; `capturePixels()` exists guarded, synchronous/perturbing, render check human-only.
- **Missing:** INP (no event observer — Gecko 162 supports Event Timing + interactionId, addable ES5); longtask/CLS **not in Gecko** (Chromium-only — keep lateness timer, add histogram, never label TBT/CLS); script-parse/style/layout/raster split (no web API; Gecko profiler spot-checks only); console capture; raw per-trial records; cheap Navigation Timing fields not yet read (domInteractive, responseEnd, transfer sizes, notRestoredReasons).

Owner field data (71 uploads, alpha146): PSS parent 195 + content 91 + GPU 86 + media/utility/crash ~44 ≈ 411 MB, free median 776 MB; 191 critical memory signals, 13 content kills; FCP median 1.38 s, load 4.3 s, main thread late 63–96% on busy sites; scroll clock 1,495→1,884 MHz/300 ms, boost 1,967/2,001. Loads are CPU-bound. These size the corpus and the power maths; they do not estimate paired variance.


## 4. Corpus: mimicking daily browsing

Principles: **local seeded fixtures are the decision corpus; live sites are compat/indicative only** (live content/ads/bot-checks variance dwarfs a 5% effect and pairing can't fix it). Fixtures served loopback via existing BenchServer pattern, byte-identical across arms, checksummed, no credentials, synthetic content only (no copied site HTML). Every fixture declares success checks so "fast because broken" fails compat. Weights fixed in advance, changed only between corpus versions. Existing bench pages retained as separate **micro suite** (attribution: script vs layout vs raster); corpus measures whether daily browsing got faster. Never merge scores.

12 archetypes, calibrated once on-device to cold FCP ~0.5–3 s / load ~2–8 s, then frozen+checksummed:

| # | Archetype | Cost shape | Weight |
|---|---|---|---|
| 1 | Search results | ~800 nodes, text, thumbs | .12 |
| 2 | News article | ~1,500 nodes, hero, iframes, late slots | .12 |
| 3 | SPA shell (chat/mail-like synthetic) | large JS bundle, virtualised list, mutations | .14 |
| 4 | Feed infinite scroll | cards, images, IntersectionObserver | .10 |
| 5 | Video watch | player+rail, local 360/480/720p | .12 |
| 6 | Shopping listing+product | grid images, filters | .08 |
| 7 | Docs/wiki long article | long text, tables, anchors | .06 |
| 8 | Dashboard/charts | canvas 2D, timers | .05 |
| 9 | Form-heavy dummy | inputs, validation, synthetic values | .05 |
| 10 | Image gallery | mixed formats, decode-bound | .05 |
| 11 | Forum thread | deep DOM, editor stub | .05 |
| 12 | Maps/canvas/WebGL-lite | pan/zoom, isolated last | .06 |

SPA fixture is the claude.ai stand-in: many small module scripts (target ~1,000+ requests shape via generated modules), stencil/compile load, composer typing, history scroll — **no credentials, no real account, no copied code**. It exists to measure per-request parent-queue, bytecode, jit3 and content-script parse effects (§8).

Task matrix per fixture (subset where marked): cold load (cache cleared/new origin token), warm reload, repeat visit (away+back via address, not back button), back/forward with scroll restore check, tab switch away 10 s/back, app-driven scroll (pan-zoom controller, not JS synthetic — different compositor path), trusted typing fixed string/rate, find-in-page (`session.finder` exists), video play 20 s/seek/fullscreen (native and in-page separate variants, never mixed), idle 10 s. Fixed order load→settle→interact→scroll→idle.

Compat guardrails, pass/fail per fixture×arm, after timing once per arm (capture perturbs): render bands/ink coverage vs fixture-declared row geometry (automates human text.html; store pass/fail+numbers, not image, unless owner opts in — synthetic content safe); DOM canary tokens/counts; jserr + console counts vs declared expected (one fixture deliberately throws); layout boxes/overflow/sticky; video rendition floor/dropped ceiling/audio/fullscreen; 26-probe + GL; interaction success (typing exact, find count, filter changes, form echoes). Any compat failure rejects that arm for that fixture regardless of speed; failures reported, never dropped from stats silently.

Live allowlist: small owner-chosen public no-login pages, host-only logging, no capture, no form submit, trivial volume, stop site on bot-check (`ch` flag), never pooled with fixtures, never primary endpoint. Privacy: reuse PrivateScrub/DiagScrub/private-tab exclusion; schema has no free-text field for credentials to land in; typed strings synthetic, log length+hash; abort/discard if private tab opened; dedicated tab closed + site data cleared after.

## 5. Experiment design

Unit of pairing = block (fixture × task × repetition): one A + one B back-to-back, order randomised (seeded RNG, seed logged; permuted blocks ABBA/BAAB), fixture order randomised/rotated. Interleaved ABAB so heat/battery/network drift is shared, not confounded — the key upgrade over pooled baselines. Restart-bound factors: trial = mini-session (restart→warmup→mini-corpus→restart other arm); pairing/analysis at session level, restart cost budgeted explicitly (~25 s each). One **pre-registered primary endpoint** per experiment (composite weighted geometric mean FCP+load, or targeted metric e.g. typing INP), written in run header; everything else secondary/guardrail. Changing primary after seeing data invalidates error rates.

Warmup: 1–2 neutral + 1 corpus load discarded by rule after any restart/config change, logged as warmup. Cache state is a factor (cold/warm separate tasks, explicit clearing), never mixed in one endpoint. Thermal/battery gates: start block only thermal ≤light and battery ≥40% or plugged; pause ≥moderate, resume ≤light; log gate events; record thermal/power-save/battery/plugged/clocks at block boundaries. Background quiesce: no downloads/filter updates/uploads/other tabs during blocks; screen on, fixed brightness if possible. Settle rule identical both arms.

Power (paired log-ratio, α=.05 two-sided, 80%): σ_d=0.05 → 9 pairs for 5%; 0.08 → 22; 0.10 → 33; 0.15 → 75; 0.20 → 132; 10% needs roughly quarter. Floor 8 pairs regardless. 5% ≈ 69 ms FCP / 215 ms load at owner medians. **σ_d unknown until measured: first run is A/A** (identical arms) on 4 fixtures to measure σ_d per fixture/task and harness bias (mean d≈0). Planning values: loopback fixtures σ_d 0.05–0.12 FCP/load, interaction 0.10–0.20, live ≥0.20. 12 fixtures×4 reps=48 blocks detects ~5% composite if σ_d≤0.12; per-fixture (4 pairs) only 15–25% — descriptive only. Pseudoreplication: restart-bound unit is session, not load; hierarchical model or session×fixture aggregates; state unit in report. Estimate composite σ_d directly from A/A, don't assume fixture independence.

Decision: report n pairs, mean log-ratio, % effect, 95% CI (t; bootstrap sensitivity n≥16), median ratio, sign fraction. Accept iff primary CI excludes 0 improving **and** estimate ≥ minimum worthwhile (suggest 3% load/FCP composite, 5% interaction) **and** no guardrail breach **and** compat all-pass. Reject if CI excludes 0 worsening or guardrail breach. Else inconclusive→keep A, or extend under sequential rule. Invalid block excludes both arms, reason-coded, never outcome-based exclusion; invalid >20% or arm-differential >10pp stops run (differential missingness is a finding).

Sequential: fixed n preferred for restart-bound; else group-sequential looks 50/75/100% O'Brien-Fleming z≈2.96/2.36/1.99 + futility conditional power <20%. Current borderline-extra-sample is mild optional stopping — do not scale unchanged. Many experiments: Holm for accept family, or screening (BH) + **confirmation run of winners on fresh blocks/session** — confirmation estimate is the one quoted (winner's curse). Secondary metrics CIs, no decisions. Guardrails fixed thresholds: compat/GL loss reject; PSS composite +>60 MB or peak +>10% reject/flag (block-boundary PSS, not 60 s cadence); CPU-time +>10% with gain <5% flag, idle CPU any increase flag; single-metric >20% composite or primary-adjacent >10% CI-excluding-0 reject; errors/crash/kill reject, crash-loop stop immediately; live bytes +>15% flag; video dropped/stall ceiling reject; privacy scrub failure discard run.

Factorial: suspected interactions (draw×a11y, cache×bytecode, stylo×GC, image-decode×framevisibility, scroll-feel×boost) as 2×2 randomised blocks of 4, interaction contrast on log scale; interaction SE ~2× main, ~4× blocks for same size — screen at larger minimum effect. >2 factors: fractional factorial screening only, then confirm combination head-to-head. Combined-vs-best-single remains final safety gate. Pref existence: every candidate enters via checker-covered path (gecko-prefs/GeckoPrefs line/labOverrides/DrawTrial/Catalog) so CI proves GV162 existence; readback-only/research names marked unverified, never ship as silent no-ops. Live vs restart declared per arm; start-only prefs use existing snapshot/restart bar.

## 6. Metrics and log format (the uploadable bundle)

Per-trial metrics: nav phases (dns/con/tls/ttfb/responseEnd/dcl/domInteractive/load, nt, redirects, hid/pt), FCP, LCP (+report time), resources (count/cached/KB/slow/kinds/protocols, labelled lower-bound cross-origin), main-thread lateness max/total/ticks + histogram buckets [50–100,100–200,200–500,500–1000,>1000] ms, frame gaps post-load + during scroll (n, >50, >100, max; p50/p95/p99 where n allows), INP + input-delay/processing/presentation split + typing wait, find time/count, video ttff/dropped/corrupt/stalls/rendition/seek, errors by kind, compat pass/fail detail, PSS parent/tab/GPU at block boundaries (+peak), CPU %/cpu_ms per process, clocks per core, thermal/power-save/battery/plugged, avail MB, UID rx/tx delta, startup/tab-switch where task applies. Script/style/layout/raster split only via profiler spot-checks, labelled as such. Energy: bracket long runs with charge-counter delta if device exposes it (probe first), coarse guardrail only.

Files per run, exported as **one bundle file** (zip or single MD with embedded JSONL — owner uploads one thing to Claude/Muse/Gemini):
```
corpus-run-<runId>/  summary.md  trials.jsonl  corpus-manifest.json  plan.json
```
`runId=YYYYMMDD-HHMMSS-<6hex>`; UTC + monotonic offsets. Schema `kestrel-corpus/1`; additive fields within v1, rename/re-unit bumps /2; units in field names (`_ms,_kb,_mb,_pct,_count`); `-1`=measured-absent, `null`=N/A, never 0 for missing. Caps ≤2,000 trials / ≤4 MB JSONL / ≤4 KB per line; truncation flagged, never rotate early trials. Footer sha256 of prior JSONL + manifest; summary repeats both; corrections via amendment line. Raw trials immutable; every aggregate recomputable by script whose version is recorded. No URLs (fixture ID/live host only), paths, titles, page/typed text, filenames, IPs, tokens; `note` fixed vocabulary only; every numeric range-checked at write.

Header: schema, run_id, started, app version/code, engine build, device (model optional owner-approved, sdk/cores/RAM), corpus version+manifest sha+fixture count, design (kind, primary, min_effect, planned_pairs, seed, sequential rule), arms A/B label+config_hash (diff in plan.json), capabilities (`supportedEntryTypes`, inp/longtask/layout_shift booleans). Trial: seq/block/rep/fixture/task/arm/position/warmup/valid+reason, timestamps, nav/resources/main_thread/frames/inp/video/find/errors/compat/device_state/bytes objects as §5 metrics. Block (derived, marked): order, primary A/B, log_ratio. Footer: ended, counts, invalid, truncated, hashes, decision+reason fixed vocabulary.

Example skeleton (abbreviated; full field list above is normative):
```json
{"type":"header","schema":"kestrel-corpus/1","run_id":"20261212-101500-a1b2c3","started_utc":"2026-12-12T10:15:00Z","app":{"version":"0.3.0-alpha153","code":254},"engine":{"gecko":"162.0.20261204170453"},"device":{"sdk":29,"cores":4,"ram_mb":2048},"corpus":{"version":"corpus/1","manifest_sha256":"<hex>","fixtures":12},"design":{"kind":"paired-abab","primary":"load_composite","min_effect_pct":3,"planned_pairs":36,"random_seed":12345,"sequential":"futility-only@50%"},"arms":{"A":{"label":"baseline","config_hash":"<hex>"},"B":{"label":"pref-x","config_hash":"<hex>"}},"capabilities":{"entry_types":["navigation","resource","paint","largest-contentful-paint","event"],"inp":true,"longtask":false,"layout_shift":false}}
{"type":"trial","run_id":"20261212-101500-a1b2c3","seq":17,"block":9,"rep":2,"fixture":"spa-shell","task":"cold-load","arm":"B","position":1,"warmup":false,"valid":true,"invalid_reason":null,"t_mono_ms":812340,"nav":{"nt":0,"dns_ms":0,"con_ms":0,"tls_ms":-1,"ttfb_ms":12,"fcp_ms":1380,"lcp_ms":1710,"dcl_ms":2100,"load_ms":4300,"hid":0,"pt":0},"resources":{"count":142,"cached":0,"kb":1830,"js":38,"css":9,"img":61,"xhr":24},"main_thread":{"lag_max_ms":420,"lag_total_ms":2600,"lag_ticks":31,"lag_hist":[18,7,4,2,0],"nodes":5210,"scripts":44},"frames":{"postload_n":148,"gap50":6,"gap100":1,"gap_max_ms":88},"inp":{"interactions":6,"inp_ms":184,"typing_n":40,"typing_wait_avg_ms":38},"video":null,"find":null,"errors":{"js":0,"console_error":0},"compat":{"pass":true,"bands_ok":true,"text_ok":true,"layout_ok":true,"failed":[]},"device_state":{"thermal":0,"power_save":false,"battery_pct":87,"plugged":true,"avail_mb":640,"pss_parent_mb":180,"pss_tab_mb":420,"pss_gpu_mb":60,"clock_mhz":[1500,1500,1200,1500]},"bytes":{"uid_rx_delta":1900000,"uid_tx_delta":42000},"note":null}
{"type":"footer","ended_utc":"2026-12-12T10:47:00Z","trials":74,"blocks":36,"invalid":2,"truncated":false,"jsonl_sha256":"<hex>","manifest_sha256":"<hex>","decision":"inconclusive","decision_reason":"ci-includes-0"}
```
summary.md: hypothesis, schema/corpus/app/engine, design, arms, Decision (effect %, CI, n, sign, invalid, guardrails, compat), primary table, per-fixture descriptive table, secondary CIs, guardrails/compat, validity/deviations (warmups, thermal pauses, missing-metric rates), reproducibility (hashes, analysis version, A/A σ_d reference). Analysis script in repo (`tools/corpus_digest.py`, sibling of optimizer_digest.py) recomputes summary from JSONL; Claude/Muse/Gemini get summary+raw+plan+manifest, so any claim is checkable.


## 7. Candidate experiment catalogue, ranked

Format: switch/current → hypothesis; risk; guardrail; GV162-exists basis; live/restart. All restart arms memLimit default 60 MB unless noted. Retired/do-not-run §7.8.

### 7.1 Shields / per-frame JS (largest serial-CPU item)
Current: 290,312 B unique all-frame document_start/frame (308,862 top frame), ~68 KB full-line comments unstripped, 181,905 B background.
- **A1 Strip full-line comments at packaging.** No switch (build transform). ~5–15 ms/frame less parse (estimate, desktop proxy scaled). Risk template literals/`//` in strings. Guardrail full-line only, guard templates, web-tests on stripped output, byte-diff audit. Ships with build; A/B by version/digest.
- **A2 Defer seekbar.js 18,345 B + players.js 14,597 B + videoprobe.js 6,494 B** document_start/all-frames → document_idle/media-signal, one file at a time (`manifest.json:191-196,214-219,310-315`). ~39 KB/frame less doc-start parse. Risk missed player hooks. Keep guard/gate/scriptlets/codec at doc-start. Extension reload.
- **A3 pagetime batching** (18,550 B; ~1.5% heavy-page main thread). Small, free. Keep totals identical.
- **A4 Tracking-classifier annotate off** — ~2 ms/request parent (1,254 req ≈2.5 s claude.ai profile). Privacy-adjacent, Catalog deny-pattern blocks it: **owner decision, lab-only, never silent default.** Exists readback-only = unverified.
- **A5 onBeforeRequest narrowing** — blocking listener+serialisation 34–38% parent busy window; biggest claude.ai-class win if first-party module CDNs skip dispatch. Match patterns include-only, tabId -1 escapes: design first, Shields-off parity tests.

### 7.2 Drawing / GPU
Default GPU-with-fixes; plain mode unreachable; fallback processor. Safe switches off for text-band fault, cost unmeasured.
- **B1 `gfx.webrender.batched-texture-uploads=true`** (missing arm; current false `GeckoPrefs.kt:77`). HardwareOnly+askGlitch, one at a time, <5% keep off. Checker-covered. Restart.
- **B2 wr_scissor / B3 wr_pbo** arms exist (`Catalog.kt:67-70`), pbo last. **B4 wr_partial** likely no-op (partial present blocklisted Mali-Gxx) — run last/drop; null proves nothing about others.
- **B5 shaders_lazy** (`precache-shaders=false` vs current true + program-binary-disk=false = recompile every cold start): cold-start saving vs first-scroll hitch; split cold/first-scroll metrics. **B6 shaders_disk** only after B1–B3 clean.
- **B7 Canvas flip `gfx.canvas.accelerated=false`** current unset/default unknown; if blocklisted, proves inactive. Flip makes checker-covered. Canvas fixture + askGlitch.
- **B8 wrpaths/defer_decode flips** exist; defer conflicts decode-2-screens-ahead+lazy-1500, judge white strips. Dither arm lacks askGlitch, label wrong in chip mode — metadata fix.
- **B9 Picture tile 256×256** (`gfx.webrender.picture-tile-width/height`, default 1024×512 wastes column at 600 px): 0–15 MB GPU PSS. **Unverified GV162.** After GPU PSS split, judge PSS.
- **B10 WR render-backend threads=1**: **unverified GV162**, existence proof before arm.
- **B11 Scroll-feel scroll0/scroll2** exist, current level 1; judge blank-edge+PSS not bench only. Live in Settings, restart in Catalog.

### 7.3 CPU clock / threads / JIT
- **C1 ScrollBoost finger-down trigger + default-on A/B.** Current off, move-triggered. Clock high for first frames (1,495→1,967 MHz class). Keep 40 s cap, thermal/battery stops, tap-no-drag grace, tablet-class only. Live.
- **C2 Load/tab-revive boost** same spinner capped to load end, separate experiment, hard cap. Live.
- **C3 jit3** arm exists (strategy 3 vs default 2); judge real lateness+CPU-sec on SPA fixture, not bench. jit1 variant only if jit3 moves.
- **C4 stylo0** `layout.css.stylo-threads=0` (missing; auto ~3, stylo2 −3% noise twice). Compare auto/2/0. Checker-covered once added.
- **C5 gcpar/gcsmall/nursery** exist; LAB5 emulator noise; PSS hypothesis, tablet verdict required. **C6 bytecode -1** exists; needs repeat-load workload, bench can't judge.

### 7.4 RAM / caches
- **D1 TrimGate verification + threshold A/B.** Hold ≥350 MB, both process classes gated (alpha153). Counters held/sent per class, leave/return PSS, Back/tab time, in-front kills; variants 250/450 only with kill data. Decides D2–D6 sizing.
- **D2 Memory cache 32768 or remove line** vs 65536 (`gecko-prefs.txt:25`): pool private/no-store only, auto cap 32 MB; up to 32 MB parent ceiling. `browser.cache.memory_limit` missing — do not use. Checker-covered.
- **D3 bfcache 4/1800** vs 6/3600: frees ≤2 frozen viewers in tail. Lab switch, Back hit/time + PSS peak + kills.
- **D4 LiveBudget steps +150 MB**: fewer live tabs tail vs reloads; tab-switch/sleeps/kills. Live.
- **D5 `image.mem.surfacecache.discard_factor=2`** current unset (default unverified 162): half decoded images survive pressure. Name verified in libxul strings; checker once added.
- **D6 Surfacecache size_factor / min_expiration 180000→60000 / framevisibility 2→1 / lazy margin 1500→600 / decode_bytes 65536→16384**: one at a time, scripted scroll+PSS; trade against D5/C1, don't stack. Checker-covered.
- **D7 Animated decode threshold 20480→8192**: GV160-verified only, unverified 162.
- **D8 Disk cache: no experiment.** Smart-size unpinned deliberate; capacity pin known trap.

### 7.5 Processes
- **E1 proc2 three-arm**: 1 vs 2 vs 2+`dom.ipc.processPrelaunch.enabled=false`; dedicated multi-tab workload, adopt only responsiveness win + PSS ≤140 MB + no kill rise.
- **E2 `media.utility-process.enabled=false`**: saves <17 MB, isolation risk; reject unless D1–D3 still kill-prone.
- **E3 setPriorityHint HIGH/DEFAULT**: expect near-zero one content process; compile vs pinned AAR is existence proof. Live.

### 7.6 Network / preload / speculation; Video
- **F1 DNS link prefetch off A/B** (current on): count lookups, tap-to-first-byte; privacy improves off. Live. **F2 Speculation rules dry-run→on** (off): dry-run candidate counts first, data-saver/private exclusion, never prerender. **F3 Font fallback 500 vs 3000, buffer cache** cheap rows. **F4 DoH/HTTP3 off**: diagnostics split decides; DoH-off carrier visibility. **F5 No-AVIF** Fast-Wi-Fi only (AVIF decode 108 ms vs WebP 50/JPEG 27, bytes win at 5 Mbit/s). **F6 Early-hints/DNS-cache/connection/pacing**: unverified, refused without evidence; `network.http.rcwn.enabled` absent GV160 unchecked 162 — do not propose until checker proves. **F7 Preconnect widening**: per-kind hit rate first.
- **G1 Picture mode A/B — TextureView question, precisely:** owner sharper-TextureView already shipped TV1: `PictureSurface.make` only video view creation point; Auto = TextureView ≤30.5 fps, SurfaceView above, always-sharp/always-smooth/own-GL choices; NativePlayer+InlinePlayer both use it; Gecko page surface untouched (in-page video no such choice). Open: **own-GL** (sharp+smooth, 58/59 fps pixel-identical in YT Lite, **not run in Kestrel**) vs always-sharp >30 fps (97% late 720p60 YT Lite). Guardrail dropped-frame stats + owner sharpness verdict, same film 24/30/60; GL failure fallback+marker exists. Live per film.
- **G2 Quality cap 720 vs 1080 vs 480** (inline 480): owner verdict+dropped+start; test Automatic. **G3 Codec H.264-only vs Auto, fps30**: per-site regression+dropped. **G4 Press-to-play off**: compat only, owner rule. **G5 Media cache readahead/resume/size**: only with stall data. **G6 In-page overlay**: no candidate, GV162 unfinished; hand-over to own player is answer.

### 7.7 Order
A1+A2 → D1 counters → C1, B1, B5 → D2, D5, C4, B7 → §8 measurements before A4/A5 → G1 own-GL → E1 multi-tab, F1, F2.

### 7.8 Retired / do-not-run
fps30, hw2, fontations, jitoff, plain GPU, Vulkan/WebGPU forcing, fission/isolated/appZygote (loses HW video), whole-page prerender, blind JIT thresholds, service-worker disable, disk-cache pin, `image.mem.surfacecache.max_size_kb` (dead 32-bit), `browser.cache.memory_limit` (missing), Fastfox copied lists, TextureView-for-own-players as *rejection* (superseded by TV1 owner evidence — the live question is G1 above).

## 8. Brave / claude.ai gap — testable hypotheses

Repo evidence: original Brave-smooth was clip-strip while Kestrel drew with processor (6.4 fps, heavy page 14.6 s vs 2.0 s first paint); hardware-with-fixes now default (`research/BRAVE_SMOOTH.md`). Claude.ai profile alpha111-113: parent saturated ~1,300 module requests ~9 ms queue each (webRequest ~5 ms + classifier ~2 ms + channel), extension JS ~1%; page main 99–100% busy, 32.6% RunScript, 16.6% stencil instantiate, ~3% ours (`research/PROFILE_CLAUDE_AI.md`). AUD1: load 21 s, first paint 5.7 s, late 96% even GPU.
1. **Drawing already fixed?** Same page FIXES vs PROCESSOR vs Brave same tablet/network: first paint, scroll fps, typing. Never PLAIN.
2. **Per-request parent queue:** Shields on/off owner A/B + Extension Suspend median (was 3.9 s), ExtensionParent events (2,665). Splits A5/A4 from engine.
3. **Module stencil/bytecode:** bytecode -1 + jit3 on repeat SPA-fixture/claude.ai loads (1,217/1,301 cache-hit modules). Load 2/3 first paint + content CPU-sec.
4. **Content-script parse:** A1/A2 on multi-frame heavy fixture, lateness split by frame count.
5. **Clock ramp:** C1/C2 during load+typing; typing latency + scrollClk.
6. **Structural Chromium gap** (multi-process, GPU raster/compositor, V8 vs SpiderMonkey A53, native Shields vs blocking webRequest): if 1–5 close little, record structural, don't chase prefs. No Chromium switch proposed. Unverified which device original Brave report ran on.

## 9. Implementation plan, phased exact steps

**P0 — honesty fixes (small, first):** remove/retire nocaptchaobs+noformfill (or effective-config equality check vs gecko-prefs.txt+read-back defaults for all arms, incl. Flip direction in verdict text); bump Catalog.VERSION + invariant test; budget accounting count warm-up/boot/ask/pause, fix estimate + stale UI text; per-sample device state (thermal/battery/plugged/clocks/avail) + peak/boundary PSS; resume re-check PrivateGuard; `opt_prefs` in backup/restore + Settings list of pinned Auto-tune prefs with expiry/revalidation on engine update; pause background jobs during run. Files: Catalog.kt, Machine.kt, Decide.kt, OptimizerRunner/Activity, BackupManager, SettingsView. Tests: no-op detection, version invariant, budget sim.

**P1 — corpus harness:** `assets/corpus/` 12 seeded fixtures + manifest generator/checksums (tools/), BenchServer reuse loopback token; task driver (cold/warm/repeat/back/tab/scroll/typing/find/video/idle) in OptimizerRunner sibling `CorpusRunner.kt`, core `core/.../optimizer/corpus/` plan/state pure Kotlin; pagetime additions INP observer + lateness histogram + cheap nav fields (ES5, feature-detect, aggregate in-callback, profile observer cost); compat checks incl. band/ink capture post-trial (validate against injected band-defect fixture or it passes everything); live allowlist mode separate. Safety: private refusal+abort, synthetic only, data/time/battery caps, charging/idle options, auto-restore defaults on any abnormal start (extend boot guard), owner consent screen with time/data estimate.

**P2 — statistics:** core `PairedDesign.kt` (blocks, seeded randomisation, warmup, gates), `PairedDecide.kt` (log-ratio CI, min effect, guardrails, Holm/screen+confirm, sequential futility), A/A mode; replace Decide threshold for corpus runs, keep old Decide for micro suite labelled safety screen. Unit tests: power table, CI coverage sim, winner's-curse sim, invalid-block rules, pseudoreplication aggregation.

**P3 — log bundle:** `CorpusLog.kt` writer schema kestrel-corpus/1 (§6), range validation, caps, sha256, summary generator, one-file export/share + LiveDiag sendFile path reuse (private-repo+no-private-tab checks), `tools/corpus_digest.py` recompute+verify. Acceptance: digest reproduces summary from JSONL byte-for-byte aggregates; scrub test with planted credential-shaped strings finds none.

**P4 — catalogue runs:** §7 order, each pre-registered plan.json, screening then confirmation winners; factorial pairs draw×a11y, cache×bytecode, stylo×GC, decode×framevisibility, scroll×boost. Acceptance per experiment §5 decision+guardrails+compat; combined gate retained; applied config shows in Settings with Undo.

**P5 — daily-life validation:** owner week with winning config, Diagnostics digest vs baseline week (FCP/load/lateness/kills/typing/video), rollback if kills/compat regress. Auto-tune verdict alone never final proof.

Safety throughout: never break browsing (boot guard, auto-restore, crash-loop stop), cap time/battery/data, run only owner-initiated with charging/idle options, private nothing saved/sent, background network unchanged, ES5 injected, kotlin-stdlib/GeckoView-only, no native/largeHeap, phone not made worse (tablet-class gates where relevant).

## 10. Open questions / unknowns

σ_d per fixture/task (A/A decides); INP observer cost on page main thread; capturePixels on corpus activity interactions; BatteryManager charge counter on tablet; notRestoredReasons in GV162 content world; canvas/tile/render-backend/discard_factor defaults GV162; parent PSS composition; VA/zram; live allowlist site choice + volume cap (owner); A4 privacy trade (owner); always-sharp vs own-GL preference (owner verdict G1). Effect sizes in §7 are estimates with reasoning, not measurements. I did not run the app; findings from reading alpha153 + prior audits.

## 11. Paste-back list for Claude

- P0 no-op arms + effective-config check + Catalog.VERSION — Catalog.kt, Machine.kt
- P0 per-sample device state, peak PSS, budget honesty, PrivateGuard resume, opt_prefs backup/Settings — OptimizerRunner.kt, BackupManager, SettingsView
- P1 corpus fixtures 12 + manifest + CorpusRunner + compat bands — assets/corpus, optimizer/, tools/
- P1 pagetime INP + lateness histogram + nav fields — kestrel-shields/pagetime.js
- P2 paired ABAB + A/A + CI decide + Holm/confirm — core/optimizer/
- P3 log bundle kestrel-corpus/1 + corpus_digest.py — optimizer/, tools/
- P4 A1 comment strip, A2 defer seekbar/players/videoprobe one at a time — kestrel-shields manifest/build
- P4 C1 ScrollBoost finger-down, B1 batched-uploads arm, D2 memcache 32768, D5 discard_factor=2, C4 stylo0, B7 canvas flip — Catalog.kt, ScrollBoost
- P4 G1 own-GL vs always-sharp video trial — PictureSurface/VideoPicture
- §8 Brave/claude.ai H1–H5 measurements before A4/A5 — SPA fixture, ShieldsBridge
