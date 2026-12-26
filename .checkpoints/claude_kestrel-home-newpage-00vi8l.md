# CHECKPOINT 7247 — read me first, then TASKS.md

**Written:** 2026-12-26T07:37:17Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-00vi8l` · **builds on:** `a30a3286` (this checkpoint is the commit after it)

## Just done
LV1 after the second separate review: the old page is no longer woken before the engine has put it away (parent2 waits for DidChangeBrowserRemoteness), Home pressed again while missing pictures come no longer leaves holes, the keep-ready rank is left alone; tests, lab rows, research sections 5 and 6, HANDOFF; all 52 page test files green here

## Do this next
full set on this commit: tests, lv1 (all parts), ib2, reg, daily; read them; clean = release alpha173 / code 274

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M HANDOFF.md
     M core/src/main/kotlin/app/kestrel/core/session/HomeRule.kt
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M geckoapp/src/main/assets/kestrel-back/child2.sys.mjs
     M geckoapp/src/main/assets/kestrel-back/parent2.sys.mjs
     M geckoapp/src/main/assets/kestrel-shields/content.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M research/LV1_LEAVE_STOPS_2026-12-25.md
     M tools/emu/lv1lab.py
     M web-tests/backhelper.test.js
     M web-tests/leavestop.test.js

## Last ten checkpoints
```
  a30a3286 ckpt 7246: lab lv1: tells the 16 MB memory fault of the emulated Android (it starts And
  3747d3b0 ckpt 7245: LV1 taken over from the cut-off session (branch h7w3rd, tip 7b0397c6, all it
  7b0397c6 ckpt 7244: LV1: the page behind Home rests until the next page has answered (parent2/ch
  8c102dbf ckpt 7243: LV1: with the new order Back is live in 8 of 8 tries with typed text and in 
  a8b2d806 ckpt 7242: LV1: the page behind Home is woken by the Back helper inside the engine's ow
  76121466 ckpt 7223: SND2 + CPF2 released as kestrel-g-v0.3.0-alpha172 (code 273), APK checked, r
  a00d7a7f ckpt 7221: gated kestrel-g-v0.3.0-alpha172 (code 273): stuck starts explained (faults o
  582bffce ckpt 7227: LV1 after the first review (16 findings, all checked in the code): cut pages
  c4b80854 ckpt 7220: stuck starts: in 4 of 4 runs the EMULATED ANDROID itself broke after about 1
  374ce2f5 ckpt 7219: research CPF2 sections 9 and 10: final numbers
```
