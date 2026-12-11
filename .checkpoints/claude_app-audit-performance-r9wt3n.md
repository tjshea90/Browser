# CHECKPOINT 6421 — read me first, then TASKS.md

**Written:** 2026-12-11T00:13:48Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `e1ce7615` (this checkpoint is the commit after it)

## Just done
AUD1d DONE: blocked-popup icon 36 dp / 52 dp touch, 2 s (was 28/44, 1 s); BlockedChipTest 6/6 green

## Do this next
AUD1c sleep audit: list everything that runs while the app is away (BrowserActivity onStop/onPause, Health watchdog, CpuMeter, ProcMem, NetworkMonitor, ScrollBoost, Neon, FilterUpdater alarms, UpdateManager, LiveDiag sender, JobScheduler jobs, receivers) -> research/AUD1_AUDIT_2026-12-11.md; then AUD1f auto-update at launch; then AUD1e speed research

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M research/MINI_NAV.md

## Last ten checkpoints
```
  78cd4964 ckpt 6419: AUD1a DONE (code+tests, not on tablet): KeepReadyService crash root cause = 
  edb891ee ckpt 6413: AUD1: owner request 2026-12-11 (5 points + attached Diagnostics) written int
  76dc5461 ckpt 6412: alpha142 SHIPPED and recorded: run 48141129965 green, Release kestrel-g-v0.3
  9201318a ckpt 6410: alpha142 (gecko code 243, Firefox engine 162.0.20261204170453 + webcompat 16
  bebf6c88 ckpt 6409: gated kestrel-g-v0.3.0-alpha142 (gecko code 243) and pushed it: handoff self
  bfe53cc1 ckpt 6407: pre-ship: alpha142: Kestrel G now runs Firefox engine 162 (it was 161), with
  43899179 ckpt 6403: FF2 written into TASKS.md (owner 981d: Firefox engine 162, optimize for hard
  f0425a69 ckpt 6402: DY2 done: the keen-mendel 'conflict' was a shallow-clone false alarm (branch
  86b7d917 ckpt 4907: alpha141 SHIPPED and recorded: run 47909523330 green, Release kestrel-g-v0.3
  531b57ca ckpt 4906: alpha141 workflow DISPATCHED ONCE after the owner allowed it: run 4790952333
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
