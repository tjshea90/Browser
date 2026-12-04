# CHECKPOINT 4856 — read me first, then TASKS.md

**Written:** 2026-12-04T23:51:05Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `93afc2cb` (this checkpoint is the commit after it)

## Just done
VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 processor): graphics chip ~20 renders/s, GL ~14 ms/render, long gaps 2.1%; processor ~8 renders/s, GL ~65 ms/render, long gaps 8.6%. Owner's keep-ready hypothesis (VF2d-4c) CONFIRMED: KeepReadyService keeps the process alive so start-only draw setting never applied in the alpha131 round.

## Do this next
alpha133: real 'Restart Kestrel now' for start-only settings. Order: (1) core DrawGuard.restartNote(running, wanted) + DrawGuardTest, (2) GeckoPrefs.startedMode captured once before GeckoRuntime.create in GeckoEngine, (3) SettingsListener.restartNeeded()/restartNow() default no-ops, BrowserActivity impl = saveSessionNow() + KeepReadyService.stop + ProcessRestart.restartInto(MainActivity), (4) SettingsView info row + button under 'How pages are drawn', (5) OwnerRulesTest source guard, version 234/alpha133, ship.sh gecko once, dispatch once, record-release. THEN reply to owner (VF2d-4c still unanswered), append section 9 to research/VF3_LAG_AFTER_ALPHA131.md, tidy tools/profile_digest.py (rank drawing threads by threadCPUDelta). Avoid Flavor.kt and Prefs.kt.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  fa760fea ckpt 4855: alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gec
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
  c96e3a1b ckpt 4849: alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/bu
  3c0d9216 ckpt 4848: alpha131 run 47433809643 attempt 1: test-jvm failed on the known FLK1 flake 
  51a9effe ckpt 4847: alpha131 dispatched ONCE: android.yml run 47433809643 (gecko, full_build, re
  313e2899 ckpt 4846: gated kestrel-g-v0.3.0-alpha131 (gecko code 232) and pushed it: handoff self
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
