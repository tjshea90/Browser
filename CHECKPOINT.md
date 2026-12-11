# CHECKPOINT 6439 — read me first, then TASKS.md

**Written:** 2026-12-11T00:39:23Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `fdfe0b81` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha143 (gecko code 244) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/app-audit-performance-r9wt3n, inputs {"app":"gecko","full_build":"true","note":"alpha143: no crash when you swipe the app away, 561 MB of dead engine files cleaned up, a bigger popup button, and updates that look by themselves. WHAT YOU ASKED: a full audit, proper sleep, a larger popup-override icon shown twice as long, the best speed techniques, and automatic updates at launch. WHAT CHANGED: (1) CRASH FIXED: the 17:52 crash on 10 December was Android 10 killing the app because the keep-ready hold was asked for at the very moment you swiped the app away; the hold is now asked for 2.5 seconds after you leave (and only if you are still away), and it ends itself when the app is swiped away. (2) STORAGE: the 561 MB folder cache/gecko_temp was the engine own scratch folder with files left by runs that were killed; it is now cleared at every cold start (only files older than this run). The Diagnostics line says what they were by file ending only. (3) POPUP BUTTON: the bottom-centre icon that opens a blocked popup is larger (36 dp, was 28; touch area 52 dp) and stays 2 seconds instead of 1. (4) SLEEP: nothing of ours runs while the app is away (checked: meters, network callback, glows, timers all stop); a new away ledger now measures the CPU and network the app really uses while away so the next diagnostics can prove it. (5) UPDATES AT LAUNCH: 20 seconds after the app comes to the front it looks for newer ad-block lists and site fixes when the last good look is older than 3 hours (was 30 hours), and waits while the page you opened is still loading; it also looks for a new app release (which carries the engine and Mozilla site fixes) and downloads it in the background by itself (switch is on now; you only tap Install, Android 10 always asks). A quiet failure on the hotspot no longer shows an error. A new Diagnostics line shows all of it. (6) SPEED RESEARCH: Firefox, Chrome and Brave techniques were compared with what the app already does (research/AUD1_SPEED_RESEARCH.md): the ones that pay off on this tablet are already in; nothing else was changed without a tablet test. NOT RUN ON THE TABLET: all of it was unit-tested and compiled only; please watch that a swipe away no longer crashes, the popup button, and the Diagnostics lines Storage, Away and Updates by themselves."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha143), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha143 "alpha143: no crash when you swipe the app away, 561 MB of dead engine files cleaned up, a bigger popup button, and updates that look by themselves. WHAT YOU ASKED: a full audit, proper sleep, a larger popup-override icon shown twice as long, the best speed techniques, and automatic updates at launch. WHAT CHANGED: (1) CRASH FIXED: the 17:52 crash on 10 December was Android 10 killing the app because the keep-ready hold was asked for at the very moment you swiped the app away; the hold is now asked for 2.5 seconds after you leave (and only if you are still away), and it ends itself when the app is swiped away. (2) STORAGE: the 561 MB folder cache/gecko_temp was the engine own scratch folder with files left by runs that were killed; it is now cleared at every cold start (only files older than this run). The Diagnostics line says what they were by file ending only. (3) POPUP BUTTON: the bottom-centre icon that opens a blocked popup is larger (36 dp, was 28; touch area 52 dp) and stays 2 seconds instead of 1. (4) SLEEP: nothing of ours runs while the app is away (checked: meters, network callback, glows, timers all stop); a new away ledger now measures the CPU and network the app really uses while away so the next diagnostics can prove it. (5) UPDATES AT LAUNCH: 20 seconds after the app comes to the front it looks for newer ad-block lists and site fixes when the last good look is older than 3 hours (was 30 hours), and waits while the page you opened is still loading; it also looks for a new app release (which carries the engine and Mozilla site fixes) and downloads it in the background by itself (switch is on now; you only tap Install, Android 10 always asks). A quiet failure on the hotspot no longer shows an error. A new Diagnostics line shows all of it. (6) SPEED RESEARCH: Firefox, Chrome and Brave techniques were compared with what the app already does (research/AUD1_SPEED_RESEARCH.md): the ones that pay off on this tablet are already in; nothing else was changed without a tablet test. NOT RUN ON THE TABLET: all of it was unit-tested and compiled only; please watch that a swipe away no longer crashes, the popup button, and the Diagnostics lines Storage, Away and Updates by themselves."
NEVER ship kestrel-g-v0.3.0-alpha143 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  3cf62609 ckpt 6436: AUD1b/AUD1c/AUD1e research written (research/AUD1_AUDIT_2026-12-11.md, resea
  bedec60f ckpt 6429: AUD1b-1: cache/gecko_temp 561 MB = GeckoView TMPDIR; StorageTidy.pruneEngine
  c8a205de ckpt 6424: AUD1c-1 (AwayLedger: measures cpu+network while away, Diagnostics line + liv
  91dc11f2 ckpt 6421: AUD1d DONE: blocked-popup icon 36 dp / 52 dp touch, 2 s (was 28/44, 1 s); Bl
  78cd4964 ckpt 6419: AUD1a DONE (code+tests, not on tablet): KeepReadyService crash root cause = 
  edb891ee ckpt 6413: AUD1: owner request 2026-12-11 (5 points + attached Diagnostics) written int
  76dc5461 ckpt 6412: alpha142 SHIPPED and recorded: run 48141129965 green, Release kestrel-g-v0.3
  9201318a ckpt 6410: alpha142 (gecko code 243, Firefox engine 162.0.20261204170453 + webcompat 16
  bebf6c88 ckpt 6409: gated kestrel-g-v0.3.0-alpha142 (gecko code 243) and pushed it: handoff self
  bfe53cc1 ckpt 6407: pre-ship: alpha142: Kestrel G now runs Firefox engine 162 (it was 161), with
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
