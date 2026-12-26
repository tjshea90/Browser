# CHECKPOINT 7227 — read me first, then TASKS.md

**Written:** 2026-12-26T01:24:23Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-h7w3rd` · **builds on:** `30eeaa54` (this checkpoint is the commit after it)

## Just done
LV1 after the first review (16 findings, all checked in the code): cut pages made whole by the page itself or loaded again (content.js, stoppedPages), the engine view's own wake/rest corrected (pageSurface), a refresh behind Home cannot push in, engine asked before the views, Forward only when there is one, private counts out, error screen kept; lab: soft drawing, typed x8, refresh, only pictures, other app behind Home

## Do this next
read runs: tests + lv1 [frames, leave@new, away@new, back@new..., speed]; fix; then reg, ib2, daily; second review of the delta

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/session/HomeRule.kt
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M core/src/test/kotlin/app/kestrel/core/session/HomeRuleTest.kt
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/assets/kestrel-shields/content.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/KestrelGeckoView.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt
     M tools/emu/lv1lab.py
     M web-tests/background.test.js
     M web-tests/leavestop.test.js

## Last ten checkpoints
```
  4b6cdc5c ckpt 7223: LV1: a page cut in its text loads again on Back (content.js + web test), Sto
  530c7205 ckpt 7216: second review: ship. Its small findings corrected: the end line always comes
  467da93e ckpt 7222: lab lv1: the pages report on a port of their own (six busy picture connectio
  7b3e7c8e ckpt 7221: LV1c-e first version (not tested on the engine yet): core HomeRule/HomeExit/
  53d390c1 ckpt 7217: LV1a: first lab numbers of alpha171 are in (behind Home a busy page goes on 
  98338e53 ckpt 7215: tool tests ignore KESTREL_SYNC (119 passed)
  64484183 ckpt 7214: sync.sh: KESTREL_SYNC=off keeps another running session out of a branch that
  7f6e1842 ckpt 7211: LV1a: lab suite lv1 (tools/emu/lv1lab.py, emu-lab.yml, android.yml): alpha17
  0802009a ckpt 7213: the hold of the log-out answer ends after 3 s (was 20): the sign-out cookies
  a6e03531 ckpt 7212: lab cpf2 part slowon: the real page at 60 % with the fix, watched over time 
```
