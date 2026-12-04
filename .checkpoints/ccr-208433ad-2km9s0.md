# CHECKPOINT 4855 — read me first, then TASKS.md

**Written:** 2026-12-04T23:39:28Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `5278143e` (this checkpoint is the commit after it)

## Just done
alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gecko), Release kestrel-g-v0.3.0-alpha132 has apk + sha256 + dm, tag exists, recorded in BUILDLOG; research section 8 + TASKS VF2d-4a written. NOT run on the tablet.

## Do this next
WAIT for the owner's scroll recording(s) from alpha132 (VF2d-4b). Then python3 -B -I tools/profile_digest.py (newest in origin/main of Kestrel-Private; the clone ../Kestrel-Private is on its own branch, fetch first or pass a path from git show) and read THE DRAWING AND HELPER THREADS; decision table in research/VF3_LAG_AFTER_ALPHA131.md section 8. Do NOT re-dispatch alpha132.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M research/VF3_LAG_AFTER_ALPHA131.md

## Last ten checkpoints
```
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
  c96e3a1b ckpt 4849: alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/bu
  3c0d9216 ckpt 4848: alpha131 run 47433809643 attempt 1: test-jvm failed on the known FLK1 flake 
  51a9effe ckpt 4847: alpha131 dispatched ONCE: android.yml run 47433809643 (gecko, full_build, re
  313e2899 ckpt 4846: gated kestrel-g-v0.3.0-alpha131 (gecko code 232) and pushed it: handoff self
  535273b8 ckpt 4845: pre-ship: alpha131: the video ad that hid the film on the second site. WHAT 
```
