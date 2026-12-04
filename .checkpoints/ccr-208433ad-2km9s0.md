# CHECKPOINT 4857 — read me first, then TASKS.md

**Written:** 2026-12-04T23:53:54Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `fa35e1a6` (this checkpoint is the commit after it)

## Just done
alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest) and :geckoapp:compileDebugKotlin: DrawGuard.waitingForRestart/runningNote, GeckoPrefs.startedMode + noteEngineStarted (called in GeckoEngine before GeckoRuntime.create), SettingsListener.drawModeRunning/restartNow, SettingsView 'Drawing right now' row + 'Restart Kestrel now' button + rebuild() after the choice, BrowserActivity.restartNow (flush, saveSessionNow, 900 ms, KeepReadyService.stop, ProcessRestart.restartInto with who='Kestrel'), OwnerRulesTest.theDrawingChoiceHasARealRestartButton. NOT yet versioned/shipped.

## Do this next
Version bump geckoapp/build.gradle.kts versionCode 234 / 0.3.0-alpha133, bash tools/sync-ext-version.sh, write docs/handoff/ALPHA133_RELEASE_NOTE.txt (ASCII, no double quotes/backslashes), run ./gradlew :app:testDebugUnitTest once, bash ship.sh gecko "<note>", ONE gh api dispatch (android.yml app=gecko full_build=true ref=ccr-208433ad-2km9s0), verify tag/jobs/release, bash tools/record-release.sh. THEN reply to owner (VF2d-4c), section 9 of research/VF3_LAG_AFTER_ALPHA131.md, tools/profile_digest.py tidy.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  52a8efaf ckpt 4856: VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 proces
  fa760fea ckpt 4855: alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gec
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
  090ff450 ckpt 4852: pre-ship: alpha132: the scroll recording can now see the drawing side. WHAT 
  5b0d3daf ckpt 4851: VF2d-4: read the 4 new uploads + 2 profiles. Scroll profile (processor drawi
  1ec10c02 ckpt 4850: VF2d: read the 3 newest uploads; film played in the PAGE's own player (not K
  c96e3a1b ckpt 4849: alpha131 SHIPPED: run 47433809643 attempt 2 green (test-jvm/check/test-js/bu
  3c0d9216 ckpt 4848: alpha131 run 47433809643 attempt 1: test-jvm failed on the known FLK1 flake 
  51a9effe ckpt 4847: alpha131 dispatched ONCE: android.yml run 47433809643 (gecko, full_build, re
```

(5 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
