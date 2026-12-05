# CHECKPOINT 4867 — read me first, then TASKS.md

**Written:** 2026-12-05T02:47:49Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `86a5f9ff` (this checkpoint is the commit after it)

## Just done
VF2f written to TASKS in the owner's words: site lags with no film started (yes), ordinary page no lag, make the graphics chip the DEFAULT, owner does not think the film lags.

## Do this next
VF2f-1: find the labSoft default in app/.../data/Prefs.kt (conflict file with claude/keen-mendel-eq59zt: change ONE line only), check DrawGuard/GeckoPrefs paths that read the default, update tests, ship alpha135. VF2f-2: analyse page-process markers of scratchpad profiles 234050/234349 (python3 -B -I tools/profile_digest.py <file>) for what renders every frame.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  86a5f9ff ckpt 4866: alpha134 SHIPPED: run 47458561014 green (check, test-js, test-jvm, build-gec
  98aa38d5 ckpt 4865: alpha134 gates green, workflow DISPATCHED ONCE: run 47458561014 (android.yml
  3c6030bb ckpt 4864: gated kestrel-g-v0.3.0-alpha134 (gecko code 235) and pushed it: handoff self
  939be2da ckpt 4863: VF2e-1 code written (not yet green-confirmed): core StartOnly + StartOnlyTes
  1cf5cfb2 ckpt 4862: VF2e written to TASKS in the owner's words (graphics chip faster but still l
  282b0a6e ckpt 4861: alpha133 SHIPPED: run 47452059010 green (check, test-jvm, test-js, build-gec
  1e6a3254 ckpt 4860: Section 9 (alpha132 A/B numbers) written in research/VF3_LAG_AFTER_ALPHA131.
  c4e9153c ckpt 4859: alpha133 gates green, workflow DISPATCHED ONCE via gh api (android.yml, app=
  4fd58a32 ckpt 4858: gated kestrel-g-v0.3.0-alpha133 (gecko code 234) and pushed it: handoff self
  60dfa7ca ckpt 4857: alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest
```
