# CHECKPOINT 4815 — read me first, then TASKS.md

**Written:** 2026-12-03T20:06:27Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-08246583-9xx85y` · **builds on:** `4bf049e91` (this checkpoint is the commit after it)

## Just done
YL2 SHIPPED: alpha125 (gecko code 226) is released and recorded: run 47189072893 green (check, test-jvm, test-js, build-gecko), Release kestrel-g-v0.3.0-alpha125 with APK 100854221 B + sha256 + dm, BUILDLOG line written, YL2/YL2c ticked, research note says where the a11y decision is taken and the limit of the start guard

## Do this next
Owner installs alpha125 and uses it a day, then: python3 -B -I tools/diag_digest.py and read FOCUS REPORT section 1 (engine accessibility line and scroll-clock line) and SETTING A/B for a11y_engine, a11y_mode, lab_boost. If the digest shows gecko onCrash/onKill rising with a11y_engine=off, set the default back to Always on (PageA11y AUTO rule in core/a11y/PageA11y.kt forceOff). Nothing else is open for YL2; no heartbeat trigger was created for this job.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  496a7f6e4 ckpt 4814: alpha125 (gecko code 226): gates green (handoff self-test 114, :core:test, 
  6481a106c ckpt 4813: gated kestrel-g-v0.3.0-alpha125 (gecko code 226) and pushed it: handoff sel
  f5a042c89 ckpt 4812: YL2b done: the page-accessibility start guard now decides and commits at th
  a3f88e96f ckpt 4811: YL2b implemented and green: PageA11y (core rule + start guard, 15 tests), S
  e8f363475 ckpt 4810: YL2a: research addendum sections 8-9 written (what YT Lite learned after th
  4f11b75e4 ckpt 4809: YL2 written into TASKS.md in the owner's words (cross-learning from YT Lite
  4c65fe3d0 ckpt 4808: YL1 DONE AND SHIPPED: alpha124 (gecko code 225) released and recorded: run 
  98532a4de ckpt 4807: alpha124 (gecko code 225) GATED GREEN by ship.sh (self-test, :core:test :ap
  e87679823 ckpt 4806: gated kestrel-g-v0.3.0-alpha124 (gecko code 225) and pushed it: handoff sel
  2114e750e ckpt 4805: pre-ship: alpha124: nothing you can see changes in how the browser looks or
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
