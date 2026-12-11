# CHECKPOINT 6441 — read me first, then TASKS.md

**Written:** 2026-12-11T00:44:42Z · **tests:** all 1 fast checks green (gradle suite: see ship.sh)
**Branch:** `claude/app-audit-performance-r9wt3n` · **builds on:** `f129e62f` (this checkpoint is the commit after it)

## Just done
AUD2a: docs/EXTERNAL_AUDIT_PROMPT.md (paste-able second-opinion audit prompt for Gemini / Muse + report template) written and pushed; alpha143 gated + dispatched

## Do this next
RELEASE alpha143 IN FLIGHT: workflow run 48683510376 (ref claude/app-audit-performance-r9wt3n, app=gecko) queued 2026-12-11T00:39Z, tag kestrel-g-v0.3.0-alpha143. WHEN green (gh api repos/tjshea90/Browser/actions/runs/48683510376 -> conclusion success; verify release assets with gh api repos/tjshea90/Browser/releases/tags/kestrel-g-v0.3.0-alpha143) run: bash tools/record-release.sh kestrel-g-v0.3.0-alpha143 "$(cat docs/handoff/ALPHA143_RELEASE_NOTE.txt)" then give the owner the Release link + the plain-words answer to all 5 AUD1 points (NOT run on tablet: everything). NEVER dispatch this tag twice. AUD2b waits for the owner to paste a Gemini/Muse report.

*(resuming? CLAUDE.md's "FIRST ACTION OF EVERY SESSION" says how; the briefing is tools/resume.sh. Do that first, or autosave may stay off all session.)*

## Uncommitted right now
     M TASKS.md

## Last ten checkpoints
```
  897f1d83 ckpt 6439: gated kestrel-g-v0.3.0-alpha143 (gecko code 244) and pushed it: handoff self
  3cf62609 ckpt 6436: AUD1b/AUD1c/AUD1e research written (research/AUD1_AUDIT_2026-12-11.md, resea
  bedec60f ckpt 6429: AUD1b-1: cache/gecko_temp 561 MB = GeckoView TMPDIR; StorageTidy.pruneEngine
  c8a205de ckpt 6424: AUD1c-1 (AwayLedger: measures cpu+network while away, Diagnostics line + liv
  91dc11f2 ckpt 6421: AUD1d DONE: blocked-popup icon 36 dp / 52 dp touch, 2 s (was 28/44, 1 s); Bl
  78cd4964 ckpt 6419: AUD1a DONE (code+tests, not on tablet): KeepReadyService crash root cause = 
  edb891ee ckpt 6413: AUD1: owner request 2026-12-11 (5 points + attached Diagnostics) written int
  76dc5461 ckpt 6412: alpha142 SHIPPED and recorded: run 48141129965 green, Release kestrel-g-v0.3
  9201318a ckpt 6410: alpha142 (gecko code 243, Firefox engine 162.0.20261204170453 + webcompat 16
  bebf6c88 ckpt 6409: gated kestrel-g-v0.3.0-alpha142 (gecko code 243) and pushed it: handoff self
```

(1 automatic checkpoint(s) since the last deliberate one — the
session was still mid-step. `git diff` against it shows what changed.)
