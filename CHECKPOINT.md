# CHECKPOINT 4832 — read me first, then TASKS.md

**Written:** 2026-12-04T17:55:26Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `7e873640` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha129 (gecko code 230) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-64bbd721-9w944a, inputs {"app":"gecko","full_build":"true","note":"alpha129: Kestrel own video player can now use the sharper picture. WHAT YOU ASKED: you found that a TextureView picture is much sharper than a SurfaceView on your tablet, and asked whether Kestrel should default to it. WHAT I FOUND: Kestrel own player (full screen and in the page) drew every film on a SurfaceView. An earlier test on this same tablet measured the sharper kind making the graphics chip late on 97 percent of frames for a 60 frames a second film, but it never tested 24 or 30 frame films, which are most films. So I did not switch everything. WHAT CHANGED: new choice Settings > Video and page animation > Picture of Kestrel own player. Automatic (the default): films of 30 frames a second or less get the sharper picture, 50 and 60 frame films and films whose rate is not known keep the smooth one. Always sharper and Always smoother are there if your eyes disagree. It takes effect on the next film. Videos that a page plays in its own player are drawn by the page engine and are not changed (switching the whole page view would slow every page). The log records which picture each film used and at what frame rate. NOT TESTED ON YOUR TABLET: that Automatic looks sharper, that 30 frame films stay smooth, or that the picture swaps without a flash; I could only run the unit tests and the compile. Try one 24 or 30 frame film and one 60 frame film in each of the three choices, then press Send now in Settings > Live diagnostics."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha129), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha129 "alpha129: Kestrel own video player can now use the sharper picture. WHAT YOU ASKED: you found that a TextureView picture is much sharper than a SurfaceView on your tablet, and asked whether Kestrel should default to it. WHAT I FOUND: Kestrel own player (full screen and in the page) drew every film on a SurfaceView. An earlier test on this same tablet measured the sharper kind making the graphics chip late on 97 percent of frames for a 60 frames a second film, but it never tested 24 or 30 frame films, which are most films. So I did not switch everything. WHAT CHANGED: new choice Settings > Video and page animation > Picture of Kestrel own player. Automatic (the default): films of 30 frames a second or less get the sharper picture, 50 and 60 frame films and films whose rate is not known keep the smooth one. Always sharper and Always smoother are there if your eyes disagree. It takes effect on the next film. Videos that a page plays in its own player are drawn by the page engine and are not changed (switching the whole page view would slow every page). The log records which picture each film used and at what frame rate. NOT TESTED ON YOUR TABLET: that Automatic looks sharper, that 30 frame films stay smooth, or that the picture swaps without a flash; I could only run the unit tests and the compile. Try one 24 or 30 frame film and one 60 frame film in each of the three choices, then press Send now in Settings > Live diagnostics."
NEVER ship kestrel-g-v0.3.0-alpha129 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  7e873640 ckpt 4831: pre-ship: alpha129: Kestrel own video player can now use the sharper picture
  31aaa342 ckpt 4830: alpha128 gated+pushed; android.yml dispatched ONCE: run 47385728743 (gecko, 
  05eac4cf ckpt 4829: gated kestrel-g-v0.3.0-alpha128 (gecko code 229) and pushed it: handoff self
  0d8bf575 ckpt 4828: PDF1c code written: Prefs.pdfInPage (default off), GeckoEngine tri(pdfjs.dis
  a362b41a ckpt 4827: PDF1 recorded in TASKS: diag review of apexclearing hang; hypothesis = inlin
  9952f0db ckpt 4826: alpha127 RELEASED and RECORDED: android.yml run #329 id 47255678370 green, R
  c2434b49 ckpt 4825: KH1c: alpha127 (gecko code 228) gated by ship.sh (handoff self-test, :core:t
  66ba7dd2 ckpt 4824: gated kestrel-g-v0.3.0-alpha127 (gecko code 228) and pushed it: handoff self
  0e4495f0 ckpt 4823: pre-ship: alpha127: the notification that keeps your page ready now goes awa
  93ec0f42 ckpt 4822: KH1 written in the owner's words (launcher message 2026-12-04: Kestrel's kee
```
