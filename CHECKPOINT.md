# CHECKPOINT 4864 — read me first, then TASKS.md

**Written:** 2026-12-05T01:01:13Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `86975f4d` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha134 (gecko code 235) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-208433ad-2km9s0, inputs {"app":"gecko","full_build":"true","note":"alpha134: one Restart bar for every setting Kestrel reads only when it starts. WHAT YOU SAID: the graphics chip is definitely faster but still laggy, nothing missing or strange, and should you do anything else. WHAT I FOUND: Calmer redrawing, Cheaper gradients, Compile scripts on first load, Parallel script clean-up and the Auto-tune settings are read by the engine only when it starts, and their notes told you to close Kestrel from the recent-apps list. That does nothing while Kestrel keeps pages ready in memory, so any test you made with those switches never applied (the same cause as the drawing choice in alpha133). WHAT CHANGED: when you change one of those switches, a bar Restart Kestrel now stays at the bottom of Settings and names what changed. Tap it: your tabs are saved, Kestrel ends completely and opens again with the change applied. Private tabs close and are not kept. The restart button for How pages are drawn moved into the same bar. The notes of those switches now say so. Nothing else changed: no page, no video, no other setting. NOT TESTED ON YOUR TABLET: all of it (the bar and the restart have only run in the JVM tests and the compiler here). WHAT TO DO, two tests: (1) Settings > Video & page animation > turn OFF Play web videos inside the page, open the film site, press play on the film: Kestrel should open its own full-screen player, the smooth one on this tablet (not tested on this site; if the page keeps playing it in its own player, tell me). (2) Settings > Network lab > turn ON Calmer redrawing, tap the bar Restart Kestrel now, wait for Kestrel to come back, scroll the film site and say if it is smoother; then Send now in Diagnostics."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha134), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha134 "alpha134: one Restart bar for every setting Kestrel reads only when it starts. WHAT YOU SAID: the graphics chip is definitely faster but still laggy, nothing missing or strange, and should you do anything else. WHAT I FOUND: Calmer redrawing, Cheaper gradients, Compile scripts on first load, Parallel script clean-up and the Auto-tune settings are read by the engine only when it starts, and their notes told you to close Kestrel from the recent-apps list. That does nothing while Kestrel keeps pages ready in memory, so any test you made with those switches never applied (the same cause as the drawing choice in alpha133). WHAT CHANGED: when you change one of those switches, a bar Restart Kestrel now stays at the bottom of Settings and names what changed. Tap it: your tabs are saved, Kestrel ends completely and opens again with the change applied. Private tabs close and are not kept. The restart button for How pages are drawn moved into the same bar. The notes of those switches now say so. Nothing else changed: no page, no video, no other setting. NOT TESTED ON YOUR TABLET: all of it (the bar and the restart have only run in the JVM tests and the compiler here). WHAT TO DO, two tests: (1) Settings > Video & page animation > turn OFF Play web videos inside the page, open the film site, press play on the film: Kestrel should open its own full-screen player, the smooth one on this tablet (not tested on this site; if the page keeps playing it in its own player, tell me). (2) Settings > Network lab > turn ON Calmer redrawing, tap the bar Restart Kestrel now, wait for Kestrel to come back, scroll the film site and say if it is smoother; then Send now in Diagnostics."
NEVER ship kestrel-g-v0.3.0-alpha134 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  939be2da ckpt 4863: VF2e-1 code written (not yet green-confirmed): core StartOnly + StartOnlyTes
  1cf5cfb2 ckpt 4862: VF2e written to TASKS in the owner's words (graphics chip faster but still l
  282b0a6e ckpt 4861: alpha133 SHIPPED: run 47452059010 green (check, test-jvm, test-js, build-gec
  1e6a3254 ckpt 4860: Section 9 (alpha132 A/B numbers) written in research/VF3_LAG_AFTER_ALPHA131.
  c4e9153c ckpt 4859: alpha133 gates green, workflow DISPATCHED ONCE via gh api (android.yml, app=
  4fd58a32 ckpt 4858: gated kestrel-g-v0.3.0-alpha133 (gecko code 234) and pushed it: handoff self
  60dfa7ca ckpt 4857: alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest
  52a8efaf ckpt 4856: VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 proces
  fa760fea ckpt 4855: alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gec
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
```
