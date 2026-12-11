# CHECKPOINT 6447 — read me first, then TASKS.md

**Written:** 2026-12-11T01:21:48Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/speed-review-k7q2mx` · **builds on:** `e47d4ee5` (this checkpoint is the commit after it)

## Just done
SPD1f coded: CosmeticIndex token index built from selector bytes with hashed keys in a primitive table (LongSlots), no Strings/HashMap; TokenIndexParityTest keeps the old build as reference on the real default.kfs (not yet run)

## Do this next
Run core tests with the sidecar build: cd /tmp/corebuild && ./gradlew :core:test (settings include /home/claude/browser/core; Google Maven blocked so the repo's own gradle cannot run). Fix failures, then SPD1g research note + ship alpha144

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/filter/CosmeticIndex.kt
    ?? core/src/test/kotlin/app/kestrel/core/filter/TokenIndexParityTest.kt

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
