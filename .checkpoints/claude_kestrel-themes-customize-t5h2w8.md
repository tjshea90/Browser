# CHECKPOINT 7317 — read me first, then TASKS.md

**Written:** 2026-12-29T05:45:00Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-themes-customize-t5h2w8` · **builds on:** `1b65d5c8` (this checkpoint is the commit after it)

## Just done
THM1e: Looks, Pal, shapes, BottomDock layouts, Bars placer, themes.xml; the default look gives byte-identical pictures and view trees to alpha175 on 35 screens (research/thm1/harness/ShotsTest.kt)

## Do this next
draw the four new looks in the bench, fix what looks wrong; then LookScreen (picker + editor), BrowserActivity wiring

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/AccountsSheet.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/Chamfer.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/ClearDataPanel.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/DownloadButton.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/HomeView.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/Neon.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/Panels.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/Sheet.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/TabGrid.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/Ui.kt
     M app/src/main/res/values/themes.xml
    ?? app/src/main/kotlin/app/kestrel/browser/ui/Bars.kt
    ?? app/src/main/kotlin/app/kestrel/browser/ui/Looks.kt

## Last ten checkpoints
```
  1b65d5c8 ckpt 7316: THM1d: core/look: five looks as numbers, layout model (what is where), codec
  67855a53 ckpt 7315: THM1a-c: code map, how other browsers do it, design of the 5 looks and the c
  6cba670f ckpt 7314: THM1 started: the owner's order (themes, customize screen) written into TASK
  19626d91 ckpt 7313: RELEASED kestrel-g-v0.3.0-alpha175 (code 276, run 52061326568): several acco
  4082a3bc ckpt 7311: acc part release 7/7 on the shrunken release build (run 52060313947); releas
  14dc22d0 ckpt 7310: ACC1h lab: part release = the shrunken release build, unpatched, by finger o
  36a28c95 ckpt 7309: gated kestrel-g-v0.3.0-alpha175 (code 276): handoff self-test 119/119, whole
  bee3f060 ckpt 7308: ACC1h lab: links 33/33, clear 39/39, update 16/16, switch 38/38, ui 13/13, c
  24a8c304 ckpt 7307: ACC1h lab: pictures of the screens also as text in the log; proof part lists
  e9e319a7 ckpt 7306: ACC1i: two fresh reviews, 12 points checked in the code and all fixed (claud
```
