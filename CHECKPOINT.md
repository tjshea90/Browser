# CHECKPOINT 6639 — read me first, then TASKS.md

**Written:** 2026-12-11T21:42:07Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `5cafec03` (this checkpoint is the commit after it)

## Just done
AUD8d: versions bumped (geckoapp 252 / 0.3.0-alpha151, extension 1.0.252; courier 4 / 0.1.0-alpha4); app+courier unit tests running through Google's Central mirror (--init-script in scratchpad; installing it globally was refused, not needed: cache is filled)

## Do this next
AUD8d: when gradle_aud8c.log is green: bash ship.sh gecko with docs/handoff/ALPHA151_RELEASE_NOTE.txt text, gh api POST dispatch app=gecko full_build=true, then the same for courier (short note), wait, record-release both

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  db745c81 ckpt 6637: AUD8: web tests 769/769 green, core:test green (FilterSetCodec streamed writ
  930e7505 ckpt 6635: AUD8: verification file statuses DONE, TASKS AUD8e (owner decision on privat
  05338000 ckpt 6632: AUD8 A7 (install flag reset, no fail after READY, verify thread start), A8 (
  f4b5e600 ckpt 6627: AUD8 F9: LiveDiag two-phase snapshot (screen part on UI, report/settings/adv
  1f0e9ebe ckpt 6614: AUD8c: background.js A1 (no page log for incognito, redirFrom per tab and ne
  e7f87cee ckpt 6609: AUD8c: F1 (videoprobe test handle KestrelVProbe, player test with videoprobe
  e8404b37 ckpt 6602: AUD8a/b: every claim verified against the code, verdicts in research/AUD8_VE
  3df29c1d ckpt 6600: AUD8: owner request written into TASKS.md; both alpha150 audits saved word f
  73fe0ead ckpt 6596: alpha150 released + recorded (AUD7 done: 13 claims fixed, 4 rejected, 9 defe
  2c8d385f ckpt 6594: alpha150 (code 251) dispatched: android.yml run 48856652905 (gecko, full_bui
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
