# CHECKPOINT 4873 — read me first, then TASKS.md

**Written:** 2026-12-05T03:27:11Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `823de46a` (this checkpoint is the commit after it)

## Just done
alpha135 gates green, workflow DISPATCHED ONCE: run 47473256365 (android.yml, gecko, full_build, sha 823de46a). DO NOT dispatch again.

## Do this next
Watch run 47473256365 (gh api repos/tjshea90/Browser/actions/runs/47473256365/jobs). Green: verify tag kestrel-g-v0.3.0-alpha135 via git ls-remote + release assets, bash tools/record-release.sh kestrel-g-v0.3.0-alpha135 "$(cat docs/handoff/ALPHA135_RELEASE_NOTE.txt)", tick TASKS VF2f-1, send the owner the Release link. FLK1 flake (PhoneBackendTest) -> rerun-failed-jobs once. Then WAIT for the owner: Lighter motion ON, reload film site, scroll with no film, smoother? anything broken? (VF2f-2 stays open).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  823de46a ckpt 4872: gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff self
  b1696462 ckpt 4871: alpha135: gates failed once on the old PERF25 'trial off by default' guard (
  fdda5967 ckpt 4870: VF2g answered: the two Auto-tune runs (11-25 chip, 11-28 processor) settled 
  b3703ef6 ckpt 4869: VF2g written to TASKS in the owner's words (did the Auto-tune tests settle w
  e73195c5 ckpt 4868: VF2f code written, tests running (g135.log): Prefs.drawTrial default 1 for a
  0737eb18 ckpt 4867: VF2f written to TASKS in the owner's words: site lags with no film started (
  86a5f9ff ckpt 4866: alpha134 SHIPPED: run 47458561014 green (check, test-js, test-jvm, build-gec
  98aa38d5 ckpt 4865: alpha134 gates green, workflow DISPATCHED ONCE: run 47458561014 (android.yml
  3c6030bb ckpt 4864: gated kestrel-g-v0.3.0-alpha134 (gecko code 235) and pushed it: handoff self
  939be2da ckpt 4863: VF2e-1 code written (not yet green-confirmed): core StartOnly + StartOnlyTes
```
