# CHECKPOINT 7411 — read me first, then TASKS.md

**Written:** 2026-12-31T08:05:49Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-diagnostics-dec29-r6k3p9` · **builds on:** `83ef30a7` (this checkpoint is the commit after it)

## Just done
AH3: alpha178 gated on claude/kestrel-diagnostics-dec29-r6k3p9 (all suites green), NOT built yet. Lab reg 52923895397: medians equal to alpha176, but in round 4 Android's own ActivityManager broke (IndexOutOfBounds in updateLruProcessLocked, after it nothing starts or installs, alpha176 neither); one repeat of the lab (4 rounds) is running to see if it comes back

## Do this next
AH3: read the repeated reg lab; when no start failed: dispatch android.yml ONCE (ref claude/kestrel-diagnostics-dec29-r6k3p9, app=gecko, full_build=true, note from the last ship.sh card in git log), verify, record-release

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  83ef30a7 ckpt 7410: gated kestrel-g-v0.3.0-alpha178 (gecko code 279) and pushed it: handoff self
  360ac01b ckpt 7409: AH3: all suites green on the final code (core 2751 with one test clean-up sl
  c9dabf93 ckpt 7407: AH3: TASKS boxes ticked F1-F41, all suites green on the final code (core 275
  ced3687c ckpt 7404: AH3: version alpha178/279; take-back of a finished phone copy, scrub of own 
  8fa5a53e ckpt 7397: AH3: helper diffs reviewed, tests written (Ah3*Test, PhoneBackendTest, Video
  b0e44c09 ckpt 7386: AH3: F1-F19, F21, F22, F26, F30, F34, F36, F38, R10-04 and the helpers' simp
  e5aa910a ckpt 7346: AH3: AI Hub work order written into TASKS.md, report saved as research/AIHUB
  a1035217 ckpt 7345: RELEASED kestrel-g-v0.3.0-alpha177 (code 278, run 52601652567): LDR2, sign-i
  4f63a49a ckpt 7343: gated kestrel-g-v0.3.0-alpha177 (code 278): handoff self-test 119/119, JVM t
  e34d3ffd ckpt 7342: LDR2: guard lab 48 of 48 on the real engine (run 52596698198); one web test 
```
