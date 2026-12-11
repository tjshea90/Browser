# CHECKPOINT 6579 — read me first, then TASKS.md

**Written:** 2026-12-11T08:18:34Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `736dde82` (this checkpoint is the commit after it)

## Just done
alpha148 released + recorded (UPD1c); alpha149 dispatched once: run 48743576849 at 736dde82

## Do this next
Watch run 48743576849 (monitor b5ihdk8kr): green -> verify tag kestrel-g-v0.3.0-alpha149 (git ls-remote) + assets, BUILDLOG line (record-release.sh works now: version is alpha149), tick AOT2c; if test-jvm flakes rerun failed jobs ONCE; then answer owner: UPD1 why + alpha148 link, AOT2 + alpha149 link, not run on tablet, open items

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  22c68337 ckpt 6577: FLK1d: PhoneBackendTest kill-restart flake root cause (zombie stream threads
  a64d238b ckpt 6574: gated kestrel-g-v0.3.0-alpha149 (gecko code 250) and pushed it: handoff self
  17e0c4a3 ckpt 6571: AOT2b done; fixed handoff self-test red: digest now exits 0 when its reader 
  e2400f2a ckpt 6569: AOT2b done: dm on every in-app install incl. low storage, install-start life
  60767038 ckpt 6564: alpha148 (code 249) dispatched: android.yml run 48739054283 (gecko, full_bui
  03083b82 ckpt 6563: gated kestrel-g-v0.3.0-alpha148 (gecko code 249) and pushed it: handoff self
  79c6ce3a ckpt 6559: UPD1: version bumped to alpha148 (code 249, ext 1.0.249), note in docs/hando
  de4eb416 ckpt 6556: UPD1a+b done: cause read from 22 tablet first starts (Android still installi
  2661a7e2 ckpt 6551: UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTes
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
```
