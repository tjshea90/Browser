# CHECKPOINT 4845 — read me first, then TASKS.md

**Written:** 2026-12-04T21:44:26Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-208433ad-2km9s0` · **builds on:** `d9d27005` (this checkpoint is the commit after it)

## Just done
pre-ship: alpha131: the video ad that hid the film on the second site. WHAT YOU REPORTED: videos did not load, sometimes only an advertisement showed and you could not skip to the real video, and the site felt very laggy. WHAT I FOUND (your Dec 4 upload and the site own page code): the site puts a video ad in front of every film. The ad is a small muted autoplay video from the ad network tsyndicate, a host your block lists cover. The site page waits for that ad to end or fail before it shows the film, and its Skip button only counts down while the ad plays. Kestrel rule that no video starts by itself held the ad closed, so the site waited for ever (Skip in 5s frozen) and the film never appeared. When you tapped the ad, Kestrel own player took over the ad file, a file your block lists block but Kestrel player never checks, played it, and the page still never saw its ad finish. WHAT CHANGED: 1) Kestrel player no longer takes over a file your block lists name (an advertisement): the page plays it itself and Shields cancels it, so the site sees the ad fail and goes on to the film. 2) A video the page meant to start by itself whose file the block lists would cancel is now let go at once, so the ad fails by itself and the film shows up without you touching the ad (nothing is downloaded, the request is cancelled). 3) An ad video laid exactly over the film video is never handed over to Kestrel player, even when its host is not on a list. NOT TESTED ON YOUR TABLET: all of it. I ran 12 new tests in a headless Chromium and unit guards, but I could not load the site on the tablet. THE LAG IS NOT FIXED: I read the site code and measured it on a computer slowed down 6 times: its own scripts are modest (about 1.5 seconds of long tasks), Shields are not the cost (4.3 s load with Shields up and down), and touching a card does not request previews in a burst. I could not find one cause I can prove without the tablet, so I changed nothing for it. If the lag is still there after this update, scroll the site for a minute, press Send now in Settings > Live diagnostics, and tell me if it is the home page or a film page.

## Do this next
ship.sh gates and releases this (gecko)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  3166def9 ckpt 4844: VF2 code complete (gate release of listed autoplay ad + hand-over declines l
  505ab39d ckpt 4843: VF2a code: gate-main.js releases a held AUTOPLAY video whose file Shields li
  216a6084 ckpt 4842: VF2: cause of the ad-only video FOUND (hand-over of a filter-listed ad file;
  aceebffc ckpt 4841: VF2 recorded in TASKS (owner msg: bdsmvilla lag + videos not loading + ad-on
  385396e3 ckpt 4840: alpha130 RELEASED + recorded (https://github.com/tjshea90/Browser/releases/t
  b092a3ad ckpt 4839: alpha130 gated+pushed; android.yml dispatched ONCE: run 47398497047 - DO NOT
  ffb07490 ckpt 4838: gated kestrel-g-v0.3.0-alpha130 (gecko code 231) and pushed it: handoff self
  f2e65a59 ckpt 4837: pre-ship: alpha130: web videos stay inside the website until YOU press full 
  c1d7c17a ckpt 4836: alpha129 RELEASED+recorded (https://github.com/tjshea90/Browser/releases/tag
  ca3d4550 ckpt 4835: VF1a/b code done: VideoFlow.start never launches the full-screen own player 
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
