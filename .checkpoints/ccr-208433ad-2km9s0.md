# CHECKPOINT 4860 — read me first, then TASKS.md

**Written:** 2026-12-05T00:10:16Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `34db8ca7` (this checkpoint is the commit after it)

## Just done
Section 9 (alpha132 A/B numbers) written in research/VF3_LAG_AFTER_ALPHA131.md; TASKS VF2d-4b/4c ticked, VF2d-5 added; tools/profile_digest.py ranks drawing threads by CPU + marker counts (self-test OK). alpha133 run 47452059010 in progress (dispatched ONCE).

## Do this next
Wait for run 47452059010 (monitor bwryu55cr or gh api repos/tjshea90/Browser/actions/runs/47452059010). On green: verify tag kestrel-g-v0.3.0-alpha133 via git ls-remote, release has apk, then bash tools/record-release.sh kestrel-g-v0.3.0-alpha133 "$(cat docs/handoff/ALPHA133_RELEASE_NOTE.txt)" and give the owner the Release link. Red on PhoneBackendTest (FLK1) -> rerun-failed-jobs ONCE. Do NOT dispatch again.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  c4e9153c ckpt 4859: alpha133 gates green, workflow DISPATCHED ONCE via gh api (android.yml, app=
  4fd58a32 ckpt 4858: gated kestrel-g-v0.3.0-alpha133 (gecko code 234) and pushed it: handoff self
  60dfa7ca ckpt 4857: alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest
  52a8efaf ckpt 4856: VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 proces
  fa760fea ckpt 4855: alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gec
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
