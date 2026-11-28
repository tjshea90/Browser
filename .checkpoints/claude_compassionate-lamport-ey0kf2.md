# CHECKPOINT 3694 — read me first, then TASKS.md

**Written:** 2026-11-28T22:02:45Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/compassionate-lamport-ey0kf2` · **builds on:** `c271c921` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha118 (gecko code 219) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref claude/compassionate-lamport-ey0kf2, inputs {"app":"gecko","full_build":"true","note":"alpha118: four things you asked for. (1) Clear browsing data now keeps you signed in to the sites you choose. History has a Clear data button (Settings > Clear browsing data now opens the same screen): tick History, Cookies and other site data, Cached images and files, Site permissions, and below them a list of sites to keep signed in to, the way Chrome keeps important sites. The list starts ticked for sites that look signed in (claude.ai, e-mail and so on) and for what you kept last time; you can untick, tick, or add a site by name. Everything else is cleared. Keeping one Google site keeps the whole Google login, and the same for Microsoft, Proton, claude.ai and a few more. Clear when the app is closed keeps the same sites. (2) The keyboard inside Kestrel learns nothing while a private tab is in use, even if you move to a regular tab before pressing Go; the strip says Private tab: nothing is learned, like Gboard incognito. Regular tabs learn as before. (3) I read your diagnostics and both Auto-tune runs: nothing proves a different setting is better, so no default changed; the Auto-tune list no longer includes Calmer redrawing (rejected twice) and the Rust font reader (it does not exist in this engine). The one advice that matches the numbers: close tabs you are not using, the engine was ended 11 times even with Few tabs kept ready. Not run on the tablet: the new screen, a real clear with kept sites, and whether the engine profile folder holds the site list where expected: after you use it once, Settings > Live diagnostics > Send now, and the upload shows a storage clear-flow line that proves it."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha118), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha118 "alpha118: four things you asked for. (1) Clear browsing data now keeps you signed in to the sites you choose. History has a Clear data button (Settings > Clear browsing data now opens the same screen): tick History, Cookies and other site data, Cached images and files, Site permissions, and below them a list of sites to keep signed in to, the way Chrome keeps important sites. The list starts ticked for sites that look signed in (claude.ai, e-mail and so on) and for what you kept last time; you can untick, tick, or add a site by name. Everything else is cleared. Keeping one Google site keeps the whole Google login, and the same for Microsoft, Proton, claude.ai and a few more. Clear when the app is closed keeps the same sites. (2) The keyboard inside Kestrel learns nothing while a private tab is in use, even if you move to a regular tab before pressing Go; the strip says Private tab: nothing is learned, like Gboard incognito. Regular tabs learn as before. (3) I read your diagnostics and both Auto-tune runs: nothing proves a different setting is better, so no default changed; the Auto-tune list no longer includes Calmer redrawing (rejected twice) and the Rust font reader (it does not exist in this engine). The one advice that matches the numbers: close tabs you are not using, the engine was ended 11 times even with Few tabs kept ready. Not run on the tablet: the new screen, a real clear with kept sites, and whether the engine profile folder holds the site list where expected: after you use it once, Settings > Live diagnostics > Send now, and the upload shows a storage clear-flow line that proves it."
NEVER ship kestrel-g-v0.3.0-alpha118 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  dd437607 ckpt 3688: KPV1: MiniNav typedPrivate latch + strip hint + 4 tests (green); CLR1/CLR2: 
  4b53309a ckpt 3677: CLR1+CLR2 core+app+gecko code compiles and core tests pass (core KeepSites +
  c8129331 ckpt 3653: wrote the owner's four 2026-11-28 requests into TASKS.md (ND7 diag+autotune 
  6d686bca ckpt 3620: KBR40d DONE: Kestrel G alpha117 released and recorded (https://github.com/tj
  30c7bb83 ckpt 3616: keyboard link: the Kestrel keyboard engine is Swoop 0.7.0-alpha18 now (pin 0
  91b65b71 ckpt 3615: Browser CLAUDE.md now says the keyboard engine, word list and shape network 
  95c93622 ckpt 3613: fix for ckpt 3611 (which recorded its fast self-test RED): the built-in exte
  47142699 ckpt 3611: keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): t
  b2dc6b3f ckpt 3609: alpha116 (gecko code 217) gated green by ship.sh and DISPATCHED: android.yml
  7de7dd59 ckpt 3608: gated kestrel-g-v0.3.0-alpha116 (gecko code 217) and pushed it: handoff self
```

(5 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
