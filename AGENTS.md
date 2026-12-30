# AGENTS.md

Every rule for working here is in [`CLAUDE.md`](CLAUDE.md): read it first.

**Before any audit, code change or build: read [`TABLET_SPEC.md`](TABLET_SPEC.md), the measured hardware and Android limits of the tablet.** It covers Kestrel (`:app`, on the tablet's own WebView: section 11) and Kestrel G (`:geckoapp`, its own engine). Kestrel Courier runs on the owner's phone, not on this tablet. Kestrel's own later measurements are in `docs/HARDWARE.md`.

<!-- handoff:learnings:begin -->
## Session Learnings (auto-updated by handoff)

### Implicit Rules
- Cold resume: bash tools/resume.sh then CHECKPOINT.md Do this next is authoritative; write owner requests into TASKS.md in their words before code; bash tools/ckpt.sh after every step
- Owner standing rule: always ship new versions without asking; release order: bump geckoapp/build.gradle.kts versionCode/versionName, bash tools/sync-ext-version.sh, bash ship.sh gecko with ASCII note (no double quotes or backslashes, kept in docs/handoff), ONE gh api POST workflows/android.yml/dispatches (ref branch, inputs app=gecko full_build=true note), verify jobs + tag via git ls-remote + release assets, then bash tools/record-release.sh with identical note; never dispatch a tag twice
- Never run two gradle commands at once; foreground sleep over 55 s blocked, use Monitor or run_in_background; FLK1 flake PhoneBackendTest then rerun failed jobs once
- Repo is PUBLIC: no secrets, no owner photos; private INBOX/OUTBOX in tjshea90/Kestrel-Private; private tabs save and send nothing
- Always say what was NOT run on the tablet; answer every owner message in plain words and re-list open items
- Stack: :app kotlin-stdlib only, :geckoapp GeckoView 160, :core pure Kotlin JVM, no native code, injected JS conservative ES5, minSdk 29; Flavor.kt and Prefs.kt are safe to edit (the old SYNC CONFLICT with claude/keen-mendel-eq59zt was a shallow-clone false alarm, fixed 2026-12-07: tools/sync.sh now fetches the full history, that branch is already merged)
- Start-only engine settings only apply after a real process restart (Settings restart bar); KeepReadyService holds process up to 1 hour

### Key Decisions
- Decision: graphics chip with fixes is default for fresh install — Reason: owner request 2026-12-05, recordings show 2.5x renders per second, nothing cut off so far; saved choices kept, old lab_soft-only install keeps processor
- Decision: TextureView and film are not the cause — Reason: film plays in page own player, owner says film does not lag, site lags with no film started
- Decision: one generic restart bar for start-only switches instead of per-switch buttons — Reason: keep-ready hold makes close-from-recents useless for every engine-start-only setting
- Decision: Lighter motion is CSS-only with 1 ms durations, off by default, applies next page — Reason: transitionend/animationend still fire, no page script touched, low breakage risk, evidence is continuous animation in page-process markers
- Decision: do not change Auto-tune defaults — Reason: two real runs (11-25 chip, 11-28 processor) inconclusive or rejected for all four toggles; Calmer redrawing rejected twice
- Decision: old PERF25 off-by-default guard rewritten to owner new default, not skipped — Reason: owner decision supersedes older rule, rule never to skip tests

<!-- handoff:learnings:end -->
