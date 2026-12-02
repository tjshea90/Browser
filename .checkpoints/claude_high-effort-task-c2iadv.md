# CHECKPOINT 4792 — read me first, then TASKS.md

**Written:** 2026-12-02T05:07:27Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/high-effort-task-c2iadv` · **builds on:** `b4398672` (this checkpoint is the commit after it)

## Just done
KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, trigram language model) incl. en.klm (37 MB, once) in the pin; MiniNav loads it; JVM suites running in the Swoop session's sandbox

## Do this next
next: read the :core:test :app:testDebugUnitTest result (Swoop session log); if green release the Browser per CLAUDE.md (ship.sh gecko, dispatch android.yml, record) unless another session is shipping; then KBR44 identical behaviour + live shared words (Swoop repo TASKS R44-3, R44-4)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M KEYBOARD_PIN
     M TASKS.md
     M app/src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt
     M core/src/main/kotlin/app/kestrel/core/input/glide/GlideDecoder.kt
     M core/src/main/kotlin/app/kestrel/core/input/glide/GlideSession.kt
     M core/src/main/kotlin/app/kestrel/core/input/glide/GlideSupport.kt
     M core/src/main/kotlin/app/kestrel/core/input/glide/Lexicon.kt
     M core/src/main/kotlin/app/kestrel/core/input/glide/Suggester.kt
     M core/src/test/kotlin/app/kestrel/core/input/editor/InputControllerFuzzTest.kt
     M core/src/test/kotlin/app/kestrel/core/input/glide/CommonWordGuardTest.kt
     M core/src/test/kotlin/app/kestrel/core/input/glide/GlideEval.kt
     M core/src/test/kotlin/app/kestrel/core/input/glide/PostCorrectionTest.kt
     M core/src/test/kotlin/app/kestrel/core/input/glide/RealSwipeEval.kt
     M tools/check-keyboard-core.sh
     M tools/sync-keyboard-core.sh
    ?? core/src/main/kotlin/app/kestrel/core/input/glide/ContextModel.kt
    ?? core/src/test/kotlin/app/kestrel/core/input/glide/ContextModelIntegrationTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/input/glide/ContextModelTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/input/glide/LookAlikeFixTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/input/glide/R42FetchTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/input/glide/R42ProbeTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/input/glide/R42RealTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/input/glide/RescueRareTest.kt
    ?? geckoapp/src/main/assets/glide/en.klm
    ?? geckoapp/src/main/assets/glide/en.klm-LICENSE.txt

## Last ten checkpoints
```
  b4398672 ckpt 3787: alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and 
  04e04c51 ckpt 3786: gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self
  3cb25610 ckpt 3783: NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before addres
  29df6bf2 ckpt 3768: wrote NAV1 (owner 5463: stop the old page at once on any navigation; find th
  0a49ba4b ckpt 3737: alpha119 RELEASED AND RECORDED (run 46520737587 green): FL1a tab flash curta
  77f608ab ckpt 3735: gated kestrel-g-v0.3.0-alpha119 (gecko code 220) and pushed it: handoff self
  beeb16b9 ckpt 3734: FL1a/b/c coded + tested (CurtainRuleTest, web-tests challenge.test.js, core 
  3eb47b62 ckpt 3728: FL1 written into TASKS.md; investigated curtain/InlinePlayer/Cloudflare scri
  71f2a218 ckpt 3698: alpha118 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha118 (gecko code 219, r
  3bf36193 ckpt 3695: alpha118 (gecko code 219) gated green by ship.sh, pushed and DISPATCHED once
```
