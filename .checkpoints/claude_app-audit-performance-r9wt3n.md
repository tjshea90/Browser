# CHECKPOINT 6495 — read me first, then TASKS.md

**Written:** 2026-12-11T02:48:55Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `846c622f` (this checkpoint is the commit after it)

## Just done
pre-ship: alpha146: the two follow-up audits of alpha145 checked claim by claim, only the proven parts fixed. WHAT YOU ASKED: do not assume the new reports are correct, implement only what is verified. WHAT CHANGED: (1) NO DOUBLE START OF THE AD-BLOCK ENGINE LOADER: when you opened the app while a background list update was finishing, both could start the loader at the same moment (two threads reading the same files); now exactly one starts it. (2) NOTHING IS PHOTOGRAPHED WHILE YOU ARE AWAY: a page that finished loading after you left the app no longer causes a screen read-back for a thumbnail or a last-look picture nobody sees. (3) THE POPUP ICON IS NOT SHOWN WHILE YOU ARE AWAY: a popup blocked after you left is still counted, but no icon is put up that would sit there with an old address when you come back. (4) A FAILED UPDATE LOOK IS REMEMBERED ACROSS A RESTART: the 30 minute pause after a failed look for ad-block lists or a new release used to be forgotten when Android restarted the app, so on the flaky hotspot every cold start tried again; now it is kept. (5) NEW EVIDENCE COUNTERS: Diagnostics now counts how often you left the app before the 20 second wait for the looks or the 25 second wait for the cache tidy had run, so the next report can show whether short visits starve them. (6) HONEST SLEEP NOTE: each away line now says main-process cpu. (7) DOCS: the working agreement and the brief no longer say lists are looked at 90 seconds after start, that the update is only downloaded after you tap it, or that the engine is GeckoView 160. CHECKED AND LEFT ALONE, WITH REASONS: starting the update download only while the app is in front (you asked for background downloads; the page cap already holds it to 150 KB per second while a page loads), mandatory checksums or a version floor (the same release holds both and Android checks the signature), dropping list ETags when a compile fails (it would re-download every list every 30 minutes), exit guards of the daily jobs (already there), two timers at start-up (one is only a log line, the other sets the Recents card), the speed session fingerprint trade-off and the block decision cache (both wait for tablet numbers). NOT RUN ON THE TABLET: all of it was unit-tested and compiled only; please watch that Home, page loading, the popup icon and update checks still behave, then send Diagnostics.

## Do this next
ship.sh gates and releases this (gecko)

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  3c32c564 ckpt 6492: AUD5: both follow-up audits checked (research/AUD5_FOLLOWUP_VERIFICATION_202
  a3c63bf7 ckpt 6486: AUD5: owner's two follow-up audits (Muse + Gemini on alpha145) saved verbati
  7207ca93 ckpt 6484: alpha145 (code 246) SHIPPED: run 48694585933 green (check, test-jvm, test-js
  87c7d42f ckpt 6481: alpha145 (code 246) dispatched: android.yml run 48694585933 (gecko, full_bui
  bc9d2356 ckpt 6480: gated kestrel-g-v0.3.0-alpha145 (gecko code 246) and pushed it: handoff self
  f8c0b87b ckpt 6476: handoff manifest saved (.handoff)
  b0d330aa ckpt 6463: SPD1 shipped: alpha144 (245) run 48691418936 green, Release recorded in BUIL
  bf8c53db ckpt 6471: AUD4: Muse report checked (research/AUD4_MUSE_VERIFICATION_2026-12-11.md); f
  7e72a6c8 ckpt 6461: AUD4: owner request (Muse report) written into TASKS BEFORE code; report sav
  72a623e8 ckpt 6449: alpha144 dispatched: android.yml run 48691418936 (gecko, full_build) on clau
```

(2 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
