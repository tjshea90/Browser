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
