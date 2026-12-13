# CHECKPOINT 6934 — read me first, then TASKS.md

**Written:** 2026-12-13T08:02:14Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/aihub-browser-audit-review-bk4aka` · **builds on:** `2684319c` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha160 (gecko code 261) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/aihub-browser-audit-review-bk4aka, inputs {"app":"gecko","full_build":"true","note":"AI Hub audit fixes: timed SSL and HTTP bypass with warning icon, private film FLAG_SECURE, cold start latch, omnibox stale query skip, dead Settings sections hidden in WebView build, filter download deadline, popup check"}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha160), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha160 "AI Hub audit fixes: timed SSL and HTTP bypass with warning icon, private film FLAG_SECURE, cold start latch, omnibox stale query skip, dead Settings sections hidden in WebView build, filter download deadline, popup check"
NEVER ship kestrel-g-v0.3.0-alpha160 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  2684319c ckpt 6933: pre-ship: AI Hub audit fixes: timed SSL and HTTP bypass with warning icon, p
  0808098c ckpt 6922: AI Hub audit: F1 already fixed; F2 F3 F5 F6 F7 coded, unbuilt (no dl.google.
  72fd168b ckpt 6912: Read the 01:35 UTC alpha159 upload: DSW1e draw-guard fired at both starts (a
  81266f69 ckpt 6909: alpha159 SHIPPED and recorded: run 49005508188 green, Release https://github
  ff7cd8f3 ckpt 6907: alpha159 build DISPATCHED: run 49005508188, ref ccr-a0764b69-0eplqm sha ba77
  ba77ab29 ckpt 6906: gated kestrel-g-v0.3.0-alpha159 (gecko code 260) and pushed it: handoff self
  5ab81ca5 ckpt 6904: DSW1e coded: leavePlain also during an unfinished Auto-tune run (17:07 uploa
  b4e7fcf0 ckpt 6899: DSW1a-c coded: core SelfSwitch + browser message with put-back, LiveDiag.sav
  6e2b1c77 ckpt 6883: DSW1 written down: owner says they never chose the processor; diag evidence 
  15c5ef28 ckpt 6882: alpha158 SHIPPED and recorded: run 48995865025 green, Release https://github
```
