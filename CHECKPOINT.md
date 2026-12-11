# CHECKPOINT 6571 — read me first, then TASKS.md

**Written:** 2026-12-11T07:51:19Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `03522637` (this checkpoint is the commit after it)

## Just done
AOT2b done; fixed handoff self-test red: digest now exits 0 when its reader closes the pipe early (output passed 8 KB)

## Do this next
Wait for alpha148 run 48739054283 (monitor bz0c99u9v): green -> git ls-remote tag kestrel-g-v0.3.0-alpha148 + release assets, record-release with docs/handoff/ALPHA148_RELEASE_NOTE.txt, tick UPD1c. Then AOT2c: bump geckoapp versionCode 250 / 0.3.0-alpha149, tools/sync-ext-version.sh, docs/handoff/ALPHA149_RELEASE_NOTE.txt, ship.sh gecko, dispatch once, watch, record; answer owner on UPD1 + AOT2 with both links

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  e2400f2a ckpt 6569: AOT2b done: dm on every in-app install incl. low storage, install-start life
  60767038 ckpt 6564: alpha148 (code 249) dispatched: android.yml run 48739054283 (gecko, full_bui
  03083b82 ckpt 6563: gated kestrel-g-v0.3.0-alpha148 (gecko code 249) and pushed it: handoff self
  79c6ce3a ckpt 6559: UPD1: version bumped to alpha148 (code 249, ext 1.0.249), note in docs/hando
  de4eb416 ckpt 6556: UPD1a+b done: cause read from 22 tablet first starts (Android still installi
  2661a7e2 ckpt 6551: UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTes
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
  c6847b15 ckpt 6529: alpha147 (code 248) dispatched: android.yml run 48730954014 (gecko, full_bui
  260bf17e ckpt 6528: gated kestrel-g-v0.3.0-alpha147 (gecko code 248) and pushed it: handoff self
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
