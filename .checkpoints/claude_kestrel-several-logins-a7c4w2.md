# CHECKPOINT 7305 — read me first, then TASKS.md

**Written:** 2026-12-27T03:23:26Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `2c349cc7` (this checkpoint is the commit after it)

## Just done
ACC1: parts switch 38/38, clear 39/39, cost 11/11 green; another website typed in an account's tab now opens in a tab of its own (Back returns to the account's page; found by the links part); lab: answers the save question, restarts an emulator that gives apps 16 MB, measures rest cpu with and without accounts

## Do this next
read runs: acc links/ui/cost and tests

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M tools/emu/acclab.py

## Last ten checkpoints
```
  2c349cc7 ckpt 7304: ACC1h: parts update (16/16) and control green; StreamEngineKillTest no longe
  a70e041c ckpt 7303: ACC1: a new account of a site on its own port opened the wrong address (foun
  2a37feaf ckpt 7302: ACC1h: the emulator lab has all its parts (switch, control, links, clear, ui
  f549a0fb ckpt 7301: ACC1g: backup carries accounts by name and each tab's account, clear-data li
  a45d133d ckpt 7300: ACC1f: page messages say which account their tab has (background.js ac, Shie
  b733242c ckpt 7299: lab run 52044889010: the new build restores accounts right (40 of 41; open: 
  cd88c3d4 ckpt 7298: ACC1c/d first version: accounts wired into tabs (BrowserActivity section ACC
  ae731270 ckpt 7297: ACC1b: core account list, pages of one tab, saved tab line (SiteAccounts, Ac
  1376a429 ckpt 7296: ACC1a: account id, tab hook (contextId only for an added account), AccountJa
  12a62e8f ckpt 7295: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
```
