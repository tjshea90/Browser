# CHECKPOINT 6632 — read me first, then TASKS.md

**Written:** 2026-12-11T21:28:03Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `51f8c6ea` (this checkpoint is the commit after it)

## Just done
AUD8 A7 (install flag reset, no fail after READY, verify thread start), A8 (wait screen re-arms after failed tap), A11 (busy covers verify/install, exitIfIdle re-looks while hashing or lists saving; FilterUpdater.running), A13 (UpdateNotifier.ID 4715 + uniqueness test, BRIEF line)

## Do this next
AUD8c: run gradle in background: ./gradlew --no-daemon :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin :courier:compileDebugKotlin, fix failures; then web-tests npm test; then update research/AUD8_VERIFICATION statuses and ship alpha151 + courier alpha4

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/test/kotlin/app/kestrel/browser/update/InstalledNoticeTest.kt

## Last ten checkpoints
```
  f4b5e600 ckpt 6627: AUD8 F9: LiveDiag two-phase snapshot (screen part on UI, report/settings/adv
  1f0e9ebe ckpt 6614: AUD8c: background.js A1 (no page log for incognito, redirFrom per tab and ne
  e7f87cee ckpt 6609: AUD8c: F1 (videoprobe test handle KestrelVProbe, player test with videoprobe
  e8404b37 ckpt 6602: AUD8a/b: every claim verified against the code, verdicts in research/AUD8_VE
  3df29c1d ckpt 6600: AUD8: owner request written into TASKS.md; both alpha150 audits saved word f
  73fe0ead ckpt 6596: alpha150 released + recorded (AUD7 done: 13 claims fixed, 4 rejected, 9 defe
  2c8d385f ckpt 6594: alpha150 (code 251) dispatched: android.yml run 48856652905 (gecko, full_bui
  1224e407 ckpt 6593: gated kestrel-g-v0.3.0-alpha150 (gecko code 251) at 4f16a51e: handoff self-t
  101bc574 ckpt 6582: AUD7 fixes done (13 claims) on claude/audit-alpha149-fixes
  124fe25c ckpt 6581: alpha149 released + recorded (AOT2c); UPD1 + AOT2 + FLK1d done
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
