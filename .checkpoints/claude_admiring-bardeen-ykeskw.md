# CHECKPOINT 6643 — read me first, then TASKS.md

**Written:** 2026-12-11T21:47:18Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `9f99a55e` (this checkpoint is the commit after it)

## Just done
pre-ship: Courier alpha4 (phone): two fixes from the audits of Kestrel G alpha150, checked against the code first (research/AUD8_VERIFICATION_2026-12-11.md, F5 and F7). (1) The phone no longer stays awake for up to 15 minutes after a download for the tablet ends: the wake lock is released as soon as the work is done (it was counted once per 2-second tick). (2) A video download (HLS or DASH) that waits out a server outage is now retried on time and given up after the set wait, as on the tablet; before, it waited until the phone network itself changed, keeping the service awake. Also in this build: the shared engine code from Kestrel G alpha4 to alpha151 (Courier was last released 2026-11-12). NOT RUN ON THE PHONE: compiled, linted and the shared engine tests run here and on GitHub only.

## Do this next
ship.sh gates and releases this (courier)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    ?? docs/handoff/COURIER_ALPHA4_RELEASE_NOTE.txt

## Last ten checkpoints
```
  9f99a55e ckpt 6642: gated kestrel-g-v0.3.0-alpha151 (gecko code 252) by hand: ship.sh's own test
  07766ac6 ckpt 6641: AUD8c: all suites green locally (web 769/769, core all, app 552 with the two
  2455e7a3 ckpt 6639: AUD8d: versions bumped (geckoapp 252 / 0.3.0-alpha151, extension 1.0.252; co
  db745c81 ckpt 6637: AUD8: web tests 769/769 green, core:test green (FilterSetCodec streamed writ
  930e7505 ckpt 6635: AUD8: verification file statuses DONE, TASKS AUD8e (owner decision on privat
  05338000 ckpt 6632: AUD8 A7 (install flag reset, no fail after READY, verify thread start), A8 (
  f4b5e600 ckpt 6627: AUD8 F9: LiveDiag two-phase snapshot (screen part on UI, report/settings/adv
  1f0e9ebe ckpt 6614: AUD8c: background.js A1 (no page log for incognito, redirFrom per tab and ne
  e7f87cee ckpt 6609: AUD8c: F1 (videoprobe test handle KestrelVProbe, player test with videoprobe
  e8404b37 ckpt 6602: AUD8a/b: every claim verified against the code, verdicts in research/AUD8_VE
```
