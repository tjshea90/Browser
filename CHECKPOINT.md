# CHECKPOINT 6933 — read me first, then TASKS.md

**Written:** 2026-12-13T08:00:56Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/aihub-browser-audit-review-bk4aka` · **builds on:** `3ed8dc1e` (this checkpoint is the commit after it)

## Just done
pre-ship: AI Hub audit fixes: timed SSL and HTTP bypass with warning icon, private film FLAG_SECURE, cold start latch, omnibox stale query skip, dead Settings sections hidden in WebView build, filter download deadline, popup check

## Do this next
ship.sh gates and releases this (gecko)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/build.gradle.kts
     M geckoapp/src/main/assets/kestrel-shields/manifest.json

## Last ten checkpoints
```
  0808098c ckpt 6922: AI Hub audit: F1 already fixed; F2 F3 F5 F6 F7 coded, unbuilt (no dl.google.
  72fd168b ckpt 6912: Read the 01:35 UTC alpha159 upload: DSW1e draw-guard fired at both starts (a
  81266f69 ckpt 6909: alpha159 SHIPPED and recorded: run 49005508188 green, Release https://github
  ff7cd8f3 ckpt 6907: alpha159 build DISPATCHED: run 49005508188, ref ccr-a0764b69-0eplqm sha ba77
  ba77ab29 ckpt 6906: gated kestrel-g-v0.3.0-alpha159 (gecko code 260) and pushed it: handoff self
  5ab81ca5 ckpt 6904: DSW1e coded: leavePlain also during an unfinished Auto-tune run (17:07 uploa
  b4e7fcf0 ckpt 6899: DSW1a-c coded: core SelfSwitch + browser message with put-back, LiveDiag.sav
  6e2b1c77 ckpt 6883: DSW1 written down: owner says they never chose the processor; diag evidence 
  15c5ef28 ckpt 6882: alpha158 SHIPPED and recorded: run 48995865025 green, Release https://github
  f3e4cd27 ckpt 6880: alpha158 build DISPATCHED: run 48995865025, ref ccr-a0764b69-0eplqm sha 73dd
```

(3 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
