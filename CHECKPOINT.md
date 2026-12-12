# CHECKPOINT 6846 — read me first, then TASKS.md

**Written:** 2026-12-12T06:12:51Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a0764b69-0eplqm` · **builds on:** `296cee25` (this checkpoint is the commit after it)

## Just done
alpha156 build DISPATCHED from ccr-a0764b69-0eplqm (the gating session ccr-b5c57f34-xey9y3 was cut off before dispatch): run 48940308908, ref ccr-a0764b69-0eplqm sha 296cee25, inputs app=gecko full_build=true note=docs/handoff/ALPHA156_RELEASE_NOTE.txt

## Do this next
DO NOT DISPATCH AGAIN. Wait for run 48940308908 (gh api repos/tjshea90/Browser/actions/runs/48940308908). When green: git ls-remote --tags origin kestrel-g-v0.3.0-alpha156, check release assets (gh api repos/tjshea90/Browser/releases/tags/kestrel-g-v0.3.0-alpha156), then bash tools/record-release.sh kestrel-g-v0.3.0-alpha156 "$(cat docs/handoff/ALPHA156_RELEASE_NOTE.txt)" and give the owner the link. If red on PhoneBackendTest/StreamEngineTest flake (FLK1): rerun-failed-jobs once.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  296cee25 ckpt 6845: gated kestrel-g-v0.3.0-alpha156 (gecko code 257) and pushed it: handoff self
  a3893a3c ckpt 6844: ATV3a-h ticked; full :core:test :app:testDebugUnitTest :app:lintDebug EXIT 0
  92bc6e30 ckpt 6839: ATV3b-g code: Config.expectedEngine (arm value wins), runner uses it; daily 
  17f6b643 ckpt 6828: ATV3a: research/AUTOTUNE_V3_VERIFICATION.md written (28 claims with verdicts
  f9505045 ckpt 6826: owner sent two reviews of the first Auto-tune v2 runs + run files: written d
  f00421b0 ckpt 6824: ATV2 shipped: kestrel-g-v0.3.0-alpha155 (code 256), run 48922135115 green, r
  534f8d70 ckpt 6821: alpha155 gated by ship.sh (unit suites green, 3076 tests + lint + web-tests 
  3ef03649 ckpt 6820: gated kestrel-g-v0.3.0-alpha155 (gecko code 256) and pushed it: handoff self
  75ec9ba3 ckpt 6819: bumped Kestrel G to versionCode 256 / 0.3.0-alpha155, extension 1.0.256, rel
  7498e38f ckpt 6816: ATV2d daily-browsing bench pages (app/cache/feed/ramp + 9 compat probes), re
```
