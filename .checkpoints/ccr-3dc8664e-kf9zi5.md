# CHECKPOINT 4907 — read me first, then TASKS.md

**Written:** 2026-12-07T20:36:53Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-3dc8664e-kf9zi5` · **builds on:** `c5666d98` (this checkpoint is the commit after it)

## Just done
alpha141 SHIPPED and recorded: run 47909523330 green, Release kestrel-g-v0.3.0-alpha141 with apk + sha256 + dm, BUILDLOG line written; DY1d ticked; DY1f (owner test) opened

## Do this next
WAIT for the owner (tablet): install alpha141, download a Gemini image in Kestrel G, Settings > Live diagnostics > Send now; then python3 -B -I tools/diag_digest.py and read the DOWNLOADS section (handed status=0, finished row, no failed) plus the tabs state-mismatch detail line (index/tabAddressAt/sameSite) before touching the state-matching rule in BrowserActivity.stateFromDisk. Still open from before: DX1c (Lighter Google verdict is in research/DY1_GEMINI_DOWNLOADS.md: it works), VF2l, VF2j-3, alpha139 accessibility check, the old SYNC CONFLICT with claude/keen-mendel-eq59zt (Flavor.kt, Prefs.kt)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  531b57ca ckpt 4906: alpha141 workflow DISPATCHED ONCE after the owner allowed it: run 4790952333
  f686955c ckpt 4905: alpha141 gated and pushed (code 242, 2994 tests green) but NOT released: the
  3ffdc2f9 ckpt 4904: gated kestrel-g-v0.3.0-alpha141 (gecko code 242) and pushed it: handoff self
  2dc02488 ckpt 4903: DY1c done, research/DY1_GEMINI_DOWNLOADS.md written (Gemini blob status 0 ro
  b3dd8bb4 ckpt 4902: DY1a+DY1b done: HandedResponse status 0 -> 200 (blob: has no http status), f
  97f30f58 ckpt 4901: DY1 written into TASKS.md (owner: Gemini image downloads fail + improve from
  7381628a ckpt 4900: alpha140 SHIPPED and recorded (run 47694269928 green, Release kestrel-g-v0.3
  ea61d331 ckpt 4899: alpha140 gates green, pushed, and the workflow DISPATCHED ONCE: run 47694269
  99a1bf5a ckpt 4898: gated kestrel-g-v0.3.0-alpha140 (gecko code 241) and pushed it: handoff self
  86aa0bd6 ckpt 4897: alpha140 version bumped (code 241, extension 1.0.241), release note written 
```
