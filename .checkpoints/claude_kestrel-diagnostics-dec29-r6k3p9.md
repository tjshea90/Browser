# CHECKPOINT 7341 — read me first, then TASKS.md

**Written:** 2026-12-29T19:28:44Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-diagnostics-dec29-r6k3p9` · **builds on:** `04c82d22` (this checkpoint is the commit after it)

## Just done
LDR2: the fresh review's 8 points corrected (real location after opening, new windows never swap the opener's page, listed hosts, long addresses, Supabase/Firebase, base, private log), window.open('') handled too, guard lab widened to 24 cases

## Do this next
Read the three runs dispatched now (tests, grd, reg 4 rounds against alpha176); fix what fails; then release alpha177 (code 278)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/guard/SignIn.kt
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M core/src/test/kotlin/app/kestrel/core/guard/SignInTest.kt
     M geckoapp/src/main/assets/kestrel-shields/guard-main.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt
     M research/LDR2_DIAG_REVIEW_2026-12-29.md
     M tools/emu/grdlab.py
     M web-tests/guard.test.js

## Last ten checkpoints
```
  04c82d22 ckpt 7340: LDR2: guard lab for the real engine written (tools/emu/grdlab.py, lab_suite=
  bf3ba38b ckpt 7339: LDR2c: the sign-in fix and the late-window fix are written (core/guard/SignI
  1b956a61 ckpt 7338: LDR2: first findings written into research/LDR2 (guard stops sign-in jumps, 
  503a031e ckpt 7337: LDR2 started: the owner's request to review the newest diagnostics is writte
  8ddd6883 ckpt 7336: RELEASED kestrel-g-v0.3.0-alpha176 (code 277, run 52485051584): five themes 
  7e89cf9b ckpt 7334: release note of alpha176 saved
  855c585f ckpt 7333: gated kestrel-g-v0.3.0-alpha176 (code 277): handoff self-test 119/119, whole
  2de248ca ckpt 7332: THM1g/h done: release build starts as fast as alpha175 (66 starts), all look
  dee44d0e ckpt 7331: THM1g: the still glow is in alpha175 too (3 of 16 starts each), not from THM
  0245861d ckpt 7330: THM1g: lab parts starts and starts-speed (release builds, 66 starts of each,
```
