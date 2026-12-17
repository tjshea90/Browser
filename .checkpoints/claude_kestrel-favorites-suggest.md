# CHECKPOINT 7021 — read me first, then TASKS.md

**Written:** 2026-12-17T02:06:29Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-favorites-suggest` · **builds on:** `9514ba6a` (this checkpoint is the commit after it)

## Just done
FAV1a-c wired: pins on Home (add/edit/move/remove, icons), Google suggestions in both lists, docs

## Do this next
Bump gecko to 266/alpha165, ship.sh gecko, dispatch android.yml full build, fix compile errors

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M CLAUDE.md
     M app/src/main/kotlin/app/kestrel/browser/ui/HomeView.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/Panels.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
    ?? app/src/main/kotlin/app/kestrel/browser/net/GoogleSuggestClient.kt
    ?? research/FAV1_PINS_SUGGEST.md

## Last ten checkpoints
```
  9514ba6a ckpt 7020: FAV1a/b: Pins core, PinIcons, PinsRow, HomeView row, prefs and settings swit
  70833f10 ckpt 7018: FAV1: owner request 2026-12-17 (pinned favorites + Google suggestions) writt
  9574f7ed ckpt 7017: gated kestrel-g-v0.3.0-alpha164 (gecko code 265) and pushed it: handoff self
  1f63f6df ckpt 7010: CF2 released: kestrel-g-v0.3.0-alpha163 recorded
  17423cc2 ckpt 7008: CF2 review fixes: baseline FPP pref, pref-name check reads capitals, readbac
  e38f9dfc ckpt 7000: CF2: FPP exception for Cloudflare check frames, content.js skips challenge p
  4fb1eedf ckpt 6999: gated kestrel-g-v0.3.0-alpha162 (gecko code 263) and pushed it: handoff self
  6d97fd0c ckpt 6984: AI Hub audit: F1 (session on Io.fast, L12 no delete), F3 (Download image via
  2584bb3e ckpt 6976: alpha161 released and recorded (run 49130291153 green, tag + APK verified); 
  bcc0c602 ckpt 6974: alpha161 shipped to GitHub: ship.sh gates green, ONE dispatch at 15:51Z, run
```
