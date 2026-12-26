# CHECKPOINT 7221 — read me first, then TASKS.md

**Written:** 2026-12-26T00:25:48Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-h7w3rd` · **builds on:** `a6fe7360` (this checkpoint is the commit after it)

## Just done
LV1c-e first version (not tested on the engine yet): core HomeRule/HomeExit/AwayRule + CurtainRule.HOME, page behind Home stopped and at rest, cover over a page opened from Home, page in front finishes when only the app is switched; unit, guard and web tests

## Do this next
run lab suite tests, fix what fails, read lab run 51869694445 (frames/back/leave of alpha171), then lv1 with old,new; still open: a page cut by the NAV1 stop (typed address, no Home) comes back half empty

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/ui/CurtainRule.kt
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M core/src/test/kotlin/app/kestrel/core/ui/CurtainRuleTest.kt
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/PageFieldInput.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt
     M web-tests/background.test.js
    ?? core/src/main/kotlin/app/kestrel/core/session/AwayRule.kt
    ?? core/src/main/kotlin/app/kestrel/core/session/HomeRule.kt
    ?? core/src/test/kotlin/app/kestrel/core/session/AwayRuleTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/session/HomeRuleTest.kt

## Last ten checkpoints
```
  53d390c1 ckpt 7217: LV1a: first lab numbers of alpha171 are in (behind Home a busy page goes on 
  98338e53 ckpt 7215: tool tests ignore KESTREL_SYNC (119 passed)
  64484183 ckpt 7214: sync.sh: KESTREL_SYNC=off keeps another running session out of a branch that
  7f6e1842 ckpt 7211: LV1a: lab suite lv1 (tools/emu/lv1lab.py, emu-lab.yml, android.yml): alpha17
  0802009a ckpt 7213: the hold of the log-out answer ends after 3 s (was 20): the sign-out cookies
  a6e03531 ckpt 7212: lab cpf2 part slowon: the real page at 60 % with the fix, watched over time 
  35389641 ckpt 7209: lab cpf2: says when and why the browser process went away (seen 3 times in r
  326be527 ckpt 7207: LV1 opened: owner's four messages in TASKS, engine facts in research/LV1_LEA
  26b99a1e ckpt 7208: research CPF2 and snd2lab: claims corrected after the review
  17d312f2 ckpt 7207: lab: cpf2 parts cap (3 s or 20 s hold) and canvas, and samples over time of 
```
