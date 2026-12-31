# CHECKPOINT 7410 — read me first, then TASKS.md

**Written:** 2026-12-31T07:56:36Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-diagnostics-dec29-r6k3p9` · **builds on:** `360ac01b` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha178 (gecko code 279) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/kestrel-diagnostics-dec29-r6k3p9, inputs {"app":"gecko","full_build":"true","note":"Copy symbol next to every video in the Save video sheet: it copies the complete link of that quality. 41 audit fixes: downloads that could be cut short, come back or lose their state, clearing data and history, long addresses in tabs and backups, names and passwords in addresses, diagnostics privacy, date and time fields on web pages, notifications, page protections."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha178), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha178 "Copy symbol next to every video in the Save video sheet: it copies the complete link of that quality. 41 audit fixes: downloads that could be cut short, come back or lose their state, clearing data and history, long addresses in tabs and backups, names and passwords in addresses, diagnostics privacy, date and time fields on web pages, notifications, page protections."
NEVER ship kestrel-g-v0.3.0-alpha178 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  360ac01b ckpt 7409: AH3: all suites green on the final code (core 2751 with one test clean-up sl
  c9dabf93 ckpt 7407: AH3: TASKS boxes ticked F1-F41, all suites green on the final code (core 275
  ced3687c ckpt 7404: AH3: version alpha178/279; take-back of a finished phone copy, scrub of own 
  8fa5a53e ckpt 7397: AH3: helper diffs reviewed, tests written (Ah3*Test, PhoneBackendTest, Video
  b0e44c09 ckpt 7386: AH3: F1-F19, F21, F22, F26, F30, F34, F36, F38, R10-04 and the helpers' simp
  e5aa910a ckpt 7346: AH3: AI Hub work order written into TASKS.md, report saved as research/AIHUB
  a1035217 ckpt 7345: RELEASED kestrel-g-v0.3.0-alpha177 (code 278, run 52601652567): LDR2, sign-i
  4f63a49a ckpt 7343: gated kestrel-g-v0.3.0-alpha177 (code 278): handoff self-test 119/119, JVM t
  e34d3ffd ckpt 7342: LDR2: guard lab 48 of 48 on the real engine (run 52596698198); one web test 
  47bc2516 ckpt 7341: LDR2: the fresh review's 8 points corrected (real location after opening, ne
```
