# CHECKPOINT 7216 — read me first, then TASKS.md

**Written:** 2026-12-26T00:32:57Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-silent-logout-q4m8zt` · **builds on:** `98338e53` (this checkpoint is the commit after it)

## Just done
second review: ship. Its small findings corrected: the end line always comes (also when no page is left), tests check the limits for real, claims in research section 9; lab names a 16 MB heap boot

## Do this next
final candidate runs: tests, ib2 matrix, cpf2 ab*4 cap*3 abhard*1 slowab*1, snd2; read reg 8 (51866087746); then release alpha172 / code 273

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/assets/kestrel-shields/quietwipe-main.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt
     M research/CPF2_CLAUDE_LOGOUT_FREEZE_2026-12-25.md
     M tools/emu/cpf2lab.py
     M web-tests/background.test.js

## Last ten checkpoints
```
  98338e53 ckpt 7215: tool tests ignore KESTREL_SYNC (119 passed)
  64484183 ckpt 7214: sync.sh: KESTREL_SYNC=off keeps another running session out of a branch that
  0802009a ckpt 7213: the hold of the log-out answer ends after 3 s (was 20): the sign-out cookies
  a6e03531 ckpt 7212: lab cpf2 part slowon: the real page at 60 % with the fix, watched over time 
  35389641 ckpt 7209: lab cpf2: says when and why the browser process went away (seen 3 times in r
  326be527 ckpt 7207: LV1 opened: owner's four messages in TASKS, engine facts in research/LV1_LEA
  26b99a1e ckpt 7208: research CPF2 and snd2lab: claims corrected after the review
  17d312f2 ckpt 7207: lab: cpf2 parts cap (3 s or 20 s hold) and canvas, and samples over time of 
  7505fade ckpt 7206: review (fresh Opus reader) is in: SND2 clean; CPF2 findings 2,3,5a,6,7,8 and
  3097b4ab ckpt 7205: CPF2c proven side by side in one build: page stops 49.9 s, 49.9 s, over 75 s
```
