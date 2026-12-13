# CHECKPOINT 6972 — read me first, then TASKS.md

**Written:** 2026-12-13T15:50:30Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-d250d40d-1g02fe` · **builds on:** `ed2c6b3a` (this checkpoint is the commit after it)

## Just done
CPF1 F1 + F2 done and green (web 783/783 + background 160/160, gradle core+app tests + gecko compile EXIT 0); offRefresh + provisional guard added; alpha161 bumped

## Do this next
ship alpha161: bash ship.sh gecko with the CPF1 note, ONE dispatch android.yml app=gecko full_build=true ref ccr-d250d40d-1g02fe, wait, verify tag kestrel-g-v0.3.0-alpha161 + assets, record-release, answer owner; delete heartbeat trig_01EN7u9Rh59NskqC7UZKYizA after

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  9dea2e6d ckpt 6968: CPF1 F1 written + 5 web tests (background.test.js 159/159), CI type-list che
  dba2c30d ckpt 6964: CPF1 F2 (two page processes) compiled + OwnerRulesTest + PageProcsTest green
  cc047515 ckpt 6945: CPF1a+b: diagnostics read, cause written in research/CPF1_CLAUDE_PROTON_FREE
  ee4aa047 ckpt 6943: CPF1 written into TASKS.md (owner: claude.ai stops responding at log-out, wh
  6258554f ckpt 6937: Heartbeat check: no new upload since 04:03 UTC, no new Auto-tune file; AH-re
  3643c907 ckpt 6936: AI Hub audit: alpha160 shipped, tests green
  bdddf97b ckpt 6934: gated kestrel-g-v0.3.0-alpha160 (gecko code 261) and pushed it: handoff self
  2684319c ckpt 6933: pre-ship: AI Hub audit fixes: timed SSL and HTTP bypass with warning icon, p
  0808098c ckpt 6922: AI Hub audit: F1 already fixed; F2 F3 F5 F6 F7 coded, unbuilt (no dl.google.
  72fd168b ckpt 6912: Read the 01:35 UTC alpha159 upload: DSW1e draw-guard fired at both starts (a
```

(3 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
