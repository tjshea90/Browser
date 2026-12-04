# CHECKPOINT 4796 — read me first, then TASKS.md

**Written:** 2026-12-02T05:39:38Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/high-effort-task-c2iadv` · **builds on:** `a4231731` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha122 (gecko code 223) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/high-effort-task-c2iadv, inputs {"app":"gecko","full_build":"true","note":"The browser always uses the Swoop keyboard now: its own small keyboard can no longer be opened (no switch, no fallback); without Swoop installed the keyboard button explains it and opens Swoop's download page"}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha122), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha122 "The browser always uses the Swoop keyboard now: its own small keyboard can no longer be opened (no switch, no fallback); without Swoop installed the keyboard button explains it and opens Swoop's download page"
NEVER ship kestrel-g-v0.3.0-alpha122 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/src/main/assets/kestrel-shields/manifest.json

## Last ten checkpoints
```
  a4231731 ckpt 4795: pre-ship: The browser always uses the Swoop keyboard now: its own small keyb
  028f0774 ckpt 4794: gated kestrel-g-v0.3.0-alpha121 (gecko code 222) and pushed it: handoff self
  fdd43a87 ckpt 4793: pre-ship: Keyboard in the panel is now identical to Swoop 0.7.0-alpha20: res
  0558defc ckpt 4792: KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, tr
  b4398672 ckpt 3787: alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and 
  04e04c51 ckpt 3786: gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self
  3cb25610 ckpt 3783: NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before addres
  29df6bf2 ckpt 3768: wrote NAV1 (owner 5463: stop the old page at once on any navigation; find th
  0a49ba4b ckpt 3737: alpha119 RELEASED AND RECORDED (run 46520737587 green): FL1a tab flash curta
  77f608ab ckpt 3735: gated kestrel-g-v0.3.0-alpha119 (gecko code 220) and pushed it: handoff self
```
