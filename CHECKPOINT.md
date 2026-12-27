# CHECKPOINT 7302 — read me first, then TASKS.md

**Written:** 2026-12-27T02:58:04Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `f549a0fb` (this checkpoint is the commit after it)

## Just done
ACC1h: the emulator lab has all its parts (switch, control, links, clear, ui, update, cost); compile error in OptimizerRunner fixed

## Do this next
read the runs of suite acc (all parts) and tests, fix what they find

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M .github/workflows/emu-lab.yml
     M geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt
     M tools/emu/acclab.py

## Last ten checkpoints
```
  f549a0fb ckpt 7301: ACC1g: backup carries accounts by name and each tab's account, clear-data li
  a45d133d ckpt 7300: ACC1f: page messages say which account their tab has (background.js ac, Shie
  b733242c ckpt 7299: lab run 52044889010: the new build restores accounts right (40 of 41; open: 
  cd88c3d4 ckpt 7298: ACC1c/d first version: accounts wired into tabs (BrowserActivity section ACC
  ae731270 ckpt 7297: ACC1b: core account list, pages of one tab, saved tab line (SiteAccounts, Ac
  1376a429 ckpt 7296: ACC1a: account id, tab hook (contextId only for an added account), AccountJa
  12a62e8f ckpt 7295: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  f4603ca1 ckpt 7294: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  e7daa1a0 ckpt 7293: ACC1 started: the owner's order in TASKS.md, plan in research/ACC1_SEVERAL_L
  ddb2c02b ckpt 7292: RELEASED Kestrel G alpha174 (code 275), run 52039378124, recorded in BUILDLO
```
