# CHECKPOINT 7242 — read me first, then TASKS.md

**Written:** 2026-12-26T02:10:03Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-h7w3rd` · **builds on:** `a35c6d9d` (this checkpoint is the commit after it)

## Just done
LV1: the page behind Home is woken by the Back helper inside the engine's own load step (child2.sys.mjs, helper 1.0.2) and the new address is asked for first: waking it before had the engine kill its running script and refuse to keep it (Back then loaded it again in half of the tries); a half text says so itself when Back brings it (timer set in pagehide)

## Do this next
read lab lv1 (typed again, cut, back rows, speed, frames), then reg, ib2, daily, tests, second review

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
    RM geckoapp/src/main/assets/kestrel-back/child1.sys.mjs -> geckoapp/src/main/assets/kestrel-back/child2.sys.mjs
     M geckoapp/src/main/assets/kestrel-back/manifest.json
     M geckoapp/src/main/assets/kestrel-back/parent.js
     M geckoapp/src/main/assets/kestrel-back/parent1.sys.mjs
     M geckoapp/src/main/assets/kestrel-shields/content.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/InstantBack.kt
     M web-tests/backhelper.test.js
     M web-tests/leavestop.test.js

## Last ten checkpoints
```
  76121466 ckpt 7223: SND2 + CPF2 released as kestrel-g-v0.3.0-alpha172 (code 273), APK checked, r
  a00d7a7f ckpt 7221: gated kestrel-g-v0.3.0-alpha172 (code 273): stuck starts explained (faults o
  582bffce ckpt 7227: LV1 after the first review (16 findings, all checked in the code): cut pages
  c4b80854 ckpt 7220: stuck starts: in 4 of 4 runs the EMULATED ANDROID itself broke after about 1
  374ce2f5 ckpt 7219: research CPF2 sections 9 and 10: final numbers
  cdcd8785 ckpt 7218: OPEN before release: in reg (8 rounds) ONE start of the new build never show
  e29c3ef0 ckpt 7217: version alpha172 / code 273 set, HANDOFF entry for SND2 + CPF2 written
  4b6cdc5c ckpt 7223: LV1: a page cut in its text loads again on Back (content.js + web test), Sto
  530c7205 ckpt 7216: second review: ship. Its small findings corrected: the end line always comes
  467da93e ckpt 7222: lab lv1: the pages report on a port of their own (six busy picture connectio
```
