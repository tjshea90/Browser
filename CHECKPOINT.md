# CHECKPOINT 6974 — read me first, then TASKS.md

**Written:** 2026-12-13T15:51:57Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-d250d40d-1g02fe` · **builds on:** `fa28158e` (this checkpoint is the commit after it)

## Just done
alpha161 shipped to GitHub: ship.sh gates green, ONE dispatch at 15:51Z, run 49130291153

## Do this next
wait for run 49130291153 (gh api repos/tjshea90/Browser/actions/runs/49130291153); when green: git ls-remote tag kestrel-g-v0.3.0-alpha161, release assets, bash tools/record-release.sh kestrel-g-v0.3.0-alpha161 with the identical note (docs/handoff), answer owner, delete heartbeat trig_01EN7u9Rh59NskqC7UZKYizA. Never dispatch again.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  fa28158e ckpt 6973: gated kestrel-g-v0.3.0-alpha161 (gecko code 262) and pushed it: handoff self
  a3a18e9c ckpt 6972: CPF1 F1 + F2 done and green (web 783/783 + background 160/160, gradle core+a
  9dea2e6d ckpt 6968: CPF1 F1 written + 5 web tests (background.test.js 159/159), CI type-list che
  dba2c30d ckpt 6964: CPF1 F2 (two page processes) compiled + OwnerRulesTest + PageProcsTest green
  cc047515 ckpt 6945: CPF1a+b: diagnostics read, cause written in research/CPF1_CLAUDE_PROTON_FREE
  ee4aa047 ckpt 6943: CPF1 written into TASKS.md (owner: claude.ai stops responding at log-out, wh
  6258554f ckpt 6937: Heartbeat check: no new upload since 04:03 UTC, no new Auto-tune file; AH-re
  3643c907 ckpt 6936: AI Hub audit: alpha160 shipped, tests green
  bdddf97b ckpt 6934: gated kestrel-g-v0.3.0-alpha160 (gecko code 261) and pushed it: handoff self
  2684319c ckpt 6933: pre-ship: AI Hub audit fixes: timed SSL and HTTP bypass with warning icon, p
```
