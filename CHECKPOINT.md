# CHECKPOINT 7223 — read me first, then TASKS.md

**Written:** 2026-12-26T00:36:44Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-home-newpage-h7w3rd` · **builds on:** `467da93e` (this checkpoint is the commit after it)

## Just done
LV1: a page cut in its text loads again on Back (content.js + web test), Stop/timeout while the page from Home is on its way goes back to Home, cover takes the taps, lab: more ways of leaving Home (forward, download, empty answer, back while waiting), research sections 3+4

## Do this next
read run tests (jobs 160366871314), fix what fails; find why the lab film shows a black page; then lv1 with old,new

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M geckoapp/src/main/assets/kestrel-shields/content.js
     M geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt
     M research/LV1_LEAVE_STOPS_2026-12-25.md
     M tools/emu/lv1lab.py
     M web-tests/leavestop.test.js

## Last ten checkpoints
```
  467da93e ckpt 7222: lab lv1: the pages report on a port of their own (six busy picture connectio
  7b3e7c8e ckpt 7221: LV1c-e first version (not tested on the engine yet): core HomeRule/HomeExit/
  53d390c1 ckpt 7217: LV1a: first lab numbers of alpha171 are in (behind Home a busy page goes on 
  98338e53 ckpt 7215: tool tests ignore KESTREL_SYNC (119 passed)
  64484183 ckpt 7214: sync.sh: KESTREL_SYNC=off keeps another running session out of a branch that
  7f6e1842 ckpt 7211: LV1a: lab suite lv1 (tools/emu/lv1lab.py, emu-lab.yml, android.yml): alpha17
  0802009a ckpt 7213: the hold of the log-out answer ends after 3 s (was 20): the sign-out cookies
  a6e03531 ckpt 7212: lab cpf2 part slowon: the real page at 60 % with the fix, watched over time 
  35389641 ckpt 7209: lab cpf2: says when and why the browser process went away (seen 3 times in r
  326be527 ckpt 7207: LV1 opened: owner's four messages in TASKS, engine facts in research/LV1_LEA
```
