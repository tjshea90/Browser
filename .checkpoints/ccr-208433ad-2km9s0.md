# CHECKPOINT 4858 — read me first, then TASKS.md

**Written:** 2026-12-05T00:07:25Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `1dfbd1bb` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha133 (gecko code 234) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-208433ad-2km9s0, inputs {"app":"gecko","full_build":"true","note":"alpha133: a real Restart button for the drawing setting. WHAT YOU SAID: the notification that keeps pages in memory kept Kestrel from restarting, and the first test files were the graphics chip and the second the processor. YOU WERE RIGHT ABOUT THE KEEP-READY HOLD: the engine reads How pages are drawn only when its process starts, and the hold keeps that process alive for up to an hour after you leave, so closing the app did not start a new one. In the files from alpha131 the choice you made never applied. The alpha132 files are the first fair comparison: with the graphics chip the screen was redrawn about 20 times a second and each redraw cost the graphics side about 14 ms; with the processor about 8 times a second and about 65 ms each. The page itself was not the limit (it waited for the drawing), and the video player settings were not involved: the film plays in the sites own player. WHAT CHANGED: Settings > Network lab > How pages are drawn now shows a line Drawing right now (what this run of Kestrel really uses), and when your choice differs from it a button Restart Kestrel now. The button saves your tabs, ends Kestrel completely (the keep-ready hold with it) and opens it again with the choice applied, in about 10 seconds. Private tabs close and are not kept. Nothing else changed: no page, no video, no other setting. NOT TESTED ON YOUR TABLET: all of it (the restart itself, the line and the button have only run in the JVM tests and the compiler here; if the restart does not come back by itself, a notification Kestrel is restarting Kestrel opens it). WHAT TO DO: open Settings > Network lab, choose The graphics chip, with fixes, tap Restart Kestrel now, wait for Kestrel to come back, check that the line says This run of Kestrel draws pages with the graphics chip, then use the film site and tell me if it scrolls better and whether any text or pictures are cut off. If they are, tap Parts of the page are missing and choose the processor again."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha133), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha133 "alpha133: a real Restart button for the drawing setting. WHAT YOU SAID: the notification that keeps pages in memory kept Kestrel from restarting, and the first test files were the graphics chip and the second the processor. YOU WERE RIGHT ABOUT THE KEEP-READY HOLD: the engine reads How pages are drawn only when its process starts, and the hold keeps that process alive for up to an hour after you leave, so closing the app did not start a new one. In the files from alpha131 the choice you made never applied. The alpha132 files are the first fair comparison: with the graphics chip the screen was redrawn about 20 times a second and each redraw cost the graphics side about 14 ms; with the processor about 8 times a second and about 65 ms each. The page itself was not the limit (it waited for the drawing), and the video player settings were not involved: the film plays in the sites own player. WHAT CHANGED: Settings > Network lab > How pages are drawn now shows a line Drawing right now (what this run of Kestrel really uses), and when your choice differs from it a button Restart Kestrel now. The button saves your tabs, ends Kestrel completely (the keep-ready hold with it) and opens it again with the choice applied, in about 10 seconds. Private tabs close and are not kept. Nothing else changed: no page, no video, no other setting. NOT TESTED ON YOUR TABLET: all of it (the restart itself, the line and the button have only run in the JVM tests and the compiler here; if the restart does not come back by itself, a notification Kestrel is restarting Kestrel opens it). WHAT TO DO: open Settings > Network lab, choose The graphics chip, with fixes, tap Restart Kestrel now, wait for Kestrel to come back, check that the line says This run of Kestrel draws pages with the graphics chip, then use the film site and tell me if it scrolls better and whether any text or pictures are cut off. If they are, tap Parts of the page are missing and choose the processor again."
NEVER ship kestrel-g-v0.3.0-alpha133 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  60dfa7ca ckpt 4857: alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest
  52a8efaf ckpt 4856: VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 proces
  fa760fea ckpt 4855: alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gec
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
  c96e3a1b ckpt 4849: alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/bu
  3c0d9216 ckpt 4848: alpha131 run 47433809643 attempt 1: test-jvm failed on the known FLK1 flake 
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
