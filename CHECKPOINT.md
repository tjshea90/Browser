# CHECKPOINT 4795 — read me first, then TASKS.md

**Written:** 2026-12-02T05:38:04Z · **tests:** 1 RED: test_handoff.sh (0 green)
**Branch:** `claude/high-effort-task-c2iadv` · **builds on:** `028f0774` (this checkpoint is the commit after it)

## Just done
pre-ship: The browser always uses the Swoop keyboard now: its own small keyboard can no longer be opened (no switch, no fallback); without Swoop installed the keyboard button explains it and opens Swoop's download page

## Do this next
ship.sh gates and releases this (gecko)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M CLAUDE.md
     M KEYBOARD_PIN
     M TASKS.md
     M app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt
     M docs/KEYBOARD-LINK.md
     M geckoapp/build.gradle.kts
    D  geckoapp/src/main/assets/glide/en.klm
    D  geckoapp/src/main/assets/glide/en.klm-LICENSE.txt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M tools/sync-keyboard-core.sh

## Last ten checkpoints
```
  028f0774 ckpt 4794: gated kestrel-g-v0.3.0-alpha121 (gecko code 222) and pushed it: handoff self
  fdd43a87 ckpt 4793: pre-ship: Keyboard in the panel is now identical to Swoop 0.7.0-alpha20: res
  0558defc ckpt 4792: KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, tr
  b4398672 ckpt 3787: alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and 
  04e04c51 ckpt 3786: gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self
  3cb25610 ckpt 3783: NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before addres
  29df6bf2 ckpt 3768: wrote NAV1 (owner 5463: stop the old page at once on any navigation; find th
  0a49ba4b ckpt 3737: alpha119 RELEASED AND RECORDED (run 46520737587 green): FL1a tab flash curta
  77f608ab ckpt 3735: gated kestrel-g-v0.3.0-alpha119 (gecko code 220) and pushed it: handoff self
  beeb16b9 ckpt 3734: FL1a/b/c coded + tested (CurtainRuleTest, web-tests challenge.test.js, core 
```
