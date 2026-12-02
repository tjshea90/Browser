# CHECKPOINT 4798 — read me first, then TASKS.md

**Written:** 2026-12-02T05:59:28Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-47411c82-sxok4w` · **builds on:** `140d00fe` (this checkpoint is the commit after it)

## Just done
ST1b CODED: gecko-prefs.txt no longer pins the HTTP cache (smart_size on by default, config v11; OwnerRulesTest pins it); ST1c core StorageMap (+StorageMapTest 9 green, OwnerRulesTest 63 green): research/STORAGE_1GB_2026-12-02.md written. smart_size_cached_value is NOT in GeckoView 161 so the cache2 folder bytes are the measurement

## Do this next
ST1c app wiring: (1) app/.../diag/StorageInfo.kt add readMap(ctx) (StorageMap.measure(File(sourceDir).parentFile, filesDir, cacheDir), keep Result in memory + StorageMap.encode into prefs kestrel_tidy key stmap) and mapFacts(ctx) (StorageMap.facts(..., 72h)); (2) call readMap from StorageTidy.runIfDue and from BrowserActivity.showDiagnostics Io.exec (~line 2893); (3) LiveDiag.facts() ~line 422: m.putAll(StorageInfo.mapFacts(c)); (4) BrowserActivity engineFacts ~2874: out.add(StorageInfo.mapText(showSites = no private tab)); then :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  47ca9ffd ckpt 4797: ST1a: wrote the owner's storage request into TASKS (ST1); evidence gathered:
  44ab3cd0 ckpt 4796: gated kestrel-g-v0.3.0-alpha122 (gecko code 223) and pushed it: handoff self
  a4231731 ckpt 4795: pre-ship: The browser always uses the Swoop keyboard now: its own small keyb
  028f0774 ckpt 4794: gated kestrel-g-v0.3.0-alpha121 (gecko code 222) and pushed it: handoff self
  fdd43a87 ckpt 4793: pre-ship: Keyboard in the panel is now identical to Swoop 0.7.0-alpha20: res
  0558defc ckpt 4792: KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, tr
  b4398672 ckpt 3787: alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and 
  04e04c51 ckpt 3786: gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self
  3cb25610 ckpt 3783: NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before addres
  29df6bf2 ckpt 3768: wrote NAV1 (owner 5463: stop the old page at once on any navigation; find th
```

(7 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
