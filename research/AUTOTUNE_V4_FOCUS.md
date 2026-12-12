# ATV4: a short Auto-tune run that tests only what is still open, and the video test that looked less smooth

Owner, 2026-12-12 after alpha156 (verbatim in TASKS.md ATV4): "I don't want to do the 2 hour test again which is the same things. How can i run meaningful tests on only the
things not adequately tested already and which may improve the browser the most. Also, i don't know what changed but one of the video tests is not as smooth".

Sources: the owner's four Auto-tune run files in Kestrel-Private `main` (`optimizer/2026-11-25`, `optimizer/2026-11-28`, `optimizer/v2/2026-12-12` Snapshot 031446 and Standard 041754),
read with `python3 -B -I tools/optimizer_digest.py`; the catalog `core/.../optimizer/Catalog.kt` (v4); `research/AUTOTUNE_V3_VERIFICATION.md`.

## 1. Why the next Standard would feel like "the same things"

- The tablet's `history.txt` only skips an arm that was ACCEPTED or REJECTED **for the same engine AND the same catalog version** (`OptReport.settledIds`). Every arm so far came out
  INCONCLUSIVE (or was rejected under catalog 1/2), and alpha156 raised the catalog to v4, so the tablet itself remembers nothing: a Standard run just picks the 8 highest priors again.
- Standard asks for up to 8 rounds within 130 minutes; with the daily pages on every start (~1.45 min a start) that is the full two hours.

## 2. What the owner's runs already measured (numbers per run: gain, inside the run's noise)

| arm | runs with numbers | results | verdict for a focused run |
| :- | :- | :- | :- |
| bytecode | 2 | -1.0 %, +0.6 % (and "the engine already runs it this way" in the v2 runs) | measured, leave out |
| dither | 2 | -1.3 %, -0.2 % (already the owner's setting in v2) | measured |
| gcpar | 1 | -2.3 % (already the owner's setting in later runs) | measured |
| nursery | 2 | -1.1 %, -0.8 % | measured |
| proc2 | 2 | -0.4 %, +3.3 % (noise 3.7 %) | measured (Standard/Overnight may retest it) |
| stylo2 | 3 | -3.0 %, -0.2 %, +1.1 % (range -2.7..+5.1) | measured |
| wrpaths | 2 | +0.8 %, 0.0 % | measured |
| wrpaths_swgl | 1 | +0.4 % (only means anything with processor drawing; the owner uses the graphics chip) | measured / not applicable |
| wr_partial | 1 | +0.4 % (range -2.9..+3.8), the owner said the page looked right | measured |
| clips_free | 1 | +0.5 % | measured |
| hw1 | 2 | the owner's own setting since 2026-12-05 | measured |
| retired (11) | - | hw2, fps30, fontations, jitoff, nocaptchaobs, noformfill, defer_decode, gcsmall, scroll0, scroll2, shaders_lazy | never run |

**Never measured on this tablet (13), by expected gain per minute (Catalog prior / cost):** wr_optshaders 0.50 (its only attempt FAILED on the verifier bug fixed in alpha156),
jit3 0.40, shaders_disk 0.38, wr_batched 0.34, wr_pbo 0.34, dp_expiry 0.28, wr_scissor 0.26, wr_tiles512 0.26, stylo1 0.25, memcache32 0.22, noprelaunch 0.20, imgcache 0.15, bfcache4 0.10.
Six of the first eight are the graphics chip's paths that the three Mali fixes switched off as a guess against the bands of missing text: the most likely real gains, and each asks the
"does the page look right?" question.

## 3. Design: the Focused run (ATV4b)

- New run mode **FOCUSED**: "only settings never measured on this tablet, the 4 most promising" - at most 4 arms, at most 4 screening rounds, 50 minutes of budget, questions allowed.
  Cost at ~1.45 min a start: opening baseline 1 + 4 rounds x (4 tests + 2 baselines) + 7 confirmation starts = 32 starts, about 46 minutes; an arm that cannot reach 2 % is stopped after
  round 2 (the existing futility rule `round * 2 >= maxRounds`), so a run with no winner is shorter. With catalog 4's score (null-pair sd ~0.95 %) 4 pairs can show about a 2 % change:
  enough to KEEP a real winner, which no run so far could.
- Which arms: never planned when (a) `Catalog.MEASURED` (the static list of section 2, the evidence above) or (b) the tablet's own history says a run already measured it with at
  least 3 pairs **with the same changes** (new history field: pairs and a per-arm fingerprint, so a later catalog that changes an arm's value makes it new again), or (c) settled /
  retired as before. The rest, best prior/cost first; an arm whose value the engine already runs is skipped at the opening baseline and the next one moves up (existing `chooseArms`).
- Expected order: run 1 = wr_optshaders, jit3, shaders_disk, wr_batched; run 2 = wr_pbo, dp_expiry, wr_scissor, wr_tiles512; run 3 = stylo1, memcache32, noprelaunch, imgcache; run 4 = bfcache4.
  When nothing is left the screen says so and points to Standard / Overnight.
- The screen names, before the start, the settings a Focused run will test and its time; Focused becomes the selected mode.
- Standard and Overnight are unchanged (they may still retest the measured arms; proc2 and stylo2 are the only measured ones whose range still reaches past +2 %).

## 4. "One of the video tests is not as smooth" (ATV4c)

The video lab (end of every run, 6 tests, the screen says "Video test N of 6") plays a bundled 1280x720 clip at 30 and 60 pictures a second through TextureView, plain SurfaceView
and the own GL renderer on a SurfaceView. alpha156 changed NOTHING in the video lab, the players or the picture paths (diff 3ef03649..296cee25 touches only the optimizer score, the
catalog, the verifier and when the daily pages run). Both of the owner's runs (alpha155) give the same picture:

| test | path | pictures shown / s | window frames / s | window frames late | app processor |
| :- | :- | -: | -: | -: | -: |
| 1 | 30 fps TextureView | 30.0-30.1 | 30 | 22-40 of 240 over 16.7 ms | 50.5-53 % |
| 2 | 30 fps SurfaceView | 30.0 | (not seen by the app) | - | 19.5-19.8 % |
| 3 | 30 fps own GL | 30.1 | (not seen) | 1 picture after its time | 37.6-39.5 % |
| **4** | **60 fps TextureView** | 60.1 decoded | **52.8-53.1** | **231 of ~424 late** | 72.5-74.3 % |
| 5 | 60 fps SurfaceView | 60.0-60.1 | (not seen) | - | 26.8-29.0 % |
| 6 | 60 fps own GL | 60.1 decoded, 58 drawn/s incl. start | (not seen) | 2-3 after their time, 67-71 % already waiting | 62.7-66 % |

- **Test 4 is measurably the least smooth**: a TextureView shows a picture only when the app window redraws, and the window managed about 53 redraws a second for a 60-a-second film,
  so about 7 pictures a second never reach the screen, and more than half of its frames were late. Test 6 is the next weakest (the own renderer keeps up, but barely: 7 of 10 pictures
  were already waiting when it finished the previous one).
- The panel runs at about 66.3 Hz, not 60: a 60-a-second film is shown 1 refresh per picture with about 6 pictures a second held for 2 refreshes, a 30-a-second film 2 or 3 refreshes
  per picture. That unevenness is the same for every path; only a 60 Hz display mode would remove it, and nobody has read the panel's modes yet (HW_SPEED.md listed
  `Display.getSupportedModes()` as a wanted reading). The run's device facts now record them.
- Real browsing: Automatic uses the own GL renderer (alpha155) for every film; a 60-a-second film therefore plays like test 6, never like test 4, unless Settings > Video was set to the
  TextureView ("Sharp") path by hand.
- What the lab cannot see: how evenly a SurfaceView's pictures reach the panel (the window frame numbers stay 0 there); the brief says so.
- Asked of the owner: which number "Video test N of 6" looked less smooth, and in which run (if it was test 4, it is the TextureView limit above; any other number would be new).

## 5. Done in code (alpha157)

- core `RunMode.FOCUSED` (4 rounds, 50 min, 4 arms, questions on); `Catalog.MEASURED` (section 2) and `Catalog.armHash`; `OptReport.settledLines` now writes
  `id|VERDICT|engine|catalog|pairs|armHash` and no line for a mere skip; `OptReport.measuredIds` / `focusedSkip` / `focusedPlan`.
- geckoapp `OptimizerRunner.startRun`: a Focused run skips settled + retired + measured; nothing left = a message, no run. The start screen selects Focused and names the 4 settings it would test.
- Device facts: `refresh_hz` and `display_modes` (every mode the panel offers).
- The video lab section of the brief ends with one sentence naming the least smooth test by its screen number, with its numbers and the lab's blind spots (`VideoLabReport.leastSmooth`).
- Tests: OptimizerSimTest `atv4bAFocusedRunTestsOnlyNeverMeasuredArmsBestFirstAndFitsItsTime`, `atv4bWhatARunMeasuredIsRememberedAndTheNextFocusedRunMovesOn`;
  OptimizerPartsTest `atv4bTheMeasuredListIsRealAndLeavesTheNeverMeasuredArmsFirst`, `atv4cTheBriefNamesTheLeastSmoothVideoTest` (the owner's own alpha155 rows name test 4).
- NOT run on the tablet: all of it (JVM tests and the engine-code compile only).
