# CHECKPOINT 7000 — read me first, then TASKS.md

**Written:** 2026-12-16T01:32:33Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/cf2-cloudflare-checks` · **builds on:** `3935a8f` (this checkpoint is the commit after it)

## Just done
CF2: FPP exception for Cloudflare check frames, content.js skips challenge pages, readback, notes

## Do this next
fresh review session, then bump geckoapp to alpha163 code 264 and ship gecko

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M geckoapp/src/main/assets/kestrel-shields/content.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt
     M web-tests/challenge.test.js
    ?? core/src/main/kotlin/app/kestrel/core/shield/ChallengeFpp.kt
    ?? core/src/test/kotlin/app/kestrel/core/shield/ChallengeFppTest.kt
    ?? research/CF2_CLOUDFLARE_CHECKS.md

## Last ten checkpoints
```
  4fb1eed ckpt 6999: gated kestrel-g-v0.3.0-alpha162 (gecko code 263) and pushed it: handoff self-
  6d97fd0 ckpt 6984: AI Hub audit: F1 (session on Io.fast, L12 no delete), F3 (Download image via 
  2584bb3 ckpt 6976: alpha161 released and recorded (run 49130291153 green, tag + APK verified); C
  bcc0c60 ckpt 6974: alpha161 shipped to GitHub: ship.sh gates green, ONE dispatch at 15:51Z, run 
  fa28158 ckpt 6973: gated kestrel-g-v0.3.0-alpha161 (gecko code 262) and pushed it: handoff self-
  a3a18e9 ckpt 6972: CPF1 F1 + F2 done and green (web 783/783 + background 160/160, gradle core+ap
  9dea2e6 ckpt 6968: CPF1 F1 written + 5 web tests (background.test.js 159/159), CI type-list chec
  dba2c30 ckpt 6964: CPF1 F2 (two page processes) compiled + OwnerRulesTest + PageProcsTest green;
  cc04751 ckpt 6945: CPF1a+b: diagnostics read, cause written in research/CPF1_CLAUDE_PROTON_FREEZ
  ee4aa04 ckpt 6943: CPF1 written into TASKS.md (owner: claude.ai stops responding at log-out, who
```
