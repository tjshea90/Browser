# CHECKPOINT 7244 — read me first, then TASKS.md

**Written:** 2026-12-26T06:32:05Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-h7w3rd` · **builds on:** `8c102dbf` (this checkpoint is the commit after it)

## Just done
LV1: the page behind Home rests until the next page has answered (parent2/child2), the page asks the app before it fills its pictures, review findings 2, 6, 7, 11 fixed, new lab rows

## Do this next
run tests + lv1 lab (back rows, leave, frames, speed), ib2, reg, daily; then a short second review of this part; release as the next free version (alpha173 / 274)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/session/HomeRule.kt
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M core/src/test/kotlin/app/kestrel/core/session/HomeRuleTest.kt
     M geckoapp/src/main/assets/kestrel-back/child2.sys.mjs
     M geckoapp/src/main/assets/kestrel-back/parent.js
    RM geckoapp/src/main/assets/kestrel-back/parent1.sys.mjs -> geckoapp/src/main/assets/kestrel-back/parent2.sys.mjs
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/assets/kestrel-shields/content.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt
     M tools/emu/lv1lab.py
     M web-tests/background.test.js
     M web-tests/backhelper.test.js
     M web-tests/leavestop.test.js

## Last ten checkpoints
```
  8c102dbf ckpt 7243: LV1: with the new order Back is live in 8 of 8 tries with typed text and in 
  a8b2d806 ckpt 7242: LV1: the page behind Home is woken by the Back helper inside the engine's ow
  76121466 ckpt 7223: SND2 + CPF2 released as kestrel-g-v0.3.0-alpha172 (code 273), APK checked, r
  a00d7a7f ckpt 7221: gated kestrel-g-v0.3.0-alpha172 (code 273): stuck starts explained (faults o
  582bffce ckpt 7227: LV1 after the first review (16 findings, all checked in the code): cut pages
  c4b80854 ckpt 7220: stuck starts: in 4 of 4 runs the EMULATED ANDROID itself broke after about 1
  374ce2f5 ckpt 7219: research CPF2 sections 9 and 10: final numbers
  cdcd8785 ckpt 7218: OPEN before release: in reg (8 rounds) ONE start of the new build never show
  e29c3ef0 ckpt 7217: version alpha172 / code 273 set, HANDOFF entry for SND2 + CPF2 written
  4b6cdc5c ckpt 7223: LV1: a page cut in its text loads again on Back (content.js + web test), Sto
```
