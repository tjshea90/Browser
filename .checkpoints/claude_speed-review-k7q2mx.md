# CHECKPOINT 6446 — read me first, then TASKS.md

**Written:** 2026-12-11T01:18:24Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/speed-review-k7q2mx` · **builds on:** `a9503f45` (this checkpoint is the commit after it)

## Just done
SPD1c coded (HomeBackdrop mask on first visible, Wisps.cached; OwnerRulesTest.spd1c) + SPD1d coded (engine.js sampledSum + create opts, background.js stores the fingerprint and loads the saved copy with 3 warm rounds; engine.test.js SPD1d; web-tests engine+background 152/152 green here)

## Do this next
SPD1e: decide libcrashtools.so (needs proof from the GeckoView 162 AAR that nothing loads it; Google Maven blocked here, maven.mozilla.org may work); then SPD1f stored token index in FilterSetCodec (core)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/ui/Neon.kt
     M core/src/test/kotlin/app/kestrel/core/OwnerRulesTest.kt
     M geckoapp/src/main/assets/kestrel-shields/background.js
     M geckoapp/src/main/assets/kestrel-shields/engine.js
     M web-tests/engine.test.js

## Last ten checkpoints
```
  a9503f45 ckpt 6445: SPD1b coded: Engine.start + prewarmConfig moved from GeckoApp.onCreate to th
  bb019a15 ckpt 6444: SPD1: owner request written into TASKS.md; map of already-reviewed speed wor
  8715ffab ckpt 6443: AUD1g: alpha143 shipped and recorded (run 48683510376 green; Release https:/
  cb0a80a0 ckpt 6441: AUD2a: docs/EXTERNAL_AUDIT_PROMPT.md (paste-able second-opinion audit prompt
  897f1d83 ckpt 6439: gated kestrel-g-v0.3.0-alpha143 (gecko code 244) and pushed it: handoff self
  3cf62609 ckpt 6436: AUD1b/AUD1c/AUD1e research written (research/AUD1_AUDIT_2026-12-11.md, resea
  bedec60f ckpt 6429: AUD1b-1: cache/gecko_temp 561 MB = GeckoView TMPDIR; StorageTidy.pruneEngine
  c8a205de ckpt 6424: AUD1c-1 (AwayLedger: measures cpu+network while away, Diagnostics line + liv
  91dc11f2 ckpt 6421: AUD1d DONE: blocked-popup icon 36 dp / 52 dp touch, 2 s (was 28/44, 1 s); Bl
  78cd4964 ckpt 6419: AUD1a DONE (code+tests, not on tablet): KeepReadyService crash root cause = 
```
