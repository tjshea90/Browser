# CHECKPOINT 7069 — read me first, then TASKS.md

**Written:** 2026-12-18T20:05:05Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/aihub-access-check-k3b0xo` · **builds on:** `d3771d48` (this checkpoint is the commit after it)

## Just done
AUD9 all 22 items written (K11 screenGone, K12 re-creation ignores old launch link, K16 persist under lock, K18 list captured, K20-K22 wording)

## Do this next
Full gate: ./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :geckoapp:compileDebugKotlin (log in scratchpad full.log); then bump geckoapp version to alpha166 and ship

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  401a04ef ckpt 7060: AUD9 K7 K19 (Notifier per-download PendingIntent data, Retry only when allow
  f0198dc2 ckpt 7052: AUD9 K1 (stream pair ids saved), K2 (picture waiting for sound frees its slo
  f10eb832 ckpt 7043: AUD9 K3 K4 K5 K10 K17 written (backup pins/keep_sites limit + cleaning, miss
  96b3897a ckpt 7027: AUD9 work order written into TASKS.md (AI Hub merged audit, 22 items K1-K22)
  31f00d16 ckpt 7025: FAV1 done: kestrel-g-v0.3.0-alpha165 released and recorded
  8229f9c9 ckpt 7023: Dispatched android.yml run 49956748517 for kestrel-g-v0.3.0-alpha165 (FAV1);
  af99237f ckpt 7022: pre-ship: FAV1 pinned sites on Home and Google search suggestions
  36424910 ckpt 7021: FAV1a-c wired: pins on Home (add/edit/move/remove, icons), Google suggestion
  9514ba6a ckpt 7020: FAV1a/b: Pins core, PinIcons, PinsRow, HomeView row, prefs and settings swit
  70833f10 ckpt 7018: FAV1: owner request 2026-12-17 (pinned favorites + Google suggestions) writt
```

(8 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
