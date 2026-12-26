# CHECKPOINT 7220 — read me first, then TASKS.md

**Written:** 2026-12-26T01:21:01Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/kestrel-silent-logout-q4m8zt` · **builds on:** `374ce2f5` (this checkpoint is the commit after it)

## Just done
stuck starts: in 4 of 4 runs the EMULATED ANDROID itself broke after about 105 app starts in one boot (ActivityManager Index: -1), with alpha171 and with the new build alike; before that 0 stuck in about 200 starts of each. The one in reg came after about 90 starts

## Do this next
confirm run starts10: does the emulated Android restart there and does everything work again; then release

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M tools/emu/reglab.py

## Last ten checkpoints
```
  374ce2f5 ckpt 7219: research CPF2 sections 9 and 10: final numbers
  cdcd8785 ckpt 7218: OPEN before release: in reg (8 rounds) ONE start of the new build never show
  e29c3ef0 ckpt 7217: version alpha172 / code 273 set, HANDOFF entry for SND2 + CPF2 written
  530c7205 ckpt 7216: second review: ship. Its small findings corrected: the end line always comes
  98338e53 ckpt 7215: tool tests ignore KESTREL_SYNC (119 passed)
  64484183 ckpt 7214: sync.sh: KESTREL_SYNC=off keeps another running session out of a branch that
  0802009a ckpt 7213: the hold of the log-out answer ends after 3 s (was 20): the sign-out cookies
  a6e03531 ckpt 7212: lab cpf2 part slowon: the real page at 60 % with the fix, watched over time 
  35389641 ckpt 7209: lab cpf2: says when and why the browser process went away (seen 3 times in r
  326be527 ckpt 7207: LV1 opened: owner's four messages in TASKS, engine facts in research/LV1_LEA
```
