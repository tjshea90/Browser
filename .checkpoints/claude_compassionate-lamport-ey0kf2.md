# CHECKPOINT 3695 — read me first, then TASKS.md

**Written:** 2026-11-28T22:03:27Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/compassionate-lamport-ey0kf2` · **builds on:** `fce776d9` (this checkpoint is the commit after it)

## Just done
alpha118 (gecko code 219) gated green by ship.sh, pushed and DISPATCHED once: android.yml app=gecko full_build=true on branch claude/compassionate-lamport-ey0kf2; ND7/KPV1/CLR1 ticked in TASKS, CLR2b waits for the release

## Do this next
WAIT for the run: git ls-remote --tags origin kestrel-g-v0.3.0-alpha118, mcp__github__actions_list list_workflow_runs (owner tjshea90 repo Browser workflow android.yml branch claude/compassionate-lamport-ey0kf2) then list_workflow_jobs all success, get_release_by_tag shows the APK, then bash tools/record-release.sh kestrel-g-v0.3.0-alpha118 with the IDENTICAL note from docs/handoff/ALPHA118_RELEASE_NOTE.txt (tr -d newline), tick CLR2b with claim.sh CLR2 --done, answer the owner. NEVER dispatch alpha118 twice

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  fce776d9 ckpt 3694: gated kestrel-g-v0.3.0-alpha118 (gecko code 219) and pushed it: handoff self
  dd437607 ckpt 3688: KPV1: MiniNav typedPrivate latch + strip hint + 4 tests (green); CLR1/CLR2: 
  4b53309a ckpt 3677: CLR1+CLR2 core+app+gecko code compiles and core tests pass (core KeepSites +
  c8129331 ckpt 3653: wrote the owner's four 2026-11-28 requests into TASKS.md (ND7 diag+autotune 
  6d686bca ckpt 3620: KBR40d DONE: Kestrel G alpha117 released and recorded (https://github.com/tj
  30c7bb83 ckpt 3616: keyboard link: the Kestrel keyboard engine is Swoop 0.7.0-alpha18 now (pin 0
  91b65b71 ckpt 3615: Browser CLAUDE.md now says the keyboard engine, word list and shape network 
  95c93622 ckpt 3613: fix for ckpt 3611 (which recorded its fast self-test RED): the built-in exte
  47142699 ckpt 3611: keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): t
  b2dc6b3f ckpt 3609: alpha116 (gecko code 217) gated green by ship.sh and DISPATCHED: android.yml
```
