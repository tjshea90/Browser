# CHECKPOINT 6499 — read me first, then TASKS.md

**Written:** 2026-12-11T03:09:56Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `9ae7bee9` (this checkpoint is the commit after it)

## Just done
alpha146 (code 247) SHIPPED: run 48701167060 green (check, test-jvm, test-js, build-gecko), tag kestrel-g-v0.3.0-alpha146, APK 101 MB + sha256 + dm on the Release, recorded in BUILDLOG; AUD5 done

## Do this next
Nothing left in the AUD lane except what needs the owner's tablet: next session reads the first alpha145/146 diagnostics upload (python3 -B -I tools/diag_digest.py): Updates by themselves line (app_upd_auto on), Away ledger (main-process cpu), looks.cancelledByLeave / tidy.cancelledByLeave counters (do short visits starve the looks?), storage engine-temp, life keep-ready-end held= seconds (X9), no swipe-away crash, SPD1 cold start/backdrop/blocker A/B. Open owner calls: PERF19 decision cache (needs tablet profile), setPriorityHint A/B, KeepReady wall-clock, DX1c Lighter Google verdict. No heartbeat trigger exists for this lane.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  0afbf899 ckpt 6497: alpha146 (code 247) dispatched: android.yml run 48701167060 (gecko, full_bui
  4bb6dc2f ckpt 6496: gated kestrel-g-v0.3.0-alpha146 (gecko code 247) and pushed it: handoff self
  d7dbe4b6 ckpt 6495: pre-ship: alpha146: the two follow-up audits of alpha145 checked claim by cl
  3c32c564 ckpt 6492: AUD5: both follow-up audits checked (research/AUD5_FOLLOWUP_VERIFICATION_202
  a3c63bf7 ckpt 6486: AUD5: owner's two follow-up audits (Muse + Gemini on alpha145) saved verbati
  7207ca93 ckpt 6484: alpha145 (code 246) SHIPPED: run 48694585933 green (check, test-jvm, test-js
  87c7d42f ckpt 6481: alpha145 (code 246) dispatched: android.yml run 48694585933 (gecko, full_bui
  bc9d2356 ckpt 6480: gated kestrel-g-v0.3.0-alpha145 (gecko code 246) and pushed it: handoff self
  f8c0b87b ckpt 6476: handoff manifest saved (.handoff)
  b0d330aa ckpt 6463: SPD1 shipped: alpha144 (245) run 48691418936 green, Release recorded in BUIL
```
