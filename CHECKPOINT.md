# CHECKPOINT 7023 — read me first, then TASKS.md

**Written:** 2026-12-17T02:09:28Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-favorites-suggest` · **builds on:** `af99237f` (this checkpoint is the commit after it)

## Just done
Dispatched android.yml run 49956748517 for kestrel-g-v0.3.0-alpha165 (FAV1); local Gradle suites could not run here (no Android SDK, dl.google.com blocked)

## Do this next
Wait for run 49956748517; fix compile errors and re-dispatch if red; when green verify release asset and run tools/record-release.sh kestrel-g-v0.3.0-alpha165 with note FAV1 pinned sites on Home and Google search suggestions

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  af99237f ckpt 7022: pre-ship: FAV1 pinned sites on Home and Google search suggestions
  36424910 ckpt 7021: FAV1a-c wired: pins on Home (add/edit/move/remove, icons), Google suggestion
  9514ba6a ckpt 7020: FAV1a/b: Pins core, PinIcons, PinsRow, HomeView row, prefs and settings swit
  70833f10 ckpt 7018: FAV1: owner request 2026-12-17 (pinned favorites + Google suggestions) writt
  9574f7ed ckpt 7017: gated kestrel-g-v0.3.0-alpha164 (gecko code 265) and pushed it: handoff self
  1f63f6df ckpt 7010: CF2 released: kestrel-g-v0.3.0-alpha163 recorded
  17423cc2 ckpt 7008: CF2 review fixes: baseline FPP pref, pref-name check reads capitals, readbac
  e38f9dfc ckpt 7000: CF2: FPP exception for Cloudflare check frames, content.js skips challenge p
  4fb1eedf ckpt 6999: gated kestrel-g-v0.3.0-alpha162 (gecko code 263) and pushed it: handoff self
  6d97fd0c ckpt 6984: AI Hub audit: F1 (session on Io.fast, L12 no delete), F3 (Download image via
```
