# CHECKPOINT 4859 — read me first, then TASKS.md

**Written:** 2026-12-05T00:07:58Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `4fd58a32` (this checkpoint is the commit after it)

## Just done
alpha133 gates green, workflow DISPATCHED ONCE via gh api (android.yml, app=gecko, full_build=true, ref ccr-208433ad-2km9s0). DO NOT dispatch again.

## Do this next
Find the run id: gh api -X GET 'repos/tjshea90/Browser/actions/runs?branch=ccr-208433ad-2km9s0&event=workflow_dispatch&per_page=3'. Wait (background until-loop) for it to finish; verify tag via git ls-remote, jobs green, release has apk; FLK1 flake (PhoneBackendTest) -> rerun-failed-jobs once. Then bash tools/record-release.sh kestrel-g-v0.3.0-alpha133 with the SAME note (docs/handoff/ALPHA133_RELEASE_NOTE.txt). Then give owner the Release link, section 9 in research/VF3_LAG_AFTER_ALPHA131.md, profile_digest tidy, TASKS VF2d-4b/4c ticks + VF2d-5 items.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  4fd58a32 ckpt 4858: gated kestrel-g-v0.3.0-alpha133 (gecko code 234) and pushed it: handoff self
  60dfa7ca ckpt 4857: alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest
  52a8efaf ckpt 4856: VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 proces
  fa760fea ckpt 4855: alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gec
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
  c96e3a1b ckpt 4849: alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/bu
```
