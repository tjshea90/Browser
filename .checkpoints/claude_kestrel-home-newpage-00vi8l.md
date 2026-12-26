# CHECKPOINT 7255 — read me first, then TASKS.md

**Written:** 2026-12-26T09:51:29Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-00vi8l` · **builds on:** `97df168a` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha173 (code 274): version set, whole test set and all labs green on the app code of b776463d, research section 7, TASKS, HANDOFF; the release build is dispatched next

## Do this next
check the release run (app=gecko, full_build=true) and the Release with its APK, then: bash tools/record-release.sh kestrel-g-v0.3.0-alpha173 with the note in the run; NEVER dispatch it twice

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M HANDOFF.md
     M TASKS.md
     M geckoapp/build.gradle.kts
     M geckoapp/src/main/assets/kestrel-shields/manifest.json
     M research/LV1_LEAVE_STOPS_2026-12-25.md

## Last ten checkpoints
```
  97df168a ckpt 7254: lab daily: when the typed address does not load it prints what the app wrote
  14c07a5d ckpt 7253: lab lv1: every page has its own web font address (it came from the cache); a
  b776463d ckpt 7252: LV1: a page with a missing style or script is loaded again on Back also when
  2c776599 ckpt 7251: LV1: a web font that a stop cut counts as missing (lab: it stayed in error f
  c90ee037 ckpt 7250: LV1 third review: pictures with srcset, photos over placeholders and a scrip
  eeae7677 ckpt 7249: LV1: Kestrel closed completely stops every page at once (stopAllLoads), it u
  b08bad49 ckpt 7248: LV1: pictures that a stop leaves stuck are all found again (cut with a size,
  c12fdf5e ckpt 7247: LV1 after the second separate review: the old page is no longer woken before
  a30a3286 ckpt 7246: lab lv1: tells the 16 MB memory fault of the emulated Android (it starts And
  3747d3b0 ckpt 7245: LV1 taken over from the cut-off session (branch h7w3rd, tip 7b0397c6, all it
```
