# CHECKPOINT 4799 — read me first, then TASKS.md

**Written:** 2026-12-02T06:02:34Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-47411c82-sxok4w` · **builds on:** `378eedac` (this checkpoint is the commit after it)

## Just done
ST1b+ST1c+ST1e CODED AND TESTED: gecko-prefs v11 (smart size, no fixed cache), core StorageMap + StorageInfo.readMap/mapText/mapFacts wired into StorageTidy.runIfDue, LiveDiag.facts and Diagnostics (names hidden while a private tab exists), capture_inbox skips subagent hand-backs; gradle green: StorageMapTest 9, StorageInfoMapTest 3, StorageTidyTest 13, StorageInfoPurgeTest 3, LiveDiagTest 28, OwnerRulesTest 63, :geckoapp:compileDebugKotlin. NOT run on the tablet

## Do this next
ST1f: ship. First check what the other lane did with alpha122 (BUILDLOG.md tail; gh api -X GET repos/tjshea90/Browser/actions/runs?per_page=5 ; releases), then bump geckoapp/build.gradle.kts versionCode/versionName to the next free alpha, bash tools/sync-ext-version.sh, write docs/handoff/ALPHA<N>_RELEASE_NOTE.txt, bash ship.sh gecko <note>, ONE android.yml dispatch (app=gecko full_build=true), then tools/record-release.sh. Also answer the owner in plain words with research/STORAGE_1GB_2026-12-02.md; ST1d (site data eviction) waits for the first stMap numbers

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  2182c0c1 ckpt 4798: ST1b CODED: gecko-prefs.txt no longer pins the HTTP cache (smart_size on by 
  47ca9ffd ckpt 4797: ST1a: wrote the owner's storage request into TASKS (ST1); evidence gathered:
  44ab3cd0 ckpt 4796: gated kestrel-g-v0.3.0-alpha122 (gecko code 223) and pushed it: handoff self
  a4231731 ckpt 4795: pre-ship: The browser always uses the Swoop keyboard now: its own small keyb
  028f0774 ckpt 4794: gated kestrel-g-v0.3.0-alpha121 (gecko code 222) and pushed it: handoff self
  fdd43a87 ckpt 4793: pre-ship: Keyboard in the panel is now identical to Swoop 0.7.0-alpha20: res
  0558defc ckpt 4792: KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, tr
  b4398672 ckpt 3787: alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and 
  04e04c51 ckpt 3786: gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self
  3cb25610 ckpt 3783: NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before addres
```

(5 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
