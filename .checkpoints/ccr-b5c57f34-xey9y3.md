# CHECKPOINT 6826 — read me first, then TASKS.md

**Written:** 2026-12-12T05:21:18Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-b5c57f34-xey9y3` · **builds on:** `bbf5956c` (this checkpoint is the commit after it)

## Just done
owner sent two reviews of the first Auto-tune v2 runs + run files: written down as ATV3a-i in TASKS.md, reviews saved in research/EXTERNAL_AUTOTUNE_RESULTS_*

## Do this next
ATV3a: recompute from the run JSON in the uploads folder (python in scratchpad, never copy the JSON into the repo): per-metric null-pair sd, fps_css/start_ms modes, Standard budget use; read OptimizerRunner.verifyList, Catalog flips, Machine chooseArms/RunMode; write research/AUTOTUNE_V3_VERIFICATION.md

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  f00421b0 ckpt 6824: ATV2 shipped: kestrel-g-v0.3.0-alpha155 (code 256), run 48922135115 green, r
  534f8d70 ckpt 6821: alpha155 gated by ship.sh (unit suites green, 3076 tests + lint + web-tests 
  3ef03649 ckpt 6820: gated kestrel-g-v0.3.0-alpha155 (gecko code 256) and pushed it: handoff self
  75ec9ba3 ckpt 6819: bumped Kestrel G to versionCode 256 / 0.3.0-alpha155, extension 1.0.256, rel
  7498e38f ckpt 6816: ATV2d daily-browsing bench pages (app/cache/feed/ramp + 9 compat probes), re
  06cb1ff6 ckpt 6798: ATV2h quiet gate (AutoTuneQuiet gates UpdateJob, ReleaseCheckJob, launchLook
  720af52b ckpt 6791: ATV2e video lab: VideoLab.kt (PictureSurface forced SHARP/SMOOTH/OWN x lab30
  cbd3174d ckpt 6780: ATV2g core+app done: AiBrief.markdown + Scrub (core), OptReport.json v2 scru
  8acf3f6a ckpt 6770: tools/optimizer_digest.py reads v2 runs (show_run_v2: decisions with 95 % ra
  4c7b707f ckpt 6767: ATV2b done + ATV2c runner wired (RunMode in OptimizerActivity preflight, sta
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
