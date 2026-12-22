# CHECKPOINT 7126 — read me first, then TASKS.md

**Written:** 2026-12-22T09:34:16Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/spd2-speed-claims-v8n4qa` · **builds on:** `c3213096` (this checkpoint is the commit after it)

## Just done
SPD2b lab run 51018099684 read and written down (research/SPD2 file sections 4-5): script memory cache -86 % on repeat visits, but a blocked script runs from it after Shields go up; handover skip at most -25 % on a module-only page and weaker blocking: not built

## Do this next
SPD2c: build the switch lab_jscache (off): GeckoPrefs.labOverrides, Settings row, 8th field of the cfg answer, background.js empties the cache (webRequest.handlerBehaviorChanged) when a site that was Shields-off is judged again and when the lists change; pagetime counter; web tests; then lab spd2 again

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M research/SPD2_SPEED_CLAIMS_2026-12-22.md

## Last ten checkpoints
```
  04b22a4c ckpt 7124: SPD2a: the three claims checked in the Firefox 162 source, our code and the 
  368719a5 ckpt 7122: LDR1 finished: kestrel-g-v0.3.0-alpha168 (code 269) released by run 50942416
  d127108a ckpt 7120: release check fixed: tools/verify-apk.sh used echo LIST | grep -q under pipe
  e211f5d7 ckpt 7119: PageTimesTest: my new test shared the host name of an older one (hop.example
  612d39b1 ckpt 7118: alpha168 (code 269) bumped and pushed: handoff self-test green here, core su
  d870222e ckpt 7115: LDR1c after the separate review: 304 case of the video finder's probe, slow 
  471d7849 ckpt 7114: LDR1c: the loadUrl change taken out again (tiny gain, and a Home icon of the
  e4435b06 ckpt 7113: LDR1c part 2: loadUrl drops the old saved list of a sleeping tab first; Ldr1
  ecb83145 ckpt 7111: LDR1c part 1 coded: paused Auto-tune run gives the settings back once (Machi
  01e36470 ckpt 7110: LDR1a/b: all 27 uploads read, findings in research/LDR1_DIAG_REVIEW_2026-12-
```
