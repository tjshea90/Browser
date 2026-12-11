# CHECKPOINT 6665 — read me first, then TASKS.md

**Written:** 2026-12-11T23:21:25Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/aud9-alpha151-audits` · **builds on:** `ec3f4f92` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha152 (code 253) and kestrel-courier-v0.1.0-alpha5 (code 5), pushed; core suite 2488 green here, web background suite green, handoff green. NOT yet built.

## Do this next
dispatch android.yml on claude/aud9-alpha151-audits: app=gecko full_build=true note=/tmp/note_g.txt text (copy in research/AUD9_VERIFICATION Done section), then app=courier; when green: verify tags + assets, bash tools/record-release.sh <tag> with the identical note; tick AUD9d

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  b3b9cb73 ckpt 6661: HWA1: owner request written down (RAM / 4 cores / GPU audit; prompt for Muse
  a7417ae9 ckpt 6659: AUD9: all but C6 and A11 done
  3c258bf0 ckpt 6653: AUD9: R3-12 R3-13 R3-02 R3-04 R3-08 A1 A2 done
  1e66da6b ckpt 6652: ENV1 done: Kestrel environment setup script now also installs the Gradle Mav
  5e7c12f1 ckpt 6651: ENV1: owner request written down (Maven Central mirror by default in the Kes
  13ed18f0 ckpt 6650: Saved the Android SDK install as the setup script of the owner's personal en
  39e90be1 ckpt 6648: AUD8 shipped: Kestrel G alpha151 (run 48882576989) and Courier alpha4 (run 4
  3795f105 ckpt 6644: gated kestrel-courier-v0.1.0-alpha4 (courier code 4) by hand: ship.sh courie
  fd3869a9 ckpt 6643: pre-ship: Courier alpha4 (phone): two fixes from the audits of Kestrel G alp
  9f99a55e ckpt 6642: gated kestrel-g-v0.3.0-alpha151 (gecko code 252) by hand: ship.sh's own test
```
