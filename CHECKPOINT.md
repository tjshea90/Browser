# CHECKPOINT 7306 — read me first, then TASKS.md

**Written:** 2026-12-27T04:13:10Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `0f722758` (this checkpoint is the commit after it)

## Just done
ACC1i: two fresh reviews, 12 points checked in the code and all fixed (claude.ai log-out fix and blocked counts now by tab, stopped jump, switch back to a page on another site, error page and Back, Home over a page, private tab in front, video finder per account, downloads of a removed account); lab part extra covers them

## Do this next
read runs: acc (all parts) and tests on this commit; then compare with alpha174 (reg), then release

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M .github/workflows/emu-lab.yml
     M app/src/main/kotlin/app/kestrel/browser/ui/AccountsSheet.kt
     M app/src/test/kotlin/app/kestrel/browser/ui/AccountsSheetTest.kt
     M core/src/main/kotlin/app/kestrel/core/download/Engine.kt
     M core/src/main/kotlin/app/kestrel/core/download/Handed.kt
     M core/src/main/kotlin/app/kestrel/core/download/Model.kt
     M core/src/main/kotlin/app/kestrel/core/download/Planner.kt
     M core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/net/GeckoFetcher.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt
     M research/ACC1_SEVERAL_LOGINS_2026-12-27.md
     M tools/emu/acclab.py
     M web-tests/background.test.js

## Last ten checkpoints
```
  0f722758 ckpt 7305: ACC1: parts switch 38/38, clear 39/39, cost 11/11 green; another website typ
  2c349cc7 ckpt 7304: ACC1h: parts update (16/16) and control green; StreamEngineKillTest no longe
  a70e041c ckpt 7303: ACC1: a new account of a site on its own port opened the wrong address (foun
  2a37feaf ckpt 7302: ACC1h: the emulator lab has all its parts (switch, control, links, clear, ui
  f549a0fb ckpt 7301: ACC1g: backup carries accounts by name and each tab's account, clear-data li
  a45d133d ckpt 7300: ACC1f: page messages say which account their tab has (background.js ac, Shie
  b733242c ckpt 7299: lab run 52044889010: the new build restores accounts right (40 of 41; open: 
  cd88c3d4 ckpt 7298: ACC1c/d first version: accounts wired into tabs (BrowserActivity section ACC
  ae731270 ckpt 7297: ACC1b: core account list, pages of one tab, saved tab line (SiteAccounts, Ac
  1376a429 ckpt 7296: ACC1a: account id, tab hook (contextId only for an added account), AccountJa
```
