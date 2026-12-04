# CHECKPOINT 4835 — read me first, then TASKS.md

**Written:** 2026-12-04T18:06:14Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `a7e84b4e` (this checkpoint is the commit after it)

## Just done
VF1a/b code done: VideoFlow.start never launches the full-screen own player by itself (inlineOnly rule), Settings text updated, OwnerRulesTest vf1 + 2 older guards updated, 68/68 green; alpha129 run 47392238366 still building (do not dispatch again)

## Do this next
1) wait alpha129 run 47392238366 then tag check + tools/record-release.sh kestrel-g-v0.3.0-alpha129 (note docs/handoff/ALPHA129_RELEASE_NOTE.txt); 2) run :app:testDebugUnitTest :geckoapp:compileDebugKotlin, bump alpha130 (versionCode 231), note, ship.sh gecko, dispatch ONCE; 3) VF1d frame box, VF1c needs owner Send now

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  fb70a054 ckpt 4834: VF1 recorded in TASKS (owner msg after alpha129 dispatch): pause->play opens
  3f1ddce6 ckpt 4833: alpha129 (TV1 picture choice) gated+pushed; android.yml dispatched ONCE: run
  66b20da3 ckpt 4832: gated kestrel-g-v0.3.0-alpha129 (gecko code 230) and pushed it: handoff self
  7e873640 ckpt 4831: pre-ship: alpha129: Kestrel own video player can now use the sharper picture
  31aaa342 ckpt 4830: alpha128 gated+pushed; android.yml dispatched ONCE: run 47385728743 (gecko, 
  05eac4cf ckpt 4829: gated kestrel-g-v0.3.0-alpha128 (gecko code 229) and pushed it: handoff self
  0d8bf575 ckpt 4828: PDF1c code written: Prefs.pdfInPage (default off), GeckoEngine tri(pdfjs.dis
  a362b41a ckpt 4827: PDF1 recorded in TASKS: diag review of apexclearing hang; hypothesis = inlin
  9952f0db ckpt 4826: alpha127 RELEASED and RECORDED: android.yml run #329 id 47255678370 green, R
  c2434b49 ckpt 4825: KH1c: alpha127 (gecko code 228) gated by ship.sh (handoff self-test, :core:t
```

(4 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
