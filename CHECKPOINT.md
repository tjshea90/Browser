# CHECKPOINT 7323 — read me first, then TASKS.md

**Written:** 2026-12-29T06:51:45Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-themes-customize-t5h2w8` · **builds on:** `e3b17f3e` (this checkpoint is the commit after it)

## Just done
THM1h: both reviews' findings checked and fixed (fifth theme sideways, 44 dp in the one-row bar, blocked icon in Daylight, full address after a turn, sleeping bars not offered to a screen reader, error and find colours, download window and blocked mark over the look screen, wording); default look still byte-identical; lab waits for good starts

## Do this next
read the lab runs; then reg, cost, moved layouts

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/ui/Bars.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/BlockedChip.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/Chamfer.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/LookScreen.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/PinsRow.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/TabGrid.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/Ui.kt
     M app/src/test/kotlin/app/kestrel/browser/ui/LooksTest.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M tools/emu/thmlab.py
    ?? research/thm1/review1.md
    ?? research/thm1/review2.md

## Last ten checkpoints
```
  e3b17f3e ckpt 7322: THM1: a very low window keeps every button of a side strip; HANDOFF architec
  6fc3f568 ckpt 7321: THM1g: emulator lab suite thm (tools/emu/thmlab.py: feat-LOOK, cust, update,
  fdd54761 ckpt 7320: THM1e: BrowserActivity wired (looks at start, bars placed, system bars, keyb
  b2b80fe3 ckpt 7319: THM1f: LookScreen (picker, editor for bars, menu, Home; undo, reset), Settin
  bd4303e5 ckpt 7318: THM1e: four new looks drawn and looked at in the bench (address fits one-row
  6029f115 ckpt 7317: THM1e: Looks, Pal, shapes, BottomDock layouts, Bars placer, themes.xml; the 
  1b65d5c8 ckpt 7316: THM1d: core/look: five looks as numbers, layout model (what is where), codec
  67855a53 ckpt 7315: THM1a-c: code map, how other browsers do it, design of the 5 looks and the c
  6cba670f ckpt 7314: THM1 started: the owner's order (themes, customize screen) written into TASK
  19626d91 ckpt 7313: RELEASED kestrel-g-v0.3.0-alpha175 (code 276, run 52061326568): several acco
```
