# CHECKPOINT 6533 — read me first, then TASKS.md

**Written:** 2026-12-11T07:17:22Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `d91fe298` (this checkpoint is the commit after it)

## Just done
UPD1 written down: owner asks why the app always closes the first time it is opened after an update (same fault as ND4a)

## Do this next
UPD1a: read diag uploads (python3 -B -I tools/diag_digest.py > FIRST START AFTER AN INSTALL: 22 first starts end 12-41 s after the install, all with inst{active=false committed=true progress=90%} = Android still finishing the install when the app started); read update/InstallResultReceiver.kt + UpdateManager install path; decide the fix

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
  c6847b15 ckpt 6529: alpha147 (code 248) dispatched: android.yml run 48730954014 (gecko, full_bui
  260bf17e ckpt 6528: gated kestrel-g-v0.3.0-alpha147 (gecko code 248) and pushed it: handoff self
  e6245536 ckpt 6526: AUD6 verified and fixed: verdicts in research/AUD6_VERIFICATION_2026-12-11.m
  3d4ed185 ckpt 6520: AUD6: Z8 fixed (refused list set not recompiled from unchanged sources for 6
  d4a4cae4 ckpt 6515: AUD6: JS claims F1 (gate observer: no walk on a page without video, stops wh
  86523656 ckpt 6509: AUD6 progress: verified + fixed Gemini F2 (JSON sniffer keeps Referer/Origin
  2182c645 ckpt 6501: AUD6: owner's two audits of alpha146 (Gemini r3 F1-F11, Muse audit 3 X/Y/Z) 
  108a6a37 ckpt 6499: alpha146 (code 247) SHIPPED: run 48701167060 green (check, test-jvm, test-js
  0afbf899 ckpt 6497: alpha146 (code 247) dispatched: android.yml run 48701167060 (gecko, full_bui
```
