# CHECKPOINT 6447 — read me first, then TASKS.md

**Written:** 2026-12-11T01:27:51Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `e47d4ee5` (this checkpoint is the commit after it)

## Just done
AUD3: owner request written; Gemini report saved to research/EXTERNAL_AUDIT_gemini_2026-12-11.md; verification not started (other lane SPD1 active on branch claude/speed-review-k7q2mx and already merged: it moved prewarmConfig, HomeBackdrop, engine.js)

## Do this next
AUD3a-j: read each Gemini claim against the MERGED code (git log shows SPD1b moved prewarmConfig), write verdicts into research/AUD3_GEMINI_VERIFICATION_2026-12-11.md as you go, fix only what the code proves (F6 chip hide, F4 cancels + UpdateJob maybeExit, F10 duplicate promote, F7 child CPU maybe), do NOT touch GeckoApp/BrowserActivity.onCreate/engine.js (SPD1 lane); ship only after reading BUILDLOG.md for the next free alpha

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
    ?? research/EXTERNAL_AUDIT_gemini_2026-12-11.md

## Last ten checkpoints
```
  e47d4ee5 ckpt 6446: SPD1c coded (HomeBackdrop mask on first visible, Wisps.cached; OwnerRulesTes
  a9503f45 ckpt 6445: SPD1b coded: Engine.start + prewarmConfig moved from GeckoApp.onCreate to th
  bb019a15 ckpt 6444: SPD1: owner request written into TASKS.md; map of already-reviewed speed wor
  8715ffab ckpt 6443: AUD1g: alpha143 shipped and recorded (run 48683510376 green; Release https:/
  cb0a80a0 ckpt 6441: AUD2a: docs/EXTERNAL_AUDIT_PROMPT.md (paste-able second-opinion audit prompt
  897f1d83 ckpt 6439: gated kestrel-g-v0.3.0-alpha143 (gecko code 244) and pushed it: handoff self
  3cf62609 ckpt 6436: AUD1b/AUD1c/AUD1e research written (research/AUD1_AUDIT_2026-12-11.md, resea
  bedec60f ckpt 6429: AUD1b-1: cache/gecko_temp 561 MB = GeckoView TMPDIR; StorageTidy.pruneEngine
  c8a205de ckpt 6424: AUD1c-1 (AwayLedger: measures cpu+network while away, Diagnostics line + liv
  91dc11f2 ckpt 6421: AUD1d DONE: blocked-popup icon 36 dp / 52 dp touch, 2 s (was 28/44, 1 s); Bl
```
