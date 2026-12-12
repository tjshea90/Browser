# CHECKPOINT 6879 — read me first, then TASKS.md

**Written:** 2026-12-12T16:10:03Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a0764b69-0eplqm` · **builds on:** `80d31016` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha158 (gecko code 259) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-a0764b69-0eplqm, inputs {"app":"gecko","full_build":"true","note":"alpha158: the moving test pages were laggy because Kestrel was drawing with the processor; one tap puts the graphics chip back, and Focused runs test what is still unclear. WHAT YOU SENT: your first Focused run and a screenshot of the moving test page with: This test used to be very smooth on all settings but now it is laggy. CAUSE: since early this morning (between 00:05 and 00:43 your time) Kestrel draws pages with the processor, not with the graphics chip (its default). Your own runs show it: CSS animation 33 pictures a second now against 64 before, 8 moving tiles 40 against 67, late pictures 2.9 % against 0.6 %. No automatic switch wrote a log line, so it was probably changed in Settings; Kestrel now logs every change of that choice. FIX: the Auto-tune screen says when the processor draws and has a button, Draw with the graphics chip again (default); Settings > Network lab > How pages are drawn does the same. FOCUSED RUN: your run measured three settings (none helped: compiling scripts on a helper core, one style thread, smaller picture tiles) and five graphics-chip settings were skipped because the processor was drawing. One test could never work (keeping the pre-drawn edges 15 s: your Scroll feel already keeps them 3 minutes and set that over the test), so it is retired. Focused now uses its whole 50 minutes (it stopped after 26) for more exact answers, counts a setting as done only when the answer is clear, and tests never-measured settings first. Your screen has one mode, 65 Hz, no 60 Hz mode. NOT RUN ON THE TABLET: everything; unit tests and the engine-code compile here only."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha158), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha158 "alpha158: the moving test pages were laggy because Kestrel was drawing with the processor; one tap puts the graphics chip back, and Focused runs test what is still unclear. WHAT YOU SENT: your first Focused run and a screenshot of the moving test page with: This test used to be very smooth on all settings but now it is laggy. CAUSE: since early this morning (between 00:05 and 00:43 your time) Kestrel draws pages with the processor, not with the graphics chip (its default). Your own runs show it: CSS animation 33 pictures a second now against 64 before, 8 moving tiles 40 against 67, late pictures 2.9 % against 0.6 %. No automatic switch wrote a log line, so it was probably changed in Settings; Kestrel now logs every change of that choice. FIX: the Auto-tune screen says when the processor draws and has a button, Draw with the graphics chip again (default); Settings > Network lab > How pages are drawn does the same. FOCUSED RUN: your run measured three settings (none helped: compiling scripts on a helper core, one style thread, smaller picture tiles) and five graphics-chip settings were skipped because the processor was drawing. One test could never work (keeping the pre-drawn edges 15 s: your Scroll feel already keeps them 3 minutes and set that over the test), so it is retired. Focused now uses its whole 50 minutes (it stopped after 26) for more exact answers, counts a setting as done only when the answer is clear, and tests never-measured settings first. Your screen has one mode, 65 Hz, no 60 Hz mode. NOT RUN ON THE TABLET: everything; unit tests and the engine-code compile here only."
NEVER ship kestrel-g-v0.3.0-alpha158 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  80d31016 ckpt 6878: ATV5a-e,g ticked; research/AUTOTUNE_V5_FOCUSED_RUN1.md; useChip button + bri
  546fe6bf ckpt 6874: ATV5c/d code + tests green (optimizer 52/52): dp_expiry retired (applyScroll
  1796bc61 ckpt 6868: ATV5: owner's first Focused run (alpha157) received; written into TASKS.md a
  c82f323e ckpt 6867: alpha157 SHIPPED and recorded: run 48945263654 green, Release https://github
  f992d5a9 ckpt 6865: alpha157 build DISPATCHED: run 48945263654, ref ccr-a0764b69-0eplqm sha aa20
  aa204ddd ckpt 6864: gated kestrel-g-v0.3.0-alpha157 (gecko code 258) and pushed it: handoff self
  3bafb01a ckpt 6863: ATV4a-c ticked; version 258 / 0.3.0-alpha157, ext 1.0.258; note docs/handoff
  fc48b223 ckpt 6861: ATV4b+c code: RunMode.FOCUSED (4 rounds, 50 min, 4 arms), Catalog.MEASURED +
  1e1a85b8 ckpt 6851: ATV4a research/AUTOTUNE_V4_FOCUS.md: measured vs never-measured arms from th
  ff2bace2 ckpt 6849: ATV4: owner message 2026-12-12 written into TASKS.md (focused short Auto-tun
```
