# CHECKPOINT 6419 — read me first, then TASKS.md

**Written:** 2026-12-11T00:12:31Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `d5f8df6a` (this checkpoint is the commit after it)

## Just done
AUD1a DONE (code+tests, not on tablet): KeepReadyService crash root cause = hold started inside the 100 ms of a Recents swipe-away + stopWithTask=true let the system stop it; now startSoon 2.5 s after leave (Android 10/11), cancelPending on return/destroy, onTaskRemoved ends itself, stopWithTask=false, activity onDestroy(finishing) stops; core KeepReadyTest + OwnerRulesTest (77) green, geckoapp compiles

## Do this next
AUD1d: blocked-popup icon (bottom centre): grep popup chip in geckoapp, enlarge ~25 %, double the visible time; then AUD1c sleep audit; research file research/AUD1_AUDIT_2026-12-11.md not yet created

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  edb891ee ckpt 6413: AUD1: owner request 2026-12-11 (5 points + attached Diagnostics) written int
  76dc5461 ckpt 6412: alpha142 SHIPPED and recorded: run 48141129965 green, Release kestrel-g-v0.3
  9201318a ckpt 6410: alpha142 (gecko code 243, Firefox engine 162.0.20261204170453 + webcompat 16
  bebf6c88 ckpt 6409: gated kestrel-g-v0.3.0-alpha142 (gecko code 243) and pushed it: handoff self
  bfe53cc1 ckpt 6407: pre-ship: alpha142: Kestrel G now runs Firefox engine 162 (it was 161), with
  43899179 ckpt 6403: FF2 written into TASKS.md (owner 981d: Firefox engine 162, optimize for hard
  f0425a69 ckpt 6402: DY2 done: the keen-mendel 'conflict' was a shallow-clone false alarm (branch
  86b7d917 ckpt 4907: alpha141 SHIPPED and recorded: run 47909523330 green, Release kestrel-g-v0.3
  531b57ca ckpt 4906: alpha141 workflow DISPATCHED ONCE after the owner allowed it: run 4790952333
  f686955c ckpt 4905: alpha141 gated and pushed (code 242, 2994 tests green) but NOT released: the
```

(5 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
