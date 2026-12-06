# CHECKPOINT 4840 — read me first, then TASKS.md

**Written:** 2026-12-04T18:47:15Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `1dbc52aa` (this checkpoint is the commit after it)

## Just done
alpha130 RELEASED + recorded (https://github.com/tjshea90/Browser/releases/tag/kestrel-g-v0.3.0-alpha130): VF1a/b/d shipped, NOT run on tablet

## Do this next
Owner steps open: (1) PDF1 retry Apex download on alpha128+ then Send now -> python3 -B -I tools/diag_digest.py, look for the 'download handed' line; (2) TV1c compare Picture of Kestrels own player choices on 24/30 fps and 60 fps films (alpha129+), Send now; if 30 fps stutters set core VideoPicture MAX_SHARP_FPS to 25.5; (3) VF1c: owner reproduces the lag on the site and presses Send now, then digest the sensitive-site rows (no profile for sensitive sites); (4) VF1 check on alpha130: embedded players stay in page after pause/play, no unprompted full screen; if a frame box sits off read inline|not-placed and placed lines in the digest. Nothing else queued; no heartbeat exists.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  b092a3ad ckpt 4839: alpha130 gated+pushed; android.yml dispatched ONCE: run 47398497047 - DO NOT
  ffb07490 ckpt 4838: gated kestrel-g-v0.3.0-alpha130 (gecko code 231) and pushed it: handoff self
  f2e65a59 ckpt 4837: pre-ship: alpha130: web videos stay inside the website until YOU press full 
  c1d7c17a ckpt 4836: alpha129 RELEASED+recorded (https://github.com/tjshea90/Browser/releases/tag
  ca3d4550 ckpt 4835: VF1a/b code done: VideoFlow.start never launches the full-screen own player 
  fb70a054 ckpt 4834: VF1 recorded in TASKS (owner msg after alpha129 dispatch): pause->play opens
  3f1ddce6 ckpt 4833: alpha129 (TV1 picture choice) gated+pushed; android.yml dispatched ONCE: run
  66b20da3 ckpt 4832: gated kestrel-g-v0.3.0-alpha129 (gecko code 230) and pushed it: handoff self
  7e873640 ckpt 4831: pre-ship: alpha129: Kestrel own video player can now use the sharper picture
  31aaa342 ckpt 4830: alpha128 gated+pushed; android.yml dispatched ONCE: run 47385728743 (gecko, 
```
