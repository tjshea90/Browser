# CHECKPOINT 3786 — read me first, then TASKS.md

**Written:** 2026-12-01T09:26:11Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a57c163e-mtq8js` · **builds on:** `1cbf1781` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-a57c163e-mtq8js, inputs {"app":"gecko","full_build":"true","note":"alpha120: a new page is asked for, the old page stops loading first. WHAT YOU ASKED: if I click a link or press back or do anything that loads a different page, stop loading the current page at once and go to the next page as fast as possible. WHAT CHANGED: (1) Back, Forward, the address bar, Home tiles, menus and history now stop a page that is still loading BEFORE the next page is asked for, so the old page's late scripts, ads and pictures no longer share the 5 Mbit hotspot with the new page. Before, only a tap on a plain link did that. A quick series of Back presses is never cut, so two quick presses still go two pages back. (2) A form you send (a search box, a login) stops the old page the same way a link does. (3) The stop on a link tap now works from the first moment of a page (it waited for an answer from the app before). (4) The picture of the page you leave is taken after the engine has been told to go, not before. (5) New numbers in Diagnostics: how long the next page takes to start after a tap, and how many stops were made. Not proven on the tablet: all five; the Back and address-bar stops are the part that should be felt. Not changed: pages that start their own navigation with a script cannot be stopped safely from outside. Details: research/NAV1_STOP_AND_SITE_2026-12-01.md."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha120), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha120 "alpha120: a new page is asked for, the old page stops loading first. WHAT YOU ASKED: if I click a link or press back or do anything that loads a different page, stop loading the current page at once and go to the next page as fast as possible. WHAT CHANGED: (1) Back, Forward, the address bar, Home tiles, menus and history now stop a page that is still loading BEFORE the next page is asked for, so the old page's late scripts, ads and pictures no longer share the 5 Mbit hotspot with the new page. Before, only a tap on a plain link did that. A quick series of Back presses is never cut, so two quick presses still go two pages back. (2) A form you send (a search box, a login) stops the old page the same way a link does. (3) The stop on a link tap now works from the first moment of a page (it waited for an answer from the app before). (4) The picture of the page you leave is taken after the engine has been told to go, not before. (5) New numbers in Diagnostics: how long the next page takes to start after a tap, and how many stops were made. Not proven on the tablet: all five; the Back and address-bar stops are the part that should be felt. Not changed: pages that start their own navigation with a script cannot be stopped safely from outside. Details: research/NAV1_STOP_AND_SITE_2026-12-01.md."
NEVER ship kestrel-g-v0.3.0-alpha120 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  3cb25610 ckpt 3783: NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before addres
  29df6bf2 ckpt 3768: wrote NAV1 (owner 5463: stop the old page at once on any navigation; find th
  0a49ba4b ckpt 3737: alpha119 RELEASED AND RECORDED (run 46520737587 green): FL1a tab flash curta
  77f608ab ckpt 3735: gated kestrel-g-v0.3.0-alpha119 (gecko code 220) and pushed it: handoff self
  beeb16b9 ckpt 3734: FL1a/b/c coded + tested (CurtainRuleTest, web-tests challenge.test.js, core 
  3eb47b62 ckpt 3728: FL1 written into TASKS.md; investigated curtain/InlinePlayer/Cloudflare scri
  71f2a218 ckpt 3698: alpha118 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha118 (gecko code 219, r
  3bf36193 ckpt 3695: alpha118 (gecko code 219) gated green by ship.sh, pushed and DISPATCHED once
  fce776d9 ckpt 3694: gated kestrel-g-v0.3.0-alpha118 (gecko code 219) and pushed it: handoff self
  dd437607 ckpt 3688: KPV1: MiniNav typedPrivate latch + strip hint + 4 tests (green); CLR1/CLR2: 
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
