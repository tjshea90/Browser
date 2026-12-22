# CHECKPOINT 7138 — read me first, then TASKS.md

**Written:** 2026-12-22T17:32:29Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/speed-profile-kestrel` · **builds on:** `b7694771` (this checkpoint is the commit after it)

## Just done
SPF1: alpha170 (gecko code 271) is reviewed and ready: handoff self-test 119 ok, unit suites green (TikLive Actions run 51120762951, job kestrel unit tests, this code), installed by hand over the released code on Android 10 and 17 emulators without a crash

## Do this next
Release: android.yml dispatched on this branch (app=gecko, full_build=true). When it is green check that Release kestrel-g-v0.3.0-alpha170 shows the APK, then: bash tools/record-release.sh kestrel-g-v0.3.0-alpha170 "note". NEVER dispatch it twice (look at the Actions runs and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  447d9483 ckpt 7134: SPD2d first release run 51038877556 published nothing: one core test (my own
  0702055d ckpt 7133: SPD2c done: lab run 51033768936 with the finished switch: repeat visit -85 %
  3b3a6074 ckpt 7132: pre-ship: SPD2, three speed ideas measured: new switch Keep scripts in memor
  99550712 ckpt 7131: SPD2d prepared: alpha169 (code 270), HANDOFF section 7, research section 6 w
  f155f08b ckpt 7129: SPD2c review: findings 1-3, 5, 6 checked in the code and fixed (jm no longer
  6d4c7ac0 ckpt 7128: SPD2c: rule test and tool test updated for the new diagnostics numbers
  f1884cb1 ckpt 7127: SPD2c: the switch Keep scripts in memory (lab_jscache, off) written: engine 
  33b12866 ckpt 7126: SPD2b lab run 51018099684 read and written down (research/SPD2 file sections
  04b22a4c ckpt 7124: SPD2a: the three claims checked in the Firefox 162 source, our code and the 
  368719a5 ckpt 7122: LDR1 finished: kestrel-g-v0.3.0-alpha168 (code 269) released by run 50942416
```

