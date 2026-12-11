# CHECKPOINT 6680 — read me first, then TASKS.md

**Written:** 2026-12-11T23:32:25Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/admiring-bardeen-ykeskw` · **builds on:** `2be304e5` (this checkpoint is the commit after it)

## Just done
HWA1c: Advisor rule calm-redraw-on + AdvisorTest (15/15 green), Settings text of Calmer redrawing with measured numbers, release note docs/handoff/ALPHA153_RELEASE_NOTE.txt; full :core:test :app:testDebugUnitTest running

## Do this next
HWA1c: when the full suite is green and the aud9 lane's kestrel-g-v0.3.0-alpha152 tag exists (git ls-remote --tags origin), bump geckoapp/build.gradle.kts to versionCode 254 / 0.3.0-alpha153, bash tools/sync-ext-version.sh, bash ship.sh gecko with the note file, ONE gh api dispatch app=gecko full_build=true, then record-release.sh

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  8d34b091 ckpt 6671: HWA1b: own audit written (research/HWA1_AUDIT_2026-12-11.md): G1 Calmer redr
  ade15907 ckpt 6665: gated kestrel-g-v0.3.0-alpha152 (code 253) and kestrel-courier-v0.1.0-alpha5
  2c0c2690 ckpt 6664: HWA1a: Muse/Gemini prompt written (docs/handoff/HWA1_AUDIT_PROMPT.md, paste-
  b3b9cb73 ckpt 6661: HWA1: owner request written down (RAM / 4 cores / GPU audit; prompt for Muse
  a7417ae9 ckpt 6659: AUD9: all but C6 and A11 done
  3c258bf0 ckpt 6653: AUD9: R3-12 R3-13 R3-02 R3-04 R3-08 A1 A2 done
  1e66da6b ckpt 6652: ENV1 done: Kestrel environment setup script now also installs the Gradle Mav
  5e7c12f1 ckpt 6651: ENV1: owner request written down (Maven Central mirror by default in the Kes
  13ed18f0 ckpt 6650: Saved the Android SDK install as the setup script of the owner's personal en
  39e90be1 ckpt 6648: AUD8 shipped: Kestrel G alpha151 (run 48882576989) and Courier alpha4 (run 4
```

(8 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
