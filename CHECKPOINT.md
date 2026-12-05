# CHECKPOINT 4875 — read me first, then TASKS.md

**Written:** 2026-12-05T03:56:41Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `69a46cd8` (this checkpoint is the commit after it)

## Just done
Handoff saved with handoff-save (.handoff/handoff.md + archive; CLAUDE.md and AGENTS.md learnings block refreshed). alpha135 shipped and recorded; waiting on the owner's Lighter motion test (TASKS VF2f-2).

## Do this next
WAIT for the owner (VF2f-2): alpha135 Lighter motion ON, reload the film site, scroll with no film started, smoother? broken? Then fetch Kestrel-Private origin/main, python3 -B -I tools/diag_digest.py and tools/profile_digest.py on any new recording; compare with research/VF3_LAG_AFTER_ALPHA131.md sections 9 and 10. If it helps make it a per-site default; else add a page census to the recording. Do NOT dispatch alpha135 again.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M AGENTS.md
     M CLAUDE.md

## Last ten checkpoints
```
  69a46cd8 ckpt 4874: alpha135 SHIPPED: run 47473256365 green (check, test-jvm, test-js, build-gec
  4d9b0105 ckpt 4873: alpha135 gates green, workflow DISPATCHED ONCE: run 47473256365 (android.yml
  823de46a ckpt 4872: gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff self
  b1696462 ckpt 4871: alpha135: gates failed once on the old PERF25 'trial off by default' guard (
  fdda5967 ckpt 4870: VF2g answered: the two Auto-tune runs (11-25 chip, 11-28 processor) settled 
  b3703ef6 ckpt 4869: VF2g written to TASKS in the owner's words (did the Auto-tune tests settle w
  e73195c5 ckpt 4868: VF2f code written, tests running (g135.log): Prefs.drawTrial default 1 for a
  0737eb18 ckpt 4867: VF2f written to TASKS in the owner's words: site lags with no film started (
  86a5f9ff ckpt 4866: alpha134 SHIPPED: run 47458561014 green (check, test-js, test-jvm, build-gec
  98aa38d5 ckpt 4865: alpha134 gates green, workflow DISPATCHED ONCE: run 47458561014 (android.yml
```
