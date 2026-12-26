# CHECKPOINT 7277 — read me first, then TASKS.md

**Written:** 2026-12-26T23:16:29Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `34d5ecb1` (this checkpoint is the commit after it)

## Just done
VDL1e: a full tablet never loses the video while its index is added; courier tests for sound laid in on the phone; a silent single file says 'no sound'

## Do this next
vdl lab + whole test set on GitHub (dispatched), independent review, speed/memory comparison, release alpha174

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/download/Engine.kt
     M core/src/main/kotlin/app/kestrel/core/media/MediaList.kt
     M core/src/main/kotlin/app/kestrel/core/media/Mp4Probe.kt
     M core/src/main/kotlin/app/kestrel/core/media/Mp4Repair.kt
     M core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt
     M core/src/test/kotlin/app/kestrel/core/courier/PhoneBackendTest.kt
     M core/src/test/kotlin/app/kestrel/core/download/EngineTest.kt
     M core/src/test/kotlin/app/kestrel/core/download/Fakes.kt
     M core/src/test/kotlin/app/kestrel/core/media/Mp4ProbeTest.kt
     M core/src/test/kotlin/app/kestrel/core/media/StreamEngineVideoTest.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt
     M tools/emu/soak.py

## Last ten checkpoints
```
  34d5ecb1 ckpt 7276: VDL1e: emulator lab for every kind of web video (lab_suite vdl)
  9c0dec91 ckpt 7275: VDL1d: end-to-end tests of whole downloads (11), playlists and stream looks 
  ef502d23 ckpt 7274: VDL1d: tests for separate sound (SideTrack, 10)
  29c48341 ckpt 7273: VDL1d: tests for the fragmented MP4 writer and the in-place repair (21)
  f7ab196b ckpt 7272: VDL1d: video sheet pairs a silent picture list with the page's sound, DASH a
  afb64ad3 ckpt 7271: VDL1d: StreamEngine writes fragmented streams and separate sound straight in
  45c6e59b ckpt 7267: VDL1d: SideTrack (separate sound laid into the picture's MP4 while both down
  ba0620ae ckpt 7266: VDL1d: Fmp4Demux + FragToMp4 write fragmented streams as plain MP4 (13 layou
  1e9cc399 ckpt 7265: VDL1d: Mp4Mux can carry tracks taken over from another MP4 (RawTrack, own cl
  1d3b8516 ckpt 7264: VDL1a/b reproduced with VLC (research section 1.4), VDL1c other downloaders 
```
