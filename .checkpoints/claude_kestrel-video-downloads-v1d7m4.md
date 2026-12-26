# CHECKPOINT 7263 — read me first, then TASKS.md

**Written:** 2026-12-26T22:08:38Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `6ea96215` (this checkpoint is the commit after it)

## Just done
VDL1a/b: both causes found in the code, written in research/VDL1_VIDEO_DOWNLOADS_2026-12-26.md section 1; design in section 2

## Do this next
reproduce on self-made streams: opt-in lab test core/src/test/.../StreamLabTest.kt (KESTREL_STREAMLAB=<dir>), then build Mp4Mux extension + Fmp4Demux + FragToMp4 + SideAudio

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M research/VDL1_VIDEO_DOWNLOADS_2026-12-26.md

## Last ten checkpoints
```
  39896be2 ckpt 7260: VDL1 written into TASKS.md and the private INBOX; findings file research/VDL
  f97c03e4 ckpt 7258: LV1 finished: alpha173 released; extra check of the emulated Android's death
  05f2cd84 ckpt 7257: lab: lv1lab part rest = heavy pages, leave the app, return, screen off, agai
  e45dca83 ckpt 7256: RELEASED kestrel-g-v0.3.0-alpha173 (code 274, run 51930774864), recorded; HA
  0381c46a ckpt 7255: gated kestrel-g-v0.3.0-alpha173 (code 274): version set, whole test set and 
  97df168a ckpt 7254: lab daily: when the typed address does not load it prints what the app wrote
  14c07a5d ckpt 7253: lab lv1: every page has its own web font address (it came from the cache); a
  b776463d ckpt 7252: LV1: a page with a missing style or script is loaded again on Back also when
  2c776599 ckpt 7251: LV1: a web font that a stop cut counts as missing (lab: it stayed in error f
  c90ee037 ckpt 7250: LV1 third review: pictures with srcset, photos over placeholders and a scrip
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
