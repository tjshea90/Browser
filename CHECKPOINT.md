# CHECKPOINT 4876 — read me first, then TASKS.md

**Written:** 2026-12-05T06:06:38Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `1577a551` (this checkpoint is the commit after it)

## Just done
VF2h written to TASKS in the owner's words: Lighter motion = not proven; every restart goes back to the processor. FOUND the cause in the 12-05 uploads: a chip start that ended before 15 s of PAGE drawing (a short run, or the Home screen with no page picture) leaves drawTrialStart, the next start switches the chip off to the processor.

## Do this next
Fix per TASKS VF2h-2: core DrawTrial.atStart (two in a row) replacing startFailed + tests, Prefs.drawTrialFails, GeckoPrefs.guardTrial, BrowserActivity.onStop/restartNow clear BOTH marks (drawTrial and a11y) even before a first picture, SettingsView choice resets fails, OwnerRulesTest guards; then gates, ship alpha136, reply to the owner.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  1577a551 ckpt 4875: Handoff saved with handoff-save (.handoff/handoff.md + archive; CLAUDE.md an
  69a46cd8 ckpt 4874: alpha135 SHIPPED: run 47473256365 green (check, test-jvm, test-js, build-gec
  4d9b0105 ckpt 4873: alpha135 gates green, workflow DISPATCHED ONCE: run 47473256365 (android.yml
  823de46a ckpt 4872: gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff self
  b1696462 ckpt 4871: alpha135: gates failed once on the old PERF25 'trial off by default' guard (
  fdda5967 ckpt 4870: VF2g answered: the two Auto-tune runs (11-25 chip, 11-28 processor) settled 
  b3703ef6 ckpt 4869: VF2g written to TASKS in the owner's words (did the Auto-tune tests settle w
  e73195c5 ckpt 4868: VF2f code written, tests running (g135.log): Prefs.drawTrial default 1 for a
  0737eb18 ckpt 4867: VF2f written to TASKS in the owner's words: site lags with no film started (
  86a5f9ff ckpt 4866: alpha134 SHIPPED: run 47458561014 green (check, test-js, test-jvm, build-gec
```
