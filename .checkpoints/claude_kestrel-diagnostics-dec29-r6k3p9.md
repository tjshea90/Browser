# CHECKPOINT 7339 — read me first, then TASKS.md

**Written:** 2026-12-29T18:52:51Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-diagnostics-dec29-r6k3p9` · **builds on:** `1b956a61` (this checkpoint is the commit after it)

## Just done
LDR2c: the sign-in fix and the late-window fix are written (core/guard/SignIn.kt, JumpGuard, PopupGuard, guard-main.js lateWindow, BrowserActivity judge functions) with JVM and web tests; nothing run yet: there is no Android SDK and no Chromium in this sandbox

## Do this next
Dispatch android.yml app=lab lab_suite=tests on this branch and read the result; then a guard lab on the real engine (new lab suite), then reglab against alpha176, a fresh review, release alpha177 (code 278)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M core/src/main/kotlin/app/kestrel/core/guard/JumpGuard.kt
     M core/src/main/kotlin/app/kestrel/core/guard/PopupGuard.kt
     M core/src/test/kotlin/app/kestrel/core/guard/JumpGuardTest.kt
     M core/src/test/kotlin/app/kestrel/core/guard/PopupGuardTest.kt
     M geckoapp/src/main/assets/kestrel-shields/guard-main.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M research/LDR2_DIAG_REVIEW_2026-12-29.md
     M web-tests/guard.test.js
    ?? core/src/main/kotlin/app/kestrel/core/guard/SignIn.kt
    ?? core/src/test/kotlin/app/kestrel/core/guard/SignInTest.kt

## Last ten checkpoints
```
  1b956a61 ckpt 7338: LDR2: first findings written into research/LDR2 (guard stops sign-in jumps, 
  503a031e ckpt 7337: LDR2 started: the owner's request to review the newest diagnostics is writte
  8ddd6883 ckpt 7336: RELEASED kestrel-g-v0.3.0-alpha176 (code 277, run 52485051584): five themes 
  7e89cf9b ckpt 7334: release note of alpha176 saved
  855c585f ckpt 7333: gated kestrel-g-v0.3.0-alpha176 (code 277): handoff self-test 119/119, whole
  2de248ca ckpt 7332: THM1g/h done: release build starts as fast as alpha175 (66 starts), all look
  dee44d0e ckpt 7331: THM1g: the still glow is in alpha175 too (3 of 16 starts each), not from THM
  0245861d ckpt 7330: THM1g: lab parts starts and starts-speed (release builds, 66 starts of each,
  456aaeb4 ckpt 7329: THM1g: cost: new looks draw no frame at rest and use a tenth of the processo
  5098b2e8 ckpt 7328: THM1i: release build over alpha175 by finger 20/21; the one failure is the l
```
