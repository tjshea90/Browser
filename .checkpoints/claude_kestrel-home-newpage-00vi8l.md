# CHECKPOINT 7252 — read me first, then TASKS.md

**Written:** 2026-12-26T09:17:21Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-00vi8l` · **builds on:** `2c776599` (this checkpoint is the commit after it)

## Just done
LV1: a page with a missing style or script is loaded again on Back also when the engine says 'loaded to its end' before the page itself has spoken (GeckoTab.wholeKey; found by the lab, 1 of 3); lab: a real font file, six tries with a missing script

## Do this next
read the new rows (a script missing 1 to 6, web font), tests; then ib2 matrix + daily on this commit; clean = release alpha173 / code 274

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt
     M research/LV1_LEAVE_STOPS_2026-12-25.md
     M tools/emu/lv1lab.py

## Last ten checkpoints
```
  2c776599 ckpt 7251: LV1: a web font that a stop cut counts as missing (lab: it stayed in error f
  c90ee037 ckpt 7250: LV1 third review: pictures with srcset, photos over placeholders and a scrip
  eeae7677 ckpt 7249: LV1: Kestrel closed completely stops every page at once (stopAllLoads), it u
  b08bad49 ckpt 7248: LV1: pictures that a stop leaves stuck are all found again (cut with a size,
  c12fdf5e ckpt 7247: LV1 after the second separate review: the old page is no longer woken before
  a30a3286 ckpt 7246: lab lv1: tells the 16 MB memory fault of the emulated Android (it starts And
  3747d3b0 ckpt 7245: LV1 taken over from the cut-off session (branch h7w3rd, tip 7b0397c6, all it
  7b0397c6 ckpt 7244: LV1: the page behind Home rests until the next page has answered (parent2/ch
  8c102dbf ckpt 7243: LV1: with the new order Back is live in 8 of 8 tries with typed text and in 
  a8b2d806 ckpt 7242: LV1: the page behind Home is woken by the Back helper inside the engine's ow
```
