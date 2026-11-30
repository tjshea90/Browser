# CHECKPOINT 3734 — read me first, then TASKS.md

**Written:** 2026-11-30T21:23:34Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/high-effort-task-23dhw0` · **builds on:** `40a548ad` (this checkpoint is the commit after it)

## Just done
FL1a/b/c coded + tested (CurtainRuleTest, web-tests challenge.test.js, core OwnerRules, geckoapp compiles); alpha119 version bumped (code 220), note written

## Do this next
ship alpha119: bash ship.sh gecko "$(cat docs/handoff/ALPHA119_RELEASE_NOTE.txt)" then ONE android.yml dispatch app=gecko full_build=true on branch claude/high-effort-task-23dhw0, verify tag kestrel-g-v0.3.0-alpha119, then tools/record-release.sh, tick FL1 in TASKS.md

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M docs/handoff/ALPHA119_RELEASE_NOTE.txt

## Last ten checkpoints
```
  3eb47b62 ckpt 3728: FL1 written into TASKS.md; investigated curtain/InlinePlayer/Cloudflare scri
  71f2a218 ckpt 3698: alpha118 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha118 (gecko code 219, r
  3bf36193 ckpt 3695: alpha118 (gecko code 219) gated green by ship.sh, pushed and DISPATCHED once
  fce776d9 ckpt 3694: gated kestrel-g-v0.3.0-alpha118 (gecko code 219) and pushed it: handoff self
  dd437607 ckpt 3688: KPV1: MiniNav typedPrivate latch + strip hint + 4 tests (green); CLR1/CLR2: 
  4b53309a ckpt 3677: CLR1+CLR2 core+app+gecko code compiles and core tests pass (core KeepSites +
  c8129331 ckpt 3653: wrote the owner's four 2026-11-28 requests into TASKS.md (ND7 diag+autotune 
  6d686bca ckpt 3620: KBR40d DONE: Kestrel G alpha117 released and recorded (https://github.com/tj
  30c7bb83 ckpt 3616: keyboard link: the Kestrel keyboard engine is Swoop 0.7.0-alpha18 now (pin 0
  91b65b71 ckpt 3615: Browser CLAUDE.md now says the keyboard engine, word list and shape network 
```

(5 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
