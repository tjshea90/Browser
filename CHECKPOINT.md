# CHECKPOINT 4854 — read me first, then TASKS.md

**Written:** 2026-12-04T23:22:23Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `a0673125` (this checkpoint is the commit after it)

## Just done
alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gecko, full_build, ref ccr-208433ad-2km9s0, sha a0673125) - DO NOT dispatch again

## Do this next
Wait for run 47446105557 (gh api -X GET repos/tjshea90/Browser/actions/runs/47446105557 --jq .status,.conclusion). Green: verify release kestrel-g-v0.3.0-alpha132 (gh api repos/tjshea90/Browser/releases/tags/kestrel-g-v0.3.0-alpha132), then NOTE=$(cat docs/handoff/ALPHA132_RELEASE_NOTE.txt); bash tools/record-release.sh kestrel-g-v0.3.0-alpha132 "$NOTE"; give the owner the link. Red: read job log; FLK1 flake (courier PhoneBackendTest) = re-run failed jobs ONCE. Then wait for the owner's scroll recordings and read profile_digest 'DRAWING AND HELPER THREADS'.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
  c96e3a1b ckpt 4849: alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/bu
  3c0d9216 ckpt 4848: alpha131 run 47433809643 attempt 1: test-jvm failed on the known FLK1 flake 
  51a9effe ckpt 4847: alpha131 dispatched ONCE: android.yml run 47433809643 (gecko, full_build, re
  313e2899 ckpt 4846: gated kestrel-g-v0.3.0-alpha131 (gecko code 232) and pushed it: handoff self
  535273b8 ckpt 4845: pre-ship: alpha131: the video ad that hid the film on the second site. WHAT 
  3166def9 ckpt 4844: VF2 code complete (gate release of listed autoplay ad + hand-over declines l
```
