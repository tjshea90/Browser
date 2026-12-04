# CHECKPOINT 4849 — read me first, then TASKS.md

**Written:** 2026-12-04T22:32:38Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `a7460916` (this checkpoint is the commit after it)

## Just done
alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/build-gecko), release kestrel-g-v0.3.0-alpha131 has apk+sha256+dm, recorded in BUILDLOG.md. Not run on the tablet. VF2a lag still open.

## Do this next
Wait for the owner: install alpha131, open bdsmvilla; if film shows after the ad and no ad-only state, tick VF2b/VF2c evidence. For the lag (VF2a): owner scrolls ~1 min then Settings > Live diagnostics > Send now and says home or film page; then python3 -B -I tools/diag_digest.py and read the sensitive-site rows. Optionally resolve the SYNC CONFLICT with claude/keen-mendel-eq59zt by hand (git merge origin/claude/keen-mendel-eq59zt, keep both sides). Do NOT dispatch alpha131 again.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  3c0d9216 ckpt 4848: alpha131 run 47433809643 attempt 1: test-jvm failed on the known FLK1 flake 
  51a9effe ckpt 4847: alpha131 dispatched ONCE: android.yml run 47433809643 (gecko, full_build, re
  313e2899 ckpt 4846: gated kestrel-g-v0.3.0-alpha131 (gecko code 232) and pushed it: handoff self
  535273b8 ckpt 4845: pre-ship: alpha131: the video ad that hid the film on the second site. WHAT 
  3166def9 ckpt 4844: VF2 code complete (gate release of listed autoplay ad + hand-over declines l
  505ab39d ckpt 4843: VF2a code: gate-main.js releases a held AUTOPLAY video whose file Shields li
  216a6084 ckpt 4842: VF2: cause of the ad-only video FOUND (hand-over of a filter-listed ad file;
  aceebffc ckpt 4841: VF2 recorded in TASKS (owner msg: bdsmvilla lag + videos not loading + ad-on
  385396e3 ckpt 4840: alpha130 RELEASED + recorded (https://github.com/tjshea90/Browser/releases/t
  b092a3ad ckpt 4839: alpha130 gated+pushed; android.yml dispatched ONCE: run 47398497047 - DO NOT
```
