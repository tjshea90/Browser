# CHECKPOINT 4866 — read me first, then TASKS.md

**Written:** 2026-12-05T01:18:54Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `28a51f30` (this checkpoint is the commit after it)

## Just done
alpha134 SHIPPED: run 47458561014 green (check, test-js, test-jvm, build-gecko), Release kestrel-g-v0.3.0-alpha134 has apk + sha256 + dm, tag exists, recorded in BUILDLOG; TASKS VF2e-1 ticked. NOT run on the tablet.

## Do this next
WAIT for the owner (VF2e): (a) Settings > Video & page animation > Play web videos inside the page OFF, press play on the film: does Kestrel's own full-screen player open? (b) Network lab > Calmer redrawing ON + the new Restart Kestrel now bar, scroll the film site, Send now. (c) their answers: lag with no film started? lag on an ordinary page? Then python3 -B -I tools/diag_digest.py (fetch Kestrel-Private origin/main first) and profile_digest.py on any new recording; if the film still lags in the page's player, VF2e-2: find what fills ASYNC_IMAGE renders (research section 9). Do NOT dispatch alpha134 again.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  98aa38d5 ckpt 4865: alpha134 gates green, workflow DISPATCHED ONCE: run 47458561014 (android.yml
  3c6030bb ckpt 4864: gated kestrel-g-v0.3.0-alpha134 (gecko code 235) and pushed it: handoff self
  939be2da ckpt 4863: VF2e-1 code written (not yet green-confirmed): core StartOnly + StartOnlyTes
  1cf5cfb2 ckpt 4862: VF2e written to TASKS in the owner's words (graphics chip faster but still l
  282b0a6e ckpt 4861: alpha133 SHIPPED: run 47452059010 green (check, test-jvm, test-js, build-gec
  1e6a3254 ckpt 4860: Section 9 (alpha132 A/B numbers) written in research/VF3_LAG_AFTER_ALPHA131.
  c4e9153c ckpt 4859: alpha133 gates green, workflow DISPATCHED ONCE via gh api (android.yml, app=
  4fd58a32 ckpt 4858: gated kestrel-g-v0.3.0-alpha133 (gecko code 234) and pushed it: handoff self
  60dfa7ca ckpt 4857: alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest
  52a8efaf ckpt 4856: VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 proces
```
