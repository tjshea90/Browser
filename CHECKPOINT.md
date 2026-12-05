# CHECKPOINT 4889 — read me first, then TASKS.md

**Written:** 2026-12-05T15:26:59Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `3c9e19c2` (this checkpoint is the commit after it)

## Just done
VF2j read: Lighter motion ACTED (CSS transitions 17.8 s -> 29 ms inside the page, lk marker not yet needed) but made NO measurable difference (APZ 112.2 vs 113.6 ms, composite 22.1 vs 24.0 ms, spread larger): not proven, leave OFF, candidate to delete. New tools/profile_ab.py + tools/test_profile_ab.py (in test_handoff). Side finding: 12-05 recordings are 28% faster than the 12-04 chip one but Calmer redrawing is ON and Measure scrolling OFF now (confounded). research section 13.

## Do this next
1) answer the owner in plain words (verdict, the Calmer redrawing / Measure scrolling lead, the next A/B steps). 2) VF2k accessibility: Settings info row 'Page accessibility, right now' says 1 accessibility service on; add on-screen-only service names (A11yState, never logged/sent) + a button that opens Android accessibility settings + fix the stale 'close from recent apps' text + put a11y mode in StartOnly so the restart bar shows; test, ship alpha139.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M research/VF3_LAG_AFTER_ALPHA131.md
     M tools/test_handoff.sh

## Last ten checkpoints
```
  bbfd5d12 ckpt 4888: VF2j (diagnostics for the Lighter motion experiment sent) and VF2k (keeps sh
  309a016c ckpt 4887: alpha138 SHIPPED and recorded: run 47501514546 green (check, test-js, test-j
  5493c79f ckpt 4886: alpha138 gates green and the workflow DISPATCHED ONCE: run 47501514546 (andr
  2080889d ckpt 4885: gated kestrel-g-v0.3.0-alpha138 (gecko code 239) and pushed it: handoff self
  98733a1e ckpt 4884: alpha138 code done and committed (lk= marker end to end: pagetime.js, backgr
  60354e07 ckpt 4883: alpha137 SHIPPED and recorded: run 47491586775 green, Release kestrel-g-v0.3
  aa177279 ckpt 4881: VF2i written to TASKS in the owner's words; A/B protocol written to research
  bfbb99aa ckpt 4882: alpha137 gates green, workflow DISPATCHED ONCE: run 47491586775 (android.yml
  135fb61e ckpt 4881: gated kestrel-g-v0.3.0-alpha137 (gecko code 238) and pushed it: handoff self
  4ad1f685 ckpt 4880: pre-ship: alpha137: a new, optional picture for Kestrel's own video player, 
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
