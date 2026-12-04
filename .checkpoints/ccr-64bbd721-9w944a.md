# CHECKPOINT 4828 — read me first, then TASKS.md

**Written:** 2026-12-04T17:05:35Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `ccr-64bbd721-9w944a` · **builds on:** `f950ce91` (this checkpoint is the commit after it)

## Just done
PDF1c code written: Prefs.pdfInPage (default off), GeckoEngine tri(pdfjs.disabled), Settings>Downloads switch (Flavor.hasPdfViewer), onExternalResponse log 'download handed', OwnerRulesTest pdf1 green; BackupManagerTest edited, not yet run

## Do this next
run ./gradlew :app:testDebugUnitTest --tests '*BackupManagerTest*' :geckoapp:compileDebugKotlin then bash tools/check-gecko-prefs.sh; then emulator/lab proof that a PDF reaches onExternalResponse; then bump alpha128 and ship

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
    (nothing — the tree is clean as of this checkpoint)

## Last ten checkpoints
```
  a362b41a ckpt 4827: PDF1 recorded in TASKS: diag review of apexclearing hang; hypothesis = inlin
  9952f0db ckpt 4826: alpha127 RELEASED and RECORDED: android.yml run #329 id 47255678370 green, R
  c2434b49 ckpt 4825: KH1c: alpha127 (gecko code 228) gated by ship.sh (handoff self-test, :core:t
  66ba7dd2 ckpt 4824: gated kestrel-g-v0.3.0-alpha127 (gecko code 228) and pushed it: handoff self
  0e4495f0 ckpt 4823: pre-ship: alpha127: the notification that keeps your page ready now goes awa
  93ec0f42 ckpt 4822: KH1 written in the owner's words (launcher message 2026-12-04: Kestrel's kee
  6435dacf ckpt 4821: AX1 done: browser alpha126 shipped and recorded, call overlay v0.2.212 relea
  e55683eb ckpt 4820: alpha126 SHIPPED: run 47202017256 green, Release kestrel-g-v0.3.0-alpha126 h
  d711e244 ckpt 4819: gated kestrel-g-v0.3.0-alpha126 (gecko code 227) and pushed it: handoff self
  8dd8609b ckpt 4818: AX1c coded and tested: PageA11y Automatic keeps the engine off unless a scre
```

(3 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
