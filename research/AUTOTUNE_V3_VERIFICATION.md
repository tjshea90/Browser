# ATV3: checking the two reviews of the first Auto-tune v2 runs (alpha155)

Owner message 2026-12-12 ~05:20Z: two reviews (copies: `EXTERNAL_AUTOTUNE_RESULTS_muse_alpha155_2026-12-12.md` = "R1",
`EXTERNAL_AUTOTUNE_RESULTS_review2_alpha155_2026-12-12.md` = "R2") plus the run files of a SNAPSHOT (031446) and a STANDARD (041754) run.
The run files are device data: they stay in the private repo / the uploads folder, never here. Every number below was recomputed from
the STANDARD JSON with a scratch script (not in the repo), not copied from the reviews.

## What the numbers say (recomputed)

- 46 starts: 17 BASE, 28 ARM with numbers, 1 ARM with none (`wr_optshaders`, failed). 15 null pairs (an inner BASE against the BASE before and after).
- The run's own null-pair sd of d (current BALANCED weights) = **2.73 %** (the engine printed the same 15 pairs). With 4 pairs per arm that gives a
  95 % range of about +-4.3 %: no 2 % effect could ever be kept. Every arm came out INCONCLUSIVE; that was the only honest answer. Both reviews agree.
- Per-metric null-pair sd (log units, %):
  - zero: `scroll_gap_p95` (17 ms in every start), `feed_gap_p95`, `bf_ok`, `compat_pass`
  - pinned at the panel (about 66.3 Hz): `fps_blur` 66.2-66.5 (0.16 %), `scroll_fps` 65.9-66.3, `feed_fps` 64.3-66.3, `ramp_fps_8`
  - small: `mem_mb` 0.52, `stream_fps` 1.55, `input_p50` 1.56, `input_p95` 2.36 (32-34 ms, 2 frames), `layout_ms` 2.96, `app_type_p95` 2.97, `cpu_ms` 3.01
  - medium: `fps_clips` 3.83, `app_load_ms` 4.18, `cache_304_ms` 4.39, `app_render_ms` 4.70, `cache_cold_ms` 5.50, `script_ms` 5.70, `ramp_fps_32` 6.40, `ramp_fps_64` 7.05, `bf_back_ms` 7.67, `cache_warm_ms` 7.83
  - large: `start_ms` 11.5 (3 starts at ~2.4 s, the rest 3.1-4.1 s), `stream_late_pct` 13.4, `fps_css` 17.8 (bimodal: 4 starts at 44.2-44.6 = 2/3 of the panel, a few at 56-60, the rest 64-66), `ramp_cap` 20.7 (8 or 16 only), `late_pct` 21.3 (0.2-1.2 %, eps 1), `feed_decode_ms` 41.4
- The low `fps_css` mode and the fast `start_ms` mode hit BASE and ARM starts alike (BASE 21/40 at 44 fps; BASE 29 at 2.4 s): they are not caused by any setting.
- Leave-one-out on the current weights: removing `fps_css` (2.73 -> 2.37 %) or `late_pct` (-> 2.43 %) helps most; removing a pinned metric changes nothing (it adds no noise, it just dilutes).
- Candidate scores (null-pair sd of d): current 2.73 %; current with per-metric clamp at +-10 % 1.62 %; scored suite pages only, dead ones out, 1.97 %;
  **new BALANCED with the daily pages, 0.95 %** (weights below). With the floor of 1.2 % the smallest change 4 pairs can show is then about 2.0 %, 6 pairs about 1.5 %: at last at or under the 2 % keep line.
- The daily pages take 25.4-26.2 s a start (17 of 17 BASE starts); a scored-suite start is ~51 s, a start with the daily pages ~77 s.
- Real time a start: `doneMin / startsDone` = 1.0 min; `RunState.minPerStart` already uses that measured value (the 1.8 default is only for the first two starts).
  Standard stopped at `maxRounds` 4 after 45.8 of its 130 minutes.

## Verdicts, claim by claim

| # | Claim | From | Verdict | Evidence / what is done |
| :- | :- | :- | :- | :- |
| 1 | Adopt nothing from these runs, keep every default | R1 | **Agree** | No arm has a 95 % range above 0. Nothing was changed by the run. |
| 2 | `wr_optshaders` FAILED because the verifier overwrites the arm's value | R1 | **Agree (bug)** | `OptimizerRunner.verifyList` puts the arm's own engine values first, then `draw_trial>0` writes `use-optimized-shaders=false` over them. Fixed: settings-derived expectations first, the arm's values last (ATV3b). |
| 2b | ...the check is "inverted polarity" | R2 | **Disagree** | The wanted value was not inverted: the expectation of the draw trial replaced the arm's value. Same fix as 2. |
| 3 | `Change.Flip` arms are mislabelled; `defer_decode` tested `false` | R1 | **Agree** | `Config.with` resolves Flip to the opposite of the engine's value; the engine already has `image.decode.defer_if_not_visible=true`, so the arm tested decoding hidden pictures. Fixed: the brief and JSON print the value really tested; the known Flips became explicit values with honest titles; `defer_decode` retired (engine default kept) (ATV3c). |
| 4 | 34 % of the weight carries no signal (fps_blur, scroll_gap_p95, input_p95) | R1, R2 | **Partly** | fps_blur and scroll_gap_p95 (20 %) carry none: out of the score. input_p95 moves in 2-frame steps but a setting that costs a frame shows as +50 %: kept at a smaller weight. |
| 5 | fps_css bimodal, start_ms warm mode, late_pct log blow-up | R1, R2 | **Agree** | See numbers above. fps_css and late_pct moved to "recorded, not scored"; start_ms kept at 0.03. |
| 5b | late_pct "-69 % swing from one frame" | R2 | **Partly** | With `eps = 1` (Metric.gain) 0.19 % -> 0.38 % is ln(1.19/1.38) = -15 %, not -69 %. Still the noisiest scored metric (21 %). |
| 6 | fps_clips measures 1 playing clip of 8 (limit_clips=1) | R1, R2 | **Agree** | `clips: 1/8 playing` in all 45 starts. Label now says so; weight 0.14 -> 0.10. |
| 7 | "Capped by the 60 Hz panel" is wrong; the panel is ~66.3 Hz | R1, R2 | **Agree** | fps_blur/scroll_fps sit at 66.2-66.5. Text fixed. |
| 8 | Promote app_load, app_render, ramp_fps_32/64, cache_warm, bf_back into the score; daily pages on ARM starts | R2 (R1 4.4) | **Agree, with changes** | Taken: app_load, app_render, app_type_p95, ramp_fps_64, cache_warm, cache_304, bf_back. ramp_fps_32 left out (adds noise, 64 says the same). Daily pages now run on every start that has numbers (ATV3e). |
| 9 | Read the context before the daily pages (ctx_engine_s 74 s BASE vs 48 s ARM) | R1 | **Agree** | Context is read right after the scored pages now. |
| 10 | ctx_cpu*_mhz 850-1125 on ARM starts is a sampling artefact, not throttling | R2 | **Partly** | Thermal state 0 all run, so no throttling evidence; but it can also be the governor at that moment. Read at the same point for every start now (9), so it compares. |
| 11 | ctx_start_idx is always 0 | R1 | **Agree it is always 0, disagree it is a defect** | It proves one pass per engine start (B4). The start's place in the run is the JSON `i`. Left as is. |
| 12 | Gate Standard/Overnight on plugged in | R1 | **Partly** | 75 -> 67 % unplugged, thermal 0. A hard gate would stop runs the owner chooses to make; instead the brief warns when a run ran unplugged. |
| 13 | Standard's MDE (3.6-6.3 %) exceeds MEW 2 %: 4 arms x 8 starts, or MEW 4 %, or cut noise | R1 | **Agree on the problem; chose "cut noise" + more rounds** | New score 0.95 % null sd; Standard may run 8 rounds, still capped by its 130 minutes (it used 46). The result line prints the smallest provable change next to the 2 % keep line. |
| 14 | Retire gcsmall | R1, R2 | **Agree** | -2.5 % (range -7.2..+2.3), script and CPU worse, memory 1-5 MB less. Retired. |
| 15 | Retire scroll0/scroll2 until a checkerboard metric exists | R1, R2 | **Agree** | scroll_gap_p95 is 17 ms in every start: the bench cannot see scroll feel. Retired from Auto-tune (the Settings choice stays). |
| 16 | Retire shaders_lazy (keep precache) | R1 | **Agree** | -0.1 %, tightest arm; no upside. Retired. |
| 17 | stylo2 +1.1 % came from fps_css mode starts, retest with layout primary | R1 | **Agree** | fps_css is no longer scored, so a retest now reads layout/app_render. Kept in the catalog. |
| 18 | wr_partial: retest, owner said it looks right | R1 | **Agree** | Kept. |
| 19 | Untested high-value arms first (shaders_disk, wr_pbo, wr_batched, jit3, dp_expiry, wr_scissor, wr_tiles512, memcache32...) | R1, R2 | **Agree** | Catalog order changed so those come first; wr_optshaders first of all (it never ran). |
| 20 | Promote own GL as AUTO | R2 | **Already done** | alpha155 made AUTO prefer own GL on API <= 33 (with the give-up fallback). |
| 21 | Keep TV1 (TextureView <= 30.5 fps) until own-GL pacing is fixed | R1 | **Disagree** | Video lab, both runs: own GL 37.6-39.5 % CPU at 30 fps vs TextureView 50.5-53 %, at 60 fps 62.7-66 % vs 72.5-74.3 % with 54 % late window frames; 0 dropped everywhere. "29/58 a second" is counted over 10.2 s including the start; the decoder showed 30.1/60.1. Own GL stays AUTO. Sharpness is still the owner's eye, not measured. |
| 22 | New arm `delaz_conc` = `dom.script_loader.delazification.strategy=1` | R2 | **Not added** | The meaning of each number of this pref is not verified for GeckoView 162 here (R2 calls 1 "concurrent depth-first"; that is not confirmed). Not added without a verified meaning. |
| 23 | `paint_delay0` = `nglayout.initialpaint.delay=0` "vs default 250" | R2 | **Not added** | The 250 ms default is the old desktop value; current Gecko uses a much smaller default. The app page loads from loopback and would not show it. |
| 24 | `net_buf32k` = `network.buffer.cache.size=32768` | R2 | **Not added** | Loopback bench pages cannot show a network buffer effect; real gain unproven on a 5 Mbit/s hotspot. |
| 25 | `gc_slice_3` = `javascript.options.mem.gc_incremental_slice_ms=3` | R2 | **Not added this release** | Plausible and app_type_p95/stream pages could show it, but the name must first pass `tools/check-gecko-prefs.sh` on the GV162 pref list; noted for the next catalog. |
| 26 | `shaders_combo` (program-binary-disk true + precache false) | R2 | **Partly** | shaders_disk alone is already an arm and now runs early; precache off (shaders_lazy) showed nothing. A combo would only confound. |
| 27 | `canvas_cap64` = `gfx.canvas.accelerated.cache-size=64` | R2 | **Not added** | No bench page draws enough accelerated canvas to show it. |
| 28 | Snapshot should print baseline-vs-baseline spread | R1 | **Agree (small)** | The baseline table already prints every metric's spread; with 3 starts there is 1 null pair, said so. No change. |

## The new BALANCED score (catalog 4)

script 0.14, layout 0.10, app_load 0.14, app_render 0.07, app_type_p95 0.08, input_p95 0.08, fps_clips (1 of 8 playing) 0.10, ramp_fps_64 0.08,
start 0.03, cpu 0.08, cache_warm 0.04, cache_304 0.03, bf_back 0.03 (sum 1.00). Recorded, not scored: fps_css, fps_blur, late_pct, scroll_gap_p95 and the
other daily numbers. Weights picked from ONE run's 15 null pairs: the next Standard run re-measures them (the brief prints the null-pair sd every run).
If a start has no daily-page numbers (a page hung), its d uses the suite metrics alone (weights renormalised), as before.
