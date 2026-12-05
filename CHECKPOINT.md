# CHECKPOINT 4880 — read me first, then TASKS.md

**Written:** 2026-12-05T06:41:06Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `68d83b50` (this checkpoint is the commit after it)

## Just done
alpha136 SHIPPED: run 47488538151 green (check, test-js, test-jvm, build-gecko), Release kestrel-g-v0.3.0-alpha136 has apk + sha256 + dm, tag exists, recorded in BUILDLOG; TASKS VF2h-2 ticked. NOT run on the tablet.

## Do this next
WAIT for the owner (VF2h-2 test): install alpha136, restart a few times and leave Kestrel on Home, does Drawing right now keep saying graphics chip? If it still falls back: fetch Kestrel-Private origin/main, read the newest diag file with the run-splitting script idea (software= in engine draw-prefs per run, draw-trial 'not counted' / 'start: ... in a row' / 'reverted' lines) and read prefs draw_trial_fails. VF2h-3 open: Lighter motion stays OFF until a chip + Lighter motion ON recording shows a moving number. Do NOT dispatch alpha136 again.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  769c4d23 ckpt 4879: alpha136 gates green (ship136.log exit=0) and the workflow DISPATCHED ONCE (
  da10fb79 ckpt 4878: gated kestrel-g-v0.3.0-alpha136 (gecko code 237) and pushed it: handoff self
  b54305ba ckpt 4877: YL2 written to TASKS in the owner's words (YT Lite findings for Kestrel's ow
  693f10d5 ckpt 4877: VF2h code written (not yet tested): core DrawTrial.atStart (two in a row) re
  40c29840 ckpt 4876: VF2h written to TASKS in the owner's words: Lighter motion = not proven; eve
  1577a551 ckpt 4875: Handoff saved with handoff-save (.handoff/handoff.md + archive; CLAUDE.md an
  69a46cd8 ckpt 4874: alpha135 SHIPPED: run 47473256365 green (check, test-jvm, test-js, build-gec
  4d9b0105 ckpt 4873: alpha135 gates green, workflow DISPATCHED ONCE: run 47473256365 (android.yml
  823de46a ckpt 4872: gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff self
  b1696462 ckpt 4871: alpha135: gates failed once on the old PERF25 'trial off by default' guard (
```
