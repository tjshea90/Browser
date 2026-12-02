# CHECKPOINT 4802 — read me first, then TASKS.md

**Written:** 2026-12-02T06:33:48Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-47411c82-sxok4w` · **builds on:** `9a373eda` (this checkpoint is the commit after it)

## Just done
ST1 SHIPPED: alpha123 (gecko code 224) released and recorded, run 46823259242 green, Release kestrel-g-v0.3.0-alpha123 has apk + sha256 + dm. Page cache follows free space (engine smart size, max 512 MB), new Where the storage goes line in Diagnostics + numbers-only st*Mb facts in live uploads, digest STORAGE section, INBOX no longer records subagent hand-backs. NOT run on the tablet

## Do this next
Owner installs alpha123 and uses it a day. Then: python3 -B -I tools/diag_digest.py, read the STORAGE section (stHttpCacheMb should fall from ~497 toward 110-270 while free space is 1-3 GB; stOatMb and stSiteMb finally name the rest of the 1 GB). If stSiteMb >= 300 do ST1d (size-and-age site data rule, never a kept site, see research/STORAGE_1GB_2026-12-02.md section 4). If the cache did NOT shrink, smart size is not honoured: check Diagnostics engine prefs. Nothing else is running; no heartbeat

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  a80289bc ckpt 4801: DISPATCHED the android.yml build for kestrel-g-v0.3.0-alpha123 ONCE at 06:15
  f3bdeeb7 ckpt 4800: gated kestrel-g-v0.3.0-alpha123 (gecko code 224) and pushed it: handoff self
  408e65e2 ckpt 4799: ST1b+ST1c+ST1e CODED AND TESTED: gecko-prefs v11 (smart size, no fixed cache
  2182c0c1 ckpt 4798: ST1b CODED: gecko-prefs.txt no longer pins the HTTP cache (smart_size on by 
  47ca9ffd ckpt 4797: ST1a: wrote the owner's storage request into TASKS (ST1); evidence gathered:
  44ab3cd0 ckpt 4796: gated kestrel-g-v0.3.0-alpha122 (gecko code 223) and pushed it: handoff self
  a4231731 ckpt 4795: pre-ship: The browser always uses the Swoop keyboard now: its own small keyb
  028f0774 ckpt 4794: gated kestrel-g-v0.3.0-alpha121 (gecko code 222) and pushed it: handoff self
  fdd43a87 ckpt 4793: pre-ship: Keyboard in the panel is now identical to Swoop 0.7.0-alpha20: res
  0558defc ckpt 4792: KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, tr
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
