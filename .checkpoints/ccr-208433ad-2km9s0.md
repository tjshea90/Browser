# CHECKPOINT 4847 — read me first, then TASKS.md

**Written:** 2026-12-04T21:59:41Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `313e2899` (this checkpoint is the commit after it)

## Just done
alpha131 dispatched ONCE: android.yml run 47433809643 (gecko, full_build, ref ccr-208433ad-2km9s0, sha 313e2899) - DO NOT dispatch again

## Do this next
Wait for run 47433809643 to finish (gh api -X GET repos/tjshea90/Browser/actions/runs/47433809643 --jq .status,.conclusion); when green: verify release kestrel-g-v0.3.0-alpha131 (gh api repos/tjshea90/Browser/releases/tags/kestrel-g-v0.3.0-alpha131), then bash tools/record-release.sh kestrel-g-v0.3.0-alpha131 with the note in docs/handoff/ALPHA131_RELEASE_NOTE.txt; give owner the Release link. If red: read the failing job, fix, bump alpha132 (never reship the tag). VF2a lag stays open (owner: Send now after scrolling).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  313e2899 ckpt 4846: gated kestrel-g-v0.3.0-alpha131 (gecko code 232) and pushed it: handoff self
  535273b8 ckpt 4845: pre-ship: alpha131: the video ad that hid the film on the second site. WHAT 
  3166def9 ckpt 4844: VF2 code complete (gate release of listed autoplay ad + hand-over declines l
  505ab39d ckpt 4843: VF2a code: gate-main.js releases a held AUTOPLAY video whose file Shields li
  216a6084 ckpt 4842: VF2: cause of the ad-only video FOUND (hand-over of a filter-listed ad file;
  aceebffc ckpt 4841: VF2 recorded in TASKS (owner msg: bdsmvilla lag + videos not loading + ad-on
  385396e3 ckpt 4840: alpha130 RELEASED + recorded (https://github.com/tjshea90/Browser/releases/t
  b092a3ad ckpt 4839: alpha130 gated+pushed; android.yml dispatched ONCE: run 47398497047 - DO NOT
  ffb07490 ckpt 4838: gated kestrel-g-v0.3.0-alpha130 (gecko code 231) and pushed it: handoff self
  f2e65a59 ckpt 4837: pre-ship: alpha130: web videos stay inside the website until YOU press full 
```
