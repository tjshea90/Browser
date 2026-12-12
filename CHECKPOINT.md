# CHECKPOINT 6733 — read me first, then TASKS.md

**Written:** 2026-12-12T01:14:05Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `0ba1411b` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha154 (gecko code 255) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/admiring-bardeen-ykeskw, inputs {"app":"gecko","full_build":"true","note":"alpha154: why Brave feels smoother on claude.ai. WHAT YOU ASKED: Brave browser runs claude.ai sites much smoother than kestrel, see if you can figure out why. WHAT THE TABLET MEASURED (research/BRAVE_SMOOTH.md section 7): right after a load claude.ai gets only 3 to 4 pictures a second in Kestrel G whatever the drawing settings, because the page's own scripts fill one core (a thousand small script files); that part is the engine doing the site's work. While you type, it is the settings: with Calmer redrawing and the graphics chip (your tablet since December 5) a typed letter took 183 ms on average to show on claude.ai and 29 % of the letters waited 150 ms or more; with Calmer redrawing off it was 21 to 25 ms for half the runs. Calmer redrawing holds the whole engine, scrolling included, to 30 pictures a second; Brave draws 60. Calm pages (on for you) tells claude.ai to drop its animations. And Kestrel G had smooth scrolling switched off for every page, so a scroll a page asks to be smooth jumped, where Brave animates it. WHAT CHANGED: (1) smooth scrolling now goes with Calm pages: off means pages scroll smoothly as in Firefox and Brave, on means no motion at all, as before. (2) Auto-tune has one more graphics chip test: the optimized drawing programs, Firefox's own default, which the Mali fixes had switched off as a guess against the bands of missing text; it asks about missing text afterwards. WHAT YOU CAN DO: Settings, Network lab, Calmer redrawing off, then Restart Kestrel now; to compare the look with Brave, Settings, Video, Calm pages off; run Auto-tune once with the graphics chip on; and if claude.ai still feels slow, Settings, Live diagnostics, Record 25 seconds of what I do now, while an answer streams in and while you scroll: no recording of claude.ai in use exists yet. NOT RUN ON THE TABLET: everything; core, app and engine-code tests here only. Brave itself was not measured."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha154), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha154 "alpha154: why Brave feels smoother on claude.ai. WHAT YOU ASKED: Brave browser runs claude.ai sites much smoother than kestrel, see if you can figure out why. WHAT THE TABLET MEASURED (research/BRAVE_SMOOTH.md section 7): right after a load claude.ai gets only 3 to 4 pictures a second in Kestrel G whatever the drawing settings, because the page's own scripts fill one core (a thousand small script files); that part is the engine doing the site's work. While you type, it is the settings: with Calmer redrawing and the graphics chip (your tablet since December 5) a typed letter took 183 ms on average to show on claude.ai and 29 % of the letters waited 150 ms or more; with Calmer redrawing off it was 21 to 25 ms for half the runs. Calmer redrawing holds the whole engine, scrolling included, to 30 pictures a second; Brave draws 60. Calm pages (on for you) tells claude.ai to drop its animations. And Kestrel G had smooth scrolling switched off for every page, so a scroll a page asks to be smooth jumped, where Brave animates it. WHAT CHANGED: (1) smooth scrolling now goes with Calm pages: off means pages scroll smoothly as in Firefox and Brave, on means no motion at all, as before. (2) Auto-tune has one more graphics chip test: the optimized drawing programs, Firefox's own default, which the Mali fixes had switched off as a guess against the bands of missing text; it asks about missing text afterwards. WHAT YOU CAN DO: Settings, Network lab, Calmer redrawing off, then Restart Kestrel now; to compare the look with Brave, Settings, Video, Calm pages off; run Auto-tune once with the graphics chip on; and if claude.ai still feels slow, Settings, Live diagnostics, Record 25 seconds of what I do now, while an answer streams in and while you scroll: no recording of claude.ai in use exists yet. NOT RUN ON THE TABLET: everything; core, app and engine-code tests here only. Brave itself was not measured."
NEVER ship kestrel-g-v0.3.0-alpha154 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  40f945a2 ckpt 6729: BRV2: smooth scroll follows Calm pages (gecko-prefs v12, GeckoEngine.applyVi
  f6bbdaf8 ckpt 6721: BRV2 written down (owner: Brave runs claude.ai much smoother)
  298fb334 ckpt 6720: alpha153 shipped and recorded (run 48905788174 green, tag kestrel-g-v0.3.0-a
  2aefce4f ckpt 6717: HWA1c+HWA1d alpha153 gates green (test_handoff 118/118 after --days fix of 3
  9d685051 ckpt 6714: gated kestrel-g-v0.3.0-alpha153 (gecko code 254) and pushed it: handoff self
  002bcbb3 ckpt 6707: HWA1d: two core test fixes (Catalog.isAllowed exact exception for gfx.webren
  a5df8fd7 ckpt 6674: AUD9 done: kestrel-g-v0.3.0-alpha152 and kestrel-courier-v0.1.0-alpha5 relea
  ee269b8d ckpt 6703: HWA1d code written: keep-ready page priority (BrowserActivity.holdPagePriori
  0e3fd383 ckpt 6690: HWA1d: both reports saved (research/EXTERNAL_AUDIT_HW_*_alpha151_2026-12-11.
  8415fd7b ckpt 6682: Fixed the compile error that failed the aud9 lane's alpha152 run 48897293254
```

(3 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
