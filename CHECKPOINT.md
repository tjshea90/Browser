# CHECKPOINT 4822 — read me first, then TASKS.md

**Written:** 2026-12-04T02:33:07Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-08246583-9xx85y` · **builds on:** `44f538495` (this checkpoint is the commit after it)

## Just done
KH1 written in the owner's words (launcher message 2026-12-04: Kestrel's keep-ready notification stays after the Back-to-custom tile) with root cause: KeepReadyService has no stopWithTask, Android default is false; hooks installed

## Do this next
KH1b: AndroidManifest.xml KeepReadyService android:stopWithTask="true" + comment, KeepReadyService.kt header, OwnerRulesTest nd1 pin (line ~1025); then bump geckoapp versionCode 228 / alpha127, bash tools/sync-ext-version.sh, docs/handoff/ALPHA127_RELEASE_NOTE.txt, bash ship.sh gecko note, ONE dispatch (gh api -X POST repos/tjshea90/Browser/actions/workflows/android.yml/dispatches), record-release. Launcher repo meanwhile: DM1e v0.9.28 release in flight (see its CHECKPOINT).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  6435dacfa ckpt 4821: AX1 done: browser alpha126 shipped and recorded, call overlay v0.2.212 rele
  e55683ebf ckpt 4820: alpha126 SHIPPED: run 47202017256 green, Release kestrel-g-v0.3.0-alpha126 
  d711e2446 ckpt 4819: gated kestrel-g-v0.3.0-alpha126 (gecko code 227) and pushed it: handoff sel
  8dd8609bb ckpt 4818: AX1c coded and tested: PageA11y Automatic keeps the engine off unless a scr
  0acfd2fcc ckpt 4817: AX1a done: claim table research/A11Y_REVIEWS_2026-12-03.md written and chec
  33b2cef7e ckpt 4816: AX1 written into TASKS.md in the owner's words (five other-AI reviews of th
  161f1be6d ckpt 4815: YL2 SHIPPED: alpha125 (gecko code 226) is released and recorded: run 471890
  496a7f6e4 ckpt 4814: alpha125 (gecko code 226): gates green (handoff self-test 114, :core:test, 
  6481a106c ckpt 4813: gated kestrel-g-v0.3.0-alpha125 (gecko code 226) and pushed it: handoff sel
  f5a042c89 ckpt 4812: YL2b done: the page-accessibility start guard now decides and commits at th
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
