# CHECKPOINT 7296 — read me first, then TASKS.md

**Written:** 2026-12-27T02:19:31Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-several-logins-a7c4w2` · **builds on:** `12a62e8f` (this checkpoint is the commit after it)

## Just done
ACC1a: account id, tab hook (contextId only for an added account), AccountJar + assets/kestrel-jar (login for an account's download), lab tools/emu/acclab.py part proof, lab_suite acc

## Do this next
dispatch android.yml app=lab lab_suite=acc lab_minutes=proof on this branch, read ==ACC lines: GO or NO-GO

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M .github/workflows/android.yml
     M .github/workflows/emu-lab.yml
     M core/src/main/kotlin/app/kestrel/core/download/Model.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/net/GeckoFetcher.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt
    ?? core/src/main/kotlin/app/kestrel/core/account/
    ?? geckoapp/src/main/assets/kestrel-jar/
    ?? geckoapp/src/main/kotlin/app/kestrel/browser/net/AccountJar.kt
    ?? tools/emu/acclab.py

## Last ten checkpoints
```
  12a62e8f ckpt 7295: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  f4603ca1 ckpt 7294: ACC1: the owner's order written into TASKS.md, plan in research/ACC1_SEVERAL
  e7daa1a0 ckpt 7293: ACC1 started: the owner's order in TASKS.md, plan in research/ACC1_SEVERAL_L
  ddb2c02b ckpt 7292: RELEASED Kestrel G alpha174 (code 275), run 52039378124, recorded in BUILDLO
  4efe12b6 ckpt 7290: random film + sound pairs as a permanent test (40 per run)
  7a5c5f8a ckpt 7289: 176 random film + sound pairs with advertising, other formats and kills thro
  32471cd0 ckpt 7288: VDL1: separate sound was lost when advertising in front of the film was left
  cb714441 ckpt 7287: gated kestrel-g-v0.3.0-alpha174 (code 275): handoff self-test 119/119, whole
  69a62af8 ckpt 7286: speed and memory comparison with alpha173 written down: same
  a7234172 ckpt 7285: HANDOFF, ARCHITECTURE and MP4_MUX describe VDL1
```
