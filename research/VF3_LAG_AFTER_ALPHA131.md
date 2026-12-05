# VF2d: "the entire site and all sections are laggy, including scrolling, video playback is very laggy. It may be the textureview settings" (owner, 2026-12-04T22:37Z, after alpha131)

Read: Kestrel-Private diag/2026-12-04 211614 (alpha130), 223430 + 223433 (alpha131, the owner's Send now), plus the whole history of `settings` per upload. Tags: MEASURED = in the upload, INFERRED = reading, UNKNOWN = needs the tablet.

## 1. What is settled
- MEASURED / owner-confirmed: the ad no longer hides the film (VF2b / VF2c worked on the tablet). The alpha131 run shows `video gate ... opened=1`, the film played (720x404 and 1280x720 pieces, 0 dropped).

## 2. The textureview guess: NOT what played
- MEASURED (223430 snapshot): "Web videos in Kestrel's own player: 1 questions from pages, 0 films taken over ... 1 left to the page's own player (last reason: the film cannot be placed inside the page ...)". `video quality bdsmvilla.com frames=195 dropped=0 ... 720x404` and `frames=99 ... 1280x720` are the PAGE's own video element in the engine; no `inline start` and no `video hand-over` line in the run. Kestrel's own player (the only code that has a TextureView, `web/PictureSurface`) did not draw any film in that run.
- MEASURED: the setting is the default: `vid_picture` is absent from the changed-settings list (Automatic). The engine's own view stays a SurfaceView (guard OwnerRulesTest forbids BACKEND_TEXTURE_VIEW).
- So the lag of the film in THIS run is the page's player in the engine, i.e. drawn by whatever draws pages. The film could not be put in Kestrel's player because `InlineBox.toView` returned null: `follows false` (the page box is fixed / in a scroller, log: "page box 528x296 at 16,72 ... follows false"). That is by design (VF1: never full screen by itself).

## 3. The likeliest global cause (INFERRED, not proven): every page is drawn by the processor
- MEASURED: every upload since 2026-11-27 (alpha112) has `lab_soft=true` + `draw_trial=0` and the read-back `software=true software.opengl=true`: Software drawing (gfx.webrender.software), chosen on 2026-11-23 because the graphics chip cut bands of text (research/PAINT_GLITCH.md, owner confirmed "no invisible blocks" with it on). research/BRAVE_SMOOTH.md measured its price: about 6 pictures a second after a load, first paint 14.6 s instead of 2.0 s. Typing, scrolling, animation and a video inside a page (every frame converted and scaled by the four slow cores) all wait for the processor.
- MEASURED (page frame meter `fm=` = frames in a 2.5 s window after the load, median over all uploads, mixed sites): plain graphics chip 136 frames / longest gap 121 ms (74 loads); processor drawing 60 / 325 ms (408 loads); hardware trial 1 33 / 483 ms (47 loads, 17 of them claude.ai: not comparable). The alpha131 film site itself: `fm=21/12/5/649` (21 frames, 12 gaps over 50 ms, 5 over 100 ms, longest 649 ms) right after its load, `lag=661/1838/7` (page script late 661 ms total).
- UNKNOWN: whether the graphics chip with fixes ("The graphics chip, with fixes", Settings > How pages are drawn) is smoother on this site (it ran stably on this tablet 2026-11-25 to 2026-11-27, alpha107 to alpha110, no crash, 0 "Parts of the page are missing" reports; why the owner went back to the processor on 11-27 is not written down).

## 4. Scroll start clock (MEASURED, supports one more lever)
`cpu scroll-clocks` lines (alpha130: 20 scrolls, first move 1070 MHz average, 16 of 20 under 60 % of the 2001 MHz top, 300 ms later 1871; alpha131: 20 scrolls, 1340 MHz, 12 of 20 under 60 %, 300 ms later 1813; 6-scroll samples 991 to 1608 MHz). The four cores share one clock and it starts low at every scroll, reaching the top about 300 ms later. The experiment "Keep the processor fast while scrolling" (Settings > Network lab, OFF by default, YL2 / alpha125) exists for exactly that; nobody has run it on a finger scroll in this browser (research/YTLITE_SAME_TABLET_2026-12-03.md section 10: 16.0 % / 7.8 % late updates at the tablet's clock, 2.5 % with the hold, in an app-driven scroll).

## 5. What the uploads cannot say (why no code was changed for the lag this turn)
- `Real scrolling: off` in both snapshots (Settings > Measure scrolling on real pages): there is NO scroll-time frame number for this site. `fm=` is measured only after the load.
- The profile recorder (`ProfileRule.THREADS = GeckoMain`) shows the PAGE main thread only; drawing happens in other threads/processes. A profile taken while scrolling still answers the first fork: is the page's main thread busy during the scroll (site script / layout / paint -> lighter effects, fewer cards) or idle (the drawing path / clock -> processor drawing, scroll hold)?

## 6. The one-minute test that decides it (owner steps, nothing to install)
1. Settings > Measure scrolling on real pages: ON. Scroll the film site for about a minute. Settings > Live diagnostics > Send now. (-> "Real scrolling" line: bursts, gaps over 50 / 100 ms, worst, per site.)
2. While scrolling again: Settings > Live diagnostics > "Record 25 seconds of what I do now". (-> profiles/ in the private repo; `python3 -B -I tools/profile_digest.py`)
3. A/B, one at a time, each one minute of the same scrolling, then Send now: (a) Settings > Network lab > "Keep the processor fast while scrolling" ON; (b) Settings > How pages are drawn > graphics chip with fixes, restart (if text or pictures are cut off tap "Parts of the page are missing": it goes back to the processor by itself after two taps in 3 days).
Reading it: main thread busy while scrolling -> the site (lighter effects switch); main thread idle and (a) helps -> make the hold the default; (b) smooth -> the processor-drawing cost is the cause and the fix is a safer graphics-chip mode.

## 7. Considered, NOT done
- Default the scroll hold ON now: the clock evidence is real but no finger-scroll gain was ever measured in a browser; it costs a busy core (heat, battery). Decide from step 3a.
- Default "Measure scrolling" ON: its frame callback ticks the page thread every frame of every scroll, on a device that is already late; kept as an owner switch for the minute of the test.
- Per-site "lighter effects" (backdrop-filter, blur off): VF2a measured only 18.8 -> 16.5 ms mean frame in desktop Chromium; no tablet proof.

## 8. The owner's test of 2026-12-04 evening (4 uploads 223753-230040, 2 profiles 225705 + 230117) and what alpha132 adds
- MEASURED, Real scrolling meter ON (page frame callbacks during scroll bursts, bdsmvilla.com): 22 bursts / 512 frames: 10.2 % of frames over 50 ms, 8.4 % over 100 ms, worst 1193 ms. With "Keep the processor fast while scrolling" ON: 53 bursts / 1636 frames: 10.4 % / 7.9 %, worst 1193 ms: no change. The upload with the graphics-chip setting (lab_soft=false, draw_trial=1) still read back `software=true` (the setting applies at the next full start): so no graphics-chip data exists yet.
- MEASURED, profile 225705 (15 s "what I do now" while scrolling, processor drawing, page process present): the page's GeckoMain is 67 % idle, JavaScript 3.4 %, Layout 7 %, Graphics 13 %; 346 refresh-driver ticks in 14.8 s (23 a second) and 384 "RefreshDriverTick waiting for paint" markers: the page's rendering waits for the drawing side. Accessibility cache updates (the engine's accessibility is ON because the owner's keyboard app runs an accessibility service that may read window content) cost 851 ms in the page process + 125 ms in the parent in 14.8 s (about 6 %): real, not the limit. The page's CSS: every card thumbnail is an `img` with `brightness-[0.65]` (a CSS filter) and `transition duration-700 group-hover:scale-105 group-hover:brightness-[0.8]` over a preview `video` that fades with an opacity transition; 28 transitions ran in the 15 s. Under processor drawing a filtered image is an extra offscreen surface per card per frame: SUSPECT, not proven.
- MEASURED, profile 230117 (page load, graphics-chip setting just chosen, still software in the engine): load is script-bound as expected (page JS 32 %); not comparable with the scroll.
- NOT VISIBLE: the renderer / compositor threads (the recording sampled `GeckoMain` only). alpha132: a "what I do now" recording also samples Renderer, Compositor, WRSceneBuilder, WRRenderBackend, WRWorker (`ProfileRule.NOW_THREADS`); the digest prints THE DRAWING AND HELPER THREADS (busy share, leaf and named label frames; --symbolicate names native frames).
- DECISION TABLE for the next recordings: renderer / compositor ~100 % busy while the page waits -> drawing-bound: (a) software drawing: per-site "lighter effects" switch (CSS filter / backdrop-filter / transition off, an A/B on the owner's tablet) and the graphics-chip mode with a safer Mali set; (b) graphics chip already in force and still waiting -> look at the compositor / surface path (SurfaceView, vsync). Renderer idle while the page waits -> something else holds the transaction (the Android surface, vsync, a thread starved by the keyboard's accessibility events).

## 9. alpha132 recordings read (2026-12-05): the first fair graphics-chip vs processor comparison
Files: profile 234050 (owner says: graphics chip, after the keep-ready hold was out of the way: the recording shows GL calls, so it really was the chip) and 234349 (processor). Both are a 15 s "what I do now" scroll of bdsmvilla.com with the drawing threads sampled. Read with `python3 -B -I tools/profile_digest.py <file>` (section THE DRAWING AND HELPER THREADS, now ranked by CPU, with marker counts per second and mean interval length).
- VF2d-4c CONFIRMED: the keep-ready service (KR1) keeps the process alive, the engine reads `gecko-config.yaml` once per process, so a closed-and-reopened app never applied the draw choice. alpha133 adds "Drawing right now" + "Restart Kestrel now" (core `DrawGuard.waitingForRestart/runningNote`, `GeckoPrefs.startedMode`, `BrowserActivity.restartNow`, `ProcessRestart.restartInto(.., who)`).

| per 15 s of scrolling | graphics chip (234050) | processor (234349) |
| :- | :- | :- |
| renders (Composite) | 307 = 20 /s | 124 = 8 /s |
| mean length of one Composite (wall) | 38 ms | 92 ms |
| Renderer thread CPU | 6.3 s = 43 % of a core | 10.3 s = 69 % of a core |
| inside OpenGL calls, per render | about 14 ms (3.5 ms x 4) | about 64 ms (4.3 ms x 15) |
| WRRenderBackend BuildFrame, mean | 15 ms | 10 ms |
| APZ scroll to presented, mean (count) | 157 ms (186) | 453 ms (61) |
| content frame time, mean (count) | 149 ms (86) | 232 ms (67) |
| render reasons | ASYNC_IMAGE on every composite (304) | ASYNC_IMAGE on every composite (122) |

- MEASURED: the graphics chip draws 2.5 times as many frames, each in 40 % of the time. The Renderer thread still spends 79 % of the wall clock INSIDE a Composite (11.8 s of 14.9 s) on the chip: even with the chip a render is 38 ms against a 16.7 ms frame, so a ceiling of about 26 renders a second and a scroll-to-picture delay of 157 ms. The page's own thread is not the limit (section 8).
- MEASURED: every render carries the reason ASYNC_IMAGE (an image or video frame that is updated by the compositor, not by the page). In both modes every composite is requested by an async image: the film (in the page's own player) or looping preview clips / animated images on the page. Which one is NOT proven: a recording with the film paused vs playing on a page of previews would say.
- CAUTION: the profiler itself (js + cpu features, 4 slow cores) costs CPU and makes everything a little slower than a normal scroll; compare the two files with each other, not with the stopwatch.
- NOT PROVEN: that the cut-off text of 2026-11-23 (research/PAINT_GLITCH.md) is gone on the chip with fixes. The owner went back to the processor on 11-27 for a reason not recorded in a file; ask.
- NEXT LEVERS (all unproven, in order of cost): (1) the owner tries the chip with the alpha133 restart button and says whether it scrolls better and whether anything is cut off; whether it becomes the default is the owner's decision. (2) What fills the renders with ASYNC_IMAGE: record the same site with the film paused (no play press) and compare; if the renders drop, stop preview clips / animated images while scrolling or while off screen. (3) Re-enable partial present in the processor mode (the engine default for SWGL is a full redraw). (4) Per-site "lighter effects" switch (CSS filter / backdrop-filter / transition off), only if (2) shows the page, not the film, causes the renders.

## 10. Did the Auto-tune runs settle which experimental switches to toggle? (owner question 2026-12-05, TASKS VF2g)
Read with `python3 -B -I tools/optimizer_digest.py`: ONLY TWO real runs exist in the private repo, 20261125-034537 (alpha107, `draw_trial=1` graphics chip, BALANCED) and 20261128-201755 (alpha117, `draw_trial=0` processor, LOADING). Both ended "nothing was proven better: your settings stay as they are". Noise 1.8 - 2.1 %; a change had to beat 3.7 - 5.3 %.
| Switch (Settings name = Auto-tune id) | run 1 (chip) | run 2 (processor) | verdict |
| :- | :- | :- | :- |
| Calmer redrawing = fps30 | REJECT -29.8 % (looping clip strip 53 % worse) | REJECT -13.7 % (gradient and blur smoothness 53 % worse) | LEAVE OFF; retired from Auto-tune (ND7b). My alpha134 reply told the owner to try it: that was a mistake, the data already said no |
| Cheaper gradients = dither | -1.3 % inconclusive | -0.2 % inconclusive | no measurable effect; made for processor drawing; leave off |
| Compile scripts on first load = bytecode | -1.0 % inconclusive | +0.6 % inconclusive | no measurable effect; leave off |
| Parallel script clean-up = gcpar | -2.3 % inconclusive | skipped (already on) | not proven either way; harmless |
Other experiments: nothing else beat the noise. Closest: hw1 (the graphics chip) +6.3 % in run 2 but 99 MB more memory against an 80 MB limit (the owner chose it anyway on 2026-12-05, and the real recordings show 2.5 times the frames a second); proc2 +3.3 % against 3.7 %; scroll0 +1.9 %; clips_free +1.6 / +0.5 %. fontations FAILED (pref not readable in 161) and fps30 are retired.
What the runs can NOT say: they measure the loopback benchmark pages (CSS animation, blur, clip strip, script / layout time, memory, scroll gap), not the film site; run 2 drew with the processor; a setting that helps only a page like the film site cannot show up. A third identical run adds nothing: a new run is worth it with the chip as baseline (`draw_trial=1`) and a new candidate (alpha135 "Lighter motion", not yet in the catalog).
Settings with "experiment" in the name today: Calmer redrawing, Cheaper gradients, Compile scripts on first load, Parallel script clean-up, Keep the processor fast while scrolling (measured no gain, section 4), Fetch the next page early, Lighter motion (alpha135).
