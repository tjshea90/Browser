# CHECKPOINT 6551 — read me first, then TASKS.md

**Written:** 2026-12-11T07:29:21Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/eloquent-tesla-o4mds2` · **builds on:** `94e52a28` (this checkpoint is the commit after it)

## Just done
UPD1 coded (not yet compiled/tested): core InstallWait rule + InstallWaitTest; UpdateWait (start check, one file date per ordinary start) + UpdateWaitActivity (Finishing the update screen, no engine/lists/tabs, goes on when the session ends or after 2 min, Open anyway); BrowserActivity.onCreate diverts first (startEarlyThreads helper, onDestroy/onTrimMemory guards, clearInstalled); announceInstalled (STATUS_SUCCESS + new UpdatedReceiver MY_PACKAGE_REPLACED, once per build, only own installs via installing_code); UpdateNotifier.installed ID 4713; LastRun waited head + LastRunTest; OwnerRulesTest upd1 + spd1b updated to startEarlyThreads

## Do this next
Run ./gradlew :core:test --tests '*InstallWaitTest' --tests '*OwnerRulesTest' then :app:testDebugUnitTest --tests '*LastRunTest' then :geckoapp:compileDebugKotlin and :app:lintDebug; fix; then tools/diag_digest.py first_starts_analysis: count waited runs; research/UPD1_CLOSE_AFTER_UPDATE.md; tick UPD1a/b; ship alpha148 (code 249)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  3351d4a7 ckpt 6533: UPD1 written down: owner asks why the app always closes the first time it is
  d91fe298 ckpt 6532: AUD6 done: alpha147 (code 248) shipped, run 48730954014 green, Release https
  c6847b15 ckpt 6529: alpha147 (code 248) dispatched: android.yml run 48730954014 (gecko, full_bui
  260bf17e ckpt 6528: gated kestrel-g-v0.3.0-alpha147 (gecko code 248) and pushed it: handoff self
  e6245536 ckpt 6526: AUD6 verified and fixed: verdicts in research/AUD6_VERIFICATION_2026-12-11.m
  3d4ed185 ckpt 6520: AUD6: Z8 fixed (refused list set not recompiled from unchanged sources for 6
  d4a4cae4 ckpt 6515: AUD6: JS claims F1 (gate observer: no walk on a page without video, stops wh
  86523656 ckpt 6509: AUD6 progress: verified + fixed Gemini F2 (JSON sniffer keeps Referer/Origin
  2182c645 ckpt 6501: AUD6: owner's two audits of alpha146 (Gemini r3 F1-F11, Muse audit 3 X/Y/Z) 
  108a6a37 ckpt 6499: alpha146 (code 247) SHIPPED: run 48701167060 green (check, test-jvm, test-js
```

(17 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
