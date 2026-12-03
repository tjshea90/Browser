# CHECKPOINT 4808 — read me first, then TASKS.md

**Written:** 2026-12-03T09:39:54Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-08246583-9xx85y` · **builds on:** `7171c7bfa` (this checkpoint is the commit after it)

## Just done
YL1 DONE AND SHIPPED: alpha124 (gecko code 225) released and recorded: run 47075029044 green (check, test-js, test-jvm, build-gecko), Release kestrel-g-v0.3.0-alpha124 has apk + sha256 + dm, tag at e87679823, BUILDLOG.md line written. What it carries: CPU clocks on every cpu busy line (core CpuClocks, CpuMeter), digest cold-start split + CPU clock paragraph, OwnerRulesTest.yl1d guard (no TextureView, no forced async MediaCodec queueing), CpuClocksTest scrubber check, docs/HARDWARE.md facts, research/YTLITE_SAME_TABLET_2026-12-03.md. NOT run on the tablet.

## Do this next
Owner installs alpha124 (Release link in TASKS YL1f), uses it a day incl. claude.ai once. Then: python3 -B -I tools/diag_digest.py FOCUS REPORT section 1 line CPU clock at busy moments. unreadable -> no clock tuning is possible from an app, say so and close the idea. Near 100 percent of the top clock while claude.ai loads -> the chip is saturated by the page itself, nothing to tune but the work (levers: research/PROFILE_CLAUDE_AI.md). Well under 100 percent while a process is busy -> governor or heat holds the cores back: investigate (thermal zone files, CPU boost). Open question YL1 section 6.1: the 3 to 4.6 s between load-stop and first paint on cold starts: record a 25 s profile on a cold start (Settings > Live diagnostics) and read it with tools/profile_digest.py. If another gecko build is needed, bump to alpha125 (code 226)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  98532a4de ckpt 4807: alpha124 (gecko code 225) GATED GREEN by ship.sh (self-test, :core:test :ap
  e87679823 ckpt 4806: gated kestrel-g-v0.3.0-alpha124 (gecko code 225) and pushed it: handoff sel
  2114e750e ckpt 4805: pre-ship: alpha124: nothing you can see changes in how the browser looks or
  43e772b57 ckpt 4804: YL1a-e DONE: research/YTLITE_SAME_TABLET_2026-12-03.md (facts measured by Y
  6db5dfacd ckpt 4803: YL1 written into TASKS.md in the owner's words (cross-learning from YT Lite
  8410c57cb ckpt 4802: ST1 SHIPPED: alpha123 (gecko code 224) released and recorded, run 468232592
```
