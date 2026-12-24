# CHECKPOINT 7140 — read me first, then TASKS.md

**Written:** 2026-12-24T09:48:58Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-instant-back-7dyg9a` · **builds on:** `4b2b4f9f` (this checkpoint is the commit after it)

## Just done
IB2 built and tested: alpha171 (272) is ready on claude/kestrel-instant-back-7dyg9a. Lab suite ib2 on the release code: 64 of 70 pages live (the other 6 on purpose), no cost in start, taps or Back; web tests 832 pass; review 1 to 3 done

## Do this next
Read the three daily lab runs (51558919658, 51558923511 on this branch, 51558927728 on alpha170 to compare); if the two new ones show nothing that alpha170 does not, release: one dispatch of android.yml app=gecko full_build=true with an ASCII note, check the Release and its APK, tools/record-release.sh kestrel-g-v0.3.0-alpha171, tick IB2 in TASKS.md

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M research/IB2_INSTANT_BACK_TWO_PAGES_2026-12-24.md

## Last ten checkpoints
```
  dbeef71b ckpt 7139: SPF1 done: alpha170 released and recorded. Not tried on a device
  2260ea4e ckpt 7138: SPF1: alpha170 ready, release dispatched next
  e557b028 ckpt 7137: SPD2 done: alpha169 released and recorded (kestrel-g-v0.3.0-alpha169, run 51
  447d9483 ckpt 7134: SPD2d first release run 51038877556 published nothing: one core test (my own
  0702055d ckpt 7133: SPD2c done: lab run 51033768936 with the finished switch: repeat visit -85 %
  3b3a6074 ckpt 7132: pre-ship: SPD2, three speed ideas measured: new switch Keep scripts in memor
  99550712 ckpt 7131: SPD2d prepared: alpha169 (code 270), HANDOFF section 7, research section 6 w
  f155f08b ckpt 7129: SPD2c review: findings 1-3, 5, 6 checked in the code and fixed (jm no longer
  6d4c7ac0 ckpt 7128: SPD2c: rule test and tool test updated for the new diagnostics numbers
  f1884cb1 ckpt 7127: SPD2c: the switch Keep scripts in memory (lab_jscache, off) written: engine 
```
