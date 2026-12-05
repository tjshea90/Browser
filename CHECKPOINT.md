# CHECKPOINT 4874 — read me first, then TASKS.md

**Written:** 2026-12-05T03:45:17Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `637195b1` (this checkpoint is the commit after it)

## Just done
alpha135 SHIPPED: run 47473256365 green (check, test-jvm, test-js, build-gecko), Release kestrel-g-v0.3.0-alpha135 has apk + sha256 + dm, tag exists, recorded in BUILDLOG; TASKS VF2f-1 ticked, VF2f-2 waiting on the owner. NOT run on the tablet.

## Do this next
WAIT for the owner (VF2f-2): install alpha135, Settings > Video & page animation > Lighter motion ON, reload the film site, scroll with NO film started: smoother? anything broken (menus, sliders, spinners)? Optional: Record 25 s while scrolling + Send now, then fetch Kestrel-Private origin/main and run python3 -B -I tools/profile_digest.py (compare composites/s, Composite mean ms, CSS transition / SetAnimation counts with research section 9 numbers: chip 20 renders/s, 38 ms, 73 SetAnimation). If it helps: make it a per-site default for the film site (not global). If not: ask for page structure clues / add a page census (counts of video, canvas, animations, iframes). Do NOT dispatch alpha135 again.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  4d9b0105 ckpt 4873: alpha135 gates green, workflow DISPATCHED ONCE: run 47473256365 (android.yml
  823de46a ckpt 4872: gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff self
  b1696462 ckpt 4871: alpha135: gates failed once on the old PERF25 'trial off by default' guard (
  fdda5967 ckpt 4870: VF2g answered: the two Auto-tune runs (11-25 chip, 11-28 processor) settled 
  b3703ef6 ckpt 4869: VF2g written to TASKS in the owner's words (did the Auto-tune tests settle w
  e73195c5 ckpt 4868: VF2f code written, tests running (g135.log): Prefs.drawTrial default 1 for a
  0737eb18 ckpt 4867: VF2f written to TASKS in the owner's words: site lags with no film started (
  86a5f9ff ckpt 4866: alpha134 SHIPPED: run 47458561014 green (check, test-js, test-jvm, build-gec
  98aa38d5 ckpt 4865: alpha134 gates green, workflow DISPATCHED ONCE: run 47458561014 (android.yml
  3c6030bb ckpt 4864: gated kestrel-g-v0.3.0-alpha134 (gecko code 235) and pushed it: handoff self
```
