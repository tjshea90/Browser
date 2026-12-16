# CHECKPOINT 7017 — read me first, then TASKS.md

**Written:** 2026-12-16T07:16:56Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/cf2-cloudflare-checks` · **builds on:** `792df79e` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha164 (gecko code 265) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/cf2-cloudflare-checks, inputs {"app":"gecko","full_build":"true","note":"alpha164: the Downloads list closes when a link opens or the app is left, closed tabs leave the page-time maps, the private stream wipe runs off the UI thread. Not run on the tablet."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha164), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha164 "alpha164: the Downloads list closes when a link opens or the app is left, closed tabs leave the page-time maps, the private stream wipe runs off the UI thread. Not run on the tablet."
NEVER ship kestrel-g-v0.3.0-alpha164 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  1f63f6df ckpt 7010: CF2 released: kestrel-g-v0.3.0-alpha163 recorded
  17423cc2 ckpt 7008: CF2 review fixes: baseline FPP pref, pref-name check reads capitals, readbac
  e38f9dfc ckpt 7000: CF2: FPP exception for Cloudflare check frames, content.js skips challenge p
  4fb1eedf ckpt 6999: gated kestrel-g-v0.3.0-alpha162 (gecko code 263) and pushed it: handoff self
  6d97fd0c ckpt 6984: AI Hub audit: F1 (session on Io.fast, L12 no delete), F3 (Download image via
  2584bb3e ckpt 6976: alpha161 released and recorded (run 49130291153 green, tag + APK verified); 
  bcc0c602 ckpt 6974: alpha161 shipped to GitHub: ship.sh gates green, ONE dispatch at 15:51Z, run
  fa28158e ckpt 6973: gated kestrel-g-v0.3.0-alpha161 (gecko code 262) and pushed it: handoff self
  a3a18e9c ckpt 6972: CPF1 F1 + F2 done and green (web 783/783 + background 160/160, gradle core+a
  9dea2e6d ckpt 6968: CPF1 F1 written + 5 web tests (background.test.js 159/159), CI type-list che
```

(5 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
