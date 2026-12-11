# CHECKPOINT 6459 — read me first, then TASKS.md

**Written:** 2026-12-11T01:34:48Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `1ed723c5` (this checkpoint is the commit after it)

## Just done
AUD3: Gemini report checked claim by claim (research/AUD3_GEMINI_VERIFICATION_2026-12-11.md); fixed F3a launchLooks (release look + lists look 20 s after front, wait while page loads, not while away), F4a cancel 5 onResume jobs in onStop, F4b UpdateJob maybeExit, F6 chip hide on tab switch/stop + detach, F7 ledger wording; OwnerRulesTest 80/80, geckoapp compiles

## Do this next
AUD3j: git fetch, read BUILDLOG.md tail + .checkpoints for claude_speed-review-k7q2mx (has SPD1g/alpha144 shipped?); then full gate (one gradle: :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin; cd web-tests && npm test if background.js/engine.js changed by SPD1), bump to the next free alpha (geckoapp/build.gradle.kts + tools/sync-ext-version.sh), docs/handoff/ALPHA14x_RELEASE_NOTE.txt (ASCII, no quotes/backslashes), bash ship.sh gecko, ONE dispatch, verify, tools/record-release.sh, answer owner with a verdict per Gemini claim + what was NOT run on the tablet

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  14a06988 ckpt 6447: AUD3: owner request written; Gemini report saved to research/EXTERNAL_AUDIT_
  461cb42b ckpt 6448: SPD1 tests: core filter + OwnerRulesTest green in sidecar (TokenIndexParityT
  a528a37f ckpt 6447: SPD1f coded: CosmeticIndex token index built from selector bytes with hashed
  e47d4ee5 ckpt 6446: SPD1c coded (HomeBackdrop mask on first visible, Wisps.cached; OwnerRulesTes
  a9503f45 ckpt 6445: SPD1b coded: Engine.start + prewarmConfig moved from GeckoApp.onCreate to th
  bb019a15 ckpt 6444: SPD1: owner request written into TASKS.md; map of already-reviewed speed wor
  8715ffab ckpt 6443: AUD1g: alpha143 shipped and recorded (run 48683510376 green; Release https:/
  cb0a80a0 ckpt 6441: AUD2a: docs/EXTERNAL_AUDIT_PROMPT.md (paste-able second-opinion audit prompt
  897f1d83 ckpt 6439: gated kestrel-g-v0.3.0-alpha143 (gecko code 244) and pushed it: handoff self
  3cf62609 ckpt 6436: AUD1b/AUD1c/AUD1e research written (research/AUD1_AUDIT_2026-12-11.md, resea
```

(8 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
