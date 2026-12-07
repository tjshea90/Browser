# CHECKPOINT 6402 — read me first, then TASKS.md

**Written:** 2026-12-07T21:02:24Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-3dc8664e-kf9zi5` · **builds on:** `a74543915` (this checkpoint is the commit after it)

## Just done
DY2 done: the keen-mendel 'conflict' was a shallow-clone false alarm (branch already merged); tools/sync.sh now deepens a shallow clone or skips unsure branches; self-test 118/118 with a shallow check red on the old script; CLAUDE.md/AGENTS.md stale line fixed

## Do this next
WAIT for the owner (tablet): install alpha141, download a Gemini image in Kestrel G, Settings > Live diagnostics > Send now; then python3 -B -I tools/diag_digest.py DOWNLOADS section + tabs state-mismatch detail line (index/tabAddressAt/sameSite) before touching BrowserActivity.stateFromDisk. No merge work is open any more.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M AGENTS.md
     M CLAUDE.md
     M TASKS.md

## Last ten checkpoints
```
  86b7d9172 ckpt 4907: alpha141 SHIPPED and recorded: run 47909523330 green, Release kestrel-g-v0.
  531b57ca0 ckpt 4906: alpha141 workflow DISPATCHED ONCE after the owner allowed it: run 479095233
  f686955cb ckpt 4905: alpha141 gated and pushed (code 242, 2994 tests green) but NOT released: th
  3ffdc2f94 ckpt 4904: gated kestrel-g-v0.3.0-alpha141 (gecko code 242) and pushed it: handoff sel
  2dc024880 ckpt 4903: DY1c done, research/DY1_GEMINI_DOWNLOADS.md written (Gemini blob status 0 r
  b3dd8bb44 ckpt 4902: DY1a+DY1b done: HandedResponse status 0 -> 200 (blob: has no http status), 
  97f30f584 ckpt 4901: DY1 written into TASKS.md (owner: Gemini image downloads fail + improve fro
  7381628a1 ckpt 4900: alpha140 SHIPPED and recorded (run 47694269928 green, Release kestrel-g-v0.
  ea61d3312 ckpt 4899: alpha140 gates green, pushed, and the workflow DISPATCHED ONCE: run 4769426
  99a1bf5a8 ckpt 4898: gated kestrel-g-v0.3.0-alpha140 (gecko code 241) and pushed it: handoff sel
```

(3 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
