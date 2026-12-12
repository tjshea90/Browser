# CHECKPOINT 6717 — read me first, then TASKS.md

**Written:** 2026-12-12T00:27:07Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `cb6979b5` (this checkpoint is the commit after it)

## Just done
HWA1c+HWA1d alpha153 gates green (test_handoff 118/118 after --days fix of 3 dated digest fixtures), dispatched run 48905788174

## Do this next
wait for run 48905788174 (gh api repos/tjshea90/Browser/actions/runs/48905788174); when green: git ls-remote tag kestrel-g-v0.3.0-alpha153, release assets, then bash tools/record-release.sh kestrel-g-v0.3.0-alpha153 with the note in docs/handoff/ALPHA153_RELEASE_NOTE.txt; tick HWA1c, HWA1d-1..4, HWA1d, HWA1d-orig; never dispatch again

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  9d685051 ckpt 6714: gated kestrel-g-v0.3.0-alpha153 (gecko code 254) and pushed it: handoff self
  002bcbb3 ckpt 6707: HWA1d: two core test fixes (Catalog.isAllowed exact exception for gfx.webren
  a5df8fd7 ckpt 6674: AUD9 done: kestrel-g-v0.3.0-alpha152 and kestrel-courier-v0.1.0-alpha5 relea
  ee269b8d ckpt 6703: HWA1d code written: keep-ready page priority (BrowserActivity.holdPagePriori
  0e3fd383 ckpt 6690: HWA1d: both reports saved (research/EXTERNAL_AUDIT_HW_*_alpha151_2026-12-11.
  8415fd7b ckpt 6682: Fixed the compile error that failed the aud9 lane's alpha152 run 48897293254
  e236182e ckpt 6680: HWA1c: Advisor rule calm-redraw-on + AdvisorTest (15/15 green), Settings tex
  8d34b091 ckpt 6671: HWA1b: own audit written (research/HWA1_AUDIT_2026-12-11.md): G1 Calmer redr
  ade15907 ckpt 6665: gated kestrel-g-v0.3.0-alpha152 (code 253) and kestrel-courier-v0.1.0-alpha5
  2c0c2690 ckpt 6664: HWA1a: Muse/Gemini prompt written (docs/handoff/HWA1_AUDIT_PROMPT.md, paste-
```
