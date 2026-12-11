# CHECKPOINT 6593 — read me first, then TASKS.md

**Written:** 2026-12-11T19:17:44Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/audit-alpha149-fixes` · **builds on:** `4f16a51e` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha150 (gecko code 251) at 4f16a51e: handoff self-test 118/118, background.test.js 145/145, versionCode check passed. Gradle suites NOT run here (no Android SDK reachable); CI test-jvm/test-js gate the build.

## Do this next
dispatch android.yml ONCE on claude/audit-alpha149-fixes app=gecko full_build=true note=docs/handoff/ALPHA150_RELEASE_NOTE.txt; when green verify tag+assets then record-release.sh with the same note. NEVER ship alpha150 twice.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  101bc574 ckpt 6582: AUD7 fixes done (13 claims) on claude/audit-alpha149-fixes
  124fe25c ckpt 6581: alpha149 released + recorded (AOT2c); UPD1 + AOT2 + FLK1d done
  b67ad94c ckpt 6579: alpha148 released + recorded (UPD1c); alpha149 dispatched once: run 48743576
  22c68337 ckpt 6577: FLK1d: PhoneBackendTest kill-restart flake root cause (zombie stream threads
  a64d238b ckpt 6574: gated kestrel-g-v0.3.0-alpha149 (gecko code 250) and pushed it: handoff self
  17e0c4a3 ckpt 6571: AOT2b done; fixed handoff self-test red: digest now exits 0 when its reader 
  e2400f2a ckpt 6569: AOT2b done: dm on every in-app install incl. low storage, install-start life
  60767038 ckpt 6564: alpha148 (code 249) dispatched: android.yml run 48739054283 (gecko, full_bui
  03083b82 ckpt 6563: gated kestrel-g-v0.3.0-alpha148 (gecko code 249) and pushed it: handoff self
  79c6ce3a ckpt 6559: UPD1: version bumped to alpha148 (code 249, ext 1.0.249), note in docs/hando
```
