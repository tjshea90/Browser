# CHECKPOINT 6564 — read me first, then TASKS.md

**Written:** 2026-12-11T07:46:30Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `03083b82` (this checkpoint is the commit after it)

## Just done
alpha148 (code 249) dispatched: android.yml run 48739054283 (gecko, full_build) at 03083b82 - DO NOT dispatch again

## Do this next
Watch run 48739054283; when green verify tag kestrel-g-v0.3.0-alpha148 + assets, bash tools/record-release.sh kestrel-g-v0.3.0-alpha148 with docs/handoff/ALPHA148_RELEASE_NOTE.txt text, tick UPD1c. Meanwhile AOT2b: UpdateManager.install attach the .dm also when dropOwnCopy (line ~704), life install-start line (dm attached|none + why), digest section COMPILED AT INSTALL from start art lines, OwnerRulesTest aot2; then alpha149

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  03083b82 ckpt 6563: gated kestrel-g-v0.3.0-alpha148 (gecko code 249) and pushed it: handoff self
  79c6ce3a ckpt 6559: UPD1: version bumped to alpha148 (code 249, ext 1.0.249), note in docs/hando
  de4eb416 ckpt 6556: UPD1a+b done: cause read from 22 tablet first starts (Android still installi
  2661a7e2 ckpt 6551: UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTes
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
  c6847b15 ckpt 6529: alpha147 (code 248) dispatched: android.yml run 48730954014 (gecko, full_bui
  260bf17e ckpt 6528: gated kestrel-g-v0.3.0-alpha147 (gecko code 248) and pushed it: handoff self
  e6245536 ckpt 6526: AUD6 verified and fixed: verdicts in research/AUD6_VERIFICATION_2026-12-11.m
  3d4ed185 ckpt 6520: AUD6: Z8 fixed (refused list set not recompiled from unchanged sources for 6
```
