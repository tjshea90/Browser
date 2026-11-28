# CHECKPOINT 3613 — read me first, then TASKS.md

**Written:** 2026-11-28T15:35:48Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/bold-knuth-nn3ywo` · **builds on:** `46e37b5f` (this checkpoint is the commit after it)

## Just done
fix for ckpt 3611 (which recorded its fast self-test RED): the built-in extension's manifest version must equal 1.0.<gecko versionCode>: geckoapp/src/main/assets/kestrel-shields/manifest.json 1.0.217 -> 1.0.218 with the alpha117 bump; tools/test_handoff.sh 100 passed 0 failed again. Everything else of ckpt 3611 stands (keyboard link R40-6, engine pin f4f0a89)

## Do this next
next: dispatch android.yml on THIS branch (claude/bold-knuth-nn3ywo): app=gecko full_build=true note=<the alpha117 note in the Keyboard repo CHECKPOINT>; wait; get_release_by_tag kestrel-g-v0.3.0-alpha117; bash tools/record-release.sh kestrel-g-v0.3.0-alpha117 <same note>; never while another session ships

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  47142699 ckpt 3611: keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): t
  b2dc6b3f ckpt 3609: alpha116 (gecko code 217) gated green by ship.sh and DISPATCHED: android.yml
  7de7dd59 ckpt 3608: gated kestrel-g-v0.3.0-alpha116 (gecko code 217) and pushed it: handoff self
  72c084f5 ckpt 3606: pre-ship: alpha116: a small follow-up to alpha115 (alpha115, with the Proton
  6a134cd1 ckpt 3604: ND6a-B/C in the tree (not released): Downloads screen 'Stopped' heading for 
  ce3957d6 ckpt 3600: alpha115 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha115 (gecko code 216, r
  0ae06bdc ckpt 3594: ND6a-A DONE in the tree (not released): Engine.Listener.onFailed(DownloadVie
  439bcc1b ckpt 3589: alpha115 (gecko code 216) gated green by ship.sh and DISPATCHED: android.yml
  aae77d3c ckpt 3588: gated kestrel-g-v0.3.0-alpha115 (gecko code 216) and pushed it: handoff self
  165f5255 ckpt 3586: pre-ship: alpha115: downloads that a page makes itself, like Proton Drive, n
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
