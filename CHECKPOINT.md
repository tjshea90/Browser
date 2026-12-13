# CHECKPOINT 6973 — read me first, then TASKS.md

**Written:** 2026-12-13T15:51:05Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-d250d40d-1g02fe` · **builds on:** `a3a18e9c` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha161 (gecko code 262) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-d250d40d-1g02fe, inputs {"app":"gecko","full_build":"true","note":"alpha161 CPF1 claude.ai and Proton freezes: two page processes by default (Settings, Appearance, Page processes; One = the old way) so a busy claude.ai no longer stops the other tabs drawing; tabs whose site has Shields off no longer wait in the ad blocker queue. Not run on the tablet."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha161), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha161 "alpha161 CPF1 claude.ai and Proton freezes: two page processes by default (Settings, Appearance, Page processes; One = the old way) so a busy claude.ai no longer stops the other tabs drawing; tabs whose site has Shields off no longer wait in the ad blocker queue. Not run on the tablet."
NEVER ship kestrel-g-v0.3.0-alpha161 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  a3a18e9c ckpt 6972: CPF1 F1 + F2 done and green (web 783/783 + background 160/160, gradle core+a
  9dea2e6d ckpt 6968: CPF1 F1 written + 5 web tests (background.test.js 159/159), CI type-list che
  dba2c30d ckpt 6964: CPF1 F2 (two page processes) compiled + OwnerRulesTest + PageProcsTest green
  cc047515 ckpt 6945: CPF1a+b: diagnostics read, cause written in research/CPF1_CLAUDE_PROTON_FREE
  ee4aa047 ckpt 6943: CPF1 written into TASKS.md (owner: claude.ai stops responding at log-out, wh
  6258554f ckpt 6937: Heartbeat check: no new upload since 04:03 UTC, no new Auto-tune file; AH-re
  3643c907 ckpt 6936: AI Hub audit: alpha160 shipped, tests green
  bdddf97b ckpt 6934: gated kestrel-g-v0.3.0-alpha160 (gecko code 261) and pushed it: handoff self
  2684319c ckpt 6933: pre-ship: AI Hub audit fixes: timed SSL and HTTP bypass with warning icon, p
  0808098c ckpt 6922: AI Hub audit: F1 already fixed; F2 F3 F5 F6 F7 coded, unbuilt (no dl.google.
```
