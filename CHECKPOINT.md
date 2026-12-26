# CHECKPOINT 7249 — read me first, then TASKS.md

**Written:** 2026-12-26T08:10:26Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-00vi8l` · **builds on:** `b08bad49` (this checkpoint is the commit after it)

## Just done
LV1: Kestrel closed completely stops every page at once (stopAllLoads), it used to load on for 1 to 5 seconds; lab: pictures counted by their load event (document, not window), swipe rows x4

## Do this next
tests + lv1 (cut rows, over placeholders, away swiped rows both builds) + reg + daily + ib2 matrix on this commit; clean = release alpha173 / code 274

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M research/LV1_LEAVE_STOPS_2026-12-25.md
     M tools/emu/lv1lab.py

## Last ten checkpoints
```
  b08bad49 ckpt 7248: LV1: pictures that a stop leaves stuck are all found again (cut with a size,
  c12fdf5e ckpt 7247: LV1 after the second separate review: the old page is no longer woken before
  a30a3286 ckpt 7246: lab lv1: tells the 16 MB memory fault of the emulated Android (it starts And
  3747d3b0 ckpt 7245: LV1 taken over from the cut-off session (branch h7w3rd, tip 7b0397c6, all it
  7b0397c6 ckpt 7244: LV1: the page behind Home rests until the next page has answered (parent2/ch
  8c102dbf ckpt 7243: LV1: with the new order Back is live in 8 of 8 tries with typed text and in 
  a8b2d806 ckpt 7242: LV1: the page behind Home is woken by the Back helper inside the engine's ow
  76121466 ckpt 7223: SND2 + CPF2 released as kestrel-g-v0.3.0-alpha172 (code 273), APK checked, r
  a00d7a7f ckpt 7221: gated kestrel-g-v0.3.0-alpha172 (code 273): stuck starts explained (faults o
  582bffce ckpt 7227: LV1 after the first review (16 findings, all checked in the code): cut pages
```
