# CHECKPOINT 6720 — read me first, then TASKS.md

**Written:** 2026-12-12T00:41:30Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `b6ef8bab` (this checkpoint is the commit after it)

## Just done
alpha153 shipped and recorded (run 48905788174 green, tag kestrel-g-v0.3.0-alpha153, APK 101 MB); HWA1c/HWA1d ticked

## Do this next
Nothing open from HWA1 except HWA1e (owner A/B of shader settings in graphics chip mode) and the owner's own steps: Calmer redrawing off + Restart, one Auto-tune run with the chip on. Next session: read the first alpha153 diagnostics (python3 -B -I tools/diag_digest.py): KILLS while keep-ready held (should drop), keepready.pageHeld counter, trim held vs passed in child processes

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  2aefce4f ckpt 6717: HWA1c+HWA1d alpha153 gates green (test_handoff 118/118 after --days fix of 3
  9d685051 ckpt 6714: gated kestrel-g-v0.3.0-alpha153 (gecko code 254) and pushed it: handoff self
  002bcbb3 ckpt 6707: HWA1d: two core test fixes (Catalog.isAllowed exact exception for gfx.webren
  a5df8fd7 ckpt 6674: AUD9 done: kestrel-g-v0.3.0-alpha152 and kestrel-courier-v0.1.0-alpha5 relea
  ee269b8d ckpt 6703: HWA1d code written: keep-ready page priority (BrowserActivity.holdPagePriori
  0e3fd383 ckpt 6690: HWA1d: both reports saved (research/EXTERNAL_AUDIT_HW_*_alpha151_2026-12-11.
  8415fd7b ckpt 6682: Fixed the compile error that failed the aud9 lane's alpha152 run 48897293254
  e236182e ckpt 6680: HWA1c: Advisor rule calm-redraw-on + AdvisorTest (15/15 green), Settings tex
  8d34b091 ckpt 6671: HWA1b: own audit written (research/HWA1_AUDIT_2026-12-11.md): G1 Calmer redr
  ade15907 ckpt 6665: gated kestrel-g-v0.3.0-alpha152 (code 253) and kestrel-courier-v0.1.0-alpha5
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
