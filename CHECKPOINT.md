# CHECKPOINT 7103 — read me first, then TASKS.md

**Written:** 2026-12-20T19:39:03Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/aihub-access-check-p9twjp` · **builds on:** `0ec013e0` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha167 (gecko code 268) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/aihub-access-check-p9twjp, inputs {"app":"gecko","full_build":"true","note":"AUD10 audit fixes: a link tapped during session restore is kept; fast downloads get their notice; no suggestion request after leaving; a failed fsync keeps safe offsets; safe file replace for session and state files; bookmarks without user:pass; long kept-site lists survive restore; downloads no longer held slow after a tab switch; one history database per process; APK 6.5 MB smaller; Sending dialog can be closed; honest old-keyboard wording. Not run on the tablet."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha167), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha167 "AUD10 audit fixes: a link tapped during session restore is kept; fast downloads get their notice; no suggestion request after leaving; a failed fsync keeps safe offsets; safe file replace for session and state files; bookmarks without user:pass; long kept-site lists survive restore; downloads no longer held slow after a tab switch; one history database per process; APK 6.5 MB smaller; Sending dialog can be closed; honest old-keyboard wording. Not run on the tablet."
NEVER ship kestrel-g-v0.3.0-alpha167 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  ba1f486e ckpt 7099: AUD10 F1-F19 code written, Aud10Test + core tests added; test run 2 in progr
  6d4fc151 ckpt 7081: AUD10 work order written into TASKS.md, Maven relay up
  54fc204c ckpt 7079: AUD9 done: kestrel-g-v0.3.0-alpha166 released (run 50384775912 green) and re
  2690c3a4 ckpt 7077: Dispatched android.yml run 50384775912 (gecko, full_build) for kestrel-g-v0.
  51f8233b ckpt 7076: gated kestrel-g-v0.3.0-alpha166 (gecko code 267) and pushed it: handoff self
  b6e62ff6 ckpt 7075: AUD9 gate green (core 2558, app 568, lint, gecko compile); version 267 / 0.3
  a34bf880 ckpt 7072: AUD9 K20 lambda fix (comment had swallowed clearFinished), research/AUDIT_AU
  39b58e4c ckpt 7069: AUD9 all 22 items written (K11 screenGone, K12 re-creation ignores old launc
  401a04ef ckpt 7060: AUD9 K7 K19 (Notifier per-download PendingIntent data, Retry only when allow
  f0198dc2 ckpt 7052: AUD9 K1 (stream pair ids saved), K2 (picture waiting for sound frees its slo
```

(3 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
