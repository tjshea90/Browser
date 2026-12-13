# CHECKPOINT 6984 — read me first, then TASKS.md

**Written:** 2026-12-13T18:28:59Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/aihub-access-check-sft7kc` · **builds on:** `12fc4ca0` (this checkpoint is the commit after it)

## Just done
AI Hub audit: F1 (session on Io.fast, L12 no delete), F3 (Download image via download()), F9 (selected card swipe + test) done; core+app tests, lintDebug, geckoapp compile green

## Do this next
Not shipped yet. Next: F2 private prefs file, L1 interceptor early return, Settings regroup F6/F7/L2/L20/L21, then bump gecko version and ship.sh gecko. F10 signing key needs owner decision

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  2584bb3e ckpt 6976: alpha161 released and recorded (run 49130291153 green, tag + APK verified); 
  bcc0c602 ckpt 6974: alpha161 shipped to GitHub: ship.sh gates green, ONE dispatch at 15:51Z, run
  fa28158e ckpt 6973: gated kestrel-g-v0.3.0-alpha161 (gecko code 262) and pushed it: handoff self
  a3a18e9c ckpt 6972: CPF1 F1 + F2 done and green (web 783/783 + background 160/160, gradle core+a
  9dea2e6d ckpt 6968: CPF1 F1 written + 5 web tests (background.test.js 159/159), CI type-list che
  dba2c30d ckpt 6964: CPF1 F2 (two page processes) compiled + OwnerRulesTest + PageProcsTest green
  cc047515 ckpt 6945: CPF1a+b: diagnostics read, cause written in research/CPF1_CLAUDE_PROTON_FREE
  ee4aa047 ckpt 6943: CPF1 written into TASKS.md (owner: claude.ai stops responding at log-out, wh
  6258554f ckpt 6937: Heartbeat check: no new upload since 04:03 UTC, no new Auto-tune file; AH-re
  3643c907 ckpt 6936: AI Hub audit: alpha160 shipped, tests green
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
