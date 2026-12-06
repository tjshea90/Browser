# CHECKPOINT 4895 — read me first, then TASKS.md

**Written:** 2026-12-06T19:32:14Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-5f72d186-c5h7wz` · **builds on:** `7d9a90b2` (this checkpoint is the commit after it)

## Just done
DX1a done: research/DIAG_2026-12-06.md written (Google results = 29% of loads, ~10 s page-thread work after a 0.7 s paint, no setting moves it; claude.ai bytecode A/B is a site change; Back 'place missed' on kept pages is a lagging record)

## Do this next
DX1b-1: add core/.../url/SearchLite.kt + SearchLiteTest, Prefs.googleLite (bool google_lite default false) used in Prefs.searchTemplate (Prefs.kt line 24), SettingsView row after the Search engine choice (SettingsView.kt line 116), BackupManager Spec, OwnerRulesTest guard; then DX1b-2 digest, then DX1b-3 ship alpha140

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  a0a349c2 ckpt 4894: DX1 written into TASKS.md (owner: look at the latest diagnostics, improve / 
  156db016 ckpt 4893: alpha139 released and recorded (run 47537814164 green, tag kestrel-g-v0.3.0-
  a12a3255 ckpt 4892: alpha139 (code 240) shipped to the gates, workflow dispatched ONCE: run 4753
  f20b625b ckpt 4891: gated kestrel-g-v0.3.0-alpha139 (gecko code 240) and pushed it: handoff self
  aacaef24 ckpt 4890: VF2k code written (not yet green): PageA11y.servicesNote + settingsNote word
  b4d71b4b ckpt 4889: VF2j read: Lighter motion ACTED (CSS transitions 17.8 s -> 29 ms inside the 
  bbfd5d12 ckpt 4888: VF2j (diagnostics for the Lighter motion experiment sent) and VF2k (keeps sh
  309a016c ckpt 4887: alpha138 SHIPPED and recorded: run 47501514546 green (check, test-js, test-j
  5493c79f ckpt 4886: alpha138 gates green and the workflow DISPATCHED ONCE: run 47501514546 (andr
  2080889d ckpt 4885: gated kestrel-g-v0.3.0-alpha138 (gecko code 239) and pushed it: handoff self
```

(3 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
