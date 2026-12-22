# CHECKPOINT 7118 — read me first, then TASKS.md

**Written:** 2026-12-22T00:43:36Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-diagnostics-review-jl00da` · **builds on:** `14982092` (this checkpoint is the commit after it)

## Just done
alpha168 (code 269) bumped and pushed: handoff self-test green here, core suite running here, app tests + Chromium tests + gecko compile run on GitHub before the build (no Android SDK in this container)

## Do this next
dispatch android.yml app=gecko full_build=true for kestrel-g-v0.3.0-alpha168 on this branch if no run or release of it exists; when green record-release.sh. NEVER ship the tag twice

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M HANDOFF.md
     M geckoapp/build.gradle.kts
     M geckoapp/src/main/assets/kestrel-shields/manifest.json

## Last ten checkpoints
```
  d870222e ckpt 7115: LDR1c after the separate review: 304 case of the video finder's probe, slow 
  471d7849 ckpt 7114: LDR1c: the loadUrl change taken out again (tiny gain, and a Home icon of the
  e4435b06 ckpt 7113: LDR1c part 2: loadUrl drops the old saved list of a sleeping tab first; Ldr1
  ecb83145 ckpt 7111: LDR1c part 1 coded: paused Auto-tune run gives the settings back once (Machi
  01e36470 ckpt 7110: LDR1a/b: all 27 uploads read, findings in research/LDR1_DIAG_REVIEW_2026-12-
  31152014 ckpt 7107: LDR1 started: the owner asked for a review of all unread live diagnostics (2
  380b2eda ckpt 7106: AUD10 done: kestrel-g-v0.3.0-alpha167 released (run 50670845018 green) and r
  ccb21db1 ckpt 7104: AUD10 dispatched android.yml run 50670845018 (gecko full_build) for kestrel-
  ab37bd1f ckpt 7103: gated kestrel-g-v0.3.0-alpha167 (gecko code 268) and pushed it: handoff self
  ba1f486e ckpt 7099: AUD10 F1-F19 code written, Aud10Test + core tests added; test run 2 in progr
```
