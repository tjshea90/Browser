# CHECKPOINT 6644 — read me first, then TASKS.md

**Written:** 2026-12-11T21:48:12Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `fd3869a9` (this checkpoint is the commit after it)

## Just done
gated kestrel-courier-v0.1.0-alpha4 (courier code 4) by hand: ship.sh courier passed handoff + versionCode, its suite step hit the same Maven Central 429; courier lint + all suites ran green through the mirror. gecko run 48882576989 in progress.

## Do this next
dispatch android.yml app=courier full_build=true note=docs/handoff/COURIER_ALPHA4_RELEASE_NOTE.txt; wait runs 48882576989 (gecko) and the courier run; record-release both with identical notes; answer the owner

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  fd3869a9 ckpt 6643: pre-ship: Courier alpha4 (phone): two fixes from the audits of Kestrel G alp
  9f99a55e ckpt 6642: gated kestrel-g-v0.3.0-alpha151 (gecko code 252) by hand: ship.sh's own test
  07766ac6 ckpt 6641: AUD8c: all suites green locally (web 769/769, core all, app 552 with the two
  2455e7a3 ckpt 6639: AUD8d: versions bumped (geckoapp 252 / 0.3.0-alpha151, extension 1.0.252; co
  db745c81 ckpt 6637: AUD8: web tests 769/769 green, core:test green (FilterSetCodec streamed writ
  930e7505 ckpt 6635: AUD8: verification file statuses DONE, TASKS AUD8e (owner decision on privat
  05338000 ckpt 6632: AUD8 A7 (install flag reset, no fail after READY, verify thread start), A8 (
  f4b5e600 ckpt 6627: AUD8 F9: LiveDiag two-phase snapshot (screen part on UI, report/settings/adv
  1f0e9ebe ckpt 6614: AUD8c: background.js A1 (no page log for incognito, redirFrom per tab and ne
  e7f87cee ckpt 6609: AUD8c: F1 (videoprobe test handle KestrelVProbe, player test with videoprobe
```
