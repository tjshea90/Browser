# CHECKPOINT 7129 — read me first, then TASKS.md

**Written:** 2026-12-22T10:26:06Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/spd2-speed-claims-v8n4qa` · **builds on:** `6d4c7ac0` (this checkpoint is the commit after it)

## Just done
SPD2c review: findings 1-3, 5, 6 checked in the code and fixed (jm no longer counts blocked scripts; a page restored by Back from a Shields-off site is judged again; an emptying keeps the marks of Shields-off sites; ceilings tested; Settings text), 4 left on purpose

## Do this next
SPD2c: lab run spd2 again with the fixes (6 checks per cache setting), then SPD2d release alpha169

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt
     M core/src/main/kotlin/app/kestrel/core/livediag/PageTimingLine.kt
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/assets/kestrel-shields/pagetime.js
     M tools/diag_digest.py
     M tools/emu/spd2lab.py
     M tools/test_handoff.sh
     M web-tests/background.test.js
     M web-tests/pagetime.test.js

## Last ten checkpoints
```
  6d4c7ac0 ckpt 7128: SPD2c: rule test and tool test updated for the new diagnostics numbers
  f1884cb1 ckpt 7127: SPD2c: the switch Keep scripts in memory (lab_jscache, off) written: engine 
  33b12866 ckpt 7126: SPD2b lab run 51018099684 read and written down (research/SPD2 file sections
  04b22a4c ckpt 7124: SPD2a: the three claims checked in the Firefox 162 source, our code and the 
  368719a5 ckpt 7122: LDR1 finished: kestrel-g-v0.3.0-alpha168 (code 269) released by run 50942416
  d127108a ckpt 7120: release check fixed: tools/verify-apk.sh used echo LIST | grep -q under pipe
  e211f5d7 ckpt 7119: PageTimesTest: my new test shared the host name of an older one (hop.example
  612d39b1 ckpt 7118: alpha168 (code 269) bumped and pushed: handoff self-test green here, core su
  d870222e ckpt 7115: LDR1c after the separate review: 304 case of the video finder's probe, slow 
  471d7849 ckpt 7114: LDR1c: the loadUrl change taken out again (tiny gain, and a Home icon of the
```
