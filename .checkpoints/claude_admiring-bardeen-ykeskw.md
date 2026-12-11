# CHECKPOINT 6642 — read me first, then TASKS.md

**Written:** 2026-12-11T21:46:22Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `07766ac6` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha151 (gecko code 252) by hand: ship.sh's own test gate was refused by Maven Central (429 Too Many Requests on a Robolectric jar) twice; the same suites ran green here through Google's Central mirror (core 2488, app 552, geckoapp compile, courier lint), handoff self-test and versionCode check passed inside ship.sh. Pushed 07766ac6. NOT yet built.

## Do this next
TRIGGER THE BUILD: gh api POST repos/tjshea90/Browser/actions/workflows/android.yml/dispatches ref claude/admiring-bardeen-ykeskw inputs app=gecko full_build=true note=docs/handoff/ALPHA151_RELEASE_NOTE.txt; when green: bash tools/record-release.sh kestrel-g-v0.3.0-alpha151 with the same note; then courier alpha4 the same way. NEVER ship a tag twice.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  07766ac6 ckpt 6641: AUD8c: all suites green locally (web 769/769, core all, app 552 with the two
  2455e7a3 ckpt 6639: AUD8d: versions bumped (geckoapp 252 / 0.3.0-alpha151, extension 1.0.252; co
  db745c81 ckpt 6637: AUD8: web tests 769/769 green, core:test green (FilterSetCodec streamed writ
  930e7505 ckpt 6635: AUD8: verification file statuses DONE, TASKS AUD8e (owner decision on privat
  05338000 ckpt 6632: AUD8 A7 (install flag reset, no fail after READY, verify thread start), A8 (
  f4b5e600 ckpt 6627: AUD8 F9: LiveDiag two-phase snapshot (screen part on UI, report/settings/adv
  1f0e9ebe ckpt 6614: AUD8c: background.js A1 (no page log for incognito, redirFrom per tab and ne
  e7f87cee ckpt 6609: AUD8c: F1 (videoprobe test handle KestrelVProbe, player test with videoprobe
  e8404b37 ckpt 6602: AUD8a/b: every claim verified against the code, verdicts in research/AUD8_VE
  3df29c1d ckpt 6600: AUD8: owner request written into TASKS.md; both alpha150 audits saved word f
```
