# Follow-Up Audit: Kestrel G `0.3.0-alpha145` (code 246)
**Commit reviewed:** `7207ca93` on `claude/app-audit-performance-r9wt3n` (tag `kestrel-g-v0.3.0-alpha145`, diff against `8715ffab` / `alpha143`).
**Overall verdict:** **Clean, well-engineered release.** All four SPD1 speed optimizations and the accepted AUD3/AUD4 sleep, popup, tidy, and update-scheduling fixes are implemented cleanly with unit/parity tests, zero new dependencies, and API 29 compatibility intact. Only **one new minor concurrency race** (`Engine.start`) and **one minor one-shot timer** remain.

## 1. Verification of `alpha145` Changes (AUD3 + AUD4 + SPD1)

| Change | Files Checked | Verdict | Notes |
| :--- | :--- | :--- | :--- |
| **SPD1b: Defer `Engine.start` & `prewarmConfig` out of `GeckoApp.onCreate` (+ fixes Gemini F1)** | `GeckoApp.kt:48-51`, `BrowserActivity.kt:531-533`, `Engine.kt:83-88`, `FilterUpdater.kt:235` | **VERIFIED — GOOD** (1 minor race: see A1) | Background `UpdateJob`/`ReleaseCheckJob` wakes no longer load the 6.8 MB filter snapshot, PSL, or SnakeYAML, and no longer trip `guardTrial()` back to software drawing. `FilterUpdater` lazily loads the active set via `Engine.awaitLoaded()` only when a new list is actually compiled. |
| **AUD3/AUD4: Launch update scheduling & cancellation (Gemini F3a, F4a; Muse X4, X6)** | `BrowserActivity.kt:684-690`, `:739-775`, `:806-808`, `:2668-2680` | **VERIFIED — SOLID** | `UpdateManager.maybeAutoCheck()` now runs inside `launchLooks()` at `LISTS_DELAY_MS` (20 s), defers up to 8×15 s while `current?.loading == true`, and checks `ProcessLife.uiVisible`. All 5 `onResume()` tasks (plus `maybeShowUpdateNotice()`'s 20 s retry loop) are named `Runnable`s cancelled in `onStop()`. `listRefreshRunning` is now `@Volatile`. |
| **AUD4: One-time `app_upd_auto` migration** | `Prefs.kt:21-25` | **VERIFIED — SOLID** | Gated by `aud4_looks_on` so it flips `app_upd_auto = true` exactly once on upgrade while respecting any future user opt-out in Settings. Uses async `.apply()`. |
| **AUD3: `UpdateJob` process exit (Gemini F4b)** | `UpdateJob.kt:17-19` | **VERIFIED — SOLID** | Calls `ProcessLife.maybeExit(3000)` after `jobFinished()`, matching `ReleaseCheckJob.kt:24`. |
| **AUD3/AUD4: `BlockedChip` lifecycle & a11y (Gemini F6a, F6c; Muse X10)** | `BlockedChip.kt:35`, `:61`, `BrowserActivity.kt:808`, `:1488` | **VERIFIED — SOLID** | Hidden on tab switch (`show(tab)`) and `onStop()`, `hideLater` cancelled in `onDetachedFromWindow()`, and `ACCESSIBILITY_LIVE_REGION_POLITE` added for TalkBack. Keeping it visible across same-tab navigation is the right UX call. |
| **AUD4: `StorageTidy` clock rollback & symlink/cap safety (Muse X11)** | `StorageTidy.kt:61-62`, `:111-112` | **VERIFIED — SOLID** | Negative `since` now triggers tidy rather than stalling; `Files.isSymbolicLink(k.toPath())` (API 26+, valid on API 29) prevents escaping `gecko_temp`; `++seen > 20_000` enforces the cap inside large directories. |
| **SPD1c: Lazy `HomeBackdrop` wisps mask** | `Neon.kt:252-269`, `:306` | **VERIFIED — SOLID** | Uses `onVisibilityAggregated(Boolean)` (API 24+, valid on API 29) + process-wide `@Volatile Wisps.cached` (40 KB `ALPHA_8`). Avoids competing with cold-start page loads when Home is `GONE`. |
| **SPD1d: Sampled fingerprint & 3-round warm-up in `engine.js`** | `engine.js:138-163`, `:560`, `background.js:84-85`, `:125` | **VERIFIED — SOLID** | Samples every 64th word + full last 4 KB for previously verified IDB copies (`sample` stored only after full checksum pass), and trims cold-start warm-up from 8 to 3 rounds (24 calls). Legacy IDB copies without `sample` fall back cleanly to full checksum. |
| **SPD1f: Primitive byte-scanned `CosmeticIndex`** | `CosmeticIndex.kt:96-175`, `:233-414`, `CosmeticTokens.kt:19-61` | **VERIFIED — SOLID** | FNV-1a 64 + Murmur3 mix matches `keyHash(String)` and `keysOfBytes(ByteArray)` identically; non-ASCII bytes (`pool[i] < 0`) cleanly fall back to `CosmeticTokens.keysOf()`. `LongSlots` (~832 KB for 27,324 keys at 41.7% load factor) eliminates ~30,000 live objects and cuts desktop index build from 32.6 ms to 5.4 ms (~6× faster). |
| **AUD3: `AwayLedger` wording (Gemini F7)** | `app/.../AwayLedger.kt:9-11`, `core/.../AwayLedger.kt:5`, `:49` | **VERIFIED — SOLID** | Accurately states that `awayCpuMs` covers the main process only on Android 10 (where `/proc` hides `:tab`), while `TrafficStats` covers the whole UID. |

## 2. Pushbacks from `AUD3` That Were Right (No Further Action Needed)
Claude's rejections on the following items are backed by the code and device constraints:
- **F7 (`AwayLedger` `/proc` read)**: Android 10 hides the `:tab` process in `/proc`, so clarifying the wording was the right fix.
- **F5 (`JSON_CT` / `text/event-stream`)**: `JSON_CT` already excludes `text/event-stream`, and gating on a `<video>` element would break pre-player JSON configs (Vimeo/JW Player/Wistia).
- **F10 (`KeepReadyService.onCreate` `promoteSafely(60)`)**: Keeping the earliest foreground promotion is a reasonable safety margin against Android 8–11's `startForegroundService()` timeout.
- **F2 (`vfind.js`) & F3b (`meteredOk = true`)**: Guarded 0.2 ms overhead and the owner's explicit unmetered-hotspot rule make leaving both untouched sensible.

## 3. Remaining Findings in `alpha145` (VERIFIED)

| ID | Area | Severity | Evidence (`path:line`) | Problem | Smallest Proposed Fix |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **A1** | code / CPU / RAM | **L–M** | `app/src/main/kotlin/app/kestrel/browser/shield/Engine.kt:26`, `:37-44`, `:83-88` (contrast `GeckoEngine.kt:85`) | **New concurrency race introduced by SPD1b.** `Engine.start()` now has two concurrent callers on different threads: `BrowserActivity.onCreate()` (UI thread) and `FilterUpdater.run()` -> `Engine.awaitLoaded()` (`kestrel-update` thread). Because `started` is a plain `@Volatile Boolean` (`if (started) return; started = true`), if the user opens Kestrel while `UpdateJob` is finishing a compile, both threads can pass the check and spawn two `kestrel-engine` loader threads concurrently (double-reading `current.kfs` + `psl.txt` and double-warming cosmetics). `GeckoEngine.prewarmConfig()` already prevents this with `AtomicBoolean.compareAndSet`. | Change `started` in `Engine.kt` to `private val started = java.util.concurrent.atomic.AtomicBoolean(false)` and guard `start()` with `if (!started.compareAndSet(false, true)) return`. |
| **A2** | sleep | **L** | `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:584-585` | Minor leftover uncancelled one-shot timers: `onCreate`'s first-frame block posts anonymous `Io.main.postDelayed` lambdas for `GeckoEngine.logDrawPrefs()`/`A11yState.logLine()` (20 s) and `setRecentsLook()` (1.5 s). Neither is cancelled in `onStop()`. Impact is negligible (one-shot per cold start, no network), but worth noting for completeness. | Optional: convert to named runnables cancelled in `onStop()` if you want strict zero-timer-after-stop hygiene. |

## 4. Paste-Back Actions for Claude
1. `A1 - Switch Engine.started from @Volatile Boolean to AtomicBoolean.compareAndSet(false, true) so BrowserActivity.onCreate and FilterUpdater.run/Engine.awaitLoaded cannot spawn duplicate kestrel-engine loader threads - app/src/main/kotlin/app/kestrel/browser/shield/Engine.kt`
2. `A2 (optional) - Convert the two one-shot first-frame postDelayed lambdas (logDrawPrefs/A11yState and setRecentsLook) to named runnables cancelled in onStop() - geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt`

## 5. Recommended Hardware Verification Checklist for `alpha145`
Since `alpha145` was compiled and unit-tested in CI without running on the MT8168B tablet, check these 5 items on the next Live Diagnostics upload:
1. **`Updates by themselves`**: Confirm `app_upd_auto` flipped to `true` via `aud4_looks_on` and that launch-time release + list checks now record timestamps.
2. **Cold start & saved-copy shields (`SPD1b/d/f`)**: Verify cold start to first picture improved and that ad blocking works immediately after a cold restart (exercising `engine.js`'s `sampledSum` path).
3. **Home backdrop (`SPD1c`)**: Open Home after cold-starting straight into a tab and confirm the blue corner wisps render (`onVisibilityAggregated`).
4. **Sleep ledger (`AUD3/AUD4`)**: Check `awayCpuMs`, `awayNetBytes`, and `keep-ready-end why=time held=Ns` (to see whether `KeepReady`'s uptime-clock overshoot from Muse X9 is worth fixing).
5. **Graphics mode (`F1` fix)**: Confirm `lab_soft=false` and `draw_trial=1` stay intact across multiple days of background `UpdateJob` / `ReleaseCheckJob` wakes.

I did not run the app; all findings are from reading the repository.
