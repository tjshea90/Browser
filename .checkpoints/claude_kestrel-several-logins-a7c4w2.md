# CHECKPOINT 7297 — read me first, then TASKS.md

**Written:** 2026-12-27T02:26:34Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `1376a429` (this checkpoint is the commit after it)

## Just done
ACC1b: core account list, pages of one tab, saved tab line (SiteAccounts, AccountPages, AccountRules, SessionCodec), SiteAccountsTest green

## Do this next
read the proof run 52043535232 (==ACC lines), then ACC1c tabs in BrowserActivity

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/clear/KeepSites.kt
     M core/src/main/kotlin/app/kestrel/core/session/SessionCodec.kt
    ?? core/src/main/kotlin/app/kestrel/core/account/AccountPages.kt
    ?? core/src/main/kotlin/app/kestrel/core/account/SiteAccounts.kt
    ?? core/src/test/kotlin/app/kestrel/core/account/

## Last ten checkpoints
```
  1376a429 ckpt 7296: ACC1a: account id, tab hook (contextId only for an added account), AccountJa
  12a62e8f ckpt 7295: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  f4603ca1 ckpt 7294: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  e7daa1a0 ckpt 7293: ACC1 started: the owner's order in TASKS.md, plan in research/ACC1_SEVERAL_L
  ddb2c02b ckpt 7292: RELEASED Kestrel G alpha174 (code 275), run 52039378124, recorded in BUILDLO
  4efe12b6 ckpt 7290: random film + sound pairs as a permanent test (40 per run)
  7a5c5f8a ckpt 7289: 176 random film + sound pairs with advertising, other formats and kills thro
  32471cd0 ckpt 7288: VDL1: separate sound was lost when advertising in front of the film was left
  cb714441 ckpt 7287: gated kestrel-g-v0.3.0-alpha174 (code 275): handoff self-test 119/119, whole
  69a62af8 ckpt 7286: speed and memory comparison with alpha173 written down: same
```
