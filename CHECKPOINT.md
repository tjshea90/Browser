# CHECKPOINT 7275 — read me first, then TASKS.md

**Written:** 2026-12-26T22:59:28Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `ef502d23` (this checkpoint is the commit after it)

## Just done
VDL1d: end-to-end tests of whole downloads (11), playlists and stream looks (6), private-data sound

## Do this next
full core suite, progressive .mp4 repair test, courier + rules check, GitHub gates

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt
     M core/src/main/kotlin/app/kestrel/core/media/StreamTracks.kt
     M core/src/test/kotlin/app/kestrel/core/media/TsDemuxTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/media/StreamEngineVideoTest.kt
    ?? core/src/test/kotlin/app/kestrel/core/media/StreamTracksTest.kt

## Last ten checkpoints
```
  ef502d23 ckpt 7274: VDL1d: tests for separate sound (SideTrack, 10)
  29c48341 ckpt 7273: VDL1d: tests for the fragmented MP4 writer and the in-place repair (21)
  f7ab196b ckpt 7272: VDL1d: video sheet pairs a silent picture list with the page's sound, DASH a
  afb64ad3 ckpt 7271: VDL1d: StreamEngine writes fragmented streams and separate sound straight in
  45c6e59b ckpt 7267: VDL1d: SideTrack (separate sound laid into the picture's MP4 while both down
  ba0620ae ckpt 7266: VDL1d: Fmp4Demux + FragToMp4 write fragmented streams as plain MP4 (13 layou
  1e9cc399 ckpt 7265: VDL1d: Mp4Mux can carry tracks taken over from another MP4 (RawTrack, own cl
  1d3b8516 ckpt 7264: VDL1a/b reproduced with VLC (research section 1.4), VDL1c other downloaders 
  93806d0d ckpt 7263: VDL1a/b: both causes found in the code, written in research/VDL1_VIDEO_DOWNL
  39896be2 ckpt 7260: VDL1 written into TASKS.md and the private INBOX; findings file research/VDL
```
