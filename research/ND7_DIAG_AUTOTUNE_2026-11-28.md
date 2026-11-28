# ND7 - review of the sent diagnostics and the two Auto-tune runs (owner request 1 of 2026-11-28, build alpha117)

Owner, verbatim: "review the diagnostics and auto tune diagnostics i sent and see if any optimizations can be made or settings should be changed".
Read with `python3 -B -I tools/diag_digest.py` (22 uploads in 3 days, newest `diag/2026-11-28/075626`, build alpha114) and `python3 -B -I tools/optimizer_digest.py` (run 20261125-034537 on alpha107, run 20261128-201755 on alpha117, priority LOADING; both uploaded to the private repo, newest 2026-11-28 21:12Z). All numbers come from the tablet; nothing was re-run on a device. Builds on `research/ND6_DIAGNOSTICS_2026-11-28.md` (the same uploads, read earlier the same day): only what is NEW is argued here.

## 1. Auto-tune, second real run (alpha117, 75 minute budget, noise 1.8 %, a change must beat 3.7-4.3 %)
Verdict of the tablet: "nothing was proven better: your settings stay as they are" (the same as the first run). 20 experiments:
| Result | Which | What it means |
| :- | :- | :- |
| REJECT | fps30 "Calmer redrawing (30 a second)" -13.7 % (first run -29.8 %): the gradient / blur arm gets 53 % worse | rejected in BOTH real runs; the digest says "drop for good" -> RETIRED (ND7b) |
| REJECT | hw1 hardware drawing +6.3 % gain, but +99 MB memory (limit 80) | a real trade: 6 % faster for 99 MB on a 2 GB tablet whose free memory sits at 400-800 MB and where processor drawing is the owner's choice (the "parts of the page are missing" fault, GL2). Left as it is |
| FAILED | fontations "Rust font reader (161)": the engine's own value of `gfx.font_rendering.fontations.enabled` could not be read | the other three flip prefs read back (`gfx.webrender.paths`, `.paths.swgl`, `image.decode.defer_if_not_visible` = true), this one does not exist in the engine we ship, so the experiment can never run -> RETIRED (ND7b) |
| INCONCLUSIVE (closest) | proc2 (second content process) +3.3 % against a bar of 3.7 %; scroll0 +1.9 %; scroll2 +1.1 %; clips_free, bytecode, nocaptchaobs +1.6 % | nothing beats the noise; proc2 is the only one within reach and costs memory, so it stays off |
| INCONCLUSIVE (the rest) | defer_decode, dither, gcsmall, gcpar (already on), jitoff, noformfill, nursery, stylo2, wrpaths, wrpaths_swgl | inside the noise |
Reading: both runs end with no change, so the owner's current configuration (`draw_trial=0` processor drawing, `lab_gcpar` on, `limit_clips` on, `scroll_feel=1`) is at a local optimum of this benchmark suite. A THIRD identical run would add nothing; a new run is worth it only after a new candidate exists (a new engine pref, a new engine version).
The baseline moved between the runs: `fps_css` 58.9 -> 31.7, `late_pct` 0.6 % -> 4.5 %, `fps_clips` 66 -> 56. That is the price of processor drawing (run 1 measured with `draw_trial=1`, run 2 with `0`), not a regression of the app. The memory of the whole suite fell 493 -> 413 MB for the same reason.

## 2. Live diagnostics (22 uploads, alpha106-alpha114): nothing new to fix
- Fast and fine: typing in the address bar 6 ms, in page fields 8 ms mean; tab switch 0.30 s (live) / 0.36 s (sleeping); first paint of a page 1.9 s median; 0 failed loads of 431; video 0.2 % dropped frames; 0 certificate errors, 0 engine Safe-Browsing hits.
- WATCH (known, no setting moves them): cold start to first paint 16-19 s (the one lever is compile-at-install, LAB6, which needs the owner); slow screen frames 70 per upload; claude.ai load 26 s with the page's own main thread too busy to answer for 93 % of it (1,163 requests, 904 took over 3 s: the hotspot and the page's modules, `research/PROFILE_CLAUDE_AI.md`); parent process CPU 32-40 % of one core.
- Memory: 14 engine kills (10 while the app was away, 4 in front, 1 while keep-ready held it); free memory median 544 MB. The tablet's own advisor said twice "close the tabs you are not using": the engine was killed 11 times even with Tabs kept ready = Few (2). That is the one advice that matches the numbers; there is no setting left to lower.
- claude.ai runs with Shields DOWN for the site in 39+ loads (the sign-in challenge, ND5c): the cost of that on its load time cannot be separated from the page's own cost in these files. It is the owner's call; ND5c waits for the owner's two panel tests.
- Back: 76 presses; 13 kept instantly, 27 pages refused to be kept (`back.left.refused=27`): a known cause list in `research/INSTANT_BACK.md` section 4.
- Not answerable yet: ND4a (does the first start after an install still end by itself 14-35 s later, now on alpha115/116/117): the newest regular upload is from alpha114, 07:56Z. Possible reasons for no upload since: the owner was away; a private tab was open (the automatic send is held while one exists and for 2 minutes after: `LiveDiag`); or the Auto-tune's restarts of the process (the 2-minute send timer dies with each restart). The fix on the owner's side costs one tap: after a normal browsing session, Settings > Live diagnostics > Send now, with no private tab open.

## 3. What was changed (ND7b)
- `Catalog.RETIRED` gets `fps30` and `fontations` (core `Catalog.kt`, test `OptimizerPartsTest` retired list still valid): the next Auto-tune run plans 17 experiments instead of 19 and does not spend its time on a setting that was rejected twice or can never run. Catalog VERSION stays 2: the verdicts of the other experiments are unchanged.
- No default was changed: no number in either data set supports a different default. Said plainly: a change "because it feels like it" would be a guess on a tablet that has twice shown the defaults are the optimum for what the suite can measure.

## 4. What only the owner or the tablet can answer (re-listed)
ND4a (a Send now after alpha115+ ran), ND5c (the two Shields-panel tests for the claude.ai sign-in), LAB6 (compile at install: the one real lever on the 16 s cold start), a regular Auto-tune run only after a new candidate exists.
