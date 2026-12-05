# CHECKPOINT 4863 — read me first, then TASKS.md

**Written:** 2026-12-05T00:58:03Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `796e60cb` (this checkpoint is the commit after it)

## Just done
VF2e-1 code written (not yet green-confirmed): core StartOnly + StartOnlyTest, GeckoPrefs.startOnly/changedSinceStart/startedOnly snapshot, SettingsListener.restartWaiting, SettingsView restartBar (always under the list, refreshed after rebuild and every toggle), start-only switch subtitles no longer say close from recent-apps, OwnerRulesTest guards updated. Full :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin running in background (task by18zlv29).

## Do this next
When by18zlv29 finishes green: version 235 / 0.3.0-alpha134 (geckoapp/build.gradle.kts, bash tools/sync-ext-version.sh), docs/handoff/ALPHA134_RELEASE_NOTE.txt (ASCII, no quotes/backslashes), git add -A commit, bash ship.sh gecko note, ONE gh api dispatch (android.yml app=gecko full_build=true), verify, record-release. Owner answer (VF2e-1): turn OFF 'Play web videos inside the page' so the film opens in Kestrel's own full-screen player (existing switch, unproven on this site); try Calm pages ON; the film in the page's own player is the likely source of the ASYNC_IMAGE renders (20/s ~ film frame rate), research section 9.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  1cf5cfb2 ckpt 4862: VF2e written to TASKS in the owner's words (graphics chip faster but still l
  282b0a6e ckpt 4861: alpha133 SHIPPED: run 47452059010 green (check, test-jvm, test-js, build-gec
  1e6a3254 ckpt 4860: Section 9 (alpha132 A/B numbers) written in research/VF3_LAG_AFTER_ALPHA131.
  c4e9153c ckpt 4859: alpha133 gates green, workflow DISPATCHED ONCE via gh api (android.yml, app=
  4fd58a32 ckpt 4858: gated kestrel-g-v0.3.0-alpha133 (gecko code 234) and pushed it: handoff self
  60dfa7ca ckpt 4857: alpha133 code written and green on core:test (DrawGuardTest + OwnerRulesTest
  52a8efaf ckpt 4856: VF2d-4b: read the alpha132 recordings (234050 graphics chip vs 234349 proces
  fa760fea ckpt 4855: alpha132 SHIPPED: run 47446105557 green (check, test-js, test-jvm, build-gec
  f85592d3 ckpt 4854: alpha132 ship gates green, dispatched ONCE: android.yml run 47446105557 (gec
  a0673125 ckpt 4853: gated kestrel-g-v0.3.0-alpha132 (gecko code 233) and pushed it: handoff self
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
