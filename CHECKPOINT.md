# CHECKPOINT 4851 — read me first, then TASKS.md

**Written:** 2026-12-04T23:07:00Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `0a3c905e` (this checkpoint is the commit after it)

## Just done
VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawing, bdsmvilla): page main thread 67% idle, RefreshDriverTick waiting for paint x384, a11y 851 ms/14.8 s: the page waits for the DRAWING side, which the recording could not see. Settings A/B: meter on 10.2%/8.4% late; scroll hold on 10.4%/7.9%; graphics-chip setting was NOT in force in the uploads (engine still software=true, applies at next start). Coded alpha132 = scroll recording also samples Renderer/Compositor/WR threads (ProfileRule.NOW_THREADS, PageProfiler, digest drawing section, tests green), version 233 / alpha132, release note written

## Do this next
SHIP alpha132: bash ship.sh gecko with the note in docs/handoff/ALPHA132_RELEASE_NOTE.txt (ASCII), ONE android.yml dispatch app=gecko full_build=true note=same, verify tag/jobs/release, then tools/record-release.sh with identical note, give owner link. Then WAIT for the owner's scroll recording(s) and read: python3 -B -I tools/profile_digest.py (new section THE DRAWING AND HELPER THREADS), add --symbolicate if the renderer is busy; update research/VF3_LAG_AFTER_ALPHA131.md.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    ?? docs/handoff/ALPHA132_RELEASE_NOTE.txt

## Last ten checkpoints
```
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
  c96e3a1b ckpt 4849: alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/bu
  3c0d9216 ckpt 4848: alpha131 run 47433809643 attempt 1: test-jvm failed on the known FLK1 flake 
  51a9effe ckpt 4847: alpha131 dispatched ONCE: android.yml run 47433809643 (gecko, full_build, re
  313e2899 ckpt 4846: gated kestrel-g-v0.3.0-alpha131 (gecko code 232) and pushed it: handoff self
  535273b8 ckpt 4845: pre-ship: alpha131: the video ad that hid the film on the second site. WHAT 
  3166def9 ckpt 4844: VF2 code complete (gate release of listed autoplay ad + hand-over declines l
  505ab39d ckpt 4843: VF2a code: gate-main.js releases a held AUTOPLAY video whose file Shields li
  216a6084 ckpt 4842: VF2: cause of the ad-only video FOUND (hand-over of a filter-listed ad file;
  aceebffc ckpt 4841: VF2 recorded in TASKS (owner msg: bdsmvilla lag + videos not loading + ad-on
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
