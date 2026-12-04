# CHECKPOINT 4844 — read me first, then TASKS.md

**Written:** 2026-12-04T21:43:53Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `1220c0cf` (this checkpoint is the commit after it)

## Just done
VF2 code complete (gate release of listed autoplay ad + hand-over declines listed file + overlay-ad heuristic); alpha131 note + version bump 232 + ext 1.0.232; full web suite 750 green; core OwnerRulesTest vf2a green; gecko compile ok

## Do this next
Ship alpha131: bash ship.sh gecko with the note from docs/handoff/ALPHA131_RELEASE_NOTE.txt (gates), then ONE android.yml dispatch (gh api repos/tjshea90/Browser/actions/workflows/android.yml/dispatches ref=ccr-208433ad-2km9s0 inputs app=gecko full_build=true note=...), verify tag/jobs/release, then tools/record-release.sh kestrel-g-v0.3.0-alpha131 with the same note; VF2a lag stays open (owner step: Send now after scrolling)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  505ab39d ckpt 4843: VF2a code: gate-main.js releases a held AUTOPLAY video whose file Shields li
  216a6084 ckpt 4842: VF2: cause of the ad-only video FOUND (hand-over of a filter-listed ad file;
  aceebffc ckpt 4841: VF2 recorded in TASKS (owner msg: bdsmvilla lag + videos not loading + ad-on
  385396e3 ckpt 4840: alpha130 RELEASED + recorded (https://github.com/tjshea90/Browser/releases/t
  b092a3ad ckpt 4839: alpha130 gated+pushed; android.yml dispatched ONCE: run 47398497047 - DO NOT
  ffb07490 ckpt 4838: gated kestrel-g-v0.3.0-alpha130 (gecko code 231) and pushed it: handoff self
  f2e65a59 ckpt 4837: pre-ship: alpha130: web videos stay inside the website until YOU press full 
  c1d7c17a ckpt 4836: alpha129 RELEASED+recorded (https://github.com/tjshea90/Browser/releases/tag
  ca3d4550 ckpt 4835: VF1a/b code done: VideoFlow.start never launches the full-screen own player 
  fb70a054 ckpt 4834: VF1 recorded in TASKS (owner msg after alpha129 dispatch): pause->play opens
```

(5 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
