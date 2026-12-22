# CHECKPOINT 7120 — read me first, then TASKS.md

**Written:** 2026-12-22T01:12:32Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-diagnostics-review-jl00da` · **builds on:** `e211f5d7` (this checkpoint is the commit after it)

## Just done
release check fixed: tools/verify-apk.sh used echo LIST | grep -q under pipefail, which calls a file that IS there missing when grep stops early (run 50939802674: all tests green, APK built, the check failed falsely, nothing published; reproduced here 269 of 300, 0 of 300 with grep <<<)

## Do this next
dispatch android.yml app=gecko full_build=true for kestrel-g-v0.3.0-alpha168 afresh; when green record-release.sh. No tag or release of alpha168 exists yet

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M tools/verify-apk.sh

## Last ten checkpoints
```
  e211f5d7 ckpt 7119: PageTimesTest: my new test shared the host name of an older one (hop.example
  612d39b1 ckpt 7118: alpha168 (code 269) bumped and pushed: handoff self-test green here, core su
  d870222e ckpt 7115: LDR1c after the separate review: 304 case of the video finder's probe, slow 
  471d7849 ckpt 7114: LDR1c: the loadUrl change taken out again (tiny gain, and a Home icon of the
  e4435b06 ckpt 7113: LDR1c part 2: loadUrl drops the old saved list of a sleeping tab first; Ldr1
  ecb83145 ckpt 7111: LDR1c part 1 coded: paused Auto-tune run gives the settings back once (Machi
  01e36470 ckpt 7110: LDR1a/b: all 27 uploads read, findings in research/LDR1_DIAG_REVIEW_2026-12-
  31152014 ckpt 7107: LDR1 started: the owner asked for a review of all unread live diagnostics (2
  380b2eda ckpt 7106: AUD10 done: kestrel-g-v0.3.0-alpha167 released (run 50670845018 green) and r
  ccb21db1 ckpt 7104: AUD10 dispatched android.yml run 50670845018 (gecko full_build) for kestrel-
```
