# CHECKPOINT 6906 — read me first, then TASKS.md

**Written:** 2026-12-12T17:43:13Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a0764b69-0eplqm` · **builds on:** `87b9bc2f` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha159 (gecko code 260) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-a0764b69-0eplqm, inputs {"app":"gecko","full_build":"true","note":"alpha159: you were right, you did not switch drawing to the processor: Kestrel did it by itself, and now it tells you and puts it back with one tap. WHAT YOU SENT: I never changed drawing to the processor. It must have been either an auto tune test or update. WHAT HAPPENED: between your 00:08 and 06:31 uploads (UTC) exactly two choices changed, both by Kestrel's own start safety nets: How pages are drawn went to the processor AND Page accessibility went from Always off to Always on. Both only switch after two engine starts in a row that end before the page has drawn for 15 seconds (meant for a graphics driver that stops the app from opening). It was not the update: alpha155 was installed before your 03:14 run, which still drew with the graphics chip, and the 04:17 run ended at 05:05 with the graphics chip saved. The lines that say which starts did it were lost: the diagnostics kept their last lines only every 25 lines, and Auto-tune restarts end the app with a kill. FIX: 1. The next time the browser is on screen it shows ONE message with what changed and why, and a button, Put my choices back (graphics chip and your accessibility choice, one restart), or Keep it this way. This also covers the switch that already happened on your tablet. 2. An ordinary end (you left the app, or Auto-tune restarted it) never counts as a failed start any more, and the Auto-tune screen's own test pages count as a good start. 3. The diagnostics keep the last lines before every restart and right after any self-switch, include what Auto-tune did, and name both choices and why they last changed. 4. Your 17:07 upload showed alpha158 starting with the graphics chip WITHOUT its fixes (the old mode that cut text and pictures), because Kestrel did not correct that mode while an unfinished or paused Auto-tune run existed. It now corrects it at every start, also during Auto-tune. NOT RUN ON THE TABLET: everything; unit tests and the engine-code compile here only."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha159), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha159 "alpha159: you were right, you did not switch drawing to the processor: Kestrel did it by itself, and now it tells you and puts it back with one tap. WHAT YOU SENT: I never changed drawing to the processor. It must have been either an auto tune test or update. WHAT HAPPENED: between your 00:08 and 06:31 uploads (UTC) exactly two choices changed, both by Kestrel's own start safety nets: How pages are drawn went to the processor AND Page accessibility went from Always off to Always on. Both only switch after two engine starts in a row that end before the page has drawn for 15 seconds (meant for a graphics driver that stops the app from opening). It was not the update: alpha155 was installed before your 03:14 run, which still drew with the graphics chip, and the 04:17 run ended at 05:05 with the graphics chip saved. The lines that say which starts did it were lost: the diagnostics kept their last lines only every 25 lines, and Auto-tune restarts end the app with a kill. FIX: 1. The next time the browser is on screen it shows ONE message with what changed and why, and a button, Put my choices back (graphics chip and your accessibility choice, one restart), or Keep it this way. This also covers the switch that already happened on your tablet. 2. An ordinary end (you left the app, or Auto-tune restarted it) never counts as a failed start any more, and the Auto-tune screen's own test pages count as a good start. 3. The diagnostics keep the last lines before every restart and right after any self-switch, include what Auto-tune did, and name both choices and why they last changed. 4. Your 17:07 upload showed alpha158 starting with the graphics chip WITHOUT its fixes (the old mode that cut text and pictures), because Kestrel did not correct that mode while an unfinished or paused Auto-tune run existed. It now corrects it at every start, also during Auto-tune. NOT RUN ON THE TABLET: everything; unit tests and the engine-code compile here only."
NEVER ship kestrel-g-v0.3.0-alpha159 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  5ab81ca5 ckpt 6904: DSW1e coded: leavePlain also during an unfinished Auto-tune run (17:07 uploa
  b4e7fcf0 ckpt 6899: DSW1a-c coded: core SelfSwitch + browser message with put-back, LiveDiag.sav
  6e2b1c77 ckpt 6883: DSW1 written down: owner says they never chose the processor; diag evidence 
  15c5ef28 ckpt 6882: alpha158 SHIPPED and recorded: run 48995865025 green, Release https://github
  f3e4cd27 ckpt 6880: alpha158 build DISPATCHED: run 48995865025, ref ccr-a0764b69-0eplqm sha 73dd
  73ddd812 ckpt 6879: gated kestrel-g-v0.3.0-alpha158 (gecko code 259) and pushed it: handoff self
  80d31016 ckpt 6878: ATV5a-e,g ticked; research/AUTOTUNE_V5_FOCUSED_RUN1.md; useChip button + bri
  546fe6bf ckpt 6874: ATV5c/d code + tests green (optimizer 52/52): dp_expiry retired (applyScroll
  1796bc61 ckpt 6868: ATV5: owner's first Focused run (alpha157) received; written into TASKS.md a
  c82f323e ckpt 6867: alpha157 SHIPPED and recorded: run 48945263654 green, Release https://github
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
