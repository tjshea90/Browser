# ATV5: the first Focused run (alpha157) and "this test used to be very smooth"

Owner 2026-12-12: the brief + JSON of run 20261212-151558 (FOCUSED, alpha157), attachments only; then a screenshot of the animation page at "Round 0 of 4, start 1"
with "This test used to be very smooth on all settings but now it is laggy". Run files stay in Kestrel-Private `optimizer/v2/2026-12-12/` (next to an alpha156 STANDARD run, 063844,
that the owner stopped after 2 minutes). Numbers below recomputed from the JSONs (baseline medians), not copied from the brief.

## 1. The lag: Kestrel draws with the processor since early 2026-12-12

| baseline median | alpha155 Snapshot 031446 (graphics chip, trial 1) | alpha157 Focused 151558 (processor) |
| :- | -: | -: |
| fps_css (CSS animation) | 64.4 | 33.3 |
| ramp_fps_8 / 16 / 32 (moving tiles) | 66.8 / 66.9 / 45.0 | 40.5 / 27.7 / 16.7 |
| ramp_cap | 16 | 0 |
| late_pct | 0.6 % | 2.9 % |
| fps_blur | 66.3 | 66.2 |
| cpu_ms (suite) | 5850 | 6780 |
| mem_mb | 465 | 364 |

- Both alpha155 runs (03:14, 04:17 UTC) drew with the graphics chip (`draw_trial=1`); the alpha156 run 063844 and the Focused run draw with the processor (`draw_trial=0`, `lab_soft=true`).
  The live diagnostics pin the change between 05:05 UTC (end of the Standard run) and 05:43 UTC (the next start already wrote `gfx.webrender.software: true`); the 06:31 upload has
  `lab_soft true, draw_trial 0`.
- No automatic switch logged: the three automatic writers (`GeckoPrefs.trialSwitchedOff` "draw-trial reverted", `BrowserActivity.paintReport` "paint fallback", GL2b) all write a Health line and none is in
  the upload (92 lines dropped, 51 thinned, so not proof). The Settings choice and a backup restore wrote NO line: unknown whether the owner chose it. Fixed: every Settings change now logs
  `engine draw-choice`.
- That the owner calls the page "laggy" on every start matches the numbers: half the frames for CSS animation, the moving tiles drop from the panel rate to 40 and 28.

## 2. The Focused run itself

- 21 starts in 26 of 50 minutes; it stopped at its 4 rounds (maxRounds), not at the time. All on battery (32-36 %).
- Null-pair sd 1.21 % (7 pairs): better than the alpha155 Standard's 2.8 %, still above catalog 4's 0.95 % estimate.
- jit3 -0.2 % (-5.0..+4.9), stylo1 -1.0 % (-5.1..+3.4): ranges far wider than the null sd, so these arms add their own spread; 4 pairs cannot say anything.
- wr_tiles512 -2.1 % (-4.6..+0.5), stopped: cannot reach 2 %. Owner said the page looked right.
- dp_expiry FAILED: `apz.displayport_expiry_ms` read 180000. Cause: the Scroll feel "Smoother" (`GeckoEngine.applyScrollFeel` level 1) sets 180000 LIVE at every engine start, over the run's config
  value; and 15 s is SHORTER than what Kestrel already does, so the arm's title was backwards. Retired.
- 5 graphics-chip arms skipped (processor drawing): wr_optshaders, shaders_disk, wr_batched, wr_pbo, wr_scissor.
- Display: `refresh_hz=65.11`, `display_modes=600x1024@65.11`: one mode, no 60 Hz. The video lab named test 4 (60 fps TextureView, ~53 of 60 pictures a second) again.

## 3. Changes (alpha158)

- The Auto-tune screen says when the processor draws and offers "Draw with the graphics chip again (default)" (the owner's tap only; same values as Settings); the brief warns at the top.
- Settings logs every drawing choice (`engine draw-choice`).
- dp_expiry retired; a test fails if any active arm changes a preference the app sets live (`atv5cNoActiveArmChangesAPreferenceTheAppSetsLive`).
- FOCUSED may run 8 rounds within its 50 minutes. "Measured" now means measured ADEQUATELY: 3+ pairs whose 95 % upper bound is under 2 %, a rejection with pairs, or 8 pairs; the history line
  carries the upper bound. Partly measured arms (jit3, stylo1) come after the never-measured ones. wr_tiles512 joins `Catalog.MEASURED` (its alpha157 history line has no bound).
- Next Focused run with the processor drawing: memcache32, noprelaunch, imgcache, bfcache4, then jit3, stylo1. With the graphics chip: wr_optshaders, shaders_disk, wr_batched, wr_pbo first.
- The video sentence says 65 Hz and no 60 Hz mode.
- NOT run on the tablet: all of it (JVM tests, engine-code compile).
