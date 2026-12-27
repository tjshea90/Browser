# CHECKPOINT 7279 — read me first, then TASKS.md

**Written:** 2026-12-27T01:01:46Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `2be63fc1` (this checkpoint is the commit after it)

## Just done
VDL1e: permanent tests for the review findings (odd streams, kill, cancel), a cancel during the last second really cancels, the last picture's own length; simulated tablet: 9 of 9 kinds saved whole with length and sound

## Do this next
final labs on GitHub (tests, vdl, reg, dm), then release alpha174

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/media/FragToMp4.kt
     M core/src/main/kotlin/app/kestrel/core/media/Mp4Mux.kt
     M core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt
     M core/src/test/kotlin/app/kestrel/core/media/StreamEngineVideoTest.kt
     M core/src/test/kotlin/app/kestrel/core/media/TsDemuxTest.kt
     M tools/sitelab/vdlkinds.py
    ?? core/src/test/kotlin/app/kestrel/core/media/KillKit.kt
    ?? core/src/test/kotlin/app/kestrel/core/media/OddStreamsTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/media/StreamEngineKillTest.kt

## Last ten checkpoints
```
  2be63fc1 ckpt 7278: VDL1e: fixes from two independent reviews (long sound pieces, uneven picture
  f2ac635a ckpt 7277: VDL1e: a full tablet never loses the video while its index is added; courier
  34d5ecb1 ckpt 7276: VDL1e: emulator lab for every kind of web video (lab_suite vdl)
  9c0dec91 ckpt 7275: VDL1d: end-to-end tests of whole downloads (11), playlists and stream looks 
  ef502d23 ckpt 7274: VDL1d: tests for separate sound (SideTrack, 10)
  29c48341 ckpt 7273: VDL1d: tests for the fragmented MP4 writer and the in-place repair (21)
  f7ab196b ckpt 7272: VDL1d: video sheet pairs a silent picture list with the page's sound, DASH a
  afb64ad3 ckpt 7271: VDL1d: StreamEngine writes fragmented streams and separate sound straight in
  45c6e59b ckpt 7267: VDL1d: SideTrack (separate sound laid into the picture's MP4 while both down
  ba0620ae ckpt 7266: VDL1d: Fmp4Demux + FragToMp4 write fragmented streams as plain MP4 (13 layou
```
