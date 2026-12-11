# CHECKPOINT 6635 — read me first, then TASKS.md

**Written:** 2026-12-11T21:29:18Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `767050e5` (this checkpoint is the commit after it)

## Just done
AUD8: verification file statuses DONE, TASKS AUD8e (owner decision on private-tab video probe) + AUD8f deferred rows; first gradle run hit Maven Central 429 on junit (no code error), main Kotlin of app/courier compiled

## Do this next
AUD8c: wait for gradle retry (scratchpad gradle_aud8b.log) and web tests (web_aud8.log); fix failures; then ship alpha151 (geckoapp versionCode 252) + courier alpha4 (versionCode 4)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  05338000 ckpt 6632: AUD8 A7 (install flag reset, no fail after READY, verify thread start), A8 (
  f4b5e600 ckpt 6627: AUD8 F9: LiveDiag two-phase snapshot (screen part on UI, report/settings/adv
  1f0e9ebe ckpt 6614: AUD8c: background.js A1 (no page log for incognito, redirFrom per tab and ne
  e7f87cee ckpt 6609: AUD8c: F1 (videoprobe test handle KestrelVProbe, player test with videoprobe
  e8404b37 ckpt 6602: AUD8a/b: every claim verified against the code, verdicts in research/AUD8_VE
  3df29c1d ckpt 6600: AUD8: owner request written into TASKS.md; both alpha150 audits saved word f
  73fe0ead ckpt 6596: alpha150 released + recorded (AUD7 done: 13 claims fixed, 4 rejected, 9 defe
  2c8d385f ckpt 6594: alpha150 (code 251) dispatched: android.yml run 48856652905 (gecko, full_bui
  1224e407 ckpt 6593: gated kestrel-g-v0.3.0-alpha150 (gecko code 251) at 4f16a51e: handoff self-t
  101bc574 ckpt 6582: AUD7 fixes done (13 claims) on claude/audit-alpha149-fixes
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
