# CHECKPOINT 4877 — read me first, then TASKS.md

**Written:** 2026-12-05T06:08:31Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `016c79d8` (this checkpoint is the commit after it)

## Just done
VF2h code written (not yet tested): core DrawTrial.atStart (two in a row) replaces startFailed, Prefs.drawTrialFails, GeckoPrefs.guardTrial, BrowserActivity.endStartMarks on onStop/restartNow, ProcessRestart clears marks, SettingsView choice resets fails, DrawTrialTest + OwnerRulesTest vf2h guard, research section 11. :core:test (gfx + OwnerRulesTest) running in background, log g136a.log in the scratchpad.

## Do this next
1) read the g136a.log result (exit=0 expected); fix any red. 2) run bash ship.sh gecko gates (does :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin) after bumping geckoapp/build.gradle.kts to code 237 / 0.3.0-alpha136, bash tools/sync-ext-version.sh, ASCII note docs/handoff/ALPHA136_RELEASE_NOTE.txt. 3) dispatch workflow ONCE, verify, record-release. 4) answer the owner in plain words (Lighter motion = not proven, restart bug found and fixed, NOT run on the tablet).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  40c29840 ckpt 4876: VF2h written to TASKS in the owner's words: Lighter motion = not proven; eve
  1577a551 ckpt 4875: Handoff saved with handoff-save (.handoff/handoff.md + archive; CLAUDE.md an
  69a46cd8 ckpt 4874: alpha135 SHIPPED: run 47473256365 green (check, test-jvm, test-js, build-gec
  4d9b0105 ckpt 4873: alpha135 gates green, workflow DISPATCHED ONCE: run 47473256365 (android.yml
  823de46a ckpt 4872: gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff self
  b1696462 ckpt 4871: alpha135: gates failed once on the old PERF25 'trial off by default' guard (
  fdda5967 ckpt 4870: VF2g answered: the two Auto-tune runs (11-25 chip, 11-28 processor) settled 
  b3703ef6 ckpt 4869: VF2g written to TASKS in the owner's words (did the Auto-tune tests settle w
  e73195c5 ckpt 4868: VF2f code written, tests running (g135.log): Prefs.drawTrial default 1 for a
  0737eb18 ckpt 4867: VF2f written to TASKS in the owner's words: site lags with no film started (
```

(6 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
