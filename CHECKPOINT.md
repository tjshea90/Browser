# CHECKPOINT 7284 — read me first, then TASKS.md

**Written:** 2026-12-27T01:20:08Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `c300fe8d` (this checkpoint is the commit after it)

## Just done
test kit: an ended app's threads are kept away from the next one's staging folder and let go (one GitHub run failed on that)

## Do this next
second full test run on GitHub, then release alpha174

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/test/kotlin/app/kestrel/core/media/KillKit.kt
     M core/src/test/kotlin/app/kestrel/core/media/StreamEngineKillTest.kt

## Last ten checkpoints
```
  c300fe8d ckpt 7283: version alpha174 (code 275)
  9aa2abca ckpt 7282: VDL1 written up (causes, design, reviews, tests, limits)
  2125920a ckpt 7281: stream-lab script in the repo; ffprobe, ffmpeg and VLC judge 11 stream kinds
  b8935cdb ckpt 7280: lab: the speed comparison runs against alpha173
  74796113 ckpt 7279: VDL1e: permanent tests for the review findings (odd streams, kill, cancel), 
  2be63fc1 ckpt 7278: VDL1e: fixes from two independent reviews (long sound pieces, uneven picture
  f2ac635a ckpt 7277: VDL1e: a full tablet never loses the video while its index is added; courier
  34d5ecb1 ckpt 7276: VDL1e: emulator lab for every kind of web video (lab_suite vdl)
  9c0dec91 ckpt 7275: VDL1d: end-to-end tests of whole downloads (11), playlists and stream looks 
  ef502d23 ckpt 7274: VDL1d: tests for separate sound (SideTrack, 10)
```
