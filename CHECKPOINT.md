# CHECKPOINT 6577 — read me first, then TASKS.md

**Written:** 2026-12-11T08:06:05Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `b672505d` (this checkpoint is the commit after it)

## Just done
FLK1d: PhoneBackendTest kill-restart flake root cause (zombie stream threads of the stopped fake phone wrote into the folder the restarted phone resumes) fixed in the test with a folder snapshot at the kill; alpha149 gates green (ship.sh EXIT 0)

## Do this next
alpha148 rerun attempt 2 of run 48739054283 (monitor bfkb8zdiy): green -> verify tag kestrel-g-v0.3.0-alpha148 + assets, record-release with docs/handoff/ALPHA148_RELEASE_NOTE.txt, tick UPD1c; then dispatch ONCE alpha149 (gh api POST workflows/android.yml/dispatches ref claude/eloquent-tesla-o4mds2 app=gecko full_build=true note=docs/handoff/ALPHA149_RELEASE_NOTE.txt), watch, record, tick AOT2c, answer owner (UPD1 + AOT2, both links, not run on tablet)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  a64d238b ckpt 6574: gated kestrel-g-v0.3.0-alpha149 (gecko code 250) and pushed it: handoff self
  17e0c4a3 ckpt 6571: AOT2b done; fixed handoff self-test red: digest now exits 0 when its reader 
  e2400f2a ckpt 6569: AOT2b done: dm on every in-app install incl. low storage, install-start life
  60767038 ckpt 6564: alpha148 (code 249) dispatched: android.yml run 48739054283 (gecko, full_bui
  03083b82 ckpt 6563: gated kestrel-g-v0.3.0-alpha148 (gecko code 249) and pushed it: handoff self
  79c6ce3a ckpt 6559: UPD1: version bumped to alpha148 (code 249, ext 1.0.249), note in docs/hando
  de4eb416 ckpt 6556: UPD1a+b done: cause read from 22 tablet first starts (Android still installi
  2661a7e2 ckpt 6551: UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTes
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
