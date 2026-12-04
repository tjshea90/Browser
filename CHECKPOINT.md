# CHECKPOINT 4825 — read me first, then TASKS.md

**Written:** 2026-12-04T02:59:14Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-08246583-9xx85y` · **builds on:** `66ba7dd23` (this checkpoint is the commit after it)

## Just done
KH1c: alpha127 (gecko code 228) gated by ship.sh (handoff self-test, :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin green in 11m49s) and pushed; android.yml dispatched ONCE: run 47255678370 (#329) on 66ba7dd2

## Do this next
wait for run 47255678370 (gh api repos/tjshea90/browser/actions/runs/47255678370 --jq .status); then check the Release kestrel-g-v0.3.0-alpha127 has the APK (gh api repos/tjshea90/browser/releases/tags/kestrel-g-v0.3.0-alpha127); then bash tools/record-release.sh kestrel-g-v0.3.0-alpha127 with the identical note from docs/handoff/ALPHA127_RELEASE_NOTE.txt; tick KH1c; give Tj the Release link on its own line; NEVER ship the tag twice. Launcher (/home/user/launcher): gate runs 890/891/892 all green (42/31/43 PASS, 0 FAIL, DM1e checks pass); next: tick DM1e in its TASKS, bash ship.sh v0.9.28, android.yml full_build=true, record-release only after green. Heartbeat trig_01N2H1duYNuLyaH2F6FkBPqR: delete when both shipped and only Tj-blocked items remain.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  66ba7dd23 ckpt 4824: gated kestrel-g-v0.3.0-alpha127 (gecko code 228) and pushed it: handoff sel
  0e4495f0b ckpt 4823: pre-ship: alpha127: the notification that keeps your page ready now goes aw
  93ec0f42e ckpt 4822: KH1 written in the owner's words (launcher message 2026-12-04: Kestrel's ke
  6435dacfa ckpt 4821: AX1 done: browser alpha126 shipped and recorded, call overlay v0.2.212 rele
  e55683ebf ckpt 4820: alpha126 SHIPPED: run 47202017256 green, Release kestrel-g-v0.3.0-alpha126 
  d711e2446 ckpt 4819: gated kestrel-g-v0.3.0-alpha126 (gecko code 227) and pushed it: handoff sel
  8dd8609bb ckpt 4818: AX1c coded and tested: PageA11y Automatic keeps the engine off unless a scr
  0acfd2fcc ckpt 4817: AX1a done: claim table research/A11Y_REVIEWS_2026-12-03.md written and chec
  33b2cef7e ckpt 4816: AX1 written into TASKS.md in the owner's words (five other-AI reviews of th
  161f1be6d ckpt 4815: YL2 SHIPPED: alpha125 (gecko code 226) is released and recorded: run 471890
```
