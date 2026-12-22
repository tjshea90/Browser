# CHECKPOINT 7124 — read me first, then TASKS.md

**Written:** 2026-12-22T08:48:49Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/spd2-speed-claims-v8n4qa` · **builds on:** `87c4e093` (this checkpoint is the commit after it)

## Just done
SPD2a: the three claims checked in the Firefox 162 source, our code and the tablet's uploads (research/SPD2_SPEED_CLAIMS_2026-12-22.md); SPD2b: lab suite spd2 written (tools/emu/spd2lab.py, emu-lab.yml, android.yml)

## Do this next
dispatch android.yml app=lab lab_suite=spd2 lab_minutes=5 on this branch, read SPD2-REPORT.md, fill section 4 of the research file, decide (SPD2c)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M .github/workflows/android.yml
     M .github/workflows/emu-lab.yml
    ?? research/SPD2_SPEED_CLAIMS_2026-12-22.md
    ?? tools/emu/spd2lab.py

## Last ten checkpoints
```
  368719a5 ckpt 7122: LDR1 finished: kestrel-g-v0.3.0-alpha168 (code 269) released by run 50942416
  d127108a ckpt 7120: release check fixed: tools/verify-apk.sh used echo LIST | grep -q under pipe
  e211f5d7 ckpt 7119: PageTimesTest: my new test shared the host name of an older one (hop.example
  612d39b1 ckpt 7118: alpha168 (code 269) bumped and pushed: handoff self-test green here, core su
  d870222e ckpt 7115: LDR1c after the separate review: 304 case of the video finder's probe, slow 
  471d7849 ckpt 7114: LDR1c: the loadUrl change taken out again (tiny gain, and a Home icon of the
  e4435b06 ckpt 7113: LDR1c part 2: loadUrl drops the old saved list of a sleeping tab first; Ldr1
  ecb83145 ckpt 7111: LDR1c part 1 coded: paused Auto-tune run gives the settings back once (Machi
  01e36470 ckpt 7110: LDR1a/b: all 27 uploads read, findings in research/LDR1_DIAG_REVIEW_2026-12-
  31152014 ckpt 7107: LDR1 started: the owner asked for a review of all unread live diagnostics (2
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
