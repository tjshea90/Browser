# CHECKPOINT 4805 — read me first, then TASKS.md

**Written:** 2026-12-03T09:02:58Z · **tests:** 1 RED: test_handoff.sh (0 green)
**Branch:** `ccr-08246583-9xx85y` · **builds on:** `43e772b57` (this checkpoint is the commit after it)

## Just done
pre-ship: alpha124: nothing you can see changes in how the browser looks or behaves; this release is about finding out why the slow pages are slow. WHAT YOU ASKED: whether anything learned from the YT Lite performance test on the same tablet can improve the browser. WHAT I FOUND: the tablet's video chip plays 720p video at 25 and 60 frames a second with no dropped frames, so the chip is not what limits video; a picture that the screen composes as its own layer (what Kestrel's player already uses) is far cheaper than one drawn into the window (17 times fewer window redraws in that test); and forcing the other decoder queueing mode gained nothing. Kestrel already does all of that. Your own uploads also show the big cold start number is mostly one page: the first picture of the app comes after about 0.8 seconds, an ordinary restored page paints after about 7 seconds, and claude.ai alone takes about 20 seconds because its own script keeps one core at 100 percent. WHAT CHANGED: (1) The busy-moment lines in Diagnostics now also say what speed the four processor cores were running at, so the next upload can tell a chip that is simply slow from one that is held back; if Android does not let an app read this the line says so. (2) The numbers digest now splits the cold start into first picture, ordinary pages and claude.ai and leaves out the time you spent typing. (3) Two tests now fail the build if a video picture is ever moved onto the slower drawing path or the decoder queueing is forced. (4) The tablet facts are written down in docs/HARDWARE.md and research/YTLITE_SAME_TABLET_2026-12-03.md. NOT PROVEN: nothing was run on the tablet; the clock reading may say unreadable on your Android 10 build.

## Do this next
ship.sh gates and releases this (gecko)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/build.gradle.kts
    ?? docs/handoff/ALPHA124_RELEASE_NOTE.txt

## Last ten checkpoints
```
  43e772b57 ckpt 4804: YL1a-e DONE: research/YTLITE_SAME_TABLET_2026-12-03.md (facts measured by Y
  6db5dfacd ckpt 4803: YL1 written into TASKS.md in the owner's words (cross-learning from YT Lite
  8410c57cb ckpt 4802: ST1 SHIPPED: alpha123 (gecko code 224) released and recorded, run 468232592
```
