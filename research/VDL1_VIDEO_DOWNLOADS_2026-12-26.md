# VDL1 - Video downloads that show their length, seek and have sound (2026-12-26)

Branch `claude/kestrel-video-downloads-v1d7m4`, from alpha173 (`f97c03e4`). Task list: TASKS.md VDL1.
The owner's site and titles are only in the PRIVATE INBOX.md. All test streams here are self-made (ffmpeg test pictures and tones).

## 1. Findings (filled in as they come)

### 1.1 What the uploads say
The private diagnostics (newest upload 2026-12-26 18:32Z, alpha173) were written BEFORE the owner's report, so neither download is in them. They do say: free storage 1131 to 1444 MB that day.

### 1.2 Length 0:00 and bad seeking: cause in the code
`StreamEngine` writes a transport-stream (TS) video as a proper MP4 (`TsToMp4` + `Mp4Mux`), but a stream whose parts are fragmented MP4 (HLS with `#EXT-X-MAP`, every DASH stream) is only JOINED: init section, then
`moof`+`mdat`, `moof`+`mdat` ... The init section's `mvhd` / `mdhd` durations are 0 in such streams (the length lives in the playlist, which the file does not carry) and there is no index (`sidx` / `mfra`) of where a time is.
MP4_MUX.md section 9 had this as "STILL OPEN (nothing the owner has reported depends on it)". Now it does. A plain file a site serves as fragmented MP4 has the same fault.

### 1.3 No sound: the ways the code can lose it without a word (or with one nobody sees)
1. `Remuxer.merge` (picture and sound in separate playlists, joined at the end by Android's MediaMuxer) refuses when there is less free room than the whole video again (the tablet had about 1.1 to 1.4 GB free), or when the sound is
   not AAC (E-AC-3, AC-3, Opus, MP3). Then "X (picture).mp4" WITHOUT sound and "X (sound).m4a" stay as two downloads.
2. `VideoFlow.dashReady`: a manifest whose sound is not AAC in MP4 gives `sound = null` and the picture is saved alone, no message.
3. `Remuxer.convertWhole`: Android's TS reader does not list sound it does not know (AAC in LATM, Opus, DTS); the `.ts` is converted to a silent `.mp4` and the `.ts` (which had the sound) is DELETED.
4. `TsDemux.parsePmt`: E-AC-3 / Opus / DTS carried as private data (stream type 0x06 with descriptor 0x7A, 0x7B or a registration) counts as "no sound" and the MP4 is written without it.
5. A page that hands its player the picture's own playlist (the master never crosses the network, or was not read): the row is a video-only playlist, saved without its sound.
6. `TsToMp4`: sound that only appears after the first segment (no discontinuity tag) is dropped for the whole film.

### 1.4 Both faults reproduced (2026-12-26, alpha173 engine code, self-made 40 s streams, real files opened in VLC 3.0.20)
| Stream | Saved as | File says | VLC shows | Sound tracks |
| :- | :- | :- | :- | :- |
| HLS, TS parts, picture + sound together | plain MP4 | 40.02 s | 40.02 s | 1 |
| HLS, fMP4 parts, together | joined fragments (52 boxes) | **0.00 s** | **0.00 s**, plays | 1 |
| HLS, fMP4 H.265 | joined fragments | **0.00 s** | **0.00 s** | 1 |
| HLS, fMP4, sound apart (AAC / E-AC-3), merge refused | "(picture).mp4" | **0.00 s** | **0.00 s** | **0** |
| HLS, TS, sound apart, merge refused | "(picture).mp4" | 40.00 s | 40.00 s | **0** |
| DASH, sound AAC / Opus, merge refused | "(picture).mp4" | **0.00 s** | **0.00 s** | **0** |
| HLS, TS with Opus sound | plain MP4, no message | 16.02 s | 16.02 s | **0** |

Exactly the owner's two reports: "0:00 ... although it played well" and "the video was fine but there was no sound".
Lab: `core/src/test/.../StreamLabTest.kt` + `tools/stream-lab.sh`.

### 1.5 How others do it (read 2026-12-26; nothing copied)
- **yt-dlp** 2026.12.12 (public domain, Unlicense): joins HLS parts, then ALWAYS runs ffmpeg over the result: `FFmpegFixupM3u8PP` (`-c copy -f mp4 -bsf:a aac_adtstoasc`), `FFmpegFixupM4aPP` ("writing DASH m4a. Only some players support
  this container"), `FFmpegFixupDuplicateMoovPP`; separate picture and sound go through `FFmpegMergerPP` (`-c copy -map i:v:0 -map j:a:0`): one plain MP4, any codec the container holds, interleaved.
- **NewPipe** (GPL-3, so read for the idea only): `Mp4DashReader` + `Mp4FromDashWriter` / `Mp4FromDashMuxer`, `M4aNoDash`: turns fragmented DASH files into a plain MP4 with its own small writer, picture and sound chunks alternating.
- **SuperX Video Downloader** (GPL-3, see VIDEO_DOWNLOADER.md 1.2): ffmpeg `-c copy -movflags +faststart`.
Common to all: never leave joined fragments behind, and put the sound in whatever its codec. Kestrel has no ffmpeg (no native code), so its own writer has to do the same.

## 2. Design
- **One writer for everything that can be an MP4.** `Mp4Mux` learns verbatim sample entries and any time scale (the TS path must stay byte-identical: test). New `Fmp4Demux` (fragmented MP4 reader) and `FragToMp4` (same contract as
  `TsToMp4`: beginSegment / feed / endSegment / checkpoint / recover / finish, same journal, same run rules). A fragmented stream is then written as a plain MP4 WHILE it downloads: no second copy, no wait at the end.
- **Sound in its own playlist goes into the same file while it downloads** (`SideAudio`): the hidden sound job still saves its own small file; after every picture segment the picture job reads what is there and lays it next to the picture
  (interleaved). No second copy of the film, any sound the MP4 can carry (AAC, AC-3, E-AC-3, MP3, Opus, FLAC). Android's own merge stays as the fallback.
- **Existing fragmented files** are repaired IN PLACE: a new `moov` is appended and the old one's header becomes one big `mdat` header (16 bytes): no copy, seconds.
- Copy-protected fragments (`encv` / `enca`) fail with the DRM message instead of leaving a file that cannot play.
- Every other way sound got lost (1.3) gets its own fix and test; what cannot be saved with sound says so before and after.

## 3. What was built (released with alpha174)
- `core/media/Fmp4Demux.kt` (reader of fragmented MP4), `FragToMp4.kt` (writes the plain MP4 while the parts arrive; same journal and run rules as `TsToMp4`), `Mp4Mux.kt` (verbatim sample entries, any clock, `lastLength`),
  `SoundEs.kt` + `SideTrack.kt` (separate sound of any kind an MP4 can hold is laid into the picture's file while both arrive), `StreamTracks.kt` (what a list carries: picture, sound, both), `Mp4Repair.kt` (length and index put into
  an existing file in place; the old bytes stay untouched, nothing is copied).
- `StreamEngine.kt`: the hidden sound job stays unpublished until its film is done; Retry after a failure keeps the sound (cause (h), found later: the sound was thrown away with the failed picture, so Retry saved a silent film);
  `Action.FIX_VIDEO` ("Fix length" in Downloads) for finished files of older versions; a plain fragmented file is indexed when it is done (`Engine.addIndex`).
- `VideoFlow.kt`: lists are looked into before they are offered (a bare picture list is paired with the sound list of the same length); a quick tap waits up to 6 s for that look; silent lists say so.
- Android's own MediaMuxer stays as the fallback for what the writer cannot take.

## 4. Two independent reviews (2026-12-26), all findings fixed with a test
Writer: sound-only files in pieces of 10 s lost half their sound; a still picture at a border stretched the film; an untagged clock restart lost or shifted separate sound; short runs of bare AAC; one damaged sound part ended the
sound; an untagged second `EXT-X-MAP` cost the rest of the film; a 60-byte hostile `trun` blocked the app for a minute; private-data sound listed before AAC took its place (transport streams).
Engine: the app ended in the last second fetched the whole film again over the finished file; Cancel in the last second left a film without its last sound (found by the new test); a paused and resumed pair could hang in
"Finishing" for ever, holding the CPU and Wi-Fi locks (older fault, a battery leak); the hidden sound of a FAILED film downloaded by itself; a sound file Android had cleared away was not fetched again.
Together: the two sets of fixes, each right by itself, lost ALL separate sound when advertising in FRONT of the film was left out by both lists (the first border of the sound's file was counted as a second stretch). Found by running every
probe of both reviews again on the final code, after the first release run had started; that run was cancelled in its tests. Lesson: rerun the reviewers' probes after merging their fixes. `StreamEnginePairsTest` puts films together at random
(540 tried before the release, all right).
Tests: `OddStreamsTest`, `StreamEngineKillTest` (+ `KillKit.kt`: the app is ended, or Cancel pressed, at every touch of the disk), additions in `StreamEngineVideoTest`, `TsDemuxTest`.

## 5. What was tested
- JVM: `FragToMp4Test`, `SideTrackTest`, `StreamTracksTest`, `StreamEngineVideoTest`, `OddStreamsTest`, `StreamEngineKillTest` and the whole old set (GitHub `lab_suite=tests`).
- Real tools: 11 kinds of self-made streams through the engine (`tools/stream-lab.sh`), judged by ffprobe, a full ffmpeg decode and VLC 3.0.20: length right, seeks to the middle, one sound track, no error.
- The real app on an Android 10 emulator: `lab_suite=vdl` (`tools/sitelab/vdlkinds.py`): 9 kinds of pages, the file pulled off the device and judged by ffprobe / ffmpeg: 9 of 9 whole. `vs`: 9 of 9 scenes.
- Ordinary transport streams: byte-identical to alpha173's output for 17 kinds; 2,000 random mixes differ only where a stream was damaged or its sound came late (each time more is saved).
- Cost: a 3 hour film (259,200 pictures, 507,600 sound frames): 0.1 to 0.25 s of processor time in all on this machine, 17 MB of memory for its tables. No second copy of the film on the tablet, no wait at the end.
- The browser itself against alpha173 (`lab_suite=reg`, run 52035359030, three rounds, medians): cold start 1601 / 1599 ms, page of 300 scripts 1028 / 1036 ms, tab switch 47 / 48 ms, processor time per page 1390 + 505 / 1428 + 510 ms (new / old).
  Memory 576 / 568 MB with 26 MB between two runs of the SAME code (nothing of this change runs before a video is found). Repeated with four rounds (run 52037882765, a slower runner): memory 554 / 579 MB, cold start 2121 / 2127 ms, warm 1990 / 2088 ms,
  switch to a live tab 65 / 59 ms, to a sleeping one 171 / 133 ms (143 / 145 in the first run): the differences change sides between the two runs, so no change is measured either way. `dm` (download list at start): 5 of 5.
- The app ended at every touch of the disk, paused, cancelled, network off, disk full (reviewer's sweeps, about 1,500 runs on the final code): always the whole film or nothing. Left: ended within the first milliseconds of a new download, an empty
  pending file can stay until Android clears it (older behaviour).
- NOT tested: the owner's tablet itself, and the two videos of the report (they were not opened).

## 6. Known limits
Copy-protected video (refused with a message), live streams, DASH in several periods, WebM sound with an MP4 picture (kept as two files, the row says so), DTS / AC-4 / Opus inside a transport stream (kept as `.ts`, plays in VLC),
advertising that only the sound's list carries, "Fix length" keeps the first language of a file with two. A video saved WITHOUT sound by an older version has no sound to restore: it has to be downloaded again.
