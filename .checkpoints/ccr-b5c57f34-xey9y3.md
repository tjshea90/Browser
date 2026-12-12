# CHECKPOINT 6844 — read me first, then TASKS.md

**Written:** 2026-12-12T05:45:35Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-b5c57f34-xey9y3` · **builds on:** `c659b33b` (this checkpoint is the commit after it)

## Just done
ATV3a-h ticked; full :core:test :app:testDebugUnitTest :app:lintDebug EXIT 0 (3079 tests, 0 failures); check-gecko-prefs 105/0; version 257 / 0.3.0-alpha156, ext 1.0.257; note docs/handoff/ALPHA156_RELEASE_NOTE.txt

## Do this next
ATV3i: bash ship.sh gecko with the note, then ONE gh api dispatch of android.yml (ref ccr-b5c57f34-xey9y3, app=gecko, full_build=true), verify tag + assets, record-release

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  92bc6e30 ckpt 6839: ATV3b-g code: Config.expectedEngine (arm value wins), runner uses it; daily 
  17f6b643 ckpt 6828: ATV3a: research/AUTOTUNE_V3_VERIFICATION.md written (28 claims with verdicts
  f9505045 ckpt 6826: owner sent two reviews of the first Auto-tune v2 runs + run files: written d
  f00421b0 ckpt 6824: ATV2 shipped: kestrel-g-v0.3.0-alpha155 (code 256), run 48922135115 green, r
  534f8d70 ckpt 6821: alpha155 gated by ship.sh (unit suites green, 3076 tests + lint + web-tests 
  3ef03649 ckpt 6820: gated kestrel-g-v0.3.0-alpha155 (gecko code 256) and pushed it: handoff self
  75ec9ba3 ckpt 6819: bumped Kestrel G to versionCode 256 / 0.3.0-alpha155, extension 1.0.256, rel
  7498e38f ckpt 6816: ATV2d daily-browsing bench pages (app/cache/feed/ramp + 9 compat probes), re
  06cb1ff6 ckpt 6798: ATV2h quiet gate (AutoTuneQuiet gates UpdateJob, ReleaseCheckJob, launchLook
  720af52b ckpt 6791: ATV2e video lab: VideoLab.kt (PictureSurface forced SHARP/SMOOTH/OWN x lab30
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
