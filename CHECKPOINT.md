# CHECKPOINT 3677 — read me first, then TASKS.md

**Written:** 2026-11-28T21:37:59Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/compassionate-lamport-ey0kf2` · **builds on:** `d5e06934` (this checkpoint is the commit after it)

## Just done
CLR1+CLR2 core+app+gecko code compiles and core tests pass (core KeepSites + ClearDataFlow with fakes, ClearDataPanel, History 'Clear data' button, Settings row opens it, Gecko per-site clear via GeckoSiteClearer + ProfileSites reading the profile folder, clear-on-exit keeps saved sites; WebView build gets the panel without the keep list); KPV1 MiniNav typedPrivate latch + strip hint added (not yet tested)

## Do this next
1) write app tests: MiniNavTest private latch (word typed in private tab then tab switched to regular is not learned; same in regular is learned) + ClearDataPanel Robolectric test + ListPanel Clear data button; 2) run :app:testDebugUnitTest, :geckoapp compile, lint; 3) verify Gecko profile layout (files/mozilla/*.default/storage/default + cookies.sqlite) on the emulator or document as unproven; 4) research/CLEAR_DATA_KEEP_SITES.md + ND7 doc + fps30/fontations catalog fixes; 5) ship alpha118

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  c8129331 ckpt 3653: wrote the owner's four 2026-11-28 requests into TASKS.md (ND7 diag+autotune 
  6d686bca ckpt 3620: KBR40d DONE: Kestrel G alpha117 released and recorded (https://github.com/tj
  30c7bb83 ckpt 3616: keyboard link: the Kestrel keyboard engine is Swoop 0.7.0-alpha18 now (pin 0
  91b65b71 ckpt 3615: Browser CLAUDE.md now says the keyboard engine, word list and shape network 
  95c93622 ckpt 3613: fix for ckpt 3611 (which recorded its fast self-test RED): the built-in exte
  47142699 ckpt 3611: keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): t
  b2dc6b3f ckpt 3609: alpha116 (gecko code 217) gated green by ship.sh and DISPATCHED: android.yml
  7de7dd59 ckpt 3608: gated kestrel-g-v0.3.0-alpha116 (gecko code 217) and pushed it: handoff self
  72c084f5 ckpt 3606: pre-ship: alpha116: a small follow-up to alpha115 (alpha115, with the Proton
  6a134cd1 ckpt 3604: ND6a-B/C in the tree (not released): Downloads screen 'Stopped' heading for 
```

(23 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
