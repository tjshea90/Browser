# CHECKPOINT 4797 — read me first, then TASKS.md

**Written:** 2026-12-02T05:53:52Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-47411c82-sxok4w` · **builds on:** `7b366073` (this checkpoint is the commit after it)

## Just done
ST1a: wrote the owner's storage request into TASKS (ST1); evidence gathered: tablet readings Nov 18 package 91.7 + libs 131.7 + data 72.9 + cache 497.4 MB = 794 MB, cache pinned at its fixed 500 MB cap (gecko-prefs.txt browser.cache.disk.capacity=512000, smart_size off); Firefox Android's own default is smart size capped at 512 MB; Chrome caps HTTP cache at 20 percent of free space

## Do this next
write research/STORAGE_1GB_2026-12-02.md, then ST1b (gecko-prefs.txt smart size, config version 11, read back browser.cache.disk.smart_size_cached_value in GeckoEngine.readBackPrefs list line ~230), then ST1c StorageBreakdown in app/.../diag/StorageInfo.kt + LiveDiag.kt ~line 422

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  44ab3cd0 ckpt 4796: gated kestrel-g-v0.3.0-alpha122 (gecko code 223) and pushed it: handoff self
  a4231731 ckpt 4795: pre-ship: The browser always uses the Swoop keyboard now: its own small keyb
  028f0774 ckpt 4794: gated kestrel-g-v0.3.0-alpha121 (gecko code 222) and pushed it: handoff self
  fdd43a87 ckpt 4793: pre-ship: Keyboard in the panel is now identical to Swoop 0.7.0-alpha20: res
  0558defc ckpt 4792: KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, tr
  b4398672 ckpt 3787: alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and 
  04e04c51 ckpt 3786: gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self
  3cb25610 ckpt 3783: NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before addres
  29df6bf2 ckpt 3768: wrote NAV1 (owner 5463: stop the old page at once on any navigation; find th
  0a49ba4b ckpt 3737: alpha119 RELEASED AND RECORDED (run 46520737587 green): FL1a tab flash curta
```
