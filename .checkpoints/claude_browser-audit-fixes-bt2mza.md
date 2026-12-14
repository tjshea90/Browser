# CHECKPOINT 6999 — read me first, then TASKS.md

**Written:** 2026-12-14T16:40:21Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/browser-audit-fixes-bt2mza` · **builds on:** `6a58a11c` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha162 (gecko code 263) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/browser-audit-fixes-bt2mza, inputs {"app":"gecko","full_build":"true","note":"alpha162 AI Hub audit fixes: closed tabs no longer return when only private tabs remain, keyboard check stops while away, Close all closes the tab in front last (grid and menu, with full clean-up), selected tab card swipes closed, private tab block counts not saved, download settings show the restart bar, Block fingerprinting now controls Firefox fingerprint protection in normal tabs (default on, private tabs always on) and the cookie and per-site rows that did nothing are hidden, long-open tabs keep ad blocking, filter list update marker written first, Home glow aligned, four texts corrected. Not run on the tablet."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha162), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha162 "alpha162 AI Hub audit fixes: closed tabs no longer return when only private tabs remain, keyboard check stops while away, Close all closes the tab in front last (grid and menu, with full clean-up), selected tab card swipes closed, private tab block counts not saved, download settings show the restart bar, Block fingerprinting now controls Firefox fingerprint protection in normal tabs (default on, private tabs always on) and the cookie and per-site rows that did nothing are hidden, long-open tabs keep ad blocking, filter list update marker written first, Home glow aligned, four texts corrected. Not run on the tablet."
NEVER ship kestrel-g-v0.3.0-alpha162 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  6d97fd0c ckpt 6984: AI Hub audit: F1 (session on Io.fast, L12 no delete), F3 (Download image via
  2584bb3e ckpt 6976: alpha161 released and recorded (run 49130291153 green, tag + APK verified); 
  bcc0c602 ckpt 6974: alpha161 shipped to GitHub: ship.sh gates green, ONE dispatch at 15:51Z, run
  fa28158e ckpt 6973: gated kestrel-g-v0.3.0-alpha161 (gecko code 262) and pushed it: handoff self
  a3a18e9c ckpt 6972: CPF1 F1 + F2 done and green (web 783/783 + background 160/160, gradle core+a
  9dea2e6d ckpt 6968: CPF1 F1 written + 5 web tests (background.test.js 159/159), CI type-list che
  dba2c30d ckpt 6964: CPF1 F2 (two page processes) compiled + OwnerRulesTest + PageProcsTest green
  cc047515 ckpt 6945: CPF1a+b: diagnostics read, cause written in research/CPF1_CLAUDE_PROTON_FREE
  ee4aa047 ckpt 6943: CPF1 written into TASKS.md (owner: claude.ai stops responding at log-out, wh
  6258554f ckpt 6937: Heartbeat check: no new upload since 04:03 UTC, no new Auto-tune file; AH-re
```

(13 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
