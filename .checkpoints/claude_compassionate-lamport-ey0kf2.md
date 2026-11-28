# CHECKPOINT 3688 — read me first, then TASKS.md

**Written:** 2026-11-28T21:51:07Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/compassionate-lamport-ey0kf2` · **builds on:** `9f4d4165` (this checkpoint is the commit after it)

## Just done
KPV1: MiniNav typedPrivate latch + strip hint + 4 tests (green); CLR1/CLR2: core KeepSites + ClearDataFlow + tests, ClearDataPanel + ListPanel Clear data button + tests, Gecko ProfileSites/GeckoSiteClearer/BrowserActivity wiring, WebView build panel without keep list; ND7: fps30+fontations retired from Auto-tune catalog; research/CLEAR_DATA_KEEP_SITES.md + research/ND7_DIAG_AUTOTUNE_2026-11-28.md + PRIVATE_TABS addendum written; full :core:test :app:testDebugUnitTest + :geckoapp compile green before the last small edits (partial-list note, log layer storage)

## Do this next
wait for full2.log EXIT (core tests + ClearDataPanelTest + lintDebug + gecko compile) then: tick ND7/KPV1/CLR1/CLR2 boxes in TASKS.md with evidence, bump geckoapp/build.gradle.kts to code 219 alpha118, bash tools/sync-ext-version.sh, write docs/handoff/ALPHA118_RELEASE_NOTE.txt, bash ship.sh gecko with the note, dispatch android.yml app=gecko full_build=true, wait, record-release

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  4b53309a ckpt 3677: CLR1+CLR2 core+app+gecko code compiles and core tests pass (core KeepSites +
  c8129331 ckpt 3653: wrote the owner's four 2026-11-28 requests into TASKS.md (ND7 diag+autotune 
  6d686bca ckpt 3620: KBR40d DONE: Kestrel G alpha117 released and recorded (https://github.com/tj
  30c7bb83 ckpt 3616: keyboard link: the Kestrel keyboard engine is Swoop 0.7.0-alpha18 now (pin 0
  91b65b71 ckpt 3615: Browser CLAUDE.md now says the keyboard engine, word list and shape network 
  95c93622 ckpt 3613: fix for ckpt 3611 (which recorded its fast self-test RED): the built-in exte
  47142699 ckpt 3611: keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): t
  b2dc6b3f ckpt 3609: alpha116 (gecko code 217) gated green by ship.sh and DISPATCHED: android.yml
  7de7dd59 ckpt 3608: gated kestrel-g-v0.3.0-alpha116 (gecko code 217) and pushed it: handoff self
  72c084f5 ckpt 3606: pre-ship: alpha116: a small follow-up to alpha115 (alpha115, with the Proton
```

(10 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
