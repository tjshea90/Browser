# CHECKPOINT 7195 — read me first, then TASKS.md

**Written:** 2026-12-25T22:13:44Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-silent-logout-q4m8zt` · **builds on:** `e8587b0a` (this checkpoint is the commit after it)

## Just done
CPF2b REPRODUCED: a wipe waits for every busy page or worker of the site and the log-out page stands still meanwhile (11.5 s with a tab busy for 12 s; without the header nothing). SND2 unit tests green on GitHub (run 51853645349)

## Do this next
read parts slow and files of cpf2 and the second snd2 run, then design the fix (CPF2c)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M research/CPF2_CLAUDE_LOGOUT_FREEZE_2026-12-25.md

## Last ten checkpoints
```
  e8587b0a ckpt 7194: CPF2b: part files: the page's own private files plus localStorage during the
  bba312c5 ckpt 7193: CPF2b: claude.ai's public /logout runs in the lab signed out (it keeps 5 dat
  a55851b1 ckpt 7192: SND2 lab: the upgrade works on Android 10 (9 notices shown, old channels gon
  b387e4df ckpt 7191: CPF2b: base and flow parts: 32 log-outs, none froze (a plain wipe is not the
  786e60ae ckpt 7190: SND2: sound lab (tools/emu/snd2lab.py, suite snd2: alpha171 -> this build on
  053f056f ckpt 7189: SND2 step 1: the two sounding channels (finished downloads, update ready) be
  537402c1 ckpt 7188: CPF2b: lab suite cpf2 (tools/emu/cpf2lab.py, emu-lab.yml, android.yml): a lo
  5ac7d35c ckpt 7187: CPF2a: tablet evidence, claude.ai's real log-out header (Clear-Site-Data sto
  78357f28 ckpt 7186: SND2 + CPF2 written down (silent notifications; claude.ai log-out freeze). N
  9b53b50d ckpt 7185: IB2 done: alpha171 (272) released and recorded (kestrel-g-v0.3.0-alpha171, r
```
