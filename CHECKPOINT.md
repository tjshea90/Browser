# CHECKPOINT 6444 — read me first, then TASKS.md

**Written:** 2026-12-11T01:15:16Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/speed-review-k7q2mx` · **builds on:** `8715ffab` (this checkpoint is the commit after it)

## Just done
SPD1: owner request written into TASKS.md; map of already-reviewed speed work done (SPD1a)

## Do this next
Implement SPD1b (SP5): move Engine.start + GeckoEngine.prewarmConfig out of GeckoApp.onCreate into BrowserActivity.onCreate top; UpdateJob starts Engine itself. Then SPD1c Neon.kt HomeBackdrop, SPD1d engine.js cacheLoaded checksum/warm. No Android SDK in this container (dl.google.com blocked): CI is the gate.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  8715ffab ckpt 6443: AUD1g: alpha143 shipped and recorded (run 48683510376 green; Release https:/
  cb0a80a0 ckpt 6441: AUD2a: docs/EXTERNAL_AUDIT_PROMPT.md (paste-able second-opinion audit prompt
  897f1d83 ckpt 6439: gated kestrel-g-v0.3.0-alpha143 (gecko code 244) and pushed it: handoff self
  3cf62609 ckpt 6436: AUD1b/AUD1c/AUD1e research written (research/AUD1_AUDIT_2026-12-11.md, resea
  bedec60f ckpt 6429: AUD1b-1: cache/gecko_temp 561 MB = GeckoView TMPDIR; StorageTidy.pruneEngine
  c8a205de ckpt 6424: AUD1c-1 (AwayLedger: measures cpu+network while away, Diagnostics line + liv
  91dc11f2 ckpt 6421: AUD1d DONE: blocked-popup icon 36 dp / 52 dp touch, 2 s (was 28/44, 1 s); Bl
  78cd4964 ckpt 6419: AUD1a DONE (code+tests, not on tablet): KeepReadyService crash root cause = 
  edb891ee ckpt 6413: AUD1: owner request 2026-12-11 (5 points + attached Diagnostics) written int
  76dc5461 ckpt 6412: alpha142 SHIPPED and recorded: run 48141129965 green, Release kestrel-g-v0.3
```
