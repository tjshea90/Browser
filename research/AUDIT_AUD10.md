# AUD10 - AI Hub merged audit of 54fc204 (owner work order 2026-12-20, "Browser 0.1.1")

Six reviewers' reports were merged by the AI Hub into a blueprint of F1-F20 (103 ledger items; 3 reports failed with no text).
Each item was checked in the code again before it was built. Released as kestrel-g-v0.3.0-alpha167 (code 268) from
`claude/aihub-access-check-k3b0xo`, worked on `claude/aihub-access-check-p9twjp`.

## Built (file, what could break, cost)

| F | What | Where | Could break / why not | Cost |
|:-|:-|:-|:-|:-|
| F1 | A link tapped in another app while the saved tabs are still read is opened by `restore()` after the saved tabs (it used to open in the placeholder tab, which `restore()` then closed) | geckoapp `BrowserActivity.onNewIntent`, `restore()`, field `linkBeforeRestore` | only a link that came through onNewIntent before `sessionRestored`; the AUD9 K12 rule (re-created activity ignores its old link) is untouched; if both a launch link and an early link exist, both open, the newer in front | one field |
| F2 | A download that finishes or fails between two 250 ms snapshots now gets its notice | app `DownloadController.uiChanged` (`seeded`, `initAtMs`) | rows read back from disk are never announced: the first snapshot after `restored` only seeds, and a row must be created in this process | two fields |
| F3 | The two suggestion timers and the in-flight Google suggestion are cancelled in `onStop` | geckoapp `BrowserActivity.onStop` | the next key arms both again | none |
| F4 | `LiveDiag.erase()` takes the same lock as `save()` | app `diag/LiveDiag.kt` | lock order this -> lock (same as save); the UI thread may wait for one small save (3 tiny files) | none |
| F5 | A failed fsync no longer saves the new offsets | core `download/Engine.checkpoint` | only the error path; `completeJob` already fails on its own sync error | none |
| F6 | Download store write failures are counted (`download.store.failed`) and logged | app `DownloadController.uiChanged` | read-only | one int compare per UI pass |
| F7 | `Locale.ROOT` for scheme / URL lowercasing | ExternalIntents, Pins, GoogleSuggest, WebView BrowserWebViewClient + Downloads | identical in every non-Turkish locale | none |
| F8 | Crash window 15 s -> 60 s: three engine crashes in a minute show the crash screen instead of reloading forever | geckoapp + WebView `onCrash` paths | the saved Back stack is still kept unless the second crash is QUICK (under 15 s), as before | none |
| F9 | `Io.replaceFile`: the good file is kept when the replace fails (was: delete, then a second rename that could fail) | session.txt (both apps), tab states, Shields, stream store, optimizer state | `Files.move` is API 26 (minSdk 29) | none |
| F10 | Bookmarks never store `user:pass@` (one shared `UrlParts.withoutUserinfo` in core) | core `UrlParts`, app `BrowserDb` | lookups match both the clean and an older raw row | a few string ops per bookmark action |
| F11 | Backup limit of the kept-site lists 16,000 -> 40,000 characters (KeepSites can hold ~36,000) | core `BackupCodec` | the 12 MB file cap still bounds the file | none |
| F12 | The page-yield throttle follows the tab in front: re-decided on a tab switch, the NAV1 stop watchdog and a failed load | geckoapp `show()`, `navStopAnswered`, `TabDelegates.onLoadError` | `pageLoading(true)` only when the tab in front really loads | one removeCallbacks + postDelayed per switch |
| F13 | One `BrowserDb` per process (`BrowserDb.get`) | app `BrowserDb`, both activities | keyed on the application context; never closed (lives with the process) | fewer file handles, one pool |
| F14 | The old keyboard's `en.klx` (4.0 MB) and `swipe_encoder.bin` (2.5 MB) are left out of the APK; they stay in the repo for the vendored tests and KEYBOARD_PIN | geckoapp `androidResources.ignoreAssetsPatterns`; `tools/verify-apk.sh` notes it and fails if a needed asset is missing | the only reader (`MiniNav.startGlideEngine`) is unreachable (R44-6) and returns null when absent | ~6.5 MB less |
| F15 | Home stats line rebuilt only when its numbers change | app `HomeView.bindStats` | nothing else writes the line | three-value key |
| F16 | "Sending" (and "Testing the phone link") dialogs can be closed with Back; the result still shows | app `SettingsView` | `screenGone` already handles a dismissed dialog | none |
| F17 | Honest wording: the four keyboard-memory rows say "old mini keyboard"; Diagnostics says it is retired | app `SettingsView`, `MiniNav.glideLine` | strings only, same actions | none |
| F18 | WebView build: no "Quit" in a normal window's menu (owner V3); a private window keeps "Close private window" | app `src/webview` BrowserActivity | handler kept | none |
| F19 | WebView build: big favicons keep their shape (32 px wide) | app `src/webview` BrowserChromeClient | pure size maths, tested | none |
| F20 | Tests: `Aud10Test` (app), `EngineTest.aFailedFsyncDoesNotMoveTheSavedOffsets`, `UrlPartsTest.withoutUserinfo...`, `PinsTest` Turkish locale, `BackupCodecTest` 36,000-character list; OwnerRulesTest updated for F3 | | | |

## Not tested on a device (say so in every release note)
F1 (Android 10's real order of onCreate / onNewIntent after a process death), F2 (a real download under 250 ms), F12 (download speed after a tab switch),
F14 (the APK listing is checked by verify-apk on GitHub; the app was not run without the files on the tablet), F16 (dialog feel). Touch, start-up time and memory on the tablet: not run.

## Left out (checked in the code; reasons in the AI Hub blueprint section 6)
Wrong claims: filter latch (R2-01, fixed at `shield/Engine.kt:32`), WebView onCloseWindow (R3-01), https->http redirect leak (R1-04), clipped suggestion rows (R2-02/R3-04/R6-12).
Needs a tablet profile first: merging content_scripts (R1-07), caching globalShields (R3-17), pin icons on their own lane (R6-05).
Still open from W3: deleting the dead keyboard UI code (TASKS KBR44-2, needs a compile loop); a Settings regroup (no reviewer found a broken screen).
