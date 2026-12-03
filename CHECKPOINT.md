# CHECKPOINT 4806 — read me first, then TASKS.md

**Written:** 2026-12-03T09:19:11Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-08246583-9xx85y` · **builds on:** `2114e750e` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha124 (gecko code 225) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-08246583-9xx85y, inputs {"app":"gecko","full_build":"true","note":"alpha124: nothing you can see changes in how the browser looks or behaves; this release is about finding out why the slow pages are slow. WHAT YOU ASKED: whether anything learned from the YT Lite performance test on the same tablet can improve the browser. WHAT I FOUND: the tablet's video chip plays 720p video at 25 and 60 frames a second with no dropped frames, so the chip is not what limits video; a picture that the screen composes as its own layer (what Kestrel's player already uses) is far cheaper than one drawn into the window (17 times fewer window redraws in that test); and forcing the other decoder queueing mode gained nothing. Kestrel already does all of that. Your own uploads also show the big cold start number is mostly one page: the first picture of the app comes after about 0.8 seconds, an ordinary restored page paints after about 7 seconds, and claude.ai alone takes about 20 seconds because its own script keeps one core at 100 percent. WHAT CHANGED: (1) The busy-moment lines in Diagnostics now also say what speed the four processor cores were running at, so the next upload can tell a chip that is simply slow from one that is held back; if Android does not let an app read this the line says so. (2) The numbers digest now splits the cold start into first picture, ordinary pages and claude.ai and leaves out the time you spent typing. (3) Two tests now fail the build if a video picture is ever moved onto the slower drawing path or the decoder queueing is forced. (4) The tablet facts are written down in docs/HARDWARE.md and research/YTLITE_SAME_TABLET_2026-12-03.md. NOT PROVEN: nothing was run on the tablet; the clock reading may say unreadable on your Android 10 build."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha124), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha124 "alpha124: nothing you can see changes in how the browser looks or behaves; this release is about finding out why the slow pages are slow. WHAT YOU ASKED: whether anything learned from the YT Lite performance test on the same tablet can improve the browser. WHAT I FOUND: the tablet's video chip plays 720p video at 25 and 60 frames a second with no dropped frames, so the chip is not what limits video; a picture that the screen composes as its own layer (what Kestrel's player already uses) is far cheaper than one drawn into the window (17 times fewer window redraws in that test); and forcing the other decoder queueing mode gained nothing. Kestrel already does all of that. Your own uploads also show the big cold start number is mostly one page: the first picture of the app comes after about 0.8 seconds, an ordinary restored page paints after about 7 seconds, and claude.ai alone takes about 20 seconds because its own script keeps one core at 100 percent. WHAT CHANGED: (1) The busy-moment lines in Diagnostics now also say what speed the four processor cores were running at, so the next upload can tell a chip that is simply slow from one that is held back; if Android does not let an app read this the line says so. (2) The numbers digest now splits the cold start into first picture, ordinary pages and claude.ai and leaves out the time you spent typing. (3) Two tests now fail the build if a video picture is ever moved onto the slower drawing path or the decoder queueing is forced. (4) The tablet facts are written down in docs/HARDWARE.md and research/YTLITE_SAME_TABLET_2026-12-03.md. NOT PROVEN: nothing was run on the tablet; the clock reading may say unreadable on your Android 10 build."
NEVER ship kestrel-g-v0.3.0-alpha124 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/src/main/assets/kestrel-shields/manifest.json

## Last ten checkpoints
```
  2114e750e ckpt 4805: pre-ship: alpha124: nothing you can see changes in how the browser looks or
  43e772b57 ckpt 4804: YL1a-e DONE: research/YTLITE_SAME_TABLET_2026-12-03.md (facts measured by Y
  6db5dfacd ckpt 4803: YL1 written into TASKS.md in the owner's words (cross-learning from YT Lite
  8410c57cb ckpt 4802: ST1 SHIPPED: alpha123 (gecko code 224) released and recorded, run 468232592
```
