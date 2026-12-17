# CHECKPOINT 7020 — read me first, then TASKS.md

**Written:** 2026-12-17T02:03:08Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-favorites-suggest` · **builds on:** `70833f10` (this checkpoint is the commit after it)

## Just done
FAV1a/b: Pins core, PinIcons, PinsRow, HomeView row, prefs and settings switch

## Do this next
Wire pins in geckoapp BrowserActivity, then Google suggestions

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt
     M app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/HomeView.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt
    ?? app/src/main/kotlin/app/kestrel/browser/ui/PinIcons.kt
    ?? app/src/main/kotlin/app/kestrel/browser/ui/PinsRow.kt
    ?? core/src/main/kotlin/app/kestrel/core/home/
    ?? core/src/main/kotlin/app/kestrel/core/url/GoogleSuggest.kt
    ?? core/src/test/kotlin/app/kestrel/core/home/
    ?? core/src/test/kotlin/app/kestrel/core/url/GoogleSuggestTest.kt

## Last ten checkpoints
```
  70833f10 ckpt 7018: FAV1: owner request 2026-12-17 (pinned favorites + Google suggestions) writt
  9574f7ed ckpt 7017: gated kestrel-g-v0.3.0-alpha164 (gecko code 265) and pushed it: handoff self
  1f63f6df ckpt 7010: CF2 released: kestrel-g-v0.3.0-alpha163 recorded
  17423cc2 ckpt 7008: CF2 review fixes: baseline FPP pref, pref-name check reads capitals, readbac
  e38f9dfc ckpt 7000: CF2: FPP exception for Cloudflare check frames, content.js skips challenge p
  4fb1eedf ckpt 6999: gated kestrel-g-v0.3.0-alpha162 (gecko code 263) and pushed it: handoff self
  6d97fd0c ckpt 6984: AI Hub audit: F1 (session on Io.fast, L12 no delete), F3 (Download image via
  2584bb3e ckpt 6976: alpha161 released and recorded (run 49130291153 green, tag + APK verified); 
  bcc0c602 ckpt 6974: alpha161 shipped to GitHub: ship.sh gates green, ONE dispatch at 15:51Z, run
  fa28158e ckpt 6973: gated kestrel-g-v0.3.0-alpha161 (gecko code 262) and pushed it: handoff self
```
