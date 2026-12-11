# CHECKPOINT 6429 — read me first, then TASKS.md

**Written:** 2026-12-11T00:25:05Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `35bfda52` (this checkpoint is the commit after it)

## Just done
AUD1b-1: cache/gecko_temp 561 MB = GeckoView TMPDIR; StorageTidy.pruneEngineTemp at every cold engine start (tested 15/15). AUD1f-2: Diagnostics line for self-updating (AutoUpdate.line, tests 7/7)

## Do this next
AUD1b/AUD1e: WRITE research/AUD1_AUDIT_2026-12-11.md (crash AUD1a cause; sleep table AUD1c; gecko_temp; healthy list; diag numbers: start 775 ms, engine ready 971 ms, tab switch 193 ms, loads CPU-bound 60-96 pct, 10/13 kills while away) + research/AUD1_SPEED_RESEARCH.md (read BROWSER_TECHNIQUES.md LOW_END_PLAYBOOK.md first, map new finds HAVE/SKIP/DO); then full gate (./gradlew :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin, bash tools/test_handoff.sh), bump alpha143/code 244, ship per standing rule (AUD1g)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  c8a205de ckpt 6424: AUD1c-1 (AwayLedger: measures cpu+network while away, Diagnostics line + liv
  91dc11f2 ckpt 6421: AUD1d DONE: blocked-popup icon 36 dp / 52 dp touch, 2 s (was 28/44, 1 s); Bl
  78cd4964 ckpt 6419: AUD1a DONE (code+tests, not on tablet): KeepReadyService crash root cause = 
  edb891ee ckpt 6413: AUD1: owner request 2026-12-11 (5 points + attached Diagnostics) written int
  76dc5461 ckpt 6412: alpha142 SHIPPED and recorded: run 48141129965 green, Release kestrel-g-v0.3
  9201318a ckpt 6410: alpha142 (gecko code 243, Firefox engine 162.0.20261204170453 + webcompat 16
  bebf6c88 ckpt 6409: gated kestrel-g-v0.3.0-alpha142 (gecko code 243) and pushed it: handoff self
  bfe53cc1 ckpt 6407: pre-ship: alpha142: Kestrel G now runs Firefox engine 162 (it was 161), with
  43899179 ckpt 6403: FF2 written into TASKS.md (owner 981d: Firefox engine 162, optimize for hard
  f0425a69 ckpt 6402: DY2 done: the keen-mendel 'conflict' was a shallow-clone false alarm (branch
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
