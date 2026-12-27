# CHECKPOINT 7303 — read me first, then TASKS.md

**Written:** 2026-12-27T03:06:01Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `2a37feaf` (this checkpoint is the commit after it)

## Just done
ACC1: a new account of a site on its own port opened the wrong address (found by the control run; fixed, UrlParts.startPage + test); the name dialog's button works from the first moment; proof part green 41/41

## Do this next
read the runs of suite acc (all other parts) and tests

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/ui/AccountsSheet.kt
     M core/src/main/kotlin/app/kestrel/core/url/UrlParts.kt
     M core/src/test/kotlin/app/kestrel/core/url/UrlPartsTest.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt

## Last ten checkpoints
```
  2a37feaf ckpt 7302: ACC1h: the emulator lab has all its parts (switch, control, links, clear, ui
  f549a0fb ckpt 7301: ACC1g: backup carries accounts by name and each tab's account, clear-data li
  a45d133d ckpt 7300: ACC1f: page messages say which account their tab has (background.js ac, Shie
  b733242c ckpt 7299: lab run 52044889010: the new build restores accounts right (40 of 41; open: 
  cd88c3d4 ckpt 7298: ACC1c/d first version: accounts wired into tabs (BrowserActivity section ACC
  ae731270 ckpt 7297: ACC1b: core account list, pages of one tab, saved tab line (SiteAccounts, Ac
  1376a429 ckpt 7296: ACC1a: account id, tab hook (contextId only for an added account), AccountJa
  12a62e8f ckpt 7295: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  f4603ca1 ckpt 7294: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  e7daa1a0 ckpt 7293: ACC1 started: the owner's order in TASKS.md, plan in research/ACC1_SEVERAL_L
```
