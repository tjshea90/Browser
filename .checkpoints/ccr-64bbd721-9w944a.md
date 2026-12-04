# CHECKPOINT 4836 — read me first, then TASKS.md

**Written:** 2026-12-04T18:18:01Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `5a438cb4` (this checkpoint is the commit after it)

## Just done
alpha129 RELEASED+recorded (https://github.com/tjshea90/Browser/releases/tag/kestrel-g-v0.3.0-alpha129). VF1d coded: content.js fbox responder + frame guard, background.js frameBox join, VideoFlow.pageOf accepts fb=1; web-tests frames.test.js 6 + background 3 new, all 739 web tests green; OwnerRulesTest vf1d added; docs/handoff/ALPHA130_RELEASE_NOTE.txt written

## Do this next
1) wait for /tmp/vf1_gates2.log to show EXIT 0 (gradle :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin, started detached) - if /tmp is gone rerun it; 2) bump geckoapp/build.gradle.kts to versionCode 231 / 0.3.0-alpha130, bash tools/sync-ext-version.sh; 3) bash ship.sh gecko with note from docs/handoff/ALPHA130_RELEASE_NOTE.txt (run in background, takes >600 s); 4) ONE dispatch of android.yml app=gecko full_build=true; 5) verify tag kestrel-g-v0.3.0-alpha130 + jobs + release, then bash tools/record-release.sh kestrel-g-v0.3.0-alpha130 with the identical note; 6) tell owner link + NOT run on tablet + VF1c needs a fresh Send now after reproducing the lag

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  ca3d4550 ckpt 4835: VF1a/b code done: VideoFlow.start never launches the full-screen own player 
  fb70a054 ckpt 4834: VF1 recorded in TASKS (owner msg after alpha129 dispatch): pause->play opens
  3f1ddce6 ckpt 4833: alpha129 (TV1 picture choice) gated+pushed; android.yml dispatched ONCE: run
  66b20da3 ckpt 4832: gated kestrel-g-v0.3.0-alpha129 (gecko code 230) and pushed it: handoff self
  7e873640 ckpt 4831: pre-ship: alpha129: Kestrel own video player can now use the sharper picture
  31aaa342 ckpt 4830: alpha128 gated+pushed; android.yml dispatched ONCE: run 47385728743 (gecko, 
  05eac4cf ckpt 4829: gated kestrel-g-v0.3.0-alpha128 (gecko code 229) and pushed it: handoff self
  0d8bf575 ckpt 4828: PDF1c code written: Prefs.pdfInPage (default off), GeckoEngine tri(pdfjs.dis
  a362b41a ckpt 4827: PDF1 recorded in TASKS: diag review of apexclearing hang; hypothesis = inlin
  9952f0db ckpt 4826: alpha127 RELEASED and RECORDED: android.yml run #329 id 47255678370 green, R
```

(9 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
