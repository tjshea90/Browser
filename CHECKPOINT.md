# CHECKPOINT 4880 — read me first, then TASKS.md

**Written:** 2026-12-05T06:41:48Z · **tests:** 1 RED: test_handoff.sh (0 green)
**Branch:** `ccr-04ab5493-nrajp3` · **builds on:** `983a8a17f` (this checkpoint is the commit after it)

## Just done
pre-ship: alpha137: a new, optional picture for Kestrel's own video player, taken from what YT Lite learned on this tablet. Nothing changes until you choose it. WHAT YOU SAID: consider whether anything learned in the YT Lite tests, or its Own sharp picture setting, can improve video playback in Kestrel, and release it. WHAT I FOUND: YT Lite measured on this same tablet that a film drawn the sharper way (the graphics chip draws it into the window) makes the whole window redraw for every picture, so a 60 frame film reaches only about 31 to 46 pictures a second, while the smoother way (the screen draws it as its own layer) shows all of them but looks softer. YT Lite then built its own renderer: the video chip fills a surface of the app, the graphics chip draws each picture with the same smoothing the sharper picture has, onto the screen layer. In three of your reports its pictures were measured identical to the sharper picture (likeness 0.9997) and it drew 58 of 59 pictures a second of a 60 frame film with none dropped, and the window is not redrawn for them. WHAT CHANGED: (1) Settings, Video, Picture of Kestrel's own player has a fourth choice: Sharp without redrawing the window (experimental, Android 13 or older). It is NOT the default; Automatic stays as it was, so nothing changes for you unless you pick it. It acts on Kestrel's own player only, in full screen and in the page; films the page plays itself are not touched. (2) If the own renderer fails for any reason, that film goes on the plain smoother picture by itself. If the app stops while the renderer starts, the next film notices and puts the choice back to Automatic. (3) A film of 50 or 60 frames a second is released to the renderer a little before each picture is due, as in YT Lite. (4) When a film ends the log says how many pictures were drawn, how long each took and whether any were lost. (5) docs/HARDWARE.md and research/YTLITE_SAME_TABLET_2026-12-03.md section 13 record what YT Lite learned and what was not taken over and why (H.264 only as Automatic, a 720p cap for page video, the scroll boost default). NOT RUN: nothing of this ran on your tablet or anywhere but in unit tests and a compile; the renderer is new code in Kestrel. TO TRY: Settings, Picture of Kestrel's own player, pick the fourth choice, open a film that Kestrel's own player plays (a 60 frame one is the best test), look at sharpness and smoothness against Automatic, and tell me what you see; if anything flickers, shows wrong colours or stops, pick Automatic again and tell me. The changes of alpha136 are included.

## Do this next
ship.sh gates and releases this (gecko)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/build.gradle.kts
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/PictureSurface.kt
    ?? docs/handoff/ALPHA137_RELEASE_NOTE.txt

## Last ten checkpoints
```
  836e31977 ckpt 4878: YL3-2 coded: own renderer ported (GlPicture, GlStats, EvenRelease with a co
  769c4d23f ckpt 4879: alpha136 gates green (ship136.log exit=0) and the workflow DISPATCHED ONCE 
  da10fb79c ckpt 4878: gated kestrel-g-v0.3.0-alpha136 (gecko code 237) and pushed it: handoff sel
  b54305ba6 ckpt 4877: YL2 written to TASKS in the owner's words (YT Lite findings for Kestrel's o
  693f10d57 ckpt 4877: VF2h code written (not yet tested): core DrawTrial.atStart (two in a row) r
  40c298406 ckpt 4876: VF2h written to TASKS in the owner's words: Lighter motion = not proven; ev
  1577a5517 ckpt 4875: Handoff saved with handoff-save (.handoff/handoff.md + archive; CLAUDE.md a
  69a46cd84 ckpt 4874: alpha135 SHIPPED: run 47473256365 green (check, test-jvm, test-js, build-ge
  4d9b0105d ckpt 4873: alpha135 gates green, workflow DISPATCHED ONCE: run 47473256365 (android.ym
  823de46a5 ckpt 4872: gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff sel
```
