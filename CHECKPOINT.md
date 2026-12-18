# CHECKPOINT 7060 — read me first, then TASKS.md

**Written:** 2026-12-18T20:03:05Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/aihub-access-check-k3b0xo` · **builds on:** `cc5b8602` (this checkpoint is the commit after it)

## Just done
AUD9 K7 K19 (Notifier per-download PendingIntent data, Retry only when allowed, Finishing text + NotifierModelTest), K8 (Safe Browsing prefs cleared at engine start), K9 (no suggestions for IPs/host:port), K13 (no checksum = no install), K14 (pin icon retry/408/429/removed guard), K15 (User-Agent Kestrel); core targeted tests green

## Do this next
K11 SettingsView liveDiagSendNow/linkTest liveness guards, K12 BrowserActivity restore launch link, K16 StreamEngine.persist under lock, K18 listIsBookmarks capture, K20-K22 wording; then full test suite

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  f0198dc2 ckpt 7052: AUD9 K1 (stream pair ids saved), K2 (picture waiting for sound frees its slo
  f10eb832 ckpt 7043: AUD9 K3 K4 K5 K10 K17 written (backup pins/keep_sites limit + cleaning, miss
  96b3897a ckpt 7027: AUD9 work order written into TASKS.md (AI Hub merged audit, 22 items K1-K22)
  31f00d16 ckpt 7025: FAV1 done: kestrel-g-v0.3.0-alpha165 released and recorded
  8229f9c9 ckpt 7023: Dispatched android.yml run 49956748517 for kestrel-g-v0.3.0-alpha165 (FAV1);
  af99237f ckpt 7022: pre-ship: FAV1 pinned sites on Home and Google search suggestions
  36424910 ckpt 7021: FAV1a-c wired: pins on Home (add/edit/move/remove, icons), Google suggestion
  9514ba6a ckpt 7020: FAV1a/b: Pins core, PinIcons, PinsRow, HomeView row, prefs and settings swit
  70833f10 ckpt 7018: FAV1: owner request 2026-12-17 (pinned favorites + Google suggestions) writt
  9574f7ed ckpt 7017: gated kestrel-g-v0.3.0-alpha164 (gecko code 265) and pushed it: handoff self
```

(7 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
