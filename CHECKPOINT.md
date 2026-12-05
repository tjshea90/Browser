# CHECKPOINT 4872 — read me first, then TASKS.md

**Written:** 2026-12-05T03:26:10Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `b1696462` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha135 (gecko code 236) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-208433ad-2km9s0, inputs {"app":"gecko","full_build":"true","note":"alpha135: the graphics chip is the default, and a Lighter motion experiment for the film site. WHAT YOU SAID: the site lags when you scroll it with no film started, an ordinary page does not, make the graphics card the default, and the film itself does not lag. WHAT I FOUND: your scroll recording of the site (graphics chip) shows a page that animates all the time while you scroll: about 30 CSS transitions and 70 animations in 15 seconds, and 9 of 10 screen redraws had to draw the page again. The redraws were not film frames. Your two Auto-tune runs settled no switch to turn on: Calmer redrawing was rejected twice (leave it off, it made animated pages 14 to 30 percent worse), Cheaper gradients, Compile scripts on first load and Parallel script clean-up made no measurable difference. WHAT CHANGED: (1) The graphics chip with the fixes is now the default: a fresh install draws with it, your own saved choice stays, and an older install that saved the processor keeps the processor. Settings > Network lab > How pages are drawn says so. (2) New switch Settings > Video & page animation > Lighter motion (experiment), off by default: every fade-in, slide-in and spinner of a page ends within a millisecond, so the page needs fewer redraws while you scroll. It acts on the next page you open and only changes styles, the page scripts are untouched. Nothing else changed. NOT TESTED ON YOUR TABLET: all of it (Lighter motion is a guess that the recording supports, not a proven fix; a spinner may stand still and a menu may appear at once). WHAT TO DO: turn Lighter motion ON, open the film site again, scroll it with no film started and say if it is smoother and whether any page looks broken (a menu or slider that does not move, a loading symbol that stands still). If it is broken or does not help, turn it off. Please do not try Calmer redrawing. If you like, Record 25 seconds of what I do now while scrolling and Send now, so the drawing numbers can be compared."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha135), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha135 "alpha135: the graphics chip is the default, and a Lighter motion experiment for the film site. WHAT YOU SAID: the site lags when you scroll it with no film started, an ordinary page does not, make the graphics card the default, and the film itself does not lag. WHAT I FOUND: your scroll recording of the site (graphics chip) shows a page that animates all the time while you scroll: about 30 CSS transitions and 70 animations in 15 seconds, and 9 of 10 screen redraws had to draw the page again. The redraws were not film frames. Your two Auto-tune runs settled no switch to turn on: Calmer redrawing was rejected twice (leave it off, it made animated pages 14 to 30 percent worse), Cheaper gradients, Compile scripts on first load and Parallel script clean-up made no measurable difference. WHAT CHANGED: (1) The graphics chip with the fixes is now the default: a fresh install draws with it, your own saved choice stays, and an older install that saved the processor keeps the processor. Settings > Network lab > How pages are drawn says so. (2) New switch Settings > Video & page animation > Lighter motion (experiment), off by default: every fade-in, slide-in and spinner of a page ends within a millisecond, so the page needs fewer redraws while you scroll. It acts on the next page you open and only changes styles, the page scripts are untouched. Nothing else changed. NOT TESTED ON YOUR TABLET: all of it (Lighter motion is a guess that the recording supports, not a proven fix; a spinner may stand still and a menu may appear at once). WHAT TO DO: turn Lighter motion ON, open the film site again, scroll it with no film started and say if it is smoother and whether any page looks broken (a menu or slider that does not move, a loading symbol that stands still). If it is broken or does not help, turn it off. Please do not try Calmer redrawing. If you like, Record 25 seconds of what I do now while scrolling and Send now, so the drawing numbers can be compared."
NEVER ship kestrel-g-v0.3.0-alpha135 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  b1696462 ckpt 4871: alpha135: gates failed once on the old PERF25 'trial off by default' guard (
  fdda5967 ckpt 4870: VF2g answered: the two Auto-tune runs (11-25 chip, 11-28 processor) settled 
  b3703ef6 ckpt 4869: VF2g written to TASKS in the owner's words (did the Auto-tune tests settle w
  e73195c5 ckpt 4868: VF2f code written, tests running (g135.log): Prefs.drawTrial default 1 for a
  0737eb18 ckpt 4867: VF2f written to TASKS in the owner's words: site lags with no film started (
  86a5f9ff ckpt 4866: alpha134 SHIPPED: run 47458561014 green (check, test-js, test-jvm, build-gec
  98aa38d5 ckpt 4865: alpha134 gates green, workflow DISPATCHED ONCE: run 47458561014 (android.yml
  3c6030bb ckpt 4864: gated kestrel-g-v0.3.0-alpha134 (gecko code 235) and pushed it: handoff self
  939be2da ckpt 4863: VF2e-1 code written (not yet green-confirmed): core StartOnly + StartOnlyTes
  1cf5cfb2 ckpt 4862: VF2e written to TASKS in the owner's words (graphics chip faster but still l
```
