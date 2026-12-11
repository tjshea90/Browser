# CHECKPOINT 6574 — read me first, then TASKS.md

**Written:** 2026-12-11T08:03:09Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `2171dffb` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha149 (gecko code 250) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/eloquent-tesla-o4mds2, inputs {"app":"gecko","full_build":"true","note":"alpha149: every update now arrives fully compiled, also when storage is low. WHAT YOU ASKED: Can you make it so that every new update fully compiles the app on Android so that it runs as fast as possible. WHAT YOUR TABLET SAYS: it already does almost every time. Each in-app update carries a profile file (the .dm) that marks every part of the app, so Android compiles the whole app into machine code while it installs (the longer install you chose in LAB6). 203 of your last 204 runs report compiled=yes. The one miss was alpha143: the tablet had 966 MB free, which was between what an update needs with and without keeping our own copy of the download, so the low-storage path dropped the profile file and that build ran uncompiled at first (engine ready after 7.4 s cold). WHAT CHANGED: (1) the profile file now goes with EVERY in-app update, also on the low-storage path (it is about 4 KB next to a download of about 100 MB, so it never mattered for storage). (2) Each update writes one line saying whether the profile went along and if not why, and the diagnostics digest has a new section COMPILED AT INSTALL that counts the compiled runs and names any miss. Kept as before: if Android refuses the profile file, the update is retried once without it (and none is sent for two weeks), because an update that installs beats one that does not; Android then compiles the app later in its idle maintenance. NOT POSSIBLE: an APK installed by hand (file manager, browser download) cannot carry the profile file, so use the in-app update; forcing a full compile any other way needs the developer shell, which an app does not have. Details: research/AOT2_FULL_COMPILE_EVERY_UPDATE.md. NOT RUN ON THE TABLET: unit tests and a compile only. This update itself is still installed by the alpha148 code, so the change works from the next update after this one; its runs should say compiled=yes, which the digest will show."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha149), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha149 "alpha149: every update now arrives fully compiled, also when storage is low. WHAT YOU ASKED: Can you make it so that every new update fully compiles the app on Android so that it runs as fast as possible. WHAT YOUR TABLET SAYS: it already does almost every time. Each in-app update carries a profile file (the .dm) that marks every part of the app, so Android compiles the whole app into machine code while it installs (the longer install you chose in LAB6). 203 of your last 204 runs report compiled=yes. The one miss was alpha143: the tablet had 966 MB free, which was between what an update needs with and without keeping our own copy of the download, so the low-storage path dropped the profile file and that build ran uncompiled at first (engine ready after 7.4 s cold). WHAT CHANGED: (1) the profile file now goes with EVERY in-app update, also on the low-storage path (it is about 4 KB next to a download of about 100 MB, so it never mattered for storage). (2) Each update writes one line saying whether the profile went along and if not why, and the diagnostics digest has a new section COMPILED AT INSTALL that counts the compiled runs and names any miss. Kept as before: if Android refuses the profile file, the update is retried once without it (and none is sent for two weeks), because an update that installs beats one that does not; Android then compiles the app later in its idle maintenance. NOT POSSIBLE: an APK installed by hand (file manager, browser download) cannot carry the profile file, so use the in-app update; forcing a full compile any other way needs the developer shell, which an app does not have. Details: research/AOT2_FULL_COMPILE_EVERY_UPDATE.md. NOT RUN ON THE TABLET: unit tests and a compile only. This update itself is still installed by the alpha148 code, so the change works from the next update after this one; its runs should say compiled=yes, which the digest will show."
NEVER ship kestrel-g-v0.3.0-alpha149 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  17e0c4a3 ckpt 6571: AOT2b done; fixed handoff self-test red: digest now exits 0 when its reader 
  e2400f2a ckpt 6569: AOT2b done: dm on every in-app install incl. low storage, install-start life
  60767038 ckpt 6564: alpha148 (code 249) dispatched: android.yml run 48739054283 (gecko, full_bui
  03083b82 ckpt 6563: gated kestrel-g-v0.3.0-alpha148 (gecko code 249) and pushed it: handoff self
  79c6ce3a ckpt 6559: UPD1: version bumped to alpha148 (code 249, ext 1.0.249), note in docs/hando
  de4eb416 ckpt 6556: UPD1a+b done: cause read from 22 tablet first starts (Android still installi
  2661a7e2 ckpt 6551: UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTes
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
  c6847b15 ckpt 6529: alpha147 (code 248) dispatched: android.yml run 48730954014 (gecko, full_bui
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
