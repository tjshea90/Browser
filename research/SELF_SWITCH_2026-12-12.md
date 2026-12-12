# Drawing switched to the processor by itself (2026-12-12) - DSW1

Owner, 2026-12-12T17:03Z: "I never changed drawing to the processor. It must have been either an auto tune test or update".

## What the uploads show

Saved settings in the two diagnostics uploads around the switch (Kestrel-Private `diag/2026-12-12/`):

| key | 000831 (alpha152) | 063117 (alpha155) |
| :- | :- | :- |
| lab_soft | false | **true** |
| draw_trial | 1 | **0** |
| a11y_mode | 2 (Always off) | **1 (Always on)** |
| a11y_engine | off | **on** |
| lab_fps30 | true | false (Auto-tune base of 04:17, the owner's earlier choice) |

Nothing else changed. A backup restore would have changed more keys. The owner chose nothing. **lab_soft=true + draw_trial=0** is what `GeckoPrefs.trialSwitchedOff` writes outside an Auto-tune run. **a11y_mode=1** is what `GeckoPrefs.a11yEngineStarting` writes when `PageA11y.atStart` gives up. Both safety nets count the same thing: two starts in a row that left their start mark, meaning the engine had not drawn for 15 s, the app was not left in an ordinary way, and the process was gone at the next start. Both fired together, so the cause is that kind of start. It was not the owner, a backup, or the update.

Timeline (journal `run start` lines and the two Auto-tune reports):

- **Before 03:14 UTC:** alpha155 was installed (`update install ... alpha155.dm`).
- **03:14:** Snapshot run 031446. The graphics chip draws.
- **04:17:26:** BrowserActivity start. The owner leaves it at +6.7 s for Auto-tune; the mark is cleared ("not counted as a failed start").
- **04:17:54 to 05:05:00:** Standard run 041754. 45 engine starts, video lab, finish. `Settings after: draw_trial=1`; report `draw_mode` is `graphics chip (trial 1)`.
- **05:05 to 05:43:** no journal line at all.
- **05:43:40:** first start with `draw-prefs ... software=true` and `a11y mode=on`. No `draw-trial reverted` or `a11y gave up` line in this process, so the switch happened in an earlier, invisible process.

## Why the lines are missing (fixed: DSW1b)

`LiveDiag` saves its journal every 25 lines (`FLUSH_EVERY`) and after an upload. A process that ends by a kill loses up to 24 of its last lines. That covers every Auto-tune restart (`ProcessRestart` kills 400 ms after the request), `ProcessLife.exitIfIdle`, and a process that dies. Not one line of the 45 Auto-tune processes survived: no `run start`, no `opt ...`. The `opt` and `paint` layers were not even allowed by `DiagPolicy`. The short processes that would have explained the switch are exactly the ones that lose their lines.

## What closes the holes (alpha159)

- **DSW1a (core `SelfSwitch`):** the browser shows ONE message the next time it is on screen. It says what changed and why, in Kestrel's own words (`drawTrialWhy` / `drawNote` / `a11yWhy`), and has two buttons:
  - "Put my choices back": the graphics chip with fixes, plus the accessibility choice from before (`a11y_before`, or Automatic when an older version switched it), then one restart.
  - "Keep it this way".
  The message also covers the switch that already happened under alpha155: its reasons are still saved, so the owner's tablet will finally show WHICH rule fired. The answer is remembered by a key that includes `self_switch_at`, so a later switch with the same reason asks again. The message is never shown during an Auto-tune run, nor over typing, a sheet, the tab grid, full screen or the update dialog.
- **DSW1b:**
  - `LiveDiag.saveNow()` runs right before ProcessRestart's kill and ProcessLife's own exit.
  - `LiveDiag.saveSoon()` runs right after `draw-trial reverted`, `a11y gave up` and `paint fallback`.
  - `DiagPolicy` lets `opt start/pause/page-died/guard/guard-failed/restart/finish/wedged` and `paint report/fallback` through. The lab's page loads and samples stay out.
  - The snapshot carries `Choices: drawing=... (switched by itself: why); page accessibility=...`.
  - Settings logs the accessibility choice (`engine a11y-choice`), like the drawing choice since alpha158.
- **DSW1c:**
  - `ProcessLife.exitIfIdle` (no screen left, nothing busy: the person left) takes away the start marks THIS process set, and writes the change to disk (`commit`) before the kill. A process that never started the engine (a daily job) leaves an older mark alone, because that mark is evidence.
  - `ProcessRestart` writes the cleared marks with `commit` instead of `apply` before its 400 ms kill.
  - The Auto-tune screen's first test page that loads correctly settles the start (`GeckoPrefs.startSettled`), like 15 s of drawing in the browser. Before this, only BrowserActivity took the marks away, so a process that showed only the Auto-tune screen kept them.

## Still unknown

Which two starts left their marks between 05:05 and 05:43. Two candidates fit the code:

- A process that showed only Auto-tune screens and ended without the browser screen ever settling it.
- A start that died in front.

The message on the tablet will show the saved reason (`two starts in a row ... ended while the app was in front` or `the page process crashed within 3 minutes`), and from alpha159 on the journal keeps the lines.

Tests: core `SelfSwitchTest` (7), plus the `OwnerRulesTest` restart tests pointed at `restartKestrel`.

## Second finding: the PLAIN mode at 17:05 UTC (DSW1e)

The 17:07:35 upload came from alpha158's first process, which had been running for 120 s. It holds `lab_soft=false`, `draw_trial=0`, `a11y_mode=1`, and the engine read-back at 17:05:56 shows `software=false use-optimized-shaders=true`. That is the PLAIN graphics chip without the Mali fixes, the mode that cut text and pictures in alpha89-91.

GL2b's `leavePlain` moves out of PLAIN at every start, but was skipped while `autoTuneActive` (any run that is not DONE, a PAUSED one included). An Auto-tune run writes only the trial number (its base), never `lab_soft`, so two things together are PLAIN:
- a run whose base had the processor (trial 0);
- the person's own choice of the graphics chip (`lab_soft` false).

A paused run writes its base at every start (OptimizerGuard). That upload has no `engine draw-choice` line, so the switch was not made with alpha158's button and not in alpha158's Settings. The `opt` lines of that window could not be uploaded before alpha159.

Fix: `leavePlain` runs during a run too. No run ever means PLAIN, because Settings offers only the processor or the chip with the fixes. The next Auto-tune file's "Settings before" will show which run was unfinished.
