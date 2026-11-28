# CHECKPOINT 3698 — read me first, then TASKS.md

**Written:** 2026-11-28T22:19:08Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/compassionate-lamport-ey0kf2` · **builds on:** `0e78a095` (this checkpoint is the commit after it)

## Just done
alpha118 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha118 (gecko code 219, run 46194669564 green, APK in the Release, BUILDLOG line pushed); ND7, KPV1, CLR1, CLR2 all ticked

## Do this next
nothing pending on this branch; WAIT FOR THE OWNER: install alpha118, use Clear data once in History (keep claude.ai), then Settings > Live diagnostics > Send now with no private tab open, then python3 -B -I tools/diag_digest.py and look for the storage clear-flow line (clear-list profiles=N storage=N cookies=N cookiesRead=true): storage=0 or cookiesRead=false means the profile folder layout guess in ProfileSites is wrong; also ND4a first start after the alpha115-118 installs, ND5c

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  3bf36193 ckpt 3695: alpha118 (gecko code 219) gated green by ship.sh, pushed and DISPATCHED once
  fce776d9 ckpt 3694: gated kestrel-g-v0.3.0-alpha118 (gecko code 219) and pushed it: handoff self
  dd437607 ckpt 3688: KPV1: MiniNav typedPrivate latch + strip hint + 4 tests (green); CLR1/CLR2: 
  4b53309a ckpt 3677: CLR1+CLR2 core+app+gecko code compiles and core tests pass (core KeepSites +
  c8129331 ckpt 3653: wrote the owner's four 2026-11-28 requests into TASKS.md (ND7 diag+autotune 
  6d686bca ckpt 3620: KBR40d DONE: Kestrel G alpha117 released and recorded (https://github.com/tj
  30c7bb83 ckpt 3616: keyboard link: the Kestrel keyboard engine is Swoop 0.7.0-alpha18 now (pin 0
  91b65b71 ckpt 3615: Browser CLAUDE.md now says the keyboard engine, word list and shape network 
  95c93622 ckpt 3613: fix for ckpt 3611 (which recorded its fast self-test RED): the built-in exte
  47142699 ckpt 3611: keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): t
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
