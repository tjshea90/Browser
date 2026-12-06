# CHECKPOINT 4898 — read me first, then TASKS.md

**Written:** 2026-12-06T19:53:56Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-5f72d186-c5h7wz` · **builds on:** `86aa0bd6` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha140 (gecko code 241) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-5f72d186-c5h7wz, inputs {"app":"gecko","full_build":"true","note":"alpha140: an optional lighter Google results page, and a fix to how the diagnostics are read. WHAT YOU SAID: look at the latest diagnostics and see if anything can be improved or made faster. WHAT I FOUND (93 uploads, newest alpha139 today): the browser is inside its own good ranges almost everywhere (first picture 0.8 s, typing 8 ms, tab switch 0.2 s, film frames dropped 1 %). The one big cost is Google search results, 29 percent of all your page loads: the page paints in 0.7 s and then keeps the tablet busy for about 10 s with its own scripts, and no engine setting you tried has changed that. Two numbers that looked like wins were not: claude.ai got faster because claude.ai itself changed (about 1100 requests a load down to about 250 on 12-04, before Compile scripts was on), and most of the Back place missed lines are the app own record lagging, not you losing your place. WHAT CHANGED: Settings > Search has a new switch, Lighter Google results (experiment), OFF by default. On, searches you type in the address bar open Google Web view (links only, no AI overview, answer boxes or carousels), which should be a much lighter page for this tablet. It is still Google; other search engines are never touched. The diagnostics A/B now splits Google page times by this switch, and every A/B line now shows requests per load and says when the SITE changed, so a site change is not mistaken for a setting. WHAT TO DO: turn the switch on, search as usual for a day, then Settings > Live diagnostics > Send now; if the page times for www.google.com do not drop I will say so and take it out. Also, the tablet advisor says Settings > Appearance > Tabs kept ready can go from Few (2) to Automatic (864 MB free, no engine kill when tabs slept). NOT run on the tablet: the switch has unit tests and the build compiles, but I could not open Google from here, so that the Web view is lighter on your tablet is unproven until you try it."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha140), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha140 "alpha140: an optional lighter Google results page, and a fix to how the diagnostics are read. WHAT YOU SAID: look at the latest diagnostics and see if anything can be improved or made faster. WHAT I FOUND (93 uploads, newest alpha139 today): the browser is inside its own good ranges almost everywhere (first picture 0.8 s, typing 8 ms, tab switch 0.2 s, film frames dropped 1 %). The one big cost is Google search results, 29 percent of all your page loads: the page paints in 0.7 s and then keeps the tablet busy for about 10 s with its own scripts, and no engine setting you tried has changed that. Two numbers that looked like wins were not: claude.ai got faster because claude.ai itself changed (about 1100 requests a load down to about 250 on 12-04, before Compile scripts was on), and most of the Back place missed lines are the app own record lagging, not you losing your place. WHAT CHANGED: Settings > Search has a new switch, Lighter Google results (experiment), OFF by default. On, searches you type in the address bar open Google Web view (links only, no AI overview, answer boxes or carousels), which should be a much lighter page for this tablet. It is still Google; other search engines are never touched. The diagnostics A/B now splits Google page times by this switch, and every A/B line now shows requests per load and says when the SITE changed, so a site change is not mistaken for a setting. WHAT TO DO: turn the switch on, search as usual for a day, then Settings > Live diagnostics > Send now; if the page times for www.google.com do not drop I will say so and take it out. Also, the tablet advisor says Settings > Appearance > Tabs kept ready can go from Few (2) to Automatic (864 MB free, no engine kill when tabs slept). NOT run on the tablet: the switch has unit tests and the build compiles, but I could not open Google from here, so that the Web view is lighter on your tablet is unproven until you try it."
NEVER ship kestrel-g-v0.3.0-alpha140 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  86aa0bd6 ckpt 4897: alpha140 version bumped (code 241, extension 1.0.241), release note written 
  aeb977b8 ckpt 4896: DX1b-1 + DX1b-2 done and green: SearchLite (opt-in Google Web view, Prefs.go
  cfcb78ba ckpt 4895: DX1a done: research/DIAG_2026-12-06.md written (Google results = 29% of load
  a0a349c2 ckpt 4894: DX1 written into TASKS.md (owner: look at the latest diagnostics, improve / 
  156db016 ckpt 4893: alpha139 released and recorded (run 47537814164 green, tag kestrel-g-v0.3.0-
  a12a3255 ckpt 4892: alpha139 (code 240) shipped to the gates, workflow dispatched ONCE: run 4753
  f20b625b ckpt 4891: gated kestrel-g-v0.3.0-alpha139 (gecko code 240) and pushed it: handoff self
  aacaef24 ckpt 4890: VF2k code written (not yet green): PageA11y.servicesNote + settingsNote word
  b4d71b4b ckpt 4889: VF2j read: Lighter motion ACTED (CSS transitions 17.8 s -> 29 ms inside the 
  bbfd5d12 ckpt 4888: VF2j (diagnostics for the Lighter motion experiment sent) and VF2k (keeps sh
```
