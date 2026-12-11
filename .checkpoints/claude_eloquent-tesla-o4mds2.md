# CHECKPOINT 6569 — read me first, then TASKS.md

**Written:** 2026-12-11T07:49:48Z · **tests:** 1 RED: test_handoff.sh (0 green)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `cacd3a93` (this checkpoint is the commit after it)

## Just done
AOT2b done: dm on every in-app install incl. low storage, install-start life line, digest COMPILED AT INSTALL, tests green

## Do this next
Wait for alpha148 run 48739054283 (monitor bz0c99u9v): green -> git ls-remote tag kestrel-g-v0.3.0-alpha148 + release assets, record-release with docs/handoff/ALPHA148_RELEASE_NOTE.txt, tick UPD1c. Then AOT2c: bump geckoapp versionCode 250 / 0.3.0-alpha149, tools/sync-ext-version.sh, docs/handoff/ALPHA149_RELEASE_NOTE.txt, ship.sh gecko, dispatch once, watch, record; answer owner on UPD1 + AOT2 with both links

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  60767038 ckpt 6564: alpha148 (code 249) dispatched: android.yml run 48739054283 (gecko, full_bui
  03083b82 ckpt 6563: gated kestrel-g-v0.3.0-alpha148 (gecko code 249) and pushed it: handoff self
  79c6ce3a ckpt 6559: UPD1: version bumped to alpha148 (code 249, ext 1.0.249), note in docs/hando
  de4eb416 ckpt 6556: UPD1a+b done: cause read from 22 tablet first starts (Android still installi
  2661a7e2 ckpt 6551: UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTes
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
  c6847b15 ckpt 6529: alpha147 (code 248) dispatched: android.yml run 48730954014 (gecko, full_bui
  260bf17e ckpt 6528: gated kestrel-g-v0.3.0-alpha147 (gecko code 248) and pushed it: handoff self
  e6245536 ckpt 6526: AUD6 verified and fixed: verdicts in research/AUD6_VERIFICATION_2026-12-11.m
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
