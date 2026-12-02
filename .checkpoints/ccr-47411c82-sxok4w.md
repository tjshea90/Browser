# CHECKPOINT 4800 — read me first, then TASKS.md

**Written:** 2026-12-02T06:15:07Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-47411c82-sxok4w` · **builds on:** `cb5184c1` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha123 (gecko code 224) and pushed it: handoff self-test, unit suites and the versionCode check passed here. NOT yet built - GitHub has not been asked.

## Do this next
TRIGGER THE BUILD: mcp__github__actions_run_trigger, method run_workflow, workflow_id android.yml, ref ccr-47411c82-sxok4w, inputs {"app":"gecko","full_build":"true","note":"alpha123: the page cache no longer takes a fixed half gigabyte, and the app can now say where its storage goes. WHAT YOU ASKED: why is Kestrel over 1 GB, and how do other browsers keep their storage reasonable. WHAT I FOUND: your tablet's own readings show the page cache pinned at about 497 MB, the fixed size Kestrel had been told to keep. With the app itself (223 MB) and its data (73 MB) that is about 800 MB before compiled code and newer site data. Chrome keeps its cache to at most a fifth of the free space, and Firefox for Android scales its cache with the free space and never passes 512 MB. Kestrel had that switched off. WHAT CHANGED: (1) The page cache now follows the free space, the way those browsers do: roughly 110 MB when 1 GB is free, 270 MB at 3 GB, never more than 512 MB. The engine trims the extra over the next minutes. The cost: when the tablet is nearly full, pages you open again may load a little slower over the hotspot; the gain is that room for updates comes back by itself. (2) Diagnostics has a new line, Where the storage goes (package, libraries, compiled code, site data, engine profile, page cache, previews, update files, biggest sites), and the live diagnostics send the same sizes with no site names, so the next upload shows the rest of the gigabyte. (3) The notes for the next session no longer record a helper's report as if you had written it. NOT PROVEN: nothing was run on the tablet; the cache size the engine really picks shows in the new line after a day of use."}.
When the run is green, confirm the Release shows the APK (mcp__github__get_release_by_tag kestrel-g-v0.3.0-alpha123), then:  bash tools/record-release.sh kestrel-g-v0.3.0-alpha123 "alpha123: the page cache no longer takes a fixed half gigabyte, and the app can now say where its storage goes. WHAT YOU ASKED: why is Kestrel over 1 GB, and how do other browsers keep their storage reasonable. WHAT I FOUND: your tablet's own readings show the page cache pinned at about 497 MB, the fixed size Kestrel had been told to keep. With the app itself (223 MB) and its data (73 MB) that is about 800 MB before compiled code and newer site data. Chrome keeps its cache to at most a fifth of the free space, and Firefox for Android scales its cache with the free space and never passes 512 MB. Kestrel had that switched off. WHAT CHANGED: (1) The page cache now follows the free space, the way those browsers do: roughly 110 MB when 1 GB is free, 270 MB at 3 GB, never more than 512 MB. The engine trims the extra over the next minutes. The cost: when the tablet is nearly full, pages you open again may load a little slower over the hotspot; the gain is that room for updates comes back by itself. (2) Diagnostics has a new line, Where the storage goes (package, libraries, compiled code, site data, engine profile, page cache, previews, update files, biggest sites), and the live diagnostics send the same sizes with no site names, so the next upload shows the rest of the gigabyte. (3) The notes for the next session no longer record a helper's report as if you had written it. NOT PROVEN: nothing was run on the tablet; the cache size the engine really picks shows in the new line after a day of use."
NEVER ship kestrel-g-v0.3.0-alpha123 twice (check BUILDLOG.md and the Releases first).

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  408e65e2 ckpt 4799: ST1b+ST1c+ST1e CODED AND TESTED: gecko-prefs v11 (smart size, no fixed cache
  2182c0c1 ckpt 4798: ST1b CODED: gecko-prefs.txt no longer pins the HTTP cache (smart_size on by 
  47ca9ffd ckpt 4797: ST1a: wrote the owner's storage request into TASKS (ST1); evidence gathered:
  44ab3cd0 ckpt 4796: gated kestrel-g-v0.3.0-alpha122 (gecko code 223) and pushed it: handoff self
  a4231731 ckpt 4795: pre-ship: The browser always uses the Swoop keyboard now: its own small keyb
  028f0774 ckpt 4794: gated kestrel-g-v0.3.0-alpha121 (gecko code 222) and pushed it: handoff self
  fdd43a87 ckpt 4793: pre-ship: Keyboard in the panel is now identical to Swoop 0.7.0-alpha20: res
  0558defc ckpt 4792: KBR44: the vendored keyboard engine is Swoop alpha20 (rescue, margin 2.0, tr
  b4398672 ckpt 3787: alpha120 (gecko code 221) gated green and pushed by ship.sh; NAV1 coded and 
  04e04c51 ckpt 3786: gated kestrel-g-v0.3.0-alpha120 (gecko code 221) and pushed it: handoff self
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
