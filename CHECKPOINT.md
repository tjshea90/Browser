# CHECKPOINT 4871 — read me first, then TASKS.md

**Written:** 2026-12-05T03:14:13Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `5ac45027` (this checkpoint is the commit after it)

## Just done
alpha135: gates failed once on the old PERF25 'trial off by default' guard (OwnerRulesTest); updated it to the owner's new default (VF2f-1) and re-ran: ship.sh second run in progress (ship135b.log). web-tests 750 pass; DrawDefaultTest, OwnerRulesTest green.

## Do this next
When /tmp/claude-0/s/998347212083/scratchpad/ship135b.log shows exit=0 and 'ready for GitHub to build': ONE gh api dispatch (android.yml, ref ccr-208433ad-2km9s0, app=gecko, full_build=true, note from docs/handoff/ALPHA135_RELEASE_NOTE.txt), find the run id, watch it, verify tag kestrel-g-v0.3.0-alpha135 + release assets, bash tools/record-release.sh kestrel-g-v0.3.0-alpha135 with the same note, tick TASKS VF2f-1/VF2f-2 (VF2f-2 stays open until the owner's Lighter motion answer), send the owner the Release link. Do NOT dispatch twice.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  fdda5967 ckpt 4870: VF2g answered: the two Auto-tune runs (11-25 chip, 11-28 processor) settled 
  b3703ef6 ckpt 4869: VF2g written to TASKS in the owner's words (did the Auto-tune tests settle w
  e73195c5 ckpt 4868: VF2f code written, tests running (g135.log): Prefs.drawTrial default 1 for a
  0737eb18 ckpt 4867: VF2f written to TASKS in the owner's words: site lags with no film started (
  86a5f9ff ckpt 4866: alpha134 SHIPPED: run 47458561014 green (check, test-js, test-jvm, build-gec
  98aa38d5 ckpt 4865: alpha134 gates green, workflow DISPATCHED ONCE: run 47458561014 (android.yml
  3c6030bb ckpt 4864: gated kestrel-g-v0.3.0-alpha134 (gecko code 235) and pushed it: handoff self
  939be2da ckpt 4863: VF2e-1 code written (not yet green-confirmed): core StartOnly + StartOnlyTes
  1cf5cfb2 ckpt 4862: VF2e written to TASKS in the owner's words (graphics chip faster but still l
  282b0a6e ckpt 4861: alpha133 SHIPPED: run 47452059010 green (check, test-jvm, test-js, build-gec
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
