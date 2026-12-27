# CHECKPOINT 7300 — read me first, then TASKS.md

**Written:** 2026-12-27T02:48:26Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `b733242c` (this checkpoint is the commit after it)

## Just done
ACC1f: page messages say which account their tab has (background.js ac, ShieldsBridge, VideoFlow, tab look-ups), claude.ai log-out prepares only the pages of the account that logs out, DRM consent per account, no connection warm-up in account tabs; web tests added (background.test.js green); found: StreamEngineKillTest fails now and then in the RELEASED alpha174 too (1 of 3 runs, moment 'sync Film': sound file left pending), not from this job

## Do this next
ACC1g clear data/keep-sites texts, removal, backup check; then dispatch lab_suite=tests + acc proof to compile

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/media/MediaList.kt
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt
     M web-tests/background.test.js

## Last ten checkpoints
```
  b733242c ckpt 7299: lab run 52044889010: the new build restores accounts right (40 of 41; open: 
  cd88c3d4 ckpt 7298: ACC1c/d first version: accounts wired into tabs (BrowserActivity section ACC
  ae731270 ckpt 7297: ACC1b: core account list, pages of one tab, saved tab line (SiteAccounts, Ac
  1376a429 ckpt 7296: ACC1a: account id, tab hook (contextId only for an added account), AccountJa
  12a62e8f ckpt 7295: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  f4603ca1 ckpt 7294: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  e7daa1a0 ckpt 7293: ACC1 started: the owner's order in TASKS.md, plan in research/ACC1_SEVERAL_L
  ddb2c02b ckpt 7292: RELEASED Kestrel G alpha174 (code 275), run 52039378124, recorded in BUILDLO
  4efe12b6 ckpt 7290: random film + sound pairs as a permanent test (40 per run)
  7a5c5f8a ckpt 7289: 176 random film + sound pairs with advertising, other formats and kills thro
```
