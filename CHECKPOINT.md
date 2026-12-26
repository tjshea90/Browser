# CHECKPOINT 7221 — read me first, then TASKS.md

**Written:** 2026-12-26T01:31:52Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-silent-logout-q4m8zt` · **builds on:** `c4b80854` (this checkpoint is the commit after it)

## Just done
gated kestrel-g-v0.3.0-alpha172 (code 273): stuck starts explained (faults of the emulated Android: 16 MB heap boots and a broken process list, alpha171 12 times, new build 2), handoff self-test, versionCode, whole test set green on GitHub; the release build is dispatched next

## Do this next
check the release run (app=gecko, full_build=true) and the Release with its APK, then: bash tools/record-release.sh kestrel-g-v0.3.0-alpha172 with the note in the run; NEVER dispatch it twice

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  c4b80854 ckpt 7220: stuck starts: in 4 of 4 runs the EMULATED ANDROID itself broke after about 1
  374ce2f5 ckpt 7219: research CPF2 sections 9 and 10: final numbers
  cdcd8785 ckpt 7218: OPEN before release: in reg (8 rounds) ONE start of the new build never show
  e29c3ef0 ckpt 7217: version alpha172 / code 273 set, HANDOFF entry for SND2 + CPF2 written
  530c7205 ckpt 7216: second review: ship. Its small findings corrected: the end line always comes
  98338e53 ckpt 7215: tool tests ignore KESTREL_SYNC (119 passed)
  64484183 ckpt 7214: sync.sh: KESTREL_SYNC=off keeps another running session out of a branch that
  0802009a ckpt 7213: the hold of the log-out answer ends after 3 s (was 20): the sign-out cookies
  a6e03531 ckpt 7212: lab cpf2 part slowon: the real page at 60 % with the fix, watched over time 
  35389641 ckpt 7209: lab cpf2: says when and why the browser process went away (seen 3 times in r
```
