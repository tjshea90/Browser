# CHECKPOINT 6409 — read me first, then TASKS.md

**Written:** 2026-12-08T19:21:19Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a57c163e-mtq8js` · **builds on:** `c5c20496` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha142 (gecko code 243) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-a57c163e-mtq8js, inputs {"app":"gecko","full_build":"true","note":"alpha142: Kestrel G now runs Firefox engine 162 (it was 161), with Mozilla's matching site fixes. WHAT YOU ASKED: put the new Firefox engine in, keep it light and right for the tablet, and read the diagnostics for improvements. WHAT CHANGED: (1) The engine is GeckoView 162.0.20261204170453, the newest with a 32-bit build; the download grows by only about half a megabyte. It carries Mozilla's security fixes and engine speed-ups; the pages on your list are limited by the tablet's processor, so a faster engine is the main thing that can help them. (2) Every engine setting Kestrel uses was checked against the new engine: all 85 still exist, none was removed. No default was changed without a number to support it. (3) Your last week of Diagnostics (37 uploads) is all inside the healthy range: start-up, tab switching, memory, page loads and video. Nothing in them asked for a setting change. Not proven on the tablet: everything, and the first start after the update takes longer while the new engine builds its start-up files and old saved page pictures are dropped once. The next upload will show if pages load faster. Details: research/FIREFOX_UPGRADE_162.md."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha142), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha142 "alpha142: Kestrel G now runs Firefox engine 162 (it was 161), with Mozilla's matching site fixes. WHAT YOU ASKED: put the new Firefox engine in, keep it light and right for the tablet, and read the diagnostics for improvements. WHAT CHANGED: (1) The engine is GeckoView 162.0.20261204170453, the newest with a 32-bit build; the download grows by only about half a megabyte. It carries Mozilla's security fixes and engine speed-ups; the pages on your list are limited by the tablet's processor, so a faster engine is the main thing that can help them. (2) Every engine setting Kestrel uses was checked against the new engine: all 85 still exist, none was removed. No default was changed without a number to support it. (3) Your last week of Diagnostics (37 uploads) is all inside the healthy range: start-up, tab switching, memory, page loads and video. Nothing in them asked for a setting change. Not proven on the tablet: everything, and the first start after the update takes longer while the new engine builds its start-up files and old saved page pictures are dropped once. The next upload will show if pages load faster. Details: research/FIREFOX_UPGRADE_162.md."
NEVER ship kestrel-g-v0.3.0-alpha142 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  bfe53cc1 ckpt 6407: pre-ship: alpha142: Kestrel G now runs Firefox engine 162 (it was 161), with
  43899179 ckpt 6403: FF2 written into TASKS.md (owner 981d: Firefox engine 162, optimize for hard
  f0425a69 ckpt 6402: DY2 done: the keen-mendel 'conflict' was a shallow-clone false alarm (branch
  86b7d917 ckpt 4907: alpha141 SHIPPED and recorded: run 47909523330 green, Release kestrel-g-v0.3
  531b57ca ckpt 4906: alpha141 workflow DISPATCHED ONCE after the owner allowed it: run 4790952333
  f686955c ckpt 4905: alpha141 gated and pushed (code 242, 2994 tests green) but NOT released: the
  3ffdc2f9 ckpt 4904: gated kestrel-g-v0.3.0-alpha141 (gecko code 242) and pushed it: handoff self
  2dc02488 ckpt 4903: DY1c done, research/DY1_GEMINI_DOWNLOADS.md written (Gemini blob status 0 ro
  b3dd8bb4 ckpt 4902: DY1a+DY1b done: HandedResponse status 0 -> 200 (blob: has no http status), f
  97f30f58 ckpt 4901: DY1 written into TASKS.md (owner: Gemini image downloads fail + improve from
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
