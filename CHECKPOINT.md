# CHECKPOINT 6641 — read me first, then TASKS.md

**Written:** 2026-12-11T21:43:46Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `7a15cd0c` (this checkpoint is the commit after it)

## Just done
AUD8c: all suites green locally (web 769/769, core all, app 552 with the two pins fixed: facts() keeps if-(!enabled) shape, PrivateTabsTest pin follows the builder type), geckoapp+courier compile

## Do this next
AUD8d: bash ship.sh gecko with ALPHA151 note (background, log scratchpad ship_gecko.log), then dispatch

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  2455e7a3 ckpt 6639: AUD8d: versions bumped (geckoapp 252 / 0.3.0-alpha151, extension 1.0.252; co
  db745c81 ckpt 6637: AUD8: web tests 769/769 green, core:test green (FilterSetCodec streamed writ
  930e7505 ckpt 6635: AUD8: verification file statuses DONE, TASKS AUD8e (owner decision on privat
  05338000 ckpt 6632: AUD8 A7 (install flag reset, no fail after READY, verify thread start), A8 (
  f4b5e600 ckpt 6627: AUD8 F9: LiveDiag two-phase snapshot (screen part on UI, report/settings/adv
  1f0e9ebe ckpt 6614: AUD8c: background.js A1 (no page log for incognito, redirFrom per tab and ne
  e7f87cee ckpt 6609: AUD8c: F1 (videoprobe test handle KestrelVProbe, player test with videoprobe
  e8404b37 ckpt 6602: AUD8a/b: every claim verified against the code, verdicts in research/AUD8_VE
  3df29c1d ckpt 6600: AUD8: owner request written into TASKS.md; both alpha150 audits saved word f
  73fe0ead ckpt 6596: alpha150 released + recorded (AUD7 done: 13 claims fixed, 4 rejected, 9 defe
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
