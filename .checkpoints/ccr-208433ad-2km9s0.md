# CHECKPOINT 4853 — read me first, then TASKS.md

**Written:** 2026-12-04T23:21:31Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `090ff450` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-208433ad-2km9s0, inputs {"app":"gecko","full_build":"true","note":"alpha132: the scroll recording can now see the drawing side. WHAT YOU REPORTED: the whole film site is laggy, scrolling and video, and the settings you tried (keep the processor fast while scrolling, the graphics chip) changed little. WHAT YOUR RECORDING SHOWED: in 15 seconds of scrolling the site, the page own thread was idle two thirds of the time and had to wait for the drawing to finish 384 times. So the site scripts and the accessibility work are NOT the limit (about 3 percent and 6 percent of the time), and the lag is on the drawing side. But the recording could only see the page main thread, not the threads that draw, so it could not say what they were busy with. WHAT CHANGED: only the recording. Settings > Live diagnostics > Record 25 seconds of what I do now now also samples the renderer, the compositor and the WebRender threads (the page load recording stays as it was). Nothing else changed, no setting, no page, no video. NOT TESTED ON YOUR TABLET: all of it (a recording of the drawing threads has never been taken on this tablet; if the recording says the page is missing from it, it is still sent). WHAT TO DO, two minutes: open the film site, tap Record 25 seconds of what I do now, scroll up and down for the 15 seconds, then Send now. If you can, do it once with the setting you use now and once after Settings > How pages are drawn is switched to the graphics chip with fixes AND the browser is closed and opened again (the graphics chip setting only takes effect at the next start; the last test files show the processor was still drawing)."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha132), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha132 "alpha132: the scroll recording can now see the drawing side. WHAT YOU REPORTED: the whole film site is laggy, scrolling and video, and the settings you tried (keep the processor fast while scrolling, the graphics chip) changed little. WHAT YOUR RECORDING SHOWED: in 15 seconds of scrolling the site, the page own thread was idle two thirds of the time and had to wait for the drawing to finish 384 times. So the site scripts and the accessibility work are NOT the limit (about 3 percent and 6 percent of the time), and the lag is on the drawing side. But the recording could only see the page main thread, not the threads that draw, so it could not say what they were busy with. WHAT CHANGED: only the recording. Settings > Live diagnostics > Record 25 seconds of what I do now now also samples the renderer, the compositor and the WebRender threads (the page load recording stays as it was). Nothing else changed, no setting, no page, no video. NOT TESTED ON YOUR TABLET: all of it (a recording of the drawing threads has never been taken on this tablet; if the recording says the page is missing from it, it is still sent). WHAT TO DO, two minutes: open the film site, tap Record 25 seconds of what I do now, scroll up and down for the 15 seconds, then Send now. If you can, do it once with the setting you use now and once after Settings > How pages are drawn is switched to the graphics chip with fixes AND the browser is closed and opened again (the graphics chip setting only takes effect at the next start; the last test files show the processor was still drawing)."
NEVER ship kestrel-g-v0.3.0-alpha132 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
  c96e3a1b ckpt 4849: alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/bu
  3c0d9216 ckpt 4848: alpha131 run 47433809643 attempt 1: test-jvm failed on the known FLK1 flake 
  51a9effe ckpt 4847: alpha131 dispatched ONCE: android.yml run 47433809643 (gecko, full_build, re
  313e2899 ckpt 4846: gated kestrel-g-v0.3.0-alpha131 (gecko code 232) and pushed it: handoff self
  535273b8 ckpt 4845: pre-ship: alpha131: the video ad that hid the film on the second site. WHAT 
  3166def9 ckpt 4844: VF2 code complete (gate release of listed autoplay ad + hand-over declines l
  505ab39d ckpt 4843: VF2a code: gate-main.js releases a held AUTOPLAY video whose file Shields li
```
