# CHECKPOINT 7320 — read me first, then TASKS.md

**Written:** 2026-12-29T06:00:42Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-themes-customize-t5h2w8` · **builds on:** `b2b80fe3` (this checkpoint is the commit after it)

## Just done
THM1e: BrowserActivity wired (looks at start, bars placed, system bars, keyboard and suggestions at the top, menu arranged, look screen from Settings, live apply, backup keys with their own length limit); core and app tests in the bench

## Do this next
first GitHub compile of geckoapp (lab run), whole bench suite

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt
     M app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/LookScreen.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt
     M app/src/test/kotlin/app/kestrel/browser/BackupManagerTest.kt
     M core/src/main/kotlin/app/kestrel/core/backup/BackupCodec.kt
     M core/src/main/kotlin/app/kestrel/core/look/Layout.kt
     M core/src/test/kotlin/app/kestrel/core/look/LookTest.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/GeckoApp.kt
     M research/thm1/harness/build.gradle.kts

## Last ten checkpoints
```
  b2b80fe3 ckpt 7319: THM1f: LookScreen (picker, editor for bars, menu, Home; undo, reset), Settin
  bd4303e5 ckpt 7318: THM1e: four new looks drawn and looked at in the bench (address fits one-row
  6029f115 ckpt 7317: THM1e: Looks, Pal, shapes, BottomDock layouts, Bars placer, themes.xml; the 
  1b65d5c8 ckpt 7316: THM1d: core/look: five looks as numbers, layout model (what is where), codec
  67855a53 ckpt 7315: THM1a-c: code map, how other browsers do it, design of the 5 looks and the c
  6cba670f ckpt 7314: THM1 started: the owner's order (themes, customize screen) written into TASK
  19626d91 ckpt 7313: RELEASED kestrel-g-v0.3.0-alpha175 (code 276, run 52061326568): several acco
  4082a3bc ckpt 7311: acc part release 7/7 on the shrunken release build (run 52060313947); releas
  14dc22d0 ckpt 7310: ACC1h lab: part release = the shrunken release build, unpatched, by finger o
  36a28c95 ckpt 7309: gated kestrel-g-v0.3.0-alpha175 (code 276): handoff self-test 119/119, whole
```
