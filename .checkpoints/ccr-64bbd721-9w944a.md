# CHECKPOINT 4829 — read me first, then TASKS.md

**Written:** 2026-12-04T17:19:07Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `e58ca029` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha128 (gecko code 229) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-64bbd721-9w944a, inputs {"app":"gecko","full_build":"true","note":"alpha128: PDF files now download by themselves, like in Brave. WHAT YOU ASKED: a statement from api.apexclearing.com just hung in Kestrel G, while Brave downloads it by itself. WHAT I FOUND: your diagnostics show that page open three times and never painting anything (the first time it stayed open 44 seconds), and several blank tabs left over from it. Kestrel G has the Firefox engine built-in PDF viewer, so a PDF that a site sends to be shown in the page is opened inside that viewer on this tablet, which can take very long or never finish for a many-page statement. Brave on Android has no viewer, so it always downloads. I did not see the statement itself, so this is the most likely cause, not proven. WHAT CHANGED: the engine PDF viewer is now off by default, so a PDF goes to Kestrel own download manager (banner, Downloads screen, open it with any PDF app). If you want the in-page viewer back: Settings > Downloads > Open PDF files in the page. The log also now records every file a page hands over (site name, type, size, how long the page waited; never the address, nothing for a private tab), because until now no download step was logged at all. NOT TESTED ON YOUR TABLET: that this statement now downloads. Please try it again, then press Send now in Settings > Live diagnostics so I can read the new download handed line."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha128), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha128 "alpha128: PDF files now download by themselves, like in Brave. WHAT YOU ASKED: a statement from api.apexclearing.com just hung in Kestrel G, while Brave downloads it by itself. WHAT I FOUND: your diagnostics show that page open three times and never painting anything (the first time it stayed open 44 seconds), and several blank tabs left over from it. Kestrel G has the Firefox engine built-in PDF viewer, so a PDF that a site sends to be shown in the page is opened inside that viewer on this tablet, which can take very long or never finish for a many-page statement. Brave on Android has no viewer, so it always downloads. I did not see the statement itself, so this is the most likely cause, not proven. WHAT CHANGED: the engine PDF viewer is now off by default, so a PDF goes to Kestrel own download manager (banner, Downloads screen, open it with any PDF app). If you want the in-page viewer back: Settings > Downloads > Open PDF files in the page. The log also now records every file a page hands over (site name, type, size, how long the page waited; never the address, nothing for a private tab), because until now no download step was logged at all. NOT TESTED ON YOUR TABLET: that this statement now downloads. Please try it again, then press Send now in Settings > Live diagnostics so I can read the new download handed line."
NEVER ship kestrel-g-v0.3.0-alpha128 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  0d8bf575 ckpt 4828: PDF1c code written: Prefs.pdfInPage (default off), GeckoEngine tri(pdfjs.dis
  a362b41a ckpt 4827: PDF1 recorded in TASKS: diag review of apexclearing hang; hypothesis = inlin
  9952f0db ckpt 4826: alpha127 RELEASED and RECORDED: android.yml run #329 id 47255678370 green, R
  c2434b49 ckpt 4825: KH1c: alpha127 (gecko code 228) gated by ship.sh (handoff self-test, :core:t
  66ba7dd2 ckpt 4824: gated kestrel-g-v0.3.0-alpha127 (gecko code 228) and pushed it: handoff self
  0e4495f0 ckpt 4823: pre-ship: alpha127: the notification that keeps your page ready now goes awa
  93ec0f42 ckpt 4822: KH1 written in the owner's words (launcher message 2026-12-04: Kestrel's kee
  6435dacf ckpt 4821: AX1 done: browser alpha126 shipped and recorded, call overlay v0.2.212 relea
  e55683eb ckpt 4820: alpha126 SHIPPED: run 47202017256 green, Release kestrel-g-v0.3.0-alpha126 h
  d711e244 ckpt 4819: gated kestrel-g-v0.3.0-alpha126 (gecko code 227) and pushed it: handoff self
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
