# CHECKPOINT 7188 — read me first, then TASKS.md

**Written:** 2026-12-25T21:44:58Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-silent-logout-q4m8zt` · **builds on:** `5ac7d35c` (this checkpoint is the commit after it)

## Just done
CPF2b: lab suite cpf2 (tools/emu/cpf2lab.py, emu-lab.yml, android.yml): a log-out answered with Clear-Site-Data storage while the page holds localStorage, IndexedDB, a service worker, a second tab

## Do this next
dispatch android.yml app=lab lab_suite=cpf2 lab_minutes=["base","flow"] on this branch, read the ==CPF2 lines of the job logs

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M .github/workflows/android.yml
     M .github/workflows/emu-lab.yml
    ?? tools/emu/cpf2lab.py

## Last ten checkpoints
```
  5ac7d35c ckpt 7187: CPF2a: tablet evidence, claude.ai's real log-out header (Clear-Site-Data sto
  78357f28 ckpt 7186: SND2 + CPF2 written down (silent notifications; claude.ai log-out freeze). N
  9b53b50d ckpt 7185: IB2 done: alpha171 (272) released and recorded (kestrel-g-v0.3.0-alpha171, r
  a50512da ckpt 7140: IB2 built and tested: alpha171 (272) is ready on claude/kestrel-instant-back
  dbeef71b ckpt 7139: SPF1 done: alpha170 released and recorded. Not tried on a device
  2260ea4e ckpt 7138: SPF1: alpha170 ready, release dispatched next
  e557b028 ckpt 7137: SPD2 done: alpha169 released and recorded (kestrel-g-v0.3.0-alpha169, run 51
  447d9483 ckpt 7134: SPD2d first release run 51038877556 published nothing: one core test (my own
  0702055d ckpt 7133: SPD2c done: lab run 51033768936 with the finished switch: repeat visit -85 %
  3b3a6074 ckpt 7132: pre-ship: SPD2, three speed ideas measured: new switch Keep scripts in memor
```
