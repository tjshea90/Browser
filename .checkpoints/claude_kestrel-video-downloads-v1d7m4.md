# CHECKPOINT 7267 — read me first, then TASKS.md

**Written:** 2026-12-26T22:33:59Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `ba0620ae` (this checkpoint is the commit after it)

## Just done
VDL1d: SideTrack (separate sound laid into the picture's MP4 while both download; sync equals ffmpeg's), Mp4Repair (in-place repair), all lab layouts pass

## Do this next
wire FragToMp4 / SideTrack / Mp4Repair into StreamEngine (decideMux for mp4, init sections, companion unpublished, finish), then unit tests

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/media/Fmp4Demux.kt
     M core/src/main/kotlin/app/kestrel/core/media/FragToMp4.kt
     M core/src/main/kotlin/app/kestrel/core/media/TsToMp4.kt
     M core/src/test/kotlin/app/kestrel/core/media/FragLabTmp.kt
    ?? core/src/main/kotlin/app/kestrel/core/media/Mp4Repair.kt
    ?? core/src/main/kotlin/app/kestrel/core/media/SideTrack.kt
    ?? core/src/main/kotlin/app/kestrel/core/media/SoundEs.kt

## Last ten checkpoints
```
  ba0620ae ckpt 7266: VDL1d: Fmp4Demux + FragToMp4 write fragmented streams as plain MP4 (13 layou
  1e9cc399 ckpt 7265: VDL1d: Mp4Mux can carry tracks taken over from another MP4 (RawTrack, own cl
  1d3b8516 ckpt 7264: VDL1a/b reproduced with VLC (research section 1.4), VDL1c other downloaders 
  93806d0d ckpt 7263: VDL1a/b: both causes found in the code, written in research/VDL1_VIDEO_DOWNL
  39896be2 ckpt 7260: VDL1 written into TASKS.md and the private INBOX; findings file research/VDL
  f97c03e4 ckpt 7258: LV1 finished: alpha173 released; extra check of the emulated Android's death
  05f2cd84 ckpt 7257: lab: lv1lab part rest = heavy pages, leave the app, return, screen off, agai
  e45dca83 ckpt 7256: RELEASED kestrel-g-v0.3.0-alpha173 (code 274, run 51930774864), recorded; HA
  0381c46a ckpt 7255: gated kestrel-g-v0.3.0-alpha173 (code 274): version set, whole test set and 
  97df168a ckpt 7254: lab daily: when the typed address does not load it prints what the app wrote
```
