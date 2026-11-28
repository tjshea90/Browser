# CHECKPOINT 3653 — read me first, then TASKS.md

**Written:** 2026-11-28T21:25:29Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/compassionate-lamport-ey0kf2` · **builds on:** `629c2d9e` (this checkpoint is the commit after it)

## Just done
wrote the owner's four 2026-11-28 requests into TASKS.md (ND7 diag+autotune review, KPV1 keyboard never learns in private tabs, CLR1 keep-important-sites when clearing data, CLR2 clear-all button in History) and claimed them; read both digests (diag newest 07:56Z alpha114; Auto-tune run2 alpha117 nothing proven better, fps30 REJECT twice, fontations FAILED, hw1 rejected by +99MB memory guard); found the keyboard already has learnAllowed()/navPrivateTab()/IME flag in MiniNav

## Do this next
KPV1a: audit MiniNav learning paths for a gap (typed in private then tab switch before confirmGlide/learnFromText); CLR1a: research how GeckoView can clear all except kept sites (StorageController, extension cookies/browsingData), write research/CLEAR_DATA_KEEP_SITES.md; ND7: write research/ND7_DIAG_AUTOTUNE_2026-11-28.md and fix fps30/fontations in core optimizer Catalog

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  6d686bca ckpt 3620: KBR40d DONE: Kestrel G alpha117 released and recorded (https://github.com/tj
  30c7bb83 ckpt 3616: keyboard link: the Kestrel keyboard engine is Swoop 0.7.0-alpha18 now (pin 0
  91b65b71 ckpt 3615: Browser CLAUDE.md now says the keyboard engine, word list and shape network 
  95c93622 ckpt 3613: fix for ckpt 3611 (which recorded its fast self-test RED): the built-in exte
  47142699 ckpt 3611: keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): t
  b2dc6b3f ckpt 3609: alpha116 (gecko code 217) gated green by ship.sh and DISPATCHED: android.yml
  7de7dd59 ckpt 3608: gated kestrel-g-v0.3.0-alpha116 (gecko code 217) and pushed it: handoff self
  72c084f5 ckpt 3606: pre-ship: alpha116: a small follow-up to alpha115 (alpha115, with the Proton
  6a134cd1 ckpt 3604: ND6a-B/C in the tree (not released): Downloads screen 'Stopped' heading for 
  ce3957d6 ckpt 3600: alpha115 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha115 (gecko code 216, r
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
