# CHECKPOINT 6945 — read me first, then TASKS.md

**Written:** 2026-12-13T15:24:17Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-d250d40d-1g02fe` · **builds on:** `ccd525c2` (this checkpoint is the commit after it)

## Just done
CPF1a+b: diagnostics read, cause written in research/CPF1_CLAUDE_PROTON_FREEZE.md (one page process 634 MB for all tabs; Shields-off claude.ai still pays the parent's blocking dispatch for 455-1501 requests)

## Do this next
CPF1c-F2 first: Prefs pageProcesses (default 2) + GeckoPrefs.labOverrides dom.ipc.processCount=2 + dom.ipc.processPrelaunch.enabled=false + Settings > Appearance choice + ProcMem sum tab processes; then CPF1c-F1 per-tab blocking listener in background.js (WebRequest.sys.mjs checks filter.tabId first)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  ee4aa047 ckpt 6943: CPF1 written into TASKS.md (owner: claude.ai stops responding at log-out, wh
  6258554f ckpt 6937: Heartbeat check: no new upload since 04:03 UTC, no new Auto-tune file; AH-re
  3643c907 ckpt 6936: AI Hub audit: alpha160 shipped, tests green
  bdddf97b ckpt 6934: gated kestrel-g-v0.3.0-alpha160 (gecko code 261) and pushed it: handoff self
  2684319c ckpt 6933: pre-ship: AI Hub audit fixes: timed SSL and HTTP bypass with warning icon, p
  0808098c ckpt 6922: AI Hub audit: F1 already fixed; F2 F3 F5 F6 F7 coded, unbuilt (no dl.google.
  72fd168b ckpt 6912: Read the 01:35 UTC alpha159 upload: DSW1e draw-guard fired at both starts (a
  81266f69 ckpt 6909: alpha159 SHIPPED and recorded: run 49005508188 green, Release https://github
  ff7cd8f3 ckpt 6907: alpha159 build DISPATCHED: run 49005508188, ref ccr-a0764b69-0eplqm sha ba77
  ba77ab29 ckpt 6906: gated kestrel-g-v0.3.0-alpha159 (gecko code 260) and pushed it: handoff self
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
