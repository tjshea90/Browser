# CHECKPOINT 6563 — read me first, then TASKS.md

**Written:** 2026-12-11T07:45:53Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `9b4e8845` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha148 (gecko code 249) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/eloquent-tesla-o4mds2, inputs {"app":"gecko","full_build":"true","note":"alpha148: why the app closed the first time it was opened after every update, and what it does now. WHAT YOU ASKED: Why does the app always close the first time i open it after an update. WHY (read from your own tablet uploads: 22 updates in a row): after you tap Install, Android keeps working on the new version for about 10 to 40 seconds (it compiles the whole app so pages run faster, which is the longer install you chose). The new version can already be opened then, and you opened it 7 to 13 seconds after the Install tap every time. When Android finishes, it stops every running copy of the app. That is Android own rule for every app update and no app can refuse it; it leaves no crash note, so it looked like a crash. WHAT CHANGED: (1) Opened while Android is still finishing, Kestrel no longer starts the engine, the ad-block lists or your tabs. A Finishing the update screen says what is happening and counts the seconds; Android still closes it once when it is done, nothing is lost. If Android does not close it, it goes on into the browser by itself (or after 2 minutes), and Open Kestrel now anyway is there. (2) When Android is done, one notification says Kestrel (version) is installed, tap to open it. (3) Diagnostics now call such a run expected, not a crash. Options you can choose instead (not built): let Android own installer screens do the install (Installing then Open, so no close is ever seen, but the update is no longer compiled during the install), or compile less during the install (shorter wait, not gone). Details: research/UPD1_CLOSE_AFTER_UPDATE.md. NOT RUN ON THE TABLET: unit tests and a compile only; Android own install cannot be run here. This very update is already the test: the copy you open during the install is alpha148, so if you open Kestrel right after the Install tap you should see the Finishing the update screen, then it closes once, then the installed notification; please send Diagnostics afterwards."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha148), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha148 "alpha148: why the app closed the first time it was opened after every update, and what it does now. WHAT YOU ASKED: Why does the app always close the first time i open it after an update. WHY (read from your own tablet uploads: 22 updates in a row): after you tap Install, Android keeps working on the new version for about 10 to 40 seconds (it compiles the whole app so pages run faster, which is the longer install you chose). The new version can already be opened then, and you opened it 7 to 13 seconds after the Install tap every time. When Android finishes, it stops every running copy of the app. That is Android own rule for every app update and no app can refuse it; it leaves no crash note, so it looked like a crash. WHAT CHANGED: (1) Opened while Android is still finishing, Kestrel no longer starts the engine, the ad-block lists or your tabs. A Finishing the update screen says what is happening and counts the seconds; Android still closes it once when it is done, nothing is lost. If Android does not close it, it goes on into the browser by itself (or after 2 minutes), and Open Kestrel now anyway is there. (2) When Android is done, one notification says Kestrel (version) is installed, tap to open it. (3) Diagnostics now call such a run expected, not a crash. Options you can choose instead (not built): let Android own installer screens do the install (Installing then Open, so no close is ever seen, but the update is no longer compiled during the install), or compile less during the install (shorter wait, not gone). Details: research/UPD1_CLOSE_AFTER_UPDATE.md. NOT RUN ON THE TABLET: unit tests and a compile only; Android own install cannot be run here. This very update is already the test: the copy you open during the install is alpha148, so if you open Kestrel right after the Install tap you should see the Finishing the update screen, then it closes once, then the installed notification; please send Diagnostics afterwards."
NEVER ship kestrel-g-v0.3.0-alpha148 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  79c6ce3a ckpt 6559: UPD1: version bumped to alpha148 (code 249, ext 1.0.249), note in docs/hando
  de4eb416 ckpt 6556: UPD1a+b done: cause read from 22 tablet first starts (Android still installi
  2661a7e2 ckpt 6551: UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTes
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
  c6847b15 ckpt 6529: alpha147 (code 248) dispatched: android.yml run 48730954014 (gecko, full_bui
  260bf17e ckpt 6528: gated kestrel-g-v0.3.0-alpha147 (gecko code 248) and pushed it: handoff self
  e6245536 ckpt 6526: AUD6 verified and fixed: verdicts in research/AUD6_VERIFICATION_2026-12-11.m
  3d4ed185 ckpt 6520: AUD6: Z8 fixed (refused list set not recompiled from unchanged sources for 6
  d4a4cae4 ckpt 6515: AUD6: JS claims F1 (gate observer: no walk on a page without video, stops wh
```

(3 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
