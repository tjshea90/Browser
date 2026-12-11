# CHECKPOINT 6448 — read me first, then TASKS.md

**Written:** 2026-12-11T01:26:10Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/speed-review-k7q2mx` · **builds on:** `a528a37f` (this checkpoint is the commit after it)

## Just done
SPD1 tests: core filter + OwnerRulesTest green in sidecar (TokenIndexParityTest identical on real lists, 32.6 ms -> 5.4 ms desktop); TASKS SPD1b/c/d/f ticked, SPD1e not done; research/SPD1_SPEED_2026-12-11.md; gecko bumped to 0.3.0-alpha144 (245), ext 1.0.245

## Do this next
Wait for full core suite (/tmp/coretest-full.log), then push and dispatch android.yml app=gecko full_build=true on claude/speed-review-k7q2mx; ship.sh local gradle gate cannot run here (no Android SDK), CI gates it; then record-release.sh

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M geckoapp/build.gradle.kts
     M geckoapp/src/main/assets/kestrel-shields/manifest.json
    ?? research/SPD1_SPEED_2026-12-11.md

## Last ten checkpoints
```
  a528a37f ckpt 6447: SPD1f coded: CosmeticIndex token index built from selector bytes with hashed
  e47d4ee5 ckpt 6446: SPD1c coded (HomeBackdrop mask on first visible, Wisps.cached; OwnerRulesTes
  a9503f45 ckpt 6445: SPD1b coded: Engine.start + prewarmConfig moved from GeckoApp.onCreate to th
  bb019a15 ckpt 6444: SPD1: owner request written into TASKS.md; map of already-reviewed speed wor
  8715ffab ckpt 6443: AUD1g: alpha143 shipped and recorded (run 48683510376 green; Release https:/
  cb0a80a0 ckpt 6441: AUD2a: docs/EXTERNAL_AUDIT_PROMPT.md (paste-able second-opinion audit prompt
  897f1d83 ckpt 6439: gated kestrel-g-v0.3.0-alpha143 (gecko code 244) and pushed it: handoff self
  3cf62609 ckpt 6436: AUD1b/AUD1c/AUD1e research written (research/AUD1_AUDIT_2026-12-11.md, resea
  bedec60f ckpt 6429: AUD1b-1: cache/gecko_temp 561 MB = GeckoView TMPDIR; StorageTidy.pruneEngine
  c8a205de ckpt 6424: AUD1c-1 (AwayLedger: measures cpu+network while away, Diagnostics line + liv
```
