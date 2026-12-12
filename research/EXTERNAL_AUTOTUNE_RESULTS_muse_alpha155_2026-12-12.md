# Kestrel Auto-tune results review — runs 20261212-031446 + 20261212-041754 — for Claude Code

Reviewer: Mica (Muse Spark), 2026-12-12. Read-only: raw JSON recomputed independently; no repo code executed, built or changed.
Baseline: **alpha155, versionCode 256, tag `3ef0364`** (verified latest by `git ls-remote`; both runs on alpha155, catalog v3, GeckoView 162.0, BALANCED priority, identical base settings). Hardware MT8168B, Mali-G52, 2 GB, Android 10 Go.

## 0. Executive verdict

**Adopt nothing from these runs. Keep every current default.** That is not a failure: the Standard run correctly refused to promote noise. No tested setting cleared the 2% minimum worthwhile effect, every 95% range crosses zero, and the design's minimum detectable effect (MDE 3.6–6.3%) is larger than the 2% effect it is asked to prove — so "inconclusive" was the only honest outcome available at n=4 starts/arm. The valuable output is (a) a replicated baseline + video-lab dataset, (b) one real Auto-tune bug that made `wr_optshaders` untestable, (c) one mislabelled experiment (`defer_decode` tested the opposite of its title), and (d) metric defects that manufacture most of the apparent gains.

| id | tested change (actual) | gain | 95% range | n | verdict |
|---|---|---:|---|---:|---|
| stylo2 | `layout.css.stylo-threads=2` (auto ≈3) | +1.1% | −2.7..+5.1 | 4 | **Retest** (layout itself got worse, see §3) |
| defer_decode | `image.decode.defer_if_not_visible=false` — opposite of title | +0.5% | −2.9..+3.9 | 4 | **Reject as labelled; keep `true`; fix catalog** |
| wr_partial | `max-partial-present-rects=1`, `allow-partial-present-buffer-age=true` | +0.4% | −2.9..+3.8 | 4 | **Retest** drawing-focused; owner said looks right |
| shaders_lazy | `gfx.webrender.precache-shaders=false` | −0.1% | −3.4..+3.3 | 4 | **Reject; keep `true`** |
| scroll2 | `s:scroll_feel=2` (from 1) | −0.2% | −3.5..+3.3 | 4 | **Reject for now; keep 1** (bench cannot see its benefit) |
| scroll0 | `s:scroll_feel=0` (from 1) | −0.7% | −6.3..+5.3 | 4 | **Reject; keep 1** |
| gcsmall | GC growth 120/110/110 (from 300/150/150) | −2.5% | −7.2..+2.3 | 4 | **Reject for speed**; memory-emergency only |
| wr_optshaders | `gfx.webrender.use-optimized-shaders=true` | — | — | 0 | **FAILED by verifier bug (§4.1); retest first** |

Skipped as already-current (correct): `hw1` draw_trial=1, `bytecode`, `dither`, `gcpar`. Not reached in Standard's 8: §6 priority order for Overnight/focused runs.

## 1. Runs and comparability

- **031446 SNAPSHOT**: 3 baseline starts, 3.7 min, battery 27–28% unplugged. No arms. Its value is baseline replication + video lab.
- **041754 STANDARD**: 45 measured starts (17 baseline, 7 arms × 4) + 1 failed arm start, 45.8 min, 4 rounds, battery 75→67% **unplugged** (brief says leave plugged in; temperature 34.6–36.3 °C, thermal 0, so no throttling evidence, but charge state should be a gate, §4.5). Owner glitch answers: `wr_partial`=looks right, `shaders_lazy`=looks right, sham=looks right (false-alarm check passed).
- Same app/catalog/base config both runs; settings before = after in both. Baseline medians replicate well: script 303 vs 304 ms, layout 3282 vs 3348 (+2.0%), fps_blur 66.31 both, input_p95 32 both, mem 465 vs 461 MB. Exceptions: start_ms 3228 vs 3459 (+7.2%, bimodal, §4.3), cpu_ms 5850 vs 5640 (−3.6%), avail RAM 925 vs 855 MB. Pooling baselines across runs for arm decisions would be wrong (different battery/thermal history); within-run pairing was correct.
- **Recomputation check:** I recomputed every arm's paired log-gain from raw starts (neighbouring-baseline interpolation, `eps=1` per `Metrics.kt:11`). Means reproduce the JSON decisions within ~0.1 pp (stylo2 +1.04 vs +1.14, defer_decode +0.39 vs +0.46, wr_partial +0.35 vs +0.38, gcsmall −2.62 vs −2.54). MD summaries match JSON. Two MD/JSON discrepancies that matter are semantic, not arithmetic: `defer_decode` direction (§4.2) and `wr_optshaders` failure message (§4.1).

## 2. Noise: why n=4 cannot prove 2%

- Null pairs (baseline vs neighbouring baselines): 15 pairs, mean +0.04%, **sd 2.82%**. Snapshot's single null pair +2.65% is consistent.
- To detect a true 2% gain at 80% power, one-sided α=0.05, paired sd 2.82%: n ≈ ((1.645+0.842)·2.82/2)² ≈ **13 starts/arm**, and ~16–20 after Holm across 8 arms. Standard gives 4. Either Standard must test fewer arms deeper, or the minimum worthwhile effect for Standard must rise to ~4%, or noise must fall (§4.3 metric fixes are the cheapest noise reduction).
- Baseline metric CVs (17 starts): fps_css 10.9% (bimodal), late_pct 43%, start_ms 7.9% (bimodal), script 3.6%, fps_clips 3.3%, layout 2.3%, cpu 2.2%, input 1.7%, mem 1.2%, fps_blur 0.2%, scroll_gap_p95 **0.0%** (17 ms in 43/45 starts).
- **Dead/saturated weight:** scroll_gap_p95 (weight 0.10, constant), fps_blur (0.10, 66.2–66.5 saturated), input_p95 (0.14, 32 ms in 37/45 starts) ≈ **34% of BALANCED weight carries almost no signal**, while fps_css + start_ms + late_pct (combined weight 0.20) carry most of the variance — and both fps_css and start_ms are bimodal artefacts (§4.3). Apparent arm gains are therefore mostly "did the neighbouring baselines hit the bad mode", not the setting. This is visible per-arm in §3.
- Drift: no meaningful time trend in baselines (correlations with run time −0.22..+0.48, only input_p95 +0.48 on a 32→33 ms quantization step). Battery temperature and clocks do not explain outliers: clocks read 2001 MHz at context-read time in 35/45 starts (850–1125 in 10, a snapshot after the suite, not during it — do not use as a covariate as-is). Available RAM 777–931 MB, no low-memory signals. Context explains nothing here; the modes in §4.3 do.

## 3. Per-arm reading (per-metric paired gains, recomputed)

**stylo2 +1.1% — retest, do not adopt.** The mechanism metric moved the wrong way: layout_ms −0.9% (worse). The gain is fps_css +14.5% (two arm starts paired against 44 fps baseline-mode starts, §4.3) minus start_ms −9.7%. A style-thread change cannot plausibly add 14% animation fps. Retest as stylo1 vs stylo2 vs auto with layout_ms + app_render_ms as primary endpoint; if layout does not improve, retire both.

**defer_decode +0.5% — reject as labelled.** Engine already runs `image.decode.defer_if_not_visible=true`; `Change.Flip` therefore tested **false** (decode hidden pictures), the opposite of the title/why text. Its gains are script +3.0% / layout +1.4% / fps_css +5.8% — none causally downstream of image decode — while late_pct worsened sharply. Keep `true`. Fix catalog (§4.2) before any retest; a retest needs feed.html on arms (daily pages currently baseline-only in Standard, §4.4).

**wr_partial +0.4% — retest.** Owner said page looks right (necessary, not sufficient). Script +3.4% is not a partial-present effect; start_ms −5.8% and cpu_ms −2.5% are the plausible costs, fps_clips +2.5% the plausible benefit. Needs a drawing-primary endpoint (fps_*, late_pct, cpu_ms) and more starts, plus glitch question every round, before relaxing a Mali safe-drawing fix. Do not bundle with other safe-fix relaxations.

**shaders_lazy −0.1% — reject, keep `precache-shaders=true`.** Tightest arm (paired sd 0.48%): start_ms only +0.2% better without precache — the 3.5 s post-warmup delay in the runner masks compile cost, and first-page jank risk is unmeasured. No upside shown; precache stays.

**scroll0 −0.7% / scroll2 −0.2% — keep `scroll_feel=1`.** scroll_gap_p95 is constant 17 ms for every start, so the bench literally cannot measure pre-draw benefit (blank edges/checkerboarding are not recorded). scroll0's range is widest (MDE 6.3%) driven by one 2409 ms start_ms outlier. Decide scroll feel only with a checkerboard/blank-edge metric; until then 1 is the unrefuted middle.

**gcsmall −2.5% — reject for speed.** Script −2.9%, cpu −3.9%, fps_css −10.3% (one 44 fps mode start), mem median ~456 vs 461 MB baseline (−5 MB). That is the expected trade: less memory held, more GC work, slower on a CPU-bound tablet. Keep 300/150/150. Only revisit if RAM kills, not speed, become the binding problem — and then as a memory arm judged on PSS/kills, not BALANCED gain.

**wr_optshaders — untested, highest-value retest.** See §4.1. This is the one arm with a prior mechanism for real speed on this chip (unoptimized shaders cost the Mali more per pixel; Brave-smoothness hypothesis) and it never ran.

## 4. Auto-tune defects revealed by the data (fix before next Standard run)

### 4.1 P1 — verifier overwrites the arm value: `wr_optshaders` can never pass
`OptimizerRunner.verifyList()` puts `c.engine` first, then unconditionally `m["gfx.webrender.use-optimized-shaders"]="false"` when `draw_trial>0`. For the wr_optshaders arm `c.engine` contains `true`, which is overwritten to `false`; the engine correctly runs `true` (drawLines omits opt-set names, `GeckoPrefs.kt` drawLines) and verification fails with the inverted message "is true, wanted false". Fix: only add the draw-trial expectation if the name is not already in `c.engine` (same pattern audit for `lab_*` expectations vs catalog arms). Add a unit test: config with draw_trial=1 + opt `use-optimized-shaders=true` verifies against true. Catalog VERSION/fingerprint bump per repo rule.

### 4.2 P1 — `Change.Flip` arms are mislabelled when engine default already equals the title
`defer_decode` (engine true → tested false), and same hazard for `wrpaths`/`wrpaths_swgl` (engine paths=true, paths.swgl=true → flips test false). The report's "what each setting changes" prints "= the opposite of the engine's own value" without stating the resolved value, so a reader (or Claude) will adopt the wrong direction. Fix: resolve flips at plan time, print resolved `name=value` in brief + JSON decisions, and retitle arms to the tested direction (e.g. `defer_decode_off`). Prefer explicit `Change.Pref` for any arm whose desired direction is known.

### 4.3 P1 — bimodal/saturated metrics manufacture gains
- **fps_css**: 44.2–44.6 fps in 5/48 starts across both runs (baseline and arms alike), ~65 otherwise; gap_a ~40 ms in low mode vs 43 median — a vsync-divisor/cadence mode, not a setting effect. It single-handedly created stylo2's and defer_decode's gains. Fix: record frame-time distribution, cap fps contribution at panel rate, or winsorize/flag mode starts; report mode count per arm. Note fps_blur/scroll_fps ≈66.3 > stated 60 Hz cap — the brief's "capped by the 60 Hz panel" is wrong as written; state actual refresh/cadence basis.
- **start_ms**: 2409–2436 ms in 3 starts vs ~3450 median — a warm/prelaunched-process mode. Flag or stratify; do not let it move arms (scroll0, defer_decode each got one).
- **scroll_gap_p95** constant, **input_p95** quantized to 32, **fps_blur** saturated: reduce their BALANCED weights or replace with discriminating metrics (checkerboard area, input p50/max already recorded, blur frame-time p95). Rebalance so dead weight <10%.
- **fps_clips**: `clips_playing=1/8` in every start (clip limiter `limit_clips=1`). The metric measures one playing clip + 7 held posters, not an 8-clip strip; label it so, and make `clips_free` arms report playing count as a guard. Weight 0.14 is too high for what it measures.

### 4.4 P2 — daily-browsing metrics never see arms in Standard
app/cache/feed/ramp run only on baseline starts (17/17 baselines, 0/28 arm starts). So the metrics closest to real use (app_load, cache, bf_back, feed_decode) cannot judge any setting outside Overnight. Fix: run daily pages on arm starts for arms whose mechanism touches them (defer_decode→feed, jit3/bytecode→app, memcache/bfcache/imgcache→cache), or promote a focused mode. Baseline daily numbers themselves are useful (§5).

### 4.5 P2 — context/guard hygiene
- `ctx_start_idx` is 0 in all 48 starts: it records `passesThisProcess`, reset by every restart. Remove or record true start index.
- `ctx_engine_s` median 73.9 s baselines vs 47.9 s arms — daily pages run before context read on baselines only; context table comparisons by kind are confounded. Read context before daily pages.
- Run 2 drained 75→67% unplugged over 46 min. Gate Standard/Overnight on plugged-in (or record and warn in brief); battery % is currently context, not a guard.
- Snapshot brief: "wobble … 1 pairs, sd unknown" and empty §2 table are honest but wasteful; snapshot should still print baseline-vs-baseline per-metric spread (it has the data).

### 4.6 P2 — design honesty
Standard's MDE (3.6–6.3%) exceeds its 2% keep threshold at n=4: the mode as configured can only keep effects ≥~4%. Either (a) 4 arms × 8 starts, (b) raise Standard MEW to 4% and label it a coarse screen, or (c) cut noise via §4.3 then re-derive n from null sd. Print achieved MDE vs MEW in the brief's result line. Holm + confirmation already protect against winner's curse; keep them.

## 5. Baseline + daily + video findings worth keeping

Daily-browsing baselines (17 starts, medians): app_load 3425 ms (240 modules ≈14 ms/module — the claude.ai shape; script/layout arms should be judged here), app_render 184 ms, app_type_p95 29 ms, stream_late 0.6%, cache cold 289 / warm 234 / 304-revalidate 290 ms (revalidation costs as much as cold on loopback — cache arms need the 304 path watched), bf_ok 1.0 always, bf_back 241 ms, feed_decode 75 ms (CV 25% — noisy), ramp_cap 16 tiles. PSS total ~461 MB (GPU ~203, parent ~148, tab ~85) — GPU process far above real-browsing median (~86 MB in HW audit); bench retains shader/tile state, so mem guard limits should not be calibrated to real browsing from bench PSS.

**Video lab replicated across both runs** (1280×720 H.264, 0 dropped everywhere):
| path | 30 fps CPU | 60 fps CPU | window late>16.7 (30/60) |
|---|---:|---:|---:|
| SurfaceView | 19.5–19.8% | 26.8–29.0% | 0 / 0 |
| own GL on SurfaceView | 37.6–39.5% | 62.7–66.0% | 0 / 0 |
| TextureView | 50.5–53.0% | 72.5–74.3% | 22–40 / 231 |

TextureView sharpness (owner-measured) costs ~+31 pp CPU at 30 fps and ~+45 pp at 60 fps vs SurfaceView, with window-frame lateness. Own GL is sharp, saves ~12 pp vs TextureView at 30 fps and ~9–12 pp at 60, no window redraw — but draws 29/58 pictures/s against 30/60 (pacing: 67–71% of pictures already waiting at 60 fps, take-from-decoder median ~8 ms). Recommendation: keep TV1 policy (TextureView ≤30.5 fps, SurfaceView above) until own-GL pacing is fixed, then A/B own-GL vs TextureView at ≤30 fps on sharpness + CPU; do not use TextureView at 60 fps. Sharpness itself remains unmeasured by the lab — add a captured-frame sharpness check if own-GL is to replace TextureView on quality grounds.

## 6. Recommended settings (exact) and next runs

**Defaults to keep, no change:** `s:draw_trial=1`, `s:lab_bytecode=1`, `s:lab_dither=1`, `s:lab_gcpar=1`, `s:lab_fps30=0`, `s:limit_clips=1`, `s:scroll_feel=1`; `gfx.webrender.precache-shaders=true`, `gfx.webrender.use-optimized-shaders=false` (until §4.1 fix + retest), partial-present off (`max-partial-present-rects=0`, `allow-partial-present-buffer-age=false`), `image.decode.defer_if_not_visible=true`, `layout.css.stylo-threads=-1` (auto), GC growth 300/150/150, `browser.cache.memory.capacity=65536`, `browser.sessionhistory.max_total_viewers=6`, `dom.ipc.processCount=1`, `dom.ipc.processPrelaunch.enabled=true`, `image.mem.surfacecache.size_factor=20`, `discard_factor=1`, `javascript.options.baselinejit.offthread_compilation_strategy=2` (until jit3 tested), `apz.displayport_expiry_ms=180000`.
Rollback for any future adopted arm: remove its line from `gecko-prefs.txt` / restore app setting; every arm above is restart-applied and read-back verified, so rollback is one config change + restart. Guardrail for drawing arms: owner glitch answer required every round + compat_pass=35 + gl_ok=1 (all held in these runs).

**Next run order (after §4.1/4.2 fixes):**
1. Focused retest: `wr_optshaders` alone, ≥8 starts, drawing-primary metrics, glitch question each round. This is the Brave-smoothness hypothesis; settle it first.
2. Overnight/focused: `jit3` (app_load primary), `wr_batched`, `wr_pbo`, `shaders_disk` (safe-fix relaxations one at a time, never bundled), `stylo1` vs `stylo2` vs auto (layout primary).
3. Memory arms with daily pages on arms: `memcache32`, `imgcache`, `bfcache4`, `noprelaunch`, `proc2` (PSS + app_load + bf_back endpoints, not BALANCED alone).
4. `dp_expiry`, `wr_tiles512`, `wr_scissor`, `wrpaths` (resolved-direction label), `clips_free` (playing-count guard), `nursery`.
5. A/A pilot after metric fixes to re-measure null sd; size arms from it (target MDE ≤ MEW).

**Not in catalog, worth adding (verify name in GV162 via tools/check-gecko-prefs.sh first):** shields comment-strip/defer is code, not a pref — measure via app_load/script, not Auto-tune. Pref candidates from HW audit: `image.mem.surfacecache.discard_factor=2` alone (separate from imgcache size), memory-cache capacity 32768 already catalogued as memcache32. Do not add prefs whose bench page cannot show the effect.

## 7. Paste-back list for Claude

- FIX P1 `OptimizerRunner.verifyList`: don't overwrite catalog arm values with draw-trial expectations; unit test wr_optshaders config; bump Catalog.VERSION/fingerprint.
- FIX P1 catalog/report: resolve `Change.Flip` to explicit value in brief+JSON; retitle `defer_decode`/`wrpaths*` to tested direction or make explicit Pref.
- FIX P1 metrics: fps_css mode handling + frame-time recording; start_ms warm-mode flag; cut dead weight (scroll_gap/input/fps_blur); label fps_clips as 1-playing; correct 60 Hz cap text.
- FIX P2: daily pages on relevant arm starts; ctx_start_idx; context read before daily; plugged-in gate for Standard/Overnight.
- DESIGN: Standard 4 arms×8 starts or MEW 4% labelled coarse; print MDE vs MEW in result.
- KEEP all defaults in §6; adopt nothing from runs 031446/041754.
- RETEST order: wr_optshaders (≥8, glitch each round) → jit3 → wr_batched/wr_pbo/shaders_disk singly → stylo1/2/auto layout-primary → memory arms with daily endpoints.
- VIDEO: keep TV1; fix own-GL pacing (29/58 drawn), then own-GL vs TextureView ≤30 fps A/B; never TextureView 60 fps.
- REJECT/retire for speed: gcsmall (memory-only), shaders_lazy, scroll0/scroll2 until checkerboard metric exists.
