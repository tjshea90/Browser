# CHECKPOINT 7076 — read me first, then TASKS.md

**Written:** 2026-12-18T20:44:48Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-favorites-suggest` · **builds on:** `b6e62ff6` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha166 (gecko code 267) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/kestrel-favorites-suggest, inputs {"app":"gecko","full_build":"true","note":"AUD9 audit fixes: backups keep Home pins, kept sites and 14 more settings; restore applies everything at once; video+sound downloads keep their pair and never stall with one slot; full disk no longer crashes downloads; notification buttons act on the right download; Safe Browsing restored after a kill; no suggestions for IP addresses; pin icons retried; clearer texts. Not run on the tablet."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha166), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha166 "AUD9 audit fixes: backups keep Home pins, kept sites and 14 more settings; restore applies everything at once; video+sound downloads keep their pair and never stall with one slot; full disk no longer crashes downloads; notification buttons act on the right download; Safe Browsing restored after a kill; no suggestions for IP addresses; pin icons retried; clearer texts. Not run on the tablet."
NEVER ship kestrel-g-v0.3.0-alpha166 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  b6e62ff6 ckpt 7075: AUD9 gate green (core 2558, app 568, lint, gecko compile); version 267 / 0.3
  a34bf880 ckpt 7072: AUD9 K20 lambda fix (comment had swallowed clearFinished), research/AUDIT_AU
  39b58e4c ckpt 7069: AUD9 all 22 items written (K11 screenGone, K12 re-creation ignores old launc
  401a04ef ckpt 7060: AUD9 K7 K19 (Notifier per-download PendingIntent data, Retry only when allow
  f0198dc2 ckpt 7052: AUD9 K1 (stream pair ids saved), K2 (picture waiting for sound frees its slo
  f10eb832 ckpt 7043: AUD9 K3 K4 K5 K10 K17 written (backup pins/keep_sites limit + cleaning, miss
  96b3897a ckpt 7027: AUD9 work order written into TASKS.md (AI Hub merged audit, 22 items K1-K22)
  31f00d16 ckpt 7025: FAV1 done: kestrel-g-v0.3.0-alpha165 released and recorded
  8229f9c9 ckpt 7023: Dispatched android.yml run 49956748517 for kestrel-g-v0.3.0-alpha165 (FAV1);
  af99237f ckpt 7022: pre-ship: FAV1 pinned sites on Home and Google search suggestions
```
