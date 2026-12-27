# CHECKPOINT 7299 — read me first, then TASKS.md

**Written:** 2026-12-27T02:43:04Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `cd88c3d4` (this checkpoint is the commit after it)

## Just done
lab run 52044889010: the new build restores accounts right (40 of 41; open: how long closed accounts' processes stay); ACC1e downloads carry the account (Source, Rec, StreamSource, StreamRec, downloads.db v4, StreamStoreFiles, HandedStreams, small fetches, phone refuses) + AccountDownloadTest

## Do this next
ACC1f: page messages per account in kestrel-shields/background.js + ShieldsBridge/VideoFlow; then compile

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/download/DownloadController.kt
     M app/src/main/kotlin/app/kestrel/browser/download/SqliteStore.kt
     M app/src/main/kotlin/app/kestrel/browser/download/StreamStoreFiles.kt
     M core/src/main/kotlin/app/kestrel/core/courier/PhoneBackend.kt
     M core/src/main/kotlin/app/kestrel/core/download/Engine.kt
     M core/src/main/kotlin/app/kestrel/core/download/Handed.kt
     M core/src/main/kotlin/app/kestrel/core/download/Model.kt
     M core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt
     M core/src/test/kotlin/app/kestrel/core/account/SiteAccountsTest.kt
     M core/src/test/kotlin/app/kestrel/core/courier/PhoneBackendTest.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/net/GeckoFetcher.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/net/HandedOver.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt
     M tools/emu/acclab.py
    ?? core/src/test/kotlin/app/kestrel/core/account/AccountDownloadTest.kt

## Last ten checkpoints
```
  cd88c3d4 ckpt 7298: ACC1c/d first version: accounts wired into tabs (BrowserActivity section ACC
  ae731270 ckpt 7297: ACC1b: core account list, pages of one tab, saved tab line (SiteAccounts, Ac
  1376a429 ckpt 7296: ACC1a: account id, tab hook (contextId only for an added account), AccountJa
  12a62e8f ckpt 7295: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  f4603ca1 ckpt 7294: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  e7daa1a0 ckpt 7293: ACC1 started: the owner's order in TASKS.md, plan in research/ACC1_SEVERAL_L
  ddb2c02b ckpt 7292: RELEASED Kestrel G alpha174 (code 275), run 52039378124, recorded in BUILDLO
  4efe12b6 ckpt 7290: random film + sound pairs as a permanent test (40 per run)
  7a5c5f8a ckpt 7289: 176 random film + sound pairs with advertising, other formats and kills thro
  32471cd0 ckpt 7288: VDL1: separate sound was lost when advertising in front of the film was left
```
