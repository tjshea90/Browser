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
