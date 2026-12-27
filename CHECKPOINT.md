# CHECKPOINT 7298 — read me first, then TASKS.md

**Written:** 2026-12-27T02:32:09Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `ae731270` (this checkpoint is the commit after it)

## Just done
ACC1c/d first version: accounts wired into tabs (BrowserActivity section ACC1), AccountsSheet + AccountChip, Accounts store, AccountEngine (wipe, cookie room), backup merge; NOT compiled yet

## Do this next
read the compile result of lab run acc/proof and lab_suite=tests, fix; then ACC1e downloads

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt
     M app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/TabGrid.kt
     M app/src/main/kotlin/app/kestrel/browser/web/Tab.kt
     M core/src/main/kotlin/app/kestrel/core/account/AccountPages.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt
     M research/ACC1_SEVERAL_LOGINS_2026-12-27.md
     M tools/emu/acclab.py
    ?? app/src/main/kotlin/app/kestrel/browser/data/Accounts.kt
    ?? app/src/main/kotlin/app/kestrel/browser/ui/AccountsSheet.kt
    ?? app/src/main/res/drawable/ic_person.xml
    ?? geckoapp/src/main/kotlin/app/kestrel/browser/web/AccountEngine.kt

## Last ten checkpoints
```
  ae731270 ckpt 7297: ACC1b: core account list, pages of one tab, saved tab line (SiteAccounts, Ac
  1376a429 ckpt 7296: ACC1a: account id, tab hook (contextId only for an added account), AccountJa
  12a62e8f ckpt 7295: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  f4603ca1 ckpt 7294: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  e7daa1a0 ckpt 7293: ACC1 started: the owner's order in TASKS.md, plan in research/ACC1_SEVERAL_L
  ddb2c02b ckpt 7292: RELEASED Kestrel G alpha174 (code 275), run 52039378124, recorded in BUILDLO
  4efe12b6 ckpt 7290: random film + sound pairs as a permanent test (40 per run)
  7a5c5f8a ckpt 7289: 176 random film + sound pairs with advertising, other formats and kills thro
  32471cd0 ckpt 7288: VDL1: separate sound was lost when advertising in front of the film was left
  cb714441 ckpt 7287: gated kestrel-g-v0.3.0-alpha174 (code 275): handoff self-test 119/119, whole
```
