# CHECKPOINT 4801 — read me first, then TASKS.md

**Written:** 2026-12-02T06:15:59Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-47411c82-sxok4w` · **builds on:** `c5239460` (this checkpoint is the commit after it)

## Just done
DISPATCHED the android.yml build for kestrel-g-v0.3.0-alpha123 ONCE at 06:15Z (gh api POST workflows/android.yml/dispatches, ref ccr-47411c82-sxok4w, exit 0). Do NOT dispatch again.

## Do this next
Find the run: gh api -X GET 'repos/tjshea90/Browser/actions/runs?per_page=3' (workflow_dispatch, branch ccr-47411c82-sxok4w). Wait for it (background until-loop on the run status). When green: confirm the Release kestrel-g-v0.3.0-alpha123 has 3 assets, then bash tools/record-release.sh kestrel-g-v0.3.0-alpha123 "$(cat docs/handoff/ALPHA123_RELEASE_NOTE.txt)" and give the owner the Release link + the plain-words answer (research/STORAGE_1GB_2026-12-02.md). If the run FAILS: read the failed job, do not re-dispatch the same tag blindly (tag may already exist).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  f3bdeeb7 ckpt 4800: gated kestrel-g-v0.3.0-alpha123 (gecko code 224) and pushed it: handoff self
  408e65e2 ckpt 4799: ST1b+ST1c+ST1e CODED AND TESTED: gecko-prefs v11 (smart size, no fixed cache
  2182c0c1 ckpt 4798: ST1b CODED: gecko-prefs.txt no longer pins the HTTP cache (smart_size on by 
  47ca9ffd ckpt 4797: ST1a: wrote the owner's storage request into TASKS (ST1); evidence gathered:
  44ab3cd0 ckpt 4796: gated kestrel-g-v0.3.0-alpha122 (gecko code 223) and pushed it: handoff self
  a4231731 ckpt 4795: pre-ship: The browser always uses the Swoop keyboard now: its own small keyb
  028f0774 ckpt 4794: gated kestrel-g-v0.3.0-alpha121 (gecko code 222) and pushed it: handoff self
  fdd43a87 ckpt 4793: pre-ship: Keyboard in the panel is now identical to Swoop 0.7.0-alpha20: res
  0558defc ckpt 4792: KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, tr
  b4398672 ckpt 3787: alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and 
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
