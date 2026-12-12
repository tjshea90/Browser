# CHECKPOINT 6868 — read me first, then TASKS.md

**Written:** 2026-12-12T15:48:24Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a0764b69-0eplqm` · **builds on:** `c82f323e` (this checkpoint is the commit after it)

## Just done
ATV5: owner's first Focused run (alpha157) received; written into TASKS.md as ATV5a-f; findings so far: processor drawing since 05:05-05:43 (no auto-switch log), dp_expiry blocked by pinned 180000, Focused hit maxRounds 4 at 26/50 min, panel 65.11 Hz single mode

## Do this next
ATV5c: grep apz.displayport_expiry_ms in geckoapp/src/main/assets/gecko-prefs.txt and how GeckoPrefs writes optPrefs vs pinned lines; then ATV5d Machine/RunMode FOCUSED rounds + Report.measuredIds hi field; ATV5b Health log in SettingsView draw choice

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  c82f323e ckpt 6867: alpha157 SHIPPED and recorded: run 48945263654 green, Release https://github
  f992d5a9 ckpt 6865: alpha157 build DISPATCHED: run 48945263654, ref ccr-a0764b69-0eplqm sha aa20
  aa204ddd ckpt 6864: gated kestrel-g-v0.3.0-alpha157 (gecko code 258) and pushed it: handoff self
  3bafb01a ckpt 6863: ATV4a-c ticked; version 258 / 0.3.0-alpha157, ext 1.0.258; note docs/handoff
  fc48b223 ckpt 6861: ATV4b+c code: RunMode.FOCUSED (4 rounds, 50 min, 4 arms), Catalog.MEASURED +
  1e1a85b8 ckpt 6851: ATV4a research/AUTOTUNE_V4_FOCUS.md: measured vs never-measured arms from th
  ff2bace2 ckpt 6849: ATV4: owner message 2026-12-12 written into TASKS.md (focused short Auto-tun
  9a54785e ckpt 6848: alpha156 SHIPPED and recorded: run 48940308908 green (check, test-jvm, test-
  bf2a7f0d ckpt 6846: alpha156 build DISPATCHED from ccr-a0764b69-0eplqm (the gating session ccr-b
  296cee25 ckpt 6845: gated kestrel-g-v0.3.0-alpha156 (gecko code 257) and pushed it: handoff self
```
