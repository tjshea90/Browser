# CHECKPOINT 4823 — read me first, then TASKS.md

**Written:** 2026-12-04T02:44:50Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-08246583-9xx85y` · **builds on:** `760399af8` (this checkpoint is the commit after it)

## Just done
pre-ship: alpha127: the notification that keeps your page ready now goes away when Kestrel is cleared from Recents. WHAT YOU ASKED: when you press the Back to custom launcher tile, the Kestrel notification that keeps web pages alive stays in the notification panel, even in the locked custom launcher; find a way to force stop Kestrel on that button or otherwise hide the notification. WHAT I FOUND: while Kestrel is away it runs one quiet service (the notification Kestrel is keeping your page ready), so that Android takes other things first and your page is still there when you come back. Android stops such a service when its app is cleared from Recents or swiped away ONLY if the app asks for that in its manifest (the setting is called stopWithTask, and Android's own default is NOT to stop it). Kestrel never asked: a comment in our manifest said the default was the other way round, which was wrong. So the launcher's tile cleared Recents, but the service and its notification stayed until the hour was up or you pressed Let go. The launcher's own emulator test showed the same thing earlier with a test service: without the setting the service survives a Recents clear, with it the service ends. WHAT CHANGED: (1) Kestrel now sets stopWithTask on this one service: when Kestrel is cleared from Recents (by the launcher's tile or icon return, Clear all, or a swipe) Android stops the service, the notification goes at once and Kestrel lets go of its memory when nothing is on screen. (2) A test now pins the setting and the wrong comment is corrected, so the mistake cannot come back. Nothing else changed: leaving Kestrel with Home still keeps the page ready for the time you chose in Settings, Appearance, Keep the page ready when I leave, and downloads are untouched. NOT PROVEN: nothing was run on the tablet, and I did not run Kestrel itself through the launcher's tile; the proof is Android's rule, the test service on the emulator and a unit test of the manifest. One small risk I cannot rule out: if Kestrel is cleared from Recents within a fraction of a second after you leave it, Android can end the service before it has finished starting, which on Android 10 makes the app log a crash in a process that is closing anyway. If the notification still shows after the tile, send a tablet report right after you press it. Until then, Settings, Appearance, Keep the page ready when I leave, Off removes the notification for good (the cost: the engine may be killed while the app is away and the page then reloads).

## Do this next
ship.sh gates and releases this (gecko)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  93ec0f42e ckpt 4822: KH1 written in the owner's words (launcher message 2026-12-04: Kestrel's ke
  6435dacfa ckpt 4821: AX1 done: browser alpha126 shipped and recorded, call overlay v0.2.212 rele
  e55683ebf ckpt 4820: alpha126 SHIPPED: run 47202017256 green, Release kestrel-g-v0.3.0-alpha126 
  d711e2446 ckpt 4819: gated kestrel-g-v0.3.0-alpha126 (gecko code 227) and pushed it: handoff sel
  8dd8609bb ckpt 4818: AX1c coded and tested: PageA11y Automatic keeps the engine off unless a scr
  0acfd2fcc ckpt 4817: AX1a done: claim table research/A11Y_REVIEWS_2026-12-03.md written and chec
  33b2cef7e ckpt 4816: AX1 written into TASKS.md in the owner's words (five other-AI reviews of th
  161f1be6d ckpt 4815: YL2 SHIPPED: alpha125 (gecko code 226) is released and recorded: run 471890
  496a7f6e4 ckpt 4814: alpha125 (gecko code 226): gates green (handoff self-test 114, :core:test, 
  6481a106c ckpt 4813: gated kestrel-g-v0.3.0-alpha125 (gecko code 226) and pushed it: handoff sel
```

(7 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
