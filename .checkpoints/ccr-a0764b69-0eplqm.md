# CHECKPOINT 6864 — read me first, then TASKS.md

**Written:** 2026-12-12T07:07:31Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a0764b69-0eplqm` · **builds on:** `3bafb01a` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha157 (gecko code 258) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-a0764b69-0eplqm, inputs {"app":"gecko","full_build":"true","note":"alpha157: a short Focused Auto-tune run that tests only what was never measured, and the video test that looks less smooth. WHAT YOU ASKED: no more 2-hour runs of the same things; test only what is not tested well yet and may help most; and one video test is not as smooth. FOCUSED RUN (new, now the first choice on the Auto-tune screen): it leaves out the 11 settings your four earlier runs already measured (all of them stayed inside the noise) and tests the 4 most promising settings that were never measured on this tablet, about 45 minutes with a few looks-right questions. The screen names the 4 before you start. First run: optimized drawing programs, compiling scripts on a helper core, keeping compiled drawing programs between starts, batched picture uploads. The tablet now remembers what each run measured, so the next Focused run moves on to the next 4 (13 were never measured: about 4 Focused runs cover them all). Standard and Overnight are unchanged. VIDEO: nothing in the video test or the players changed in alpha156. By the numbers of both of your alpha155 runs, video test 4 of 6 (60 pictures a second, TextureView) is the least smooth: only about 53 of the 60 pictures a second reach the screen, because a TextureView must redraw the whole app window for each picture. Real videos do not use that path unless you chose it in Settings > Video. The report now names the least smooth video test by its number, and the run records your screen refresh rate and display modes (the screen runs at about 66 Hz, so 30 and 60 a second films are never perfectly even; a 60 Hz mode would fix that if the screen has one). NOT RUN ON THE TABLET: everything; unit tests and the engine-code compile here only."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha157), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha157 "alpha157: a short Focused Auto-tune run that tests only what was never measured, and the video test that looks less smooth. WHAT YOU ASKED: no more 2-hour runs of the same things; test only what is not tested well yet and may help most; and one video test is not as smooth. FOCUSED RUN (new, now the first choice on the Auto-tune screen): it leaves out the 11 settings your four earlier runs already measured (all of them stayed inside the noise) and tests the 4 most promising settings that were never measured on this tablet, about 45 minutes with a few looks-right questions. The screen names the 4 before you start. First run: optimized drawing programs, compiling scripts on a helper core, keeping compiled drawing programs between starts, batched picture uploads. The tablet now remembers what each run measured, so the next Focused run moves on to the next 4 (13 were never measured: about 4 Focused runs cover them all). Standard and Overnight are unchanged. VIDEO: nothing in the video test or the players changed in alpha156. By the numbers of both of your alpha155 runs, video test 4 of 6 (60 pictures a second, TextureView) is the least smooth: only about 53 of the 60 pictures a second reach the screen, because a TextureView must redraw the whole app window for each picture. Real videos do not use that path unless you chose it in Settings > Video. The report now names the least smooth video test by its number, and the run records your screen refresh rate and display modes (the screen runs at about 66 Hz, so 30 and 60 a second films are never perfectly even; a 60 Hz mode would fix that if the screen has one). NOT RUN ON THE TABLET: everything; unit tests and the engine-code compile here only."
NEVER ship kestrel-g-v0.3.0-alpha157 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  3bafb01a ckpt 6863: ATV4a-c ticked; version 258 / 0.3.0-alpha157, ext 1.0.258; note docs/handoff
  fc48b223 ckpt 6861: ATV4b+c code: RunMode.FOCUSED (4 rounds, 50 min, 4 arms), Catalog.MEASURED +
  1e1a85b8 ckpt 6851: ATV4a research/AUTOTUNE_V4_FOCUS.md: measured vs never-measured arms from th
  ff2bace2 ckpt 6849: ATV4: owner message 2026-12-12 written into TASKS.md (focused short Auto-tun
  9a54785e ckpt 6848: alpha156 SHIPPED and recorded: run 48940308908 green (check, test-jvm, test-
  bf2a7f0d ckpt 6846: alpha156 build DISPATCHED from ccr-a0764b69-0eplqm (the gating session ccr-b
  296cee25 ckpt 6845: gated kestrel-g-v0.3.0-alpha156 (gecko code 257) and pushed it: handoff self
  a3893a3c ckpt 6844: ATV3a-h ticked; full :core:test :app:testDebugUnitTest :app:lintDebug EXIT 0
  92bc6e30 ckpt 6839: ATV3b-g code: Config.expectedEngine (arm value wins), runner uses it; daily 
  17f6b643 ckpt 6828: ATV3a: research/AUTOTUNE_V3_VERIFICATION.md written (28 claims with verdicts
```
