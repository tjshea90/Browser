# CHECKPOINT 4900 — read me first, then TASKS.md

**Written:** 2026-12-06T20:11:18Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-5f72d186-c5h7wz` · **builds on:** `dc9ca08b` (this checkpoint is the commit after it)

## Just done
alpha140 SHIPPED and recorded (run 47694269928 green, Release kestrel-g-v0.3.0-alpha140 with apk + sha256 + dm, BUILDLOG line written); DX1b ticked; answer to the owner sent

## Do this next
WAIT for the owner (tablet): install alpha140, Settings > Search > Lighter Google results ON, use a day, Settings > Live diagnostics > Send now; then python3 -B -I tools/diag_digest.py and read SETTING A/B google_lite for www.google.com (fcp, load, requests) plus the raw page timing lag= totals; if load/lag do not drop, delete the switch (SearchLite, Prefs.googleLite, SettingsView row, BackupManager Spec, OwnerRulesTest guard). Also open from before: VF2l Calmer redrawing A/B, VF2j-3 Lighter motion verdict, alpha139 accessibility-service check

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  ea61d331 ckpt 4899: alpha140 gates green, pushed, and the workflow DISPATCHED ONCE: run 47694269
  99a1bf5a ckpt 4898: gated kestrel-g-v0.3.0-alpha140 (gecko code 241) and pushed it: handoff self
  86aa0bd6 ckpt 4897: alpha140 version bumped (code 241, extension 1.0.241), release note written 
  aeb977b8 ckpt 4896: DX1b-1 + DX1b-2 done and green: SearchLite (opt-in Google Web view, Prefs.go
  cfcb78ba ckpt 4895: DX1a done: research/DIAG_2026-12-06.md written (Google results = 29% of load
  a0a349c2 ckpt 4894: DX1 written into TASKS.md (owner: look at the latest diagnostics, improve / 
  156db016 ckpt 4893: alpha139 released and recorded (run 47537814164 green, tag kestrel-g-v0.3.0-
  a12a3255 ckpt 4892: alpha139 (code 240) shipped to the gates, workflow dispatched ONCE: run 4753
  f20b625b ckpt 4891: gated kestrel-g-v0.3.0-alpha139 (gecko code 240) and pushed it: handoff self
  aacaef24 ckpt 4890: VF2k code written (not yet green): PageA11y.servicesNote + settingsNote word
```
