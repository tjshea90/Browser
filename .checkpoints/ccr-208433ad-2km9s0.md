# CHECKPOINT 4885 — read me first, then TASKS.md

**Written:** 2026-12-05T08:54:42Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `98733a1e` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha138 (gecko code 239) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-208433ad-2km9s0, inputs {"app":"gecko","full_build":"true","note":"alpha138: every page now says whether Lighter motion reached it, so the A/B test can be trusted. WHAT YOU SAID: you asked for the exact way to test Lighter motion so I can compare it with it off. WHAT I FOUND: nothing in the app recorded whether the Lighter motion style was really put into a page, so a test that shows no difference could have meant that it never acted. WHAT CHANGED: each page timing line in the live diagnostics now ends with lk=1 when the page carried the Lighter motion style and lk=0 when it did not (a page that could not look says nothing). Nothing else changed: no setting, no page, no video, the default of Lighter motion is still off. NOT TESTED ON YOUR TABLET: the marker ran in the headless browser tests and the JVM tests here, not on the tablet. WHAT TO DO: install it, then do the test exactly as I described: Settings > Video & page animation > Lighter motion, six runs in the order OFF, ON, OFF, ON, OFF, ON; each run: set the switch, type the film site address (a fresh load), do not press play, wait for the load and 15 more seconds, then Settings > Live diagnostics > Record 15 seconds of what I do now, scroll with a steady flick about once a second for the 15 seconds without tapping, and wait for the sent message before the next run. At the end tap Send now once and tell me done, and the number of any run that went wrong."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha138), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha138 "alpha138: every page now says whether Lighter motion reached it, so the A/B test can be trusted. WHAT YOU SAID: you asked for the exact way to test Lighter motion so I can compare it with it off. WHAT I FOUND: nothing in the app recorded whether the Lighter motion style was really put into a page, so a test that shows no difference could have meant that it never acted. WHAT CHANGED: each page timing line in the live diagnostics now ends with lk=1 when the page carried the Lighter motion style and lk=0 when it did not (a page that could not look says nothing). Nothing else changed: no setting, no page, no video, the default of Lighter motion is still off. NOT TESTED ON YOUR TABLET: the marker ran in the headless browser tests and the JVM tests here, not on the tablet. WHAT TO DO: install it, then do the test exactly as I described: Settings > Video & page animation > Lighter motion, six runs in the order OFF, ON, OFF, ON, OFF, ON; each run: set the switch, type the film site address (a fresh load), do not press play, wait for the load and 15 more seconds, then Settings > Live diagnostics > Record 15 seconds of what I do now, scroll with a steady flick about once a second for the 15 seconds without tapping, and wait for the sent message before the next run. At the end tap Send now once and tell me done, and the number of any run that went wrong."
NEVER ship kestrel-g-v0.3.0-alpha138 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  98733a1e ckpt 4884: alpha138 code done and committed (lk= marker end to end: pagetime.js, backgr
  60354e07 ckpt 4883: alpha137 SHIPPED and recorded: run 47491586775 green, Release kestrel-g-v0.3
  aa177279 ckpt 4881: VF2i written to TASKS in the owner's words; A/B protocol written to research
  bfbb99aa ckpt 4882: alpha137 gates green, workflow DISPATCHED ONCE: run 47491586775 (android.yml
  135fb61e ckpt 4881: gated kestrel-g-v0.3.0-alpha137 (gecko code 238) and pushed it: handoff self
  4ad1f685 ckpt 4880: pre-ship: alpha137: a new, optional picture for Kestrel's own video player, 
  e1799749 ckpt 4880: alpha136 SHIPPED: run 47488538151 green (check, test-js, test-jvm, build-gec
  836e3197 ckpt 4878: YL3-2 coded: own renderer ported (GlPicture, GlStats, EvenRelease with a cod
  769c4d23 ckpt 4879: alpha136 gates green (ship136.log exit=0) and the workflow DISPATCHED ONCE (
  da10fb79 ckpt 4878: gated kestrel-g-v0.3.0-alpha136 (gecko code 237) and pushed it: handoff self
```
