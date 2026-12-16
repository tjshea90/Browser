# CHECKPOINT 7008 — read me first, then TASKS.md

**Written:** 2026-12-16T01:40:34Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/cf2-cloudflare-checks` · **builds on:** `58bca521` (this checkpoint is the commit after it)

## Just done
CF2 review fixes: baseline FPP pref, pref-name check reads capitals, readback 160, test uses engine patterns, alpha163 code 264

## Do this next
bash ship.sh gecko, dispatch android.yml on claude/cf2-cloudflare-checks, verify, record-release

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M core/src/main/kotlin/app/kestrel/core/shield/ChallengeFpp.kt
     M core/src/test/kotlin/app/kestrel/core/shield/ChallengeFppTest.kt
     M geckoapp/build.gradle.kts
     M geckoapp/src/main/assets/kestrel-shields/manifest.json
     M geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt
     M research/CF2_CLOUDFLARE_CHECKS.md
     M tools/check-gecko-prefs.sh

## Last ten checkpoints
```
  e38f9dfc ckpt 7000: CF2: FPP exception for Cloudflare check frames, content.js skips challenge p
  4fb1eedf ckpt 6999: gated kestrel-g-v0.3.0-alpha162 (gecko code 263) and pushed it: handoff self
  6d97fd0c ckpt 6984: AI Hub audit: F1 (session on Io.fast, L12 no delete), F3 (Download image via
  2584bb3e ckpt 6976: alpha161 released and recorded (run 49130291153 green, tag + APK verified); 
  bcc0c602 ckpt 6974: alpha161 shipped to GitHub: ship.sh gates green, ONE dispatch at 15:51Z, run
  fa28158e ckpt 6973: gated kestrel-g-v0.3.0-alpha161 (gecko code 262) and pushed it: handoff self
  a3a18e9c ckpt 6972: CPF1 F1 + F2 done and green (web 783/783 + background 160/160, gradle core+a
  9dea2e6d ckpt 6968: CPF1 F1 written + 5 web tests (background.test.js 159/159), CI type-list che
  dba2c30d ckpt 6964: CPF1 F2 (two page processes) compiled + OwnerRulesTest + PageProcsTest green
  cc047515 ckpt 6945: CPF1a+b: diagnostics read, cause written in research/CPF1_CLAUDE_PROTON_FREE
```
