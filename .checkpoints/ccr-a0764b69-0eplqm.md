# CHECKPOINT 6861 — read me first, then TASKS.md

**Written:** 2026-12-12T06:54:44Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a0764b69-0eplqm` · **builds on:** `d30328e6` (this checkpoint is the commit after it)

## Just done
ATV4b+c code: RunMode.FOCUSED (4 rounds, 50 min, 4 arms), Catalog.MEASURED + armHash, OptReport settledLines(pairs,armHash)/measuredIds/focusedSkip/focusedPlan, runner skip + preview + display_modes/refresh_hz device facts, Activity default Focused + preview line, VideoLabReport.leastSmooth; core optimizer tests 50/50 green incl. 4 new atv4* tests

## Do this next
compile :geckoapp:compileDebugKotlin, then bump geckoapp versionCode 258 / 0.3.0-alpha157 + tools/sync-ext-version.sh, write docs/handoff/ALPHA157_RELEASE_NOTE.txt, bash ship.sh gecko, dispatch, record

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  1e1a85b8 ckpt 6851: ATV4a research/AUTOTUNE_V4_FOCUS.md: measured vs never-measured arms from th
  ff2bace2 ckpt 6849: ATV4: owner message 2026-12-12 written into TASKS.md (focused short Auto-tun
  9a54785e ckpt 6848: alpha156 SHIPPED and recorded: run 48940308908 green (check, test-jvm, test-
  bf2a7f0d ckpt 6846: alpha156 build DISPATCHED from ccr-a0764b69-0eplqm (the gating session ccr-b
  296cee25 ckpt 6845: gated kestrel-g-v0.3.0-alpha156 (gecko code 257) and pushed it: handoff self
  a3893a3c ckpt 6844: ATV3a-h ticked; full :core:test :app:testDebugUnitTest :app:lintDebug EXIT 0
  92bc6e30 ckpt 6839: ATV3b-g code: Config.expectedEngine (arm value wins), runner uses it; daily 
  17f6b643 ckpt 6828: ATV3a: research/AUTOTUNE_V3_VERIFICATION.md written (28 claims with verdicts
  f9505045 ckpt 6826: owner sent two reviews of the first Auto-tune v2 runs + run files: written d
  f00421b0 ckpt 6824: ATV2 shipped: kestrel-g-v0.3.0-alpha155 (code 256), run 48922135115 green, r
```

(9 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
