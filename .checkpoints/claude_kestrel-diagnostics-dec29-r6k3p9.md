# CHECKPOINT 7340 — read me first, then TASKS.md

**Written:** 2026-12-29T18:55:09Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-diagnostics-dec29-r6k3p9` · **builds on:** `bf3ba38b` (this checkpoint is the commit after it)

## Just done
LDR2: guard lab for the real engine written (tools/emu/grdlab.py, lab_suite=grd: 17 cases, alpha176 against this code); reg now compares with alpha176

## Do this next
Read the tests run 52590328096, then the grd run; fix what fails; then reg (4 rounds), a fresh review, release alpha177 (code 278)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M .github/workflows/android.yml
     M .github/workflows/emu-lab.yml
    ?? tools/emu/grdlab.py

## Last ten checkpoints
```
  bf3ba38b ckpt 7339: LDR2c: the sign-in fix and the late-window fix are written (core/guard/SignI
  1b956a61 ckpt 7338: LDR2: first findings written into research/LDR2 (guard stops sign-in jumps, 
  503a031e ckpt 7337: LDR2 started: the owner's request to review the newest diagnostics is writte
  8ddd6883 ckpt 7336: RELEASED kestrel-g-v0.3.0-alpha176 (code 277, run 52485051584): five themes 
  7e89cf9b ckpt 7334: release note of alpha176 saved
  855c585f ckpt 7333: gated kestrel-g-v0.3.0-alpha176 (code 277): handoff self-test 119/119, whole
  2de248ca ckpt 7332: THM1g/h done: release build starts as fast as alpha175 (66 starts), all look
  dee44d0e ckpt 7331: THM1g: the still glow is in alpha175 too (3 of 16 starts each), not from THM
  0245861d ckpt 7330: THM1g: lab parts starts and starts-speed (release builds, 66 starts of each,
  456aaeb4 ckpt 7329: THM1g: cost: new looks draw no frame at rest and use a tenth of the processo
```
