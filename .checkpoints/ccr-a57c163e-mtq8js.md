# CHECKPOINT 3783 — read me first, then TASKS.md

**Written:** 2026-12-01T09:10:19Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-a57c163e-mtq8js` · **builds on:** `8cb6c128` (this checkpoint is the commit after it)

## Just done
NAV1 coded: core LeaveRule(+test), BrowserActivity stopLeaving before address/back/forward/swap loads, TabDelegates mutes the answer to our stop + ask-to-start metric, content.js stop default ON + form submit stop, leave-shot after the answer; web-tests leavestop NAV1 x3 green; research/NAV1_STOP_AND_SITE_2026-12-01.md written; core + gecko compile ok

## Do this next
wait for gradle3.log in the scratchpad (:core:test :geckoapp:testDebugUnitTest) EXIT 0, then :app:testDebugUnitTest + cd web-tests && npm test, then bump geckoapp versionCode 221 / alpha120, tools/sync-ext-version.sh, release note docs/handoff/ALPHA120_RELEASE_NOTE.txt, bash ship.sh gecko, dispatch android.yml, record-release

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  29df6bf2 ckpt 3768: wrote NAV1 (owner 5463: stop the old page at once on any navigation; find th
  0a49ba4b ckpt 3737: alpha119 RELEASED AND RECORDED (run 46520737587 green): FL1a tab flash curta
  77f608ab ckpt 3735: gated kestrel-g-v0.3.0-alpha119 (gecko code 220) and pushed it: handoff self
  beeb16b9 ckpt 3734: FL1a/b/c coded + tested (CurtainRuleTest, web-tests challenge.test.js, core 
  3eb47b62 ckpt 3728: FL1 written into TASKS.md; investigated curtain/InlinePlayer/Cloudflare scri
  71f2a218 ckpt 3698: alpha118 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha118 (gecko code 219, r
  3bf36193 ckpt 3695: alpha118 (gecko code 219) gated green by ship.sh, pushed and DISPATCHED once
  fce776d9 ckpt 3694: gated kestrel-g-v0.3.0-alpha118 (gecko code 219) and pushed it: handoff self
  dd437607 ckpt 3688: KPV1: MiniNav typedPrivate latch + strip hint + 4 tests (green); CLR1/CLR2: 
  4b53309a ckpt 3677: CLR1+CLR2 core+app+gecko code compiles and core tests pass (core KeepSites +
```

(14 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
