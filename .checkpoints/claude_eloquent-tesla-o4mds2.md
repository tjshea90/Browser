# CHECKPOINT 6556 — read me first, then TASKS.md

**Written:** 2026-12-11T07:33:02Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `27d0ec47` (this checkpoint is the commit after it)

## Just done
UPD1a+b done: cause read from 22 tablet first starts (Android still installing at 90 %, force-stop at the end of install); alpha148 code: Finishing-the-update screen + installed notice + honest reports; tests InstallWaitTest 4/4, OwnerRulesTest 84/84, LastRunTest 18/18, InstalledNoticeTest 3/3, FilterUpdaterTest 15/15, gecko compiles; research/UPD1_CLOSE_AFTER_UPDATE.md

## Do this next
UPD1c: ./gradlew :geckoapp:lintDebug (NewApi), bump geckoapp/build.gradle.kts to 249 / 0.3.0-alpha148, bash tools/sync-ext-version.sh, write docs/handoff/ALPHA148_RELEASE_NOTE.txt (ASCII, no quotes), bash ship.sh gecko, ONE dispatch, watch, record-release, answer owner

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M research/DG1_FIRST_RUN_AFTER_INSTALL.md

## Last ten checkpoints
```
  2661a7e2 ckpt 6551: UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTes
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
  c6847b15 ckpt 6529: alpha147 (code 248) dispatched: android.yml run 48730954014 (gecko, full_bui
  260bf17e ckpt 6528: gated kestrel-g-v0.3.0-alpha147 (gecko code 248) and pushed it: handoff self
  e6245536 ckpt 6526: AUD6 verified and fixed: verdicts in research/AUD6_VERIFICATION_2026-12-11.m
  3d4ed185 ckpt 6520: AUD6: Z8 fixed (refused list set not recompiled from unchanged sources for 6
  d4a4cae4 ckpt 6515: AUD6: JS claims F1 (gate observer: no walk on a page without video, stops wh
  86523656 ckpt 6509: AUD6 progress: verified + fixed Gemini F2 (JSON sniffer keeps Referer/Origin
  2182c645 ckpt 6501: AUD6: owner's two audits of alpha146 (Gemini r3 F1-F11, Muse audit 3 X/Y/Z) 
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
