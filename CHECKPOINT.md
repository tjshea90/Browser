# CHECKPOINT 3611 — read me first, then TASKS.md

**Written:** 2026-11-28T15:34:20Z · **tests:** 1 RED: test_handoff.sh (0 green)
**Branch:** `claude/bold-knuth-nn3ywo` · **builds on:** `110470fb` (this checkpoint is the commit after it)

## Just done
keyboard link R40-6 (owner 2026-11-28, see the Keyboard repo TASKS R40-6): the panel's keyboard is now Swoop's newest engine: KEYBOARD_PIN = Keyboard commit f4f0a89 (engine 3846e04d, word list unchanged, trained shape network d569395f), sync/check scripts carry the network and the parity reference, MiniNav.startGlideEngine passes loadShape + shapeModel = true, MiniNav.confirmGlide calls the shared core GlideLearning.confirm (before: every kept glide at FULL weight = the ave/access/yo loop), docs/KEYBOARD-LINK.md section 4 rewritten + section 6 (live-shared memory needs the owner's yes), TASKS KBR40. Tests here: :core:test 2297 tests (1 failure: PhoneBackendTest.aPhoneThatIsNotThereMeansTheTabletDownloadsByItself, a load flake, 19/19 green alone), :app:testDebugUnitTest 516+1 tests 0 failed, new MiniNavTest.aKeptGlideOfARareLookAlikeIsLearnedOnlyLightlyLikeInSwoop (mutation-checked), handoff self-test 100 passed. Version bumped to alpha117 (gecko code 218). Alpha116 (code 217) PUBLISHED (run 318 green) but its session was cut off before record-release: BUILDLOG still stops at alpha115. NOT run: :geckoapp compile (GeckoView), the tablet

## Do this next
next: dispatch android.yml on THIS branch (claude/bold-knuth-nn3ywo) with app=gecko full_build=true and the note in the Keyboard repo CHECKPOINT; wait for the run; get_release_by_tag kestrel-g-v0.3.0-alpha117 shows the APK; bash tools/record-release.sh kestrel-g-v0.3.0-alpha117 <same note>; never while another session ships

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md
     M geckoapp/build.gradle.kts

## Last ten checkpoints
```
  b2dc6b3f ckpt 3609: alpha116 (gecko code 217) gated green by ship.sh and DISPATCHED: android.yml
  7de7dd59 ckpt 3608: gated kestrel-g-v0.3.0-alpha116 (gecko code 217) and pushed it: handoff self
  72c084f5 ckpt 3606: pre-ship: alpha116: a small follow-up to alpha115 (alpha115, with the Proton
  6a134cd1 ckpt 3604: ND6a-B/C in the tree (not released): Downloads screen 'Stopped' heading for 
  ce3957d6 ckpt 3600: alpha115 RELEASED AND RECORDED: kestrel-g-v0.3.0-alpha115 (gecko code 216, r
  0ae06bdc ckpt 3594: ND6a-A DONE in the tree (not released): Engine.Listener.onFailed(DownloadVie
  439bcc1b ckpt 3589: alpha115 (gecko code 216) gated green by ship.sh and DISPATCHED: android.yml
  aae77d3c ckpt 3588: gated kestrel-g-v0.3.0-alpha115 (gecko code 216) and pushed it: handoff self
  165f5255 ckpt 3586: pre-ship: alpha115: downloads that a page makes itself, like Proton Drive, n
  f47e6119 ckpt 3582: PDL1 CODED (not yet released): core Handed.kt (HandedStreams registry, Hande
```
