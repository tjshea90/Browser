# CHECKPOINT 4839 — read me first, then TASKS.md

**Written:** 2026-12-04T18:31:23Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `ffb07490` (this checkpoint is the commit after it)

## Just done
alpha130 gated+pushed; android.yml dispatched ONCE: run 47398497047 - DO NOT dispatch again

## Do this next
wait for run 47398497047 (gh api -X GET repos/tjshea90/Browser/actions/runs/47398497047 --jq .conclusion); when success: git ls-remote tag kestrel-g-v0.3.0-alpha130, gh api releases/tags/kestrel-g-v0.3.0-alpha130 shows apk, bash tools/record-release.sh kestrel-g-v0.3.0-alpha130 with the exact text of docs/handoff/ALPHA130_RELEASE_NOTE.txt; give owner the link https://github.com/tjshea90/Browser/releases/tag/kestrel-g-v0.3.0-alpha130; say NOT run on tablet; VF1c waits for owner Send now after reproducing lag; PDF1 + TV1c also wait on owner

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  ffb07490 ckpt 4838: gated kestrel-g-v0.3.0-alpha130 (gecko code 231) and pushed it: handoff self
  f2e65a59 ckpt 4837: pre-ship: alpha130: web videos stay inside the website until YOU press full 
  c1d7c17a ckpt 4836: alpha129 RELEASED+recorded (https://github.com/tjshea90/Browser/releases/tag
  ca3d4550 ckpt 4835: VF1a/b code done: VideoFlow.start never launches the full-screen own player 
  fb70a054 ckpt 4834: VF1 recorded in TASKS (owner msg after alpha129 dispatch): pause->play opens
  3f1ddce6 ckpt 4833: alpha129 (TV1 picture choice) gated+pushed; android.yml dispatched ONCE: run
  66b20da3 ckpt 4832: gated kestrel-g-v0.3.0-alpha129 (gecko code 230) and pushed it: handoff self
  7e873640 ckpt 4831: pre-ship: alpha129: Kestrel own video player can now use the sharper picture
  31aaa342 ckpt 4830: alpha128 gated+pushed; android.yml dispatched ONCE: run 47385728743 (gecko, 
  05eac4cf ckpt 4829: gated kestrel-g-v0.3.0-alpha128 (gecko code 229) and pushed it: handoff self
```
