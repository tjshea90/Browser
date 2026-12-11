# CHECKPOINT 6492 — read me first, then TASKS.md

**Written:** 2026-12-11T02:38:00Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `faba3c2e` (this checkpoint is the commit after it)

## Just done
AUD5: both follow-up audits checked (research/AUD5_FOLLOWUP_VERIFICATION_2026-12-11.md); fixed Gemini A1 Engine.start race (AtomicBoolean), capture timers not while away, popup chip not shown while away, retry times kept across a restart (UpdateManager auto_try + Prefs.lastListTryMs), cancelledByLeave counters, ledger wording, stale CLAUDE.md/BRIEF.md lines; the rest rejected with reasons. Targeted tests green (OwnerRulesTest 82, AwayLedger 5, AutoUpdate 7, UpdateLooksOnce 2) + geckoapp compiles

## Do this next
Run the FULL gate (./gradlew --offline :core:test :app:testDebugUnitTest :geckoapp:compileDebugKotlin, one gradle only, log scratchpad gate4.log); then git fetch + BUILDLOG check for the next free alpha, bump geckoapp/build.gradle.kts to alpha146 code 247, bash tools/sync-ext-version.sh, write docs/handoff/ALPHA146_RELEASE_NOTE.txt (ASCII, no quotes/backslashes), bash ship.sh gecko, ONE dispatch (python-built json), wait green, verify tag+assets, bash tools/record-release.sh, tick AUD5j, answer the owner

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M research/AUD5_FOLLOWUP_VERIFICATION_2026-12-11.md

## Last ten checkpoints
```
  a3c63bf7 ckpt 6486: AUD5: owner's two follow-up audits (Muse + Gemini on alpha145) saved verbati
  7207ca93 ckpt 6484: alpha145 (code 246) SHIPPED: run 48694585933 green (check, test-jvm, test-js
  87c7d42f ckpt 6481: alpha145 (code 246) dispatched: android.yml run 48694585933 (gecko, full_bui
  bc9d2356 ckpt 6480: gated kestrel-g-v0.3.0-alpha145 (gecko code 246) and pushed it: handoff self
  f8c0b87b ckpt 6476: handoff manifest saved (.handoff)
  b0d330aa ckpt 6463: SPD1 shipped: alpha144 (245) run 48691418936 green, Release recorded in BUIL
  bf8c53db ckpt 6471: AUD4: Muse report checked (research/AUD4_MUSE_VERIFICATION_2026-12-11.md); f
  7e72a6c8 ckpt 6461: AUD4: owner request (Muse report) written into TASKS BEFORE code; report sav
  72a623e8 ckpt 6449: alpha144 dispatched: android.yml run 48691418936 (gecko, full_build) on clau
  313d68e2 ckpt 6459: AUD3: Gemini report checked claim by claim (research/AUD3_GEMINI_VERIFICATIO
```

(5 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
