# CHECKPOINT 7205 — read me first, then TASKS.md

**Written:** 2026-12-25T22:59:58Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-silent-logout-q4m8zt` · **builds on:** `199fbc78` (this checkpoint is the commit after it)

## Just done
CPF2c proven side by side in one build: page stops 49.9 s, 49.9 s, over 75 s (3 of 8) without the fix, 0 of 8 with it; busy second tab 11.5 s -> 0.05 s; data wiped and new writes kept

## Do this next
real page at 60 % of a core (slowab, slowtabs of run 51859619525), reg run 51859961985, ib2 run 51859964261, tests 51859621848; then the separate review

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt
     M research/CPF2_CLAUDE_LOGOUT_FREEZE_2026-12-25.md

## Last ten checkpoints
```
  199fbc78 ckpt 7204: lab suite reg: start, page load, tab switches, memory, blocking of this code
  9c31177d ckpt 7203: lab: cpf2 parts ab, abhard, slowab, slowtabs compare the engine alone with t
  3f1caff2 ckpt 7202: CPF2c written: quietwipe (claude.ai log-out answers localStorage from memory
  4cf4c50d ckpt 7201: CPF2 cause PROVEN: page and wipe wait for each other (49.9 s with private fi
  85ed7c56 ckpt 7200: HANDOFF: SND2 + CPF2 in progress, how to resume
  b61c11b3 ckpt 7199: SND2 lab: toggle the status bar's alert flag once, as a setup wizard does (A
  d7f73ca3 ckpt 7198: CPF2 lab: fix the crowd page
  3b3da415 ckpt 7197: CPF2b: part files: no deadlock in 18 tries on an idle page; part crowd: the 
  fcea4ccd ckpt 7196: SND2 lab: the bare emulator had notification effects switched off for everyb
  9fdfeabf ckpt 7195: CPF2b REPRODUCED: a wipe waits for every busy page or worker of the site and
```
