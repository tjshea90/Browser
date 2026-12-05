# CHECKPOINT 4887 — read me first, then TASKS.md

**Written:** 2026-12-05T09:14:53Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `35a3c0ac` (this checkpoint is the commit after it)

## Just done
alpha138 SHIPPED and recorded: run 47501514546 green (check, test-js, test-jvm, build-gecko), Release kestrel-g-v0.3.0-alpha138 has apk + sha256 + dm, tag exists, recorded in BUILDLOG; TASKS VF2i-2 ticked. NOT run on the tablet.

## Do this next
WAIT for the owner (VF2i-1): six runs OFF ON OFF ON OFF ON on alpha138 (research section 12), then Send now. Then: fetch Kestrel-Private origin/main, python3 -B -I tools/diag_digest.py (look for the LIGHTER MOTION line: lk=1 pages must exist when light_motion=true), and build tools/profile_ab.py (TASKS VF2i-3) to read the profiles/<date>/*.meta.json + .json.gz, group by meta.settings.light_motion, apply the section 12 decision rule. Do NOT dispatch alpha138 again.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  5493c79f ckpt 4886: alpha138 gates green and the workflow DISPATCHED ONCE: run 47501514546 (andr
  2080889d ckpt 4885: gated kestrel-g-v0.3.0-alpha138 (gecko code 239) and pushed it: handoff self
  98733a1e ckpt 4884: alpha138 code done and committed (lk= marker end to end: pagetime.js, backgr
  60354e07 ckpt 4883: alpha137 SHIPPED and recorded: run 47491586775 green, Release kestrel-g-v0.3
  aa177279 ckpt 4881: VF2i written to TASKS in the owner's words; A/B protocol written to research
  bfbb99aa ckpt 4882: alpha137 gates green, workflow DISPATCHED ONCE: run 47491586775 (android.yml
  135fb61e ckpt 4881: gated kestrel-g-v0.3.0-alpha137 (gecko code 238) and pushed it: handoff self
  4ad1f685 ckpt 4880: pre-ship: alpha137: a new, optional picture for Kestrel's own video player, 
  e1799749 ckpt 4880: alpha136 SHIPPED: run 47488538151 green (check, test-js, test-jvm, build-gec
  836e3197 ckpt 4878: YL3-2 coded: own renderer ported (GlPicture, GlStats, EvenRelease with a cod
```
