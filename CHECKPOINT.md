# CHECKPOINT 4837 — read me first, then TASKS.md

**Written:** 2026-12-04T18:29:32Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `103d3c29` (this checkpoint is the commit after it)

## Just done
pre-ship: alpha130: web videos stay inside the website until YOU press full screen. WHAT YOU ASKED: a video that first plays inside the page opened Kestrel full screen player after you paused and pressed play again, and on one site videos opened full screen when you had not pressed it. You want them always in the website unless you press the full screen button; Kestrel player may be used if it is smoother, but never full screen by itself. WHAT I FOUND in your logs: every one of the hand-overs since Dec 1 that ended up full screen had the same cause. Either the film sits in an embedded frame (an iframe player), or the page could not tell Kestrel where the picture is, and the old fallback was to open the full screen player. The first press was also refused for lack of a stream address, so the SECOND press (after pause) took the fallback. WHAT CHANGED: Kestrel full screen player now opens only when you press the full screen button (or the page itself goes full screen, or you set the web video choice to Always full screen). A film Kestrel cannot place inside the page now simply keeps playing in the website own player, in the page. New: films in an embedded frame are now placed too. The page reports the picture box inside the frame and where the frame sits in the page, and Kestrel own player is drawn exactly over it, so embedded players get Kestrel bar and smoother playback inside the page, not full screen. Settings text for Play web videos inside the page says this now. NOT CHANGED: the quality list pick (you choose a quality yourself) still opens the full screen player. NOT TESTED ON YOUR TABLET: all of it. I ran the unit tests, the guards, and real iframes in a headless Chromium for the box maths, but I could not see a real page on the tablet, so the box may sit a little off on some embed, and a page player may still show its own controls under Kestrel bar. STILL OPEN: the slow scrolling and stalled links on the second site. Nothing in the uploads shows it yet (the site name is hidden on purpose, and no profile is ever recorded for it). Please reproduce the lag once, then press Send now in Settings > Live diagnostics, and I will read it.

## Do this next
ship.sh gates and releases this (gecko)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  c1d7c17a ckpt 4836: alpha129 RELEASED+recorded (https://github.com/tjshea90/Browser/releases/tag
  ca3d4550 ckpt 4835: VF1a/b code done: VideoFlow.start never launches the full-screen own player 
  fb70a054 ckpt 4834: VF1 recorded in TASKS (owner msg after alpha129 dispatch): pause->play opens
  3f1ddce6 ckpt 4833: alpha129 (TV1 picture choice) gated+pushed; android.yml dispatched ONCE: run
  66b20da3 ckpt 4832: gated kestrel-g-v0.3.0-alpha129 (gecko code 230) and pushed it: handoff self
  7e873640 ckpt 4831: pre-ship: alpha129: Kestrel own video player can now use the sharper picture
  31aaa342 ckpt 4830: alpha128 gated+pushed; android.yml dispatched ONCE: run 47385728743 (gecko, 
  05eac4cf ckpt 4829: gated kestrel-g-v0.3.0-alpha128 (gecko code 229) and pushed it: handoff self
  0d8bf575 ckpt 4828: PDF1c code written: Prefs.pdfInPage (default off), GeckoEngine tri(pdfjs.dis
  a362b41a ckpt 4827: PDF1 recorded in TASKS: diag review of apexclearing hang; hypothesis = inlin
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
