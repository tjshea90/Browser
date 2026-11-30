# CHECKPOINT 3735 — read me first, then TASKS.md

**Written:** 2026-11-30T21:49:11Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/high-effort-task-23dhw0` · **builds on:** `beeb16b9` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha119 (gecko code 220) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/high-effort-task-23dhw0, inputs {"app":"gecko","full_build":"true","note":"alpha119: no more flash of the old site or old video, and a lighter Cloudflare check page. (1) Going to another tab, or opening a new site in a new tab, used to show the last frame of the previous tab for a moment. The cover over the page now goes up for EVERY tab change (it was missing for tabs that had already loaded) and stays until the new page has really painted or finished loading (it used to give up after 3 seconds, which on the hotspot showed the old tab). (2) The player inside the page no longer keeps the size and last picture of the previous film when the next one starts. (3) On a Cloudflare check page (the Just a moment page, which answers with an error status) Kestrel now runs none of its page scripts, so the check sees an untouched page and the tablet parses much less. Not proven on the tablet: all three; the live uploads showed 51 of 89 covers ending by the 3 second timeout. Details: research/FL1_FLASH_AND_CLOUDFLARE.md."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha119), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha119 "alpha119: no more flash of the old site or old video, and a lighter Cloudflare check page. (1) Going to another tab, or opening a new site in a new tab, used to show the last frame of the previous tab for a moment. The cover over the page now goes up for EVERY tab change (it was missing for tabs that had already loaded) and stays until the new page has really painted or finished loading (it used to give up after 3 seconds, which on the hotspot showed the old tab). (2) The player inside the page no longer keeps the size and last picture of the previous film when the next one starts. (3) On a Cloudflare check page (the Just a moment page, which answers with an error status) Kestrel now runs none of its page scripts, so the check sees an untouched page and the tablet parses much less. Not proven on the tablet: all three; the live uploads showed 51 of 89 covers ending by the 3 second timeout. Details: research/FL1_FLASH_AND_CLOUDFLARE.md."
NEVER ship kestrel-g-v0.3.0-alpha119 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  beeb16b9 ckpt 3734: FL1a/b/c coded + tested (CurtainRuleTest, web-tests challenge.test.js, core 
  3eb47b62 ckpt 3728: FL1 written into TASKS.md; investigated curtain/InlinePlayer/Cloudflare scri
  71f2a218 ckpt 3698: alpha118 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha118 (gecko code 219, r
  3bf36193 ckpt 3695: alpha118 (gecko code 219) gated green by ship.sh, pushed and DISPATCHED once
  fce776d9 ckpt 3694: gated kestrel-g-v0.3.0-alpha118 (gecko code 219) and pushed it: handoff self
  dd437607 ckpt 3688: KPV1: MiniNav typedPrivate latch + strip hint + 4 tests (green); CLR1/CLR2: 
  4b53309a ckpt 3677: CLR1+CLR2 core+app+gecko code compiles and core tests pass (core KeepSites +
  c8129331 ckpt 3653: wrote the owner's four 2026-11-28 requests into TASKS.md (ND7 diag+autotune 
  6d686bca ckpt 3620: KBR40d DONE: Kestrel G alpha117 released and recorded (https://github.com/tj
  30c7bb83 ckpt 3616: keyboard link: the Kestrel keyboard engine is Swoop 0.7.0-alpha18 now (pin 0
```
