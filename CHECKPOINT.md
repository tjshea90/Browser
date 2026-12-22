# CHECKPOINT 7127 — read me first, then TASKS.md

**Written:** 2026-12-22T09:50:01Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/spd2-speed-claims-v8n4qa` · **builds on:** `33b12866` (this checkpoint is the commit after it)

## Just done
SPD2c: the switch Keep scripts in memory (lab_jscache, off) written: engine preference at start, 8th field of the page answer, background.js empties the engine's script memory when a site is judged again or the lists change, jm= in the page timing line, digest, 12 web tests

## Do this next
SPD2c: read the lab run (suite spd2 with the real switch), then core tests, then the separate review

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt
     M app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt
     M core/src/main/kotlin/app/kestrel/core/livediag/PageTimingLine.kt
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M core/src/test/kotlin/app/kestrel/core/livediag/LoadAnalysisTest.kt
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/assets/kestrel-shields/pagetime.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt
     M tools/diag_digest.py
     M tools/emu/spd2lab.py
     M web-tests/background.test.js
     M web-tests/pagetime.test.js

## Last ten checkpoints
```
  33b12866 ckpt 7126: SPD2b lab run 51018099684 read and written down (research/SPD2 file sections
  04b22a4c ckpt 7124: SPD2a: the three claims checked in the Firefox 162 source, our code and the 
  368719a5 ckpt 7122: LDR1 finished: kestrel-g-v0.3.0-alpha168 (code 269) released by run 50942416
  d127108a ckpt 7120: release check fixed: tools/verify-apk.sh used echo LIST | grep -q under pipe
  e211f5d7 ckpt 7119: PageTimesTest: my new test shared the host name of an older one (hop.example
  612d39b1 ckpt 7118: alpha168 (code 269) bumped and pushed: handoff self-test green here, core su
  d870222e ckpt 7115: LDR1c after the separate review: 304 case of the video finder's probe, slow 
  471d7849 ckpt 7114: LDR1c: the loadUrl change taken out again (tiny gain, and a Home icon of the
  e4435b06 ckpt 7113: LDR1c part 2: loadUrl drops the old saved list of a sleeping tab first; Ldr1
  ecb83145 ckpt 7111: LDR1c part 1 coded: paused Auto-tune run gives the settings back once (Machi
```
