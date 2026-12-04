# CHECKPOINT 4830 — read me first, then TASKS.md

**Written:** 2026-12-04T17:20:04Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `05eac4cf` (this checkpoint is the commit after it)

## Just done
alpha128 gated+pushed; android.yml dispatched ONCE: run 47385728743 (gecko, full_build) - DO NOT dispatch again

## Do this next
wait for run 47385728743 (gh api -X GET repos/tjshea90/Browser/actions/runs/47385728743 --jq .conclusion); when success: verify tag kestrel-g-v0.3.0-alpha128 release exists, then bash tools/record-release.sh kestrel-g-v0.3.0-alpha128 with the note in docs/handoff/ALPHA128_RELEASE_NOTE.txt; tick PDF1c in TASKS (evidence: OwnerRulesTest pdf1 + run); owner step: retry statement, Send now, then python3 -B -I tools/diag_digest.py and grep 'download handed'

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  05eac4cf ckpt 4829: gated kestrel-g-v0.3.0-alpha128 (gecko code 229) and pushed it: handoff self
  0d8bf575 ckpt 4828: PDF1c code written: Prefs.pdfInPage (default off), GeckoEngine tri(pdfjs.dis
  a362b41a ckpt 4827: PDF1 recorded in TASKS: diag review of apexclearing hang; hypothesis = inlin
  9952f0db ckpt 4826: alpha127 RELEASED and RECORDED: android.yml run #329 id 47255678370 green, R
  c2434b49 ckpt 4825: KH1c: alpha127 (gecko code 228) gated by ship.sh (handoff self-test, :core:t
  66ba7dd2 ckpt 4824: gated kestrel-g-v0.3.0-alpha127 (gecko code 228) and pushed it: handoff self
  0e4495f0 ckpt 4823: pre-ship: alpha127: the notification that keeps your page ready now goes awa
  93ec0f42 ckpt 4822: KH1 written in the owner's words (launcher message 2026-12-04: Kestrel's kee
  6435dacf ckpt 4821: AX1 done: browser alpha126 shipped and recorded, call overlay v0.2.212 relea
  e55683eb ckpt 4820: alpha126 SHIPPED: run 47202017256 green, Release kestrel-g-v0.3.0-alpha126 h
```
