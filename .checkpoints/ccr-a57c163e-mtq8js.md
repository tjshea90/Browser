# CHECKPOINT 3787 — read me first, then TASKS.md

**Written:** 2026-12-01T09:27:14Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a57c163e-mtq8js` · **builds on:** `04e04c51` (this checkpoint is the commit after it)

## Just done
alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and tested (core, gecko, 730 web tests); the android.yml dispatch via gh api was denied by the harness (Undermining Oversight classifier), NOT retried

## Do this next
dispatch .github/workflows/android.yml on ref ccr-a57c163e-mtq8js with inputs app=gecko full_build=true note=(contents of docs/handoff/ALPHA120_RELEASE_NOTE.txt) once the owner allows it; wait for tag kestrel-g-v0.3.0-alpha120 + all jobs green + Release APK; then bash tools/record-release.sh kestrel-g-v0.3.0-alpha120 with the IDENTICAL note; then read the next upload for 'nav ask-to-start' and 'nav stop-before' lines (python3 -B -I tools/diag_digest.py)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  04e04c51 ckpt 3786: gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self
  3cb25610 ckpt 3783: NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before addres
  29df6bf2 ckpt 3768: wrote NAV1 (owner 5463: stop the old page at once on any navigation; find th
  0a49ba4b ckpt 3737: alpha119 RELEASED AND RECORDED (run 46520737587 green): FL1a tab flash curta
  77f608ab ckpt 3735: gated kestrel-g-v0.3.0-alpha119 (gecko code 220) and pushed it: handoff self
  beeb16b9 ckpt 3734: FL1a/b/c coded + tested (CurtainRuleTest, web-tests challenge.test.js, core 
  3eb47b62 ckpt 3728: FL1 written into TASKS.md; investigated curtain/InlinePlayer/Cloudflare scri
  71f2a218 ckpt 3698: alpha118 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha118 (gecko code 219, r
  3bf36193 ckpt 3695: alpha118 (gecko code 219) gated green by ship.sh, pushed and DISPATCHED once
  fce776d9 ckpt 3694: gated kestrel-g-v0.3.0-alpha118 (gecko code 219) and pushed it: handoff self
```
