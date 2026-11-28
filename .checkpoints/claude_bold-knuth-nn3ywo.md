# CHECKPOINT 3615 — read me first, then TASKS.md

**Written:** 2026-11-28T15:39:30Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/bold-knuth-nn3ywo` · **builds on:** `7d8189d6` (this checkpoint is the commit after it)

## Just done
Browser CLAUDE.md now says the keyboard engine, word list and shape network under core/.../input and geckoapp/.../glide are a vendored COPY of the Swoop repo (never edit; tools/sync-browser.sh in the Keyboard repo or tools/sync-keyboard-core.sh brings them in; MiniNav is ours; one learning rule core GlideLearning). Browser alpha117 build is running: android.yml run 46160819337

## Do this next
next: wait for run 46160819337; get_release_by_tag kestrel-g-v0.3.0-alpha117; bash tools/record-release.sh kestrel-g-v0.3.0-alpha117 with the note from the Keyboard repo scratchpad/browser-note.txt (same text as the dispatch)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  95c93622 ckpt 3613: fix for ckpt 3611 (which recorded its fast self-test RED): the built-in exte
  47142699 ckpt 3611: keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): t
  b2dc6b3f ckpt 3609: alpha116 (gecko code 217) gated green by ship.sh and DISPATCHED: android.yml
  7de7dd59 ckpt 3608: gated kestrel-g-v0.3.0-alpha116 (gecko code 217) and pushed it: handoff self
  72c084f5 ckpt 3606: pre-ship: alpha116: a small follow-up to alpha115 (alpha115, with the Proton
  6a134cd1 ckpt 3604: ND6a-B/C in the tree (not released): Downloads screen 'Stopped' heading for 
  ce3957d6 ckpt 3600: alpha115 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha115 (gecko code 216, r
  0ae06bdc ckpt 3594: ND6a-A DONE in the tree (not released): Engine.Listener.onFailed(DownloadVie
  439bcc1b ckpt 3589: alpha115 (gecko code 216) gated green by ship.sh and DISPATCHED: android.yml
  aae77d3c ckpt 3588: gated kestrel-g-v0.3.0-alpha115 (gecko code 216) and pushed it: handoff self
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
