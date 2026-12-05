# CHECKPOINT 4861 — read me first, then TASKS.md

**Written:** 2026-12-05T00:26:58Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `d0d82aa1` (this checkpoint is the commit after it)

## Just done
alpha133 SHIPPED: run 47452059010 green (check, test-jvm, test-js, build-gecko), Release kestrel-g-v0.3.0-alpha133 has apk + sha256 + dm, tag exists, recorded in BUILDLOG. Owner reply with the numbers sent; Release link given. NOT run on the tablet.

## Do this next
WAIT for the owner (VF2d-5a): they choose the graphics chip in Settings > Network lab, tap Restart Kestrel now, confirm 'Drawing right now' says graphics chip, scroll the film site, report smoothness and any cut-off text. Then python3 -B -I tools/diag_digest.py (look for 'restart-now' life line, draw mode in the snapshot) and, if wanted, a new 25 s recording read with tools/profile_digest.py. Next levers: research/VF3_LAG_AFTER_ALPHA131.md section 9. Do NOT dispatch alpha133 again. Optional: resolve the SYNC CONFLICT with claude/keen-mendel-eq59zt by hand.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  1e6a3254 ckpt 4860: Section 9 (alpha132 A/B numbers) written in research/VF3_LAG_AFTER_ALPHA131.
  c4e9153c ckpt 4859: alpha133 gates green, workflow DISPATCHED ONCE via gh api (android.yml, app=
  4fd58a32 ckpt 4858: gated kestrel-g-v0.3.0-alpha133 (gecko code 234) and pushed it: handoff self
  60dfa7ca ckpt 4857: alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest
  52a8efaf ckpt 4856: VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 proces
  fa760fea ckpt 4855: alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gec
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
```
