# CHECKPOINT 4833 — read me first, then TASKS.md

**Written:** 2026-12-04T17:56:14Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `66b20da3` (this checkpoint is the commit after it)

## Just done
alpha129 (TV1 picture choice) gated+pushed; android.yml dispatched ONCE: run 47392238366 - DO NOT dispatch again

## Do this next
wait for run 47392238366 (gh api -X GET repos/tjshea90/Browser/actions/runs/47392238366 --jq .conclusion); when success: git ls-remote tag kestrel-g-v0.3.0-alpha129, bash tools/record-release.sh kestrel-g-v0.3.0-alpha129 with docs/handoff/ALPHA129_RELEASE_NOTE.txt; give owner the Release link. Owner steps open: PDF1 retry + Send now; TV1c compare picture choices + Send now

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  66b20da3 ckpt 4832: gated kestrel-g-v0.3.0-alpha129 (gecko code 230) and pushed it: handoff self
  7e873640 ckpt 4831: pre-ship: alpha129: Kestrel own video player can now use the sharper picture
  31aaa342 ckpt 4830: alpha128 gated+pushed; android.yml dispatched ONCE: run 47385728743 (gecko, 
  05eac4cf ckpt 4829: gated kestrel-g-v0.3.0-alpha128 (gecko code 229) and pushed it: handoff self
  0d8bf575 ckpt 4828: PDF1c code written: Prefs.pdfInPage (default off), GeckoEngine tri(pdfjs.dis
  a362b41a ckpt 4827: PDF1 recorded in TASKS: diag review of apexclearing hang; hypothesis = inlin
  9952f0db ckpt 4826: alpha127 RELEASED and RECORDED: android.yml run #329 id 47255678370 green, R
  c2434b49 ckpt 4825: KH1c: alpha127 (gecko code 228) gated by ship.sh (handoff self-test, :core:t
  66ba7dd2 ckpt 4824: gated kestrel-g-v0.3.0-alpha127 (gecko code 228) and pushed it: handoff self
  0e4495f0 ckpt 4823: pre-ship: alpha127: the notification that keeps your page ready now goes awa
```
