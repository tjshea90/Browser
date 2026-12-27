# CHECKPOINT 7289 — read me first, then TASKS.md

**Written:** 2026-12-27T01:40:11Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-video-downloads-v1d7m4` · **builds on:** `32471cd0` (this checkpoint is the commit after it)

## Just done
176 random film + sound pairs with advertising, other formats and kills through the engine: right (two leave an empty pending file after a kill in the first milliseconds, older behaviour). Second release run for alpha174 dispatched (the first was cancelled in its tests, nothing was published)

## Do this next
wait for the android.yml run app=gecko; green: bash tools/record-release.sh kestrel-g-v0.3.0-alpha174, tick VDL1e and VDL1f, HANDOFF. NEVER dispatch alpha174 again once the Release exists

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  32471cd0 ckpt 7288: VDL1: separate sound was lost when advertising in front of the film was left
  cb714441 ckpt 7287: gated kestrel-g-v0.3.0-alpha174 (code 275): handoff self-test 119/119, whole
  69a62af8 ckpt 7286: speed and memory comparison with alpha173 written down: same
  a7234172 ckpt 7285: HANDOFF, ARCHITECTURE and MP4_MUX describe VDL1
  535c2e43 ckpt 7284: test kit: an ended app's threads are kept away from the next one's staging f
  c300fe8d ckpt 7283: version alpha174 (code 275)
  9aa2abca ckpt 7282: VDL1 written up (causes, design, reviews, tests, limits)
  2125920a ckpt 7281: stream-lab script in the repo; ffprobe, ffmpeg and VLC judge 11 stream kinds
  b8935cdb ckpt 7280: lab: the speed comparison runs against alpha173
  74796113 ckpt 7279: VDL1e: permanent tests for the review findings (odd streams, kill, cancel), 
```
