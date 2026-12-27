# CHECKPOINT 7309 — read me first, then TASKS.md

**Written:** 2026-12-27T04:54:01Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `bee3f060` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha175 (code 276): handoff self-test 119/119, whole test set green on GitHub (run 52055273091), lab acc all parts green, reg same speed and memory as alpha174. Release build being dispatched now

## Do this next
wait for the android.yml run with app=gecko; when green: bash tools/record-release.sh kestrel-g-v0.3.0-alpha175, tick ACC1j, HANDOFF, tell the owner. NEVER dispatch alpha175 twice

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M geckoapp/build.gradle.kts
     M geckoapp/src/main/assets/kestrel-shields/manifest.json
     M research/ACC1_SEVERAL_LOGINS_2026-12-27.md

## Last ten checkpoints
```
  bee3f060 ckpt 7308: ACC1h lab: links 33/33, clear 39/39, update 16/16, switch 38/38, ui 13/13, c
  24a8c304 ckpt 7307: ACC1h lab: pictures of the screens also as text in the log; proof part lists
  e9e319a7 ckpt 7306: ACC1i: two fresh reviews, 12 points checked in the code and all fixed (claud
  0f722758 ckpt 7305: ACC1: parts switch 38/38, clear 39/39, cost 11/11 green; another website typ
  2c349cc7 ckpt 7304: ACC1h: parts update (16/16) and control green; StreamEngineKillTest no longe
  a70e041c ckpt 7303: ACC1: a new account of a site on its own port opened the wrong address (foun
  2a37feaf ckpt 7302: ACC1h: the emulator lab has all its parts (switch, control, links, clear, ui
  f549a0fb ckpt 7301: ACC1g: backup carries accounts by name and each tab's account, clear-data li
  a45d133d ckpt 7300: ACC1f: page messages say which account their tab has (background.js ac, Shie
  b733242c ckpt 7299: lab run 52044889010: the new build restores accounts right (40 of 41; open: 
```
