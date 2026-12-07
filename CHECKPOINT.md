# CHECKPOINT 4901 — read me first, then TASKS.md

**Written:** 2026-12-07T19:53:21Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-3dc8664e-kf9zi5` · **builds on:** `dfcb3849` (this checkpoint is the commit after it)

## Just done
DY1 written into TASKS.md (owner: Gemini image downloads fail + improve from the live diagnostics). Root cause read from code: blob: handed response has status 0 -> HttpSemantics FATAL_HTTP -> 'The server answered 0'; layer 'download' missing from DiagPolicy.LAYERS so no download line was ever uploaded

## Do this next
DY1a: in core HandedResponse make status 0 count as 200 (Handed.kt), add HandedTest cases (blob status 0 completes; 404 handed still fails), then DY1b (Engine.view FAILED actions for FETCHER_ONE_SHOT), DY1c (DiagPolicy LAYERS add download + test in core livediag tests), DY1d diag read + ship alpha141

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  7381628a ckpt 4900: alpha140 SHIPPED and recorded (run 47694269928 green, Release kestrel-g-v0.3
  ea61d331 ckpt 4899: alpha140 gates green, pushed, and the workflow DISPATCHED ONCE: run 47694269
  99a1bf5a ckpt 4898: gated kestrel-g-v0.3.0-alpha140 (gecko code 241) and pushed it: handoff self
  86aa0bd6 ckpt 4897: alpha140 version bumped (code 241, extension 1.0.241), release note written 
  aeb977b8 ckpt 4896: DX1b-1 + DX1b-2 done and green: SearchLite (opt-in Google Web view, Prefs.go
  cfcb78ba ckpt 4895: DX1a done: research/DIAG_2026-12-06.md written (Google results = 29% of load
  a0a349c2 ckpt 4894: DX1 written into TASKS.md (owner: look at the latest diagnostics, improve / 
  156db016 ckpt 4893: alpha139 released and recorded (run 47537814164 green, tag kestrel-g-v0.3.0-
  a12a3255 ckpt 4892: alpha139 (code 240) shipped to the gates, workflow dispatched ONCE: run 4753
  f20b625b ckpt 4891: gated kestrel-g-v0.3.0-alpha139 (gecko code 240) and pushed it: handoff self
```
