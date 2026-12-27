# CHECKPOINT 7288 — read me first, then TASKS.md

**Written:** 2026-12-27T01:32:34Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `cb714441` (this checkpoint is the commit after it)

## Just done
VDL1: separate sound was lost when advertising in front of the film was left out (the two reviews' fixes together did that; found by a last sweep before the release, release run 52038174003 cancelled before it built anything); fixed with a test

## Do this next
run the reviewers' other probes on the final code, tests on GitHub, then ONE new release run for alpha174 (no tag exists yet)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt
     M core/src/test/kotlin/app/kestrel/core/media/StreamEngineKillTest.kt

## Last ten checkpoints
```
  cb714441 ckpt 7287: gated kestrel-g-v0.3.0-alpha174 (code 275): handoff self-test 119/119, whole
  69a62af8 ckpt 7286: speed and memory comparison with alpha173 written down: same
  a7234172 ckpt 7285: HANDOFF, ARCHITECTURE and MP4_MUX describe VDL1
  535c2e43 ckpt 7284: test kit: an ended app's threads are kept away from the next one's staging f
  c300fe8d ckpt 7283: version alpha174 (code 275)
  9aa2abca ckpt 7282: VDL1 written up (causes, design, reviews, tests, limits)
  2125920a ckpt 7281: stream-lab script in the repo; ffprobe, ffmpeg and VLC judge 11 stream kinds
  b8935cdb ckpt 7280: lab: the speed comparison runs against alpha173
  74796113 ckpt 7279: VDL1e: permanent tests for the review findings (odd streams, kill, cancel), 
  2be63fc1 ckpt 7278: VDL1e: fixes from two independent reviews (long sound pieces, uneven picture
```
