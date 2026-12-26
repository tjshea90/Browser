# CHECKPOINT 7272 — read me first, then TASKS.md

**Written:** 2026-12-26T22:48:34Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `afb64ad3` (this checkpoint is the commit after it)

## Just done
VDL1d: video sheet pairs a silent picture list with the page's sound, DASH any MP4 sound, HLS sound group rules, Fix length button, in-place index for fragmented files, no silent MP4 from the platform converter

## Do this next
unit tests for Fmp4Demux / FragToMp4 / SideTrack / Mp4Repair / engine; gates run on GitHub

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M app/src/main/kotlin/app/kestrel/browser/download/DownloadController.kt
     M app/src/main/kotlin/app/kestrel/browser/ui/DownloadsScreen.kt
     M core/src/main/kotlin/app/kestrel/core/download/Engine.kt
     M core/src/main/kotlin/app/kestrel/core/media/Dash.kt
     M core/src/main/kotlin/app/kestrel/core/media/FragToMp4.kt
     M core/src/main/kotlin/app/kestrel/core/media/Hls.kt
     M core/src/main/kotlin/app/kestrel/core/media/Mp4Mux.kt
     M core/src/main/kotlin/app/kestrel/core/media/Mp4Repair.kt
     M core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt
     M core/src/main/kotlin/app/kestrel/core/media/TsDemux.kt
     M core/src/main/kotlin/app/kestrel/core/media/TsToMp4.kt
     M geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt
     M shared-android/kotlin/app/kestrel/platform/Remuxer.kt
    ?? core/src/main/kotlin/app/kestrel/core/media/StreamTracks.kt

## Last ten checkpoints
```
  afb64ad3 ckpt 7271: VDL1d: StreamEngine writes fragmented streams and separate sound straight in
  45c6e59b ckpt 7267: VDL1d: SideTrack (separate sound laid into the picture's MP4 while both down
  ba0620ae ckpt 7266: VDL1d: Fmp4Demux + FragToMp4 write fragmented streams as plain MP4 (13 layou
  1e9cc399 ckpt 7265: VDL1d: Mp4Mux can carry tracks taken over from another MP4 (RawTrack, own cl
  1d3b8516 ckpt 7264: VDL1a/b reproduced with VLC (research section 1.4), VDL1c other downloaders 
  93806d0d ckpt 7263: VDL1a/b: both causes found in the code, written in research/VDL1_VIDEO_DOWNL
  39896be2 ckpt 7260: VDL1 written into TASKS.md and the private INBOX; findings file research/VDL
  f97c03e4 ckpt 7258: LV1 finished: alpha173 released; extra check of the emulated Android's death
  05f2cd84 ckpt 7257: lab: lv1lab part rest = heavy pages, leave the app, return, screen off, agai
  e45dca83 ckpt 7256: RELEASED kestrel-g-v0.3.0-alpha173 (code 274, run 51930774864), recorded; HA
```
