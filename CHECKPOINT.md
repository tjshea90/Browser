# CHECKPOINT 7287 — read me first, then TASKS.md

**Written:** 2026-12-27T01:28:55Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `69a62af8` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha174 (code 275): handoff self-test 119/119, whole test set green on GitHub (run 52035354831), labs vdl 9/9, vs 9/9, dm 5/5, reg same speed. Release build being dispatched now

## Do this next
wait for the android.yml run with app=gecko; when green: bash tools/record-release.sh kestrel-g-v0.3.0-alpha174, tick VDL1e and VDL1f, HANDOFF. NEVER dispatch alpha174 twice

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  69a62af8 ckpt 7286: speed and memory comparison with alpha173 written down: same
  a7234172 ckpt 7285: HANDOFF, ARCHITECTURE and MP4_MUX describe VDL1
  535c2e43 ckpt 7284: test kit: an ended app's threads are kept away from the next one's staging f
  c300fe8d ckpt 7283: version alpha174 (code 275)
  9aa2abca ckpt 7282: VDL1 written up (causes, design, reviews, tests, limits)
  2125920a ckpt 7281: stream-lab script in the repo; ffprobe, ffmpeg and VLC judge 11 stream kinds
  b8935cdb ckpt 7280: lab: the speed comparison runs against alpha173
  74796113 ckpt 7279: VDL1e: permanent tests for the review findings (odd streams, kill, cancel), 
  2be63fc1 ckpt 7278: VDL1e: fixes from two independent reviews (long sound pieces, uneven picture
  f2ac635a ckpt 7277: VDL1e: a full tablet never loses the video while its index is added; courier
```
