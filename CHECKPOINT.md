# CHECKPOINT 4891 — read me first, then TASKS.md

**Written:** 2026-12-05T15:42:40Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `9bcdb468` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha139 (gecko code 240) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-208433ad-2km9s0, inputs {"app":"gecko","full_build":"true","note":"alpha139: Settings now names the accessibility service that Android says is on, and says what it costs. WHAT YOU SAID: it keeps showing that you have 1 accessibility service on. WHAT I FOUND: that line reports Android's own list, not something Kestrel switched on. Kestrel cannot switch a service off, and your page accessibility choice is already Always off, so the engine ignores the service and pages pay nothing for it; the line only said that Android has one on, without saying which, and the note under the choice was out of date about when it takes effect. WHAT CHANGED: Settings > Page accessibility now has a row Which accessibility service that shows the name Android gives the service (shown on this screen only, never written to a log, a file or the diagnostics), says it is not part of Kestrel and what it costs, and a button Open Android's accessibility settings where it can be switched off for good. The note under the choice now says it takes effect the next time Kestrel starts through the Restart Kestrel now bar, and the Page accessibility choice is now listed in that bar when it needs a restart. Nothing else changed: no page, no video, no drawing mode. NOT TESTED ON YOUR TABLET: the wording and the guard tests ran as JVM tests here; the new row and the button were not opened on a device. WHAT TO DO: install it, open Settings > Page accessibility and tell me which service name it shows; if you do not know that service, switch it off with the button."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha139), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha139 "alpha139: Settings now names the accessibility service that Android says is on, and says what it costs. WHAT YOU SAID: it keeps showing that you have 1 accessibility service on. WHAT I FOUND: that line reports Android's own list, not something Kestrel switched on. Kestrel cannot switch a service off, and your page accessibility choice is already Always off, so the engine ignores the service and pages pay nothing for it; the line only said that Android has one on, without saying which, and the note under the choice was out of date about when it takes effect. WHAT CHANGED: Settings > Page accessibility now has a row Which accessibility service that shows the name Android gives the service (shown on this screen only, never written to a log, a file or the diagnostics), says it is not part of Kestrel and what it costs, and a button Open Android's accessibility settings where it can be switched off for good. The note under the choice now says it takes effect the next time Kestrel starts through the Restart Kestrel now bar, and the Page accessibility choice is now listed in that bar when it needs a restart. Nothing else changed: no page, no video, no drawing mode. NOT TESTED ON YOUR TABLET: the wording and the guard tests ran as JVM tests here; the new row and the button were not opened on a device. WHAT TO DO: install it, open Settings > Page accessibility and tell me which service name it shows; if you do not know that service, switch it off with the button."
NEVER ship kestrel-g-v0.3.0-alpha139 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  aacaef24 ckpt 4890: VF2k code written (not yet green): PageA11y.servicesNote + settingsNote word
  b4d71b4b ckpt 4889: VF2j read: Lighter motion ACTED (CSS transitions 17.8 s -> 29 ms inside the 
  bbfd5d12 ckpt 4888: VF2j (diagnostics for the Lighter motion experiment sent) and VF2k (keeps sh
  309a016c ckpt 4887: alpha138 SHIPPED and recorded: run 47501514546 green (check, test-js, test-j
  5493c79f ckpt 4886: alpha138 gates green and the workflow DISPATCHED ONCE: run 47501514546 (andr
  2080889d ckpt 4885: gated kestrel-g-v0.3.0-alpha138 (gecko code 239) and pushed it: handoff self
  98733a1e ckpt 4884: alpha138 code done and committed (lk= marker end to end: pagetime.js, backgr
  60354e07 ckpt 4883: alpha137 SHIPPED and recorded: run 47491586775 green, Release kestrel-g-v0.3
  aa177279 ckpt 4881: VF2i written to TASKS in the owner's words; A/B protocol written to research
  bfbb99aa ckpt 4882: alpha137 gates green, workflow DISPATCHED ONCE: run 47491586775 (android.yml
```
