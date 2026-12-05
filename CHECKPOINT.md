# CHECKPOINT 4879 — read me first, then TASKS.md

**Written:** 2026-12-05T06:22:11Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `3dd29628` (this checkpoint is the commit after it)

## Just done
alpha136 gates green (ship136.log exit=0) and the workflow DISPATCHED ONCE (android.yml, ref ccr-208433ad-2km9s0, app=gecko full_build=true). Do NOT dispatch alpha136 again.

## Do this next
Find the run id (gh api repos/tjshea90/Browser/actions/runs?per_page=5, newest workflow_dispatch), wait for jobs check/test-jvm/test-js/build-gecko green, verify tag kestrel-g-v0.3.0-alpha136 via git ls-remote and the Release assets (apk, sha256, dm), THEN bash tools/record-release.sh kestrel-g-v0.3.0-alpha136 with the identical note (docs/handoff/ALPHA136_RELEASE_NOTE.txt), tick VF2h-2 in TASKS, answer the owner with the Release link on its own line. FLK1 flake PhoneBackendTest: rerun failed jobs once.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  da10fb79 ckpt 4878: gated kestrel-g-v0.3.0-alpha136 (gecko code 237) and pushed it: handoff self
  b54305ba ckpt 4877: YL2 written to TASKS in the owner's words (YT Lite findings for Kestrel's ow
  693f10d5 ckpt 4877: VF2h code written (not yet tested): core DrawTrial.atStart (two in a row) re
  40c29840 ckpt 4876: VF2h written to TASKS in the owner's words: Lighter motion = not proven; eve
  1577a551 ckpt 4875: Handoff saved with handoff-save (.handoff/handoff.md + archive; CLAUDE.md an
  69a46cd8 ckpt 4874: alpha135 SHIPPED: run 47473256365 green (check, test-jvm, test-js, build-gec
  4d9b0105 ckpt 4873: alpha135 gates green, workflow DISPATCHED ONCE: run 47473256365 (android.yml
  823de46a ckpt 4872: gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff self
  b1696462 ckpt 4871: alpha135: gates failed once on the old PERF25 'trial off by default' guard (
  fdda5967 ckpt 4870: VF2g answered: the two Auto-tune runs (11-25 chip, 11-28 processor) settled 
```
