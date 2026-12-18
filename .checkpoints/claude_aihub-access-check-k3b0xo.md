# CHECKPOINT 7075 — read me first, then TASKS.md

**Written:** 2026-12-18T20:31:55Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/aihub-access-check-k3b0xo` · **builds on:** `0e17ec21` (this checkpoint is the commit after it)

## Just done
AUD9 gate green (core 2558, app 568, lint, gecko compile); version 267 / 0.3.0-alpha166, extension 1.0.267

## Do this next
Fast-forward claude/kestrel-favorites-suggest to this branch, run bash ship.sh gecko there, dispatch android.yml ref claude/kestrel-favorites-suggest, then record-release

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  a34bf880 ckpt 7072: AUD9 K20 lambda fix (comment had swallowed clearFinished), research/AUDIT_AU
  39b58e4c ckpt 7069: AUD9 all 22 items written (K11 screenGone, K12 re-creation ignores old launc
  401a04ef ckpt 7060: AUD9 K7 K19 (Notifier per-download PendingIntent data, Retry only when allow
  f0198dc2 ckpt 7052: AUD9 K1 (stream pair ids saved), K2 (picture waiting for sound frees its slo
  f10eb832 ckpt 7043: AUD9 K3 K4 K5 K10 K17 written (backup pins/keep_sites limit + cleaning, miss
  96b3897a ckpt 7027: AUD9 work order written into TASKS.md (AI Hub merged audit, 22 items K1-K22)
  31f00d16 ckpt 7025: FAV1 done: kestrel-g-v0.3.0-alpha165 released and recorded
  8229f9c9 ckpt 7023: Dispatched android.yml run 49956748517 for kestrel-g-v0.3.0-alpha165 (FAV1);
  af99237f ckpt 7022: pre-ship: FAV1 pinned sites on Home and Google search suggestions
  36424910 ckpt 7021: FAV1a-c wired: pins on Home (add/edit/move/remove, icons), Google suggestion
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
